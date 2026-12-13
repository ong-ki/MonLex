package com.monmmdic.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monmmdic.app.R
import com.monmmdic.app.model.ExamplePair
import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.model.WordDetail
import com.monmmdic.app.ui.components.BackToTopThenHome
import com.monmmdic.app.ui.components.FavoriteStar
import com.monmmdic.app.ui.components.SelectorPills
import com.monmmdic.app.ui.components.TextAction
import com.monmmdic.app.ui.components.TopBarActionHeight
import com.monmmdic.app.ui.components.partOfSpeechLabel
import com.monmmdic.app.ui.components.tightMyanmarSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * A word laid out like a page: headword, part-of-speech pills, then plain labelled sections.
 * Entries with the same spelling share the page, one pill per part of speech.
 */
@Composable
fun WordDetailScreen(
    entry: MonEntry,
    allEntries: List<MonEntry>,
    isFavorite: Boolean,
    /** Name of the list behind this screen, shown on the back control. */
    backLabel: String,
    onCloseEntry: () -> Unit,
    onHome: () -> Unit,
    onOpenRelated: (MonEntry) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val clipboardManager = LocalClipboardManager.current

    val homographs = remember(entry, allEntries) { WordDetail.homographs(entry, allEntries) }
    val sections = remember(entry, homographs) { WordDetail.sections(entry, homographs) }
    val ownSection = sections.indexOfFirst { it.label == entry.partOfSpeechLabel() }.coerceAtLeast(0)
    var selectedSection by rememberSaveable(entry.id) { mutableIntStateOf(ownSection) }
    val section = sections.getOrNull(selectedSection) ?: sections.first()

    val related by produceState(emptyList<MonEntry>(), homographs, allEntries) {
        value = emptyList()
        value = withContext(Dispatchers.Default) { WordDetail.relatedWords(homographs, allEntries) }
    }

    val detailListState = rememberSaveable(entry.id, saver = LazyListState.Saver) {
        LazyListState()
    }
    BackToTopThenHome(detailListState, onHome = onHome)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ScreenMargin - 10.dp, end = ScreenMargin - 6.dp, top = 4.dp), // The star's touch target is 6 dp wider
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextAction(
                text = "‹ $backLabel",
                onClick = onCloseEntry,
                modifier = Modifier.semantics { contentDescription = "Back to $backLabel" }
            )
            Spacer(modifier = Modifier.weight(1f))
            CopyEntryButton(key = entry.id) { clipboardManager.setText(AnnotatedString(formatEntryForClipboard(entry))) }
            FavoriteStar(
                isFavorite = isFavorite,
                onClick = { onToggleFavorite(entry.id) },
                hasSurface = true
            )
        }

        LazyColumn(
            state = detailListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = ScreenMargin, end = ScreenMargin, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = "headword") {
                Column(verticalArrangement = tightMyanmarSpacing(6.sp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Wraps when long, always leaving room for the button
                        SelectionContainer(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = entry.monWord,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colorScheme.onBackground
                            )
                        }
                        CopyWordButton(key = entry.id) { clipboardManager.setText(AnnotatedString(entry.monWord)) }
                    }
                    if (sections.size > 1 || section.label.isNotBlank()) {
                        SelectorPills(
                            labels = sections.map { it.label.ifBlank { "Other" } },
                            selectedIndex = sections.indexOf(section),
                            onSelect = { selectedSection = it }
                        )
                    }
                }
            }

            item(key = "definitions") {
                DetailSection(
                    title = "DEFINITIONS",
                    count = section.definitions.size,
                    modifier = Modifier.padding(top = 12.dp) // Sets the word apart from its sections
                ) {
                    section.definitions.forEachIndexed { index, definition ->
                        SelectionContainer {
                            Text(
                                text = buildAnnotatedString {
                                    if (section.definitions.size > 1) {
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                            append("${index + 1}.  ")
                                        }
                                    }
                                    append(definition)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            if (section.examples.isNotEmpty()) {
                item(key = "examples") {
                    DetailSection(title = "EXAMPLES", count = section.examples.size) {
                        // Looser than the lines of one example, so the pairs stay apart
                        Column(verticalArrangement = tightMyanmarSpacing(8.sp)) {
                            section.examples.forEach { ExampleText(it) }
                        }
                    }
                }
            }

            if (related.isNotEmpty()) {
                item(key = "related") {
                    DetailSection(title = "RELATED", count = related.size) {
                        RelatedWords(words = related, onOpen = onOpenRelated)
                    }
                }
            }

            if (section.origins.isNotEmpty()) {
                item(key = "origin") {
                    DetailSection(title = "ORIGIN") {
                        Text(
                            text = section.origins.joinToString("\n"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onBackground
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSection(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = tightMyanmarSpacing()
    ) {
        Text(
            text = buildAnnotatedString {
                append(title)
                if (count != null && count > 1) {
                    withStyle(SpanStyle(color = colorScheme.onSurfaceVariant, fontWeight = FontWeight.Normal)) {
                        append("  $count")
                    }
                }
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        content()
    }
}

@Composable
private fun ExampleText(example: ExamplePair) {
    val colorScheme = MaterialTheme.colorScheme

    SelectionContainer {
        // One text, so a sentence and its translation stay closer together than two examples.
        Text(
            text = buildAnnotatedString {
                append(example.mon)
                if (example.mon.isNotEmpty() && example.burmese.isNotEmpty()) append("\n")
                withStyle(SpanStyle(color = colorScheme.onSurfaceVariant)) { append(example.burmese) }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onBackground
        )
    }
}

/** Two columns of plain links. */
@Composable
private fun RelatedWords(words: List<MonEntry>, onOpen: (MonEntry) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = tightMyanmarSpacing(6.sp)) {
        words.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { word ->
                    Text(
                        text = word.monWord,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(role = Role.Button) { onOpen(word) }
                    )
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

/** The pill in the top bar, for the word with its meaning and example. */
@Composable
private fun CopyEntryButton(key: String, onCopy: () -> Unit) {
    CopyButton(key = key, description = "Copy whole entry", onCopy = onCopy) { copied ->
        Row(
            modifier = Modifier
                .heightIn(min = TopBarActionHeight)
                .padding(start = 12.dp, end = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CopyIcon(copied, size = 16.dp)
            Text(
                text = if (copied) "Copied" else "Copy",
                style = MaterialTheme.typography.labelMedium.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false) // Keeps the pill low
                ),
                maxLines = 1
            )
        }
    }
}

/** The small circle beside the headword, for the word alone. */
@Composable
private fun CopyWordButton(key: String, onCopy: () -> Unit) {
    CopyButton(key = key, description = "Copy word", onCopy = onCopy) { copied ->
        Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            CopyIcon(copied, size = 14.dp)
        }
    }
}

@Composable
private fun CopyIcon(copied: Boolean, size: Dp) {
    Icon(
        painter = painterResource(if (copied) R.drawable.ic_check else R.drawable.ic_copy),
        contentDescription = null,
        modifier = Modifier.size(size)
    )
}

/** Copies on tap and confirms it for a moment, with [content] drawn for `copied`. */
@Composable
private fun CopyButton(
    key: String,
    description: String,
    onCopy: () -> Unit,
    content: @Composable (copied: Boolean) -> Unit
) {
    var copyCount by remember(key) { mutableIntStateOf(0) }
    var isCopied by remember(key) { mutableStateOf(false) }

    LaunchedEffect(key, copyCount) {
        if (copyCount > 0) {
            isCopied = true
            delay(1500L)
            isCopied = false
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        if (isCopied) colorScheme.primaryContainer else colorScheme.surfaceVariant,
        label = "copyContainer"
    )

    Surface(
        onClick = {
            onCopy()
            copyCount += 1
        },
        modifier = Modifier.semantics {
            role = Role.Button
            contentDescription = if (isCopied) "Copied" else description
        },
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, colorScheme.outline)
    ) {
        AnimatedContent(
            targetState = isCopied,
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false)
            },
            contentAlignment = Alignment.Center,
            label = "copyFeedback"
        ) { copied ->
            CompositionLocalProvider(
                LocalContentColor provides if (copied) colorScheme.onPrimaryContainer else colorScheme.onSurface
            ) {
                content(copied)
            }
        }
    }
}

private fun formatEntryForClipboard(entry: MonEntry): String {
    return buildString {
        append(entry.monWord)
        val label = entry.partOfSpeechLabel()
        if (label.isNotBlank()) append(" ($label)")
        appendLine()
        append("Meaning: ")
        append(entry.burmeseMeaning)
        if (entry.exampleMon.isNotBlank()) {
            appendLine()
            append("Example (Mon): ")
            append(entry.exampleMon)
        }
        if (entry.exampleBurmese.isNotBlank()) {
            appendLine()
            append("Example (Burmese): ")
            append(entry.exampleBurmese)
        }
    }
}
