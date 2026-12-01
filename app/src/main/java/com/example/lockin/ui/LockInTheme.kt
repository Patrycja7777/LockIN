package com.example.lockin.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.lockin.data.AccentColor
import com.example.lockin.data.FontSizeSetting

private val lockInTypography = Typography(
    headlineLarge = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Normal),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
)

private val LocalFontSizeStep = staticCompositionLocalOf { FontSizeSetting.DEFAULT_STEP }

internal fun fontSizeTypography(step: Int): Typography {
    fun TextStyle.adjusted(): TextStyle = copy(
        fontSize = FontSizeSetting.size(fontSize.value, step).sp,
        lineHeight = FontSizeSetting.lineHeight(fontSize.value, lineHeight.value, step).sp,
    )
    return lockInTypography.copy(
        displayLarge = lockInTypography.displayLarge.adjusted(),
        displayMedium = lockInTypography.displayMedium.adjusted(),
        displaySmall = lockInTypography.displaySmall.adjusted(),
        headlineLarge = lockInTypography.headlineLarge.adjusted(),
        headlineMedium = lockInTypography.headlineMedium.adjusted(),
        headlineSmall = lockInTypography.headlineSmall.adjusted(),
        titleLarge = lockInTypography.titleLarge.adjusted(),
        titleMedium = lockInTypography.titleMedium.adjusted(),
        titleSmall = lockInTypography.titleSmall.adjusted(),
        bodyLarge = lockInTypography.bodyLarge.adjusted(),
        bodyMedium = lockInTypography.bodyMedium.adjusted(),
        bodySmall = lockInTypography.bodySmall.adjusted(),
        labelLarge = lockInTypography.labelLarge.adjusted(),
        labelMedium = lockInTypography.labelMedium.adjusted(),
        labelSmall = lockInTypography.labelSmall.adjusted(),
    )
}

@Composable
internal fun FontSizeTheme(
    step: Int, colorScheme: ColorScheme = MaterialTheme.colorScheme, content: @Composable () -> Unit,
) {
    val normalized = FontSizeSetting.normalize(step)
    val typography = remember(normalized) { fontSizeTypography(normalized) }
    CompositionLocalProvider(LocalFontSizeStep provides normalized) {
        MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
    }
}

@Composable
internal fun appFontSize(baseSp: Int): TextUnit = FontSizeSetting.size(baseSp.toFloat(), LocalFontSizeStep.current).sp

@Composable
internal fun appLineHeight(baseFontSp: Int, baseLineHeightSp: Int): TextUnit =
    FontSizeSetting.lineHeight(baseFontSp.toFloat(), baseLineHeightSp.toFloat(), LocalFontSizeStep.current).sp

@Composable
fun LockInTheme(
    darkTheme: Boolean, accentHex: String = AccentColor.DEFAULT,
    fontSizeStep: Int = FontSizeSetting.DEFAULT_STEP, content: @Composable () -> Unit,
) {
    val base = if (darkTheme) darkColorScheme(
        background = Color(0xFF161616),
        onBackground = Color(0xFFE8E8E8),
        surface = Color(0xFF1B1B1B),
        onSurface = Color(0xFFE8E8E8),
        surfaceVariant = Color(0xFF343434),
        onSurfaceVariant = Color(0xFFC6C6C6),
        surfaceDim = Color(0xFF121212),
        surfaceBright = Color(0xFF3A3A3A),
        surfaceContainerLowest = Color(0xFF111111),
        surfaceContainerLow = Color(0xFF1B1B1B),
        surfaceContainer = Color(0xFF202020),
        surfaceContainerHigh = Color(0xFF292929),
        surfaceContainerHighest = Color(0xFF323232),
        outline = Color(0xFF8A8A8A),
        outlineVariant = Color(0xFF474747),
        inverseSurface = Color(0xFFE6E6E6),
        inverseOnSurface = Color(0xFF2D2D2D),
        surfaceTint = Color(0xFFB3B3B3),
    ) else lightColorScheme()
    val accent = Color(AccentColor.argb(accentHex))
    val onAccent = contrastingContentColor(accent)
    val container = lerp(accent, base.surface, 0.85f)
    FontSizeTheme(
        step = fontSizeStep,
        colorScheme = base.copy(
            primary = accent, onPrimary = onAccent,
            primaryContainer = container, onPrimaryContainer = contrastingContentColor(container),
            secondary = accent, onSecondary = onAccent,
            secondaryContainer = container, onSecondaryContainer = contrastingContentColor(container),
            tertiary = accent, onTertiary = onAccent,
            tertiaryContainer = container, onTertiaryContainer = contrastingContentColor(container),
            surfaceTint = if (darkTheme) base.surfaceTint else accent,
        ),
        content = content,
    )
}

internal fun contrastingContentColor(color: Color): Color =
    if (color.luminance() > 0.179f) Color.Black else Color.White
