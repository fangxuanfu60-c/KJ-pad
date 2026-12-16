package com.kejipad.app.ui

import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.RecordedSpan
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MotionRulesTest {
    @Test fun lessonProgressRejectsCrossMidnightAndInvalid() {
        assertNull(lessonProgress("23:00:00", "01:00:00", LocalTime.of(23, 30)))
        assertNull(lessonProgress("bad", "10:00:00", LocalTime.of(9, 0)))
        assertNull(lessonProgress("10:00:00", "bad", LocalTime.of(9, 0)))
        assertNull(lessonProgress("10:00:00", "11:00:00", LocalTime.of(12, 0)))
    }

    @Test fun lessonProgressMidpointAndBounds() {
        assertEquals(0.5f, lessonProgress("10:00:00", "11:00:00", LocalTime.of(10, 30))!!, 0f)
        assertNull(lessonProgress("10:00:00", "11:00:00", LocalTime.of(11, 0)))
        assertEquals(0f, lessonProgress("10:00:00", "11:00:00", LocalTime.of(10, 0))!!, 0f)
    }

    @Test fun pipelineLabelStatusPriority() {
        assertEquals("待重试", pipelineLabel("转写失败", null, 0))
        assertEquals("出题中", pipelineLabel("正在生成题目", null, 0))
        assertEquals("转写中", pipelineLabel("语音识别", null, 0))
        assertEquals("读课件", pipelineLabel("解析课件", null, 0))
        assertEquals("写讲义", pipelineLabel("生成讲义", null, 0))
        assertEquals("整理中", pipelineLabel("总结整理", null, 0))
        assertEquals("处理中", pipelineLabel("其它阶段", null, 0))
    }

    @Test fun pipelineLabelFallsBackToJobState() {
        assertEquals("待重试", pipelineLabel(null, "FAILED", 0))
        assertEquals("重试中", pipelineLabel("", "RETRYING", 0))
        assertEquals("待整理", pipelineLabel(null, "ASR_DONE", 0))
        assertEquals("转写中", pipelineLabel(null, "POLLING", 0))
        assertEquals("排队中", pipelineLabel(null, null, 2))
        assertEquals("就绪", pipelineLabel(null, null, 0))
    }

    @Test fun timelineOrdersPauseResumeAndKeepsSameSecondMarks() {
        val note = baseNote(
            durationSec = 100,
            spans = listOf(
                RecordedSpan(0, 20_000, 0, 20),
                RecordedSpan(30_000, 40_000, 20, 30)
            ),
            anchors = listOf(BookmarkAnchor(5, "甲"), BookmarkAnchor(5, "乙"))
        )
        val events = lessonEvents(note)
        assertEquals(listOf("开始录音", "甲", "乙", "继续录音", "录音结束"), events.map { it.title })
        assertEquals(listOf(0, 5, 5, 20, 100), events.map { it.sec })
    }

    @Test fun timelineExcludesUnsavedQaAndDedupesById() {
        val shared = InClassQaEntry(id = "q1", timeSec = 10, question = "同题", savedInRecorder = true)
        val other = InClassQaEntry(id = "q2", timeSec = 12, question = "另一题", savedInRecorder = true)
        val unsaved = InClassQaEntry(id = "q3", timeSec = 14, question = "未保存", savedInRecorder = false)
        val note = baseNote(
            durationSec = 30,
            qa = listOf(shared),
            sessions = listOf(AiStudySession("s", "t", "c", listOf(shared, other, unsaved)))
        )
        val questions = lessonEvents(note).filter { it.kind == "提问" }
        assertEquals(listOf("同题", "另一题"), questions.map { it.title })
    }

    private fun baseNote(
        durationSec: Int,
        spans: List<RecordedSpan> = emptyList(),
        anchors: List<BookmarkAnchor> = emptyList(),
        qa: List<InClassQaEntry> = emptyList(),
        sessions: List<AiStudySession> = emptyList()
    ) = ClassNote(
        id = "n", courseName = "c", title = "t", createdAtText = "",
        room = "", durationSec = durationSec, anchors = anchors,
        aiQaRecords = qa, aiStudySessions = sessions, recordedSpans = spans
    )
}
