package com.kejipad.app.model

/** Captures only the two content prompts. Network, model, ASR and classroom Q&A settings stay live. */
data class LecturePromptSnapshot(
    val recordPrompt: String,
    val summaryPrompt: String,
    val activityStyle: Boolean = false,
    val presetName: String = "",
    val schedulePresetId: String? = null
) {
    fun applyTo(settings: AppSettings): AppSettings =
        settings.copy(recordPrompt = recordPrompt, summaryPrompt = summaryPrompt, lectureActivityStyle = activityStyle)
}

internal object CoursePromptPolicy {
    private val activityIds = setOf("builtin_meeting", "builtin_talk", "builtin_practicum")

    fun activityStyle(settings: AppSettings): Boolean =
        settings.lectureActivityStyle ?: (settings.activePromptPresetId in activityIds)

    fun freeze(settings: AppSettings, courses: List<CourseItem>, courseId: String, week: Int? = null): LecturePromptSnapshot {
        val course = courses.singleOrNull { courseId.isNotBlank() && it.id == courseId }
        val presets = PromptDefaults.allPresets(settings.customPromptPresets).associateBy { it.id }
        val selected = course?.let {
            presets[it.lecturePromptOverrides[week]] ?: presets[it.lecturePromptPresetId] ?: presets["default"]
        }
        return LecturePromptSnapshot(
            (selected?.recordPrompt ?: settings.recordPrompt).ifBlank { PromptDefaults.DEFAULT_RECORD_PROMPT },
            (selected?.summaryPrompt ?: settings.summaryPrompt).ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT },
            if (course == null) activityStyle(settings) else selected?.id in activityIds,
            if (course == null) globalPresetName(settings, presets) else label(selected),
            schedulePresetId = selected?.id
        )
    }

    const val CLASSROOM_FOCUS_TITLE = "这节课，想弄懂什么？"

    fun focusTitle(
        settings: AppSettings, courses: List<CourseItem>, courseId: String?,
        week: Int, isRecording: Boolean, locked: LecturePromptSnapshot?
    ): String {
        val presetId = if (isRecording) locked?.schedulePresetId
            else courseId?.takeIf { it.isNotBlank() }?.let { freeze(settings, courses, it, week).schedulePresetId }
        return when (presetId) {
            "builtin_meeting" -> "这场组会想跟进什么？"
            "builtin_talk" -> "这场讲座想重点听什么？"
            "builtin_practicum" -> "这次想弄清哪些操作或原理？"
            else -> CLASSROOM_FOCUS_TITLE
        }
    }

    fun label(preset: PromptPreset?): String = when (preset?.id) {
        null, "default" -> "听课"
        else -> preset.name
    }

    private fun globalPresetName(settings: AppSettings, presets: Map<String, PromptPreset>): String {
        val active = presets[settings.activePromptPresetId]
        return if (active != null && active.recordPrompt == settings.recordPrompt && active.summaryPrompt == settings.summaryPrompt)
            label(active) else "全局自定义"
    }

    fun selectedPreset(settings: AppSettings, presetId: String): LecturePromptSnapshot? =
        PromptDefaults.allPresets(settings.customPromptPresets).firstOrNull { it.id == presetId }?.let {
            LecturePromptSnapshot(
                it.recordPrompt.ifBlank { PromptDefaults.DEFAULT_RECORD_PROMPT },
                it.summaryPrompt.ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT },
                it.id in activityIds, label(it)
            )
        }

    fun forNote(settings: AppSettings, semester: SemesterData?, note: ClassNote): AppSettings {
        val week = semester?.let { term ->
            runCatching {
                val from = java.time.LocalDate.parse(term.startDate)
                val day = java.time.LocalDate.parse(note.lessonDate)
                val days = java.time.temporal.ChronoUnit.DAYS.between(from, day)
                val course = term.courses.singleOrNull { it.id == note.scheduleCourseId }
                if (days >= 0L && days <= 209L && course != null && day.dayOfWeek.value - 1 == course.dayOfWeek)
                    (days / 7 + 1).toInt() else null
            }.getOrNull()
        }
        return (note.lecturePromptSnapshot ?: freeze(settings, semester?.courses.orEmpty(), note.scheduleCourseId, week))
            .applyTo(settings)
    }

    fun updateChoice(course: CourseItem, presetId: String?, onlyWeek: Int? = null): CourseItem = when {
        onlyWeek == null -> course.copy(lecturePromptPresetId = presetId)
        onlyWeek !in 1..30 || !course.isActiveInWeek(onlyWeek) -> course
        presetId == null -> course.copy(lecturePromptOverrides = course.lecturePromptOverrides - onlyWeek)
        else -> course.copy(lecturePromptOverrides = course.lecturePromptOverrides + (onlyWeek to presetId))
    }

    fun canShareRecording(a: CourseItem, b: CourseItem, week: Int): Boolean {
        fun key(course: CourseItem) =
            course.lecturePromptOverrides[week] ?: course.lecturePromptPresetId ?: "default"
        return key(a) == key(b)
    }

    fun samePosition(a: CourseItem, b: CourseItem): Boolean =
        a.dayOfWeek == b.dayOfWeek && a.startNode == b.startNode && a.step == b.step &&
            a.startTime == b.startTime && a.endTime == b.endTime

    // Imports without a school-provided ID can only be reconciled using a one-to-one
    // match. Never use name alone or guess which of two otherwise similar sections to keep.
    private data class ImportKey(
        val name: String, val teacher: String, val room: String,
        val day: Int, val node: Int, val length: Int
    )

    private fun CourseItem.importKey() = ImportKey(name.trim(), teacher.trim(), room.trim(), dayOfWeek, startNode, step)
    private fun CourseItem.weekSet() = (1..30).filter(::isActiveInWeek).toSet()

    fun reconcileSameTerm(previous: List<CourseItem>, incoming: List<CourseItem>): List<CourseItem> {
        val oldById = previous.groupBy { it.id }
        val newIdCounts = incoming.groupingBy { it.id }.eachCount()
        val exact = incoming.withIndex().mapNotNull { (index, course) ->
            oldById[course.id]?.singleOrNull()?.takeIf { course.id.isNotBlank() && newIdCounts[course.id] == 1 }
                ?.let { index to it }
        }.toMap()
        val oldGroups = previous.filterNot { old -> exact.values.any { it.id == old.id } }
            .filter { it.id.isNotBlank() && oldById[it.id]?.size == 1 }
            .groupBy { it.importKey() }
        val candidates = incoming.indices.associateWith { index ->
            val next = incoming[index]
            if (index in exact || next.teacher.isBlank() || next.room.isBlank()) emptyList()
            else oldGroups[next.importKey()].orEmpty().filter { old ->
                old.id !in newIdCounts && old.weekSet() == next.weekSet()
            }
        }
        val usedCounts = candidates.values.flatten().groupingBy { it.id }.eachCount()
        return incoming.mapIndexed { index, course ->
            val old = exact[index] ?: candidates[index].orEmpty().singleOrNull()?.takeIf { usedCounts[it.id] == 1 }
            if (old == null) course else course.copy(
                id = old.id,
                lecturePromptPresetId = old.lecturePromptPresetId,
                lecturePromptOverrides = if (samePosition(course, old))
                    old.lecturePromptOverrides.filterKeys(course::isActiveInWeek) else emptyMap()
            )
        }
    }
}
