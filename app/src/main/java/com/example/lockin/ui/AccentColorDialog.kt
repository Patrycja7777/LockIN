package com.example.lockin.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.lockin.data.AccentColor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun AccentColorDialog(accentHex: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val initial = remember(accentHex) {
        FloatArray(3).also { AndroidColor.colorToHSV(AccentColor.argb(accentHex), it) }
    }
    var hue by rememberSaveable(accentHex) { mutableStateOf(initial[0]) }
    var saturation by rememberSaveable(accentHex) { mutableStateOf(initial[1]) }
    var brightness by rememberSaveable(accentHex) { mutableStateOf(initial[2]) }
    var hexInput by rememberSaveable(accentHex) { mutableStateOf(accentHex) }
    val validHex = AccentColor.normalize(hexInput)
    val preview = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))

    fun pickColor(newHue: Float = hue, newSaturation: Float = saturation, newBrightness: Float = brightness) {
        hue = newHue
        saturation = newSaturation
        brightness = newBrightness
        hexInput = AccentColor.hex(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kolor akcentów") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Dotknij koła lub przeciągnij znacznik, aby wybrać kolor.")
                ColorWheel(hue, saturation, brightness) { h, s -> pickColor(h, s) }
                Text("Jasność")
                Slider(
                    value = brightness, onValueChange = { pickColor(newBrightness = it) },
                    modifier = Modifier.semantics { contentDescription = "Jasność koloru" },
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { input ->
                        hexInput = input.take(7)
                        AccentColor.normalize(hexInput)?.let { hex ->
                            val hsv = FloatArray(3)
                            AndroidColor.colorToHSV(AccentColor.argb(hex), hsv)
                            hue = hsv[0]; saturation = hsv[1]; brightness = hsv[2]
                        }
                    },
                    label = { Text("Kod HEX") }, singleLine = true,
                    isError = validHex == null,
                    supportingText = { Text(if (validHex == null) "Wpisz 6 cyfr koloru, np. #6750A4." else "Możesz też wpisać własny kod #RRGGBB.") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(color = preview, contentColor = contrastingContentColor(preview), shape = MaterialTheme.shapes.medium) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Podgląd")
                        Text(validHex ?: AccentColor.hex(preview.toArgb()))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { validHex?.let(onSave) }, enabled = validHex != null) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun ColorWheel(hue: Float, saturation: Float, brightness: Float, onChange: (Float, Float) -> Unit) {
    val currentOnChange by rememberUpdatedState(onChange)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.sizeIn(maxWidth = 248.dp, maxHeight = 248.dp).fillMaxWidth().aspectRatio(1f)
                .semantics {
                    contentDescription = "Koło kolorów"
                    stateDescription = "Odcień ${hue.toInt()} stopni, nasycenie ${(saturation * 100).toInt()} procent"
                    customActions = listOf(
                        CustomAccessibilityAction("Zwiększ odcień") { onChange((hue + 10f) % 360f, saturation); true },
                        CustomAccessibilityAction("Zmniejsz odcień") { onChange((hue + 350f) % 360f, saturation); true },
                        CustomAccessibilityAction("Zwiększ nasycenie") { onChange(hue, (saturation + 0.1f).coerceAtMost(1f)); true },
                        CustomAccessibilityAction("Zmniejsz nasycenie") { onChange(hue, (saturation - 0.1f).coerceAtLeast(0f)); true },
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = minOf(size.width, size.height) / 2f - 8.dp.toPx()
                        if ((down.position - center).getDistance() > radius) return@awaitEachGesture
                        fun pick(position: Offset) {
                            val offset = position - center
                            val h = ((Math.toDegrees(atan2(offset.y.toDouble(), offset.x.toDouble())) + 360.0) % 360.0).toFloat()
                            currentOnChange(h, (offset.getDistance() / radius).coerceIn(0f, 1f))
                        }
                        pick(down.position)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            pick(change.position)
                            change.consume()
                        } while (change.pressed)
                    }
                },
        ) {
            val radius = size.minDimension / 2f - 8.dp.toPx()
            drawCircle(
                Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red), center),
                radius = radius,
            )
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center, radius), radius = radius)
            drawCircle(Color.Black.copy(alpha = 1f - brightness), radius = radius)
            val radians = Math.toRadians(hue.toDouble())
            val marker = center + Offset(
                (cos(radians) * radius * saturation).toFloat(), (sin(radians) * radius * saturation).toFloat(),
            )
            drawCircle(Color.Black, radius = 7.dp.toPx(), center = marker, style = Stroke(4.dp.toPx()))
            drawCircle(Color.White, radius = 7.dp.toPx(), center = marker, style = Stroke(2.dp.toPx()))
        }
    }
}
