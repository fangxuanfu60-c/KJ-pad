package com.kejipad.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.isKnowledgeNote
import com.kejipad.app.model.knowledgeSummary
import com.kejipad.app.model.knowledgeTranscript
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.StudyBankQuestion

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
class KeJiDatabaseHelper internal constructor(context: Context, databaseName: String) : SQLiteOpenHelper(
    context.applicationContext,
    databaseName,
    null,
    DB_VERSION
) {
    constructor(context: Context) : this(context, DB_NAME)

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
        ensureStudyQuestionBankTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            ensurePerNotePayloadTable(db)
        }
        if (oldVersion < 3) {
            ensureStudyQuestionBankTable(db)
        }
    }

    private fun ensureStudyQuestionBankTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS study_question_bank (
                id TEXT PRIMARY KEY,
                semester_id TEXT NOT NULL,
                course_name TEXT NOT NULL,
                note_id TEXT NOT NULL,
                chapter_title TEXT NOT NULL,
                concept_name TEXT NOT NULL,
                question_type TEXT NOT NULL,
                priority INTEGER NOT NULL,
                payload_json TEXT NOT NULL,
                source_hash TEXT NOT NULL,
                review_level INTEGER NOT NULL DEFAULT 0,
                next_due_day INTEGER NOT NULL DEFAULT 0,
                starred INTEGER NOT NULL DEFAULT 0,
                archived INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_study_bank_scope
            ON study_question_bank(semester_id, course_name, note_id)
            """.trimIndent()
        )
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
                writeSemesterStructure(db, idx, sem, semesterJsonSerializer)
                sem.notes.forEachIndexed { nIdx, n ->
                    insertNoteIndex(db, sem.id, n)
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
            upsertKv(db, KEY_KNOWLEDGE_PROJECTION, "1")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 增量更新变动学期、笔记与 kv_store 元数据，避免常规编辑时全表重写。
     */
    fun upsertIncremental(
        activeSemesterId: String,
        settingsJson: String,
        dirtyNotes: List<Triple<String, ClassNote, Int>>,
        dirtySemesters: List<Pair<Int, SemesterData>>,
        semesterJsonSerializer: (SemesterData) -> String,
        noteJsonSerializer: (ClassNote) -> String,
        pendingJobsJson: String
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ensurePerNotePayloadTable(db)
            dirtySemesters.forEach { (sortOrder, semester) ->
                db.delete("courses", "semester_id = ?", arrayOf(semester.id))
                db.delete("unscheduled_courses", "semester_id = ?", arrayOf(semester.id))
                writeSemesterStructure(db, sortOrder, semester, semesterJsonSerializer)
            }
            dirtyNotes.forEach { (semesterId, note, sortOrder) ->
                db.delete("notes", "id = ? AND semester_id = ?", arrayOf(note.id, semesterId))
                db.delete("notes_fts", "note_id = ? AND semester_id = ?", arrayOf(note.id, semesterId))
                insertNoteIndex(db, semesterId, note)
                db.insertWithOnConflict(
                    "semester_notes_payload",
                    null,
                    ContentValues().apply {
                        put("semester_id", semesterId)
                        put("note_id", note.id)
                        put("is_deleted", 0)
                        put("sort_order", sortOrder)
                        put("payload_json", noteJsonSerializer(note))
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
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

    private fun writeSemesterStructure(
        db: SQLiteDatabase,
        sortOrder: Int,
        sem: SemesterData,
        semesterJsonSerializer: (SemesterData) -> String
    ) {
        db.insertWithOnConflict(
            "semesters",
            null,
            ContentValues().apply {
                put("id", sem.id)
                put("name", sem.name)
                put("term_code", sem.termCode)
                put("sort_order", sortOrder)
                put("payload_json", semesterJsonSerializer(sem))
            },
            SQLiteDatabase.CONFLICT_REPLACE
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
    }

    /** Refresh only derived search tables once; note payloads, queues and audio are unchanged. */
    internal fun upgradeKnowledgeProjection(semesters: List<SemesterData>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = db.rawQuery("SELECT v FROM kv_store WHERE k = ?", arrayOf(KEY_KNOWLEDGE_PROJECTION))
                .use { it.moveToFirst() }
            if (!current) {
                db.delete("notes", null, null)
                db.delete("notes_fts", null, null)
                semesters.forEach { sem -> sem.notes.forEach { insertNoteIndex(db, sem.id, it) } }
                upsertKv(db, KEY_KNOWLEDGE_PROJECTION, "1")
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun insertNoteIndex(
        db: SQLiteDatabase,
        semesterId: String,
        note: ClassNote
    ) {
        if (!note.isKnowledgeNote()) return
        val transcriptText = note.knowledgeTranscript().joinToString("\n") { it.text }
        val combinedSummary = listOf(note.knowledgeSummary(), note.lectureRecordMarkdown, note.classAffairsMarkdown)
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

    /** The widget does not need the note payloads, settings credentials, or transcription queue. */
    internal fun loadActiveSemesterHeader(): String? = readableDatabase.rawQuery(
        "SELECT payload_json FROM semesters ORDER BY CASE WHEN id = " +
            "(SELECT v FROM kv_store WHERE k = ?) THEN 0 ELSE 1 END, sort_order LIMIT 1",
        arrayOf(KEY_ACTIVE_SEMESTER_ID)
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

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

    fun loadStudyQuestions(semesterId: String): List<StudyBankQuestion> {
        val db = readableDatabase
        ensureStudyQuestionBankTable(writableDatabase)
        val out = mutableListOf<StudyBankQuestion>()
        db.rawQuery(
            """
            SELECT id, semester_id, course_name, note_id, chapter_title, concept_name,
                   question_type, priority, payload_json, source_hash,
                   review_level, next_due_day, starred, archived, updated_at
            FROM study_question_bank
            WHERE semester_id = ?
            ORDER BY priority ASC, updated_at DESC
            """.trimIndent(),
            arrayOf(semesterId)
        ).use { c ->
            while (c.moveToNext()) {
                out += StudyBankQuestion.fromPayloadJson(
                    id = c.getString(0),
                    semesterId = c.getString(1),
                    courseName = c.getString(2),
                    noteId = c.getString(3),
                    chapterTitle = c.getString(4),
                    conceptName = c.getString(5),
                    questionTypeWire = c.getString(6),
                    priority = c.getInt(7),
                    payloadJson = c.getString(8),
                    sourceHash = c.getString(9),
                    reviewLevel = c.getInt(10),
                    nextDueDay = c.getLong(11),
                    starred = c.getInt(12) != 0,
                    archived = c.getInt(13) != 0,
                    updatedAt = c.getLong(14)
                )
            }
        }
        return out
    }

    fun replaceNoteStudyQuestions(
        semesterId: String,
        noteId: String,
        incoming: List<StudyBankQuestion>,
        appendOnly: Boolean = false
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ensureStudyQuestionBankTable(db)
            require(incoming.isNotEmpty() && incoming.all { it.noteId == noteId && it.semesterId == semesterId })
            val retained = mutableSetOf<String>()
            val existingBySignature = mutableMapOf<String, Triple<Int, Long, Boolean>>()
            db.rawQuery(
                "SELECT concept_name, question_type, review_level, next_due_day, starred, id, archived FROM study_question_bank WHERE semester_id = ? AND note_id = ?",
                arrayOf(semesterId, noteId)
            ).use { c ->
                while (c.moveToNext()) {
                    if (appendOnly || c.getInt(4) != 0 || c.getInt(6) != 0) retained += c.getString(5)
                    if (c.getInt(6) != 0) continue
                    val sig = "${c.getString(0)}|${c.getString(1)}"
                    existingBySignature[sig] = Triple(c.getInt(2), c.getLong(3), c.getInt(4) != 0)
                }
            }
            // 保留已星标或已归档的旧题，避免重新生成覆盖用户手工保留内容
            if (!appendOnly) db.delete(
                "study_question_bank",
                "semester_id = ? AND note_id = ? AND starred = 0 AND archived = 0",
                arrayOf(semesterId, noteId)
            )
            val now = System.currentTimeMillis()
            incoming.forEach { q ->
                if (q.id in retained) return@forEach
                val sig = "${q.conceptName}|${q.questionType.wire}"
                val prev = if(appendOnly) null else existingBySignature[sig]
                val cv = ContentValues().apply {
                    put("id", q.id)
                    put("semester_id", semesterId)
                    put("course_name", q.courseName)
                    put("note_id", noteId)
                    put("chapter_title", q.chapterTitle)
                    put("concept_name", q.conceptName)
                    put("question_type", q.questionType.wire)
                    put("priority", q.priority)
                    put("payload_json", q.payloadToJson())
                    put("source_hash", q.sourceHash)
                    put("review_level", prev?.first ?: q.reviewLevel)
                    put("next_due_day", prev?.second ?: q.nextDueDay)
                    put("starred", if (q.starred) 1 else 0)
                    put("archived", if (q.archived) 1 else 0)
                    put("updated_at", if (q.updatedAt > 0L) q.updatedAt else now)
                }
                db.insertOrThrow("study_question_bank", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateStudyQuestionReview(id: String, reviewLevel: Int, nextDueDay: Long) {
        val db = writableDatabase
        ensureStudyQuestionBankTable(db)
        val cv = ContentValues().apply {
            put("review_level", reviewLevel)
            put("next_due_day", nextDueDay)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("study_question_bank", cv, "id = ?", arrayOf(id))
    }

    fun updateStudyQuestionFlags(id: String, starred: Boolean? = null, archived: Boolean? = null) {
        val db = writableDatabase
        ensureStudyQuestionBankTable(db)
        val cv = ContentValues().apply {
            if (starred != null) put("starred", if (starred) 1 else 0)
            if (archived != null) put("archived", if (archived) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        if (cv.size() > 1) {
            db.update("study_question_bank", cv, "id = ?", arrayOf(id))
        }
    }

    fun deleteStudyQuestion(id: String) {
        val db = writableDatabase
        ensureStudyQuestionBankTable(db)
        db.delete("study_question_bank", "id = ?", arrayOf(id))
    }

    companion object {
        private const val DB_NAME = "kejipad_knowledge.db"
        private const val KEY_KNOWLEDGE_PROJECTION = "knowledge_projection_v1"
        private const val DB_VERSION = 3
        private const val KEY_ACTIVE_SEMESTER_ID = "active_semester_id"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_PENDING_JOBS = "pending_jobs_json"
        private const val KEY_NOTES_STORAGE_MODE = "notes_storage_mode"
        private const val NOTES_STORAGE_PER_NOTE_V2 = "per_note_v2"
    }
}
