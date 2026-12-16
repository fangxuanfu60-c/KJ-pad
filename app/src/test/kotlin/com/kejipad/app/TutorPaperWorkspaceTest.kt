package com.kejipad.app

import androidx.compose.ui.unit.dp
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.InClassWebCitation
import com.kejipad.app.ui.buildLessonStarterQuestions
import com.kejipad.app.ui.tutorHasEvidence
import com.kejipad.app.ui.tutorUsesDock
import org.junit.Assert.*
import org.junit.Test

class TutorPaperWorkspaceTest {
    @Test fun dockDependsOnAvailablePaperWorkspaceWidth() {
        assertFalse(tutorUsesDock(640.dp))
        assertFalse(tutorUsesDock(699.dp))
        assertTrue(tutorUsesDock(700.dp))
        assertTrue(tutorUsesDock(990.dp))
    }

    @Test fun evidenceButtonDoesNotTreatMissingSourceOrUnavailableAudioAsEvidence() {
        val answer = InClassQaEntry("answer", 0, "1", answerMarkdown = "听 [12:40]。", sourceNoteIds = listOf("gone"))
        assertFalse(tutorHasEvidence(answer, emptySet(), emptySet()))
        assertTrue(tutorHasEvidence(answer, setOf("gone"), emptySet()))
        assertTrue(tutorHasEvidence(answer, emptySet(), setOf(760)))
        assertFalse(tutorHasEvidence(answer.copy(citations = listOf(InClassWebCitation("坏链接", "file:///tmp/test"))), emptySet(), emptySet()))
        assertTrue(tutorHasEvidence(answer.copy(citations = listOf(InClassWebCitation("示例出处", "https://example.org/source"))), emptySet(), emptySet()))
    }

    @Test fun emptyScreenAlwaysOffersThreeSuggestionsWithoutBorrowingHiddenTopics() {
        val lesson = ClassNote("demo", "普通物理", "示例课", "", "", summaryMarkdown = "## 一、简谐振动\n示例正文\n## 二、机械能\n示例内容")
        val inScope = buildLessonStarterQuestions(lesson, 1)
        assertEquals(3, inScope.size)
        assertTrue(inScope[0].contains("简谐振动"))
        assertTrue(inScope[1].contains("机械能"))
        val outOfScope = buildLessonStarterQuestions(lesson, 0)
        assertEquals(3, outOfScope.size)
        assertTrue(outOfScope.none { it.contains("简谐振动") || it.contains("机械能") })
        assertEquals(3, buildLessonStarterQuestions(lesson.copy(summaryMarkdown = ""), 1).size)
    }
}
