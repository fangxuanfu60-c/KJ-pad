package com.kejipad.app

import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.*
import com.kejipad.app.ui.notes.DerivedLecture
import org.junit.Assert.*
import org.junit.Test

class DerivedLectureTest {
    private val source = ClassNote(
        "old", "虚构课程", "原笔记", "2026-09-28", "合成教室", audioPath = "fake-audio.m4a",
        summaryMarkdown = "本人编辑大纲", lectureRecordMarkdown = "本人编辑记录",
        attachments = listOf(SlideAttachment("fake", 12, "fake-slide.png")),
        transcript = listOf(TranscriptSegment(0, "虚构原逐字稿：先介绍访谈目标，再由同桌复述。")),
        scheduleCourseId = "row1", lessonDate = "2026-09-28", anchors = listOf(BookmarkAnchor(1, "示范"))
    )
    private val settings = AppSettings(recordPrompt = "global record", summaryPrompt = "global summary")

    @Test fun legacyDefaultsToListeningAndOriginalSnapshotWinsWhenThereIsOne() {
        val fallback = DerivedLecture.resolve(source, DerivedLecture.ORIGINAL, settings)!!
        assertEquals("听课", fallback.presetName)
        assertEquals(PromptDefaults.DEFAULT_RECORD_PROMPT, fallback.recordPrompt)
        assertTrue(DerivedLecture.originalLabel(source).contains("历史模板未知"))
        val old = LecturePromptSnapshot("old record", "old summary", true, "上课时的模板")
        val withOld = source.copy(lecturePromptSnapshot = old)
        assertEquals("上课时的模板", DerivedLecture.originalLabel(withOld))
        assertEquals(old, DerivedLecture.resolve(withOld, DerivedLecture.ORIGINAL, settings))
        assertEquals("实验课", DerivedLecture.resolve(withOld, "preset:builtin_practicum", settings)?.presetName)
        assertNull(DerivedLecture.resolve(withOld, "preset:deleted-id", settings))
    }

    @Test fun newDocumentsDoNotOwnOldMediaAndKeepTheOriginalTextAndCourseReference() {
        val frozen = DerivedLecture.resolve(source, "preset:builtin_talk", settings)!!
        val derived = DerivedLecture.create(source, "new", frozen, "", "新讲义", 99, "outline")
        val second = DerivedLecture.create(source, "new2", frozen, "新记录", "新讲义二", 101, "both")
        assertNotEquals(derived.id, second.id)
        assertEquals(source.id, derived.derivedFromNoteId)
        assertEquals(source.scheduleCourseId, derived.scheduleCourseId)
        assertEquals(source.transcript, derived.transcript)
        assertEquals(source.anchors, derived.anchors)
        assertTrue(derived.audioPath.isBlank())
        assertTrue(derived.attachments.isEmpty())
        assertEquals("fake-audio.m4a", source.audioPath)
        assertEquals("本人编辑记录", source.lectureRecordMarkdown)
        assertEquals("本人编辑大纲", source.summaryMarkdown)
        assertEquals("global record", settings.recordPrompt)
        val reopened = AppRepository.jsonToNote(AppRepository.noteToJson(derived))
        assertEquals("old", reopened.derivedFromNoteId)
        assertEquals(frozen, reopened.lecturePromptSnapshot)
        assertEquals(source.transcript, reopened.transcript)
    }

    @Test fun missingTranscriptOrFailedGenerationCannotCreateADerivative() {
        val frozen = DerivedLecture.resolve(source, DerivedLecture.ORIGINAL, settings)!!
        assertTrue(runCatching { DerivedLecture.create(source.copy(transcript = emptyList()),
            "new", frozen, "record", "summary", 99, "both") }.isFailure)
        assertTrue(runCatching { DerivedLecture.create(source, "new", frozen, "", "partial", 99, "both") }.isFailure)
    }
}
