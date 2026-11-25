package com.example.lockin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lockin.data.CourseKind
import com.example.lockin.data.CourseSummary
import com.example.lockin.data.ExamSession

@Composable
internal fun CourseHeader(
    course: CourseSummary?, index: Int, session: ExamSession?, busy: Boolean, itemsReady: Boolean,
    onBack: () -> Unit, onStartExam: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(
                course?.title ?: "Wczytywanie kursu…",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 52.dp, vertical = 8.dp)
                    .align(Alignment.Center).testTag("course-title"),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onBack, enabled = !busy, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(LockInIcons.Previous, contentDescription = "Wróć")
            }
        }
        if (course != null) {
            val number = if (session != null) {
                if (session.finished) session.itemIds.size else session.index + 1
            } else if (course.total > 0) index.coerceIn(0, course.total - 1) + 1 else 0
            val total = session?.itemIds?.size ?: course.total
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).testTag("course-metadata"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(CourseKind.valueOf(course.kind).label(), style = MaterialTheme.typography.labelLarge)
                    Text("${course.percent()}% • $number/$total", style = MaterialTheme.typography.bodyMedium)
                }
                if (session == null && !course.archived && course.kind == CourseKind.QUIZ.name) {
                    AccentButton(onClick = onStartExam, enabled = !busy && itemsReady) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Rozpocznij egzamin", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text("Pytań: ${ExamSession.questionCount(course.total)} • 30%", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else if (session != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Egzamin", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (session.finished) "${session.correct}/${session.itemIds.size} poprawnych"
                            else "Odpowiedzi: ${session.answers.values.count { it.isNotEmpty() }}/${session.itemIds.size}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        HorizontalDivider()
    }
}
