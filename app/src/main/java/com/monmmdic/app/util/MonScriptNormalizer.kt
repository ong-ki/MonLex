package com.monmmdic.app.util

/**
 * Classifies the script profile of a user search query so the dictionary search engine
 * can prioritize Mon headwords, Burmese glosses, or general text matching appropriately.
 */
enum class QueryScript {
    /** Empty string or contains only whitespace / zero-width characters. */
    EMPTY,

    /** Contains codepoints uniquely used in Unicode Mon orthography (`\u105A`..`\u1060`, `\u1033`..`\u1035`). */
    MON_SPECIFIC,

    /** Contains Myanmar Unicode block codepoints (`\u1000`..`\u109F`) shared between Mon and Burmese. */
    MYANMAR_SHARED,

    /** Contains non-Myanmar characters (e.g., Latin/ASCII digits or punctuation). */
    OTHER
}

/**
 * Deterministically normalizes `Mon - Mon Anonta` keyboard final-nasal sequences to canonical
 * Unicode Mon orthography without altering valid initial `ၚ` (`\u105A`) or subjoined `္ၚ` (`\u1039\u105A`).
 *
 * The only rewrite is `\u105A\u103A` (`ၚ်`, MYANMAR LETTER MON NGA + MYANMAR SIGN ASAT)
 * -> `\u1004\u103A` (`င်`). No other letter, including the unrelated `ၔ` (`\u1054`), is touched.
 */
fun normalizeMonScript(text: String): String = MonScriptNormalizer.normalizeMonScript(text)

/**
 * Offline, zero-dependency Unicode normalizer and script analyzer for Mon–Burmese text.
 *
 * ### Linguistic Background
 * In canonical Unicode Mon script:
 * - `ၚ` (`\u105A`, MYANMAR LETTER MON NGA) appears at syllable initials (e.g. `ၚဲ`, `ၚုဲ`, `ၚေက်`, `ၚုဟ်`, `ၚိတ်`, `ၚာံ`)
 *   and in stacked consonant conjuncts (`္ၚ` `\u1039\u105A`, e.g. `သ္ၚိ`, `တ္ၚဲ`, `မ္ၚဵုရအဴ`, `လ္ၚီ`).
 * - Syllable-final velar nasal is canonically encoded with standard `င်` (`\u1004\u103A`,
 *   MYANMAR LETTER NGA + MYANMAR SIGN ASAT), e.g. `ဍုင်`, `ပုင်`, `သုင်`, `ကၠုင်`, `တင်ဂုဏ်ရအဴ`.
 *
 * Because popular third-party keyboards such as `Mon - Mon Anonta` frequently emit `ၚ်` (`\u105A\u103A`)
 * for final nasals, [normalizeMonScript] and [normalizeForSearch] bridge both input representations seamlessly.
 */
object MonScriptNormalizer {

    const val MON_NGA: Char = '\u105A'
    const val MYANMAR_NGA: Char = '\u1004'
    const val MYANMAR_ASAT: Char = '\u103A'
    const val MYANMAR_VIRAMA: Char = '\u1039'

    const val ANONTA_FINAL_NASAL: String = "\u105A\u103A"
    const val CANONICAL_FINAL_NASAL: String = "\u1004\u103A"

    private const val DOT_BELOW: Char = '\u1037'

    /** Vowel signs that keyboards may type before the asat of the same syllable. */
    private const val VOWELS_AFTER_ASAT = "\u1031\u102D\u102E\u1032\u1033\u1034\u1035\u102F\u1030\u1036"

    private const val ZWSP: Char = '\u200B'
    private const val ZWNJ: Char = '\u200C'
    private const val ZWJ: Char = '\u200D'
    private const val BOM: Char = '\uFEFF'

    /**
     * Converts `Mon - Mon Anonta` final nasal `ၚ်` (`\u105A\u103A`)
     * (including kinzi `ၚ်္` `\u105A\u103A\u1039` -> `င်္` `\u1004\u103A\u1039`) to canonical `င်` (`\u1004\u103A`),
     * leaving initial `ၚ` (`\u105A`, including vowel+asat syllables like `ၚာ်` `\u105A\u102C\u103A`),
     * and stacked `္ၚ` (`\u1039\u105A`) completely intact.
     */
    fun normalizeMonScript(text: String): String {
        if (!text.contains(MON_NGA)) return text
        return text.replace(ANONTA_FINAL_NASAL, CANONICAL_FINAL_NASAL)
    }

    /**
     * Normalizes arbitrary user input or dictionary headwords for deterministic search indexing:
     * 1. Strips zero-width characters (`\u200B`, `\u200C`, `\u200D`, `\uFEFF`).
     * 2. Applies [normalizeMonScript] (`\u105A\u103A` -> `\u1004\u103A`).
     * 3. Collapses consecutive whitespace into a single ASCII space and trims leading/trailing whitespace.
     * 4. Lowercases ASCII letters (`A`..`Z` -> `a`..`z`) in a locale-independent manner.
     * 5. Gives signs that look the same in either typed order one order ([orderAsat]).
     *
     * Returns [text] itself if it is already normalized, so the keys of the dictionary share its strings.
     */
    fun normalizeForSearch(text: String): String {
        if (text.isEmpty()) return ""
        if (isNormalized(text)) return text

        val stripped = stripZeroWidthChars(text)
        if (stripped.isEmpty()) return ""

        val scriptNormalized = normalizeMonScript(stripped)

        val sb = StringBuilder(scriptNormalized.length)
        var pendingSpace = false
        var mayNeedOrderAsat = false
        for (i in 0 until scriptNormalized.length) {
            val ch = scriptNormalized[i]
            if (ch.isWhitespace()) {
                if (sb.isNotEmpty()) {
                    pendingSpace = true
                }
            } else {
                if (pendingSpace) {
                    sb.append(' ')
                    pendingSpace = false
                }
                val lowered = if (ch in 'A'..'Z') (ch.code + 32).toChar() else ch
                if (!mayNeedOrderAsat && sb.isNotEmpty()) {
                    val prev = sb[sb.length - 1]
                    if ((lowered == DOT_BELOW && prev == MYANMAR_ASAT) ||
                        (lowered == MYANMAR_ASAT && prev in VOWELS_AFTER_ASAT)
                    ) {
                        mayNeedOrderAsat = true
                    }
                }
                sb.append(lowered)
            }
        }
        val normalized = if (mayNeedOrderAsat) orderAsat(sb) else sb
        return if (normalized.contentEquals(text)) text else normalized.toString()
    }

    /**
     * `true` if none of the steps of [normalizeForSearch] can apply, as for nearly all text of the
     * dictionary. Saves copying it. May be `false` for text that turns out to be normalized.
     */
    private fun isNormalized(text: String): Boolean {
        var previous = ' ' // So a leading space is found like a double one
        for (ch in text) {
            when {
                ch == ' ' -> if (previous == ' ') return false
                ch == MYANMAR_ASAT -> if (previous == MON_NGA || previous in VOWELS_AFTER_ASAT) return false
                ch == DOT_BELOW -> if (previous == MYANMAR_ASAT) return false
                ch in 'A'..'Z' || ch.isWhitespace() || isZeroWidthChar(ch) -> return false
            }
            previous = ch
        }
        return previous != ' '
    }

    /**
     * Puts asat before the vowel signs of its consonant (`ကှေ်` -> `ကှ်ေ`, `ကျွနု်ပ်` -> `ကျွန်ုပ်`) and
     * after a dot below (`့်`), the order the dictionary is stored in. `ော်` and `ၚ` are left alone.
     */
    private fun orderAsat(text: StringBuilder): StringBuilder {
        for (i in 1 until text.length) {
            if (text[i] == DOT_BELOW && text[i - 1] == MYANMAR_ASAT) {
                text.setCharAt(i - 1, DOT_BELOW)
                text.setCharAt(i, MYANMAR_ASAT)
            } else if (text[i] == MYANMAR_ASAT) {
                var start = i
                while (start > 0 && text[start - 1] in VOWELS_AFTER_ASAT) start--
                if (start in 1 until i && text[start - 1] != MON_NGA) {
                    text.deleteCharAt(i).insert(start, MYANMAR_ASAT)
                }
            }
        }
        return text
    }

    /**
     * Returns `true` if [text] contains `Mon - Mon Anonta` final nasal `ၚ်` (`\u105A\u103A`).
     */
    fun containsAnontaNasal(text: String): Boolean {
        return text.contains(ANONTA_FINAL_NASAL)
    }

    /**
     * Detects whether [text] is empty, contains Mon-specific Unicode characters
     * (`\u105A`..`\u1060`, `\u1033`..`\u1035`), shared Myanmar script (`\u1000`..`\u109F`),
     * or other scripts.
     */
    fun detectQueryScript(text: String): QueryScript {
        if (text.isEmpty()) return QueryScript.EMPTY

        var hasVisibleChar = false
        var hasMyanmarShared = false

        for (ch in text) {
            if (ch.isWhitespace() || isZeroWidthChar(ch)) {
                continue
            }
            hasVisibleChar = true
            if (isMonSpecificChar(ch)) {
                return QueryScript.MON_SPECIFIC
            }
            if (ch in '\u1000'..'\u109F') {
                hasMyanmarShared = true
            }
        }

        if (!hasVisibleChar) return QueryScript.EMPTY
        return if (hasMyanmarShared) QueryScript.MYANMAR_SHARED else QueryScript.OTHER
    }

    /**
     * Returns `true` if [ch] belongs to Mon-specific extensions in the Myanmar Unicode block:
     * - `\u105A`..`\u1060` (`ၚ`, `ၛ`, `ၜ`, `ၝ`, `ၞ`, `ၟ`, `ၠ`)
     * - `\u1033`..`\u1035` (`ဳ`, `ဴ`, `ဵ`)
     */
    fun isMonSpecificChar(ch: Char): Boolean {
        return ch in '\u105A'..'\u1060' || ch in '\u1033'..'\u1035'
    }

    private fun isZeroWidthChar(ch: Char): Boolean {
        return ch == ZWSP || ch == ZWNJ || ch == ZWJ || ch == BOM
    }

    private fun stripZeroWidthChars(text: String): String {
        var hasZeroWidth = false
        for (ch in text) {
            if (isZeroWidthChar(ch)) {
                hasZeroWidth = true
                break
            }
        }
        if (!hasZeroWidth) return text

        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (!isZeroWidthChar(ch)) {
                sb.append(ch)
            }
        }
        return sb.toString()
    }
}
