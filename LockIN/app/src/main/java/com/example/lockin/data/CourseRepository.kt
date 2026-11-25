package com.example.lockin.data

import androidx.room.withTransaction

class CourseRepository(private val database: LockInDatabase) {
    private val dao = database.courseDao()

    fun observeCourses() = dao.observeCourses()
    fun observeItems(courseId: String) = dao.observeItems(courseId)
    fun observeAttempts() = dao.observeAttempts()
    suspend fun findCourse(id: String) = dao.findCourse(id)

    /** The whole import is committed at once. Unchanged items keep their progress. */
    suspend fun importCourse(course: ImportedCourse) = database.withTransaction {
        val oldCourse = dao.findCourse(course.id)
        val oldItems = dao.getItems(course.id).associateBy { it.sourceId }
        val oldProgress = dao.getProgress(course.id).associateBy { it.itemId }
        val now = System.currentTimeMillis()
        val newItems = course.items.mapIndexed { index, item ->
            ItemEntity(
                id = "${course.id}::${item.sourceId}", courseId = course.id,
                sourceId = item.sourceId, position = index, contentJson = ContentCodec.encode(item.content),
            )
        }
        val retained = if (oldCourse?.kind == course.kind.name) newItems.mapNotNull { item ->
            val old = oldItems[item.sourceId]
            if (old?.contentJson == item.contentJson) oldProgress[old.id]?.copy(itemId = item.id) else null
        } else emptyList()

        dao.insertCourse(CourseEntity(course.id, course.title, course.kind.name, course.sourceName, now))
        dao.updateCourse(course.id, course.title, course.kind.name, course.sourceName, now)
        dao.deleteItems(course.id)
        dao.insertItems(newItems)
        dao.saveProgress(retained)
    }

    suspend fun markCompleted(itemId: String, completed: Boolean) =
        dao.saveProgress(ProgressEntity(itemId, completed, System.currentTimeMillis()))

    suspend fun resetProgress(courseId: String) = dao.resetProgress(courseId)
    suspend fun deleteCourse(courseId: String) = dao.deleteCourse(courseId)

    /** Learning progress grows only for correct answers, after the exam is submitted. */
    suspend fun finishExam(courseId: String, correctItemIds: Set<String>, total: Int) =
        database.withTransaction {
            val now = System.currentTimeMillis()
            dao.saveProgress(correctItemIds.map { ProgressEntity(it, true, now) })
            dao.insertAttempt(ExamAttemptEntity(
                courseId = courseId, correct = correctItemIds.size, total = total, finishedAt = now,
            ))
        }
}
