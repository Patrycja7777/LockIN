package com.example.lockin

import android.os.Bundle
import android.content.Intent
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import com.example.lockin.ui.LockInApp
import com.example.lockin.notifications.CourseReminderManager

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleReminderIntent(intent)
        enableEdgeToEdge()
        setContent {
            val darkTheme = model.darkTheme ?: isSystemInDarkTheme()
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.argb(230, 255, 251, 254), Color.argb(230, 29, 27, 32),
                    ) { darkTheme },
                )
            }
            LockInApp(model)
        }
    }

    override fun onResume() {
        super.onResume()
        model.refreshNotificationAccess()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        if (intent == null || intent.action != CourseReminderManager.ACTION_OPEN_COURSE) return
        val id = intent.getStringExtra(CourseReminderManager.EXTRA_COURSE_ID) ?: return
        intent.removeExtra(CourseReminderManager.EXTRA_COURSE_ID)
        model.requestNotificationCourse(id)
    }
}
