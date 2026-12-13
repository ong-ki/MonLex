package com.monmmdic.app.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.monmmdic.app.data.NewWord
import com.monmmdic.app.data.ThemeMode
import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.ui.DictionaryTab
import com.monmmdic.app.ui.DictionaryUiState
import com.monmmdic.app.ui.components.BackToTopThenHome
import com.monmmdic.app.ui.components.DictionaryHeader
import com.monmmdic.app.ui.components.DictionaryLoadingState
import com.monmmdic.app.ui.components.FavoritesEmptyState
import com.monmmdic.app.ui.components.FilterChipsSection
import com.monmmdic.app.ui.components.ListHeader
import com.monmmdic.app.ui.components.MonEntryCard
import com.monmmdic.app.ui.components.RecentEmptyState
import com.monmmdic.app.ui.components.RecentWordRow
import com.monmmdic.app.ui.components.SearchBarSection
import com.monmmdic.app.ui.components.SearchEmptyState
import com.monmmdic.app.ui.components.SettingsFab
import com.monmmdic.app.ui.components.SettingsFabSize
import com.monmmdic.app.ui.components.TextAction
import com.monmmdic.app.ui.components.isScrolled
import com.monmmdic.app.ui.theme.MonMMDicTheme
import com.monmmdic.app.util.QueryScript
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class) // WindowInsets.isImeVisible
@Composable
fun DictionaryAppScreen(
    uiState: DictionaryUiState,
    onQueryChange: (String) -> Unit = {},
    onClearQuery: () -> Unit = {},
    onApplyNormalizedQuery: () -> Unit = {},
    onSelectTheme: (ThemeMode) -> Unit = {},
    onSelectCategory: (String?) -> Unit = {},
    onSelectLetter: (String) -> Unit = {},
    onSelectVowel: (String) -> Unit = {},
    onSelectAllLetters: () -> Unit = {},
    onResetFilters: () -> Unit = {},
    onSelectTab: (DictionaryTab) -> Unit = {},
    onOpenEntry: (MonEntry) -> Unit = {},
    onGoHome: () -> Unit = {},
    onCloseEntry: () -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onClearRecents: () -> Unit = {},
    onOpenAddWord: () -> Unit = {},
    onCloseAddWord: () -> Unit = {},
    onSaveWord: (NewWord) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val coroutineScope = rememberCoroutineScope()

    // Hoisted LazyListStates per tab so scroll positions persist across tab switches & detail view
    val searchListState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }
    val favoritesListState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }
    val recentListState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState()
    }

    // Hoisted so the filter panel stays as the user left it across tabs, scrolling and detail view
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }

    var menuOpen by remember { mutableStateOf(false) }

    // The panel is at the top of the list and needs the room the keyboard and search bar take.
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val openFilters: () -> Unit = {
        keyboard?.hide()
        focusManager.clearFocus()
        filtersExpanded = true
        coroutineScope.launch { searchListState.scrollToItem(0) }
    }

    // The panel gives way to the words. Every choice in it does this without confirmation.
    val showResults: () -> Unit = {
        focusManager.clearFocus()
        filtersExpanded = false
        searchListState.requestScrollToItem(0)
    }

    val goHome: () -> Unit = {
        focusManager.clearFocus()
        filtersExpanded = false
        searchListState.requestScrollToItem(0)
        onGoHome()
    }

    // Blank Home shows just the title, the search box and recent words.
    val isSearching = uiState.isSearchActive || filtersExpanded
    // Low enough to reach with a thumb; less in landscape, where the keyboard would cover the box.
    // With the status bar above it, a fifth of the height puts the title about a quarter down.
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val homeTitleSpace = if (screenHeight < 480) 24.dp else (screenHeight * 0.2f).dp
    val titleSpace by animateDpAsState(if (isSearching) TopBarSpace else homeTitleSpace, label = "titleSpace")

    val searchSignature = "${uiState.query}\u0000${uiState.selectedCategory.orEmpty()}\u0000${uiState.selectedLetter.orEmpty()}\u0000${uiState.selectedVowel.orEmpty()}"
    var lastSearchSignature by rememberSaveable { mutableStateOf(searchSignature) }
    LaunchedEffect(searchSignature) {
        if (searchSignature != lastSearchSignature) {
            lastSearchSignature = searchSignature
            searchListState.scrollToItem(0)
        }
    }

    // The search bar is hidden with the panel open, so a new query came from another app: show its words
    var lastQuery by rememberSaveable { mutableStateOf(uiState.query) }
    LaunchedEffect(uiState.query) {
        if (uiState.query != lastQuery) {
            lastQuery = uiState.query
            if (uiState.query.isNotBlank()) filtersExpanded = false
        }
    }

    // Derived, so scrolling does not recompose the screen on every frame
    val isReadingDown by remember {
        derivedStateOf { searchListState.isScrolled && searchListState.lastScrolledForward }
    }

    val rootModifier = modifier
        .fillMaxSize()
        .background(colorScheme.background)
        .safeDrawingPadding()

    if (uiState.addWord != null) {
        AddWordScreen(
            state = uiState.addWord,
            onClose = onCloseAddWord,
            onHome = goHome,
            onSave = onSaveWord,
            modifier = rootModifier
        )
        return
    }

    val selectedEntry = uiState.selectedEntry
    if (selectedEntry != null) {
        WordDetailScreen(
            entry = selectedEntry,
            isFavorite = selectedEntry.id in uiState.favoriteIds,
            allEntries = uiState.allEntries,
            backLabel = when (uiState.activeTab) {
                DictionaryTab.SEARCH -> "Search"
                DictionaryTab.FAVORITES -> "Saved"
                DictionaryTab.RECENT -> "History"
            },
            onCloseEntry = onCloseEntry,
            onHome = goHome,
            onOpenRelated = onOpenEntry,
            onToggleFavorite = onToggleFavorite,
            modifier = rootModifier
        )
        return
    }

    val activeListState = when (uiState.activeTab) {
        DictionaryTab.SEARCH -> searchListState
        DictionaryTab.FAVORITES -> favoritesListState
        DictionaryTab.RECENT -> recentListState
    }

    BackToTopThenHome(
        listState = activeListState,
        isCleanHome = uiState.activeTab == DictionaryTab.SEARCH && !isSearching && uiState.query.isEmpty(),
        isPanelOpen = uiState.activeTab == DictionaryTab.SEARCH && filtersExpanded,
        onHome = if (uiState.backOpensFilterGrid(filtersExpanded)) openFilters else goHome
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            // Behind the open menu nothing can be tapped, so screen readers skip it too
            modifier = if (menuOpen) rootModifier.clearAndSetSemantics {} else rootModifier
        ) {
            if (uiState.activeTab == DictionaryTab.SEARCH) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = ScreenMargin, end = ScreenMargin, top = titleSpace, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DictionaryHeader(
                        themeMode = uiState.themeMode,
                        onSelectTheme = onSelectTheme,
                        toggleRise = titleSpace - TopBarSpace
                    )
                    if (!filtersExpanded) {
                        SearchBarSection(
                            query = uiState.query,
                            hasAnontaInput = uiState.hasAnontaInput,
                            normalizedQueryPreview = uiState.normalizedQueryPreview,
                            onQueryChange = onQueryChange,
                            onClearQuery = onClearQuery,
                            onApplyNormalizedQuery = onApplyNormalizedQuery,
                            showFilterIcon = uiState.query.isNotEmpty() || isSearching,
                            hasActiveFilters = uiState.hasActiveFilters,
                            onOpenFilters = openFilters
                        )
                    }
                }
            } else {
                ListHeader(
                    title = if (uiState.activeTab == DictionaryTab.FAVORITES) "Saved" else "History",
                    onBack = { onSelectTab(DictionaryTab.SEARCH) },
                    modifier = Modifier.padding(start = ScreenMargin, end = ScreenMargin, top = 4.dp, bottom = 6.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (uiState.activeTab) {
                    DictionaryTab.SEARCH -> {
                        SearchTabList(
                            uiState = uiState,
                            listState = searchListState,
                            filtersExpanded = filtersExpanded,
                            onSelectLetter = { letter ->
                                showResults()
                                onSelectLetter(letter)
                            },
                            onSelectVowel = { vowel ->
                                showResults()
                                onSelectVowel(vowel)
                            },
                            onSelectAllLetters = {
                                showResults()
                                onSelectAllLetters()
                            },
                            onSelectCategory = { category ->
                                showResults()
                                onSelectCategory(category)
                            },
                            onResetFilters = onResetFilters,
                            onClearQuery = onClearQuery,
                            onOpenEntry = onOpenEntry,
                            onToggleFavorite = onToggleFavorite
                        )
                    }

                    DictionaryTab.FAVORITES -> {
                        FavoritesTabList(
                            uiState = uiState,
                            listState = favoritesListState,
                            onExploreSearch = { onSelectTab(DictionaryTab.SEARCH) },
                            onOpenEntry = onOpenEntry,
                            onToggleFavorite = onToggleFavorite
                        )
                    }

                    DictionaryTab.RECENT -> {
                        RecentTabList(
                            uiState = uiState,
                            listState = recentListState,
                            onExploreSearch = { onSelectTab(DictionaryTab.SEARCH) },
                            onClearRecents = onClearRecents,
                            onOpenEntry = onOpenEntry,
                            onToggleFavorite = onToggleFavorite
                        )
                    }
                }
            }
        }

        if (uiState.activeTab == DictionaryTab.SEARCH) {
            SettingsFab(
                // Out of the way while typing, picking filters or reading down the results
                visible = !WindowInsets.isImeVisible && !filtersExpanded && !isReadingDown,
                expanded = menuOpen,
                onExpandedChange = { menuOpen = it },
                onOpenFilters = openFilters,
                onAddWord = onOpenAddWord,
                onSelectTab = onSelectTab,
                contentPadding = PaddingValues(end = ScreenMargin, bottom = FabBottomSpace)
            )
        }
    }
}

/** Space at the sides of the screens. */
internal val ScreenMargin = 24.dp

/** Space above the top bar. */
private val TopBarSpace = 8.dp

/** Space between the round menu button and the system navigation bar. */
private val FabBottomSpace = 20.dp

/** The History page has the rest. */
private const val HOME_RECENT_COUNT = 5

@Composable
private fun SearchTabList(
    uiState: DictionaryUiState,
    listState: LazyListState,
    filtersExpanded: Boolean,
    onSelectLetter: (String) -> Unit,
    onSelectVowel: (String) -> Unit,
    onSelectAllLetters: () -> Unit,
    onSelectCategory: (String?) -> Unit,
    onResetFilters: () -> Unit,
    onClearQuery: () -> Unit,
    onOpenEntry: (MonEntry) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val results = uiState.filteredEntries

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = ScreenMargin,
            end = ScreenMargin,
            top = 0.dp,
            bottom = FabBottomSpace + SettingsFabSize + 16.dp // The last row can scroll clear of the button
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item(key = "search_filters") {
            FilterChipsSection(
                filtersExpanded = filtersExpanded,
                availableLetters = uiState.availableLetters,
                selectedLetter = uiState.selectedLetter,
                onSelectLetter = onSelectLetter,
                selectedVowel = uiState.selectedVowel,
                onSelectVowel = onSelectVowel,
                onSelectAllLetters = onSelectAllLetters,
                availableCategories = uiState.availableCategories,
                selectedCategory = uiState.selectedCategory,
                onSelectCategory = onSelectCategory,
                isSearchActive = uiState.isSearchActive,
                resultCount = results?.size,
                onResetFilters = onResetFilters
            )
        }

        // Home shows only recent words until the user types or picks a filter.
        if (!uiState.isSearchActive) {
            if (!filtersExpanded && uiState.recentEntries.isNotEmpty()) {
                item(key = "home_recent_title") {
                    Text(
                        text = "Recent",
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .padding(top = 20.dp, bottom = 4.dp)
                            .semantics { heading() }
                    )
                }
                items(
                    items = uiState.recentEntries.take(HOME_RECENT_COUNT),
                    key = { "home_recent_${it.id}" }
                ) { entry ->
                    RecentWordRow(entry = entry, onOpenEntry = onOpenEntry)
                }
            }
            return@LazyColumn
        }

        if (uiState.isLoading) {
            item(key = "search_loading") {
                DictionaryLoadingState()
            }
        } else if (results != null && results.isEmpty()) {
            item(key = "search_empty") {
                SearchEmptyState(
                    query = uiState.query,
                    hasActiveFilters = uiState.hasActiveFilters,
                    onClearAll = {
                        if (uiState.query.isNotBlank()) {
                            onClearQuery()
                        }
                        onResetFilters()
                    }
                )
            }
        } else if (results != null) {
            items(
                items = results,
                key = { it.id },
                contentType = { "entry" } // Rows are reused while scrolling
            ) { entry ->
                MonEntryCard(
                    entry = entry,
                    isFavorite = entry.id in uiState.favoriteIds,
                    onOpenEntry = onOpenEntry,
                    onToggleFavorite = onToggleFavorite,
                    isSearchResult = uiState.query.isNotBlank(),
                    showExample = uiState.query.isNotBlank()
                )
            }
        }
    }
}

@Composable
private fun FavoritesTabList(
    uiState: DictionaryUiState,
    listState: LazyListState,
    onExploreSearch: () -> Unit,
    onOpenEntry: (MonEntry) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = ScreenMargin,
            end = ScreenMargin,
            top = 0.dp,
            bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (uiState.isLoading) {
            item(key = "favorites_loading") {
                DictionaryLoadingState()
            }
        } else if (uiState.favoriteEntries.isEmpty()) {
            item(key = "favorites_empty") {
                FavoritesEmptyState(onExploreClick = onExploreSearch)
            }
        } else {
            items(
                items = uiState.favoriteEntries,
                key = { "fav_${it.id}" },
                contentType = { "entry" }
            ) { entry ->
                MonEntryCard(
                    entry = entry,
                    isFavorite = true,
                    onOpenEntry = onOpenEntry,
                    onToggleFavorite = onToggleFavorite
                )
            }
        }
    }
}

@Composable
private fun RecentTabList(
    uiState: DictionaryUiState,
    listState: LazyListState,
    onExploreSearch: () -> Unit,
    onClearRecents: () -> Unit,
    onOpenEntry: (MonEntry) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = ScreenMargin,
            end = ScreenMargin,
            top = 0.dp,
            bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (uiState.isLoading) {
            item(key = "recent_loading") {
                DictionaryLoadingState()
            }
        } else if (uiState.recentEntries.isEmpty()) {
            item(key = "recent_empty") {
                RecentEmptyState(onExploreClick = onExploreSearch)
            }
        } else {
            item(key = "recent_header") {
                TextAction(
                    text = "Clear history",
                    onClick = onClearRecents,
                    modifier = Modifier.offset(x = (-10).dp) // Lines the text up with the list
                )
            }

            items(
                items = uiState.recentEntries,
                key = { "recent_${it.id}" },
                contentType = { "entry" }
            ) { entry ->
                MonEntryCard(
                    entry = entry,
                    isFavorite = entry.id in uiState.favoriteIds,
                    onOpenEntry = onOpenEntry,
                    onToggleFavorite = onToggleFavorite
                )
            }
        }
    }
}

private val PreviewEntries = listOf(
    MonEntry(
        id = "mon_001",
        monWord = "မ္ၚဵုရအဴ",
        normalizedKey = "မ္ၚဵုရအဴ",
        burmeseMeaning = "မင်္ဂလာပါ",
        partOfSpeech = "နှုတ်ဆက်စကား",
        exampleMon = "မ္ၚဵုရအဴ၊ မံင်မိပ်ဒၟံင်ဟာ။",
        exampleBurmese = "မင်္ဂလာပါ၊ နေကောင်းပါရဲ့လား။",
        category = "နှုတ်ဆက်စကား",
        letter = "မ",
        notes = "ဆင့်ပွားဗျည်း ္ၚ (U+1039 U+105A) ပါဝင်သော မွန်ရိုးရာ နှုတ်ခွန်းဆက်စကား ဖြစ်သည်။"
    ),
    MonEntry(
        id = "mon_010",
        monWord = "သ္ၚိ",
        normalizedKey = "သ္ၚိ",
        burmeseMeaning = "အိမ်",
        partOfSpeech = "နာမ်",
        exampleMon = "သ္ၚိပိုယ်နွံဗဒါဲဘာရ။",
        exampleBurmese = "ကျွန်ုပ်တို့၏အိမ်သည် ကျောင်းအနီးတွင် ရှိပါသည်။",
        category = "နေ့စဉ်ဘဝ",
        letter = "သ",
        notes = "ဆင့်ပွား ္ၚ ပါဝင်သော အခြေခံနာမ် ဖြစ်သည်။"
    ),
    MonEntry(
        id = "mon_011",
        monWord = "ၜိုပ်",
        normalizedKey = "ၜိုပ်",
        burmeseMeaning = "ဟင်္သာ",
        partOfSpeech = "နာမ်",
        exampleMon = "ၜိုပ်ဂှ်ဒှ်သင်္ကေတဂကူမန်ရ။",
        exampleBurmese = "ဟင်္သာသည် မွန်လူမျိုးတို့၏ အမှတ်သင်္ကေတ ဖြစ်သည်။",
        category = "သဘာဝနှင့် တိရစ္ဆာန်",
        letter = "ၜ",
        notes = "မွန်သီးသန့် အက္ခရာ ၜ (U+105C) ဖြင့် စတင်သည်။"
    )
)

@Preview(showBackground = true, name = "Light Calm Matte")
@Composable
private fun DictionaryAppScreenLightPreview() {
    MonMMDicTheme(darkTheme = false) {
        DictionaryAppScreen(
            uiState = DictionaryUiState(
                isLoading = false,
                query = "ဍုၚ်",
                normalizedQueryPreview = "ဍုင်",
                hasAnontaInput = true,
                queryScript = QueryScript.MON_SPECIFIC,
                allEntries = PreviewEntries,
                filteredEntries = PreviewEntries,
                favoriteIds = setOf("mon_001"),
                favoriteEntries = listOf(PreviewEntries.first()),
                availableLetters = listOf("က", "ၚ", "ဍ", "မ", "သ", "ၜ", "ၝ"),
                availableCategories = listOf("နှုတ်ဆက်စကား", "နေ့စဉ်ဘဝ", "သဘာဝနှင့် တိရစ္ဆာန်")
            )
        )
    }
}

@Preview(showBackground = true, name = "Dark Calm Matte")
@Composable
private fun DictionaryAppScreenDarkPreview() {
    MonMMDicTheme(darkTheme = true) {
        DictionaryAppScreen(
            uiState = DictionaryUiState(
                isLoading = false,
                allEntries = PreviewEntries,
                filteredEntries = PreviewEntries,
                favoriteIds = setOf("mon_011"),
                selectedEntry = PreviewEntries.first()
            )
        )
    }
}
