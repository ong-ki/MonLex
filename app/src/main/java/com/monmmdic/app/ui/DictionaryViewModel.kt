package com.monmmdic.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.monmmdic.app.data.AddWordResult
import com.monmmdic.app.data.DictionaryRepository
import com.monmmdic.app.data.NewWord
import com.monmmdic.app.data.ThemeMode
import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.util.MonScriptNormalizer
import com.monmmdic.app.util.QueryScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * State holder for the offline Mon–Burmese dictionary screen.
 *
 * Updates `query` synchronously on every keystroke so Myanmar/Mon IME composing sequences
 * never jump or lag, while debouncing/conflating background search & ranking smoothly.
 */
class DictionaryViewModel(
    private val repository: DictionaryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DictionaryUiState(
            isLoading = true,
            themeMode = repository.getThemeMode(),
            favoriteIds = repository.getFavoriteIds()
        )
    )
    val uiState: StateFlow<DictionaryUiState> = _uiState.asStateFlow()

    @Volatile
    private var entriesById: Map<String, MonEntry> = emptyMap()

    private var searchJob: Job? = null

    private val loadJob: Job = viewModelScope.launch { showEntries(repository.loadEntries()) }

    init {
        viewModelScope.launch {
            loadJob.join()
            withContext(Dispatchers.Default) { DictionaryRepository.prepareExampleSearch(_uiState.value.allEntries) }
        }
    }

    /** Shows [entries] in every tab, searched with whatever query and filters are current. */
    private suspend fun showEntries(entries: List<MonEntry>) {
        val (idLookup, availableLetters, availableCategories) = withContext(Dispatchers.Default) {
            Triple(
                entries.associateByTo(HashMap(entries.size * 4 / 3 + 1)) { it.id },
                DictionaryRepository.extractAvailableLetters(entries),
                DictionaryRepository.extractAvailableCategories(entries)
            )
        }

        var snapshot: DictionaryUiState
        var filtered: List<MonEntry>?
        do { // Repeat if the user typed or changed a filter meanwhile.
            snapshot = _uiState.value
            filtered = search(entries, snapshot)
        } while (!_uiState.value.hasSameSearchAs(snapshot))

        searchJob?.cancel() // It would search the previous entries.
        entriesById = idLookup
        // Read only now, so a favorite toggled or word opened meanwhile is not lost.
        val favoriteIds = repository.getFavoriteIds()
        val recentIds = repository.getRecentIds()
        _uiState.update { latest ->
            latest.copy(
                isLoading = false,
                allEntries = entries,
                filteredEntries = filtered,
                availableLetters = availableLetters,
                availableCategories = availableCategories,
                favoriteIds = favoriteIds,
                favoriteEntries = entries.filter { it.id in favoriteIds },
                recentEntries = recentIds.mapNotNull { idLookup[it] }
            )
        }
    }

    fun onOpenAddWord() {
        _uiState.update { it.copy(addWord = AddWordState()) }
    }

    fun onCloseAddWord() {
        _uiState.update { if (it.addWord?.isSaving == true) it else it.copy(addWord = null) }
    }

    /** Saves [word], then closes the form and opens the new entry. */
    fun onSaveWord(word: NewWord) {
        if (_uiState.value.addWord?.isSaving != false) return
        _uiState.update { it.copy(addWord = AddWordState(isSaving = true)) }
        viewModelScope.launch {
            loadJob.join()
            val error = try {
                when (val result = repository.addWord(word)) {
                    is AddWordResult.Added -> {
                        showEntries(repository.loadEntries())
                        onOpenEntry(result.entry)
                        null
                    }
                    AddWordResult.Incomplete -> AddWordState.Error.INCOMPLETE
                    AddWordResult.Duplicate -> AddWordState.Error.DUPLICATE
                }
            } catch (_: IOException) {
                AddWordState.Error.SAVE_FAILED
            }
            _uiState.update { it.copy(addWord = error?.let { e -> AddWordState(error = e) }) }
        }
    }

    /** Searches a [query] received through an intent, without waiting for more typing. */
    fun onIncomingQuery(query: String) {
        onQueryChange(query)
        scheduleSearch(debounceMs = 0L)
    }

    /**
     * Synchronously updates the visible search text (preventing Myanmar/Mon IME cursor jumps)
     * and schedules fast debounced search filtering on [Dispatchers.Default]. The text stays as
     * typed; the search itself always treats `ၚ်` as `င်`.
     */
    fun onQueryChange(newQuery: String) {
        if (newQuery == _uiState.value.query) return
        _uiState.update { current ->
            current.copy(
                query = newQuery,
                normalizedQueryPreview = MonScriptNormalizer.normalizeMonScript(newQuery),
                hasAnontaInput = MonScriptNormalizer.containsAnontaNasal(newQuery),
                queryScript = MonScriptNormalizer.detectQueryScript(newQuery)
            )
        }
        scheduleSearch(debounceMs = if (newQuery.isBlank()) 0L else SEARCH_DEBOUNCE_MS)
    }

    fun onClearQuery() {
        var cleared = false
        _uiState.update { current ->
            if (current.query.isEmpty() && !current.hasAnontaInput) {
                current
            } else {
                cleared = true
                current.copy(
                    query = "",
                    normalizedQueryPreview = "",
                    hasAnontaInput = false,
                    queryScript = QueryScript.EMPTY
                )
            }
        }
        if (cleared) {
            scheduleSearch(debounceMs = 0L)
        }
    }

    /**
     * Replaces `Mon - Mon Anonta` final nasal sequences (`ၚ်` -> `င်`) directly in the active query box.
     */
    fun onApplyNormalizedQuery() {
        var applied = false
        _uiState.update { current ->
            val normalized = MonScriptNormalizer.normalizeMonScript(current.query)
            if (normalized == current.query && !current.hasAnontaInput) {
                current
            } else {
                applied = true
                current.copy(
                    query = normalized,
                    normalizedQueryPreview = normalized,
                    hasAnontaInput = MonScriptNormalizer.containsAnontaNasal(normalized),
                    queryScript = MonScriptNormalizer.detectQueryScript(normalized)
                )
            }
        }
        if (applied) {
            scheduleSearch(debounceMs = 0L)
        }
    }

    fun onSelectTheme(mode: ThemeMode) {
        repository.setThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    /** `null` is every word type. */
    fun onSelectCategory(category: String?) = browse { it.copy(selectedCategory = category) }

    fun onSelectLetter(letter: String) = browse { it.copy(selectedLetter = letter) }

    fun onSelectVowel(vowel: String) = browse { it.copy(selectedVowel = vowel) }

    fun onSelectAllLetters() = browse { it.copy(selectedLetter = null, selectedVowel = null) }

    /** Every choice in the filter grid leads to its results, also one that sets no filter. */
    private fun browse(applyChoice: (DictionaryUiState) -> DictionaryUiState) {
        var changed = false
        _uiState.update { current ->
            val next = applyChoice(current).copy(isBrowsing = true)
            changed = !next.hasSameSearchAs(current)
            next
        }
        if (changed) {
            scheduleSearch(debounceMs = 0L)
        }
    }

    fun onResetFilters() {
        var changed = false
        _uiState.update { current ->
            if (!current.hasActiveFilters && !current.isBrowsing) {
                current
            } else {
                changed = true
                current.copy(
                    selectedCategory = null,
                    selectedLetter = null,
                    selectedVowel = null,
                    isBrowsing = false
                )
            }
        }
        if (changed) {
            scheduleSearch(debounceMs = 0L)
        }
    }

    fun onSelectTab(tab: DictionaryTab) {
        _uiState.update { current ->
            if (current.activeTab == tab && current.selectedEntry == null) {
                current
            } else {
                current.copy(
                    activeTab = tab,
                    selectedEntry = null
                )
            }
        }
    }

    /** Where system Back leads in the end, from everywhere. */
    fun onGoHome() {
        _uiState.update { it.atHome() }
        scheduleSearch(debounceMs = 0L) // Cancels a search still running
    }

    fun onOpenEntry(entry: MonEntry) {
        val updatedRecentIds = repository.recordRecentEntry(entry.id)
        _uiState.update { current ->
            val lookup = entriesById.ifEmpty { current.allEntries.associateBy { it.id } }
            val resolvedRecents = updatedRecentIds.mapNotNull { id ->
                lookup[id] ?: if (id == entry.id) entry else null
            }
            current.copy(
                selectedEntry = entry,
                recentEntries = resolvedRecents
            )
        }
    }

    fun onCloseEntry() {
        _uiState.update { current ->
            if (current.selectedEntry == null) {
                current
            } else {
                current.copy(selectedEntry = null)
            }
        }
    }

    fun onToggleFavorite(entryId: String) {
        val updatedFavoriteIds = repository.toggleFavorite(entryId)
        _uiState.update { current ->
            current.copy(
                favoriteIds = updatedFavoriteIds,
                favoriteEntries = current.allEntries.filter { it.id in updatedFavoriteIds }
            )
        }
    }

    fun onClearRecents() {
        repository.clearRecentIds()
        _uiState.update { current ->
            if (current.recentEntries.isEmpty()) {
                current
            } else {
                current.copy(recentEntries = emptyList())
            }
        }
    }

    /** Cancels any running search, so stale results never replace newer ones. */
    private fun scheduleSearch(debounceMs: Long) {
        searchJob?.cancel()
        if (!_uiState.value.isSearchActive) {
            // Dropped at once, so the next search never starts by showing old results.
            _uiState.update { it.copy(filteredEntries = null) }
            return
        }
        if (_uiState.value.isLoading) return

        searchJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val snapshot = _uiState.value
            val results = search(snapshot.allEntries, snapshot)
            _uiState.update { latest ->
                if (latest.hasSameSearchAs(snapshot)) latest.copy(filteredEntries = results) else latest
            }
        }
    }

    private suspend fun search(entries: List<MonEntry>, state: DictionaryUiState): List<MonEntry>? {
        if (!state.isSearchActive) return null
        return withContext(Dispatchers.Default) {
            DictionaryRepository.searchAndFilter(
                entries = entries,
                query = state.query,
                category = state.selectedCategory,
                letter = state.selectedLetter,
                vowel = state.selectedVowel
            )
        }
    }

    private fun DictionaryUiState.hasSameSearchAs(other: DictionaryUiState): Boolean =
        query == other.query &&
            selectedCategory == other.selectedCategory &&
            selectedLetter == other.selectedLetter &&
            selectedVowel == other.selectedVowel &&
            isBrowsing == other.isBrowsing

    class Factory(
        private val repository: DictionaryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(DictionaryViewModel::class.java)) {
                return DictionaryViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS: Long = 40L
    }
}
