package com.monmmdic.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.monmmdic.app.R
import com.monmmdic.app.data.ThemeMode

/**
 * Home title and the Light/Dark switch. [toggleRise] lifts the switch above the title, so it stays
 * in the screen's top corner while the title is lowered.
 */
@Composable
fun DictionaryHeader(
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    toggleRise: Dp = 0.dp
) {
    val colorScheme = MaterialTheme.colorScheme

    // Keeps the bar compact; Compose still extends small touch targets when hit-testing.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Dictionary",
                style = MaterialTheme.typography.displayLarge.copy(fontFamily = FontFamily.Serif),
                color = colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            ThemeToggle(
                themeMode = themeMode,
                onSelectTheme = onSelectTheme,
                // Moved right so the icon lines up with the search bar's edge
                modifier = Modifier.offset(x = 10.dp, y = -toggleRise)
            )
        }
    }
}

/** Shows the theme a tap switches to: a moon while light, a sun while dark. */
@Composable
private fun ThemeToggle(
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSystemDark = isSystemInDarkTheme()
    val isDark = themeMode.isDark(isSystemDark)

    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) { onSelectTheme(themeMode.toggled(isSystemDark)) }
            .semantics {
                contentDescription = if (isDark) "Switch to light theme" else "Switch to dark theme"
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** Top of the Saved and History pages. */
@Composable
fun ListHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        TextAction(
            text = "‹ Search",
            onClick = onBack,
            modifier = Modifier
                .offset(x = (-10).dp) // Lines the text up with the title
                .semantics { contentDescription = "Back to Search" }
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
    }
}
