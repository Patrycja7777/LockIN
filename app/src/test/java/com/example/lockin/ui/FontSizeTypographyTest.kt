package com.example.lockin.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import com.example.lockin.data.FontSizeSetting
import org.junit.Assert.*
import org.junit.Test

class FontSizeTypographyTest {
    private fun styles(typography: Typography): List<TextStyle> = with(typography) {
        listOf(
            displayLarge, displayMedium, displaySmall,
            headlineLarge, headlineMedium, headlineSmall,
            titleLarge, titleMedium, titleSmall,
            bodyLarge, bodyMedium, bodySmall,
            labelLarge, labelMedium, labelSmall,
        )
    }

    @Test fun everyTypographyStyleUsesTheSameOffsetAndPreservesItsLineSpacingRatio() {
        val standard = styles(fontSizeTypography(FontSizeSetting.DEFAULT_STEP))
        assertEquals(15, standard.size)
        for (step in FontSizeSetting.MIN_STEP..FontSizeSetting.MAX_STEP) {
            val adjusted = styles(fontSizeTypography(step))
            standard.zip(adjusted).forEach { (base, changed) ->
                assertEquals(base.fontSize.value + FontSizeSetting.offset(step), changed.fontSize.value, 0.001f)
                assertTrue(changed.fontSize.value >= 9f)
                assertEquals(
                    base.lineHeight.value / base.fontSize.value,
                    changed.lineHeight.value / changed.fontSize.value, 0.001f,
                )
                assertEquals(base.fontWeight, changed.fontWeight)
                assertEquals(base.letterSpacing, changed.letterSpacing)
            }
            for (first in standard.indices) for (second in standard.indices) {
                assertEquals(
                    standard[first].fontSize.value - standard[second].fontSize.value,
                    adjusted[first].fontSize.value - adjusted[second].fontSize.value, 0.001f,
                )
            }
        }
    }

    @Test fun explicitSizesFollowTheSameRuleAsHeadingsAndDescriptions() {
        assertEquals(16f, FontSizeSetting.size(14f, 1), 0.001f)
        assertEquals(14f, FontSizeSetting.size(12f, 1), 0.001f)
        assertEquals(15f, FontSizeSetting.size(13f, 1), 0.001f)
        assertEquals(16f / 12f, FontSizeSetting.lineHeight(12f, 16f, 1) / 14f, 0.001f)
        assertEquals(20f / 13f, FontSizeSetting.lineHeight(13f, 20f, 1) / 15f, 0.001f)
    }

    @Test fun rangeAddsASmallerSizeAndUsesTwoPointGapsForLargerSizes() {
        val range = FontSizeSetting.MIN_STEP..FontSizeSetting.MAX_STEP
        assertEquals(listOf(12f, 13f, 14f, 16f, 18f, 20f), range.map { FontSizeSetting.size(14f, it) })
        assertEquals(listOf(9f, 10f, 11f, 13f, 15f, 17f), range.map { FontSizeSetting.size(11f, it) })
        assertEquals(6, range.count())
        assertEquals(6, range.map(FontSizeSetting::label).distinct().size)
        assertEquals(fontSizeTypography(FontSizeSetting.MIN_STEP), fontSizeTypography(Int.MIN_VALUE))
        assertEquals(fontSizeTypography(FontSizeSetting.MAX_STEP), fontSizeTypography(Int.MAX_VALUE))
    }
}
