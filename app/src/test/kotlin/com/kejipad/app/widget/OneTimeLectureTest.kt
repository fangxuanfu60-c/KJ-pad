package com.kejipad.app.widget

import com.kejipad.app.data.AppRepository
import com.kejipad.app.excel.ExcelScheduleCodec
import com.kejipad.app.model.*
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class OneTimeLectureTest {
    private val monday = LocalDate.of(2026, 12, 14)
    private val friday = monday.plusDays(4)
    private val lecture = OneTimeLecture("lecture_test", "测试讲座", friday.toString(), "13:10")
    private val course = CourseItem("known", "现有课程", "", "", 4, "5", startNode = 5, step = 1,
        startTime = "14:30", endTime = "15:15")
    private val term = SemesterData("term", "测试学期", startDate = monday.toString(), currentWeek = 1,
        slots = AppRepository.defaultPeriodSlots(), courses = listOf(course), lectures = listOf(lecture))

    @Test fun editingTemplateKeepsSlotNumberingAndDoesNotRewriteCourses() {
        val inputs = term.slots.map { it.startTime to it.endTime }.toMutableList()
        inputs[4] = "12:30" to "13:15"
        val saved = checkNotNull(editTemplateTimes(term.slots, inputs))
        val updated = term.copy(slots = saved)
        assertEquals(term.slots.map { it.id }, saved.map { it.id })
        assertEquals("12:30", saved[4].startTime)
        assertEquals("14:30", updated.courses.single().startTime)
        inputs[4] = "11:10" to "13:00"
        assertNull(editTemplateTimes(term.slots, inputs))
    }

    @Test fun thisWeekAndWidgetUseTheExactDateNotARepeatingWeekday() {
        assertEquals(listOf(lecture), lecturesInWeek(term, 1))
        assertTrue(lecturesInWeek(term, 2).isEmpty())
        val earlier = resolveWidgetAgenda(term, friday.atTime(13, 0))
        assertEquals(lecture, earlier.next?.lecture)
        assertNull(earlier.next?.end)
        assertEquals(friday.atTime(13, 10), earlier.boundary)
        val later = resolveWidgetAgenda(term, friday.atTime(13, 40))
        assertNull(later.ongoing)
        assertEquals(course, later.next?.course)
        assertEquals(lecture, later.startedWithoutEnd?.lecture)
        assertEquals(lecture, later.todayRemaining.last().lecture)
        assertNull(resolveWidgetAgenda(term, friday.plusDays(1).atStartOfDay()).startedWithoutEnd)
    }

    @Test fun knownEndAndOptionalReminderAreIndependent() {
        val zone = ZoneId.of("Asia/Shanghai")
        val alert = friday.atTime(13, 10).atZone(zone).toInstant().toEpochMilli()
        assertEquals(alert, nextLectureReminderMillis(listOf(lecture), alert - 1L, zone))
        assertNull(nextLectureReminderMillis(listOf(lecture), alert, zone))
        assertNull(nextLectureReminderMillis(listOf(lecture.copy(reminder = false)), alert - 1L, zone))
        val fixed = lecture.copy(endTime = "13:50")
        val current = resolveWidgetAgenda(term.copy(lectures = listOf(fixed)), friday.atTime(13, 30))
        assertEquals(fixed, current.ongoing?.lecture)
        assertEquals(friday.atTime(13, 50), current.boundary)
        assertNull(lecture.copy(endTime = "12:40").resolveTime())
        assertNull(lecture.copy(startTime = "24:00").resolveTime())
    }

    @Test fun optionalEndSurvivesSemesterAndLightweightWidgetHeaderRoundTrip() {
        val payload = AppRepository.semesterToJson(term, includeNotes = false)
        assertEquals(term, AppRepository.jsonToSemester(JSONObject(payload.toString())))
        payload.remove("lectures")
        assertTrue(AppRepository.jsonToSemester(payload).lectures.isEmpty())
        assertEquals(term.courses, AppRepository.jsonToSemester(payload).courses)
    }

    @Test fun timedNoonRowsAreNotDiscardedOrSetToAnInventedDefault() {
        val rows = listOf(
            listOf("中午 12:30-13:15", "午间课\n老师\n1-16周"),
            listOf("午休", ""),
            listOf("中午（时间待定）", "待确认讲座\n老师"),
            listOf("第5节 14:30-15:15", "原课\n老师\n1-16周")
        )
        val (scheduled, unscheduled) = ExcelScheduleCodec.parseMatrixSchedule(rows, 0, mapOf(1 to 0), term.slots)
        assertEquals(listOf("午间课", "原课"), scheduled.map { it.name })
        val noon = scheduled.first()
        assertEquals("12:30", noon.startTime)
        assertEquals("13:15", noon.endTime)
        assertFalse(noon.autoRecord)
        assertTrue(scheduled.last().autoRecord)
        assertEquals(listOf("待确认讲座"), unscheduled.map { it.name })
    }
}
