package com.example.lockin.notifications

import com.example.lockin.data.CourseSummary
import com.example.lockin.data.ReminderSettings
import com.example.lockin.data.StudyDate
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal data class CourseReminder(
    val courseId: String,
    val courseTitle: String,
    val deadlineEpochDay: Long,
    val daysBefore: Int,
    val triggerAtMillis: Long,
) {
    val deliveryKey: String get() = "${ReminderPlanner.deliveryPrefix(courseId, deadlineEpochDay)}:$daysBefore"

    fun message(): String = if (daysBefore == 1) "Do kursu „$courseTitle” został 1 dzień."
        else "Do kursu „$courseTitle” zostało $daysBefore dni."
}

internal object ReminderPlanner {
    const val REMINDER_HOUR = 9

    fun localDay(nowMillis: Long, timeZone: TimeZone): Long {
        val local = Calendar.getInstance(timeZone, Locale.ROOT).apply { timeInMillis = nowMillis }
        return StudyDate(local.get(Calendar.YEAR), local.get(Calendar.MONTH) + 1, local.get(Calendar.DAY_OF_MONTH)).epochDay
    }

    fun atReminderTime(epochDay: Long, timeZone: TimeZone): Long {
        val date = StudyDate.fromEpochDay(epochDay)
        return Calendar.getInstance(timeZone, Locale.ROOT).apply {
            clear()
            set(date.year, date.month - 1, date.day, REMINDER_HOUR, 0, 0)
        }.timeInMillis
    }

    fun endOfLocalDay(nowMillis: Long, timeZone: TimeZone): Long = Calendar.getInstance(timeZone, Locale.ROOT).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis

    fun deliveryPrefix(courseId: String, deadlineEpochDay: Long): String = "${courseId.length}:$courseId:$deadlineEpochDay"

    fun occurrences(
        courses: List<CourseSummary>, settings: ReminderSettings, nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<CourseReminder> {
        if (!settings.enabled || !settings.isValid()) return emptyList()
        val today = localDay(nowMillis, timeZone)
        val days = settings.selectedDays()
        return courses.filter { !it.archived && !it.isComplete() }.flatMap { course ->
            val deadline = course.deadlineEpochDay ?: return@flatMap emptyList()
            days.mapNotNull { daysBefore ->
                val reminderDay = deadline - daysBefore.toLong()
                if (reminderDay < today) null else CourseReminder(
                    course.id, course.title, deadline, daysBefore, atReminderTime(reminderDay, timeZone),
                )
            }
        }.sortedWith(compareBy<CourseReminder> { it.triggerAtMillis }.thenBy { it.courseId })
    }
}
