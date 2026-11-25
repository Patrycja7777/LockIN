package com.example.lockin

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.example.lockin.data.CourseKind
import com.example.lockin.data.ImportItem
import com.example.lockin.data.ImportedCourse
import com.example.lockin.data.LessonContent
import com.example.lockin.data.StudyDate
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
class CalendarScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app: LockInApplication get() = ApplicationProvider.getApplicationContext()

    @Before fun clearDatabase() = runBlocking {
        withContext(Dispatchers.IO) { app.database.clearAllTables() }
        Unit
    }

    @Test fun allFourNavigationTabsHaveIconsAndFebruaryClampsTheSelectedDay() {
        val saved = calendarState(StudyDate(2027, 1, 31))
        val model = MainViewModel(app, saved)
        compose.setContent { LockInApp(model) }
        listOf("courses", "statistics", "calendar", "personalization").forEach {
            compose.onNodeWithTag("tab-icon-$it", useUnmergedTree = true).assertExists()
        }
        compose.onNodeWithContentDescription("Następny miesiąc").performClick()
        compose.onNodeWithText("Luty 2027").assertIsDisplayed()
        assertEquals(StudyDate(2027, 2, 28).epochDay, model.calendarDay.value)
        compose.onNodeWithContentDescription("Poprzedni miesiąc").performClick()
        assertEquals(StudyDate(2027, 1, 28).epochDay, model.calendarDay.value)
        compose.onNodeWithText("Personalizacja").performClick()
        compose.onNodeWithText("Kalendarz").performClick()
        assertEquals(StudyDate(2027, 1, 28).epochDay, model.calendarDay.value)
        assertEquals(model.calendarDay.value, MainViewModel(app, saved).calendarDay.value)
        assertEquals(model.calendarMonth.value, MainViewModel(app, saved).calendarMonth.value)
    }

    @Test fun multipleCoursesCanBeAssignedToADayAndOneCanBeMovedToAnotherDay() {
        addCourse("calendar-first"); addCourse("calendar-second")
        val date = StudyDate(2027, 5, 18)
        val model = MainViewModel(app, calendarState(date.firstOfMonth()))
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 2 }
        compose.onNodeWithTag("calendar-day-${date.epochDay}", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Przypisz kurs do daty").performScrollTo().performClick()
        compose.onNodeWithTag("assign-course-calendar-first").performClick()
        compose.onNodeWithTag("assign-course-calendar-second").performClick()
        compose.onNodeWithText("Przypisz").performClick()
        await { !model.busy && model.courses.value.all { it.deadlineEpochDay == date.epochDay } }
        compose.onNodeWithText("Terminy na ${date.formatted()}").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Kurs calendar-first").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Kurs calendar-second").performScrollTo().assertIsDisplayed()

        val next = date.plusDays(1)
        compose.runOnIdle { model.selectCalendarDay(next.epochDay) }
        compose.onNodeWithText("Przypisz kurs do daty").performScrollTo().performClick()
        compose.onNodeWithTag("assign-course-calendar-first").performClick()
        compose.onNodeWithText("Przeniesie termin z ${date.formatted()}").assertIsDisplayed()
        compose.onNodeWithText("Przypisz").performClick()
        await { !model.busy && model.courses.value.first { it.id == "calendar-first" }.deadlineEpochDay == next.epochDay }
        assertEquals(date.epochDay, model.courses.value.first { it.id == "calendar-second" }.deadlineEpochDay)
        compose.onNodeWithText("Kurs calendar-first").performScrollTo().assertIsDisplayed()
    }

    @Test fun removingADeadlineKeepsTheCourseAndProgressAndDatePickerCanBeCancelled() {
        val course = addCourse("calendar-remove")
        val date = StudyDate(2027, 7, 14)
        runBlocking { app.repository.setCourseDeadlines(listOf(course.id), date.epochDay) }
        val model = MainViewModel(app, calendarState(date))
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 1 }
        compose.onNodeWithText("Zmień termin").performScrollTo().performClick()
        compose.onNodeWithText("Zapisz termin").assertIsDisplayed()
        compose.onNodeWithText("Anuluj").performClick()
        assertEquals(date.epochDay, model.courses.value.single().deadlineEpochDay)
        compose.onNodeWithText("Usuń termin").performScrollTo().performClick()
        await { !model.busy && model.courses.value.single().deadlineEpochDay == null }
        compose.onNodeWithText("Brak kursów z terminem na ten dzień.").performScrollTo().assertIsDisplayed()
        assertEquals(course.id, model.courses.value.single().id)
        assertEquals(0, model.courses.value.single().percent())
    }

    @Test fun archivedCoursesDoNotAppearInCalendarOrCourseSelection() {
        val course = addCourse("calendar-archived")
        val date = StudyDate(2027, 8, 2)
        runBlocking {
            app.repository.setCourseDeadlines(listOf(course.id), date.epochDay)
            app.repository.setArchived(course.id, true)
        }
        val model = MainViewModel(app, calendarState(date))
        compose.setContent { LockInApp(model) }
        await { model.courses.value.size == 1 }
        compose.onNodeWithText("Brak kursów z terminem na ten dzień.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(course.title).assertDoesNotExist()
        compose.onNodeWithText("Dodaj kurs, aby przypisać termin nauki.").performScrollTo().assertIsDisplayed()
        assertEquals(date.epochDay, model.courses.value.single().deadlineEpochDay)
    }

    private fun calendarState(date: StudyDate) = SavedStateHandle(mapOf(
        "tab" to "calendar", "calendarDay" to date.epochDay, "calendarMonth" to date.firstOfMonth().epochDay,
    ))

    private fun addCourse(id: String): ImportedCourse {
        val course = ImportedCourse(
            id, "Kurs $id", CourseKind.THEORY,
            listOf(ImportItem("one", LessonContent(text = "Materiał do nauki."))), "$id.json",
        )
        runBlocking { app.repository.importCourse(course) }
        return course
    }

    private fun await(condition: () -> Boolean) {
        compose.waitForIdle()
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(); condition() }
        compose.waitForIdle()
    }
}
