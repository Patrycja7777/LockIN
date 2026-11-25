package com.example.lockin

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.example.lockin.data.CourseKind
import com.example.lockin.data.AnswerOption
import com.example.lockin.data.ContentCodec
import com.example.lockin.data.ExamSession
import com.example.lockin.data.ImportItem
import com.example.lockin.data.ImportedCourse
import com.example.lockin.data.LessonContent
import com.example.lockin.importer.CourseImporter
import com.example.lockin.ui.LockInApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
        compose.onNodeWithText("Wybierz kolor akcentów").assertIsDisplayed()
        compose.onNodeWithText("Jasny").assertDoesNotExist()
        compose.onNodeWithText("Ciemny").assertDoesNotExist()
        compose.onNodeWithText("Wybierz kolor akcentów").performClick()
        compose.onNodeWithText("Fioletowy").assertIsDisplayed()
        compose.onNodeWithText("Zamknij").performClick()
        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithText("Brak kursów do wyświetlenia statystyk.").assertIsDisplayed()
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
        compose.onNodeWithText("50% — W trakcie").assertIsDisplayed()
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
        compose.onNodeWithText("A. Poprawna odpowiedź").assertIsNotEnabled().assertIsOff()
        compose.onNodeWithText("B. Błędna odpowiedź").assertIsNotEnabled().assertIsOn()

        // A second event cannot change the already checked selection even before a redraw.
        compose.runOnIdle {
            model.setLearningAnswer(id, listOf("A"))
            model.checkLearningAnswer(id)
            assertEquals(listOf("B"), model.learningAnswers.getValue(id).selectedIds)
            assertTrue(model.learningAnswers.getValue(id).checked)
        }
        compose.onNodeWithText("Następne").performScrollTo().performClick()
        compose.onNodeWithText("Poprzednie").performScrollTo().performClick()
        compose.onNodeWithText("B. Błędna odpowiedź").performScrollTo().assertIsOn().assertIsNotEnabled()
        compose.onNodeWithText("Sprawdź odpowiedź").assertIsNotEnabled()
        assertEquals(0, model.courses.value.single().completed)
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
    }

    @Test fun examUsesThirtyUniqueQuestionsAndDisplaysCorrectAndWrongTotals() {
        val small = addQuiz("exam-small", 3)
        val large = addQuiz("exam-large", 35)
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 2 }

        compose.onNodeWithText(small.title).performClick()
        await { model.items.value.size == 3 }
        compose.onNodeWithText("Rozpocznij egzamin — liczba pytań: 3").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(3, model.exam!!.itemIds.size)
            assertEquals(3, model.exam!!.itemIds.distinct().size)
            model.closeExam()
            model.openCourse(large.id)
        }
        await { model.items.value.size == 35 && model.items.value.all { it.item.courseId == large.id } }
        compose.onNodeWithText("Rozpocznij egzamin — liczba pytań: 30").performScrollTo().performClick()
        compose.runOnIdle {
            val session = model.exam!!
            assertEquals(30, session.itemIds.size)
            assertEquals(30, session.itemIds.distinct().size)
            session.itemIds.take(20).forEach { model.setExamAnswer(it, listOf("A")) }
            session.itemIds.drop(20).take(5).forEach { model.setExamAnswer(it, listOf("B")) }
            // Five unanswered questions must be counted among wrong answers.
        }
        compose.onNodeWithText("Zakończ egzamin").performScrollTo().performClick()
        compose.onNodeWithText("Zakończ").performClick()
        await { model.exam?.finished == true && !model.busy }
        compose.onNodeWithText("Poprawne odpowiedzi: 20").assertIsDisplayed()
        compose.onNodeWithText("Błędne odpowiedzi: 10").assertIsDisplayed()
        await { model.attempts.value.isNotEmpty() }
        assertEquals(30, model.attempts.value.single().total)
        assertEquals(20, model.attempts.value.single().correct)
    }

    @Test fun restoresUnfinishedOldExamWithNewLimitButKeepsFinishedHistory() {
        val ids = (1..50).map { "legacy-$it" }
        val old = ExamSession("legacy", ids, ids.associateWith { listOf("A") }, index = 49)
        val saved = SavedStateHandle(mapOf("examJson" to ContentCodec.json.encodeToString(ExamSession.serializer(), old)))
        val restored = MainViewModel(app, saved).exam!!
        assertEquals(ids.take(30), restored.itemIds)
        assertEquals(29, restored.index)
        assertEquals(ids.take(30).toSet(), restored.answers.keys)

        val finished = old.copy(finished = true, correct = 40)
        val completedSaved = SavedStateHandle(mapOf("examJson" to ContentCodec.json.encodeToString(ExamSession.serializer(), finished)))
        val completed = MainViewModel(app, completedSaved).exam!!
        assertEquals(50, completed.itemIds.size)
        assertEquals(40, completed.correct)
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
