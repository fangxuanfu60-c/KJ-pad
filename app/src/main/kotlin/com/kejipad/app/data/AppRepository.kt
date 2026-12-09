package com.kejipad.app.data

import android.content.Context
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.ExcelImportResult
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.InClassWebCitation
import com.kejipad.app.model.PendingTranscriptionJob
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.model.PromptPreset
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.SavedModelProfile
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.model.UnscheduledCourse
import com.kejipad.app.model.WeekType
import com.kejipad.app.widget.TimetableWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID

object AppRepository {
    private const val FILE_NAME = "kejipad_data.json"
    private val repoLock = Any()

    private val _semesters = MutableStateFlow<List<SemesterData>>(emptyList())
    val semesters: StateFlow<List<SemesterData>> = _semesters.asStateFlow()

    private val _activeSemesterId = MutableStateFlow("")
    val activeSemesterId: StateFlow<String> = _activeSemesterId.asStateFlow()

    private val _activeSemester = MutableStateFlow(createDefaultSemester())
    val activeSemester: StateFlow<SemesterData> = _activeSemester.asStateFlow()

    private val _courses = MutableStateFlow<List<CourseItem>>(emptyList())
    val courses: StateFlow<List<CourseItem>> = _courses.asStateFlow()

    private val _unscheduled = MutableStateFlow<List<UnscheduledCourse>>(emptyList())
    val unscheduled: StateFlow<List<UnscheduledCourse>> = _unscheduled.asStateFlow()

    private val _notes = MutableStateFlow<List<ClassNote>>(emptyList())
    val notes: StateFlow<List<ClassNote>> = _notes.asStateFlow()

    private val _slots = MutableStateFlow(defaultPeriodSlots())
    val slots: StateFlow<List<PeriodSlot>> = _slots.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _loadErrorMessage = MutableStateFlow<String?>(null)
    val loadErrorMessage: StateFlow<String?> = _loadErrorMessage.asStateFlow()

    private val _pendingJobs = MutableStateFlow<List<PendingTranscriptionJob>>(emptyList())
    val pendingJobs: StateFlow<List<PendingTranscriptionJob>> = _pendingJobs.asStateFlow()

    @Volatile
    private var dbHelper: KeJiDatabaseHelper? = null

    private fun getDbHelper(context: Context): KeJiDatabaseHelper? {
        return runCatching {
            dbHelper ?: KeJiDatabaseHelper(context).also { dbHelper = it }
        }.getOrNull()
    }

    fun clearLoadErrorMessage() {
        _loadErrorMessage.value = null
    }

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(repoLock) {
            if (initialized) return
            val db = getDbHelper(context)
            val loadedFromDb = if (db != null && db.hasData()) {
                runCatching {
                    val snap = db.loadSnapshot()
                    if (snap != null && snap.semestersJsonList.isNotEmpty()) {
                        if (snap.settingsJson.isNotBlank()) {
                            _settings.value = jsonToSettings(JSONObject(snap.settingsJson))
                        }
                        val loadedSems = snap.semestersJsonList.map { semRaw ->
                            val baseSem = jsonToSemester(JSONObject(semRaw))
                            if (snap.perNoteStorage) {
                                val activeNotes = snap.activeNotesJsonBySemester[baseSem.id]
                                    .orEmpty()
                                    .map { jsonToNote(JSONObject(it)) }
                                val deletedNotes = snap.deletedNotesJsonBySemester[baseSem.id]
                                    .orEmpty()
                                    .map { jsonToNote(JSONObject(it)) }
                                baseSem.copy(notes = activeNotes, deletedNotes = deletedNotes)
                            } else {
                                baseSem
                            }
                        }
                        _semesters.value = loadedSems
                        _activeSemesterId.value = snap.activeSemesterId.ifBlank { loadedSems.first().id }
                        if (snap.pendingJobsJson.isNotBlank()) {
                            _pendingJobs.value = jsonToPendingJobs(JSONArray(snap.pendingJobsJson))
                        }
                        syncDerivedFlows()
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
            } else {
                false
            }

            if (!loadedFromDb) {
                // 首次从 JSON 迁移到 SQLite 或全新初始化
                val needsInitialSave = initializeFromDirectory(context.filesDir)
                if (needsInitialSave || db != null) {
                    saveToDisk(context)
                }
            }
            initialized = true
        }
    }

    internal fun initializeFromDirectory(dir: File): Boolean {
        val file = File(dir, FILE_NAME)
        val bakFile = File(dir, "$FILE_NAME.bak")
        return if (file.exists() || bakFile.exists()) {
            val recoveryMsg = loadWithBackupRecovery(dir, FILE_NAME) { raw ->
                loadFromJson(raw)
            }
            if (recoveryMsg != null) {
                _loadErrorMessage.value = recoveryMsg
                if (_semesters.value.isEmpty()) {
                    // 主文件与备份均损坏，已在 loadWithBackupRecovery 中安全转存为 .corrupt.<ts>.json，
                    // 仅在内存加载示例数据，绝不覆盖用户原始损坏文件。
                    seedSampleData()
                }
            }
            false
        } else {
            seedSampleData()
            true
        }
    }

    internal fun loadWithBackupRecovery(
        dir: File,
        fileName: String,
        nowMillis: Long = System.currentTimeMillis(),
        loader: (String) -> Unit
    ): String? {
        val target = File(dir, fileName)
        val backup = File(dir, "$fileName.bak")
        if (!target.exists()) {
            if (!backup.exists()) return null
            return try {
                val bakText = backup.readText(Charsets.UTF_8)
                loader(bakText)
                runCatching { backup.copyTo(target, overwrite = true) }
                "主数据文件缺失，已自动从备份恢复"
            } catch (bakErr: Exception) {
                "主数据文件缺失且备份文件解析异常（${bakErr.message}），当前临时以示例数据运行"
            }
        }
        return try {
            loader(target.readText(Charsets.UTF_8))
            null
        } catch (primaryErr: Exception) {
            val corruptFile = File(dir, "$fileName.corrupt.$nowMillis.json")
            runCatching {
                if (!target.renameTo(corruptFile)) {
                    target.copyTo(corruptFile, overwrite = true)
                    target.delete()
                }
            }
            if (backup.exists()) {
                try {
                    val bakText = backup.readText(Charsets.UTF_8)
                    loader(bakText)
                    runCatching { backup.copyTo(target, overwrite = true) }
                    return "主数据文件解析异常（${primaryErr.message}），已自动从备份恢复，原文件已保留至 ${corruptFile.name}"
                } catch (_: Exception) {
                    // 备份也损坏，保留 .corrupt 转存并由调用方在内存兜底，不覆盖磁盘文件
                }
            }
            "数据文件损坏（${primaryErr.message}），已将原文件安全保留至 ${corruptFile.name}，当前临时以示例数据运行"
        }
    }

    internal fun saveJsonAtomically(dir: File, fileName: String, jsonText: String) {
        dir.mkdirs()
        val target = File(dir, fileName)
        val backup = File(dir, "$fileName.bak")
        val tmp = File(dir, "$fileName.${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            tmp.writeText(jsonText, Charsets.UTF_8)
            if (target.exists()) {
                val bakTmp = File(dir, "$fileName.bak.${UUID.randomUUID().toString().take(8)}.tmp")
                try {
                    target.copyTo(bakTmp, overwrite = true)
                    if (!bakTmp.renameTo(backup)) {
                        bakTmp.copyTo(backup, overwrite = true)
                        bakTmp.delete()
                    }
                } catch (_: Exception) {
                    bakTmp.delete()
                }
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
            }
        } finally {
            if (tmp.exists()) {
                runCatching { tmp.delete() }
            }
        }
    }

    private fun syncDerivedFlows() {
        val list = _semesters.value
        val active = list.find { it.id == _activeSemesterId.value } ?: list.firstOrNull()
            ?: createDefaultSemester().also {
                _semesters.value = listOf(it)
                _activeSemesterId.value = it.id
            }
        _activeSemester.value = active
        _courses.value = active.courses
        _unscheduled.value = active.unscheduledCourses
        _notes.value = active.notes
        _slots.value = active.slots.ifEmpty { defaultPeriodSlots() }
        _settings.value = _settings.value.copy(
            currentWeek = active.currentWeek,
            semesterStartDate = active.startDate
        )
    }

    private fun updateActiveSemester(
        context: Context,
        reschedule: Boolean = true,
        transform: (SemesterData) -> SemesterData
    ) {
        synchronized(repoLock) {
            val curId = _activeSemesterId.value
            _semesters.value = _semesters.value.map {
                if (it.id == curId) transform(it) else it
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
        if (reschedule) {
            ClassAlarmScheduler.rescheduleAll(context)
            TimetableWidgetProvider.requestUpdate(context)
        }
    }

    // ==================== 多学期管理 ====================
    fun switchSemester(context: Context, semesterId: String) {
        val switched = synchronized(repoLock) {
            if (_semesters.value.none { it.id == semesterId }) return@synchronized false
            _activeSemesterId.value = semesterId
            syncDerivedFlows()
            saveToDisk(context)
            true
        }
        if (switched) {
            ClassAlarmScheduler.rescheduleAll(context)
            TimetableWidgetProvider.requestUpdate(context)
        }
    }

    fun createSemester(
        context: Context,
        name: String,
        termCode: String = "",
        startDate: String = "2026-09-07",
        switchToNew: Boolean = true
    ): SemesterData {
        val newSem = synchronized(repoLock) {
            val created = SemesterData(
                id = "sem_${UUID.randomUUID().toString().take(8)}",
                name = name.trim().ifBlank { "新学期" },
                termCode = termCode.trim(),
                startDate = startDate.trim().ifBlank { "2026-09-07" },
                currentWeek = calculateWeekFromDate(startDate),
                slots = defaultPeriodSlots()
            )
            _semesters.value = _semesters.value + created
            if (switchToNew) {
                _activeSemesterId.value = created.id
            }
            syncDerivedFlows()
            saveToDisk(context)
            created
        }
        ClassAlarmScheduler.rescheduleAll(context)
        TimetableWidgetProvider.requestUpdate(context)
        return newSem
    }

    fun renameSemester(context: Context, semesterId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        synchronized(repoLock) {
            _semesters.value = _semesters.value.map {
                if (it.id == semesterId) it.copy(name = trimmed) else it
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
        TimetableWidgetProvider.requestUpdate(context)
    }

    fun deleteSemester(context: Context, semesterId: String) {
        val deleted = synchronized(repoLock) {
            if (_semesters.value.size <= 1) return@synchronized false
            _semesters.value = _semesters.value.filterNot { it.id == semesterId }
            if (_activeSemesterId.value == semesterId) {
                _activeSemesterId.value = _semesters.value.first().id
            }
            syncDerivedFlows()
            saveToDisk(context)
            true
        }
        if (deleted) {
            ClassAlarmScheduler.rescheduleAll(context)
            TimetableWidgetProvider.requestUpdate(context)
        }
    }

    fun setSemesterWeek(context: Context, week: Int) {
        val clamped = week.coerceIn(1, 26)
        updateActiveSemester(context) { it.copy(currentWeek = clamped) }
    }

    /**
     * 规范化用户输入的日期字符串（支持 yyyy-MM-dd、yyyy/M/d、yyyy.M.d），可选自动吸附至所在周的周一。
     */
    fun normalizeAndAlignMonday(rawDate: String, alignToMonday: Boolean = true): Result<String> = runCatching {
        val cleaned = rawDate.trim().replace('/', '-').replace('.', '-')
        val parts = cleaned.split('-').filter { it.isNotBlank() }
        val date = if (parts.size == 3) {
            val y = parts[0].toInt()
            val m = parts[1].toInt()
            val d = parts[2].toInt()
            LocalDate.of(y, m, d)
        } else {
            LocalDate.parse(cleaned, DateTimeFormatter.ISO_LOCAL_DATE)
        }
        val effective = if (alignToMonday) date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) else date
        effective.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    /**
     * 按「今天真实所在教学周 = targetWeek」反推当前学期第 1 周周一日期。
     */
    fun inferStartDateFromCurrentWeek(targetWeek: Int, today: LocalDate = LocalDate.now()): String {
        val clamped = targetWeek.coerceIn(1, 26)
        val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val firstWeekMonday = thisMonday.minusWeeks((clamped - 1).toLong())
        return firstWeekMonday.format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    fun setSemesterStartDateAndRecalc(context: Context, startDate: String): Result<Pair<String, Int>> {
        val normalizedRes = normalizeAndAlignMonday(startDate, alignToMonday = true)
        if (normalizedRes.isFailure) {
            return Result.failure(IllegalArgumentException("日期格式不正确，请使用 yyyy-MM-dd（如 2026-08-31）"))
        }
        val mondayDate = normalizedRes.getOrThrow()
        val calcWeek = calculateWeekFromDate(mondayDate)
        updateActiveSemester(context) { it.copy(startDate = mondayDate, currentWeek = calcWeek) }
        return Result.success(mondayDate to calcWeek)
    }

    /**
     * 一键将「本周」校准为 targetWeek，并同步反推保存第 1 周周一，防止每日 00:05 同步或开机回弹。
     */
    fun calibrateWeekAsToday(context: Context, targetWeek: Int): Pair<String, Int> {
        val clamped = targetWeek.coerceIn(1, 26)
        val inferredMonday = inferStartDateFromCurrentWeek(clamped)
        updateActiveSemester(context) { it.copy(startDate = inferredMonday, currentWeek = clamped) }
        return inferredMonday to clamped
    }

    fun calculateWeekFromDate(startDateStr: String, today: LocalDate = LocalDate.now()): Int {
        return normalizeAndAlignMonday(startDateStr, alignToMonday = true).map { mondayStr ->
            val startMonday = LocalDate.parse(mondayStr, DateTimeFormatter.ISO_LOCAL_DATE)
            val todayMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val weeksBetween = ChronoUnit.WEEKS.between(startMonday, todayMonday).toInt()
            (weeksBetween + 1).coerceIn(1, 26)
        }.getOrDefault(13)
    }

    // ==================== 课程与课表导入导出 ====================
    fun updateCourses(context: Context, newCourses: List<CourseItem>, reschedule: Boolean = true) {
        updateActiveSemester(context, reschedule) { it.copy(courses = newCourses) }
    }

    fun addOrUpdateCourse(context: Context, course: CourseItem) {
        updateActiveSemester(context) { sem ->
            val exists = sem.courses.any { it.id == course.id }
            val next = if (exists) {
                sem.courses.map { if (it.id == course.id) course else it }
            } else {
                sem.courses + course
            }
            sem.copy(courses = next)
        }
    }

    fun updateCourse(context: Context, updated: CourseItem) {
        addOrUpdateCourse(context, updated)
    }

    fun deleteCourse(context: Context, courseId: String) {
        updateActiveSemester(context) { sem ->
            sem.copy(courses = sem.courses.filterNot { it.id == courseId })
        }
    }

    fun markCourseSkippedThisWeek(context: Context, courseId: String) {
        updateActiveSemester(context) { sem ->
            val week = sem.currentWeek
            sem.copy(
                courses = sem.courses.map {
                    if (it.id == courseId) {
                        val nextSkipped = (it.skippedWeeks + week).toSet()
                        it.copy(skipWeekNumber = week, skippedWeeks = nextSkipped)
                    } else it
                }
            )
        }
    }

    fun updateCourseSkippedWeeks(context: Context, courseId: String, skippedWeeks: Set<Int>) {
        updateActiveSemester(context) { sem ->
            val clean = skippedWeeks.filter { it in 1..30 }.toSet()
            sem.copy(
                courses = sem.courses.map {
                    if (it.id == courseId) {
                        it.copy(
                            skipWeekNumber = clean.firstOrNull() ?: -1,
                            skippedWeeks = clean
                        )
                    } else it
                }
            )
        }
    }

    fun syncCurrentWeekFromStartDateIfEnabled(context: Context): Boolean {
        var changed = false
        synchronized(repoLock) {
            if (!_settings.value.autoAdvanceWeek) return@synchronized
            val curId = _activeSemesterId.value
            _semesters.value = _semesters.value.map { sem ->
                if (sem.id == curId) {
                    val calc = calculateWeekFromDate(sem.startDate)
                    if (calc != sem.currentWeek) {
                        changed = true
                        sem.copy(currentWeek = calc)
                    } else {
                        sem
                    }
                } else {
                    sem
                }
            }
            if (changed) {
                syncDerivedFlows()
                saveToDisk(context)
            }
        }
        if (changed) {
            ClassAlarmScheduler.rescheduleAll(context)
            TimetableWidgetProvider.requestUpdate(context)
        }
        return changed
    }

    fun updateUnscheduled(context: Context, list: List<UnscheduledCourse>) {
        updateActiveSemester(context, reschedule = false) { it.copy(unscheduledCourses = list) }
    }

    fun importIntoSemester(
        context: Context,
        result: ExcelImportResult,
        createNewSemesterName: String? = null
    ) {
        synchronized(repoLock) {
            if (!createNewSemesterName.isNullOrBlank()) {
                val created = SemesterData(
                    id = "sem_${UUID.randomUUID().toString().take(8)}",
                    name = createNewSemesterName.trim().ifBlank { "新学期" },
                    termCode = result.detectedSemesterName.orEmpty().trim(),
                    startDate = "2026-09-07",
                    currentWeek = calculateWeekFromDate("2026-09-07"),
                    slots = defaultPeriodSlots()
                )
                _semesters.value = _semesters.value + created
                _activeSemesterId.value = created.id
            }
            val curId = _activeSemesterId.value
            _semesters.value = _semesters.value.map { sem ->
                if (sem.id == curId) {
                    sem.copy(
                        termCode = result.detectedSemesterName ?: sem.termCode,
                        slots = if (result.detectedSlots.isNotEmpty()) result.detectedSlots else sem.slots,
                        courses = if (result.scheduledCourses.isNotEmpty()) result.scheduledCourses else sem.courses,
                        unscheduledCourses = if (result.unscheduledCourses.isNotEmpty()) result.unscheduledCourses else sem.unscheduledCourses
                    )
                } else {
                    sem
                }
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
        ClassAlarmScheduler.rescheduleAll(context)
        TimetableWidgetProvider.requestUpdate(context)
    }

    // ==================== 笔记与个人知识库 ====================
    fun allNotesWithSemester(): List<Pair<String, ClassNote>> = synchronized(repoLock) {
        _semesters.value.flatMap { sem ->
            sem.notes.map { note -> sem.name to note }
        }
    }

    fun addOrUpdateNote(context: Context, note: ClassNote) {
        updateActiveSemester(context, reschedule = false) { sem ->
            val exists = sem.notes.any { it.id == note.id }
            val next = if (exists) {
                sem.notes.map { if (it.id == note.id) note else it }
            } else {
                listOf(note) + sem.notes
            }
            sem.copy(notes = next)
        }
    }

    fun addOrUpdateNoteInSemester(context: Context, semesterName: String, note: ClassNote) {
        synchronized(repoLock) {
            val existingSemIdx = _semesters.value.indexOfFirst { sem -> sem.notes.any { it.id == note.id } }
            val targetIdx = if (existingSemIdx >= 0) {
                existingSemIdx
            } else {
                _semesters.value.indexOfFirst {
                    it.id == semesterName ||
                        it.name == semesterName ||
                        com.kejipad.app.storage.CourseStorageManager.sanitizeSegment(it.name, "默认学期") == semesterName
                }
            }
            if (targetIdx < 0) {
                addOrUpdateNote(context, note)
                return
            }
            _semesters.value = _semesters.value.mapIndexed { idx, sem ->
                if (idx == targetIdx) {
                    val exists = sem.notes.any { it.id == note.id }
                    val next = if (exists) {
                        sem.notes.map { if (it.id == note.id) note else it }
                    } else {
                        listOf(note) + sem.notes
                    }
                    sem.copy(notes = next)
                } else {
                    sem
                }
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    fun updateNoteAcrossSemesters(context: Context, note: ClassNote) {
        synchronized(repoLock) {
            var found = false
            _semesters.value = _semesters.value.map { sem ->
                if (sem.notes.any { it.id == note.id }) {
                    found = true
                    sem.copy(notes = sem.notes.map { if (it.id == note.id) note else it })
                } else {
                    sem
                }
            }
            if (!found) {
                addOrUpdateNote(context, note)
                return
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    fun updateCourseStudySessions(
        context: Context,
        semesterId: String,
        courseName: String,
        transform: (List<AiStudySession>) -> List<AiStudySession>
    ) {
        val cleanCourse = courseName.trim()
        if (cleanCourse.isBlank()) return
        synchronized(repoLock) {
            var changed = false
            _semesters.value = _semesters.value.map { sem ->
                if (sem.id == semesterId) {
                    changed = true
                    val prev = sem.courseStudySessions[cleanCourse].orEmpty()
                    val next = transform(prev)
                    val updatedMap = if (next.isEmpty()) {
                        sem.courseStudySessions - cleanCourse
                    } else {
                        sem.courseStudySessions + (cleanCourse to next)
                    }
                    sem.copy(courseStudySessions = updatedMap)
                } else {
                    sem
                }
            }
            if (!changed) return
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    fun deleteNote(context: Context, noteId: String) {
        deleteNoteAcrossSemesters(context, noteId)
    }

    /**
     * 软删除笔记：移入所属学期的回收站（暂不清理原始录音，方便随时一键恢复）。
     */
    fun deleteNoteAcrossSemesters(context: Context, noteId: String) {
        synchronized(repoLock) {
            _semesters.value = moveNoteToTrashPure(_semesters.value, noteId, System.currentTimeMillis())
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    fun allDeletedNotesWithSemester(): List<Pair<String, ClassNote>> {
        return _semesters.value.flatMap { sem ->
            sem.deletedNotes.map { sem.name to it }
        }.sortedByDescending { it.second.deletedAtMillis }
    }

    fun restoreNoteFromTrash(context: Context, noteId: String) {
        synchronized(repoLock) {
            _semesters.value = restoreNoteFromTrashPure(_semesters.value, noteId)
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    fun permanentlyDeleteNoteFromTrash(context: Context, noteId: String, deleteAudioToo: Boolean = false) {
        synchronized(repoLock) {
            if (deleteAudioToo) {
                _semesters.value.flatMap { it.deletedNotes }
                    .firstOrNull { it.id == noteId }
                    ?.audioPath
                    ?.takeIf { it.isNotBlank() }
                    ?.let { path -> runCatching { File(path).takeIf { it.exists() }?.delete() } }
            }
            _semesters.value = _semesters.value.map { sem ->
                sem.copy(deletedNotes = sem.deletedNotes.filterNot { it.id == noteId })
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    fun emptyRecycleBin(context: Context, deleteAudioToo: Boolean = false) {
        synchronized(repoLock) {
            if (deleteAudioToo) {
                _semesters.value.flatMap { it.deletedNotes }.forEach { n ->
                    n.audioPath.takeIf { it.isNotBlank() }?.let { path ->
                        runCatching { File(path).takeIf { it.exists() }?.delete() }
                    }
                }
            }
            _semesters.value = _semesters.value.map { sem -> sem.copy(deletedNotes = emptyList()) }
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    internal fun moveNoteToTrashPure(
        semesters: List<SemesterData>,
        noteId: String,
        nowMillis: Long
    ): List<SemesterData> {
        return semesters.map { sem ->
            val target = sem.notes.find { it.id == noteId } ?: return@map sem
            val trashed = target.copy(deletedAtMillis = nowMillis)
            sem.copy(
                notes = sem.notes.filterNot { it.id == noteId },
                deletedNotes = listOf(trashed) + sem.deletedNotes.filterNot { it.id == noteId }
            )
        }
    }

    internal fun restoreNoteFromTrashPure(
        semesters: List<SemesterData>,
        noteId: String
    ): List<SemesterData> {
        return semesters.map { sem ->
            val target = sem.deletedNotes.find { it.id == noteId } ?: return@map sem
            val restored = target.copy(deletedAtMillis = 0L)
            sem.copy(
                deletedNotes = sem.deletedNotes.filterNot { it.id == noteId },
                notes = listOf(restored) + sem.notes.filterNot { it.id == noteId }
            )
        }
    }

    fun detachNoteAudio(context: Context, noteId: String): Boolean = synchronized(repoLock) {
        var detached = false
        _semesters.value = _semesters.value.map { sem ->
            sem.copy(
                notes = sem.notes.map { n ->
                    if (n.id == noteId) {
                        if (n.audioPath.isNotBlank()) {
                            runCatching { File(n.audioPath).takeIf { it.exists() }?.delete() }
                        }
                        detached = true
                        n.copy(audioPath = "", sizeMb = "纯笔记(已释放录音)")
                    } else {
                        n
                    }
                }
            )
        }
        if (detached) {
            syncDerivedFlows()
            saveToDisk(context)
        }
        detached
    }

    fun detachNoteAudioByPath(context: Context, audioPath: String) {
        if (audioPath.isBlank()) return
        synchronized(repoLock) {
            var changed = false
            _semesters.value = _semesters.value.map { sem ->
                sem.copy(
                    notes = sem.notes.map { n ->
                        if (n.audioPath == audioPath) {
                            changed = true
                            n.copy(audioPath = "", sizeMb = "纯笔记(已释放录音)")
                        } else {
                            n
                        }
                    }
                )
            }
            if (changed) {
                syncDerivedFlows()
                saveToDisk(context)
            }
        }
    }

    fun exportKnowledgeBaseJson(): String = synchronized(repoLock) {
        val root = JSONObject().apply {
            put("app", "KeJiPad")
            put("exportedAt", System.currentTimeMillis())
            put("semesters", JSONArray().apply {
                _semesters.value.forEach { sem ->
                    put(JSONObject().apply {
                        put("semester", sem.name)
                        put("termCode", sem.termCode)
                        put("notesCount", sem.notes.size)
                        put("notes", JSONArray().apply {
                            sem.notes.forEach { put(noteToJson(it)) }
                        })
                    })
                }
            })
        }
        root.toString(2)
    }

    fun importKnowledgeBackup(context: Context, rawJson: String, overwriteConflicts: Boolean): Result<Int> {
        val mergedCount = synchronized(repoLock) {
            val res = KnowledgeBackupCodec.mergeBackup(rawJson, _semesters.value, overwriteConflicts)
            if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
            val (nextSemesters, count) = res.getOrThrow()
            _semesters.value = nextSemesters
            syncDerivedFlows()
            saveToDisk(context)
            count
        }
        return Result.success(mergedCount)
    }

    fun searchNoteIds(context: Context, query: String, semesterId: String? = null): Set<String> {
        val clean = query.trim()
        if (clean.isBlank()) return emptySet()
        val dbHits = getDbHelper(context)?.let { db ->
            runCatching { db.searchNoteIdsFts(clean, semesterId) }.getOrNull()
        }
        if (dbHits != null && dbHits.isNotEmpty()) return dbHits

        // 内存回退检索（含非 FTS 环境与单测兼容）
        return synchronized(repoLock) {
            val sems = if (semesterId != null) _semesters.value.filter { it.id == semesterId } else _semesters.value
            sems.flatMap { it.notes }
                .filter { n ->
                    n.courseName.contains(clean, ignoreCase = true) ||
                        n.title.contains(clean, ignoreCase = true) ||
                        n.summaryMarkdown.contains(clean, ignoreCase = true) ||
                        n.lectureRecordMarkdown.contains(clean, ignoreCase = true) ||
                        n.transcript.any { it.text.contains(clean, ignoreCase = true) }
                }
                .map { it.id }
                .toSet()
        }
    }

    fun upsertPendingJob(context: Context, job: PendingTranscriptionJob) {
        synchronized(repoLock) {
            val filtered = _pendingJobs.value.filterNot { it.noteId == job.noteId }
            _pendingJobs.value = filtered + job
            saveToDisk(context)
        }
    }

    fun getPendingJob(noteId: String): PendingTranscriptionJob? = synchronized(repoLock) {
        _pendingJobs.value.find { it.noteId == noteId }
    }

    fun removePendingJob(context: Context, noteId: String) {
        synchronized(repoLock) {
            val next = _pendingJobs.value.filterNot { it.noteId == noteId }
            if (next.size != _pendingJobs.value.size) {
                _pendingJobs.value = next
                saveToDisk(context)
            }
        }
    }

    fun updateNoteAudioPath(
        context: Context,
        oldPath: String,
        newPath: String,
        newCourseName: String? = null
    ) {
        synchronized(repoLock) {
            val cleanNewCourse = newCourseName?.trim()?.takeIf { it.isNotBlank() }
            _semesters.value = _semesters.value.map { sem ->
                sem.copy(
                    notes = sem.notes.map { n ->
                        if (n.audioPath == oldPath) {
                            val updatedCourse = cleanNewCourse ?: n.courseName
                            val updatedTitle = if (cleanNewCourse != null && cleanNewCourse != n.courseName && n.title.contains(n.courseName)) {
                                n.title.replace(n.courseName, cleanNewCourse)
                            } else {
                                n.title
                            }
                            n.copy(
                                audioPath = newPath,
                                courseName = updatedCourse,
                                title = updatedTitle
                            )
                        } else n
                    }
                )
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
    }

    fun updateSettings(context: Context, newSettings: AppSettings, reschedule: Boolean = true) {
        synchronized(repoLock) {
            _settings.value = newSettings
            val curId = _activeSemesterId.value
            _semesters.value = _semesters.value.map {
                if (it.id == curId) it.copy(currentWeek = newSettings.currentWeek, startDate = newSettings.semesterStartDate)
                else it
            }
            syncDerivedFlows()
            saveToDisk(context)
        }
        if (reschedule) {
            ClassAlarmScheduler.rescheduleAll(context)
            TimetableWidgetProvider.requestUpdate(context)
        }
    }

    fun updateSlots(context: Context, newSlots: List<PeriodSlot>) {
        updateActiveSemester(context) { it.copy(slots = newSlots) }
    }

    fun restoreSampleData(context: Context) {
        synchronized(repoLock) {
            val currentSettings = _settings.value
            seedSampleData()
            _settings.value = currentSettings.copy(
                currentWeek = _activeSemester.value.currentWeek,
                semesterStartDate = _activeSemester.value.startDate
            )
            saveToDisk(context)
        }
        ClassAlarmScheduler.rescheduleAll(context)
        TimetableWidgetProvider.requestUpdate(context)
    }

    fun clearAllCoursesAndNotes(context: Context) {
        updateActiveSemester(context) { sem ->
            sem.copy(courses = emptyList(), unscheduledCourses = emptyList(), notes = emptyList())
        }
    }

    // ==================== JSON / SQLite 序列化 & 旧版迁移 ====================
    private fun saveToDisk(context: Context) {
        synchronized(repoLock) {
            val settingsJson = settingsToJson(_settings.value).toString()
            val jobsJson = pendingJobsToJson(_pendingJobs.value).toString()
            runCatching {
                getDbHelper(context)?.saveSnapshot(
                    activeSemesterId = _activeSemesterId.value,
                    settingsJson = settingsJson,
                    semesters = _semesters.value,
                    semesterJsonSerializer = { sem -> semesterToJson(sem, includeNotes = false).toString() },
                    noteJsonSerializer = { note -> noteToJson(note).toString() },
                    pendingJobsJson = jobsJson
                )
            }
            val root = buildRootJson()
            saveJsonAtomically(context.filesDir, FILE_NAME, root.toString())
        }
    }

    private fun buildRootJson(): JSONObject = JSONObject().apply {
        put("version", 3)
        put("activeSemesterId", _activeSemesterId.value)
        put("settings", settingsToJson(_settings.value))
        put("pendingJobs", pendingJobsToJson(_pendingJobs.value))
        put("semesters", JSONArray().apply {
            _semesters.value.forEach { put(semesterToJson(it)) }
        })
    }

    internal fun persistDirectorySnapshotForTest(
        dir: File,
        settings: AppSettings,
        semesters: List<SemesterData>
    ) {
        synchronized(repoLock) {
            _settings.value = settings
            _semesters.value = semesters
            if (semesters.isNotEmpty()) {
                _activeSemesterId.value = semesters.first().id
            }
            syncDerivedFlows()
            saveJsonAtomically(dir, FILE_NAME, buildRootJson().toString(2))
        }
    }

    internal fun resetForTest() {
        synchronized(repoLock) {
            _settings.value = AppSettings()
            _pendingJobs.value = emptyList()
            _semesters.value = emptyList()
            _activeSemesterId.value = ""
            _notes.value = emptyList()
            _courses.value = emptyList()
            _unscheduled.value = emptyList()
        }
    }

    private fun loadFromJson(raw: String) {
        val root = JSONObject(raw)
        root.optJSONObject("settings")?.let { _settings.value = jsonToSettings(it) }
        root.optJSONArray("pendingJobs")?.let { _pendingJobs.value = jsonToPendingJobs(it) }

        val semArr = root.optJSONArray("semesters")
        if (semArr != null && semArr.length() > 0) {
            val loaded = (0 until semArr.length()).map { jsonToSemester(semArr.getJSONObject(it)) }
            _semesters.value = loaded
            _activeSemesterId.value = root.optString("activeSemesterId", loaded.first().id)
            syncDerivedFlows()
            return
        }

        // 兼容迁移 v1 单学期结构
        val slots = root.optJSONArray("slots")?.let { arr ->
            (0 until arr.length()).map { jsonToSlot(arr.getJSONObject(it)) }
        }?.ifEmpty { defaultPeriodSlots() } ?: defaultPeriodSlots()

        val courses = root.optJSONArray("courses")?.let { arr ->
            (0 until arr.length()).map { jsonToCourse(arr.getJSONObject(it)) }
        } ?: emptyList()

        val unscheduled = root.optJSONArray("unscheduled")?.let { arr ->
            (0 until arr.length()).map { jsonToUnscheduled(arr.getJSONObject(it)) }
        } ?: emptyList()

        val notes = root.optJSONArray("notes")?.let { arr ->
            (0 until arr.length()).map { jsonToNote(arr.getJSONObject(it)) }
        } ?: emptyList()

        val migrated = SemesterData(
            id = "sem_default",
            name = "大三上",
            termCode = "2026-2027-1",
            startDate = _settings.value.semesterStartDate,
            currentWeek = _settings.value.currentWeek,
            slots = slots,
            courses = courses,
            unscheduledCourses = unscheduled,
            notes = notes
        )
        _semesters.value = listOf(migrated)
        _activeSemesterId.value = migrated.id
        syncDerivedFlows()
    }

    /**
     * 首次初始化为纯净空白结构：不包含任何个人学校、教师、课表或课堂笔记，确保分享 APK 时零隐私泄露。
     */
    private fun seedSampleData() {
        val sem1 = SemesterData(
            id = "sem_2026_1",
            name = "当前学期 (2026-2027-1)",
            termCode = "2026-2027-1",
            startDate = "2026-09-07",
            currentWeek = 1,
            slots = defaultPeriodSlots(),
            courses = emptyList(),
            unscheduledCourses = emptyList(),
            notes = emptyList(),
            deletedNotes = emptyList()
        )
        _semesters.value = listOf(sem1)
        _activeSemesterId.value = sem1.id
        syncDerivedFlows()
    }

    private fun createDefaultSemester() = SemesterData(
        id = "sem_default",
        name = "当前学期",
        termCode = "2026-2027-1",
        slots = defaultPeriodSlots()
    )

    fun defaultPeriodSlots(): List<PeriodSlot> = listOf(
        PeriodSlot("1", "第 1 节", "07:40", "08:25"),
        PeriodSlot("2", "第 2 节", "08:35", "09:20"),
        PeriodSlot("3", "第 3 节", "09:45", "10:30"),
        PeriodSlot("4", "第 4 节", "10:40", "11:25"),
        PeriodSlot("5", "第 5 节", "14:30", "15:15"),
        PeriodSlot("6", "第 6 节", "15:25", "16:10"),
        PeriodSlot("7", "第 7 节", "16:35", "17:20"),
        PeriodSlot("8", "第 8 节", "17:30", "18:15"),
        PeriodSlot("9", "第 9 节", "19:20", "20:05"),
        PeriodSlot("10", "第 10 节", "20:15", "21:00"),
        PeriodSlot("11", "第 11 节", "21:10", "21:55")
    )

    private fun semesterToJson(s: SemesterData, includeNotes: Boolean = true) = JSONObject().apply {
        put("id", s.id)
        put("name", s.name)
        put("termCode", s.termCode)
        put("startDate", s.startDate)
        put("currentWeek", s.currentWeek)
        put("slots", JSONArray().apply { s.slots.forEach { put(slotToJson(it)) } })
        put("courses", JSONArray().apply { s.courses.forEach { put(courseToJson(it)) } })
        put("unscheduled", JSONArray().apply { s.unscheduledCourses.forEach { put(unscheduledToJson(it)) } })
        if (s.courseStudySessions.isNotEmpty()) {
            put("courseStudySessions", JSONObject().apply {
                s.courseStudySessions.forEach { (courseKey, sessList) ->
                    if (courseKey.isNotBlank() && sessList.isNotEmpty()) {
                        put(courseKey, JSONArray().apply {
                            sessList.forEach { put(studySessionToJson(it)) }
                        })
                    }
                }
            })
        }
        if (includeNotes) {
            put("notes", JSONArray().apply { s.notes.forEach { put(noteToJson(it)) } })
            put("deletedNotes", JSONArray().apply { s.deletedNotes.forEach { put(noteToJson(it)) } })
        }
    }

    private fun jsonToSemester(o: JSONObject): SemesterData {
        val rawSlots = o.optJSONArray("slots")?.let { arr ->
            (0 until arr.length()).map { jsonToSlot(arr.getJSONObject(it)) }
        } ?: emptyList()
        val slots = if (rawSlots.size < 8) defaultPeriodSlots() else rawSlots
        val courses = o.optJSONArray("courses")?.let { arr ->
            (0 until arr.length()).map { jsonToCourse(arr.getJSONObject(it)) }
        } ?: emptyList()
        val unscheduled = o.optJSONArray("unscheduled")?.let { arr ->
            (0 until arr.length()).map { jsonToUnscheduled(arr.getJSONObject(it)) }
        } ?: emptyList()
        val notes = o.optJSONArray("notes")?.let { arr ->
            (0 until arr.length()).map { jsonToNote(arr.getJSONObject(it)) }
        } ?: emptyList()
        val deletedNotes = o.optJSONArray("deletedNotes")?.let { arr ->
            (0 until arr.length()).map { jsonToNote(arr.getJSONObject(it)) }
        } ?: emptyList()
        val courseStudyObj = o.optJSONObject("courseStudySessions")
        val courseStudySessions = buildMap {
            if (courseStudyObj != null) {
                val keys = courseStudyObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next().trim()
                    val arr = courseStudyObj.optJSONArray(key) ?: continue
                    val list = (0 until arr.length()).mapNotNull { idx ->
                        arr.optJSONObject(idx)?.let(::jsonToStudySession)
                    }
                    if (key.isNotBlank() && list.isNotEmpty()) {
                        put(key, list)
                    }
                }
            }
        }
        return SemesterData(
            id = o.optString("id", UUID.randomUUID().toString().take(8)),
            name = o.optString("name", "默认学期"),
            termCode = o.optString("termCode", ""),
            startDate = o.optString("startDate", "2026-09-07"),
            currentWeek = o.optInt("currentWeek", 13),
            slots = slots,
            courses = courses,
            unscheduledCourses = unscheduled,
            notes = notes,
            deletedNotes = deletedNotes,
            courseStudySessions = courseStudySessions
        )
    }

    private fun settingsToJson(s: AppSettings) = JSONObject().apply {
        put("llmProvider", s.llmProvider)
        put("deepseekBaseUrl", s.deepseekBaseUrl)
        put("deepseekApiKey", s.deepseekApiKey)
        put("deepseekModel", s.deepseekModel)
        put("visionModel", s.visionModel)
        put("visionBaseUrl", s.visionBaseUrl)
        put("visionApiKey", s.visionApiKey)
        put("tavilyApiKey", s.tavilyApiKey)
        put("summaryPrompt", s.summaryPrompt)
        put("asrProvider", s.asrProvider)
        put("asrEngineMode", s.asrEngineMode)
        put("asrBaseUrl", s.asrBaseUrl)
        put("asrApiKey", s.asrApiKey)
        put("asrAppId", s.asrAppId)
        put("asrApiSecret", s.asrApiSecret)
        put("asrModel", s.asrModel)
        put("liveAsrMode", s.liveAsrMode)
        put("liveAsrModel", s.liveAsrModel)
        put("localAsrModelDir", s.localAsrModelDir)
        put("lastEduUrl", s.lastEduUrl)
        put("liveTranscriptEnabled", s.liveTranscriptEnabled)
        put("liveChunkSeconds", s.liveChunkSeconds)
        put("leadMinutes", s.leadMinutes)
        put("alertCountdownSec", s.alertCountdownSec)
        put("semesterStartDate", s.semesterStartDate)
        put("currentWeek", s.currentWeek)
        put("holidayDates", JSONArray().apply { s.holidayDates.sorted().forEach { put(it) } })
        put("mergeConsecutiveClasses", s.mergeConsecutiveClasses)
        put("autoAdvanceWeek", s.autoAdvanceWeek)
        put("autoResumeBreakEnabled", s.autoResumeBreakEnabled)
        put("autoResumeVibrate", s.autoResumeVibrate)
        put("recordingAudioSource", s.recordingAudioSource)
        put("audioEnhanceEnabled", s.audioEnhanceEnabled)
        put("audioBitrateKbps", s.audioBitrateKbps)
        put("uiThemeMode", s.uiThemeMode)
        put("noteHighlightColorHex", s.noteHighlightColorHex)
        put("remoteCameraMode", s.remoteCameraMode)
        put("remoteCameraHost", s.remoteCameraHost)
        put("remoteCameraPort", s.remoteCameraPort)
        put("remoteCameraPin", s.remoteCameraPin)
        put("remoteCameraDeviceName", s.remoteCameraDeviceName)
        put("remoteCameraBtAddress", s.remoteCameraBtAddress)
        put("remoteCameraBtName", s.remoteCameraBtName)
        put("companionPrompt", s.companionPrompt)
        put("floatingPrompt", s.floatingPrompt)
        put("promptCatalogVersion", s.promptCatalogVersion)
        put("enableChartDsl", s.enableChartDsl)
        put("enableMindmapDsl", s.enableMindmapDsl)
        put("activePromptPresetId", s.activePromptPresetId)
        put("customPromptPresets", JSONArray().apply {
            s.customPromptPresets.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("summaryPrompt", p.summaryPrompt)
                    put("companionPrompt", p.companionPrompt)
                    put("floatingPrompt", p.floatingPrompt)
                })
            }
        })
        put("trustedEduHosts", JSONArray().apply { s.trustedEduHosts.sorted().forEach { put(it) } })
        put("savedModelProfiles", JSONArray().apply {
            s.savedModelProfiles.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("targetType", p.targetType)
                    put("baseUrl", p.baseUrl)
                    put("apiKey", p.apiKey)
                    put("model", p.model)
                    put("appId", p.appId)
                    put("apiSecret", p.apiSecret)
                    put("liveAsrMode", p.liveAsrMode)
                    put("liveAsrModel", p.liveAsrModel)
                })
            }
        })
    }

    private fun jsonToSettings(o: JSONObject): AppSettings {
        val rawEduUrl = o.optString("lastEduUrl", "").trim()
        val migratedEduUrl = if (rawEduUrl.contains("jwgl.hainanu.edu.cn", ignoreCase = true)) {
            ""
        } else {
            rawEduUrl
        }
        val rawChunkSec = o.optInt("liveChunkSeconds", 60)
        val migratedChunkSec = if (rawChunkSec <= 15) 60 else rawChunkSec.coerceIn(20, 180)
        val rawPrompt = o.optString("summaryPrompt", PromptDefaults.DEFAULT_SUMMARY_PROMPT)
        val rawCatalogVersion = o.optInt("promptCatalogVersion", 1)
        val holidayArr = o.optJSONArray("holidayDates")
        val holidays = if (holidayArr != null) {
            (0 until holidayArr.length()).mapNotNull { holidayArr.optString(it).takeIf { d -> d.isNotBlank() } }.toSet()
        } else emptySet()
        val hostArr = o.optJSONArray("trustedEduHosts")
        val trustedHosts = if (hostArr != null) {
            (0 until hostArr.length()).mapNotNull { hostArr.optString(it).takeIf { h -> h.isNotBlank() } }.toSet()
        } else emptySet()
        val profileArr = o.optJSONArray("savedModelProfiles")
        val savedProfiles = if (profileArr != null) {
            (0 until profileArr.length()).mapNotNull { idx ->
                val p = profileArr.optJSONObject(idx) ?: return@mapNotNull null
                val name = p.optString("name").trim()
                if (name.isBlank()) return@mapNotNull null
                SavedModelProfile(
                    id = p.optString("id", UUID.randomUUID().toString().take(8)),
                    name = name,
                    targetType = p.optString("targetType", "llm"),
                    baseUrl = p.optString("baseUrl"),
                    apiKey = p.optString("apiKey"),
                    model = p.optString("model"),
                    appId = p.optString("appId"),
                    apiSecret = p.optString("apiSecret"),
                    liveAsrMode = p.optString("liveAsrMode", "dashscope_ws"),
                    liveAsrModel = p.optString("liveAsrModel", "paraformer-realtime-v2")
                )
            }
        } else emptyList()
        val presetArr = o.optJSONArray("customPromptPresets")
        val customPresets = if (presetArr != null) {
            (0 until presetArr.length()).mapNotNull { idx ->
                val p = presetArr.optJSONObject(idx) ?: return@mapNotNull null
                val name = p.optString("name").trim()
                if (name.isBlank()) return@mapNotNull null
                PromptPreset(
                    id = p.optString("id", "pp_${UUID.randomUUID().toString().take(8)}"),
                    name = name,
                    summaryPrompt = p.optString("summaryPrompt", PromptDefaults.DEFAULT_SUMMARY_PROMPT)
                        .ifBlank { PromptDefaults.DEFAULT_SUMMARY_PROMPT },
                    companionPrompt = p.optString("companionPrompt", PromptDefaults.DEFAULT_COMPANION_PROMPT)
                        .ifBlank { PromptDefaults.DEFAULT_COMPANION_PROMPT },
                    floatingPrompt = p.optString("floatingPrompt", PromptDefaults.DEFAULT_FLOATING_PROMPT)
                        .ifBlank { PromptDefaults.DEFAULT_FLOATING_PROMPT },
                    builtIn = false
                )
            }
        } else emptyList()
        val loaded = AppSettings(
            llmProvider = o.optString("llmProvider", "deepseek"),
            deepseekBaseUrl = o.optString("deepseekBaseUrl", "https://api.deepseek.com/v1"),
            deepseekApiKey = o.optString("deepseekApiKey", ""),
            deepseekModel = o.optString("deepseekModel", "deepseek-flash").ifBlank { "deepseek-flash" },
            visionModel = o.optString("visionModel", ""),
            visionBaseUrl = o.optString("visionBaseUrl", ""),
            visionApiKey = o.optString("visionApiKey", ""),
            tavilyApiKey = o.optString("tavilyApiKey", ""),
            summaryPrompt = rawPrompt,
            companionPrompt = o.optString("companionPrompt", PromptDefaults.DEFAULT_COMPANION_PROMPT),
            floatingPrompt = o.optString("floatingPrompt", PromptDefaults.DEFAULT_FLOATING_PROMPT),
            promptCatalogVersion = rawCatalogVersion,
            enableChartDsl = o.optBoolean("enableChartDsl", true),
            enableMindmapDsl = o.optBoolean("enableMindmapDsl", false),
            activePromptPresetId = o.optString("activePromptPresetId", "default").ifBlank { "default" },
            customPromptPresets = customPresets,
            asrProvider = o.optString("asrProvider", "aliyun_bailian"),
            asrEngineMode = o.optString("asrEngineMode", "cloud_openai"),
            asrBaseUrl = o.optString("asrBaseUrl", "https://dashscope.aliyuncs.com/compatible-mode/v1"),
            asrApiKey = o.optString("asrApiKey", ""),
            asrAppId = o.optString("asrAppId", ""),
            asrApiSecret = o.optString("asrApiSecret", ""),
            asrModel = o.optString("asrModel", "qwen3-asr-flash"),
            liveAsrMode = o.optString("liveAsrMode", "dashscope_ws"),
            liveAsrModel = o.optString("liveAsrModel", "paraformer-realtime-v2"),
            localAsrModelDir = o.optString("localAsrModelDir", ""),
            lastEduUrl = migratedEduUrl,
            liveTranscriptEnabled = o.optBoolean("liveTranscriptEnabled", true),
            liveChunkSeconds = migratedChunkSec,
            leadMinutes = o.optInt("leadMinutes", 3),
            alertCountdownSec = o.optInt("alertCountdownSec", 10),
            semesterStartDate = o.optString("semesterStartDate", "2026-09-07"),
            currentWeek = o.optInt("currentWeek", 13),
            holidayDates = holidays,
            mergeConsecutiveClasses = o.optBoolean("mergeConsecutiveClasses", true),
            autoAdvanceWeek = o.optBoolean("autoAdvanceWeek", true),
            autoResumeBreakEnabled = o.optBoolean("autoResumeBreakEnabled", true),
            autoResumeVibrate = o.optBoolean("autoResumeVibrate", true),
            trustedEduHosts = trustedHosts,
            savedModelProfiles = savedProfiles,
            recordingAudioSource = o.optString("recordingAudioSource", "classroom_far")
                .takeIf { it in setOf("classroom_far", "voice_recognition", "unprocessed") }
                ?: "classroom_far",
            audioEnhanceEnabled = o.optBoolean("audioEnhanceEnabled", true),
            audioBitrateKbps = o.optInt("audioBitrateKbps", 64).coerceIn(32, 128),
            uiThemeMode = o.optString("uiThemeMode", "system")
                .takeIf { it in setOf("system", "light", "warm", "dark") }
                ?: "system",
            noteHighlightColorHex = o.optString("noteHighlightColorHex", ""),
            remoteCameraMode = o.optString("remoteCameraMode", "")
                .takeIf { it in setOf("wifi", "bluetooth") }
                ?: if (o.optString("remoteCameraHost", "").isBlank() && o.optString("remoteCameraBtAddress", "").isNotBlank()) "bluetooth" else "wifi",
            remoteCameraHost = o.optString("remoteCameraHost", ""),
            remoteCameraPort = o.optInt("remoteCameraPort", 37891).takeIf { it in 1..65535 } ?: 37891,
            remoteCameraPin = o.optString("remoteCameraPin", ""),
            remoteCameraDeviceName = o.optString("remoteCameraDeviceName", ""),
            remoteCameraBtAddress = o.optString("remoteCameraBtAddress", ""),
            remoteCameraBtName = o.optString("remoteCameraBtName", "")
        )
        return PromptDefaults.migratePromptSettingsToV2(loaded)
    }

    private fun slotToJson(p: PeriodSlot) = JSONObject().apply {
        put("id", p.id); put("label", p.label); put("startTime", p.startTime); put("endTime", p.endTime)
    }

    private fun jsonToSlot(o: JSONObject) = PeriodSlot(
        id = o.optString("id"), label = o.optString("label"),
        startTime = o.optString("startTime"), endTime = o.optString("endTime")
    )

    private fun courseToJson(c: CourseItem) = JSONObject().apply {
        put("id", c.id); put("name", c.name); put("teacher", c.teacher); put("room", c.room)
        put("dayOfWeek", c.dayOfWeek); put("slotId", c.slotId)
        put("startNode", c.startNode); put("step", c.step)
        put("startTime", c.startTime); put("endTime", c.endTime)
        put("weeksText", c.weeksText); put("startWeek", c.startWeek)
        put("endWeek", c.endWeek); put("weekType", c.weekType.name); put("spanSlots", c.spanSlots)
        put("activeWeeks", JSONArray().apply { c.activeWeeks.sorted().forEach { put(it) } })
        put("colorIndex", c.colorIndex); put("autoRecord", c.autoRecord)
        put("skipWeekNumber", c.skipWeekNumber)
        put("skippedWeeks", JSONArray().apply { c.skippedWeeks.sorted().forEach { put(it) } })
        put("keywords", c.keywords)
    }

    private fun jsonToCourse(o: JSONObject): CourseItem {
        val awArr = o.optJSONArray("activeWeeks")
        val aw = if (awArr != null) {
            (0 until awArr.length()).map { awArr.getInt(it) }.toSet()
        } else emptySet()
        val swArr = o.optJSONArray("skippedWeeks")
        val legacySkip = o.optInt("skipWeekNumber", -1)
        val skippedWeeks = buildSet {
            if (swArr != null) {
                for (idx in 0 until swArr.length()) add(swArr.getInt(idx))
            }
            if (legacySkip > 0) add(legacySkip)
        }
        val slotId = o.optString("slotId", "1")
        val spanSlots = o.optInt("spanSlots", 1)
        val slotNums = Regex("\\d+").findAll(slotId).mapNotNull { it.value.toIntOrNull() }.toList()
        val fallbackStart = slotNums.firstOrNull() ?: 1
        val fallbackStep = if (slotNums.size >= 2) {
            (slotNums.last() - slotNums.first() + 1) * spanSlots
        } else {
            2 * spanSlots
        }.coerceIn(1, 11)
        val startNode = o.optInt("startNode", fallbackStart).coerceIn(1, 11)
        val step = o.optInt("step", fallbackStep).coerceIn(1, 11)
        return CourseItem(
            id = o.optString("id", UUID.randomUUID().toString().take(8)),
            name = o.optString("name"),
            teacher = o.optString("teacher"),
            room = o.optString("room"),
            dayOfWeek = o.optInt("dayOfWeek", 0),
            slotId = slotId,
            startNode = startNode,
            step = step,
            startTime = o.optString("startTime", "07:40"),
            endTime = o.optString("endTime", "09:20"),
            weeksText = o.optString("weeksText", "1-16周"),
            startWeek = o.optInt("startWeek", 1),
            endWeek = o.optInt("endWeek", 16),
            weekType = runCatching { WeekType.valueOf(o.optString("weekType", "ALL")) }.getOrDefault(WeekType.ALL),
            activeWeeks = aw,
            spanSlots = spanSlots,
            colorIndex = o.optInt("colorIndex", 0),
            autoRecord = o.optBoolean("autoRecord", true),
            skipWeekNumber = legacySkip,
            skippedWeeks = skippedWeeks,
            keywords = o.optString("keywords", "")
        )
    }

    private fun unscheduledToJson(u: UnscheduledCourse) = JSONObject().apply {
        put("id", u.id); put("code", u.code); put("name", u.name)
        put("teacher", u.teacher); put("className", u.className); put("groupInfo", u.groupInfo)
    }

    private fun jsonToUnscheduled(o: JSONObject) = UnscheduledCourse(
        id = o.optString("id"), code = o.optString("code"), name = o.optString("name"),
        teacher = o.optString("teacher"), className = o.optString("className"), groupInfo = o.optString("groupInfo")
    )

    private fun qaEntryToJson(qa: InClassQaEntry) = JSONObject().apply {
        put("id", qa.id)
        put("timeSec", qa.timeSec)
        put("question", qa.question)
        if (qa.wireUserPrompt.isNotBlank()) put("wireUserPrompt", qa.wireUserPrompt)
        if (qa.fromFloatingCompact) put("fromFloatingCompact", true)
        put("isQuickTeacherQuestion", qa.isQuickTeacherQuestion)
        put("usedContext", qa.usedContext)
        put("usedWebSearch", qa.usedWebSearch)
        put("usedThinking", qa.usedThinking)
        put("statusLine", qa.statusLine)
        if (qa.reasoningMarkdown.isNotBlank()) put("reasoningMarkdown", qa.reasoningMarkdown)
        put("answerMarkdown", qa.answerMarkdown)
        put("citations", JSONArray().apply {
            qa.citations.forEach { c ->
                put(JSONObject().apply { put("title", c.title); put("url", c.url) })
            }
        })
        qa.serverToolCallsJson?.let { put("serverToolCallsJson", it) }
        if (qa.promptTokens > 0) put("promptTokens", qa.promptTokens)
        if (qa.cacheHitTokens > 0) put("cacheHitTokens", qa.cacheHitTokens)
        if (qa.completionTokens > 0) put("completionTokens", qa.completionTokens)
    }

    private fun jsonToQaEntry(q: JSONObject): InClassQaEntry? {
        val qText = q.optString("question")
        if (qText.isBlank()) return null
        val citArr = q.optJSONArray("citations") ?: JSONArray()
        val citations = (0 until citArr.length()).mapNotNull { ci ->
            val co = citArr.optJSONObject(ci) ?: return@mapNotNull null
            val url = co.optString("url")
            if (url.isBlank()) null else InClassWebCitation(co.optString("title", url), url)
        }
        return InClassQaEntry(
            id = q.optString("id", UUID.randomUUID().toString().take(8)),
            timeSec = q.optInt("timeSec"),
            question = qText,
            wireUserPrompt = q.optString("wireUserPrompt"),
            fromFloatingCompact = q.optBoolean("fromFloatingCompact", false),
            isQuickTeacherQuestion = q.optBoolean("isQuickTeacherQuestion", false),
            usedContext = q.optBoolean("usedContext", true),
            usedWebSearch = q.optBoolean("usedWebSearch", true),
            usedThinking = q.optBoolean("usedThinking", false),
            statusLine = q.optString("statusLine", "已保存"),
            reasoningMarkdown = q.optString("reasoningMarkdown"),
            answerMarkdown = q.optString("answerMarkdown"),
            citations = citations,
            serverToolCallsJson = q.optString("serverToolCallsJson").takeIf { it.isNotBlank() && it != "null" },
            promptTokens = q.optInt("promptTokens", 0),
            cacheHitTokens = q.optInt("cacheHitTokens", 0),
            completionTokens = q.optInt("completionTokens", 0),
            isStreaming = false
        )
    }

    private fun studySessionToJson(s: AiStudySession) = JSONObject().apply {
        put("id", s.id)
        put("title", s.title)
        put("createdAtText", s.createdAtText)
        put("turns", JSONArray().apply {
            s.turns.forEach { qa -> put(qaEntryToJson(qa)) }
        })
    }

    private fun jsonToStudySession(so: JSONObject): AiStudySession? {
        val turnsArr = so.optJSONArray("turns") ?: JSONArray()
        val turns = (0 until turnsArr.length()).mapNotNull { ti ->
            turnsArr.optJSONObject(ti)?.let(::jsonToQaEntry)
        }
        if (turns.isEmpty()) return null
        return AiStudySession(
            id = so.optString("id", UUID.randomUUID().toString().take(8)),
            title = so.optString("title", turns.first().question.take(24)).ifBlank { "陪学记录" },
            createdAtText = so.optString("createdAtText", ""),
            turns = turns
        )
    }

    private fun noteToJson(n: ClassNote) = JSONObject().apply {
        put("id", n.id); put("courseName", n.courseName); put("title", n.title)
        put("createdAtText", n.createdAtText); put("room", n.room); put("audioPath", n.audioPath)
        put("durationSec", n.durationSec); put("sizeMb", n.sizeMb); put("status", n.status)
        put("metricsText", n.metricsText); put("summaryMarkdown", n.summaryMarkdown)
        if (n.lectureRecordMarkdown.isNotBlank()) put("lectureRecordMarkdown", n.lectureRecordMarkdown)
        put("anchors", JSONArray().apply {
            n.anchors.forEach { a -> put(JSONObject().apply { put("timeSec", a.timeSec); put("label", a.label) }) }
        })
        put("transcript", JSONArray().apply {
            n.transcript.forEach { t -> put(JSONObject().apply { put("timeSec", t.timeSec); put("text", t.text) }) }
        })
        put("aiQaRecords", JSONArray().apply {
            n.aiQaRecords.forEach { qa -> put(qaEntryToJson(qa)) }
        })
        put("aiStudySessions", JSONArray().apply {
            n.aiStudySessions.forEach { s -> put(studySessionToJson(s)) }
        })
        if (n.attachments.isNotEmpty()) {
            put("attachments", JSONArray().apply {
                n.attachments.forEach { att ->
                    put(JSONObject().apply {
                        put("id", att.id)
                        put("timeSec", att.timeSec)
                        put("imagePath", att.imagePath)
                        put("caption", att.caption)
                        put("createdAtText", att.createdAtText)
                        if (att.wallTakenMillis > 0L) put("wallTakenMillis", att.wallTakenMillis)
                        if (att.capturedDuringPause) put("capturedDuringPause", true)
                        if (att.visionAnalysis.isNotBlank()) put("visionAnalysis", att.visionAnalysis)
                        if (att.timeSourceTag.isNotBlank()) put("timeSourceTag", att.timeSourceTag)
                    })
                }
            })
        }
        if (n.recordedSpans.isNotEmpty()) {
            put("recordedSpans", JSONArray().apply {
                n.recordedSpans.forEach { sp ->
                    put(JSONObject().apply {
                        put("wallStartMs", sp.wallStartMs)
                        put("wallEndMs", sp.wallEndMs)
                        put("audioStartSec", sp.audioStartSec)
                        put("audioEndSec", sp.audioEndSec)
                    })
                }
            })
        }
        if (n.deletedAtMillis > 0L) put("deletedAtMillis", n.deletedAtMillis)
    }

    internal fun jsonToNote(o: JSONObject): ClassNote {
        val anchorsArr = o.optJSONArray("anchors") ?: JSONArray()
        val anchors = (0 until anchorsArr.length()).map {
            val a = anchorsArr.getJSONObject(it)
            BookmarkAnchor(a.optInt("timeSec"), a.optString("label"))
        }
        val transArr = o.optJSONArray("transcript") ?: JSONArray()
        val trans = (0 until transArr.length()).map {
            val t = transArr.getJSONObject(it)
            TranscriptSegment(t.optInt("timeSec"), t.optString("text"))
        }
        val qaArr = o.optJSONArray("aiQaRecords") ?: JSONArray()
        val qaRecords = (0 until qaArr.length()).mapNotNull { idx ->
            qaArr.optJSONObject(idx)?.let(::jsonToQaEntry)
        }
        val sessArr = o.optJSONArray("aiStudySessions") ?: JSONArray()
        val sessions = (0 until sessArr.length()).mapNotNull { idx ->
            sessArr.optJSONObject(idx)?.let(::jsonToStudySession)
        }
        val attArr = o.optJSONArray("attachments") ?: JSONArray()
        val attachments = (0 until attArr.length()).mapNotNull { idx ->
            val ao = attArr.optJSONObject(idx) ?: return@mapNotNull null
            val path = ao.optString("imagePath").trim()
            if (path.isBlank()) return@mapNotNull null
            SlideAttachment(
                id = ao.optString("id", UUID.randomUUID().toString().take(8)),
                timeSec = ao.optInt("timeSec", 0),
                imagePath = path,
                caption = ao.optString("caption", ""),
                createdAtText = ao.optString("createdAtText", ""),
                wallTakenMillis = ao.optLong("wallTakenMillis", 0L),
                capturedDuringPause = ao.optBoolean("capturedDuringPause", false),
                visionAnalysis = ao.optString("visionAnalysis", ""),
                timeSourceTag = ao.optString("timeSourceTag", "")
            )
        }
        val spansArr = o.optJSONArray("recordedSpans") ?: JSONArray()
        val recordedSpans = (0 until spansArr.length()).mapNotNull { idx ->
            val so = spansArr.optJSONObject(idx) ?: return@mapNotNull null
            val ws = so.optLong("wallStartMs", 0L)
            val we = so.optLong("wallEndMs", 0L)
            if (ws <= 0L || we <= 0L) return@mapNotNull null
            RecordedSpan(
                wallStartMs = ws,
                wallEndMs = we,
                audioStartSec = so.optInt("audioStartSec", 0),
                audioEndSec = so.optInt("audioEndSec", 0)
            )
        }
        return ClassNote(
            id = o.optString("id"), courseName = o.optString("courseName"), title = o.optString("title"),
            createdAtText = o.optString("createdAtText"), room = o.optString("room"), audioPath = o.optString("audioPath"),
            durationSec = o.optInt("durationSec"), sizeMb = o.optString("sizeMb"), status = o.optString("status"),
            metricsText = o.optString("metricsText"), summaryMarkdown = o.optString("summaryMarkdown"),
            lectureRecordMarkdown = o.optString("lectureRecordMarkdown", ""),
            anchors = anchors, transcript = trans, aiQaRecords = qaRecords, aiStudySessions = sessions,
            attachments = attachments,
            recordedSpans = recordedSpans,
            deletedAtMillis = o.optLong("deletedAtMillis", 0L)
        )
    }

    private fun pendingJobsToJson(jobs: List<PendingTranscriptionJob>): JSONArray = JSONArray().apply {
        jobs.forEach { j ->
            put(JSONObject().apply {
                put("noteId", j.noteId)
                put("semesterId", j.semesterId)
                put("semesterName", j.semesterName)
                put("courseId", j.courseId)
                put("courseName", j.courseName)
                put("room", j.room)
                put("audioPath", j.audioPath)
                put("durationSec", j.durationSec)
                put("week", j.week)
                put("dashScopeTaskId", j.dashScopeTaskId)
                put("state", j.state)
                put("lastError", j.lastError)
                put("updatedAt", j.updatedAt)
            })
        }
    }

    private fun jsonToPendingJobs(arr: JSONArray): List<PendingTranscriptionJob> {
        return (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            val nid = o.optString("noteId")
            if (nid.isBlank()) return@mapNotNull null
            PendingTranscriptionJob(
                noteId = nid,
                semesterId = o.optString("semesterId"),
                semesterName = o.optString("semesterName"),
                courseId = o.optString("courseId"),
                courseName = o.optString("courseName"),
                room = o.optString("room"),
                audioPath = o.optString("audioPath"),
                durationSec = o.optInt("durationSec"),
                week = o.optInt("week", 13),
                dashScopeTaskId = o.optString("dashScopeTaskId"),
                state = o.optString("state", "PENDING"),
                lastError = o.optString("lastError"),
                updatedAt = o.optLong("updatedAt")
            )
        }
    }
}
