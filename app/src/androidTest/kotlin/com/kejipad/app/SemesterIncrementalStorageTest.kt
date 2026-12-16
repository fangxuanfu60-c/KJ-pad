package com.kejipad.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kejipad.app.data.KeJiDatabaseHelper
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.UnscheduledCourse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SemesterIncrementalStorageTest {
    @Test
    fun editedSemesterAndPendingStateSurviveReopenWithoutReindexingNotes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "semester-test-" + UUID.randomUUID() + ".db"
        val note = ClassNote("n1", "Physics", "oscillator laboratory", "2026-12-16", "Lab 2")
        val course = CourseItem("c1", "Physics", "A", "Lab 2", 1, "1", startTime = "08:00", endTime = "08:45")
        val semester = SemesterData(
            "s1", "Sample semester",
            courses = listOf(course),
            unscheduledCourses = listOf(UnscheduledCourse("c2", "", "Old elective", "", "")),
            notes = listOf(note)
        )
        val other = SemesterData("s2", "Independent semester", courses = listOf(course.copy(name = "Other course")))
        val edited = semester.copy(startDate = "2026-12-07", currentWeek = 2,
            courses = listOf(course.copy(name = "Renamed physics")), unscheduledCourses = emptyList())
        val settings = "{}"
        try {
            KeJiDatabaseHelper(context, name).use { db ->
                db.saveSnapshot(semester.id, settings, listOf(semester, other), ::semesterPayload, { it.id }, "[]")
            }
            KeJiDatabaseHelper(context, name).use { db ->
                db.upsertIncremental(semester.id, settings, emptyList(), listOf(0 to edited),
                    ::semesterPayload, { error("Unchanged notes must not be reserialized") }, "[]")
                db.upsertIncremental(semester.id, settings, emptyList(), emptyList(),
                    { error("Job status must not rewrite semesters") }, { error("Job status must not rewrite notes") },
                    "[{\"noteId\":\"n1\",\"state\":\"POLLING\"}]")
            }
            KeJiDatabaseHelper(context, name).use { db ->
                val snapshot = requireNotNull(db.loadSnapshot())
                assertEquals(listOf(semesterPayload(edited), semesterPayload(other)), snapshot.semestersJsonList)
                assertEquals(listOf("n1"), snapshot.activeNotesJsonBySemester[semester.id])
                assertEquals(setOf("n1"), db.searchNoteIdsFts("oscillator", semester.id))
                assertEquals("[{\"noteId\":\"n1\",\"state\":\"POLLING\"}]", snapshot.pendingJobsJson)
                db.readableDatabase.rawQuery("SELECT name FROM courses ORDER BY semester_id", null).use { cursor ->
                    val names = buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                    assertEquals(listOf("Renamed physics", "Other course"), names)
                }
                db.readableDatabase.rawQuery("SELECT COUNT(*) FROM unscheduled_courses", null).use { cursor ->
                    check(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private fun semesterPayload(semester: SemesterData): String = JSONObject().apply {
        put("id", semester.id)
        put("startDate", semester.startDate)
        put("currentWeek", semester.currentWeek)
        put("courses", semester.courses.joinToString { it.name })
    }.toString()
}
