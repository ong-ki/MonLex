package com.monmmdic.app.data

import android.content.Context
import android.content.SharedPreferences
import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.util.MonScriptNormalizer
import com.monmmdic.app.util.MonVowels
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Arrays
import java.util.zip.GZIPInputStream

/** Which side of the dictionary a query is matched against. */
enum class SearchDirection {
    /** Query matches Burmese meanings. */
    BURMESE_TO_MON,

    /** Query matches Mon headwords. */
    MON_TO_BURMESE,

    /** Query matches either side, then example sentences as a last resort. */
    BOTH
}

/**
 * Offline-first repository loading `assets/mon_burmese_dictionary.tsvz` off the main thread
 * and persisting user Favorites, Recent history and theme
 * locally via [SharedPreferences] (`mon_mm_dic_prefs`). Words the user added are kept in an
 * app-private file ([ImportedEntriesStore]).
 */
class DictionaryRepository(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val importedStore by lazy {
        ImportedEntriesStore(File(appContext.filesDir, ImportedEntriesStore.FILE_NAME))
    }

    private var bundledEntries: List<MonEntry>? = null

    /** Bundled entries followed by the user's own. */
    @Volatile
    private var cachedEntries: List<MonEntry>? = null

    /**
     * Loads and caches the bundled `assets/mon_burmese_dictionary.tsvz` entries and the user's
     * own, completely offline on [ioDispatcher]. An unreadable file of own entries is ignored here.
     */
    suspend fun loadEntries(): List<MonEntry> {
        cachedEntries?.let { return it }

        return withContext(ioDispatcher) {
            STORAGE_MUTEX.withLock {
                cachedEntries?.let { return@withLock it }

                cacheEntries(loadBundledEntries(), importedStore.read().orEmpty())
            }
        }
    }

    /**
     * Stores [word] and adds it to the entries [loadEntries] returns, unless it is incomplete or
     * already there.
     *
     * @throws IOException if the word could not be stored; nothing is added then.
     */
    suspend fun addWord(word: NewWord): AddWordResult = withContext(ioDispatcher) {
        STORAGE_MUTEX.withLock {
            val bundled = loadBundledEntries()
            val stored = importedStore.read()
            val custom = stored.orEmpty()
            val result = CustomEntries.create(word, bundled + custom)
            if (result is AddWordResult.Added) {
                val updated = custom + result.entry
                importedStore.write(updated, keepExisting = stored == null)
                cacheEntries(bundled, updated)
            }
            result
        }
    }

    /** Call only while holding [STORAGE_MUTEX]. */
    private suspend fun loadBundledEntries(): List<MonEntry> =
        bundledEntries ?: readPackedEntries(appContext.assets.open(ASSET_FILE_NAME)).also { bundledEntries = it }

    private fun cacheEntries(bundled: List<MonEntry>, imported: List<MonEntry>): List<MonEntry> {
        val all = (bundled + imported).distinctBy { it.id } // Ids are used as unique list keys.
        all.forEach { it.searchKeys } // Precompute off the main thread.
        cachedEntries = all
        return all
    }

    /**
     * Returns the immutable set of favorited entry IDs stored locally.
     */
    fun getFavoriteIds(): Set<String> {
        val stored = prefs.getStringSet(KEY_FAVORITE_IDS, null) ?: return emptySet()
        return stored.filter { it.isNotBlank() }.toSet()
    }

    /**
     * Persists [favoriteIds] locally using a fresh [HashSet] copy so Android [SharedPreferences]
     * reliably detects set mutations across restarts.
     */
    fun saveFavoriteIds(favoriteIds: Set<String>) {
        val cleanCopy = HashSet<String>(favoriteIds.size)
        for (id in favoriteIds) {
            val trimmed = id.trim()
            if (trimmed.isNotEmpty()) {
                cleanCopy.add(trimmed)
            }
        }
        prefs.edit().putStringSet(KEY_FAVORITE_IDS, cleanCopy).apply()
    }

    /**
     * Toggles [entryId] in the persisted favorites set and returns the updated immutable [Set].
     */
    fun toggleFavorite(entryId: String): Set<String> {
        val trimmedId = entryId.trim()
        if (trimmedId.isEmpty()) return getFavoriteIds()

        val updated = getFavoriteIds().toMutableSet()
        if (!updated.add(trimmedId)) {
            updated.remove(trimmedId)
        }
        saveFavoriteIds(updated)
        return updated.toSet()
    }

    /**
     * Returns the ordered list of recently viewed entry IDs (most-recent-first, deduplicated,
     * max [MAX_RECENT_ENTRIES]).
     */
    fun getRecentIds(): List<String> {
        val rawJson = prefs.getString(KEY_RECENT_IDS, null)
        return parseRecentIdsJson(rawJson)
    }

    /**
     * Records [entryId] at the top of the recent history list (deduplicated, max [MAX_RECENT_ENTRIES]),
     * persists it locally, and returns the updated [List].
     */
    fun recordRecentEntry(entryId: String): List<String> {
        val updated = updateRecentIds(getRecentIds(), entryId, MAX_RECENT_ENTRIES)
        saveRecentIds(updated)
        return updated
    }

    /**
     * Clears all persisted recent entry IDs.
     */
    fun clearRecentIds() {
        prefs.edit().remove(KEY_RECENT_IDS).apply()
    }

    private fun saveRecentIds(recentIds: List<String>) {
        val jsonArray = JSONArray()
        for (id in recentIds.take(MAX_RECENT_ENTRIES)) {
            jsonArray.put(id)
        }
        prefs.edit().putString(KEY_RECENT_IDS, jsonArray.toString()).apply()
    }

    fun getThemeMode(): ThemeMode = ThemeMode.fromSavedName(prefs.getString(KEY_THEME_MODE, null))

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    companion object {
        const val ASSET_FILE_NAME: String = "mon_burmese_dictionary.tsvz"
        const val PREFS_NAME: String = "mon_mm_dic_prefs"

        const val KEY_FAVORITE_IDS: String = "favorite_ids"
        const val KEY_RECENT_IDS: String = "recent_ids"
        const val KEY_THEME_MODE: String = "theme_mode"

        const val MAX_RECENT_ENTRIES: Int = 30

        /** Process-wide, because a recreated activity may briefly have a second repository. */
        private val STORAGE_MUTEX = Mutex()

        /**
         * Traditional 35-consonant Mon alphabet order:
         * က ခ ဂ ဃ ၚ | စ ဆ ဇ ၛ ည | ဋ ဌ ဍ ဎ ဏ | တ ထ ဒ ဓ န | ပ ဖ ဗ ဘ မ | ယ ရ လ ဝ သ ဟ ဠ ၜ အ ၝ
         */
        val MON_ALPHABET_ORDER: List<String> = listOf(
            "က", "ခ", "ဂ", "ဃ", "ၚ",
            "စ", "ဆ", "ဇ", "ၛ", "ည",
            "ဋ", "ဌ", "ဍ", "ဎ", "ဏ",
            "တ", "ထ", "ဒ", "ဓ", "န",
            "ပ", "ဖ", "ဗ", "ဘ", "မ",
            "ယ", "ရ", "လ", "ဝ", "သ",
            "ဟ", "ဠ", "ၜ", "အ", "ၝ"
        )

        private val MON_ALPHABET_INDEX: Map<String, Int> =
            MON_ALPHABET_ORDER.withIndex().associate { (index, letter) -> letter to index }

        private const val RANK_EXACT_MON_HEADWORD = 1
        private const val RANK_EXACT_BURMESE_MEANING = 2
        private const val RANK_PREFIX_MON_HEADWORD = 3
        private const val RANK_PREFIX_BURMESE_TOKEN = 4
        private const val RANK_SUBSTRING_MON_HEADWORD = 5
        private const val RANK_SUBSTRING_BURMESE_MEANING = 6
        private const val RANK_SUBSTRING_EXAMPLE = 7

        private const val MAX_PACKED_SCORE = 0xFFFF
        private const val MAX_PACKED_INDEX = 0x0FFF_FFFF

        /**
         * Parses a JSON array of entries, the format of the user's own words and of the dictionary's source.
         */
        fun parseEntriesFromJson(jsonText: String): List<MonEntry> {
            val trimmed = jsonText.trim()
            if (trimmed.isEmpty()) return emptyList()

            val jsonArray = JSONArray(trimmed)
            return List(jsonArray.length()) { i -> parseEntry(jsonArray.getJSONObject(i)) }
        }

        private const val LINES_PER_TASK = 1024

        /** A line break inside a field of the bundled asset. */
        private const val PACKED_LINE_BREAK = '\u001F'

        /**
         * Reads the bundled asset, which `PackDictionaryTask` in `build.gradle.kts` writes, and closes
         * [input]. Entries are parsed and their search keys computed on all cores while the rest is
         * still being read.
         */
        suspend fun readPackedEntries(input: InputStream): List<MonEntry> = coroutineScope {
            GZIPInputStream(input, DEFAULT_BUFFER_SIZE).bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.chunked(LINES_PER_TASK)
                    .map { chunk ->
                        async(Dispatchers.Default) { chunk.map { line -> parsePackedLine(line).also { it.searchKeys } } }
                    }
                    .toList()
            }.awaitAll().flatten()
        }

        private fun parsePackedLine(line: String): MonEntry {
            val t0 = line.indexOf('\t')
            val t1 = line.indexOf('\t', t0 + 1)
            val t2 = line.indexOf('\t', t1 + 1)
            val t3 = line.indexOf('\t', t2 + 1)
            val t4 = line.indexOf('\t', t3 + 1)
            val t5 = line.indexOf('\t', t4 + 1)
            val t6 = line.indexOf('\t', t5 + 1)
            val t7 = line.indexOf('\t', t6 + 1)
            val t8 = line.indexOf('\t', t7 + 1)

            val monWord = line.substring(t0 + 1, t1)
            val rawExMon = line.substring(t3 + 1, t4)
            val rawExBurmese = line.substring(t4 + 1, t5)
            val pos = line.substring(t2 + 1, t3)
            val cat = line.substring(t5 + 1, t6)
            val ltr = line.substring(t6 + 1, t7)
            val nts = line.substring(t7 + 1, t8)

            return MonEntry(
                id = line.substring(0, t0),
                monWord = monWord,
                normalizedKey = MonScriptNormalizer.normalizeForSearch(monWord),
                burmeseMeaning = line.substring(t1 + 1, t2),
                partOfSpeech = if (pos.isEmpty()) "" else pos.intern(), // As in parseEntry
                exampleMon = if (PACKED_LINE_BREAK in rawExMon) rawExMon.replace(PACKED_LINE_BREAK, '\n') else rawExMon,
                exampleBurmese = if (PACKED_LINE_BREAK in rawExBurmese) rawExBurmese.replace(PACKED_LINE_BREAK, '\n') else rawExBurmese,
                category = if (cat.isEmpty()) "" else cat.intern(),
                letter = if (ltr.isEmpty()) "" else ltr.intern(),
                notes = nts,
                verified = line.regionMatches(t8 + 1, "1", 0, 1) && line.length == t8 + 2
            )
        }

        /** Normalizes the example sentences, which the first search would otherwise have to wait for. */
        fun prepareExampleSearch(entries: List<MonEntry>) {
            for (entry in entries) {
                entry.searchKeys.exampleMon
                entry.searchKeys.exampleBurmese
            }
        }

        private fun parseEntry(obj: JSONObject): MonEntry {
            val monWord = obj.getString("monWord").trim()
            return MonEntry(
                id = obj.getString("id").trim(),
                monWord = monWord,
                normalizedKey = MonScriptNormalizer.normalizeForSearch(monWord),
                burmeseMeaning = obj.getString("burmeseMeaning").trim(),
                // A few labels are shared by thousands of entries: keep one copy of each.
                partOfSpeech = obj.optString("partOfSpeech", "").trim().intern(),
                exampleMon = obj.optString("exampleMon", "").trim(),
                exampleBurmese = obj.optString("exampleBurmese", "").trim(),
                category = obj.optString("category", "").trim().intern(),
                letter = obj.optString("letter", "").trim().intern(),
                notes = obj.optString("notes", "").trim().intern(),
                verified = obj.optBoolean("verified", false)
            )
        }

        /**
         * Extracts distinct initial Mon letters from [entries], ordered strictly according
         * to traditional Mon alphabet order ([MON_ALPHABET_ORDER]), followed by any other letters.
         */
        fun extractAvailableLetters(entries: List<MonEntry>): List<String> {
            val seen = LinkedHashSet<String>(48)
            for (i in 0 until entries.size) {
                val letter = entries[i].letter.trim()
                if (letter.isNotEmpty()) seen.add(letter)
            }
            return seen.sortedWith(
                compareBy<String> { letter ->
                    MON_ALPHABET_INDEX[letter] ?: Int.MAX_VALUE
                }.thenBy { it }
            )
        }

        /**
         * Extracts distinct non-blank semantic categories from [entries] in curated dataset order.
         */
        fun extractAvailableCategories(entries: List<MonEntry>): List<String> {
            val seen = LinkedHashSet<String>(16)
            for (i in 0 until entries.size) {
                val cat = entries[i].category.trim()
                if (cat.isNotEmpty()) seen.add(cat)
            }
            return seen.toList()
        }

        /**
         * Bidirectional Mon <-> Burmese search, category/letter/vowel filter, and relevance ranker.
         *
         * Ranking tiers:
         * 1. Exact Mon headword, or one of its spellings (after [MonScriptNormalizer.normalizeForSearch])
         * 2. Exact Burmese meaning or exact Burmese synonym (split mainly on `၊` and `။`)
         * 3. Mon headword prefix
         * 4. Burmese meaning token prefix
         * 5. Mon headword substring
         * 6. Burmese meaning substring
         * 7. Mon/Burmese example sentence substring ([SearchDirection.BOTH] only)
         *
         * [SearchDirection.MON_TO_BURMESE] uses only the Mon tiers and
         * [SearchDirection.BURMESE_TO_MON] only the Burmese tiers.
         *
         * [vowel] is one of [MonVowels.ORDER] and matches the first syllable of the headword.
         */
        fun searchAndFilter(
            entries: List<MonEntry>,
            query: String,
            category: String? = null,
            letter: String? = null,
            direction: SearchDirection = SearchDirection.BOTH,
            vowel: String? = null
        ): List<MonEntry> {
            if (entries.isEmpty()) return emptyList()

            val activeCategory = category?.trim()?.takeIf { it.isNotEmpty() }
            val activeLetter = letter?.trim()?.takeIf { it.isNotEmpty() }

            val preFiltered = if (activeCategory == null && activeLetter == null && vowel == null) {
                entries
            } else {
                entries.filter { entry ->
                    (activeCategory == null || entry.category == activeCategory) &&
                        (activeLetter == null || entry.letter == activeLetter) &&
                        (vowel == null || vowel in entry.searchKeys.vowels)
                }
            }

            if (preFiltered.isEmpty()) return emptyList()

            val normalizedQuery = MonScriptNormalizer.normalizeForSearch(query)
            if (normalizedQuery.isEmpty()) {
                // Words with just this vowel come before those that combine it with others
                return if (vowel == null) preFiltered else preFiltered.sortedBy { it.searchKeys.vowels.size }
            }

            val singleChar = if (normalizedQuery.length == 1) normalizedQuery[0] else '\u0000'
            val initialCapacity = if (singleChar != '\u0000') preFiltered.size else minOf(preFiltered.size, 1024)
            var packedScores = LongArray(initialCapacity)
            var matchCount = 0
            var overflowed = preFiltered.size > MAX_PACKED_INDEX
            val scratch = IntArray(3)

            if (!overflowed) {
                for (index in 0 until preFiltered.size) {
                    if (evaluateEntryMatch(preFiltered[index], normalizedQuery, singleChar, direction, scratch)) {
                        val sec = scratch[1]
                        val ter = scratch[2]
                        if (sec > MAX_PACKED_SCORE || ter > MAX_PACKED_SCORE) {
                            overflowed = true
                            break
                        }
                        if (matchCount == packedScores.size) {
                            packedScores = packedScores.copyOf(minOf(preFiltered.size, packedScores.size * 2))
                        }
                        packedScores[matchCount++] = packScore(scratch[0], sec, ter, index)
                    }
                }
            }

            if (overflowed) {
                return searchAndFilterFallback(preFiltered, normalizedQuery, singleChar, direction, scratch)
            }

            Arrays.sort(packedScores, 0, matchCount)
            if (direction == SearchDirection.BOTH) {
                interleaveExactMatches(packedScores, matchCount)
            }
            val result = ArrayList<MonEntry>(matchCount)
            for (i in 0 until matchCount) {
                result.add(preFiltered[(packedScores[i] and MAX_PACKED_INDEX.toLong()).toInt()])
            }
            return result
        }

        /**
         * Pure helper for prepending [entryId] to [currentIds] with deduplication and max size cap.
         */
        fun updateRecentIds(
            currentIds: List<String>,
            entryId: String,
            maxEntries: Int = MAX_RECENT_ENTRIES
        ): List<String> {
            val trimmedId = entryId.trim()
            if (trimmedId.isEmpty() || maxEntries <= 0) return currentIds.take(maxEntries.coerceAtLeast(0))

            val result = ArrayList<String>(minOf(currentIds.size + 1, maxEntries))
            result.add(trimmedId)
            for (existing in currentIds) {
                if (result.size >= maxEntries) break
                val cleanExisting = existing.trim()
                if (cleanExisting.isNotEmpty() && cleanExisting != trimmedId && cleanExisting !in result) {
                    result.add(cleanExisting)
                }
            }
            return result
        }

        internal fun parseRecentIdsJson(rawJson: String?): List<String> {
            if (rawJson.isNullOrBlank()) return emptyList()
            return try {
                val jsonArray = JSONArray(rawJson)
                val seen = LinkedHashSet<String>(minOf(jsonArray.length(), MAX_RECENT_ENTRIES))
                for (i in 0 until jsonArray.length()) {
                    if (seen.size >= MAX_RECENT_ENTRIES) break
                    val id = jsonArray.optString(i, "").trim()
                    if (id.isNotEmpty()) {
                        seen.add(id)
                    }
                }
                seen.toList()
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun packScore(rank: Int, secondary: Int, tertiary: Int, originalIndex: Int): Long =
            (rank.toLong() shl 60) or
                (secondary.toLong() shl 44) or
                (tertiary.toLong() shl 28) or
                originalIndex.toLong()

        private fun packedRank(packed: Long): Int = (packed ushr 60).toInt()

        private fun searchAndFilterFallback(
            preFiltered: List<MonEntry>,
            query: String,
            singleChar: Char,
            direction: SearchDirection,
            scratch: IntArray
        ): List<MonEntry> {
            val scoredMatches = ArrayList<RankedEntry>(minOf(preFiltered.size, 1024))
            for (index in 0 until preFiltered.size) {
                if (evaluateEntryMatch(preFiltered[index], query, singleChar, direction, scratch)) {
                    scoredMatches.add(RankedEntry(preFiltered[index], scratch[0], scratch[1], scratch[2], index))
                }
            }
            scoredMatches.sort()
            if (direction == SearchDirection.BOTH) {
                interleaveExactMatchesFallback(scoredMatches)
            }
            val result = ArrayList<MonEntry>(scoredMatches.size)
            for (i in 0 until scoredMatches.size) {
                result.add(scoredMatches[i].entry)
            }
            return result
        }

        private inline fun setMatch(outScore: IntArray, rank: Int, secondary: Int, tertiary: Int): Boolean {
            outScore[0] = rank
            outScore[1] = secondary
            outScore[2] = tertiary
            return true
        }

        private fun evaluateEntryMatch(
            entry: MonEntry,
            query: String,
            singleChar: Char,
            direction: SearchDirection,
            outScore: IntArray
        ): Boolean {
            val keys = entry.searchKeys
            val searchMon = direction != SearchDirection.BURMESE_TO_MON
            val searchBurmese = direction != SearchDirection.MON_TO_BURMESE

            val monIndex = if (searchMon) findIndex(keys.mon, query, singleChar) else -1
            val mayMatchMon = searchMon && (monIndex >= 0 || keys.hasDetachedMonTerm)

            // (1) Exact Mon headword or spelling
            if (mayMatchMon && (monIndex == 0 || !keys.simpleMon)) {
                if (keys.mon == query || containsTerm(keys.monTerms, query)) {
                    return setMatch(outScore, RANK_EXACT_MON_HEADWORD, keys.mon.length, 0)
                }
            }

            val burmeseIndex = if (searchBurmese) findIndex(keys.burmese, query, singleChar) else -1
            val mayMatchBurmese = searchBurmese && (burmeseIndex >= 0 || keys.hasDetachedBurmeseTerm)

            // (2) Exact Burmese meaning or synonym
            if (mayMatchBurmese && (burmeseIndex == 0 || !keys.simpleBurmese)) {
                if (keys.burmese == query || containsTerm(keys.burmeseTerms, query)) {
                    val isWholeMeaning = keys.burmese == query || keys.singleBareBurmeseTerm == query
                    return setMatch(
                        outScore,
                        RANK_EXACT_BURMESE_MEANING,
                        if (isWholeMeaning) 0 else 1,
                        keys.burmese.length
                    )
                }
            }

            // (3) Mon headword prefix (shortest matching spelling first)
            if (mayMatchMon && (monIndex == 0 || !keys.simpleMon)) {
                val shortest = shortestWithPrefix(keys.monTerms, query)
                if (shortest >= 0 || monIndex == 0) {
                    return setMatch(
                        outScore,
                        RANK_PREFIX_MON_HEADWORD,
                        if (shortest >= 0) shortest else keys.mon.length,
                        keys.mon.length
                    )
                }
            }

            // (4) Burmese synonym prefix (shortest matching synonym first)
            if (mayMatchBurmese && (burmeseIndex == 0 || !keys.simpleBurmese)) {
                val shortest = shortestWithPrefix(keys.burmeseTerms, query)
                if (shortest >= 0 || burmeseIndex == 0) {
                    return setMatch(
                        outScore,
                        RANK_PREFIX_BURMESE_TOKEN,
                        if (shortest >= 0) shortest else keys.burmese.length,
                        keys.burmese.length
                    )
                }
            }

            // (5) Mon headword substring
            if (monIndex >= 0) {
                return setMatch(outScore, RANK_SUBSTRING_MON_HEADWORD, monIndex, keys.mon.length)
            }

            // (6) Burmese synonym substring (earliest position within any synonym)
            if (burmeseIndex >= 0) {
                var index = burmeseIndex
                if (index > 0 && !keys.simpleBurmese) {
                    val synonyms = keys.synonyms
                    for (i in 0 until synonyms.size) {
                        val inSynonym = findIndex(synonyms[i], query, singleChar)
                        if (inSynonym in 0 until index) index = inSynonym
                    }
                }
                return setMatch(outScore, RANK_SUBSTRING_BURMESE_MEANING, index, keys.burmese.length)
            }

            // (7) Example sentence substring: only when searching everything
            if (direction == SearchDirection.BOTH) {
                val exMon = keys.exampleMon
                if (exMon.isNotEmpty()) {
                    val monExIndex = findIndex(exMon, query, singleChar)
                    if (monExIndex >= 0) return setMatch(outScore, RANK_SUBSTRING_EXAMPLE, 0, monExIndex)
                }
                val exBurmese = keys.exampleBurmese
                if (exBurmese.isNotEmpty()) {
                    val burmeseExIndex = findIndex(exBurmese, query, singleChar)
                    if (burmeseExIndex >= 0) return setMatch(outScore, RANK_SUBSTRING_EXAMPLE, 1, burmeseExIndex)
                }
            }

            return false
        }

        private fun findIndex(text: String, query: String, singleChar: Char): Int =
            if (singleChar != '\u0000') text.indexOf(singleChar) else text.indexOf(query)

        private fun containsTerm(terms: List<String>, query: String): Boolean {
            for (i in 0 until terms.size) {
                if (terms[i] == query) return true
            }
            return false
        }

        /**
         * When a bidirectional query has multiple exact Mon headword homographs AND at least one
         * exact Burmese definition match, alternates them at the top (`Mon #1, Burmese #1, Mon #2, ...`)
         * so exact Burmese translations (e.g. `စာင်` for `ကြက်`) are visible on the first screen.
         */
        private fun interleaveExactMatches(scores: LongArray, totalCount: Int) {
            var monEnd = 0
            while (monEnd < totalCount && packedRank(scores[monEnd]) == RANK_EXACT_MON_HEADWORD) {
                monEnd++
            }
            if (monEnd <= 1) return

            var burmeseEnd = monEnd
            while (burmeseEnd < totalCount && packedRank(scores[burmeseEnd]) == RANK_EXACT_BURMESE_MEANING) {
                burmeseEnd++
            }
            if (burmeseEnd == monEnd) return

            val monExact = scores.copyOfRange(0, monEnd)
            val burmeseExact = scores.copyOfRange(monEnd, burmeseEnd)
            var writeIdx = 0
            var m = 0
            var b = 0
            while (m < monExact.size || b < burmeseExact.size) {
                if (m < monExact.size) scores[writeIdx++] = monExact[m++]
                if (b < burmeseExact.size) scores[writeIdx++] = burmeseExact[b++]
            }
        }

        private fun interleaveExactMatchesFallback(scoredMatches: MutableList<RankedEntry>) {
            var monEnd = 0
            while (monEnd < scoredMatches.size && scoredMatches[monEnd].rank == RANK_EXACT_MON_HEADWORD) {
                monEnd++
            }
            if (monEnd <= 1) return

            var burmeseEnd = monEnd
            while (burmeseEnd < scoredMatches.size && scoredMatches[burmeseEnd].rank == RANK_EXACT_BURMESE_MEANING) {
                burmeseEnd++
            }
            if (burmeseEnd == monEnd) return

            val monExact = scoredMatches.subList(0, monEnd).toList()
            val burmeseExact = scoredMatches.subList(monEnd, burmeseEnd).toList()
            var writeIdx = 0
            var m = 0
            var b = 0
            while (m < monExact.size || b < burmeseExact.size) {
                if (m < monExact.size) scoredMatches[writeIdx++] = monExact[m++]
                if (b < burmeseExact.size) scoredMatches[writeIdx++] = burmeseExact[b++]
            }
        }

        private fun shortestWithPrefix(terms: List<String>, prefix: String): Int {
            var shortest = -1
            for (i in 0 until terms.size) {
                val term = terms[i]
                if (term.startsWith(prefix) && (shortest < 0 || term.length < shortest)) {
                    shortest = term.length
                }
            }
            return shortest
        }

        private data class RankedEntry(
            val entry: MonEntry,
            val rank: Int,
            val secondaryScore: Int,
            val tertiaryScore: Int,
            val originalIndex: Int
        ) : Comparable<RankedEntry> {
            override fun compareTo(other: RankedEntry): Int {
                val rankDiff = rank.compareTo(other.rank)
                if (rankDiff != 0) return rankDiff

                val secondaryDiff = secondaryScore.compareTo(other.secondaryScore)
                if (secondaryDiff != 0) return secondaryDiff

                val tertiaryDiff = tertiaryScore.compareTo(other.tertiaryScore)
                if (tertiaryDiff != 0) return tertiaryDiff

                return originalIndex.compareTo(other.originalIndex)
            }
        }
    }
}
