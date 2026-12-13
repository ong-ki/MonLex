package com.monmmdic.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monmmdic.app.model.PartOfSpeech
import com.monmmdic.app.util.MonScriptNormalizer
import com.monmmdic.app.util.MonVowels
import java.util.Locale

private val DistinctiveMonLetters = setOf("ၚ", "ၛ", "ဍ", "ၜ", "ၝ")

private fun isDistinctiveMonLetter(letter: String): Boolean {
    if (letter in DistinctiveMonLetters) return true
    return letter.any { ch -> MonScriptNormalizer.isMonSpecificChar(ch) }
}

/**
 * The filter panel, unfolded on request, and one quiet line saying what the results are.
 * Every choice is reported, also one that is already selected, as each leads to its results.
 */
@Composable
fun FilterChipsSection(
    filtersExpanded: Boolean,
    availableLetters: List<String>,
    selectedLetter: String?,
    onSelectLetter: (String) -> Unit,
    selectedVowel: String?,
    onSelectVowel: (String) -> Unit,
    onSelectAllLetters: () -> Unit,
    availableCategories: List<String>,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    /** `false` hides everything about results. */
    isSearchActive: Boolean,
    /** `null` while the results are pending. */
    resultCount: Int?,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val results = when (resultCount) {
        null -> null
        1 -> "1 result"
        else -> "%,d results".format(Locale.US, resultCount)
    }

    // Compact rows; Compose still extends small touch targets when hit-testing.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides PillHeight) {
        Column(modifier = modifier.fillMaxWidth()) {
            // Gone at once, so a choice leads straight to its words
            AnimatedVisibility(visible = filtersExpanded, exit = ExitTransition.None) {
                Column(modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TypeMenu(
                            types = availableCategories,
                            selectedType = selectedCategory,
                            onSelect = onSelectCategory,
                            modifier = Modifier.weight(1f, fill = false) // A long type gives way
                        )
                        val isAll = selectedLetter == null && selectedVowel == null
                        MatteFilterChip(
                            label = "All letters",
                            selected = isAll,
                            onClick = onSelectAllLetters,
                            modifier = Modifier.semantics { selected = isAll }
                        )
                    }
                    GridLabel("Consonants", modifier = Modifier.padding(top = 4.dp))
                    LetterGrid(
                        letters = availableLetters,
                        columns = CONSONANT_COLUMNS,
                        selectedLetter = selectedLetter,
                        onSelect = onSelectLetter
                    )
                    GridLabel("Vowels", modifier = Modifier.padding(top = 4.dp))
                    LetterGrid(
                        letters = MonVowels.ORDER,
                        columns = VOWEL_COLUMNS,
                        selectedLetter = selectedVowel,
                        onSelect = onSelectVowel
                    )
                }
            }
            if (isSearchActive && !filtersExpanded) {
                ResultSummary(
                    results = results,
                    filters = listOfNotNull(
                        selectedLetter,
                        selectedVowel?.let { "Vowel $it" },
                        selectedCategory?.let(PartOfSpeech::label)
                    ),
                    onResetFilters = onResetFilters
                )
            }
        }
    }
}

/** Names the filters, so none is ever in effect without being visible. */
@Composable
private fun ResultSummary(results: String?, filters: List<String>, onResetFilters: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = (listOfNotNull(results) + filters).joinToString(" • "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (filters.isNotEmpty()) {
            MatteFilterChip(
                label = "✕",
                selected = false,
                onClick = onResetFilters,
                modifier = Modifier.semantics { contentDescription = "Clear filters" }
            )
        }
    }
}

/** One pill naming the chosen part of speech; the rest are in its menu. */
@Composable
private fun TypeMenu(
    types: List<String>,
    selectedType: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    fun labelOf(type: String?) = type?.let(PartOfSpeech::label) ?: "All types"

    Box(modifier = modifier) {
        MatteFilterChip(
            label = "${labelOf(selectedType)} ▾",
            selected = selectedType != null,
            onClick = { expanded = true },
            modifier = Modifier.semantics { contentDescription = "Word type: ${labelOf(selectedType)}" }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 2.dp,
            border = BorderStroke(1.dp, colorScheme.outline)
        ) {
            (listOf(null) + types).forEach { type ->
                val isSelected = type == selectedType
                DropdownMenuItem(
                    text = {
                        Text(
                            text = labelOf(type) + if (isSelected) "  ✓" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) colorScheme.primary else colorScheme.onSurface
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(type)
                    },
                    modifier = Modifier.semantics { selected = isSelected }
                )
            }
        }
    }
}

@Composable
private fun GridLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() }
    )
}

/** The alphabet is taught in rows of five, so the dictionary's 35 letters fill the grid exactly. */
private const val CONSONANT_COLUMNS = 5

/** Two full rows for the twelve vowels. */
private const val VOWEL_COLUMNS = 6

/** Every letter at once, laid out like the days of a calendar. */
@Composable
private fun LetterGrid(
    letters: List<String>,
    columns: Int,
    selectedLetter: String?,
    onSelect: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        letters.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { letter ->
                    LetterCell(
                        letter = letter,
                        isSelected = letter == selectedLetter,
                        onClick = { onSelect(letter) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // Keeps the cells of a short last row as wide as the others
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun LetterCell(
    letter: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        selected = isSelected,
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) colorScheme.primary else colorScheme.surfaceVariant,
        contentColor = when {
            isSelected -> colorScheme.onPrimary
            isDistinctiveMonLetter(letter) -> colorScheme.primary
            else -> colorScheme.onSurface
        }
    ) {
        Box(modifier = Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
            Text(text = letter, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        }
    }
}

/** The least height of a pill; it grows with large system font sizes. */
private val PillHeight = 30.dp

@Composable
private fun MatteFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    val textColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(PillHeight / 2),
        color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceVariant,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = PillHeight)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false) // It would make the pill taller
                ),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
