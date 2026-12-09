package com.kejipad.app.ui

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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.ClassNote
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
import com.kejipad.app.ui.components.QaAnnotationCard
import com.kejipad.app.ui.components.QaTogglePill
import com.kejipad.app.ui.components.RemoteCameraCaptureDialog
import com.kejipad.app.ui.components.RichNoteLazyColumn
import com.kejipad.app.ui.components.SlideAttachmentsStrip
import com.kejipad.app.ui.theme.KeJiLayout
import com.kejipad.app.ui.theme.KeJiRadius
import com.kejipad.app.ui.theme.SuccessGreen
import com.kejipad.app.ui.theme.WarningAmber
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
    onFinishedToNotes: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val recState by RecordingSessionManager.state.collectAsState()
    val activeSemester by AppRepository.activeSemester.collectAsState()
    val courses by AppRepository.courses.collectAsState()
    val settings by AppRepository.settings.collectAsState()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val c = com.kejipad.app.alarm.ClassAlarmScheduler.resolveContextCourse(
                courses,
                activeSemester.currentWeek,
                settings.leadMinutes
            )
            ClassRecordingService.startRecording(
                context = context,
                courseId = c?.id.orEmpty(),
                courseName = c?.name ?: "课堂自由录音",
                teacher = c?.teacher ?: "教师",
                room = c?.room ?: "教室",
                endTime = c?.endTime.orEmpty(),
                scheduleDesc = "手动开启录制"
            )
        } else {
            Toast.makeText(context, "未授予麦克风权限，无法录音", Toast.LENGTH_SHORT).show()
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
            val c = com.kejipad.app.alarm.ClassAlarmScheduler.resolveContextCourse(
                courses,
                activeSemester.currentWeek,
                settings.leadMinutes
            )
            ClassRecordingService.startRecording(
                context = context,
                courseId = c?.id.orEmpty(),
                courseName = c?.name ?: "课堂自由录音",
                teacher = c?.teacher ?: "教师",
                room = c?.room ?: "教室",
                endTime = c?.endTime.orEmpty(),
                scheduleDesc = if (c != null) "教师：${c.teacher} · 定时：${c.startTime}-${c.endTime}" else "手动自由录制"
            )
        }
    }

    fun toggleFloatingWindow() {
        val ok = FloatingCaptionService.toggle(context)
        if (!ok) {
            Toast.makeText(context, "请先授予「悬浮窗/显示在其他应用上层」权限", Toast.LENGTH_LONG).show()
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
                    Toast.makeText(context, "已整理上半节阶段小结（底层录音继续不中断）", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "阶段小结生成失败", Toast.LENGTH_LONG).show()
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
            title = "第 ${activeSemester.currentWeek} 周 · ${recState.courseName} 阶段笔记 (${recState.breakSummaryUpdatedAtText})",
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
        Toast.makeText(context, "已将当前阶段小结存入「个人知识库」", Toast.LENGTH_SHORT).show()
    }

    var pendingLiveCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingChatCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingChatImagePath by rememberSaveable { mutableStateOf<String?>(null) }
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
            Toast.makeText(context, "暂存图片失败：${err.message}", Toast.LENGTH_SHORT).show()
            return
        }
        pendingChatImagePath = stagedFile.absolutePath
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        Toast.makeText(context, "已将「$sourceLabel」图片停驻聊天框，可直接点「速查」识图或补充文字", Toast.LENGTH_SHORT).show()
    }

    fun ingestLiveSlideUris(
        uris: List<Uri>,
        defaultSourceTag: String,
        sourceLabel: String,
        onFinallyRelease: () -> Unit = {}
    ) {
        val hasVisionKey = latestHasVisionKey
        RecordingSessionManager.ingestExternalSlideUris(
            context = context,
            uris = uris,
            defaultSourceTag = defaultSourceTag,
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
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    fun pasteSlideFromClipboard() {
        if (!recState.isRecording) {
            Toast.makeText(context, "请先开始录音再粘贴课堂图片", Toast.LENGTH_SHORT).show()
            return
        }
        val uris = ExternalSlideIntakeHelper.extractClipboardImageUris(context)
        if (uris.isEmpty()) {
            Toast.makeText(context, "剪贴板暂无可导入图片（先复制图片或截屏后再点此粘贴）", Toast.LENGTH_SHORT).show()
            return
        }
        ingestLiveSlideUris(uris, defaultSourceTag = "剪贴板粘贴", sourceLabel = "剪贴板")
    }

    fun pasteSlideToChatBox() {
        val uris = ExternalSlideIntakeHelper.extractClipboardImageUris(context)
        if (uris.isEmpty()) {
            Toast.makeText(context, "剪贴板暂无可导入图片（先复制图片或截屏后再点此粘贴）", Toast.LENGTH_SHORT).show()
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
            Toast.makeText(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT).show()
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
            Toast.makeText(context, "无法启动相机：${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val hasAsrKey = settings.asrApiKey.isNotBlank() || settings.asrApiSecret.isNotBlank() || settings.asrEngineMode == "local_sherpa"
    val useRealtimeWs = ClassRecordingService.shouldUseRealtimeWsStream(settings)
    val deepseekModelLabel = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }

    var leftTabMode by rememberSaveable { mutableIntStateOf(0) } // 0 = 随堂速查 DeepSeek, 1 = 课间小结
    var qaDraft by rememberSaveable { mutableStateOf("") }
    var quotedInClassText by rememberSaveable { mutableStateOf<String?>(null) }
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
        val quotedSnapshot = if (isQuickTeacherQ) null else quotedInClassText
        if (q.isBlank() && imgPath.isNullOrBlank()) {
            Toast.makeText(context, "请输入想要检索的问题或先添加图片", Toast.LENGTH_SHORT).show()
            return
        }
        leftTabMode = 0
        if (!isQuickTeacherQ) {
            pendingChatImagePath = null
            quotedInClassText = null
        }
        RecordingSessionManager.askDeepSeekInClass(
            question = q,
            isQuickTeacherQuestion = isQuickTeacherQ,
            includeContext = includeLectureContext || isQuickTeacherQ,
            enableWebSearch = enableWebSearch,
            enableThinking = enableThinking,
            imagePath = imgPath,
            quotedExcerpt = quotedSnapshot
        )
    }

    fun triggerManualCutQuestionPicker() {
        if (!recState.isRecording) {
            Toast.makeText(context, "请先开始录音再使用截断识问", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(context, "请先开始录音再拖入课堂图片", Toast.LENGTH_SHORT).show()
                    return false
                }
                val androidEvt = event.toAndroidDragEvent()
                val uris = ExternalSlideIntakeHelper.extractImageUrisFromClipData(androidEvt.clipData) { uri ->
                    runCatching { context.contentResolver.getType(uri) }.getOrNull()
                }
                if (uris.isEmpty()) {
                    Toast.makeText(context, "未识别到可导入的图片文件", Toast.LENGTH_SHORT).show()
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
    var splitFraction by rememberSaveable { mutableFloatStateOf(0.715f) }
    val saveAllQaToNote: () -> Unit = {
        val saved = RecordingSessionManager.archiveCurrentQaSessionToNote(
            context = context,
            semesterId = activeSemester.id,
            currentWeek = activeSemester.currentWeek
        )
        val msg = if (saved > 0) {
            "已将当前全部 $saved 轮课中对话合并保存至本节课「AI 陪学」"
        } else {
            "当前对话已保存或尚无新完成回答"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
    val saveSingleQaToNote: (String) -> Unit = { entryId ->
        val ok = RecordingSessionManager.archiveSingleQaTurnToNote(
            context = context,
            semesterId = activeSemester.id,
            currentWeek = activeSemester.currentWeek,
            entryId = entryId
        )
        Toast.makeText(
            context,
            if (ok) "已单独保存该条问答至本节课「AI 陪学」" else "暂未可保存的内容",
            Toast.LENGTH_SHORT
        ).show()
    }
    val toggleLiveAction: () -> Unit = {
        if (recState.isRecording) {
            ClassRecordingService.toggleLiveTranscript(context)
        } else {
            val next = !settings.liveTranscriptEnabled
            AppRepository.updateSettings(context, settings.copy(liveTranscriptEnabled = next), reschedule = false)
            Toast.makeText(context, if (next) "已默认开启实时听讲与重点捕捉" else "已关闭实时听讲", Toast.LENGTH_SHORT).show()
        }
    }
    val bookmarkAction: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        RecordingSessionManager.addBookmark()
        Toast.makeText(context, "已无声标记重点时间戳", Toast.LENGTH_SHORT).show()
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= KeJiLayout.WideContentMin
        LaunchedEffect(isWide) {
            if (isWide && leftTabMode == 2) {
                leftTabMode = 0
            }
        }
        if (isWide) {
            val totalWidthPx = with(LocalDensity.current) { (maxWidth - 44.dp).toPx().coerceAtLeast(1f) }
            Row(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                RecorderMainCard(
                    modifier = Modifier.weight(splitFraction.coerceIn(0.34f, 0.76f)).fillMaxHeight(),
                    isCompactHeight = false,
                    recState = recState,
                    hasAsrKey = hasAsrKey,
                    deepseekModelLabel = deepseekModelLabel,
                    leftTabMode = leftTabMode,
                    onLeftTabChange = { leftTabMode = it },
                    qaDraft = qaDraft,
                    onQaDraftChange = { qaDraft = it },
                    quotedText = quotedInClassText,
                    onQuoteText = { quotedInClassText = it; leftTabMode = 0 },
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
                        if (!isQuick) qaDraft = ""
                    },
                    onStopAi = { RecordingSessionManager.stopMainAiAsk() },
                    onSaveQaSession = saveAllQaToNote,
                    onSaveSingleQa = saveSingleQaToNote,
                    onClearQa = { RecordingSessionManager.clearQaHistory() },
                    onStartOrPause = ::startOrToggle,
                    onToggleLive = toggleLiveAction,
                    onToggleFloating = ::toggleFloatingWindow,
                    onBookmark = bookmarkAction,
                    onAttachSlide = { slidePickerLauncher.launch("image/*") },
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
                    },
                    onGenerateBreakSummary = {
                        leftTabMode = 1
                        triggerBreakSummary()
                    },
                    onSaveBreakDraft = ::saveBreakSummaryDraft,
                    onStopAndProcess = {
                        ClassRecordingService.stopAndProcess(context)
                        Toast.makeText(context, "已停止录音，正在后台队列生成完整笔记", Toast.LENGTH_SHORT).show()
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
                                splitFraction = (splitFraction + dragAmount / totalWidthPx).coerceIn(0.34f, 0.76f)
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
                LiveFeedAndAnchorsCard(
                    modifier = Modifier.weight((1f - splitFraction).coerceIn(0.24f, 0.66f)).fillMaxHeight(),
                    recState = recState,
                    useRealtimeWs = useRealtimeWs,
                    chunkSeconds = settings.liveChunkSeconds,
                    onQuickAskQuestion = { qText -> submitQaQuestion(qText, true) },
                    onUpdateText = { id, txt -> RecordingSessionManager.updateLiveFeedText(id, txt) },
                    onRemove = { id -> RecordingSessionManager.removeLiveFeedItem(id) }
                )
            }
        } else {
            // 手机竖屏单页结构：固定顶部 7 键控制区 + 中下部弹性双/三 Tab 视口，禁止外层整页滚动淹没安全锁与高频按键
            RecorderMainCard(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                isCompactHeight = true,
                recState = recState,
                hasAsrKey = hasAsrKey,
                deepseekModelLabel = deepseekModelLabel,
                leftTabMode = leftTabMode,
                onLeftTabChange = { leftTabMode = it },
                qaDraft = qaDraft,
                onQaDraftChange = { qaDraft = it },
                quotedText = quotedInClassText,
                onQuoteText = { quotedInClassText = it; leftTabMode = 0 },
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
                    if (!isQuick) qaDraft = ""
                },
                onStopAi = { RecordingSessionManager.stopMainAiAsk() },
                onSaveQaSession = saveAllQaToNote,
                onSaveSingleQa = saveSingleQaToNote,
                onClearQa = { RecordingSessionManager.clearQaHistory() },
                onStartOrPause = ::startOrToggle,
                onToggleLive = toggleLiveAction,
                onToggleFloating = ::toggleFloatingWindow,
                onBookmark = bookmarkAction,
                onAttachSlide = { slidePickerLauncher.launch("image/*") },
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
                },
                onGenerateBreakSummary = {
                    leftTabMode = 1
                    triggerBreakSummary()
                },
                onSaveBreakDraft = ::saveBreakSummaryDraft,
                onStopAndProcess = {
                    ClassRecordingService.stopAndProcess(context)
                    Toast.makeText(context, "已停止录音，正在后台队列生成完整笔记", Toast.LENGTH_SHORT).show()
                    onFinishedToNotes()
                },
                liveFeedContent = { liveMod ->
                    LiveFeedAndAnchorsCard(
                        modifier = liveMod,
                        recState = recState,
                        useRealtimeWs = useRealtimeWs,
                        chunkSeconds = settings.liveChunkSeconds,
                        embedded = true,
                        onQuickAskQuestion = { qText ->
                            leftTabMode = 0
                            submitQaQuestion(qText, true)
                        },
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
                shape = RoundedCornerShape(22.dp),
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
                        sourceLabel = "手机联动(${result.channelLabel})"
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecorderMainCard(
    modifier: Modifier,
    isCompactHeight: Boolean,
    recState: RecordingUiState,
    hasAsrKey: Boolean,
    deepseekModelLabel: String,
    leftTabMode: Int,
    onLeftTabChange: (Int) -> Unit,
    qaDraft: String,
    onQaDraftChange: (String) -> Unit,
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
    onAttachSlide: () -> Unit,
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
    val haptic = LocalHapticFeedback.current

    // 两层安全锁：开录瞬间自动进入安全锁定，需点独立解锁开关开启 5 秒窗口才允许暂停/停止
    var safetyLocked by rememberSaveable { mutableStateOf(true) }
    var unlockRemainSec by rememberSaveable { mutableIntStateOf(0) }
    var wasRecording by remember { mutableStateOf(recState.isRecording) }
    var showLiveSlidesStrip by rememberSaveable { mutableStateOf(false) }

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
            // 1. 顶部低调标题行与双开关胶囊（实时听讲 + 应用外迷你悬浮窗）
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
                    val dotColor = when {
                        recState.isRecording && !recState.isPaused -> SuccessGreen
                        recState.isPaused -> WarningAmber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    }
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                    Text(
                        text = if (isCompactHeight) recState.courseName else "《${recState.courseName}》· ${recState.room}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            text = when {
                                recState.isRecording && !recState.isPaused -> formatHhMmSs(recState.elapsedSec)
                                recState.isPaused -> "暂停 ${formatHhMmSs(recState.elapsedSec)}"
                                else -> "待机"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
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
                        shape = RoundedCornerShape(999.dp),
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
                                Icons.Default.AutoAwesome,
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

            if (recState.isRecording && recState.isPaused && recState.nextAutoResumeAtMillis > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WarningAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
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
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.clickable { ClassRecordingService.cancelAutoResume(context) }
                        ) {
                            Text(
                                text = "取消本次自动续录",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 2. 低调紧凑按键工具条（无大音波，含两层安全防误触锁 + 课间不断录小结）
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp)) {
                    val primaryClick: () -> Unit = {
                        if (!recState.isRecording) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onStartOrPause()
                        } else if (safetyLocked) {
                            Toast.makeText(context, "防误触保护中：请先点「🔓 解锁」后再暂停/继续", Toast.LENGTH_SHORT).show()
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onStartOrPause()
                        }
                    }
                    val lockClick: () -> Unit = {
                        if (safetyLocked) {
                            safetyLocked = false
                            unlockRemainSec = 5
                            Toast.makeText(context, "安全锁已开启（5 秒后自动回锁）", Toast.LENGTH_SHORT).show()
                        } else {
                            safetyLocked = true
                            unlockRemainSec = 0
                        }
                    }
                    val stopClick: () -> Unit = {
                        if (safetyLocked) {
                            Toast.makeText(context, "防误触拦截：误点无效！请先按「点此解锁」后再结束录音", Toast.LENGTH_SHORT).show()
                        } else {
                            onStopAndProcess()
                        }
                    }
                    val primaryText = when {
                        !recState.isRecording -> "开始记录"
                        recState.isPaused -> if (safetyLocked) "继续(锁)" else "继续"
                        safetyLocked -> "暂停(锁)"
                        else -> "暂停"
                    }
                    val primaryIcon = when {
                        !recState.isRecording -> Icons.Default.Mic
                        recState.isPaused -> Icons.Default.PlayArrow
                        else -> Icons.Default.Pause
                    }
                    val primaryAccent = if (!recState.isRecording || !safetyLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    val lockAccent = if (safetyLocked) MaterialTheme.colorScheme.onSurfaceVariant else WarningAmber
                    val stopAccent = if (!safetyLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

                    if (isCompactHeight) {
                        // 手机竖屏：固定两行 7 键矩阵，锁与结束分列间距明确，绝不随列表滚走
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactActionPill(
                                text = primaryText,
                                icon = primaryIcon,
                                accentColor = primaryAccent,
                                emphasized = !recState.isRecording,
                                solidPrimary = !recState.isRecording,
                                compact = true,
                                modifier = Modifier.weight(1.1f),
                                onClick = primaryClick
                            )
                            CompactActionPill(
                                text = if (safetyLocked) "点此解锁" else "解锁 ${unlockRemainSec}s",
                                icon = if (safetyLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                accentColor = lockAccent,
                                emphasized = !safetyLocked,
                                enabled = recState.isRecording,
                                compact = true,
                                modifier = Modifier.weight(1.15f),
                                onClick = lockClick
                            )
                            CompactActionPill(
                                text = "结束",
                                icon = Icons.Default.Stop,
                                accentColor = stopAccent,
                                emphasized = !safetyLocked,
                                enabled = recState.isRecording,
                                compact = true,
                                modifier = Modifier.weight(0.75f),
                                onClick = stopClick
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompactActionPill(
                                text = "标重点",
                                icon = Icons.Default.Star,
                                accentColor = WarningAmber,
                                enabled = recState.isRecording,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                onClick = onBookmark
                            )
                            CompactActionPill(
                                text = if (recState.attachments.isNotEmpty()) "课件(${recState.attachments.size})" else "课件图",
                                icon = Icons.Default.AddPhotoAlternate,
                                accentColor = MaterialTheme.colorScheme.primary,
                                enabled = recState.isRecording,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                onClick = onAttachSlide
                            )
                            CompactActionPill(
                                text = if (recState.manualCutDialog.visible) "识问中" else "截断识问",
                                icon = Icons.Default.ContentCut,
                                accentColor = Color(0xFF7C3AED),
                                emphasized = recState.isRecording,
                                enabled = recState.isRecording && !recState.manualCutDialog.visible,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                onClick = onManualCutQuestion
                            )
                            CompactActionPill(
                                text = if (recState.isGeneratingBreakSummary) "总结中" else "课间小结",
                                icon = Icons.Default.Summarize,
                                accentColor = MaterialTheme.colorScheme.primary,
                                enabled = recState.isRecording && !recState.isGeneratingBreakSummary,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                onClick = onGenerateBreakSummary
                            )
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactActionPill(
                                text = primaryText,
                                icon = primaryIcon,
                                accentColor = primaryAccent,
                                emphasized = !recState.isRecording,
                                solidPrimary = !recState.isRecording,
                                onClick = primaryClick
                            )
                            CompactActionPill(
                                text = "标重点",
                                icon = Icons.Default.Star,
                                accentColor = WarningAmber,
                                enabled = recState.isRecording,
                                onClick = onBookmark
                            )
                            CompactActionPill(
                                text = if (recState.attachments.isNotEmpty()) "课件图(${recState.attachments.size})" else "课件图",
                                icon = Icons.Default.AddPhotoAlternate,
                                accentColor = MaterialTheme.colorScheme.primary,
                                enabled = recState.isRecording,
                                onClick = onAttachSlide
                            )
                            CompactActionPill(
                                text = if (recState.manualCutDialog.visible) "识问中..." else "截断识问",
                                icon = Icons.Default.ContentCut,
                                accentColor = Color(0xFF7C3AED),
                                emphasized = recState.isRecording,
                                enabled = recState.isRecording && !recState.manualCutDialog.visible,
                                onClick = onManualCutQuestion
                            )
                            CompactActionPill(
                                text = if (recState.isGeneratingBreakSummary) "总结中..." else "课间小结(不断录)",
                                icon = Icons.Default.Summarize,
                                accentColor = MaterialTheme.colorScheme.primary,
                                enabled = recState.isRecording && !recState.isGeneratingBreakSummary,
                                onClick = onGenerateBreakSummary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompactActionPill(
                                    text = if (safetyLocked) "已锁 · 点此解锁" else "已解锁 ${unlockRemainSec}s",
                                    icon = if (safetyLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    accentColor = lockAccent,
                                    emphasized = !safetyLocked,
                                    enabled = recState.isRecording,
                                    onClick = lockClick
                                )
                                CompactActionPill(
                                    text = "结束",
                                    icon = Icons.Default.Stop,
                                    accentColor = stopAccent,
                                    emphasized = !safetyLocked,
                                    enabled = recState.isRecording,
                                    onClick = stopClick
                                )
                            }
                        }
                    }

                    // 极简运行状态行（彻底移除波段与分贝读数）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasAsrKey) recState.liveStatusHint else "提示：在「设置 → 语音转文字」填入 API Key 后可实时出字幕",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasAsrKey) SuccessGreen else WarningAmber,
                            modifier = Modifier.weight(1f)
                        )
                        val remain = RecordingSessionManager.computeRemainingSeconds(recState)
                        Text(
                            text = if (recState.isRecording) {
                                String.format(Locale.US, "%.2f MB · 停录 %s", recState.elapsedSec * 0.004f, formatHhMmSs(remain))
                            } else {
                                "就绪 · 定时 ${formatHhMmSs(recState.plannedDurationSec)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

            // 3. 原波段主空间：讲义批注风随堂速查 + 课间不断录小结（手机模式含第 3 个实时/重点 Tab）
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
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
                        val headerTabs = if (isCompactHeight && liveFeedContent != null) {
                            listOf(
                                0 to "速查",
                                1 to "课间小结",
                                2 to "实录(${recState.liveFeed.size})"
                            )
                        } else {
                            listOf(
                                0 to "随堂速查 · $deepseekModelLabel",
                                1 to "课间小结(不断录)"
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                headerTabs.forEach { (idx, label) ->
                                    val active = leftTabMode == idx
                                    Surface(
                                        modifier = Modifier.clickable { onLeftTabChange(idx) },
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                                val saveAccent = if (hasUnsavedQa) MaterialTheme.colorScheme.primary else SuccessGreen
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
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
                                                hasUnsavedQa -> "保存记录"
                                                else -> "已归档 (${recState.archivedQaSessionCount})"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = saveAccent
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = onClearQa,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("清空", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else if (leftTabMode == 1 && recState.breakSummaryMarkdown.isNotBlank()) {
                            TextButton(onClick = onSaveBreakDraft) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("存草稿")
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (leftTabMode == 0) {
                        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (recState.qaHistory.isEmpty()) {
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
                                                    "$deepseekModelLabel · 增量前缀缓存省流"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = "随堂速查已就绪",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (enableWebSearch) {
                                                "已开启实时联网查证，适合核对课外文献或前沿术语；关闭联网可享受更高服务端缓存命中率。"
                                            } else {
                                                "仅按增量追加发送最新课堂实录，连续追问自动复用前缀缓存；需查课外资料时可随时点亮下方「联网搜索」。"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(
                                                "通俗解释刚才讲的核心概念",
                                                "提炼刚才这段的必背关键词",
                                                "这部分知识点期末常怎么考？"
                                            ).forEach { quickPrompt ->
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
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

                            // 底部极简速查输入控制台（含本课实时缓存插图条与直拍 PPT 快捷入口）
                            if (recState.attachments.isNotEmpty()) {
                                val parsedCount = recState.attachments.count { it.visionAnalysis.isNotBlank() }
                                val analyzingCount = recState.analyzingSlideIds.size
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showLiveSlidesStrip = !showLiveSlidesStrip },
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = buildString {
                                                    append("课件/板书图 ${recState.attachments.size} 张 · ")
                                                    if (analyzingCount > 0) {
                                                        append("$analyzingCount 张 AI 识图解析中…")
                                                    } else {
                                                        append("已解析 $parsedCount 张（追问自动带入上下文）")
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = if (showLiveSlidesStrip) "收起" else "展开预览",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (showLiveSlidesStrip) {
                                            SlideAttachmentsStrip(
                                                attachments = recState.attachments,
                                                onTimestampClick = { sec ->
                                                    Toast.makeText(context, "锚点位置：${formatHhMmSs(sec)}（录音继续中）", Toast.LENGTH_SHORT).show()
                                                },
                                                recordedSpans = RecordingSessionManager.buildLiveSpansSnapshot(recState),
                                                analyzingSlideIds = recState.analyzingSlideIds,
                                                onAddFromGallery = onAttachSlide,
                                                onAddFromCamera = onCameraSlide,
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
                                        }
                                    }
                                }
                            }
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
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(RoundedCornerShape(6.dp))
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "已停驻待发送图片（独立识图，不串台当前课程）",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        text = "可直接点「速查」空发识图，或在下方补充提问文字",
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
                                    var showPhoneQaAttachMenu by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isCompactHeight) {
                                            // 手机端：只保留 3 个核心开关常显，免横滑盲操，拍照/相册/粘贴图收进左下「+」
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                QaTogglePill(
                                                    text = if (includeContext) "✓ +实录" else "+实录",
                                                    selected = includeContext,
                                                    onClick = onToggleContext
                                                )
                                                QaTogglePill(
                                                    text = if (enableWebSearch) "✓ 联网" else "联网:关",
                                                    selected = enableWebSearch,
                                                    onClick = onToggleWebSearch
                                                )
                                                QaTogglePill(
                                                    text = if (enableThinking) "✓ 思考" else "思考:关",
                                                    selected = enableThinking,
                                                    onClick = onToggleThinking
                                                )
                                                quotedText?.takeIf { it.isNotBlank() }?.let { qSnippet ->
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                        modifier = Modifier.clickable { onClearQuote() }
                                                    ) {
                                                        Text(
                                                            text = "❝ 引用「${qSnippet.replace('\n', ' ').take(16)}」 ✕",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                QaTogglePill(
                                                    text = if (includeContext) "✓ +实录" else "+实录",
                                                    selected = includeContext,
                                                    onClick = onToggleContext
                                                )
                                                QaTogglePill(
                                                    text = "📷 拍PPT",
                                                    selected = false,
                                                    onClick = onCameraSlide
                                                )
                                                QaTogglePill(
                                                    text = "📱 手机拍",
                                                    selected = false,
                                                    onClick = onRemoteCameraSlide
                                                )
                                                QaTogglePill(
                                                    text = "+相册图",
                                                    selected = false,
                                                    onClick = onChatAttachSlide
                                                )
                                                QaTogglePill(
                                                    text = "📋 粘贴图",
                                                    selected = false,
                                                    onClick = onPasteClipboardSlide
                                                )
                                                QaTogglePill(
                                                    text = if (enableWebSearch) "✓ 联网" else "联网:关",
                                                    selected = enableWebSearch,
                                                    onClick = onToggleWebSearch
                                                )
                                                QaTogglePill(
                                                    text = if (enableThinking) "✓ 思考:开" else "思考:关",
                                                    selected = enableThinking,
                                                    onClick = onToggleThinking
                                                )
                                                quotedText?.takeIf { it.isNotBlank() }?.let { qSnippet ->
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                                        modifier = Modifier.clickable { onClearQuote() }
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
                                        }
                                        if (!latestQuestionText.isNullOrBlank()) {
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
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
                                                    Text(if (isCompactHeight) "直答" else "直答提问", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isCompactHeight) {
                                            Box {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.background,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier.size(40.dp).clickable { showPhoneQaAttachMenu = true }
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            Icons.Default.Add,
                                                            contentDescription = "插图或拍照识图",
                                                            modifier = Modifier.size(20.dp),
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                                DropdownMenu(
                                                    expanded = showPhoneQaAttachMenu,
                                                    onDismissRequest = { showPhoneQaAttachMenu = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("📷 拍照提问（拍 PPT / 板书）") },
                                                        onClick = {
                                                            showPhoneQaAttachMenu = false
                                                            onCameraSlide()
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("📱 手机协同拍摄传图") },
                                                        onClick = {
                                                            showPhoneQaAttachMenu = false
                                                            onRemoteCameraSlide()
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("🖼 从相册选图提问") },
                                                        onClick = {
                                                            showPhoneQaAttachMenu = false
                                                            onChatAttachSlide()
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("📋 粘贴剪贴板图片") },
                                                        onClick = {
                                                            showPhoneQaAttachMenu = false
                                                            onPasteClipboardSlide()
                                                        }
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
                                                        !pendingChatImagePath.isNullOrBlank() -> "可选：补充对图片的提问，或直接点右侧「速查」…"
                                                        enableWebSearch -> "输入术语、公式或问题（按需自动联网查证）…"
                                                        else -> "输入术语、公式或追问（增量缓存模式）…"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                            keyboardActions = KeyboardActions(
                                                onSend = {
                                                    if (!recState.isAskingAi && (qaDraft.isNotBlank() || !pendingChatImagePath.isNullOrBlank())) {
                                                        onSubmitQuestion(qaDraft, false)
                                                    }
                                                }
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (recState.isAskingAi) {
                                            OutlinedButton(
                                                onClick = onStopAi,
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                                Spacer(Modifier.width(4.dp))
                                                Text("停止", color = MaterialTheme.colorScheme.error)
                                            }
                                        } else {
                                            Button(
                                                onClick = { onSubmitQuestion(qaDraft, false) },
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("速查")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (leftTabMode == 2 && liveFeedContent != null) {
                        liveFeedContent(Modifier.fillMaxSize())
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
                                Text(
                                    text = if (recState.breakSummaryUpdatedAtText.isNotBlank()) {
                                        "阶段快照于 ${recState.breakSummaryUpdatedAtText}"
                                    } else {
                                        "课间休息点击上方「课间小结(不断录)」，这里会生成上半节课背诵提纲，底层整段录音仍在持续。"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 22.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            RichNoteLazyColumn(
                                markdown = recState.breakSummaryMarkdown,
                                onTimestampClick = {
                                    Toast.makeText(context, "阶段时间戳：${formatHhMmSs(it)}（当前仍在继续录音）", Toast.LENGTH_SHORT).show()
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
        isSolid -> Color.White
        enabled && emphasized -> accentColor
        enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    val iconColor = when {
        isSolid -> Color.White
        enabled -> accentColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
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
            .clip(RoundedCornerShape(KeJiRadius.Control))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 6.dp else if (isSolid) 14.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(if (compact) 13.dp else 15.dp),
                tint = iconColor
            )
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
    recState: RecordingUiState,
    useRealtimeWs: Boolean,
    chunkSeconds: Int,
    embedded: Boolean = false,
    onQuickAskQuestion: (String) -> Unit,
    onUpdateText: (String, String) -> Unit,
    onRemove: (String) -> Unit
) {
    var tabMode by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    val anchorItems = remember(recState.liveFeed) {
        recState.liveFeed
            .filter { it.type != LiveFeedType.SPEECH }
            .asReversed()
    }
    val transcriptParagraphs = remember(recState.liveFeed) {
        recState.liveFeed
            .filter { it.type == LiveFeedType.SPEECH }
            .asReversed()
    }
    val latestQuestion = remember(recState.liveFeed) {
        recState.liveFeed.firstOrNull { it.type == LiveFeedType.QUESTION }
    }

    val anchorListState = rememberLazyListState()
    val transcriptListState = rememberLazyListState()
    val activeListState = if (tabMode == 0) anchorListState else transcriptListState
    val isNearBottom by remember(tabMode, activeListState) {
        derivedStateOf {
            val info = activeListState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true
            else (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= total - 2
        }
    }
    val hasLivePartial = recState.livePartialText.isNotBlank()
    val shownCount = if (tabMode == 0) anchorItems.size else (transcriptParagraphs.size + if (hasLivePartial) 1 else 0)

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

    LaunchedEffect(tabMode, latestAnchorId, anchorItems.size) {
        if (tabMode == 0 && anchorItems.isNotEmpty() && anchorFollowBottom) {
            anchorListState.animateScrollToItem(anchorItems.lastIndex)
        }
    }
    LaunchedEffect(tabMode, latestTranscriptId, transcriptParagraphs.size, recState.livePartialText) {
        val total = transcriptParagraphs.size + if (hasLivePartial) 1 else 0
        if (tabMode == 1 && total > 0 && transcriptFollowBottom) {
            transcriptListState.animateScrollToItem(total - 1)
        }
    }

    val liveSpansSnapshot = remember(
        recState.recordedSpans,
        recState.activeSpanWallStartMs,
        recState.activeSpanAudioStartSec,
        recState.elapsedSec,
        recState.wallNowMillis
    ) {
        if (!recState.isPaused && recState.activeSpanWallStartMs > 0L) {
            recState.recordedSpans + com.kejipad.app.model.RecordedSpan(
                wallStartMs = recState.activeSpanWallStartMs,
                wallEndMs = maxOf(recState.wallNowMillis, recState.activeSpanWallStartMs + 1000L),
                audioStartSec = recState.activeSpanAudioStartSec,
                audioEndSec = maxOf(recState.elapsedSec, recState.activeSpanAudioStartSec)
            )
        } else {
            recState.recordedSpans
        }
    }
    val chunkLabel = if (chunkSeconds % 60 == 0) "${chunkSeconds / 60} 分钟" else "${chunkSeconds} 秒"

    val liveBodyContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize().padding(if (embedded) 10.dp else 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "极速听讲 & 重点流",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (useRealtimeWs) "流式秒级出字 · 纯速记与课后纠错分离" else "每约 $chunkLabel 句尾自然整理 · 字幕向上滚动",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)) {
                    Text(
                        text = "${anchorItems.size} 重点 · ${transcriptParagraphs.size} 句",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            latestQuestion?.let { q ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF7C3AED).copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            tint = Color(0xFF7C3AED),
                            modifier = Modifier.size(15.dp).padding(top = 2.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "最新老师提问 · ${formatHhMmSs(q.timeSec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7C3AED)
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { onQuickAskQuestion(q.text) }
                                ) {
                                    Text(
                                        text = "问 DeepSeek",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = q.text,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        0 to "★ 重点与提问 (${anchorItems.size})",
                        1 to "实时字幕 (${transcriptParagraphs.size})"
                    ).forEach { (idx, label) ->
                        val active = tabMode == idx
                        Surface(
                            modifier = Modifier.weight(1f).clickable { tabMode = idx },
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                        ) {
                            Box(modifier = Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)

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
                                        imageVector = if (recState.isRecording) Icons.Default.Mic else Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    recState.isRecording && tabMode == 0 -> "正在聆听重点与提问"
                                    recState.isRecording -> if (useRealtimeWs) "流式字幕已连线" else "正在录制课堂语音"
                                    else -> "开录后实时呈现重点与字幕"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (recState.isRecording) {
                                    if (tabMode == 0) {
                                        "捕捉到老师提问、考点或手动「标重点」时，会按时间正序自动归档到这里。"
                                    } else {
                                        if (useRealtimeWs) "老师开口说话即会实时滚动出字，支持课后纠错与一键入库。"
                                        else "每约 $chunkLabel 会在句尾停顿处整理为一段课堂实录。"
                                    }
                                } else {
                                    "点击左侧「开始记录」后，老师提问、手动重点标记与实时课堂字幕将在此按时间正序滚动。"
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
                    if (tabMode == 0) {
                        LazyColumn(
                            state = anchorListState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(anchorItems, key = { it.id }) { item ->
                                val wallBadge = RecordedSpanMapper.audioOffsetToWallMillis(item.timeSec, liveSpansSnapshot)
                                    ?.let { RecordedSpanMapper.formatWallClockHHmm(it) }.orEmpty()
                                LiveFeedCardItem(
                                    item = item,
                                    wallClockBadge = wallBadge,
                                    onUpdate = onUpdateText,
                                    onDelete = onRemove
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = transcriptListState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(transcriptParagraphs, key = { _, para -> para.id }) { idx, para ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = RecordedSpanMapper.formatDualTimestamp(para.timeSec, liveSpansSnapshot),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                        )
                                        Text(
                                            text = "问AI",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { onQuickAskQuestion(para.text) }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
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
                                        shape = RoundedCornerShape(10.dp),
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
                    if (!isNearBottom) {
                        Surface(
                            onClick = {
                                scope.launch {
                                    if (tabMode == 0) {
                                        anchorFollowBottom = true
                                        if (anchorItems.isNotEmpty()) anchorListState.animateScrollToItem(anchorItems.lastIndex)
                                    } else {
                                        transcriptFollowBottom = true
                                        val total = transcriptParagraphs.size + if (hasLivePartial) 1 else 0
                                        if (total > 0) transcriptListState.animateScrollToItem(total - 1)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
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
        LiveFeedType.QUESTION -> Triple(Color(0xFF7C3AED), "❓ 老师提问", 0.10f)
        LiveFeedType.HIGHLIGHT -> Triple(WarningAmber, "★ 自动重点", 0.11f)
        LiveFeedType.MANUAL -> Triple(MaterialTheme.colorScheme.primary, "★ 手动标记", 0.09f)
        LiveFeedType.SPEECH -> Triple(MaterialTheme.colorScheme.outline, "实时速记", 0.0f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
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
                    Text(tagText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent)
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
                    modifier = Modifier.fillMaxWidth()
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
            shape = RoundedCornerShape(20.dp),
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
                                .background(Color(0xFF7C3AED).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCut,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED),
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
                                color = Color(0xFF7C3AED)
                            )
                            Text(
                                text = dialogState.statusText.ifBlank { "正在处理…" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (dialogState.cutTranscriptText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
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
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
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
                                                        color = Color(0xFF7C3AED).copy(alpha = 0.12f)
                                                    ) {
                                                        Text(
                                                            text = opt.hintTag,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color(0xFF7C3AED),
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
                            shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(12.dp),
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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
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
                            OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(10.dp)) {
                                Text("重试")
                            }
                        }
                        TextButton(onClick = onDismiss) {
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
