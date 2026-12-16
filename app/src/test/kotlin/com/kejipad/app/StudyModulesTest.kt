package com.kejipad.app

import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyQuestionType
import com.kejipad.app.model.StudyQuestionType.*
import com.kejipad.app.model.StudyRating.*
import com.kejipad.app.ui.StudyTrack
import com.kejipad.app.ui.principleExample
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StudyModulesTest {
    private val today = LocalDate.of(2026, 12, 13)
    private val mixed = (1..3).flatMap { number ->
        StudyQuestionType.entries.map { type ->
            StudyBankQuestion(type.wire + number, "s", "course", "lecture" + number,
                "chapter", "concept" + number, type)
        }
    }
    private fun StudyTrack.items(type: StudyQuestionType, bank: List<StudyBankQuestion> = mixed) =
        queue(bank, type, today) { false }

    @Test fun everyModuleWrapsOnlyToUnansweredPeersAndThenStops() {
        for (type in StudyQuestionType.entries) {
            var round = StudyTrack()
            val list = round.items(type)
            assertEquals(3, list.size)
            assertTrue(list.all { it.questionType == type })
            for (i in listOf(1, 2, 0)) {
                if (round.results.isNotEmpty()) assertEquals(list[i].id, round.question)
                round = round.advance(list, list[i], MASTERED)
                assertEquals(3, round.total(list))
            }
            assertTrue(round.finished)
            assertTrue(round.question.isEmpty())
            assertEquals(round, round.advance(list, list[0], FORGOT))
        }
    }

    @Test fun dueQueueDoesNotShrinkProgressOrRepeat() {
        val bank = mixed.map { it.copy(nextDueDay = today.toEpochDay(), reviewLevel = 1) }
        var round = StudyTrack(filter = 2)
        val queue = round.items(CHOICE, bank)
        round = round.advance(queue, queue.first(), MASTERED)
        val live = round.items(CHOICE, bank.filterNot { it.id == queue.first().id })
        assertEquals(2, live.size)
        assertEquals(3, round.total(live))
        assertEquals(live.first().id, round.question)
    }

    @Test fun retryUsesOnlyMistakesInThisRoundAndSkipsAreUngraded() {
        var round = StudyTrack(course = "course")
        val list = round.items(SHORT_ANSWER)
        round = round.advance(list, list[0], PARTIAL)
            .advance(list, list[1], null).advance(list, list[2], MASTERED)
        assertEquals(2, round.graded.size)
        assertEquals(round, StudyTrack.decode(round.encode(today), today))
        val retry = round.retryWeak(list)
        assertEquals(listOf(list[0]), retry.items(SHORT_ANSWER))
        assertTrue(retry.items(CLOZE).isEmpty())
        assertTrue(retry.advance(retry.items(SHORT_ANSWER), list[0], MASTERED).finished)
    }

    @Test fun restoreKeepsTheCursorButStartsAFreshRoundNextDay() {
        val track = StudyTrack("课", "讲", 4, "讲", "c", mapOf("a" to FORGOT, "b" to null), listOf("a","b","c"))
        val encoded = track.encode(today)
        assertEquals(track, StudyTrack.decode(encoded, today))
        assertEquals(StudyTrack("课", "讲", 4, "讲", "c"), StudyTrack.decode(encoded, today.plusDays(1)))
        assertNull(StudyTrack.decode("broken", today))
    }

    @Test fun noFallbackToSiblingOrArchivedQuestion() {
        val list = mixed.map { if (it.questionType == CLOZE) it.copy(archived = true) else it }
        assertTrue(StudyTrack().items(CLOZE, list).isEmpty())
        assertTrue(StudyTrack(filter = 4).items(CHOICE, mixed.map { it.copy(starred = it.questionType == SHORT_ANSWER) }).isEmpty())
        assertTrue(StudyTrack(filter = 3).queue(mixed, SHORT_ANSWER, today) { it.questionType == CLOZE }.isEmpty())
    }

    @Test fun sampleIsOneIndependentQuestionPerModule() {
        val sample = principleExample()
        for (type in StudyQuestionType.entries) {
            val queue = StudyTrack().items(type, sample)
            assertEquals(1, queue.size)
            assertTrue(StudyTrack().advance(queue, queue.single(), MASTERED).finished)
        }
    }

    @Test fun mixedInputCannotCauseAnAutomaticModeChange() {
        val first = mixed.first()
        assertEquals("CLOZE2", StudyTrack().advance(mixed, first, PARTIAL).question)
        assertTrue(StudyTrack().advance(mixed.take(3), first, MASTERED).finished)
    }

    @Test fun stepPendingWrapsAcrossUnansweredQuestionsOnly() {
        val clozeQueue = mixed.filter { it.questionType == CLOZE }
        val track = StudyTrack(question = clozeQueue[0].id, results = mapOf(clozeQueue[1].id to MASTERED))
        val steppedForward = track.stepPending(clozeQueue, clozeQueue[0], +1)
        assertNotNull(steppedForward)
        assertEquals(clozeQueue[2].id, steppedForward!!.question)

        val steppedBack = steppedForward.stepPending(clozeQueue, clozeQueue[2], -1)
        assertNotNull(steppedBack)
        assertEquals(clozeQueue[0].id, steppedBack!!.question)

        val singleLeft = StudyTrack(question = clozeQueue[0].id, results = mapOf(clozeQueue[1].id to MASTERED, clozeQueue[2].id to PARTIAL))
        assertNull(singleLeft.stepPending(clozeQueue, clozeQueue[0], +1))
    }
}
