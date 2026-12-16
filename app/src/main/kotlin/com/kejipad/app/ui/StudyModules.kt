package com.kejipad.app.ui

import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyQuestionType
import com.kejipad.app.model.StudyRating
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** A cursor belongs to one semester and one exercise type. Never persist question text. */
internal data class StudyTrack(
    val course: String = "",
    val lesson: String = "",
    val filter: Int = 0,
    val note: String = "",
    val question: String = "",
    val results: Map<String, StudyRating?> = emptyMap(), // null = skipped, not graded
    val retry: List<String> = emptyList(),
    val finished: Boolean = false
) {
    val weakIds get() = results.filterValues { it == StudyRating.PARTIAL || it == StudyRating.FORGOT }.keys
    val graded get() = results.values.filterNotNull()

    fun queue(questions: List<StudyBankQuestion>, type: StudyQuestionType, today: LocalDate,
              hasMisses: (StudyBankQuestion) -> Boolean): List<StudyBankQuestion> =
        questions.filter { !it.archived && it.questionType == type &&
            (if (retry.isEmpty()) it.inStudyFilter(filter, today, hasMisses) else it.id in retry) }

    fun choose(noteId: String, id: String) = copy(
        note = noteId, question = id, finished = false,
        results = if (finished) emptyMap() else results - id
    )

    fun stepPending(queue: List<StudyBankQuestion>, current: StudyBankQuestion?, delta: Int): StudyTrack? {
        if (finished || current == null || delta == 0) return null
        val pending = queue.filter { !it.archived && it.questionType == current.questionType && it.id !in results }
        if (pending.size <= 1) return null
        val idx = pending.indexOfFirst { it.id == current.id }
        if (idx < 0) return null
        val nextIdx = Math.floorMod(idx + delta, pending.size)
        val target = pending[nextIdx]
        return copy(note = target.noteId, question = target.id, finished = false)
    }

    // New/due/weak queues shrink on grading. Count the visited IDs once, not the live row index.
    fun total(queue: List<StudyBankQuestion>) = results.size + queue.count { it.id !in results }

    fun advance(queue: List<StudyBankQuestion>, current: StudyBankQuestion, rating: StudyRating?): StudyTrack {
        val index = queue.indexOfFirst { it.id == current.id }
        if (index < 0 || current.id in results || finished) return this
        val visited = results + (current.id to rating)
        val next = (1 until queue.size).asSequence().map { queue[(index + it) % queue.size] }
            .firstOrNull { it.questionType == current.questionType && it.id !in visited }
        return copy(results = visited, note = next?.noteId ?: current.noteId,
            question = next?.id.orEmpty(), finished = next == null)
    }

    fun retryWeak(available: List<StudyBankQuestion>): StudyTrack {
        val weak = weakIds
        val subset = available.filter { it.id in weak }
        return StudyTrack(course, lesson, note = subset.firstOrNull()?.noteId.orEmpty(),
            question = subset.firstOrNull()?.id.orEmpty(), retry = subset.map { it.id })
    }

    fun encode(day: LocalDate): String {
        val grades = JSONObject()
        results.forEach { (id, rating) -> grades.put(id, rating?.name ?: "SKIP") }
        return JSONObject().put("course", course).put("lesson", lesson).put("filter", filter)
            .put("note", note).put("question", question).put("day", day.toEpochDay())
            .put("results", grades).put("retry", JSONArray(retry)).put("finished", finished).toString()
    }

    companion object {
        fun decode(raw: String?, day: LocalDate): StudyTrack? {
            if (raw.isNullOrEmpty()) return null
            return runCatching {
                val o = JSONObject(raw)
                val cursor = StudyTrack(o.optString("course"), o.optString("lesson"),
                    o.optInt("filter").takeIf { it in 0..5 } ?: 0, o.optString("note"), o.optString("question"))
                if (o.optLong("day") != day.toEpochDay()) return@runCatching cursor
                val grades = o.getJSONObject("results")
                val ids = o.getJSONArray("retry")
                cursor.copy(results = grades.keys().asSequence().associateWith { id ->
                    grades.getString(id).takeUnless { it == "SKIP" }?.let { StudyRating.valueOf(it) }
                }, retry = List(ids.length()) { ids.getString(it) }, finished = o.optBoolean("finished"))
            }.getOrNull()
        }
    }
}

internal fun StudyBankQuestion.inStudyFilter(mode: Int, today: LocalDate,
                                             hasMisses: (StudyBankQuestion) -> Boolean) = when (mode) {
    1 -> !isPracticed
    2 -> isDue(today)
    3 -> isWeak || hasMisses(this)
    4 -> starred
    5 -> isPracticed && !isWeak && !hasMisses(this)
    else -> true
}
