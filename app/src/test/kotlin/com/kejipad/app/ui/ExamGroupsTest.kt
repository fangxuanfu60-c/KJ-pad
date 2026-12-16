package com.kejipad.app.ui

import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyQuestionType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamGroupsTest {
    private val today = LocalDate.ofEpochDay(100L)

    private fun q(
        id: String, course: String = "C", note: String = "n", concept: String = "",
        chapter: String = "", due: Long = 0L, level: Int = 0,
        starred: Boolean = false, archived: Boolean = false, fallback: Boolean = false
    ) = StudyBankQuestion(
        id = id, semesterId = "s", courseName = course, noteId = note, chapterTitle = chapter,
        conceptName = concept, questionType = StudyQuestionType.CLOZE, reviewLevel = level,
        nextDueDay = due, starred = starred, archived = archived, isLocalFallback = fallback
    )

    @Test fun crossCourseSameConceptNotMerged() {
        val input = listOf(
            q("1", course = "A", note = "n1", concept = "X"),
            q("2", course = "B", note = "n2", concept = "X")
        )
        assertTrue(examGroups(input, today, 2).isEmpty())
    }

    @Test fun sameCourseCrossNoteConceptMerged() {
        val input = listOf(
            q("1", course = "A", note = "n1", concept = " X "),
            q("2", course = "A", note = "n2", concept = "X")
        )
        val groups = examGroups(input, today, 2)
        assertEquals(1, groups.size)
        assertEquals("A · X", groups.single().title)
        assertEquals(2, groups.single().questions.size)
    }

    @Test fun dueAndFutureGrouped() {
        val input = listOf(
            q("1", due = 100L), q("2", due = 99L), q("3", due = 101L), q("4", due = 0L)
        )
        val titles = examGroups(input, today, 1).map { it.title }.toSet()
        assertEquals(2, titles.size)
        assertTrue("到期复习" in titles)
        assertTrue(titles.any { it != "到期复习" })
    }

    @Test fun archivedAndFallbackHidden() {
        val input = listOf(
            q("1", chapter = "ch"), q("2", chapter = "ch", archived = true),
            q("3", chapter = "ch", fallback = true)
        )
        val groups = examGroups(input, today, 0)
        assertEquals(listOf("1"), groups.single().questions.map { it.id })
    }

    @Test fun weakAndStarredBuckets() {
        val input = listOf(
            q("1", due = 50L, level = 0),
            q("2", starred = true),
            q("3", due = 60L, level = 2)
        )
        val groups = examGroups(input, today, 3)
        val byTitle = groups.associate { it.title to it.questions.map { q -> q.id } }
        assertEquals(listOf("1"), byTitle["薄弱题"])
        assertEquals(listOf("2"), byTitle["收藏题"])
        assertEquals(2, byTitle.size)
    }
}
