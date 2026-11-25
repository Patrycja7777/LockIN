package com.example.lockin.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal fun courseProgressColor(percent: Float): Color {
    val value = percent.coerceIn(0f, 100f)
    val red = Color(0xFFEF4444)
    val yellow = Color(0xFFFACC15)
    val green = Color(0xFF22C55E)
    return if (value <= 50f) lerp(red, yellow, value / 50f)
        else lerp(yellow, green, (value - 50f) / 50f)
}

@Composable
internal fun CourseProgressRing(percent: Int, modifier: Modifier = Modifier) {
    val value = percent.coerceIn(0, 100)
    val animated by animateFloatAsState(value.toFloat(), label = "Postęp kursu")
    val color = courseProgressColor(animated)
    Box(
        modifier.size(80.dp).clearAndSetSemantics {
            contentDescription = "Postęp kursu: $value%"
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..100f)
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 7.dp.toPx()
            val radius = (size.minDimension - stroke) / 2f
            drawCircle(color.copy(alpha = 0.22f), radius = radius, style = Stroke(stroke))
            if (animated > 0f) {
                drawArc(
                    color, startAngle = -90f, sweepAngle = 360f * animated / 100f,
                    useCenter = false, topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            } else {
                // Keep the red starting point visible even for a course at 0%.
                drawCircle(color, radius = stroke / 2f, center = Offset(center.x, stroke / 2f))
            }
        }
        Text("$value%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
