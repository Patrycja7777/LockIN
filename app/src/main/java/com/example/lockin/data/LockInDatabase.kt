package com.example.lockin.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey val id: String,
    val title: String,
    val kind: String,
    val sourceName: String,
    val importedAt: Long,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(defaultValue = "NULL") val deadlineEpochDay: Long? = null,
)

@Entity(
    tableName = "items",
    foreignKeys = [ForeignKey(
        entity = CourseEntity::class, parentColumns = ["id"], childColumns = ["courseId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("courseId")],
)
data class ItemEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val sourceId: String,
    val position: Int,
    val contentJson: String,
)

@Entity(
    tableName = "progress",
    foreignKeys = [ForeignKey(
        entity = ItemEntity::class, parentColumns = ["id"], childColumns = ["itemId"],
        onDelete = ForeignKey.CASCADE,
    )],
)
data class ProgressEntity(
    @PrimaryKey val itemId: String,
    val completed: Boolean,
    val updatedAt: Long,
)

@Entity(
    tableName = "exam_attempts",
    foreignKeys = [ForeignKey(
        entity = CourseEntity::class, parentColumns = ["id"], childColumns = ["courseId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("courseId")],
)
data class ExamAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: String,
    val correct: Int,
    val total: Int,
    val finishedAt: Long,
)

data class ItemWithProgress(
    @Embedded val item: ItemEntity,
    @ColumnInfo(name = "completed") val completed: Boolean,
)

data class CourseSummary(
    val id: String,
    val title: String,
    val kind: String,
    val sourceName: String,
    val total: Int,
    val completed: Int,
    val archived: Boolean = false,
    val deadlineEpochDay: Long? = null,
) {
    fun percent(): Int = if (total <= 0) 0 else (completed.toLong() * 100 / total).toInt().coerceIn(0, 100)
    fun isComplete(): Boolean = total > 0 && completed >= total
    fun stage(): String = when {
        completed == 0 -> "Nierozpoczęty"
        isComplete() -> "Ukończony"
        else -> "W trakcie"
    }
}

@Dao
interface CourseDao {
    @Query("""
        SELECT c.id, c.title, c.kind, c.sourceName, c.archived, c.deadlineEpochDay, COUNT(i.id) AS total,
               COALESCE(SUM(CASE WHEN p.completed = 1 THEN 1 ELSE 0 END), 0) AS completed
        FROM courses c
        LEFT JOIN items i ON i.courseId = c.id
        LEFT JOIN progress p ON p.itemId = i.id
        GROUP BY c.id
        ORDER BY c.deadlineEpochDay IS NULL, c.deadlineEpochDay, c.title COLLATE NOCASE
    """)
    fun observeCourses(): Flow<List<CourseSummary>>

    @Query("""
        SELECT c.id, c.title, c.kind, c.sourceName, c.archived, c.deadlineEpochDay, COUNT(i.id) AS total,
               COALESCE(SUM(CASE WHEN p.completed = 1 THEN 1 ELSE 0 END), 0) AS completed
        FROM courses c
        LEFT JOIN items i ON i.courseId = c.id
        LEFT JOIN progress p ON p.itemId = i.id
        WHERE c.id = :courseId
        GROUP BY c.id
    """)
    suspend fun getCourseSummary(courseId: String): CourseSummary?

    @Query("SELECT courseId FROM items WHERE id = :itemId")
    suspend fun findItemCourseId(itemId: String): String?

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun findCourse(id: String): CourseEntity?

    @Query("""
        SELECT i.*, COALESCE(p.completed, 0) AS completed FROM items i
        LEFT JOIN progress p ON p.itemId = i.id
        WHERE i.courseId = :courseId ORDER BY i.position
    """)
    fun observeItems(courseId: String): Flow<List<ItemWithProgress>>

    @Query("SELECT * FROM items WHERE courseId = :courseId ORDER BY position")
    suspend fun getItems(courseId: String): List<ItemEntity>

    @Query("SELECT * FROM progress WHERE itemId IN (SELECT id FROM items WHERE courseId = :courseId)")
    suspend fun getProgress(courseId: String): List<ProgressEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCourse(course: CourseEntity)

    @Query("""
        UPDATE courses SET title = :title, kind = :kind, sourceName = :sourceName,
        importedAt = :importedAt WHERE id = :id
    """)
    suspend fun updateCourse(id: String, title: String, kind: String, sourceName: String, importedAt: Long)

    @Query("DELETE FROM items WHERE courseId = :courseId")
    suspend fun deleteItems(courseId: String)

    @Insert
    suspend fun insertItems(items: List<ItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProgress(progress: ProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProgress(progress: List<ProgressEntity>)

    @Query("DELETE FROM progress WHERE itemId IN (SELECT id FROM items WHERE courseId = :courseId)")
    suspend fun resetProgress(courseId: String)

    @Query("UPDATE courses SET archived = :archived WHERE id = :courseId")
    suspend fun setArchived(courseId: String, archived: Boolean)

    @Query("UPDATE courses SET deadlineEpochDay = :epochDay WHERE id = :courseId")
    suspend fun setDeadline(courseId: String, epochDay: Long?)

    @Query("DELETE FROM courses WHERE id = :courseId")
    suspend fun deleteCourse(courseId: String)

    @Insert
    suspend fun insertAttempt(attempt: ExamAttemptEntity)

    @Query("SELECT * FROM exam_attempts ORDER BY finishedAt DESC LIMIT 20")
    fun observeAttempts(): Flow<List<ExamAttemptEntity>>
}

@Database(
    entities = [CourseEntity::class, ItemEntity::class, ProgressEntity::class, ExamAttemptEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class LockInDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE courses ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE courses ADD COLUMN deadlineEpochDay INTEGER DEFAULT NULL")
            }
        }
    }
}
