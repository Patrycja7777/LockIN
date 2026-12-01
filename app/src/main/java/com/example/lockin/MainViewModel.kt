package com.example.lockin

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.lockin.data.ContentCodec
import com.example.lockin.data.AccentColor
import com.example.lockin.data.CourseKind
import com.example.lockin.data.CourseSummary
import com.example.lockin.data.ExamSession
import com.example.lockin.data.FontSizeSetting
import com.example.lockin.data.ImportedCourse
import com.example.lockin.data.LearningAnswer
import com.example.lockin.data.LessonContent
import com.example.lockin.data.ReminderSettings
import com.example.lockin.data.StudyDate
import com.example.lockin.data.isCorrectAnswer
import com.example.lockin.importer.CourseImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ImportRequest(val uri: Uri, val fileName: String)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val repository = (application as LockInApplication).repository
    private val preferences = application.getSharedPreferences("lockin_settings", Context.MODE_PRIVATE)
    private val importer = CourseImporter()
    var darkTheme: Boolean? by mutableStateOf(
        if (preferences.contains("dark_theme")) preferences.getBoolean("dark_theme", false) else null,
    )
        private set
    var accentHex by mutableStateOf(
        AccentColor.normalize(preferences.getString("accent_color", null).orEmpty()) ?: AccentColor.DEFAULT,
    )
        private set
    var fontSizeStep by mutableStateOf(
        FontSizeSetting.normalize(preferences.getInt("font_size_step", FontSizeSetting.DEFAULT_STEP)),
    )
        private set
    var reminderSettings by mutableStateOf((application as LockInApplication).reminders.settings())
        private set
    var notificationsAllowed by mutableStateOf((application as LockInApplication).reminders.canSendNotifications())
        private set
    var pendingNotificationCourseId by mutableStateOf<String?>(null)
        private set
    val selectedTab = saved.getStateFlow("tab", "courses")
    val selectedCourseId = saved.getStateFlow("courseId", "")
    val itemIndex = saved.getStateFlow("itemIndex", 0)
    val completedCourseIds = saved.getStateFlow("completedCourseIds", emptyList<String>())
    val calendarDay = saved.getStateFlow("calendarDay", StudyDate.today().epochDay)
    val calendarMonth = saved.getStateFlow("calendarMonth", StudyDate.today().firstOfMonth().epochDay)
    val courses = repository.observeCourses().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val attempts = repository.observeAttempts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val items = selectedCourseId.flatMapLatest { id ->
        if (id.isBlank()) flowOf(emptyList()) else repository.observeItems(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var importRequest by mutableStateOf<ImportRequest?>(null)
        private set
    var replacement by mutableStateOf<ImportedCourse?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var exam by mutableStateOf<ExamSession?>(restoreExam())
        private set
    var learningAnswers by mutableStateOf<Map<String, LearningAnswer>>(emptyMap())
        private set

    fun setTheme(dark: Boolean) {
        preferences.edit().putBoolean("dark_theme", dark).apply()
        darkTheme = dark
    }

    fun setAccentColor(value: String) {
        val normalized = AccentColor.normalize(value) ?: return
        preferences.edit().putString("accent_color", normalized).apply()
        accentHex = normalized
    }

    fun setFontSize(step: Int) {
        val normalized = FontSizeSetting.normalize(step)
        preferences.edit().putInt("font_size_step", normalized).apply()
        fontSizeStep = normalized
    }

    fun saveReminderSettings(value: ReminderSettings) {
        try {
            getApplication<LockInApplication>().reminders.saveSettings(value)
            reminderSettings = getApplication<LockInApplication>().reminders.settings()
            notificationsAllowed = getApplication<LockInApplication>().reminders.canSendNotifications()
        } catch (failure: Exception) { report(failure) }
    }

    fun refreshNotificationAccess() {
        val reminders = getApplication<LockInApplication>().reminders
        notificationsAllowed = reminders.canSendNotifications()
        reminders.refreshInBackground()
    }

    fun requestNotificationCourse(id: String) = viewModelScope.launch {
        if (id.isBlank()) return@launch
        try {
            if (repository.findCourse(id) != null) pendingNotificationCourseId = id
            else message = "Kurs nie jest już dostępny."
        } catch (failure: Exception) { report(failure) }
    }

    fun consumeNotificationCourse() { pendingNotificationCourseId = null }

    private fun offerCompletion(course: CourseSummary?) {
        course ?: return
        saved["completedCourseIds"] = (completedCourseIds.value + course.id).distinct()
    }

    fun dismissCompletion(id: String) {
        saved["completedCourseIds"] = completedCourseIds.value - id
    }

    fun selectTab(tab: String) { if (!busy) saved["tab"] = tab }

    fun selectCalendarDay(epochDay: Long) {
        if (busy) return
        val date = StudyDate.fromEpochDay(epochDay)
        saved["calendarDay"] = date.epochDay
        saved["calendarMonth"] = date.firstOfMonth().epochDay
    }

    fun moveCalendarMonth(amount: Int) {
        if (busy) return
        val month = StudyDate.fromEpochDay(calendarMonth.value).plusMonths(amount)
        if (month.year !in 1900..2100) return
        val selected = StudyDate.fromEpochDay(calendarDay.value)
        selectCalendarDay(StudyDate(month.year, month.month, minOf(selected.day, month.daysInMonth)).epochDay)
    }

    fun setCourseDeadlines(courseIds: List<String>, epochDay: Long?) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repository.setCourseDeadlines(courseIds, epochDay)
                message = if (epochDay == null) "Usunięto termin nauki."
                    else "Zapisano termin nauki: ${StudyDate.fromEpochDay(epochDay).formatted()}."
            } catch (failure: Exception) { report(failure) }
            finally { busy = false }
        }
    }

    fun openCourse(id: String) {
        if (busy) return
        if (selectedCourseId.value != id) {
            updateExam(null)
            learningAnswers = emptyMap()
            saved["itemIndex"] = 0
        }
        saved["courseId"] = id
        saved["tab"] = "courses"
    }
    fun closeCourse() {
        if (busy) return
        clearCourseSelection()
    }
    private fun clearCourseSelection() {
        updateExam(null)
        learningAnswers = emptyMap()
        saved["courseId"] = ""
        saved["itemIndex"] = 0
    }
    fun goToItem(index: Int) { saved["itemIndex"] = index.coerceAtLeast(0) }
    fun dismissError() { error = null }
    fun consumeMessage() { message = null }

    fun chooseFile(uri: Uri) = viewModelScope.launch {
        try {
            val resolver = getApplication<Application>().contentResolver
            try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            catch (_: SecurityException) { /* One-time access is enough for an immediate import. */ }
            val fileName = withContext(Dispatchers.IO) {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "materialy"
            }
            importRequest = ImportRequest(uri, fileName)
        } catch (failure: Exception) { report(failure) }
    }

    fun cancelImport() {
        importRequest?.uri?.let { releaseFile(it) }
        importRequest = null
        replacement = null
    }

    fun importFile(kind: CourseKind, title: String) {
        val request = importRequest ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val bytes = resolver.openInputStream(request.uri)?.use { stream ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            require(output.size() + count <= CourseImporter.MAX_FILE_BYTES) { "Plik może mieć najwyżej 8 MB." }
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    } ?: error("Nie można otworzyć wybranego pliku.")
                    importer.import(request.fileName, bytes, kind, title)
                }
                importRequest = null
                if (repository.findCourse(imported.id) != null) replacement = imported
                else saveCourse(imported)
            } catch (failure: Exception) { report(failure) }
            finally { releaseFile(request.uri); busy = false }
        }
    }

    fun confirmReplacement() {
        val course = replacement ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { saveCourse(course); replacement = null }
            catch (failure: Exception) { report(failure) }
            finally { busy = false }
        }
    }

    private suspend fun saveCourse(course: ImportedCourse) {
        repository.importCourse(course)
        updateExam(null)
        learningAnswers = emptyMap()
        saved["courseId"] = course.id
        saved["tab"] = "courses"
        saved["itemIndex"] = 0
        message = "Zaimportowano: ${course.title} (${course.items.size} materiałów)." +
            if (course.warnings.isEmpty()) "" else "\n${course.warnings.joinToString("\n")}"
    }

    fun markCompleted(itemId: String, completed: Boolean) = viewModelScope.launch {
        if (busy) return@launch
        try { offerCompletion(repository.markCompleted(itemId, completed)) }
        catch (failure: Exception) { report(failure) }
    }

    fun setLearningAnswer(itemId: String, answerIds: List<String>) {
        if (busy || exam != null || learningAnswers[itemId]?.checked == true) return
        val content = learningContent(itemId) ?: return
        val offeredIds = content.options.map { it.id }.toSet()
        val selected = answerIds.distinct().filter { it in offeredIds }
            .let { if (content.correctIds.size == 1) it.take(1) else it }
        learningAnswers = learningAnswers + (itemId to LearningAnswer(selected))
    }

    fun checkLearningAnswer(itemId: String) {
        if (busy || exam != null) return
        val answer = learningAnswers[itemId] ?: return
        if (answer.checked || answer.selectedIds.isEmpty()) return
        val content = learningContent(itemId) ?: return
        // Lock synchronously, before saving progress or processing another tap.
        learningAnswers = learningAnswers + (itemId to answer.copy(checked = true))
        if (isCorrectAnswer(content, answer.selectedIds)) markCompleted(itemId, true)
    }

    private fun learningContent(itemId: String): LessonContent? = items.value
        .firstOrNull { it.item.id == itemId && it.item.courseId == selectedCourseId.value }
        ?.let { ContentCodec.decode(it.item.contentJson) }
        ?.takeIf { it.options.isNotEmpty() && it.correctIds.isNotEmpty() }

    fun resetCourse(id: String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repository.resetProgress(id)
                dismissCompletion(id)
                if (selectedCourseId.value == id) {
                    updateExam(null)
                    learningAnswers = emptyMap()
                    saved["itemIndex"] = 0
                }
                message = "Wyzerowano postęp kursu."
            } catch (failure: Exception) { report(failure) }
            finally { busy = false }
        }
    }

    fun archiveCourse(id: String) = changeArchiveState(id, true)
    fun restoreCourse(id: String) = changeArchiveState(id, false)

    private fun changeArchiveState(id: String, archived: Boolean) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repository.setArchived(id, archived)
                dismissCompletion(id)
                if (archived && selectedCourseId.value == id) clearCourseSelection()
                message = if (archived) "Przeniesiono kurs do archiwum. Postęp został zachowany."
                    else "Przywrócono kurs z archiwum."
            } catch (failure: Exception) { report(failure) }
            finally { busy = false }
        }
    }

    fun deleteCourse(id: String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repository.deleteCourse(id)
                dismissCompletion(id)
                if (selectedCourseId.value == id) clearCourseSelection()
                message = "Usunięto kurs."
            } catch (failure: Exception) { report(failure) }
            finally { busy = false }
        }
    }

    fun startExam() {
        val available = items.value
        val courseId = selectedCourseId.value
        if (busy || available.isEmpty() || available.any { it.item.courseId != courseId }) return
        if (courses.value.none { it.id == courseId && it.kind == CourseKind.QUIZ.name && !it.archived }) return
        val count = ExamSession.questionCount(available.size)
        updateExam(ExamSession(courseId, available.map { it.item.id }.shuffled().take(count)))
    }
    fun closeExam() { if (!busy) updateExam(null) }

    fun setExamAnswer(itemId: String, answerIds: List<String>) {
        val session = exam ?: return
        if (session.finished || busy || itemId !in session.itemIds) return
        updateExam(session.copy(answers = session.answers + (itemId to answerIds)))
    }

    fun goToExamItem(index: Int) {
        val session = exam ?: return
        updateExam(session.copy(index = index.coerceIn(0, session.itemIds.lastIndex.coerceAtLeast(0))))
    }

    fun finishExam() {
        val session = exam ?: return
        if (session.finished || busy) return
        val byId = items.value.associateBy { it.item.id }
        if (session.itemIds.any { it !in byId }) { error = "Nie udało się wczytać wszystkich pytań. Spróbuj ponownie."; return }
        val correct = session.itemIds.filter { id ->
            isCorrectAnswer(ContentCodec.decode(byId.getValue(id).item.contentJson), session.answers[id].orEmpty())
        }.toSet()
        busy = true
        viewModelScope.launch {
            try {
                val completedCourse = repository.finishExam(session.courseId, correct, session.itemIds.size)
                updateExam(session.copy(finished = true, correct = correct.size))
                offerCompletion(completedCourse)
            } catch (failure: Exception) { report(failure) }
            finally { busy = false }
        }
    }

    private fun updateExam(value: ExamSession?) {
        exam = value
        saved["examJson"] = value?.let { ContentCodec.json.encodeToString(ExamSession.serializer(), it) }
    }
    private fun restoreExam(): ExamSession? = runCatching {
        saved.get<String>("examJson")?.let {
            val session = ContentCodec.json.decodeFromString(ExamSession.serializer(), it)
            // Keep the questions and answers of an exam that was already in progress.
            // The percentage applies when a new exam is started, including pools larger than 100.
            session.takeIf { value -> value.itemIds.isNotEmpty() }?.let { value ->
                if (value.finished) value else value.copy(index = value.index.coerceIn(0, value.itemIds.lastIndex))
            }
        }
    }.getOrNull()

    private fun releaseFile(uri: Uri) {
        try { getApplication<Application>().contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        catch (_: SecurityException) { }
    }
    private fun report(failure: Exception) {
        if (failure is CancellationException) throw failure
        error = failure.message?.take(500) ?: "Wystąpił błąd. Spróbuj ponownie."
    }
}
