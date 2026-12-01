package com.example.lockin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.lockin.data.FontSizeSetting
import kotlin.math.roundToInt

@Composable
internal fun FontSizeDialog(fontSizeStep: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var selectedStep by rememberSaveable(fontSizeStep) { mutableStateOf(FontSizeSetting.normalize(fontSizeStep)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wielkość czcionki") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Wybrany rozmiar: ${FontSizeSetting.label(selectedStep)}")
                Slider(
                    value = selectedStep.toFloat(),
                    onValueChange = { selectedStep = FontSizeSetting.normalize(it.roundToInt()) },
                    valueRange = FontSizeSetting.MIN_STEP.toFloat()..FontSizeSetting.MAX_STEP.toFloat(),
                    steps = FontSizeSetting.MAX_STEP - FontSizeSetting.MIN_STEP - 1,
                    modifier = Modifier.fillMaxWidth().testTag("font-size-slider").semantics {
                        contentDescription = "Wielkość czcionki"
                        stateDescription = FontSizeSetting.label(selectedStep)
                    },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(FontSizeSetting.label(FontSizeSetting.MIN_STEP), style = MaterialTheme.typography.labelMedium)
                    Text(FontSizeSetting.label(FontSizeSetting.MAX_STEP), style = MaterialTheme.typography.labelMedium)
                }
                Text("Podgląd", style = MaterialTheme.typography.labelLarge)
                FontSizeTheme(selectedStep) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Przykładowy kurs", Modifier.testTag("font-preview-title"),
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            Text(
                                "Opis kursu i treść materiałów.", Modifier.testTag("font-preview-description"),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                "Przykładowa etykieta", Modifier.testTag("font-preview-label"),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                TextButton(onClick = { selectedStep = FontSizeSetting.DEFAULT_STEP }) { Text("Przywróć standardowy") }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(selectedStep) }) { Text("Zapisz") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}
