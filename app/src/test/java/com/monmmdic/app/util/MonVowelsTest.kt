package com.monmmdic.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MonVowelsTest {

    private fun assertVowels(word: String, vararg vowels: String) =
        assertEquals(word, setOf(*vowels), MonVowels.ofFirstSyllable(word))

    @Test
    fun eachVowel_isItself() {
        assertEquals(12, MonVowels.ORDER.distinct().size)
        MonVowels.ORDER.forEach { assertVowels(it, it) }
    }

    @Test
    fun signs_matchTheirIndependentVowel() {
        assertVowels("ကတ်", "အ")
        assertVowels("အှ်", "အ")
        assertVowels("ကာ", "အာ")
        assertVowels("ခါ်", "အာ")
        assertVowels("ကဳ", "ဣဳ")
        assertVowels("အီ", "ဣဳ")
        assertVowels("အု", "ဥ")
        assertVowels("အူ", "ဥု")
        assertVowels("ဥူ", "ဥု")
        assertVowels("အော်", "ဩ")
        assertVowels("ခေါဇဴ", "ဩ")
        assertVowels("စှ်ေစး", "ဨ")
    }

    @Test
    fun combinedSigns_matchEveryVowelWritten() {
        assertVowels("ကို", "ဣ", "ဥ")
        assertVowels("ကဵု", "ဥ")
        assertVowels("ကောံ", "ဩ", "အံ")
        assertVowels("အာဲ", "အာ", "အဲ")
    }

    @Test
    fun onlyTheFirstSyllableCounts() {
        assertVowels("သ္ၚိ", "ဣ")
        assertVowels("မ္ၚဵုရအဴ", "ဥ")
        assertVowels("ကလာ", "အ")
        assertVowels("abc")
        assertVowels("")
    }
}
