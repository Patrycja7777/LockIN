package com.example.lockin.data

import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class CourseKind {
    THEORY, CODE, QUIZ;

    fun label(): String = when (this) {
        THEORY -> "Teoria do czytania"
        CODE -> "Kod"
        QUIZ -> "Quiz"
    }
}

@Serializable
data class AnswerOption(val id: String, val text: String)

@Serializable
data class LessonContent(
    val title: String = "",
    val text: String = "",
    val code: String = "",
    val language: String = "",
    val options: List<AnswerOption> = emptyList(),
    val correctIds: List<String> = emptyList(),
    val explanation: String = "",
)

data class ImportItem(val sourceId: String, val content: LessonContent)

data class ImportedCourse(
    val id: String,
    val title: String,
    val kind: CourseKind,
    val items: List<ImportItem>,
    val sourceName: String,
    val warnings: List<String> = emptyList(),
)

object ContentCodec {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun encode(content: LessonContent): String = json.encodeToString(LessonContent.serializer(), content)
    fun decode(value: String): LessonContent = json.decodeFromString(LessonContent.serializer(), value)
}

fun stableHash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

fun isCorrectAnswer(content: LessonContent, selectedIds: Collection<String>): Boolean =
    content.correctIds.isNotEmpty() && selectedIds.toSet() == content.correctIds.toSet()

data class LearningAnswer(
    val selectedIds: List<String> = emptyList(),
    val checked: Boolean = false,
)

@Serializable
data class ExamSession(
    val courseId: String,
    val itemIds: List<String>,
    val answers: Map<String, List<String>> = emptyMap(),
    val index: Int = 0,
    val finished: Boolean = false,
    val correct: Int = 0,
) {
    companion object {
        const val QUESTION_PERCENT = 30

        /** Round up so every non-empty course has at least one exam question. */
        fun questionCount(poolSize: Int): Int = if (poolSize <= 0) 0
            else ((poolSize.toLong() * QUESTION_PERCENT + 99) / 100).toInt()
    }
}
