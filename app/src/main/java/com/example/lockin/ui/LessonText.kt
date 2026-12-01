package com.example.lockin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class LessonTextBlock(val text: String, val language: String? = null)

private val codeFence = Regex("^(`{3,}|~{3,})(.*)$")

internal fun parseLessonText(text: String): List<LessonTextBlock> {
    val blocks = mutableListOf<LessonTextBlock>()
    val lines = mutableListOf<String>()
    var fence = ""
    var language: String? = null

    fun flush() {
        val body = lines.joinToString("\n")
        if (body.isNotBlank()) blocks.add(LessonTextBlock(body, language))
        lines.clear()
    }

    text.replace("\r\n", "\n").replace('\r', '\n').lineSequence().forEach { line ->
        val trimmed = line.trimStart()
        if (fence.isEmpty()) {
            val opening = codeFence.matchEntire(trimmed)
            if (opening != null && !(opening.groupValues[1][0] == '`' && '`' in opening.groupValues[2])) {
                flush()
                fence = opening.groupValues[1]
                language = opening.groupValues[2].trim()
            } else lines.add(line)
        } else {
            val marker = trimmed.takeWhile { it == fence[0] }
            if (marker.length >= fence.length && trimmed.drop(marker.length).isBlank()) {
                flush()
                fence = ""
                language = null
            } else lines.add(line)
        }
    }
    flush()
    return blocks
}

@Composable
internal fun LessonText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val blocks = remember(text) { parseLessonText(text) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        blocks.forEach { block ->
            val language = block.language
            if (language == null) SelectionContainer { Text(block.text, style = style) }
            else CodeBlock(block.text, language)
        }
    }
}

@Composable
internal fun CodeBlock(code: String, language: String = "") {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("code-block"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (language.isBlank()) "Kod" else "Kod: $language",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            key(code) {
                SelectionContainer {
                    Text(
                        code, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp,
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    )
                }
            }
        }
    }
}
