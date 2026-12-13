package com.monmmdic.app.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class DictionaryPerformanceBenchmarkTest {

    @Test
    fun benchmarkLoadAndSearchPerformance() {
        val asset = File(System.getProperty("packedDictionary")!!)

        // 1. Cold load (first execution in fresh test worker JVM)
        val coldLoadStart = System.nanoTime()
        val coldEntries = runBlocking { DictionaryRepository.readPackedEntries(asset.inputStream()) }
        val coldLoadMs = (System.nanoTime() - coldLoadStart) / 1_000_000.0
        assertEquals(17_329, coldEntries.size)

        // 2. Cold example-search preparation (lazy normalization of exampleMon/exampleBurmese)
        val coldExamplePrepStart = System.nanoTime()
        DictionaryRepository.prepareExampleSearch(coldEntries)
        val coldExamplePrepMs = (System.nanoTime() - coldExamplePrepStart) / 1_000_000.0

        // 3. Warmed-up load (5 warmup runs + 10 measured runs)
        repeat(5) {
            runBlocking { DictionaryRepository.readPackedEntries(asset.inputStream()) }
        }
        val warmLoadTimesMs = DoubleArray(10) {
            val t0 = System.nanoTime()
            val loaded = runBlocking { DictionaryRepository.readPackedEntries(asset.inputStream()) }
            DictionaryRepository.prepareExampleSearch(loaded)
            (System.nanoTime() - t0) / 1_000_000.0
        }.sorted()

        val warmLoadWithoutExMs = DoubleArray(10) {
            val t0 = System.nanoTime()
            runBlocking { DictionaryRepository.readPackedEntries(asset.inputStream()) }
            (System.nanoTime() - t0) / 1_000_000.0
        }.sorted()

        // 4. Search benchmarks (warmed JIT on coldEntries which already have searchKeys + exampleKeys)
        val queries = listOf(
            "က" to SearchDirection.BOTH,
            "ကြက်" to SearchDirection.BOTH,
            "ရေ" to SearchDirection.BOTH,
            "အိမ်" to SearchDirection.BOTH,
            "ဍုၚ်" to SearchDirection.BOTH,
            "ဥပုသ်သီလ" to SearchDirection.BOTH
        )

        // Warmup search JIT
        repeat(5) {
            for ((q, dir) in queries) {
                DictionaryRepository.searchAndFilter(coldEntries, q, direction = dir)
            }
        }

        val searchResults = LinkedHashMap<String, Triple<Int, Double, Double>>()
        for ((q, dir) in queries) {
            var count = 0
            val times = DoubleArray(20) {
                val t0 = System.nanoTime()
                val res = DictionaryRepository.searchAndFilter(coldEntries, q, direction = dir)
                val dt = (System.nanoTime() - t0) / 1_000_000.0
                count = res.size
                dt
            }.sorted()
            val median = (times[9] + times[10]) / 2.0
            val avg = times.average()
            searchResults[q] = Triple(count, median, avg)
        }

        // Verify key ranking invariant
        val kyetTop2 = DictionaryRepository.searchAndFilter(coldEntries, "ကြက်").take(2).map { it.monWord }
        assertTrue("Expected စာင် in top 2 for ကြက်, got $kyetTop2", "စာင်" in kyetTop2)

        println("==== BENCHMARK REPORT ====")
        println(String.format(Locale.US, "Cold readPackedEntries (17,329): %.2f ms", coldLoadMs))
        println(String.format(Locale.US, "Cold prepareExampleSearch:       %.2f ms", coldExamplePrepMs))
        println(String.format(Locale.US, "Cold total (load + examples):    %.2f ms", coldLoadMs + coldExamplePrepMs))
        println(String.format(Locale.US, "Warm readPackedEntries median:   %.2f ms (avg %.2f ms)", (warmLoadWithoutExMs[4] + warmLoadWithoutExMs[5]) / 2.0, warmLoadWithoutExMs.average()))
        println(String.format(Locale.US, "Warm total (+examples) median:   %.2f ms (avg %.2f ms)", (warmLoadTimesMs[4] + warmLoadTimesMs[5]) / 2.0, warmLoadTimesMs.average()))
        for ((q, stats) in searchResults) {
            println(String.format(Locale.US, "Search %-12s -> %5d hits | median: %6.3f ms | avg: %6.3f ms", "'$q'", stats.first, stats.second, stats.third))
        }
        println("==========================")
    }
}
