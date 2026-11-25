package com.example.lockin.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.lockin.data.AccentColor

private val lockInTypography = Typography(
    headlineLarge = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Normal),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun LockInTheme(darkTheme: Boolean, accentHex: String = AccentColor.DEFAULT, content: @Composable () -> Unit) {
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
    MaterialTheme(
        colorScheme = base.copy(
            primary = accent, onPrimary = onAccent,
            primaryContainer = container, onPrimaryContainer = contrastingContentColor(container),
            secondary = accent, onSecondary = onAccent,
            secondaryContainer = container, onSecondaryContainer = contrastingContentColor(container),
            tertiary = accent, onTertiary = onAccent,
            tertiaryContainer = container, onTertiaryContainer = contrastingContentColor(container),
            surfaceTint = if (darkTheme) base.surfaceTint else accent,
        ),
        typography = lockInTypography,
        content = content,
    )
}

internal fun contrastingContentColor(color: Color): Color =
    if (color.luminance() > 0.179f) Color.Black else Color.White
