package com.kejipad.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.SemesterData

data class DbSnapshot(
    val activeSemesterId: String,
    val settingsJson: String,
    val semestersJsonList: List<String>,
    val pendingJobsJson: String,
    val perNoteStorage: Boolean = false,
    val activeNotesJsonBySemester: Map<String, List<String>> = emptyMap(),
    val deletedNotesJsonBySemester: Map<String, List<String>> = emptyMap()
)

/**
 * 原生 SQLite + FTS4 全文检索引擎：
 * 1) 替代整包单文件 JSON 的全量覆写，以事务化表存储学期、课程、笔记与待处理转写队列；
 * 2) 内置 FTS4 (unicode61) 虚拟表，支持跨学期上百篇课堂笔记毫秒级检索（并结合 LIKE 精确支持中文子串）。
 */
class KeJiDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS semesters (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                term_code TEXT NOT NULL,
                sort_order INTEGER NOT NULL,
                payload_json TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS courses (
                id TEXT PRIMARY KEY,
                semester_id TEXT NOT NULL,
                name TEXT NOT NULL,
                day_of_week INTEGER NOT NULL,
                start_node INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS unscheduled_courses (
                id TEXT PRIMARY KEY,
                semester_id TEXT NOT NULL,
                name TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS notes (
                id TEXT PRIMARY KEY,
                semester_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                title TEXT NOT NULL,
                summary_text TEXT NOT NULL,
                transcript_text TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS notes_fts USING fts4(
                note_id,
                semester_id,
                course_name,
                title,
                summary_text,
                transcript_text,
                tokenize=unicode61
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS kv_store (
                k TEXT PRIMARY KEY,
                v TEXT NOT NULL
            )
            """.trimIndent()
        )
        ensurePerNotePayloadTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            ensurePerNotePayloadTable(db)
        }
    }

    private fun ensurePerNotePayloadTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS semester_notes_payload (
                semester_id TEXT NOT NULL,
                note_id TEXT NOT NULL,
                is_deleted INTEGER NOT NULL,
                sort_order INTEGER NOT NULL,
                payload_json TEXT NOT NULL,
                PRIMARY KEY (semester_id, note_id, is_deleted)
            )
            """.trimIndent()
        )
    }

    fun hasData(): Boolean {
        return runCatching {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM semesters", null).use { c ->
                c.moveToFirst() && c.getInt(0) > 0
            }
        }.getOrDefault(false)
    }

    fun saveSnapshot(
        activeSemesterId: String,
        settingsJson: String,
        semesters: List<SemesterData>,
        semesterJsonSerializer: (SemesterData) -> String,
        noteJsonSerializer: (ClassNote) -> String,
        pendingJobsJson: String
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ensurePerNotePayloadTable(db)
            db.delete("semesters", null, null)
            db.delete("semester_notes_payload", null, null)
            db.delete("courses", null, null)
            db.delete("unscheduled_courses", null, null)
            db.delete("notes", null, null)
            db.delete("notes_fts", null, null)

            semesters.forEachIndexed { idx, sem ->
                db.insert(
                    "semesters",
                    null,
                    ContentValues().apply {
                        put("id", sem.id)
                        put("name", sem.name)
                        put("term_code", sem.termCode)
                        put("sort_order", idx)
                        put("payload_json", semesterJsonSerializer(sem))
                    }
                )
                sem.courses.forEach { c ->
                    db.insert(
                        "courses",
                        null,
                        ContentValues().apply {
                            put("id", "${sem.id}_${c.id}")
                            put("semester_id", sem.id)
                            put("name", c.name)
                            put("day_of_week", c.dayOfWeek)
                            put("start_node", c.startNode)
                        }
                    )
                }
                sem.unscheduledCourses.forEach { u ->
                    db.insert(
                        "unscheduled_courses",
                        null,
                        ContentValues().apply {
                            put("id", "${sem.id}_${u.id}")
                            put("semester_id", sem.id)
                            put("name", u.name)
                        }
                    )
                }
                sem.notes.forEachIndexed { nIdx, n ->
                    val transcriptText = n.transcript.joinToString("\n") { it.text }
                    insertNoteIndex(db, sem.id, n, transcriptText)
                    db.insertWithOnConflict(
                        "semester_notes_payload",
                        null,
                        ContentValues().apply {
                            put("semester_id", sem.id)
                            put("note_id", n.id)
                            put("is_deleted", 0)
                            put("sort_order", nIdx)
                            put("payload_json", noteJsonSerializer(n))
                        },
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }
                sem.deletedNotes.forEachIndexed { dIdx, n ->
                    db.insertWithOnConflict(
                        "semester_notes_payload",
                        null,
                        ContentValues().apply {
                            put("semester_id", sem.id)
                            put("note_id", n.id)
                            put("is_deleted", 1)
                            put("sort_order", dIdx)
                            put("payload_json", noteJsonSerializer(n))
                        },
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }
            }

            upsertKv(db, KEY_ACTIVE_SEMESTER_ID, activeSemesterId)
            upsertKv(db, KEY_SETTINGS, settingsJson)
            upsertKv(db, KEY_PENDING_JOBS, pendingJobsJson)
            upsertKv(db, KEY_NOTES_STORAGE_MODE, NOTES_STORAGE_PER_NOTE_V2)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun insertNoteIndex(
        db: SQLiteDatabase,
        semesterId: String,
        note: ClassNote,
        transcriptText: String
    ) {
        val combinedSummary = listOf(note.summaryMarkdown, note.lectureRecordMarkdown)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        db.insert(
            "notes",
            null,
            ContentValues().apply {
                put("id", note.id)
                put("semester_id", semesterId)
                put("course_name", note.courseName)
                put("title", note.title)
                put("summary_text", combinedSummary)
                put("transcript_text", transcriptText)
            }
        )
        db.insert(
            "notes_fts",
            null,
            ContentValues().apply {
                put("note_id", note.id)
                put("semester_id", semesterId)
                put("course_name", note.courseName)
                put("title", note.title)
                put("summary_text", combinedSummary)
                put("transcript_text", transcriptText)
            }
        )
    }

    private fun upsertKv(db: SQLiteDatabase, key: String, value: String) {
        db.insertWithOnConflict(
            "kv_store",
            null,
            ContentValues().apply {
                put("k", key)
                put("v", value)
            },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun loadSnapshot(): DbSnapshot? {
        val db = readableDatabase
        val kv = mutableMapOf<String, String>()
        db.rawQuery("SELECT k, v FROM kv_store", null).use { c ->
            while (c.moveToNext()) {
                kv[c.getString(0)] = c.getString(1)
            }
        }
        val semestersJson = mutableListOf<String>()
        db.rawQuery("SELECT payload_json FROM semesters ORDER BY sort_order ASC", null).use { c ->
            while (c.moveToNext()) {
                semestersJson.add(c.getString(0))
            }
        }
        if (semestersJson.isEmpty()) return null

        val perNoteMode = kv[KEY_NOTES_STORAGE_MODE] == NOTES_STORAGE_PER_NOTE_V2
        val activeNotesBySem = linkedMapOf<String, MutableList<String>>()
        val deletedNotesBySem = linkedMapOf<String, MutableList<String>>()
        if (perNoteMode) {
            db.rawQuery(
                "SELECT semester_id, is_deleted, payload_json FROM semester_notes_payload ORDER BY semester_id ASC, is_deleted ASC, sort_order ASC",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val semId = c.getString(0)
                    val isDeleted = c.getInt(1) != 0
                    val payload = c.getString(2)
                    val target = if (isDeleted) deletedNotesBySem else activeNotesBySem
                    target.getOrPut(semId) { mutableListOf() }.add(payload)
                }
            }
        }
        return DbSnapshot(
            activeSemesterId = kv[KEY_ACTIVE_SEMESTER_ID].orEmpty(),
            settingsJson = kv[KEY_SETTINGS].orEmpty(),
            semestersJsonList = semestersJson,
            pendingJobsJson = kv[KEY_PENDING_JOBS].orEmpty(),
            perNoteStorage = perNoteMode,
            activeNotesJsonBySemester = activeNotesBySem,
            deletedNotesJsonBySemester = deletedNotesBySem
        )
    }

    /**
     * 先利用 FTS4 unicode61 MATCH 快速命中英文/数字/分词短语，再合并 LIKE 精确命中中文任意字词子串。
     */
    fun searchNoteIdsFts(query: String, semesterId: String? = null): Set<String> {
        val clean = query.trim()
        if (clean.isBlank()) return emptySet()
        val db = readableDatabase
        val result = linkedSetOf<String>()

        // 1. FTS4 MATCH（仅保留安全字母数字汉字 token + 前缀通配）
        val tokens = Regex("[\\p{L}\\p{N}]+").findAll(clean)
            .map { it.value.trim() }
            .filter { it.length >= 2 }
            .toList()
        if (tokens.isNotEmpty()) {
            val matchExpr = tokens.joinToString(" ") { "${it}*" }
            runCatching {
                val sql = if (semesterId != null) {
                    "SELECT note_id FROM notes_fts WHERE notes_fts MATCH ? AND semester_id = ?"
                } else {
                    "SELECT note_id FROM notes_fts WHERE notes_fts MATCH ?"
                }
                val args = if (semesterId != null) arrayOf(matchExpr, semesterId) else arrayOf(matchExpr)
                db.rawQuery(sql, args).use { c ->
                    while (c.moveToNext()) {
                        result.add(c.getString(0))
                    }
                }
            }
        }

        // 2. 补充 LIKE 子串检索，保证中文单字、连续短语无遗漏
        val likeArg = "%$clean%"
        runCatching {
            val sql = if (semesterId != null) {
                """
                SELECT id FROM notes
                WHERE semester_id = ?
                  AND (course_name LIKE ? OR title LIKE ? OR summary_text LIKE ? OR transcript_text LIKE ?)
                """.trimIndent()
            } else {
                """
                SELECT id FROM notes
                WHERE course_name LIKE ? OR title LIKE ? OR summary_text LIKE ? OR transcript_text LIKE ?
                """.trimIndent()
            }
            val args = if (semesterId != null) {
                arrayOf(semesterId, likeArg, likeArg, likeArg, likeArg)
            } else {
                arrayOf(likeArg, likeArg, likeArg, likeArg)
            }
            db.rawQuery(sql, args).use { c ->
                while (c.moveToNext()) {
                    result.add(c.getString(0))
                }
            }
        }
        return result
    }

    companion object {
        private const val DB_NAME = "kejipad_knowledge.db"
        private const val DB_VERSION = 2
        private const val KEY_ACTIVE_SEMESTER_ID = "active_semester_id"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_PENDING_JOBS = "pending_jobs_json"
        private const val KEY_NOTES_STORAGE_MODE = "notes_storage_mode"
        private const val NOTES_STORAGE_PER_NOTE_V2 = "per_note_v2"
    }
}
