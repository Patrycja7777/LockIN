package com.example.lockin

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.lockin.data.CourseKind
import com.example.lockin.data.CourseRepository
import com.example.lockin.data.LockInDatabase
import com.example.lockin.importer.CourseImporter
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class DatabaseTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var database: LockInDatabase
    private lateinit var repository: CourseRepository
    private val name = "test-${UUID.randomUUID()}.db"
    private val importer = CourseImporter()
    private fun open() {
        database = Room.databaseBuilder(context, LockInDatabase::class.java, name).build()
        repository = CourseRepository(database)
    }
    private fun course(changed: Boolean = false, id: String = "test") = importer.import("teoria.json", """
        {"id":"$id","title":"Kurs","items":[
        ${(1..10).joinToString(",") { """{"id":"t$it","text":"Materiał $it${if (changed && it == 2) " zmieniony" else ""}"}""" }}
        ]}
    """.trimIndent().toByteArray(), CourseKind.THEORY)

    @Before fun setup() { open() }
    @After fun cleanup() { database.close(); context.deleteDatabase(name) }

    @Test fun startsAtZeroAndPersistsThirtyPercentOnDisk() = runBlocking {
        val imported = course()
        repository.importCourse(imported)
        assertEquals(0, repository.observeCourses().first().single().percent())
        val items = repository.observeItems(imported.id).first()
        items.take(3).forEach { repository.markCompleted(it.item.id, true) }
        assertEquals(30, repository.observeCourses().first().single().percent())
        database.close(); open()
        assertEquals(30, repository.observeCourses().first().single().percent())
    }

    @Test fun reimportKeepsUnchangedProgressAndResetsChangedItem() = runBlocking {
        val imported = course()
        repository.importCourse(imported)
        repository.observeItems(imported.id).first().take(3).forEach { repository.markCompleted(it.item.id, true) }
        repository.importCourse(course(changed = true))
        val summary = repository.observeCourses().first().single()
        assertEquals(10, summary.total)
        assertEquals(20, summary.percent())
        assertEquals(1, repository.observeCourses().first().size)
    }

    @Test fun sameSourceItemIdsInDifferentCoursesHaveIndependentProgress() = runBlocking {
        val first = course(id = "first")
        val second = course(id = "second")
        repository.importCourse(first); repository.importCourse(second)
        repository.markCompleted(repository.observeItems(first.id).first()[0].item.id, true)
        assertEquals(10, repository.observeCourses().first().first { it.id == first.id }.percent())
        assertEquals(0, repository.observeCourses().first().first { it.id == second.id }.percent())
    }

    @Test fun examCompletionAndCourseDeletionAreTransactional() = runBlocking {
        val imported = course()
        repository.importCourse(imported)
        val correctIds = repository.observeItems(imported.id).first().take(3).map { it.item.id }.toSet()
        repository.finishExam(imported.id, correctIds, 10)
        assertEquals(30, repository.observeCourses().first().single().percent())
        assertEquals(3, repository.observeAttempts().first().single().correct)
        repository.resetProgress(imported.id)
        assertEquals(0, repository.observeCourses().first().single().percent())
        repository.deleteCourse(imported.id)
        assertTrue(repository.observeCourses().first().isEmpty())
        assertTrue(repository.observeAttempts().first().isEmpty())
    }
}
