package com.monmmdic.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/**
 * The one rule for system Back, used by every screen: scroll to the top if not there yet, else
 * [onHome]. At the top with [isCleanHome] there is nowhere left to go, so Back leaves the app.
 * With [isPanelOpen] the first item is a tall panel, and anywhere it is in view counts as the top.
 */
@Composable
fun BackToTopThenHome(
    listState: LazyListState,
    isCleanHome: Boolean = false,
    isPanelOpen: Boolean = false,
    onHome: () -> Unit
) {
    val isScrolled by remember(listState, isPanelOpen) {
        derivedStateOf { if (isPanelOpen) listState.firstVisibleItemIndex > 0 else listState.isScrolled }
    }
    BackToTopThenHome(isScrolled, isCleanHome, scrollToTop = { listState.scrollToTop() }, onHome)
}

@Composable
fun BackToTopThenHome(scrollState: ScrollState, onHome: () -> Unit) {
    val isScrolled by remember(scrollState) { derivedStateOf { scrollState.value > 0 } }
    BackToTopThenHome(isScrolled, isCleanHome = false, scrollToTop = { scrollState.animateScrollTo(0) }, onHome)
}

@Composable
private fun BackToTopThenHome(
    isScrolled: Boolean,
    isCleanHome: Boolean,
    scrollToTop: suspend () -> Unit,
    onHome: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    BackHandler(enabled = isScrolled || !isCleanHome) {
        if (isScrolled) coroutineScope.launch { scrollToTop() } else onHome()
    }
}

val LazyListState.isScrolled: Boolean
    get() = firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 0

/** From far down jumps near the top first, so thousands of rows are not laid out on the way. */
private suspend fun LazyListState.scrollToTop() {
    if (firstVisibleItemIndex > SMOOTH_SCROLL_ROWS) scrollToItem(SMOOTH_SCROLL_ROWS)
    animateScrollToItem(0)
}

private const val SMOOTH_SCROLL_ROWS = 10
