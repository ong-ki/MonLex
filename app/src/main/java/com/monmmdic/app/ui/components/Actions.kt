package com.monmmdic.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Height of the pill and the star in the top bar of a word. */
internal val TopBarActionHeight = 36.dp

/** A plain text button in the accent color. */
@Composable
internal fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) colorScheme.primary else colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

/** Low matte pills; the selected one is tinted with the accent color. Pass -1 for no selection. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectorPills(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
        FlowRow(
            modifier = modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            labels.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                Surface(
                    selected = isSelected,
                    onClick = { onSelect(index) },
                    shape = CircleShape,
                    color = if (isSelected) colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent,
                    contentColor = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) colorScheme.primary.copy(alpha = 0.3f) else colorScheme.outline
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 27.dp) // Grows with large system font sizes
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                letterSpacing = 0.3.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false) // Keeps the pill low
                            )
                        )
                    }
                }
            }
        }
    }
}
