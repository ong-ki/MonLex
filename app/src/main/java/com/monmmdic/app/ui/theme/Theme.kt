package com.monmmdic.app.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightMatteColorScheme = lightColorScheme(
    primary = MatteBluePrimaryLight,
    onPrimary = MatteOnBluePrimaryLight,
    primaryContainer = MatteBlueContainerLight,
    onPrimaryContainer = MatteOnBlueContainerLight,
    secondary = MatteSlateSecondaryLight,
    onSecondary = MatteCardLight,
    secondaryContainer = MatteStoneChipLight,
    onSecondaryContainer = MatteCharcoalTextLight,
    tertiary = MatteAmberFavoriteLight,
    onTertiary = MatteCardLight,
    tertiaryContainer = MatteAmberContainerLight,
    onTertiaryContainer = MatteOnAmberContainerLight,
    background = MattePaperLight,
    onBackground = MatteCharcoalTextLight,
    surface = MatteCardLight,
    onSurface = MatteCharcoalTextLight,
    surfaceVariant = MatteStoneChipLight,
    onSurfaceVariant = MatteSlateSecondaryLight,
    surfaceContainerLowest = MatteCardLight,
    surfaceContainerLow = MatteSubtlePaperLight,
    surfaceContainer = MatteStoneChipLight,
    surfaceContainerHigh = MatteStoneChipLight,
    surfaceContainerHighest = MatteStoneChipLight,
    outline = MatteHairlineBorderLight,
    outlineVariant = MatteHairlineBorderLight,
    error = MatteErrorLight,
    onError = MatteCardLight
)

private val DarkMatteColorScheme = darkColorScheme(
    primary = MatteBluePrimaryDark,
    onPrimary = MatteOnBluePrimaryDark,
    primaryContainer = MatteBlueContainerDark,
    onPrimaryContainer = MatteOnBlueContainerDark,
    secondary = MatteMutedSecondaryDark,
    onSecondary = MattePaperDark,
    secondaryContainer = MatteStoneChipDark,
    onSecondaryContainer = MatteOffWhiteTextDark,
    tertiary = MatteAmberFavoriteDark,
    onTertiary = MattePaperDark,
    tertiaryContainer = MatteAmberContainerDark,
    onTertiaryContainer = MatteOnAmberContainerDark,
    background = MattePaperDark,
    onBackground = MatteOffWhiteTextDark,
    surface = MatteSurfaceDark,
    onSurface = MatteOffWhiteTextDark,
    surfaceVariant = MatteStoneChipDark,
    onSurfaceVariant = MatteMutedSecondaryDark,
    surfaceContainerLowest = MattePaperDark,
    surfaceContainerLow = MatteSubtlePaperDark,
    surfaceContainer = MatteStoneChipDark,
    surfaceContainerHigh = MatteStoneChipDark,
    surfaceContainerHighest = MatteStoneChipDark,
    outline = MatteHairlineBorderDark,
    outlineVariant = MatteHairlineBorderDark,
    error = MatteErrorDark,
    onError = MattePaperDark
)

@Composable
fun MonMMDicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkMatteColorScheme else LightMatteColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            // The launch color follows the phone, which the in-app theme may override
            window.setBackgroundDrawable(ColorDrawable(colorScheme.background.toArgb()))
            @Suppress("DEPRECATION")
            window.statusBarColor = colorScheme.background.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = colorScheme.background.toArgb()
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MonMMDicTypography,
        content = content
    )
}
