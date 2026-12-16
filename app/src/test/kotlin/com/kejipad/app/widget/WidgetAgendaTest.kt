package com.kejipad.app.widget

import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.WeekType
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAgendaTest {
    private val monday = LocalDate.of(2026, 9, 7)

    private fun course(id: String = "math", day: Int = 0, start: String = "08:00", end: String = "08:50") =
        CourseItem(id, id, "private teacher", "private room", day, "1", startTime = start, endTime = end)

    private fun semester(vararg courses: CourseItem) =
        SemesterData("term", "Term", startDate = monday.toString(), currentWeek = 16, courses = courses.toList())

    @Test fun elapsedReminderOrSettingNoRecordingDoesNotHideScheduledClass() {
        val morning = course().copy(autoRecord = false, skippedWeeks = setOf(1), skipWeekNumber = 1)
        val result = resolveWidgetAgenda(semester(morning), monday.atTime(7, 59))
        assertEquals(morning, result.next?.course)
        assertEquals(monday.atTime(8, 0), result.boundary)
        assertEquals("08:00", agendaTime(requireNotNull(result.next).start))
    }

    @Test fun inProgressIsNotLabelledNextAndPastClassIsExcludedFromTodayRemaining() {
        val morning = course()
        val second = course("physics", start = "10:00", end = "10:50")
        val third = course("history", start = "14:00", end = "15:00")
        val result = resolveWidgetAgenda(semester(third, morning, second), monday.atTime(10, 20))
        assertEquals(second, result.ongoing?.course)
        assertEquals(third, result.next?.course)
        assertEquals(listOf(second, third), result.todayRemaining.map { it.course })
        assertEquals(monday.atTime(10, 50), result.boundary)
    }

    @Test fun sundayMovesToActualNextTeachingWeekAndHonorsEvenWeekRule() {
        val even = course().copy(weekType = WeekType.EVEN)
        val result = resolveWidgetAgenda(semester(even), monday.plusDays(6).atTime(23, 59))
        assertEquals(monday.plusWeeks(1).atTime(8, 0), result.next?.start)
        assertEquals("明天", agendaDay(requireNotNull(result.next).start.toLocalDate(), result.now.toLocalDate()))
        assertEquals(monday.plusWeeks(1).atStartOfDay(), result.boundary)
    }

    @Test fun explicitWeeksWinOverDefaultRangeAndFinishedSemesterIsNotReplayed() {
        val lab = course().copy(activeWeeks = setOf(18), endWeek = 16)
        val before = resolveWidgetAgenda(semester(lab), monday.plusWeeks(16).atTime(10, 0))
        assertEquals(monday.plusWeeks(17).atTime(8, 0), before.next?.start)
        val after = resolveWidgetAgenda(semester(lab), monday.plusWeeks(18).atTime(10, 0))
        assertNull(after.next)
        assertTrue(after.today.isEmpty())
    }

    @Test fun beforeTermDoesNotCreateAWrongEarlierWeekAndBadTimeIsIgnored() {
        val valid = course(start = "8:00")
        val invalid = course("broken", start = "25:00")
        val result = resolveWidgetAgenda(semester(valid, invalid), monday.minusWeeks(2).atTime(6, 0))
        assertEquals(monday.atTime(8, 0), result.next?.start)
        assertTrue(result.today.isEmpty())
    }

    @Test fun exactEndIsNoLongerOngoingAndNextOccurrenceIsNeverYesterdaysCourse() {
        val classOnce = course().copy(endWeek = 1)
        val ended = resolveWidgetAgenda(semester(classOnce), monday.atTime(8, 50))
        assertNull(ended.ongoing)
        assertNull(ended.next)
        assertEquals(1, ended.today.size)
        assertTrue(ended.todayRemaining.isEmpty())
        val following = resolveWidgetAgenda(semester(classOnce), monday.plusDays(1).atStartOfDay())
        assertTrue(following.today.isEmpty())
    }

    @Test fun overnightCourseCanBeCurrentOnTheNextCalendarDate() {
        val overnight = course(day = 6, start = "23:30", end = "00:20")
        val time = monday.plusWeeks(1).atTime(0, 10)
        val result = resolveWidgetAgenda(semester(overnight), time)
        assertEquals(overnight, result.ongoing?.course)
        assertEquals(time.toLocalDate().atTime(0, 20), result.boundary)
    }

    @Test fun supportsThreeDpLayoutsAndCourseTitleCanBeHidden() {
        assertEquals(AgendaFace.NEXT, agendaFace(215, 180))
        assertEquals(AgendaFace.TODAY, agendaFace(216, 143))
        assertEquals(AgendaFace.TODAY_TALL, agendaFace(216, 144))
        assertEquals("课程", agendaCourseTitle("Private course", true))
        assertEquals("Private course", agendaCourseTitle(" Private course ", false))
        assertEquals("课堂录音", agendaCourseTitle("", false, "课堂录音"))
    }

    @Test fun recordingButtonRequiresMatchingLiveSessionAndAStateChange() {
        assertTrue(allowRecordingWidgetAction(true, "session", "session", false, true))
        assertTrue(allowRecordingWidgetAction(true, "session", "session", true, false))
        assertFalse(allowRecordingWidgetAction(true, "session", "session", true, true))
        assertFalse(allowRecordingWidgetAction(true, "next", "session", false, true))
        assertFalse(allowRecordingWidgetAction(false, "session", "session", false, true))
        assertFalse(allowRecordingWidgetAction(true, "", "", false, true))
    }
}
