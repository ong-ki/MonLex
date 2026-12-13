package com.monmmdic.app.model

import com.monmmdic.app.data.DictionaryRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs on the bundled dictionary, so expectations are real entries. */
class WordDetailTest {

    private val entries = ALL_ENTRIES
    private fun entry(id: String) = entries.first { it.id == id }
    private fun sections(id: String): List<WordSection> =
        entry(id).let { WordDetail.sections(it, WordDetail.homographs(it, entries)) }

    @Test
    fun partOfSpeech_isTranslated_andUnknownKept() {
        assertEquals("Noun", PartOfSpeech.label("နာမ်"))
        assertEquals("Verb / Adjective", PartOfSpeech.label("ကြိယာ/နာမဝိသေသန"))
        assertEquals("phrase", PartOfSpeech.label("phrase"))
        assertEquals("", PartOfSpeech.label(""))
    }

    @Test
    fun inlinePartOfSpeech_becomesItsOwnSection() {
        val sections = sections("p0116-08")
        assertEquals(listOf("Noun", "Verb"), sections.map { it.label })
        assertEquals(listOf("မနာလိုဝန်တိုခြင်း။"), sections[0].definitions)
        assertEquals(listOf("မနာလိုဝန်တိုသည်။"), sections[1].definitions)
    }

    @Test
    fun crossReferenceMark_doesNotSplit() {
        assertEquals(listOf("Noun"), sections("p0050-02").map { it.label })
    }

    @Test
    fun senseNumbersRunningAcrossMark_areNotSplit() {
        assertEquals(1, sections("p0698-15").count { section -> section.definitions.any { "(ကြိ)" in it } })
    }

    @Test
    fun homographs_areGroupedByPartOfSpeech_openedFirst() {
        val sections = sections("p0135-06")
        val noun = sections.first { it.label == "Noun" }
        assertEquals("ငါး။", noun.definitions.first())
        assertTrue("ပထမမွန်ဗျည်း။" in noun.definitions)
    }

    @Test
    fun senses_loseTheirNumbers() {
        val water = entries.first { it.monWord == "ဍာ်" }
        assertEquals(listOf("ရေ။", "အရည်။"), WordDetail.sections(water, listOf(water)).first().definitions)
    }

    @Test
    fun noTextIsLost_inAnyEntry() {
        fun letters(text: String) = text.filter { it in '\u1000'..'\u103F' || it in '\u1050'..'\u109F' }.length
        for (entry in entries) {
            val shown = WordDetail.sections(entry, listOf(entry))
            val marks = Regex("\\((${PartOfSpeech.ABBREVIATIONS.keys.joinToString("|")})\\)")
            val expected = letters(entry.burmeseMeaning.replace(marks, ""))
            val actual = letters(shown.joinToString("") { it.definitions.joinToString("") }.replace(marks, ""))
            assertEquals(entry.id, expected, actual)
            assertEquals(entry.id, entry.exampleMon.lines().count { it.isNotBlank() },
                shown.first().examples.count { it.mon.isNotBlank() })
        }
    }

    @Test
    fun relatedWords_shareAMeaningAndPartOfSpeech() {
        val house = entries.first { it.monWord == "သ္ၚိ" }
        val related = WordDetail.relatedWords(WordDetail.homographs(house, entries), entries)
        assertTrue(related.any { it.monWord == "ဂေဟ" })
        assertFalse(related.any { it.normalizedKey == house.normalizedKey })

        // Burmese ငါး is both "fish" and "five".
        val fish = entry("p0135-06")
        assertFalse(WordDetail.relatedWords(listOf(fish), entries).any { it.category == "ဂဏန်း" })
    }

    @Test
    fun relatedWords_followTheBooksReferences() {
        val reference = entries.first { it.burmeseMeaning == "‘သဏောတ်’ ရှု။" }
        val first = WordDetail.relatedWords(listOf(reference), entries).first()
        assertTrue("သဏောတ်" in first.searchKeys.monTerms)
    }

    private companion object {
        val ALL_ENTRIES: List<MonEntry> by lazy {
            val file = listOf("src/main/dictionary/", "app/src/main/dictionary/")
                .map { File(it + "mon_burmese_dictionary.json") }.first { it.exists() }
            DictionaryRepository.parseEntriesFromJson(file.readText())
        }
    }
}
