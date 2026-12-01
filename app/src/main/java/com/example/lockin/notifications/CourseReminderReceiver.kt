package com.example.lockin.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.lockin.LockInApplication

class CourseReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(
            CourseReminderManager.ACTION_CHECK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
        )) return
        val pending = goAsync()
        val application = context.applicationContext as LockInApplication
        application.reminders.refreshInBackground { pending.finish() }
    }
}
