package com.monmmdic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monmmdic.app.R
import com.monmmdic.app.model.MonEntry
import com.monmmdic.app.model.PartOfSpeech

/** Long definitions are cut on cards; the detail screen shows them in full. */
private const val BROWSE_MEANING_LINES = 3
private const val SEARCH_MEANING_LINES = 6

/**
 * A plain list row: Mon headword with its part of speech, then the meaning.
 *
 * @param isSearchResult shows more of the meaning, so the matched sense is usually visible.
 * @param showExample shows the first example line, for searches that also match examples.
 */
@Composable
fun MonEntryCard(
    entry: MonEntry,
    isFavorite: Boolean,
    onOpenEntry: (MonEntry) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
    isSearchResult: Boolean = false,
    showExample: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    val meaning = remember(entry) { entry.meaningBySense() }
    val labelSize = MaterialTheme.typography.labelSmall.fontSize
    val headword = remember(entry, colorScheme, labelSize) {
        buildAnnotatedString {
            append(entry.monWord)
            val label = entry.partOfSpeechLabel()
            if (label.isNotBlank()) {
                append("   ")
                withStyle(
                    SpanStyle(
                        color = colorScheme.onSurfaceVariant,
                        fontSize = labelSize,
                        fontWeight = FontWeight.Normal
                    )
                ) { append(label) }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenEntry(entry) }
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 4.dp),
                verticalArrangement = tightMyanmarSpacing()
            ) {
                Text(
                    text = headword,
                    style = MaterialTheme.typography.titleLarge,
                    color = colorScheme.onBackground
                )
                Text(
                    text = meaning,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colorScheme.onSurface,
                    maxLines = if (isSearchResult) SEARCH_MEANING_LINES else BROWSE_MEANING_LINES,
                    overflow = TextOverflow.Ellipsis
                )
                if (showExample && entry.exampleMon.isNotBlank()) {
                    Text(
                        text = entry.exampleMon,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            FavoriteStar(
                isFavorite = isFavorite,
                onClick = { onToggleFavorite(entry.id) }
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colorScheme.outline)
    }
}

/** Part of speech, or the category for imported words that only have that. */
internal fun MonEntry.partOfSpeechLabel(): String =
    PartOfSpeech.label(partOfSpeech.ifBlank { category })

/** One line of the Recent list on the Home screen: just the headword. */
@Composable
fun RecentWordRow(entry: MonEntry, onOpenEntry: (MonEntry) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenEntry(entry) }
            .heightIn(min = 44.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = entry.monWord,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The font reserves far more space above and below a text block than its 1.6x line pitch uses,
 * so stacked texts look detached. This takes back part of it; the gap stays wider than the pitch
 * inside a paragraph, so marks on neighbouring texts cannot touch. Scales with the font size.
 */
@Composable
internal fun tightMyanmarSpacing(overlap: TextUnit = 12.sp): Arrangement.HorizontalOrVertical =
    Arrangement.spacedBy(with(LocalDensity.current) { -overlap.toDp() })

@Composable
internal fun FavoriteStar(
    isFavorite: Boolean,
    onClick: () -> Unit,
    /** Draws the round surface that matches the pill beside it in the top bar of a word. */
    hasSurface: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(value = isFavorite, role = Role.Checkbox, onValueChange = { onClick() })
            .semantics { contentDescription = "Save word" },
        contentAlignment = Alignment.Center
    ) {
        if (hasSurface) {
            Box(
                modifier = Modifier
                    .size(TopBarActionHeight)
                    .background(colorScheme.surfaceVariant, CircleShape)
                    .border(1.dp, colorScheme.outline, CircleShape)
            )
        }
        Icon(
            painter = painterResource(if (isFavorite) R.drawable.ic_star_filled else R.drawable.ic_star),
            contentDescription = null,
            tint = if (isFavorite) colorScheme.tertiary else colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
