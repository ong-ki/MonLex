package com.monmmdic.app.model

import com.monmmdic.app.util.MonScriptNormalizer
import com.monmmdic.app.util.MonVowels

/**
 * Immutable domain model representing a single offline Mon–Burmese dictionary entry.
 *
 * Canonical Mon orthography rules enforced across entries:
 * - Initial and subjoined Mon Nga use `ၚ` (`\u105A`) / `္ၚ` (`\u1039\u105A`).
 * - Syllable-final nasal uses `င်` (`\u1004\u103A`).
 * - [normalizedKey] matches `MonScriptNormalizer.normalizeForSearch(monWord)`.
 *
 * [verified] is `true` only for entries a knowledgeable reviewer has confirmed; it defaults to `false`.
 */
data class MonEntry(
    val id: String,
    val monWord: String,
    val normalizedKey: String,
    val burmeseMeaning: String,
    val partOfSpeech: String,
    val exampleMon: String,
    val exampleBurmese: String,
    val category: String,
    val letter: String,
    val notes: String = "",
    val verified: Boolean = false
) {
    /** Normalized search keys, computed once per instance so typing never re-normalizes the dictionary. */
    internal val searchKeys: EntrySearchKeys by lazy(LazyThreadSafetyMode.PUBLICATION) {
        EntrySearchKeys(this)
    }

    /** [burmeseMeaning] for display, with each numbered sense (`၂။ ...`) on its own line. */
    fun meaningBySense(): String = breakSenses(burmeseMeaning)

    internal companion object {
        fun breakSenses(meaning: String): String {
            if (!mayHaveSenseBreak(meaning)) return meaning
            return meaning.replace(SENSE_BREAK, "\n")
        }

        private fun mayHaveSenseBreak(meaning: String): Boolean {
            for (i in 1 until meaning.length - 1) {
                if (meaning[i] == ' ' && meaning[i + 1] in '၁'..'၉') {
                    val prev = meaning[i - 1]
                    if (prev == '။' || prev == ')' || prev == '”' || prev == '/') return true
                }
            }
            return false
        }

        /** The space before a sense number that follows the end of the previous sense. */
        private val SENSE_BREAK = Regex("(?<=[။)”/]) (?=[၁-၉][၀-၉]*။)")
    }
}

/** Precomputed, normalized text of one [MonEntry]. Not part of the entry's equality. */
internal class EntrySearchKeys(private val entry: MonEntry) {
    val mon: String =
        MonScriptNormalizer.normalizeForSearch(entry.normalizedKey.ifEmpty { entry.monWord })

    /**
     * Each spelling of a headword such as `အကာသ၊ အာကာသ`, also without a parenthesized remark and
     * without the comma that only marks a syllable boundary (`ပ,အဇ`, written `ပအဇ` in sentences).
     */
    val monTerms: List<String> = withBareTerms(splitTerms(mon, MON_DELIMITERS)).let { terms ->
        if (terms.none { ',' in it }) terms else (terms + terms.map { it.replace(",", "") }).distinct()
    }

    val burmese: String = MonScriptNormalizer.normalizeForSearch(entry.burmeseMeaning)

    /** Each synonym of the Burmese meaning, as written (including any parenthesized remark). */
    val synonyms: List<String> = splitTerms(burmese, BURMESE_DELIMITERS)

    /** [synonyms] plus, for `ငါး (၅)`-style or quoted synonyms, the same words stripped of remarks/quotes. */
    val burmeseTerms: List<String> = withBareTerms(synonyms, stripQuotesAndOuterParens = true)

    /** Fast-gating metadata precomputed once so searches skip redundant string checks. */
    val simpleMon: Boolean = monTerms.size == 1 && monTerms[0] === mon
    val hasDetachedMonTerm: Boolean = !simpleMon && anyNotIn(monTerms, mon)
    val simpleBurmese: Boolean = burmeseTerms.size == 1 && burmeseTerms[0] === burmese
    val hasDetachedBurmeseTerm: Boolean = !simpleBurmese && anyNotIn(burmeseTerms, burmese)
    val singleBareBurmeseTerm: String? =
        if (synonyms.size == 1) normalizeBurmeseTerm(synonyms[0]) else null

    @Volatile
    private var _vowels: Set<String>? = null

    /** Vowels of the first syllable, of every spelling; see [MonVowels]. */
    val vowels: Set<String>
        get() = _vowels ?: computeVowels().also { _vowels = it }

    private fun computeVowels(): Set<String> {
        val result = LinkedHashSet<String>(2)
        for (i in 0 until monTerms.size) {
            result.addAll(MonVowels.ofFirstSyllable(monTerms[i]))
        }
        return result
    }

    @Volatile
    private var _exampleMon: String? = if (entry.exampleMon.isEmpty()) "" else null

    @Volatile
    private var _exampleBurmese: String? = if (entry.exampleBurmese.isEmpty()) "" else null

    // Only searched as a last resort, so computed after the dictionary is on screen.
    val exampleMon: String
        get() = _exampleMon ?: MonScriptNormalizer.normalizeForSearch(entry.exampleMon).also { _exampleMon = it }

    val exampleBurmese: String
        get() = _exampleBurmese ?: MonScriptNormalizer.normalizeForSearch(entry.exampleBurmese).also { _exampleBurmese = it }

    internal companion object {
        const val FULL_STOP = '။'
        const val MON_DELIMITERS = "၊။/"
        const val BURMESE_DELIMITERS = "၊။/,;"
        private const val OUTER_TRIM_CHARS = " \t\n\r။၊‘’“”'\"()"

        private fun isDigit(ch: Char): Boolean = ch in '၀'..'၉' || ch in '0'..'9'

        /**
         * Strips trailing sense-number digits right before `။`, e.g. `ယောက်ျားလေး 2` -> `ယောက်ျားလေး`.
         */
        private fun stripTrailingSenseNumber(part: String): String {
            var end = part.length
            while (end > 0 && isDigit(part[end - 1])) end--
            if (end < part.length && end > 0 && part[end - 1] == ' ') {
                return part.substring(0, end).trimEnd()
            }
            return part
        }

        /**
         * Splits on [delimiters], but not inside a closed `( ... )` remark.
         * The number of a sense (`၁။`, `1။`) is not a term.
         */
        fun splitTerms(text: String, delimiters: String): List<String> {
            if (text.none { it in delimiters }) return if (text.isEmpty()) emptyList() else listOf(text)

            val parts = ArrayList<String>(4)
            var start = 0
            var i = 0
            while (i <= text.length) {
                val ch = if (i < text.length) text[i] else null
                if (ch == '(') {
                    val close = text.indexOf(')', i)
                    if (close > i) i = close
                } else if (ch == null || ch in delimiters) {
                    val rawPart = text.substring(start, i).trim()
                    val isSenseNumber = ch == FULL_STOP && rawPart.isNotEmpty() && rawPart.all(::isDigit)
                    if (rawPart.isNotEmpty() && !isSenseNumber) {
                        val cleaned = if (ch == FULL_STOP) stripTrailingSenseNumber(rawPart) else rawPart
                        if (cleaned.isNotEmpty()) parts.add(cleaned)
                    }
                    start = i + 1
                }
                i++
            }
            return parts
        }

        private fun anyNotIn(terms: List<String>, fullText: String): Boolean {
            for (i in 0 until terms.size) {
                if (terms[i] !in fullText) return true
            }
            return false
        }

        fun withBareTerms(terms: List<String>, stripQuotesAndOuterParens: Boolean = false): List<String> {
            var needsBare = false
            for (i in 0 until terms.size) {
                val term = terms[i]
                if ('(' in term ||
                    (stripQuotesAndOuterParens && term.isNotEmpty() &&
                        (term[0] in OUTER_TRIM_CHARS || term[term.lastIndex] in OUTER_TRIM_CHARS))
                ) {
                    needsBare = true
                    break
                }
            }
            if (!needsBare) return terms

            val result = ArrayList<String>(terms.size)
            for (i in 0 until terms.size) {
                val term = terms[i]
                result.add(term)
                val bare = if (stripQuotesAndOuterParens) normalizeBurmeseTerm(term) else withoutRemarks(term)
                if (bare.isNotEmpty() && bare != term && bare !in result) {
                    result.add(bare)
                }
            }
            return result
        }

        /**
         * Normalizes a Burmese definition term for exact-match detection by stripping
         * parenthesized remarks (or unwrapping an all-parenthesized term), surrounding quotes,
         * and Myanmar/ASCII punctuation (`။`, `၊`, `(`, `)`).
         */
        fun normalizeBurmeseTerm(term: String): String {
            if (term.isEmpty()) return ""
            if ('(' !in term && term[0] !in OUTER_TRIM_CHARS && term[term.lastIndex] !in OUTER_TRIM_CHARS) {
                return term
            }
            val without = withoutRemarks(term)
            val base = without.ifEmpty { term }
            return base.trim { it in OUTER_TRIM_CHARS }
        }

        /** `(ဆံပင်) တွန့်သော` -> `တွန့်သော`; an unclosed remark runs to the end. */
        fun withoutRemarks(term: String): String {
            if ('(' !in term) return term
            val bare = StringBuilder(term.length)
            var i = 0
            while (i < term.length) {
                val close = if (term[i] == '(') term.indexOf(')', i).let { if (it < 0) term.length else it } else -1
                if (close >= 0) {
                    i = close
                } else if (term[i] != ' ' || !bare.endsWith(' ')) {
                    bare.append(term[i])
                }
                i++
            }
            return bare.trim().toString()
        }
    }
}
