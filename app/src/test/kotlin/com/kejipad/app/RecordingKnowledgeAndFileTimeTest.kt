package com.kejipad.app

import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.*
import com.kejipad.app.ui.buildCourseJointStudyContext
import com.kejipad.app.ui.buildNoteStudyContext
import java.io.IOException
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class RecordingKnowledgeAndFileTimeTest {
    private val start = Instant.parse("2026-12-15T08:12:00Z").toEpochMilli()
    private val later = start + 86_400_000L
    private val zone = ZoneId.of("UTC")
    private val note = ClassNote("n1", "数学", "第 1 周 · 数学 课堂笔记", "2026-12-15 星期二 08:12", "教室",
        audioPath = "/files/math_1215_0812.m4a", sizeMb = "0.03 MB")
    private val oldQueue = "### 录音已安全保存，正在后台转写与整理…\n\n完整课堂录音（0.03 MB）已同步保存到文件库，并交由系统后台持久化队列处理（即使息屏或切出应用也不会中断）。"
    private val shortSpeech = listOf(TranscriptSegment(0, "周五交"))
    private val span = RecordedSpan(start, start + 5_000L, 0, 5)

    @Test fun veryShortConfirmedSpeechIsContentAndCanBeCited() {
        assertEquals(RecordingRecognition.CONTENT, classifyCompletedRecognition(Result.success(shortSpeech)))
        assertEquals(RecordingRecognition.CONTENT, classifyCompletedRecognition(Result.success(listOf(TranscriptSegment(0, "音乐")))))
        val confirmed = note.copy(recordingKnowledge = RecordingKnowledge.PENDING)
            .withRecordingOutcome(RecordingKnowledge.TRANSCRIPT).copy(transcript = shortSpeech)
        assertTrue(confirmed.isKnowledgeNote())
        assertTrue(buildNoteStudyContext(confirmed, listOf(confirmed), includeMultiLessonContext = false).contains("周五交"))
        assertEquals(RecordingKnowledge.TRANSCRIPT, confirmed.withRecordingOutcome(RecordingKnowledge.RETRY).recordingKnowledge)
    }

    @Test fun blankNoiseAndRequestFailureAreNotTheSameState() {
        assertEquals(RecordingRecognition.NO_SPEECH, classifyCompletedRecognition(Result.success(emptyList())))
        assertEquals(RecordingRecognition.NO_SPEECH, classifyCompletedRecognition(
            Result.success(listOf(TranscriptSegment(0, "[0:03] [音乐]【静音】嗯……")))))
        assertEquals(RecordingRecognition.RETRY, classifyCompletedRecognition(Result.failure(IOException("timeout"))))
        listOf(RecordingKnowledge.PENDING, RecordingKnowledge.NO_SPEECH, RecordingKnowledge.RETRY).forEach {
            val raw = note.copy(recordingKnowledge = it, transcript = shortSpeech)
            assertFalse(raw.isKnowledgeNote())
            assertTrue(raw.knowledgeTranscript().isEmpty())
            assertEquals(note.audioPath, raw.audioPath)
            assertEquals(shortSpeech, raw.transcript)
        }
    }

    @Test fun conservativeLegacyFilterDoesNotHideAnAuthoredNote() {
        val legacy = note.copy(summaryMarkdown = oldQueue, status = "待转写/可重试", transcript = shortSpeech)
        assertFalse(legacy.isKnowledgeNote())
        assertFalse(legacy.copy(anchors = listOf(BookmarkAnchor(0, "📌 第 2 节开始（08:50）"))).isKnowledgeNote())
        assertTrue(legacy.copy(title = "我改过的标题").isKnowledgeNote())
        assertTrue(legacy.copy(classAffairsMarkdown = "老师说周五交").isKnowledgeNote())
        assertEquals("我追加的底稿", legacy.copy(summaryMarkdown = "$oldQueue\n\n我追加的底稿").knowledgeSummary())
        assertTrue(legacy.copy(summaryMarkdown = "$oldQueue\n\n我追加的底稿").isKnowledgeSource())
        assertTrue(legacy.copy(status = "已转写，整理未完成").isKnowledgeSource())
        assertTrue(legacy.copy(anchors = listOf(BookmarkAnchor(0, "我标的实验步骤"))).isKnowledgeNote())
        assertTrue(note.copy(audioPath = "", title = "手写笔记", summaryMarkdown = "静电学").isKnowledgeNote())
    }

    @Test fun defaultStudyContextsNeverSendPendingAudioOrQueueBoilerplate() {
        val hidden = note.copy(id = "h1", title = "未验证", recordingKnowledge = RecordingKnowledge.RETRY,
            transcript = listOf(TranscriptSegment(0, "未验证的实时字幕")))
        val legacy = note.copy(id = "h2", summaryMarkdown = oldQueue)
        val confirmed = note.copy(recordingKnowledge = RecordingKnowledge.TRANSCRIPT, transcript = shortSpeech)
        assertEquals("", buildCourseJointStudyContext("数学", listOf(hidden, legacy)))
        assertEquals("", buildNoteStudyContext(hidden, listOf(confirmed), includeMultiLessonContext = true))
        val context = buildCourseJointStudyContext("数学", listOf(hidden, legacy, confirmed))
        assertTrue(context.contains("周五交"))
        assertFalse(context.contains("后台转写"))
        assertFalse(context.contains("未验证"))
    }

    @Test fun linkedRecordingUsesRealStartEvenWhenItsFileIsModified() {
        val file = Files.createTempFile("math_1215_0812_", ".m4a").toFile()
        try {
            val recording = note.copy(recordedSpans = listOf(span))
            assertTrue(file.setLastModified(start))
            val first = libraryTime(recording, null, file.lastModified())
            assertTrue(file.setLastModified(later))
            assertEquals(LibraryTime(start, LibraryTimeKind.RECORDED), first)
            assertEquals(first, libraryTime(recording, later, file.lastModified()))
            assertEquals(5, recording.recordedDurationSec())
            assertNull(note.copy(durationSec = 1).recordedDurationSec())
        } finally { file.delete() }
    }

    @Test fun unlinkedFileOrAmbiguousFilenameDoesNotInventRecordingDate() {
        assertEquals(LibraryTime(later, LibraryTimeKind.MODIFIED), libraryTime(null, null, later))
        assertEquals(LibraryTime(start, LibraryTimeKind.IMPORTED), libraryTime(null, start, later))
        assertEquals(LibraryTime(later, LibraryTimeKind.MODIFIED), libraryTime(note, null, later))
        assertNull(libraryTime(null, null, 0L))
        assertEquals("收录于 2026-12-16 08:12 · 录制时间未知", fileNoteCreatedAtText(null, later, zone))
        assertEquals("2026-12-15 08:12", fileNoteCreatedAtText(start, later, zone))
    }

    @Test fun manualArchiveKeepsSameAudioAndPreservesDateAndEdits() {
        val linked = note.copy(recordingKnowledge = RecordingKnowledge.NO_SPEECH, recordedSpans = listOf(span),
            transcript = shortSpeech, summaryMarkdown = "已有手记")
        val saved = prepareFileRecordingNote(linked, linked.audioPath, "数学", "unused", "0.03 MB", 0, later, "unused", "公式别抄错")
        assertEquals(RecordingKnowledge.MANUAL, saved.recordingKnowledge)
        assertEquals(RecordingKnowledge.MANUAL, saved.withRecordingOutcome(RecordingKnowledge.NO_SPEECH).recordingKnowledge)
        assertEquals(linked.id, saved.id)
        assertEquals(linked.audioPath, saved.audioPath)
        assertEquals(linked.createdAtText, saved.createdAtText)
        assertEquals(start, saved.recordedStartMillis())
        assertEquals("已有手记\n\n公式别抄错", saved.summaryMarkdown)
        val unlinked = prepareFileRecordingNote(null, "/files/copied_1215_0812.m4a", "数学", "外部录音",
            "0.03 MB", 0, later, "n2", "")
        assertTrue(unlinked.isKnowledgeNote())
        assertFalse(unlinked.isKnowledgeSource())
        assertNull(unlinked.recordedStartMillis())
        assertTrue(unlinked.createdAtText.contains("录制时间未知"))
    }

    @Test fun persistedAdmissionAndDateRoundTripAndOldDatesSortChronologically() {
        val data = note.copy(recordingKnowledge = RecordingKnowledge.RETRY, savedAtMillis = later, recordedSpans = listOf(span))
        assertEquals(data, AppRepository.jsonToNote(AppRepository.noteToJson(data)))
        val early = note.copy(createdAtText = "2026-12-15 星期二 08:12")
        val late = note.copy(createdAtText = "2026-12-15 09:12")
        assertTrue(early.knowledgeDateSortMillis(zone) < late.knowledgeDateSortMillis(zone))
        assertEquals(start, early.knowledgeDateSortMillis(zone))
        assertEquals(start, data.knowledgeDateSortMillis(zone))
    }
}
