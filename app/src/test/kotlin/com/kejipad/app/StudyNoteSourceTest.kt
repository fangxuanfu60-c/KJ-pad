package com.kejipad.app

import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.RecordingKnowledge
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyQuestionType
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.ui.StudyAiQuestionGenerator as Engine
import com.kejipad.app.ui.resolveStudyNoteSource
import org.junit.Assert.*
import org.junit.Test

class StudyNoteSourceTest {
    private val quote = "弯曲程度取决于荷载的位置与支点间距"
    private val note = ClassNote("lesson-one", "虚构结构课", "第一课", "", "",
        lectureRecordMarkdown = "# 桥梁稳定条件\n\n桥面**弯曲程度**取决于荷载的位置与支点间距。\n\n# 纸盒成形步骤\n\n沿着中线折叠再连接两侧翼板。",
        summaryMarkdown = "讲义上另一段材料力学介绍",
        transcript = listOf(TranscriptSegment(46, "过场"), TranscriptSegment(135, "老师说：$quote。")))
    private val q = StudyBankQuestion("q1", "term-a", note.courseName, note.id, "桥梁稳定条件",
        "纸桥跨度与稳定性", StudyQuestionType.SHORT_ANSWER, sourceSection = "桥梁稳定条件",
        sourceQuote = quote, matchedSec = 46)

    @Test fun sameClassBodyWinsOverLegacyOrEvenVerifiedTranscriptSeconds() {
        val route = requireNotNull(resolveStudyNoteSource(q.copy(matchedSec = 135), note, "term-a"))
        assertEquals(note.id, route.noteId)
        assertEquals("term-a", route.semesterId)
        assertEquals(quote, route.quote)
        assertEquals(1, route.recordBlockIdx)
        assertNull(route.transcriptSec)
    }

    @Test fun rejectsDifferentLessonSameNameAndDifferentTermAndDeletedOrRawNote() {
        assertNull(resolveStudyNoteSource(q, note.copy(id = "lesson-two", title = "第二课"), "term-a"))
        assertNull(resolveStudyNoteSource(q, note, "term-b"))
        assertNull(resolveStudyNoteSource(q, note.copy(deletedAtMillis = 1L), "term-a"))
        assertNull(resolveStudyNoteSource(q, note.copy(recordingKnowledge = RecordingKnowledge.RETRY), "term-a"))
        assertNull(resolveStudyNoteSource(q, null, "term-a"))
    }

    @Test fun oldQuestionGetsExactHeadingOrDisclosedRecordStartButNeverHandout() {
        val old = q.copy(sourceQuote = "", matchedSec = null)
        assertEquals(0, resolveStudyNoteSource(old, note, "term-a")?.recordBlockIdx)
        val faded = old.copy(sourceSection = "", chapterTitle = "无关标题")
        val route = requireNotNull(resolveStudyNoteSource(faded, note, "term-a"))
        assertTrue(route.recordStartOnly)
        assertTrue(route.quote.isEmpty())
        assertNull(resolveStudyNoteSource(faded, note.copy(lectureRecordMarkdown = ""), "term-a"))
        assertNull(resolveStudyNoteSource(faded.copy(sourceQuote = note.summaryMarkdown), note.copy(lectureRecordMarkdown = ""), "term-a"))
    }

    @Test fun transcriptRequiresWholeLocalQuoteAndNeverGuessesFromSameTopicOrOldSecond() {
        val oral = note.copy(lectureRecordMarkdown = "")
        val route = requireNotNull(resolveStudyNoteSource(q, oral, "term-a"))
        assertEquals(135, route.transcriptSec)
        assertNull(route.recordBlockIdx)
        assertNull(resolveStudyNoteSource(q.copy(sourceQuote = "${quote}外部拼接", matchedSec = 135), oral, "term-a"))
        val duplicate = oral.copy(transcript = oral.transcript + TranscriptSegment(278, quote))
        assertNull(resolveStudyNoteSource(q, duplicate, "term-a"))
        assertEquals(278, resolveStudyNoteSource(q.copy(matchedSec = 278), duplicate, "term-a")?.transcriptSec)
    }

    @Test fun duplicateBodyQuoteIsResolvedByExactSectionNotByFirstOccurrence() {
        val duplicate = note.copy(lectureRecordMarkdown = "# 演示与观察\n\n$quote。\n\n# 桥梁稳定条件\n\n$quote。")
        val route = requireNotNull(resolveStudyNoteSource(q, duplicate, "term-a"))
        assertEquals(3, route.recordBlockIdx)
        assertNull(route.transcriptSec)
    }

    @Test fun onlyPreparedBodyOrShortBoundedTranscriptIsUsedForGeneration() {
        val long = note.copy(transcript = (1..450).map {
            TranscriptSegment(it * 17, "片段$it 混合口语细节很长。" + "实验讨论".repeat(35))
        } + TranscriptSegment(8000, "课堂通知：截止日期在本周，按要求交作业。"))
        val fromBody = Engine.lectureParts(long)
        assertTrue(fromBody.all { it.startsWith("【课堂记录】") && "混合口语细节" !in it && note.summaryMarkdown !in it })
        val fromSpeech = Engine.lectureParts(long.copy(lectureRecordMarkdown = ""))
        val snippets = Regex("\\[\\d+s]").findAll(fromSpeech.joinToString("\n")).count()
        assertTrue(snippets in 1..8)
        assertTrue(fromSpeech.sumOf { it.length } < 1300)
        assertFalse(fromSpeech.any { "交作业" in it })
    }
}
