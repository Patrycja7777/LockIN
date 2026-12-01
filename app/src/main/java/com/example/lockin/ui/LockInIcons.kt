package com.example.lockin.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal object LockInIcons {
    private fun outline(name: String, draw: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            path(
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathBuilder = draw,
            )
        }.build()

    val Courses = outline("Kursy") {
        moveTo(3f, 4f); lineTo(9f, 4f); lineTo(12f, 6f); lineTo(15f, 4f); lineTo(21f, 4f)
        lineTo(21f, 19f); lineTo(15f, 19f); lineTo(12f, 21f); lineTo(9f, 19f); lineTo(3f, 19f); close()
        moveTo(12f, 6f); lineTo(12f, 21f)
        moveTo(6f, 9f); lineTo(9f, 9f); moveTo(15f, 9f); lineTo(18f, 9f)
        moveTo(6f, 13f); lineTo(9f, 13f); moveTo(15f, 13f); lineTo(18f, 13f)
    }

    val Statistics = outline("Statystyki") {
        moveTo(3f, 21f); lineTo(21f, 21f)
        moveTo(5f, 17f); lineTo(5f, 12f); lineTo(8f, 12f); lineTo(8f, 17f); close()
        moveTo(11f, 17f); lineTo(11f, 7f); lineTo(14f, 7f); lineTo(14f, 17f); close()
        moveTo(17f, 17f); lineTo(17f, 3f); lineTo(20f, 3f); lineTo(20f, 17f); close()
    }

    val Calendar = outline("Kalendarz") {
        moveTo(4f, 5f); lineTo(20f, 5f); lineTo(20f, 21f); lineTo(4f, 21f); close()
        moveTo(8f, 3f); lineTo(8f, 7f); moveTo(16f, 3f); lineTo(16f, 7f)
        moveTo(4f, 10f); lineTo(20f, 10f)
        moveTo(8f, 14f); lineTo(8.01f, 14f); moveTo(12f, 14f); lineTo(12.01f, 14f)
        moveTo(16f, 14f); lineTo(16.01f, 14f); moveTo(8f, 18f); lineTo(8.01f, 18f)
        moveTo(12f, 18f); lineTo(12.01f, 18f)
    }

    val Personalization = outline("Personalizacja") {
        moveTo(12f, 3f)
        curveTo(7f, 3f, 3f, 7f, 3f, 12f)
        curveTo(3f, 17f, 7f, 21f, 12f, 21f)
        curveTo(15f, 21f, 16f, 19f, 14.5f, 17f)
        curveTo(13.5f, 15.5f, 15f, 14f, 17f, 14f)
        curveTo(20f, 14f, 21f, 12.5f, 21f, 10f)
        curveTo(21f, 6f, 17f, 3f, 12f, 3f); close()
        moveTo(8f, 8f); lineTo(8.01f, 8f)
        moveTo(12f, 6.5f); lineTo(12.01f, 6.5f)
        moveTo(17f, 8.5f); lineTo(17.01f, 8.5f)
        moveTo(6.5f, 13f); lineTo(6.51f, 13f)
    }

    val Previous = outline("Poprzedni") { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) }
    val Next = outline("Następny") { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
    val Add = outline("Dodaj") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
    val Check = outline("Zaliczone") { moveTo(5f, 12f); lineTo(10f, 17f); lineTo(20f, 6f) }
    val Close = outline("Niezaliczone") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val More = outline("Opcje kursu") {
        moveTo(5f, 12f); lineTo(5.01f, 12f)
        moveTo(12f, 12f); lineTo(12.01f, 12f)
        moveTo(19f, 12f); lineTo(19.01f, 12f)
    }
    val Archive = outline("Archiwizuj kurs") {
        moveTo(3f, 3f); lineTo(21f, 3f); lineTo(21f, 7f); lineTo(3f, 7f); close()
        moveTo(5f, 7f); lineTo(5f, 21f); lineTo(19f, 21f); lineTo(19f, 7f)
        moveTo(12f, 10f); lineTo(12f, 17f)
        moveTo(9f, 14f); lineTo(12f, 17f); lineTo(15f, 14f)
    }
    val Reset = outline("Wyzeruj postęp") {
        moveTo(4f, 10f); curveTo(5f, 5f, 10f, 3f, 15f, 5f)
        curveTo(20f, 7f, 22f, 13f, 18f, 18f); curveTo(14f, 23f, 6f, 21f, 4f, 16f)
        moveTo(4f, 4f); lineTo(4f, 10f); lineTo(10f, 10f)
    }
    val Delete = outline("Usuń kurs") {
        moveTo(4f, 6f); lineTo(20f, 6f); moveTo(9f, 6f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 6f)
        moveTo(6f, 6f); lineTo(7f, 21f); lineTo(17f, 21f); lineTo(18f, 6f)
        moveTo(10f, 10f); lineTo(10f, 17f); moveTo(14f, 10f); lineTo(14f, 17f)
    }
}
