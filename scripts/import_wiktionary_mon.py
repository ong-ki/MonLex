#!/usr/bin/env python3
"""Import Mon–Burmese entries from my/mnw.wiktionary.org into the MonLex dictionary JSON.
Append-only: existing entries are never modified. Usage: python3 scripts/import_wiktionary_mon.py [--dry-run]
"""
import json, re, sys, time, unicodedata
import requests

DICT = "app/src/main/dictionary/mon_burmese_dictionary.json"
HOSTS = ["my.wiktionary.org", "mnw.wiktionary.org"]
UA = "MonLexImport/1.0 (offline Mon-Burmese dictionary app; open-data import; python-requests)"
DELAY = 1.5
S = requests.Session(); S.headers["User-Agent"] = UA

# Wiktionary POS heading -> app's existing POS labels
POS_MAP = {
    "နာမ်": "နာမ်", "ကြိယာ": "ကြိယာ", "နာမဝိသေသန": "နာမဝိသေသန",
    "ကြိယာဝိသေသန": "ကြိယာဝိသေသန", "နာမ်စား": "နာမ်စား", "ပစ္စည်း": "ပစ္စည်း",
    "ဂဏန်း": "ဂဏန်း", "ဂဏန်းခြေ": "ဂဏန်း", "အာမေဍိတ်": "အာမေဍိတ်", "သမ္ဗန္ဓ": "သမ္ဗန္ဓ",
    "ဝိဘတ်": "ဝိဘတ်", "တစ်ဦးဆိုင်နာမ်": "နာမ်", "ဝိသေသန": "နာမဝိသေသန",
    "Noun": "နာမ်", "Verb": "ကြိယာ", "Adjective": "နာမဝိသေသန", "Adverb": "ကြိယာဝိသေသန",
    "Pronoun": "နာမ်စား", "Particle": "ပစ္စည်း", "Numeral": "ဂဏန်း", "Number": "ဂဏန်း",
    "Interjection": "အာမေဍိတ်", "Conjunction": "သမ္ဗန္ဓ", "Postposition": "ဝိဘတ်", "Preposition": "ဝိဘတ်",
}

def norm(s):  # app's normalizeMonScript
    return unicodedata.normalize("NFC", s).replace("\u105A\u103A", "\u1004\u103A").strip()

def api(host, **p):
    p.update(action="query", format="json")
    for attempt in range(4):
        time.sleep(DELAY)
        try:
            r = S.get(f"https://{host}/w/api.php", params=p, timeout=40)
            return r.json()
        except Exception:
            time.sleep(5 * (attempt + 1))
    return {}

def mon_categories(host):
    cats, cont = [], {}
    for prefix in ("မွန် ", "Mon "):
        cont = {}
        while True:
            r = api(host, list="allcategories", acprefix=prefix, aclimit=500, **cont)
            cats += [c["*"] for c in r.get("query", {}).get("allcategories", [])]
            if "continue" not in r: break
            cont = r["continue"]
    skip = re.compile(r"template|module|links with|terms with|ကိုးကား|တမ်းပလိတ်|ခမာ|ဆင်းသက်|ဘာသာစကား|ပြင်ဆင်|reference|စာရင်း|မှ မွေးစား|ဝါစင်္ဂ|သင်္ကေတ|ခေါင်းစီး", re.I)
    return [c for c in cats if not skip.search(c)]

def members(host, cat):
    out, cont = [], {}
    while True:
        r = api(host, list="categorymembers", cmtitle="Category:" + cat, cmlimit=500, cmnamespace=0, **cont)
        out += [m["title"] for m in r.get("query", {}).get("categorymembers", [])]
        if "continue" not in r: break
        cont = r["continue"]
    return out

def contents(host, titles):
    res = {}
    for i in range(0, len(titles), 25):
        r = api(host, prop="revisions", rvprop="content", rvslots="main", titles="|".join(titles[i:i+25]))
        for p in r.get("query", {}).get("pages", {}).values():
            if "revisions" in p:
                res[p["title"]] = p["revisions"][0]["slots"]["main"]["*"]
    return res

BAD = re.compile(r"\[\[|\]\]|\{\{|\}\}|<[^>]+>|&[a-z]+;|''|\|")
MY = re.compile(r"[\u1000-\u109F]")
LATIN = re.compile(r"[A-Za-z]")
ZAWGYI = re.compile(r"[\u1060-\u1097\u1031\u103B][\u1031]|\u1039[^\u1000-\u1021]|^[\u102B-\u103E]")

def clean_wikitext(s):
    s = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", s)  # [[a|b]] -> b
    s = re.sub(r"\{\{(?:l|link|m|mention)\|[a-z-]+\|([^|}]+)[^}]*\}\}", r"\1", s)
    return re.sub(r"\s+", " ", s).strip()

def valid_mon(w):
    return bool(w) and w == w.strip() and not BAD.search(w) and not LATIN.search(w) \
        and not re.search(r"[\s:/]", w.replace(" ", "")) and all("\u1000" <= c <= "\u109F" or c == " " for c in w) \
        and not ZAWGYI.search(w) and "\u200b" not in w

def parse(title, text):
    m = re.search(r"^==\s*(?:မွန်|Mon)\s*==\s*$(.*?)(?=^==[^=]|\Z)", text, re.S | re.M)
    if not m: return []
    out, pos = [], ""
    for line in m.group(1).splitlines():
        h = re.match(r"^===+\s*([^=]+?)\s*===+\s*$", line)
        if h:
            pos = POS_MAP.get(h.group(1).strip(), pos if h.group(1).strip() in ("ရင်းမြစ်", "အသံထွက်") else "")
            continue
        d = re.match(r"^#(?![:*#])\s*(.+)$", line)
        if not d: continue
        raw = d.group(1)
        if "{{" in raw: raw = re.sub(r"\{\{(?:l|link|m)\|[a-z-]+\|([^|}]+)[^}]*\}\}", r"\1", raw)
        meaning = clean_wikitext(raw)
        if BAD.search(meaning) or LATIN.search(meaning) or not MY.search(meaning) or len(meaning) < 2: continue
        out.append((pos, meaning))
    return out

def main():
    dry = "--dry-run" in sys.argv
    raw = open(DICT, encoding="utf-8").read()
    existing = json.loads(raw)
    seen = {norm(e["monWord"]) for e in existing} | {norm(e["normalizedKey"]) for e in existing}
    letters = {e["letter"] for e in existing if e["letter"]}
    new, rej = [], {"dup": 0, "invalid_word": 0, "no_def": 0}
    titles = {}
    for host in HOSTS:
        for cat in mon_categories(host):
            for t in members(host, cat): titles.setdefault((host, t), None)
        print(host, "candidate pages so far:", len(titles), file=sys.stderr)
    by_host = {}
    for host, t in titles: by_host.setdefault(host, []).append(t)
    n = 0
    for host, ts in by_host.items():
        for title, text in sorted(contents(host, ts).items()):
            word = unicodedata.normalize("NFC", title).strip()
            if not valid_mon(word): rej["invalid_word"] += 1; continue
            defs = parse(title, text)
            if not defs: rej["no_def"] += 1; continue
            key = norm(word)
            if key in seen: rej["dup"] += 1; continue
            seen.add(key)
            letter = key[0]
            if letter not in letters: rej["invalid_word"] += 1; continue
            # group senses by POS into one entry per POS
            grouped = {}
            for pos, m in defs: grouped.setdefault(pos, []).append(m)
            for i, (pos, ms) in enumerate(grouped.items(), 1):
                n += 1
                meaning = ms[0] if len(ms) == 1 else " ".join(f"{k}။ {x}" for k, x in enumerate(ms, 1))
                new.append({"id": f"wikt-{n:05d}", "monWord": key, "normalizedKey": key, "burmeseMeaning": norm(meaning),
                            "partOfSpeech": pos, "exampleMon": "", "exampleBurmese": "", "category": pos,
                            "letter": letter, "verified": False, "notes": f"Source: {host} (CC BY-SA)"})
    print(f"existing={len(existing)} new={len(new)} rejected={rej}", file=sys.stderr)
    if dry or not new: return
    body = raw.rstrip()
    assert body.endswith("]")
    add = ",\r\n".join(json.dumps(e, ensure_ascii=False, separators=(",", ":")) for e in new)
    with open(DICT, "w", encoding="utf-8", newline="") as f:
        f.write(body[:-1].rstrip() + ",\r\n" + add + "\r\n]\r\n")

if __name__ == "__main__":
    main()
