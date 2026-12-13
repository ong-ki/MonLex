package com.monmmdic.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.monmmdic.app.R

@Composable
fun DictionaryLoadingState(
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        shape = CardShape,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.5.dp,
                color = colorScheme.primary
            )
            Text(
                text = "Loading dictionary",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun SearchEmptyState(
    query: String,
    hasActiveFilters: Boolean,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    CalmEmptyCard(
        icon = R.drawable.ic_search,
        title = if (query.isNotBlank()) {
            "No results for “$query”"
        } else {
            "No words match these filters"
        },
        description = if (query.isBlank()) {
            "Try a different letter, vowel or word type."
        } else {
            "Check the spelling or try another word."
        },
        actionLabel = if (query.isNotBlank() || hasActiveFilters) {
            "Clear search and filters"
        } else {
            null
        },
        actionIcon = R.drawable.ic_close,
        onAction = onClearAll,
        modifier = modifier
    )
}

@Composable
fun FavoritesEmptyState(
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    CalmEmptyCard(
        icon = R.drawable.ic_star,
        title = "No saved words yet",
        description = "Tap the star on any word to save it here.",
        actionLabel = "Search words",
        actionIcon = R.drawable.ic_search,
        onAction = onExploreClick,
        modifier = modifier
    )
}

@Composable
fun RecentEmptyState(
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    CalmEmptyCard(
        icon = R.drawable.ic_history,
        title = "No history yet",
        description = "Words you open will appear here.",
        actionLabel = "Search words",
        actionIcon = R.drawable.ic_search,
        onAction = onExploreClick,
        modifier = modifier
    )
}

private val CardShape = RoundedCornerShape(24.dp)

@Composable
private fun CalmEmptyCard(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    actionLabel: String?,
    @DrawableRes actionIcon: Int,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    // The font's own padding would make the gaps between the texts uneven
    val evenSpacing = PlatformTextStyle(includeFontPadding = false)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        shape = CardShape,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .background(colorScheme.surfaceVariant, CircleShape)
                    .border(1.dp, colorScheme.outline, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(platformStyle = evenSpacing),
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium.copy(platformStyle = evenSpacing),
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (actionLabel != null) {
                Spacer(modifier = Modifier.height(18.dp))
                Surface(
                    onClick = onAction,
                    modifier = Modifier.semantics { role = Role.Button },
                    shape = CircleShape,
                    color = colorScheme.primary.copy(alpha = 0.1f),
                    contentColor = colorScheme.primary,
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp) // Grows with large system font sizes
                            .padding(start = 14.dp, end = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(actionIcon),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge.copy(platformStyle = evenSpacing)
                        )
                    }
                }
            }
        }
    }
}
