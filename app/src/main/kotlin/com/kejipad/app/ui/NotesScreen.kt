package com.kejipad.app.ui

import kotlinx.coroutines.isActive
import com.kejipad.app.model.isAutomatic

import com.kejipad.app.ui.components.rememberKeJiHaptics
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.components.KeJiAlertDialog
import com.kejipad.app.ui.components.SchemeBadgeKind
import com.kejipad.app.ui.components.resolveSchemeBadgeKind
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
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
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.RadioButton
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
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kejipad.app.ai.AiPromptCatalog
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.data.AppRepository
import com.kejipad.app.ui.notes.KnowledgeNoteEntry
import com.kejipad.app.ui.notes.NotesIndexPane
import com.kejipad.app.ui.notes.NotesViewModel
import com.kejipad.app.data.KnowledgeBackupCodec
import com.kejipad.app.export.ExportDocumentTarget
import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.BackupImportPreview
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.ui.notes.*
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.storage.RecordedSpanMapper
import com.kejipad.app.ui.components.QaAnnotationCard
import com.kejipad.app.ui.components.QaTogglePill
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.kejipad.app.storage.ExternalSlideIntakeHelper
import com.kejipad.app.ui.components.CourseJointStudyPane
import com.kejipad.app.ui.components.KeJiEmptyState
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.components.ReadingQuickControlPopover
import com.kejipad.app.ui.components.showSmart
import com.kejipad.app.ui.components.RemoteCameraCaptureDialog
import com.kejipad.app.ui.components.RichNoteLazyColumn
import com.kejipad.app.ui.components.SlideAttachmentsStrip
import com.kejipad.app.ui.components.StudyReadingConfig
import com.kejipad.app.ui.components.collectAllClozeKeys
import com.kejipad.app.ui.components.extractHeadingToc
import com.kejipad.app.ui.components.hasCustomReadingTypography
import com.kejipad.app.ui.components.resolvePaperPalette
import com.kejipad.app.ui.components.toStudyReadingConfig
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.KeJiRadius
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
import com.kejipad.app.model.isKnowledgeSource
import com.kejipad.app.model.knowledgeDateSortMillis
import com.kejipad.app.model.knowledgeSummary
import com.kejipad.app.model.knowledgeTranscript
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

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
    if (!currentNote.isKnowledgeSource()) return ""
    val sb = StringBuilder()
    val summary = currentNote.knowledgeSummary()
    val transcript = currentNote.knowledgeTranscript()

    if (summary.isNotBlank()) {
        sb.append("【本节课课程讲义】\n")
        sb.append(
            AiPromptCatalog.wrapDataBlock(
                AiPromptCatalog.TAG_CURRENT_SUMMARY,
                summary.take(28_000)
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
                (currentNote.lectureRecordMarkdown+"\n"+currentNote.classAffairsMarkdown).take(recordRoom)
            )
        )
        sb.append("\n\n")
    }

    val ocrBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(currentNote.attachments)
    if (ocrBlock.isNotBlank() && sb.length < maxTotalChars) {
        sb.append("【本节课课件/板书识别整理】\n")
        sb.append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_OCR_SLIDES, ocrBlock)).append("\n\n")
    }

    if (transcript.isNotEmpty()) {
        sb.append("【本节课完整 ASR 逐字稿】\n")
        val remaining = (maxTotalChars - sb.length).coerceAtLeast(0)
        val compact = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(transcript, maxChars = remaining)
        sb.append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_CURRENT_TRANSCRIPT, compact)).append("\n\n")
    }

    if (includeMultiLessonContext) {
        val related = allSameCourseNotes
            .filter { it.id != currentNote.id && it.courseName == currentNote.courseName && it.isKnowledgeSource() }
            .take(2) // 加上本节合计共 3 节课
        related.forEach { prev ->
            if (sb.length >= maxTotalChars) return@forEach
            sb.append("【同课程关联课堂：${prev.title}（${prev.createdAtText}）】\n")
            val roomLeft = (maxTotalChars - sb.length).coerceAtLeast(0)
            // 优先采用前序课高密度精讲提纲，既保留完整知识脉络又避免把前两节数万字口语废话重复计费
            val prevSummary = prev.knowledgeSummary()
            val prevTranscript = prev.knowledgeTranscript()
            val prevBody = if (prevSummary.isNotBlank()) {
                prevSummary.take(roomLeft.coerceAtMost(24_000))
            } else if (prevTranscript.isNotEmpty()) {
                DeepSeekAndAsrClient.formatTranscriptCompactForLlm(prevTranscript, maxChars = roomLeft)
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
 * 构建全课程联合学习上下文：按教学时间序汇总同一课程已选各节课的课程讲义、课堂记录与课件要点，
 * 默认优先喂高密度结构化文档而非冗长原始口语稿，保障跨章节综合梳理与前缀缓存稳定性。
 */
internal fun buildCourseJointStudyContext(
    courseName: String,
    includedNotes: List<ClassNote>,
    maxTotalChars: Int = 165_000,
    query:String = ""
): String {
    val ordered = includedNotes.filter { it.isKnowledgeSource() }.sortedBy { it.knowledgeDateSortMillis() }
    if (ordered.isEmpty()) return ""
    val inner = buildString {
        append("课程名称：《$courseName》（共纳入 ${ordered.size} 节课）。引用资料时注明对应的[课次 N]。\n")
        val share = (maxTotalChars-length).coerceAtLeast(0)/ordered.size
        ordered.forEachIndexed { i,n ->
            val outline=n.knowledgeSummary().ifBlank { n.lectureRecordMarkdown }.ifBlank { n.knowledgeTranscript().joinToString(" ") { it.text } }
            append(("=== 课次 ${i+1}：${n.courseName} · ${n.title}（${n.createdAtText}）===\n【课程讲义】\n"+outline.take(minOf(14000,share*2/3))+"\n").take(share))
        }
        val terms=query.filter { it.isLetterOrDigit() }.windowed(2).distinct().take(80)
        val sections=ordered.flatMapIndexed { i,n ->
            val detail=n.classAffairsMarkdown+"\n"+n.lectureRecordMarkdown+"\n"+DeepSeekAndAsrClient.formatSlidesOcrBlock(n.attachments)+"\n"+n.knowledgeTranscript().joinToString("\n") { "[${formatMmSs(it.timeSec)}] ${it.text}" }
            detail.trim().chunked(1800).mapIndexed { j,t -> Triple(i,j,t) }
        }
        for((i,_,t) in sections.sortedWith(compareByDescending<Triple<Int,Int,String>> { part -> terms.count { it in part.third } }.thenBy { it.second })) {
            if(length>=maxTotalChars) break
            append("【课次 ${i+1} · 课堂记录与课件】\n$t\n".take(maxTotalChars-length))
        }
    }.take(maxTotalChars).trim()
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
    initialNoteId: String = "",
    initialSeekSec: Int? = null,
    initialQuote: String = "",
    fromStudyConcept: String = "",
    noteIdNonce: Int = 0,
    isActiveTab: Boolean = true,
    onReturnToStudy: (() -> Unit)? = null,
    onOpenStudyForNote: ((String, String) -> Unit)? = null,
    notesVm: NotesViewModel = viewModel()
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = LocalKeJiFeedback.current
    notesVm.attachContext(context)
    val semesters by notesVm.semesters.collectAsState()
    val activeSemester by notesVm.activeSemester.collectAsState()
    val courses by AppRepository.courses.collectAsState()
    val settings by AppRepository.settings.collectAsState()
    val studyRevision by AppRepository.studyRevision.collectAsState()
    val tasks = rememberLectureTasks()
    val pendingJobs by notesVm.pendingJobs.collectAsState()

    val selectedSemesterFilterId by notesVm.selectedSemesterFilterId.collectAsState()
    val searchQuery by notesVm.searchQuery.collectAsState()
    val filterCourse by notesVm.filterCourse.collectAsState()
    val mobileShowDetail by notesVm.mobileShowDetail.collectAsState()
    val selectedNoteId by notesVm.selectedNoteId.collectAsState()
    val jointStudyCourse by notesVm.jointStudyCourse.collectAsState()
    var pendingDeleteStudySession by remember { mutableStateOf<Pair<ClassNote, AiStudySession>?>(null) }

    LaunchedEffect(initialCourseFilter, courseFilterNonce) {
        if (initialCourseFilter != "全部") {
            notesVm.selectCourseFilter(initialCourseFilter)
        }
    }
    LaunchedEffect(initialNoteId, noteIdNonce) {
        if (initialNoteId.isNotBlank()) {
            notesVm.openNoteById(initialNoteId)
        }
    }

    val scopedEntries by notesVm.scopedEntries.collectAsState()
    val matches by notesVm.filteredEntries.collectAsState()
    var period by remember(selectedSemesterFilterId,initialNoteId) { mutableStateOf(LectureRange()) }
    var newest by remember { mutableStateOf(true) }
    val filteredEntries = remember(matches,period,newest,semesters) {
        matches.filter { e -> period.contains(e.note, semesters.find { it.id==e.semesterId }?.startDate.orEmpty()) }
            .sortedBy { it.note.knowledgeDateSortMillis() }.let { if(newest) it.reversed() else it }
    }

    LaunchedEffect(filteredEntries) {
        notesVm.ensureValidSelection(filteredEntries)
    }
    val currentEntry = filteredEntries.find { it.note.id == selectedNoteId } ?: filteredEntries.firstOrNull()
    val currentNote = currentEntry?.note

    val audioExistsMap by notesVm.audioExistsMap.collectAsState()
    val hasLocalAudio = currentNote?.let { audioExistsMap[it.id] == true } ?: false

    var pendingBackupJson by remember { mutableStateOf<String?>(null) }
    var backupPreview by remember { mutableStateOf<BackupImportPreview?>(null) }
    var backupConflictPolicy by remember { mutableStateOf(com.kejipad.app.model.BackupConflictPolicy.KEEP_LOCAL) }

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
                feedback.showSmart(context, "无法读取所选 JSON 备份文件", Toast.LENGTH_LONG)
                return@launch
            }
            val prevRes = withContext(Dispatchers.Default) {
                KnowledgeBackupCodec.previewBackup(raw, semesters)
            }
            prevRes.onSuccess { preview ->
                pendingBackupJson = raw
                backupPreview = preview
                backupConflictPolicy = com.kejipad.app.model.BackupConflictPolicy.KEEP_LOCAL
            }.onFailure { err ->
                feedback.showSmart(context, "备份格式校验失败：${err.message}", Toast.LENGTH_LONG)
            }
        }
    }

    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = 课程讲义, 1 = 课堂记录, 3 = AI 陪学
    var recordSubMode by rememberSaveable { mutableIntStateOf(0) } // 0 正文，1 逐字稿，2 手记，3 事务
    var pendingScrollSeekSec by remember { mutableStateOf<Int?>(null) }
    var studyBannerNoteId by rememberSaveable { mutableStateOf("") }
    var studyBannerConcept by rememberSaveable { mutableStateOf("") }
    var studyBannerSec by rememberSaveable { mutableStateOf<Int?>(null) }
    var searchJump by remember { mutableIntStateOf(0) }
    var studyBannerQuote by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(initialNoteId, noteIdNonce) {
        if (initialNoteId.isNotBlank()) {
            period=LectureRange()
            notesVm.openNoteById(initialNoteId)
            if (initialSeekSec != null) {
                subTab = 1
                recordSubMode = 1
                pendingScrollSeekSec = initialSeekSec
                studyBannerNoteId = initialNoteId
                studyBannerConcept = fromStudyConcept
                studyBannerSec = initialSeekSec
                studyBannerQuote = initialQuote
            } else {
                subTab = 0
                pendingScrollSeekSec = null
                studyBannerNoteId = if (fromStudyConcept.isNotBlank()) initialNoteId else ""
                studyBannerConcept = fromStudyConcept
                studyBannerSec = null
                studyBannerQuote = initialQuote
            }
        }
    }
    var isSummarizing by remember { mutableStateOf(false) }
    var isRetranscribing by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDetachAudioConfirm by remember { mutableStateOf(false) }
    var showDeleteNoteConfirm by remember { mutableStateOf(false) }
    var showRecycleBinDialog by remember { mutableStateOf(false) }
    var showMergeNotesDialog by remember { mutableStateOf(false) }

    var showMoreActionsMenu by remember { mutableStateOf(false) }
    var expandAudioInQa by rememberSaveable(currentNote?.id) { mutableStateOf(false) }
    var focusReadingMode by rememberSaveable { mutableStateOf(false) }
    var splitSummaryTranscript by rememberSaveable { mutableStateOf(false) }
    var memorizeMode by rememberSaveable(currentNote?.id) { mutableStateOf(false) }
    var revealedClozeKeys by remember(currentNote?.id) { mutableStateOf(emptySet<String>()) }
    var parsedBlocksForNote by remember(currentNote?.id) { mutableStateOf<List<MdBlock>>(emptyList()) }
    var showTocMenu by remember { mutableStateOf(false) }
    var showReadingToolsMenu by remember { mutableStateOf(false) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var autoFollowTranscript by rememberSaveable { mutableStateOf(true) }
    val readingNoteId = currentNote?.id
    val outlineListState = androidx.compose.runtime.key(readingNoteId) { rememberLazyListState() }
    val transcriptListState = androidx.compose.runtime.key(readingNoteId) { rememberLazyListState() }
    LaunchedEffect(transcriptListState) {
        autoFollowTranscript = true
        transcriptListState.interactionSource.interactions.collect { event ->
            if (event is androidx.compose.foundation.interaction.DragInteraction.Start) autoFollowTranscript = false
        }
    }
    val readingPosPrefs = remember { context.getSharedPreferences("kejipad_reading_pos", android.content.Context.MODE_PRIVATE) }
    LaunchedEffect(outlineListState, readingNoteId, subTab) {
        val nid = readingNoteId ?: return@LaunchedEffect
        if (subTab != 0) return@LaunchedEffect
        var moved = false
        snapshotFlow { outlineListState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) moved = true
            else if (moved && outlineListState.layoutInfo.totalItemsCount > 0) {
                moved = false
                val idx = outlineListState.firstVisibleItemIndex
                val off = outlineListState.firstVisibleItemScrollOffset
                readingPosPrefs.edit().putString(nid, "$idx:$off").apply()
            }
        }
    }
    LaunchedEffect(readingNoteId, parsedBlocksForNote.size, studyBannerQuote, subTab) {
        val nid = currentNote?.id ?: return@LaunchedEffect
        if (parsedBlocksForNote.isEmpty() || studyBannerQuote.isNotBlank() || subTab != 0) return@LaunchedEffect
        val raw = readingPosPrefs.getString(nid, null) ?: return@LaunchedEffect
        val idx = raw.substringBefore(":").toIntOrNull() ?: return@LaunchedEffect
        val off = raw.substringAfter(":", "0").toIntOrNull() ?: 0
        if (idx > 0 || off > 0) {
            runCatching {
                outlineListState.scrollToItem(idx.coerceIn(0, parsedBlocksForNote.size), off.coerceAtLeast(0))
            }
        }
    }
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
            feedback.showSmart(context, "暂存图片失败：${err.message}", Toast.LENGTH_SHORT)
            return
        }
        pendingNoteImagePath = stagedFile.absolutePath
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        feedback.showSmart(context, "已将「$sourceLabel」图片停驻陪学框，可直接发送识图或补充文字", Toast.LENGTH_SHORT)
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
            feedback.showSmart(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT)
        }
    }

    fun pasteImageToNoteChatBox() {
        val uris = ExternalSlideIntakeHelper.extractClipboardImageUris(context)
        if (uris.isEmpty()) {
            feedback.showSmart(context, "剪贴板暂无可导入图片（先复制图片或截屏后再点此粘贴）", Toast.LENGTH_SHORT)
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
            scope.launch { snackbarHostState.showSnackbar("该张识图内容已在课程讲义中") }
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
        scope.launch { snackbarHostState.showSnackbar("已将「${att.caption}」AI 解析并入课程讲义") }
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
            feedback.showSmart(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT)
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
                notesVm.selectNote(note.id)
            }
        }
    }

    val savedQuestion = rememberQaDraft(context, currentNote?.id)
    val noteQaDraft = savedQuestion.combined
    var focusedSegment by remember(currentNote?.id) { mutableStateOf<TranscriptSegment?>(null) }
    var quotedAiText by remember(currentNote?.id, jointStudyCourse) { mutableStateOf<String?>(null) }
    val referenceSets = remember { mutableStateMapOf<String,List<String>>() }
    var modelChoice by remember { mutableStateOf<com.kejipad.app.model.SavedModelProfile?>(null) }
    // 知识库陪学默认只读本课缓存底座（关闭默认联网，避免非必要网页抓取消耗大量未命中 Token；核查国策时一键打开即可）
    var noteEnableWeb by rememberSaveable { mutableStateOf(false) }
    var noteEnableThink by rememberSaveable { mutableStateOf(false) }
    val draftSessionsByNote = remember { mutableStateMapOf<String, List<InClassQaEntry>>() }
    val activeSavedSessionIdByNote = remember { mutableStateMapOf<String, String?>() }
    var expandedSavedSessionId by remember(currentNote?.id) { mutableStateOf<String?>(null) }
    var showUnsavedNewWindowDialog by remember { mutableStateOf(false) }
    var streamingNoteQa by remember(currentNote?.id) { mutableStateOf<InClassQaEntry?>(null) }
    // Render-only route badges; no endpoint or extra model metadata is saved with the notes.
    val tutorAnswerBadges = remember(currentNote?.id) { mutableStateMapOf<String, SchemeBadgeKind>() }
    var noteQaJob by remember { mutableStateOf<Job?>(null) }
    var pendingDeltas by remember(currentNote?.id) { mutableStateOf<AnswerDeltas?>(null) }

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
    var isSearchFocused by remember { mutableStateOf(false) }
    var isQaInputFocused by remember { mutableStateOf(false) }
    val detailFocusRequester = remember { FocusRequester() }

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
                    feedback.showSmart(context, "音频播放失败或文件已损坏", Toast.LENGTH_SHORT)
                    true
                }
                prepare()
            }
        }.onFailure { err ->
            releasePlayerSafely()
            feedback.showSmart(context, "无法加载音频：${err.message}", Toast.LENGTH_SHORT)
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

    fun cyclePlaybackSpeed(tactile: Boolean = true) {
        val options = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val curIdx = options.indexOfFirst { kotlin.math.abs(it - playbackSpeed) < 0.05f }.takeIf { it >= 0 } ?: 1
        val next = options[(curIdx + 1) % options.size]
        playbackSpeed = next
        if (tactile) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (isPlaying) {
            applySpeedSafely(player, next)
        }
    }

    fun seekAudio(targetSec: Int, startPlayback: Boolean) {
        val total = (currentNote?.durationSec ?: 120).coerceAtLeast(1)
        val clamped = targetSec.coerceIn(0, total)
        playPosSec = clamped
        val path = currentNote?.audioPath.orEmpty()
        if (path.isNotBlank() && File(path).exists()) {
            val mp = player ?: preparePlayerSafely(path)?.also { player = it } ?: return
            runCatching {
                mp.seekTo(clamped * 1000)
                if (startPlayback && !isPlaying) {
                    mp.start()
                    isPlaying = true
                }
                if (isPlaying) applySpeedSafely(mp, playbackSpeed)
            }.onFailure { err ->
                releasePlayerSafely()
                feedback.showSmart(context, "跳转播放失败：${err.message}", Toast.LENGTH_SHORT)
            }
        } else {
            feedback.showSmart(context, "本笔记当前为纯文本知识库模式（无本地录音或已释放音频空间）", Toast.LENGTH_SHORT)
        }
    }

    fun seekToSec(targetSec: Int) = seekAudio(targetSec, startPlayback = true)

    fun togglePlay(tactile: Boolean = true) {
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
                if (tactile) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }.onFailure { err ->
                releasePlayerSafely()
                feedback.showSmart(context, "播放失败：${err.message}", Toast.LENGTH_SHORT)
            }
        } else {
            feedback.showSmart(context, "本地录音已释放，文字笔记已永久保存在知识库", Toast.LENGTH_SHORT)
        }
    }

    LaunchedEffect(subTab) {
        if (subTab == 0 && isPlaying) {
            runCatching { player?.pause() }
            isPlaying = false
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
            CourseStorageManager.publishExport(
                context = context,
                sourceFile = outFile,
                semesterName = "全学期知识库",
                courseName = "备份归档",
                mimeType = "application/json"
            )
            outFile
        }.onSuccess { f ->
            feedback.showSmart(context, "已导出笔记 JSON（不含音频、图片原件与课表）至 文档/课记Pad/全学期知识库/备份归档/${f.name}", Toast.LENGTH_LONG)
        }.onFailure { err ->
            feedback.showSmart(context, "备份失败：${err.message}", Toast.LENGTH_LONG)
        }
    }

    fun retranscribeNoteAudio(note: ClassNote, alsoRewriteOutline: Boolean = false) {
        if (isRetranscribing || isSummarizing) return
        val audioFile = File(note.audioPath)
        if (!audioFile.exists() || audioFile.length() == 0L) {
            feedback.showSmart(context, "未找到本课原始录音文件，无法重转写", Toast.LENGTH_SHORT)
            return
        }
        scope.launch {
            isRetranscribing = true
            val kw = courses.find { it.name == note.courseName }?.keywords.orEmpty()
            val asrRes = DeepSeekAndAsrClient.transcribeAudio(audioFile, settings, kw)
            asrRes.onSuccess { segs ->
                if (segs.isEmpty()) {
                    isRetranscribing = false
                    feedback.showSmart(context, "全量转写返回为空，已保留原逐字稿", Toast.LENGTH_LONG)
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
                        ocrNotesBlock = ocrBlock,
                        savedQaBlock = com.kejipad.app.model.savedAnswers(note, settings)
                    )
                    isSummarizing = false
                    updatedNote = updatedNote.copy(
                        summaryMarkdown = dual.summaryResult.getOrDefault(updatedNote.summaryMarkdown),
                        lectureRecordMarkdown = dual.recordResult.getOrDefault(updatedNote.lectureRecordMarkdown),
                        status = if (dual.summaryResult.isSuccess && dual.recordResult.isSuccess) "双文档已总结" else "已整理",
                        metricsText = "$modelShort 全量高精度转写 · ${settings.deepseekModel} 双文档总结 · ${note.sizeMb}"
                    )
                }
                AppRepository.updateNoteAcrossSemesters(context, updatedNote)
                isRetranscribing = false
                feedback.showSmart(context, if (alsoRewriteOutline) "已完成全量高精度重转写并更新课程讲义" else "已替换为「$modelShort」全量高精度逐字稿（共 ${segs.size} 段）", Toast.LENGTH_LONG)
            }.onFailure { err ->
                isRetranscribing = false
                feedback.showSmart(context, "高精度转写失败：${err.message}", Toast.LENGTH_LONG)
            }
        }
    }

    fun saveCurrentDraftSession(note: ClassNote): AiStudySession? {
        val draftTurns = draftSessionsByNote[note.id].orEmpty()
        if (draftTurns.isEmpty()) {
            feedback.showSmart(context, "当前窗口还没有可保存的提问结果", Toast.LENGTH_SHORT)
            return null
        }
        val firstQuestion = draftTurns.first().question
            .replace(Regex("""^【针对\s*\d{2}:\d{2}\s*片段】"""), "")
            .trim()
            .ifBlank { "AI 陪学记录" }
            .take(22)
        val timeLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date())
        val session = AiStudySession(
            id = "sess_${UUID.randomUUID().toString().take(8)}",
            title = firstQuestion,
            createdAtText = timeLabel,
            turns = draftTurns, sources = referenceSets[note.id]
        )
        val latestNote = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == note.id }?.second ?: note
        AppRepository.updateNoteAcrossSemesters(
            context,
            latestNote.copy(aiStudySessions = latestNote.aiStudySessions + session)
        )
        draftSessionsByNote.remove(note.id)
        activeSavedSessionIdByNote[note.id] = session.id
        expandedSavedSessionId = session.id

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
            feedback.showSmart(context, "请输入想要请教的问题或先添加图片", Toast.LENGTH_SHORT)
            return
        }
        if (streamingNoteQa?.isStreaming == true) return
        noteQaJob?.cancel()

        val kw = courses.find { it.name == note.courseName }?.keywords.orEmpty()
        val isIsolatedVisionTurn = stagedImageFile != null
        val selectedSources=referenceSets[note.id] ?: listOf(note.id)
        val selectedNotes = semesters.flatMap { it.notes }.filter { it.id in selectedSources }
        val refs = selectedNotes.filter { it.isKnowledgeSource() }.sortedBy { it.knowledgeDateSortMillis() }
        if(selectedNotes.size != selectedSources.size && !isIsolatedVisionTurn) {
            feedback.showSmart(context,"部分资料已移除，请重新选择参考范围", Toast.LENGTH_LONG)
            return
        }
        pendingNoteImagePath = null
        if (questionRaw == noteQaDraft) savedQuestion.replace("")
        val selectionFocus = focusedSegment
        val chosenProfile = modelChoice
        val requestSettings = chosenProfile?.let {
            settings.copy(deepseekModel = it.model, deepseekBaseUrl = it.baseUrl, deepseekApiKey = it.apiKey)
        } ?: settings
        val requestBase = if (isIsolatedVisionTurn) {
            requestSettings.visionBaseUrl.trim().ifBlank { requestSettings.deepseekBaseUrl }
        } else requestSettings.deepseekBaseUrl
        fun answerModelLabel(id: String?) = com.kejipad.app.ai.resolveAnswerModelLabel(
            id, requestBase, chosenProfile, requestSettings.savedModelProfiles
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
            usedContext = refs.isNotEmpty() && !isIsolatedVisionTurn,
            usedWebSearch = false,
            usedThinking = noteEnableThink,
            statusLine = when {
                isIsolatedVisionTurn -> "正在调用独立视觉模型识图…"
                noteEnableThink && noteEnableWeb -> "正在深度思考并检索资料…"
                noteEnableThink -> "正在深度思考推演…"
                noteEnableWeb -> "正在联网查证…"
                refs.isEmpty() -> "正在回答…"
                else -> "正在结合本课全文整理…"
            },
            answerMarkdown = "",
            isStreaming = true,
            imageUri = stagedImageFile?.absolutePath
        )

        noteQaJob = scope.launch {
            val contextText = withContext(Dispatchers.Default) {
                when {
                    isIsolatedVisionTurn || refs.isEmpty() -> ""
                    selectedSources==listOf(note.id) -> buildNoteStudyContext(note,listOf(note),selectionFocus,false)
                    else -> buildCourseJointStudyContext(refs.map { it.courseName }.distinct().joinToString(), refs, query=q)
                }
            }
            val usedIds = if (contextText.isBlank()) emptyList() else refs.map { it.id }
            if (streamingNoteQa?.id != draftId) return@launch
            streamingNoteQa = streamingNoteQa?.copy(sourceNoteIds = usedIds)
            val deltas = AnswerDeltas(this) { answer, reasoning ->
                val cur = streamingNoteQa
                if (cur?.id == draftId) streamingNoteQa = cur.copy(
                    answerMarkdown = cur.answerMarkdown + answer,
                    reasoningMarkdown = cur.reasoningMarkdown + reasoning
                )
            }
            pendingDeltas = deltas
            val onAnswerModel: (String) -> Unit = { id ->
                val label = answerModelLabel(id)
                streamingNoteQa?.let { active ->
                    if (active.id == draftId) {
                        tutorAnswerBadges[draftId] = resolveSchemeBadgeKind(endpoint = requestBase, modelId = id)
                        if (active.answerModelLabel != label) streamingNoteQa = active.copy(answerModelLabel = label)
                    }
                }
            }
            val res = if (stagedImageFile != null) {
                com.kejipad.app.ai.SlideVisionClient.streamVisionChatTurn(
                    imageFile = stagedImageFile,
                    userQuestion = q,
                    settings = requestSettings,
                    enableThinking = noteEnableThink,
                    courseName = if(refs.isEmpty()) "自由对话" else refs.map { it.courseName }.distinct().joinToString(),
                    keywords = if(refs.isEmpty()) "" else kw,
                    nearbyTranscript = focusedSegment?.text.orEmpty(),
                    onAnswerModel = onAnswerModel,
                    onStatusUpdate = { st ->
                        if (streamingNoteQa?.id == draftId) streamingNoteQa = streamingNoteQa?.copy(statusLine = st)
                    },
                    onReasoningDelta = { deltas.append(it, thinking = true) },
                    onContentDelta = { deltas.append(it) }
                )
            } else {
                DeepSeekAndAsrClient.streamClassroomAskWithDeepSeek(
                    question = promptQuestionForModel,
                    courseName = if(refs.isEmpty()) "自由对话" else refs.map { it.courseName }.distinct().joinToString(),
                    keywords = if(refs.isEmpty()) "" else kw,
                    lectureContext = contextText,
                    history = historyTurns,
                    settings = requestSettings,
                    enableWebSearch = noteEnableWeb,
                    enableThinking = noteEnableThink,
                    compactFloatingMode = false,
                    webSearchQuery = q,
                    onAnswerModel = onAnswerModel,
                    onStatusUpdate = { st ->
                        if (streamingNoteQa?.id == draftId) streamingNoteQa = streamingNoteQa?.copy(statusLine = st)
                    },
                    onWebSearchState = { wsState ->
                        val activeNow = wsState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE ||
                            wsState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY
                        if (streamingNoteQa?.id == draftId) streamingNoteQa = streamingNoteQa?.copy(usedWebSearch = activeNow)
                    },
                    onResetStream = {
                        deltas.reset()
                        if (streamingNoteQa?.id == draftId) {
                            tutorAnswerBadges.remove(draftId)
                            streamingNoteQa = streamingNoteQa?.copy(
                                answerMarkdown = "", reasoningMarkdown = "", answerModelLabel = null
                            )
                        }
                    },
                    onReasoningDelta = { deltas.append(it, thinking = true) },
                    onContentDelta = { deltas.append(it) }
                )
            }
            if (streamingNoteQa?.id != draftId || !kotlinx.coroutines.currentCoroutineContext().isActive) return@launch
            deltas.finish()
            pendingDeltas = null
            res.onSuccess { streamRes ->
                streamRes.answerModelId?.let {
                    tutorAnswerBadges[draftId] = resolveSchemeBadgeKind(endpoint = requestBase, modelId = it)
                }
                val cur = streamingNoteQa
                val finalAnswer = streamRes.fullAnswer.ifBlank { cur?.answerMarkdown.orEmpty() }
                val finalReasoning = streamRes.fullReasoning.ifBlank { cur?.reasoningMarkdown.orEmpty() }
                val targetSessId = activeSessId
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
                    sourceNoteIds = usedIds,
                    answerModelLabel = answerModelLabel(streamRes.answerModelId) ?: cur?.answerModelLabel,
                    usedWebSearch = streamRes.webSearchActive,
                    usedThinking = noteEnableThink,
                    statusLine = buildString {
                        if (usageText.isNotBlank()) {
                            append(usageText)
                        } else {
                            append(if (validSavedTargetId != null) "已同步保存至当前记录" else "临时窗口 · 可点顶栏保存")
                        }
                        when (streamRes.webSearchState) {
                            DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE -> {
                                append(" · 原生联网完成")
                                if (streamRes.citations.isNotEmpty()) append("（${streamRes.citations.size} 篇来源）")
                            }
                            DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY -> {
                                append(" · Tavily 兜底联网")
                                if (streamRes.citations.isNotEmpty()) append("（${streamRes.citations.size} 篇来源）")
                            }
                            else -> {
                                if (streamRes.citations.isNotEmpty()) append(" · 参考 ${streamRes.citations.size} 篇来源")
                                else if (noteEnableWeb && !isIsolatedVisionTurn && !streamRes.webSearchActive && !streamRes.webSearchNotice.isNullOrBlank()) {
                                    append(" · ").append(streamRes.webSearchNotice)
                                }
                            }
                        }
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
                draftSessionsByNote.remove(note.id)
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
                    draftSessionsByNote[note.id] = listOf(completed)
                    saveCurrentDraftSession(note)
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
                    feedback.showSmart(context, stopped.errorMsg.orEmpty(), Toast.LENGTH_LONG)
                }
            }
        }
    }

    fun rewriteNoteDocuments(
        targetNote: ClassNote,
        mode: String // "outline" | "record" | "both"
    ) {
        if (isSummarizing || isRetranscribing || targetNote.id in tasks.busy) return
        if (targetNote.transcript.isNotEmpty()) {
            val action = when (mode) {
                "record" -> RECORD_ONLY
                "outline" -> SUMMARY_ONLY
                else -> DOC
            }
            LectureQueue.submit(context,listOf(Plan(targetNote.id,listOf(action))))
            return
        }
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
                    feedback.showSmart(context, "ASR 失败：${asr.exceptionOrNull()?.message}", Toast.LENGTH_LONG)
                    return@launch
                }
            }
            val rawText = if (segments.isNotEmpty()) {
                DeepSeekAndAsrClient.formatTranscriptCompactForLlm(segments)
            } else {
                targetNote.lectureRecordMarkdown.ifBlank { targetNote.summaryMarkdown }
            }
            val enrichedAttachments = DeepSeekAndAsrClient.ensureSlideAttachmentsAnalyzed(
                attachments = targetNote.attachments,
                courseName = targetNote.courseName,
                keywords = kw,
                transcriptSegments = segments,
                referenceDayMillis = targetNote.recordedSpans.firstOrNull()?.wallStartMs,
                settings = settings
            )
            val workingNote = if (enrichedAttachments != targetNote.attachments) {
                targetNote.copy(attachments = enrichedAttachments).also {
                    AppRepository.updateNoteAcrossSemesters(context, it)
                }
            } else {
                targetNote
            }
            val ocrBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(enrichedAttachments)
            when (mode) {
                "record" -> {
                    val rec = DeepSeekAndAsrClient.generateLectureRecordWithDeepSeek(
                        courseName = workingNote.courseName,
                        keywords = kw,
                        transcriptText = rawText,
                        bookmarks = workingNote.anchors,
                        settings = settings,
                        ocrNotesBlock = ocrBlock,
                        savedQaBlock = com.kejipad.app.model.savedAnswers(workingNote, settings)
                    )
                    isSummarizing = false
                    rec.onSuccess { md ->
                        val nextTitle = AiPromptCatalog.buildConciseNoteTitle(
                            week = AppRepository.resolveEffectiveWeek(activeSemester),
                            courseName = workingNote.courseName,
                            summaryMarkdown = workingNote.summaryMarkdown,
                            recordMarkdown = md,
                            existingTitle = workingNote.title
                        )
                        AppRepository.updateNoteAcrossSemesters(
                            context,
                            workingNote.copy(
                                title = nextTitle,
                                lectureRecordMarkdown = md,
                                transcript = segments,
                                metricsText = "${settings.deepseekModel} 课堂记录已更新"
                            )
                        )
                        feedback.showSmart(context, "已生成/重写「课堂记录」", Toast.LENGTH_SHORT)
                    }.onFailure { err ->
                        feedback.showSmart(context, "课堂记录生成失败：${err.message}", Toast.LENGTH_LONG)
                    }
                }
                "both" -> {
                    val dual = DeepSeekAndAsrClient.generateDualLectureDocuments(
                        courseName = workingNote.courseName,
                        keywords = kw,
                        transcriptText = rawText,
                        bookmarks = workingNote.anchors,
                        settings = settings,
                        ocrNotesBlock = ocrBlock,
                        savedQaBlock = com.kejipad.app.model.savedAnswers(workingNote, settings)
                    )
                    isSummarizing = false
                    val nextSummary = dual.summaryResult.getOrDefault(workingNote.summaryMarkdown)
                    val nextRecord = dual.recordResult.getOrDefault(workingNote.lectureRecordMarkdown)
                    val nextTitle = if (dual.summaryResult.isSuccess || dual.recordResult.isSuccess) {
                        AiPromptCatalog.buildConciseNoteTitle(
                            week = AppRepository.resolveEffectiveWeek(activeSemester),
                            courseName = workingNote.courseName,
                            summaryMarkdown = nextSummary,
                            recordMarkdown = nextRecord,
                            existingTitle = workingNote.title
                        )
                    } else {
                        workingNote.title
                    }
                    val nextNote = workingNote.copy(
                        title = nextTitle,
                        summaryMarkdown = nextSummary,
                        lectureRecordMarkdown = nextRecord,
                        transcript = segments,
                        status = if (dual.summaryResult.isSuccess && dual.recordResult.isSuccess) "双文档已总结" else workingNote.status,
                        metricsText = "${settings.deepseekModel} 双文档更新完成"
                    )
                    AppRepository.updateNoteAcrossSemesters(context, nextNote)
                    feedback.showSmart(context, if (dual.summaryResult.isSuccess && dual.recordResult.isSuccess) "已同步更新「课程讲义」与「课堂记录」"
                        else "部分文档更新成功，请检查网络或配置", Toast.LENGTH_SHORT)
                }
                else -> {
                    val sum = DeepSeekAndAsrClient.summarizeWithDeepSeek(
                        courseName = workingNote.courseName,
                        keywords = kw,
                        transcriptText = rawText,
                        bookmarks = workingNote.anchors,
                        settings = settings,
                        ocrNotesBlock = ocrBlock,
                        savedQaBlock = com.kejipad.app.model.savedAnswers(workingNote, settings)
                    )
                    isSummarizing = false
                    sum.onSuccess { md ->
                        val nextTitle = AiPromptCatalog.buildConciseNoteTitle(
                            week = AppRepository.resolveEffectiveWeek(activeSemester),
                            courseName = workingNote.courseName,
                            summaryMarkdown = md,
                            recordMarkdown = workingNote.lectureRecordMarkdown,
                            existingTitle = workingNote.title
                        )
                        AppRepository.updateNoteAcrossSemesters(
                            context,
                            workingNote.copy(
                                title = nextTitle,
                                summaryMarkdown = md,
                                transcript = segments,
                                status = "已整理",
                                metricsText = "${settings.deepseekModel} 课程讲义已更新"
                            )
                        )
                        feedback.showSmart(context, "已按「课程讲义」重新整理完成", Toast.LENGTH_SHORT)
                    }.onFailure { err ->
                        feedback.showSmart(context, "总结失败：${err.message}", Toast.LENGTH_LONG)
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
            feedback.showSmart(context, "当前窗口还没有可保存的联合陪学结果", Toast.LENGTH_SHORT)
            return
        }
        val firstQ = draftTurns.first().question
            .replace(Regex("""^【引用「[^」]*」】"""), "")
            .trim()
            .ifBlank { "联合学习记录" }
            .take(22)
        val timeLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date())
        val session = AiStudySession(
            id = "csess_${UUID.randomUUID().toString().take(8)}",
            title = firstQ,
            createdAtText = timeLabel,
            turns = draftTurns
        )
        AppRepository.updateCourseStudySessions(context, semesterId, courseName) { prev -> prev + session }
        draftCourseStudyByCourse.remove(courseName)
        activeSavedCourseSessIdByCourse[courseName] = session.id
        feedback.showSmart(context, "已保存《$courseName》联合学习记录", Toast.LENGTH_SHORT)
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
            feedback.showSmart(context, "请输入联合学习提问或先添加图片", Toast.LENGTH_SHORT)
            return
        }
        pendingNoteImagePath = null
        courseQaJob?.cancel()

        val kw = courses.find { it.name == courseName }?.keywords.orEmpty()
        val isIsolatedVisionTurn = stagedImageFile != null
        val excluded = excludedJointNoteIdsByCourse[courseName].orEmpty()
        val includedNotes = courseNotes.filter { it.id !in excluded && it.isKnowledgeSource() }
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
            usedWebSearch = false,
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
                    onWebSearchState = { wsState ->
                        val activeNow = wsState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE ||
                            wsState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY
                        streamingCourseQa = streamingCourseQa?.copy(usedWebSearch = activeNow)
                    },
                    onResetStream = {
                        streamingCourseQa = streamingCourseQa?.copy(answerMarkdown = "", reasoningMarkdown = "")
                    },
                    onReasoningDelta = { r -> streamingCourseQa = streamingCourseQa?.let { it.copy(reasoningMarkdown = it.reasoningMarkdown + r) } },
                    onContentDelta = { d -> streamingCourseQa = streamingCourseQa?.let { it.copy(answerMarkdown = it.answerMarkdown + d) } }
                )
            }
            res.onSuccess { streamRes ->
                val cur = streamingCourseQa
                val finalAnswer = streamRes.fullAnswer.ifBlank { cur?.answerMarkdown.orEmpty() }
                val finalReasoning = streamRes.fullReasoning.ifBlank { cur?.reasoningMarkdown.orEmpty() }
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
                    usedWebSearch = streamRes.webSearchActive,
                    usedThinking = noteEnableThink,
                    statusLine = buildString {
                        if (usageText.isNotBlank()) append(usageText)
                        else append(if (validSavedId != null) "已同步保存至课程档案" else "联合草稿 · 可点保存记录")
                        when (streamRes.webSearchState) {
                            DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE -> {
                                append(" · 原生联网完成")
                                if (streamRes.citations.isNotEmpty()) append("（${streamRes.citations.size} 篇来源）")
                            }
                            DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY -> {
                                append(" · Tavily 兜底联网")
                                if (streamRes.citations.isNotEmpty()) append("（${streamRes.citations.size} 篇来源）")
                            }
                            else -> {
                                if (streamRes.citations.isNotEmpty()) append(" · 参考 ${streamRes.citations.size} 篇来源")
                                else if (noteEnableWeb && stagedImageFile == null && !streamRes.webSearchActive && !streamRes.webSearchNotice.isNullOrBlank()) {
                                    append(" · ").append(streamRes.webSearchNotice)
                                }
                            }
                        }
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

    val anyModalOpen = showManualDialog || showExportDialog || showEditDialog ||
        showDetachAudioConfirm || showDeleteNoteConfirm || showRecycleBinDialog ||
        showMergeNotesDialog || showRemoteCaptureDialog || showTocMenu ||
        backupPreview != null || pendingDeleteStudySession != null
    val canHandleKeyboardShortcuts = isActiveTab && !anyModalOpen && !isSearchFocused && !isQaInputFocused && currentNote != null

    LaunchedEffect(isActiveTab, currentNote?.id, subTab, anyModalOpen) {
        if (canHandleKeyboardShortcuts && subTab != 3) {
            runCatching { detailFocusRequester.requestFocus() }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.onPreviewKeyEvent { ev ->
            if (!canHandleKeyboardShortcuts) return@onPreviewKeyEvent false
            if (ev.type != KeyEventType.KeyDown || ev.nativeKeyEvent.repeatCount > 0 ||
                ev.isCtrlPressed || ev.isAltPressed || ev.isMetaPressed
            ) {
                return@onPreviewKeyEvent false
            }
            when (ev.nativeKeyEvent.keyCode) {
                AndroidKeyEvent.KEYCODE_SPACE -> {
                    if (subTab != 3 && hasLocalAudio) {
                        togglePlay()
                        true
                    } else false
                }
                AndroidKeyEvent.KEYCODE_LEFT_BRACKET -> {
                    if (subTab != 3 && hasLocalAudio) {
                        seekToSec((playPosSec - 10).coerceAtLeast(0))
                        true
                    } else false
                }
                AndroidKeyEvent.KEYCODE_RIGHT_BRACKET -> {
                    if (subTab != 3 && hasLocalAudio) {
                        seekToSec((playPosSec + 10).coerceAtMost(currentNote.durationSec.coerceAtLeast(1)))
                        true
                    } else false
                }
                AndroidKeyEvent.KEYCODE_M -> {
                    if (subTab == 0) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        memorizeMode = !memorizeMode
                        if (!memorizeMode) revealedClozeKeys = emptySet()
                        true
                    } else false
                }
                else -> false
            }
        }
    ) { scaffoldPadding ->
    val haptics = rememberKeJiHaptics()
    val studyNoteIds by produceState(
        emptySet<String>(),
        selectedSemesterFilterId,
        activeSemester.id,
        studyRevision,
        semesters
    ) {
        val semIds = if (selectedSemesterFilterId == "ALL") {
            semesters.map { it.id }
        } else {
            listOf(selectedSemesterFilterId.ifBlank { activeSemester.id })
        }
        value = withContext(Dispatchers.IO) {
            semIds.flatMap { sid ->
                AppRepository.loadStudyBankQuestions(context, sid)
                    .filter { !it.archived }
                    .map { it.noteId }
            }.toSet()
        }
    }
    var kbSplitFraction by rememberSaveable { mutableFloatStateOf(0.27f) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(scaffoldPadding)) {
        val isWide = maxWidth >= KeJiLayout.WideContentMin
        val totalWidthPx = with(LocalDensity.current) { (maxWidth - 16.dp).toPx().coerceAtLeast(1f) }
        val hasRightDetail = jointStudyCourse != null || currentNote != null
        if (isActiveTab && !isWide && mobileShowDetail && hasRightDetail) {
            BackHandler {
                if (jointStudyCourse != null) notesVm.setJointStudyCourse(null)
                notesVm.setMobileShowDetail(false)
            }
        }
        val showListPane = (isWide && !focusReadingMode) || (!isWide && (!mobileShowDetail || !hasRightDetail))
        val showDetailPane = isWide || (mobileShowDetail && hasRightDetail)

        Row(modifier = Modifier.fillMaxSize()) {
            // 左侧：独立组件 NotesIndexPane（隔离重组作用域）
            if (showListPane) {
                NotesIndexPane(
                    modifier = Modifier
                        .let {
                            if (isWide) it.weight(kbSplitFraction.coerceIn(0.22f, 0.48f)).widthIn(min = KeJiLayout.NotesIndexMinWidth)
                            else it.fillMaxWidth()
                        }
                        .fillMaxHeight(),
                    scopedEntries = scopedEntries,
                    filteredEntries = filteredEntries,
                    semesters = semesters,
                    activeSemester = activeSemester,
                    selectedSemesterFilterId = selectedSemesterFilterId,
                    filterCourse = filterCourse,
                    searchQuery = searchQuery,
                    currentNoteId = currentNote?.id,
                    period=period, onPeriod={period=it}, newest=newest, onSort={newest=!newest},
                    audioExistsMap = audioExistsMap,
                    pendingJobs = pendingJobs,
                    hasTrashEntries = deletedTrashEntries.isNotEmpty(),
                    trashCount = deletedTrashEntries.size,
                    studyNoteIds = studyNoteIds,
                    isWide = isWide,
                    onOpenRecycleBin = { showRecycleBinDialog = true },
                    onOpenRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                    onBackupAll = ::backupAllKnowledge,
                    onOpenManualDialog = { showManualDialog = true },
                    onSelectSemester = { notesVm.selectSemester(it) },
                    onOpenMergeDialog = { showMergeNotesDialog = true },
                    onSearchQueryChange = { notesVm.updateSearchQuery(it) },
                    onSelectCourseFilter = { notesVm.selectCourseFilter(it) },
                    onToggleJointStudy = { ids ->
                        val host = filteredEntries.first { it.note.id in ids }.note
                        notesVm.selectNote(host.id,!isWide)
                        openFreshCompanionWindow(host.id)
                        quotedAiText=null;pendingNoteImagePath=null
                        referenceSets[host.id]=ids.toList()
                        focusedSegment=null
                        subTab=3
                    },
                    onSelectNote = { id, showDetail ->
                        if (id != studyBannerNoteId) {
                            studyBannerNoteId = ""
                            studyBannerConcept = ""
                            studyBannerSec = null
                            studyBannerQuote = ""
                        }
                        notesVm.selectNote(id, showDetail)
                    },
                    onSelectNoteWithHit = { id, hit, showDetail ->
                        searchJump++
                        if (id != studyBannerNoteId) {
                            studyBannerNoteId = ""
                            studyBannerConcept = ""
                            studyBannerSec = null
                            studyBannerQuote = ""
                        }
                        notesVm.selectNote(id, showDetail)
                        subTab = hit.targetSubTab
                        if (hit.targetSubTab == 1) {
                            recordSubMode = hit.targetRecordSubMode
                        }
                        if (hit.seekSec != null) {
                            pendingScrollSeekSec = hit.seekSec
                            studyBannerNoteId = id
                            studyBannerSec = hit.seekSec
                            studyBannerQuote = searchQuery.trim()
                        } else {
                            studyBannerNoteId = id
                            studyBannerQuote = searchQuery.trim()
                            studyBannerSec = null
                        }
                    },
                    onClearAllFiltersForSearch = {
                        notesVm.selectSemester("ALL")
                        notesVm.selectCourseFilter("全部")
                        period = LectureRange()
                    },
                    onSearchFocusChanged = { isSearchFocused = it }
                )
            }

            if (isWide && showListPane && showDetailPane) {
                var isHandleDragging by remember { mutableStateOf(false) }
                val handleWidth by androidx.compose.animation.core.animateDpAsState(
                    targetValue = if (isHandleDragging) 5.dp else 3.dp,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f),
                    label = "kbSplitHandleW"
                )
                val handleColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (isHandleDragging) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.outlineVariant,
                    animationSpec = tween(150),
                    label = "kbSplitHandleC"
                )
                val handleHalo by androidx.compose.animation.animateColorAsState(
                    targetValue = if (isHandleDragging) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    else Color.Transparent,
                    animationSpec = tween(150),
                    label = "kbSplitHandleHalo"
                )
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .fillMaxHeight()
                        .pointerInput(totalWidthPx) {
                            detectHorizontalDragGestures(
                                onDragStart = { isHandleDragging = true },
                                onDragEnd = { isHandleDragging = false },
                                onDragCancel = { isHandleDragging = false }
                            ) { change, dragAmount ->
                                change.consume()
                                kbSplitFraction = (kbSplitFraction + dragAmount / totalWidthPx).coerceIn(0.20f, 0.48f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(72.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(handleHalo)
                    )
                    Box(
                        modifier = Modifier
                            .width(handleWidth)
                            .height(58.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isHandleDragging) handleColor else MaterialTheme.colorScheme.surface)
                            .border(0.75.dp, handleColor, RoundedCornerShape(999.dp))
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
                            scopedEntries.filter { it.note.courseName == activeJointCourse && it.note.isKnowledgeSource() }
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
                                    feedback.showSmart(context, "至少需保留 1 节课参与联合学习", Toast.LENGTH_SHORT)
                                }
                            },
                            onExitJointStudy = {
                                notesVm.setJointStudyCourse(null)
                                if (!isWide && currentNote == null) notesVm.setMobileShowDetail(false)
                            },
                            savedSessions = jointSavedSessions,
                            draftTurns = jointDrafts,
                            activeSavedSessionId = jointActiveSavedId,
                            streamingQa = streamingCourseQa,
                            qaDraft = noteQaDraft,
                            onQaDraftChange = { savedQuestion.replace(it) },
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
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            val hasFilter = filterCourse != "全部" || searchQuery.isNotBlank() || period != LectureRange()
                            KeJiEmptyState(
                                illustration = com.kejipad.app.R.drawable.kj_lookup,
                                title = if (hasFilter) "没有匹配的笔记" else "知识库暂无笔记",
                                description = if (hasFilter) {
                                    "当前课程筛选或搜索关键词下暂无结果，可一键恢复全部视图。"
                                } else {
                                    "完成一节课堂录音或从文件库导入音频总结后，笔记将永久沉淀到这里。"
                                },
                                actionLabel = if (hasFilter) "显示全部笔记" else null,
                                onAction = if (hasFilter) {
                                    {
                                        period=LectureRange()
                                        notesVm.selectCourseFilter("全部")
                                        notesVm.updateSearchQuery("")
                                    }
                                } else null
                            )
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
                        val noteStudyQuestionCount by produceState(0, currentEntry.semesterId, currentNote.id, studyRevision) {
                            value = withContext(Dispatchers.IO) {
                                AppRepository.loadStudyBankQuestions(context, currentEntry.semesterId)
                                    .count { !it.archived && it.noteId == currentNote.id }
                            }
                        }
                        LaunchedEffect(currentNote.id, noteIdNonce, pendingScrollSeekSec) {
                            val sec = pendingScrollSeekSec ?: return@LaunchedEffect
                            if (initialNoteId.isNotBlank() && currentNote.id != initialNoteId) return@LaunchedEffect
                            val safeSeek = (sec - 3).coerceAtLeast(0)
                            playPosSec = sec
                            val path = currentNote.audioPath
                            if (path.isNotBlank()) {
                                val exists = withContext(Dispatchers.IO) { File(path).exists() }
                                if (exists) {
                                    val mp = player ?: preparePlayerSafely(path)?.also { player = it }
                                    mp?.let { runCatching { it.seekTo(safeSeek * 1000) } }
                                }
                            }
                            if (transcriptGrouping.blocks.isEmpty()) {
                                subTab = if (currentNote.lectureRecordMarkdown.isNotBlank()) {
                                    recordSubMode = 0
                                    1
                                } else 0
                                pendingScrollSeekSec = null
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.focusRequester(detailFocusRequester).focusable()
                        ) {
                            Column {
                                if (!isWide) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 12.dp, top = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = { notesVm.setMobileShowDetail(false) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("返回笔记列表")
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                                        val task = tasks.latest[currentNote.id]
                                        if (activePendingJob != null || task?.pending == true) {
                                            Text(
                                                text = task?.takeIf { it.pending }?.short
                                                    ?: activePendingJob?.lastError?.take(72)?.takeIf { it.isNotBlank() }
                                                    ?: "录音已保存 · 可继续处理",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = keJiColors.warning.onTint(0.12f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (hasLocalAudio && activePendingJob != null && currentNote.id !in tasks.busy) {
                                            OutlinedButton(
                                                onClick = {
                                                    TranscribeAndSummarizeWorker.enqueue(context, currentNote.id)
                                                    feedback.showSmart(context, "已触发后台断点续传转写与总结", Toast.LENGTH_SHORT)
                                                },
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.width(4.dp))
                                                Text("后台续传")
                                            }
                                        }
                                        if (focusReadingMode && isWide && subTab != 0) {
                                            IconButton(onClick = {
                                                haptics.tick()
                                                focusReadingMode = false
                                            }, modifier = Modifier.size(34.dp)) {
                                                Icon(
                                                    imageVector = Icons.Default.FullscreenExit,
                                                    contentDescription = "恢复侧栏",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (subTab == 0 && tocHeadings.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = { haptics.tick(); showTocMenu = true },
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("目录")
                                            }
                                        }
                                        if (subTab == 0 || subTab == 1) {
                                            val toolsHighlight = (subTab == 0 && memorizeMode) || focusReadingMode || settings.hasCustomReadingTypography()
                                            Box {
                                                OutlinedButton(
                                                    onClick = { showReadingToolsMenu = true },
                                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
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
                                                        text = if (subTab == 0 && memorizeMode) "挖空中" else "Aa 阅读",
                                                        color = if (toolsHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showReadingToolsMenu,
                                                    onDismissRequest = { showReadingToolsMenu = false },
                                                    shape = RoundedCornerShape(KeJiRadius.Container),
                                                    containerColor = MaterialTheme.colorScheme.surface,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                ) {
                                                    ReadingQuickControlPopover(
                                                        settings = settings,
                                                        subTab = subTab,
                                                        memorizeMode = memorizeMode,
                                                        revealedCount = revealedClozeKeys.size,
                                                        totalClozeCount = allClozeKeys.size,
                                                        hasSlides = hasSlides,
                                                        slideCount = currentNote.attachments.size,
                                                        isWide = isWide,
                                                        focusReadingMode = focusReadingMode,
                                                        onUpdateSettings = { updated ->
                                                            AppRepository.updateSettings(context, updated, reschedule = false)
                                                        },
                                                        onToggleMemorize = {
                                                            memorizeMode = !memorizeMode
                                                            if (!memorizeMode) revealedClozeKeys = emptySet()
                                                        },
                                                        onToggleRevealAllCloze = {
                                                            val allRevealed = revealedClozeKeys.size >= allClozeKeys.size
                                                            revealedClozeKeys = if (allRevealed) emptySet() else allClozeKeys
                                                        },
                                                        onInsertSlide = {
                                                            slideGalleryLauncher.launch("image/*")
                                                        },
                                                        onToggleFocusReading = {
                                                            focusReadingMode = !focusReadingMode
                                                        },
                                                        onDismiss = { showReadingToolsMenu = false }
                                                    )
                                                }
                                            }
                                        }
                                        if (isWide && subTab != 3 && onOpenStudyForNote != null) {
                                            Button(
                                                onClick = {
                                                    haptics.confirm()
                                                    onOpenStudyForNote(currentNote.courseName, currentNote.id)
                                                },
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.School,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (noteStudyQuestionCount > 0) "练本讲·$noteStudyQuestionCount" else "生成考点")
                                            }
                                        }
                                        val sameCourseCount = scopedEntries.count { it.note.courseName == currentNote.courseName }
                                        Box {
                                            IconButton(onClick = { showMoreActionsMenu = true }, modifier = Modifier.size(34.dp)) {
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
                                                if ((!isWide || subTab == 3) && onOpenStudyForNote != null) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(if (noteStudyQuestionCount > 0) "到学习台练本讲 ($noteStudyQuestionCount 题)" else "到学习台生成本讲考点")
                                                        },
                                                        leadingIcon = { Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                                                        onClick = {
                                                            showMoreActionsMenu = false
                                                            onOpenStudyForNote(currentNote.courseName, currentNote.id)
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("导出讲义 / 录音") },
                                                    leadingIcon = { Icon(Icons.Default.IosShare, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        showExportDialog = true
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            when {
                                                                isSummarizing -> "正在整理…"
                                                                subTab == 1 -> "重新整理「课堂记录」"
                                                                else -> "重新整理「课程讲义」"
                                                            }
                                                        )
                                                    },
                                                    enabled = !isSummarizing && !isRetranscribing && currentNote.id !in tasks.busy,
                                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        rewriteNoteDocuments(
                                                            targetNote = currentNote,
                                                            mode = if (subTab == 1) "record" else "outline"
                                                        )
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (currentNote.id in tasks.busy) "后台处理中 · 查看任务记录" else "同步重整「课程讲义 + 课堂记录」") },
                                                    enabled = !isSummarizing && !isRetranscribing && currentNote.id !in tasks.busy,
                                                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        if (activePendingJob != null) TranscribeAndSummarizeWorker.enqueue(context,currentNote.id)
                                                        else if (currentNote.transcript.isEmpty() && hasLocalAudio) TranscribeAndSummarizeWorker.fromExisting(context,currentNote)
                                                        else if (currentNote.transcript.isEmpty()) rewriteNoteDocuments(currentNote, mode = "both")
                                                        else NoteBatchWorker.enqueue(context, listOf(currentNote.id),docs=true,bank=false)
                                                    }
                                                )
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    text = { Text("编辑标题与正文") },
                                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showMoreActionsMenu = false
                                                        showEditDialog = true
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
                                                        text = { Text("删录音留笔记（释放空间）", color = keJiColors.warning) },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.CleaningServices,
                                                                contentDescription = null,
                                                                modifier = Modifier.size(18.dp),
                                                                tint = keJiColors.warning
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

                                // 紧凑分段胶囊切换器：释放更多纵向正文空间
                                val visibleTabIds = remember { listOf(0, 1, 3) }
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Card),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        visibleTabIds.forEach { tabId ->
                                            val selected = subTab == tabId
                                            val title = when (tabId) {
                                                0 -> "课程讲义"
                                                1 -> "课堂记录"
                                                else -> "AI 陪学"
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                                shadowElevation = if (selected) 1.dp else 0.dp,
                                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)) else null,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        if (subTab != tabId) {
                                                            haptics.tick()
                                                            subTab = tabId
                                                        }
                                                    }
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = title,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 仅当由学习台带着考点坐标跳入时显示极薄回溯条（跨 3 个阅读标签常驻，支持一键微听与返回原题）
                        if (studyBannerConcept.isNotBlank() && currentNote.id == studyBannerNoteId) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = buildString {
                                            append("考点回溯「").append(studyBannerConcept).append("」")
                                            studyBannerSec?.let { append(" · ${formatMmSs(it)}") }
                                            if (studyBannerQuote.isNotBlank()) {
                                                append(" · 「${studyBannerQuote.take(24)}」")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (subTab != 0 && studyBannerSec != null && hasLocalAudio) {
                                        Surface(
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                            modifier = Modifier.clickable {
                                                seekToSec((studyBannerSec!! - 3).coerceAtLeast(0))
                                            }
                                        ) {
                                            Text(
                                                text = "▶ 播放",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (onReturnToStudy != null) {
                                        Surface(
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable {
                                                studyBannerConcept = ""
                                                onReturnToStudy()
                                            }
                                        ) {
                                            Text(
                                                text = "← 返回刷题",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "关闭回溯提示",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp).clickable {
                                            studyBannerConcept = ""
                                            studyBannerNoteId = ""
                                        }
                                    )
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
                            AnimatedContent(
                                targetState = subTab,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
                                },
                                label = "notesSubTabFade"
                            ) { activeSubTab ->
                            when (activeSubTab) {
                                0 -> {
                                    val palette = resolvePaperPalette(settings.noteHighlightColorHex, settings.readingPaperTone)
                                    val sideBlocks = transcriptGrouping.blocks
                                    val canSplitTranscript = isWide && sideBlocks.isNotEmpty()
                                    val showingSplit = canSplitTranscript && splitSummaryTranscript
                                    var locatedBlock by remember(currentNote.id, showingSplit) { mutableIntStateOf(-1) }
                                    var lookupJob by remember(currentNote.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
                                    val lookupScope = rememberCoroutineScope()
                                    fun locateExcerpt(text: String, inTranscript: Boolean) {
                                        lookupJob?.cancel()
                                        lookupJob = lookupScope.launch {
                                            val blocks = parsedBlocksForNote
                                            val target = withContext(Dispatchers.Default) {
                                                uniqueExcerptIndex(text, if (inTranscript) sideBlocks.map { it.combinedText }
                                                    else blocks.map(::readingText))
                                            }
                                            if (target == null) {
                                                feedback.showSmart(context, "没有找到唯一对应的原文，试试选取更完整的一句", Toast.LENGTH_SHORT)
                                            } else if (inTranscript) {
                                                autoFollowTranscript = false
                                                locatedBlock = target
                                                transcriptListState.animateScrollToItem(target)
                                            } else {
                                                outlineListState.animateScrollToItem(target + headerOffset)
                                            }
                                        }
                                    }
                                    LaunchedEffect(autoFollowTranscript) { if (autoFollowTranscript) locatedBlock = -1 }

                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (canSplitTranscript) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                                    color = if (showingSplit) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (showingSplit) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                                        else MaterialTheme.colorScheme.outlineVariant
                                                    ),
                                                    modifier = Modifier.clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        splitSummaryTranscript = !splitSummaryTranscript
                                                    }
                                                ) {
                                                    Text(
                                                        text = if (showingSplit) "收起逐字稿对照" else "并排对照逐字稿",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (showingSplit) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                        // 仅在主动开启「背诵挖空模式」时显示超薄快捷条，常规阅读完全不占位
                                        if (memorizeMode) {
                                            Surface(
                                                shape = RoundedCornerShape(KeJiRadius.Card),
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
                                                        val nextHidden = allClozeKeys.firstOrNull { it !in revealedClozeKeys }
                                                        if (nextHidden != null) {
                                                            Surface(
                                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                                color = MaterialTheme.colorScheme.surface,
                                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                                modifier = Modifier.clickable {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    revealedClozeKeys = revealedClozeKeys + nextHidden
                                                                }
                                                            ) {
                                                                Text(
                                                                    text = "揭晓下一词",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                                )
                                                            }
                                                        }
                                                        val allRevealed = revealedClozeKeys.size >= allClozeKeys.size
                                                        Surface(
                                                            shape = RoundedCornerShape(KeJiRadius.Control),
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
                                                        shape = RoundedCornerShape(KeJiRadius.Control),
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

                                        val summaryPane: @Composable (Modifier) -> Unit = { paneMod ->
                                            Surface(
                                                modifier = paneMod,
                                                shape = RoundedCornerShape(KeJiRadius.Container),
                                                color = palette.paperBg,
                                                border = BorderStroke(1.dp, palette.borderColor)
                                            ) {
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    RichNoteLazyColumn(
                                                        markdown = currentNote.summaryMarkdown,
                                                        onTimestampClick = { sec ->
                                                            if (!showingSplit) subTab = 1
                                                            seekToSec(sec)
                                                        },
                                                        modifier = Modifier.fillMaxSize(),
                                                        listState = outlineListState,
                                                        onBlocksReady = { parsedBlocksForNote = it },
                                                        readingConfig = settings.toStudyReadingConfig(
                                                            memorizeMode = memorizeMode,
                                                            revealedClozeKeys = revealedClozeKeys,
                                                            onToggleCloze = { key ->
                                                                revealedClozeKeys = if (key in revealedClozeKeys) {
                                                                    revealedClozeKeys - key
                                                                } else {
                                                                    revealedClozeKeys + key
                                                                }
                                                            },
                                                            onAskSnippet = { snippet ->
                                                                quotedAiText = snippet
                                                                subTab = 3
                                                            },
                                                            highlightQuote = if (currentNote.id == studyBannerNoteId) studyBannerQuote else "",
                                                            highlightNonce = noteIdNonce + searchJump
                                                        ),
                                                        headerContent = if (hasSlides) {
                                                            {
                                                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                                    SlideAttachmentsStrip(
                                                                        attachments = currentNote.attachments,
                                                                        onTimestampClick = { sec ->
                                                                            if (!showingSplit) subTab = 1
                                                                            seekToSec(sec)
                                                                        },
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
                                                    val totalBlocks = parsedBlocksForNote.size
                                                    val rawReadingProgress by remember(totalBlocks) {
                                                        androidx.compose.runtime.derivedStateOf {
                                                            if (totalBlocks <= 1) 0f
                                                            else (outlineListState.firstVisibleItemIndex.toFloat() / (totalBlocks - 1).coerceAtLeast(1))
                                                                .coerceIn(0f, 1f)
                                                        }
                                                    }
                                                    val smoothReadingProgress by androidx.compose.animation.core.animateFloatAsState(
                                                        targetValue = rawReadingProgress,
                                                        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 320f),
                                                        label = "summaryReadingLine"
                                                    )
                                                    val readingLineAlpha by androidx.compose.animation.core.animateFloatAsState(
                                                        targetValue = if (smoothReadingProgress > 0.02f) 1f else 0f,
                                                        animationSpec = tween(200),
                                                        label = "summaryReadingLineAlpha"
                                                    )
                                                    if (readingLineAlpha > 0.01f) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopStart)
                                                                .fillMaxWidth(smoothReadingProgress.coerceIn(0.005f, 1f))
                                                                .height(2.dp)
                                                                .graphicsLayer { alpha = readingLineAlpha }
                                                                .clip(RoundedCornerShape(topEnd = 999.dp, bottomEnd = 999.dp))
                                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            val sideDrawerWidth = (maxWidth * 0.40f).coerceIn(240.dp, 460.dp)
                                            Row(modifier = Modifier.fillMaxSize()) {
                                                val findExcerpt: ((String) -> Unit)? = if (showingSplit) {
                                                    { text -> locateExcerpt(text, true) }
                                                } else null
                                                androidx.compose.runtime.CompositionLocalProvider(
                                                    com.kejipad.app.ui.components.LocalTranscriptLookup provides findExcerpt
                                                ) { summaryPane(Modifier.weight(1f).fillMaxHeight()) }
                                                androidx.compose.animation.AnimatedVisibility(
                                                    visible = showingSplit,
                                                    enter = fadeIn(tween(180)) + androidx.compose.animation.expandHorizontally(
                                                        animationSpec = androidx.compose.animation.core.spring(
                                                            dampingRatio = 0.78f,
                                                            stiffness = 340f
                                                        ),
                                                        expandFrom = Alignment.End
                                                    ),
                                                    exit = fadeOut(tween(140)) + androidx.compose.animation.shrinkHorizontally(
                                                        animationSpec = tween(180),
                                                        shrinkTowards = Alignment.End
                                                    ),
                                                    label = "splitTranscriptDrawer"
                                                ) {
                                                    Row(modifier = Modifier.fillMaxHeight()) {
                                                        Spacer(Modifier.width(10.dp))
                                                        Surface(
                                                            modifier = Modifier.width(sideDrawerWidth).fillMaxHeight(),
                                                            shape = RoundedCornerShape(KeJiRadius.Container),
                                                            color = MaterialTheme.colorScheme.surface,
                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                        ) {
                                                            val activeSideIdx = remember(sideBlocks, playPosSec) {
                                                                sideBlocks.indexOfLast { it.startSec <= playPosSec }
                                                            }
                                                            LaunchedEffect(activeSideIdx, isPlaying, autoFollowTranscript) {
                                                                if (isPlaying && autoFollowTranscript && activeSideIdx >= 0) {
                                                                    runCatching {
                                                                        transcriptListState.animateScrollToItem((activeSideIdx - 1).coerceAtLeast(0))
                                                                    }
                                                                }
                                                            }
                                                            Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                                    Text("逐字稿对照", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                                                                    QaTogglePill(
                                                                        text = if (autoFollowTranscript) "播放跟随" else "恢复跟随",
                                                                        selected = autoFollowTranscript,
                                                                        onClick = { autoFollowTranscript = !autoFollowTranscript }
                                                                    )
                                                                }
                                                                LazyColumn(
                                                                    state = transcriptListState,
                                                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                                ) {
                                                                    itemsIndexed(
                                                                        items = sideBlocks,
                                                                        key = { bIdx, block -> "side_${block.startSec}_${block.endSec}_$bIdx" }
                                                                    ) { bIdx, block ->
                                                                        val isCurrent = (isPlaying || playPosSec > 0) && bIdx == activeSideIdx
                                                                        val sideTint by androidx.compose.animation.animateColorAsState(
                                                                            if (bIdx == locatedBlock) MaterialTheme.colorScheme.tertiaryContainer
                                                                            else if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = .10f)
                                                                            else MaterialTheme.colorScheme.background,
                                                                            tween(175), label = "activeTranscript")
                                                                        val rangeLabel = if (block.endSec > block.startSec) {
                                                                            "${formatMmSs(block.startSec)}-${formatMmSs(block.endSec)}"
                                                                        } else formatMmSs(block.startSec)
                                                                        Surface(
                                                                            modifier = Modifier
                                                                                .fillMaxWidth()
                                                                                .clickable { seekToSec(block.startSec) },
                                                                            shape = RoundedCornerShape(KeJiRadius.Card),
                                                                            color = sideTint,
                                                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                                        ) {
                                                                            Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                                                Text(
                                                                                    modifier = Modifier.weight(1f),
                                                                                    text = rangeLabel,
                                                                                    style = MaterialTheme.typography.labelSmall,
                                                                                    fontWeight = FontWeight.SemiBold,
                                                                                    color = MaterialTheme.colorScheme.primary
                                                                                )
                                                                                TextButton(onClick = {
                                                                                    val text = block.segments.lastOrNull { it.timeSec <= playPosSec }?.text
                                                                                        ?: block.segments.firstOrNull()?.text.orEmpty()
                                                                                    locateExcerpt(text, false)
                                                                                }) { Text("找讲义", style = MaterialTheme.typography.labelSmall) }
                                                                                }
                                                                                Text(
                                                                                    text = block.combinedText,
                                                                                    style = MaterialTheme.typography.bodySmall,
                                                                                    color = MaterialTheme.colorScheme.onSurface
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
                                    }
                                }

                                1 -> {
                                    val palette = resolvePaperPalette(settings.noteHighlightColorHex, settings.readingPaperTone)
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
                                                text = if (currentNote.classAffairsMarkdown.isBlank()) "作业与事务" else "作业与事务  •",
                                                selected = recordSubMode == 3, onClick = { recordSubMode = 3 }
                                            )
                                            QaTogglePill(
                                                text = "原始逐字稿",
                                                selected = recordSubMode == 1,
                                                onClick = { recordSubMode = 1 }
                                            )
                                            QaTogglePill(
                                                text = "课件与手记",
                                                selected = recordSubMode == 2,
                                                onClick = { recordSubMode = 2 }
                                            )
                                            QaTogglePill(
                                                text = "课堂时光轴",
                                                selected = recordSubMode == 4,
                                                onClick = { recordSubMode = 4 }
                                            )
                                        }
                                        when (recordSubMode) {
                                            4 -> androidx.compose.runtime.key(currentNote.id) {
                                                LessonTimeline(currentNote, playPosSec, ::seekToSec)
                                            }
                                            3 -> Surface(modifier = Modifier.weight(1f).fillMaxWidth(),
                                                shape = RoundedCornerShape(KeJiRadius.Container), color = palette.paperBg) {
                                                RichNoteLazyColumn(
                                                    markdown = com.kejipad.app.model.affairsForReading(currentNote.classAffairsMarkdown).ifBlank { "本节暂无单独收录的作业、通知或课外资源。" },
                                                    onTimestampClick = ::seekToSec, modifier = Modifier.fillMaxSize(),
                                                    readingConfig = settings.toStudyReadingConfig(memorizeMode = false))
                                            }
                                            0 -> {
                                                if (currentNote.lectureRecordMarkdown.isBlank()) {
                                                    Surface(
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                        shape = RoundedCornerShape(KeJiRadius.Container),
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
                                                                enabled = !isSummarizing && !isRetranscribing && currentNote.id !in tasks.busy,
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
                                                        shape = RoundedCornerShape(KeJiRadius.Container),
                                                        color = palette.paperBg,
                                                        border = BorderStroke(1.dp, palette.borderColor)
                                                    ) {
                                                        RichNoteLazyColumn(
                                                            markdown = currentNote.lectureRecordMarkdown,
                                                            onTimestampClick = ::seekToSec,
                                                            modifier = Modifier.fillMaxSize(),
                                                            readingConfig = settings.toStudyReadingConfig(
                                                                memorizeMode = false,
                                                                slideAttachments = currentNote.attachments,
                                                                recordedSpans = currentNote.recordedSpans,
                                                                onAskSnippet = { snippet ->
                                                                    quotedAiText = snippet
                                                                    subTab = 3
                                                                },
                                                                highlightQuote = if (currentNote.id == studyBannerNoteId) studyBannerQuote else "",
                                                                highlightNonce = noteIdNonce + searchJump
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                            2 -> {
                                                Surface(
                                                    shape = RoundedCornerShape(KeJiRadius.Card),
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
                                                if (currentNote.anchors.filterNot { it.isAutomatic() }.isEmpty()) {
                                                    Text("本节课暂无标记的重点时间戳。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                } else {
                                                    LazyColumn(
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        items(
                                                            items = currentNote.anchors.filterNot { it.isAutomatic() }.mapIndexed { idx, a -> idx to a },
                                                            key = { (idx, a) -> "${a.timeSec}_${a.label}_$idx" },
                                                            contentType = { "anchor" }
                                                        ) { (_, anchor) ->
                                                            Surface(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                shape = RoundedCornerShape(KeJiRadius.Card),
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
                                                                    OutlinedButton(onClick = { seekToSec(anchor.timeSec) }, shape = RoundedCornerShape(KeJiRadius.Control)) {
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
                                                    color = if (isFullPrecision) keJiColors.success.onTint(0.08f) else MaterialTheme.colorScheme.onSurfaceVariant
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
                                                        shape = RoundedCornerShape(KeJiRadius.Control)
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
                                                            feedback.showSmart(context, "已复制 ASR 逐字稿到剪贴板", Toast.LENGTH_SHORT)
                                                        },
                                                        shape = RoundedCornerShape(KeJiRadius.Control)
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
                                                                CourseStorageManager.publishExport(
                                                                    context = context,
                                                                    sourceFile = outFile,
                                                                    semesterName = currentEntry.semesterName,
                                                                    courseName = currentNote.courseName,
                                                                    mimeType = "text/plain"
                                                                )
                                                                outFile
                                                            }.onSuccess { file ->
                                                                feedback.showSmart(context, "已导出逐字稿至 文档/课记Pad/${currentEntry.semesterName}/${currentNote.courseName}/${file.name}", Toast.LENGTH_LONG)
                                                                CourseStorageManager.shareFile(context, file, "text/plain")
                                                            }.onFailure { err ->
                                                                feedback.showSmart(context, "导出逐字稿失败：${err.message}", Toast.LENGTH_LONG)
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(KeJiRadius.Control)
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
                                            LaunchedEffect(currentNote.id, noteIdNonce, pendingScrollSeekSec, intervalBlocks) {
                                                val sec = pendingScrollSeekSec ?: return@LaunchedEffect
                                                if (initialNoteId.isNotBlank() && currentNote.id != initialNoteId) return@LaunchedEffect
                                                val blockIdx = intervalBlocks.indexOfLast { it.startSec <= sec }.coerceAtLeast(0)
                                                kotlinx.coroutines.yield()
                                                runCatching { transcriptListState.scrollToItem(blockIdx) }
                                                pendingScrollSeekSec = null
                                            }
                                            LaunchedEffect(activeBlockIdx, isPlaying, autoFollowTranscript) {
                                                if (isPlaying && autoFollowTranscript && activeBlockIdx >= 0) {
                                                    runCatching {
                                                        transcriptListState.animateScrollToItem((activeBlockIdx - 1).coerceAtLeast(0))
                                                    }
                                                }
                                            }
                                            val jumpBlockIdx = remember(intervalBlocks, studyBannerSec, studyBannerNoteId, currentNote.id, studyBannerQuote) {
                                                if (currentNote.id != studyBannerNoteId) -1
                                                else studyBannerSec?.let { sec ->
                                                    intervalBlocks.indexOfLast { it.startSec <= sec }
                                                } ?: if (studyBannerQuote.length >= 6) {
                                                    intervalBlocks.indexOfFirst { it.combinedText.contains(studyBannerQuote.take(16)) }
                                                } else -1
                                            }
                                            val transcriptSweepProgress = remember(currentNote.id, noteIdNonce, jumpBlockIdx) {
                                                Animatable(0f)
                                            }
                                            val transcriptSweepAlpha = remember(currentNote.id, noteIdNonce, jumpBlockIdx) {
                                                Animatable(0.30f)
                                            }
                                            LaunchedEffect(currentNote.id, noteIdNonce, jumpBlockIdx) {
                                                if (jumpBlockIdx >= 0) {
                                                    transcriptSweepProgress.snapTo(0f)
                                                    transcriptSweepAlpha.snapTo(0.32f)
                                                    transcriptSweepProgress.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
                                                    kotlinx.coroutines.delay(550L)
                                                    transcriptSweepAlpha.animateTo(0.08f, tween(700))
                                                }
                                            }
                                            val sweepHighlightColor = keJiColors.warning
                                            LazyColumn(
                                                state = transcriptListState,
                                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                itemsIndexed(
                                                    items = intervalBlocks,
                                                    key = { bIdx, block -> "${block.startSec}_${block.endSec}_$bIdx" },
                                                    contentType = { _, _ -> "transcript_block" }
                                                ) { bIdx, block ->
                                                    val isStudyJumpedBlock = bIdx == jumpBlockIdx && transcriptSweepProgress.value > 0f
                                                    val isCurrentBlock = (isPlaying || playPosSec > 0 || (studyBannerSec != null && currentNote.id == studyBannerNoteId)) && bIdx == activeBlockIdx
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
                                                        shape = RoundedCornerShape(KeJiRadius.Card),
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
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .drawBehind {
                                                                    if (isStudyJumpedBlock) {
                                                                        drawRoundRect(
                                                                            color = sweepHighlightColor.copy(alpha = transcriptSweepAlpha.value),
                                                                            size = Size(size.width * transcriptSweepProgress.value, size.height),
                                                                            cornerRadius = CornerRadius(KeJiRadius.Card.toPx(), KeJiRadius.Card.toPx())
                                                                        )
                                                                    }
                                                                }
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
                                                                shape = RoundedCornerShape(KeJiRadius.Control),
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
                                                                shape = RoundedCornerShape(KeJiRadius.Control),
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
                                }

                                else -> {
                                    val history=resolveSavedStudySessions(currentNote)
                                    val session=history.find { it.id==activeSavedSessionIdByNote[currentNote.id] }
                                    val turns=(session?.turns.orEmpty()+draftSessionsByNote[currentNote.id].orEmpty()+listOfNotNull(streamingNoteQa)).distinctBy { it.id }
                                    val tutorMarkers = remember(currentNote.anchors, currentNote.attachments) {
                                        (currentNote.anchors.filterNot { it.isAutomatic() }.map { it.timeSec to "课堂重点" } +
                                            currentNote.attachments.map { it.timeSec to "板书标记" }).sortedBy { it.first }.distinctBy { it.first }
                                    }
                                    androidx.compose.runtime.key(currentNote.id) {
                                        TutorPane(
                                            note=currentNote, semester=currentEntry.semesterId,
                                            library=semesters.flatMap { it.notes }.filter { it.isKnowledgeSource() },
                                            refs=referenceSets[currentNote.id] ?: listOf(currentNote.id),
                                            setRefs={ ids ->
                                                openFreshCompanionWindow(currentNote.id)
                                                referenceSets[currentNote.id]=ids
                                                quotedAiText=null
                                            },
                                            turns=turns, history=history, routedBadges=tutorAnswerBadges,
                                            branch = { turn ->
                                                val prefix = turns.takeWhile { it.id != turn.id }
                                                val latest = AppRepository.findNoteById(currentNote.id)
                                                if (latest != null && turns.any { it.id == turn.id }) {
                                                    val id = "sess_" + UUID.randomUUID().toString().take(12)
                                                    val sources = (turn.sourceNoteIds ?: referenceSets[currentNote.id] ?: listOf(currentNote.id)).distinct()
                                                    val fork = AiStudySession(id, "分支 · " + turn.question.take(20),
                                                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date()),
                                                        prefix.map { it.copy(id = "qa_" + UUID.randomUUID().toString().take(12), savedInRecorder = false) }, sources)
                                                    openFreshCompanionWindow(currentNote.id)
                                                    if (prefix.isNotEmpty()) {
                                                        AppRepository.updateNoteAcrossSemesters(context,
                                                            latest.copy(aiStudySessions = latest.aiStudySessions + fork))
                                                        activeSavedSessionIdByNote[currentNote.id] = id
                                                    }
                                                    referenceSets[currentNote.id] = sources
                                                    quotedAiText = null
                                                    savedQuestion.replace(turn.question)
                                                }
                                            },
                                            open={ s ->
                                                openFreshCompanionWindow(currentNote.id)
                                                activeSavedSessionIdByNote[currentNote.id]=s?.id
                                                referenceSets[currentNote.id]=s?.sources ?: listOf(currentNote.id)
                                                quotedAiText=null;pendingNoteImagePath=null
                                            },
                                            delete={pendingDeleteStudySession=currentNote to it},
                                            legacy={notesVm.setJointStudyCourse(currentNote.courseName)},
                                            jump={ id -> period=LectureRange();notesVm.openNoteById(id);subTab=1;recordSubMode=0 },
                                            seek=::seekToSec, draft=noteQaDraft,edit={savedQuestion.replace(it)},
                                            send={submitNoteCompanionAsk(currentNote,it)},
                                            stop={
                                                noteQaJob?.cancel()
                                                pendingDeltas?.finish()
                                                pendingDeltas = null
                                                val part=streamingNoteQa?.copy(isStreaming=false,statusLine="已停止")
                                                streamingNoteQa=null
                                                if(part!=null && part.answerMarkdown.isNotBlank()){
                                                    if(session!=null && session.id!=LEGACY_IN_CLASS_SESSION_ID){
                                                        val latest=AppRepository.findNoteById(currentNote.id) ?: currentNote
                                                        AppRepository.updateNoteAcrossSemesters(context,latest.copy(aiStudySessions=latest.aiStudySessions.map {
                                                            if(it.id==session.id) it.copy(turns=it.turns+part) else it
                                                        }))
                                                    }else{
                                                        draftSessionsByNote[currentNote.id]=listOf(part)
                                                        saveCurrentDraftSession(currentNote)
                                                    }
                                                }
                                            },
                                            web=noteEnableWeb,toggleWeb={noteEnableWeb=!noteEnableWeb},
                                            think=noteEnableThink,toggleThink={noteEnableThink=!noteEnableThink},
                                            model=modelChoice,selectModel={modelChoice=it},settings=settings,
                                            quote=quotedAiText,setQuote={quotedAiText=it},
                                            segment=focusedSegment?.let {formatMmSs(it.timeSec)},clearSegment={focusedSegment=null},
                                            image=pendingNoteImagePath,clearImage={pendingNoteImagePath=null},
                                            camera={launchNoteChatCameraCapture()},gallery={noteChatImagePickerLauncher.launch("image/*")},
                                            paste={pasteImageToNoteChatBox()},phone={remoteCaptureForNoteChatBox=true;showRemoteCaptureDialog=true},
                                            focus={isQaInputFocused=it},
                                            hasLocalAudio=hasLocalAudio,
                                            playback = if (hasLocalAudio) TutorPlayback(
                                                positionSec = playPosSec, durationSec = currentNote.durationSec, playing = isPlaying,
                                                speed = playbackSpeed, toggle = { togglePlay(tactile = false) },
                                                seek = { seekAudio(it, startPlayback = false) },
                                                cycleSpeed = { cyclePlaybackSpeed(tactile = false) }, markers = tutorMarkers
                                            ) else null
                                        )
                                    }
                                }
                            }
                            }
                        }

                        // 仅当本地存在对应录音文件时展示音频回放条；静默阅读态统一收起为极薄微条，点击播放或时间戳按需展开并附重点锚点刻度轨
                        if (subTab != 0 && subTab != 3 && hasLocalAudio) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Surface(color = MaterialTheme.colorScheme.surface) {
                                val maxSec = currentNote.durationSec.coerceAtLeast(1)
                                if (!isPlaying && !expandAudioInQa) {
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
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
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
                                            val markSummary = buildString {
                                                append("原声回放 ${formatMmSs(playPosSec)} / ${formatMmSs(maxSec)}")

                                                if (currentNote.attachments.isNotEmpty()) append(" · 🖼 ${currentNote.attachments.size} 张板书")
                                            }
                                            Text(
                                                text = markSummary,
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
                                                text = "展开",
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
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (currentNote.anchors.filterNot { it.isAutomatic() }.isNotEmpty() || currentNote.attachments.isNotEmpty()) {
                                            val quickMarks = remember(currentNote.anchors.filterNot { it.isAutomatic() }, currentNote.attachments) {
                                                (currentNote.anchors.filterNot { it.isAutomatic() }.map { a ->
                                                    Triple(a.timeSec, "★ ${formatMmSs(a.timeSec)}", true)
                                                } + currentNote.attachments.map { s ->
                                                    Triple(s.timeSec, "🖼 ${formatMmSs(s.timeSec)}", false)
                                                }).sortedBy { it.first }.distinctBy { it.first / 5 }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "重点刻度",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                quickMarks.forEach { (sec, label, isAnchor) ->
                                                    val col = if (isAnchor) keJiColors.warning else MaterialTheme.colorScheme.primary
                                                    Surface(
                                                        shape = RoundedCornerShape(KeJiRadius.Badge),
                                                        color = col.copy(alpha = 0.11f),
                                                        border = BorderStroke(1.dp, col.copy(alpha = 0.30f)),
                                                        modifier = Modifier.clickable {
                                                            haptics.tick()
                                                            seekToSec(sec)
                                                        }
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontFamily = FontFamily.Monospace,
                                                            color = col.onTint(0.11f),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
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
                                            shape = RoundedCornerShape(KeJiRadius.Control),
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
                                        if (!isPlaying) {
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
                        }
                        // 章节目录跳转弹窗（支持几十节大纲流畅滚动检索）
                        if (showTocMenu && tocHeadings.isNotEmpty()) {
                            val currentHeading = tocHeadings.lastOrNull {
                                it.first + headerOffset <= outlineListState.firstVisibleItemIndex
                            }?.first ?: tocHeadings.first().first
                            KeJiAlertDialog(
                                onDismissRequest = { showTocMenu = false },
                                title = { Text("章节目录 (${tocHeadings.size})", fontWeight = FontWeight.Bold) },
                                text = {
                                    LazyColumn(
                                        state = rememberLazyListState(initialFirstVisibleItemIndex =
                                            (tocHeadings.indexOfFirst { it.first == currentHeading } - 1).coerceAtLeast(0)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 420.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        items(tocHeadings, key = { it.first }) { (blockIdx, title) ->
                                            val here = currentHeading == blockIdx
                                            Surface(
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                color = if (here) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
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
                                    TextButton(onClick = { showTocMenu = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("关闭") }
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
        val exportedText = remember(preview.exportedAtMillis) {
            if (preview.exportedAtMillis > 0L) {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(preview.exportedAtMillis))
            } else "未记录导出时间"
        }
        KeJiAlertDialog(
            onDismissRequest = {
                backupPreview = null
                pendingBackupJson = null
            },
            title = { Text("恢复个人知识库备份", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "共包含 ${preview.totalNotesCount} 篇笔记（跨越 ${preview.semesterCount} 个学期 · 导出于 $exportedText）",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = buildString {
                            append("• 可直接新增导入：${preview.newNotesCount} 篇\n")
                            append("• 同 ID 冲突：${preview.conflictNotesCount} 篇")
                            if (preview.trashConflictCount > 0 || preview.crossSemesterConflictCount > 0) {
                                append("（含回收站 ${preview.trashConflictCount} 篇、跨学期 ${preview.crossSemesterConflictCount} 篇）")
                            }
                            append("\n• 涉及学期：${preview.semesterNames.joinToString("、")}\n")
                            append("• 说明：知识库 JSON 不含原始录音、图片原件、课表与独立题库复习进度。")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (preview.conflictSamples.isNotEmpty()) {
                        val sampleText = preview.conflictSamples.take(3).joinToString("\n") { s ->
                            val tag = when {
                                s.inTrash && s.crossSemester -> "[异学期回收站]"
                                s.inTrash -> "[回收站]"
                                s.crossSemester -> "[跨学期]"
                                else -> "[本学期]"
                            }
                            "$tag 本地「${s.localTitle.ifBlank { s.noteId }}」↔ 备份「${s.backupTitle}」"
                        }
                        Text(
                            text = "冲突版本预览：\n$sampleText" + if (preview.conflictSamples.size > 3) "\n…等 ${preview.conflictNotesCount} 篇" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (preview.conflictNotesCount > 0) {
                        val policies = listOf(
                            com.kejipad.app.model.BackupConflictPolicy.KEEP_LOCAL to "保留本地版本（跳过冲突，仅导入新增）",
                            com.kejipad.app.model.BackupConflictPolicy.KEEP_BOTH to "保留双份（冲突笔记存为「导入副本」）",
                            com.kejipad.app.model.BackupConflictPolicy.OVERWRITE to "覆盖同 ID 本地笔记（异学期/回收站冲突将跳过）"
                        )
                        policies.forEach { (policyOpt, label) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { backupConflictPolicy = policyOpt }
                            ) {
                                RadioButton(
                                    selected = backupConflictPolicy == policyOpt,
                                    onClick = { backupConflictPolicy = policyOpt }
                                )
                                Text(label, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val raw = pendingBackupJson.orEmpty()
                    val selectedPolicy = backupConflictPolicy
                    backupPreview = null
                    pendingBackupJson = null
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            AppRepository.importKnowledgeBackupDetailed(context, raw, selectedPolicy)
                        }
                        res.onSuccess { summary ->
                            val detail = buildList {
                                if (summary.importedCount > 0) add("新增 ${summary.importedCount} 篇")
                                if (summary.overwrittenCount > 0) add("覆盖 ${summary.overwrittenCount} 篇")
                                if (summary.keptBothCount > 0) add("保留副本 ${summary.keptBothCount} 篇")
                                if (summary.skippedCount > 0) add("跳过 ${summary.skippedCount} 篇")
                            }.ifEmpty { listOf("无变更") }.joinToString("，")
                            feedback.showSmart(context, "知识库恢复完成：$detail", Toast.LENGTH_LONG)
                        }.onFailure { err ->
                            feedback.showSmart(context, "恢复失败：${err.message}", Toast.LENGTH_LONG)
                        }
                    }
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("确认导入合并") }
            },
            dismissButton = {
                TextButton(onClick = {
                    backupPreview = null
                    pendingBackupJson = null
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    pendingDeleteCourseSession?.let { (semId, targetCourse, targetSess) ->
        KeJiAlertDialog(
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
                        feedback.showSmart(context, "已删除该条联合学习记录", Toast.LENGTH_SHORT)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCourseSession = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    pendingDeleteStudySession?.let { (targetNote, targetSess) ->
        KeJiAlertDialog(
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
                        feedback.showSmart(context, "已删除该条陪学记录", Toast.LENGTH_SHORT)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteStudySession = null }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    // 确认仅删除录音保留笔记
    if (showDetachAudioConfirm && currentNote != null) {
        KeJiAlertDialog(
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
                    if (!AppRepository.detachNoteAudio(context, currentNote.id)) {
                        showDetachAudioConfirm = false
                        feedback.showSmart(context, "未释放录音，请检查录音状态、共享引用或文件权限", Toast.LENGTH_LONG)
                        return@Button
                    }
                    showDetachAudioConfirm = false
                    feedback.showSmart(context, "已删除录音释放空间，笔记已永久保留在知识库", Toast.LENGTH_LONG)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("确认释放录音") }
            },
            dismissButton = {
                TextButton(onClick = { showDetachAudioConfirm = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    // 确认移入回收站（可随时还原）
    if (showDeleteNoteConfirm && currentNote != null) {
        KeJiAlertDialog(
            onDismissRequest = { showDeleteNoteConfirm = false },
            title = { Text("将笔记移入回收站？", fontWeight = FontWeight.Bold) },
            text = {
                Text("「${currentNote.title}」会移入知识库左上角的「回收站」（原录音文件暂保留，可随时一键还原或彻底销毁）。")
            },
            confirmButton = {
                Button(onClick = {
                    AppRepository.deleteNoteAcrossSemesters(context, currentNote.id)
                    showDeleteNoteConfirm = false
                    feedback.showSmart(context, "已移入回收站，可随时还原", Toast.LENGTH_SHORT)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("移入回收站") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteNoteConfirm = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    // 笔记回收站对话框
    if (showRecycleBinDialog) {
        var deleteAudioWhenPurge by remember { mutableStateOf(false) }
        KeJiAlertDialog(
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
                            feedback.showSmart(context, "已清空回收站", Toast.LENGTH_SHORT)
                        }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("清空回收站", color = MaterialTheme.colorScheme.error) }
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
                                    shape = RoundedCornerShape(KeJiRadius.Card),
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
                                                    feedback.showSmart(context, "已还原「${trashedNote.title}」", Toast.LENGTH_SHORT)
                                                },
                                                shape = RoundedCornerShape(KeJiRadius.Control)
                                            ) {
                                                Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("还原", style = MaterialTheme.typography.labelSmall)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    AppRepository.permanentlyDeleteNoteFromTrash(context, trashedNote.id, deleteAudioWhenPurge)
                                                    feedback.showSmart(context, "已彻底删除", Toast.LENGTH_SHORT)
                                                },
                                                shape = RoundedCornerShape(KeJiRadius.Control),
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
                TextButton(onClick = { showRecycleBinDialog = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("关闭") }
            }
        )
    }

    // 直接编辑知识库笔记弹窗（支持同步修正归属课程，避免串课后重写提纲仍带错课名）
    if (showEditDialog && currentNote != null) {
        var titleDraft by remember(currentNote.id) { mutableStateOf(currentNote.title) }
        var courseDraft by remember(currentNote.id) { mutableStateOf(currentNote.courseName) }
        var bodyDraft by remember(currentNote.id) { mutableStateOf(currentNote.knowledgeSummary()) }
        val courseCandidates = remember(courses, semesters) {
            (courses.map { it.name } + semesters.flatMap { it.courses }.map { it.name })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        }
        KeJiAlertDialog(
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
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    if (courseCandidates.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            courseCandidates.take(12).forEach { cname ->
                                val selected = courseDraft.trim() == cname
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Control),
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
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = bodyDraft,
                        onValueChange = { bodyDraft = it },
                        label = { Text("笔记正文（支持 Markdown 与 \$LaTeX\$ 公式）") },
                        minLines = 8,
                        maxLines = 14,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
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
                            scheduleCourseId = if (cleanCourse == currentNote.courseName) currentNote.scheduleCourseId else "",
                            lessonDate = if (cleanCourse == currentNote.courseName) currentNote.lessonDate else "",
                            title = cleanTitle,
                            summaryMarkdown = bodyDraft,
                            recordingKnowledge = currentNote.recordingKnowledge?.let { com.kejipad.app.model.RecordingKnowledge.MANUAL }
                        )
                    )
                    if (filterCourse != "全部" && filterCourse == currentNote.courseName && cleanCourse != currentNote.courseName) {
                        notesVm.selectCourseFilter(cleanCourse)
                    }
                    showEditDialog = false
                    feedback.showSmart(context, "已保存修改到个人知识库", Toast.LENGTH_SHORT)
                }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("保存修改") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    // 导出笔记弹窗（支持分别单独导出「课程讲义」与「课堂记录」，仅课堂记录嵌入时间轴图片+标签+解读）
    if (showExportDialog && currentEntry != null) {
        val exportNote = currentEntry.note
        val hasLectureRecord = exportNote.lectureRecordMarkdown.isNotBlank()
        val savedStudySessionsCount = remember(exportNote) {
            NoteExportEngine.collectSavedStudySessionsForExport(exportNote).size
        }
        var exportTarget by remember(exportNote.id, subTab) {
            mutableStateOf(
                if (subTab == 1 && hasLectureRecord) ExportDocumentTarget.LECTURE_RECORD
                else ExportDocumentTarget.SUMMARY_OUTLINE
            )
        }
        val themeInk = com.kejipad.app.ui.theme.accents.getValue(settings.uiAccent.takeIf { it in com.kejipad.app.ui.theme.accents } ?: "松石青")
        val structuralHex = "%06X".format(themeInk.toArgb() and 0xffffff)
        var keepPaper by remember { mutableStateOf(true) }
        val readingStyle = NoteExportEngine.ReadingStyle(
            settings.noteHighlightColorHex.removePrefix("#").takeIf { it.matches(Regex("[a-fA-F0-9]{6}")) } ?: structuralHex,
            settings.readingFontFamily == "serif", settings.readingFontScale,
            when (settings.readingLineHeightMode) { "compact" -> 0.88f; "relaxed" -> 1.18f; else -> 1f },
            settings.readingHighlightStyle,
            paper = if (!keepPaper) "FFFFFF" else when (settings.readingPaperTone) {
                "warm" -> "FAF7F0"
                "sage" -> "F2F4F3"
                else -> "FFFFFF"
            },
            resources = context.applicationContext.resources
        )
        var shareAfterExport by remember { mutableStateOf(true) }
        var keepBodyTimestamps by remember(exportNote.id, exportTarget) {
            mutableStateOf(exportTarget == ExportDocumentTarget.LECTURE_RECORD)
        }
        var includeAnchorsAppendix by remember(exportTarget) { mutableStateOf(false) }
        var includeAiStudyAppendix by remember { mutableStateOf(false) }
        var includeTranscriptTimestamps by remember { mutableStateOf(false) }
        val targetBaseTitle = if (exportTarget == ExportDocumentTarget.LECTURE_RECORD) {
            "${exportNote.title}_课堂记录"
        } else {
            "${exportNote.title}_课程讲义"
        }

        fun performExport(
            ext: String,
            mime: String,
            baseTitle: String = targetBaseTitle,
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
                CourseStorageManager.publishExport(
                    context = context,
                    sourceFile = outFile,
                    semesterName = currentEntry.semesterName,
                    courseName = exportNote.courseName,
                    mimeType = mime
                )
                outFile
            }.onSuccess { file ->
                showExportDialog = false
                feedback.showSmart(context, "已保存至 文档/课记Pad/${currentEntry.semesterName}/${exportNote.courseName}/${file.name}", Toast.LENGTH_LONG)
                if (shareAfterExport) {
                    CourseStorageManager.shareFile(context, file, mime)
                }
            }.onFailure { err ->
                feedback.showSmart(context, "导出失败：${err.message}", Toast.LENGTH_LONG)
            }
        }

        KeJiAlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = {
                Text(
                    if (exportTarget == ExportDocumentTarget.LECTURE_RECORD) "导出课堂记录（含时间轴图片与解读）"
                    else "导出背诵讲义（无冗余排版）",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val outlineSelected = exportTarget == ExportDocumentTarget.SUMMARY_OUTLINE
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (outlineSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { exportTarget = ExportDocumentTarget.SUMMARY_OUTLINE }
                        ) {
                            Text(
                                text = "课程讲义",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (outlineSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                        val recordSelected = exportTarget == ExportDocumentTarget.LECTURE_RECORD
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (recordSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = hasLectureRecord) { exportTarget = ExportDocumentTarget.LECTURE_RECORD }
                        ) {
                            Text(
                                text = if (hasLectureRecord) "课堂记录" else "课堂记录（未生成）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (recordSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (hasLectureRecord) 1f else 0.45f),
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                    Text(
                        text = if (exportTarget == ExportDocumentTarget.LECTURE_RECORD) {
                            "课堂记录导出会保留时间轴图片、图片标签与视觉解读；存放在「文档/课记Pad/${currentEntry.semesterName}/${exportNote.courseName}/」："
                        } else {
                            "课程讲义不嵌入图片，默认去掉 [MM:SS] 与末尾流水账，方便直接打印背诵；存放在「文档/课记Pad/${currentEntry.semesterName}/${exportNote.courseName}/」："
                        },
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
                                    structuralHex,
                                    exportTarget, readingStyle
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) {
                        Text(
                            if (exportTarget == ExportDocumentTarget.LECTURE_RECORD) "导出课堂记录 Word（.docx · 含时间轴图文）"
                            else "导出课程讲义 Word（.docx · 真加粗排版）"
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            performExport("pdf", "application/pdf") {
                                NoteExportEngine.exportToPdf(
                                    it,
                                    exportNote,
                                    keepBodyTimestamps,
                                    includeAnchorsAppendix,
                                    includeAiStudyAppendix,
                                    structuralHex,
                                    exportTarget, readingStyle
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) {
                        Text(
                            if (exportTarget == ExportDocumentTarget.LECTURE_RECORD) "导出课堂记录 PDF（.pdf · 含时间轴图文）"
                            else "导出课程讲义 PDF（.pdf · 精简纯文字）"
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            performExport("txt", "text/plain") {
                                NoteExportEngine.exportToPlainText(it, exportNote, keepBodyTimestamps, includeAnchorsAppendix, includeAiStudyAppendix, exportTarget)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) { Text("导出纯净文本（.txt）") }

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
                        shape = RoundedCornerShape(KeJiRadius.Control)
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
                                NoteExportEngine.exportToMarkdown(it, exportNote, keepBodyTimestamps, includeAnchorsAppendix, includeAiStudyAppendix, exportTarget)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) { Text("导出 Markdown（.md）") }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { keepBodyTimestamps = !keepBodyTimestamps }
                    ) {
                        Checkbox(checked = keepBodyTimestamps, onCheckedChange = { keepBodyTimestamps = it })
                        Text("正文保留 [MM:SS] 时间戳", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { includeTranscriptTimestamps = !includeTranscriptTimestamps }
                    ) {
                        Checkbox(checked = includeTranscriptTimestamps, onCheckedChange = { includeTranscriptTimestamps = it })
                        Text("ASR 逐字稿保留 [MM:SS] 时间戳（默认关闭）", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(Modifier.clickable { keepPaper = !keepPaper }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(keepPaper, { keepPaper = it })
                        Text("PDF 和 Word 保留阅读纸张底色", style = MaterialTheme.typography.bodySmall)
                    }
                    if (exportTarget == ExportDocumentTarget.LECTURE_RECORD) Row(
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
                TextButton(onClick = { showExportDialog = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("关闭") }
            }
        )
    }

    if (showManualDialog) {
        var courseTitle by remember { mutableStateOf(courses.firstOrNull()?.name ?: "专业课") }
        var rawDraft by remember { mutableStateOf("") }
        var running by remember { mutableStateOf(false) }

        KeJiAlertDialog(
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
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
                    )
                    OutlinedTextField(
                        value = rawDraft,
                        onValueChange = { rawDraft = it },
                        label = { Text("课堂转写稿或要点文本") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(KeJiRadius.Card)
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
                                notesVm.selectNote(note.id)
                                showManualDialog = false
                                feedback.showSmart(context, "已整理双文档并永久存入个人知识库", Toast.LENGTH_SHORT)
                            } else {
                                feedback.showSmart(context, "失败：${dual.summaryResult.exceptionOrNull()?.message}", Toast.LENGTH_LONG)
                            }
                        }
                    },
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text(if (running) "处理中..." else "生成并入库") }
            },
            dismissButton = {
                TextButton(enabled = !running, onClick = { showManualDialog = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
            }
        )
    }

    if (showUnsavedNewWindowDialog && currentNote != null) {
        KeJiAlertDialog(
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
                    },
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) { Text("保存并新开") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            openFreshCompanionWindow(currentNote.id)
                            showUnsavedNewWindowDialog = false
                        },
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) { Text("丢弃直接新开", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { showUnsavedNewWindowDialog = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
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
        val conflict = orderedToMerge.any { it.id in tasks.busy }
        val sameSemester = scopedEntries.filter { it.note.id in selectedIds.value }.map { it.semesterId }.distinct().size <= 1
        KeJiAlertDialog(
            onDismissRequest = { showMergeNotesDialog = false },
            title = { Text("合并同堂课分段录音与笔记") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "提交后可离开本页。先在本地合并录音、字幕、课件和问答，再按需整理。进度和结果可在知识库的任务记录中查看。",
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
                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.clickable() { mergeCourse = cName }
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
                                .clickable() {
                                    selectedIds.value = if (checked) selectedIds.value - item.id else selectedIds.value + item.id
                                },
                            shape = RoundedCornerShape(KeJiRadius.Control),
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
                        modifier = Modifier.fillMaxWidth().clickable() {
                            rewriteSummaryAfterMerge = !rewriteSummaryAfterMerge
                        }
                    ) {
                        Checkbox(checked = rewriteSummaryAfterMerge,  onCheckedChange = { rewriteSummaryAfterMerge = it })
                        Text("合并后使用 ${settings.deepseekModel.substringAfterLast('/').ifBlank { "当前模型" }} 整理课堂记录和课程讲义", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable() {
                            moveSourcesToTrash = !moveSourcesToTrash
                        }
                    ) {
                        Checkbox(checked = moveSourcesToTrash,  onCheckedChange = { moveSourcesToTrash = it })
                        Text("将原分段笔记移入回收站（可随时找回）", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = orderedToMerge.size >= 2 && !conflict && sameSemester,
                    onClick = {
                        val target = "n_" + java.util.UUID.randomUUID().toString()
                        val steps = if (rewriteSummaryAfterMerge) listOf(MERGE,DOC) else listOf(MERGE)
                        LectureQueue.submit(context, listOf(Plan(target, steps, orderedToMerge.map { it.id }, moveSourcesToTrash)))
                        showMergeNotesDialog = false
                    },
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) {
                    Text(when {
                        !sameSemester -> "请选择同一学期"
                        conflict -> "所选分段有任务进行中"
                        else -> "后台合并（${orderedToMerge.size} 段）"
                    })
                }
            },
            dismissButton = {
                TextButton( onClick = { showMergeNotesDialog = false }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("取消") }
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
                    feedback.showSmart(context, "已通过${result.channelLabel}接收手机拍照", Toast.LENGTH_SHORT)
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
