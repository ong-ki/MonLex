package com.monmmdic.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.monmmdic.app.R

/**
 * Bundled offline Noto Sans Myanmar font family supporting full Unicode Mon & Burmese script
 * including stacked consonant conjuncts (`သ္ၚိ`, `တ္ၚဲ`, `ဒၟံင်`, `ၜိုပ်`, `မ္ၚဵုရအဴ`).
 */
val NotoSansMyanmarFontFamily = FontFamily(
    Font(resId = R.font.noto_sans_myanmar_regular, weight = FontWeight.Normal),
    Font(resId = R.font.noto_sans_myanmar_regular, weight = FontWeight.Medium),
    Font(resId = R.font.noto_sans_myanmar_bold, weight = FontWeight.SemiBold),
    Font(resId = R.font.noto_sans_myanmar_bold, weight = FontWeight.Bold)
)

private val MonMyanmarPlatformTextStyle = PlatformTextStyle(
    includeFontPadding = true
)

private val MonMyanmarLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

/** Relative to the font size, so the ratio holds at every system font scale. */
private const val LINE_HEIGHT_RATIO = 1.6f

private fun monMyanmarTextStyle(
    fontWeight: FontWeight,
    fontSizeSp: Float,
    letterSpacingSp: Float = 0f
): TextStyle = TextStyle(
    fontFamily = NotoSansMyanmarFontFamily,
    fontWeight = fontWeight,
    fontSize = fontSizeSp.sp,
    lineHeight = LINE_HEIGHT_RATIO.em,
    letterSpacing = letterSpacingSp.sp,
    platformStyle = MonMyanmarPlatformTextStyle,
    lineHeightStyle = MonMyanmarLineHeightStyle
)

/**
 * Material3 Typography calibrated with 1.6x line height and `includeFontPadding = true`
 * so tall stacked Mon glyphs and multi-diacritic syllables never clip vertically.
 */
val MonMMDicTypography = Typography(
    displayLarge = monMyanmarTextStyle(
        fontWeight = FontWeight.Bold,
        fontSizeSp = 34f
    ),
    displayMedium = monMyanmarTextStyle(
        fontWeight = FontWeight.Bold,
        fontSizeSp = 30f
    ),
    displaySmall = monMyanmarTextStyle(
        fontWeight = FontWeight.Bold,
        fontSizeSp = 28f
    ),
    headlineLarge = monMyanmarTextStyle(
        fontWeight = FontWeight.Bold,
        fontSizeSp = 28f
    ),
    headlineMedium = monMyanmarTextStyle(
        fontWeight = FontWeight.Bold,
        fontSizeSp = 26f
    ),
    headlineSmall = monMyanmarTextStyle(
        fontWeight = FontWeight.Bold,
        fontSizeSp = 22f
    ),
    titleLarge = monMyanmarTextStyle(
        fontWeight = FontWeight.Bold,
        fontSizeSp = 20f
    ),
    titleMedium = monMyanmarTextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSizeSp = 18f
    ),
    titleSmall = monMyanmarTextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSizeSp = 15f
    ),
    bodyLarge = monMyanmarTextStyle(
        fontWeight = FontWeight.Normal,
        fontSizeSp = 16f
    ),
    bodyMedium = monMyanmarTextStyle(
        fontWeight = FontWeight.Normal,
        fontSizeSp = 14f
    ),
    bodySmall = monMyanmarTextStyle(
        fontWeight = FontWeight.Normal,
        fontSizeSp = 13f
    ),
    labelLarge = monMyanmarTextStyle(
        fontWeight = FontWeight.Medium,
        fontSizeSp = 14f
    ),
    labelMedium = monMyanmarTextStyle(
        fontWeight = FontWeight.Medium,
        fontSizeSp = 13f
    ),
    labelSmall = monMyanmarTextStyle(
        fontWeight = FontWeight.Medium,
        fontSizeSp = 11.5f
    )
)
