package com.monmmdic.app.data

import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.util.MonScriptNormalizer
import com.monmmdic.app.util.MonVowels
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class DictionaryRepositorySearchTest {

    companion object {
        private lateinit var entries: List<MonEntry>

        @JvmStatic
        @BeforeClass
        fun setUpClass() {
            // The asset as it is packed into the app; its path comes from build.gradle.kts
            val asset = File(System.getProperty("packedDictionary")!!)
            entries = runBlocking { DictionaryRepository.readPackedEntries(asset.inputStream()) }
        }

        private fun resolveAssetFile(vararg candidatePaths: String): File {
            return candidatePaths
                .map { File(it) }
                .firstOrNull { it.isFile }
                ?: error("Could not locate asset file from user.dir=${System.getProperty("user.dir")}")
        }
    }

    private fun words(query: String, direction: SearchDirection = SearchDirection.BOTH) =
        DictionaryRepository.searchAndFilter(entries, query, direction = direction).map { it.monWord }

    @Test
    fun bundledAsset_hasEveryEntryOfTheJsonUnchanged() {
        assertEquals(17_329, entries.size)
        assertTrue(entries.all { it.id.isNotBlank() && it.monWord.isNotBlank() && it.burmeseMeaning.isNotBlank() })

        // Compares every field of every entry, and the order.
        val jsonFile = resolveAssetFile(
            "src/main/dictionary/mon_burmese_dictionary.json",
            "app/src/main/dictionary/mon_burmese_dictionary.json"
        )
        assertEquals(DictionaryRepository.parseEntriesFromJson(jsonFile.readText(Charsets.UTF_8)), entries)
    }

    @Test
    fun normalizeForSearch_shortcutGivesTheSameAsTheFullSteps() {
        for (entry in entries) {
            for (text in listOf(entry.monWord, entry.burmeseMeaning, entry.exampleMon, entry.exampleBurmese)) {
                // The zero-width space is dropped, but rules out the shortcut
                assertEquals(
                    MonScriptNormalizer.normalizeForSearch("\u200B" + text),
                    MonScriptNormalizer.normalizeForSearch(text)
                )
            }
        }
    }

    @Test
    fun canonicalMonToBurmeseSearch_ranksExactHeadwordFirst() {
        // 1. Canonical "ဍုင်" -> exact match first, followed by prefix compounds
        val dungResults = DictionaryRepository.searchAndFilter(entries, query = "ဍုင်", direction = SearchDirection.BOTH)
        assertEquals("ဍုင်", dungResults.first().monWord)
        assertEquals("၁။ မြို့။ ၂။ တိုင်းပြည်။ ပြည်။ နိုင်ငံ။", dungResults.first().burmeseMeaning)
        assertTrue(dungResults[1].monWord.startsWith("ဍုင်"))
        assertTrue(dungResults.any { it.monWord == "ဍုင်ဗြီု" })

        // 2. Initial Mon Nga: "ၚဲ" is the second spelling of its headword and still matches exactly
        val ngaiResults = DictionaryRepository.searchAndFilter(entries, query = "ၚဲ", direction = SearchDirection.BOTH)
        assertEquals("ၚောဲ၊ ၚဲ", ngaiResults.first().monWord)
        assertTrue(ngaiResults.first().burmeseMeaning.startsWith("ဝေးသည်။"))

        // 3. Canonical stacked subjoined Mon Nga "သ္ၚိ" -> exact match "အိမ်။"
        val sngiResults = DictionaryRepository.searchAndFilter(entries, query = "သ္ၚိ", direction = SearchDirection.BOTH)
        assertEquals("သ္ၚိ", sngiResults.first().monWord)
        assertEquals("အိမ်။", sngiResults.first().burmeseMeaning)
    }

    @Test
    fun monAnontaKeyboardSearch_matchesCanonicalEntriesIdentically() {
        // "ဍုၚ်" (U+105A U+103A) -> same results as canonical "ဍုင်"
        assertEquals("ဍုင်", words("ဍုၚ်").first())
        assertEquals(words("ဍုင်"), words("ဍုၚ်"))

        // "ပုၚ်" -> canonical "ပုင်" ("ထမင်း")
        val anontaPung = DictionaryRepository.searchAndFilter(entries, query = "ပုၚ်", direction = SearchDirection.BOTH)
        assertEquals("ပုင်", anontaPung.first().monWord)
        assertTrue(anontaPung.first().burmeseMeaning.startsWith("ထမင်း။"))

        // "ဒၟံၚ်" -> the three entries spelled "ဒၟံင်", before any compound
        assertEquals(listOf("ဒၟံင်", "ဒမံင်၊ ဒၟံင်", "ဒမံင်၊ ဒၟံင်"), words("ဒၟံၚ်").take(3))

        // Initial Mon Nga words (including vowel+asat "ကောန်ၚာ်") remain distinct and exact
        for (initialNgaWord in listOf("ၚုဲ", "ၚေက်", "ၚုဟ်", "ၚိတ်", "ၚံက်", "ကောန်ၚာ်")) {
            assertEquals(initialNgaWord, words(initialNgaWord).first())
        }

        // Substring query with "ၚာ်" matches "ကောန်ၚာ်" without corrupting initial ၚ
        assertTrue("ကောန်ၚာ်" in words("ၚာ်"))

        // Anonta kinzi queries match canonical kinzi entries, in either direction
        assertEquals("သင်္ကေတ", words("သၚ်္ကေတ", SearchDirection.MON_TO_BURMESE).first())
        assertEquals(setOf("မင်္ဂလ", "မ္ၚဵု"), words("မၚ်္ဂလာ", SearchDirection.BURMESE_TO_MON).take(2).toSet())
        assertEquals(setOf("ဟံသာ", "ၜိုပ်"), words("ဟၚ်္သာငှက်").take(2).toSet())
    }

    @Test
    fun burmeseToMonBidirectionalSearch_returnsAccurateRankedMonEntries() {
        val expectedFirst = mapOf(
            "ထမင်း" to "ပုင်", // "ထမင်း။ (နဝိ) လက်ယာဘက်။ ညာဘက်။"
            "ဖား" to "ၚဴ", // "ဖား။"
            "ပုစွန်" to "ၚုဲ", // "ပုစွန်။"
            "ကလေး" to "ကောန်ၚာ်" // "ကလေး။"
        )
        for ((query, monWord) in expectedFirst) {
            assertEquals(monWord, words(query, SearchDirection.BURMESE_TO_MON).first())
            assertEquals(monWord, words(query).first())
        }

        // "ညာဘက်" is the whole meaning of one headword and a later term of another
        assertEquals(listOf("သတုမ်၊ သ္တုံ", "ပုင်"), words("ညာဘက်").filter { it == "ပုင်" || it.startsWith("သတုမ်၊") })

        // A sense of a numbered definition ("၁။ ရေ။ ၂။ အရည်။") is exact, so it precedes "ရေနံ" etc.
        for (query in listOf("ရေ", "အရည်")) {
            assertTrue("ဍာ်" in words(query, SearchDirection.BURMESE_TO_MON).take(5))
        }
        assertEquals(setOf("ဂေဟ", "သ္ၚိ"), words("အိမ်", SearchDirection.BURMESE_TO_MON).take(2).toSet())
        assertTrue("တင်ဂုန်၊ တင်ဂုဏ်" in words("ကျေးဇူး"))
    }

    @Test
    fun exactBurmeseDefinition_ranksInTopTwoAheadOfMultipleMonHomographsForKyet() {
        val results = DictionaryRepository.searchAndFilter(entries, query = "ကြက်", direction = SearchDirection.BOTH)
        val top5Words = results.take(5).map { it.monWord }

        val saingIndex = results.indexOfFirst { it.monWord == "စာင်" && it.burmeseMeaning == "ကြက်။" }
        assertTrue("Expected စာင် (ကြက်။) in top 2 for query 'ကြက်', got $top5Words", saingIndex in 0..1)

        val firstMonPrefixIndex = results.indexOfFirst { it.monWord.startsWith("ကြက်") && it.monWord != "ကြက်" }
        assertTrue(
            "Expected exact Burmese match စာင် ($saingIndex) ahead of Mon prefix compounds ($firstMonPrefixIndex)",
            firstMonPrefixIndex < 0 || saingIndex < firstMonPrefixIndex
        )

        // Burmese-only search puts စာင် at #1
        assertEquals("စာင်", words("ကြက်", SearchDirection.BURMESE_TO_MON).first())

        // Quotes, outer parens, and ASCII sense numbers are normalized for exact Burmese matching
        fun entry(id: String, meaning: String) = MonEntry(id, id, id, meaning, "", "", "", "", "")
        val fixture = listOf(
            entry("compound", "ကြက်နာချူ။"),
            entry("quoted", "“ကြက်”။"),
            entry("numbered", "၁။ ကြက်။"),
            entry("asciiNumbered", "1။ ကြက် 2။ ငှက်"),
            entry("paren", "(ကြက်)။")
        )
        val ranked = DictionaryRepository.searchAndFilter(fixture, "ကြက်").map { it.id }
        assertEquals("compound", ranked.last())
        assertEquals(setOf("quoted", "numbered", "asciiNumbered", "paren"), ranked.take(4).toSet())
    }

    @Test
    fun everyHeadwordSpellingAndPlainMeaning_isFoundAsExactMatch() {
        // Every 50th entry: searching one of its spellings or terms lists it before all inexact matches.
        for (entry in entries.filterIndexed { index, _ -> index % 50 == 0 }) {
            for (spelling in entry.searchKeys.monTerms) {
                val results = DictionaryRepository.searchAndFilter(entries, spelling, direction = SearchDirection.MON_TO_BURMESE)
                val exact = results.takeWhile { spelling in it.searchKeys.monTerms || it.searchKeys.mon == spelling }
                assertTrue("${entry.id} $spelling", entry in exact)
            }
            for (term in entry.searchKeys.burmeseTerms) {
                val results = DictionaryRepository.searchAndFilter(entries, term, direction = SearchDirection.BURMESE_TO_MON)
                val exact = results.takeWhile { term in it.searchKeys.burmeseTerms || it.searchKeys.burmese == term }
                assertTrue("${entry.id} $term", entry in exact)
            }
        }
    }

    @Test
    fun categoryAndMonLetterFiltering_filtersAccuratelyAndCombinesWithQuery() {
        // Distinct Mon letters: ၚ, ဍ, ၜ
        for (monLetter in listOf("ၚ", "ဍ", "ၜ")) {
            val letterEntries = DictionaryRepository.searchAndFilter(
                entries = entries,
                query = "",
                category = null,
                letter = monLetter
            )
            assertTrue("Expected entries for Mon letter '$monLetter'", letterEntries.isNotEmpty())
            assertTrue(
                "All entries for letter '$monLetter' must have letter == '$monLetter'",
                letterEntries.all { it.letter == monLetter && it.monWord.startsWith(monLetter) }
            )
        }

        fun filtered(query: String, category: String, letter: String) =
            DictionaryRepository.searchAndFilter(entries, query, category, letter, SearchDirection.BOTH)

        // Combined category + Mon letter filter: nouns under "ၚ"
        val nounNga = filtered("", category = "နာမ်", letter = "ၚ")
        assertTrue(nounNga.any { it.monWord == "ၚုဲ" })
        assertTrue(nounNga.all { it.category == "နာမ်" && it.letter == "ၚ" })
        assertFalse(nounNga.any { it.monWord == "ၚိတ်" }) // A verb.

        // Combined category + Mon letter + Anonta query
        val nounDaAnonta = filtered("ဍုၚ်", category = "နာမ်", letter = "ဍ")
        assertEquals("ဍုင်", nounDaAnonta.first().monWord)
        assertTrue(nounDaAnonta.all { it.category == "နာမ်" && it.letter == "ဍ" })
        // "ပ္ဍုင်" ("ငန်သည်", a verb under "ပ") must be excluded by category & letter filter
        assertTrue("ပ္ဍုင်" in words("ဍုၚ်"))
        assertFalse(nounDaAnonta.any { it.monWord == "ပ္ဍုင်" })

        val nounBa = filtered("", category = "နာမ်", letter = "ၜ").map { it.monWord }
        assertTrue("ၜိုင်" in nounBa)
        assertTrue("ၜိုပ်" in nounBa)
    }

    @Test
    fun extractAvailableCategories_offersOnlyTheBooksPartsOfSpeech() {
        assertEquals(
            setOf(
                "နာမ်", "ကြိယာ", "ကြိယာဝိသေသန", "နာမဝိသေသန", "ပစ္စည်း",
                "ဝိဘတ်", "သမ္ဗန္ဓ", "နာမ်စား", "ဂဏန်း", "အာမေဍိတ်"
            ),
            DictionaryRepository.extractAvailableCategories(entries).toSet()
        )
    }

    @Test
    fun extractAvailableLetters_followsTraditionalMonAlphabetOrder() {
        val letters = DictionaryRepository.extractAvailableLetters(entries)
        assertEquals(DictionaryRepository.MON_ALPHABET_ORDER, letters)

        // Verify key traditional Mon consonant positions (distinct from Unicode codepoint order!)
        val idxKa = letters.indexOf("က")
        val idxGa = letters.indexOf("ဂ")
        val idxMonNga = letters.indexOf("ၚ")
        val idxCa = letters.indexOf("စ")
        val idxNya = letters.indexOf("ည")
        val idxDa = letters.indexOf("ဍ")
        val idxTa = letters.indexOf("တ")
        val idxHa = letters.indexOf("ဟ")
        val idxMonBba = letters.indexOf("ၜ")
        val idxA = letters.indexOf("အ")
        val idxMonMba = letters.indexOf("ၝ")

        assertTrue(idxKa in 0 until idxGa)
        assertTrue("'ၚ' must appear after 'ဂ' and before 'စ'", idxMonNga > idxGa && idxMonNga < idxCa)
        assertTrue("'ဍ' must appear after 'ည' and before 'တ'", idxDa > idxNya && idxDa < idxTa)
        assertTrue("'ၜ' must appear after 'ဟ' and before 'အ'", idxMonBba > idxHa && idxMonBba < idxA)
        assertTrue("'ၝ' must appear after 'အ'", idxMonMba > idxA)

        // Verify unknown/non-standard letters sort cleanly after traditional Mon letters
        val withExtra = entries + MonEntry(
            id = "extra_1",
            monWord = "★",
            normalizedKey = "★",
            burmeseMeaning = "အထူးသင်္ကေတ",
            partOfSpeech = "သင်္ကေတ",
            exampleMon = "★",
            exampleBurmese = "★",
            category = "နေ့စဉ်သုံး",
            letter = "★"
        )
        val extendedLetters = DictionaryRepository.extractAvailableLetters(withExtra)
        assertEquals("★", extendedLetters.last())
    }

    @Test
    fun searchAndFilter_respectsAllSevenRankingTiersDeterministically() {
        val fixture = listOf(
            MonEntry("7", "ကွာန်", "ကွာန်", "ရွာ", "နာမ်", "အာဍုင်ရ။", "မြို့သို့သွားသည်။", "နေရာ", "က"),
            MonEntry("6", "ခရိုင်", "ခရိုင်", "ခရိုင်ဍုင်ဒေသ", "နာမ်", "-", "-", "နေရာ", "ခ"),
            MonEntry("5", "ပ္ဍုင်", "ပ္ဍုင်", "ငန်သော", "နာမဝိသေသန", "-", "-", "အရသာ", "ပ"),
            MonEntry("4", "ဂကူ", "ဂကူ", "ဍုင်သား၊ လူမျိုး", "နာမ်", "-", "-", "လူမှု", "ဂ"),
            MonEntry("3", "ဍုင်မန်", "ဍုင်မန်", "မွန်ပြည်နယ်", "နာမ်", "-", "-", "နေရာ", "ဍ"),
            MonEntry("2", "မန်", "မန်", "မွန်၊ ဍုင်", "နာမ်", "-", "-", "နေရာ", "မ"),
            MonEntry("1", "ဍုင်", "ဍုင်", "မြို့", "နာမ်", "-", "-", "နေရာ", "ဍ")
        )

        val rankedIds = DictionaryRepository.searchAndFilter(fixture, query = "ဍုၚ်", direction = SearchDirection.BOTH).map { it.id }
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7"), rankedIds)
    }

    @Test
    fun direction_defaultsToBothAndRestrictsMatchingSide() {
        val dung = entries.single { it.monWord == "ဍုင်" }
        val ngau = entries.single { it.monWord == "ၚဴ" }
        fun search(query: String, direction: SearchDirection) =
            DictionaryRepository.searchAndFilter(entries, query, direction = direction)

        for (query in listOf("ဖား", "ဍုၚ်")) {
            assertEquals(search(query, SearchDirection.BOTH), DictionaryRepository.searchAndFilter(entries, query))
        }
        assertEquals(ngau, search("ဖား", SearchDirection.BURMESE_TO_MON).first())
        assertFalse(ngau in search("ဖား", SearchDirection.MON_TO_BURMESE))

        assertEquals(dung, search("ဍုၚ်", SearchDirection.MON_TO_BURMESE).first())
        // Only cross references such as "‘ကၟာင်ဍုင်’ ရှု။" mention Mon words in a meaning.
        assertFalse(dung in search("ဍုၚ်", SearchDirection.BURMESE_TO_MON))
        assertTrue(search("ဍုၚ်", SearchDirection.BURMESE_TO_MON).all { "ဍုင်" in it.burmeseMeaning })

        assertEquals(ngau, search("ဖား", SearchDirection.BOTH).first())
        assertEquals(dung, search("ဍုၚ်", SearchDirection.BOTH).first())
    }

    @Test
    fun definitionsWithFullStops_matchEachSenseExactly() {
        fun entry(id: String, meaning: String) = MonEntry(id, id, id, meaning, "", "", "", "", "")
        val fixture = listOf(
            entry("prefix", "ရေနံ။"),
            entry("numbered", "၁။ ရေ။ ၂။ (စားသော)အရည်။ ထန်းရည် (ချို)။"),
            entry("whole", "ရေ။")
        )
        val keys = fixture[1].searchKeys
        assertEquals(listOf("ရေ", "(စားသော)အရည်", "ထန်းရည် (ချို)"), keys.synonyms)
        assertEquals(listOf("ရေ", "(စားသော)အရည်", "အရည်", "ထန်းရည် (ချို)", "ထန်းရည်"), keys.burmeseTerms)
        assertEquals(
            listOf("whole", "numbered", "prefix"),
            DictionaryRepository.searchAndFilter(fixture, "ရေ").map { it.id }
        )
        // A number that is the meaning itself stays.
        assertEquals(listOf("၅", "ငါး"), entry("five", "၅၊ ငါး").searchKeys.synonyms)
    }

    @Test
    fun meaningBySense_putsEachNumberedSenseOnItsOwnLine() {
        assertEquals(
            "၁။ မြို့။\n၂။ တိုင်းပြည်။ ပြည်။ နိုင်ငံ။",
            entries.single { it.monWord == "ဍုင်" }.meaningBySense()
        )
        for (entry in entries) {
            assertEquals(entry.burmeseMeaning, entry.meaningBySense().replace('\n', ' '))
        }
    }

    @Test
    fun headwordSpellings_matchExactlyOneByOne() {
        fun entry(word: String) = MonEntry(word, word, word, "-", "", "", "", "", "")
        val fixture = listOf(entry("ကခဂ"), entry("စဆဇ၊ ကခ"), entry("တထ (ကခ)"), entry("ကခ"), entry("န,ပ"))
        assertEquals(
            listOf("ကခ", "စဆဇ၊ ကခ", "ကခဂ", "တထ (ကခ)"),
            DictionaryRepository.searchAndFilter(fixture, "ကခ", direction = SearchDirection.MON_TO_BURMESE)
                .map { it.monWord }
        )
        assertEquals(listOf("တထ (ကခ)", "တထ"), fixture[2].searchKeys.monTerms)

        // The book prints a comma between syllables in some headwords, but not in sentences.
        assertEquals(listOf("န,ပ", "နပ"), fixture[4].searchKeys.monTerms)
        assertEquals("ပ,အဇ", words("ပအဇ", SearchDirection.MON_TO_BURMESE).first())
    }

    @Test
    fun notesAreNeverMatched() {
        val fixture = listOf(MonEntry("x", "a", "a", "b", "", "c", "d", "", "", notes = "hidden"))
        for (direction in SearchDirection.entries) {
            assertTrue(DictionaryRepository.searchAndFilter(fixture, "hidden", direction = direction).isEmpty())
        }
        assertEquals(1, DictionaryRepository.searchAndFilter(fixture, "d", direction = SearchDirection.BOTH).size)
    }

    @Test
    fun vowelFilter_reachesEveryWordAndCombinesWithOtherFilters() {
        fun filtered(vowel: String, letter: String? = null, query: String = "") =
            DictionaryRepository.searchAndFilter(entries, query, letter = letter, vowel = vowel)

        // Each vowel finds its own dictionary entry, and no word is left out of all of them
        val found = MonVowels.ORDER.flatMap { vowel ->
            filtered(vowel).also { words -> assertTrue(vowel, words.any { vowel in it.monWord.split("၊ ") }) }
        }
        assertEquals(emptyList<String>(), (entries - found.toSet()).map { it.monWord })

        val words = filtered("ဥ", letter = "ဍ")
        assertTrue(words.all { it.letter == "ဍ" })
        assertTrue(words.any { it.monWord == "ဍုင်" })
        assertEquals("ဍုင်", filtered("ဥ", letter = "ဍ", query = "ဍုၚ်").first().monWord)
        assertTrue(filtered("အာ", query = "ဍုၚ်").none { it.monWord == "ဍုင်" })

        // Plain ိ before combinations such as ို
        val sizes = filtered("ဣ").map { it.searchKeys.vowels.size }
        assertEquals(sizes.sorted(), sizes)
    }

    @Test
    fun burmeseSynonyms_areRankedSeparatelyExactThenPrefixThenContains() {
        // Placeholder headwords: only the Burmese side matters here.
        fun entry(id: String, meaning: String) = MonEntry(id, id, id, meaning, "", "", "", "", "")
        val fixture = listOf(
            entry("contains", "သောက်ရေ"),
            entry("prefix", "မိုး၊ ရေခဲ"),
            entry("secondSynonym", "အရည်၊ ရေ"),
            entry("noSpace", "အရည်အသွေး၊ရေ"),
            entry("remark", "ရေ (သောက်ရန်၊ ချိုးရန်)"),
            entry("whole", "ရေ"),
            entry("none", "မီး")
        )
        val ids = DictionaryRepository.searchAndFilter(fixture, "ရေ").map { it.id }
        assertEquals("whole", ids.first())
        assertEquals(setOf("secondSynonym", "noSpace", "remark"), ids.subList(1, 4).toSet())
        assertEquals(listOf("prefix", "contains"), ids.drop(4))

        // A separator inside a closed remark does not create a synonym.
        assertEquals(
            listOf("ရေ (သောက်ရန်၊ ချိုးရန်)"),
            fixture.single { it.id == "remark" }.searchKeys.synonyms
        )
    }

    @Test
    fun parseEntriesFromJson_defaultsVerifiedToFalseAndRecomputesKey() {
        fun parse(extra: String) = DictionaryRepository.parseEntriesFromJson(
            """[{"id":"x","monWord":"ဍုၚ်","burmeseMeaning":"မြို့"$extra}]"""
        ).single()

        assertFalse(parse("").verified)
        assertFalse(parse(""","verified":false""").verified)
        assertTrue(parse(""","verified":true""").verified)
        assertEquals("ဍုင်", parse(""","normalizedKey":"stale"""").normalizedKey)
        assertTrue("Bundled entries are all unverified", entries.none { it.verified })
    }

    @Test
    fun updateRecentIds_promotesMostRecentDeduplicatesAndCapsAt30() {
        var recent = emptyList<String>()
        for (i in 1..35) {
            recent = DictionaryRepository.updateRecentIds(recent, "mon_%03d".format(i))
        }
        assertEquals(30, recent.size)
        assertEquals("mon_035", recent.first())
        assertEquals("mon_006", recent.last())

        // Re-opening an existing item promotes it to index 0 without duplicating
        recent = DictionaryRepository.updateRecentIds(recent, "mon_010")
        assertEquals(30, recent.size)
        assertEquals("mon_010", recent.first())
        assertEquals(1, recent.count { it == "mon_010" })
    }

    @Test
    fun androidManifest_hasZeroNetworkOrUnnecessaryPermissions() {
        val manifestFile = resolveAssetFile(
            "src/main/AndroidManifest.xml",
            "app/src/main/AndroidManifest.xml"
        )
        val manifestXml = manifestFile.readText(Charsets.UTF_8)
        assertNotNull(manifestXml)
        assertFalse("Manifest must not request uses-permission", manifestXml.contains("<uses-permission"))
        assertFalse("Manifest must not reference android.permission.INTERNET", manifestXml.contains("android.permission.INTERNET"))
        assertFalse("Manifest must not reference ACCESS_NETWORK_STATE", manifestXml.contains("ACCESS_NETWORK_STATE"))
    }
}
