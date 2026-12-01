package com.example.lockin

import android.app.Application
import androidx.room.Room
import com.example.lockin.data.LockInDatabase
import com.example.lockin.data.CourseRepository
import com.example.lockin.notifications.CourseReminderManager

class LockInApplication : Application() {
    val database: LockInDatabase by lazy {
        Room.databaseBuilder(this, LockInDatabase::class.java, "lockin.db")
            .addMigrations(LockInDatabase.MIGRATION_1_2, LockInDatabase.MIGRATION_2_3)
            .build()
    }
    val repository: CourseRepository by lazy { CourseRepository(database) }
    val reminders: CourseReminderManager by lazy { CourseReminderManager(this, repository) }

    override fun onCreate() {
        super.onCreate()
        reminders.start()
    }

    override fun onTerminate() {
        reminders.close()
        super.onTerminate()
    }
}
