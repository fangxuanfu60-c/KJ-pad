package com.kejipad.app.ui

import com.kejipad.app.model.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal data class Lesson(val day: LocalDate, val course: CourseItem)
internal data class Recall(val key: String, val course: String, val note: String, val question: String, val answer: String)
internal data class ReviewStep(val level: Int, val due: LocalDate)
internal data class Assignment(
    val id: String, val text: String, val course: String, val due: LocalDate, val done: Boolean = false,
    val clock: java.time.LocalTime? = null,
    val source: com.kejipad.app.model.AcademicTaskEvidence? = null
)

internal object StudyPlan {
    fun agenda(sem: SemesterData, holidays: Set<String>, now: LocalDateTime): List<Lesson> {
        val monday = runCatching {
            LocalDate.parse(sem.startDate.trim()).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }.getOrNull() ?: return emptyList()
        return (0L..13L).flatMap { offset ->
            val date = now.toLocalDate().plusDays(offset)
            val week = Math.floorDiv(ChronoUnit.DAYS.between(monday, date), 7L).toInt() + 1
            if (week !in 1..30 || date.toString() in holidays) emptyList() else
                sem.courses.filter { c ->
                    c.dayOfWeek == date.dayOfWeek.value - 1 && c.isActiveInWeek(week) &&
                        !c.isSkippedInWeek(week) && (offset != 0L || runCatching {
                            LocalTime.parse(c.endTime).isAfter(now.toLocalTime())
                        }.getOrDefault(false))
                }.sortedBy { it.startNode }.map { Lesson(date, it) }
        }
    }

    private val prompts = Regex("什么|为何|为什么|如何|多少|哪些|哪种|怎么|区别|分析|解释|比较|举例|定义|概念|原因|特点|[?？]")
    private val contextual = Regex("图片识图|这张图|上面这|这道题|刚才|这个问题|这一页|你刚刚|这节课说了哪些任务")

    fun recalls(notes: List<ClassNote>): List<Recall> = notes.flatMap { n ->
        (n.aiQaRecords + n.aiStudySessions.flatMap { it.turns }).filter {
            !it.isStreaming && it.errorMsg.isNullOrBlank() && it.question.trim().length in 7..240 &&
                prompts.containsMatchIn(it.question) && !contextual.containsMatchIn(it.question) &&
                it.answerMarkdown.isNotBlank() && it.imageUri.isNullOrBlank()
        }.map { Recall(n.id + ":" + it.id, n.courseName, n.id, it.question.trim(), it.answerMarkdown.trim()) }
    }.distinctBy { it.key }.distinctBy { it.course to it.question }
        .sortedByDescending { it.question.length in 12..90 && it.question.last() in "？?" }

    fun next(level: Int, knew: Boolean, today: LocalDate): ReviewStep {
        val stage = if (knew) level.coerceIn(0, 3) + 1 else 0
        return ReviewStep(stage, today.plusDays(listOf(1L, 3L, 7L, 14L, 30L)[stage]))
    }
}
