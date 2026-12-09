package com.kejipad.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.kejipad.app.ai.AiPromptCatalog
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.data.AppRepository
import com.kejipad.app.data.KnowledgeBackupCodec
import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.BackupImportPreview
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.storage.AudioSegmentMerger
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.storage.RecordedSpanMapper
import com.kejipad.app.ui.components.QaAnnotationCard
import com.kejipad.app.ui.components.QaTogglePill
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.kejipad.app.storage.ExternalSlideIntakeHelper
import com.kejipad.app.ui.components.CourseJointStudyPane
import com.kejipad.app.ui.components.RemoteCameraCaptureDialog
import com.kejipad.app.ui.components.RichNoteLazyColumn
import com.kejipad.app.ui.components.SlideAttachmentsStrip
import com.kejipad.app.ui.components.StudyReadingConfig
import com.kejipad.app.ui.components.collectAllClozeKeys
import com.kejipad.app.ui.components.extractHeadingToc
import com.kejipad.app.ui.components.resolvePaperPalette
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.SuccessGreen
import com.kejipad.app.ui.theme.WarningAmber
import com.kejipad.app.work.TranscribeAndSummarizeWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private data class KnowledgeNoteEntry(
    val semesterId: String,
    val semesterName: String,
    val note: ClassNote
)

internal const val LEGACY_IN_CLASS_SESSION_ID = "__inclass_legacy__"

/**
 * 合并展示某节笔记中显式保存的 AI 陪学记录，并向下兼容旧版/课中直播保存的 `aiQaRecords`。
 */
internal fun resolveSavedStudySessions(note: ClassNote): List<AiStudySession> {
    val sessions = note.aiStudySessions.reversed()
    return if (note.aiQaRecords.isNotEmpty()) {
        sessions + AiStudySession(
            id = LEGACY_IN_CLASS_SESSION_ID,
            title = "课中实录与速查记录",
            createdAtText = note.createdAtText,
            turns = note.aiQaRecords
        )
    } else {
        sessions
    }
}

/**
 * 构建知识库陪学「纯静态底座上下文」（专为 DeepSeek / 百炼 Prefix Caching 自动前缀缓存优化）：
 * 1. 不混入任何随单次点击变化的局部圈选提示，保证同一节课（无论追问、新开窗口或换不同逐字稿片段问 AI）前缀字节级 100% 稳定命中缓存；
 * 2. 本节逐字稿按分钟级紧凑压缩省略重复时间戳，省约 15%~20% Token；
 * 3. 关联前 2 节同课时优先使用高密度的精讲提纲（仅无提纲时兜底逐字稿），显著降噪省费。
 */
internal fun buildNoteStudyContext(
    currentNote: ClassNote,
    allSameCourseNotes: List<ClassNote>,
    focusedSegment: TranscriptSegment? = null,
    includeMultiLessonContext: Boolean,
    maxTotalChars: Int = 180_000
): String {
    @Suppress("UNUSED_PARAMETER")
    val ignoredFocus = focusedSegment
    val sb = StringBuilder()

    if (currentNote.summaryMarkdown.isNotBlank()) {
        sb.append("【本节课背诵提纲】\n")
        sb.append(
            AiPromptCatalog.wrapDataBlock(
                AiPromptCatalog.TAG_CURRENT_SUMMARY,
                currentNote.summaryMarkdown.take(28_000)
            )
        )
        sb.append("\n\n")
    }

    if (currentNote.lectureRecordMarkdown.isNotBlank()) {
        sb.append("【本节课 AI 整理课堂记录】\n")
        val recordRoom = (maxTotalChars - sb.length).coerceAtLeast(0).coerceAtMost(36_000)
        sb.append(
            AiPromptCatalog.wrapDataBlock(
                AiPromptCatalog.TAG_LECTURE_RECORD,
                currentNote.lectureRecordMarkdown.take(recordRoom)
            )
        )
        sb.append("\n\n")
    }

    val ocrBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(currentNote.attachments)
    if (ocrBlock.isNotBlank() && sb.length < maxTotalChars) {
        sb.append("【本节课课件/板书识别整理】\n")
        sb.append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_OCR_SLIDES, ocrBlock)).append("\n\n")
    }

    if (currentNote.transcript.isNotEmpty()) {
        sb.append("【本节课完整 ASR 逐字稿】\n")
        val remaining = (maxTotalChars - sb.length).coerceAtLeast(0)
        val compact = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(currentNote.transcript, maxChars = remaining)
        sb.append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_CURRENT_TRANSCRIPT, compact)).append("\n\n")
    }

    if (includeMultiLessonContext) {
        val related = allSameCourseNotes
            .filter { it.id != currentNote.id && it.courseName == currentNote.courseName }
            .take(2) // 加上本节合计共 3 节课
        related.forEach { prev ->
            if (sb.length >= maxTotalChars) return@forEach
            sb.append("【同课程关联课堂：${prev.title}（${prev.createdAtText}）】\n")
            val roomLeft = (maxTotalChars - sb.length).coerceAtLeast(0)
            // 优先采用前序课高密度精讲提纲，既保留完整知识脉络又避免把前两节数万字口语废话重复计费
            val prevBody = if (prev.summaryMarkdown.isNotBlank()) {
                prev.summaryMarkdown.take(roomLeft.coerceAtMost(24_000))
            } else if (prev.transcript.isNotEmpty()) {
                DeepSeekAndAsrClient.formatTranscriptCompactForLlm(prev.transcript, maxChars = roomLeft)
            } else {
                ""
            }
            if (prevBody.isNotBlank()) {
                sb.append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_RELATED_PREVIOUS, prevBody)).append("\n")
            }
            sb.append("\n")
        }
    }
    return sb.toString().trim()
}

/**
 * 知识库续问历史净化：
 * 若历史记录源自课中「增量追加流」（wireUserPrompt 内嵌了当时实时转写片段），在知识库续问时自动剥离旧实时实录，
 * 避免与 system 中已提供的高精度全量逐字稿形成双倍重复计费与错字污染；
 * 若源自知识库自身提问，则原样透传 wireUserPrompt 以保障 100% 前缀缓存命中。
 */
internal fun sanitizeHistoryQuestionForKnowledgeBase(entry: InClassQaEntry): String {
    val wire = entry.wireUserPrompt.trim()
    if (wire.isBlank()) return entry.question
    val hasLegacyLiveBlob = wire.contains("【本节课实录") || wire.contains("【新增课堂实录")
    return if (hasLegacyLiveBlob) entry.question else wire
}

/**
 * 构建全课程联合学习上下文：按教学时间序汇总同一课程已选各节课的背诵提纲、课堂记录与课件要点，
 * 默认优先喂高密度结构化文档而非冗长原始口语稿，保障跨章节综合梳理与前缀缓存稳定性。
 */
internal fun buildCourseJointStudyContext(
    courseName: String,
    includedNotes: List<ClassNote>,
    maxTotalChars: Int = 165_000
): String {
    if (includedNotes.isEmpty()) return ""
    val ordered = includedNotes.sortedBy { it.createdAtText }
    val inner = buildString {
        append("课程名称：《").append(courseName.ifBlank { "当前课程" }).append("》（共纳入 ").append(ordered.size).append(" 节课）\n\n")
        ordered.forEachIndexed { idx, note ->
            if (length >= maxTotalChars) return@forEachIndexed
            append("=== 课次 ").append(idx + 1).append("：").append(note.title)
                .append("（").append(note.createdAtText).append("）===\n")
            val room = (maxTotalChars - length).coerceAtLeast(0)
            if (note.summaryMarkdown.isNotBlank()) {
                append("【背诵提纲】\n")
                append(note.summaryMarkdown.take(room.coerceAtMost(14_000))).append("\n\n")
            }
            val roomRec = (maxTotalChars - length).coerceAtLeast(0)
            if (note.lectureRecordMarkdown.isNotBlank() && roomRec > 400) {
                append("【课堂记录】\n")
                append(note.lectureRecordMarkdown.take(roomRec.coerceAtMost(14_000))).append("\n\n")
            }
            if (note.summaryMarkdown.isBlank() && note.lectureRecordMarkdown.isBlank() && note.transcript.isNotEmpty()) {
                val roomTrans = (maxTotalChars - length).coerceAtLeast(0)
                if (roomTrans > 300) {
                    append("【紧凑逐字稿（暂无整理文本兜底）】\n")
                    append(DeepSeekAndAsrClient.formatTranscriptCompactForLlm(note.transcript, maxChars = roomTrans.coerceAtMost(12_000))).append("\n\n")
                }
            }
            val slideOcr = DeepSeekAndAsrClient.formatSlidesOcrBlock(note.attachments)
            val roomOcr = (maxTotalChars - length).coerceAtLeast(0)
            if (slideOcr.isNotBlank() && roomOcr > 300) {
                append("【课件/板书识别】\n")
                append(slideOcr.take(roomOcr.coerceAtMost(4_000))).append("\n\n")
            }
        }
    }.trim()
    return AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_COURSE_JOINT_NOTES, inner)
}

/**
 * 将用户本次圈选的逐字稿局部定位片段或划选引用的 AI 回复句拼在末尾 user 问题中，
 * 确保只影响本轮提问文本，彻底避免污染顶部数万字的前缀缓存底座。
 */
internal fun buildFocusedSegmentQuestionPrompt(
    currentNote: ClassNote,
    focusedSegment: TranscriptSegment?,
    rawQuestion: String,
    quotedText: String? = null
): String {
    val q = rawQuestion.trim()
    val cleanQuote = quotedText?.trim().orEmpty()
    val hasSeg = focusedSegment != null && currentNote.transcript.isNotEmpty()
    if (!hasSeg && cleanQuote.isBlank()) return q
    return buildString {
        if (focusedSegment != null && currentNote.transcript.isNotEmpty()) {
            val idx = currentNote.transcript.indexOfFirst {
                it.timeSec == focusedSegment.timeSec && it.text == focusedSegment.text
            }.takeIf { it >= 0 } ?: 0
            val start = (idx - 5).coerceAtLeast(0)
            val end = (idx + 5).coerceAtMost(currentNote.transcript.lastIndex)
            val snippet = buildString {
                for (i in start..end) {
                    val seg = currentNote.transcript[i]
                    val marker = if (i == idx) "👉 " else ""
                    append("$marker[${formatNotesSec(seg.timeSec)}] ${seg.text}\n")
                }
            }.trimEnd()
            append("【本次重点定位的逐字稿片段（请重点围绕 [${formatNotesSec(focusedSegment.timeSec)}] 展开解答）】\n")
            append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_FOCUSED_SEGMENT, snippet))
            append("\n\n")
        }
        if (cleanQuote.isNotBlank()) {
            append("【用户本次划选引用的内容（请围绕以下引文解答/延伸）】\n")
            append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_QUOTED_REPLY, cleanQuote))
            append("\n\n")
        }
        append("【我的问题】\n")
        append(q)
    }
}

private fun formatNotesSec(sec: Int): String = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotesScreen(
    initialCourseFilter: String = "全部",
    courseFilterNonce: Int = 0,
    isActiveTab: Boolean = true
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val semesters by AppRepository.semesters.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()
    val courses by AppRepository.courses.collectAsState()
    val settings by AppRepository.settings.collectAsState()
    val pendingJobs by AppRepository.pendingJobs.collectAsState()

    var selectedSemesterFilterId by rememberSaveable(activeSemester.id) { mutableStateOf(activeSemester.id) }
    var showSemesterMenu by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterCourse by rememberSaveable { mutableStateOf(initialCourseFilter) }
    var mobileShowDetail by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteStudySession by remember { mutableStateOf<Pair<ClassNote, AiStudySession>?>(null) }
    LaunchedEffect(initialCourseFilter, courseFilterNonce) {
        if (initialCourseFilter != "全部") {
            filterCourse = initialCourseFilter
        }
    }

    val scopedEntries = remember(semesters, activeSemester, selectedSemesterFilterId) {
        if (selectedSemesterFilterId == "ALL") {
            semesters.flatMap { sem -> sem.notes.map { KnowledgeNoteEntry(sem.id, sem.name, it) } }
        } else {
            val targetSem = semesters.firstOrNull { it.id == selectedSemesterFilterId } ?: activeSemester
            targetSem.notes.map { KnowledgeNoteEntry(targetSem.id, targetSem.name, it) }
        }
    }

    // FTS4 全文检索（180ms 防抖 + Dispatchers.IO），空关键词时返回 null
    val ftsMatchedIds by produceState<Set<String>?>(
        initialValue = null,
        key1 = searchQuery,
        key2 = semesters
    ) {
        val q = searchQuery.trim()
        if (q.isBlank()) {
            value = null
            return@produceState
        }
        delay(180L)
        value = withContext(Dispatchers.IO) {
            AppRepository.searchNoteIds(context, q)
        }
    }

    val filteredEntries = remember(scopedEntries, filterCourse, searchQuery, ftsMatchedIds) {
        val q = searchQuery.trim()
        scopedEntries.filter { entry ->
            val matchCourse = filterCourse == "全部" || entry.note.courseName == filterCourse
            val matchQuery = when {
                q.isBlank() -> true
                ftsMatchedIds != null -> entry.note.id in ftsMatchedIds!!
                else -> entry.note.courseName.contains(q, ignoreCase = true) ||
                    entry.note.title.contains(q, ignoreCase = true) ||
                    entry.note.summaryMarkdown.contains(q, ignoreCase = true) ||
                    entry.note.transcript.any { it.text.contains(q, ignoreCase = true) }
            }
            matchCourse && matchQuery
        }
    }

    var selectedNoteId by rememberSaveable {
        mutableStateOf(filteredEntries.firstOrNull()?.note?.id.orEmpty())
    }
    LaunchedEffect(filteredEntries) {
        if (filteredEntries.isNotEmpty() && filteredEntries.none { it.note.id == selectedNoteId }) {
            selectedNoteId = filteredEntries.first().note.id
        }
    }
    val currentEntry = filteredEntries.find { it.note.id == selectedNoteId } ?: filteredEntries.firstOrNull()
    val currentNote = currentEntry?.note

    // 在 Dispatchers.IO 异步检测音频文件存在性，避免 Compose 列表绑定期间主线程阻塞
    val audioExistsMap by produceState(
        initialValue = emptyMap<String, Boolean>(),
        key1 = scopedEntries
    ) {
        value = withContext(Dispatchers.IO) {
            scopedEntries.associate { entry ->
                val p = entry.note.audioPath
                entry.note.id to (p.isNotBlank() && File(p).exists())
            }
        }
    }
    val hasLocalAudio = currentNote?.let { audioExistsMap[it.id] == true } ?: false

    var pendingBackupJson by remember { mutableStateOf<String?>(null) }
    var backupPreview by remember { mutableStateOf<BackupImportPreview?>(null) }
    var overwriteBackupConflicts by remember { mutableStateOf(false) }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (raw.isNullOrBlank()) {
                Toast.makeText(context, "无法读取所选 JSON 备份文件", Toast.LENGTH_LONG).show()
                return@launch
            }
            val prevRes = withContext(Dispatchers.Default) {
                KnowledgeBackupCodec.previewBackup(raw, semesters)
            }
            prevRes.onSuccess { preview ->
                pendingBackupJson = raw
                backupPreview = preview
                overwriteBackupConflicts = false
            }.onFailure { err ->
                Toast.makeText(context, "备份格式校验失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = 背诵提纲, 1 = 课堂记录, 3 = AI 陪学
    var recordSubMode by rememberSaveable { mutableIntStateOf(0) } // 0 = 课堂记录正文, 1 = 原始 ASR 逐字稿, 2 = 课件与重点锚点
    var jointStudyCourse by rememberSaveable { mutableStateOf<String?>(null) }
    var isSummarizing by remember { mutableStateOf(false) }
    var isRetranscribing by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDetachAudioConfirm by remember { mutableStateOf(false) }
    var showDeleteNoteConfirm by remember { mutableStateOf(false) }
    var showRecycleBinDialog by remember { mutableStateOf(false) }
    var showMergeNotesDialog by remember { mutableStateOf(false) }
    var isMergingNotes by remember { mutableStateOf(false) }
    var showMoreActionsMenu by remember { mutableStateOf(false) }
    var expandAudioInQa by rememberSaveable(currentNote?.id) { mutableStateOf(false) }
    var focusReadingMode by rememberSaveable { mutableStateOf(false) }
    var memorizeMode by rememberSaveable(currentNote?.id) { mutableStateOf(false) }
    var revealedClozeKeys by remember(currentNote?.id) { mutableStateOf(emptySet<String>()) }
    var readingFontScale by rememberSaveable { mutableFloatStateOf(1.0f) }
    var parsedBlocksForNote by remember(currentNote?.id) { mutableStateOf<List<MdBlock>>(emptyList()) }
    var showTocMenu by remember { mutableStateOf(false) }
    var showReadingToolsMenu by remember { mutableStateOf(false) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var autoFollowTranscript by rememberSaveable { mutableStateOf(true) }
    val outlineListState = rememberLazyListState()
    val transcriptListState = rememberLazyListState()
    var playPosSec by remember { mutableIntStateOf(0) }
    var pendingCameraImageFile by remember { mutableStateOf<File?>(null) }
    var pendingNoteCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingNoteImagePath by rememberSaveable(currentNote?.id) { mutableStateOf<String?>(null) }
    var showRemoteCaptureDialog by remember { mutableStateOf(false) }
    var remoteCaptureForNoteChatBox by remember { mutableStateOf(false) }
    var analyzingSlideIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isBatchAnalyzingSlides by remember { mutableStateOf(false) }

    fun stageUriToNoteChatBox(uri: Uri, sourceLabel: String) {
        val stagedFile = runCatching {
            val outFile = File(context.cacheDir, "note_chat_staged_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("无法读取图片流")
            outFile.takeIf { it.exists() && it.length() > 0L } ?: error("图片为空")
        }.getOrElse { err ->
            Toast.makeText(context, "暂存图片失败：${err.message}", Toast.LENGTH_SHORT).show()
            return
        }
        pendingNoteImagePath = stagedFile.absolutePath
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        Toast.makeText(context, "已将「$sourceLabel」图片停驻陪学框，可直接发送识图或补充文字", Toast.LENGTH_SHORT).show()
    }

    val noteChatImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) stageUriToNoteChatBox(uri, "相册")
    }

    val noteChatCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingNoteCameraFile
        pendingNoteCameraFile = null
        if (ok && file != null && file.exists()) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            stageUriToNoteChatBox(uri, "拍照")
        }
    }

    fun launchNoteChatCameraCapture() {
        runCatching {
            val (file, uri) = CourseStorageManager.createTempCameraImageUri(context)
            pendingNoteCameraFile = file
            noteChatCameraLauncher.launch(uri)
        }.onFailure { err ->
            Toast.makeText(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun pasteImageToNoteChatBox() {
        val uris = ExternalSlideIntakeHelper.extractClipboardImageUris(context)
        if (uris.isEmpty()) {
            Toast.makeText(context, "剪贴板暂无可导入图片（先复制图片或截屏后再点此粘贴）", Toast.LENGTH_SHORT).show()
            return
        }
        stageUriToNoteChatBox(uris.first(), "剪贴板")
    }

    fun attachImageToCurrentNote(sourceUri: android.net.Uri) {
        val entry = currentEntry ?: return
        val note = entry.note
        val semName = entry.semesterName
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                CourseStorageManager.saveAttachmentImageAndMeta(context, sourceUri, semName, note.courseName).also {
                    if (sourceUri.scheme == "file") {
                        val p = sourceUri.path.orEmpty()
                        if (p.startsWith(context.cacheDir.absolutePath) &&
                            (p.contains("remote_captures") || p.contains("camera_captures"))
                        ) {
                            runCatching { File(p).delete() }
                        }
                    }
                }
            }
            res.onSuccess { saved ->
                val latest = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
                val aligned = if (saved.wallTakenMillis > 0L && latest.recordedSpans.isNotEmpty()) {
                    RecordedSpanMapper.wallMillisToAudioOffset(
                        wallMillis = saved.wallTakenMillis,
                        spans = latest.recordedSpans,
                        maxDurationSec = latest.durationSec
                    )
                } else {
                    null
                }
                val finalSec = aligned?.audioTimeSec ?: playPosSec
                val att = SlideAttachment(
                    id = "att_${UUID.randomUUID().toString().take(8)}",
                    timeSec = finalSec,
                    imagePath = saved.file.absolutePath,
                    caption = "课件/板书 ${latest.attachments.size + 1}",
                    createdAtText = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date()),
                    wallTakenMillis = saved.wallTakenMillis,
                    capturedDuringPause = aligned?.duringGap == true,
                    timeSourceTag = saved.timeSourceTag.ifBlank { "播放位置" }
                )
                AppRepository.updateNoteAcrossSemesters(context, latest.copy(attachments = latest.attachments + att))
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val dualLabel = RecordedSpanMapper.formatDualTimestamp(att.timeSec, latest.recordedSpans)
                val hintMsg = when {
                    aligned != null && aligned.noteHint.isNotBlank() ->
                        "已按 ${att.timeSourceTag} 识别并对齐：[$dualLabel]（${aligned.noteHint}）"
                    aligned != null ->
                        "已按 ${att.timeSourceTag} 拍摄时间精准对齐至 [$dualLabel]"
                    else ->
                        "已插入课件插图并锚定至 [$dualLabel]"
                }
                snackbarHostState.showSnackbar(hintMsg)
            }.onFailure { err ->
                snackbarHostState.showSnackbar("插入图片失败：${err.message}")
            }
        }
    }

    suspend fun runVisionAnalysisOnSlide(noteSnapshot: ClassNote, att: SlideAttachment): Pair<SlideAttachment, String?> {
        val keywords = courses.find { it.name.trim() == noteSnapshot.courseName.trim() }?.keywords.orEmpty()
        val surrounding = noteSnapshot.transcript
            .filter { kotlin.math.abs(it.timeSec - att.timeSec) <= 45 }
            .joinToString("\n") { "[${formatMmSs(it.timeSec)}] ${it.text}" }
        val refDayMs = noteSnapshot.recordedSpans.firstOrNull()?.wallStartMs
        val res = DeepSeekAndAsrClient.analyzeSlideImageWithVision(
            imageFile = File(att.imagePath),
            courseName = noteSnapshot.courseName,
            keywords = keywords,
            surroundingTranscript = surrounding,
            referenceDayMillis = refDayMs,
            needWatermarkTime = att.wallTakenMillis <= 0L,
            settings = settings
        )
        return res.fold(
            onSuccess = { vr ->
                var newSec = att.timeSec
                var newWall = att.wallTakenMillis
                var newPause = att.capturedDuringPause
                var newTag = att.timeSourceTag
                var alignToast: String? = null
                if (vr.watermarkWallMillis != null && att.wallTakenMillis <= 0L) {
                    newWall = vr.watermarkWallMillis
                    newTag = "相机水印"
                    if (noteSnapshot.recordedSpans.isNotEmpty()) {
                        RecordedSpanMapper.wallMillisToAudioOffset(
                            wallMillis = vr.watermarkWallMillis,
                            spans = noteSnapshot.recordedSpans,
                            maxDurationSec = noteSnapshot.durationSec
                        )?.let { aligned ->
                            newSec = aligned.audioTimeSec
                            newPause = aligned.duringGap
                            alignToast = "已读取相机水印并校准时间轴至 [${RecordedSpanMapper.formatDualTimestamp(newSec, noteSnapshot.recordedSpans)}]"
                        }
                    }
                }
                val isGenericCaption = att.caption.isBlank() ||
                    att.caption.startsWith("课件/板书") ||
                    att.caption.startsWith("课堂课件图")
                val updatedCaption = if (isGenericCaption && vr.captionSuggestion.isNotBlank()) {
                    vr.captionSuggestion
                } else {
                    att.caption
                }
                att.copy(
                    timeSec = newSec,
                    caption = updatedCaption,
                    wallTakenMillis = newWall,
                    capturedDuringPause = newPause,
                    visionAnalysis = vr.markdown,
                    timeSourceTag = newTag
                ) to alignToast
            },
            onFailure = { err -> throw err }
        )
    }

    fun analyzeSlideAttachment(att: SlideAttachment) {
        val note = currentEntry?.note ?: return
        if (analyzingSlideIds.contains(att.id)) return
        scope.launch {
            analyzingSlideIds = analyzingSlideIds + att.id
            try {
                val latest = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
                val (updatedAtt, alignHint) = runVisionAnalysisOnSlide(latest, att)
                val refreshedLatest = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: latest
                val nextList = refreshedLatest.attachments.map { if (it.id == updatedAtt.id) updatedAtt else it }
                AppRepository.updateNoteAcrossSemesters(context, refreshedLatest.copy(attachments = nextList))
                snackbarHostState.showSnackbar(alignHint ?: "已完成 AI 识图解析：${updatedAtt.caption}")
            } catch (e: Throwable) {
                snackbarHostState.showSnackbar("识图失败：${e.message ?: "请检查 API Key 或网络"}")
            } finally {
                analyzingSlideIds = analyzingSlideIds - att.id
            }
        }
    }

    fun batchAnalyzeSlidesForCurrentNote() {
        val note = currentEntry?.note ?: return
        if (isBatchAnalyzingSlides) return
        val targets = note.attachments.filter { it.visionAnalysis.isBlank() }
        if (targets.isEmpty()) return
        scope.launch {
            isBatchAnalyzingSlides = true
            var okCount = 0
            var failMsg: String? = null
            val writeMutex = Mutex()
            val gate = Semaphore(permits = 3)
            try {
                analyzingSlideIds = analyzingSlideIds + targets.map { it.id }
                coroutineScope {
                    targets.map { att ->
                        async {
                            gate.withPermit {
                                try {
                                    val latest = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
                                    val (updatedAtt, _) = runVisionAnalysisOnSlide(latest, att)
                                    writeMutex.withLock {
                                        val refreshed = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: latest
                                        val nextList = refreshed.attachments.map { if (it.id == updatedAtt.id) updatedAtt else it }
                                        AppRepository.updateNoteAcrossSemesters(context, refreshed.copy(attachments = nextList))
                                        okCount++
                                    }
                                } catch (e: Throwable) {
                                    writeMutex.withLock {
                                        if (failMsg == null) failMsg = e.message
                                    }
                                } finally {
                                    analyzingSlideIds = analyzingSlideIds - att.id
                                }
                            }
                        }
                    }.awaitAll()
                }
                val summaryMsg = if (failMsg == null) {
                    "已批量完成 $okCount 张板书/课件 AI 解析"
                } else {
                    "完成 $okCount/${targets.size} 张，部分失败：$failMsg"
                }
                snackbarHostState.showSnackbar(summaryMsg)
            } finally {
                isBatchAnalyzingSlides = false
            }
        }
    }

    fun appendSlideVisionToSummary(att: SlideAttachment) {
        val note = currentEntry?.note ?: return
        if (att.visionAnalysis.isBlank()) return
        val latest = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
        val dualTime = RecordedSpanMapper.formatDualTimestamp(att.timeSec, latest.recordedSpans)
        val sectionTitle = "### 图示补充：${att.caption.ifBlank { "板书/PPT" }} [$dualTime]"
        if (latest.summaryMarkdown.contains(att.visionAnalysis.take(40))) {
            scope.launch { snackbarHostState.showSnackbar("该张识图内容已在背诵提纲中") }
            return
        }
        val appended = buildString {
            append(latest.summaryMarkdown.trimEnd())
            append("\n\n---\n\n")
            appendLine(sectionTitle)
            appendLine()
            append(att.visionAnalysis.trim())
        }
        AppRepository.updateNoteAcrossSemesters(context, latest.copy(summaryMarkdown = appended))
        scope.launch { snackbarHostState.showSnackbar("已将「${att.caption}」AI 解析并入背诵提纲") }
    }

    val slideGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) attachImageToCurrentNote(uri)
    }

    val slideCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingCameraImageFile
        pendingCameraImageFile = null
        if (ok && file != null && file.exists()) {
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            attachImageToCurrentNote(uri)
        }
    }

    fun launchCameraSlideCapture() {
        runCatching {
            val (file, uri) = CourseStorageManager.createTempCameraImageUri(context)
            pendingCameraImageFile = file
            slideCameraLauncher.launch(uri)
        }.onFailure { err ->
            Toast.makeText(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun softDeleteWithUndo(note: ClassNote) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        AppRepository.deleteNoteAcrossSemesters(context, note.id)
        scope.launch {
            val res = snackbarHostState.showSnackbar(
                message = "已将「${note.title}」移入回收站",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed) {
                AppRepository.restoreNoteFromTrash(context, note.id)
                selectedNoteId = note.id
            }
        }
    }

    var noteQaDraft by rememberSaveable { mutableStateOf("") }
    var focusedSegment by remember(currentNote?.id) { mutableStateOf<TranscriptSegment?>(null) }
    var quotedAiText by remember(currentNote?.id, jointStudyCourse) { mutableStateOf<String?>(null) }
    var includeMultiLesson by rememberSaveable { mutableStateOf(false) }
    // 知识库陪学默认只读本课缓存底座（关闭默认联网，避免非必要网页抓取消耗大量未命中 Token；核查国策时一键打开即可）
    var noteEnableWeb by rememberSaveable { mutableStateOf(false) }
    var noteEnableThink by rememberSaveable { mutableStateOf(false) }
    val draftSessionsByNote = remember { mutableStateMapOf<String, List<InClassQaEntry>>() }
    val activeSavedSessionIdByNote = remember { mutableStateMapOf<String, String?>() }
    var expandedSavedSessionId by remember(currentNote?.id) { mutableStateOf<String?>(null) }
    var showUnsavedNewWindowDialog by remember { mutableStateOf(false) }
    var streamingNoteQa by remember(currentNote?.id) { mutableStateOf<InClassQaEntry?>(null) }
    var noteQaJob by remember { mutableStateOf<Job?>(null) }

    // 课程级「联合学习」状态
    val draftCourseStudyByCourse = remember { mutableStateMapOf<String, List<InClassQaEntry>>() }
    val activeSavedCourseSessIdByCourse = remember { mutableStateMapOf<String, String?>() }
    val excludedJointNoteIdsByCourse = remember { mutableStateMapOf<String, Set<String>>() }
    var streamingCourseQa by remember(jointStudyCourse) { mutableStateOf<InClassQaEntry?>(null) }
    var courseQaJob by remember { mutableStateOf<Job?>(null) }
    var pendingDeleteCourseSession by remember { mutableStateOf<Triple<String, String, AiStudySession>?>(null) }

    LaunchedEffect(currentNote?.id, jointStudyCourse) {
        noteQaJob?.cancel()
        noteQaJob = null
        streamingNoteQa = null
        courseQaJob?.cancel()
        courseQaJob = null
        streamingCourseQa = null
    }

    val deletedTrashEntries = remember(semesters) {
        AppRepository.allDeletedNotesWithSemester()
    }

    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPreviewSec by remember { mutableIntStateOf(0) }

    fun releasePlayerSafely() {
        runCatching { player?.release() }
        player = null
        isPlaying = false
    }

    fun preparePlayerSafely(path: String): MediaPlayer? {
        return runCatching {
            MediaPlayer().apply {
                setDataSource(path)
                setOnCompletionListener { mp ->
                    isPlaying = false
                    playPosSec = 0
                    runCatching { mp.seekTo(0) }
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    player = null
                    isPlaying = false
                    Toast.makeText(context, "音频播放失败或文件已损坏", Toast.LENGTH_SHORT).show()
                    true
                }
                prepare()
            }
        }.onFailure { err ->
            releasePlayerSafely()
            Toast.makeText(context, "无法加载音频：${err.message}", Toast.LENGTH_SHORT).show()
        }.getOrNull()
    }

    DisposableEffect(currentNote?.id) {
        playPosSec = 0
        sliderPreviewSec = 0
        isDraggingSlider = false
        releasePlayerSafely()
        onDispose {
            releasePlayerSafely()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(500L)
            val mp = player
            if (mp != null) {
                runCatching {
                    if (mp.isPlaying) {
                        if (!isDraggingSlider) playPosSec = mp.currentPosition / 1000
                    } else {
                        isPlaying = false
                    }
                }.onFailure {
                    releasePlayerSafely()
                }
            } else {
                isPlaying = false
            }
        }
    }

    fun applySpeedSafely(mp: MediaPlayer?, speed: Float) {
        if (mp == null) return
        runCatching {
            mp.playbackParams = mp.playbackParams.setSpeed(speed)
        }
    }

    fun cyclePlaybackSpeed() {
        val options = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val curIdx = options.indexOfFirst { kotlin.math.abs(it - playbackSpeed) < 0.05f }.takeIf { it >= 0 } ?: 1
        val next = options[(curIdx + 1) % options.size]
        playbackSpeed = next
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (isPlaying) {
            applySpeedSafely(player, next)
        }
    }

    fun seekToSec(targetSec: Int) {
        val total = (currentNote?.durationSec ?: 120).coerceAtLeast(1)
        val clamped = targetSec.coerceIn(0, total)
        playPosSec = clamped
        val path = currentNote?.audioPath.orEmpty()
        if (path.isNotBlank() && File(path).exists()) {
            val mp = player ?: preparePlayerSafely(path)?.also { player = it } ?: return
            runCatching {
                mp.seekTo(clamped * 1000)
                if (!isPlaying) {
                    mp.start()
                    isPlaying = true
                }
                applySpeedSafely(mp, playbackSpeed)
            }.onFailure { err ->
                releasePlayerSafely()
                Toast.makeText(context, "跳转播放失败：${err.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "本笔记当前为纯文本知识库模式（无本地录音或已释放音频空间）", Toast.LENGTH_SHORT).show()
        }
    }

    fun togglePlay() {
        val path = currentNote?.audioPath.orEmpty()
        if (path.isNotBlank() && File(path).exists()) {
            val mp = player ?: preparePlayerSafely(path)?.also { player = it } ?: return
            runCatching {
                if (isPlaying) {
                    mp.pause()
                    isPlaying = false
                } else {
                    mp.start()
                    isPlaying = true
                    applySpeedSafely(mp, playbackSpeed)
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }.onFailure { err ->
                releasePlayerSafely()
                Toast.makeText(context, "播放失败：${err.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "本地录音已释放，文字笔记已永久保存在知识库", Toast.LENGTH_SHORT).show()
        }
    }

    fun backupAllKnowledge() {
        runCatching {
            val json = AppRepository.exportKnowledgeBaseJson()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = CourseStorageManager.createExportFile(
                context = context,
                semesterName = "全学期知识库",
                courseName = "备份归档",
                baseTitle = "课记Pad个人知识库备份_$stamp",
                ext = "json"
            )
            outFile.writeText(json, Charsets.UTF_8)
            CourseStorageManager.syncToPublicDocuments(
                context = context,
                sourceFile = outFile,
                semesterName = "全学期知识库",
                courseName = "备份归档",
                mimeType = "application/json"
            )
            outFile
        }.onSuccess { f ->
            Toast.makeText(context, "知识库已全量备份至 文档/课记Pad/全学期知识库/备份归档/${f.name}", Toast.LENGTH_LONG).show()
        }.onFailure { err ->
            Toast.makeText(context, "备份失败：${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun retranscribeNoteAudio(note: ClassNote, alsoRewriteOutline: Boolean = false) {
        if (isRetranscribing || isSummarizing) return
        val audioFile = File(note.audioPath)
        if (!audioFile.exists() || audioFile.length() == 0L) {
            Toast.makeText(context, "未找到本课原始录音文件，无法重转写", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            isRetranscribing = true
            val kw = courses.find { it.name == note.courseName }?.keywords.orEmpty()
            val asrRes = DeepSeekAndAsrClient.transcribeAudio(audioFile, settings, kw)
            asrRes.onSuccess { segs ->
                if (segs.isEmpty()) {
                    isRetranscribing = false
                    Toast.makeText(context, "全量转写返回为空，已保留原逐字稿", Toast.LENGTH_LONG).show()
                    return@onSuccess
                }
                val modelShort = settings.asrModel.substringAfterLast('/').ifBlank { "高精度模型" }
                var updatedNote = note.copy(
                    transcript = segs,
                    metricsText = "$modelShort 全量高精度转写 · ${note.sizeMb}"
                )
                if (alsoRewriteOutline) {
                    isSummarizing = true
                    val rawTxt = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(segs)
                    val ocrBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(note.attachments)
                    val dual = DeepSeekAndAsrClient.generateDualLectureDocuments(
                        courseName = note.courseName,
                        keywords = kw,
                        transcriptText = rawTxt,
                        bookmarks = note.anchors,
                        settings = settings,
                        ocrNotesBlock = ocrBlock
                    )
                    isSummarizing = false
                    updatedNote = updatedNote.copy(
                        summaryMarkdown = dual.summaryResult.getOrDefault(updatedNote.summaryMarkdown),
                        lectureRecordMarkdown = dual.recordResult.getOrDefault(updatedNote.lectureRecordMarkdown),
                        status = if (dual.summaryResult.isSuccess && dual.recordResult.isSuccess) "双文档已总结" else "DeepSeek 已总结",
                        metricsText = "$modelShort 全量高精度转写 · ${settings.deepseekModel} 双文档总结 · ${note.sizeMb}"
                    )
                }
                AppRepository.updateNoteAcrossSemesters(context, updatedNote)
                isRetranscribing = false
                Toast.makeText(
                    context,
                    if (alsoRewriteOutline) "已完成全量高精度重转写并更新笔记提纲" else "已替换为「$modelShort」全量高精度逐字稿（共 ${segs.size} 段）",
                    Toast.LENGTH_LONG
                ).show()
            }.onFailure { err ->
                isRetranscribing = false
                Toast.makeText(context, "高精度转写失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun saveCurrentDraftSession(note: ClassNote): AiStudySession? {
        val draftTurns = draftSessionsByNote[note.id].orEmpty()
        if (draftTurns.isEmpty()) {
            Toast.makeText(context, "当前窗口还没有可保存的提问结果", Toast.LENGTH_SHORT).show()
            return null
        }
        val firstQuestion = draftTurns.first().question
            .replace(Regex("""^【针对\s*\d{2}:\d{2}\s*片段】"""), "")
            .trim()
            .ifBlank { "AI 陪学记录" }
            .take(22)
        val timeLabel = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date())
        val session = AiStudySession(
            id = "sess_${UUID.randomUUID().toString().take(8)}",
            title = firstQuestion,
            createdAtText = timeLabel,
            turns = draftTurns
        )
        val latestNote = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
        AppRepository.updateNoteAcrossSemesters(
            context,
            latestNote.copy(aiStudySessions = latestNote.aiStudySessions + session)
        )
        draftSessionsByNote.remove(note.id)
        activeSavedSessionIdByNote[note.id] = session.id
        expandedSavedSessionId = session.id
        Toast.makeText(context, "已保存本次陪学记录（可随时点击展开）", Toast.LENGTH_SHORT).show()
        return session
    }

    fun openFreshCompanionWindow(noteId: String) {
        noteQaJob?.cancel()
        noteQaJob = null
        streamingNoteQa = null
        draftSessionsByNote.remove(noteId)
        activeSavedSessionIdByNote.remove(noteId)
        focusedSegment = null
    }

    fun deleteSavedStudySession(note: ClassNote, sessionId: String) {
        val latestNote = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
        val updated = if (sessionId == LEGACY_IN_CLASS_SESSION_ID) {
            latestNote.copy(aiQaRecords = emptyList())
        } else {
            latestNote.copy(aiStudySessions = latestNote.aiStudySessions.filterNot { it.id == sessionId })
        }
        AppRepository.updateNoteAcrossSemesters(context, updated)
        if (expandedSavedSessionId == sessionId) expandedSavedSessionId = null
        if (activeSavedSessionIdByNote[note.id] == sessionId) activeSavedSessionIdByNote.remove(note.id)
    }

    fun submitNoteCompanionAsk(note: ClassNote, questionRaw: String) {
        val q = questionRaw.trim()
        val stagedImageFile = pendingNoteImagePath?.trim()?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (q.isBlank() && stagedImageFile == null) {
            Toast.makeText(context, "请输入想要请教的问题或先添加图片", Toast.LENGTH_SHORT).show()
            return
        }
        pendingNoteImagePath = null
        noteQaJob?.cancel()

        val kw = courses.find { it.name == note.courseName }?.keywords.orEmpty()
        val isIsolatedVisionTurn = stagedImageFile != null
        val sameCourseNotes = scopedEntries.map { it.note }.filter { it.courseName == note.courseName }
        val contextText = if (isIsolatedVisionTurn) "" else buildNoteStudyContext(
            currentNote = note,
            allSameCourseNotes = sameCourseNotes,
            focusedSegment = focusedSegment,
            includeMultiLessonContext = includeMultiLesson
        )
        val activeSessId = activeSavedSessionIdByNote[note.id]
        val activeSavedTurns = if (activeSessId != null) {
            resolveSavedStudySessions(note).firstOrNull { it.id == activeSessId }?.turns.orEmpty()
        } else {
            draftSessionsByNote[note.id].orEmpty()
        }
        val historyTurns = if (isIsolatedVisionTurn) emptyList() else activeSavedTurns
            .filter { !it.fromFloatingCompact && it.imageUri == null && it.answerMarkdown.isNotBlank() && it.errorMsg == null }
            .takeLast(50)
            .map {
                DeepSeekAndAsrClient.ClassroomAskHistoryTurn(
                    question = sanitizeHistoryQuestionForKnowledgeBase(it),
                    answer = it.answerMarkdown,
                    serverToolCallsJson = it.serverToolCallsJson
                )
            }

        val quotedSnapshot = quotedAiText?.trim()?.takeIf { it.isNotBlank() }
        quotedAiText = null
        val anchorTimeSec = focusedSegment?.timeSec ?: 0
        val cleanDisplayQ = q.ifBlank { "[图片识图问答]" }
        val displayQuestion = if (!isIsolatedVisionTurn) {
            buildString {
                focusedSegment?.let { seg -> append("【针对 ${formatMmSs(seg.timeSec)} 片段】") }
                if (quotedSnapshot != null) append("【引用「${quotedSnapshot.replace('\n', ' ').take(28)}」】")
                append(cleanDisplayQ)
            }
        } else cleanDisplayQ
        val promptQuestionForModel = if (isIsolatedVisionTurn) cleanDisplayQ else buildFocusedSegmentQuestionPrompt(
            currentNote = note,
            focusedSegment = focusedSegment,
            rawQuestion = q,
            quotedText = quotedSnapshot
        )

        val draftId = "qa_${UUID.randomUUID().toString().take(8)}"
        streamingNoteQa = InClassQaEntry(
            id = draftId,
            timeSec = anchorTimeSec,
            question = displayQuestion,
            wireUserPrompt = promptQuestionForModel,
            usedContext = contextText.isNotBlank(),
            usedWebSearch = !isIsolatedVisionTurn && noteEnableWeb,
            usedThinking = noteEnableThink,
            statusLine = when {
                isIsolatedVisionTurn -> "正在调用独立视觉模型识图…"
                noteEnableThink && noteEnableWeb -> "正在深度思考并检索资料…"
                noteEnableThink -> "正在深度思考推演…"
                noteEnableWeb -> "正在结合本课全文并联网解析…"
                else -> "正在结合本课全文整理…"
            },
            answerMarkdown = "",
            isStreaming = true,
            imageUri = stagedImageFile?.absolutePath
        )

        noteQaJob = scope.launch {
            val res = if (stagedImageFile != null) {
                com.kejipad.app.ai.SlideVisionClient.streamVisionChatTurn(
                    imageFile = stagedImageFile,
                    userQuestion = q,
                    settings = settings,
                    enableThinking = noteEnableThink,
                    courseName = note.courseName,
                    keywords = kw,
                    nearbyTranscript = focusedSegment?.text.orEmpty(),
                    onStatusUpdate = { st ->
                        streamingNoteQa = streamingNoteQa?.copy(statusLine = st)
                    },
                    onReasoningDelta = { rDelta ->
                        streamingNoteQa?.let { cur ->
                            streamingNoteQa = cur.copy(reasoningMarkdown = cur.reasoningMarkdown + rDelta)
                        }
                    },
                    onContentDelta = { delta ->
                        streamingNoteQa?.let { cur ->
                            streamingNoteQa = cur.copy(answerMarkdown = cur.answerMarkdown + delta)
                        }
                    }
                )
            } else {
                DeepSeekAndAsrClient.streamClassroomAskWithDeepSeek(
                    question = promptQuestionForModel,
                    courseName = note.courseName,
                    keywords = kw,
                    lectureContext = contextText,
                    history = historyTurns,
                    settings = settings,
                    enableWebSearch = noteEnableWeb,
                    enableThinking = noteEnableThink,
                    compactFloatingMode = false,
                    webSearchQuery = q,
                    onStatusUpdate = { st ->
                        streamingNoteQa = streamingNoteQa?.copy(statusLine = st)
                    },
                    onReasoningDelta = { rDelta ->
                        streamingNoteQa?.let { cur ->
                            streamingNoteQa = cur.copy(reasoningMarkdown = cur.reasoningMarkdown + rDelta)
                        }
                    },
                    onContentDelta = { delta ->
                        streamingNoteQa?.let { cur ->
                            streamingNoteQa = cur.copy(answerMarkdown = cur.answerMarkdown + delta)
                        }
                    }
                )
            }
            res.onSuccess { streamRes ->
                val cur = streamingNoteQa
                val finalAnswer = cur?.answerMarkdown?.ifBlank { streamRes.fullAnswer } ?: streamRes.fullAnswer
                val finalReasoning = cur?.reasoningMarkdown?.ifBlank { streamRes.fullReasoning } ?: streamRes.fullReasoning
                val targetSessId = activeSavedSessionIdByNote[note.id]
                val validSavedTargetId = targetSessId?.takeIf { sid ->
                    sid != LEGACY_IN_CLASS_SESSION_ID &&
                        AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }
                            ?.second?.aiStudySessions?.any { it.id == sid } == true
                }
                val usageText = DeepSeekAndAsrClient.formatUsageBadge(
                    streamRes.usage.promptTokens,
                    streamRes.usage.cacheHitTokens,
                    streamRes.usage.completionTokens
                )

                val completed = InClassQaEntry(
                    id = draftId,
                    timeSec = anchorTimeSec,
                    question = displayQuestion,
                    wireUserPrompt = promptQuestionForModel,
                    usedContext = contextText.isNotBlank(),
                    usedWebSearch = noteEnableWeb,
                    usedThinking = noteEnableThink,
                    statusLine = buildString {
                        if (usageText.isNotBlank()) {
                            append(usageText)
                        } else {
                            append(if (validSavedTargetId != null) "已同步保存至当前记录" else "临时窗口 · 可点顶栏保存")
                        }
                        if (streamRes.citations.isNotEmpty()) append(" · 参考 ${streamRes.citations.size} 篇来源")
                    },
                    reasoningMarkdown = finalReasoning,
                    answerMarkdown = finalAnswer,
                    citations = streamRes.citations,
                    serverToolCallsJson = streamRes.serverToolCallsJson,
                    promptTokens = streamRes.usage.promptTokens,
                    cacheHitTokens = streamRes.usage.cacheHitTokens,
                    completionTokens = streamRes.usage.completionTokens,
                    isStreaming = false
                )
                streamingNoteQa = null
                if (validSavedTargetId != null) {
                    val latestNote = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
                    val updatedSessions = latestNote.aiStudySessions.map { s ->
                        if (s.id == validSavedTargetId) s.copy(turns = s.turns + completed) else s
                    }
                    AppRepository.updateNoteAcrossSemesters(context, latestNote.copy(aiStudySessions = updatedSessions))
                } else {
                    if (activeSavedSessionIdByNote[note.id] == LEGACY_IN_CLASS_SESSION_ID) {
                        activeSavedSessionIdByNote.remove(note.id)
                    }
                    val curDrafts = draftSessionsByNote[note.id].orEmpty()
                    draftSessionsByNote[note.id] = curDrafts + completed
                }
            }.onFailure { err ->
                val cur = streamingNoteQa
                if (cur != null) {
                    val stopped = cur.copy(
                        isStreaming = false,
                        statusLine = "回答异常",
                        errorMsg = err.message ?: "请求异常"
                    )
                    streamingNoteQa = null
                    val curDrafts = draftSessionsByNote[note.id].orEmpty()
                    draftSessionsByNote[note.id] = curDrafts + stopped
                }
            }
        }
    }

    fun rewriteNoteDocuments(
        targetNote: ClassNote,
        mode: String // "outline" | "record" | "both"
    ) {
        if (isSummarizing || isRetranscribing) return
        scope.launch {
            isSummarizing = true
            val kw = courses.find { it.name == targetNote.courseName }?.keywords.orEmpty()
            var segments = targetNote.transcript
            val hasAudio = targetNote.audioPath.isNotBlank() && File(targetNote.audioPath).exists()
            if (segments.isEmpty() && hasAudio) {
                val asr = DeepSeekAndAsrClient.transcribeAudio(File(targetNote.audioPath), settings, kw)
                if (asr.isSuccess) segments = asr.getOrDefault(emptyList())
                else {
                    isSummarizing = false
                    Toast.makeText(context, "ASR 失败：${asr.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    return@launch
                }
            }
            val rawText = if (segments.isNotEmpty()) {
                DeepSeekAndAsrClient.formatTranscriptCompactForLlm(segments)
            } else {
                targetNote.lectureRecordMarkdown.ifBlank { targetNote.summaryMarkdown }
            }
            val ocrBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(targetNote.attachments)
            when (mode) {
                "record" -> {
                    val rec = DeepSeekAndAsrClient.generateLectureRecordWithDeepSeek(
                        courseName = targetNote.courseName,
                        keywords = kw,
                        transcriptText = rawText,
                        bookmarks = targetNote.anchors,
                        settings = settings,
                        ocrNotesBlock = ocrBlock
                    )
                    isSummarizing = false
                    rec.onSuccess { md ->
                        AppRepository.updateNoteAcrossSemesters(
                            context,
                            targetNote.copy(
                                lectureRecordMarkdown = md,
                                transcript = segments,
                                metricsText = "${settings.deepseekModel} 课堂记录已更新"
                            )
                        )
                        Toast.makeText(context, "已生成/重写「课堂记录」", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "课堂记录生成失败：${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
                "both" -> {
                    val dual = DeepSeekAndAsrClient.generateDualLectureDocuments(
                        courseName = targetNote.courseName,
                        keywords = kw,
                        transcriptText = rawText,
                        bookmarks = targetNote.anchors,
                        settings = settings,
                        ocrNotesBlock = ocrBlock
                    )
                    isSummarizing = false
                    val nextNote = targetNote.copy(
                        summaryMarkdown = dual.summaryResult.getOrDefault(targetNote.summaryMarkdown),
                        lectureRecordMarkdown = dual.recordResult.getOrDefault(targetNote.lectureRecordMarkdown),
                        transcript = segments,
                        status = if (dual.summaryResult.isSuccess && dual.recordResult.isSuccess) "双文档已总结" else targetNote.status,
                        metricsText = "${settings.deepseekModel} 双文档更新完成"
                    )
                    AppRepository.updateNoteAcrossSemesters(context, nextNote)
                    Toast.makeText(
                        context,
                        if (dual.summaryResult.isSuccess && dual.recordResult.isSuccess) "已同步更新「背诵提纲」与「课堂记录」"
                        else "部分文档更新成功，请检查网络或配置",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                else -> {
                    val sum = DeepSeekAndAsrClient.summarizeWithDeepSeek(
                        courseName = targetNote.courseName,
                        keywords = kw,
                        transcriptText = rawText,
                        bookmarks = targetNote.anchors,
                        settings = settings,
                        ocrNotesBlock = ocrBlock
                    )
                    isSummarizing = false
                    sum.onSuccess { md ->
                        AppRepository.updateNoteAcrossSemesters(
                            context,
                            targetNote.copy(
                                summaryMarkdown = md,
                                transcript = segments,
                                status = "DeepSeek 已总结",
                                metricsText = "${settings.deepseekModel} 背诵提纲已更新"
                            )
                        )
                        Toast.makeText(context, "已按「背诵提纲」重新整理完成", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "总结失败：${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    fun resolveTargetSemesterIdForCourse(courseName: String): String {
        if (selectedSemesterFilterId != "ALL") return selectedSemesterFilterId
        return scopedEntries.firstOrNull { it.note.courseName == courseName }?.semesterId ?: activeSemester.id
    }

    fun resolveCourseStudySessions(semesterId: String, courseName: String): List<AiStudySession> {
        val sem = semesters.firstOrNull { it.id == semesterId } ?: activeSemester
        return sem.courseStudySessions[courseName].orEmpty().reversed()
    }

    fun saveCurrentCourseDraftSession(semesterId: String, courseName: String) {
        val draftTurns = draftCourseStudyByCourse[courseName].orEmpty()
        if (draftTurns.isEmpty()) {
            Toast.makeText(context, "当前窗口还没有可保存的联合陪学结果", Toast.LENGTH_SHORT).show()
            return
        }
        val firstQ = draftTurns.first().question
            .replace(Regex("""^【引用「[^」]*」】"""), "")
            .trim()
            .ifBlank { "联合学习记录" }
            .take(22)
        val timeLabel = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date())
        val session = AiStudySession(
            id = "csess_${UUID.randomUUID().toString().take(8)}",
            title = firstQ,
            createdAtText = timeLabel,
            turns = draftTurns
        )
        AppRepository.updateCourseStudySessions(context, semesterId, courseName) { prev -> prev + session }
        draftCourseStudyByCourse.remove(courseName)
        activeSavedCourseSessIdByCourse[courseName] = session.id
        Toast.makeText(context, "已保存《$courseName》联合学习记录", Toast.LENGTH_SHORT).show()
    }

    fun submitCourseJointAsk(
        semesterId: String,
        courseName: String,
        courseNotes: List<ClassNote>,
        questionRaw: String
    ) {
        val q = questionRaw.trim()
        val stagedImageFile = pendingNoteImagePath?.trim()?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (q.isBlank() && stagedImageFile == null) {
            Toast.makeText(context, "请输入联合学习提问或先添加图片", Toast.LENGTH_SHORT).show()
            return
        }
        pendingNoteImagePath = null
        courseQaJob?.cancel()

        val kw = courses.find { it.name == courseName }?.keywords.orEmpty()
        val isIsolatedVisionTurn = stagedImageFile != null
        val excluded = excludedJointNoteIdsByCourse[courseName].orEmpty()
        val includedNotes = courseNotes.filterNot { it.id in excluded }
        val contextText = if (isIsolatedVisionTurn) "" else buildCourseJointStudyContext(courseName, includedNotes)

        val savedList = resolveCourseStudySessions(semesterId, courseName)
        val activeSessId = activeSavedCourseSessIdByCourse[courseName]
        val activeSaved = savedList.firstOrNull { it.id == activeSessId }
        val activeTurns = activeSaved?.turns ?: draftCourseStudyByCourse[courseName].orEmpty()
        val historyTurns = if (isIsolatedVisionTurn) emptyList() else activeTurns
            .filter { !it.fromFloatingCompact && it.imageUri == null && it.answerMarkdown.isNotBlank() && it.errorMsg == null }
            .takeLast(50)
            .map {
                DeepSeekAndAsrClient.ClassroomAskHistoryTurn(
                    question = sanitizeHistoryQuestionForKnowledgeBase(it),
                    answer = it.answerMarkdown,
                    serverToolCallsJson = it.serverToolCallsJson
                )
            }

        val quotedSnapshot = quotedAiText?.trim()?.takeIf { it.isNotBlank() }
        quotedAiText = null
        val cleanDisplayQ = q.ifBlank { "[图片识图问答]" }
        val displayQuestion = if (!isIsolatedVisionTurn && quotedSnapshot != null) {
            "【引用「${quotedSnapshot.replace('\n', ' ').take(28)}」】$cleanDisplayQ"
        } else cleanDisplayQ
        val promptForModel = if (!isIsolatedVisionTurn && quotedSnapshot != null) {
            buildString {
                append("【用户本次划选引用的内容（请围绕以下引文解答/延伸）】\n")
                append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_QUOTED_REPLY, quotedSnapshot))
                append("\n\n【我的问题】\n")
                append(q)
            }
        } else cleanDisplayQ

        val draftId = "cqa_${UUID.randomUUID().toString().take(8)}"
        streamingCourseQa = InClassQaEntry(
            id = draftId,
            timeSec = 0,
            question = displayQuestion,
            wireUserPrompt = promptForModel,
            usedContext = contextText.isNotBlank(),
            usedWebSearch = !isIsolatedVisionTurn && noteEnableWeb,
            usedThinking = noteEnableThink,
            statusLine = when {
                isIsolatedVisionTurn -> "正在调用独立视觉模型识图…"
                noteEnableThink && noteEnableWeb -> "正在跨课深度思考并联网梳理…"
                noteEnableThink -> "正在跨课深度推理串联…"
                noteEnableWeb -> "正在联合全课程资料并联网核查…"
                else -> "正在联合《$courseName》全部已选课节整理…"
            },
            answerMarkdown = "",
            isStreaming = true,
            imageUri = stagedImageFile?.absolutePath
        )

        courseQaJob = scope.launch {
            val res = if (stagedImageFile != null) {
                com.kejipad.app.ai.SlideVisionClient.streamVisionChatTurn(
                    imageFile = stagedImageFile,
                    userQuestion = q,
                    settings = settings,
                    enableThinking = noteEnableThink,
                    courseName = courseName,
                    keywords = kw,
                    onStatusUpdate = { st -> streamingCourseQa = streamingCourseQa?.copy(statusLine = st) },
                    onReasoningDelta = { r -> streamingCourseQa = streamingCourseQa?.let { it.copy(reasoningMarkdown = it.reasoningMarkdown + r) } },
                    onContentDelta = { d -> streamingCourseQa = streamingCourseQa?.let { it.copy(answerMarkdown = it.answerMarkdown + d) } }
                )
            } else {
                DeepSeekAndAsrClient.streamClassroomAskWithDeepSeek(
                    question = promptForModel,
                    courseName = courseName,
                    keywords = kw,
                    lectureContext = contextText,
                    history = historyTurns,
                    settings = settings,
                    enableWebSearch = noteEnableWeb,
                    enableThinking = noteEnableThink,
                    compactFloatingMode = false,
                    webSearchQuery = q,
                    onStatusUpdate = { st -> streamingCourseQa = streamingCourseQa?.copy(statusLine = st) },
                    onReasoningDelta = { r -> streamingCourseQa = streamingCourseQa?.let { it.copy(reasoningMarkdown = it.reasoningMarkdown + r) } },
                    onContentDelta = { d -> streamingCourseQa = streamingCourseQa?.let { it.copy(answerMarkdown = it.answerMarkdown + d) } }
                )
            }
            res.onSuccess { streamRes ->
                val cur = streamingCourseQa
                val finalAnswer = cur?.answerMarkdown?.ifBlank { streamRes.fullAnswer } ?: streamRes.fullAnswer
                val finalReasoning = cur?.reasoningMarkdown?.ifBlank { streamRes.fullReasoning } ?: streamRes.fullReasoning
                val usageText = DeepSeekAndAsrClient.formatUsageBadge(
                    streamRes.usage.promptTokens,
                    streamRes.usage.cacheHitTokens,
                    streamRes.usage.completionTokens
                )
                val targetSessId = activeSavedCourseSessIdByCourse[courseName]
                val validSavedId = targetSessId?.takeIf { sid ->
                    resolveCourseStudySessions(semesterId, courseName).any { it.id == sid }
                }
                val completed = InClassQaEntry(
                    id = draftId,
                    timeSec = 0,
                    question = displayQuestion,
                    wireUserPrompt = promptForModel,
                    usedContext = contextText.isNotBlank(),
                    usedWebSearch = noteEnableWeb,
                    usedThinking = noteEnableThink,
                    statusLine = buildString {
                        if (usageText.isNotBlank()) append(usageText)
                        else append(if (validSavedId != null) "已同步保存至课程档案" else "联合草稿 · 可点保存记录")
                        if (streamRes.citations.isNotEmpty()) append(" · 参考 ${streamRes.citations.size} 篇来源")
                    },
                    reasoningMarkdown = finalReasoning,
                    answerMarkdown = finalAnswer,
                    citations = streamRes.citations,
                    serverToolCallsJson = streamRes.serverToolCallsJson,
                    promptTokens = streamRes.usage.promptTokens,
                    cacheHitTokens = streamRes.usage.cacheHitTokens,
                    completionTokens = streamRes.usage.completionTokens,
                    isStreaming = false
                )
                streamingCourseQa = null
                if (validSavedId != null) {
                    AppRepository.updateCourseStudySessions(context, semesterId, courseName) { prev ->
                        prev.map { s -> if (s.id == validSavedId) s.copy(turns = s.turns + completed) else s }
                    }
                } else {
                    draftCourseStudyByCourse[courseName] = draftCourseStudyByCourse[courseName].orEmpty() + completed
                }
            }.onFailure { err ->
                val cur = streamingCourseQa
                if (cur != null) {
                    val failed = cur.copy(isStreaming = false, statusLine = "回答异常", errorMsg = err.message ?: "请求异常")
                    streamingCourseQa = null
                    draftCourseStudyByCourse[courseName] = draftCourseStudyByCourse[courseName].orEmpty() + failed
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { scaffoldPadding ->
    var kbSplitFraction by rememberSaveable { mutableFloatStateOf(0.27f) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(scaffoldPadding)) {
        val isWide = maxWidth >= KeJiLayout.WideContentMin
        val totalWidthPx = with(LocalDensity.current) { (maxWidth - 16.dp).toPx().coerceAtLeast(1f) }
        val hasRightDetail = jointStudyCourse != null || currentNote != null
        if (isActiveTab && !isWide && mobileShowDetail && hasRightDetail) {
            BackHandler {
                if (jointStudyCourse != null) jointStudyCourse = null
                mobileShowDetail = false
            }
        }
        val showListPane = (isWide && !focusReadingMode) || (!isWide && (!mobileShowDetail || !hasRightDetail))
        val showDetailPane = isWide || (mobileShowDetail && hasRightDetail)

        Row(modifier = Modifier.fillMaxSize()) {
            // 左侧：纯净双行目录索引
            if (showListPane) {
                Surface(
                    modifier = Modifier
                        .let {
                            if (isWide) it.weight(kbSplitFraction.coerceIn(0.22f, 0.48f)).widthIn(min = KeJiLayout.NotesIndexMinWidth)
                            else it.fillMaxWidth()
                        }
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("个人知识库", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "笔记独立永久保存 · 共 ${scopedEntries.size} 篇",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SuccessGreen
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { showRecycleBinDialog = true },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Box {
                                            Icon(
                                                Icons.Default.DeleteSweep,
                                                contentDescription = "回收站",
                                                tint = if (deletedTrashEntries.isNotEmpty()) WarningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = "恢复备份", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = ::backupAllKnowledge, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Backup, contentDescription = "备份全库", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { showManualDialog = true }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.Add, contentDescription = "贴入文稿总结")
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val currentSemLabel = if (selectedSemesterFilterId == "ALL") {
                                    "全部学期"
                                } else {
                                    val sem = semesters.firstOrNull { it.id == selectedSemesterFilterId } ?: activeSemester
                                    if (sem.id == activeSemester.id) "${sem.name} (当前)" else sem.name
                                }
                                Box {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier.clickable { showSemesterMenu = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = currentSemLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                Icons.Default.KeyboardArrowDown,
                                                contentDescription = "切换学期",
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showSemesterMenu,
                                        onDismissRequest = { showSemesterMenu = false }
                                    ) {
                                        semesters.forEach { sem ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(if (sem.id == activeSemester.id) "${sem.name}（课表当前学期）" else sem.name)
                                                },
                                                onClick = {
                                                    selectedSemesterFilterId = sem.id
                                                    filterCourse = "全部"
                                                    jointStudyCourse = null
                                                    showSemesterMenu = false
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("全部学期") },
                                            onClick = {
                                                selectedSemesterFilterId = "ALL"
                                                filterCourse = "全部"
                                                jointStudyCourse = null
                                                showSemesterMenu = false
                                            }
                                        )
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                if (scopedEntries.size >= 2) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier.clickable { showMergeNotesDialog = true }
                                    ) {
                                        Text(
                                            text = "合并分段",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            // 全文搜索框（SQLite FTS4 检索）
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("搜索课程、考点、关键词...", style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            val filterPills = listOf("全部") + scopedEntries.map { it.note.courseName }.distinct()
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                filterPills.forEach { name ->
                                    val active = filterCourse == name
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.clickable {
                                            filterCourse = name
                                            if (name == "全部") jointStudyCourse = null
                                        }
                                    ) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            if (filterCourse != "全部") {
                                val courseNoteCount = scopedEntries.count { it.note.courseName == filterCourse }
                                if (courseNoteCount > 0) {
                                    val isJointActive = jointStudyCourse == filterCourse
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isJointActive) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = if (isJointActive) 0.7f else 0.38f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                jointStudyCourse = if (isJointActive) null else filterCourse
                                                if (jointStudyCourse != null && !isWide) {
                                                    mobileShowDetail = true
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = if (isJointActive) {
                                                        "联合学习进行中 · 《$filterCourse》（共 $courseNoteCount 节）"
                                                    } else {
                                                        "开启《$filterCourse》联合学习（汇总全部 $courseNoteCount 节）"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = if (isJointActive) "点击退出" else "进入 ›",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        if (filteredEntries.isEmpty()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
                                Text(
                                    text = "未找到匹配的知识点笔记",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                items(filteredEntries, key = { it.note.id }) { entry ->
                                    val note = entry.note
                                    val active = note.id == currentNote?.id
                                    val audioExists = audioExistsMap[note.id] == true
                                    val hasPendingJob = pendingJobs.any { it.noteId == note.id }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                jointStudyCourse = null
                                                selectedNoteId = note.id
                                                if (!isWide) mobileShowDetail = true
                                            }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (active) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(28.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = note.title,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = when {
                                                        hasPendingJob -> "处理中"
                                                        audioExists -> "录音"
                                                        else -> "笔记"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when {
                                                        hasPendingJob -> WarningAmber
                                                        audioExists -> MaterialTheme.colorScheme.primary
                                                        else -> SuccessGreen
                                                    }
                                                )
                                            }
                                            Text(
                                                text = "${note.courseName} · ${note.createdAtText}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                }
                            }
                        }
                    }
                }
            }

            if (isWide && showListPane && showDetailPane) {
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .fillMaxHeight()
                        .pointerInput(totalWidthPx) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                kbSplitFraction = (kbSplitFraction + dragAmount / totalWidthPx).coerceIn(0.20f, 0.48f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    )
                }
            }

            // 右侧主阅读区
            if (showDetailPane) {
                Column(
                    modifier = Modifier
                        .weight(if (isWide && showListPane) (1f - kbSplitFraction).coerceIn(0.52f, 0.80f) else 1f)
                        .fillMaxHeight()
                ) {
                    val activeJointCourse = jointStudyCourse?.takeIf { it.isNotBlank() && it != "全部" }
                    if (activeJointCourse != null) {
                        val jointCourseEntries = remember(scopedEntries, activeJointCourse) {
                            scopedEntries.filter { it.note.courseName == activeJointCourse }
                        }
                        val jointCourseNotes = remember(jointCourseEntries) {
                            jointCourseEntries.map { it.note }.sortedBy { it.createdAtText }
                        }
                        val jointSemId = resolveTargetSemesterIdForCourse(activeJointCourse)
                        val jointSemLabel = semesters.firstOrNull { it.id == jointSemId }?.name ?: activeSemester.name
                        val jointSavedSessions = resolveCourseStudySessions(jointSemId, activeJointCourse)
                        val jointDrafts = draftCourseStudyByCourse[activeJointCourse].orEmpty()
                        val jointActiveSavedId = activeSavedCourseSessIdByCourse[activeJointCourse]
                        val jointExcluded = excludedJointNoteIdsByCourse[activeJointCourse].orEmpty()

                        CourseJointStudyPane(
                            courseName = activeJointCourse,
                            semesterLabel = jointSemLabel,
                            courseNotes = jointCourseNotes,
                            excludedNoteIds = jointExcluded,
                            onToggleNoteIncluded = { nid ->
                                val prev = excludedJointNoteIdsByCourse[activeJointCourse].orEmpty()
                                val next = if (nid in prev) prev - nid else prev + nid
                                // 至少保留 1 节课参与联合学习
                                if (next.size < jointCourseNotes.size) {
                                    excludedJointNoteIdsByCourse[activeJointCourse] = next
                                } else {
                                    Toast.makeText(context, "至少需保留 1 节课参与联合学习", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onExitJointStudy = {
                                jointStudyCourse = null
                                if (!isWide && currentNote == null) mobileShowDetail = false
                            },
                            savedSessions = jointSavedSessions,
                            draftTurns = jointDrafts,
                            activeSavedSessionId = jointActiveSavedId,
                            streamingQa = streamingCourseQa,
                            qaDraft = noteQaDraft,
                            onQaDraftChange = { noteQaDraft = it },
                            quotedText = quotedAiText,
                            onQuoteText = { quotedAiText = it },
                            onClearQuote = { quotedAiText = null },
                            enableWeb = noteEnableWeb,
                            onToggleWeb = { noteEnableWeb = !noteEnableWeb },
                            enableThink = noteEnableThink,
                            onToggleThink = { noteEnableThink = !noteEnableThink },
                            pendingImagePath = pendingNoteImagePath,
                            onClearImage = { pendingNoteImagePath = null },
                            onCameraImage = ::launchNoteChatCameraCapture,
                            onRemoteCameraImage = {
                                remoteCaptureForNoteChatBox = true
                                showRemoteCaptureDialog = true
                            },
                            onGalleryImage = { noteChatImagePickerLauncher.launch("image/*") },
                            onPasteImage = ::pasteImageToNoteChatBox,
                            onSubmitAsk = { q -> submitCourseJointAsk(jointSemId, activeJointCourse, jointCourseNotes, q) },
                            onStopAsk = {
                                courseQaJob?.cancel()
                                courseQaJob = null
                                val partial = streamingCourseQa?.copy(isStreaming = false, statusLine = "已手动停止生成")
                                streamingCourseQa = null
                                if (partial != null && (partial.answerMarkdown.isNotBlank() || partial.reasoningMarkdown.isNotBlank())) {
                                    val sid = activeSavedCourseSessIdByCourse[activeJointCourse]
                                    if (sid != null) {
                                        AppRepository.updateCourseStudySessions(context, jointSemId, activeJointCourse) { prev ->
                                            prev.map { s -> if (s.id == sid) s.copy(turns = s.turns + partial) else s }
                                        }
                                    } else {
                                        draftCourseStudyByCourse[activeJointCourse] = draftCourseStudyByCourse[activeJointCourse].orEmpty() + partial
                                    }
                                }
                            },
                            onSaveDraftSession = { saveCurrentCourseDraftSession(jointSemId, activeJointCourse) },
                            onClearDraftSession = {
                                draftCourseStudyByCourse.remove(activeJointCourse)
                                activeSavedCourseSessIdByCourse.remove(activeJointCourse)
                            },
                            onOpenFreshWindow = {
                                courseQaJob?.cancel()
                                courseQaJob = null
                                streamingCourseQa = null
                                activeSavedCourseSessIdByCourse.remove(activeJointCourse)
                                draftCourseStudyByCourse.remove(activeJointCourse)
                            },
                            onSelectSavedSession = { sid -> activeSavedCourseSessIdByCourse[activeJointCourse] = sid },
                            onDeleteSavedSession = { sess ->
                                pendingDeleteCourseSession = Triple(jointSemId, activeJointCourse, sess)
                            },
                            onDeleteTurn = { qaId ->
                                val sid = activeSavedCourseSessIdByCourse[activeJointCourse]
                                if (sid != null) {
                                    AppRepository.updateCourseStudySessions(context, jointSemId, activeJointCourse) { prev ->
                                        prev.mapNotNull { s ->
                                            if (s.id != sid) s
                                            else s.copy(turns = s.turns.filterNot { it.id == qaId }).takeIf { it.turns.isNotEmpty() }
                                        }
                                    }
                                } else {
                                    val rem = draftCourseStudyByCourse[activeJointCourse].orEmpty().filterNot { it.id == qaId }
                                    if (rem.isEmpty()) draftCourseStudyByCourse.remove(activeJointCourse)
                                    else draftCourseStudyByCourse[activeJointCourse] = rem
                                }
                            }
                        )
                    } else if (currentNote == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("知识库暂无匹配笔记，录制完成后将永久沉淀到这里", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val activePendingJob = pendingJobs.find { it.noteId == currentNote.id }
                        val allClozeKeys = remember(parsedBlocksForNote) { collectAllClozeKeys(parsedBlocksForNote) }
                        val tocHeadings = remember(parsedBlocksForNote) { extractHeadingToc(parsedBlocksForNote) }
                        val hasSlides = currentNote.attachments.isNotEmpty()
                        val headerOffset = if (hasSlides) 1 else 0
                        val transcriptGrouping = remember(currentNote.id, currentNote.transcript) {
                            NoteExportEngine.groupTranscriptByTimeIntervals(currentNote.transcript)
                        }
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Column {
                                if (!isWide) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 12.dp, top = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = { mobileShowDetail = false }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("返回笔记列表")
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "${currentEntry.semesterName} · ${currentNote.courseName} · ${currentNote.createdAtText} · ${currentNote.room}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = currentNote.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when {
                                                activePendingJob != null -> "后台 WorkManager 队列处理中（${activePendingJob.state} · 支持断网自动续传）"
                                                hasLocalAudio -> "本地保留原始录音 (${currentNote.sizeMb}) · 删除录音不影响本笔记"
                                                else -> "纯文本永久入库 · 不依赖原始录音文件"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                activePendingJob != null -> WarningAmber
                                                hasLocalAudio -> MaterialTheme.colorScheme.primary
                                                else -> SuccessGreen
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (hasLocalAudio && (activePendingJob != null || currentNote.status.contains("失败") || currentNote.status.contains("排队"))) {
                                            OutlinedButton(
                                                onClick = {
                                                    TranscribeAndSummarizeWorker.enqueue(context, currentNote.id)
                                                    Toast.makeText(context, "已触发后台断点续传转写与总结", Toast.LENGTH_SHORT).show()
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.width(4.dp))
                                                Text("后台续传")
                                            }
                                        }
                                        if (focusReadingMode && isWide && subTab != 0) {
                                            IconButton(onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                focusReadingMode = false
                                            }) {
                                                Icon(
                                                    imageVector = Icons.Default.FullscreenExit,
                                                    contentDescription = "恢复侧栏",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (subTab == 0 || subTab == 1) {
                                            val toolsHighlight = (subTab == 0 && memorizeMode) || focusReadingMode || kotlin.math.abs(readingFontScale - 1.0f) > 0.03f
                                            Box {
                                                OutlinedButton(
                                                    onClick = { showReadingToolsMenu = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (toolsHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                                    )
                                                ) {
                                                    Icon(
                                                        Icons.Default.Tune,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp),
                                                        tint = if (toolsHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = if (subTab == 0 && memorizeMode) "挖空中" else "阅读",
                                                        color = if (toolsHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showReadingToolsMenu,
                                                    onDismissRequest = { showReadingToolsMenu = false }
                                                ) {
                                                    if (subTab == 0) {
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    if (memorizeMode) "关闭背诵挖空 (${revealedClozeKeys.size}/${allClozeKeys.size})"
                                                                    else "开启背诵挖空模式"
                                                                )
                                                            },
                                                            leadingIcon = {
                                                                Icon(
                                                                    imageVector = if (memorizeMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(18.dp),
                                                                    tint = if (memorizeMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            },
                                                            onClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                memorizeMode = !memorizeMode
                                                                if (!memorizeMode) revealedClozeKeys = emptySet()
                                                                showReadingToolsMenu = false
                                                            }
                                                        )
                                                        if (memorizeMode && allClozeKeys.isNotEmpty()) {
                                                            val allRevealed = revealedClozeKeys.size >= allClozeKeys.size
                                                            DropdownMenuItem(
                                                                text = { Text(if (allRevealed) "全部盖住挖空词" else "一键揭晓全部重点") },
                                                                leadingIcon = { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                                                                onClick = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    revealedClozeKeys = if (allRevealed) emptySet() else allClozeKeys
                                                                    showReadingToolsMenu = false
                                                                }
                                                            )
                                                        }
                                                        if (tocHeadings.isNotEmpty()) {
                                                            DropdownMenuItem(
                                                                text = { Text("章节目录速跳 (${tocHeadings.size})") },
                                                                leadingIcon = {
                                                                    Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, modifier = Modifier.size(18.dp))
                                                                },
                                                                onClick = {
                                                                    showReadingToolsMenu = false
                                                                    showTocMenu = true
                                                                }
                                                            )
                                                        }
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text(if (hasSlides) "插入课件/板书图 (${currentNote.attachments.size})" else "插入课件/板书图") },
                                                        leadingIcon = {
                                                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                                        },
                                                        onClick = {
                                                            showReadingToolsMenu = false
                                                            slideGalleryLauncher.launch("image/*")
                                                        }
                                                    )
                                                    if (isWide) {
                                                        DropdownMenuItem(
                                                            text = { Text(if (focusReadingMode) "恢复左侧笔记栏" else "专注全屏阅读") },
                                                            leadingIcon = {
                                                                Icon(
                                                                    imageVector = if (focusReadingMode) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            },
                                                            onClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                focusReadingMode = !focusReadingMode
                                                                showReadingToolsMenu = false
                                                            }
                                                        )
                                                    }
                                                    HorizontalDivider()
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text("字号", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                            listOf(0.9f to "小", 1.0f to "中", 1.15f to "大").forEach { (sc, lbl) ->
                                                                val sel = kotlin.math.abs(readingFontScale - sc) < 0.03f
                                                                Surface(
                                                                    shape = RoundedCornerShape(999.dp),
                                                                    color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                                                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                                                    modifier = Modifier.clickable { readingFontScale = sc }
                                                                ) {
                                                                    Text(
                                                                        text = lbl,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { showExportDialog = true },
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("导出")
                                        }
                                        OutlinedButton(
                                            enabled = !isSummarizing && !isRetranscribing,
                                            onClick = {
                                                rewriteNoteDocuments(
                                                    targetNote = currentNote,
                                                    mode = if (subTab == 1) "record" else "outline"
                                                )
                                            },
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                when {
                                                    isSummarizing -> "整理中..."
                                                    subTab == 1 -> "重写记录"
                                                    else -> "重写提纲"
                                                }
                                            )
                                        }
                                        val sameCourseCount = scopedEntries.count { it.note.courseName == currentNote.courseName }
                                        Box {
                                            IconButton(onClick = { showMoreActionsMenu = true }) {
                                                Icon(
                                                    Icons.Default.MoreVert,
                                                    contentDescription = "更多操作",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showMoreActionsMenu,
                                                onDismissRequest = { showMoreActionsMenu = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("同步重整「背诵提纲 + 课堂记录」") },
                                                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        rewriteNoteDocuments(currentNote, mode = "both")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("编辑标题与正文") },
                                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        showEditDialog = true
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("复制背诵版纯文本") },
                                                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        val cleanTxt = NoteExportEngine.toCleanPlainText(currentNote)
                                                        cm.setPrimaryClip(ClipData.newPlainText("KeJiPadNote", cleanTxt))
                                                        Toast.makeText(context, "已复制背诵版纯净笔记到剪贴板", Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                                if (sameCourseCount >= 2) {
                                                    DropdownMenuItem(
                                                        text = { Text("合并同课分段 ($sameCourseCount 节)") },
                                                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                        onClick = {
                                                            showMoreActionsMenu = false
                                                            showMergeNotesDialog = true
                                                        }
                                                    )
                                                }
                                                HorizontalDivider()
                                                if (hasLocalAudio) {
                                                    DropdownMenuItem(
                                                        text = { Text("删录音留笔记（释放空间）", color = WarningAmber) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.CleaningServices,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp),
                                                                tint = WarningAmber
                                                            )
                                                        },
                                                        onClick = {
                                                            showMoreActionsMenu = false
                                                            showDetachAudioConfirm = true
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("移入回收站", color = MaterialTheme.colorScheme.error) },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Default.Delete,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp),
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        softDeleteWithUndo(currentNote)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                val visibleTabIds = remember { listOf(0, 1, 3) }
                                val selectedTabPos = visibleTabIds.indexOf(subTab).takeIf { it >= 0 } ?: 0
                                PrimaryTabRow(
                                    selectedTabIndex = selectedTabPos,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                                ) {
                                    val savedSessCount = resolveSavedStudySessions(currentNote).size
                                    visibleTabIds.forEach { tabId ->
                                        val title = when (tabId) {
                                            0 -> "背诵提纲"
                                            1 -> "课堂记录"
                                            else -> "AI 陪学 ($savedSessCount)"
                                        }
                                        Tab(
                                            selected = subTab == tabId,
                                            onClick = { subTab = tabId },
                                            text = {
                                                Text(
                                                    text = title,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // 正文惰性渲染区（去除常驻阅读条，给正文留出最大阅读空间）
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(if (subTab == 3) 8.dp else 14.dp)
                        ) {
                            when (subTab) {
                                0 -> {
                                    val palette = resolvePaperPalette(settings.noteHighlightColorHex)

                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // 仅在主动开启「背诵挖空模式」时显示超薄快捷条，常规阅读完全不占位
                                        if (memorizeMode) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.VisibilityOff,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        text = "背诵挖空中 (${revealedClozeKeys.size}/${allClozeKeys.size}) · 点遮挡块揭晓/隐藏",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (allClozeKeys.isNotEmpty()) {
                                                        val allRevealed = revealedClozeKeys.size >= allClozeKeys.size
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = MaterialTheme.colorScheme.surface,
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                            modifier = Modifier.clickable {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                revealedClozeKeys = if (allRevealed) emptySet() else allClozeKeys
                                                            }
                                                        ) {
                                                            Text(
                                                                text = if (allRevealed) "全部盖住" else "一键全显",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = MaterialTheme.colorScheme.surface,
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                        modifier = Modifier.clickable {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            memorizeMode = false
                                                            revealedClozeKeys = emptySet()
                                                        }
                                                    ) {
                                                        Text(
                                                            text = "退出",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Surface(
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            shape = RoundedCornerShape(18.dp),
                                            color = palette.paperBg,
                                            border = BorderStroke(1.dp, palette.borderColor)
                                        ) {
                                            RichNoteLazyColumn(
                                                markdown = currentNote.summaryMarkdown,
                                                onTimestampClick = ::seekToSec,
                                                modifier = Modifier.fillMaxSize(),
                                                listState = outlineListState,
                                                onBlocksReady = { parsedBlocksForNote = it },
                                                readingConfig = StudyReadingConfig(
                                                    memorizeMode = memorizeMode,
                                                    revealedClozeKeys = revealedClozeKeys,
                                                    onToggleCloze = { key ->
                                                        revealedClozeKeys = if (key in revealedClozeKeys) {
                                                            revealedClozeKeys - key
                                                        } else {
                                                            revealedClozeKeys + key
                                                        }
                                                    },
                                                    fontScale = readingFontScale,
                                                    highlightColorHex = settings.noteHighlightColorHex,
                                                    onAskSnippet = { snippet ->
                                                        quotedAiText = snippet
                                                        subTab = 3
                                                    }
                                                ),
                                                headerContent = if (hasSlides) {
                                                    {
                                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                            SlideAttachmentsStrip(
                                                                attachments = currentNote.attachments,
                                                                onTimestampClick = ::seekToSec,
                                                                recordedSpans = currentNote.recordedSpans,
                                                                analyzingSlideIds = analyzingSlideIds,
                                                                isBatchAnalyzing = isBatchAnalyzingSlides,
                                                                onAddFromGallery = { slideGalleryLauncher.launch("image/*") },
                                                                onAddFromCamera = ::launchCameraSlideCapture,
                                                                onAddFromRemoteCamera = {
                                                                remoteCaptureForNoteChatBox = false
                                                                showRemoteCaptureDialog = true
                                                            },
                                                                onAnalyzeSlide = ::analyzeSlideAttachment,
                                                                onBatchAnalyzeSlides = ::batchAnalyzeSlidesForCurrentNote,
                                                                onAppendAnalysisToSummary = ::appendSlideVisionToSummary,
                                                                onUpdateCaption = { attId, newCap ->
                                                                    val updated = currentNote.attachments.map {
                                                                        if (it.id == attId) it.copy(caption = newCap) else it
                                                                    }
                                                                    AppRepository.updateNoteAcrossSemesters(context, currentNote.copy(attachments = updated))
                                                                },
                                                                onDeleteAttachment = { attId ->
                                                                    val removed = currentNote.attachments.find { it.id == attId }
                                                                    removed?.imagePath?.let { runCatching { File(it).delete() } }
                                                                    AppRepository.updateNoteAcrossSemesters(
                                                                        context,
                                                                        currentNote.copy(attachments = currentNote.attachments.filterNot { it.id == attId })
                                                                    )
                                                                }
                                                            )
                                                            HorizontalDivider(color = palette.borderColor.copy(alpha = 0.6f))
                                                        }
                                                    }
                                                } else null
                                            )
                                        }
                                    }
                                }

                                1 -> {
                                    val palette = resolvePaperPalette(settings.noteHighlightColorHex)
                                    val intervalBlocks = transcriptGrouping.blocks
                                    val intervalHint = when {
                                        transcriptGrouping.intervalSec <= 0 -> "智能分段"
                                        transcriptGrouping.intervalSec % 60 == 0 -> "每段约 ${transcriptGrouping.intervalSec / 60} 分钟"
                                        else -> "每段约 ${transcriptGrouping.intervalSec} 秒"
                                    }
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            QaTogglePill(
                                                text = "课堂记录正文",
                                                selected = recordSubMode == 0,
                                                onClick = { recordSubMode = 0 }
                                            )
                                            QaTogglePill(
                                                text = "原始逐字稿 (${intervalBlocks.size})",
                                                selected = recordSubMode == 1,
                                                onClick = { recordSubMode = 1 }
                                            )
                                            QaTogglePill(
                                                text = "课件与锚点 (${currentNote.attachments.size + currentNote.anchors.size})",
                                                selected = recordSubMode == 2,
                                                onClick = { recordSubMode = 2 }
                                            )
                                        }
                                        when (recordSubMode) {
                                            0 -> {
                                                if (currentNote.lectureRecordMarkdown.isBlank()) {
                                                    Surface(
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                        shape = RoundedCornerShape(18.dp),
                                                        color = palette.paperBg,
                                                        border = BorderStroke(1.dp, palette.borderColor)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.fillMaxSize().padding(24.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.Center
                                                        ) {
                                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
                                                            Spacer(Modifier.height(10.dp))
                                                            Text("该历史笔记暂未单独生成「课堂记录」", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                            Spacer(Modifier.height(6.dp))
                                                            Text(
                                                                "可基于原始 ASR 逐字稿与课件 OCR 生成一份不压缩细节、保留讲授过程的课堂记录，或直接切换上方查看原始逐字稿。",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            Spacer(Modifier.height(14.dp))
                                                            Button(
                                                                enabled = !isSummarizing && !isRetranscribing,
                                                                onClick = { rewriteNoteDocuments(currentNote, mode = "record") },
                                                                shape = RoundedCornerShape(KeJiRadius.Control)
                                                            ) {
                                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                                Spacer(Modifier.width(6.dp))
                                                                Text(if (isSummarizing) "正在生成课堂记录..." else "立即生成「课堂记录」")
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    Surface(
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                        shape = RoundedCornerShape(18.dp),
                                                        color = palette.paperBg,
                                                        border = BorderStroke(1.dp, palette.borderColor)
                                                    ) {
                                                        RichNoteLazyColumn(
                                                            markdown = currentNote.lectureRecordMarkdown,
                                                            onTimestampClick = ::seekToSec,
                                                            modifier = Modifier.fillMaxSize(),
                                                            readingConfig = StudyReadingConfig(
                                                                memorizeMode = false,
                                                                fontScale = readingFontScale,
                                                                highlightColorHex = settings.noteHighlightColorHex,
                                                                onAskSnippet = { snippet ->
                                                                    quotedAiText = snippet
                                                                    subTab = 3
                                                                }
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                            2 -> {
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                ) {
                                                    SlideAttachmentsStrip(
                                                        attachments = currentNote.attachments,
                                                        onTimestampClick = ::seekToSec,
                                                        recordedSpans = currentNote.recordedSpans,
                                                        analyzingSlideIds = analyzingSlideIds,
                                                        isBatchAnalyzing = isBatchAnalyzingSlides,
                                                        onAddFromGallery = { slideGalleryLauncher.launch("image/*") },
                                                        onAddFromCamera = ::launchCameraSlideCapture,
                                                        onAddFromRemoteCamera = {
                                                            remoteCaptureForNoteChatBox = false
                                                            showRemoteCaptureDialog = true
                                                        },
                                                        onAnalyzeSlide = ::analyzeSlideAttachment,
                                                        onBatchAnalyzeSlides = ::batchAnalyzeSlidesForCurrentNote,
                                                        onAppendAnalysisToSummary = ::appendSlideVisionToSummary,
                                                        onUpdateCaption = { attId, newCap ->
                                                            val updated = currentNote.attachments.map {
                                                                if (it.id == attId) it.copy(caption = newCap) else it
                                                            }
                                                            AppRepository.updateNoteAcrossSemesters(context, currentNote.copy(attachments = updated))
                                                        },
                                                        onDeleteAttachment = { attId ->
                                                            val removed = currentNote.attachments.find { it.id == attId }
                                                            removed?.imagePath?.let { runCatching { File(it).delete() } }
                                                            AppRepository.updateNoteAcrossSemesters(
                                                                context,
                                                                currentNote.copy(attachments = currentNote.attachments.filterNot { it.id == attId })
                                                            )
                                                        },
                                                        modifier = Modifier.padding(14.dp)
                                                    )
                                                }
                                                if (currentNote.anchors.isEmpty()) {
                                                    Text("本节课暂无标记的重点时间戳。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                } else {
                                                    LazyColumn(
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        items(currentNote.anchors) { anchor ->
                                                            Surface(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                shape = RoundedCornerShape(14.dp),
                                                                color = MaterialTheme.colorScheme.surface,
                                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.padding(14.dp),
                                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Text(anchor.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                                                    Spacer(Modifier.width(12.dp))
                                                                    OutlinedButton(onClick = { seekToSec(anchor.timeSec) }, shape = RoundedCornerShape(8.dp)) {
                                                                        Text(
                                                                            "▶ ${RecordedSpanMapper.formatDualTimestamp(anchor.timeSec, currentNote.recordedSpans)}",
                                                                            fontFamily = FontFamily.Monospace
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            else -> {
                                                FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val isFullPrecision = currentNote.metricsText.contains("全量高精度")
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "共 ${intervalBlocks.size} 个时间区间（聚合 ${currentNote.transcript.size} 句 · $intervalHint · 点时间跳播）",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = when {
                                                        isFullPrecision -> "来源：${settings.asrModel.substringAfterLast('/')} 全量高精度重转写"
                                                        hasLocalAudio -> "提示：若当前为实时流文稿且错字偏多，可点右侧用「${settings.asrModel.substringAfterLast('/')}」全量重转写"
                                                        else -> "来源：本地文稿"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isFullPrecision) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (intervalBlocks.isNotEmpty()) {
                                                    QaTogglePill(
                                                        text = if (autoFollowTranscript) "✓ 播放跟随" else "跟随:关",
                                                        selected = autoFollowTranscript,
                                                        onClick = { autoFollowTranscript = !autoFollowTranscript }
                                                    )
                                                }
                                                if (hasLocalAudio) {
                                                    OutlinedButton(
                                                        enabled = !isRetranscribing && !isSummarizing,
                                                        onClick = { retranscribeNoteAudio(currentNote, alsoRewriteOutline = false) },
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(if (isRetranscribing) "高精度重转写中..." else "高精度重转写(全量)")
                                                    }
                                                }
                                                if (currentNote.transcript.isNotEmpty()) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                            val rawTxt = NoteExportEngine.toAsrTranscriptText(currentNote, includeTimestamps = true)
                                                            cm.setPrimaryClip(ClipData.newPlainText("KeJiPadTranscript", rawTxt))
                                                            Toast.makeText(context, "已复制 ASR 逐字稿到剪贴板", Toast.LENGTH_SHORT).show()
                                                        },
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("复制逐字稿")
                                                    }
                                                    Button(
                                                        onClick = {
                                                            runCatching {
                                                                val outFile = CourseStorageManager.createExportFile(
                                                                    context = context,
                                                                    semesterName = currentEntry.semesterName,
                                                                    courseName = currentNote.courseName,
                                                                    baseTitle = "${currentNote.title}_ASR逐字稿",
                                                                    ext = "txt"
                                                                )
                                                                outFile.outputStream().use {
                                                                    NoteExportEngine.exportTranscriptToTxt(it, currentNote, includeTimestamps = true)
                                                                }
                                                                CourseStorageManager.syncToPublicDocuments(
                                                                    context = context,
                                                                    sourceFile = outFile,
                                                                    semesterName = currentEntry.semesterName,
                                                                    courseName = currentNote.courseName,
                                                                    mimeType = "text/plain"
                                                                )
                                                                outFile
                                                            }.onSuccess { file ->
                                                                Toast.makeText(
                                                                    context,
                                                                    "已导出逐字稿至 文档/课记Pad/${currentEntry.semesterName}/${currentNote.courseName}/${file.name}",
                                                                    Toast.LENGTH_LONG
                                                                ).show()
                                                                CourseStorageManager.shareFile(context, file, "text/plain")
                                                            }.onFailure { err ->
                                                                Toast.makeText(context, "导出逐字稿失败：${err.message}", Toast.LENGTH_LONG).show()
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(10.dp)
                                                    ) {
                                                        Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("导出 .txt")
                                                    }
                                                }
                                            }
                                        }
                                        if (intervalBlocks.isEmpty()) {
                                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = if (hasLocalAudio) "当前暂无逐字稿，可点击上方「高精度重转写(全量)」直接从本地录音提取。" else "暂无逐字稿（可点左下 + 贴入文本整理）。",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        } else {
                                            val activeBlockIdx = remember(intervalBlocks, playPosSec) {
                                                intervalBlocks.indexOfLast { it.startSec <= playPosSec }
                                            }
                                            LaunchedEffect(activeBlockIdx, isPlaying, autoFollowTranscript) {
                                                if (isPlaying && autoFollowTranscript && activeBlockIdx >= 0) {
                                                    runCatching {
                                                        transcriptListState.animateScrollToItem((activeBlockIdx - 1).coerceAtLeast(0))
                                                    }
                                                }
                                            }
                                            LazyColumn(
                                                state = transcriptListState,
                                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                itemsIndexed(intervalBlocks) { bIdx, block ->
                                                    val isCurrentBlock = (isPlaying || playPosSec > 0) && bIdx == activeBlockIdx
                                                    val activeInBlockIdx = if (isCurrentBlock) {
                                                        block.segments.indexOfLast { it.timeSec <= playPosSec }
                                                    } else -1
                                                    val rangeLabel = if (block.endSec > block.startSec) {
                                                        "${formatMmSs(block.startSec)}-${formatMmSs(block.endSec)}"
                                                    } else {
                                                        formatMmSs(block.startSec)
                                                    }
                                                    val isFocusedBlock = focusedSegment?.let {
                                                        it.timeSec == block.startSec && it.text.endsWith(block.combinedText)
                                                    } == true
                                                    val primaryColor = MaterialTheme.colorScheme.primary
                                                    val paragraphText = remember(block, activeInBlockIdx, primaryColor) {
                                                        buildAnnotatedString {
                                                            var lastCh: Char? = null
                                                            block.segments.forEachIndexed { sIdx, seg ->
                                                                val clean = seg.text.trim()
                                                                if (clean.isBlank()) return@forEachIndexed
                                                                if (lastCh != null && lastCh !in "。！？；：.!?;:") {
                                                                    append(" ")
                                                                }
                                                                if (sIdx == activeInBlockIdx) {
                                                                    withStyle(
                                                                        SpanStyle(
                                                                            color = primaryColor,
                                                                            background = primaryColor.copy(alpha = 0.14f),
                                                                            fontWeight = FontWeight.Medium
                                                                        )
                                                                    ) { append(clean) }
                                                                } else {
                                                                    append(clean)
                                                                }
                                                                lastCh = clean.lastOrNull()
                                                            }
                                                        }
                                                    }
                                                    Surface(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = if (isCurrentBlock) {
                                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surface
                                                        },
                                                        border = BorderStroke(
                                                            width = if (isCurrentBlock || isFocusedBlock) 1.5.dp else 1.dp,
                                                            color = if (isCurrentBlock || isFocusedBlock) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.outlineVariant
                                                            }
                                                        )
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(14.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                            verticalAlignment = Alignment.Top
                                                        ) {
                                                            val wallStartLabel = RecordedSpanMapper.audioOffsetToWallMillis(
                                                                audioSec = block.startSec,
                                                                spans = currentNote.recordedSpans
                                                            )?.let { RecordedSpanMapper.formatWallClockHHmm(it) }.orEmpty()
                                                            Surface(
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = if (isCurrentBlock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                                                border = BorderStroke(1.dp, if (isCurrentBlock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                                                modifier = Modifier.clickable { seekToSec(block.startSec) }
                                                            ) {
                                                                Column(
                                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                                ) {
                                                                    Text(
                                                                        text = rangeLabel,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        fontFamily = FontFamily.Monospace,
                                                                        color = if (isCurrentBlock) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                                                                    )
                                                                    if (wallStartLabel.isNotBlank()) {
                                                                        Text(
                                                                            text = wallStartLabel,
                                                                            style = MaterialTheme.typography.labelSmall,
                                                                            fontFamily = FontFamily.Monospace,
                                                                            color = if (isCurrentBlock) {
                                                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                                                            } else {
                                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                                            }
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            Text(
                                                                text = paragraphText,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Surface(
                                                                shape = RoundedCornerShape(999.dp),
                                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                                                modifier = Modifier.clickable {
                                                                    if (activeSavedSessionIdByNote[currentNote.id] != null) {
                                                                        activeSavedSessionIdByNote.remove(currentNote.id)
                                                                    }
                                                                    focusedSegment = TranscriptSegment(
                                                                        timeSec = block.startSec,
                                                                        text = "[$rangeLabel] ${block.combinedText}"
                                                                    )
                                                                    subTab = 3
                                                                }
                                                            ) {
                                                                Text(
                                                                    text = "问 AI",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                                }
                                            }
                                        }
                                    }
                                }

                                else -> {
                                    // 第 4 标签：全域单流舒展布局（超薄顶栏 + 同一 LazyColumn 内展开记录按钮/对话 + 紧凑输入区）
                                    val savedSessions = remember(currentNote) { resolveSavedStudySessions(currentNote) }
                                    val activeSavedId = activeSavedSessionIdByNote[currentNote.id]
                                    val activeSavedSession = savedSessions.firstOrNull {
                                        it.id == activeSavedId && it.id != LEGACY_IN_CLASS_SESSION_ID
                                    }
                                    val windowTurns = if (activeSavedSession != null) {
                                        activeSavedSession.turns
                                    } else {
                                        draftSessionsByNote[currentNote.id].orEmpty()
                                    }
                                    val allDisplayQa = remember(windowTurns, streamingNoteQa) {
                                        if (streamingNoteQa != null) windowTurns + streamingNoteQa!! else windowTurns
                                    }
                                    val qaScrollState = rememberLazyListState()
                                    val lastTurnId = allDisplayQa.lastOrNull()?.id
                                    val streamProgressTick = (streamingNoteQa?.answerMarkdown?.length ?: 0) +
                                        (streamingNoteQa?.reasoningMarkdown?.length ?: 0)
                                    var qaFollowBottom by remember(currentNote.id, activeSavedId) { mutableStateOf(true) }
                                    var showPresetMenu by remember { mutableStateOf(false) }
                                    val allPromptPresets = remember(settings.customPromptPresets) {
                                        PromptDefaults.allPresets(settings.customPromptPresets)
                                    }
                                    val activePresetName = remember(allPromptPresets, settings.activePromptPresetId) {
                                        allPromptPresets.firstOrNull { it.id == settings.activePromptPresetId }?.name
                                            ?: if (settings.activePromptPresetId == "custom_live") "自定义规则" else "通用默认"
                                    }

                                    // 监听用户手势拖动：一旦向上滑离底部，立即让出控制权，允许边输出边上下自由翻阅；回到底部则恢复自动跟随
                                    LaunchedEffect(qaScrollState) {
                                        snapshotFlow {
                                            qaScrollState.isScrollInProgress to qaScrollState.canScrollForward
                                        }.collect { (inProgress, canForward) ->
                                            if (inProgress) {
                                                qaFollowBottom = !canForward
                                            }
                                        }
                                    }
                                    LaunchedEffect(lastTurnId) {
                                        if (lastTurnId != null) {
                                            qaFollowBottom = true
                                        }
                                    }
                                    val bottomSentinelIndex = (if (savedSessions.isNotEmpty()) 2 + savedSessions.size else 0) +
                                        (if (allDisplayQa.isEmpty()) 1 else allDisplayQa.size)
                                    LaunchedEffect(allDisplayQa.size, streamProgressTick, qaFollowBottom, bottomSentinelIndex) {
                                        if (qaFollowBottom && allDisplayQa.isNotEmpty()) {
                                            qaScrollState.scrollToItem(bottomSentinelIndex)
                                        }
                                    }

                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            // 1) 超紧凑单行状态 & 归档 & 场景预设栏（仅 ~38dp）
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (activeSavedSession != null) {
                                                        "续问「${activeSavedSession.title}」"
                                                    } else if (windowTurns.isNotEmpty()) {
                                                        "当前草稿 (${windowTurns.size}轮 · 未保存)"
                                                    } else {
                                                        "新建陪学窗口"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (activeSavedSession != null) SuccessGreen else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Box {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = MaterialTheme.colorScheme.background,
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                        modifier = Modifier.clickable { showPresetMenu = true }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Text(
                                                                text = activePresetName.take(8),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1
                                                            )
                                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "切换场景提示词预设", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                    DropdownMenu(
                                                        expanded = showPresetMenu,
                                                        onDismissRequest = { showPresetMenu = false }
                                                    ) {
                                                        allPromptPresets.forEach { preset ->
                                                            val sel = settings.activePromptPresetId == preset.id
                                                            DropdownMenuItem(
                                                                text = { Text(preset.name, style = MaterialTheme.typography.bodySmall, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal) },
                                                                leadingIcon = {
                                                                    if (sel) Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                                                },
                                                                onClick = {
                                                                    showPresetMenu = false
                                                                    AppRepository.updateSettings(
                                                                        context,
                                                                        settings.copy(
                                                                            activePromptPresetId = preset.id,
                                                                            summaryPrompt = preset.summaryPrompt,
                                                                            companionPrompt = preset.companionPrompt,
                                                                            floatingPrompt = preset.floatingPrompt
                                                                        ),
                                                                        reschedule = false
                                                                    )
                                                                    Toast.makeText(context, "已切换 AI 场景为「${preset.name}」", Toast.LENGTH_SHORT).show()
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                                if (activeSavedSession == null) {
                                                    val canSave = windowTurns.isNotEmpty() && streamingNoteQa?.isStreaming != true
                                                    if (canSave) {
                                                        Button(
                                                            onClick = { saveCurrentDraftSession(currentNote) },
                                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                            modifier = Modifier.height(28.dp),
                                                            shape = RoundedCornerShape(999.dp)
                                                        ) {
                                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                                                            Spacer(Modifier.width(3.dp))
                                                            Text("保存记录", style = MaterialTheme.typography.labelSmall)
                                                        }
                                                    }
                                                    if (windowTurns.isNotEmpty() && streamingNoteQa?.isStreaming != true) {
                                                        TextButton(
                                                            onClick = { openFreshCompanionWindow(currentNote.id) },
                                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                            modifier = Modifier.height(28.dp)
                                                        ) {
                                                            Text("清空", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                                if (windowTurns.isNotEmpty() || activeSavedSession != null) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val hasUnsaved = activeSavedSession == null &&
                                                                draftSessionsByNote[currentNote.id].orEmpty().isNotEmpty()
                                                            if (hasUnsaved) {
                                                                showUnsavedNewWindowDialog = true
                                                            } else {
                                                                openFreshCompanionWindow(currentNote.id)
                                                            }
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                                        modifier = Modifier.height(28.dp),
                                                        shape = RoundedCornerShape(999.dp)
                                                    ) {
                                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                                                        Spacer(Modifier.width(2.dp))
                                                        Text("新开窗口", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                                            // 2) 全域单一流畅滚动区 + 底部哨兵锚点 + 悬浮回底快捷按钮
                                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                                LazyColumn(
                                                    state = qaScrollState,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                if (savedSessions.isNotEmpty()) {
                                                    item(key = "__saved_header__") {
                                                        Text(
                                                            text = "已保存的陪学记录 (${savedSessions.size}) · 点击展开/收起",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    items(savedSessions, key = { "saved_${it.id}" }) { sess ->
                                                        val isExpanded = expandedSavedSessionId == sess.id
                                                        Surface(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = if (isExpanded) {
                                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                                                            } else {
                                                                MaterialTheme.colorScheme.background
                                                            },
                                                            border = BorderStroke(
                                                                1.dp,
                                                                if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                                                else MaterialTheme.colorScheme.outlineVariant
                                                            )
                                                        ) {
                                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                                Row(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .clickable {
                                                                            expandedSavedSessionId = if (isExpanded) null else sess.id
                                                                        }
                                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Icon(
                                                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                                        contentDescription = if (isExpanded) "收起" else "展开",
                                                                        modifier = Modifier.size(16.dp),
                                                                        tint = MaterialTheme.colorScheme.primary
                                                                    )
                                                                    Text(
                                                                        text = "${sess.createdAtText.ifBlank { "已保存" }} · ${sess.title}",
                                                                        style = MaterialTheme.typography.labelMedium,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                        modifier = Modifier.weight(1f)
                                                                    )
                                                                    Text(
                                                                        text = "${sess.turns.size}轮",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.primary
                                                                    )
                                                                    if (sess.id != LEGACY_IN_CLASS_SESSION_ID && isExpanded) {
                                                                        Surface(
                                                                            shape = RoundedCornerShape(999.dp),
                                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                                            modifier = Modifier.clickable {
                                                                                activeSavedSessionIdByNote[currentNote.id] = sess.id
                                                                                expandedSavedSessionId = null
                                                                            }
                                                                        ) {
                                                                            Text(
                                                                                text = "在此续问",
                                                                                style = MaterialTheme.typography.labelSmall,
                                                                                color = MaterialTheme.colorScheme.primary,
                                                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                                            )
                                                                        }
                                                                    }
                                                                    Spacer(Modifier.width(8.dp))
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .size(28.dp)
                                                                            .clip(RoundedCornerShape(8.dp))
                                                                            .clickable { pendingDeleteStudySession = currentNote to sess },
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        Icon(
                                                                            Icons.Default.Delete,
                                                                            contentDescription = "删除记录",
                                                                            modifier = Modifier.size(14.dp),
                                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                                        )
                                                                    }
                                                                }
                                                                if (isExpanded) {
                                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                                    Column(
                                                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                                    ) {
                                                                        sess.turns.forEach { turn ->
                                                                            QaAnnotationCard(
                                                                                entry = turn,
                                                                                recordedSpans = currentNote.recordedSpans,
                                                                                onTimestampClick = ::seekToSec,
                                                                                onDelete = null,
                                                                                onQuoteText = { quotedAiText = it }
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    item(key = "__divider_cur__") {
                                                        HorizontalDivider(
                                                            modifier = Modifier.padding(vertical = 2.dp),
                                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                                        )
                                                    }
                                                }

                                                if (allDisplayQa.isEmpty()) {
                                                    item(key = "__empty_prompt__") {
                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(vertical = 18.dp, horizontal = 12.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                                                            Text("当前窗口可直接开始提问与追问", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                            Text(
                                                                text = "结合本课全量转写（可选关联近 3 节 1M 上下文）；回答满意后点击顶栏「保存记录」归档即可。",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                            FlowRow(
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                listOf(
                                                                    "帮我用通俗逻辑串一遍这节课核心知识链",
                                                                    "整理本课最容易考的选择/简答对比点",
                                                                    "结合课上逐字稿，指出老师反复强调的难点"
                                                                ).forEach { promptPreset ->
                                                                    QaTogglePill(
                                                                        text = promptPreset,
                                                                        selected = false,
                                                                        onClick = { submitNoteCompanionAsk(currentNote, promptPreset) }
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    items(allDisplayQa, key = { it.id }) { qa ->
                                                        QaAnnotationCard(
                                                            entry = qa,
                                                            recordedSpans = currentNote.recordedSpans,
                                                            onTimestampClick = ::seekToSec,
                                                            onQuoteText = { quotedAiText = it },
                                                            onDelete = if (!qa.isStreaming) {
                                                                {
                                                                    if (activeSavedSession != null) {
                                                                        val latestNote = AppRepository.allNotesWithSemester()
                                                                            .firstOrNull { it.second.id == currentNote.id }?.second ?: currentNote
                                                                        val updated = latestNote.aiStudySessions.mapNotNull { s ->
                                                                            if (s.id != activeSavedSession.id) s
                                                                            else s.copy(turns = s.turns.filterNot { it.id == qa.id }).takeIf { it.turns.isNotEmpty() }
                                                                        }
                                                                        AppRepository.updateNoteAcrossSemesters(context, latestNote.copy(aiStudySessions = updated))
                                                                        if (updated.none { it.id == activeSavedSession.id }) {
                                                                            activeSavedSessionIdByNote.remove(currentNote.id)
                                                                        }
                                                                    } else {
                                                                        val remaining = draftSessionsByNote[currentNote.id].orEmpty().filterNot { it.id == qa.id }
                                                                        if (remaining.isEmpty()) draftSessionsByNote.remove(currentNote.id)
                                                                        else draftSessionsByNote[currentNote.id] = remaining
                                                                    }
                                                                }
                                                            } else null
                                                        )
                                                    }
                                                }
                                                item(key = "__bottom_anchor__") {
                                                    Spacer(Modifier.height(1.dp))
                                                }
                                            }
                                                if (!qaFollowBottom && qaScrollState.canScrollForward) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = MaterialTheme.colorScheme.surface,
                                                        tonalElevation = 4.dp,
                                                        shadowElevation = 4.dp,
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .padding(end = 14.dp, bottom = 12.dp)
                                                            .clickable {
                                                                qaFollowBottom = true
                                                                scope.launch {
                                                                    qaScrollState.scrollToItem(bottomSentinelIndex)
                                                                }
                                                            }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                Icons.Default.KeyboardArrowDown,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(15.dp),
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                            Text(
                                                                text = if (streamingNoteQa?.isStreaming == true) "回到底部 · 正在输出" else "回到底部",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            // 3) 超薄底部输入栏（选项单行横滑 + 紧凑输入框，省出最大化阅读高度）
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (!pendingNoteImagePath.isNullOrBlank()) {
                                                    val stagedBitmap = remember(pendingNoteImagePath) {
                                                        runCatching {
                                                            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                                            BitmapFactory.decodeFile(pendingNoteImagePath, opts)?.asImageBitmap()
                                                        }.getOrNull()
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                        ) {
                                                            if (stagedBitmap != null) {
                                                                Image(
                                                                    bitmap = stagedBitmap,
                                                                    contentDescription = "待发送图片",
                                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                                    modifier = Modifier
                                                                        .size(38.dp)
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                )
                                                            }
                                                            Text(
                                                                text = "已停驻待提问图片（可直接点发送识图，或补充文字）",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            IconButton(
                                                                onClick = { pendingNoteImagePath = null },
                                                                modifier = Modifier.size(26.dp)
                                                            ) {
                                                                Icon(Icons.Default.Close, contentDescription = "移除图片", modifier = Modifier.size(16.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                                var showNoteQaAttachMenu by remember { mutableStateOf(false) }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    QaTogglePill(
                                                        text = if (includeMultiLesson) "✓ 近3节(1M)" else "+近3节(1M)",
                                                        selected = includeMultiLesson,
                                                        onClick = { includeMultiLesson = !includeMultiLesson }
                                                    )
                                                    QaTogglePill(
                                                        text = if (noteEnableWeb) "✓ 联网" else "联网:关",
                                                        selected = noteEnableWeb,
                                                        onClick = { noteEnableWeb = !noteEnableWeb }
                                                    )
                                                    QaTogglePill(
                                                        text = if (noteEnableThink) "✓ 思考:开" else "思考:关",
                                                        selected = noteEnableThink,
                                                        onClick = { noteEnableThink = !noteEnableThink }
                                                    )
                                                    focusedSegment?.let { seg ->
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                            modifier = Modifier.clickable { focusedSegment = null }
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text(
                                                                    text = "片段 [${formatMmSs(seg.timeSec)}] ✕",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.primary
                                                                )
                                                            }
                                                        }
                                                    }
                                                    quotedAiText?.takeIf { it.isNotBlank() }?.let { qSnippet ->
                                                        Surface(
                                                            shape = RoundedCornerShape(999.dp),
                                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                            modifier = Modifier.clickable { quotedAiText = null }
                                                        ) {
                                                            Text(
                                                                text = "❝ 引用「${qSnippet.replace('\n', ' ').take(20)}」 ✕",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }
                                                }

                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box {
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = MaterialTheme.colorScheme.background,
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                            modifier = Modifier.size(40.dp).clickable { showNoteQaAttachMenu = true }
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    Icons.Default.Add,
                                                                    contentDescription = "插图或拍照提问",
                                                                    modifier = Modifier.size(20.dp),
                                                                    tint = MaterialTheme.colorScheme.primary
                                                                )
                                                            }
                                                        }
                                                        DropdownMenu(
                                                            expanded = showNoteQaAttachMenu,
                                                            onDismissRequest = { showNoteQaAttachMenu = false }
                                                        ) {
                                                            DropdownMenuItem(
                                                                text = { Text("📷 拍照提问") },
                                                                onClick = {
                                                                    showNoteQaAttachMenu = false
                                                                    launchNoteChatCameraCapture()
                                                                }
                                                            )
                                                            DropdownMenuItem(
                                                                text = { Text("📱 手机协同拍摄传图") },
                                                                onClick = {
                                                                    showNoteQaAttachMenu = false
                                                                    remoteCaptureForNoteChatBox = true
                                                                    showRemoteCaptureDialog = true
                                                                }
                                                            )
                                                            DropdownMenuItem(
                                                                text = { Text("🖼 从相册选图提问") },
                                                                onClick = {
                                                                    showNoteQaAttachMenu = false
                                                                    noteChatImagePickerLauncher.launch("image/*")
                                                                }
                                                            )
                                                            DropdownMenuItem(
                                                                text = { Text("📋 粘贴剪贴板图片") },
                                                                onClick = {
                                                                    showNoteQaAttachMenu = false
                                                                    pasteImageToNoteChatBox()
                                                                }
                                                            )
                                                        }
                                                    }
                                                    OutlinedTextField(
                                                        value = noteQaDraft,
                                                        onValueChange = { noteQaDraft = it },
                                                        placeholder = {
                                                            Text(
                                                                when {
                                                                    !pendingNoteImagePath.isNullOrBlank() -> "可选：补充对图片的提问，或直接点发送…"
                                                                    focusedSegment != null -> "针对 [${formatMmSs(focusedSegment!!.timeSec)}] 提问…"
                                                                    else -> "向 DeepSeek 提问本课难点或追问…"
                                                                },
                                                                style = MaterialTheme.typography.bodySmall
                                                            )
                                                        },
                                                        maxLines = 3,
                                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                                        keyboardActions = KeyboardActions(
                                                            onSend = {
                                                                if (streamingNoteQa?.isStreaming != true && (noteQaDraft.isNotBlank() || !pendingNoteImagePath.isNullOrBlank())) {
                                                                    val q = noteQaDraft
                                                                    noteQaDraft = ""
                                                                    submitNoteCompanionAsk(currentNote, q)
                                                                }
                                                            }
                                                        ),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (streamingNoteQa?.isStreaming == true) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                noteQaJob?.cancel()
                                                                noteQaJob = null
                                                                val partial = streamingNoteQa?.copy(
                                                                    isStreaming = false,
                                                                    statusLine = "已手动停止生成"
                                                                )
                                                                streamingNoteQa = null
                                                                if (partial != null &&
                                                                    (partial.answerMarkdown.isNotBlank() || partial.reasoningMarkdown.isNotBlank())
                                                                ) {
                                                                    if (activeSavedSession != null) {
                                                                        val latestNote = AppRepository.allNotesWithSemester()
                                                                            .firstOrNull { it.second.id == currentNote.id }?.second ?: currentNote
                                                                        val updated = latestNote.aiStudySessions.map { s ->
                                                                            if (s.id == activeSavedSession.id) s.copy(turns = s.turns + partial) else s
                                                                        }
                                                                        AppRepository.updateNoteAcrossSemesters(
                                                                            context,
                                                                            latestNote.copy(aiStudySessions = updated)
                                                                        )
                                                                    } else {
                                                                        val curDrafts = draftSessionsByNote[currentNote.id].orEmpty()
                                                                        draftSessionsByNote[currentNote.id] = curDrafts + partial
                                                                    }
                                                                }
                                                            },
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("停止", color = MaterialTheme.colorScheme.error)
                                                        }
                                                    } else {
                                                        Button(
                                                            onClick = {
                                                                val q = noteQaDraft
                                                                noteQaDraft = ""
                                                                submitNoteCompanionAsk(currentNote, q)
                                                            },
                                                            shape = RoundedCornerShape(12.dp)
                                                        ) {
                                                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("发送")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 仅当本地存在对应录音文件时展示音频回放条；AI 陪学页或手机窄屏未播放时自动收起为窄条释放阅读与输入高度
                        if (hasLocalAudio) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Surface(color = MaterialTheme.colorScheme.surface) {
                                val maxSec = currentNote.durationSec.coerceAtLeast(1)
                                if ((subTab == 3 || !isWide) && !isPlaying && !expandAudioInQa) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expandAudioInQa = true }
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                modifier = Modifier.size(22.dp).clickable {
                                                    expandAudioInQa = true
                                                    togglePlay()
                                                }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "播放本课录音",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "本课原声回放（${formatMmSs(playPosSec)} / ${formatMmSs(maxSec)} · 点击卡片内时间戳也可直达）",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "展开进度条",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowUp,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IconButton(
                                            onClick = { seekToSec((playPosSec - 10).coerceAtLeast(0)) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.Replay10, contentDescription = "快退10秒", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(36.dp).clickable { togglePlay() }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = "播放/暂停",
                                                    tint = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { seekToSec((playPosSec + 10).coerceAtMost(maxSec)) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.Forward10, contentDescription = "快进10秒", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(
                                            text = formatMmSs(if (isDraggingSlider) sliderPreviewSec else playPosSec),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Slider(
                                            value = (if (isDraggingSlider) sliderPreviewSec else playPosSec).toFloat().coerceIn(0f, maxSec.toFloat()),
                                            onValueChange = {
                                                isDraggingSlider = true
                                                sliderPreviewSec = it.toInt()
                                            },
                                            onValueChangeFinished = {
                                                isDraggingSlider = false
                                                seekToSec(sliderPreviewSec)
                                            },
                                            valueRange = 0f..maxSec.toFloat(),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = formatMmSs(maxSec),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.05f) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            } else {
                                                MaterialTheme.colorScheme.background
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.05f) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            ),
                                            modifier = Modifier.clickable { cyclePlaybackSpeed() }
                                        ) {
                                            val spdLabel = if (playbackSpeed == playbackSpeed.toInt().toFloat()) {
                                                "${playbackSpeed.toInt()}.0x"
                                            } else {
                                                "${playbackSpeed}x"
                                            }
                                            Text(
                                                text = spdLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.05f) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        if ((subTab == 3 || !isWide) && !isPlaying) {
                                            IconButton(
                                                onClick = { expandAudioInQa = false },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.KeyboardArrowDown,
                                                    contentDescription = "收起播放条",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // 章节目录跳转弹窗（支持几十节大纲流畅滚动检索）
                        if (showTocMenu && tocHeadings.isNotEmpty()) {
                            AlertDialog(
                                onDismissRequest = { showTocMenu = false },
                                title = { Text("章节目录 (${tocHeadings.size})", fontWeight = FontWeight.Bold) },
                                text = {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 420.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        items(tocHeadings, key = { it.first }) { (blockIdx, title) ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.background,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        showTocMenu = false
                                                        scope.launch {
                                                            outlineListState.animateScrollToItem(blockIdx + headerOffset)
                                                        }
                                                    }
                                            ) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showTocMenu = false }) { Text("关闭") }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    }

    // 导入个人知识库 JSON 备份预览与冲突合并弹窗
    backupPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = {
                backupPreview = null
                pendingBackupJson = null
            },
            title = { Text("恢复个人知识库备份", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "共包含 ${preview.totalNotesCount} 篇笔记（跨越 ${preview.semesterCount} 个学期）",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• 可直接新增导入：${preview.newNotesCount} 篇\n• 与现有知识库同 ID 冲突：${preview.conflictNotesCount} 篇\n• 涉及学期：${preview.semesterNames.joinToString("、")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (preview.conflictNotesCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { overwriteBackupConflicts = !overwriteBackupConflicts }
                        ) {
                            Checkbox(
                                checked = overwriteBackupConflicts,
                                onCheckedChange = { overwriteBackupConflicts = it }
                            )
                            Text("用备份覆盖本地同 ID 的已有笔记（默认保留本地版本仅补充新增）", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val raw = pendingBackupJson.orEmpty()
                    backupPreview = null
                    pendingBackupJson = null
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            AppRepository.importKnowledgeBackup(context, raw, overwriteBackupConflicts)
                        }
                        res.onSuccess { count ->
                            Toast.makeText(context, "知识库恢复完成，共写入/更新 $count 篇笔记", Toast.LENGTH_LONG).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "恢复失败：${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("确认导入合并") }
            },
            dismissButton = {
                TextButton(onClick = {
                    backupPreview = null
                    pendingBackupJson = null
                }) { Text("取消") }
            }
        )
    }

    pendingDeleteCourseSession?.let { (semId, targetCourse, targetSess) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCourseSession = null },
            title = { Text("删除联合学习记录？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "确认移除《$targetCourse》的联合陪学档案「${targetSess.title}」（共 ${targetSess.turns.size} 轮问答）？",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        AppRepository.updateCourseStudySessions(context, semId, targetCourse) { prev ->
                            prev.filterNot { it.id == targetSess.id }
                        }
                        if (activeSavedCourseSessIdByCourse[targetCourse] == targetSess.id) {
                            activeSavedCourseSessIdByCourse.remove(targetCourse)
                        }
                        pendingDeleteCourseSession = null
                        Toast.makeText(context, "已删除该条联合学习记录", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCourseSession = null }) { Text("取消") }
            }
        )
    }

    pendingDeleteStudySession?.let { (targetNote, targetSess) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteStudySession = null },
            title = { Text("删除陪学记录？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "确认移除「${targetSess.title}」（共 ${targetSess.turns.size} 轮问答）？移除后不可恢复。",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteSavedStudySession(targetNote, targetSess.id)
                        pendingDeleteStudySession = null
                        Toast.makeText(context, "已删除该条陪学记录", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteStudySession = null }) { Text("取消") }
            }
        )
    }

    // 确认仅删除录音保留笔记
    if (showDetachAudioConfirm && currentNote != null) {
        AlertDialog(
            onDismissRequest = { showDetachAudioConfirm = false },
            title = { Text("删除本地录音并保留笔记？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "此操作将仅删除「${currentNote.courseName}」的原始录音文件（释放 ${currentNote.sizeMb}），已整理好的结构化背诵笔记和文字逐字稿将永久保留在「个人知识库」中，随时可背诵与导出 PDF。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = {
                    runCatching { player?.release() }
                    player = null
                    isPlaying = false
                    AppRepository.detachNoteAudio(context, currentNote.id)
                    showDetachAudioConfirm = false
                    Toast.makeText(context, "已删除录音释放空间，笔记已永久保留在知识库", Toast.LENGTH_LONG).show()
                }) { Text("确认释放录音") }
            },
            dismissButton = {
                TextButton(onClick = { showDetachAudioConfirm = false }) { Text("取消") }
            }
        )
    }

    // 确认移入回收站（可随时还原）
    if (showDeleteNoteConfirm && currentNote != null) {
        AlertDialog(
            onDismissRequest = { showDeleteNoteConfirm = false },
            title = { Text("将笔记移入回收站？", fontWeight = FontWeight.Bold) },
            text = {
                Text("「${currentNote.title}」会移入知识库左上角的「回收站」（原录音文件暂保留，可随时一键还原或彻底销毁）。")
            },
            confirmButton = {
                Button(onClick = {
                    AppRepository.deleteNoteAcrossSemesters(context, currentNote.id)
                    showDeleteNoteConfirm = false
                    Toast.makeText(context, "已移入回收站，可随时还原", Toast.LENGTH_SHORT).show()
                }) { Text("移入回收站") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteNoteConfirm = false }) { Text("取消") }
            }
        )
    }

    // 笔记回收站对话框
    if (showRecycleBinDialog) {
        var deleteAudioWhenPurge by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showRecycleBinDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("笔记回收站 (${deletedTrashEntries.size})", fontWeight = FontWeight.Bold)
                    if (deletedTrashEntries.isNotEmpty()) {
                        TextButton(onClick = {
                            AppRepository.emptyRecycleBin(context, deleteAudioToo = deleteAudioWhenPurge)
                            Toast.makeText(context, "已清空回收站", Toast.LENGTH_SHORT).show()
                        }) { Text("清空回收站", color = MaterialTheme.colorScheme.error) }
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (deletedTrashEntries.isEmpty()) {
                        Text("回收站空空如也。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = deleteAudioWhenPurge, onCheckedChange = { deleteAudioWhenPurge = it })
                            Text("彻底删除时同步清理对应本地 .m4a 录音文件", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            deletedTrashEntries.forEach { (semName, trashedNote) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(trashedNote.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "$semName · ${trashedNote.courseName} · ${trashedNote.createdAtText}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    AppRepository.restoreNoteFromTrash(context, trashedNote.id)
                                                    Toast.makeText(context, "已还原「${trashedNote.title}」", Toast.LENGTH_SHORT).show()
                                                },
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("还原", style = MaterialTheme.typography.labelSmall)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    AppRepository.permanentlyDeleteNoteFromTrash(context, trashedNote.id, deleteAudioWhenPurge)
                                                    Toast.makeText(context, "已彻底删除", Toast.LENGTH_SHORT).show()
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                            ) {
                                                Text("彻底删除", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRecycleBinDialog = false }) { Text("关闭") }
            }
        )
    }

    // 直接编辑知识库笔记弹窗（支持同步修正归属课程，避免串课后重写提纲仍带错课名）
    if (showEditDialog && currentNote != null) {
        var titleDraft by remember(currentNote.id) { mutableStateOf(currentNote.title) }
        var courseDraft by remember(currentNote.id) { mutableStateOf(currentNote.courseName) }
        var bodyDraft by remember(currentNote.id) { mutableStateOf(currentNote.summaryMarkdown) }
        val courseCandidates = remember(courses, semesters) {
            (courses.map { it.name } + semesters.flatMap { it.courses }.map { it.name })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("编辑笔记与归属课程", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = courseDraft,
                        onValueChange = { courseDraft = it },
                        label = { Text("归属课程（录错课时可直接改回正确课程）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (courseCandidates.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            courseCandidates.take(12).forEach { cname ->
                                val selected = courseDraft.trim() == cname
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable {
                                        val prevCourse = courseDraft.trim()
                                        courseDraft = cname
                                        if (prevCourse.isNotBlank() && titleDraft.contains(prevCourse)) {
                                            titleDraft = titleDraft.replace(prevCourse, cname)
                                        }
                                    }
                                ) {
                                    Text(
                                        text = cname,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text("笔记标题") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bodyDraft,
                        onValueChange = { bodyDraft = it },
                        label = { Text("笔记正文（支持 Markdown 与 \$LaTeX\$ 公式）") },
                        minLines = 8,
                        maxLines = 14,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanCourse = courseDraft.trim().ifBlank { currentNote.courseName }
                    val cleanTitle = titleDraft.trim().ifBlank { currentNote.title }
                    AppRepository.updateNoteAcrossSemesters(
                        context,
                        currentNote.copy(
                            courseName = cleanCourse,
                            title = cleanTitle,
                            summaryMarkdown = bodyDraft
                        )
                    )
                    if (filterCourse != "全部" && filterCourse == currentNote.courseName && cleanCourse != currentNote.courseName) {
                        filterCourse = cleanCourse
                    }
                    showEditDialog = false
                    Toast.makeText(context, "已保存修改到个人知识库", Toast.LENGTH_SHORT).show()
                }) { Text("保存修改") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("取消") }
            }
        )
    }

    // 导出笔记弹窗（默认纯背诵版，去除正文中密集时间戳与末尾冗余流水账）
    if (showExportDialog && currentEntry != null) {
        val exportNote = currentEntry.note
        val savedStudySessionsCount = remember(exportNote) {
            NoteExportEngine.collectSavedStudySessionsForExport(exportNote).size
        }
        var shareAfterExport by remember { mutableStateOf(true) }
        var keepBodyTimestamps by remember { mutableStateOf(false) }
        var includeAnchorsAppendix by remember { mutableStateOf(false) }
        var includeAiStudyAppendix by remember { mutableStateOf(false) }
        var includeTranscriptTimestamps by remember { mutableStateOf(true) }

        fun performExport(
            ext: String,
            mime: String,
            baseTitle: String = exportNote.title,
            writer: (java.io.OutputStream) -> Unit
        ) {
            runCatching {
                val outFile = CourseStorageManager.createExportFile(
                    context = context,
                    semesterName = currentEntry.semesterName,
                    courseName = exportNote.courseName,
                    baseTitle = baseTitle,
                    ext = ext
                )
                outFile.outputStream().use(writer)
                CourseStorageManager.syncToPublicDocuments(
                    context = context,
                    sourceFile = outFile,
                    semesterName = currentEntry.semesterName,
                    courseName = exportNote.courseName,
                    mimeType = mime
                )
                outFile
            }.onSuccess { file ->
                showExportDialog = false
                Toast.makeText(context, "已保存至 文档/课记Pad/${currentEntry.semesterName}/${exportNote.courseName}/${file.name}", Toast.LENGTH_LONG).show()
                if (shareAfterExport) {
                    CourseStorageManager.shareFile(context, file, mime)
                }
            }.onFailure { err ->
                Toast.makeText(context, "导出失败：${err.message}", Toast.LENGTH_LONG).show()
            }
        }

        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("导出背诵讲义（无冗余排版）", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "默认自动去掉正文 [MM:SS] 与末尾提问流水账，直接打印背诵；存放在「文档/课记Pad/${currentEntry.semesterName}/${exportNote.courseName}/」：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            performExport("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document") {
                                NoteExportEngine.exportToDocx(
                                    it,
                                    exportNote,
                                    keepBodyTimestamps,
                                    includeAnchorsAppendix,
                                    includeAiStudyAppendix,
                                    settings.noteHighlightColorHex
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("导出 Word 文档（.docx · 推荐真加粗排版）") }

                    OutlinedButton(
                        onClick = {
                            performExport("pdf", "application/pdf") {
                                NoteExportEngine.exportToPdf(
                                    it,
                                    exportNote,
                                    keepBodyTimestamps,
                                    includeAnchorsAppendix,
                                    includeAiStudyAppendix,
                                    settings.noteHighlightColorHex
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("导出 PDF 讲义（.pdf · 精简背诵版）") }

                    OutlinedButton(
                        onClick = {
                            performExport("txt", "text/plain") {
                                NoteExportEngine.exportToPlainText(it, exportNote, keepBodyTimestamps, includeAnchorsAppendix, includeAiStudyAppendix)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("导出纯净文本（.txt · 彻底无符号）") }

                    OutlinedButton(
                        enabled = exportNote.transcript.isNotEmpty(),
                        onClick = {
                            performExport(
                                ext = "txt",
                                mime = "text/plain",
                                baseTitle = "${exportNote.title}_ASR逐字稿"
                            ) {
                                NoteExportEngine.exportTranscriptToTxt(it, exportNote, includeTranscriptTimestamps)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (exportNote.transcript.isNotEmpty()) {
                                "导出 ASR 逐字稿（.txt · ${exportNote.transcript.size} 段）"
                            } else {
                                "导出 ASR 逐字稿（.txt · 当前无逐字稿）"
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            performExport("md", "text/markdown") {
                                NoteExportEngine.exportToMarkdown(it, exportNote, keepBodyTimestamps, includeAnchorsAppendix, includeAiStudyAppendix)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("导出 Markdown（.md）") }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { keepBodyTimestamps = !keepBodyTimestamps }
                    ) {
                        Checkbox(checked = keepBodyTimestamps, onCheckedChange = { keepBodyTimestamps = it })
                        Text("正文保留 [MM:SS] 时间戳（默认关闭）", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { includeTranscriptTimestamps = !includeTranscriptTimestamps }
                    ) {
                        Checkbox(checked = includeTranscriptTimestamps, onCheckedChange = { includeTranscriptTimestamps = it })
                        Text("ASR 逐字稿保留 [MM:SS] 时间戳（默认开启）", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { includeAnchorsAppendix = !includeAnchorsAppendix }
                    ) {
                        Checkbox(checked = includeAnchorsAppendix, onCheckedChange = { includeAnchorsAppendix = it })
                        Text("末尾附带课堂提问/重点时间戳清单（默认关闭）", style = MaterialTheme.typography.bodySmall)
                    }
                    if (savedStudySessionsCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { includeAiStudyAppendix = !includeAiStudyAppendix }
                        ) {
                            Checkbox(checked = includeAiStudyAppendix, onCheckedChange = { includeAiStudyAppendix = it })
                            Text("末尾附带已保存的 AI 陪学记录（$savedStudySessionsCount 组 · 默认关闭）", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { shareAfterExport = !shareAfterExport }
                    ) {
                        Checkbox(checked = shareAfterExport, onCheckedChange = { shareAfterExport = it })
                        Text("导出后立即调起系统分享（发微信/QQ/WPS）", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("关闭") }
            }
        )
    }

    if (showManualDialog) {
        var courseTitle by remember { mutableStateOf(courses.firstOrNull()?.name ?: "专业课") }
        var rawDraft by remember { mutableStateOf("") }
        var running by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!running) showManualDialog = false },
            title = { Text("粘贴课堂文本并整理入库") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = courseTitle,
                        onValueChange = { courseTitle = it },
                        label = { Text("课程名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rawDraft,
                        onValueChange = { rawDraft = it },
                        label = { Text("课堂转写稿或要点文本") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !running && rawDraft.isNotBlank(),
                    onClick = {
                        scope.launch {
                            running = true
                            val kw = courses.find { it.name == courseTitle }?.keywords.orEmpty()
                            val dual = DeepSeekAndAsrClient.generateDualLectureDocuments(
                                courseName = courseTitle,
                                keywords = kw,
                                transcriptText = rawDraft,
                                bookmarks = emptyList(),
                                settings = settings
                            )
                            running = false
                            val md = dual.summaryResult.getOrNull()
                            val recMd = dual.recordResult.getOrNull().orEmpty()
                            if (md != null) {
                                val note = ClassNote(
                                    id = "n_${UUID.randomUUID().toString().take(8)}",
                                    courseName = courseTitle,
                                    title = "第 ${activeSemester.currentWeek} 周 · $courseTitle 笔记",
                                    createdAtText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date()),
                                    room = "手动导入",
                                    durationSec = 60,
                                    sizeMb = "纯笔记已入库",
                                    status = if (recMd.isNotBlank()) "双文档已总结" else "AI 已总结",
                                    metricsText = "${settings.deepseekModel} 双文档生成",
                                    summaryMarkdown = md,
                                    lectureRecordMarkdown = recMd,
                                    transcript = listOf(TranscriptSegment(0, rawDraft))
                                )
                                AppRepository.addOrUpdateNote(context, note)
                                selectedNoteId = note.id
                                showManualDialog = false
                                Toast.makeText(context, "已整理双文档并永久存入个人知识库", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "失败：${dual.summaryResult.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) { Text(if (running) "处理中..." else "生成并入库") }
            },
            dismissButton = {
                TextButton(enabled = !running, onClick = { showManualDialog = false }) { Text("取消") }
            }
        )
    }

    if (showUnsavedNewWindowDialog && currentNote != null) {
        AlertDialog(
            onDismissRequest = { showUnsavedNewWindowDialog = false },
            title = { Text("当前提问尚未保存") },
            text = { Text("当前窗口中还有未保存的 AI 陪学记录，是否在开启新窗口前先保存为折叠记录按钮？") },
            confirmButton = {
                Button(
                    onClick = {
                        saveCurrentDraftSession(currentNote)
                        activeSavedSessionIdByNote.remove(currentNote.id)
                        focusedSegment = null
                        showUnsavedNewWindowDialog = false
                    }
                ) { Text("保存并新开") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            openFreshCompanionWindow(currentNote.id)
                            showUnsavedNewWindowDialog = false
                        }
                    ) { Text("丢弃直接新开", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { showUnsavedNewWindowDialog = false }) { Text("取消") }
                }
            }
        )
    }

    if (showMergeNotesDialog) {
        val defaultCourse = currentNote?.courseName ?: scopedEntries.firstOrNull()?.note?.courseName ?: ""
        var mergeCourse by remember(showMergeNotesDialog) { mutableStateOf(defaultCourse) }
        val sameCourseAsc = remember(mergeCourse, scopedEntries) {
            scopedEntries
                .map { it.note }
                .filter { mergeCourse.isBlank() || it.courseName == mergeCourse }
                .sortedBy { it.createdAtText }
        }
        val selectedIds = remember(showMergeNotesDialog, mergeCourse) {
            val baseDate = currentNote?.createdAtText?.take(10)
            val preselected = sameCourseAsc.filter {
                baseDate != null && it.courseName == defaultCourse && it.createdAtText.startsWith(baseDate)
            }.map { it.id }
            mutableStateOf(
                if (preselected.size >= 2) preselected.toSet()
                else currentNote?.id?.takeIf { id -> sameCourseAsc.any { it.id == id } }?.let { setOf(it) } ?: emptySet()
            )
        }
        var rewriteSummaryAfterMerge by remember(showMergeNotesDialog) { mutableStateOf(settings.deepseekApiKey.isNotBlank()) }
        var moveSourcesToTrash by remember(showMergeNotesDialog) { mutableStateOf(true) }

        val courseTabs = remember(scopedEntries) {
            scopedEntries.map { it.note.courseName }.distinct()
        }
        val orderedToMerge = sameCourseAsc.filter { it.id in selectedIds.value }

        AlertDialog(
            onDismissRequest = { if (!isMergingNotes) showMergeNotesDialog = false },
            title = { Text("合并同堂课分段录音与笔记") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "适用于同一天/同一门大课分两次以上录制的情况：自动无损拼接 M4A 音轨、按分段时长对齐逐字稿与锚点时间戳，并汇总全部 AI 陪学记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (courseTabs.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            courseTabs.forEach { cName ->
                                val active = cName == mergeCourse
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable(enabled = !isMergingNotes) { mergeCourse = cName }
                                ) {
                                    Text(
                                        text = cName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "按录制时间先后排列，勾选需要合并的段落（已选 ${orderedToMerge.size} 段）：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    sameCourseAsc.forEach { item ->
                        val checked = item.id in selectedIds.value
                        val hasAudio = item.audioPath.isNotBlank() && File(item.audioPath).exists()
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isMergingNotes) {
                                    selectedIds.value = if (checked) selectedIds.value - item.id else selectedIds.value + item.id
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    enabled = !isMergingNotes,
                                    onCheckedChange = {
                                        selectedIds.value = if (checked) selectedIds.value - item.id else selectedIds.value + item.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.createdAtText} · ${formatMmSs(item.durationSec)} · ${if (hasAudio) "含录音" else "纯文稿"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !isMergingNotes) {
                            rewriteSummaryAfterMerge = !rewriteSummaryAfterMerge
                        }
                    ) {
                        Checkbox(checked = rewriteSummaryAfterMerge, enabled = !isMergingNotes, onCheckedChange = { rewriteSummaryAfterMerge = it })
                        Text("合并后调用 DeepSeek 重新整合连贯背诵提纲", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !isMergingNotes) {
                            moveSourcesToTrash = !moveSourcesToTrash
                        }
                    ) {
                        Checkbox(checked = moveSourcesToTrash, enabled = !isMergingNotes, onCheckedChange = { moveSourcesToTrash = it })
                        Text("将原分段笔记移入回收站（可随时找回）", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isMergingNotes && orderedToMerge.size >= 2,
                    onClick = {
                        scope.launch {
                            isMergingNotes = true
                            val audioFiles = orderedToMerge.mapNotNull { part ->
                                part.audioPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                            }
                            var mergedAudioPath = ""
                            var mergedSizeMb = "纯笔记已合并"
                            if (audioFiles.isNotEmpty()) {
                                val targetOut = CourseStorageManager.createRecordingFile(
                                    context = context,
                                    semesterName = activeSemester.name,
                                    courseName = orderedToMerge.first().courseName,
                                    week = activeSemester.currentWeek
                                )
                                val audioMergeRes = AudioSegmentMerger.mergeM4aFiles(audioFiles, targetOut)
                                if (audioMergeRes.isSuccess) {
                                    mergedAudioPath = targetOut.absolutePath
                                    mergedSizeMb = String.format(Locale.US, "%.2f MB", targetOut.length() / (1024f * 1024f))
                                    CourseStorageManager.syncToPublicDocuments(
                                        context = context,
                                        sourceFile = targetOut,
                                        semesterName = activeSemester.name,
                                        courseName = orderedToMerge.first().courseName,
                                        mimeType = "audio/mp4"
                                    )
                                } else {
                                    mergedAudioPath = audioFiles.first().absolutePath
                                    mergedSizeMb = orderedToMerge.first().sizeMb
                                    Toast.makeText(
                                        context,
                                        "音频无缝合并回退（保留首段录音）：${audioMergeRes.exceptionOrNull()?.message}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }

                            var draftMerged = AudioSegmentMerger.mergeClassNotesPure(
                                orderedNotes = orderedToMerge,
                                mergedAudioPath = mergedAudioPath,
                                mergedSizeMb = mergedSizeMb
                            )
                            if (rewriteSummaryAfterMerge && settings.deepseekApiKey.isNotBlank()) {
                                val kw = courses.find { it.name == draftMerged.courseName }?.keywords.orEmpty()
                                val combinedText = if (draftMerged.transcript.isNotEmpty()) {
                                    DeepSeekAndAsrClient.formatTranscriptCompactForLlm(draftMerged.transcript)
                                } else {
                                    draftMerged.summaryMarkdown
                                }
                                val ocrBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(draftMerged.attachments)
                                val dual = DeepSeekAndAsrClient.generateDualLectureDocuments(
                                    courseName = draftMerged.courseName,
                                    keywords = kw,
                                    transcriptText = combinedText,
                                    bookmarks = draftMerged.anchors,
                                    settings = settings,
                                    ocrNotesBlock = ocrBlock
                                )
                                draftMerged = draftMerged.copy(
                                    summaryMarkdown = dual.summaryResult.getOrDefault(draftMerged.summaryMarkdown),
                                    lectureRecordMarkdown = dual.recordResult.getOrDefault(draftMerged.lectureRecordMarkdown),
                                    status = "已合并并整理",
                                    metricsText = "${orderedToMerge.size} 段合并 · ${settings.deepseekModel} 重整双文档 · $mergedSizeMb"
                                )
                            }

                            AppRepository.addOrUpdateNote(context, draftMerged)
                            if (moveSourcesToTrash) {
                                orderedToMerge.forEach { src ->
                                    AppRepository.deleteNoteAcrossSemesters(context, src.id)
                                }
                            }
                            selectedNoteId = draftMerged.id
                            isMergingNotes = false
                            showMergeNotesDialog = false
                            Toast.makeText(context, "已合并为完整课堂笔记：${draftMerged.title}", Toast.LENGTH_LONG).show()
                        }
                    }
                ) {
                    Text(if (isMergingNotes) "正在无损合并..." else "确认合并 (${orderedToMerge.size}段)")
                }
            },
            dismissButton = {
                TextButton(enabled = !isMergingNotes, onClick = { showMergeNotesDialog = false }) { Text("取消") }
            }
        )
    }

    if (showRemoteCaptureDialog && currentNote != null) {
        RemoteCameraCaptureDialog(
            courseName = currentNote.courseName.ifBlank { currentNote.title },
            settings = settings,
            onDismiss = { showRemoteCaptureDialog = false },
            onPhotoReceived = { result, uri ->
                showRemoteCaptureDialog = false
                if (remoteCaptureForNoteChatBox) {
                    stageUriToNoteChatBox(uri, "手机拍·${result.channelLabel}")
                } else {
                    attachImageToCurrentNote(uri)
                    Toast.makeText(context, "已通过${result.channelLabel}接收手机拍照", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

private fun formatMmSs(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}
