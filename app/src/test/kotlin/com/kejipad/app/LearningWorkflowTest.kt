package com.kejipad.app

import com.kejipad.app.model.*
import com.kejipad.app.ui.*
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Test

class LearningWorkflowTest {
    private fun lecture(day: String) = ClassNote(day, "规划", "课堂 $day", "$day 14:00", "")

    @Test fun inclusiveMonthAndTeachingWeekBoundaries() {
        val dates = LectureRange("日期", LocalDate.parse("2026-09-28"), LocalDate.parse("2026-10-11"))
        val weeks = LectureRange(weeks=4..5)
        listOf(dates, weeks).forEach { range ->
            fun accepts(day: String) = range.contains(lecture(day), "2026-09-07")
            assertFalse(accepts("2026-09-27"))
            assertTrue(accepts("2026-09-28"))
            assertTrue(accepts("2026-10-11"))
            assertFalse(accepts("2026-10-12"))
        }
    }

    @Test fun unconfirmedScopeUsesLessonDateNotCreationDate() {
        val start = "2026-09-07"
        val pending = LectureRange.unconfirmedLessonDate
        val legacy = lecture("2026-09-08")
        val corrected = legacy.copy(lessonDate = "2026-09-10")
        val invalid = legacy.copy(lessonDate = "2026-02-31")
        val undated = legacy.copy(lessonDate = "", createdAtText = "旧记录")
        assertTrue(pending.isFiltered)
        assertTrue(pending.contains(legacy, start))
        assertTrue(pending.contains(invalid, start))
        assertTrue(pending.contains(undated, start))
        assertFalse(pending.contains(corrected, start))
        assertTrue(LectureRange(weeks = 1..1).contains(legacy, start))
        assertFalse(LectureRange(weeks = 1..1).contains(undated, start))
        assertTrue(LectureRange().contains(undated, start))
    }

    @Test fun confirmedLessonDateStillTakesPrecedenceOverCreationDate() {
        val note = lecture("2026-10-01").copy(lessonDate = "2026-9-8")
        val start = "2026-09-07"
        assertTrue(LectureRange(weeks = 1..1).contains(note, start))
        assertFalse(LectureRange(weeks = 4..4).contains(note, start))
        assertFalse(LectureRange.unconfirmedLessonDate.contains(note, start))
    }

    @Test fun longFirstLectureDoesNotDisplaceRelevantLastLecture() {
        val notes = (1..6).map { i ->
            lecture("2026-10-0$i").copy(summaryMarkdown="提纲$i"+"例".repeat(2500),
                lectureRecordMarkdown=if(i==6) "产权界定的依据" else "无关".repeat(4000))
        }
        val context = buildCourseJointStudyContext("规划", notes, 2800, "产权界定")
        (1..6).forEach { assertTrue("提纲$it" in context) }
        assertTrue("产权界定的依据" in context)
    }

    @Test fun wordPaperKeepsAnswersOutOfQuestionsAndEscapesText() {
        val item = StudyBankQuestion("q","s","A&B","n","章","主题",StudyQuestionType.SHORT_ANSWER,
            stem="如何判断 a<b？",referenceAnswer="标准答案")
        val f = File.createTempFile("paper",".docx")
        try {
            fun xml(mode:Int):String {
                ReviewPaper.write(f,"A&B",listOf(item),false,mode,true,true)
                return ZipFile(f).use { z -> z.getInputStream(z.getEntry("word/document.xml")).bufferedReader().readText() }
            }
            assertFalse("标准答案" in xml(1))
            assertFalse("如何判断" in xml(2))
            val pair=xml(0).split("<w:pageBreakBefore/>")
            assertEquals(2,pair.size)
            assertTrue("a&lt;b" in pair.first() && "标准答案" in pair.last())
        } finally { f.delete() }
    }
}
