package com.example.lockin

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.example.lockin.data.CourseKind
import com.example.lockin.importer.CourseImporter
import com.example.lockin.ui.LockInApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

    @Test fun showsFourTabsAndEmptyReservedScreens() {
        val app = ApplicationProvider.getApplicationContext<LockInApplication>()
        val model = MainViewModel(app, SavedStateHandle())
        compose.setContent { LockInApp(model) }
        compose.onNodeWithText("Dodaj plik").assertIsDisplayed()
        compose.onNodeWithText("Kalendarz").performClick()
        compose.onAllNodesWithText("Kalendarz").assertCountEquals(2)
        compose.onNodeWithText("Personalizacja").performClick()
        compose.onAllNodesWithText("Personalizacja").assertCountEquals(2)
        compose.onNodeWithText("Statystyki").performClick()
        compose.onNodeWithText("Brak kursów do wyświetlenia statystyk.").assertIsDisplayed()
        compose.onNodeWithText("Kursy").performClick()
        compose.onNodeWithText("Dodaj plik").assertIsDisplayed()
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
}
