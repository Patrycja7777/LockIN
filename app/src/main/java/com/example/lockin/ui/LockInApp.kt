package com.example.lockin.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lockin.ImportRequest
import com.example.lockin.MainViewModel
import com.example.lockin.data.ContentCodec
import com.example.lockin.data.CourseKind
import com.example.lockin.data.CourseSummary
import com.example.lockin.data.ExamAttemptEntity
import com.example.lockin.data.ExamSession
import com.example.lockin.data.FontSizeSetting
import com.example.lockin.data.ItemWithProgress
import com.example.lockin.data.LearningAnswer
import com.example.lockin.data.LessonContent
import com.example.lockin.data.ReminderSettings
import com.example.lockin.data.StudyDate
import com.example.lockin.data.isCorrectAnswer
import java.text.DateFormat
import java.util.Date

private data class Tab(val id: String, val title: String, val icon: ImageVector)
private val tabs = listOf(
    Tab("courses", "Kursy", LockInIcons.Courses), Tab("statistics", "Statystyki", LockInIcons.Statistics),
    Tab("calendar", "Kalendarz", LockInIcons.Calendar), Tab("personalization", "Personalizacja", LockInIcons.Personalization),
)
private data class Confirmation(val title: String, val text: String, val action: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockInApp(model: MainViewModel) {
    val tab by model.selectedTab.collectAsStateWithLifecycle()
    val selectedCourseId by model.selectedCourseId.collectAsStateWithLifecycle()
    val courses by model.courses.collectAsStateWithLifecycle()
    val rows by model.items.collectAsStateWithLifecycle()
    val index by model.itemIndex.collectAsStateWithLifecycle()
    val attempts by model.attempts.collectAsStateWithLifecycle()
    val completedCourseIds by model.completedCourseIds.collectAsStateWithLifecycle()
    val calendarDay by model.calendarDay.collectAsStateWithLifecycle()
    val calendarMonth by model.calendarMonth.collectAsStateWithLifecycle()
    val darkTheme = model.darkTheme ?: isSystemInDarkTheme()
    val course = courses.firstOrNull { it.id == selectedCourseId }
    val activeCourses = remember(courses) { courses.filterNot { it.archived } }
    val completedCourse = courses.firstOrNull { it.id == completedCourseIds.firstOrNull() && !it.archived && it.isComplete() }
    val snackbar = remember { SnackbarHostState() }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { model.chooseFile(it) }
    }

    fun openCourse(id: String) {
        if (model.exam?.finished == false && model.exam?.courseId != id) {
            confirmation = Confirmation("Przerwać egzamin?", "Otwarcie innego kursu zakończy bieżące podejście bez zaliczenia odpowiedzi.") {
                model.openCourse(id)
            }
        } else model.openCourse(id)
    }

    fun back() {
        val session = model.exam
        when {
            session != null && !session.finished -> confirmation = Confirmation(
                "Przerwać egzamin?", "Odpowiedzi z tego podejścia nie zostaną zaliczone.", { model.closeExam() },
            )
            session != null -> model.closeExam()
            else -> model.closeCourse()
        }
    }
    LaunchedEffect(model.pendingNotificationCourseId, model.busy) {
        val requested = model.pendingNotificationCourseId
        if (requested != null && !model.busy) {
            openCourse(requested)
            model.consumeNotificationCourse()
        }
    }
    BackHandler(enabled = tab == "courses" && selectedCourseId.isNotEmpty()) { if (!model.busy) back() }

    LaunchedEffect(model.message) {
        model.message?.let { message ->
            snackbar.showSnackbar(message, duration = SnackbarDuration.Long)
            model.consumeMessage()
        }
    }

    LockInTheme(darkTheme, model.accentHex, model.fontSizeStep) {
        Scaffold(
            topBar = {
                Surface(color = MaterialTheme.colorScheme.background) {
                    if (tab == "courses" && selectedCourseId.isNotBlank()) {
                        CourseHeader(
                            course, index, model.exam, model.busy,
                            itemsReady = rows.isNotEmpty() && rows.all { it.item.courseId == selectedCourseId },
                            onBack = ::back, onStartExam = model::startExam,
                        )
                    } else Column(
                        Modifier.fillMaxWidth().statusBarsPadding()
                            .padding(horizontal = 16.dp).padding(top = 32.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    tab == "statistics" -> "Postęp kursów"
                                    else -> tabs.first { it.id == tab }.title
                                },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.headlineLarge,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                            if (tab == "courses" && selectedCourseId.isBlank()) {
                                AccentButton(
                                    onClick = { picker.launch(arrayOf("*/*")) },
                                    enabled = !model.busy && model.exam == null && model.importRequest == null,
                                ) {
                                    Icon(LockInIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Dodaj plik", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        HorizontalDivider()
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                    tabs.forEach { item ->
                        NavigationBarItem(
                            selected = item.id == tab, onClick = { model.selectTab(item.id) }, enabled = !model.busy,
                            icon = { Icon(item.icon, contentDescription = null, modifier = Modifier.size(24.dp).testTag("tab-icon-${item.id}")) },
                            label = {
                                Text(item.title, fontSize = appFontSize(12), lineHeight = appLineHeight(12, 16), textAlign = TextAlign.Center,
                                    fontWeight = if (item.id == tab) FontWeight.Bold else FontWeight.Normal, maxLines = 2)
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (model.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Przetwarzanie…", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        "courses" -> when {
                            selectedCourseId.isBlank() -> CoursesScreen(
                                activeCourses, model.busy, ::openCourse,
                                onReset = { selected ->
                                    confirmation = Confirmation(
                                        "Zresetować postęp?", "Wszystkie materiały kursu „${selected.title}” otrzymają status niezaliczonych.",
                                    ) { model.resetCourse(selected.id) }
                                },
                                onDelete = { selected ->
                                    confirmation = Confirmation(
                                        "Usunąć kurs?", "Kurs „${selected.title}”, jego postęp i wyniki egzaminów zostaną usunięte z telefonu.",
                                    ) { model.deleteCourse(selected.id) }
                                },
                                onArchive = { selected -> model.archiveCourse(selected.id) },
                            )
                            course == null -> Text("Wczytywanie kursu…", Modifier.padding(16.dp))
                            model.exam != null -> ExamScreen(model.exam!!, rows, model)
                            else -> CourseScreen(course, rows, index, model)
                        }
                        "statistics" -> StatisticsScreen(courses, attempts, ::openCourse, model::restoreCourse)
                        "calendar" -> CalendarScreen(
                            courses, calendarDay, calendarMonth, model.busy,
                            model::selectCalendarDay, model::moveCalendarMonth, model::setCourseDeadlines, ::openCourse,
                        )
                        "personalization" -> PersonalizationScreen(
                            darkTheme = darkTheme, accentHex = model.accentHex, fontSizeStep = model.fontSizeStep,
                            reminderSettings = model.reminderSettings, notificationsAllowed = model.notificationsAllowed,
                            onThemeSelected = model::setTheme, onAccentSelected = model::setAccentColor,
                            onFontSizeSelected = model::setFontSize, onRemindersSelected = model::saveReminderSettings,
                            onNotificationAccessChanged = model::refreshNotificationAccess,
                        )
                    }
                }
            }
        }

        if (completedCourse != null && model.error == null && confirmation == null && model.importRequest == null && model.replacement == null) {
            CourseCompletionDialog(
                completedCourse, model.busy,
                onReset = { model.resetCourse(completedCourse.id) },
                onArchive = { model.archiveCourse(completedCourse.id) },
                onKeep = { model.dismissCompletion(completedCourse.id) },
            )
        }

        model.importRequest?.let { request ->
            ImportDialog(request, model.busy, model::cancelImport, model::importFile)
        }
        model.replacement?.let { replacement ->
            AlertDialog(
                onDismissRequest = { if (!model.busy) model.cancelImport() },
                title = { Text("Kurs już istnieje") },
                text = { Text("Zastąpić kurs „${replacement.title}”? Postęp niezmienionych materiałów zostanie zachowany. Zmienione materiały trzeba będzie zaliczyć ponownie.") },
                confirmButton = { TextButton(onClick = model::confirmReplacement, enabled = !model.busy) { Text("Zastąp") } },
                dismissButton = { TextButton(onClick = model::cancelImport, enabled = !model.busy) { Text("Anuluj") } },
            )
        }
        model.error?.let { error ->
            AlertDialog(
                onDismissRequest = model::dismissError,
                title = { Text("Nie udało się wykonać operacji") },
                text = { Text(error) },
                confirmButton = { TextButton(onClick = model::dismissError) { Text("OK") } },
            )
        }
        confirmation?.let { current ->
            AlertDialog(
                onDismissRequest = { confirmation = null },
                title = { Text(current.title) }, text = { Text(current.text) },
                confirmButton = {
                    TextButton(onClick = { current.action(); confirmation = null }) { Text("Potwierdź") }
                },
                dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Anuluj") } },
            )
        }
    }
}

@Composable
private fun CourseCompletionDialog(
    course: CourseSummary, busy: Boolean, onReset: () -> Unit, onArchive: () -> Unit, onKeep: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onKeep() },
        title = { Text("Kurs ukończony — 100%") },
        text = { Text("Ukończono kurs „${course.title}”. Co chcesz zrobić? Archiwizacja zachowa postęp i wyniki egzaminów.") },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onReset, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Zresetuj kurs") }
                OutlinedButton(onClick = onArchive, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Zarchiwizuj kurs") }
                TextButton(onClick = onKeep, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Nic nie rób") }
            }
        },
    )
}

@Composable
private fun ImportDialog(
    request: ImportRequest, busy: Boolean, onCancel: () -> Unit,
    onImport: (CourseKind, String) -> Unit,
) {
    var kind by rememberSaveable(request.uri.toString()) { mutableStateOf(CourseKind.THEORY.name) }
    var title by rememberSaveable(request.uri.toString()) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text("Dodaj kurs") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Plik: ${request.fileName}")
                OutlinedTextField(
                    value = title, onValueChange = { title = it.take(200) }, enabled = !busy,
                    label = { Text("Nazwa kursu (opcjonalna)") }, singleLine = true,
                    supportingText = { Text("Pusta nazwa zostanie odczytana z pliku.") },
                )
                Text("Jak wyświetlać materiały?")
                CourseKind.entries.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !busy) { kind = option.name }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = kind == option.name, onClick = null, enabled = !busy)
                        Spacer(Modifier.width(8.dp))
                        Text(option.label())
                    }
                }
                Text("Pytania: JSON, CSV, TSV lub ZIP. Teoria: także TXT i MD. Kod: także pliki źródłowe. Jeden import tworzy jeden kurs.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(CourseKind.valueOf(kind), title) }, enabled = !busy) {
                Text(if (busy) "Importowanie…" else "Importuj")
            }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Anuluj") } },
    )
}

@Composable
private fun CoursesScreen(
    courses: List<CourseSummary>, busy: Boolean, onOpen: (String) -> Unit,
    onReset: (CourseSummary) -> Unit, onDelete: (CourseSummary) -> Unit, onArchive: (CourseSummary) -> Unit,
) {
    if (courses.isEmpty()) {
        Text("Nie dodano jeszcze kursów.\nWybierz „Dodaj plik” w prawym górnym rogu.", Modifier.padding(16.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        items(courses, key = { it.id }) { course ->
            CourseSummaryRow(course, onOpen) {
                CourseActionsMenu(course, busy, onReset, onDelete, onArchive)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun CourseSummaryRow(
    course: CourseSummary, onOpen: (String) -> Unit, showStage: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(course.id) }.padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (actions != null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(course.title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                actions()
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (actions == null) Text(course.title, style = MaterialTheme.typography.headlineMedium)
                Text(CourseKind.valueOf(course.kind).label())
                course.deadlineEpochDay?.let { Text("Termin nauki: ${StudyDate.fromEpochDay(it).formatted()}") }
                if (showStage) Text(course.stage())
                Text("Zaliczone materiały: ${course.completed}/${course.total}")
                Text(if (course.archived) "Zobacz kurs" else "Otwórz kurs", color = MaterialTheme.colorScheme.primary)
            }
            CourseProgressRing(course.percent())
        }
    }
}

@Composable
private fun CourseActionsMenu(
    course: CourseSummary, busy: Boolean,
    onReset: (CourseSummary) -> Unit, onDelete: (CourseSummary) -> Unit, onArchive: (CourseSummary) -> Unit,
) {
    var expanded by rememberSaveable(course.id) { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true }, enabled = !busy,
            modifier = Modifier.testTag("course-menu-${course.id}"),
        ) {
            Icon(LockInIcons.More, contentDescription = "Opcje kursu: ${course.title}")
        }
        DropdownMenu(expanded = expanded && !busy, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Resetuj postęp") },
                leadingIcon = { Icon(LockInIcons.Reset, contentDescription = null) },
                enabled = !busy,
                onClick = { expanded = false; onReset(course) },
            )
            DropdownMenuItem(
                text = { Text("Archiwizuj kurs") },
                leadingIcon = { Icon(LockInIcons.Archive, contentDescription = null) },
                enabled = !busy,
                onClick = { expanded = false; onArchive(course) },
            )
            DropdownMenuItem(
                text = { Text("Usuń kurs") },
                leadingIcon = { Icon(LockInIcons.Delete, contentDescription = null) },
                enabled = !busy,
                onClick = { expanded = false; onDelete(course) },
            )
        }
    }
}

@Composable
private fun CourseScreen(
    course: CourseSummary, rows: List<ItemWithProgress>, requestedIndex: Int, model: MainViewModel,
) {
    if (rows.isEmpty() || rows.any { it.item.courseId != course.id }) {
        Text("Wczytywanie materiałów…", Modifier.padding(16.dp)); return
    }
    val index = requestedIndex.coerceIn(0, rows.lastIndex)
    val row = rows[index]
    val content = remember(row.item.contentJson) { ContentCodec.decode(row.item.contentJson) }
    val kind = CourseKind.valueOf(course.kind)
    val nextUncompletedIndex = (1 until rows.size).asSequence()
        .map { (index + it) % rows.size }
        .firstOrNull { candidate ->
            val next = rows[candidate]
            !next.completed && model.learningAnswers[next.item.id]?.checked != true
        }
    val scroll = rememberScrollState()
    LaunchedEffect(row.item.id) { scroll.scrollTo(0) }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (course.archived) {
            Text("Kurs w archiwum. Postęp i wyniki egzaminów zostały zachowane.")
            OutlinedButton(onClick = { model.restoreCourse(course.id) }, enabled = !model.busy) { Text("Przywróć kurs") }
        }
        QuestionStatus(
            index + 1, row.completed, Modifier.testTag("question-status-${row.item.id}"),
            label = if (kind == CourseKind.QUIZ) "Pytanie" else "Materiał",
        )
        if (kind == CourseKind.QUIZ) QuestionPrompt(content) else {
            if (content.title.isNotBlank()) Text(content.title, style = MaterialTheme.typography.titleLarge)
            MaterialBody(content)
        }

        if (course.archived) {
            if (kind == CourseKind.QUIZ) {
                QuizAnswerBoxes(row.item.id, content, emptyList(), enabled = false, onChange = {})
                CorrectAnswerBoxes(row.item.id, content)
                if (content.explanation.isNotBlank()) LessonText(content.explanation)
            }
        } else if (kind == CourseKind.QUIZ) {
            LearningQuestion(row, content, model)
        } else {
            if (content.explanation.isNotBlank()) {
                var revealed by rememberSaveable(row.item.id) { mutableStateOf(false) }
                TextButton(onClick = { revealed = !revealed }) { Text(if (revealed) "Ukryj wyjaśnienie" else "Pokaż wyjaśnienie / rozwiązanie") }
                if (revealed) LessonText(content.explanation)
            }
            Button(onClick = { model.markCompleted(row.item.id, !row.completed) }) {
                Text(if (row.completed) "Cofnij zaliczenie" else "Oznacz jako przerobione")
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { model.goToItem(index - 1) }, enabled = !model.busy && index > 0, modifier = Modifier.weight(1f)) { Text("Poprzednie") }
            OutlinedButton(onClick = { model.goToItem(index + 1) }, enabled = !model.busy && index < rows.lastIndex, modifier = Modifier.weight(1f)) { Text("Następne") }
        }
        AccentButton(onClick = {
            nextUncompletedIndex?.let { model.goToItem(it) }
        }, enabled = !model.busy && nextUncompletedIndex != null, modifier = Modifier.fillMaxWidth()) {
            Icon(LockInIcons.Next, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (index == 0) "Pierwszy niezaliczony" else "Następny niezaliczony", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MaterialBody(content: LessonContent) {
    if (content.text.isNotBlank()) LessonText(content.text)
    if (content.code.isNotBlank()) CodeBlock(content.code, content.language)
}

@Composable
private fun LearningQuestion(row: ItemWithProgress, content: LessonContent, model: MainViewModel) {
    val answer = model.learningAnswers[row.item.id] ?: LearningAnswer()
    QuizAnswerBoxes(row.item.id, content, answer.selectedIds, enabled = !answer.checked && !model.busy, checked = answer.checked) {
        model.setLearningAnswer(row.item.id, it)
    }
    AccentButton(
        onClick = { model.checkLearningAnswer(row.item.id) },
        enabled = answer.selectedIds.isNotEmpty() && !answer.checked && !model.busy,
    ) { Text("Sprawdź odpowiedź") }
    if (answer.checked) {
        val correct = isCorrectAnswer(content, answer.selectedIds)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                if (correct) LockInIcons.Check else LockInIcons.Close, contentDescription = null,
                tint = if (correct) CorrectAnswerColor else WrongAnswerColor, modifier = Modifier.size(18.dp),
            )
            Text(if (correct) "Poprawna odpowiedź — zadanie zaliczone." else "Niepoprawna odpowiedź.", fontWeight = FontWeight.Bold)
        }
        if (!correct) CorrectAnswerBoxes(row.item.id, content)
        if (content.explanation.isNotBlank()) LessonText(content.explanation)
    }
    if (row.completed) TextButton(onClick = { model.markCompleted(row.item.id, false) }) { Text("Cofnij zaliczenie") }
}

@Composable
private fun ExamScreen(session: ExamSession, rows: List<ItemWithProgress>, model: MainViewModel) {
    val byId = remember(rows) { rows.associateBy { it.item.id } }
    if (session.itemIds.any { it !in byId }) { Text("Wczytywanie egzaminu…", Modifier.padding(16.dp)); return }
    if (session.finished) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Egzamin zakończony", style = MaterialTheme.typography.titleLarge)
                Text("Poprawne odpowiedzi: ${session.correct}")
                Text("Błędne odpowiedzi: ${session.itemIds.size - session.correct}")
                Text("Wynik: ${session.correct}/${session.itemIds.size} (${session.correct * 100 / session.itemIds.size.coerceAtLeast(1)}%)")
                Text("Poprawnie rozwiązane zadania zostały zaliczone w postępie kursu.")
                Button(onClick = model::closeExam) { Text("Wróć do nauki") }
                HorizontalDivider()
            }
            itemsIndexed(session.itemIds, key = { _, id -> id }) { questionIndex, id ->
                val content = remember(byId.getValue(id).item.contentJson) { ContentCodec.decode(byId.getValue(id).item.contentJson) }
                val answers = session.answers[id].orEmpty()
                val correct = isCorrectAnswer(content, answers)
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuestionStatus(questionIndex + 1, correct)
                    QuestionPrompt(content)
                    QuizAnswerBoxes("review-$id", content, answers, enabled = false, checked = true, onChange = {})
                    if (!correct) CorrectAnswerBoxes("review-$id", content)
                    if (answers.isEmpty()) Text("Nie udzielono odpowiedzi.")
                    if (content.explanation.isNotBlank()) LessonText(content.explanation)
                    HorizontalDivider()
                }
            }
        }
        return
    }
    val id = session.itemIds[session.index]
    val content = remember(byId.getValue(id).item.contentJson) { ContentCodec.decode(byId.getValue(id).item.contentJson) }
    val scroll = rememberScrollState()
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(id) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QuestionStatus(session.index + 1, byId.getValue(id).completed)
        QuestionPrompt(content)
        QuizAnswerBoxes(id, content, session.answers[id].orEmpty(), enabled = !model.busy) { model.setExamAnswer(id, it) }
        TextButton(onClick = { model.setExamAnswer(id, emptyList()) }, enabled = !model.busy) { Text("Wyczyść odpowiedź") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { model.goToExamItem(session.index - 1) }, enabled = session.index > 0 && !model.busy, modifier = Modifier.weight(1f)) { Text("Poprzednie") }
            OutlinedButton(onClick = { model.goToExamItem(session.index + 1) }, enabled = session.index < session.itemIds.lastIndex && !model.busy, modifier = Modifier.weight(1f)) { Text("Następne") }
        }
        AccentButton(onClick = { confirmFinish = true }, enabled = !model.busy) { Text("Zakończ egzamin") }
    }
    if (confirmFinish) AlertDialog(
        onDismissRequest = { confirmFinish = false },
        title = { Text("Zakończyć egzamin?") },
        text = { Text("Pytania bez odpowiedzi będą liczone jako niepoprawne.") },
        confirmButton = { TextButton(onClick = { confirmFinish = false; model.finishExam() }) { Text("Zakończ") } },
        dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Wróć") } },
    )
}

@Composable
private fun PersonalizationScreen(
    darkTheme: Boolean, accentHex: String, fontSizeStep: Int,
    reminderSettings: ReminderSettings, notificationsAllowed: Boolean,
    onThemeSelected: (Boolean) -> Unit, onAccentSelected: (String) -> Unit, onFontSizeSelected: (Int) -> Unit,
    onRemindersSelected: (ReminderSettings) -> Unit, onNotificationAccessChanged: () -> Unit,
) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        PersonalizationButton(
            title = "Motyw aplikacji",
            subtitle = "Ustawiony motyw: ${if (darkTheme) "ciemny" else "jasny"}",
            onClick = { dialog = "theme" },
        )
        HorizontalDivider()
        PersonalizationButton(
            title = "Kolor akcentów",
            subtitle = "Wybrany kolor: $accentHex",
            onClick = { dialog = "accent" },
        )
        HorizontalDivider()
        PersonalizationButton(
            title = "Wielkość czcionki",
            subtitle = "Rozmiar: ${FontSizeSetting.label(fontSizeStep)}",
            onClick = { dialog = "font-size" },
        )
        HorizontalDivider()
        PersonalizationButton(
            title = "Powiadomienia",
            subtitle = when {
                !reminderSettings.enabled -> "Wyłączone"
                !notificationsAllowed -> "Zablokowane w ustawieniach telefonu"
                else -> "Włączone: ${reminderSettings.selectedDays().joinToString(", ") { if (it == 1) "1 dzień" else "$it dni" }} wcześniej"
            },
            onClick = { dialog = "notifications" },
        )
    }
    when (dialog) {
        "theme" -> ThemeDialog(
            darkTheme = darkTheme,
            onDismiss = { dialog = null },
            onSave = { selectedDark -> onThemeSelected(selectedDark); dialog = null },
        )
        "accent" -> AccentColorDialog(
            accentHex = accentHex,
            onDismiss = { dialog = null },
            onSave = { hex -> onAccentSelected(hex); dialog = null },
        )
        "font-size" -> FontSizeDialog(
            fontSizeStep = fontSizeStep,
            onDismiss = { dialog = null },
            onSave = { step -> onFontSizeSelected(step); dialog = null },
        )
        "notifications" -> NotificationsDialog(
            settings = reminderSettings, onDismiss = { dialog = null },
            onSave = { selected -> onRemindersSelected(selected); dialog = null },
            onAccessChanged = onNotificationAccessChanged,
        )
    }
}

@Composable
private fun PersonalizationButton(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ThemeDialog(darkTheme: Boolean, onDismiss: () -> Unit, onSave: (Boolean) -> Unit) {
    var selectedDark by rememberSaveable(darkTheme) { mutableStateOf(darkTheme) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Motyw aplikacji") },
        text = {
            Column(Modifier.selectableGroup()) {
                listOf(false to "Jasny", true to "Ciemny").forEach { (dark, label) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(
                            selected = selectedDark == dark,
                            onClick = { selectedDark = dark },
                            role = Role.RadioButton,
                        ).padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selectedDark == dark, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(selectedDark) }) { Text("Zapisz") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun StatisticsScreen(
    courses: List<CourseSummary>, attempts: List<ExamAttemptEntity>, onOpen: (String) -> Unit, onRestore: (String) -> Unit,
) {
    val byId = remember(courses) { courses.associateBy { it.id } }
    val active = remember(courses) { courses.filterNot { it.archived } }
    val archived = remember(courses) { courses.filter { it.archived } }
    var archiveExpanded by rememberSaveable { mutableStateOf(true) }
    var attemptsExpanded by rememberSaveable { mutableStateOf(true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Aktualne kursy", style = MaterialTheme.typography.titleLarge)
            if (active.isEmpty()) {
                Text(if (courses.isEmpty()) "Brak kursów do wyświetlenia statystyk." else "Brak aktualnych kursów.")
            }
        }
        items(active, key = { it.id }) { course ->
            CourseSummaryRow(course, onOpen, showStage = true)
            HorizontalDivider()
        }
        item {
            HorizontalDivider()
            TextButton(onClick = { archiveExpanded = !archiveExpanded }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Archiwum (${archived.size})", style = MaterialTheme.typography.titleLarge)
                    Text(if (archiveExpanded) "Zwiń" else "Rozwiń")
                }
            }
        }
        if (archiveExpanded) {
            if (archived.isEmpty()) item { Text("Nie ma zarchiwizowanych kursów.") }
            items(archived, key = { "archive-${it.id}" }) { course ->
                CourseSummaryRow(course, onOpen, showStage = true)
                TextButton(onClick = { onRestore(course.id) }) { Text("Przywróć kurs") }
                HorizontalDivider()
            }
        }
        item {
            HorizontalDivider()
            TextButton(onClick = { attemptsExpanded = !attemptsExpanded }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ostatnie egzaminy (${attempts.size})", style = MaterialTheme.typography.titleLarge)
                    Text(if (attemptsExpanded) "Zwiń" else "Rozwiń")
                }
            }
        }
        if (attemptsExpanded) {
            if (attempts.isEmpty()) item { Text("Nie ma jeszcze wyników egzaminów.") }
            items(attempts, key = { "attempt-${it.id}" }) { attempt ->
                Text(byId[attempt.courseId]?.title ?: "Kurs", style = MaterialTheme.typography.titleMedium)
                Text("${attempt.correct}/${attempt.total} • ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(attempt.finishedAt))}")
            }
        }
    }
}
