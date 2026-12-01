package com.example.lockin.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.lockin.data.CourseKind
import com.example.lockin.data.CourseRepository
import com.example.lockin.data.ImportItem
import com.example.lockin.data.ImportedCourse
import com.example.lockin.data.LessonContent
import com.example.lockin.data.LockInDatabase
import com.example.lockin.data.ReminderSettings
import com.example.lockin.data.StudyDate
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CourseReminderManagerTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private val zone = TimeZone.getTimeZone("Europe/Warsaw")
    private val today = StudyDate(2027, 5, 10).epochDay
    private val clock = AtomicLong(ReminderPlanner.atReminderTime(today, zone))
    private val alarms: AlarmManager get() = requireNotNull(context.getSystemService(AlarmManager::class.java))
    private val notifications: NotificationManager get() = requireNotNull(context.getSystemService(NotificationManager::class.java))
    private lateinit var database: LockInDatabase
    private lateinit var repository: CourseRepository
    private lateinit var manager: CourseReminderManager

    private fun newManager() = CourseReminderManager(context, repository, clock::get) { zone }

    @Before fun setup() {
        context.getSharedPreferences("lockin_reminders", Context.MODE_PRIVATE).edit().clear().commit()
        database = Room.inMemoryDatabaseBuilder(context, LockInDatabase::class.java).build()
        repository = CourseRepository(database)
        manager = newManager()
    }

    @After fun cleanup() {
        manager.saveSettings(manager.settings().copy(enabled = false))
        runBlocking { manager.refresh() }
        manager.close()
        database.close()
        notifications.cancelAll()
    }

    private suspend fun addCourse(id: String, daysUntilDeadline: Long) {
        repository.importCourse(ImportedCourse(
            id, "Kurs $id", CourseKind.THEORY,
            listOf(ImportItem("one", LessonContent(text = "Pierwszy materiał")), ImportItem("two", LessonContent(text = "Drugi materiał"))),
            "$id.json",
        ))
        repository.setCourseDeadlines(listOf(id), today + daysUntilDeadline)
    }

    @Test fun postsOnlyAfterNineAndDoesNotRepeatAfterRefreshOrProcessRestart() = runBlocking {
        addCourse("powershell", 1)
        clock.addAndGet(-60_000L)
        manager.saveSettings(ReminderSettings(enabled = true))
        manager.refresh()
        assertTrue(notifications.activeNotifications.isEmpty())
        assertEquals(ReminderPlanner.atReminderTime(today, zone), shadowOf(alarms).scheduledAlarms.single().getTriggerAtMs())
        clock.addAndGet(60_000L)
        manager.refresh()
        val posted = notifications.activeNotifications.single().notification
        assertEquals("Przypomnienie!", posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Do kursu „Kurs powershell” został 1 dzień.", posted.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(CourseReminderManager.CHANNEL_ID, posted.channelId)
        assertNotNull(posted.smallIcon)
        val launch = requireNotNull(shadowOf(requireNotNull(posted.contentIntent)).savedIntent)
        assertEquals("powershell", launch.getStringExtra(CourseReminderManager.EXTRA_COURSE_ID))
        val firstWhen = posted.`when`
        clock.addAndGet(3_600_000L)
        manager.refresh()
        assertEquals(firstWhen, notifications.activeNotifications.single().notification.`when`)

        manager.close()
        notifications.cancelAll()
        manager = newManager()
        manager.refresh()
        assertTrue(notifications.activeNotifications.isEmpty())
    }

    @Test fun deadlineChangesRemovalArchivingAndDeletionReplaceOrCancelTheSingleAlarm() = runBlocking {
        addCourse("scheduled", 8)
        manager.saveSettings(ReminderSettings(enabled = true, weekBefore = true))
        manager.refresh()
        var alarm = shadowOf(alarms).scheduledAlarms.single()
        assertEquals(ReminderPlanner.atReminderTime(today + 1, zone), alarm.getTriggerAtMs())
        assertTrue(alarm.isAllowWhileIdle())
        repository.setCourseDeadlines(listOf("scheduled"), today + 20)
        manager.refresh()
        alarm = shadowOf(alarms).scheduledAlarms.single()
        assertEquals(ReminderPlanner.atReminderTime(today + 13, zone), alarm.getTriggerAtMs())
        repository.setArchived("scheduled", true)
        manager.refresh()
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
        repository.setArchived("scheduled", false)
        manager.refresh()
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        repository.setCourseDeadlines(listOf("scheduled"), null)
        manager.refresh()
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
        repository.setCourseDeadlines(listOf("scheduled"), today + 20)
        manager.refresh()
        repository.deleteCourse("scheduled")
        manager.refresh()
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
    }

    @Test fun completingACourseCancelsItsReminderAndResettingCanScheduleItAgain() = runBlocking {
        addCourse("progress", 1)
        clock.addAndGet(-60_000L)
        manager.saveSettings(ReminderSettings(enabled = true))
        manager.refresh()
        repository.observeItems("progress").first().forEach { repository.markCompleted(it.item.id, true) }
        manager.refresh()
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
        repository.resetProgress("progress")
        manager.refresh()
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        clock.addAndGet(60_000L)
        manager.refresh()
        assertEquals(1, notifications.activeNotifications.size)
        repository.setArchived("progress", true)
        manager.refresh()
        assertTrue(notifications.activeNotifications.isEmpty())
    }

    @Test fun disablingRemindersCancelsScheduledAndVisibleNotificationsAndKeepsSelections() = runBlocking {
        addCourse("today", 1)
        addCourse("future", 20)
        val settings = ReminderSettings(enabled = true, weekBefore = true, customEnabled = true, customDays = 14)
        manager.saveSettings(settings)
        manager.refresh()
        assertEquals(1, notifications.activeNotifications.size)
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        manager.saveSettings(settings.copy(enabled = false))
        manager.refresh()
        assertTrue(notifications.activeNotifications.isEmpty())
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
        assertEquals(settings.copy(enabled = false), manager.settings())
        manager.saveSettings(settings)
        manager.refresh()
        assertTrue(notifications.activeNotifications.isEmpty())
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
    }

    @Test @Config(sdk = [33])
    fun androidThirteenPermissionMustBeGrantedBeforeSchedulingOrPosting() = runBlocking {
        addCourse("permission", 1)
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager.saveSettings(ReminderSettings(enabled = true))
        manager.refresh()
        assertFalse(manager.canSendNotifications())
        assertTrue(notifications.activeNotifications.isEmpty())
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager.refresh()
        assertTrue(manager.canSendNotifications())
        assertEquals(1, notifications.activeNotifications.size)
    }
}
