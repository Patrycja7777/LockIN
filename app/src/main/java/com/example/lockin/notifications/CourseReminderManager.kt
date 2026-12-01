package com.example.lockin.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.example.lockin.MainActivity
import com.example.lockin.R
import com.example.lockin.data.CourseRepository
import com.example.lockin.data.ReminderSettings
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CourseReminderManager(
    context: Context, private val repository: CourseRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
) {
    private val context = context.applicationContext
    private val preferences = this.context.getSharedPreferences("lockin_reminders", Context.MODE_PRIVATE)
    private val notifications = requireNotNull(this.context.getSystemService(NotificationManager::class.java))
    private val alarms = requireNotNull(this.context.getSystemService(AlarmManager::class.java))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    fun settings(): ReminderSettings = ReminderSettings(
        enabled = preferences.getBoolean("enabled", false),
        dayBefore = preferences.getBoolean("day_before", true),
        weekBefore = preferences.getBoolean("week_before", false),
        customEnabled = preferences.getBoolean("custom_enabled", false),
        customDays = preferences.getInt("custom_days", 14).takeIf { it > 0 } ?: 14,
    )

    fun saveSettings(value: ReminderSettings) {
        require(value.isValid()) { "Wybierz przynajmniej jeden termin przypomnienia i poprawną liczbę dni." }
        preferences.edit().putBoolean("enabled", value.enabled)
            .putBoolean("day_before", value.dayBefore).putBoolean("week_before", value.weekBefore)
            .putBoolean("custom_enabled", value.customEnabled)
            .putInt("custom_days", value.customDays.takeIf { it > 0 } ?: 14).apply()
        refreshInBackground()
    }

    fun canSendNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!notifications.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            notifications.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun start() {
        ensureChannel()
        scope.launch {
            try {
                repository.observeCourses().collect { refreshSafely() }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { Log.e(LOG_TAG, "Nie można obserwować terminów kursów.", failure) }
        }
    }

    fun refreshInBackground(onFinished: () -> Unit = {}) {
        scope.launch {
            try { refreshSafely() }
            finally { onFinished() }
        }
    }

    internal fun close() { scope.cancel() }

    private suspend fun refreshSafely() {
        try { refresh() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { Log.e(LOG_TAG, "Nie można zaktualizować przypomnień.", failure) }
    }

    internal suspend fun refresh() = mutex.withLock {
        val nowMillis = clock()
        ensureChannel()
        val settings = settings()
        if (!settings.enabled || !settings.isValid() || !canSendNotifications()) {
            cancelAlarm()
            cancelPostedNotifications()
            return@withLock
        }
        // Always query fresh data, including when several changes or broadcasts arrive together.
        val courses = repository.observeCourses().first()
        val timeZone = timeZoneProvider()
        val today = ReminderPlanner.localDay(nowMillis, timeZone)
        val eligible = courses.filter { !it.archived && !it.isComplete() && (it.deadlineEpochDay ?: Long.MIN_VALUE) > today }
            .associateBy { it.id }
        notifications.activeNotifications.filter { it.tag?.startsWith(NOTIFICATION_TAG) == true }.forEach { posted ->
            val extras = posted.notification.extras
            val course = extras.getString(EXTRA_COURSE_ID)?.let { eligible[it] }
            val days = extras.getInt(EXTRA_DAYS_BEFORE)
            if (course == null || course.deadlineEpochDay != extras.getLong(EXTRA_DEADLINE, Long.MIN_VALUE) ||
                requireNotNull(course.deadlineEpochDay) - today != days.toLong() || days !in settings.selectedDays()) {
                notifications.cancel(posted.tag, posted.id)
            }
        }

        val prefixes = courses.mapNotNull { course ->
            course.deadlineEpochDay?.takeIf { it >= today }?.let { ReminderPlanner.deliveryPrefix(course.id, it) }
        }.toSet()
        val remembered = preferences.getStringSet(DELIVERED, emptySet()).orEmpty().toSet()
        val delivered = remembered.filter { it.substringBeforeLast(':') in prefixes }.toMutableSet()
        if (delivered != remembered) preferences.edit().putStringSet(DELIVERED, delivered.toSet()).commit()
        val occurrences = ReminderPlanner.occurrences(courses, settings, nowMillis, timeZone)
        for (occurrence in occurrences.filter { it.triggerAtMillis <= nowMillis && it.deliveryKey !in delivered }) {
            if (!post(occurrence, nowMillis, timeZone)) {
                cancelAlarm()
                return@withLock
            }
            delivered.add(occurrence.deliveryKey)
            preferences.edit().putStringSet(DELIVERED, delivered.toSet()).commit()
        }
        val next = occurrences.firstOrNull { it.triggerAtMillis > nowMillis && it.deliveryKey !in delivered }
        if (next == null) cancelAlarm() else alarms.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, next.triggerAtMillis, requireNotNull(alarmIntent(create = true)),
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(NotificationChannel(
                CHANNEL_ID, "Terminy kursów", NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Przypomnienia o zbliżających się terminach nauki." })
        }
    }

    private fun alarmIntent(create: Boolean): PendingIntent? = PendingIntent.getBroadcast(
        context, 0, Intent(context, CourseReminderReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_IMMUTABLE or (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE),
    )

    private fun cancelAlarm() { alarmIntent(create = false)?.let { alarms.cancel(it) } }

    private fun cancelPostedNotifications() {
        notifications.activeNotifications.filter { it.tag?.startsWith(NOTIFICATION_TAG) == true }
            .forEach { notifications.cancel(it.tag, it.id) }
    }

    @Suppress("DEPRECATION")
    private fun post(reminder: CourseReminder, nowMillis: Long, timeZone: TimeZone): Boolean {
        val current = settings()
        if (!current.enabled || reminder.daysBefore !in current.selectedDays() || !canSendNotifications()) return false
        val openCourse = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_COURSE
            data = Uri.Builder().scheme("lockin").authority("course").appendPath(reminder.courseId).build()
            putExtra(EXTRA_COURSE_ID, reminder.courseId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context, 0, openCourse, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(context, CHANNEL_ID)
            else Notification.Builder(context).setDefaults(Notification.DEFAULT_SOUND)
        val body = reminder.message()
        builder.setSmallIcon(R.drawable.ic_course_reminder)
            .setContentTitle("Przypomnienie!").setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true)
            .setWhen(nowMillis).setShowWhen(true).setContentIntent(contentIntent)
            .addExtras(Bundle().apply {
                putString(EXTRA_COURSE_ID, reminder.courseId)
                putLong(EXTRA_DEADLINE, reminder.deadlineEpochDay)
                putInt(EXTRA_DAYS_BEFORE, reminder.daysBefore)
            })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setTimeoutAfter(ReminderPlanner.endOfLocalDay(nowMillis, timeZone) - nowMillis)
        }
        return try {
            notifications.notify(NOTIFICATION_TAG + reminder.courseId, 0, builder.build())
            true
        } catch (_: SecurityException) { false }
    }

    companion object {
        const val CHANNEL_ID = "course_deadlines"
        const val ACTION_CHECK = "com.example.lockin.CHECK_COURSE_REMINDERS"
        const val ACTION_OPEN_COURSE = "com.example.lockin.OPEN_REMINDER_COURSE"
        const val EXTRA_COURSE_ID = "reminder_course_id"
        private const val EXTRA_DEADLINE = "reminder_deadline"
        private const val EXTRA_DAYS_BEFORE = "reminder_days_before"
        private const val NOTIFICATION_TAG = "course-reminder:"
        private const val DELIVERED = "delivered"
        private const val LOG_TAG = "CourseReminders"
    }
}
