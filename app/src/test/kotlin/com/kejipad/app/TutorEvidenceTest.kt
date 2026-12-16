package com.kejipad.app

import com.kejipad.app.ai.AiPromptCatalog
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.InClassWebCitation
import com.kejipad.app.model.RecordingKnowledge
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.ui.tutorLocalCues
import com.kejipad.app.ui.tutorLocalCuesForTurn
import com.kejipad.app.ui.tutorWebReferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorEvidenceTest {
    private val note = ClassNote("current", "课程", "示例", "2026-12-16 15:00", "",
        audioPath = "/tmp/test.m4a", durationSec = 100, recordingKnowledge = RecordingKnowledge.TRANSCRIPT,
        transcript = listOf(TranscriptSegment(0, ""), TranscriptSegment(8, "有正文"), TranscriptSegment(35, "同一分钟"),
            TranscriptSegment(71, "另一分钟"), TranscriptSegment(100, "超出可回放范围")))
    private val reply = InClassQaEntry("turn", 0, "何时交？")

    @Test fun cuePointsComeFromTheRecordedTranscriptNotTheAnswersGuess() {
        val cues = tutorLocalCues(note, true)
        assertEquals(setOf(8, 71), cues)
        assertFalse(35 in cues)
        assertFalse(100 in cues)
        assertTrue(tutorLocalCues(note, false).isEmpty())
        assertTrue(tutorLocalCues(note.copy(recordingKnowledge = RecordingKnowledge.PENDING), true).isEmpty())
    }

    @Test fun oldRepliesAndCrossLessonRepliesNeverJumpIntoTheWrongAudio() {
        val cues = setOf(8, 71)
        listOf(null, emptyList(), listOf("other"), listOf("current", "other")).forEach { sources ->
            assertTrue(tutorLocalCuesForTurn(reply.copy(sourceNoteIds = sources), note.id, cues).isEmpty())
        }
        assertEquals(cues, tutorLocalCuesForTurn(reply.copy(sourceNoteIds = listOf(note.id)), note.id, cues))
    }

    @Test fun externalReferencesDeduplicateAndDontTurnUntrustedSchemesIntoLinks() {
        val cite = InClassWebCitation("示例", "https://example.org/lesson")
        val malformed = listOf("file:///foo","content://provider/foo","https:///foo","https://example.org@other.org/foo")
            .map { InClassWebCitation("", it) }
        assertEquals(listOf(cite), tutorWebReferences(listOf(cite, cite) + malformed))
    }

    @Test fun companionPromptAnswersFirstButDoesNotInventDatesOrCitations() {
        val text = AiPromptCatalog.buildClassroomSystemPrompt("课程", "", compactFloatingMode = false)
        assertTrue(text.contains("先用一句话答所问"))
        assertTrue(text.contains("材料未确认就说待确认"))
        assertTrue(text.contains("不要替相对日期猜具体日子"))
        assertTrue(text.contains("或编造引文、时间戳"))
    }
}
