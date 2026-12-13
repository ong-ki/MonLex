package com.monmmdic.app.data

import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.util.MonScriptNormalizer
import java.security.MessageDigest

/** What the user typed in the Add word form. Only the first two are required. */
data class NewWord(
    val monWord: String,
    val burmeseMeaning: String,
    /** As the dictionary writes it (`နာမ်`), or empty. */
    val partOfSpeech: String = "",
    val exampleMon: String = "",
    val exampleBurmese: String = ""
)

sealed interface AddWordResult {
    data class Added(val entry: MonEntry) : AddWordResult

    /** The Mon word or the meaning has no letters. */
    data object Incomplete : AddWordResult

    /** The dictionary already has this Mon word with this meaning. */
    data object Duplicate : AddWordResult
}

/** Turns user input into entries that behave like the bundled ones. */
object CustomEntries {
    private const val ID_PREFIX = "user_"
    private val WHITESPACE = Regex("\\s+")

    /** Checks [word] against [existingEntries]. The same word with another meaning is allowed. */
    fun create(word: NewWord, existingEntries: List<MonEntry>): AddWordResult {
        val monWord = MonScriptNormalizer.normalizeMonScript(word.monWord.replace(WHITESPACE, " ").trim())
        val normalizedKey = MonScriptNormalizer.normalizeForSearch(monWord)
        val partOfSpeech = word.partOfSpeech.trim()
        val draft = MonEntry(
            id = "",
            monWord = monWord,
            normalizedKey = normalizedKey,
            burmeseMeaning = word.burmeseMeaning.replace(WHITESPACE, " ").trim(),
            partOfSpeech = partOfSpeech,
            exampleMon = MonScriptNormalizer.normalizeMonScript(word.exampleMon.trim()),
            exampleBurmese = word.exampleBurmese.trim(),
            category = partOfSpeech,
            // Independent vowels are filed under အ, as in the bundled entries.
            letter = normalizedKey.take(1).let { if (it in "ဣ".."ဪ") "အ" else it }
        )
        if (normalizedKey.isEmpty() || draft.searchKeys.synonyms.isEmpty()) return AddWordResult.Incomplete

        val key = identityKey(draft)
        val isDuplicate = existingEntries.any {
            it.searchKeys.mon == draft.searchKeys.mon && identityKey(it) == key
        }
        return if (isDuplicate) {
            AddWordResult.Duplicate
        } else {
            AddWordResult.Added(draft.copy(id = ID_PREFIX + shortHash(key)))
        }
    }

    /** Word plus synonyms, so spacing around `၊` or a `ၚ်` spelling does not hide a duplicate. */
    private fun identityKey(entry: MonEntry): String =
        entry.searchKeys.mon + "\u0000" + entry.searchKeys.synonyms.joinToString("၊")

    private fun shortHash(key: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
}
