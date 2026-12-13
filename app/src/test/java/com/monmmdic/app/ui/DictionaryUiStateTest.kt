package com.monmmdic.app.ui

import com.monmmdic.app.data.ThemeMode
import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.util.QueryScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryUiStateTest {

    @Test
    fun homeIsIdle_withoutQueryOrFilter() {
        assertFalse(DictionaryUiState().isSearchActive)
        assertNull(DictionaryUiState().filteredEntries)
    }

    @Test
    fun blankOrInvisibleQuery_staysIdle() {
        assertFalse(DictionaryUiState(query = "   ").isSearchActive)
        assertFalse(DictionaryUiState(query = "​").isSearchActive)
    }

    @Test
    fun queryOrAnyFilter_activatesSearch() {
        assertTrue(DictionaryUiState(query = "ရေ").isSearchActive)
        assertTrue(DictionaryUiState(selectedLetter = "က").isSearchActive)
        assertTrue(DictionaryUiState(selectedVowel = "ဣ").isSearchActive)
        assertTrue(DictionaryUiState(selectedCategory = "နာမ်").isSearchActive)
    }

    @Test
    fun browsingWithoutAnyFilter_activatesSearch() {
        val allWords = DictionaryUiState(isBrowsing = true)
        assertTrue(allWords.isSearchActive)
        assertFalse(allWords.hasActiveFilters)
        assertFalse(allWords.atHome().isSearchActive)
    }

    @Test
    fun back_opensFilterGridOnlyFromItsResults() {
        val allWords = DictionaryUiState(isBrowsing = true)
        assertTrue(allWords.backOpensFilterGrid(filtersExpanded = false))
        assertTrue(allWords.copy(selectedLetter = "က").backOpensFilterGrid(filtersExpanded = false))
        assertTrue(allWords.copy(selectedCategory = "နာမ်").backOpensFilterGrid(filtersExpanded = false))

        assertFalse(allWords.backOpensFilterGrid(filtersExpanded = true))
        assertFalse(allWords.atHome().backOpensFilterGrid(filtersExpanded = false))
        assertFalse(allWords.copy(activeTab = DictionaryTab.RECENT).backOpensFilterGrid(filtersExpanded = false))
        assertFalse(DictionaryUiState(query = "ရေ").backOpensFilterGrid(filtersExpanded = false))
    }

    @Test
    fun atHome_clearsEverythingOpenAndKeepsTheUsersData() {
        val word = MonEntry("1", "ဍုင်", "ဍုင်", "မြို့။", "", "", "", "", "ဍ")
        val kept = DictionaryUiState(
            isLoading = false,
            themeMode = ThemeMode.DARK,
            allEntries = listOf(word),
            favoriteIds = setOf("1"),
            favoriteEntries = listOf(word),
            recentEntries = listOf(word),
            availableLetters = listOf("ဍ")
        )
        val busy = kept.copy(
            query = "ဍုၚ်",
            normalizedQueryPreview = "ဍုင်",
            hasAnontaInput = true,
            queryScript = QueryScript.MON_SPECIFIC,
            selectedCategory = "နာမ်",
            selectedLetter = "ဍ",
            selectedVowel = "ဥ",
            isBrowsing = true,
            filteredEntries = listOf(word),
            activeTab = DictionaryTab.FAVORITES,
            selectedEntry = word,
            addWord = AddWordState()
        )

        assertEquals(kept, busy.atHome())
        assertFalse(busy.atHome().isSearchActive)
    }
}
