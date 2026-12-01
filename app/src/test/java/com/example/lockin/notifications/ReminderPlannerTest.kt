package com.example.lockin.notifications

import com.example.lockin.data.CourseSummary
import com.example.lockin.data.ReminderSettings
import com.example.lockin.data.StudyDate
import java.util.TimeZone
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class ReminderPlannerTest {
    private val zone = TimeZone.getTimeZone("Europe/Warsaw")
    private val today = StudyDate(2027, 5, 10).epochDay
    private val morning = ReminderPlanner.atReminderTime(today, zone)
    private fun course(id: String = "course", deadline: Long? = today + 14) = CourseSummary(
        id, "Nazwa kursu", "THEORY", "course.json", total = 2, completed = 0, deadlineEpochDay = deadline,
    )

    @Test fun defaultsAreOffAndInvalidSelectionsCannotBeEnabled() {
        assertFalse(ReminderSettings().enabled)
        assertTrue(ReminderSettings().isValid())
        assertFalse(ReminderSettings(enabled = true, dayBefore = false).isValid())
        assertFalse(ReminderSettings(enabled = true, customEnabled = true, customDays = 0).isValid())
        assertFalse(ReminderSettings(enabled = true, customEnabled = true, customDays = -1).isValid())
        assertTrue(ReminderSettings(enabled = true, dayBefore = false, customEnabled = true, customDays = 14).isValid())
    }

    @Test fun dayWeekAndCustomSelectionsCanBeCombinedWithoutDuplicateReminders() {
        val settings = ReminderSettings(enabled = true, weekBefore = true, customEnabled = true, customDays = 14)
        val plans = ReminderPlanner.occurrences(listOf(course()), settings, morning, zone)
        assertEquals(listOf(14, 7, 1), plans.map { it.daysBefore })
        assertEquals(listOf(today, today + 7, today + 13), plans.map { ReminderPlanner.localDay(it.triggerAtMillis, zone) })
        assertEquals(listOf(1, 7), settings.copy(customDays = 7).selectedDays())
        assertEquals(2, ReminderPlanner.occurrences(listOf(course()), settings.copy(customDays = 7), morning, zone).size)
    }

    @Test fun archivedCompletedUnscheduledAndOverdueCoursesAreExcluded() {
        val courses = listOf(
            course("active"), course("archived").copy(archived = true), course("complete").copy(completed = 2),
            course("unscheduled", null), course("overdue", today - 1),
        )
        val settings = ReminderSettings(enabled = true, customEnabled = true, customDays = 14)
        assertEquals(listOf("active", "active"), ReminderPlanner.occurrences(courses, settings, morning, zone).map { it.courseId })
        assertTrue(ReminderPlanner.occurrences(courses, settings.copy(enabled = false), morning, zone).isEmpty())
    }

    @Test fun reminderCountsCalendarDaysAcrossLeapDaysAndNewYears() {
        val deadline = StudyDate(2028, 3, 1).epochDay
        val now = ReminderPlanner.atReminderTime(StudyDate(2028, 2, 28).epochDay, zone)
        val leap = ReminderPlanner.occurrences(listOf(course(deadline = deadline)), ReminderSettings(enabled = true), now, zone).single()
        assertEquals(StudyDate(2028, 2, 29).epochDay, ReminderPlanner.localDay(leap.triggerAtMillis, zone))
        val year = ReminderPlanner.occurrences(
            listOf(course(deadline = StudyDate(2028, 1, 1).epochDay)), ReminderSettings(enabled = true),
            ReminderPlanner.atReminderTime(StudyDate(2027, 12, 30).epochDay, zone), zone,
        ).single()
        assertEquals(StudyDate(2027, 12, 31).epochDay, ReminderPlanner.localDay(year.triggerAtMillis, zone))
    }

    @Test fun nineAmIsLocalTimeAcrossBothDaylightSavingTransitions() {
        val springBefore = ReminderPlanner.atReminderTime(StudyDate(2026, 3, 28).epochDay, zone)
        val springAfter = ReminderPlanner.atReminderTime(StudyDate(2026, 3, 29).epochDay, zone)
        val autumnBefore = ReminderPlanner.atReminderTime(StudyDate(2026, 10, 24).epochDay, zone)
        val autumnAfter = ReminderPlanner.atReminderTime(StudyDate(2026, 10, 25).epochDay, zone)
        assertEquals(23 * 3_600_000L, springAfter - springBefore)
        assertEquals(25 * 3_600_000L, autumnAfter - autumnBefore)
        val utc = TimeZone.getTimeZone("UTC")
        assertNotEquals(ReminderPlanner.atReminderTime(today, utc), morning)
        assertEquals(today, ReminderPlanner.localDay(morning, zone))
    }

    @Test fun deviceLocaleCannotChangeTheGregorianDeadlineDate() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale("th", "TH"))
            assertEquals(morning, ReminderPlanner.atReminderTime(today, zone))
            assertEquals(today, ReminderPlanner.localDay(morning, zone))
        } finally { Locale.setDefault(original) }
    }

    @Test fun aReminderFromThisMorningCanBeDeliveredLaterTodayButMissedDaysAreNotReplayed() {
        val now = morning + 3_600_000L
        val plans = ReminderPlanner.occurrences(
            listOf(course(deadline = today + 1)), ReminderSettings(enabled = true, weekBefore = true), now, zone,
        )
        assertEquals(1, plans.size)
        assertEquals(1, plans.single().daysBefore)
        assertTrue(plans.single().triggerAtMillis <= now)
        assertTrue(ReminderPlanner.occurrences(
            listOf(course(deadline = today + 3)), ReminderSettings(enabled = true, dayBefore = false, weekBefore = true), now, zone,
        ).isEmpty())
    }

    @Test fun largeCustomNumbersDoNotOverflowOrCreateRemindersInThePast() {
        val plans = ReminderPlanner.occurrences(
            listOf(course()), ReminderSettings(enabled = true, dayBefore = false, customEnabled = true, customDays = Int.MAX_VALUE),
            morning, zone,
        )
        assertTrue(plans.isEmpty())
    }

    @Test fun messagesAndDeliveryKeysIdentifyTheCourseDeadlineAndActualNumberOfDays() {
        val first = CourseReminder("a:1", "PowerShell", today + 1, 1, morning)
        assertEquals("Do kursu „PowerShell” został 1 dzień.", first.message())
        assertEquals("Do kursu „PowerShell” zostało 7 dni.", first.copy(daysBefore = 7).message())
        assertNotEquals(first.deliveryKey, first.copy(courseId = "a").deliveryKey)
        assertNotEquals(first.deliveryKey, first.copy(deadlineEpochDay = today + 7).deliveryKey)
        assertNotEquals(first.deliveryKey, first.copy(daysBefore = 7).deliveryKey)
    }
}
