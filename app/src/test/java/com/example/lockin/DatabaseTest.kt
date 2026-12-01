package com.example.lockin

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.lockin.data.CourseKind
import com.example.lockin.data.CourseRepository
import com.example.lockin.data.LockInDatabase
import com.example.lockin.data.StudyDate
import com.example.lockin.importer.CourseImporter
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.example.lockin.data.ContentCodec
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
        database = Room.databaseBuilder(context, LockInDatabase::class.java, name)
            .addMigrations(LockInDatabase.MIGRATION_1_2, LockInDatabase.MIGRATION_2_3).build()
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

    @Test fun completionIsReportedOnlyWhenCrossingOneHundredPercent() = runBlocking {
        val imported = course()
        repository.importCourse(imported)
        val items = repository.observeItems(imported.id).first()
        items.dropLast(1).forEach { assertNull(repository.markCompleted(it.item.id, true)) }
        val last = items.last().item.id
        assertEquals(imported.id, repository.markCompleted(last, true)?.id)
        assertNull(repository.markCompleted(last, true))
        assertNull(repository.markCompleted(last, false))
        assertNotNull(repository.markCompleted(last, true))
        repository.resetProgress(imported.id)
        assertEquals(0, repository.observeCourses().first().single().percent())
        items.dropLast(1).forEach { repository.markCompleted(it.item.id, true) }
        assertNotNull(repository.markCompleted(last, true))
    }

    @Test fun examCanCompleteACourseAndArchivingPreservesProgressAndHistory() = runBlocking {
        val imported = course()
        repository.importCourse(imported)
        val ids = repository.observeItems(imported.id).first().map { it.item.id }.toSet()
        assertNotNull(repository.finishExam(imported.id, ids, ids.size))
        assertNull(repository.finishExam(imported.id, ids, ids.size))
        repository.setArchived(imported.id, true)
        database.close(); open()
        val archived = repository.observeCourses().first().single()
        assertTrue(archived.archived)
        assertEquals(100, archived.percent())
        assertEquals(2, repository.observeAttempts().first().size)
        assertNull(repository.markCompleted(ids.first(), false))
        assertEquals(100, repository.observeCourses().first().single().percent())

        // Importing the same materials must not silently remove a course from the archive.
        repository.importCourse(imported)
        assertTrue(repository.observeCourses().first().single().archived)
        assertEquals(100, repository.observeCourses().first().single().percent())
        repository.setArchived(imported.id, false)
        assertFalse(repository.observeCourses().first().single().archived)
        assertEquals(100, repository.observeCourses().first().single().percent())
    }

    @Test fun migrationFromVersionOnePreservesCoursesProgressAndExamAttempts() = runBlocking {
        createLegacyDatabase(1)
        open()
        val summary = repository.observeCourses().first().single()
        assertEquals("Stary kurs", summary.title)
        assertFalse(summary.archived)
        assertNull(summary.deadlineEpochDay)
        assertEquals(100, summary.percent())
        assertEquals(1, repository.observeItems(summary.id).first().size)
        assertEquals(1, repository.observeAttempts().first().single().correct)
        repository.setArchived(summary.id, true)
        database.close(); open()
        assertTrue(repository.observeCourses().first().single().archived)
    }

    @Test fun migrationFromVersionTwoPreservesTheArchiveAndAddsAnEmptyDeadline() = runBlocking {
        createLegacyDatabase(2)
        open()
        val summary = repository.observeCourses().first().single()
        assertTrue(summary.archived)
        assertNull(summary.deadlineEpochDay)
        assertEquals(100, summary.percent())
        assertEquals(1, repository.observeAttempts().first().size)
        repository.setArchived(summary.id, false)
        val date = StudyDate(2027, 5, 18).epochDay
        repository.setCourseDeadlines(listOf(summary.id), date)
        database.close(); open()
        assertEquals(date, repository.observeCourses().first().single().deadlineEpochDay)
    }

    @Test fun multipleCoursesCanShareADeadlineAndEachCanBeRescheduledIndependently() = runBlocking {
        val first = course(id = "scheduled-first")
        val second = course(id = "scheduled-second")
        repository.importCourse(first); repository.importCourse(second)
        repository.markCompleted(repository.observeItems(first.id).first().first().item.id, true)
        val original = StudyDate(2027, 3, 28).epochDay
        val later = StudyDate(2027, 4, 2).epochDay
        repository.setCourseDeadlines(listOf(first.id, second.id), original)
        database.close(); open()
        assertTrue(repository.observeCourses().first().all { it.deadlineEpochDay == original })
        repository.setCourseDeadlines(listOf(first.id), later)
        var rows = repository.observeCourses().first().associateBy { it.id }
        assertEquals(later, rows.getValue(first.id).deadlineEpochDay)
        assertEquals(original, rows.getValue(second.id).deadlineEpochDay)
        assertEquals(10, rows.getValue(first.id).percent())
        repository.importCourse(first)
        assertEquals(later, repository.observeCourses().first().first { it.id == first.id }.deadlineEpochDay)
        repository.setCourseDeadlines(listOf(first.id), null)
        rows = repository.observeCourses().first().associateBy { it.id }
        assertNull(rows.getValue(first.id).deadlineEpochDay)
        assertEquals(original, rows.getValue(second.id).deadlineEpochDay)
        assertEquals(10, rows.getValue(first.id).percent())
        repository.setArchived(second.id, true)
        repository.setArchived(second.id, false)
        assertEquals(original, repository.observeCourses().first().first { it.id == second.id }.deadlineEpochDay)
    }

    @Test fun coursesAreOrderedByDeadlineThenTitleWithUnscheduledCoursesLast() = runBlocking {
        val overdue = course(id = "deadline-overdue").copy(title = "Zaległy")
        val soon = course(id = "deadline-soon").copy(title = "Za chwilę")
        val sameDay = course(id = "deadline-same").copy(title = "Alfa")
        val later = course(id = "deadline-later").copy(title = "Beta")
        val noDate = course(id = "deadline-none").copy(title = "A bez terminu")
        val otherNoDate = course(id = "deadline-other-none").copy(title = "Z bez terminu")
        listOf(noDate, soon, later, sameDay, overdue, otherNoDate).forEach { repository.importCourse(it) }
        val today = StudyDate.today().epochDay
        repository.setCourseDeadlines(listOf(overdue.id), today - 1)
        repository.setCourseDeadlines(listOf(soon.id, sameDay.id), today + 1)
        repository.setCourseDeadlines(listOf(later.id), today + 7)
        assertEquals(
            listOf(overdue.id, sameDay.id, soon.id, later.id, noDate.id, otherNoDate.id),
            repository.observeCourses().first().map { it.id },
        )

        repository.setCourseDeadlines(listOf(later.id), today - 2)
        assertEquals(later.id, repository.observeCourses().first().first().id)
        repository.setCourseDeadlines(listOf(later.id), null)
        assertEquals(
            listOf(overdue.id, sameDay.id, soon.id, noDate.id, later.id, otherNoDate.id),
            repository.observeCourses().first().map { it.id },
        )
    }

    @Test fun invalidOrArchivedSelectionsCannotPartiallyRescheduleOtherCourses() = runBlocking {
        val first = course(id = "valid-course")
        val archived = course(id = "archived-course")
        repository.importCourse(first); repository.importCourse(archived)
        repository.setArchived(archived.id, true)
        val date = StudyDate(2027, 1, 2).epochDay
        for (invalidId in listOf("missing-course", archived.id)) {
            val failure = runCatching { repository.setCourseDeadlines(listOf(first.id, invalidId), date) }.exceptionOrNull()
            assertTrue(failure is IllegalStateException)
            assertNull(repository.observeCourses().first().first { it.id == first.id }.deadlineEpochDay)
        }
    }

    private fun createLegacyDatabase(version: Int) {
        database.close()
        context.deleteDatabase(name)
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("com.example.lockin.data.LockInDatabase/1.json"))
        val schema = ContentCodec.json.parseToJsonElement(stream.bufferedReader().use { it.readText() })
            .jsonObject.getValue("database").jsonObject
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { legacy ->
            schema.getValue("entities").jsonArray.forEach { value ->
                val entity = value.jsonObject
                val table = entity.getValue("tableName").jsonPrimitive.content
                legacy.execSQL(entity.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                entity["indices"]?.jsonArray?.forEach { index ->
                    legacy.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { legacy.execSQL(it.jsonPrimitive.content) }
            legacy.execSQL("INSERT INTO courses VALUES ('legacy', 'Stary kurs', 'THEORY', 'kurs.json', 1)")
            legacy.execSQL("INSERT INTO items VALUES ('legacy::1', 'legacy', '1', 0, '{}')")
            legacy.execSQL("INSERT INTO progress VALUES ('legacy::1', 1, 1)")
            legacy.execSQL("INSERT INTO exam_attempts VALUES (1, 'legacy', 1, 1, 1)")
            if (version == 2) {
                legacy.execSQL("ALTER TABLE courses ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                legacy.execSQL("UPDATE courses SET archived = 1 WHERE id = 'legacy'")
            }
            legacy.version = version
        }
    }
}
