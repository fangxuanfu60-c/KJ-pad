package com.kejipad.app.ui.notes

import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CoursePromptPolicy
import com.kejipad.app.model.LecturePromptSnapshot
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.model.PromptPreset
import com.kejipad.app.model.RecordingKnowledge

internal object DerivedLecture {
    const val ORIGINAL = "original"

    fun fromPreset(preset: PromptPreset) = "preset:${preset.id}"

    fun originalLabel(source: ClassNote): String = source.lecturePromptSnapshot?.let {
        it.presetName.ifBlank { "原模板（名称未保存）" }
    } ?: "历史模板未知 · 默认听课"

    fun resolve(source: ClassNote, choice: String, settings: AppSettings): LecturePromptSnapshot? = when {
        choice == ORIGINAL -> source.lecturePromptSnapshot
            ?: LecturePromptSnapshot(PromptDefaults.DEFAULT_RECORD_PROMPT, PromptDefaults.DEFAULT_SUMMARY_PROMPT,
                presetName = "听课")
        choice.startsWith("preset:") -> CoursePromptPolicy.selectedPreset(settings, choice.removePrefix("preset:"))
        else -> null
    }

    fun create(source: ClassNote, id: String, snapshot: LecturePromptSnapshot, record: String, summary: String,
               savedAtMillis: Long, mode: String): ClassNote {
        require(id != source.id && source.transcript.any { it.text.isNotBlank() })
        require(mode in setOf("record", "outline", "both"))
        require((mode == "outline" || record.isNotBlank()) && (mode == "record" || summary.isNotBlank()))
        return ClassNote(id = id, courseName = source.courseName,
            title = "${source.title} · ${snapshot.presetName.ifBlank { "原模板" }} · " + when (mode) {
                "record" -> "记录另存"
                "outline" -> "讲义另存"
                else -> "另存"
            },
            createdAtText = source.createdAtText, room = source.room, durationSec = source.durationSec,
            status = "已另存", metricsText = "使用原逐字稿生成 · ${snapshot.presetName.ifBlank { "原模板" }}",
            summaryMarkdown = summary, lectureRecordMarkdown = record, transcript = source.transcript,
            anchors = source.anchors, scheduleCourseId = source.scheduleCourseId, lessonDate = source.lessonDate,
            recordingKnowledge = RecordingKnowledge.MANUAL, savedAtMillis = savedAtMillis,
            lecturePromptSnapshot = snapshot, derivedFromNoteId = source.id)
    }
}
