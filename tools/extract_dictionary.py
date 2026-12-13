#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Extracts the Mon-Burmese dictionary entries of the reference PDF into the app's JSON asset.

Usage:
    python3 -I tools/extract_dictionary.py SOURCE.pdf OUTPUT.json [--log SKIPPED.tsv]

Standard library only, offline, deterministic: the same PDF always gives the same bytes.
The PDF is only read.

The PDF was printed from Word with legacy (non-Unicode) Mon/Burmese fonts. Every character code
stands for one *glyph*, typed in visual order. The script
  1. reads the page content streams and gets each glyph with its font and position,
  2. drops the repeated strokes used for fake bold,
  3. turns glyph codes into Unicode and visual order into storage order (decode_glyphs),
  4. cuts pages into entries by indentation and the "(part of speech)" label (read_blocks),
  5. cuts an entry into headword, label, definitions and example pairs (parse_entry).
Nothing is guessed: text that cannot be decoded is logged and its entry, sense or example skipped.
"""
import argparse
import json
import re
import sys
import zlib
from collections import Counter

# --------------------------------------------------------------------------- PDF reading

GLYPH_NAMES = dict(
    space=' ', greater='>', period='.', parenleft='(', parenright=')', hyphen='-', percent='%',
    one='1', two='2', three='3', four='4', five='5', six='6', seven='7', eight='8', nine='9',
    zero='0', semicolon=';', backslash='\\', equal='=', underscore='_', question='?',
    asterisk='*', bracketright=']', comma=',', braceleft='{', bracketleft='[', less='<',
    braceright='}', slash='/', at='@', ampersand='&', quotesingle="'", grave='`', bar='|',
    florin='ƒ', colon=':', exclam='!', asciicircum='^', plus='+', asciitilde='~', dollar='$',
    numbersign='#', quotedbl='"', Scaron='Š', guilsinglright='›', quotedblright='”',
    quotedblleft='“', currency='¤', circumflex='ˆ', ellipsis='…', minus='−', daggerdbl='‡',
    bullet='•', dagger='†', degree='°', questiondown='¿', Agrave='À', dieresis='¨', Aacute='Á',
    Acircumflex='Â', quoteright='’', quoteleft='‘', Edieresis='Ë', multiply='×',
    ordfeminine='ª', perthousand='‰', plusminus='±', paragraph='¶', Ydieresis='Ÿ', AE='Æ',
    guillemotright='»', guillemotleft='«', onesuperior='¹', threesuperior='³', brokenbar='¦',
    quotesinglbase='‚', Atilde='Ã', endash='–', emdash='—', oe='œ', ordmasculine='º',
    copyright='©', yen='¥', trademark='™', Ecircumflex='Ê', mu='µ', macron='¯', onequarter='¼',
    quotedblbase='„', periodcentered='·', guilsinglleft='‹', cent='¢', Adieresis='Ä',
    Eacute='É')


def multiply(a, b):
    return (a[0] * b[0] + a[1] * b[2], a[0] * b[1] + a[1] * b[3],
            a[2] * b[0] + a[3] * b[2], a[2] * b[1] + a[3] * b[3],
            a[4] * b[0] + a[5] * b[2] + b[4], a[4] * b[1] + a[5] * b[3] + b[5])


class Pdf:
    """The small part of PDF this file uses: classic xref table, Flate streams, simple fonts."""

    SPACE = b' \r\n\t\0\f'
    DELIMITERS = b'()<>[]{}/% \r\n\t\0\f'
    ESCAPES = {110: 10, 114: 13, 116: 9, 98: 8, 102: 12}

    def __init__(self, path):
        with open(path, 'rb') as f:
            self.data = f.read()
        self.offsets, self.font_cache = {}, {}
        p = int(re.findall(rb'startxref\s+(\d+)', self.data)[-1])
        if self.data[p:p + 4] != b'xref':
            raise SystemExit('unsupported PDF: no classic xref table')
        p += 4
        section = re.compile(rb'\s*(\d+) (\d+)\s*')
        m = section.match(self.data, p)
        while m:
            first, count = int(m[1]), int(m[2])
            p = m.end()
            for i in range(count):
                row = self.data[p + 20 * i:p + 20 * i + 20]
                if row[17:18] == b'n':
                    self.offsets[first + i] = int(row[:10])
            p += 20 * count
            m = section.match(self.data, p)
        self.root = int(re.search(rb'/Root (\d+)', self.data[p:])[1])

    def object(self, n):
        m = re.compile(rb'\s*%d \d+ obj' % n).match(self.data, self.offsets[n])
        return self.data[m.end():self.data.index(b'endobj', m.end())]

    def stream(self, n):
        start = self.offsets[n]
        i = self.data.index(b'stream', start)
        head = self.data[start:i]
        i += 6
        i += 2 if self.data[i:i + 2] == b'\r\n' else 1
        m = re.search(rb'/Length (\d+)( \d+ R)?', head)
        length = int(self.object(int(m[1]))) if m[2] else int(m[1])
        raw = self.data[i:i + length]
        return zlib.decompress(raw) if b'FlateDecode' in head else raw

    def pages(self):
        def walk(n):
            o = self.object(n)
            kids = re.search(rb'/Kids\s*\[(.*?)\]', o, re.S)
            if kids:
                for r in re.findall(rb'(\d+) \d+ R', kids[1]):
                    yield from walk(int(r))
            else:
                yield o
        yield from walk(int(re.search(rb'/Pages (\d+)', self.object(self.root))[1]))

    def font(self, n):
        if n not in self.font_cache:
            o = self.object(n)
            family = re.search(rb'/BaseFont\s*/(\S+)', o)[1].decode().split('+')[-1]
            m = re.search(rb'/Widths\s*(?:\[(.*?)\]|(\d+) \d+ R)', o, re.S)
            raw = m[1] if m[1] is not None else self.object(int(m[2]))
            widths = [float(v) for v in raw.replace(b'[', b' ').replace(b']', b' ').split()]
            first = int(re.search(rb'/FirstChar (\d+)', o)[1])
            codes = {i: chr(i) for i in range(32, 127)}
            codes.update({145: '‘', 146: '’', 147: '“', 148: '”'})  # WinAnsiEncoding
            m = re.search(rb'/Encoding (\d+) \d+ R', o)
            if m:
                diff = re.search(rb'/Differences\s*\[(.*?)\]', self.object(int(m[1])), re.S)
                code = 0
                for t in re.findall(r'/\S+|\d+', diff[1].decode('latin1')):
                    if t[0] == '/':
                        codes[code] = GLYPH_NAMES.get(t[1:], t[1:])
                        code += 1
                    else:
                        code = int(t)
            self.font_cache[n] = family, codes, {first + i: w for i, w in enumerate(widths)}
        return self.font_cache[n]

    def tokens(self, data):
        """Yields operands (float, bytes, list, '/name') and operators (str)."""
        i, n, array = 0, len(data), None
        while i < n:
            c = data[i]
            if c in self.SPACE:
                i += 1
                continue
            value = None
            if c == 40:  # (string)
                i, depth, out = i + 1, 1, bytearray()
                while True:
                    q = data[i]
                    i += 1
                    if q == 92:
                        q = data[i]
                        i += 1
                        if 48 <= q < 56:
                            j = i
                            while j < i + 2 and 48 <= data[j] < 56:
                                j += 1
                            out.append(int(data[i - 1:j], 8) & 255)
                            i = j
                        elif q == 13:
                            i += data[i] == 10
                        elif q != 10:
                            out.append(self.ESCAPES.get(q, q))
                        continue
                    if q == 40:
                        depth += 1
                    elif q == 41:
                        depth -= 1
                        if not depth:
                            break
                    elif q == 13:  # A bare end of line in a string is a line feed.
                        i += data[i] == 10
                        q = 10
                    out.append(q)
                value = bytes(out)
            elif c == 91:
                array, i = [], i + 1
                continue
            elif c == 93:
                value, array, i = array, None, i + 1
            elif data[i:i + 2] in (b'<<', b'>>'):
                i += 2
                continue
            elif c == 60:
                j = data.index(b'>', i)
                digits = data[i + 1:j].translate(None, self.SPACE)
                value, i = bytes.fromhex((digits + b'0' * (len(digits) % 2)).decode()), j + 1
            else:
                j = i + 1
                while j < n and data[j] not in self.DELIMITERS:
                    j += 1
                word, i = data[i:j].decode('latin1'), j
                try:
                    value = float(word)
                except ValueError:
                    value = None if word[0] != '/' else word
                    if value is None:
                        yield True, word
                        continue
            if array is not None and c != 93:
                array.append(value)
            else:
                yield False, value

    def glyphs(self, page):
        """Every glyph in paint order: (font, code character, x, y, size)."""
        m = re.search(rb'/Font (?:(\d+) \d+ R|<<(.*?)>>)', page, re.S)
        table = b'' if not m else self.object(int(m[1])) if m[1] else m[2]
        fonts = {'/' + a.decode(): self.font(int(b))
                 for a, b in re.findall(rb'/(\S+) (\d+) \d+ R', table)}
        m = re.search(rb'/Contents\s*(\[.*?\]|\d+ \d+ R)', page, re.S)
        ids = [int(v) for v in re.findall(rb'(\d+) \d+ R', m[1])] if m else []
        data = b'\n'.join(self.stream(i) for i in ids)
        identity = (1, 0, 0, 1, 0, 0)
        ctm, text, line = identity, identity, identity
        font, size, leading, saved, stack, out = None, 0, 0, [], [], []

        def show(raw):
            nonlocal text
            family, codes, widths = font
            for code in raw:
                m = multiply(text, ctm)
                out.append((family, codes.get(code, '\0'), m[4], m[5], size * m[3]))
                text = multiply((1, 0, 0, 1, widths.get(code, 0) / 1000 * size, 0), text)

        for is_operator, t in self.tokens(data):
            if not is_operator:
                stack.append(t)
                continue
            a, stack = stack, []
            if t == 'q':
                saved.append((ctm, font, size, leading))
            elif t == 'Q':
                ctm, font, size, leading = saved.pop()
            elif t == 'cm':
                ctm = multiply(a, ctm)
            elif t == 'BT':
                text = line = identity
            elif t == 'Tf':
                font, size = fonts[a[0]], a[1]
            elif t == 'Tm':
                text = line = tuple(a)
            elif t in ('Td', 'TD'):
                if t == 'TD':
                    leading = -a[1]
                text = line = multiply((1, 0, 0, 1, a[0], a[1]), line)
            elif t == 'TL':
                leading = a[0]
            elif t in ('T*', "'"):
                text = line = multiply((1, 0, 0, 1, 0, -leading), line)
                if a:
                    show(a[0])
            elif t == 'Tj':
                show(a[0])
            elif t == 'TJ':
                for e in a[0]:
                    if isinstance(e, float):
                        text = multiply((1, 0, 0, 1, -e / 1000 * size, 0), text)
                    else:
                        show(e)
            elif t in ('"', 'Tc', 'Tw', 'Tz', 'Ts'):
                raise SystemExit('unsupported PDF text operator: ' + t)
        return out


def page_lines(glyphs):
    """Removes fake-bold repeats and groups glyphs into lines, top to bottom, in typed order."""
    seen, lines = {}, []
    for g in glyphs:
        family, code, x, y, _ = g
        cell = family, code, int(x // 2), int(y // 2)
        if any(abs(a - x) < .45 and abs(b - y) < .45
               for dx in (-1, 0, 1) for dy in (-1, 0, 1)
               for a, b in seen.get((family, code, cell[2] + dx, cell[3] + dy), ())):
            continue
        seen.setdefault(cell, []).append((x, y))
        for row in lines:
            if abs(row[0] - y) < 3:
                row[1].append(g)
                break
        else:
            lines.append((y, [g]))
    lines.sort(key=lambda row: -row[0])
    return lines


# --------------------------------------------------------------------------- glyph codes

HEADWORD_FONT = 'TTE28AF248t00'  # Heavy face, used for headwords and headings.
# The embedded Mon/Burmese faces share one encoding; these faces hold real Latin text.
LATIN_FONTS = ('Times', 'Helvetica', 'TTE289')

V = '္'  # virama: the next consonant is stacked below
KINZI = 'KINZI'
BAD = '�'

BASES = {
    'k': 'က', 'K': 'ခ', 'g': 'ဂ', 'G': 'ဃ', 'c': 'င', 's': 'စ', 'S': 'ဆ', 'z': 'ဇ', 'x': 'ည',
    '¶': 'ဉ', '!': 'ဋ', '@': 'ဌ', '/': 'ဍ', 'É': 'ဎ', '%': 'ဏ', 't': 'တ', 'T': 'ထ', 'd': 'ဒ',
    'D': 'ဓ', 'n': 'န', 'F': 'န', 'p': 'ပ', 'f': 'ဖ', 'b': 'ဗ', 'v': 'ဘ', 'm': 'မ', 'y': 'ယ',
    'r': 'ရ', 'R': 'ရ', 'l': 'လ', 'w': 'ဝ', 'q': 'သ', 'h': 'ဟ', '`': 'ဠ', 'a': 'အ',
    '’': 'ၜ', '‘': 'ၜ', "'": 'ၜ', '^': 'ၝ',
    'A': 'ဥ', 'Ÿ': 'ဣ', '…': 'ဤ', '–': 'ဧ', 'Ë': 'ဨ', 'Q': 'ဿ',
    'Ä': 'ဉ' + V + 'စ', '©': 'ဍ' + V + 'ဎ', 'º': 'ဋ' + V + 'ဋ', '¯': 'ဏ' + V + 'ဏ',
    '¼': 'ဏ' + V + 'ဌ', '‰': 'ဏ' + V + 'ဍ'}

# Signs drawn on the preceding consonant. One glyph may stand for several signs.
MARKS = {
    '*': (V + 'က',), ':': (V + 'ခ',), '<': (V + 'ဂ',), '¤': (V + 'ဃ',), '#': (V + 'စ',),
    '$': (V + 'ဆ',), 'Z': (V + 'ဇ',), 'œ': (V + 'ဇ', 'ျ'), 'X': (V + 'ည',), '?': (V + 'ဍ',),
    '=': (V + 'တ',), '+': (V + 'ထ',), '0': (V + 'ဒ',), '|': (V + 'ဓ',), 'µ': (V + 'န',),
    'P': (V + 'ပ',), '‹': (V + 'ဖ',), '›': (V + 'ဗ',), '¹': (V + 'ဘ',), 'B': (V + 'မ',),
    '~': (V + 'လ',), 'Š': (V + 'အ',), '”': (V + 'ၜ',), '"': (V + 'ၜ',), 'C': (V + 'ၚ',),
    ';': ('ျ',), 'W': ('ွ',), 'H': ('ှ',), '³': ('ှ',), '™': ('ွ', 'ှ'), '•': ('ျ', 'ှ'),
    'Ã': ('ျ', 'ွ'), '¨': ('ှ', 'ု'), '»': ('ှ', 'ူ'), 'N': ('ၞ',), 'M': ('ၟ',), 'L': ('ၠ',),
    '.': ('ာ',), '>': ('ါ',), '—': ('ါ', '်'), 'i': ('ိ',), 'J': ('ီ',), 'I': ('ဳ',),
    'u': ('ု',), ']': ('ု',), 'U': ('ူ',), '}': ('ူ',), 'Y': ('ဲ',), 'E': ('ဵ',), 'O': ('ဴ',),
    'o': ('ံ',), '&': ('ဲ', 'ိ'), '«': ('ိ', 'ံ'), 'V': (KINZI,), 'Ê': (KINZI, 'ိ'),
    '¢': (KINZI, 'ံ'), '·': (KINZI, 'ဳ'), '„': (KINZI, 'ီ'), '‡': ('့',), '°': ('့',),
    'j': ('်',), ',': ('း',)}

# Signs typed and drawn before their consonant.
PREFIXES = {'e': ('ေ',), '[': ('ြ',), '{': ('ြ',), '-': ('ြ',), '_': ('ြ',),
            '±': ('ြ', 'ွ'), '¥': ('ြ', 'ွ')}

DIGITS = dict(zip('123456789', '၁၂၃၄၅၆၇၈၉'))
PUNCTUATION = {' ': ' ', '\\': '၊', '(': '(', ')': ')', 'ƒ': '/', 'ª': '=', '‚': '—', '¿': '“',
               'À': '”', 'Á': '‘', 'Â': '’', 'Æ': ',', 'ˆ': '၏', '†': '၍', '−': '၌', '¦': '?',
               '×': '+'}

# Storage order of the signs of one syllable, after the base and its stacked consonants.
ORDER = {c: i for i, group in enumerate(
    ('ျၞၟ', 'ြ', 'ွ', 'ှ', 'ၠ', 'ေ', 'ိီဳဴဵ', 'ုူ', 'ာါ', 'ဲံ', '့', '်', 'း')) for c in group}


def decode_glyphs(glyphs, problems=None):
    """
    Converts typed glyphs [(font, code), ...] to Unicode text. Undecodable glyphs become U+FFFD
    and are counted in [problems].
    """
    problems = problems if problems is not None else Counter()
    out, prefixes, cluster, n = [], [], None, len(glyphs)

    def flush():
        nonlocal cluster
        if cluster is None:
            return
        base, marks = cluster
        cluster = None
        stacked = [m for m in marks if m[0] == V]
        signs = []
        for m in marks:
            # A sign typed twice in the same syllable is drawn once over itself.
            if m != KINZI and m[0] != V and m not in signs:
                signs.append(m)
        signs.sort(key=ORDER.get)
        if '်' in signs and not {'ာ', 'ါ', '့'} & set(signs):
            # Asat belongs to the consonant (ကျွန်ုပ်, Mon စှ်ေ), so it is stored before a vowel.
            signs.remove('်')
            signs.insert(sum(ORDER[c] < ORDER['ေ'] for c in signs), '်')
        if base == 'င' and V + 'ၚ' in stacked:  # The font draws initial NGA from two pieces.
            base = 'ၚ'
            stacked.remove(V + 'ၚ')
        if base == 'ဥ' and (stacked or '်' in signs):
            base = 'ဉ'
        if base == 'ဥ' and 'ီ' in signs:
            base = 'ဦ'
            signs.remove('ီ')
        if base == 'ဇ' and 'ျ' in signs and 'ှ' in signs:  # ၛ: JA + YA + HA pieces
            base = 'ၛ'
            signs.remove('ျ')
            signs.remove('ှ')
        if base == 'စ' and 'ျ' in signs:  # ဈ is drawn as CA + YA
            base = 'ဈ'
            signs.remove('ျ')
        out.append(('င်' + V if KINZI in marks else '') + base + ''.join(stacked) + ''.join(signs))

    def digit_at(i):
        return 0 <= i < n and glyphs[i][1] in DIGITS and not glyphs[i][0].startswith(LATIN_FONTS)

    def is_zero(i):
        """Digit zero shares the glyph of WA: it is a zero when its run touches a digit."""
        a, b = i - 1, i + 1
        while a >= 0 and glyphs[a][1] == 'w':
            a -= 1
        while b < n and glyphs[b][1] == 'w':
            b += 1
        if b < n and glyphs[b][1] in MARKS:
            return False
        return digit_at(a) or digit_at(b) and not (a >= 0 and glyphs[a][1] in BASES)

    def bad(kind):
        problems[kind] += 1
        out.append(BAD)

    for i, (family, code) in enumerate(glyphs):
        latin = family.startswith(LATIN_FONTS)
        if not latin and code in MARKS:
            if cluster is None and i and glyphs[i - 1][1] == '‚':
                out.extend(MARKS[code])  # The book shows a sign by itself as "—" plus the sign.
            elif cluster is None:
                bad('sign without a letter')
            else:
                cluster[1].extend(MARKS[code])
            continue
        flush()
        if not latin and code in PREFIXES:
            prefixes.extend(PREFIXES[code])
        elif not latin and code in BASES and (code != 'w' or prefixes or not is_zero(i)):
            cluster, prefixes = (BASES[code], prefixes), []
        else:
            if prefixes and code == '‚' and not latin:
                out.append('—' + ''.join(prefixes))
                prefixes = []
                continue
            if prefixes:
                prefixes = []
                bad('sign without a letter')
            if latin:
                out.append(code if code != '\0' else BAD)
            elif code == 'w':
                out.append('၀')
            elif code == '4' and [g[1] for g in glyphs[i + 1:i + 3]] == ['c', 'j']:
                out.append('၎')  # ၎င်း is typed with the digit four
            elif code in DIGITS:
                out.append(DIGITS[code])
            elif code in PUNCTUATION:
                out.append(PUNCTUATION[code])
            else:
                bad('unknown code')
    flush()
    if prefixes:
        bad('sign without a letter')
    return ''.join(out).replace('၊၊', '။')


# --------------------------------------------------------------------------- entries

FIRST_ENTRY_PAGE = 39
HEADER_Y, FOOTER_Y = 730, 70
HEADING_SIZE = 15.5

# The book's own abbreviation list (printed page 8).
PARTS_OF_SPEECH = {
    'န': 'နာမ်', 'နစ': 'နာမ်စား', 'နဝိ': 'နာမဝိသေသန', 'ကြိ': 'ကြိယာ', 'ကြိဝိ': 'ကြိယာဝိသေသန',
    'ဝိ': 'ဝိဘတ်', 'သဗဓ': 'သမ္ဗန္ဓ', 'အမဍ': 'အာမေဍိတ်', 'စည်း': 'ပစ္စည်း'}
ORIGINS = {
    'ပါ': 'ပါဠိဝေါဟာရ', 'ပါသက်': 'ပါဠိသက်ဝေါဟာရ', 'သသက်': 'သက္ကတသက်ဝေါဟာရ',
    'မြန်သက်': 'မြန်မာသက်ဝေါဟာရ', 'လိပ်သက်': 'အင်္ဂလိပ်သက်ဝေါဟာရ', 'ယိုး': 'ယိုးဒယားသက်ဝေါဟာရ'}
# Labels the book uses without listing them; kept as printed.
OTHER_POS = ('ဂဏန်း', 'ကြိယာ', 'မကြိဝိ', 'မနစ', 'ကြိရှေ့ဆက်', 'ကြိနောက်ဆက်', 'သူပဗျဉ္ဇန')
OTHER_ORIGINS = ('သ', 'အရဗီ', 'မလေး', 'ဘင်ဂါလီ', 'ဟိန္ဒီ', 'ဟိန္ဒဳ', 'ဟိန္ဒူ', 'မြန်')
LABELS = sorted((*PARTS_OF_SPEECH, *ORIGINS, *OTHER_POS, *OTHER_ORIGINS), key=len, reverse=True)
LABEL = r'(?:%s)\??(?:\s*[/၊]\s*(?:%s)\??)*' % ('|'.join(LABELS), '|'.join(LABELS))
HEAD = r'[^()=“”။/]{1,120}'
ENTRY_LINE = re.compile(r'%s(?:\((?!%s\))[^()]{1,25}\)[^()=“”။]*)*\(%s\)' % (HEAD, LABEL, LABEL))
# A handful of labels lost one of their parentheses in the book.
BROKEN_LABEL_LINE = re.compile(r'[^()=“”။/]{1,60}(?:\(%s |(?<= )(?:%s)\))' % (LABEL, LABEL))
SUB_ENTRY_LINE = re.compile(r'[က-အၚ-ၝဣ-ဪ][^()=“”။]{0,60} = ')
MON_LETTERS = 'ကခဂဃၚစဆဇၛညဋဌဍဎဏတထဒဓနပဖဗဘမယရလဝသဟဠၜအၝ'


class Block:
    """The decoded lines of one dictionary entry."""

    def __init__(self, page, section, kind):
        self.page, self.section, self.kind, self.lines = page, section, kind, []

    def add(self, glyphs):
        """[glyphs] is one line of (font, code)."""
        first = next((i for i, g in enumerate(glyphs) if g[1] != ' '), 0)
        if self.lines and glyphs[first][1] in MARKS and not glyphs[first][0].startswith(LATIN_FONTS):
            while self.lines[-1][-1][1] == ' ':  # A syllable was broken before its last signs.
                self.lines[-1].pop()
            self.lines[-1].extend(glyphs[first:])
        else:
            self.lines.append(list(glyphs))

    def text(self, problems=None):
        """Joins lines. The book breaks lines inside words, so a space is only added next to
        punctuation that always has one."""
        whole = ''
        for glyphs in self.lines:
            line = re.sub(r' {2,}', ' ', decode_glyphs(glyphs, problems).strip())
            if whole and line:
                before, after = whole[-1], line[0]
                if (before in '။၊”/=’' or after in '=“(/' or before == ')' and after == '‘' or
                        re.match('[A-Za-z,;]', before) and re.match('[A-Za-z]', after)):
                    whole += ' '
            whole += line
        return whole


def read_blocks(pdf, problems):
    """Yields every entry of the book, in order."""
    section, block = '', None
    for number, page in enumerate(pdf.pages(), 1):
        if number < FIRST_ENTRY_PAGE:
            continue
        for y, glyphs in page_lines(pdf.glyphs(page)):
            codes = ''.join(g[1] for g in glyphs)
            if y > HEADER_Y or y < FOOTER_Y or not codes.strip():
                continue
            if codes.strip().strip('_') == '':
                continue
            typed = [(g[0], g[1]) for g in glyphs]
            stripped = decode_glyphs(typed).strip()
            indent = len(codes) - len(codes.lstrip(' '))
            heavy = next(g for g in glyphs if g[1] != ' ')[0] == HEADWORD_FONT
            if glyphs[0][4] > HEADING_SIZE or heavy and codes.strip()[0] == '\\':
                if heavy and stripped in MON_LETTERS:
                    section = stripped  # A new letter begins.
                if heavy:
                    if block:
                        yield block
                    block = None
                    continue
            kind = None
            if indent <= 1 or indent == 2 and heavy:
                if ENTRY_LINE.match(stripped):
                    kind = 'entry'
                elif indent <= 1 and heavy and BROKEN_LABEL_LINE.match(stripped):
                    kind = 'entry'
                elif indent == 1 and SUB_ENTRY_LINE.match(stripped):
                    kind = 'sub-entry'
                elif indent == 0 and heavy:
                    kind = 'entry'
            if stripped == 'အဘိဓါန်ပြီး၏။':  # "The dictionary ends."
                break
            if kind:
                if block:
                    yield block
                block = Block(number, section, kind)
            if block is None:
                problems['text outside an entry'] += 1
                continue
            block.add(typed)
    if block:
        yield block


OPENING, CLOSING = '(“‘', {')': '(', '”': '“', '’': '‘'}


def top_level(text, start=0):
    """Positions of the characters outside quotes and parentheses. An opening mark that is never
    closed, or a closing one never opened, is a slip of the book and is ignored."""
    stack, inside = [], [False] * len(text)
    for i in range(start, len(text)):
        c = text[i]
        if c in OPENING:
            stack.append(i)
        elif c in CLOSING:
            for k in range(len(stack) - 1, -1, -1):
                if text[stack[k]] == CLOSING[c]:
                    for j in range(stack[k], i + 1):
                        inside[j] = True
                    del stack[k:]
                    break
    return [i for i in range(start, len(text)) if not inside[i]]


def split_segments(body):
    """The book puts "/" between senses and examples, always after closing punctuation."""
    parts, start = [], 0
    for i in top_level(body):
        if body[i] != '/':
            continue
        before, after = body[start:i].rstrip(), body[i + 1:i + 2]
        if not before or before[-1] in '။”’)—၊' and after in ('', ' ', '“', '(', '/') \
                or before[-1] == '။':
            parts.append(before)
            start = i + 1
    parts.append(body[start:])
    return [p.strip() for p in parts if p.strip()]


def equals_sign(segment):
    return next((i for i in top_level(segment) if segment[i] == '='), -1)


SENSE_NUMBER = re.compile(r'[၁-၉][၀-၉]*။ ?')


def parse_body(body):
    """Returns (definition parts, [(Mon example, Burmese translation or '')])."""
    meanings, examples = [], []
    for k, segment in enumerate(split_segments(body)):
        i = equals_sign(segment)
        if i < 0:
            # A quotation followed by its source, without translation, is a Mon example.
            if re.fullmatch(r'“.*”(?:\s*\([^()]*\))+[ ။]*', segment):
                examples.append((segment, ''))
            else:
                meanings.append(segment)
            continue
        left, right = segment[:i].strip(), segment[i + 1:].strip()
        if not left or not right or 'ဥပမာ' in left or SENSE_NUMBER.fullmatch(left):
            meanings.append(segment)
            continue
        number = SENSE_NUMBER.match(left)
        if k == 0 or number:
            # No "/" between a definition and its first example: cut after the last full stop.
            stops = [j for j in top_level(left, number.end() if number else 0) if left[j] == '။'
                     and left[j + 1:].strip()]
            if stops:
                meanings.append(left[:stops[-1] + 1])
                left = left[stops[-1] + 1:].strip()
            elif number:
                meanings.append(segment)
                continue
        if left.startswith('(၁၊'):  # a numbered list of the definition, with "=" in its items
            meanings.append(left + ' = ' + right)
            continue
        examples.append((left, right))
    if not meanings and not any(b for _, b in examples[1:]) and examples:
        # The only thing printed is "X = Y": it is the meaning, not an example of one.
        return [body], []
    return meanings, examples


def parse_entry(text, kind):
    """Returns (headword, labels, body) as printed, or None if the line has no headword."""
    if kind == 'sub-entry':
        head, body = text.split(' = ', 1)
        return head.strip(), [], body.strip()
    label = re.compile(r'\(\s*(%s)\s*\)' % LABEL)
    broken = re.compile(r'\((%s) |(?<= )(%s)\)' % (LABEL, LABEL))
    m = label.search(text) or broken.search(text)
    if not m:
        return None
    head, labels = text[:m.start()].strip(), []
    while m:
        labels.append(m[1] or m[2])
        rest = text[m.end():].lstrip()
        text, m = rest, label.match(rest)
    return head, labels, text.strip()


# The glyphs of "သြ" (SA + medial RA) are also those of the letter ဩ. Only these words of the book
# have the letter; everywhere else, and in Mon words unless listed under အ, it is "သြ".
LETTER_O = re.compile(
    r'(?<=ဥ)သြ(?![ါ-ှ])|(?<=အံ့)သြ|(?<=ဆော်)သြ|'
    r'သြ(?=ဘာ|ဇာ|ဇဂု|ဇ(?![ါ-ှ]|[က-အ]်)|ဃ|ဝါဒ|တ္တပ္ပ|ကာသ|ကာက|က္ကာက|ဌ|စရတိ|ကိဏ္ဏ|လမ္ဗ|သက္ကတိ|'
    r'ဒါတ|ယာဲ|ဝ်|—|ကျာ်တြဲ)')


def spell_letter_o(text):
    return LETTER_O.sub('ဩ', text)


def spell_burmese(text):
    """Also ဪ ("oh!"), which is drawn as "သြော်", outside quoted Mon words."""
    text = re.sub(r'(‘[^’]{1,40}’(?:/‘[^’]{1,40}’)* ?(?:\(|နှင့်|ရှု|လည်း|ဟု|မှ))|သြော်',
                  lambda m: m[1] or 'ဪ', text)
    return spell_letter_o(text)


def normalize_mon_script(text):
    """Same as the app's normalizeMonScript."""
    return text.replace('ၚ်', 'င်')


def mon_initial(word):
    """The consonant a Mon dictionary files [word] under; independent vowels are filed under အ."""
    for c in word:
        if c in MON_LETTERS:
            return c
        if c in 'ဣဤဥဦဧဨဩဪ':
            return 'အ'
        if c == 'ဉ':
            return 'ည'
    return ''


def clean_headword(head):
    head = re.sub(r'\s*—[၁-၉]+(?=[၊ ]|$)', '', head)  # homograph number
    return re.sub(r'\s*၊\s*', '၊ ', head).strip(' ၊')


def expand_labels(labels):
    """Returns (part of speech, category, origin)."""
    parts, origins, category = [], [], ''
    for group in labels:
        names = re.split(r'\s*[/၊]\s*', group)
        is_origin = names[0].rstrip('?') in (*ORIGINS, *OTHER_ORIGINS)
        table = ORIGINS if is_origin else PARTS_OF_SPEECH
        text = '/'.join(table.get(n.rstrip('?'), n.rstrip('?')) + '?' * n.endswith('?')
                        for n in names)
        (origins if is_origin else parts).append(text)
        first = names[0].rstrip('?')
        if not is_origin and not category:
            category = PARTS_OF_SPEECH.get(first, first if first in ('ဂဏန်း', 'ကြိယာ') else '')
    return '၊ '.join(parts), category, '၊ '.join(origins)


ALLOWED = re.compile(r'[က-၊။၌-၏ၚ-ၠၐ-ၑ0-9A-Za-z \n()“”‘’—,;:./?+=>\-]*')
# One syllable part: base (with kinzi and stacked consonants) and its signs in storage order.
SYLLABLE = (r'(?:င်္)?[က-ဪဿ၎ၚ-ၝ](?:္[က-အၚ-ၝ])*[ျၞၟ]?ြ?ွ?ှ?ၠ?်?ေ?[ိီဳဴဵ]?[ုူ]?[ါာ]?[ဲံ]*့?်?း?')
WELL_FORMED = re.compile(r'(?:%s|[၀-၉၊။၌၍၏]|—[ါ-ှၞ-ၠ]+|[0-9A-Za-z \n()“”‘’—,;:./?+=>\-])*' % SYLLABLE)


def build_entries(pdf, log):
    """[log] receives (page, reason, text) for everything left out or worth a look."""
    entries, on_page, stats = [], Counter(), Counter()
    for block in read_blocks(pdf, stats):
        on_page[block.page] += 1
        entry_id = 'p%04d-%02d' % (block.page, on_page[block.page])
        text = block.text(stats)
        parsed = parse_entry(text, block.kind)
        if not parsed:
            log.append((block.page, 'skipped: no part-of-speech label', text))
            continue
        head, labels, body = parsed
        note = re.search(r'\s*\((?=‘)[^“”]*အသံထွက်ပါ။\)$', head)  # a remark on pronunciation
        if note:
            head, body = head[:note.start()], note[0].strip() + ' ' + body
        head = clean_headword(head)
        meanings, examples = parse_body(body)
        if any(BAD in a + b for a, b in examples):
            examples = [e for e in examples if BAD not in e[0] + e[1]]
            log.append((block.page, 'example skipped: undecodable glyphs', text))
        if not head or not meanings or BAD in head + ''.join(meanings):
            log.append((block.page, 'skipped: undecodable or empty', text))
            continue
        head = re.sub('^သြ(?![ါ-ှ])', 'ဩ', head) if block.section == 'အ' else head
        head = normalize_mon_script(spell_letter_o(head))
        # Line n of the Mon examples is translated by line n of the Burmese ones. Examples the
        # book leaves untranslated come last.
        examples.sort(key=lambda e: not e[1])
        part, category, origin = expand_labels(labels)
        entry = {
            'id': entry_id,
            'monWord': head,
            'normalizedKey': normalize_mon_script(head),
            'burmeseMeaning': spell_burmese(' '.join(meanings)),
            'partOfSpeech': part,
            'exampleMon': '\n'.join(spell_letter_o(a) for a, _ in examples),
            'exampleBurmese': '\n'.join(spell_burmese(b) for _, b in examples if b),
            'category': category,
            'letter': mon_initial(head),
            'verified': False,
        }
        if origin:
            entry['notes'] = origin
        for key in ('monWord', 'burmeseMeaning', 'exampleMon', 'exampleBurmese'):
            if not ALLOWED.fullmatch(entry[key]):
                raise SystemExit('unexpected character in %s: %r' % (entry_id, entry[key]))
            if not WELL_FORMED.fullmatch(entry[key]):
                log.append((block.page, 'kept as printed: unusual spelling in ' + key, entry[key]))
        entries.append(entry)
        stats[block.kind] += 1
    return entries, stats


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('pdf')
    parser.add_argument('output')
    parser.add_argument('--log', help='write what was skipped or looks unusual (TSV)')
    args = parser.parse_args()
    log = []
    entries, stats = build_entries(Pdf(args.pdf), log)
    if len({e['id'] for e in entries}) != len(entries):
        raise SystemExit('duplicate ids')
    with open(args.output, 'w', encoding='utf-8') as f:
        # One entry per line, without other whitespace.
        f.write('[\n' + ',\n'.join(json.dumps(e, ensure_ascii=False, separators=(',', ':'))
                                   for e in entries) + '\n]\n')
    if args.log:
        with open(args.log, 'w', encoding='utf-8') as f:
            for page, reason, text in log:
                f.write('%d\t%s\t%s\n' % (page, reason, text.replace('\n', ' | ')))
    print('%d entries' % len(entries), dict(stats))
    print(dict(Counter(reason for _, reason, _ in log)))


if __name__ == '__main__':
    main()
