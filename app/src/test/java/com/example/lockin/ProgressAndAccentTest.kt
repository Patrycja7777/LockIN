package com.example.lockin

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.example.lockin.data.AccentColor
import com.example.lockin.ui.courseProgressColor
import org.junit.Assert.*
import org.junit.Test

class ProgressAndAccentTest {
    @Test fun progressUsesRedYellowAndGreenAndBlendsBetweenThem() {
        assertEquals(Color(0xFFEF4444).toArgb(), courseProgressColor(0f).toArgb())
        assertEquals(Color(0xFFFACC15).toArgb(), courseProgressColor(50f).toArgb())
        assertEquals(Color(0xFF22C55E).toArgb(), courseProgressColor(100f).toArgb())
        assertNotEquals(courseProgressColor(0f).toArgb(), courseProgressColor(25f).toArgb())
        assertNotEquals(courseProgressColor(50f).toArgb(), courseProgressColor(25f).toArgb())
        assertNotEquals(courseProgressColor(50f).toArgb(), courseProgressColor(75f).toArgb())
        assertNotEquals(courseProgressColor(100f).toArgb(), courseProgressColor(75f).toArgb())
        for (percent in 1..100) {
            val before = courseProgressColor((percent - 1).toFloat())
            val after = courseProgressColor(percent.toFloat())
            assertTrue(kotlin.math.abs(before.red - after.red) < 0.08f)
            assertTrue(kotlin.math.abs(before.green - after.green) < 0.08f)
            assertTrue(kotlin.math.abs(before.blue - after.blue) < 0.08f)
        }
    }

    @Test fun hexAcceptsAnyOpaqueRgbColorAndRejectsInvalidInput() {
        for (hex in listOf("#000000", "#FFFFFF", "#123456", "#AABBCC", "#FF0000")) {
            assertEquals(hex, AccentColor.hex(AccentColor.argb(hex)))
        }
        assertEquals("#12ABEF", AccentColor.normalize(" 12abef "))
        for (invalid in listOf("", "#GG0000", "#12345", "#1234567", "red", "#FFFFFFFF")) {
            assertNull(AccentColor.normalize(invalid))
        }
    }
}
