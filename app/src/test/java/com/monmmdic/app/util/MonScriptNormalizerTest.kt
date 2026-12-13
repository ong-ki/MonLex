package com.monmmdic.app.util

import com.monmmdic.app.model.MonEntry
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MonScriptNormalizerTest {

    @Test
    fun topLevelAndObjectNormalizeMonScript_areConsistent() {
        val samples = listOf(
            "",
            "ဍုၚ်မန်",
            "ၚေက်ဂိဒၟံၚ်",
            "သ္ၚိ",
            "မ္ၚဵုရအဴ",
            "ပု\u1054\u103A",
            "\u1054"
        )
        for (sample in samples) {
            assertEquals(
                MonScriptNormalizer.normalizeMonScript(sample),
                normalizeMonScript(sample)
            )
        }
    }

    @Test
    fun normalizeMonScript_convertsAnontaFinalNasalToCanonical() {
        val cases = mapOf(
            "\u105A\u103A" to "\u1004\u103A",
            "ဍုၚ်" to "ဍုင်",
            "ဍုၚ်မန်" to "ဍုင်မန်",
            "ပုၚ်" to "ပုင်",
            "သုၚ်" to "သုင်",
            "ကၠုၚ်" to "ကၠုင်",
            "ကလၚ်" to "ကလင်",
            "ရံၚ်" to "ရံင်",
            "တၚ်ဂုဏ်ရအဴ" to "တင်ဂုဏ်ရအဴ",
            "ရုၚ်ဂဥုဲ" to "ရုင်ဂဥုဲ",
            "ဂၠိုၚ်" to "ဂၠိုင်"
        )
        for ((anontaInput, expectedCanonical) in cases) {
            val actual = normalizeMonScript(anontaInput)
            assertEquals("Failed normalizing '$anontaInput'", expectedCanonical, actual)
            assertFalse(MonScriptNormalizer.containsAnontaNasal(actual))
            // Verify idempotence
            assertEquals(expectedCanonical, normalizeMonScript(actual))
        }
    }

    @Test
    fun normalizeMonScript_neverTreats1054AsMonNga() {
        for (text in listOf("\u1054", "က\u1054ခ", "\u1054\u103A", "ဍု\u1054\u103Aမန်", "\u1054\u103A\u1039")) {
            assertEquals(text, normalizeMonScript(text))
            assertEquals(text, MonScriptNormalizer.normalizeForSearch(text))
            assertFalse(MonScriptNormalizer.containsAnontaNasal(text))
        }
    }

    @Test
    fun normalizeMonScript_preservesValidInitialMonNga() {
        val initialMonNgaWords = listOf(
            "ၚ",
            "ၚဲ",
            "ၚုဲ",
            "ၚေက်",
            "ၚုဟ်",
            "ၚုဟ်မး",
            "ၚိတ်",
            "ၚာံ",
            "ၚံက်",
            "ၚဴ",
            "ၚာ်",
            "ၚါ်",
            "ကောန်ၚာ်"
        )
        for (word in initialMonNgaWords) {
            assertEquals("Initial Mon Nga corrupted in '$word'", word, normalizeMonScript(word))
            assertFalse(MonScriptNormalizer.containsAnontaNasal(word))
        }

        // Explicit codepoint assertions for initial/stacked Mon Nga with vowel+asat (ၚာ် / သ္ၚာ်)
        // and consonant+asat (ၚေက်)
        assertEquals("\u105A\u102C\u103A", normalizeMonScript("\u105A\u102C\u103A"))
        assertEquals("\u101E\u1039\u105A\u102C\u103A", normalizeMonScript("\u101E\u1039\u105A\u102C\u103A"))
        assertEquals("\u105A\u1031\u1000\u103A", normalizeMonScript("\u105A\u1031\u1000\u103A"))
    }

    @Test
    fun normalizeMonScript_convertsAnontaKinziToCanonicalKinzi() {
        val kinziCases = mapOf(
            "\u105A\u103A\u1039" to "\u1004\u103A\u1039",
            "မၚ်္ဂလ" to "မင်္ဂလ",
            "မၚ်္ဂလာပါ" to "မင်္ဂလာပါ",
            "သၚ်္ကေတ" to "သင်္ကေတ",
            "သၚ်္ဃာ" to "သင်္ဃာ",
            "ဟၚ်္သာ" to "ဟင်္သာ"
        )
        for ((anontaKinzi, expectedCanonicalKinzi) in kinziCases) {
            assertTrue(
                "Expected containsAnontaNasal=true for '$anontaKinzi'",
                MonScriptNormalizer.containsAnontaNasal(anontaKinzi)
            )
            val actual = normalizeMonScript(anontaKinzi)
            assertEquals("Kinzi normalization failed for '$anontaKinzi'", expectedCanonicalKinzi, actual)
            assertFalse(MonScriptNormalizer.containsAnontaNasal(actual))
            assertEquals(expectedCanonicalKinzi, MonScriptNormalizer.normalizeForSearch(anontaKinzi))
        }
    }

    @Test
    fun normalizeMonScript_preservesValidStackedSubjoinedMonNga() {
        val stackedMonNgaWords = listOf(
            "သ္ၚိ",
            "တ္ၚဲ",
            "မ္ၚဵုရအဴ",
            "လ္ၚီ",
            "သ္ၚု",
            "သ္ၚောဲ",
            "ဗ္ၚ"
        )
        for (word in stackedMonNgaWords) {
            assertEquals("Stacked subjoined Mon Nga corrupted in '$word'", word, normalizeMonScript(word))
            assertFalse(MonScriptNormalizer.containsAnontaNasal(word))
        }
    }

    @Test
    fun normalizeMonScript_handlesMixedInitialStackedAndFinalAnontaInSinglePhrase() {
        assertEquals("ၚေက်ဂိဒၟံင်", normalizeMonScript("ၚေက်ဂိဒၟံၚ်"))
        assertEquals(
            "မ္ၚဵုရအဴ၊ မံင်မိပ်ဒၟံင်ဟာ။",
            normalizeMonScript("မ္ၚဵုရအဴ၊ မံၚ်မိပ်ဒၟံၚ်ဟာ။")
        )
        assertEquals(
            "သ္ၚိပိုယ်နွံပ္ဍဲဍုင်မန်ရ။",
            normalizeMonScript("သ္ၚိပိုယ်နွံပ္ဍဲဍုၚ်မန်ရ။")
        )
        assertEquals(
            "ၚုဲဏအ်ၚုဟ်မွဲလ္ၚီဒကေဝ်ပ္ဍဲဍုင်သဓီု",
            normalizeMonScript("ၚုဲဏအ်ၚုဟ်မွဲလ္ၚီဒကေဝ်ပ္ဍဲဍုၚ်သဓီု")
        )
    }

    @Test
    fun normalizeForSearch_stripsZeroWidthCollapsesWhitespaceAndLowercasesAscii() {
        assertEquals("", MonScriptNormalizer.normalizeForSearch(""))
        assertEquals("", MonScriptNormalizer.normalizeForSearch("   \t\n\u200B\u200C\uFEFF  "))
        assertEquals(
            "ဍုင်မန်",
            MonScriptNormalizer.normalizeForSearch("  \uFEFFဍု\u200Bၚ\u200C်မန်  ")
        )
        assertEquals(
            "ၚေက်ဂိ ဒၟံင်",
            MonScriptNormalizer.normalizeForSearch(" \t ၚေက်ဂိ \n\n  ဒၟံၚ်  ")
        )
        assertEquals(
            "mon ဍုင် dictionary",
            MonScriptNormalizer.normalizeForSearch("  MON   ဍုၚ်\tDICTIONARY ")
        )
    }

    @Test
    fun normalizeForSearch_acceptsSignsTypedInEitherOrder() {
        val typedToStored = mapOf(
            "က\u103E\u1031\u103A" to "က\u103E\u103A\u1031", // ကှေ်
            "ကျွန\u102F\u103Aပ်" to "ကျွန\u103A\u102Fပ်",
            "ခွင\u103A\u1037" to "ခွင\u1037\u103A"
        )
        for ((typed, stored) in typedToStored) {
            assertEquals(stored, MonScriptNormalizer.normalizeForSearch(typed))
            assertEquals(stored, MonScriptNormalizer.normalizeForSearch(stored))
        }
        for (unchanged in listOf("ကျော်", "ကောန်ၚာ်", "မင်္ဂလာ", "\u105A\u1031\u103A")) {
            assertEquals(unchanged, MonScriptNormalizer.normalizeForSearch(unchanged))
        }
    }

    @Test
    fun containsAnontaNasal_accuratelyDetectsOnlyFinalAnontaSequences() {
        assertTrue(MonScriptNormalizer.containsAnontaNasal("ဍုၚ်"))
        assertTrue(MonScriptNormalizer.containsAnontaNasal("ၚေက်ဂိဒၟံၚ်"))
        assertTrue(MonScriptNormalizer.containsAnontaNasal("\u105A\u103A"))

        assertFalse(MonScriptNormalizer.containsAnontaNasal(""))
        assertFalse(MonScriptNormalizer.containsAnontaNasal("ဍုင်"))
        assertFalse(MonScriptNormalizer.containsAnontaNasal("ၚေက်"))
        assertFalse(MonScriptNormalizer.containsAnontaNasal("ၚုဲ"))
        assertFalse(MonScriptNormalizer.containsAnontaNasal("သ္ၚိ"))
        assertFalse(MonScriptNormalizer.containsAnontaNasal("တ္ၚဲ"))
        assertFalse(MonScriptNormalizer.containsAnontaNasal("မ္ၚဵုရအဴ"))
        assertFalse(MonScriptNormalizer.containsAnontaNasal("\u1054"))
    }

    @Test
    fun detectQueryScript_classifiesEmptyMonSpecificMyanmarSharedAndOther() {
        assertEquals(QueryScript.EMPTY, MonScriptNormalizer.detectQueryScript(""))
        assertEquals(QueryScript.EMPTY, MonScriptNormalizer.detectQueryScript("   \t\n "))
        assertEquals(QueryScript.EMPTY, MonScriptNormalizer.detectQueryScript("\u200B\u200C\uFEFF  "))

        // Mon-specific extensions (\u105A..\u1060, \u1033..\u1035)
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("ၚုဲ"))
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("သ္ၚိ"))
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("ကၠုင်"))
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("မ္ၚဵုရအဴ"))
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("နာဍဳ"))
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("ၜါ"))
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("ၝောအ်"))
        assertEquals(QueryScript.MON_SPECIFIC, MonScriptNormalizer.detectQueryScript("ဍုၚ်"))

        // Shared Myanmar Unicode block (\u1000..\u109F) without Mon-only codepoints
        assertEquals(QueryScript.MYANMAR_SHARED, MonScriptNormalizer.detectQueryScript("ဍုင်မန်"))
        assertEquals(QueryScript.MYANMAR_SHARED, MonScriptNormalizer.detectQueryScript("ပုင်"))
        assertEquals(QueryScript.MYANMAR_SHARED, MonScriptNormalizer.detectQueryScript("ထမင်း"))
        assertEquals(QueryScript.MYANMAR_SHARED, MonScriptNormalizer.detectQueryScript("မင်္ဂလာပါ"))

        // Non-Myanmar scripts
        assertEquals(QueryScript.OTHER, MonScriptNormalizer.detectQueryScript("Mon"))
        assertEquals(QueryScript.OTHER, MonScriptNormalizer.detectQueryScript("12345"))
    }

    @Test
    fun dictionaryJsonAsset_meetsAllLinguisticAndStructuralIntegrityRequirements() {
        val jsonFile = resolveDictionaryJsonFile()
        val rawText = jsonFile.readText(Charsets.UTF_8)
        assertFalse(
            "Raw JSON asset must not contain non-canonical Anonta final nasal",
            MonScriptNormalizer.containsAnontaNasal(rawText)
        )

        val jsonArray = JSONArray(rawText)
        assertTrue(
            "Expected 16,000+ entries in mon_burmese_dictionary.json, got ${jsonArray.length()}",
            jsonArray.length() >= 16_000
        )

        val entries = mutableListOf<MonEntry>()
        val seenIds = mutableSetOf<String>()
        val seenMonWords = mutableSetOf<String>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val entry = MonEntry(
                id = obj.getString("id"),
                monWord = obj.getString("monWord"),
                normalizedKey = obj.getString("normalizedKey"),
                burmeseMeaning = obj.getString("burmeseMeaning"),
                partOfSpeech = obj.getString("partOfSpeech"),
                exampleMon = obj.getString("exampleMon"),
                exampleBurmese = obj.getString("exampleBurmese"),
                category = obj.getString("category"),
                letter = obj.getString("letter"),
                notes = obj.optString("notes", "")
            )

            assertTrue("Blank id at index $i", entry.id.isNotBlank())
            assertTrue("Blank monWord for ${entry.id}", entry.monWord.isNotBlank())
            assertTrue("Blank normalizedKey for ${entry.id}", entry.normalizedKey.isNotBlank())
            assertTrue("Blank burmeseMeaning for ${entry.id}", entry.burmeseMeaning.isNotBlank())
            assertTrue("Blank letter for ${entry.id}", entry.letter.isNotBlank())

            assertTrue("Duplicate id '${entry.id}'", seenIds.add(entry.id))
            assertFalse("Unreviewed entry ${entry.id} is marked verified", obj.getBoolean("verified"))
            assertFalse("U+1054 in ${entry.id}", obj.toString().contains('\u1054'))
            seenMonWords.add(entry.monWord) // Homographs are separate entries.

            // Fields are empty when the book has nothing, never filled with a placeholder.
            assertTrue(
                "Burmese example without a Mon one in ${entry.id}",
                entry.exampleMon.isNotEmpty() || entry.exampleBurmese.isEmpty()
            )

            // Canonical Mon orthography checks
            assertFalse(
                "monWord '${entry.monWord}' contains non-canonical Anonta nasal",
                MonScriptNormalizer.containsAnontaNasal(entry.monWord)
            )
            assertFalse(
                "exampleMon '${entry.exampleMon}' contains non-canonical Anonta nasal",
                MonScriptNormalizer.containsAnontaNasal(entry.exampleMon)
            )
            assertEquals(entry.monWord, MonScriptNormalizer.normalizeMonScript(entry.monWord))
            assertEquals(entry.exampleMon, MonScriptNormalizer.normalizeMonScript(entry.exampleMon))

            // normalizedKey invariant
            assertEquals(
                "normalizedKey mismatch for '${entry.monWord}'",
                MonScriptNormalizer.normalizeForSearch(entry.monWord),
                entry.normalizedKey
            )

            // Initial letter bucket check. The book files independent vowels under အ.
            assertTrue(
                "monWord '${entry.monWord}' should start with letter '${entry.letter}'",
                entry.monWord.startsWith(entry.letter) ||
                    (entry.letter == "အ" && entry.monWord.first() in '\u1023'..'\u102A')
            )

            entries.add(entry)
        }

        assertTrue("Every section of the book has entries", entries.map { it.letter }.toSet().size == 35)

        val requiredInitialNgaWords = setOf("ၚောဲ၊ ၚဲ", "ၚုဲ", "ၚေက်", "ၚုဟ်", "ၚုဟ်မး", "ၚိတ်", "ၚာံ၊ ၚာမ်", "ၚံက်")
        assertTrue(
            "Missing required initial-ၚ words: ${requiredInitialNgaWords - seenMonWords}",
            seenMonWords.containsAll(requiredInitialNgaWords)
        )
        val initialNgaEntries = entries.filter { it.monWord.startsWith("\u105A") }
        assertTrue("Expected >= 50 initial-ၚ entries", initialNgaEntries.size >= 50)

        val requiredStackedNgaWords = setOf("သ္ၚိ", "တ္ၚဲ", "မ္ၚဵု", "လ္ၚီ")
        assertTrue(
            "Missing required stacked-္ၚ words: ${requiredStackedNgaWords - seenMonWords}",
            seenMonWords.containsAll(requiredStackedNgaWords)
        )

        val requiredFinalNgaWords = setOf(
            "ဍုင်", "ဍုင်ဗြီု", "ပုင်", "သုင်", "ကၠုင်", "ကလင်", "ရံင်",
            "စိင်", "ဂၠံင်", "ဂၠိုင်", "ကတင်၊ က္တင်", "ပ္ဍုင်", "ဒၟံင်"
        )
        assertTrue(
            "Missing required final-င် words: ${requiredFinalNgaWords - seenMonWords}",
            seenMonWords.containsAll(requiredFinalNgaWords)
        )

        val finalNgaEntries = entries.filter { it.monWord.contains("\u1004\u103A") }
        assertTrue("Expected >= 3000 final-င် entries, got ${finalNgaEntries.size}", finalNgaEntries.size >= 3000)

        // Simulate Mon - Mon Anonta keyboard input for every final-င် headword
        for (entry in finalNgaEntries) {
            val anontaTyped = entry.monWord.replace("\u1004\u103A", "\u105A\u103A")
            assertTrue(MonScriptNormalizer.containsAnontaNasal(anontaTyped))
            assertEquals(
                "Anonta input '$anontaTyped' must resolve to normalizedKey '${entry.normalizedKey}'",
                entry.normalizedKey,
                MonScriptNormalizer.normalizeForSearch(anontaTyped)
            )
        }
    }

    private fun resolveDictionaryJsonFile(): File {
        val candidates = listOf(
            File("src/main/dictionary/mon_burmese_dictionary.json"),
            File("app/src/main/dictionary/mon_burmese_dictionary.json")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate mon_burmese_dictionary.json from user.dir=${System.getProperty("user.dir")}")
    }
}
