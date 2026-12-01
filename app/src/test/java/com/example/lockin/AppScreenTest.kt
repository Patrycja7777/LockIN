package com.example.lockin

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.example.lockin.data.CourseKind
import com.example.lockin.data.AnswerOption
import com.example.lockin.data.ContentCodec
import com.example.lockin.data.ExamSession
import com.example.lockin.data.FontSizeSetting
import com.example.lockin.data.ImportItem
import com.example.lockin.data.ImportedCourse
import com.example.lockin.data.LessonContent
import com.example.lockin.data.ReminderSettings
import com.example.lockin.importer.CourseImporter
import com.example.lockin.ui.LockInApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = LockInApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class AppScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app: LockInApplication get() = ApplicationProvider.getApplicationContext()

    @Before fun clearTestDatabase() = runBlocking {
        withContext(Dispatchers.IO) { app.database.clearAllTables() }
        app.getSharedPreferences("lockin_settings", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("lockin_reminders", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        Unit
    }

    @Test fun showsFourTabsCalendarAndPersonalizationButtons() {
        val app = ApplicationProvider.getApplicationContext<LockInApplication>()
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        compose.onNodeWithText("Dodaj plik").assertIsDisplayed()
        compose.onNodeWithText("Kalendarz").performClick()
        compose.onAllNodesWithText("Kalendarz").assertCountEquals(2)
        compose.onNodeWithText("Personalizacja").performClick()
        compose.onAllNodesWithText("Personalizacja").assertCountEquals(2)
        compose.onNodeWithText("Motyw aplikacji").assertIsDisplayed()
        compose.onNodeWithText("Wybrany kolor: #6750A4").assertIsDisplayed()
        compose.onNodeWithText("Jasny").assertDoesNotExist()
        compose.onNodeWithText("Ciemny").assertDoesNotExist()
        compose.onNodeWithText("Kolor akcentów").performClick()
        compose.onNodeWithContentDescription("Koło kolorów").assertIsDisplayed()
        compose.onNodeWithText("Kod HEX").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Anuluj").performClick()
        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithText("Brak kursów do wyświetlenia statystyk.").assertIsDisplayed()
        compose.onNodeWithText("Nie ma zarchiwizowanych kursów.").assertIsDisplayed()
        compose.onNodeWithText("Kursy").performClick()
        compose.onNodeWithText("Dodaj plik").assertIsDisplayed()
    }

    @Test fun themeChangesOnlyAfterSavingAndSurvivesANewViewModel() {
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        compose.onNodeWithText("Personalizacja").performClick()
        compose.onNodeWithText("Motyw aplikacji").performClick()
        compose.onNodeWithText("Ciemny").performClick()
        compose.runOnIdle { assertNull(model.darkTheme) }
        compose.onNodeWithText("Anuluj").performClick()
        compose.runOnIdle { assertNull(model.darkTheme) }

        compose.onNodeWithText("Motyw aplikacji").performClick()
        compose.onNodeWithText("Ciemny").performClick()
        compose.onNodeWithText("Zapisz").performClick()
        compose.onNodeWithText("Ustawiony motyw: ciemny").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(true, model.darkTheme)
            assertEquals(true, MainViewModel(app, SavedStateHandle()).darkTheme)
        }

        compose.onNodeWithText("Motyw aplikacji").performClick()
        compose.onNodeWithText("Jasny").performClick()
        compose.onNodeWithText("Zapisz").performClick()
        compose.onNodeWithText("Ustawiony motyw: jasny").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(false, model.darkTheme)
            assertEquals(false, MainViewModel(app, SavedStateHandle()).darkTheme)
        }
    }

    @Test fun fontSizePreviewCanBeCancelledAndSavingResizesTitlesDescriptionsTabsAndCode() {
        val course = ImportedCourse(
            id = "font-size-code", title = "Rozmiar kodu", kind = CourseKind.CODE, sourceName = "code.json",
            items = listOf(ImportItem("one", LessonContent(title = "Przykład", code = "Get-Date", language = "powershell"))),
        )
        runBlocking { app.repository.importCourse(course) }
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText("Personalizacja").performClick()
        compose.onNodeWithText("Wielkość czcionki").performScrollTo().performClick()
        compose.onNodeWithTag("font-size-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        assertEquals(32f, fontSizeOf(compose.onNodeWithTag("font-preview-title")), 0.001f)
        assertEquals(18f, fontSizeOf(compose.onNodeWithTag("font-preview-description")), 0.001f)
        assertEquals(15f, fontSizeOf(compose.onNodeWithTag("font-preview-label")), 0.001f)
        assertEquals(FontSizeSetting.DEFAULT_STEP, model.fontSizeStep)
        compose.onNodeWithText("Anuluj").performClick()
        assertEquals(24f, fontSizeOf(compose.onNodeWithText("Wielkość czcionki", useUnmergedTree = true)), 0.001f)
        assertEquals(FontSizeSetting.DEFAULT_STEP, MainViewModel(app, SavedStateHandle()).fontSizeStep)

        compose.onNodeWithText("Wielkość czcionki").performScrollTo().performClick()
        compose.onNodeWithTag("font-size-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(-2f) }
        compose.onNodeWithText("Wybrany rozmiar: Najmniejszy").assertIsDisplayed()
        assertEquals(26f, fontSizeOf(compose.onNodeWithTag("font-preview-title")), 0.001f)
        assertEquals(12f, fontSizeOf(compose.onNodeWithTag("font-preview-description")), 0.001f)
        assertEquals(9f, fontSizeOf(compose.onNodeWithTag("font-preview-label")), 0.001f)
        compose.onNodeWithTag("font-size-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(-1f) }
        assertEquals(27f, fontSizeOf(compose.onNodeWithTag("font-preview-title")), 0.001f)
        assertEquals(10f, fontSizeOf(compose.onNodeWithTag("font-preview-label")), 0.001f)
        compose.onNodeWithTag("font-size-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        assertEquals(34f, fontSizeOf(compose.onNodeWithTag("font-preview-title")), 0.001f)
        compose.onNodeWithText("Zapisz").assertIsDisplayed()
        compose.onNodeWithText("Przywróć standardowy").performScrollTo().performClick()
        assertEquals(28f, fontSizeOf(compose.onNodeWithTag("font-preview-title")), 0.001f)
        compose.onNodeWithTag("font-size-slider").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        compose.onNodeWithText("Zapisz").performClick()
        compose.onNodeWithText("Rozmiar: Duży").performScrollTo().assertIsDisplayed()
        assertEquals(28f, fontSizeOf(compose.onNodeWithText("Wielkość czcionki", useUnmergedTree = true)), 0.001f)
        assertEquals(18f, fontSizeOf(compose.onNodeWithText("Rozmiar: Duży", useUnmergedTree = true)), 0.001f)
        assertEquals(16f, fontSizeOf(compose.onNodeWithText("Kursy", useUnmergedTree = true)), 0.001f)
        assertEquals(2, MainViewModel(app, SavedStateHandle()).fontSizeStep)

        // Opening the preview again must use the absolute selected size, without applying the saved offset twice.
        compose.onNodeWithText("Wielkość czcionki").performScrollTo().performClick()
        compose.onNodeWithTag("font-size-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        assertEquals(30f, fontSizeOf(compose.onNodeWithTag("font-preview-title")), 0.001f)
        compose.onNodeWithText("Anuluj").performClick()
        assertEquals(2, model.fontSizeStep)

        compose.onNodeWithText("Kursy").performClick()
        assertEquals(32f, fontSizeOf(compose.onNodeWithText(course.title, useUnmergedTree = true)), 0.001f)
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 1 }
        compose.onNodeWithText("Get-Date", useUnmergedTree = true).performScrollTo()
        assertEquals(17f, fontSizeOf(compose.onNodeWithText("Get-Date", useUnmergedTree = true)), 0.001f)
    }

    @Test fun fontSizePreferencesAreBoundedWhenReadAndSaved() {
        val preferences = app.getSharedPreferences("lockin_settings", android.content.Context.MODE_PRIVATE)
        preferences.edit().putInt("font_size_step", Int.MAX_VALUE).commit()
        val model = MainViewModel(app, SavedStateHandle())
        assertEquals(FontSizeSetting.MAX_STEP, model.fontSizeStep)
        model.setFontSize(Int.MIN_VALUE)
        assertEquals(FontSizeSetting.MIN_STEP, model.fontSizeStep)
        assertEquals(FontSizeSetting.MIN_STEP, MainViewModel(app, SavedStateHandle()).fontSizeStep)
        model.setFontSize(FontSizeSetting.DEFAULT_STEP)
        assertEquals(FontSizeSetting.DEFAULT_STEP, MainViewModel(app, SavedStateHandle()).fontSizeStep)
    }

    @Test fun notificationOptionsRequireTheSwitchAndValidateCustomDaysBeforeSaving() {
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        compose.onNodeWithText("Personalizacja").performClick()
        compose.onNodeWithText("Powiadomienia").performScrollTo().performClick()
        compose.onNodeWithText("1 dzień wcześniej").assertDoesNotExist()
        compose.onNodeWithTag("notification-custom-days").assertDoesNotExist()
        compose.onNodeWithTag("notifications-switch").assertIsOff().performClick()
        compose.onNodeWithText("1 dzień wcześniej").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("Zapisz").assertIsNotEnabled()
        compose.onNodeWithText("Tydzień wcześniej").performScrollTo().performClick()
        compose.onNodeWithText("X dni wcześniej").performScrollTo().performClick()
        compose.onNodeWithTag("notification-custom-days").performScrollTo().performTextReplacement("0")
        compose.onNodeWithText("Zapisz").assertIsNotEnabled()
        compose.onNodeWithTag("notification-custom-days").performTextReplacement("14")
        compose.onNodeWithText("Zapisz").assertIsEnabled()
        assertFalse(model.reminderSettings.enabled)
        compose.onNodeWithText("Zapisz").performClick()
        val selected = ReminderSettings(enabled = true, dayBefore = false, weekBefore = true, customEnabled = true, customDays = 14)
        assertEquals(selected, model.reminderSettings)
        assertEquals(selected, MainViewModel(app, SavedStateHandle()).reminderSettings)

        compose.onNodeWithText("Powiadomienia").performScrollTo().performClick()
        compose.onNodeWithTag("notifications-switch").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("1 dzień wcześniej").assertDoesNotExist()
        compose.onNodeWithTag("notification-custom-days").assertDoesNotExist()
        compose.onNodeWithText("Anuluj").performClick()
        assertTrue(model.reminderSettings.enabled)
        compose.onNodeWithText("Powiadomienia").performScrollTo().performClick()
        compose.onNodeWithTag("notifications-switch").performScrollTo().performClick()
        compose.onNodeWithText("Zapisz").performClick()
        assertFalse(model.reminderSettings.enabled)
    }

    @Test fun notificationOpeningAnotherCourseAsksBeforeInterruptingAnExam() {
        val active = addQuiz("notification-active", 3)
        val target = addTheory("notification-target")
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 2 }
        compose.onNodeWithText(active.title).performScrollTo().performClick()
        await { model.items.value.size == 3 }
        compose.runOnIdle { model.startExam(); model.requestNotificationCourse(target.id) }
        compose.waitUntil(10_000) {
            ShadowLooper.idleMainLooper()
            compose.onAllNodesWithText("Przerwać egzamin?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Anuluj").performClick()
        assertEquals(active.id, model.exam?.courseId)
        assertEquals(active.id, model.selectedCourseId.value)
        compose.runOnIdle { model.requestNotificationCourse(target.id) }
        compose.waitUntil(10_000) {
            ShadowLooper.idleMainLooper()
            compose.onAllNodesWithText("Przerwać egzamin?").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Potwierdź").performClick()
        await { model.selectedCourseId.value == target.id && model.exam == null }
    }

    @Test fun marksTheoryAsCompletedAndUpdatesStatistics() {
        val app = ApplicationProvider.getApplicationContext<LockInApplication>()
        val imported = CourseImporter().import("teoria.json", """
            {"id":"ui-test","title":"Test teorii","items":[{"id":"t1","text":"Pierwszy rozdział"},{"id":"t2","text":"Drugi rozdział"}]}
        """.trimIndent().toByteArray(), CourseKind.THEORY)
        runBlocking { app.repository.importCourse(imported) }
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        compose.waitForIdle()
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(); model.courses.value.isNotEmpty() }
        compose.onNodeWithText("Test teorii").performClick()
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(); model.items.value.isNotEmpty() }
        compose.onNodeWithText("Oznacz jako przerobione").performScrollTo().performClick()
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(); model.courses.value.first().completed == 1 }
        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithText("W trakcie").assertIsDisplayed()
        compose.onNodeWithContentDescription("Postęp kursu: 50%", useUnmergedTree = true).assertIsDisplayed()
        runBlocking { app.repository.deleteCourse(imported.id) }
    }

    @Test fun checkedWrongAnswerStaysLockedAfterNavigationAndCannotBeCorrected() {
        val course = addQuiz("learning-single", 2)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 2 }
        val id = model.items.value.first().item.id

        compose.onNodeWithText("B. Błędna odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").assertIsNotEnabled()
        compose.onNodeWithTag("answer-$id-A").assertIsNotEnabled().assertIsOff()
        compose.onNodeWithText("B. Błędna odpowiedź").assertIsNotEnabled().assertIsOn()
        compose.onNodeWithTag("answer-$id-B").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Niepoprawna odpowiedź, zaznaczono"),
        )
        compose.onNodeWithTag("correct-answer-$id-A").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Odpowiedź jest zablokowana w tym podejściu do nauki.").assertDoesNotExist()

        // A second event cannot change the already checked selection even before a redraw.
        compose.runOnIdle {
            model.setLearningAnswer(id, listOf("A"))
            model.checkLearningAnswer(id)
            assertEquals(listOf("B"), model.learningAnswers.getValue(id).selectedIds)
            assertTrue(model.learningAnswers.getValue(id).checked)
        }
        compose.onNodeWithText("Pierwszy niezaliczony").performScrollTo().performClick()
        await { model.itemIndex.value == 1 }
        compose.onNodeWithText("Następny niezaliczony").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Pierwszy niezaliczony").assertDoesNotExist()
        compose.onNodeWithText("Poprzednie").performScrollTo().performClick()
        compose.onNodeWithText("B. Błędna odpowiedź").performScrollTo().assertIsOn().assertIsNotEnabled()
        compose.onNodeWithText("Sprawdź odpowiedź").assertIsNotEnabled()
        assertEquals(0, model.courses.value.single().completed)
    }

    @Test fun nextUncompletedSkipsCompletedAndLockedQuestionsAndWrapsToAnAvailableQuestion() {
        val course = addQuiz("next-uncompleted", 4)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 4 }
        runBlocking { app.repository.markCompleted(model.items.value[1].item.id, true) }
        await { model.items.value[1].completed }

        compose.onNodeWithText("B. Błędna odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Pierwszy niezaliczony").performScrollTo().performClick()
        await { model.itemIndex.value == 2 }
        compose.onNodeWithText("Pytanie 3").assertIsDisplayed()

        // Continue forwards, then wrap past the wrong first and completed second question.
        compose.onNodeWithText("Następny niezaliczony").performScrollTo().performClick()
        await { model.itemIndex.value == 3 }
        compose.onNodeWithText("Następny niezaliczony").performScrollTo().performClick()
        await { model.itemIndex.value == 2 }

        compose.onNodeWithText("B. Błędna odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Następny niezaliczony").performScrollTo().performClick()
        await { model.itemIndex.value == 3 }
        compose.onNodeWithText("B. Błędna odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Następny niezaliczony").performScrollTo().assertIsNotEnabled()
        assertEquals(1, model.courses.value.single().completed)

        // A new learning session makes the failed questions available again.
        compose.onNodeWithContentDescription("Wróć").performClick()
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 4 && model.itemIndex.value == 0 }
        compose.onNodeWithText("Pierwszy niezaliczony").performScrollTo().performClick()
        await { model.itemIndex.value == 2 }
        compose.onNodeWithTag("answer-${model.items.value[2].item.id}-B").performScrollTo().performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").performScrollTo().performClick()
        assertTrue(model.learningAnswers.getValue(model.items.value[2].item.id).checked)
    }

    @Test fun codeFieldsAndFencedPowerShellInTheoryHaveSeparateCodeFrames() {
        val course = ImportedCourse(
            id = "code-frames", title = "Ramki kodu", kind = CourseKind.THEORY, sourceName = "code.json",
            items = listOf(ImportItem("code", LessonContent(
                text = "Przykład:\n```powershell\nGet-Process | Select-Object Name\n```\nOpis po kodzie.",
                code = "Write-Output \"LockIN\"", language = "ps1",
            ))),
        )
        runBlocking { app.repository.importCourse(course) }
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 1 }
        compose.onAllNodesWithTag("code-block").assertCountEquals(2)
        compose.onNodeWithText("Kod: powershell").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Get-Process | Select-Object Name").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Kod: ps1").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Write-Output \"LockIN\"").performScrollTo().assertIsDisplayed()
    }

    @Test fun correctMultipleChoiceIsCountedOnceAndCheckboxesStayLocked() {
        val course = addQuiz("learning-multiple", 2, multiple = true)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 2 }
        val id = model.items.value.first().item.id

        compose.onNodeWithText("A. Poprawna odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("C. Druga poprawna odpowiedź").performScrollTo().performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").performScrollTo().performClick()
        await { model.courses.value.single().completed == 1 }
        compose.onNodeWithText("A. Poprawna odpowiedź").assertIsOn().assertIsNotEnabled()
        compose.onNodeWithText("C. Druga poprawna odpowiedź").assertIsOn().assertIsNotEnabled()
        compose.onNodeWithText("B. Błędna odpowiedź").assertIsOff().assertIsNotEnabled()
        compose.runOnIdle {
            model.setLearningAnswer(id, listOf("B"))
            model.checkLearningAnswer(id)
            assertEquals(setOf("A", "C"), model.learningAnswers.getValue(id).selectedIds.toSet())
        }
        assertEquals(1, model.courses.value.single().completed)
        compose.onNodeWithText("Pierwszy niezaliczony").performScrollTo().performClick()
        await { model.itemIndex.value == 1 }
        compose.onNodeWithText("Pytanie 2").assertIsDisplayed()
    }

    @Test fun examUsesThirtyPercentWithoutDuplicatesAndDisplaysCorrectAndWrongTotals() {
        val small = addQuiz("exam-small", 3)
        val large = addQuiz("exam-large", 35)
        val huge = addQuiz("exam-huge", 200)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 3 }

        compose.onNodeWithText(small.title).performScrollTo().performClick()
        await { model.items.value.size == 3 }
        compose.onNodeWithText("Rozpocznij egzamin").performClick()
        compose.runOnIdle {
            assertEquals(1, model.exam!!.itemIds.size)
            assertEquals(1, model.exam!!.itemIds.distinct().size)
            model.closeExam()
            model.openCourse(large.id)
        }
        await { model.items.value.size == 35 && model.items.value.all { it.item.courseId == large.id } }
        compose.onNodeWithText("Pytań: 11 • 30%").assertIsDisplayed()
        compose.onNodeWithText("Rozpocznij egzamin").performClick()
        compose.runOnIdle {
            val session = model.exam!!
            assertEquals(11, session.itemIds.size)
            assertEquals(11, session.itemIds.distinct().size)
            session.itemIds.take(7).forEach { model.setExamAnswer(it, listOf("A")) }
            session.itemIds.drop(7).take(2).forEach { model.setExamAnswer(it, listOf("B")) }
            // Two unanswered questions must be counted among wrong answers.
        }
        compose.onNodeWithText("Zakończ egzamin").performScrollTo().performClick()
        compose.onNodeWithText("Zakończ").performClick()
        await { model.exam?.finished == true && !model.busy }
        compose.onNodeWithText("Poprawne odpowiedzi: 7").assertIsDisplayed()
        compose.onNodeWithText("Błędne odpowiedzi: 4").assertIsDisplayed()
        await { model.attempts.value.isNotEmpty() }
        assertEquals(11, model.attempts.value.single().total)
        assertEquals(7, model.attempts.value.single().correct)
        compose.runOnIdle { model.closeExam(); model.openCourse(huge.id) }
        await { model.items.value.size == 200 && model.items.value.all { it.item.courseId == huge.id } }
        compose.onNodeWithText("Rozpocznij egzamin").performClick()
        compose.runOnIdle {
            assertEquals(60, model.exam!!.itemIds.size)
            assertEquals(60, model.exam!!.itemIds.distinct().size)
        }
    }

    @Test fun restoresExistingExamQuestionsAndAnswersWithoutTruncatingThem() {
        val ids = (1..50).map { "legacy-$it" }
        val old = ExamSession("legacy", ids, ids.associateWith { listOf("A") }, index = 49)
        val saved = SavedStateHandle(mapOf("examJson" to ContentCodec.json.encodeToString(ExamSession.serializer(), old)))
        val restored = MainViewModel(app, saved).exam!!
        assertEquals(ids, restored.itemIds)
        assertEquals(49, restored.index)
        assertEquals(ids.toSet(), restored.answers.keys)

        val finished = old.copy(finished = true, correct = 40)
        val completedSaved = SavedStateHandle(mapOf("examJson" to ContentCodec.json.encodeToString(ExamSession.serializer(), finished)))
        val completed = MainViewModel(app, completedSaved).exam!!
        assertEquals(50, completed.itemIds.size)
        assertEquals(40, completed.correct)
    }

    @Test fun statisticsPrecedesCalendarAndEachCourseHasItsOwnRingOnBothScreens() {
        val first = addQuiz("rings-first", 2)
        addQuiz("rings-second", 3)
        runBlocking {
            val item = app.repository.observeItems(first.id).first().first().item
            app.repository.markCompleted(item.id, true)
        }
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 2 }
        val statistics = compose.onNodeWithText("Statystyki").fetchSemanticsNode().boundsInRoot.left
        val calendar = compose.onNodeWithText("Kalendarz").fetchSemanticsNode().boundsInRoot.left
        assertTrue(statistics < calendar)
        compose.onNodeWithContentDescription("Postęp kursu: 50%", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Postęp kursu: 0%", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithContentDescription("Postęp kursu: 50%", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Postęp kursu: 0%", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun arbitraryAccentIsAppliedOnlyAfterSavingAndSurvivesANewViewModel() {
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        compose.onNodeWithText("Personalizacja").performClick()
        compose.onNodeWithText("Kolor akcentów").performClick()
        compose.onNodeWithText("Kod HEX").performScrollTo().performTextReplacement("#12abef")
        compose.runOnIdle { assertEquals("#6750A4", model.accentHex) }
        compose.onNodeWithText("Anuluj").performClick()
        compose.runOnIdle { assertEquals("#6750A4", model.accentHex) }

        compose.onNodeWithText("Kolor akcentów").performClick()
        compose.onNodeWithText("Kod HEX").performScrollTo().performTextReplacement("#GG0000")
        compose.onNodeWithText("Zapisz").assertIsNotEnabled()
        compose.onNodeWithText("Kod HEX").performTextReplacement("#12abef")
        compose.onNodeWithText("Zapisz").performClick()
        compose.onNodeWithText("Wybrany kolor: #12ABEF").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals("#12ABEF", model.accentHex)
            assertEquals("#12ABEF", MainViewModel(app, SavedStateHandle()).accentHex)
        }
    }

    @Test fun courseMenuResetsAndDeletesOnlyTheChosenCourseAfterConfirmation() {
        val kept = addQuiz("menu-kept", 3)
        val target = addQuiz("menu-target", 4)
        runBlocking {
            for (course in listOf(kept, target)) {
                app.repository.markCompleted(app.repository.observeItems(course.id).first().first().item.id, true)
            }
            app.repository.finishExam(target.id, emptySet(), 1)
        }
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 2 && model.attempts.value.size == 1 }

        compose.onNodeWithTag("course-menu-${target.id}").performScrollTo().performClick()
        compose.onNodeWithText("Usuń kurs").assertIsDisplayed()
        compose.onNodeWithText("Resetuj postęp").assertIsDisplayed()
        compose.onNodeWithText("Archiwizuj kurs").assertIsDisplayed()
        assertTrue(model.selectedCourseId.value.isEmpty())
        compose.onNodeWithText("Resetuj postęp").performClick()
        compose.onNodeWithText("Zresetować postęp?").assertIsDisplayed()
        compose.onNodeWithText("Anuluj").performClick()
        assertEquals(1, model.courses.value.first { it.id == target.id }.completed)

        compose.onNodeWithTag("course-menu-${target.id}").performScrollTo().performClick()
        compose.onNodeWithText("Resetuj postęp").performClick()
        compose.onNodeWithText("Potwierdź").performClick()
        await { !model.busy && model.courses.value.first { it.id == target.id }.completed == 0 }
        assertEquals(1, model.courses.value.first { it.id == kept.id }.completed)
        assertEquals(1, model.attempts.value.size)

        compose.onNodeWithTag("course-menu-${target.id}").performScrollTo().performClick()
        compose.onNodeWithText("Usuń kurs").performClick()
        compose.onNodeWithText("Usunąć kurs?").assertIsDisplayed()
        assertEquals(2, model.courses.value.size)
        compose.onNodeWithText("Potwierdź").performClick()
        await { !model.busy && model.courses.value.size == 1 && model.attempts.value.isEmpty() }
        assertEquals(kept.id, model.courses.value.single().id)
        assertEquals(1, model.courses.value.single().completed)
        assertTrue(model.selectedCourseId.value.isEmpty())
    }

    @Test fun courseMenuArchivesUnstartedAndPartlyCompletedCoursesAndRestoresTheirProgress() {
        val unstarted = addQuiz("archive-unstarted", 4)
        val partial = addQuiz("archive-partial", 4)
        runBlocking {
            app.repository.markCompleted(app.repository.observeItems(partial.id).first().first().item.id, true)
            app.repository.finishExam(partial.id, emptySet(), 1)
        }
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 2 && model.attempts.value.size == 1 }

        compose.onNodeWithTag("course-menu-${unstarted.id}").performScrollTo().performClick()
        compose.onNodeWithText("Archiwizuj kurs").performClick()
        await { !model.busy && model.courses.value.first { it.id == unstarted.id }.archived }
        compose.onNodeWithText(unstarted.title).assertDoesNotExist()
        compose.onNodeWithTag("course-menu-${partial.id}").performScrollTo().performClick()
        compose.onNodeWithText("Archiwizuj kurs").performClick()
        await { !model.busy && model.courses.value.all { it.archived } }
        assertEquals(0, model.courses.value.first { it.id == unstarted.id }.completed)
        assertEquals(1, model.courses.value.first { it.id == partial.id }.completed)
        assertEquals(1, model.attempts.value.size)
        assertTrue(model.completedCourseIds.value.isEmpty())

        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithText("Archiwum (2)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(partial.title).performScrollTo().performClick()
        await { model.selectedCourseId.value == partial.id && model.items.value.size == 4 }
        compose.onNodeWithText("Wyzeruj postęp").assertDoesNotExist()
        compose.onNodeWithText("Usuń kurs").assertDoesNotExist()
        compose.onNodeWithText("Przywróć kurs").performScrollTo().performClick()
        await { !model.busy && !model.courses.value.first { it.id == partial.id }.archived }
        assertEquals(1, model.courses.value.first { it.id == partial.id }.completed)
        assertEquals(1, model.attempts.value.size)
    }

    @Test fun keepingACompletedCourseDoesNotReopenTheQuestionOnTabChanges() {
        val course = addTheory("keep-completed")
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 1 }
        compose.onNodeWithText("Oznacz jako przerobione").performScrollTo().performClick()
        await { model.courses.value.single().percent() == 100 && model.completedCourseIds.value.isNotEmpty() }
        compose.onNodeWithText("Kurs ukończony — 100%").assertIsDisplayed()
        compose.onNodeWithText("Nic nie rób").performClick()
        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithContentDescription("Postęp kursu: 100%", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Kursy").performClick()
        compose.onNodeWithText("Kurs ukończony — 100%").assertDoesNotExist()
        assertFalse(model.courses.value.single().archived)
        assertTrue(model.completedCourseIds.value.isEmpty())
    }

    @Test fun completedCourseCanBeArchivedAndRestoredWithItsProgress() {
        val course = addTheory("archive-completed")
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 1 }
        compose.onNodeWithText("Oznacz jako przerobione").performScrollTo().performClick()
        await { model.completedCourseIds.value.isNotEmpty() && model.courses.value.single().percent() == 100 }
        compose.onNodeWithText("Zarchiwizuj kurs").performClick()
        await { model.courses.value.single().archived && !model.busy && model.selectedCourseId.value.isEmpty() }
        compose.onNodeWithText(course.title).assertDoesNotExist()
        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithText("Brak aktualnych kursów.").assertIsDisplayed()
        compose.onNodeWithText("Archiwum (1)").assertIsDisplayed()
        compose.onNodeWithContentDescription("Postęp kursu: 100%", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Przywróć kurs").performScrollTo().performClick()
        await { !model.courses.value.single().archived && !model.busy }
        assertEquals(100, model.courses.value.single().percent())
        compose.onNodeWithText("Kurs ukończony — 100%").assertDoesNotExist()
        compose.onNodeWithText("Kursy").performClick()
        compose.onNodeWithText(course.title).assertIsDisplayed()
    }

    @Test fun completingAnExamOffersAResetAndClearsTheFinishedSession() {
        val course = addQuiz("reset-completed-exam", 2)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 2 }
        compose.runOnIdle { model.startExam() }
        val examIds = model.exam!!.itemIds.toSet()
        runBlocking {
            model.items.value.filterNot { it.item.id in examIds }.forEach {
                app.repository.markCompleted(it.item.id, true)
            }
        }
        await { model.courses.value.single().completed == 1 }
        compose.runOnIdle {
            model.exam!!.itemIds.forEach { model.setExamAnswer(it, listOf("A")) }
            model.finishExam()
        }
        await { model.exam?.finished == true && !model.busy && model.courses.value.single().percent() == 100 }
        compose.onNodeWithText("Kurs ukończony — 100%").assertIsDisplayed()
        compose.onNodeWithText("Zresetuj kurs").performClick()
        await { model.courses.value.single().percent() == 0 && !model.busy }
        assertNull(model.exam)
        assertTrue(model.learningAnswers.isEmpty())
        assertTrue(model.completedCourseIds.value.isEmpty())
        assertEquals(0, model.itemIndex.value)
        assertEquals(1, runBlocking { app.repository.observeAttempts().first().size })
    }

    @Test fun courseHeaderIsCenteredAndShowsMetadataBesideTheExamInsteadOfImport() {
        val course = addQuiz("compact-header", 100)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 100 }
        compose.onNodeWithText("Dodaj plik").assertDoesNotExist()
        compose.onNodeWithText("Wyzeruj postęp").assertDoesNotExist()
        compose.onNodeWithText("Usuń kurs").assertDoesNotExist()
        compose.onNodeWithText("Resetuj postęp").assertDoesNotExist()
        compose.onNodeWithText("0% • 1/100").assertIsDisplayed()
        compose.onNodeWithText("Pytanie 1").assertIsDisplayed()
        val title = compose.onNodeWithTag("course-title").fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val metadata = compose.onNodeWithTag("course-metadata").fetchSemanticsNode().boundsInRoot
        val exam = compose.onNodeWithText("Rozpocznij egzamin").fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(title.center.x - root.center.x) < 2f)
        assertTrue(title.bottom <= metadata.top)
        assertTrue(metadata.right <= exam.left)
        compose.onNodeWithContentDescription("Wróć").performClick()
        compose.onNodeWithText("Dodaj plik").assertIsDisplayed()
    }

    @Test fun anIncompleteMultipleChoiceAnswerShowsTheFullCorrectSetInFeedbackBoxes() {
        val course = addQuiz("partial-answer", 2, multiple = true)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.isNotEmpty() }
        compose.onNodeWithText(course.title).performClick()
        await { model.items.value.size == 2 }
        val id = model.items.value.first().item.id
        compose.onNodeWithTag("answer-$id-A").performClick()
        compose.onNodeWithText("Sprawdź odpowiedź").performScrollTo().performClick()
        compose.onNodeWithTag("answer-$id-A").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Poprawna odpowiedź, zaznaczono"),
        )
        compose.onNodeWithTag("correct-answer-$id-A").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("correct-answer-$id-C").performScrollTo().assertIsDisplayed()
        assertEquals(0, model.courses.value.single().completed)
        assertTrue(model.learningAnswers.getValue(id).checked)
    }

    private fun addTheory(id: String): ImportedCourse {
        val course = CourseImporter().import("$id.json", """
            {"id":"$id","title":"Teoria $id","items":[{"id":"one","text":"Materiał do przeczytania."}]}
        """.trimIndent().toByteArray(), CourseKind.THEORY)
        runBlocking { app.repository.importCourse(course) }
        return course
    }

    private fun fontSizeOf(node: SemanticsNodeInteraction): Float {
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().layoutInput.style.fontSize.value
    }

    private fun await(condition: () -> Boolean) {
        compose.waitForIdle()
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(); condition() }
        compose.waitForIdle()
    }

    private fun addQuiz(id: String, count: Int, multiple: Boolean = false): ImportedCourse {
        val course = ImportedCourse(
            id = id, title = "Quiz $id", kind = CourseKind.QUIZ, sourceName = "$id.json",
            items = (1..count).map { number ->
                ImportItem("q$number", LessonContent(
                    title = "Pytanie $number", text = "Wskaż poprawną odpowiedź w pytaniu $number.",
                    options = listOf(
                        AnswerOption("A", "Poprawna odpowiedź"),
                        AnswerOption("B", "Błędna odpowiedź"),
                        AnswerOption("C", "Druga poprawna odpowiedź"),
                    ),
                    correctIds = if (multiple) listOf("A", "C") else listOf("A"),
                    explanation = "Wyjaśnienie pytania $number.",
                ))
            },
        )
        runBlocking { app.repository.importCourse(course) }
        return course
    }
}
