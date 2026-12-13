package com.monmmdic.app.data

import com.monmmdic.app.model.MonEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uses headwords already in the bundled dictionary. */
class CustomEntriesTest {

    private fun add(word: NewWord, existing: List<MonEntry> = emptyList()): MonEntry =
        (CustomEntries.create(word, existing) as AddWordResult.Added).entry

    @Test
    fun entry_isNormalizedAndTrimmed() {
        val entry = add(NewWord("  ဍုၚ် ", " မြို့၊\n ပြည် ", "နာမ်", " ဍုၚ်မန် ", " မွန်ပြည် "))
        assertEquals("ဍုင်", entry.monWord)
        assertEquals("မြို့၊ ပြည်", entry.burmeseMeaning)
        assertEquals("ဍုင်မန်", entry.exampleMon)
        assertEquals("မွန်ပြည်", entry.exampleBurmese)
        assertEquals("နာမ်", entry.category)
        assertEquals("ဍ", entry.letter)
        assertFalse(entry.verified)
    }

    @Test
    fun initialMonNga_isKept() {
        assertEquals("ၚုဟ်", add(NewWord("ၚုဟ်", "တန်ဖိုး")).monWord)
    }

    @Test
    fun independentVowel_isFiledUnderA() {
        assertEquals("အ", add(NewWord("ဥပစာ", "အိမ်")).letter)
    }

    @Test
    fun missingWordOrMeaning_isIncomplete() {
        assertEquals(AddWordResult.Incomplete, CustomEntries.create(NewWord(" ", "အိမ်"), emptyList()))
        assertEquals(AddWordResult.Incomplete, CustomEntries.create(NewWord("သ္ၚိ", "  "), emptyList()))
        assertEquals(AddWordResult.Incomplete, CustomEntries.create(NewWord("သ္ၚိ", "။"), emptyList()))
    }

    @Test
    fun sameWordAndMeaning_isDuplicate_evenInAnotherSpelling() {
        val town = add(NewWord("ဍုင်", "မြို့၊ပြည်"))
        val again = NewWord("ဍုၚ်", "မြို့၊ ပြည်")
        assertEquals(AddWordResult.Duplicate, CustomEntries.create(again, listOf(town)))
    }

    @Test
    fun sameWordWithAnotherMeaning_isAllowedWithItsOwnId() {
        val town = add(NewWord("ဍုင်", "မြို့"))
        val country = add(NewWord("ဍုင်", "နိုင်ငံ"), listOf(town))
        assertTrue(town.id != country.id)
    }

    @Test
    fun addedWord_isFoundInEveryDirection() {
        val entry = add(NewWord("ဍုင်", "မြို့၊ ပြည်", "နာမ်"))
        fun ids(query: String, direction: SearchDirection, category: String? = null) =
            DictionaryRepository.searchAndFilter(listOf(entry), query, category, null, direction).map { it.id }

        assertEquals(listOf(entry.id), ids("ပြည်", SearchDirection.BURMESE_TO_MON))
        assertEquals(listOf(entry.id), ids("ဍုၚ်", SearchDirection.MON_TO_BURMESE))
        assertEquals(listOf(entry.id), ids("မြို့", SearchDirection.BOTH, "နာမ်"))
    }
}
