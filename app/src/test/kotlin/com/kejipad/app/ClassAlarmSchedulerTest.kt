package com.kejipad.app

import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.model.CourseItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ClassAlarmSchedulerTest {

    @Test
    fun aWeekOrPositionTemplateMustNotCreateAnotherPreClassRecordingAlarm() {
        val first = CourseItem(
            id = "synthetic-first",
            name = "Synthetic workshop",
            teacher = "Synthetic teacher",
            room = "Practice room",
            dayOfWeek = 0,
            slotId = "1",
            startTime = "08:00",
            endTime = "09:35",
            activeWeeks = setOf(14, 15),
            autoRecord = true
        )
        val second = first.copy(
            id = "synthetic-second",
            slotId = "3",
            startTime = "09:45",
            endTime = "11:20"
        )
        val beforeClass = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.NOVEMBER, 30, 7, 0, 0)
        }.timeInMillis

        val variants = listOf(
            second,
            second.copy(lecturePromptPresetId = "builtin_talk"),
            second.copy(lecturePromptOverrides = mapOf(14 to "builtin_practicum")),
            second.copy(lecturePromptOverrides = mapOf(15 to "builtin_practicum"))
        )
        for (variant in variants) {
            val schedule = listOf(first, variant)
            assertNotNull(ClassAlarmScheduler.computeRescheduledTriggerMillis(
                first, 14, 3, beforeClass, allCourses = schedule
            ))
            assertNull(ClassAlarmScheduler.computeRescheduledTriggerMillis(
                variant, 14, 3, beforeClass, allCourses = schedule
            ))
            assertNotNull(ClassAlarmScheduler.computeRescheduledTriggerMillis(
                variant, 14, 3, beforeClass, mergeConsecutive = false, allCourses = schedule
            ))
        }
    }

    @Test
    fun computeRescheduledTriggerSkipsCourseInactiveNextWeek() {
        // 仅在第 13 周周三上的课程，在周三下课后重排闹钟会推算到下周（第 14 周）周三，应校验第 14 周无课而返回 null
        val courseOnlyWeek13 = CourseItem(
            id = "c_w13",
            name = "第13周专题",
            teacher = "老师",
            room = "教室",
            dayOfWeek = 2, // 周三
            slotId = "3",
            startTime = "09:45",
            endTime = "11:25",
            activeWeeks = setOf(13),
            autoRecord = true
        )
        val wedAfterClass = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 25, 11, 30, 0) // 2026-11-25 为周三
        }.timeInMillis

        val trigger = ClassAlarmScheduler.computeRescheduledTriggerMillis(
            course = courseOnlyWeek13,
            currentWeek = 13,
            leadMinutes = 3,
            nowMillis = wedAfterClass
        )
        assertNull(trigger)
    }

    @Test
    fun computeRescheduledTriggerSchedulesNextWeekWhenActiveAndIgnoresPreviousWeekSkip() {
        val courseW13W14 = CourseItem(
            id = "c_w13_14",
            name = "连续课程",
            teacher = "老师",
            room = "教室",
            dayOfWeek = 2, // 周三
            slotId = "3",
            startTime = "09:45",
            endTime = "11:25",
            activeWeeks = setOf(13, 14),
            autoRecord = true,
            skipWeekNumber = 13 // 仅跳过第 13 周
        )
        val wedAfterClass = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 25, 11, 30, 0)
        }.timeInMillis

        val trigger = ClassAlarmScheduler.computeRescheduledTriggerMillis(
            course = courseW13W14,
            currentWeek = 13,
            leadMinutes = 3,
            nowMillis = wedAfterClass
        )
        assertNotNull(trigger)
        assertTrue(trigger!! > wedAfterClass)
    }

    @Test
    fun resolveContextCoursePrefersAutoRecordAtSameSlot() {
        val manualCourse = CourseItem(
            id = "c_manual",
            name = "手动课",
            teacher = "甲",
            room = "A101",
            dayOfWeek = 4, // 周五
            slotId = "3",
            startTime = "09:45",
            endTime = "11:25",
            activeWeeks = setOf(13),
            autoRecord = false
        )
        val autoCourse = CourseItem(
            id = "c_auto",
            name = "自动录课",
            teacher = "乙",
            room = "B202",
            dayOfWeek = 4, // 周五
            slotId = "3",
            startTime = "09:45",
            endTime = "11:25",
            activeWeeks = setOf(13),
            autoRecord = true
        )

        val duringClass = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 27, 10, 0, 0) // 周五 10:00
        }.timeInMillis

        val picked = ClassAlarmScheduler.resolveContextCourse(
            courses = listOf(manualCourse, autoCourse),
            currentWeek = 13,
            leadMinutes = 3,
            nowMillis = duringClass
        )
        assertEquals("c_auto", picked?.id)

        val beforeClass = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 27, 9, 25, 0) // 周五 09:25（即将开课）
        }.timeInMillis
        val pickedSoon = ClassAlarmScheduler.resolveContextCourse(
            courses = listOf(manualCourse, autoCourse),
            currentWeek = 13,
            leadMinutes = 3,
            nowMillis = beforeClass
        )
        assertEquals("c_auto", pickedSoon?.id)
    }

    @Test
    fun resolveContextCourseFallsBackWhenCurrentWeekHasNoActiveCourses() {
        val pastAutoCourse = CourseItem(
            id = "c_w5",
            name = "历史自动课",
            teacher = "老师",
            room = "教室",
            dayOfWeek = 0, // 周一
            slotId = "1",
            startTime = "07:40",
            endTime = "09:20",
            activeWeeks = setOf(5),
            autoRecord = true
        )
        val friMorning = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 27, 8, 0, 0) // 周五
        }.timeInMillis

        val upcomingDefault = ClassAlarmScheduler.getNextUpcomingCourse(
            courses = listOf(pastAutoCourse),
            currentWeek = 13,
            leadMinutes = 3,
            ignoreWeekFilter = false,
            nowMillis = friMorning
        )
        assertNull(upcomingDefault)

        val picked = ClassAlarmScheduler.resolveContextCourse(
            courses = listOf(pastAutoCourse),
            currentWeek = 13,
            leadMinutes = 3,
            nowMillis = friMorning
        )
        assertEquals("c_w5", picked?.id)
    }

    @Test
    fun getNextUpcomingCourseAlignsWithComputeRescheduledTriggerAcrossWeeks() {
        val cW1Only = CourseItem(
            id = "c_w1_only",
            name = "第1周专题",
            teacher = "老师A",
            room = "A101",
            dayOfWeek = 4, // 周五
            slotId = "3",
            startTime = "09:45",
            endTime = "11:25",
            activeWeeks = setOf(1),
            autoRecord = true
        )
        val cW2Only = CourseItem(
            id = "c_w2_only",
            name = "第2周课程",
            teacher = "老师B",
            room = "B202",
            dayOfWeek = 0, // 周一
            slotId = "1",
            startTime = "07:40",
            endTime = "09:20",
            activeWeeks = setOf(2),
            autoRecord = true
        )

        // 周五 12:00（第 1 周周五课程已过，顺延到第 2 周周五，cW1Only 应同时被调度与 UI 跳过）
        val friNoon = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 27, 12, 0, 0) // 2026-11-27 为周五
        }.timeInMillis
        assertNull(
            ClassAlarmScheduler.computeRescheduledTriggerMillis(cW1Only, currentWeek = 1, leadMinutes = 3, nowMillis = friNoon)
        )
        assertNull(
            ClassAlarmScheduler.getNextUpcomingCourse(listOf(cW1Only), currentWeek = 1, leadMinutes = 3, nowMillis = friNoon)
        )

        // 周日 22:00（第 1 周周日，cW2Only 在下周一第 2 周触发，真实闹钟与 UI 应口径一致返回 cW2Only）
        val sunNight = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 29, 22, 0, 0) // 2026-11-29 为周日
        }.timeInMillis
        val expectedTrigger = ClassAlarmScheduler.computeRescheduledTriggerMillis(
            cW2Only, currentWeek = 1, leadMinutes = 3, nowMillis = sunNight
        )
        val upcomingSun = ClassAlarmScheduler.getNextUpcomingCourse(
            listOf(cW1Only, cW2Only), currentWeek = 1, leadMinutes = 3, nowMillis = sunNight
        )
        assertNotNull(expectedTrigger)
        assertNotNull(upcomingSun)
        assertEquals("c_w2_only", upcomingSun!!.course.id)
        assertEquals(expectedTrigger, upcomingSun.triggerTimeMillis)

        // 当天未来尚未到达的课程仍按 currentWeek 判断（第 1 周周五 08:00 看周五 09:45 的 cW1Only）
        val friMorning = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 27, 8, 0, 0)
        }.timeInMillis
        val upcomingSameWeek = ClassAlarmScheduler.getNextUpcomingCourse(
            listOf(cW1Only), currentWeek = 1, leadMinutes = 3, nowMillis = friMorning
        )
        assertEquals("c_w1_only", upcomingSameWeek?.course?.id)
    }

    @Test
    fun b2SkippedWeeksHolidayDatesAndConsecutiveMerging() {
        val part1 = CourseItem(
            id = "c_p1",
            name = "高等数学",
            teacher = "张教授",
            room = "3-A201",
            dayOfWeek = 0, // 周一
            slotId = "1",
            startTime = "07:40",
            endTime = "09:20",
            activeWeeks = setOf(13, 14, 15),
            autoRecord = true,
            skippedWeeks = setOf(13)
        )
        val part2 = CourseItem(
            id = "c_p2",
            name = "高等数学",
            teacher = "张教授",
            room = "3-A201",
            dayOfWeek = 0, // 周一紧邻连堂
            slotId = "3",
            startTime = "09:45",
            endTime = "11:25",
            activeWeeks = setOf(13, 14, 15),
            autoRecord = true
        )

        // part1 跳过第 13 周，第 14 周有效
        assertTrue(part1.isSkippedInWeek(13))
        assertFalse(part1.isSkippedInWeek(14))

        // part2 在第 14 周识别为 part1 的连堂延续，part1 合并结束时间为 11:25
        assertTrue(ClassAlarmScheduler.isConsecutiveContinuation(part2, listOf(part1, part2), currentWeek = 14, mergeEnabled = true))
        assertEquals("11:25", ClassAlarmScheduler.resolveMergedEndTime(part1, listOf(part1, part2), currentWeek = 14, mergeEnabled = true))

        // 2026-11-30 为周一（第 14 周），若加入 holidayDates 则自动跳过 11-30 并顺延至下一周（第 15 周 12-07）
        val monMorning = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 23, 7, 0, 0) // 第 13 周周一 07:00
        }.timeInMillis
        val shifted = ClassAlarmScheduler.computeRescheduledTriggerMillis(
            course = part1,
            currentWeek = 13,
            leadMinutes = 3,
            nowMillis = monMorning,
            holidayDates = setOf("2026-11-30"),
            mergeConsecutive = true,
            allCourses = listOf(part1, part2)
        )
        assertNotNull(shifted)
        val calOut = Calendar.getInstance().apply { timeInMillis = shifted!! }
        assertEquals(Calendar.DECEMBER, calOut.get(Calendar.MONTH))
        assertEquals(7, calOut.get(Calendar.DAY_OF_MONTH))

        // 连堂第二节课在 mergeConsecutive=true 时不单独重复拉起闹钟
        val part2Mon14 = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 30, 8, 0, 0)
        }.timeInMillis
        assertNull(
            ClassAlarmScheduler.computeRescheduledTriggerMillis(
                course = part2,
                currentWeek = 14,
                leadMinutes = 3,
                nowMillis = part2Mon14,
                mergeConsecutive = true,
                allCourses = listOf(part1, part2)
            )
        )
    }

    @Test
    fun resolveNextAlertCourseAt23PmPicksTomorrowInsteadOfFinishedClassToday() {
        val xigaiToday = CourseItem(
            id = "c_xigai",
            name = "习近平新时代中国特色社会主义思想概论",
            teacher = "王老师",
            room = "MOCK-R03",
            dayOfWeek = 0, // 周一
            slotId = "7",
            startTime = "16:35",
            endTime = "18:15",
            activeWeeks = setOf(14),
            autoRecord = true
        )
        val mathTomorrow = CourseItem(
            id = "c_math_tue",
            name = "高等数学",
            teacher = "张教授",
            room = "2-B202",
            dayOfWeek = 1, // 周二
            slotId = "1",
            startTime = "07:40",
            endTime = "09:20",
            activeWeeks = setOf(14),
            autoRecord = true
        )

        // 周一晚上 23:00：习概已下课近 5 小时，无论是闹钟预告还是默认选课都必须指向明天早八高数
        val mon2300 = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 30, 23, 0, 0) // 2026-11-30 为周一
        }.timeInMillis

        val alertAt23 = ClassAlarmScheduler.resolveNextAlertCourse(
            courses = listOf(xigaiToday, mathTomorrow),
            currentWeek = 14,
            leadMinutes = 3,
            nowMillis = mon2300
        )
        assertEquals("c_math_tue", alertAt23?.id)

        val ctxAt23 = ClassAlarmScheduler.resolveContextCourse(
            courses = listOf(xigaiToday, mathTomorrow),
            currentWeek = 14,
            leadMinutes = 3,
            nowMillis = mon2300
        )
        assertEquals("c_math_tue", ctxAt23?.id)

        // 周一 18:25（刚下课 10 分钟内）：手动开录可按拖堂补录选习概，但闹钟预览仍指向明天高数
        val mon1825 = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 30, 18, 25, 0)
        }.timeInMillis
        assertEquals(
            "c_xigai",
            ClassAlarmScheduler.resolveContextCourse(listOf(xigaiToday, mathTomorrow), 14, 3, mon1825)?.id
        )
        assertEquals(
            "c_math_tue",
            ClassAlarmScheduler.resolveNextAlertCourse(listOf(xigaiToday, mathTomorrow), 14, 3, mon1825)?.id
        )
    }
}
