package com.kejipad.app.ui

import com.kejipad.app.ui.theme.KeJiAiGlyphs
import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import com.kejipad.app.ui.components.keJiConfirmPop
import com.kejipad.app.ui.components.rememberKeJiHaptics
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import com.kejipad.app.ui.components.keJiPressScale
import com.kejipad.app.ui.components.LocalKeJiMotionAllowed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.service.ClassRecordingService
import com.kejipad.app.service.FloatingCaptionService
import com.kejipad.app.service.ManualCutPhase
import com.kejipad.app.service.ManualCutQuestionDialogState
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.service.RecordingUiState
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.storage.ExternalSlideIntakeHelper
import com.kejipad.app.storage.RecordedSpanMapper
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.components.QaAnnotationCard
import com.kejipad.app.ui.components.QaTogglePill
import com.kejipad.app.ui.components.RemoteCameraCaptureDialog
import com.kejipad.app.ui.components.RichNoteLazyColumn
import com.kejipad.app.ui.components.SlideAttachmentsStrip
import com.kejipad.app.ui.components.showSmart
import com.kejipad.app.ui.theme.courseAccentColor
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.LocalKeJiUnobscuredWindowHeight
import com.kejipad.app.ui.theme.KeJiRadius
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun RecorderScreen(
    onFinishedToNotes: () -> Unit,
    isActiveTab: Boolean = true
) {
    val motionAllowed = isActiveTab && LocalKeJiMotionAllowed.current
    val context = LocalContext.current
    val feedback = LocalKeJiFeedback.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val recState by RecordingSessionManager.state.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()
    val effectiveWeek = remember(activeSemester.id, activeSemester.startDate, activeSemester.currentWeek) {
        AppRepository.resolveEffectiveWeek(activeSemester)
    }
    val courses by AppRepository.courses.collectAsState()
    val settings by AppRepository.settings.collectAsState()

    val hasAsrKey = settings.asrApiKey.isNotBlank() || settings.asrApiSecret.isNotBlank() || settings.asrEngineMode == "local_sherpa"
    val useRealtimeWs = ClassRecordingService.shouldUseRealtimeWsStream(settings)
    val deepseekModelLabel = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
    val asrReadinessLabel = when {
        settings.asrEngineMode == "local_sherpa" -> "端侧离线识别就绪"
        hasAsrKey && useRealtimeWs -> "流式实时字幕就绪"
        hasAsrKey -> "分段实时听讲就绪"
        else -> "仅本地录音（未配 ASR 字幕）"
    }

    var manualSelectedCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    var preflightNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(recState.isRecording) {
        if (!recState.isRecording) {
            preflightNowMs = System.currentTimeMillis()
            while (true) {
                delay(30_000L)
                preflightNowMs = System.currentTimeMillis()
            }
        }
    }
    val autoMatchedCourse = remember(courses, effectiveWeek, settings.leadMinutes, preflightNowMs) {
        ClassAlarmScheduler.resolveContextCourse(courses, effectiveWeek, settings.leadMinutes, preflightNowMs)
    }
    val selectedCourseForStart = remember(manualSelectedCourseId, courses, autoMatchedCourse) {
        when (manualSelectedCourseId) {
            null -> autoMatchedCourse
            "__FREE__" -> null
            else -> courses.find { it.id == manualSelectedCourseId } ?: autoMatchedCourse
        }
    }

    val focusTitle = remember(settings, courses, selectedCourseForStart?.id, effectiveWeek,
        recState.isRecording, recState.lecturePromptSnapshot) {
        com.kejipad.app.model.CoursePromptPolicy.focusTitle(
            settings, courses, selectedCourseForStart?.id, effectiveWeek,
            recState.isRecording, recState.lecturePromptSnapshot
        )
    }

    fun startRecordingForSelectedCourse() {
        val c = selectedCourseForStart
        val mergedEnd = if (c != null) {
            ClassAlarmScheduler.resolveMergedEndTime(
                course = c,
                allCourses = courses,
                currentWeek = effectiveWeek,
                mergeEnabled = settings.mergeConsecutiveClasses
            )
        } else {
            ""
        }
        val desc = when {
            c != null && manualSelectedCourseId != null -> "手动指定课程 · 教师：${c.teacher} · ${c.startTime}-${mergedEnd.ifBlank { c.endTime }}"
            c != null -> "课表自动匹配 · 教师：${c.teacher} · ${c.startTime}-${mergedEnd.ifBlank { c.endTime }}"
            else -> "手动自由录制"
        }
        ClassRecordingService.startRecording(
            context = context,
            courseId = c?.id.orEmpty(),
            courseName = c?.name ?: "课堂自由录音",
            teacher = c?.teacher ?: "教师",
            room = c?.room ?: "教室",
            endTime = mergedEnd,
            scheduleDesc = desc
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecordingForSelectedCourse()
        } else {
            feedback.showSmart(context, "未授予麦克风权限，无法录音", Toast.LENGTH_SHORT)
        }
    }

    fun startOrToggle() {
        if (recState.isRecording) {
            ClassRecordingService.togglePause(context)
        } else {
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
            startRecordingForSelectedCourse()
        }
    }

    fun toggleFloatingWindow() {
        val ok = FloatingCaptionService.toggle(context)
        if (!ok) {
            feedback.showSmart(context, "请先授予「悬浮窗/显示在其他应用上层」权限", Toast.LENGTH_LONG)
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        }
    }

    fun triggerBreakSummary() {
        scope.launch {
            ClassRecordingService.generateBreakSnapshotSummary(context)
                .onSuccess {
                    feedback.showSmart(context, "已整理上半节阶段小结（底层录音继续不中断）", Toast.LENGTH_SHORT)
                }
                .onFailure { err ->
                    feedback.showSmart(context, err.message ?: "阶段小结生成失败", Toast.LENGTH_LONG)
                }
        }
    }

    fun saveBreakSummaryDraft() {
        val md = recState.breakSummaryMarkdown.trim()
        if (md.isBlank()) return
        val segments = recState.liveFeed
            .filter { it.type == LiveFeedType.SPEECH }
            .sortedBy { it.timeSec }
            .map { TranscriptSegment(it.timeSec, it.text) }
        val draftNote = ClassNote(
            id = "n_${UUID.randomUUID().toString().take(8)}",
            courseName = recState.courseName,
            title = "第 $effectiveWeek 周 · ${recState.courseName} 阶段笔记 (${recState.breakSummaryUpdatedAtText})",
            createdAtText = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date()),
            room = recState.room,
            durationSec = recState.elapsedSec.coerceAtLeast(1),
            sizeMb = "纯笔记阶段快照",
            status = "课间阶段总结",
            metricsText = "录制中不中断提炼（${settings.deepseekModel}）",
            summaryMarkdown = md,
            anchors = recState.bookmarks,
            transcript = segments,
            aiQaRecords = recState.qaHistory.filter { it.answerMarkdown.isNotBlank() && it.errorMsg == null }
                .map { it.copy(isStreaming = false) },
            attachments = recState.attachments
        )
        AppRepository.addOrUpdateNote(context, draftNote)
        feedback.showSmart(context, "已将当前阶段小结存入「个人知识库」", Toast.LENGTH_SHORT)
    }

    var pendingLiveCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingChatCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingChatImagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingChatImageSourceLabel by rememberSaveable { mutableStateOf("问答插图") }
    var showRemoteCaptureDialog by remember { mutableStateOf(false) }
    var remoteCaptureForChatBox by remember { mutableStateOf(true) }
    var isExternalDragHovering by remember { mutableStateOf(false) }
    val latestIsRecording by rememberUpdatedState(recState.isRecording)
    val latestHasVisionKey by rememberUpdatedState(settings.deepseekApiKey.isNotBlank() || settings.visionApiKey.isNotBlank())

    fun stageUriToChatBox(uri: Uri, sourceLabel: String) {
        val stagedFile = runCatching {
            val outFile = File(context.cacheDir, "chat_staged_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("无法读取图片流")
            outFile.takeIf { it.exists() && it.length() > 0L } ?: error("图片为空")
        }.getOrElse { err ->
            feedback.showSmart(context, "暂存图片失败：${err.message}", Toast.LENGTH_SHORT)
            return
        }
        pendingChatImagePath = stagedFile.absolutePath
        pendingChatImageSourceLabel = sourceLabel.trim().ifBlank { "问答插图" }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        feedback.showSmart(context, "已将「$sourceLabel」图片停驻聊天框，发送提问后将自动归档入本课课件与课堂记录", Toast.LENGTH_SHORT)
    }

    fun ingestLiveSlideUris(
        uris: List<Uri>,
        defaultSourceTag: String,
        sourceLabel: String,
        targetSession: com.kejipad.app.service.RecordingUiState? = null,
        phoneTime: Long = 0L,
        onFinallyRelease: () -> Unit = {}
    ) {
        val hasVisionKey = latestHasVisionKey
        RecordingSessionManager.ingestExternalSlideUris(
            context = context,
            uris = uris,
            defaultSourceTag = defaultSourceTag,
            targetSession = targetSession, phoneTime = phoneTime,
            onFinallyReleasePermissions = onFinallyRelease,
            onCompleted = { savedCount, lastSec, errMsg ->
                if (savedCount > 0) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                val msg = ExternalSlideIntakeHelper.formatIntakeResultMessage(
                    savedCount = savedCount,
                    lastAnchorSec = lastSec,
                    hasVisionKey = hasVisionKey,
                    errorMsg = errMsg,
                    sourceLabel = sourceLabel
                )
                feedback.showSmart(context, msg, Toast.LENGTH_SHORT)
            }
        )
    }

    fun pasteSlideFromClipboard() {
        if (!recState.isRecording) {
            feedback.showSmart(context, "请先开始录音再粘贴课堂图片", Toast.LENGTH_SHORT)
            return
        }
        val uris = ExternalSlideIntakeHelper.extractClipboardImageUris(context)
        if (uris.isEmpty()) {
            feedback.showSmart(context, "剪贴板暂无可导入图片（先复制图片或截屏后再点此粘贴）", Toast.LENGTH_SHORT)
            return
        }
        ingestLiveSlideUris(uris, defaultSourceTag = "剪贴板粘贴", sourceLabel = "剪贴板")
    }

    fun pasteSlideToChatBox() {
        val uris = ExternalSlideIntakeHelper.extractClipboardImageUris(context)
        if (uris.isEmpty()) {
            feedback.showSmart(context, "剪贴板暂无可导入图片（先复制图片或截屏后再点此粘贴）", Toast.LENGTH_SHORT)
            return
        }
        stageUriToChatBox(uris.first(), "剪贴板")
    }

    val slidePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) ingestLiveSlideUris(listOf(uri), defaultSourceTag = "相册插图", sourceLabel = "相册")
    }

    val chatImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) stageUriToChatBox(uri, "相册")
    }

    val chatCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingChatCameraFile
        pendingChatCameraFile = null
        if (ok && file != null && file.exists()) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            stageUriToChatBox(uri, "拍照")
        }
    }

    fun launchChatCameraCapture() {
        runCatching {
            val (file, uri) = CourseStorageManager.createTempCameraImageUri(context)
            pendingChatCameraFile = file
            chatCameraLauncher.launch(uri)
        }.onFailure { err ->
            feedback.showSmart(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT)
        }
    }

    val slideCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingLiveCameraFile
        pendingLiveCameraFile = null
        if (ok && file != null && file.exists()) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            ingestLiveSlideUris(listOf(uri), defaultSourceTag = "课堂拍照", sourceLabel = "拍照")
        }
    }

    fun launchLiveCameraSlideCapture() {
        runCatching {
            val (file, uri) = CourseStorageManager.createTempCameraImageUri(context)
            pendingLiveCameraFile = file
            slideCameraLauncher.launch(uri)
        }.onFailure { err ->
            feedback.showSmart(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT)
        }
    }

    var leftTabMode by rememberSaveable { mutableIntStateOf(0) } // 0 = 随堂速查, 1 = 课间小结, 2 = 手机端实录, 3 = 课件图
    val savedQuestion = rememberQaDraft(context, recState.sessionNoteId)
    var qaDraft by savedQuestion.text
    var quotedInClassText by savedQuestion.quote
    var includeLectureContext by rememberSaveable { mutableStateOf(true) }
    // 默认关闭非必要自动联网，避免每次问课堂概念都触发网页检索烧未命中 Token；需查课外资料时一键点开
    var enableWebSearch by rememberSaveable { mutableStateOf(false) }
    var enableThinking by rememberSaveable { mutableStateOf(false) }

    val latestQuestion = remember(recState.liveFeed) {
        recState.liveFeed.firstOrNull { it.type == LiveFeedType.QUESTION }
    }

    fun submitQaQuestion(questionText: String, isQuickTeacherQ: Boolean) {
        val q = questionText.trim()
        val imgPath = if (isQuickTeacherQ) null else pendingChatImagePath
        val imgSourceTag = if (isQuickTeacherQ) "问答插图" else pendingChatImageSourceLabel
        val quotedSnapshot = if (isQuickTeacherQ) null else quotedInClassText
        if (q.isBlank() && imgPath.isNullOrBlank()) {
            feedback.showSmart(context, "请输入想要检索的问题或先添加图片", Toast.LENGTH_SHORT)
            return
        }
        leftTabMode = 0
        if (!isQuickTeacherQ) {
            pendingChatImagePath = null
            pendingChatImageSourceLabel = "问答插图"
            savedQuestion.replace("")
        }
        RecordingSessionManager.askDeepSeekInClass(
            question = q,
            isQuickTeacherQuestion = isQuickTeacherQ,
            includeContext = includeLectureContext || isQuickTeacherQ,
            enableWebSearch = enableWebSearch,
            enableThinking = enableThinking,
            imagePath = imgPath,
            quotedExcerpt = quotedSnapshot,
            context = context,
            imageSourceTag = imgSourceTag
        )
    }

    fun triggerManualCutQuestionPicker() {
        if (!recState.isRecording) {
            feedback.showSmart(context, "请先开始录音再使用截断识问", Toast.LENGTH_SHORT)
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        ClassRecordingService.triggerManualCutQuestion(context)
    }

    val externalDropTarget = remember(context) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                isExternalDragHovering = true
            }

            override fun onExited(event: DragAndDropEvent) {
                isExternalDragHovering = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isExternalDragHovering = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isExternalDragHovering = false
                if (!latestIsRecording) {
                    feedback.showSmart(context, "请先开始录音再拖入课堂图片", Toast.LENGTH_SHORT)
                    return false
                }
                val androidEvt = event.toAndroidDragEvent()
                val uris = ExternalSlideIntakeHelper.extractImageUrisFromClipData(androidEvt.clipData) { uri ->
                    runCatching { context.contentResolver.getType(uri) }.getOrNull()
                }
                if (uris.isEmpty()) {
                    feedback.showSmart(context, "未识别到可导入的图片文件", Toast.LENGTH_SHORT)
                    return false
                }
                val dragPerms = (context as? Activity)?.requestDragAndDropPermissions(androidEvt)
                ingestLiveSlideUris(
                    uris = uris,
                    defaultSourceTag = "拖拽导入",
                    sourceLabel = "拖拽",
                    onFinallyRelease = { runCatching { dragPerms?.release() } }
                )
                return true
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    ExternalSlideIntakeHelper.isSupportedExternalDragDescription(
                        event.toAndroidDragEvent().clipDescription
                    )
                },
                target = externalDropTarget
            )
    ) {
    var splitFraction by rememberSaveable { mutableFloatStateOf(0.618034f) }
    var quickBookmarkFeedId by remember { mutableStateOf<String?>(null) }
    var quickBookmarkSec by remember { mutableIntStateOf(0) }
    var quickBookmarkEditing by remember { mutableStateOf(false) }
    var quickBookmarkDraft by remember { mutableStateOf("") }
    var qaFocusTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(quickBookmarkFeedId, quickBookmarkEditing, recState.isRecording) {
        if (!recState.isRecording) {
            quickBookmarkFeedId = null
            quickBookmarkEditing = false
        } else if (quickBookmarkFeedId != null && !quickBookmarkEditing) {
            delay(4000L)
            quickBookmarkFeedId = null
        }
    }

    val saveAllQaToNote: () -> Unit = {
        val saved = RecordingSessionManager.archiveCurrentQaSessionToNote(
            context = context,
            semesterId = activeSemester.id,
            currentWeek = effectiveWeek
        )
        val msg = if (saved > 0) {
            "已将当前全部 $saved 轮课中对话合并保存至本节课「AI 陪学」"
        } else {
            "当前对话已保存或尚无新完成回答"
        }
        feedback.showSmart(context, msg, Toast.LENGTH_SHORT)
    }
    val saveSingleQaToNote: (String) -> Unit = { entryId ->
        val ok = RecordingSessionManager.archiveSingleQaTurnToNote(
            context = context,
            semesterId = activeSemester.id,
            currentWeek = effectiveWeek,
            entryId = entryId
        )
        feedback.showSmart(context, if (ok) "已单独保存该条问答至本节课「AI 陪学」" else "暂未可保存的内容", Toast.LENGTH_SHORT)
    }
    val toggleLiveAction: () -> Unit = {
        if (recState.isRecording) {
            ClassRecordingService.toggleLiveTranscript(context)
        } else {
            val next = !settings.liveTranscriptEnabled
            AppRepository.updateSettings(context, settings.copy(liveTranscriptEnabled = next), reschedule = false)
            feedback.showSmart(context, if (next) "已开启实时字幕" else "已关闭实时听讲", Toast.LENGTH_SHORT)
        }
    }
    val bookmarkAction: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        quickBookmarkFeedId = RecordingSessionManager.addManualBookmarkAndReturnFeedId()
        quickBookmarkSec = recState.elapsedSec
        quickBookmarkEditing = false
        quickBookmarkDraft = ""
    }
    val applyQuickBookmarkMemo: (String) -> Unit = { memoText ->
        val fid = quickBookmarkFeedId
        if (fid != null && RecordingSessionManager.updateManualBookmarkMemo(fid, memoText)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            feedback.showSmart(context, "已补充重点备注：${memoText.trim()}", Toast.LENGTH_SHORT)
        }
        quickBookmarkFeedId = null
        quickBookmarkEditing = false
        quickBookmarkDraft = ""
    }
    val preflightMergedEndTime = remember(selectedCourseForStart, courses, effectiveWeek, settings.mergeConsecutiveClasses) {
        selectedCourseForStart?.let {
            ClassAlarmScheduler.resolveMergedEndTime(
                course = it,
                allCourses = courses,
                currentWeek = effectiveWeek,
                mergeEnabled = settings.mergeConsecutiveClasses
            )
        }.orEmpty()
    }
    val quoteTranscriptToChat: (String) -> Unit = { excerpt ->
        val clean = excerpt.trim()
        if (clean.isNotBlank()) {
            quotedInClassText = clean
            leftTabMode = 0
            qaFocusTick++
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = KeJiLayout.useRecorderSplit(maxWidth, LocalKeJiUnobscuredWindowHeight.current ?: maxHeight)
        LaunchedEffect(isWide) {
            if (isWide && leftTabMode == 2) {
                leftTabMode = 0
            }
        }
        if (isWide) {
            val totalWidthPx = with(LocalDensity.current) { (maxWidth - 44.dp).toPx().coerceAtLeast(1f) }
            Row(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                RecorderMainCard(
                    modifier = Modifier.weight(splitFraction.coerceIn(0.38f, 0.72f)).fillMaxHeight(),
                    isCompactHeight = false,
                    motionAllowed = motionAllowed,
                    recState = recState,
                    hasAsrKey = hasAsrKey,
                    asrReadinessLabel = asrReadinessLabel,
                    deepseekModelLabel = deepseekModelLabel,
                    courses = courses,
                    autoMatchedCourse = autoMatchedCourse,
                    selectedCourseForStart = selectedCourseForStart,
                    focusTitle = focusTitle,
                    manualSelectedCourseId = manualSelectedCourseId,
                    preflightMergedEndTime = preflightMergedEndTime,
                    onSelectPreflightCourse = { manualSelectedCourseId = it },
                    leftTabMode = leftTabMode,
                    onLeftTabChange = { leftTabMode = it },
                    qaDraft = qaDraft,
                    onQaDraftChange = { qaDraft = it },
                    qaFocusTick = qaFocusTick,
                    quotedText = quotedInClassText,
                    onQuoteText = { quotedInClassText = it; leftTabMode = 0; qaFocusTick++ },
                    onClearQuote = { quotedInClassText = null },
                    pendingChatImagePath = pendingChatImagePath,
                    onClearPendingChatImage = { pendingChatImagePath = null },
                    includeContext = includeLectureContext,
                    onToggleContext = { includeLectureContext = !includeLectureContext },
                    enableWebSearch = enableWebSearch,
                    onToggleWebSearch = { enableWebSearch = !enableWebSearch },
                    enableThinking = enableThinking,
                    onToggleThinking = { enableThinking = !enableThinking },
                    latestQuestionText = latestQuestion?.text,
                    onSubmitQuestion = { q, isQuick ->
                        submitQaQuestion(q, isQuick)
                    },
                    onStopAi = { RecordingSessionManager.stopMainAiAsk() },
                    onSaveQaSession = saveAllQaToNote,
                    onSaveSingleQa = saveSingleQaToNote,
                    onClearQa = { RecordingSessionManager.clearQaHistory() },
                    onStartOrPause = ::startOrToggle,
                    onToggleLive = toggleLiveAction,
                    onToggleFloating = ::toggleFloatingWindow,
                    onBookmark = bookmarkAction,
                    quickBookmarkVisible = quickBookmarkFeedId != null,
                    quickBookmarkSec = quickBookmarkSec,
                    quickBookmarkEditing = quickBookmarkEditing,
                    quickBookmarkDraft = quickBookmarkDraft,
                    onQuickBookmarkStartEdit = { quickBookmarkEditing = true },
                    onQuickBookmarkDraftChange = { quickBookmarkDraft = it },
                    onQuickBookmarkSubmitMemo = applyQuickBookmarkMemo,
                    onDismissQuickBookmark = {
                        quickBookmarkFeedId = null
                        quickBookmarkEditing = false
                    },
                    onAttachSlide = { slidePickerLauncher.launch("image/*") },
                    onArchiveCameraSlide = ::launchLiveCameraSlideCapture,
                    onArchiveClipboardSlide = ::pasteSlideFromClipboard,
                    onChatAttachSlide = { chatImagePickerLauncher.launch("image/*") },
                    onPasteClipboardSlide = ::pasteSlideToChatBox,
                    onCameraSlide = ::launchChatCameraCapture,
                    onRemoteCameraSlide = {
                        remoteCaptureForChatBox = true
                        showRemoteCaptureDialog = true
                    },
                    onRemoteCameraSlideToArchive = {
                        remoteCaptureForChatBox = false
                        showRemoteCaptureDialog = true
                    },
                    onManualCutQuestion = ::triggerManualCutQuestionPicker,
                    onFillAskWithSlide = { att ->
                        leftTabMode = 0
                        pendingChatImagePath = att.imagePath
                        if (qaDraft.isBlank()) {
                            qaDraft = "请结合这张《${att.caption}》讲解："
                        }
                        qaFocusTick++
                    },
                    onGenerateBreakSummary = {
                        leftTabMode = 1
                        triggerBreakSummary()
                    },
                    onSaveBreakDraft = ::saveBreakSummaryDraft,
                    onStopAndProcess = {
                        val unsent = savedQuestion.combined.takeIf { recState.sessionNoteId.isNotBlank() }.orEmpty()
                        ClassRecordingService.stopAndProcess(context)
                        feedback.showSmart(
                            context,
                            if (unsent.isNotBlank()) "已停止录音，未发出的问题已留在笔记草稿里" else "已停止录音，正在后台生成笔记",
                            Toast.LENGTH_SHORT
                        )
                        onFinishedToNotes()
                    }
                )
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .fillMaxHeight()
                        .pointerInput(totalWidthPx) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                splitFraction = (splitFraction + dragAmount / totalWidthPx).coerceIn(0.38f, 0.72f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    )
                }
                LiveFeedAndAnchorsCard(
                    modifier = Modifier.weight((1f - splitFraction).coerceIn(0.28f, 0.62f)).fillMaxHeight(),
                    isActiveTab = isActiveTab,
                    recState = recState,
                    onQuickAskQuestion = { qText -> submitQaQuestion(qText, true) },
                    onQuoteToChat = quoteTranscriptToChat,
                    onUpdateText = { id, txt -> RecordingSessionManager.updateLiveFeedText(id, txt) },
                    onRemove = { id -> RecordingSessionManager.removeLiveFeedItem(id) }
                )
            }
        } else {
            // 手机竖屏单页结构：固定顶部控台 + 中下部弹性多 Tab 视口，禁止外层整页滚动淹没安全锁与高频按键
            RecorderMainCard(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                isCompactHeight = true,
                motionAllowed = motionAllowed,
                recState = recState,
                hasAsrKey = hasAsrKey,
                asrReadinessLabel = asrReadinessLabel,
                deepseekModelLabel = deepseekModelLabel,
                courses = courses,
                autoMatchedCourse = autoMatchedCourse,
                selectedCourseForStart = selectedCourseForStart,
                focusTitle = focusTitle,
                manualSelectedCourseId = manualSelectedCourseId,
                preflightMergedEndTime = preflightMergedEndTime,
                onSelectPreflightCourse = { manualSelectedCourseId = it },
                leftTabMode = leftTabMode,
                onLeftTabChange = { leftTabMode = it },
                qaDraft = qaDraft,
                onQaDraftChange = { qaDraft = it },
                qaFocusTick = qaFocusTick,
                quotedText = quotedInClassText,
                onQuoteText = { quotedInClassText = it; leftTabMode = 0; qaFocusTick++ },
                onClearQuote = { quotedInClassText = null },
                pendingChatImagePath = pendingChatImagePath,
                onClearPendingChatImage = { pendingChatImagePath = null },
                includeContext = includeLectureContext,
                onToggleContext = { includeLectureContext = !includeLectureContext },
                enableWebSearch = enableWebSearch,
                onToggleWebSearch = { enableWebSearch = !enableWebSearch },
                enableThinking = enableThinking,
                onToggleThinking = { enableThinking = !enableThinking },
                latestQuestionText = latestQuestion?.text,
                onSubmitQuestion = { q, isQuick ->
                    leftTabMode = 0
                    submitQaQuestion(q, isQuick)
                },
                onStopAi = { RecordingSessionManager.stopMainAiAsk() },
                onSaveQaSession = saveAllQaToNote,
                onSaveSingleQa = saveSingleQaToNote,
                onClearQa = { RecordingSessionManager.clearQaHistory() },
                onStartOrPause = ::startOrToggle,
                onToggleLive = toggleLiveAction,
                onToggleFloating = ::toggleFloatingWindow,
                onBookmark = bookmarkAction,
                quickBookmarkVisible = quickBookmarkFeedId != null,
                quickBookmarkSec = quickBookmarkSec,
                quickBookmarkEditing = quickBookmarkEditing,
                quickBookmarkDraft = quickBookmarkDraft,
                onQuickBookmarkStartEdit = { quickBookmarkEditing = true },
                onQuickBookmarkDraftChange = { quickBookmarkDraft = it },
                onQuickBookmarkSubmitMemo = applyQuickBookmarkMemo,
                onDismissQuickBookmark = {
                    quickBookmarkFeedId = null
                    quickBookmarkEditing = false
                },
                onAttachSlide = { slidePickerLauncher.launch("image/*") },
                onArchiveCameraSlide = ::launchLiveCameraSlideCapture,
                onArchiveClipboardSlide = ::pasteSlideFromClipboard,
                onChatAttachSlide = { chatImagePickerLauncher.launch("image/*") },
                onPasteClipboardSlide = ::pasteSlideToChatBox,
                onCameraSlide = ::launchChatCameraCapture,
                onRemoteCameraSlide = {
                    remoteCaptureForChatBox = true
                    showRemoteCaptureDialog = true
                },
                onRemoteCameraSlideToArchive = {
                    remoteCaptureForChatBox = false
                    showRemoteCaptureDialog = true
                },
                onManualCutQuestion = ::triggerManualCutQuestionPicker,
                onFillAskWithSlide = { att ->
                    leftTabMode = 0
                    pendingChatImagePath = att.imagePath
                    if (qaDraft.isBlank()) {
                        qaDraft = "请结合这张《${att.caption}》讲解："
                    }
                    qaFocusTick++
                },
                onGenerateBreakSummary = {
                    leftTabMode = 1
                    triggerBreakSummary()
                },
                onSaveBreakDraft = ::saveBreakSummaryDraft,
                onStopAndProcess = {
                    val unsent = savedQuestion.combined.takeIf { recState.sessionNoteId.isNotBlank() }.orEmpty()
                    ClassRecordingService.stopAndProcess(context)
                    feedback.showSmart(
                        context,
                        if (unsent.isNotBlank()) "已停止录音，未发出的问题已留在笔记草稿里" else "已停止录音，正在后台生成笔记",
                        Toast.LENGTH_SHORT
                    )
                    onFinishedToNotes()
                },
                liveFeedContent = { liveMod ->
                    LiveFeedAndAnchorsCard(
                        modifier = liveMod,
                        isActiveTab = isActiveTab,
                        recState = recState,
                        embedded = true,
                        onQuickAskQuestion = { qText ->
                            leftTabMode = 0
                            submitQaQuestion(qText, true)
                        },
                        onQuoteToChat = quoteTranscriptToChat,
                        onUpdateText = { id, txt -> RecordingSessionManager.updateLiveFeedText(id, txt) },
                        onRemove = { id -> RecordingSessionManager.removeLiveFeedItem(id) }
                    )
                }
            )
        }
    }

        if (isExternalDragHovering) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                shape = RoundedCornerShape(KeJiRadius.Container),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f),
                border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (recState.isRecording) {
                                "松手导入为本节课件/板书图"
                            } else {
                                "当前未开始录音（请先开录后再拖入图片）"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center
                        )
                        if (recState.isRecording) {
                            Text(
                                text = "将自动锚定至 [${formatHhMmSs(recState.elapsedSec)}]，并静默识图缓存给 AI 助教",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }

    if (recState.manualCutDialog.visible) {
        ManualCutQuestionModal(
            dialogState = recState.manualCutDialog,
            onSelectQuestion = { pickedQuestion ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                RecordingSessionManager.dismissManualCutDialog()
                submitQaQuestion(pickedQuestion, true)
            },
            onEditManually = { draftText ->
                RecordingSessionManager.dismissManualCutDialog()
                leftTabMode = 0
                if (draftText.isNotBlank()) {
                    qaDraft = draftText
                }
            },
            onRetry = {
                ClassRecordingService.triggerManualCutQuestion(context)
            },
            onDismiss = {
                RecordingSessionManager.dismissManualCutDialog()
            }
        )
    }

    if (showRemoteCaptureDialog) {
        val originalSession = remember { recState }
        RemoteCameraCaptureDialog(
            courseName = recState.courseName.ifBlank { "当前课堂" },
            settings = settings,
            onDismiss = { showRemoteCaptureDialog = false },
            onPhotoReceived = { result, uri ->
                showRemoteCaptureDialog = false
                if (remoteCaptureForChatBox) {
                    stageUriToChatBox(uri, "手机拍·${result.channelLabel}")
                } else {
                    ingestLiveSlideUris(
                        uris = listOf(uri),
                        defaultSourceTag = "手机拍照",
                        targetSession = originalSession, phoneTime = result.takenWallMillis,
                        sourceLabel = "手机联动(${result.channelLabel})"
                    )
                }
            }
        )
    }
}

@Composable
private fun MicroAudioLevelBars(
    audioLevel: Float,
    isActive: Boolean,
    isQuietWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val history = remember { androidx.compose.runtime.mutableStateListOf(0f, 0f, 0f, 0f, 0f) }
    val latestLevel by androidx.compose.runtime.rememberUpdatedState(audioLevel)
    LaunchedEffect(isActive) {
        androidx.compose.runtime.snapshotFlow { if (isActive) latestLevel.coerceIn(0f, 1f) else 0f }
            .collect { level ->
                if (level <= .001f) {
                    for (i in history.indices) history[i] = 0f
                } else {
                    for (i in 0..3) history[i] = history[i + 1]
                    history[4] = level
                }
                kotlinx.coroutines.delay(55L)
            }
    }
    val bars = history.map { animateFloatAsState(it, tween(100), label = "audioSample") }
    val tint = androidx.compose.animation.animateColorAsState(
        when {
            !isActive -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .28f)
            isQuietWarning -> keJiColors.warning.copy(alpha = .78f)
            audioLevel > .78f -> MaterialTheme.colorScheme.primary
            else -> keJiColors.success
        }, tween(145), label = "audioState"
    )
    androidx.compose.foundation.Canvas(modifier.size(23.dp, 14.dp)) {
        val width = size.width * 3f / 23f
        bars.forEachIndexed { index, sample ->
            val h = size.height * (.18f + .82f * sample.value)
            drawRoundRect(tint.value,
                androidx.compose.ui.geometry.Offset(index * size.width * 5f / 23f, (size.height - h) / 2),
                androidx.compose.ui.geometry.Size(width, h),
                androidx.compose.ui.geometry.CornerRadius(width / 2))
        }
    }
}

private fun buildRecorderStarterPrompts(courseName: String): List<String> {
    val clean = courseName.trim()
    val subject = if (clean.isNotBlank() && clean != "课堂笔记" && clean != "课堂自由录音") {
        "《$clean》"
    } else {
        "这节课"
    }
    return listOf(
        "通俗解释${subject}刚才讲的核心概念",
        "提炼刚才这段的必背关键词与考点",
        "这部分知识点期末考试常如何考查？"
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecorderMainCard(
    modifier: Modifier,
    isCompactHeight: Boolean,
    motionAllowed: Boolean,
    recState: RecordingUiState,
    hasAsrKey: Boolean,
    asrReadinessLabel: String,
    deepseekModelLabel: String,
    courses: List<CourseItem>,
    autoMatchedCourse: CourseItem?,
    selectedCourseForStart: CourseItem?,
    focusTitle: String,
    manualSelectedCourseId: String?,
    preflightMergedEndTime: String,
    onSelectPreflightCourse: (String?) -> Unit,
    leftTabMode: Int,
    onLeftTabChange: (Int) -> Unit,
    qaDraft: String,
    onQaDraftChange: (String) -> Unit,
    qaFocusTick: Int,
    quotedText: String?,
    onQuoteText: (String) -> Unit,
    onClearQuote: () -> Unit,
    pendingChatImagePath: String?,
    onClearPendingChatImage: () -> Unit,
    includeContext: Boolean,
    onToggleContext: () -> Unit,
    enableWebSearch: Boolean,
    onToggleWebSearch: () -> Unit,
    enableThinking: Boolean,
    onToggleThinking: () -> Unit,
    latestQuestionText: String?,
    onSubmitQuestion: (String, Boolean) -> Unit,
    onStopAi: () -> Unit,
    onSaveQaSession: () -> Unit,
    onSaveSingleQa: (String) -> Unit,
    onClearQa: () -> Unit,
    onStartOrPause: () -> Unit,
    onToggleLive: () -> Unit,
    onToggleFloating: () -> Unit,
    onBookmark: () -> Unit,
    quickBookmarkVisible: Boolean,
    quickBookmarkSec: Int,
    quickBookmarkEditing: Boolean,
    quickBookmarkDraft: String,
    onQuickBookmarkStartEdit: () -> Unit,
    onQuickBookmarkDraftChange: (String) -> Unit,
    onQuickBookmarkSubmitMemo: (String) -> Unit,
    onDismissQuickBookmark: () -> Unit,
    onAttachSlide: () -> Unit,
    onArchiveCameraSlide: () -> Unit,
    onArchiveClipboardSlide: () -> Unit,
    onChatAttachSlide: () -> Unit,
    onPasteClipboardSlide: () -> Unit,
    onCameraSlide: () -> Unit,
    onRemoteCameraSlide: () -> Unit,
    onRemoteCameraSlideToArchive: () -> Unit,
    onManualCutQuestion: () -> Unit,
    onFillAskWithSlide: (SlideAttachment) -> Unit,
    onGenerateBreakSummary: () -> Unit,
    onSaveBreakDraft: () -> Unit,
    onStopAndProcess: () -> Unit,
    liveFeedContent: (@Composable (Modifier) -> Unit)? = null
) {
    val context = LocalContext.current
    val feedback = LocalKeJiFeedback.current
    val haptics = rememberKeJiHaptics()
    val qaFocusRequester = remember { FocusRequester() }

    LaunchedEffect(qaFocusTick) {
        if (qaFocusTick > 0) {
            runCatching { qaFocusRequester.requestFocus() }
        }
    }

    // 两层安全锁：开录瞬间自动进入安全锁定，需点独立解锁开关开启 5 秒窗口才允许暂停/停止
    var safetyLocked by rememberSaveable { mutableStateOf(true) }
    var unlockRemainSec by rememberSaveable { mutableIntStateOf(0) }
    var wasRecording by remember { mutableStateOf(recState.isRecording) }
    var showCoursePickerMenu by remember { mutableStateOf(false) }
    var showArchiveSlideMenu by remember { mutableStateOf(false) }

    LaunchedEffect(recState.isRecording) {
        if (recState.isRecording && !wasRecording) {
            safetyLocked = true
            unlockRemainSec = 0
        } else if (!recState.isRecording) {
            safetyLocked = true
            unlockRemainSec = 0
        }
        wasRecording = recState.isRecording
    }

    LaunchedEffect(safetyLocked, unlockRemainSec, recState.isRecording) {
        if (recState.isRecording && !safetyLocked && unlockRemainSec > 0) {
            delay(1000L)
            val next = unlockRemainSec - 1
            unlockRemainSec = next
            if (next <= 0) {
                safetyLocked = true
            }
        }
    }

    val realAudioSizeBytes by produceState(
        initialValue = 0L,
        key1 = recState.isRecording,
        key2 = recState.currentAudioPath,
        key3 = recState.elapsedSec / 10
    ) {
        value = if (!recState.isRecording || recState.currentAudioPath.isBlank()) {
            0L
        } else {
            withContext(Dispatchers.IO) {
                runCatching { File(recState.currentAudioPath).takeIf { it.exists() }?.length() ?: 0L }.getOrDefault(0L)
            }
        }
    }
    val realSizeText = remember(realAudioSizeBytes) {
        if (realAudioSizeBytes <= 0L) "准备中"
        else String.format(Locale.US, "%.2f MB", realAudioSizeBytes / (1024f * 1024f))
    }

    val activeCourseName = if (recState.isRecording) {
        recState.courseName
    } else {
        selectedCourseForStart?.name ?: "课堂自由录音"
    }
    val activeRoom = if (recState.isRecording) {
        recState.room
    } else {
        selectedCourseForStart?.room?.ifBlank { "教室" } ?: "手动归档"
    }
    val courseAccent = courseAccentColor(activeCourseName.hashCode())
    val isQuietWarning = recState.isRecording && !recState.isPaused && recState.consecutiveQuietSec >= 15

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(KeJiRadius.Container),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(if (isCompactHeight) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp)
        ) {
            // 1. 顶部身份栏（待机支持智能预匹配 + 一键选课；录制中展示真实电平与计时）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (!recState.isRecording) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.clickable {
                                    haptics.tick()
                                    showCoursePickerMenu = true
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(courseAccent)
                                    )
                                    Text(
                                        text = if (isCompactHeight || selectedCourseForStart == null) {
                                            activeCourseName
                                        } else {
                                            "$activeCourseName · $activeRoom"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = if (isCompactHeight) 165.dp else 280.dp)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "切换课程",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showCoursePickerMenu,
                                onDismissRequest = { showCoursePickerMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        val autoLabel = autoMatchedCourse?.let { "${it.name} (${it.startTime})" } ?: "暂无当前课表，按自由录音"
                                        Text(
                                            text = "自动匹配课表 · $autoLabel",
                                            fontWeight = if (manualSelectedCourseId == null) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        if (manualSelectedCourseId == null) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                    onClick = {
                                        showCoursePickerMenu = false
                                        onSelectPreflightCourse(null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "课堂自由录音",
                                            fontWeight = if (manualSelectedCourseId == "__FREE__") FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        if (manualSelectedCourseId == "__FREE__") {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                    onClick = {
                                        showCoursePickerMenu = false
                                        onSelectPreflightCourse("__FREE__")
                                    }
                                )
                                if (courses.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                                    courses.sortedWith(compareBy<CourseItem> { it.dayOfWeek }.thenBy { it.startTime }).forEach { courseItem ->
                                        val isPicked = manualSelectedCourseId == courseItem.id
                                        val dayLabel = dayNames.getOrElse(courseItem.dayOfWeek) { "课表" }
                                        val dotColor = courseAccentColor(courseItem.name.hashCode())
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "${courseItem.name} · $dayLabel ${courseItem.startTime}-${courseItem.endTime}",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            leadingIcon = {
                                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                            },
                                            onClick = {
                                                showCoursePickerMenu = false
                                                onSelectPreflightCourse(courseItem.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        KeJiStatusTag(
                            text = if (manualSelectedCourseId == null && autoMatchedCourse != null) "已匹配" else if (selectedCourseForStart != null) "已选" else "自由",
                            tone = if (selectedCourseForStart != null) KeJiStatusTone.PRIMARY else KeJiStatusTone.NEUTRAL
                        )
                    } else {
                        val pauseRingColor = keJiColors.warning
                        val dotColor by androidx.compose.animation.animateColorAsState(
                            if (isQuietWarning || recState.isPaused) pauseRingColor else keJiColors.success,
                            tween(160), label = "pauseTint")
                        val breathLevel by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (recState.isPaused) 0f else recState.audioLevel.coerceIn(0f, 1f),
                            animationSpec = tween(durationMillis = 180),
                            label = "recDotBreathLevel"
                        )
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .drawBehind {
                                    val base = 4.dp.toPx()
                                    if (recState.isPaused) {
                                        drawCircle(
                                            color = pauseRingColor.copy(alpha = 0.55f),
                                            radius = base * 1.55f,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                                        )
                                    } else {
                                        val r = base * (1.25f + 0.85f * breathLevel)
                                        val a = 0.12f + 0.24f * breathLevel
                                        drawCircle(color = dotColor.copy(alpha = a), radius = r)
                                        drawCircle(color = dotColor.copy(alpha = a * 0.45f), radius = r * 1.28f)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                        }
                        Text(
                            text = if (isCompactHeight || activeRoom == "教室") activeCourseName else "$activeCourseName · $activeRoom",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        MicroAudioLevelBars(
                            audioLevel = recState.audioLevel,
                            isActive = !recState.isPaused,
                            isQuietWarning = isQuietWarning
                        )
                        Surface(shape = RoundedCornerShape(KeJiRadius.Badge), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(
                                text = if (recState.isPaused) "暂停 ${formatHhMmSs(recState.elapsedSec)}" else formatHhMmSs(recState.elapsedSec),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                        if (isQuietWarning) {
                            KeJiStatusTag(text = if (isCompactHeight) "收音弱" else "收音极弱，检查麦克风", tone = KeJiStatusTone.WARNING)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = if (recState.floatingCaptionActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable(onClick = onToggleFloating)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (isCompactHeight) 7.dp else 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                Icons.Default.PictureInPictureAlt,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = if (recState.floatingCaptionActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = when {
                                    isCompactHeight -> if (recState.floatingCaptionActive) "悬浮:开" else "悬浮"
                                    recState.floatingCaptionActive -> "悬浮窗:开"
                                    else -> "悬浮窗"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                color = if (recState.floatingCaptionActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = if (recState.liveTranscriptActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable(onClick = onToggleLive)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (isCompactHeight) 7.dp else 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                KeJiAiGlyphs.Listening,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = if (recState.liveTranscriptActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (recState.liveTranscriptActive) "听讲:开" else "听讲:关",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                color = if (recState.liveTranscriptActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            val currentScheduledBreak = if (recState.isRecording && !recState.isPaused)
                recState.scheduledBreaks.firstOrNull { it.containsWallTime(recState.wallNowMillis) } else null
            if (currentScheduledBreak != null) {
                val clockLabel = com.kejipad.app.storage.ScheduledBreakContext.clockLabel(currentScheduledBreak, recState.recordingClockZone)
                Text(
                    text = "预计课间 $clockLabel · 照常录音和转写，AI 整理时降低闲聊权重",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = recState.isRecording && recState.isPaused && recState.nextAutoResumeAtMillis > 0L,
                enter = androidx.compose.animation.fadeIn(tween(160)) + androidx.compose.animation.expandVertically(tween(175)),
                exit = androidx.compose.animation.fadeOut(tween(95)) + androidx.compose.animation.shrinkVertically(tween(130))
            ) {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = keJiColors.warning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, keJiColors.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "课间暂停中 · 将在 ${recState.nextAutoResumeLabel} 自动恢复录音",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, keJiColors.warning.copy(alpha = 0.5f)),
                            modifier = Modifier.clickable { ClassRecordingService.cancelAutoResume(context) }
                        ) {
                            Text(
                                text = "取消本次自动续录",
                                style = MaterialTheme.typography.labelSmall,
                                color = keJiColors.warning,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 2. 一体化声学控台（高频无损左组 + 折叠安全舱右组 + 真实文件大小与底部 2dp 进度线）
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 7.dp)
                    ) {
                        val primaryClick: () -> Unit = {
                            if (!recState.isRecording) {
                                haptics.confirm()
                                onStartOrPause()
                            } else if (safetyLocked) {
                                haptics.reject()
                                feedback.showSmart(context, "防误触保护中：请先点「安全锁」后再暂停或停止", Toast.LENGTH_SHORT)
                            } else {
                                haptics.confirm()
                                onStartOrPause()
                            }
                        }
                        val lockClick: () -> Unit = {
                            haptics.tick()
                            if (safetyLocked) {
                                safetyLocked = false
                                unlockRemainSec = 5
                            } else {
                                safetyLocked = true
                                unlockRemainSec = 0
                            }
                        }
                        val stopClick: () -> Unit = {
                            if (safetyLocked) {
                                haptics.reject()
                                feedback.showSmart(context, "防误触拦截：请先点「安全锁」后再结束录音", Toast.LENGTH_SHORT)
                            } else {
                                haptics.confirm()
                                onStopAndProcess()
                            }
                        }

                        if (!recState.isRecording) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactActionPill(
                                    text = "开始课堂记录",
                                    icon = Icons.Default.Mic,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    emphasized = true,
                                    solidPrimary = true,
                                    compact = isCompactHeight,
                                    onClick = primaryClick
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (selectedCourseForStart != null) {
                                            "课表至 ${preflightMergedEndTime.ifBlank { selectedCourseForStart.endTime }} · 录音手动结束"
                                        } else {
                                            "自由录音 · 手动结束，点上方可归属课表"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$asrReadinessLabel · 支持拍照/拖拽课件与截断识问",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            val remain = RecordingSessionManager.computeRemainingSeconds(recState)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 左侧高频无损采集区（使用 FlowRow 确保拉窄分栏或小屏绝不裁切）
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 5.dp else 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    val bookmarkRipple = remember { androidx.compose.animation.core.Animatable(0f) }
                                    val bookmarkScope = rememberCoroutineScope()
                                    val rippleColor = keJiColors.warning
                                    Box(
                                        modifier = Modifier.drawBehind {
                                            val p = bookmarkRipple.value
                                            if (p > 0f && p < 1f) {
                                                val maxR = maxOf(size.width, size.height) * 0.85f
                                                drawCircle(
                                                    color = rippleColor.copy(alpha = (1f - p) * 0.42f),
                                                    radius = maxR * p,
                                                    center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
                                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx())
                                                )
                                            }
                                        }
                                    ) {
                                        CompactActionPill(
                                            text = "标重点",
                                            icon = Icons.Default.Star,
                                            accentColor = keJiColors.warning,
                                            compact = isCompactHeight,
                                            onClick = {
                                                bookmarkScope.launch {
                                                    bookmarkRipple.snapTo(0f)
                                                    bookmarkRipple.animateTo(1f, tween(650))
                                                    bookmarkRipple.snapTo(0f)
                                                }
                                                onBookmark()
                                            }
                                        )
                                    }
                                    CompactActionPill(
                                        text = if (isCompactHeight) "手机拍" else "手机协同拍",
                                        icon = Icons.Default.PhoneAndroid,
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        compact = isCompactHeight,
                                        onClick = onRemoteCameraSlideToArchive
                                    )
                                    Box {
                                        CompactActionPill(
                                            text = if (recState.attachments.isNotEmpty()) {
                                                if (isCompactHeight) "课件(${recState.attachments.size})" else "记课件(${recState.attachments.size}) ▾"
                                            } else {
                                                if (isCompactHeight) "课件 ▾" else "记课件 ▾"
                                            },
                                            icon = Icons.Default.CameraAlt,
                                            accentColor = MaterialTheme.colorScheme.secondary,
                                            compact = isCompactHeight,
                                            onClick = { showArchiveSlideMenu = true }
                                        )
                                        DropdownMenu(
                                            expanded = showArchiveSlideMenu,
                                            onDismissRequest = { showArchiveSlideMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("本机拍照记板书 / PPT") },
                                                leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    showArchiveSlideMenu = false
                                                    onArchiveCameraSlide()
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("从相册导入课件图") },
                                                leadingIcon = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    showArchiveSlideMenu = false
                                                    onAttachSlide()
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("粘贴剪贴板图片") },
                                                leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                onClick = {
                                                    showArchiveSlideMenu = false
                                                    onArchiveClipboardSlide()
                                                }
                                            )
                                        }
                                    }
                                    CompactActionPill(
                                        text = if (recState.manualCutDialog.visible) "识问中" else "截断识问",
                                        icon = Icons.Default.ContentCut,
                                        accentColor = keJiColors.accentPurple,
                                        emphasized = true,
                                        enabled = !recState.manualCutDialog.visible,
                                        compact = isCompactHeight,
                                        onClick = onManualCutQuestion
                                    )
                                }

                                Spacer(Modifier.width(6.dp))

                                // 右侧胶囊抽屉式防误触安全舱
                                val armedTone = animateFloatAsState(
                                    targetValue = if (safetyLocked) 0f else 1f,
                                    animationSpec = if (motionAllowed) tween(175) else snap(),
                                    label = "recordSafetyArmed"
                                )
                                val armedColor = MaterialTheme.colorScheme.primary
                                // Swap the actual controls immediately. Animate only the backing
                                // tint, so a disappearing stop/pause action is never still clickable.
                                Box(
                                    modifier = Modifier.drawBehind {
                                        if (armedTone.value > 0f) {
                                            drawRoundRect(
                                                color = armedColor.copy(alpha = armedTone.value * 0.12f),
                                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())
                                            )
                                        }
                                    }
                                ) {
                                    if (safetyLocked) {
                                        CompactActionPill(
                                            text = if (isCompactHeight) "安全锁" else "安全锁 · 点此解锁",
                                            icon = Icons.Default.Lock,
                                            accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            compact = isCompactHeight,
                                            onClick = lockClick
                                        )
                                    } else {
                                        Row(horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp)) {
                                            CompactActionPill(
                                                text = if (recState.isPaused) "继续" else "暂停",
                                                icon = if (recState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                                accentColor = MaterialTheme.colorScheme.primary,
                                                emphasized = true,
                                                compact = isCompactHeight,
                                                onClick = primaryClick
                                            )
                                            CompactActionPill(
                                                text = "结束",
                                                icon = Icons.Default.Stop,
                                                accentColor = MaterialTheme.colorScheme.error,
                                                emphasized = true,
                                                compact = isCompactHeight,
                                                onClick = stopClick
                                            )
                                            val unlockFraction by androidx.compose.animation.core.animateFloatAsState(
                                                targetValue = (unlockRemainSec.coerceIn(0, 10)) / 10f,
                                                animationSpec = if (motionAllowed) tween(280) else snap(),
                                                label = "unlockArcFrac"
                                            )
                                            val isLast3 = unlockRemainSec in 1..3
                                            val warnPulseAlpha = if (isLast3 && motionAllowed) {
                                                androidx.compose.animation.core.rememberInfiniteTransition(label = "unlockWarnPulse")
                                                    .animateFloat(
                                                        initialValue = 0.50f,
                                                        targetValue = 1.0f,
                                                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                                                            animation = tween(650),
                                                            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                                                        ),
                                                        label = "unlockWarnAlpha"
                                                    )
                                            } else null
                                            val arcBaseColor = if (isLast3) keJiColors.warning else MaterialTheme.colorScheme.primary
                                            Box(
                                                modifier = Modifier.drawWithContent {
                                                    drawContent()
                                                    val strokePx = 1.6.dp.toPx()
                                                    val inset = strokePx / 2f
                                                    val sweep = 360f * unlockFraction
                                                    if (sweep > 0f) {
                                                        drawArc(
                                                            color = arcBaseColor.copy(alpha = if (isLast3) (warnPulseAlpha?.value ?: 1f) else 0.72f),
                                                            startAngle = -90f,
                                                            sweepAngle = sweep,
                                                            useCenter = false,
                                                            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                                                            size = androidx.compose.ui.geometry.Size(size.width - strokePx, size.height - strokePx),
                                                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                                                width = strokePx,
                                                                cap = androidx.compose.ui.graphics.StrokeCap.Round
                                                            )
                                                        )
                                                    }
                                                }
                                            ) {
                                                CompactActionPill(
                                                    text = "${unlockRemainSec}s",
                                                    icon = Icons.Default.LockOpen,
                                                    accentColor = keJiColors.warning,
                                                    emphasized = true,
                                                    compact = isCompactHeight,
                                                    onClick = lockClick
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (hasAsrKey) recState.liveStatusHint else "请在设置中配置语音转文字",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasAsrKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = when {
                                        recState.scheduledClassEndAtMillis == 0L -> "$realSizeText · 手动结束"
                                        remain > 0 -> "$realSizeText · 距课表下课 ${formatHhMmSs(remain)}"
                                        else -> "$realSizeText · 已到课表下课时间"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (recState.isRecording && recState.scheduledClassEndAtMillis > 0L) {
                        val remain = RecordingSessionManager.computeRemainingSeconds(recState)
                        val total = (recState.elapsedSec + remain).coerceAtLeast(1)
                        val progressFraction = (recState.elapsedSec.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        val markerColor = keJiColors.warning
                        val photoColor = MaterialTheme.colorScheme.tertiary
                        val markerCount = recState.bookmarks.size + recState.attachments.size
                        var previousCount by remember(recState.sessionNoteId) { mutableIntStateOf(markerCount) }
                        val pulse = remember(recState.sessionNoteId) { androidx.compose.animation.core.Animatable(0f) }
                        LaunchedEffect(markerCount) {
                            val added = markerCount > previousCount
                            previousCount = markerCount
                            pulse.snapTo(if (added) 1f else 0f)
                            if (added) pulse.animateTo(0f, tween(440))
                        }
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier.fillMaxWidth().height(2.dp).drawWithContent {
                                drawContent()
                                fun marker(second: Int, color: androidx.compose.ui.graphics.Color) {
                                    val x = (second.toFloat() / total).coerceIn(0f, 1f) * size.width
                                    drawCircle(color, 2.5.dp.toPx(), androidx.compose.ui.geometry.Offset(x, center.y))
                                }
                                recState.bookmarks.forEach { marker(it.timeSec, markerColor) }
                                recState.attachments.forEach { marker(it.timeSec, photoColor) }
                                if (pulse.value > 0f) drawCircle(markerColor.copy(alpha = pulse.value * .55f),
                                    (3f + 8f * (1f - pulse.value)).dp.toPx(),
                                    androidx.compose.ui.geometry.Offset(progressFraction * size.width, center.y))
                            },
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                            trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            }

            // 2.5 重点 4 秒轻便速记胶囊（标重点后原地浮现，不弹窗不打断）
            AnimatedVisibility(
                visible = quickBookmarkVisible && recState.isRecording,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = keJiColors.warning.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, keJiColors.warning.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!quickBookmarkEditing) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = keJiColors.warning,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "已标重点 ${formatHhMmSs(quickBookmarkSec)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Spacer(Modifier.weight(1f))
                            listOf(
                                "必考" to "必考重点",
                                "易混" to "易混辨析",
                                "作业" to "作业要求"
                            ).forEach { (chipLabel, fullMemo) ->
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Badge),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, keJiColors.warning.copy(alpha = 0.35f)),
                                    modifier = Modifier.clickable { onQuickBookmarkSubmitMemo(fullMemo) }
                                ) {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = keJiColors.warning,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Badge),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.clickable(onClick = onQuickBookmarkStartEdit)
                            ) {
                                Text(
                                    text = "+ 备注",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "关闭",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable(onClick = onDismissQuickBookmark)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = keJiColors.warning,
                                modifier = Modifier.size(14.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(KeJiRadius.Badge))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(KeJiRadius.Badge))
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                if (quickBookmarkDraft.isEmpty()) {
                                    Text(
                                        text = "输入重点备注（如：回归共线性定义）…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = quickBookmarkDraft,
                                    onValueChange = onQuickBookmarkDraftChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (quickBookmarkDraft.isNotBlank()) onQuickBookmarkSubmitMemo(quickBookmarkDraft)
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable {
                                    if (quickBookmarkDraft.isNotBlank()) onQuickBookmarkSubmitMemo(quickBookmarkDraft)
                                    else onDismissQuickBookmark()
                                }
                            ) {
                                Text(
                                    text = "保存",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "取消",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable(onClick = onDismissQuickBookmark)
                            )
                        }
                    }
                }
            }

            recState.lastError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            recState.pipelineStatus?.let { msg ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(msg, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    LinearProgressIndicator(progress = { recState.pipelineProgress }, modifier = Modifier.fillMaxWidth())
                }
            }

            // 3. 主工作区：随堂速查 / 课间小结 / 课件图（手机含实时字幕 Tab）
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(KeJiRadius.Container),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                val qaListState = rememberLazyListState()
                val qaScope = rememberCoroutineScope()
                val lastQa = recState.qaHistory.lastOrNull()
                val qaStreamTick = (lastQa?.answerMarkdown?.length ?: 0) + (lastQa?.reasoningMarkdown?.length ?: 0)
                var qaFollowBottom by remember { mutableStateOf(true) }
                LaunchedEffect(qaListState) {
                    snapshotFlow {
                        qaListState.isScrollInProgress to qaListState.canScrollForward
                    }.collect { (inProgress, canForward) ->
                        if (inProgress) {
                            qaFollowBottom = !canForward
                        }
                    }
                }
                LaunchedEffect(lastQa?.id) {
                    if (lastQa != null) qaFollowBottom = true
                }
                LaunchedEffect(recState.qaHistory.size, qaStreamTick, leftTabMode, qaFollowBottom) {
                    if (leftTabMode == 0 && qaFollowBottom && recState.qaHistory.isNotEmpty()) {
                        qaListState.scrollToItem(recState.qaHistory.size)
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = if (isCompactHeight) 10.dp else 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val slideCountLabel = if (recState.attachments.isNotEmpty()) "课件图(${recState.attachments.size})" else "课件图"
                        val headerTabs = if (isCompactHeight && liveFeedContent != null) {
                            listOf(
                                0 to "速查",
                                1 to "小结",
                                2 to "实录(${recState.liveFeed.size})",
                                3 to if (recState.attachments.isNotEmpty()) "课件(${recState.attachments.size})" else "课件"
                            )
                        } else {
                            listOf(
                                0 to "随堂速查",
                                1 to "课间小结",
                                3 to slideCountLabel
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                headerTabs.forEach { (idx, label) ->
                                    val active = leftTabMode == idx
                                    Surface(
                                        modifier = Modifier.clickable {
                                            haptics.tick()
                                            onLeftTabChange(idx)
                                        },
                                        shape = RoundedCornerShape(KeJiRadius.Control),
                                        color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = if (isCompactHeight) 8.dp else 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (leftTabMode == 0 && recState.qaHistory.isNotEmpty()) {
                            val hasUnsavedQa = recState.qaHistory.any {
                                !it.isStreaming && it.answerMarkdown.isNotBlank() && it.errorMsg == null && it.id !in recState.archivedQaTurnIds
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val saveAccent = if (hasUnsavedQa) MaterialTheme.colorScheme.primary else keJiColors.success
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                    color = saveAccent.copy(alpha = if (hasUnsavedQa) 0.12f else 0.1f),
                                    border = BorderStroke(1.dp, saveAccent.copy(alpha = 0.4f)),
                                    modifier = Modifier.clickable(enabled = hasUnsavedQa, onClick = onSaveQaSession)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.BookmarkAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = saveAccent
                                        )
                                        Text(
                                            text = when {
                                                hasUnsavedQa && recState.archivedQaSessionCount > 0 -> "保存新组 (${recState.archivedQaSessionCount})"
                                                hasUnsavedQa -> "保存"
                                                else -> "已归档"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = saveAccent.onTint(0.12f)
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = onClearQa,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                ) {
                                    Text("清空", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else if (leftTabMode == 1 && recState.breakSummaryMarkdown.isNotBlank()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (recState.isRecording) {
                                    TextButton(
                                        onClick = onGenerateBreakSummary,
                                        enabled = !recState.isGeneratingBreakSummary,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(KeJiRadius.Control)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (recState.isGeneratingBreakSummary) "刷新中" else "刷新", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                TextButton(
                                    onClick = onSaveBreakDraft,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                ) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("存知识库", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (leftTabMode == 0) {
                        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (recState.qaHistory.isEmpty()) {
                                val starterPrompts = remember(activeCourseName) {
                                    buildRecorderStarterPrompts(activeCourseName)
                                }
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxWidth().padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                        ) {
                                            Text(
                                                text = if (enableWebSearch) {
                                                    "$deepseekModelLabel · 联网检索已开启"
                                                } else {
                                                    "$deepseekModelLabel · $activeCourseName"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = focusTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (focusTitle != com.kejipad.app.model.CoursePromptPolicy.CLASSROOM_FOCUS_TITLE) {
                                                "可以先留空，录音不受影响。"
                                            } else if (enableWebSearch) {
                                                "已开启联网搜索，可核查课外概念、公式或参考文献。"
                                            } else {
                                                "输入疑问，点击右侧实录「❝ 引用」追问，或点左下「＋」拍题。"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            starterPrompts.forEach { quickPrompt ->
                                                Surface(
                                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier.clickable(enabled = !recState.isAskingAi) {
                                                        onSubmitQuestion(quickPrompt, false)
                                                    }
                                                ) {
                                                    Text(
                                                        text = quickPrompt,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    LazyColumn(
                                        state = qaListState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(recState.qaHistory, key = { it.id }) { entry ->
                                            QaAnnotationCard(
                                                entry = entry,
                                                recordedSpans = RecordingSessionManager.buildLiveSpansSnapshot(recState),
                                                onRetry = { RecordingSessionManager.retryInClassQuestion(entry.id) },
                                                onSaveSingle = { onSaveSingleQa(entry.id) },
                                                onQuoteText = onQuoteText
                                            )
                                        }
                                        item(key = "__qa_bottom_anchor__") {
                                            Spacer(Modifier.height(1.dp))
                                        }
                                    }
                                    if (!qaFollowBottom && qaListState.canScrollForward) {
                                        Surface(
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            color = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 0.dp,
                                            shadowElevation = 4.dp,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(end = 14.dp, bottom = 12.dp)
                                                .clickable {
                                                    qaFollowBottom = true
                                                    qaScope.launch {
                                                        qaListState.scrollToItem(recState.qaHistory.size)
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
                                                    text = if (lastQa?.isStreaming == true) "回到底部 · 输出中" else "回到底部",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 底部收敛多模态输入台：保留 3 个核心语义开关 + 统一「＋」插图/拍照菜单
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Surface(color = MaterialTheme.colorScheme.surface) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!pendingChatImagePath.isNullOrBlank()) {
                                        val stagedBitmap = remember(pendingChatImagePath) {
                                            runCatching {
                                                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                                BitmapFactory.decodeFile(pendingChatImagePath, opts)?.asImageBitmap()
                                            }.getOrNull()
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(KeJiRadius.Control),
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
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(RoundedCornerShape(KeJiRadius.Badge))
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "已停驻待提问图片",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        text = "可直接点「速查」识别，或在下方补充文字提问",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(
                                                    onClick = onClearPendingChatImage,
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Close,
                                                        contentDescription = "移除图片",
                                                        modifier = Modifier.size(16.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    var showQaAttachMenu by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            QaTogglePill(
                                                text = "携实录",
                                                selected = includeContext,
                                                onClick = onToggleContext
                                            )
                                            QaTogglePill(
                                                text = "联网",
                                                selected = enableWebSearch,
                                                onClick = onToggleWebSearch
                                            )
                                            QaTogglePill(
                                                text = "深度思考",
                                                selected = enableThinking,
                                                onClick = onToggleThinking
                                            )
                                            quotedText?.takeIf { it.isNotBlank() }?.let { qSnippet ->
                                                Surface(
                                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                    modifier = Modifier.clickable { onClearQuote() }
                                                ) {
                                                    Text(
                                                        text = "❝ 「${qSnippet.replace('\n', ' ').take(if (isCompactHeight) 14 else 22)}」 ✕",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (!latestQuestionText.isNullOrBlank()) {
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                modifier = Modifier.clickable { onSubmitQuestion(latestQuestionText, true) }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                                    Text(
                                                        text = if (isCompactHeight) "直答" else "直答刚问",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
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
                                                shape = RoundedCornerShape(KeJiRadius.Control),
                                                color = MaterialTheme.colorScheme.background,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier.size(40.dp).clickable { showQaAttachMenu = true }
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
                                                expanded = showQaAttachMenu,
                                                onDismissRequest = { showQaAttachMenu = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("本机拍照提问（拍 PPT / 板书）") },
                                                    leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                    onClick = {
                                                        showQaAttachMenu = false
                                                        onCameraSlide()
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("从相册选图提问") },
                                                    leadingIcon = { Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                    onClick = {
                                                        showQaAttachMenu = false
                                                        onChatAttachSlide()
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("粘贴剪贴板图片") },
                                                    leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                    onClick = {
                                                        showQaAttachMenu = false
                                                        onPasteClipboardSlide()
                                                    }
                                                )
                                                if (recState.attachments.isNotEmpty()) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                    DropdownMenuItem(
                                                        text = { Text("从本课课件库挑图追问 (${recState.attachments.size})") },
                                                        leadingIcon = { Icon(Icons.Default.Summarize, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                                        onClick = {
                                                            showQaAttachMenu = false
                                                            onLeftTabChange(3)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                            modifier = if (isCompactHeight) {
                                                Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(KeJiRadius.Control))
                                                    .clickable(onClick = onRemoteCameraSlide)
                                            } else {
                                                Modifier
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(KeJiRadius.Control))
                                                    .clickable(onClick = onRemoteCameraSlide)
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = if (isCompactHeight) 0.dp else 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                                            ) {
                                                Icon(
                                                    Icons.Default.PhoneAndroid,
                                                    contentDescription = "手机协同拍照提问",
                                                    modifier = Modifier.size(17.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                if (!isCompactHeight) {
                                                    Text(
                                                        text = "手机拍",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = qaDraft,
                                            onValueChange = onQaDraftChange,
                                            placeholder = {
                                                Text(
                                                    when {
                                                        !pendingChatImagePath.isNullOrBlank() -> "补充图片问题，或直接发送…"
                                                        !quotedText.isNullOrBlank() -> "围绕引用句继续追问…"
                                                        enableWebSearch -> "输入术语、公式或问题（联网查证）…"
                                                        else -> "输入问题、术语或公式…"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            maxLines = 4,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                            keyboardActions = KeyboardActions(
                                                onSend = {
                                                    if (!recState.isAskingAi && (qaDraft.isNotBlank() || !pendingChatImagePath.isNullOrBlank())) {
                                                        onSubmitQuestion(qaDraft, false)
                                                    }
                                                }
                                            ),
                                            modifier = Modifier.weight(1f).focusRequester(qaFocusRequester),
                                            shape = RoundedCornerShape(KeJiRadius.Card)
                                        )
                                        TutorSend(recState.isAskingAi, qaDraft.isNotBlank() || !pendingChatImagePath.isNullOrBlank(),
                                            {onSubmitQuestion(qaDraft,false)},onStopAi)
                                    }
                                }
                            }
                        }
                    } else if (leftTabMode == 2 && liveFeedContent != null) {
                        liveFeedContent(Modifier.fillMaxSize())
                    } else if (leftTabMode == 3) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (recState.attachments.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(KeJiRadius.Card),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.widthIn(max = 380.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AddPhotoAlternate,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(32.dp)
                                            )
                                            Text(
                                                text = "本节课件与板书库",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "拍照、手机协同传图或直接将外部图片拖入界面，会自动锚定时间戳并由 AI 静默解析图文要点。",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = onRemoteCameraSlideToArchive,
                                                    enabled = recState.isRecording,
                                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                                ) {
                                                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(5.dp))
                                                    Text("手机协同拍")
                                                }
                                                OutlinedButton(
                                                    onClick = onArchiveCameraSlide,
                                                    enabled = recState.isRecording,
                                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                                ) {
                                                    Text("拍照归档")
                                                }
                                                OutlinedButton(
                                                    onClick = onAttachSlide,
                                                    enabled = recState.isRecording,
                                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                                ) {
                                                    Text("相册")
                                                }
                                            }
                                            if (!recState.isRecording) {
                                                Text(
                                                    text = "开始录音后即可录入本课课件图",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                SlideAttachmentsStrip(
                                    attachments = recState.attachments,
                                    onTimestampClick = { sec ->
                                        feedback.showSmart(context, "锚点位置：${formatHhMmSs(sec)}（录音继续中）", Toast.LENGTH_SHORT)
                                    },
                                    recordedSpans = RecordingSessionManager.buildLiveSpansSnapshot(recState),
                                    analyzingSlideIds = recState.analyzingSlideIds,
                                    onAddFromGallery = onAttachSlide,
                                    onAddFromCamera = onArchiveCameraSlide,
                                    onAddFromRemoteCamera = onRemoteCameraSlideToArchive,
                                    onAnalyzeSlide = { att ->
                                        RecordingSessionManager.analyzeSlideAttachmentAsync(att.id)
                                    },
                                    onAskWithSlide = onFillAskWithSlide,
                                    onUpdateCaption = { id, cap ->
                                        RecordingSessionManager.updateSlideCaption(id, cap)
                                    },
                                    onDeleteAttachment = { id ->
                                        RecordingSessionManager.removeSlideAttachment(id)
                                    }
                                )
                                Text(
                                    text = "点击缩略图可放大查看 AI 识图全文，或点「带图追问」回到速查输入台。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        if (recState.isGeneratingBreakSummary && recState.breakSummaryMarkdown.isBlank()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("正在总结上半节已识别内容（录音不断）...", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        } else if (recState.breakSummaryMarkdown.isBlank()) {
                            Box(modifier = Modifier.fillMaxSize().padding(18.dp), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.widthIn(max = 360.dp)
                                ) {
                                    Text(
                                        text = "课间阶段小结",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "随时一键提炼前半节课课程讲义，底层整段录音仍在持续不断。",
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = onGenerateBreakSummary,
                                        enabled = recState.isRecording && !recState.isGeneratingBreakSummary,
                                        shape = RoundedCornerShape(KeJiRadius.Control)
                                    ) {
                                        Icon(Icons.Default.Summarize, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(if (recState.isRecording) "生成上半节小结" else "开录后可生成阶段小结")
                                    }
                                }
                            }
                        } else {
                            RichNoteLazyColumn(
                                markdown = recState.breakSummaryMarkdown,
                                onTimestampClick = {
                                    feedback.showSmart(context, "阶段时间戳：${formatHhMmSs(it)}（当前仍在继续录音）", Toast.LENGTH_SHORT)
                                },
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactActionPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    emphasized: Boolean = false,
    solidPrimary: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isSolid = solidPrimary && enabled
    val fgColor = when {
        isSolid -> MaterialTheme.colorScheme.onPrimary
        enabled && emphasized -> accentColor.onTint(0.14f)
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    val iconColor = when {
        isSolid -> MaterialTheme.colorScheme.onPrimary
        enabled -> accentColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    val pillInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Control),
        color = when {
            isSolid -> accentColor
            emphasized && enabled -> accentColor.copy(alpha = 0.14f)
            else -> MaterialTheme.colorScheme.surface
        },
        border = if (isSolid) null else BorderStroke(
            width = 1.dp,
            color = if (emphasized && enabled) accentColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(if (compact) 34.dp else 36.dp)
            .keJiPressScale(0.97f, pillInteraction)
            .clip(RoundedCornerShape(KeJiRadius.Control))
            .clickable(
                enabled = enabled,
                interactionSource = pillInteraction,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 6.dp else if (isSolid) 14.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp, Alignment.CenterHorizontally)
        ) {
            androidx.compose.animation.Crossfade(icon, animationSpec = tween(135), label = "recordControl") { glyph ->
                Icon(glyph, null, Modifier.size(if (compact) 13.dp else 15.dp), tint = iconColor)
            }
            Text(
                text = text,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                fontWeight = if (isSolid || emphasized) FontWeight.SemiBold else FontWeight.Medium,
                color = fgColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiveFeedAndAnchorsCard(
    modifier: Modifier,
    isActiveTab: Boolean,
    recState: RecordingUiState,
    embedded: Boolean = false,
    onQuickAskQuestion: (String) -> Unit,
    onQuoteToChat: (String) -> Unit,
    onUpdateText: (String, String) -> Unit,
    onRemove: (String) -> Unit
) {
    var liveTabMode by rememberSaveable { mutableIntStateOf(0) } // 0 = 实时字幕, 1 = 本课手记

    val scope = rememberCoroutineScope()
    val feedback = LocalKeJiFeedback.current
    val haptics = rememberKeJiHaptics()

    val anchorItems = remember(recState.liveFeed, recState.attachments, recState.qaHistory, recState.archivedQaTurnIds) {
        val manual = recState.liveFeed.filter { it.type == LiveFeedType.MANUAL }
        val slides = recState.attachments.map {
            LiveFeedItem("photo:"+it.id, it.timeSec, it.caption.ifBlank { "课堂照片" }, LiveFeedType.MANUAL)
        }
        val answers = recState.qaHistory.filter { it.id in recState.archivedQaTurnIds }.map {
            LiveFeedItem("qa:"+it.id, it.timeSec, it.question+"\n"+it.answerMarkdown, LiveFeedType.MANUAL)
        }
        (manual + slides + answers).sortedBy { it.timeSec }
    }
    val transcriptParagraphs = remember(recState.liveFeed) {

        recState.liveFeed
            .filter { it.type == LiveFeedType.SPEECH }
            .asReversed()

    }

    val anchorListState = rememberLazyListState()
    val transcriptListState = rememberLazyListState()
    val activeListState = if (liveTabMode == 0) transcriptListState else anchorListState
    val isNearBottom by remember(liveTabMode, activeListState) {
        derivedStateOf {
            val info = activeListState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true
            else (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= total - 2
        }
    }
    val hasLivePartial = recState.livePartialText.isNotBlank()
    val motionAllowed = LocalKeJiMotionAllowed.current
    var lastDraftHeight by remember(hasLivePartial) { mutableIntStateOf(0) }
    var draftGrowthSignal by remember { mutableIntStateOf(0) }
    val shownCount = if (liveTabMode == 0) {
        transcriptParagraphs.size + if (hasLivePartial) 1 else 0
    } else {
        anchorItems.size
    }

    var anchorFollowBottom by rememberSaveable { mutableStateOf(true) }
    var transcriptFollowBottom by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(anchorListState) {
        snapshotFlow {
            val info = anchorListState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (lastIdx, total) ->
            if (anchorListState.isScrollInProgress && total > 0) {
                anchorFollowBottom = lastIdx >= total - 2
            }
        }
    }
    LaunchedEffect(transcriptListState) {
        snapshotFlow {
            val info = transcriptListState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (lastIdx, total) ->
            if (transcriptListState.isScrollInProgress && total > 0) {
                transcriptFollowBottom = lastIdx >= total - 2
            }
        }
    }

    val latestAnchorId = anchorItems.lastOrNull()?.id
    val latestTranscriptId = transcriptParagraphs.lastOrNull()?.id

    val isTranscriptVisible = isActiveTab && liveTabMode == 0
    var wasTranscriptVisible by remember { mutableStateOf(false) }
    var lastObservedCaption by remember { mutableStateOf(latestTranscriptId) }
    var highlightedCaption by remember { mutableStateOf<String?>(null) }
    val confirmedTint = remember { androidx.compose.animation.core.Animatable(0f) }
    val confirmedColor = MaterialTheme.colorScheme.primary

    LaunchedEffect(latestTranscriptId, isTranscriptVisible, motionAllowed) {
        val highlight = shouldHighlightConfirmedCaption(
            lastObservedCaption, latestTranscriptId, isTranscriptVisible, transcriptFollowBottom, motionAllowed
        )
        lastObservedCaption = latestTranscriptId
        highlightedCaption = latestTranscriptId.takeIf { highlight }
        confirmedTint.snapTo(if (highlight) 1f else 0f)
        if (highlight) confirmedTint.animateTo(0f, tween(430))
    }

    LaunchedEffect(isActiveTab, liveTabMode, latestAnchorId, anchorItems.size, motionAllowed) {
        if (isActiveTab && liveTabMode == 1 && anchorItems.isNotEmpty() && anchorFollowBottom) {
            if (motionAllowed) anchorListState.animateScrollToItem(anchorItems.lastIndex)
            else anchorListState.scrollToItem(anchorItems.lastIndex)
        }
    }
    val transcriptItemCount = transcriptParagraphs.size + if (hasLivePartial) 1 else 0
    LaunchedEffect(isTranscriptVisible, latestTranscriptId, transcriptItemCount, hasLivePartial, motionAllowed) {
        val mode = captionFollowMotion(
            following = isTranscriptVisible && transcriptFollowBottom,
            itemCount = transcriptItemCount,
            motionAllowed = motionAllowed && wasTranscriptVisible
        )
        wasTranscriptVisible = isTranscriptVisible
        when (mode) {
            CaptionFollowMotion.ANIMATE -> transcriptListState.animateScrollToItem(transcriptItemCount - 1)
            CaptionFollowMotion.SNAP -> transcriptListState.scrollToItem(transcriptItemCount - 1)
            CaptionFollowMotion.KEEP_POSITION -> Unit
        }
    }
    // Tokens that fit on the existing line change text only. Only a new line needs
    // scroll correction, without starting another timed scroll for each fragment.
    LaunchedEffect(draftGrowthSignal) {
        val mode = captionFollowMotion(
            following = draftGrowthSignal > 0 && isTranscriptVisible && hasLivePartial && transcriptFollowBottom &&
                !transcriptListState.isScrollInProgress,
            itemCount = transcriptItemCount,
            motionAllowed = motionAllowed,
            draftGrowth = true
        )
        if (mode == CaptionFollowMotion.SNAP) transcriptListState.scrollToItem(transcriptItemCount - 1)
    }

    val liveSpansSnapshot = remember(
        recState.recordedSpans,
        recState.activeSpanWallStartMs,
        recState.activeSpanAudioStartSec,
        recState.elapsedSec,
        recState.wallNowMillis
    ) {
        RecordingSessionManager.buildLiveSpansSnapshot(recState)
    }

    val liveBodyContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize().padding(if (embedded) 10.dp else 14.dp)) {
            if (!embedded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "课堂实录",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                        Text(
                            text = if (recState.isRecording) formatHhMmSs(recState.elapsedSec) else "待录音",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = if (embedded) 0.dp else 8.dp),
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        0 to "实时字幕",
                        1 to "本课手记"
                    ).forEach { (idx, label) ->
                        val active = liveTabMode == idx
                        Surface(
                            modifier = Modifier.weight(1f).clickable {
                                haptics.tick()
                                liveTabMode = idx
                            },
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                        ) {
                            Box(modifier = Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

            if (shownCount == 0) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Card),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.widthIn(max = 320.dp).padding(horizontal = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (recState.isRecording) Icons.Default.Mic else KeJiAiGlyphs.Conversation,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    recState.isRecording && liveTabMode == 0 -> "正在聆听课堂语音"
                                    recState.isRecording -> "留下一条手记"
                                    else -> "准备开始记录"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (recState.isRecording) {
                                    if (liveTabMode == 0) {
                                        "实时字幕会逐段滚动出现；双击任意句可原地标重点，或点「❝ 引用」追问细节。"
                                    } else {
                                        "标过的重点、拍下的课件和主动保存的回答会按时间排列。"
                                    }
                                } else {
                                    "开始录音后，可双击字幕标记重点，或引用一段话追问。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (liveTabMode == 1) {
                        LazyColumn(
                            state = anchorListState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(anchorItems, key = { it.id }) { item ->
                                Box(Modifier.animateItem()) {
                                val wallBadge = RecordedSpanMapper.audioOffsetToWallMillis(item.timeSec, liveSpansSnapshot)
                                    ?.let { RecordedSpanMapper.formatWallClockHHmm(it) }.orEmpty()
                                if (item.id.startsWith("photo:") || item.id.startsWith("qa:")) {
                                    val photo = recState.attachments.find { "photo:"+it.id == item.id }
                                    Surface(Modifier.fillMaxWidth().clickable { onQuoteToChat(item.text) },
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = .045f), shape = RoundedCornerShape(14.dp)) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text((if (photo != null) "课件" else "已保存回答")+"   ·   "+formatHhMmSs(item.timeSec),
                                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                            if (photo != null) {
                                                val thumbnail = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photo.imagePath) {
                                                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                        BitmapFactory.decodeFile(photo.imagePath, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap()
                                                    }
                                                }
                                                thumbnail.value?.let { Image(it, "课件", Modifier.fillMaxWidth().height(128.dp)) }
                                            }
                                            Text(item.text, maxLines = 6, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                } else LiveFeedCardItem(
                                    item = item,
                                    wallClockBadge = wallBadge,
                                    onUpdate = onUpdateText,
                                    onDelete = onRemove
                                )
                                }
                            }
                        }
                    } else {
                        val stampedIds = remember(recState.sessionNoteId) { mutableStateMapOf<String, Boolean>() }
                        Column(modifier = Modifier.fillMaxSize()) {

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("双击字幕标重点", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = {
                                    val recent = (transcriptParagraphs.filter { it.timeSec >= recState.elapsedSec-45 }
                                        .map { it.text } + recState.livePartialText).joinToString(" ").trim()
                                    if (recent.isBlank()) feedback?.show("最近还没有可用字幕", KeJiStatusTone.WARNING)
                                    else onQuickAskQuestion("请用两句话讲清这段实录的核心结论与成立条件：\n"+recent.takeLast(1800))
                                }) { Text("速览刚才") }
                            }
                            LazyColumn(
                                state = transcriptListState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(transcriptParagraphs, key = { _, para -> para.id }) { idx, para ->
                                    val stampLabel = "★ 重点：${para.text.take(28)}"
                                    val isStamped = stampedIds[para.id] == true || recState.bookmarks.any {
                                        kotlin.math.abs(it.timeSec - para.timeSec) <= 2 && it.label == stampLabel
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = (if (motionAllowed && isTranscriptVisible) Modifier.animateItem(fadeInSpec = null) else Modifier)
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(KeJiRadius.Control))
                                            .drawBehind {
                                                if (!isStamped && para.id == highlightedCaption && confirmedTint.value > 0f) {
                                                    drawRect(confirmedColor.copy(alpha = confirmedTint.value * 0.15f))
                                                }
                                            }
                                            .then(
                                                if (isStamped) {
                                                    Modifier.background(keJiColors.warning.copy(alpha = 0.08f))
                                                } else Modifier
                                            )
                                            .pointerInput(para.id, para.timeSec, para.text) {
                                                detectTapGestures(
                                                    onDoubleTap = {
                                                        val added = RecordingSessionManager.addBookmarkAt(para.timeSec, stampLabel)
                                                        stampedIds[para.id] = true
                                                        haptics.confirm()
                                                        if (added) {
                                                            feedback?.show("已盖章标重点 · ${formatHhMmSs(para.timeSec)}", KeJiStatusTone.SUCCESS)
                                                        }
                                                    }
                                                )
                                            }
                                            .padding(horizontal = if (isStamped) 8.dp else 0.dp, vertical = if (isStamped) 6.dp else 0.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = RecordedSpanMapper.formatDualTimestamp(para.timeSec, liveSpansSnapshot),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                                )
                                                if (isStamped) {
                                                    Box(modifier = Modifier.keJiConfirmPop(isStamped)) {
                                                        KeJiStatusTag("★ 已标重点", KeJiStatusTone.WARNING)
                                                    }
                                                }
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(KeJiRadius.Badge))
                                                        .clickable {
                                                            haptics.tick()
                                                            onQuoteToChat(transcriptParagraphs.subList(maxOf(0,idx-2),idx+1).joinToString(" ") { it.text })
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.FormatQuote,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(12.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Text(
                                                        text = "引用",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                                Text(
                                                    text = "问AI",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(KeJiRadius.Badge))
                                                        .clickable { onQuickAskQuestion("结合上下文解释最后一句："+transcriptParagraphs.subList(maxOf(0,idx-2),idx+1).joinToString(" ") { it.text }) }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = para.text,
                                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 21.sp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (idx < transcriptParagraphs.lastIndex || hasLivePartial) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(top = 12.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                                if (hasLivePartial) {
                                    item(key = "live_partial_draft") {
                                        Surface(
                                            modifier = Modifier.onSizeChanged { size ->
                                                if (lastDraftHeight > 0 && size.height > lastDraftHeight) draftGrowthSignal++
                                                lastDraftHeight = size.height
                                            },
                                            shape = RoundedCornerShape(KeJiRadius.Control),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = "正在听写 · ${formatHhMmSs(recState.livePartialSec)} ...",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = recState.livePartialText,
                                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                                    fontStyle = FontStyle.Italic,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!isNearBottom) {
                        Surface(
                            onClick = {
                                scope.launch {
                                    if (liveTabMode == 1) {
                                        anchorFollowBottom = true
                                        if (anchorItems.isNotEmpty()) {
                                            if (motionAllowed) anchorListState.animateScrollToItem(anchorItems.lastIndex)
                                            else anchorListState.scrollToItem(anchorItems.lastIndex)
                                        }
                                    } else {
                                        transcriptFollowBottom = true
                                        val total = transcriptParagraphs.size + if (hasLivePartial) 1 else 0
                                        if (total > 0) {
                                            if (motionAllowed) transcriptListState.animateScrollToItem(total - 1)
                                            else transcriptListState.scrollToItem(total - 1)
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = MaterialTheme.colorScheme.primary,
                            shadowElevation = 4.dp,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        ) {
                            Text(
                                text = "↓ 回到底部",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    if (embedded) {
        Box(modifier = modifier) {
            liveBodyContent()
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            liveBodyContent()
        }
    }
}

@Composable
private fun LiveFeedCardItem(
    item: LiveFeedItem,
    wallClockBadge: String = "",
    onUpdate: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    val (accent, tagText, bgAlpha) = when (item.type) {
        LiveFeedType.QUESTION -> Triple(keJiColors.accentPurple, "❓ 老师提问", 0.10f)
        LiveFeedType.HIGHLIGHT -> Triple(keJiColors.warning, "★ 自动重点", 0.11f)
        LiveFeedType.MANUAL -> Triple(MaterialTheme.colorScheme.primary, "★ 手动标记", 0.09f)
        LiveFeedType.SPEECH -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, "实时速记", 0.0f)
    }

    Surface(
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = if (bgAlpha > 0f) accent.copy(alpha = bgAlpha) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            width = if (item.type == LiveFeedType.QUESTION) 1.5.dp else 1.dp,
            color = if (bgAlpha > 0f) accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.type == LiveFeedType.QUESTION) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(14.dp), tint = accent)
                    }
                    Text(tagText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent.onTint(bgAlpha))
                    val timeDisplay = if (wallClockBadge.isNotBlank()) {
                        "${formatHhMmSs(item.timeSec)} | $wallClockBadge"
                    } else {
                        formatHhMmSs(item.timeSec)
                    }
                    Text(timeDisplay, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "删除", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (item.type == LiveFeedType.MANUAL) {
                OutlinedTextField(
                    value = item.text,
                    onValueChange = { onUpdate(item.id, it) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(KeJiRadius.Card)
                )
            } else {
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (item.type == LiveFeedType.QUESTION) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ManualCutQuestionModal(
    dialogState: ManualCutQuestionDialogState,
    onSelectQuestion: (String) -> Unit,
    onEditManually: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(KeJiRadius.Container),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(keJiColors.accentPurple.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCut,
                                contentDescription = null,
                                tint = keJiColors.accentPurple,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "老师刚问了什么？",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (dialogState.contextNote.isNotBlank()) {
                                Text(
                                    text = dialogState.contextNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "关闭",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                when (dialogState.phase) {
                    ManualCutPhase.TRANSCRIBING_AUDIO,
                    ManualCutPhase.EXTRACTING_QUESTIONS,
                    ManualCutPhase.IDLE -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = keJiColors.accentPurple
                            )
                            Text(
                                text = dialogState.statusText.ifBlank { "正在处理…" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (dialogState.cutTranscriptText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "刚捕获语句：${dialogState.cutTranscriptText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    ManualCutPhase.SELECTING -> {
                        if (dialogState.cutTranscriptText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "刚刚讲/问到：${dialogState.cutTranscriptText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }

                        if (dialogState.options.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "未识别到明确的可作答提问。可以继续听讲，或使用随堂速查自行提问。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                                )
                            }
                        } else {
                            Text(
                                text = "直接点选下方最贴合的问题卡片，立即开始流式解答：",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                dialogState.options.forEachIndexed { idx, opt ->
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Card),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(KeJiRadius.Card))
                                        .clickable { onSelectQuestion(opt.question) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = "问题 ${idx + 1}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                                if (opt.hintTag.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = keJiColors.accentPurple.copy(alpha = 0.12f)
                                                    ) {
                                                        Text(
                                                            text = opt.hintTag,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = keJiColors.accentPurple,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = opt.question,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        ) {
                                            Text(
                                                text = "即答",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }

                    ManualCutPhase.ERROR -> {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Card),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = dialogState.errorMsg ?: "识别失败，请重试",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        if (dialogState.cutTranscriptText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Card),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "已识别参考内容：${dialogState.cutTranscriptText}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val draftFallback = dialogState.options.firstOrNull()?.question
                        ?: dialogState.cutTranscriptText
                    if (draftFallback.isNotBlank() &&
                        (dialogState.phase == ManualCutPhase.SELECTING || dialogState.phase == ManualCutPhase.ERROR)
                    ) {
                        TextButton(
                            onClick = { onEditManually(draftFallback) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        ) {
                            Text(
                                text = "✏️ 改为手动微调重问",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (dialogState.phase == ManualCutPhase.ERROR) {
                            OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(KeJiRadius.Control)) {
                                Text("重试")
                            }
                        }
                        TextButton(onClick = onDismiss, shape = RoundedCornerShape(KeJiRadius.Control)) {
                            Text("取消")
                        }
                    }
                }
            }
        }
    }
}

private fun formatHhMmSs(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}
