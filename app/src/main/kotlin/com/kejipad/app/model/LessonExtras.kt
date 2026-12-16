package com.kejipad.app.model

fun savedAnswers(note: ClassNote?, settings: AppSettings): String {
    if (!settings.includeSavedRecorderQa || note == null) return ""
    val turns = note.aiStudySessions.flatMap { session ->
        session.turns.filter { it.savedInRecorder || session.id == "sess_pinned_" + it.id }
    }.filter { !it.isStreaming && it.errorMsg == null && it.answerMarkdown.isNotBlank() && it.statusLine != "已停止" }
        .distinctBy { it.id }
    if (turns.isEmpty()) return ""
    return buildString {
        for (turn in turns) {
            if (length > 4200) break
            appendLine("问题背景：" + turn.question.take(180))
            appendLine("补充回答：" + turn.answerMarkdown.take(1600))
        }
    }
}

fun lessonDay(ms: Long): String = java.time.Instant.ofEpochMilli(ms)
    .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

fun lessonNotes(notes: List<ClassNote>, courses: List<CourseItem>, start: String, week: Int, course: CourseItem): List<ClassNote> {
    if (!course.isActiveInWeek(week) || course.isSkippedInWeek(week)) return emptyList()
    val date = runCatching { java.time.LocalDate.parse(start.trim()).plusWeeks(week - 1L).plusDays(course.dayOfWeek.toLong()) }.getOrNull() ?: return emptyList()
    val zone = java.time.ZoneId.systemDefault()
    val candidates = courses.filter { it.dayOfWeek == course.dayOfWeek && it.name == course.name && it.isActiveInWeek(week) && !it.isSkippedInWeek(week) }
    return notes.filter { note ->
        if (note.deletedAtMillis != 0L) return@filter false
        if (note.scheduleCourseId.isNotBlank() && note.lessonDate.isNotBlank()) {
            return@filter note.scheduleCourseId == course.id && note.lessonDate == date.toString()
        }
        if (note.courseName != course.name || note.recordedSpans.isEmpty()) return@filter false
        candidates.singleOrNull { slot ->
            runCatching {
                val lo = date.atTime(java.time.LocalTime.parse(slot.startTime)).atZone(zone).toInstant().toEpochMilli()
                val hi = date.atTime(java.time.LocalTime.parse(slot.endTime)).atZone(zone).toInstant().toEpochMilli()
                note.recordedSpans.any { it.wallStartMs < hi && it.wallEndMs > lo }
            }.getOrDefault(false)
        }?.id == course.id
    }
}
