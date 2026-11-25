package com.example.lockin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lockin.data.LessonContent

internal val CorrectAnswerColor = Color(0xFF95FF9D)
internal val WrongAnswerColor = Color(0xFFFF5959)
private val automaticTitle = Regex("(?i)(pytanie|materiał)\\s*\\d+")

@Composable
internal fun QuestionStatus(number: Int, completed: Boolean, modifier: Modifier = Modifier, label: String = "Pytanie") {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$label $number", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(
            if (completed) LockInIcons.Check else LockInIcons.Close,
            contentDescription = if (completed) "Zaliczone" else "Niezaliczone",
            tint = if (completed) CorrectAnswerColor else WrongAnswerColor,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun QuestionPrompt(content: LessonContent) {
    if (content.title.isNotBlank() && content.text.isNotBlank() && content.title != content.text && !automaticTitle.matches(content.title.trim())) {
        Text(content.title, style = MaterialTheme.typography.titleMedium)
    }
    val prompt = content.text.ifBlank { content.title }
    if (prompt.isNotBlank()) SelectionContainer { Text(prompt, style = MaterialTheme.typography.titleLarge) }
    if (content.code.isNotBlank()) {
        if (content.language.isNotBlank()) Text("Kod: ${content.language}", style = MaterialTheme.typography.labelLarge)
        SelectionContainer {
            Text(
                content.code, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
internal fun QuizAnswerBoxes(
    itemId: String, content: LessonContent, selected: List<String>, enabled: Boolean,
    checked: Boolean = false, onChange: (List<String>) -> Unit,
) {
    val multiple = content.correctIds.size > 1
    Text(if (multiple) "Zaznacz wszystkie poprawne odpowiedzi." else "Wybierz jedną odpowiedź.", style = MaterialTheme.typography.bodyMedium)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content.options.forEach { option ->
            val chosen = option.id in selected
            val graded = checked && chosen
            val correct = option.id in content.correctIds
            val background = when {
                graded && correct -> CorrectAnswerColor
                graded -> WrongAnswerColor
                chosen -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val foreground = if (graded) contrastingContentColor(background) else MaterialTheme.colorScheme.onSurface
            val border = when {
                graded -> background
                chosen -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
                color = background, contentColor = foreground,
                border = BorderStroke(if (chosen) 1.5.dp else 1.dp, border),
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("answer-$itemId-${option.id}")
                        .toggleable(
                            value = chosen, enabled = enabled, role = if (multiple) Role.Checkbox else Role.RadioButton,
                            onValueChange = {
                                onChange(if (!multiple) listOf(option.id) else if (chosen) selected - option.id else selected + option.id)
                            },
                        ).semantics {
                            if (graded) stateDescription = if (correct) "Poprawna odpowiedź, zaznaczono" else "Niepoprawna odpowiedź, zaznaczono"
                        }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${option.id}. ${option.text}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (chosen) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            if (graded && !correct) LockInIcons.Close else LockInIcons.Check,
                            contentDescription = null, tint = if (graded) foreground else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CorrectAnswerBoxes(itemId: String, content: LessonContent) {
    Text(if (content.correctIds.size > 1) "Poprawne odpowiedzi" else "Poprawna odpowiedź", style = MaterialTheme.typography.labelLarge)
    content.options.filter { it.id in content.correctIds }.forEach { option ->
        Surface(
            color = CorrectAnswerColor, contentColor = contrastingContentColor(CorrectAnswerColor),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().testTag("correct-answer-$itemId-${option.id}")
                .semantics { stateDescription = "Poprawna odpowiedź" },
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(LockInIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("${option.id}. ${option.text}", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
