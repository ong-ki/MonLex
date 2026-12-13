package com.monmmdic.app.ui

import com.monmmdic.app.data.ThemeMode
import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.util.MonScriptNormalizer
import com.monmmdic.app.util.QueryScript

enum class DictionaryTab {
    SEARCH,
    FAVORITES,
    RECENT
}

/** The open Add word form. */
data class AddWordState(
    val isSaving: Boolean = false,
    val error: Error? = null
) {
    enum class Error { INCOMPLETE, DUPLICATE, SAVE_FAILED }
}

data class DictionaryUiState(
    val isLoading: Boolean = true,
    val query: String = "",
    val normalizedQueryPreview: String = "",
    val hasAnontaInput: Boolean = false,
    val queryScript: QueryScript = QueryScript.EMPTY,
    val selectedCategory: String? = null,
    val selectedLetter: String? = null,
    /** One of [com.monmmdic.app.util.MonVowels.ORDER]. */
    val selectedVowel: String? = null,
    /** A choice in the filter grid asked for results; with no filter set, for every word. */
    val isBrowsing: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val activeTab: DictionaryTab = DictionaryTab.SEARCH,
    val allEntries: List<MonEntry> = emptyList(),
    /** Matches for the current search; `null` while there is no search or its first results are pending. */
    val filteredEntries: List<MonEntry>? = null,
    val favoriteIds: Set<String> = emptySet(),
    val favoriteEntries: List<MonEntry> = emptyList(),
    val recentEntries: List<MonEntry> = emptyList(),
    val selectedEntry: MonEntry? = null,
    val availableCategories: List<String> = emptyList(),
    val availableLetters: List<String> = emptyList(),
    /** `null` while the Add word form is closed. */
    val addWord: AddWordState? = null
) {
    val hasActiveFilters: Boolean
        get() = selectedLetter != null || selectedVowel != null || selectedCategory != null

    /** At the top of the results of a filter, Back leads to the filter grid it was picked from. */
    fun backOpensFilterGrid(filtersExpanded: Boolean): Boolean =
        activeTab == DictionaryTab.SEARCH && !filtersExpanded && isBrowsing

    /** The clean Home screen: no word, form, page, query or filter open. */
    fun atHome(): DictionaryUiState = copy(
        activeTab = DictionaryTab.SEARCH,
        selectedEntry = null,
        addWord = null,
        query = "",
        normalizedQueryPreview = "",
        hasAnontaInput = false,
        queryScript = QueryScript.EMPTY,
        selectedCategory = null,
        selectedLetter = null,
        selectedVowel = null,
        isBrowsing = false,
        filteredEntries = null
    )

    /** `false` on the calm Home screen: nothing searchable typed or picked in the filter grid. */
    val isSearchActive: Boolean
        get() = isBrowsing || hasActiveFilters ||
            MonScriptNormalizer.normalizeForSearch(query).isNotEmpty()
}
