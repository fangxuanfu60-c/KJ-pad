package com.kejipad.app.data

import com.kejipad.app.model.BackupImportPreview
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.SemesterData
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 个人知识库 JSON 备份预览与冲突合并编解码器（纯 JVM 可测）。
 */
object KnowledgeBackupCodec {

    private data class ParsedBackupSemester(
        val semesterName: String,
        val termCode: String,
        val notes: List<ClassNote>
    )

    fun previewBackup(
        rawJson: String,
        existingSemesters: List<SemesterData>
    ): Result<BackupImportPreview> = runCatching {
        val parsed = parseBackupSemesters(rawJson)
        if (parsed.isEmpty()) {
            error("备份文件中未检测到有效的学期或笔记记录")
        }
        val existingIds = existingSemesters.flatMap { it.notes }.map { it.id }.toSet()
        var total = 0
        var conflicts = 0
        parsed.forEach { sem ->
            sem.notes.forEach { n ->
                total++
                if (existingIds.contains(n.id)) conflicts++
            }
        }
        BackupImportPreview(
            semesterCount = parsed.size,
            totalNotesCount = total,
            newNotesCount = total - conflicts,
            conflictNotesCount = conflicts,
            semesterNames = parsed.map { it.semesterName }.distinct(),
            rawJson = rawJson
        )
    }

    fun mergeBackup(
        rawJson: String,
        existingSemesters: List<SemesterData>,
        overwriteConflicts: Boolean
    ): Result<Pair<List<SemesterData>, Int>> = runCatching {
        val parsed = parseBackupSemesters(rawJson)
        if (parsed.isEmpty()) error("备份文件中没有可恢复的笔记记录")

        val mutableSems = existingSemesters.toMutableList()
        var importedOrUpdated = 0

        for (backupSem in parsed) {
            if (backupSem.notes.isEmpty()) continue
            var targetIdx = mutableSems.indexOfFirst { s ->
                (backupSem.termCode.isNotBlank() && s.termCode == backupSem.termCode) ||
                    s.name == backupSem.semesterName
            }
            if (targetIdx < 0) {
                val created = SemesterData(
                    id = "sem_${UUID.randomUUID().toString().take(8)}",
                    name = backupSem.semesterName.ifBlank { "恢复学期" },
                    termCode = backupSem.termCode,
                    slots = AppRepository.defaultPeriodSlots()
                )
                mutableSems.add(created)
                targetIdx = mutableSems.lastIndex
            }

            val currentSem = mutableSems[targetIdx]
            val noteMap = currentSem.notes.associateBy { it.id }.toMutableMap()
            val orderedIds = currentSem.notes.map { it.id }.toMutableList()

            backupSem.notes.forEach { incoming ->
                val exists = noteMap.containsKey(incoming.id)
                if (!exists) {
                    noteMap[incoming.id] = incoming
                    orderedIds.add(0, incoming.id)
                    importedOrUpdated++
                } else if (overwriteConflicts) {
                    noteMap[incoming.id] = incoming
                    importedOrUpdated++
                }
            }

            mutableSems[targetIdx] = currentSem.copy(
                notes = orderedIds.distinct().mapNotNull { noteMap[it] }
            )
        }
        mutableSems.toList() to importedOrUpdated
    }

    private fun parseBackupSemesters(rawJson: String): List<ParsedBackupSemester> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) error("备份文件内容为空")
        val root = JSONObject(trimmed)
        val semArr = root.optJSONArray("semesters") ?: error("不是有效的课记 Pad 知识库备份格式（缺少 semesters）")
        val result = mutableListOf<ParsedBackupSemester>()
        for (i in 0 until semArr.length()) {
            val sObj = semArr.optJSONObject(i) ?: continue
            val semName = sObj.optString("semester").ifBlank { sObj.optString("name", "导入学期") }
            val termCode = sObj.optString("termCode", "")
            val nArr = sObj.optJSONArray("notes") ?: JSONArray()
            val notes = (0 until nArr.length()).mapNotNull { idx ->
                nArr.optJSONObject(idx)?.let(::jsonToNote)
            }
            if (notes.isNotEmpty()) {
                result.add(ParsedBackupSemester(semName, termCode, notes))
            }
        }
        return result
    }

    private fun jsonToNote(o: JSONObject): ClassNote {
        val parsed = AppRepository.jsonToNote(o)
        return parsed.copy(
            id = parsed.id.ifBlank { "n_${UUID.randomUUID().toString().take(8)}" },
            courseName = parsed.courseName.ifBlank { "未知课程" },
            title = parsed.title.ifBlank { "未命名笔记" },
            sizeMb = parsed.sizeMb.ifBlank { "纯笔记已入库" },
            status = parsed.status.ifBlank { "AI 已总结" }
        )
    }
}
