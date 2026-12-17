package com.kejipad.app.data

import android.content.Context
import android.content.SharedPreferences
import com.kejipad.app.model.AcademicTaskEvidence
import com.kejipad.app.model.AcademicTaskKind
import com.kejipad.app.model.AcademicTaskSignal
import com.kejipad.app.model.AcademicTaskStatus
import com.kejipad.app.model.AcademicTimetableTask
import com.kejipad.app.model.reduceAcademicTasks
import com.kejipad.app.model.userEditAcademicTask
import com.kejipad.app.model.userDeleteAcademicTask
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Separate from schedule courses, alarms, widgets, and the legacy manual task keys. */
internal class AcademicTaskStore(context: Context, semesterId: String) {
    private val prefs = context.applicationContext.getSharedPreferences("academic_timetable_tasks_v1", Context.MODE_PRIVATE)
    private val key = "semester:" + semesterId

    fun visible(): List<AcademicTimetableTask> =
        snapshot().values.filter { it.status == AcademicTaskStatus.ACTIVE && it.day != null }

    fun observe(onChange: () -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, updated -> if (updated == key) onChange() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun applySignals(signals: List<AcademicTaskSignal>) {
        if (signals.isEmpty()) return
        synchronized(lock) {
            val prior = snapshot()
            val after = reduceAcademicTasks(prior, signals)
            if (after != prior) persist(after)
        }
    }

    fun saveUser(id: String, title: String, course: String, day: LocalDate, clock: LocalTime?, done: Boolean) =
        mutateVisible(id) { userEditAcademicTask(it, title, course, day, clock, done) }

    fun deleteUser(id: String) = mutateVisible(id, ::userDeleteAcademicTask)

    private fun mutateVisible(id: String, transform: (AcademicTimetableTask) -> AcademicTimetableTask) {
        synchronized(lock) {
            val prior = snapshot()
            val item = prior[id] ?: return
            if (item.status == AcademicTaskStatus.ACTIVE) persist(prior + (id to transform(item)))
        }
    }

    private fun snapshot(): Map<String, AcademicTimetableTask> {
        val text = prefs.getString(key, null) ?: return emptyMap()
        return decodeAcademicTasks(text)
    }

    private fun persist(map: Map<String, AcademicTimetableTask>) {
        check(prefs.edit().putString(key, encodeAcademicTasks(map)).commit()) { "本地待办保存失败" }
    }

    private companion object { val lock = Any() }
}

internal fun encodeAcademicTasks(agenda: Map<String, AcademicTimetableTask>): String = JSONArray().apply {
    agenda.values.forEach { item ->
        val s = item.evidence
        put(JSONObject().put("id", item.id).put("title", item.title).put("course", item.course)
            .put("day", item.day?.toString()).put("clock", item.clock?.toString())
            .put("status", item.status.name).put("done", item.done).put("userManaged", item.userManaged)
            .put("note", s.noteId).put("courseId", s.courseId).put("lessonDay", s.lessonDay.toString())
            .put("recordedStart", s.recordedStartMillis).put("order", s.order).put("second", s.timeSec)
            .put("quote", s.transcript).put("kind", s.kind.name))
    }
}.toString()

internal fun decodeAcademicTasks(text: String): Map<String, AcademicTimetableTask> {
    val array = JSONArray(text)
    return (0 until array.length()).map { index ->
        val o = array.getJSONObject(index)
        val id = o.getString("id")
        id to AcademicTimetableTask(
            id, o.getString("title"), o.getString("course"),
            o.optString("day").takeIf(String::isNotEmpty)?.let(LocalDate::parse),
            o.optString("clock").takeIf(String::isNotEmpty)?.let(LocalTime::parse),
            AcademicTaskStatus.valueOf(o.getString("status")),
            AcademicTaskEvidence(
                o.getString("note"), o.getString("courseId"), LocalDate.parse(o.getString("lessonDay")),
                o.getLong("recordedStart"), o.getInt("order"), o.getInt("second"), o.getString("quote"),
                AcademicTaskKind.valueOf(o.getString("kind"))
            ),
            o.optBoolean("done"), o.optBoolean("userManaged")
        )
    }.toMap()
}
