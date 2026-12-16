package com.kejipad.app

import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.service.FloatingCaptionService
import com.kejipad.app.ui.buildLessonStarterQuestions
import com.kejipad.app.ui.components.estimateJointStudyChars
import com.kejipad.app.ui.components.formatJointStudyCharCount
import com.kejipad.app.ui.notes.findNoteSearchHit
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class UxPolishR7Test {

    @Test
    fun singleDayCancelSkipsOnlyThatDateWithoutTouchingSkippedWeeks() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 14, 7, 30, 0) // Monday 07:30
            set(Calendar.MILLISECOND, 0)
        }
        val mondayMillis = cal.timeInMillis
        val mondayIso = ClassAlarmScheduler.formatDateIso(mondayMillis)
        val mondayCourse = CourseItem(
            id = "c_mon",
            name = "高等数学",
            teacher = "张老师",
            room = "A101",
            dayOfWeek = 0, // Monday
            slotId = "s1",
            startTime = "08:00",
            endTime = "09:40",
            autoRecord = true
        )

        val normalTrigger = ClassAlarmScheduler.computeRescheduledTriggerMillis(
            course = mondayCourse,
            currentWeek = 10,
            leadMinutes = 3,
            nowMillis = mondayMillis
        )
        assertNotNull(normalTrigger)
        assertEquals(mondayIso, ClassAlarmScheduler.formatDateIso(normalTrigger!!))

        val skippedTodayTrigger = ClassAlarmScheduler.computeRescheduledTriggerMillis(
            course = mondayCourse,
            currentWeek = 10,
            leadMinutes = 3,
            nowMillis = mondayMillis,
            skippedDateForCourse = mondayIso
        )
        assertNotNull(skippedTodayTrigger)
        assertNotEquals("当天取消后不应在当天再触发", mondayIso, ClassAlarmScheduler.formatDateIso(skippedTodayTrigger!!))
        assertTrue("未修改 skippedWeeks", mondayCourse.skippedWeeks.isEmpty())
        assertTrue(ClassAlarmScheduler.isSkippedCourseDate("c_mon", mondayMillis, mapOf("c_mon" to mondayIso)))
        assertFalse(ClassAlarmScheduler.isSkippedCourseDate("c_mon", mondayMillis + 24 * 3600_000L, mapOf("c_mon" to mondayIso)))
    }

    @Test
    fun floatingPillElapsedFormatHandlesMinutesAndHours() {
        assertEquals("00:00", FloatingCaptionService.formatElapsedForPill(0))
        assertEquals("01:12", FloatingCaptionService.formatElapsedForPill(72))
        assertEquals("59:59", FloatingCaptionService.formatElapsedForPill(3599))
        assertEquals("1:05:09", FloatingCaptionService.formatElapsedForPill(3909))
    }

    @Test
    fun searchHitFindsSummaryRecordTranscriptAndAffairsWithJumpTargets() {
        val note = ClassNote(
            id = "n_hit",
            courseName = "经济学",
            title = "第5讲",
            createdAtText = "2026-12-15 10:00",
            sizeMb = "2.0 MB",
            room = "B202",
            summaryMarkdown = "# 核心概念\n边际效用递减规律指出消费越多增量越小。",
            lectureRecordMarkdown = "课堂补充：帕累托最优的条件。",
            transcript = listOf(
                TranscriptSegment(120, "我们今天讲一下消费者均衡"),
                TranscriptSegment(750, "这里特别注意无差异曲线的斜率")
            ),
            classAffairsMarkdown = "实验二：下周三提交报告"
        )

        val summaryHit = findNoteSearchHit(note, "边际效用")
        assertNotNull(summaryHit)
        assertEquals("讲义", summaryHit!!.sourceLabel)
        assertEquals(0, summaryHit.targetSubTab)
        assertNull(summaryHit.seekSec)
        assertTrue(summaryHit.snippet.contains("边际效用"))

        val recordHit = findNoteSearchHit(note, "帕累托")
        assertNotNull(recordHit)
        assertEquals("记录", recordHit!!.sourceLabel)
        assertEquals(1, recordHit.targetSubTab)
        assertEquals(0, recordHit.targetRecordSubMode)

        val transcriptHit = findNoteSearchHit(note, "无差异曲线")
        assertNotNull(transcriptHit)
        assertEquals("逐字稿 12:30", transcriptHit!!.sourceLabel)
        assertEquals(1, transcriptHit.targetSubTab)
        assertEquals(1, transcriptHit.targetRecordSubMode)
        assertEquals(750, transcriptHit.seekSec)

        val affairsHit = findNoteSearchHit(note, "下周三提交")
        assertNotNull(affairsHit)
        assertEquals("事务", affairsHit!!.sourceLabel)
        assertEquals(1, affairsHit.targetSubTab)
        assertEquals(3, affairsHit.targetRecordSubMode)

        assertNull(findNoteSearchHit(note, "不存在的关键词"))
        assertNull(findNoteSearchHit(note, "   "))
    }

    @Test
    fun consecutiveClassCreatesBreakAndNextSlotAnchorsInsideRecordedSpan() {
        val day = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 14, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = day.timeInMillis // 08:00
        val endMs = startMs + 220 * 60_000L // 11:40 (covering 08:00-09:40 and 10:00-11:40)

        val slot1 = CourseItem(
            id = "c1", name = "数据结构", teacher = "李老师", room = "B101",
            dayOfWeek = 0, slotId = "s1", startTime = "08:00", endTime = "09:40"
        )
        val slot2 = CourseItem(
            id = "c2", name = "数据结构", teacher = "李老师", room = "B101",
            dayOfWeek = 0, slotId = "s2", startTime = "10:00", endTime = "11:40"
        )
        val span = RecordedSpan(wallStartMs = startMs, wallEndMs = endMs, audioStartSec = 0, audioEndSec = 220 * 60)

        val anchors = ClassAlarmScheduler.computeConsecutiveBoundaryAnchors(
            course = slot1,
            allCourses = listOf(slot1, slot2),
            currentWeek = 10,
            mergeEnabled = true,
            recordedSpans = listOf(span)
        )
        assertEquals(2, anchors.size)
        assertEquals(100 * 60, anchors[0].timeSec) // 09:40 -> 100 min from 08:00
        assertTrue(anchors[0].label.contains("课间"))
        assertEquals(120 * 60, anchors[1].timeSec) // 10:00 -> 120 min from 08:00
        assertTrue(anchors[1].label.contains("第 2 节开始"))
    }

    @Test
    fun lessonStarterQuestionsUseRealHeadingsAndJointCharEstimateFlagsOverBudget() {
        val note = ClassNote(
            id = "n_st", courseName = "操作系统", title = "第4讲",
            createdAtText = "2026-12-15 10:00", sizeMb = "1.0 MB", room = "A201",
            summaryMarkdown = "## 一、进程与线程\n内容...\n## 二、死锁预防\n内容..."
        )
        val qs = buildLessonStarterQuestions(note, includedCount = 1)
        assertEquals(3, qs.size)
        assertTrue(qs[0].contains("进程与线程"))
        assertTrue(qs[1].contains("死锁预防"))

        val big = note.copy(summaryMarkdown = "甲".repeat(25000))
        val (chars, over) = estimateJointStudyChars(listOf(big), budgetChars = 24000)
        assertEquals(25000, chars)
        assertTrue(over)
        assertEquals("约 2.5 万字", formatJointStudyCharCount(25000))
        assertEquals("约 1.8 千字", formatJointStudyCharCount(1800))
        assertEquals("约 600 字", formatJointStudyCharCount(600))
    }

    @Test
    fun effectiveScheduleSlotsExpandBeyond11AndPreserve2155EndTime() {
        val base11 = com.kejipad.app.data.AppRepository.defaultPeriodSlots()
        assertEquals(11, base11.size)
        assertEquals("21:55", base11.last().endTime)

        val normal = CourseItem(
            id = "c_9_11", name = "国土空间规划原理", teacher = "张老师", room = "2-226",
            dayOfWeek = 0, slotId = "9", startNode = 9, step = 3, startTime = "19:20", endTime = "21:55"
        )
        val same11 = com.kejipad.app.ui.resolveEffectiveScheduleSlots(base11, listOf(normal))
        assertEquals(11, same11.size)
        assertEquals("21:10", same11[10].startTime)
        assertEquals("21:55", same11[10].endTime)

        val late12 = CourseItem(
            id = "c_9_12", name = "晚间实验", teacher = "李老师", room = "3-101",
            dayOfWeek = 2, slotId = "9", startNode = 9, step = 4, startTime = "19:20", endTime = "22:50"
        )
        val expanded = com.kejipad.app.ui.resolveEffectiveScheduleSlots(base11, listOf(normal, late12))
        assertEquals(12, expanded.size)
        assertEquals("12", expanded[11].id)
        assertEquals("22:05", expanded[11].startTime)
        assertEquals("22:50", expanded[11].endTime)
    }

    @Test
    fun overtimeGraceExtendsAutoStopAndRespectsNextClassBoundary() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 15, 10, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val baseStopMs = baseCal.timeInMillis // 10:30

        val curCourse = CourseItem(
            id = "c1", name = "土地资源学", teacher = "王老师", room = "3-B308",
            dayOfWeek = 1, slotId = "3", startNode = 3, step = 1, startTime = "09:45", endTime = "10:30"
        )
        val nextCourseTight = CourseItem(
            id = "c2", name = "环境经济学", teacher = "张老师", room = "2-305",
            dayOfWeek = 1, slotId = "4", startNode = 4, step = 1, startTime = "10:36", endTime = "11:25"
        )

        // 0 分钟：准点停
        assertEquals(
            baseStopMs,
            ClassAlarmScheduler.computeAutoStopWithOvertimeGraceMillis(
                baseStopAtMillis = baseStopMs, graceMinutes = 0, currentDayOfWeek = 1,
                allCourses = listOf(curCourse), currentWeek = 16, excludeCourseId = "c1"
            )
        )
        // 无紧邻下节课：顺延 5 分钟 -> 10:35
        assertEquals(
            baseStopMs + 5 * 60_000L,
            ClassAlarmScheduler.computeAutoStopWithOvertimeGraceMillis(
                baseStopAtMillis = baseStopMs, graceMinutes = 5, currentDayOfWeek = 1,
                allCourses = listOf(curCourse), currentWeek = 16, excludeCourseId = "c1"
            )
        )
        // 下节课 10:36 开始，延 10 分钟应被截断在 10:34（下一节前 2 分钟）
        assertEquals(
            baseStopMs + 4 * 60_000L,
            ClassAlarmScheduler.computeAutoStopWithOvertimeGraceMillis(
                baseStopAtMillis = baseStopMs, graceMinutes = 10, currentDayOfWeek = 1,
                allCourses = listOf(curCourse, nextCourseTight), currentWeek = 16, excludeCourseId = "c1"
            )
        )
    }
}
