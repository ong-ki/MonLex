package com.monmmdic.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.monmmdic.app.R
import com.monmmdic.app.ui.DictionaryTab

internal val SettingsFabSize = 56.dp

private class MenuAction(val label: String, @DrawableRes val icon: Int, val onClick: () -> Unit)

/**
 * Round button near the bottom corner of Home. It raises a stack of pills for everything secondary
 * and dims the screen behind them, so this fills the whole screen, system bars included.
 */
@Composable
internal fun SettingsFab(
    visible: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenFilters: () -> Unit,
    onAddWord: () -> Unit,
    onSelectTab: (DictionaryTab) -> Unit,
    /** Space between the button and the safe area's edges. */
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val isOpen = expanded && visible
    LaunchedEffect(visible) { if (!visible) onExpandedChange(false) }
    BackHandler(enabled = isOpen) { onExpandedChange(false) }

    val actions = listOf(
        MenuAction("Filter", R.drawable.ic_tune, onOpenFilters),
        MenuAction("Add word", R.drawable.ic_add, onAddWord),
        MenuAction("Saved", R.drawable.ic_star) { onSelectTab(DictionaryTab.FAVORITES) },
        MenuAction("History", R.drawable.ic_history) { onSelectTab(DictionaryTab.RECENT) }
    )

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(visible = isOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
                    .clickable(interactionSource = null, indication = null) { onExpandedChange(false) }
                    .semantics { contentDescription = "Close menu" }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .safeDrawingPadding()
                .padding(contentPadding),
            horizontalAlignment = Alignment.End
        ) {
            Column(
                modifier = Modifier.padding(end = PillInset, bottom = 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                actions.forEachIndexed { index, action ->
                    // Rising from the button, so the nearest pill comes first
                    val delay = (actions.lastIndex - index) * STAGGER_MS
                    AnimatedVisibility(
                        visible = isOpen,
                        enter = fadeIn(tween(ENTER_MS, delay)) +
                            slideInVertically(tween(ENTER_MS, delay)) { it / 2 } +
                            scaleIn(tween(ENTER_MS, delay), 0.85f, TransformOrigin(1f, 1f)),
                        exit = fadeOut(tween(EXIT_MS))
                    ) {
                        ActionPill(action, onClick = { onExpandedChange(false); action.onClick() })
                    }
                }
            }
            AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
                MenuButton(isOpen = isOpen, onClick = { onExpandedChange(!isOpen) })
            }
        }
    }
}

/** The gear turns into a cross while the menu is open. */
@Composable
private fun MenuButton(isOpen: Boolean, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val openness by animateFloatAsState(if (isOpen) 1f else 0f, tween(ENTER_MS), label = "menuOpenness")

    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(SettingsFabSize)
            .semantics {
                role = Role.Button
                contentDescription = if (isOpen) "Close menu" else "Menu"
            },
        shape = CircleShape,
        color = colorScheme.surface,
        contentColor = colorScheme.onSurfaceVariant,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, colorScheme.outline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        rotationZ = 90f * openness
                        alpha = 1f - openness
                    }
            )
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        rotationZ = 90f * (openness - 1f)
                        alpha = openness
                    }
            )
        }
    }
}

/** The icons of all pills line up above the middle of the button. */
@Composable
private fun ActionPill(action: MenuAction, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        onClick = onClick,
        modifier = Modifier.semantics { role = Role.Button },
        shape = CircleShape,
        color = colorScheme.surface,
        contentColor = colorScheme.onSurface,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = BadgeInset, top = BadgeInset, bottom = BadgeInset),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = action.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Box(
                modifier = Modifier
                    .size(BadgeSize)
                    .background(colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(action.icon),
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private val BadgeSize = 34.dp
private val BadgeInset = 5.dp
private val PillInset = SettingsFabSize / 2 - BadgeSize / 2 - BadgeInset

private const val SCRIM_ALPHA = 0.4f
private const val ENTER_MS = 200
private const val EXIT_MS = 120
private const val STAGGER_MS = 35
