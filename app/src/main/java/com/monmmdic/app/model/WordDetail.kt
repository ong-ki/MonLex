package com.monmmdic.app.model

import com.monmmdic.app.util.MonScriptNormalizer

/** English names for the parts of speech the dictionary prints in Burmese. */
object PartOfSpeech {
    private val NAMES = mapOf(
        "နာမ်" to "Noun",
        "ကြိယာ" to "Verb",
        "နာမဝိသေသန" to "Adjective",
        "ကြိယာဝိသေသန" to "Adverb",
        "နာမ်စား" to "Pronoun",
        "ပစ္စည်း" to "Particle",
        "ဝိဘတ်" to "Case marker",
        "သမ္ဗန္ဓ" to "Conjunction",
        "ဂဏန်း" to "Number",
        "အာမေဍိတ်" to "Interjection",
        "ကြိရှေ့ဆက်" to "Verb prefix",
        "ကြိနောက်ဆက်" to "Verb suffix"
    )

    /** Offered when adding a word, as the dictionary writes them. */
    val CHOICES: List<String> = NAMES.keys.filterNot { it.startsWith("ကြိ") && it.endsWith("ဆက်") }

    /** The book's abbreviations, as printed inside a meaning: `... (ကြိ) ...`. */
    internal val ABBREVIATIONS = mapOf(
        "န" to "နာမ်",
        "ကြိ" to "ကြိယာ",
        "နဝိ" to "နာမဝိသေသန",
        "ကြိဝိ" to "ကြိယာဝိသေသန",
        "နစ" to "နာမ်စား",
        "စည်း" to "ပစ္စည်း",
        "ဝိ" to "ဝိဘတ်",
        "သဗဓ" to "သမ္ဗန္ဓ",
        "ကြိရှေ့ဆက်" to "ကြိရှေ့ဆက်",
        "ကြိနောက်ဆက်" to "ကြိနောက်ဆက်"
    )

    /** `ကြိယာ/နာမဝိသေသန` -> `Verb / Adjective`. Anything unknown is kept as written. */
    fun label(raw: String): String {
        if (raw.isEmpty()) return ""
        NAMES[raw]?.let { return it }
        return raw.split('/', '၊')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { NAMES[it] ?: it }
            .distinct()
            .joinToString(" / ")
    }
}

/** A Mon example and its Burmese translation; either may be empty. */
data class ExamplePair(val mon: String, val burmese: String)

/** Everything the dictionary says about a headword as one part of speech. */
data class WordSection(
    val label: String,
    val definitions: List<String>,
    val examples: List<ExamplePair>,
    /** Word origin as printed, such as `ပါဠိဝေါဟာရ`. */
    val origins: List<String>
)

/** Arranges existing entries for the detail screen. Nothing here adds words or meanings. */
object WordDetail {
    private const val MAX_RELATED = 10

    private val INLINE_PART_OF_SPEECH = Regex(
        "(?<=[။)”])(?<![၀-၉]။) \\((" + PartOfSpeech.ABBREVIATIONS.keys.joinToString("|") + ")\\) (?=\\S)"
    )
    private val SENSE_NUMBER = Regex("(?:^|[။)”/] )([၁-၉][၀-၉]*)။")
    private val LEADING_SENSE_NUMBER = Regex("^[၁-၉][၀-၉]*။\\s*")
    private val QUOTED_WORD = Regex("‘([^‘’]+)’")

    /** Entries spelled like [entry], including itself, in dictionary order. */
    fun homographs(entry: MonEntry, allEntries: List<MonEntry>): List<MonEntry> {
        val same = allEntries.filter { it.normalizedKey == entry.normalizedKey }
        return if (same.any { it.id == entry.id }) same else listOf(entry)
    }

    /** One section per part of speech. Within a section, the [opened] entry comes first. */
    fun sections(opened: MonEntry, homographs: List<MonEntry>): List<WordSection> {
        val parts = homographs.flatMap { entry ->
            splitByPartOfSpeech(entry).map { (label, meaning) -> Triple(label, entry, meaning) }
        }
        return parts.groupBy { it.first }.map { (label, group) ->
            val ordered = group.sortedByDescending { it.second.id == opened.id } // Stable sort
            val entries = ordered.map { it.second }.distinctBy { it.id }
            WordSection(
                label = label,
                definitions = ordered.flatMap { definitions(it.third) },
                examples = entries.flatMap { examples(it) },
                origins = entries.map { it.notes.trim() }.filter { it.length > 2 }.distinct()
            )
        }
    }

    /**
     * `အာသာ။ (ကြိ) အာသာဖြစ်သည်။` is a noun and a verb. Left whole if a sense number continues
     * across the mark, because it is then unclear which senses the mark covers.
     */
    private fun splitByPartOfSpeech(entry: MonEntry): List<Pair<String, String>> {
        val ownLabel = PartOfSpeech.label(entry.partOfSpeech.ifBlank { entry.category })
        val whole = listOf(ownLabel to entry.burmeseMeaning)
        val marks = INLINE_PART_OF_SPEECH.findAll(entry.burmeseMeaning).toList()
        if (marks.isEmpty()) return whole

        val result = mutableListOf(ownLabel to entry.burmeseMeaning.substring(0, marks.first().range.first))
        marks.forEachIndexed { index, mark ->
            val end = marks.getOrNull(index + 1)?.range?.first ?: entry.burmeseMeaning.length
            val text = entry.burmeseMeaning.substring(mark.range.last + 1, end)
            val firstNumber = SENSE_NUMBER.find(text)?.groupValues?.get(1)
            if (firstNumber != null && firstNumber != "၁") return whole
            result += PartOfSpeech.label(PartOfSpeech.ABBREVIATIONS.getValue(mark.groupValues[1])) to text
        }
        return result
    }

    /** The numbered senses of [meaning] without their numbers, or the whole text if unnumbered. */
    private fun definitions(meaning: String): List<String> {
        val senses = mutableListOf<String>()
        var remark = ""
        for (line in splitSenses(meaning)) {
            val text = line.trim()
            if (senses.isEmpty() && remark.isEmpty() && text.startsWith("(") && text.indexOf(')') == text.lastIndex) {
                remark = "$text " // Applies to the senses after it
            } else {
                senses += remark + text.replace(LEADING_SENSE_NUMBER, "")
                remark = ""
            }
        }
        if (remark.isNotEmpty()) senses += remark.trim()
        return senses.filter { it.isNotBlank() }
    }

    private fun splitSenses(meaning: String): List<String> = MonEntry.breakSenses(meaning).split('\n')

    private fun examples(entry: MonEntry): List<ExamplePair> {
        val mon = entry.exampleMon.lines().filter { it.isNotBlank() }
        val burmese = entry.exampleBurmese.lines().filter { it.isNotBlank() }
        return List(maxOf(mon.size, burmese.size)) { i ->
            ExamplePair(mon.getOrElse(i) { "" }, burmese.getOrElse(i) { "" })
        }
    }

    /**
     * Words the book refers to from [homographs] (`‘X’ ရှု။`), then words of the same part of
     * speech that share a Burmese meaning, most shared meanings first.
     */
    fun relatedWords(homographs: List<MonEntry>, allEntries: List<MonEntry>): List<MonEntry> {
        val ownKeys = homographs.mapTo(HashSet()) { it.normalizedKey }
        val references = HashSet<String>()
        val categoriesByMeaning = HashMap<String, MutableSet<String>>()
        for (entry in homographs) {
            for (term in entry.searchKeys.synonyms) {
                if ("ရှု" in term || "အတူတူ" in term) {
                    QUOTED_WORD.findAll(term).mapTo(references) {
                        MonScriptNormalizer.normalizeForSearch(it.groupValues[1])
                    }
                }
            }
            for (term in entry.searchKeys.burmeseTerms) {
                if (isPlainMeaning(term)) categoriesByMeaning.getOrPut(term) { HashSet() }.add(entry.category)
            }
        }
        if (references.isEmpty() && categoriesByMeaning.isEmpty()) return emptyList()

        val scored = ArrayList<Pair<MonEntry, Int>>()
        for (other in allEntries) {
            if (other.normalizedKey in ownKeys) continue
            val shared = other.searchKeys.burmeseTerms.count { term ->
                categoriesByMeaning[term]?.contains(other.category) == true
            }
            val isReferenced = references.isNotEmpty() && other.searchKeys.monTerms.any { it in references }
            val score = shared + if (isReferenced) REFERENCE_SCORE else 0
            if (score > 0) scored += other to score
        }
        return scored.sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.normalizedKey }
            .take(MAX_RELATED)
    }

    private const val REFERENCE_SCORE = 1000

    /** Excludes remarks, cross-references and single letters, which say nothing about meaning. */
    private fun isPlainMeaning(term: String): Boolean =
        term.length >= 2 && term.none { it in "(‘’“”—" } && "ရှု" !in term
}
