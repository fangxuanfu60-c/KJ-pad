package com.kejipad.app.data

import com.kejipad.app.model.BackupConflictPolicy
import com.kejipad.app.model.BackupConflictSample
import com.kejipad.app.model.BackupImportPreview
import com.kejipad.app.model.BackupMergeSummary
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.SemesterData
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 个人知识库 JSON 备份预览与冲突合并编解码器（纯 JVM 可测）。
 */
object KnowledgeBackupCodec {

    private const val MAX_CONFLICT_SAMPLES = 20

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
        val activeIds = existingSemesters.flatMap { it.notes }.map { it.id }.toSet()
        val trashIds = existingSemesters.flatMap { it.deletedNotes }.map { it.id }.toSet()

        var total = 0
        var conflicts = 0
        var crossSemesterConflicts = 0
        var trashConflicts = 0
        val samples = mutableListOf<BackupConflictSample>()

        parsed.forEach { sem ->
            val targetIdx = resolveTargetSemesterIndex(sem, existingSemesters)
            val otherIds = existingSemesters.withIndex()
                .filter { (idx, _) -> idx != targetIdx }
                .flatMap { (_, s) -> s.notes + s.deletedNotes }
                .map { it.id }
                .toSet()

            sem.notes.forEach { n ->
                total++
                val inActive = activeIds.contains(n.id)
                val inTrash = trashIds.contains(n.id)
                val inOther = otherIds.contains(n.id)
                if (inActive || inTrash) {
                    conflicts++
                    if (inTrash) trashConflicts++
                    if (inOther) crossSemesterConflicts++
                    if (samples.size < MAX_CONFLICT_SAMPLES) {
                        samples.add(
                            BackupConflictSample(
                                noteId = n.id,
                                localTitle = lookupNoteTitle(n.id, existingSemesters),
                                backupTitle = n.title,
                                inTrash = inTrash,
                                crossSemester = inOther
                            )
                        )
                    }
                }
            }
        }

        BackupImportPreview(
            semesterCount = parsed.size,
            totalNotesCount = total,
            newNotesCount = total - conflicts,
            conflictNotesCount = conflicts,
            semesterNames = parsed.map { it.semesterName }.distinct(),
            rawJson = rawJson,
            exportedAtMillis = parseExportedAtMillis(rawJson),
            crossSemesterConflictCount = crossSemesterConflicts,
            trashConflictCount = trashConflicts,
            conflictSamples = samples
        )
    }

    fun mergeBackup(
        rawJson: String,
        existingSemesters: List<SemesterData>,
        overwriteConflicts: Boolean
    ): Result<Pair<List<SemesterData>, Int>> = runCatching {
        val policy = if (overwriteConflicts) BackupConflictPolicy.OVERWRITE else BackupConflictPolicy.KEEP_LOCAL
        val (semesters, summary) = mergeBackupDetailed(rawJson, existingSemesters, policy).getOrThrow()
        semesters to (summary.importedCount + summary.overwrittenCount)
    }

    fun mergeBackupDetailed(
        rawJson: String,
        existingSemesters: List<SemesterData>,
        policy: BackupConflictPolicy
    ): Result<Pair<List<SemesterData>, BackupMergeSummary>> = runCatching {
        val parsed = parseBackupSemesters(rawJson)
        if (parsed.isEmpty()) error("备份文件中没有可恢复的笔记记录")

        val mutableSems = existingSemesters.toMutableList()
        var importedCount = 0
        var overwrittenCount = 0
        var keptBothCount = 0
        var skippedCount = 0

        for (backupSem in parsed) {
            if (backupSem.notes.isEmpty()) continue
            var targetIdx = resolveTargetSemesterIndex(backupSem, mutableSems)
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
            val otherIds = mutableSems.filterIndexed { idx, _ -> idx != targetIdx }
                .flatMap { it.notes + it.deletedNotes }
                .map { it.id }
                .toSet()
            val trashIds = mutableSems.flatMap { it.deletedNotes }.map { it.id }.toSet()
            val noteMap = currentSem.notes.associateBy { it.id }.toMutableMap()
            val orderedIds = currentSem.notes.map { it.id }.toMutableList()

            backupSem.notes.forEach { incoming ->
                val conflictsElsewhere = incoming.id in otherIds || incoming.id in trashIds
                val existsInTargetActive = noteMap.containsKey(incoming.id)

                if (!conflictsElsewhere && !existsInTargetActive) {
                    noteMap[incoming.id] = incoming
                    orderedIds.add(0, incoming.id)
                    importedCount++
                    return@forEach
                }

                when (policy) {
                    BackupConflictPolicy.KEEP_LOCAL -> {
                        skippedCount++
                    }

                    BackupConflictPolicy.OVERWRITE -> {
                        // 仅覆盖同目标学期的现役笔记；跨学期或回收站同 ID 冲突跳过并计数，避免误破坏其他学期/回收站。
                        if (!conflictsElsewhere && existsInTargetActive) {
                            noteMap[incoming.id] = incoming
                            overwrittenCount++
                        } else {
                            skippedCount++
                        }
                    }

                    BackupConflictPolicy.KEEP_BOTH -> {
                        val copyId = "import_${UUID.randomUUID().toString().take(8)}"
                        val copyTitle = if (incoming.title.endsWith("（导入副本）")) incoming.title else incoming.title + "（导入副本）"
                        noteMap[copyId] = incoming.copy(id = copyId, title = copyTitle)
                        orderedIds.add(0, copyId)
                        keptBothCount++
                    }
                }
            }

            mutableSems[targetIdx] = currentSem.copy(
                notes = orderedIds.distinct().mapNotNull { noteMap[it] }
            )
        }

        mutableSems.toList() to BackupMergeSummary(
            importedCount = importedCount,
            overwrittenCount = overwrittenCount,
            keptBothCount = keptBothCount,
            skippedCount = skippedCount
        )
    }

    /**
     * 解析目标学期：
     * - 双方 termCode 均非空且相等 => 合并；
     * - 双方 termCode 均非空且不等 => 不合并（返回 -1，新建学期）；
     * - 至少一方 termCode 为空 => 仅当本地同名学期唯一且不产生 termCode 歧义时按名称合并。
     */
    private fun resolveTargetSemesterIndex(
        backupSem: ParsedBackupSemester,
        semesters: List<SemesterData>
    ): Int {
        if (backupSem.termCode.isNotBlank()) {
            val exactTerm = semesters.indexOfFirst {
                it.termCode.isNotBlank() && it.termCode == backupSem.termCode
            }
            if (exactTerm >= 0) return exactTerm
            val nameMatches = semesters.withIndex().filter { it.value.name == backupSem.semesterName }
            if (nameMatches.size == 1 && nameMatches[0].value.termCode.isBlank()) {
                return nameMatches[0].index
            }
            return -1
        }
        val nameMatches = semesters.withIndex().filter { it.value.name == backupSem.semesterName }
        return if (nameMatches.size == 1) nameMatches[0].index else -1
    }

    private fun lookupNoteTitle(noteId: String, semesters: List<SemesterData>): String {
        for (sem in semesters) {
            sem.notes.firstOrNull { it.id == noteId }?.let { return it.title }
            sem.deletedNotes.firstOrNull { it.id == noteId }?.let { return it.title }
        }
        return ""
    }

    private fun parseExportedAtMillis(rawJson: String): Long = runCatching {
        val root = JSONObject(rawJson.trim())
        val v = root.optLong("exportedAtMillis", 0L)
        if (v > 0L) v else root.optLong("exportedAt", 0L)
    }.getOrDefault(0L)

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
