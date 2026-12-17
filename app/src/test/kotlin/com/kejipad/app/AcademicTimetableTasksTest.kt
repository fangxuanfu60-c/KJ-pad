package com.kejipad.app

import com.kejipad.app.data.AppRepository
import com.kejipad.app.data.decodeAcademicTasks
import com.kejipad.app.data.encodeAcademicTasks
import com.kejipad.app.model.AcademicTaskKind
import com.kejipad.app.model.AcademicTaskStatus
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.PendingTranscriptionJob
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.model.academicTaskSignals
import com.kejipad.app.model.reduceAcademicTasks
import com.kejipad.app.model.stripAcademicTaskEvidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AcademicTimetableTasksTest {
    private val zone = "Asia/Shanghai"
    private val lesson = LocalDate.of(2026, 12, 16)
    private val course = CourseItem("fake-course-A", "虚构课程", "", "", 2, "1",
        startTime = "09:00", endTime = "10:00", autoRecord = true)
    private fun note(id: String = "synthetic-1", day: LocalDate = lesson,
        courseId: String = course.id, vararg sentences: String): ClassNote {
        val started = day.atTime(9, 0).atZone(ZoneId.of(zone)).toInstant().toEpochMilli()
        return ClassNote(id, "虚构课程", "合成录音", "", "",
            lessonDate = day.toString(), scheduleCourseId = courseId,
            recordedSpans = listOf(RecordedSpan(started, started + 600_000, 0, 600)),
            transcript = sentences.mapIndexed { i, text -> TranscriptSegment(i * 30 + 8, text) })
    }

    private fun record(vararg evidence: String) = "笔记正文\n<!-- CLASS_AFFAIRS_START -->\n## 作业与截止\n" +
        evidence.joinToString("\n") { "<!-- SCHEDULE_EVIDENCE: $it -->" } + "\n<!-- CLASS_AFFAIRS_END -->"
    private fun parse(note: ClassNote, vararg evidence: String) =
        academicTaskSignals(record(*evidence), note, course, zone, note.id)

    @Test fun exactQuoteLinksCrossWeekDateAndSameTimeCourseIsNotChanged() {
        val assignment = "请大家下周三上午9点提交第一次作业"
        val exam = "期末考试定于本周五下午3点举行"
        val n = note(sentences = arrayOf("$assignment。", "$exam。"))
        val originalSemester = SemesterData("synthetic-term", "合成学期", courses = listOf(course))
        val tasks = reduceAcademicTasks(emptyMap(), parse(n, assignment, exam))
        val appTask = tasks.values.single { it.evidence.kind == AcademicTaskKind.ASSIGNMENT }
        assertEquals(LocalDate.of(2026, 12, 23), appTask.day)
        assertEquals(LocalTime.of(9, 0), appTask.clock)
        assertEquals(n.id, appTask.evidence.noteId)
        assertEquals(8, appTask.evidence.timeSec)
        assertEquals(assignment, appTask.evidence.transcript)
        assertEquals(LocalTime.of(15, 0), tasks.values.single { it.evidence.kind == AcademicTaskKind.EXAM }.clock)
        assertEquals(listOf(course), originalSemester.courses)
        assertEquals("09:00", originalSemester.courses.single().startTime)
        assertTrue(originalSemester.courses.single().autoRecord)
        assertEquals(tasks, reduceAcademicTasks(tasks, parse(n, assignment, exam)))
    }

    @Test fun chineseDateYearRolloverAndExamRegistrationAreKeptAsDateOnlyWhenAppropriate() {
        val exam = "期末考试报名截止到一月五日"
        val n = note(day = LocalDate.of(2026, 12, 30), sentences = arrayOf(exam))
        val event = reduceAcademicTasks(emptyMap(), parse(n, exam)).values.single()
        assertEquals(LocalDate.of(2027, 1, 5), event.day)
        assertNull(event.clock)
        assertEquals(AcademicTaskKind.EXAM_REGISTRATION, event.evidence.kind)
    }

    @Test fun examplesRumorsUnsupportedDatesAndWrongDateNeverActivateAnEvent() {
        val cases = mapOf(
            "假设期末考试定于明天举行" to "期末考试定于明天举行",
            "学生说期末考试定于明天举行" to "学生说期末考试定于明天举行",
            "期末考试定于明天举行吗？" to "期末考试定于明天举行吗",
            "期末考试暂定于下周五举行" to "期末考试暂定于下周五举行",
            "期末考试定于周五举行" to "期末考试定于周五举行",
            "期末考试定于下下周五举行" to "期末考试定于下下周五举行",
            "期末考试定于明天举行" to "期末考试定于后天举行",
            "期末考试不会安排在12月28日" to "期末考试不会安排在12月28日",
            "本次作业请于12月28日前提交" to "本次作业请于12月28日前提交",
            "第一次作业请查阅参考书目" to "第一次作业请查阅参考书目",
            "期末考试的范围是第五章" to "期末考试的范围是第五章",
            "报名和考试定于明天举行" to "报名和考试定于明天举行",
            "期末考试定于2026-02-31举行" to "期末考试定于2026-02-31举行",
            "下午请大家准时上课" to "下午请大家准时上课"
        )
        for ((spoken, model) in cases) {
            val states = reduceAcademicTasks(emptyMap(), parse(note(sentences = arrayOf(spoken)), model))
            assertFalse(spoken, states.values.any { it.status == AcademicTaskStatus.ACTIVE })
        }
    }

    @Test fun sameSubjectWithoutAnExplicitCorrectionIsHeldButLaterCorrectionAndCancellationWin() {
        val original = "第一次作业请于下周五提交"
        val conflicting = "第一次作业请于下周四提交"
        val updated = "第一次作业原定下周四提交，现在改到下周日晚上六点提交"
        val cancelled = "第一次作业不用提交了"
        val n = note(sentences = arrayOf(original, conflicting, updated, cancelled))
        val origMap = reduceAcademicTasks(emptyMap(), parse(n.copy(transcript = n.transcript.take(1)), original))
        val ambiguous = reduceAcademicTasks(origMap, parse(n.copy(transcript = n.transcript.take(2)), original, conflicting))
        assertEquals(AcademicTaskStatus.REVIEW, ambiguous.values.single().status)
        val fixed = reduceAcademicTasks(ambiguous, parse(n.copy(transcript = n.transcript.take(3)), original, conflicting, updated))
        assertEquals(LocalDate.of(2026, 12, 27), fixed.values.single().day)
        assertEquals(LocalTime.of(18, 0), fixed.values.single().clock)
        val removed = reduceAcademicTasks(fixed, parse(n, original, conflicting, updated, cancelled))
        assertEquals(AcademicTaskStatus.CANCELLED, removed.values.single().status)
        assertNull(removed.values.single().day)
        assertEquals(removed, reduceAcademicTasks(removed, parse(n.copy(transcript = n.transcript.take(1)), original)))
    }

    @Test fun unrelatedNegationsOrPartialCancellationDoNotDeleteAnyTask() {
        val hw = "第一次作业请于下周五提交"
        val exam = "期末考试定于下周四举行"
        val later = listOf("第一次作业不用提交纸质版，电子版请于12月28日前提交",
            "期末考试取消报名限制", "期末考试不会安排在12月28日",
            "第一次作业尚未取消", "第一次作业不能取消", "第一次作业不应取消",
            "老师没有取消第一次作业", "第一次作业可能取消")
        val prev = reduceAcademicTasks(emptyMap(), parse(note(sentences = arrayOf(hw, exam)), hw, exam))
        val correction = note("later", lesson.plusDays(1), sentences = later.toTypedArray())
        assertEquals(prev, reduceAcademicTasks(prev, parse(correction, *later.toTypedArray())))
    }

    @Test fun changeInNextOccurrenceUsesItsOwnDayAndNeverTouchesIdenticalCourseNames() {
        val original = "期末考试定于十二月三十日举行"
        val earlier = parse(note(sentences = arrayOf(original)), original)
        val newerDay = lesson.plusWeeks(1)
        val changed = "期末考试改到明天举行"
        val n2 = note("synthetic-next", newerDay, sentences = arrayOf(changed))
        val task = reduceAcademicTasks(emptyMap(), earlier)
        val updated = reduceAcademicTasks(task, parse(n2, changed))
        assertEquals(LocalDate.of(2026, 12, 24), updated.values.single().day)
        val other = course.copy(id = "fake-course-B")
        val n3 = note("unrelated", newerDay, other.id, original)
        val another = academicTaskSignals(record(original), n3, other, zone, n3.id)
        val separately = reduceAcademicTasks(updated, another)
        assertEquals(2, separately.size)
        assertEquals(LocalDate.of(2026, 12, 30), separately.values.single { it.evidence.courseId == other.id }.day)
        assertTrue(academicTaskSignals(record(original), n3, course, zone, n3.id).isEmpty())
    }

    @Test fun untrustworthyClockIsNotInventedAndMidnightBoundaryIsHeldForReview() {
        val midday = "期末考试定于明天中午一点举行"
        val tomorrow = reduceAcademicTasks(emptyMap(), parse(note(sentences = arrayOf(midday)), midday)).values.single()
        assertEquals(lesson.plusDays(1), tomorrow.day)
        assertNull(tomorrow.clock)
        for (phrase in listOf("期末考试定于明天晚上12点举行", "期末考试定于明天晚上12:00举行")) {
            val result = reduceAcademicTasks(emptyMap(), parse(note(sentences = arrayOf(phrase)), phrase)).values.single()
            assertEquals(AcademicTaskStatus.REVIEW, result.status)
            assertNull(result.day)
        }
    }

    @Test fun legacyImportedDerivativeMismatchedDateAndUnnominatedAreExcluded() {
        val words = "期末考试定于明天举行"
        val fresh = note(sentences = arrayOf(words))
        assertTrue(academicTaskSignals(record(words), fresh, course, "", fresh.id).isEmpty())
        assertTrue(parse(fresh.copy(derivedFromNoteId = "original"), words).isEmpty())
        assertTrue(parse(fresh.copy(lessonDate = lesson.plusDays(1).toString()), words).isEmpty())
        assertTrue(parse(fresh.copy(recordedSpans = emptyList()), words).isEmpty())
        assertTrue(academicTaskSignals(record(words), fresh, course, zone, "other-id").isEmpty())
        assertTrue(parse(fresh).isEmpty())
        assertFalse(stripAcademicTaskEvidence(record(words)).contains("SCHEDULE_EVIDENCE"))
        val job = PendingTranscriptionJob("test", "semester", "", course.id, "", "", "", 600, 2)
        val json = AppRepository.pendingJobsToJson(listOf(job, job.copy(noteId = "fresh", academicTaskZoneId = zone)))
        val restored = AppRepository.jsonToPendingJobs(json)
        assertEquals("", restored[0].academicTaskZoneId)
        assertEquals(zone, restored[1].academicTaskZoneId)
    }

    @Test fun userEditableDateDoneOrDeleteKeepsStateAndTombstonesAfterRestartAndReplay() {
        val sentence = "第一次作业请于下周五提交"
        val later = "第1次作业改到明天提交"
        val signals = parse(note(sentences = arrayOf(sentence)), sentence)
        val more = parse(note("later", lesson.plusDays(1), sentences = arrayOf(later)), later)
        val base = reduceAcademicTasks(emptyMap(), signals).values.single()
        assertEquals(base.id, more.single().id)
        val repeated = "第1次作业请于12月25日提交"
        val secondSession = note("new", lesson.plusDays(2), sentences = arrayOf(repeated))
        val dedup = reduceAcademicTasks(mapOf(base.id to base), parse(secondSession, repeated))
        assertEquals(1, dedup.size)
        assertEquals(AcademicTaskStatus.ACTIVE, dedup.values.single().status)
        val manuallyChanged = com.kejipad.app.model.userEditAcademicTask(base, "自定", "虚构课",
            lesson.plusDays(4), LocalTime.NOON, true)
        assertTrue(manuallyChanged.done)
        val reopened = com.kejipad.app.model.userEditAcademicTask(manuallyChanged, "自定", "虚构课",
            lesson.plusDays(4), LocalTime.NOON, false)
        assertFalse(reopened.done)
        assertEquals(lesson.plusDays(4), reopened.day)
        val delete = com.kejipad.app.model.userDeleteAcademicTask(reopened)
        assertEquals(AcademicTaskStatus.DELETED, delete.status)
        assertTrue(delete.evidence.transcript.isEmpty())
        for (state in listOf(manuallyChanged, reopened, delete)) {
            val loaded = decodeAcademicTasks(encodeAcademicTasks(mapOf(state.id to state)))
            assertNotNull(loaded[state.id])
            assertEquals(state, loaded[state.id])
            assertEquals(loaded, reduceAcademicTasks(loaded, signals + more))
        }
    }
}
