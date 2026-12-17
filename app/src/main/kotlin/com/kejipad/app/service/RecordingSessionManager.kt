package com.kejipad.app.service

import android.content.Context
import android.net.Uri
import com.kejipad.app.ai.AiPromptCatalog
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.storage.PeriodBoundaryAnchor
import com.kejipad.app.storage.RecordedSpanMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

enum class ManualCutPhase {
    IDLE,
    TRANSCRIBING_AUDIO,
    EXTRACTING_QUESTIONS,
    SELECTING,
    ERROR
}

data class ManualCutQuestionDialogState(
    val visible: Boolean = false,
    val phase: ManualCutPhase = ManualCutPhase.IDLE,
    val statusText: String = "",
    val cutTranscriptText: String = "",
    val usedFallbackRecentContext: Boolean = false,
    val contextNote: String = "",
    val options: List<DeepSeekAndAsrClient.ManualCutQuestionOption> = emptyList(),
    val errorMsg: String? = null
)

data class RecordingUiState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val courseId: String = "",
    val courseName: String = "课堂笔记",
    val teacher: String = "授课教师",
    val room: String = "教室",
    val scheduleDesc: String = "准备就绪 · 录音由你手动结束",
    val elapsedSec: Int = 0,
    val plannedDurationSec: Int = 5400,
    val audioLevel: Float = 0f,
    val consecutiveQuietSec: Int = 0,
    val scheduledClassEndAtMillis: Long = 0L,
    val wallNowMillis: Long = 0L,
    val currentAudioPath: String = "",
    val recordedSpans: List<RecordedSpan> = emptyList(),
    val activeSpanWallStartMs: Long = 0L,
    val activeSpanAudioStartSec: Int = 0,
    val resumeAnchors: List<PeriodBoundaryAnchor> = emptyList(),
    val scheduledBreaks: List<com.kejipad.app.model.ScheduledClassBreak> = emptyList(),
    val recordingClockZone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    val nextAutoResumeAtMillis: Long = 0L,
    val nextAutoResumeLabel: String = "",
    val autoResumeCancelledThisPause: Boolean = false,
    val bookmarks: List<BookmarkAnchor> = emptyList(),
    val attachments: List<SlideAttachment> = emptyList(),
    val analyzingSlideIds: Set<String> = emptySet(),
    val sentSlideIdsToMainChat: Set<String> = emptySet(),
    val liveFeed: List<LiveFeedItem> = emptyList(),
    val livePartialText: String = "",
    val livePartialSec: Int = 0,
    val liveTranscriptActive: Boolean = true,
    val liveStatusHint: String = "实时字幕已就绪",
    val breakSummaryMarkdown: String = "",
    val breakSummaryUpdatedAtText: String = "",
    val isGeneratingBreakSummary: Boolean = false,
    val floatingCaptionActive: Boolean = false,
    val qaHistory: List<InClassQaEntry> = emptyList(),
    val archivedQaSessionCount: Int = 0,
    val archivedQaTurnIds: Set<String> = emptySet(),
    val sentSpeechIdsToMainChat: Set<String> = emptySet(),
    val sessionNoteId: String = "",
    val isAskingAi: Boolean = false,
    val floatingAiVisible: Boolean = false,
    val floatingAiStatus: String = "",
    val floatingAiAnswer: String = "",
    val isFloatingAiStreaming: Boolean = false,
    val manualCutDialog: ManualCutQuestionDialogState = ManualCutQuestionDialogState(),
    val pipelineStatus: String? = null,
    val pipelineProgress: Float = 0f,
    val lastError: String? = null,
    val lecturePromptSnapshot: com.kejipad.app.model.LecturePromptSnapshot? = null
)

object RecordingSessionManager {
    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    private val aiScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mainAskJob: Job? = null
    private var floatingAskJob: Job? = null
    private var manualCutJob: Job? = null
    @Volatile
    private var manualCutSeq: Long = 0L
    @Volatile
    private var cachedAppContext: Context? = null
    @Volatile
    private var lastMeterPushMs: Long = 0L
    @Volatile
    private var peakInMeterWindow: Int = 0
    private val slideVisionJobs = ConcurrentHashMap<String, Job>()
    private val archivedChatSourcePaths = ConcurrentHashMap<String, String>()

    fun beginSession(
        courseId: String,
        courseName: String,
        teacher: String,
        room: String,
        scheduleDesc: String,
        plannedDurationSec: Int,
        audioPath: String,
        liveEnabled: Boolean,
        liveHint: String,
        scheduledClassEndAtMillis: Long = 0L,
        nowMillis: Long = System.currentTimeMillis(),
        resumeAnchors: List<PeriodBoundaryAnchor> = emptyList(),
        scheduledBreaks: List<com.kejipad.app.model.ScheduledClassBreak> = emptyList(),
        recordingClockZone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
        lecturePromptSnapshot: com.kejipad.app.model.LecturePromptSnapshot? = null
    ) {
        mainAskJob?.cancel()
        floatingAskJob?.cancel()
        manualCutJob?.cancel()
        manualCutSeq++
        slideVisionJobs.values.forEach { it.cancel() }
        slideVisionJobs.clear()
        archivedChatSourcePaths.clear()
        _state.update { cur ->
            RecordingUiState(
                isRecording = true,
                isPaused = false,
                courseId = courseId,
                courseName = courseName,
                teacher = teacher,
                room = room,
                scheduleDesc = scheduleDesc,
                elapsedSec = 0,
                plannedDurationSec = plannedDurationSec,
                scheduledClassEndAtMillis = scheduledClassEndAtMillis,
                wallNowMillis = nowMillis,
                currentAudioPath = audioPath,
                recordedSpans = emptyList(),
                activeSpanWallStartMs = nowMillis,
                activeSpanAudioStartSec = 0,
                resumeAnchors = resumeAnchors,
                scheduledBreaks = scheduledBreaks,
                recordingClockZone = recordingClockZone,
                lecturePromptSnapshot = lecturePromptSnapshot,
                nextAutoResumeAtMillis = 0L,
                nextAutoResumeLabel = "",
                autoResumeCancelledThisPause = false,
                bookmarks = emptyList(),
                attachments = emptyList(),
                analyzingSlideIds = emptySet(),
                sentSlideIdsToMainChat = emptySet(),
                liveFeed = emptyList(),
                livePartialText = "",
                livePartialSec = 0,
                liveTranscriptActive = liveEnabled,
                liveStatusHint = liveHint,
                breakSummaryMarkdown = "",
                breakSummaryUpdatedAtText = "",
                isGeneratingBreakSummary = false,
                floatingCaptionActive = cur.floatingCaptionActive,
                qaHistory = emptyList(),
                archivedQaSessionCount = 0,
                archivedQaTurnIds = emptySet(),
                sentSpeechIdsToMainChat = emptySet(),
                sessionNoteId = "n_${UUID.randomUUID().toString().take(8)}",
                isAskingAi = false,
                floatingAiVisible = false,
                floatingAiStatus = "",
                floatingAiAnswer = "",
                isFloatingAiStreaming = false,
                pipelineStatus = null,
                pipelineProgress = 0f,
                lastError = null
            )
        }
    }

    fun setPaused(
        paused: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        autoResumeBreakEnabled: Boolean = AppRepository.settings.value.autoResumeBreakEnabled
    ) {
        _state.update { cur ->
            if (!cur.isRecording || cur.isPaused == paused) return@update cur
            if (paused) {
                val sealedSpans = if (cur.activeSpanWallStartMs > 0L) {
                    cur.recordedSpans + RecordedSpan(
                        wallStartMs = cur.activeSpanWallStartMs,
                        wallEndMs = maxOf(nowMillis, cur.activeSpanWallStartMs + 1000L),
                        audioStartSec = cur.activeSpanAudioStartSec,
                        audioEndSec = maxOf(cur.elapsedSec, cur.activeSpanAudioStartSec)
                    )
                } else {
                    cur.recordedSpans
                }
                val upcomingAnchor = if (autoResumeBreakEnabled) {
                    cur.resumeAnchors.firstOrNull { (it.startWallMillis - 60_000L) > nowMillis + 5_000L }
                } else {
                    null
                }
                val resumeAtMillis = upcomingAnchor?.let { it.startWallMillis - 60_000L } ?: 0L
                val resumeLabel = upcomingAnchor?.let {
                    "${it.periodLabel} 铃前 ${RecordedSpanMapper.formatWallClockHHmm(resumeAtMillis)}"
                }.orEmpty()
                cur.copy(
                    isPaused = true,
                    wallNowMillis = nowMillis,
                    audioLevel = 0f,
                    consecutiveQuietSec = 0,
                    recordedSpans = sealedSpans,
                    activeSpanWallStartMs = 0L,
                    nextAutoResumeAtMillis = resumeAtMillis,
                    nextAutoResumeLabel = resumeLabel,
                    autoResumeCancelledThisPause = false
                )
            } else {
                cur.copy(
                    isPaused = false,
                    wallNowMillis = nowMillis,
                    activeSpanWallStartMs = nowMillis,
                    activeSpanAudioStartSec = cur.elapsedSec,
                    nextAutoResumeAtMillis = 0L,
                    nextAutoResumeLabel = "",
                    autoResumeCancelledThisPause = false
                )
            }
        }
    }

    fun cancelAutoResumeForCurrentPause() {
        _state.update { cur ->
            if (!cur.isPaused) return@update cur
            cur.copy(
                nextAutoResumeAtMillis = 0L,
                nextAutoResumeLabel = "",
                autoResumeCancelledThisPause = true
            )
        }
    }

    fun finalizeSpansSnapshot(nowMillis: Long = System.currentTimeMillis()): List<RecordedSpan> {
        val cur = _state.value
        val out = cur.recordedSpans.toMutableList()
        if (!cur.isPaused && cur.activeSpanWallStartMs > 0L) {
            out.add(
                RecordedSpan(
                    wallStartMs = cur.activeSpanWallStartMs,
                    wallEndMs = maxOf(nowMillis, cur.activeSpanWallStartMs + 1000L),
                    audioStartSec = cur.activeSpanAudioStartSec,
                    audioEndSec = maxOf(cur.elapsedSec, cur.activeSpanAudioStartSec)
                )
            )
        }
        return out.sortedBy { it.audioStartSec }
    }

    fun setLiveTranscriptActive(enabled: Boolean, hint: String) {
        _state.update { it.copy(liveTranscriptActive = enabled, liveStatusHint = hint) }
    }

    fun setLiveStatusHint(hint: String) {
        _state.update { it.copy(liveStatusHint = hint) }
    }

    fun tickSecond(nowMillis: Long = System.currentTimeMillis()) {
        _state.update { cur ->
            val nextQuietSec = if (!cur.isPaused && cur.audioLevel < 0.03f) {
                cur.consecutiveQuietSec + 1
            } else {
                0
            }
            cur.copy(
                elapsedSec = cur.elapsedSec + 1,
                wallNowMillis = nowMillis,
                consecutiveQuietSec = nextQuietSec
            )
        }
    }

    fun normalizePcmPeakToLevel(peakAbs: Int): Float {
        if (peakAbs <= 80) return 0f
        val linear = ((peakAbs - 80) / 14_000f).coerceIn(0f, 1f)
        return kotlin.math.sqrt(linear.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun reportPcmPeak(peakAbs: Int, nowMillis: Long = System.currentTimeMillis()) {
        if (peakAbs > peakInMeterWindow) {
            peakInMeterWindow = peakAbs
        }
        if (nowMillis - lastMeterPushMs < 100L) return
        val level = normalizePcmPeakToLevel(peakInMeterWindow)
        lastMeterPushMs = nowMillis
        peakInMeterWindow = 0
        _state.update { cur ->
            if (!cur.isRecording || cur.isPaused) cur
            else cur.copy(
                audioLevel = level,
                consecutiveQuietSec = if (level >= 0.03f) 0 else cur.consecutiveQuietSec
            )
        }
    }

    fun tickWallClock(nowMillis: Long = System.currentTimeMillis()) {
        _state.update { it.copy(wallNowMillis = nowMillis) }
    }

    fun computeRemainingSeconds(st: RecordingUiState = _state.value): Int {
        if (st.scheduledClassEndAtMillis > 0L && st.wallNowMillis > 0L) {
            return ((st.scheduledClassEndAtMillis - st.wallNowMillis) / 1000L).toInt().coerceAtLeast(0)
        }
        return (st.plannedDurationSec - st.elapsedSec).coerceAtLeast(0)
    }

    fun updateLivePartial(timeSec: Int, text: String) {
        _state.update { cur ->
            cur.copy(livePartialSec = timeSec, livePartialText = text.trim())
        }
    }

    fun setBreakSummaryLoading(loading: Boolean) {
        _state.update { it.copy(isGeneratingBreakSummary = loading) }
    }

    fun setBreakSummaryResult(markdown: String, updatedAtText: String) {
        _state.update {
            it.copy(
                breakSummaryMarkdown = markdown,
                breakSummaryUpdatedAtText = updatedAtText,
                isGeneratingBreakSummary = false
            )
        }
    }

    fun setFloatingCaptionActive(active: Boolean) {
        _state.update { it.copy(floatingCaptionActive = active) }
    }

    fun addSlideAttachment(
        imagePath: String,
        caption: String = "",
        wallTakenMillis: Long = System.currentTimeMillis(),
        timeSourceTag: String = "随堂抓拍",
        autoAnalyzeVision: Boolean = true,
        timeOverride: Int? = null
    ): String {
        val nowLabel = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA)
            .format(java.util.Date(if (wallTakenMillis > 0L) wallTakenMillis else System.currentTimeMillis()))
        val newId = "att_${UUID.randomUUID().toString().take(8)}"
        _state.update { cur ->
            val sec = timeOverride ?: cur.elapsedSec
            val att = SlideAttachment(
                id = newId,
                timeSec = sec,
                imagePath = imagePath,
                caption = caption.trim().ifBlank { "课堂课件/板书" },
                createdAtText = nowLabel,
                wallTakenMillis = wallTakenMillis,
                capturedDuringPause = cur.isPaused,
                timeSourceTag = timeSourceTag
            )
            cur.copy(
                attachments = cur.attachments + att,
                bookmarks = listOf(BookmarkAnchor(sec, "🖼️ ${att.caption}")) + cur.bookmarks
            )
        }
        if (autoAnalyzeVision && AppRepository.settings.value.deepseekApiKey.isNotBlank()) {
            analyzeSlideAttachmentAsync(newId)
        }
        return newId
    }

    /**
     * 统一异步接收来自相册、拍照、跨应用拖拽、系统分享（ACTION_SEND）或剪贴板粘贴的课件图片 URI，
     * 在 IO 线程拷贝压缩完毕后再释放临时 URI/DragAndDrop 权限，确保绝不触发跨应用授权过期异常。
     */
    fun ingestExternalSlideUris(
        context: Context,
        uris: List<Uri>,
        defaultSourceTag: String,
        targetSession: RecordingUiState? = null,
        phoneTime: Long = 0L,
        onFinallyReleasePermissions: () -> Unit = {},
        onCompleted: (savedCount: Int, lastAnchorSec: Int, errorMsg: String?) -> Unit = { _, _, _ -> }
    ) {
        if (uris.isEmpty()) {
            runCatching { onFinallyReleasePermissions() }
            onCompleted(0, 0, "未检测到可导入的图片")
            return
        }
        val curSnap = targetSession ?: _state.value
        if (!curSnap.isRecording) {
            runCatching { onFinallyReleasePermissions() }
            onCompleted(0, 0, "请先开始录音再导入课堂图片")
            return
        }

        val appCtx = context.applicationContext
        cachedAppContext = appCtx
        val semesterName = AppRepository.activeSemester.value.name
        val courseName = curSnap.courseName.ifBlank { "课堂笔记" }

        aiScope.launch {
            var savedCount = 0
            var lastSec = curSnap.elapsedSec
            var firstErr: String? = null
            try {
                uris.forEach { uri ->
                    val res = CourseStorageManager.saveAttachmentImageAndMeta(
                        context = appCtx,
                        sourceUri = uri,
                        semesterName = semesterName,
                        courseName = courseName
                    )
                    res.onSuccess { saved ->
                        val curState = _state.value
                        val taken = saved.wallTakenMillis.takeIf { it > 0L } ?: phoneTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                        if (targetSession != null && (!curState.isRecording || curState.sessionNoteId != curSnap.sessionNoteId)) {
                            val original = AppRepository.findNoteById(curSnap.sessionNoteId)
                            if (original == null) {
                                firstErr = "原课堂暂未归档，图片已存入文件库"
                                return@onSuccess
                            }
                            lastSec = com.kejipad.app.storage.RecordedSpanMapper.wallMillisToAudioOffset(taken,original.recordedSpans,original.durationSec)?.audioTimeSec ?: original.durationSec
                            val slide = SlideAttachment("phone_" + uri.lastPathSegment, lastSec, saved.file.absolutePath,
                                caption = "手机拍照", wallTakenMillis = taken, timeSourceTag = defaultSourceTag)
                            AppRepository.updateNoteAcrossSemesters(appCtx,original.copy(attachments = (original.attachments + slide).distinctBy { it.id }))
                            savedCount++
                            return@onSuccess
                        }
                        lastSec = if (targetSession != null) com.kejipad.app.storage.RecordedSpanMapper.wallMillisToAudioOffset(
                            taken,finalizeSpansSnapshot(),curState.elapsedSec)?.audioTimeSec ?: curState.elapsedSec else curState.elapsedSec
                        addSlideAttachment(
                            timeOverride = lastSec,
                            imagePath = saved.file.absolutePath,
                            caption = "课堂课件图 ${curState.attachments.size + 1}",
                            wallTakenMillis = taken,
                            timeSourceTag = saved.timeSourceTag.ifBlank { defaultSourceTag },
                            autoAnalyzeVision = true
                        )
                        savedCount++
                        cleanupTransientCaptureUri(appCtx, uri)
                    }.onFailure { err ->
                        cleanupTransientCaptureUri(appCtx, uri)
                        if (firstErr == null) {
                            firstErr = err.message ?: "读取图片失败"
                        }
                    }
                }
            } finally {
                runCatching { onFinallyReleasePermissions() }
            }

            withContext(Dispatchers.Main) {
                onCompleted(savedCount, lastSec, firstErr)
            }
        }
    }

    fun analyzeSlideAttachmentAsync(attId: String): Job? {
        val st = _state.value
        val att = st.attachments.find { it.id == attId } ?: return null
        if (att.visionAnalysis.isNotBlank()) return null
        slideVisionJobs[attId]?.takeIf { it.isActive }?.let { return it }

        val job = aiScope.launch {
            runSlideVisionAnalysisInternal(attId)
        }
        slideVisionJobs[attId] = job
        return job
    }

    private suspend fun runSlideVisionAnalysisInternal(attId: String) {
        val st = _state.value
        val att = st.attachments.find { it.id == attId } ?: return
        val settings = AppRepository.settings.value
        if (settings.deepseekApiKey.isBlank()) return

        _state.update { cur ->
            cur.copy(analyzingSlideIds = cur.analyzingSlideIds + attId)
        }
        try {
            val keywords = AppRepository.courses.value
                .find { it.id == st.courseId || it.name == st.courseName }
                ?.keywords.orEmpty()
            val surrounding = buildString {
                val nearLines = st.liveFeed
                    .filter { it.type == LiveFeedType.SPEECH && abs(it.timeSec - att.timeSec) <= 60 }
                    .sortedBy { it.timeSec }
                    .joinToString("\n") { "[${RecordedSpanMapper.formatAudioSec(it.timeSec)}] ${it.text}" }
                if (nearLines.isNotBlank()) append(nearLines)
                if (st.livePartialText.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(st.livePartialText)
                }
            }
            val refDay = st.recordedSpans.firstOrNull()?.wallStartMs ?: st.activeSpanWallStartMs.takeIf { it > 0L }
            val res = DeepSeekAndAsrClient.analyzeSlideImageWithVision(
                imageFile = File(att.imagePath),
                courseName = st.courseName,
                keywords = keywords,
                surroundingTranscript = surrounding,
                referenceDayMillis = refDay,
                needWatermarkTime = att.wallTakenMillis <= 0L,
                settings = settings
            )
            res.onSuccess { vr ->
                _state.update { cur ->
                    val target = cur.attachments.find { it.id == attId } ?: return@update cur
                    val oldCaption = target.caption
                    val isGeneric = oldCaption.isBlank() ||
                        oldCaption.startsWith("课堂课件图") ||
                        oldCaption.startsWith("课件/板书")
                    val nextCaption = if (isGeneric && vr.captionSuggestion.isNotBlank()) {
                        vr.captionSuggestion
                    } else {
                        oldCaption
                    }
                    val updatedAtt = target.copy(
                        caption = nextCaption,
                        visionAnalysis = vr.markdown,
                        wallTakenMillis = if (target.wallTakenMillis <= 0L && vr.watermarkWallMillis != null) {
                            vr.watermarkWallMillis
                        } else {
                            target.wallTakenMillis
                        },
                        timeSourceTag = if (target.wallTakenMillis <= 0L && vr.watermarkWallMillis != null) {
                            "相机水印"
                        } else {
                            target.timeSourceTag
                        }
                    )
                    val updatedBookmarks = if (nextCaption != oldCaption) {
                        cur.bookmarks.map { b ->
                            if (b.timeSec == target.timeSec && b.label == "🖼️ $oldCaption") {
                                b.copy(label = "🖼️ $nextCaption")
                            } else {
                                b
                            }
                        }
                    } else {
                        cur.bookmarks
                    }
                    cur.copy(
                        attachments = cur.attachments.map { if (it.id == attId) updatedAtt else it },
                        bookmarks = updatedBookmarks
                    )
                }
                val noteId = _state.value.sessionNoteId.trim()
                val appCtx = cachedAppContext
                if (noteId.isNotBlank() && appCtx != null) {
                    val existing = AppRepository.findNoteById(noteId)
                    val latestAtt = _state.value.attachments.find { it.id == attId }
                    if (existing != null && latestAtt != null) {
                        val nextAtts = if (existing.attachments.any { it.id == attId }) {
                            existing.attachments.map { if (it.id == attId) latestAtt else it }
                        } else {
                            existing.attachments + latestAtt
                        }
                        AppRepository.updateNoteAcrossSemesters(appCtx, existing.copy(attachments = nextAtts))
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _state.update { cur ->
                    val target = cur.attachments.find { it.id == attId }
                    val sec = target?.timeSec ?: cur.elapsedSec
                    val label = target?.caption?.ifBlank { "课件图" } ?: "课件图"
                    val notice = LiveFeedItem(
                        id = "vision_err_${UUID.randomUUID().toString().take(8)}",
                        timeSec = sec,
                        text = "⚠️ $label AI 识图失败：${err.message?.take(120) ?: "请求超时或接口异常"}（可在笔记页点击图右上角图标重试）",
                        type = LiveFeedType.HIGHLIGHT
                    )
                    cur.copy(liveFeed = listOf(notice) + cur.liveFeed)
                }
            }
        } finally {
            slideVisionJobs.remove(attId)
            _state.update { cur ->
                cur.copy(analyzingSlideIds = cur.analyzingSlideIds - attId)
            }
        }
    }

    private fun cleanupTransientCaptureUri(context: Context, uri: Uri) {
        runCatching {
            if (uri.scheme == "file") {
                val p = uri.path ?: return@runCatching
                val f = File(p)
                val cacheRoot = context.cacheDir.absolutePath
                if (f.absolutePath.startsWith(cacheRoot) &&
                    (p.contains("remote_captures") || p.contains("camera_captures"))
                ) {
                    f.delete()
                }
            }
        }
    }

    fun updateSlideCaption(id: String, newCaption: String) {
        val clean = newCaption.trim()
        _state.update { cur ->
            cur.copy(
                attachments = cur.attachments.map {
                    if (it.id == id) it.copy(caption = clean.ifBlank { "课堂课件/板书" }) else it
                }
            )
        }
    }

    fun buildLiveSpansSnapshot(st: RecordingUiState = _state.value): List<RecordedSpan> {
        val out = st.recordedSpans.toMutableList()
        if (!st.isPaused && st.activeSpanWallStartMs > 0L) {
            out.add(
                RecordedSpan(
                    wallStartMs = st.activeSpanWallStartMs,
                    wallEndMs = maxOf(st.wallNowMillis, st.activeSpanWallStartMs + 1000L),
                    audioStartSec = st.activeSpanAudioStartSec,
                    audioEndSec = maxOf(st.elapsedSec, st.activeSpanAudioStartSec)
                )
            )
        }
        return out.sortedBy { it.audioStartSec }
    }

    fun removeSlideAttachment(id: String) {
        slideVisionJobs.remove(id)?.cancel()
        _state.update { cur ->
            cur.copy(
                attachments = cur.attachments.filterNot { it.id == id },
                analyzingSlideIds = cur.analyzingSlideIds - id,
                sentSlideIdsToMainChat = cur.sentSlideIdsToMainChat - id
            )
        }
    }

    /**
     * 一次原子写入实时段落 + 精准提炼出的提问/考点锚点，并对 20 秒内连续断句的同类提问做“智能合并升级”，
     * 彻底避免“有没有同学可以回答一下上节课？”这种纯点名垫话占坑后，把后面真正的问题锁死丢弃。
     */
    fun pushLiveChunkResult(
        chunkStartSec: Int,
        paragraphText: String,
        keyAnchors: List<ExtractedKeyAnchor>
    ) {
        val cleanPara = paragraphText.trim()
        if (cleanPara.isBlank() && keyAnchors.isEmpty()) return
        _state.update { cur ->
            var workingFeed = cur.liveFeed
            val workingBookmarks = cur.bookmarks

            if (cleanPara.isNotBlank()) {
                val speechItem = LiveFeedItem(
                    id = "lf_${UUID.randomUUID().toString().take(8)}",
                    timeSec = chunkStartSec,
                    text = cleanPara,
                    type = LiveFeedType.SPEECH
                )
                val firstSpeech = workingFeed.firstOrNull { it.type == LiveFeedType.SPEECH }
                workingFeed = if (firstSpeech != null && chunkStartSec < firstSpeech.timeSec) {
                    // 若手动截断插队比前序异步分片更早回写，按 timeSec 降序放回正确时间位置
                    val insertIdx = workingFeed.indexOfFirst {
                        it.type == LiveFeedType.SPEECH && it.timeSec <= chunkStartSec
                    }
                    if (insertIdx < 0) {
                        workingFeed + speechItem
                    } else {
                        workingFeed.toMutableList().apply { add(insertIdx, speechItem) }
                    }
                } else {
                    listOf(speechItem) + workingFeed
                }
            }

            cur.copy(
                liveFeed = workingFeed,
                bookmarks = workingBookmarks,
                livePartialText = ""
            )
        }
    }

    fun pushLiveTranscript(timeSec: Int, text: String, type: LiveFeedType) {
        val clean = text.trim()
        if (clean.isBlank() || type == LiveFeedType.HIGHLIGHT || type == LiveFeedType.QUESTION) return
        val item = LiveFeedItem(
            id = "lf_${UUID.randomUUID().toString().take(8)}",
            timeSec = timeSec,
            text = clean,
            type = type
        )
        _state.update { cur ->
            val nextBookmarks = cur.bookmarks
            cur.copy(
                liveFeed = listOf(item) + cur.liveFeed,
                bookmarks = nextBookmarks
            )
        }
    }

    fun addBookmark(noteLabel: String = "★ 手动标记重点") {
        addManualBookmarkAndReturnFeedId(noteLabel)
    }

    fun addManualBookmarkAndReturnFeedId(noteLabel: String = "★ 手动标记重点"): String {
        val feedId = "lf_${UUID.randomUUID().toString().take(8)}"
        _state.update { cur ->
            val anchor = BookmarkAnchor(timeSec = cur.elapsedSec, label = noteLabel)
            val liveItem = LiveFeedItem(
                id = feedId,
                timeSec = cur.elapsedSec,
                text = noteLabel,
                type = LiveFeedType.MANUAL
            )
            cur.copy(
                bookmarks = listOf(anchor) + cur.bookmarks,
                liveFeed = listOf(liveItem) + cur.liveFeed
            )
        }
        return feedId
    }

    fun updateManualBookmarkMemo(feedItemId: String, newMemo: String): Boolean {
        val clean = newMemo.trim()
        if (clean.isBlank()) return false
        val formatted = if (clean.startsWith("★")) clean else "★ $clean"
        var updated = false
        _state.update { cur ->
            val targetItem = cur.liveFeed.firstOrNull { it.id == feedItemId && it.type == LiveFeedType.MANUAL }
                ?: return@update cur
            updated = true
            val oldLabel = targetItem.text
            var bookmarkReplaced = false
            val nextBookmarks = cur.bookmarks.map { bm ->
                if (!bookmarkReplaced && bm.timeSec == targetItem.timeSec && bm.label == oldLabel) {
                    bookmarkReplaced = true
                    bm.copy(label = formatted)
                } else {
                    bm
                }
            }
            cur.copy(
                liveFeed = cur.liveFeed.map { if (it.id == feedItemId) it.copy(text = formatted) else it },
                bookmarks = nextBookmarks
            )
        }
        return updated
    }

    fun addBookmarkAt(timeSec: Int, noteLabel: String): Boolean {
        val clean = noteLabel.trim().ifBlank { "★ 手动标记重点" }
        var inserted = false
        _state.update { cur ->
            val exists = cur.bookmarks.any {
                kotlin.math.abs(it.timeSec - timeSec) <= 2 && it.label == clean
            }
            if (exists) {
                cur
            } else {
                inserted = true
                val anchor = BookmarkAnchor(timeSec = timeSec.coerceAtLeast(0), label = clean)
                val liveItem = LiveFeedItem(
                    id = "lf_${UUID.randomUUID().toString().take(8)}",
                    timeSec = timeSec.coerceAtLeast(0),
                    text = clean,
                    type = LiveFeedType.MANUAL
                )
                cur.copy(
                    bookmarks = listOf(anchor) + cur.bookmarks,
                    liveFeed = listOf(liveItem) + cur.liveFeed
                )
            }
        }
        return inserted
    }

    fun updateBookmarkLabel(index: Int, newLabel: String) {
        _state.update { cur ->
            val mutable = cur.bookmarks.toMutableList()
            if (index in mutable.indices) {
                mutable[index] = mutable[index].copy(label = newLabel)
            }
            cur.copy(bookmarks = mutable)
        }
    }

    fun removeBookmark(index: Int) {
        _state.update { cur ->
            val mutable = cur.bookmarks.toMutableList()
            if (index in mutable.indices) mutable.removeAt(index)
            cur.copy(bookmarks = mutable)
        }
    }

    fun removeLiveFeedItem(id: String) {
        _state.update { cur ->
            val target = cur.liveFeed.firstOrNull { it.id == id } ?: return@update cur
            val marks = if (target.type == LiveFeedType.MANUAL)
                cur.bookmarks - BookmarkAnchor(target.timeSec, target.text) else cur.bookmarks
            cur.copy(liveFeed = cur.liveFeed.filterNot { it.id == id }, bookmarks = marks)
        }
    }

    fun updateLiveFeedText(id: String, newText: String) {
        if (updateManualBookmarkMemo(id, newText)) return
        _state.update { cur ->
            cur.copy(liveFeed = cur.liveFeed.map { if (it.id == id) it.copy(text = newText) else it })
        }
    }

    fun markRecordingStopped() {
        peakInMeterWindow = 0
        lastMeterPushMs = 0L
        _state.update {
            it.copy(
                isRecording = false,
                isPaused = false,
                audioLevel = 0f,
                consecutiveQuietSec = 0
            )
        }
    }

    fun updatePipeline(status: String?, progress: Float) {
        _state.update { it.copy(pipelineStatus = status, pipelineProgress = progress) }
    }

    fun setError(msg: String?) {
        _state.update { it.copy(lastError = msg, isRecording = false, isPaused = false) }
    }

    // ==================== 随堂 DeepSeek V4.1-Flash 速查与悬浮窗速答 ====================

    /**
     * 充分利用 DeepSeek-V4.1-Flash 的 1M 上下文与前缀缓存能力：
     * 按时间正序固化已结束段落并用分钟级紧凑时间戳压缩（省约 15%~20% Token 且保护已讲前半段前缀稳定命中缓存）。
     */
    internal fun scheduledBreakAudioRanges(state: RecordingUiState) =
        com.kejipad.app.storage.ScheduledBreakContext.audioRanges(state.scheduledBreaks, buildLiveSpansSnapshot(state))

    fun buildLectureContextForAi(maxSentences: Int = 1200, maxChars: Int = 90_000): String {
        val st = _state.value
        val finalizedSegments = st.liveFeed
            .filter { it.type == LiveFeedType.SPEECH }
            .take(maxSentences)
            .reversed()
            .map { TranscriptSegment(it.timeSec, it.text) }
        val allSegments = if (st.livePartialText.isNotBlank()) {
            finalizedSegments + TranscriptSegment(st.livePartialSec, st.livePartialText)
        } else {
            finalizedSegments
        }
        return DeepSeekAndAsrClient.formatTranscriptCompactForLlm(
            allSegments, maxChars = maxChars, breakRanges = scheduledBreakAudioRanges(st)
        )
    }

    internal data class IncrementalLiveTurn(
        val wireUserPrompt: String,
        val newlyIncludedSpeechIds: Set<String>,
        val hasSpeechContext: Boolean,
        val newlyIncludedSlideIds: Set<String> = emptySet(),
        val hasSlideContext: Boolean = false
    )

    /**
     * 课堂实时陪学「Append-Only 增量追加流」构造器：
     * 只把上次提问后新增的已定稿语音实录与已解析课件图文打包进当前 user 消息，绝不修改 messages[0] 或任何旧轮次内容，
     * 从而让整堂课从头到尾每一分钟实录、课件图要点和历史问答后续全部复用 Prefix Cache。
     */
    internal fun buildIncrementalLiveUserTurn(
        liveFeed: List<LiveFeedItem>,
        alreadySentSpeechIds: Set<String>,
        livePartialText: String,
        cleanQuestion: String,
        isQuickTeacherQuestion: Boolean,
        includeContext: Boolean,
        maxDeltaChars: Int = 60_000,
        attachments: List<SlideAttachment> = emptyList(),
        alreadySentSlideIds: Set<String> = emptySet(),
        liveSpans: List<RecordedSpan> = emptyList(),
        quotedExcerpt: String? = null,
        breakRanges: List<com.kejipad.app.storage.BreakAudioRange> = emptyList(),
        partialInScheduledBreak: Boolean = false
    ): IncrementalLiveTurn {
        val effectiveIncludeContext = includeContext || isQuickTeacherQuestion
        val cleanQuote = quotedExcerpt?.trim().orEmpty()
        if (!effectiveIncludeContext && cleanQuote.isBlank()) {
            return IncrementalLiveTurn(cleanQuestion, emptySet(), false)
        }
        val deltaItems = if (effectiveIncludeContext) {
            liveFeed
                .filter { it.type == LiveFeedType.SPEECH && it.id !in alreadySentSpeechIds }
                .reversed()
        } else emptyList()
        val deltaSegments = deltaItems.map { TranscriptSegment(it.timeSec, it.text) }
        val deltaCompact = if (deltaSegments.isNotEmpty()) {
            DeepSeekAndAsrClient.formatTranscriptCompactForLlm(
                deltaSegments, maxChars = maxDeltaChars, breakRanges = breakRanges
            )
        } else ""
        val deltaSlides = if (effectiveIncludeContext) {
            attachments.filter {
                it.visionAnalysis.isNotBlank() && it.id !in alreadySentSlideIds
            }
        } else emptyList()
        val isRecencyQuery = listOf(
            "正在", "现在", "刚才", "刚刚", "目前", "这会儿", "当前", "讲到哪", "刚刚讲", "最后讲"
        ).any { cleanQuestion.contains(it) }
        val cleanPartial = if (isQuickTeacherQuestion || isRecencyQuery) livePartialText.trim() else ""
        val hasCtx = effectiveIncludeContext && (
            deltaCompact.isNotBlank() ||
                alreadySentSpeechIds.isNotEmpty() ||
                cleanPartial.isNotBlank() ||
                deltaSlides.isNotEmpty() ||
                alreadySentSlideIds.isNotEmpty()
            )

        val wirePrompt = buildString {
            if (deltaCompact.isNotBlank()) {
                val header = if (alreadySentSpeechIds.isEmpty()) {
                    "【本节课实录（截至当前）】"
                } else {
                    "【新增课堂实录（承接上文）】"
                }
                append(header).append("\n")
                append(deltaCompact).append("\n\n")
            }
            if (deltaSlides.isNotEmpty()) {
                deltaSlides.forEach { slide ->
                    val timeLabel = RecordedSpanMapper.formatDualTimestamp(slide.timeSec, liveSpans)
                    append("【新增课件/板书图像解析（[$timeLabel] ${slide.caption}）】\n")
                    append(slide.visionAnalysis.trim().take(3500)).append("\n\n")
                }
            }
            if (cleanPartial.isNotBlank()) {
                append("【实时尾句】")
                if (partialInScheduledBreak) append(com.kejipad.app.storage.SCHEDULED_BREAK_CUE).append(' ')
                append(cleanPartial).append("\n\n")
            }
            if (cleanQuote.isNotBlank()) {
                append("【用户本次划选引用的 AI 回复句（请紧扣它解答/延伸）】\n")
                append(AiPromptCatalog.wrapDataBlock(AiPromptCatalog.TAG_QUOTED_REPLY, cleanQuote)).append("\n\n")
            }
            append(cleanQuestion)
            if (isQuickTeacherQuestion && hasCtx) {
                append("\n（提示：请优先结合上方及前文课堂语音实录与课件解析，自动忽略‘有没有同学回答一下上节课’等点名垫话，直接识别并解答老师抛出的实质专业问题。）")
            } else if (isRecencyQuery && hasCtx) {
                append("\n（时效权重提示：优先查最近 1~3 分钟及【实时尾句】；若只有闲聊，回到最近明确的教学内容，不从头总结。）")
            }
        }
        return IncrementalLiveTurn(
            wireUserPrompt = wirePrompt,
            newlyIncludedSpeechIds = deltaItems.map { it.id }.toSet(),
            hasSpeechContext = hasCtx,
            newlyIncludedSlideIds = deltaSlides.map { it.id }.toSet(),
            hasSlideContext = deltaSlides.isNotEmpty() || alreadySentSlideIds.isNotEmpty()
        )
    }

    fun clearQaHistory() {
        mainAskJob?.cancel()
        _state.update {
            it.copy(
                qaHistory = emptyList(),
                sentSpeechIdsToMainChat = emptySet(),
                sentSlideIdsToMainChat = emptySet(),
                isAskingAi = false
            )
        }
    }

    /**
     * 课中随时手动将当前问答组保存为本节课的独立陪学记录，并持久化到知识库（不中断录音、停录后自动合并进同一笔记）。
     * @return 保存的条目数；0 表示当前没有已完成且未归档的回答。
     */
    fun archiveCurrentQaSessionToNote(
        context: Context,
        semesterId: String,
        currentWeek: Int
    ): Int {
        val st = _state.value
        val allValidTurns = st.qaHistory.filter {
            !it.isStreaming &&
                it.answerMarkdown.isNotBlank() &&
                it.errorMsg == null
        }
        val newlyAddedCount = allValidTurns.count { it.id !in st.archivedQaTurnIds }
        if (allValidTurns.isEmpty() || newlyAddedCount == 0) return 0

        val noteId = st.sessionNoteId.ifBlank {
            "n_${UUID.randomUUID().toString().take(8)}".also { generated ->
                _state.update { it.copy(sessionNoteId = generated) }
            }
        }
        val mainSessId = "sess_inclass_$noteId"
        val titleSample = allValidTurns.first().question.trim().take(20).ifBlank { "随堂 AI 陪学" }
        val timeLabel = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date())
        val mainSession = AiStudySession(
            id = mainSessId,
            title = "课中完整对话：$titleSample",
            createdAtText = timeLabel,
            turns = allValidTurns.map { it.copy(savedInRecorder = true) }
        )

        val existingNote = AppRepository.findNoteById(noteId)
        val spansSnap = finalizeSpansSnapshot()
        val targetNote = if (existingNote != null) {
            val replaced = if (existingNote.aiStudySessions.any { it.id == mainSessId }) {
                existingNote.aiStudySessions.map { if (it.id == mainSessId) mainSession else it }
            } else {
                existingNote.aiStudySessions + mainSession
            }
            existingNote.copy(
                aiStudySessions = replaced,
                attachments = (existingNote.attachments + st.attachments).distinctBy { it.id },
                recordedSpans = spansSnap.ifEmpty { existingNote.recordedSpans }
            )
        } else {
            val speechSegs = st.liveFeed
                .filter { it.type == LiveFeedType.SPEECH }
                .sortedBy { it.timeSec }
                .map { TranscriptSegment(it.timeSec, it.text) }
            ClassNote(
                id = noteId,
                courseName = st.courseName,
                scheduleCourseId = st.courseId,
                lecturePromptSnapshot = st.lecturePromptSnapshot,
                lessonDate = com.kejipad.app.model.lessonDay(spansSnap.firstOrNull()?.wallStartMs ?: System.currentTimeMillis()),
                title = "第 $currentWeek 周 · ${st.courseName} 课堂笔记",
                createdAtText = java.text.SimpleDateFormat("yyyy-MM-dd E HH:mm", java.util.Locale.CHINA).format(java.util.Date()),
                room = st.room,
                audioPath = st.currentAudioPath,
                durationSec = st.elapsedSec.coerceAtLeast(1),
                sizeMb = "录制中实时同步",
                status = "录制中（含课中陪学）",
                metricsText = "已实时存入课中 AI 对话，停录后自动补全音频与全文提纲",
                recordingKnowledge = com.kejipad.app.model.RecordingKnowledge.MANUAL,
                anchors = st.bookmarks,
                transcript = speechSegs,
                aiStudySessions = listOf(mainSession),
                attachments = st.attachments,
                recordedSpans = spansSnap
            )
        }
        if (semesterId.isNotBlank()) {
            AppRepository.addOrUpdateNoteInSemester(context, semesterId, targetNote)
        } else {
            AppRepository.addOrUpdateNote(context, targetNote)
        }

        _state.update { cur ->
            cur.copy(
                archivedQaSessionCount = 1,
                archivedQaTurnIds = cur.archivedQaTurnIds + allValidTurns.map { it.id }
            )
        }
        return allValidTurns.size
    }

    fun archiveSingleQaTurnToNote(
        context: Context,
        semesterId: String,
        currentWeek: Int,
        entryId: String
    ): Boolean {
        val st = _state.value
        val targetTurn = st.qaHistory.firstOrNull {
            it.id == entryId && !it.isStreaming && it.answerMarkdown.isNotBlank() && it.errorMsg == null
        } ?: return false

        val noteId = st.sessionNoteId.ifBlank {
            "n_${UUID.randomUUID().toString().take(8)}".also { generated ->
                _state.update { it.copy(sessionNoteId = generated) }
            }
        }
        val singleSessId = "sess_pinned_${targetTurn.id}"
        val titleSample = targetTurn.question.trim().take(20).ifBlank { "单条收藏" }
        val timeLabel = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date())
        val singleSession = AiStudySession(
            id = singleSessId,
            title = "单条收藏：$titleSample",
            createdAtText = timeLabel,
            turns = listOf(targetTurn.copy(savedInRecorder = true))
        )

        val existingNote = AppRepository.findNoteById(noteId)
        val spansSnap = finalizeSpansSnapshot()
        val targetNote = if (existingNote != null) {
            val updatedSessions = if (existingNote.aiStudySessions.any { it.id == singleSessId }) {
                existingNote.aiStudySessions
            } else {
                existingNote.aiStudySessions + singleSession
            }
            existingNote.copy(
                aiStudySessions = updatedSessions,
                attachments = (existingNote.attachments + st.attachments).distinctBy { it.id },
                recordedSpans = spansSnap.ifEmpty { existingNote.recordedSpans }
            )
        } else {
            val speechSegs = st.liveFeed
                .filter { it.type == LiveFeedType.SPEECH }
                .sortedBy { it.timeSec }
                .map { TranscriptSegment(it.timeSec, it.text) }
            ClassNote(
                id = noteId,
                courseName = st.courseName,
                scheduleCourseId = st.courseId,
                lecturePromptSnapshot = st.lecturePromptSnapshot,
                lessonDate = com.kejipad.app.model.lessonDay(spansSnap.firstOrNull()?.wallStartMs ?: System.currentTimeMillis()),
                title = "第 $currentWeek 周 · ${st.courseName} 课堂笔记",
                createdAtText = java.text.SimpleDateFormat("yyyy-MM-dd E HH:mm", java.util.Locale.CHINA).format(java.util.Date()),
                room = st.room,
                audioPath = st.currentAudioPath,
                durationSec = st.elapsedSec.coerceAtLeast(1),
                sizeMb = "录制中实时同步",
                status = "录制中（含课中陪学）",
                metricsText = "已实时存入课中 AI 对话，停录后自动补全音频与全文提纲",
                recordingKnowledge = com.kejipad.app.model.RecordingKnowledge.MANUAL,
                anchors = st.bookmarks,
                transcript = speechSegs,
                aiStudySessions = listOf(singleSession),
                attachments = st.attachments,
                recordedSpans = spansSnap
            )
        }
        if (semesterId.isNotBlank()) {
            AppRepository.addOrUpdateNoteInSemester(context, semesterId, targetNote)
        } else {
            AppRepository.addOrUpdateNote(context, targetNote)
        }
        _state.update { cur ->
            cur.copy(archivedQaTurnIds = cur.archivedQaTurnIds + targetTurn.id)
        }
        return true
    }

    fun retryInClassQuestion(entryId: String) {
        val target = _state.value.qaHistory.firstOrNull { it.id == entryId } ?: return
        _state.update { cur ->
            cur.copy(qaHistory = cur.qaHistory.filterNot { it.id == entryId })
        }
        val cleanQuestion = if (target.imageUri != null && target.question == "[图片识图问答]") "" else target.question
        askDeepSeekInClass(
            question = cleanQuestion,
            isQuickTeacherQuestion = target.isQuickTeacherQuestion,
            includeContext = target.usedContext,
            enableWebSearch = target.usedWebSearch,
            enableThinking = target.usedThinking,
            imagePath = target.imageUri
        )
    }

    fun stopMainAiAsk() {
        mainAskJob?.cancel()
        mainAskJob = null
        _state.update { cur ->
            cur.copy(
                isAskingAi = false,
                qaHistory = cur.qaHistory.map { entry ->
                    if (entry.isStreaming) entry.copy(isStreaming = false, statusLine = "已手动停止生成") else entry
                }
            )
        }
    }

    fun askDeepSeekInClass(
        question: String,
        isQuickTeacherQuestion: Boolean = false,
        includeContext: Boolean = true,
        enableWebSearch: Boolean = true,
        enableThinking: Boolean = false,
        imagePath: String? = null,
        quotedExcerpt: String? = null,
        context: Context? = null,
        imageSourceTag: String = "问答插图"
    ) {
        val cleanQ = question.trim()
        val cleanQuote = if (isQuickTeacherQuestion) "" else quotedExcerpt?.trim().orEmpty()
        val stagedImageFile = imagePath?.trim()?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
        if (cleanQ.isBlank() && stagedImageFile == null) return
        context?.applicationContext?.let { cachedAppContext = it }
        mainAskJob?.cancel()

        val st = _state.value
        val settings = AppRepository.settings.value
        val keywords = AppRepository.courses.value
            .find { it.id == st.courseId || it.name == st.courseName }
            ?.keywords.orEmpty()

        val isIsolatedVisionTurn = stagedImageFile != null
        val displayQuestion = when {
            isIsolatedVisionTurn -> cleanQ.ifBlank { "[图片识图问答]" }
            cleanQuote.isNotBlank() -> "【引用「${cleanQuote.replace('\n', ' ').take(28)}」】$cleanQ"
            else -> cleanQ
        }

        // 仅纳入主屏非悬浮窗已完成轮次，且原样透传 wireUserPrompt，确保 100% 字节级命中整堂课前缀缓存
        val historyTurns = if (isIsolatedVisionTurn) emptyList() else st.qaHistory
            .filter {
                !it.isStreaming &&
                    !it.fromFloatingCompact &&
                    it.imageUri == null &&
                    it.answerMarkdown.isNotBlank() &&
                    it.errorMsg == null
            }
            .takeLast(50)
            .map {
                DeepSeekAndAsrClient.ClassroomAskHistoryTurn(
                    question = it.wireUserPrompt.ifBlank { it.question },
                    answer = it.answerMarkdown,
                    serverToolCallsJson = it.serverToolCallsJson
                )
            }

        val entryId = "qa_${UUID.randomUUID().toString().take(8)}"
        val hasPendingSlides = !isIsolatedVisionTurn && (includeContext || isQuickTeacherQuestion) &&
            st.attachments.any { it.visionAnalysis.isBlank() }
        val initialStatus = when {
            isIsolatedVisionTurn -> "正在准备独立视觉模型识图…"
            hasPendingSlides -> "正在同步完成最新 PPT/板书识图解析…"
            enableWebSearch -> "正在连接 ${settings.deepseekModel.substringAfterLast("/").ifBlank { "AI 模型" }} 并准备联网核对…"
            else -> "正在连接 ${settings.deepseekModel.substringAfterLast("/").ifBlank { "AI 模型" }}…"
        }
        val newEntry = InClassQaEntry(
            id = entryId,
            timeSec = st.elapsedSec,
            question = displayQuestion,
            wireUserPrompt = displayQuestion,
            fromFloatingCompact = false,
            isQuickTeacherQuestion = isQuickTeacherQuestion,
            usedContext = !isIsolatedVisionTurn && (includeContext || isQuickTeacherQuestion),
            usedWebSearch = false,
            usedThinking = enableThinking,
            statusLine = initialStatus,
            answerMarkdown = "",
            isStreaming = true,
            imageUri = stagedImageFile?.absolutePath
        )

        _state.update { cur ->
            cur.copy(
                qaHistory = (cur.qaHistory + newEntry).takeLast(60),
                isAskingAi = true
            )
        }

        mainAskJob = aiScope.launch {
            var activeQuestionImageFile = stagedImageFile
            val appCtx = context?.applicationContext ?: cachedAppContext
            if (stagedImageFile != null && appCtx != null && (st.isRecording || st.isPaused || st.currentAudioPath.isNotBlank() || st.sessionNoteId.isNotBlank())) {
                val srcPath = stagedImageFile.absolutePath
                val alreadyArchivedId = archivedChatSourcePaths[srcPath]
                if (alreadyArchivedId == null) {
                    val semName = AppRepository.activeSemester.value.name
                    val cName = st.courseName.ifBlank { "课堂笔记" }
                    CourseStorageManager.saveAttachmentImageAndMeta(
                        context = appCtx,
                        sourceUri = Uri.fromFile(stagedImageFile),
                        semesterName = semName,
                        courseName = cName
                    ).onSuccess { saved ->
                        val nextIdx = _state.value.attachments.size + 1
                        val hintCaption = cleanQ
                            .replace("\n", " ")
                            .trim()
                            .take(24)
                            .ifBlank { "课堂提问图 $nextIdx" }
                        val newAttId = addSlideAttachment(
                            imagePath = saved.file.absolutePath,
                            caption = hintCaption,
                            wallTakenMillis = if (saved.wallTakenMillis > 0L) saved.wallTakenMillis else System.currentTimeMillis(),
                            timeSourceTag = imageSourceTag.trim().ifBlank { "问答插图" },
                            autoAnalyzeVision = true
                        )
                        archivedChatSourcePaths[srcPath] = newAttId
                        activeQuestionImageFile = saved.file
                        _state.update { cur ->
                            cur.copy(
                                qaHistory = cur.qaHistory.map {
                                    if (it.id == entryId) it.copy(imageUri = saved.file.absolutePath) else it
                                }
                            )
                        }
                    }
                } else {
                    _state.value.attachments.find { it.id == alreadyArchivedId }?.imagePath
                        ?.let { File(it) }
                        ?.takeIf { it.exists() && it.length() > 0L }
                        ?.let { persistent ->
                            activeQuestionImageFile = persistent
                        }
                }
            }

            if (!isIsolatedVisionTurn && (includeContext || isQuickTeacherQuestion)) {
                val runningJobs = slideVisionJobs.values.filter { it.isActive }
                if (runningJobs.isNotEmpty()) {
                    runningJobs.joinAll()
                }
                val stillUnparsed = _state.value.attachments
                    .filter { it.visionAnalysis.isBlank() && it.id !in _state.value.sentSlideIdsToMainChat }
                stillUnparsed.forEach { pending ->
                    runSlideVisionAnalysisInternal(pending.id)
                }
            }

            val refreshedState = _state.value
            val breakRanges = if (isIsolatedVisionTurn || !(includeContext || isQuickTeacherQuestion)) emptyList()
                else scheduledBreakAudioRanges(refreshedState)
            val incrementalTurn = if (isIsolatedVisionTurn) {
                IncrementalLiveTurn(
                    wireUserPrompt = displayQuestion,
                    newlyIncludedSpeechIds = emptySet(),
                    newlyIncludedSlideIds = emptySet(),
                    hasSpeechContext = false
                )
            } else {
                buildIncrementalLiveUserTurn(
                    liveFeed = refreshedState.liveFeed,
                    alreadySentSpeechIds = refreshedState.sentSpeechIdsToMainChat,
                    livePartialText = refreshedState.livePartialText,
                    cleanQuestion = cleanQ,
                    isQuickTeacherQuestion = isQuickTeacherQuestion,
                    includeContext = includeContext,
                    attachments = refreshedState.attachments,
                    alreadySentSlideIds = refreshedState.sentSlideIdsToMainChat,
                    liveSpans = buildLiveSpansSnapshot(refreshedState),
                    quotedExcerpt = cleanQuote,
                    breakRanges = breakRanges,
                    partialInScheduledBreak = breakRanges.any { refreshedState.livePartialSec in it } ||
                        (refreshedState.livePartialSec in (refreshedState.elapsedSec - 1)..refreshedState.elapsedSec &&
                            refreshedState.scheduledBreaks.any { it.containsWallTime(refreshedState.wallNowMillis) })
                )
            }

            _state.update { cur ->
                cur.copy(
                    qaHistory = cur.qaHistory.map {
                        if (it.id == entryId) {
                            it.copy(
                                wireUserPrompt = incrementalTurn.wireUserPrompt,
                                usedContext = incrementalTurn.hasSpeechContext
                            )
                        } else {
                            it
                        }
                    }
                )
            }

            val res = try {
                val effectiveImageFile = activeQuestionImageFile ?: stagedImageFile
                if (effectiveImageFile != null) {
                    val nearbySnippet = if (includeContext) {
                        refreshedState.liveFeed
                            .filter { it.text.isNotBlank() }
                            .take(6)
                            .reversed()
                            .joinToString(" ") { it.text.trim() }
                            .takeLast(600)
                    } else ""
                    com.kejipad.app.ai.SlideVisionClient.streamVisionChatTurn(
                        imageFile = effectiveImageFile,
                        userQuestion = cleanQ,
                        settings = settings,
                        enableThinking = enableThinking,
                        courseName = refreshedState.courseName,
                        keywords = keywords,
                        nearbyTranscript = nearbySnippet,
                        onStatusUpdate = { status ->
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) it.copy(statusLine = status) else it
                                    }
                                )
                            }
                        },
                        onReasoningDelta = { rDelta ->
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) {
                                            it.copy(reasoningMarkdown = it.reasoningMarkdown + rDelta)
                                        } else {
                                            it
                                        }
                                    }
                                )
                            }
                        },
                        onContentDelta = { delta ->
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) {
                                            it.copy(answerMarkdown = it.answerMarkdown + delta)
                                        } else {
                                            it
                                        }
                                    }
                                )
                            }
                        }
                    )
                } else {
                    // 增量追加流模式：lectureContext 传空让 systemPrompt 全程 1 字节不变，增量实录与已解析 PPT 图文严格按时间顺序沉淀在 user 消息里
                    DeepSeekAndAsrClient.streamClassroomAskWithDeepSeek(
                        question = incrementalTurn.wireUserPrompt,
                        courseName = refreshedState.courseName,
                        keywords = keywords,
                        lectureContext = "",
                        history = historyTurns,
                        settings = settings,
                        enableWebSearch = enableWebSearch,
                        enableThinking = enableThinking,
                        compactFloatingMode = false,
                        webSearchQuery = cleanQ,
                        onStatusUpdate = { status ->
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) it.copy(statusLine = status) else it
                                    }
                                )
                            }
                        },
                        onWebSearchState = { wsState ->
                            val activeNow = wsState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE ||
                                wsState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) it.copy(usedWebSearch = activeNow) else it
                                    }
                                )
                            }
                        },
                        onResetStream = {
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) it.copy(answerMarkdown = "", reasoningMarkdown = "") else it
                                    }
                                )
                            }
                        },
                        onReasoningDelta = { rDelta ->
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) {
                                            it.copy(reasoningMarkdown = it.reasoningMarkdown + rDelta)
                                        } else {
                                            it
                                        }
                                    }
                                )
                            }
                        },
                        onContentDelta = { delta ->
                            _state.update { cur ->
                                cur.copy(
                                    qaHistory = cur.qaHistory.map {
                                        if (it.id == entryId) {
                                            it.copy(answerMarkdown = it.answerMarkdown + delta)
                                        } else {
                                            it
                                        }
                                    }
                                )
                            }
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            }

            res.onSuccess { streamRes ->
                _state.update { cur ->
                    val usageText = DeepSeekAndAsrClient.formatUsageBadge(
                        streamRes.usage.promptTokens,
                        streamRes.usage.cacheHitTokens,
                        streamRes.usage.completionTokens
                    )
                    cur.copy(
                        isAskingAi = false,
                        // 仅在请求成功并产出回答时推进已发送实录/课件游标，若断网失败下次重问绝不丢失增量上下文
                        sentSpeechIdsToMainChat = cur.sentSpeechIdsToMainChat + incrementalTurn.newlyIncludedSpeechIds,
                        sentSlideIdsToMainChat = cur.sentSlideIdsToMainChat + incrementalTurn.newlyIncludedSlideIds,
                        qaHistory = cur.qaHistory.map { item ->
                            if (item.id == entryId) {
                                val finalBody = streamRes.fullAnswer.ifBlank { item.answerMarkdown }
                                val finalReasoning = streamRes.fullReasoning.ifBlank { item.reasoningMarkdown }
                                val doneStatus = buildString {
                                    append(usageText.ifBlank { "已完成" })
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
                                            else if (enableWebSearch && !isIsolatedVisionTurn && !streamRes.webSearchActive && !streamRes.webSearchNotice.isNullOrBlank()) {
                                                append(" · ").append(streamRes.webSearchNotice)
                                            }
                                        }
                                    }
                                }
                                item.copy(
                                    usedWebSearch = if (isIsolatedVisionTurn) false else streamRes.webSearchActive,
                                    reasoningMarkdown = finalReasoning,
                                    answerMarkdown = finalBody,
                                    citations = streamRes.citations,
                                    serverToolCallsJson = streamRes.serverToolCallsJson,
                                    promptTokens = streamRes.usage.promptTokens,
                                    cacheHitTokens = streamRes.usage.cacheHitTokens,
                                    completionTokens = streamRes.usage.completionTokens,
                                    statusLine = doneStatus,
                                    isStreaming = false
                                )
                            } else {
                                item
                            }
                        }
                    )
                }
            }.onFailure { err ->
                _state.update { cur ->
                    cur.copy(
                        isAskingAi = false,
                        qaHistory = cur.qaHistory.map { item ->
                            if (item.id == entryId) {
                                item.copy(
                                    isStreaming = false,
                                    statusLine = "检索失败",
                                    errorMsg = err.message ?: "请求异常"
                                )
                            } else {
                                item
                            }
                        }
                    )
                }
            }
        }
    }

    fun askDeepSeekInFloating(questionOverride: String? = null) {
        floatingAskJob?.cancel()
        val st = _state.value
        val settings = AppRepository.settings.value
        val keywords = AppRepository.courses.value
            .find { it.id == st.courseId || it.name == st.courseName }
            ?.keywords.orEmpty()
        val recentSpeech = buildLectureContextForAi(maxSentences = 5)
        val promptQuestion = questionOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: if (recentSpeech.isNotBlank()) {
                "请提炼并直答老师刚刚这段话的核心要点或问题（给出直接结论即可）："
            } else {
                "请简述《${st.courseName}》当前最核心的基础概念要点"
            }

        _state.update {
            it.copy(
                floatingAiVisible = true,
                floatingAiStatus = "${settings.deepseekModel.substringAfterLast("/")} 正在联网速答…",
                floatingAiAnswer = "",
                isFloatingAiStreaming = true
            )
        }

        val explicitFloatingQuery = questionOverride?.trim().orEmpty()
        val allowFloatingWebSearch = explicitFloatingQuery.isNotBlank() || settings.tavilyApiKey.isBlank()

        floatingAskJob = aiScope.launch {
            val res = DeepSeekAndAsrClient.streamClassroomAskWithDeepSeek(
                question = promptQuestion,
                courseName = st.courseName,
                keywords = keywords,
                lectureContext = recentSpeech,
                history = emptyList(),
                settings = settings,
                enableWebSearch = allowFloatingWebSearch,
                enableThinking = false,
                compactFloatingMode = true,
                webSearchQuery = explicitFloatingQuery,
                onStatusUpdate = { status ->
                    _state.update { it.copy(floatingAiStatus = status) }
                },
                onResetStream = {
                    _state.update { it.copy(floatingAiAnswer = "") }
                },
                onContentDelta = { delta ->
                    _state.update { cur ->
                        cur.copy(floatingAiAnswer = cur.floatingAiAnswer + delta)
                    }
                }
            )
            res.onSuccess { streamRes ->
                _state.update { cur ->
                    val ans = streamRes.fullAnswer.ifBlank { cur.floatingAiAnswer }
                    val syncedEntry = if (ans.isNotBlank()) {
                        InClassQaEntry(
                            id = "qa_flt_${UUID.randomUUID().toString().take(8)}",
                            timeSec = cur.elapsedSec,
                            question = promptQuestion,
                            wireUserPrompt = promptQuestion,
                            fromFloatingCompact = true,
                            isQuickTeacherQuestion = true,
                            usedContext = recentSpeech.isNotBlank(),
                            usedWebSearch = streamRes.webSearchActive,
                            usedThinking = false,
                            statusLine = when (streamRes.webSearchState) {
                                DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE ->
                                    "悬浮窗速答 · 原生联网完成" + if (streamRes.citations.isNotEmpty()) "（${streamRes.citations.size} 篇来源）" else ""
                                DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY ->
                                    "悬浮窗速答 · Tavily 兜底联网" + if (streamRes.citations.isNotEmpty()) "（${streamRes.citations.size} 篇来源）" else ""
                                else ->
                                    if (streamRes.citations.isNotEmpty()) "悬浮窗速答 · 参考 ${streamRes.citations.size} 篇来源"
                                    else if (!streamRes.webSearchNotice.isNullOrBlank()) "悬浮窗速答 · ${streamRes.webSearchNotice}"
                                    else "悬浮窗速答"
                            },
                            reasoningMarkdown = streamRes.fullReasoning,
                            answerMarkdown = ans,
                            citations = streamRes.citations,
                            serverToolCallsJson = streamRes.serverToolCallsJson,
                            promptTokens = streamRes.usage.promptTokens,
                            cacheHitTokens = streamRes.usage.cacheHitTokens,
                            completionTokens = streamRes.usage.completionTokens,
                            isStreaming = false
                        )
                    } else null
                    cur.copy(
                        isFloatingAiStreaming = false,
                        floatingAiStatus = if (streamRes.citations.isNotEmpty()) {
                            "${settings.deepseekModel.substringAfterLast("/")} · 已联网(${streamRes.citations.size})"
                        } else {
                            "${settings.deepseekModel.substringAfterLast("/")} · 速答完成"
                        },
                        floatingAiAnswer = ans,
                        qaHistory = if (syncedEntry != null) (cur.qaHistory + syncedEntry).takeLast(60) else cur.qaHistory
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isFloatingAiStreaming = false,
                        floatingAiStatus = "速答失败",
                        floatingAiAnswer = err.message ?: "请检查设置页的模型密钥 与网络"
                    )
                }
            }
        }
    }

    fun hideFloatingAiResult() {
        floatingAskJob?.cancel()
        _state.update {
            it.copy(
                floatingAiVisible = false,
                isFloatingAiStreaming = false,
                floatingAiStatus = "",
                floatingAiAnswer = ""
            )
        }
    }

    // ==================== 手动截断语音并结合全课上下文提炼问题 ====================

    internal data class ManualCutContextBundle(
        val priorLectureContext: String,
        val slideContext: String,
        val latestSpeechSegment: String,
        val previewText: String,
        val usedFallbackRecentContext: Boolean,
        val contextNote: String
    )

    internal fun buildManualCutContextBundle(
        liveFeed: List<LiveFeedItem>,
        livePartialText: String,
        attachments: List<SlideAttachment>,
        liveSpans: List<RecordedSpan>,
        freshCutText: String,
        freshCutStartSec: Int? = null
    ): ManualCutContextBundle {
        val chronoSpeech = liveFeed
            .filter { it.type == LiveFeedType.SPEECH }
            .sortedBy { it.timeSec }

        val cleanFresh = freshCutText.trim()
        val cleanPartial = livePartialText.trim()

        val priorItems: List<LiveFeedItem>
        val latestSpeech: String
        val usedFallback: Boolean

        if (cleanFresh.isNotBlank()) {
            usedFallback = false
            val targetIdx = chronoSpeech.indexOfLast {
                it.text.trim() == cleanFresh && (freshCutStartSec == null || it.timeSec == freshCutStartSec)
            }
            val splitIdx = if (targetIdx >= 0) targetIdx else chronoSpeech.size
            // 如果刚截断的语句偏短（例如仅 1~30 字的残句），补充紧邻上一句进重点区，防跨边界割裂主语
            val bridgeStartIdx = if (cleanFresh.length < 36 && splitIdx > 0) splitIdx - 1 else splitIdx
            priorItems = chronoSpeech.take(bridgeStartIdx)
            val tailItems = if (targetIdx >= 0) chronoSpeech.subList(bridgeStartIdx, splitIdx + 1) else emptyList()
            latestSpeech = buildString {
                if (tailItems.isNotEmpty()) {
                    append(tailItems.joinToString("\n") { "[${formatSec(it.timeSec)}] ${it.text.trim()}" })
                } else {
                    append(cleanFresh)
                }
                if (cleanPartial.isNotBlank() && !cleanFresh.contains(cleanPartial)) {
                    append("\n").append(cleanPartial)
                }
            }.trim()
        } else {
            usedFallback = true
            val latestSec = chronoSpeech.lastOrNull()?.timeSec ?: 0
            val splitIdx = if (chronoSpeech.isNotEmpty()) {
                val windowIdx = chronoSpeech.indexOfFirst { it.timeSec >= latestSec - 65 }
                val fallbackLastTwo = (chronoSpeech.size - 2).coerceAtLeast(0)
                if (windowIdx >= 0) minOf(windowIdx, fallbackLastTwo) else fallbackLastTwo
            } else {
                0
            }
            priorItems = chronoSpeech.take(splitIdx)
            val recentItems = chronoSpeech.drop(splitIdx)
            latestSpeech = buildString {
                if (recentItems.isNotEmpty()) {
                    append(recentItems.joinToString("\n") { "[${formatSec(it.timeSec)}] ${it.text.trim()}" })
                }
                if (cleanPartial.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(cleanPartial)
                }
            }.trim()
        }

        val priorSegments = priorItems.map { TranscriptSegment(it.timeSec, it.text) }
        val priorCompact = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(priorSegments, maxChars = 18_000)

        val slideCtx = attachments
            .filter { it.visionAnalysis.isNotBlank() }
            .takeLast(4)
            .joinToString("\n\n") { slide ->
                val ts = RecordedSpanMapper.formatDualTimestamp(slide.timeSec, liveSpans)
                "[$ts] ${slide.caption}\n${slide.visionAnalysis.trim().take(1000)}"
            }
            .take(4_500)

        val preview = (if (cleanFresh.isNotBlank()) cleanFresh else latestSpeech)
            .replace(Regex("\\[\\d{2}:\\d{2}(?::\\d{2})?]\\s*"), "")
            .trim()
            .takeLast(140)
        val note = buildString {
            append(
                if (usedFallback) {
                    "当前无新增未识别缓冲，已回退截取近 1 分钟实录"
                } else {
                    "已即时截断识别刚才语音"
                }
            )
            val extras = mutableListOf<String>()
            if (priorItems.isNotEmpty()) extras.add("融合前文 ${priorItems.size} 段上下文")
            if (slideCtx.isNotBlank()) extras.add("${attachments.count { it.visionAnalysis.isNotBlank() }} 张课件要点")
            if (extras.isNotEmpty()) append("（").append(extras.joinToString(" · ")).append("）")
        }
        return ManualCutContextBundle(
            priorLectureContext = priorCompact,
            slideContext = slideCtx,
            latestSpeechSegment = latestSpeech,
            previewText = preview,
            usedFallbackRecentContext = usedFallback,
            contextNote = note
        )
    }

    fun beginManualCutDialog() {
        manualCutJob?.cancel()
        manualCutJob = null
        manualCutSeq++
        _state.update { cur ->
            cur.copy(
                manualCutDialog = ManualCutQuestionDialogState(
                    visible = true,
                    phase = ManualCutPhase.TRANSCRIBING_AUDIO,
                    statusText = "正在截断当前未成段语音…"
                )
            )
        }
    }

    fun dismissManualCutDialog() {
        manualCutJob?.cancel()
        manualCutJob = null
        manualCutSeq++
        _state.update { cur ->
            cur.copy(manualCutDialog = ManualCutQuestionDialogState())
        }
    }

    fun processManualCutAudioAndExtractQuestions(
        wavFile: File?,
        chunkStartSec: Int,
        courseName: String,
        keywords: String
    ) {
        val reqSeq = manualCutSeq
        if (!_state.value.manualCutDialog.visible) {
            runCatching { wavFile?.delete() }
            return
        }

        manualCutJob?.cancel()
        manualCutJob = aiScope.launch {
            var freshText = ""
            var asrErrorMsg: String? = null
            try {
                val settings = AppRepository.settings.value
                val hasAsr = settings.asrEngineMode == "local_sherpa" ||
                    settings.asrApiKey.isNotBlank() ||
                    settings.asrApiSecret.isNotBlank()

                if (wavFile != null && hasAsr) {
                    _state.update { cur ->
                        if (manualCutSeq != reqSeq || !cur.manualCutDialog.visible) return@update cur
                        cur.copy(
                            manualCutDialog = cur.manualCutDialog.copy(
                                phase = ManualCutPhase.TRANSCRIBING_AUDIO,
                                statusText = "正在即时转写刚截断的课堂语音…"
                            )
                        )
                    }
                    val asrRes = DeepSeekAndAsrClient.transcribeAudio(
                        audioFile = wavFile,
                        settings = settings,
                        courseKeywords = "$courseName, $keywords"
                    )
                    asrRes.onSuccess { segs ->
                        val merged = segs.joinToString("") { it.text.trim() }.trim()
                        if (merged.isNotBlank()) {
                            freshText = merged
                            val anchors = emptyList<ExtractedKeyAnchor>()
                            pushLiveChunkResult(
                                chunkStartSec = chunkStartSec,
                                paragraphText = merged,
                                keyAnchors = anchors
                            )
                        }
                    }.onFailure { err ->
                        asrErrorMsg = err.message ?: "语音识别异常"
                    }
                }
            } finally {
                runCatching { wavFile?.delete() }
            }

            val curSnap = _state.value
            if (manualCutSeq != reqSeq || !curSnap.manualCutDialog.visible) return@launch

            val bundle = buildManualCutContextBundle(
                liveFeed = curSnap.liveFeed,
                livePartialText = curSnap.livePartialText,
                attachments = curSnap.attachments,
                liveSpans = buildLiveSpansSnapshot(curSnap),
                freshCutText = freshText,
                freshCutStartSec = if (freshText.isNotBlank()) chunkStartSec else null
            )

            if (bundle.latestSpeechSegment.isBlank() &&
                bundle.priorLectureContext.isBlank() &&
                bundle.slideContext.isBlank()
            ) {
                val msg = if (!asrErrorMsg.isNullOrBlank()) {
                    "截断语音识别失败：$asrErrorMsg"
                } else {
                    "暂未捕获到有效课堂语音或板书内容，请等老师讲完一句话后再试（并确认「听讲:开」与语音识别配置已开启）"
                }
                _state.update { cur ->
                    if (manualCutSeq != reqSeq) return@update cur
                    cur.copy(
                        manualCutDialog = cur.manualCutDialog.copy(
                            phase = ManualCutPhase.ERROR,
                            statusText = "识别未就绪",
                            errorMsg = msg
                        )
                    )
                }
                return@launch
            }

            val settings = AppRepository.settings.value
            if (settings.deepseekApiKey.isBlank()) {
                _state.update { cur ->
                    if (manualCutSeq != reqSeq) return@update cur
                    cur.copy(
                        manualCutDialog = cur.manualCutDialog.copy(
                            phase = ManualCutPhase.ERROR,
                            statusText = "缺少大模型 API Key",
                            cutTranscriptText = bundle.previewText,
                            usedFallbackRecentContext = bundle.usedFallbackRecentContext,
                            contextNote = bundle.contextNote,
                            errorMsg = "已识别最新实录，但尚未填写「设置 → 总结大模型 API Key」，无法自动提炼候选问题。"
                        )
                    )
                }
                return@launch
            }

            val capturedAsrError = asrErrorMsg?.trim().orEmpty()
            _state.update { cur ->
                if (manualCutSeq != reqSeq || !cur.manualCutDialog.visible) return@update cur
                cur.copy(
                    manualCutDialog = cur.manualCutDialog.copy(
                        phase = ManualCutPhase.EXTRACTING_QUESTIONS,
                        statusText = "正在结合前文脉络识别老师提问…",
                        cutTranscriptText = bundle.previewText,
                        usedFallbackRecentContext = bundle.usedFallbackRecentContext,
                        contextNote = if (capturedAsrError.isNotBlank()) {
                            "刚截断片段识别失败(${capturedAsrError.take(24)})，已回退使用已有最新上下文"
                        } else {
                            bundle.contextNote
                        }
                    )
                )
            }

            val effectiveLatest = bundle.latestSpeechSegment.ifBlank {
                bundle.priorLectureContext.takeLast(800)
            }
            val effectivePrior = if (bundle.latestSpeechSegment.isNotBlank()) {
                bundle.priorLectureContext
            } else {
                ""
            }

            val extractRes = DeepSeekAndAsrClient.extractManualCutQuestionsWithContext(
                courseName = curSnap.courseName.ifBlank { courseName },
                keywords = keywords,
                priorLectureContext = effectivePrior,
                slideContext = bundle.slideContext,
                latestSpeechSegment = effectiveLatest,
                settings = settings
            )

            if (manualCutSeq != reqSeq || !_state.value.manualCutDialog.visible) return@launch

            extractRes.onSuccess { extracted ->
                _state.update { cur ->
                    if (manualCutSeq != reqSeq || !cur.manualCutDialog.visible) return@update cur
                    cur.copy(
                        manualCutDialog = cur.manualCutDialog.copy(
                            phase = ManualCutPhase.SELECTING,
                            statusText = "请直接点击下方对应问题，AI 将立即开始作答",
                            cutTranscriptText = extracted.latestSummary.ifBlank { bundle.previewText },
                            options = extracted.options,
                            errorMsg = null
                        )
                    )
                }
            }.onFailure { err ->
                _state.update { cur ->
                    if (manualCutSeq != reqSeq || !cur.manualCutDialog.visible) return@update cur
                    cur.copy(
                        manualCutDialog = cur.manualCutDialog.copy(
                            phase = ManualCutPhase.ERROR,
                            statusText = "问题提炼失败",
                            errorMsg = err.message ?: "模型请求失败，请检查网络或手动改写后提问"
                        )
                    )
                }
            }
        }
    }

    // ==================== 停录排空与异常恢复（P0） ====================

    /**
     * 停录排空状态机：
     * - ACCEPTING：录音中，实时分片可正常入队；
     * - DRAINING：停录收尾，通道生产端已关闭，消费者仍在把已入队分片全部处理完；
     * - SEALED：排空结束（成功或超时），此后任何迟到的分片必须被丢弃，不得回写进已封存会话。
     */
    enum class DrainPhase {
        ACCEPTING,
        DRAINING,
        SEALED
    }

    private val drainPhaseRef = java.util.concurrent.atomic.AtomicReference(DrainPhase.ACCEPTING)

    val drainPhase: DrainPhase
        get() = drainPhaseRef.get()

    /** 实时分片总闸门：false 表示当前不得入队，调用方必须自行清理临时 wav。 */
    fun canAcceptLiveChunk(): Boolean = drainPhaseRef.get() == DrainPhase.ACCEPTING

    /** 停录开始：关闭生产端（后续 trySend 立即失败），消费者继续排空。 */
    fun beginDrain(): Boolean = drainPhaseRef.compareAndSet(DrainPhase.ACCEPTING, DrainPhase.DRAINING)

    /** 排空结束：幂等，重复调用安全。 */
    fun sealAfterDrain() {
        drainPhaseRef.set(DrainPhase.SEALED)
    }

    /** 新一轮录音开始前复位，保证上一轮 SEALED 不污染下一轮。 */
    fun resetDrainGate() {
        drainPhaseRef.set(DrainPhase.ACCEPTING)
    }

    /**
     * 停录前排空实时分片通道：
     * 1) close() 生产端，保证不再有新分片进入；
     * 2) 等待消费者把已入队分片处理完（带超时，绝不无限阻塞停录）；
     * 3) 超时则取消消费者，并把残留分片交给调用方清理；
     * 4) 无论成功与否都封存闸门，避免迟到分片回写。
     *
     * @return true=完整排空；false=超时已强制取消
     */
    suspend fun <T> drainChannelBeforeStop(
        channel: Channel<T>,
        consumer: Job?,
        timeoutMs: Long = DEFAULT_LIVE_CHUNK_DRAIN_TIMEOUT_MS,
        onResidual: (T) -> Unit = {}
    ): Boolean {
        channel.close()
        val completed = withTimeoutOrNull(timeoutMs) {
            consumer?.join()
            true
        } ?: false
        if (!completed) {
            consumer?.cancel()
        }
        while (true) {
            val residual = channel.tryReceive().getOrNull() ?: break
            onResidual(residual)
        }
        sealAfterDrain()
        return completed
    }

    // ---------- 进程被杀后的残留分片恢复 ----------

    private val orphanRecoveryLock = Any()
    private var orphanRecoveryTexts: List<String> = emptyList()
    private var orphanChunkCount: Int = 0

    /**
     * 列出 live_chunks 目录下仍可能有效的残留分片（按修改时间升序）。
     * 只取 maxAgeMs 之内的文件，避免把上一学期遗留的垃圾当成待恢复数据。
     */
    fun listOrphanedLiveChunks(
        dir: File,
        maxAgeMs: Long = DEFAULT_ORPHAN_CHUNK_MAX_AGE_MS,
        nowMs: Long = System.currentTimeMillis()
    ): List<File> {
        val files = dir.listFiles()?.filter { it.isFile && it.extension.equals("wav", ignoreCase = true) }
            ?: return emptyList()
        return files.filter { nowMs - it.lastModified() in 0..maxAgeMs }.sortedBy { it.lastModified() }
    }

    /** 记录一次异常中断恢复结果（文字可为空，仅代表"发现残留但无法识别"）。 */
    fun recordOrphanRecovery(texts: List<String>, chunkCount: Int) {
        synchronized(orphanRecoveryLock) {
            orphanRecoveryTexts = texts.map { it.trim() }.filter { it.isNotBlank() }
            orphanChunkCount = chunkCount.coerceAtLeast(0)
        }
    }

    /** 取走并清空恢复缓冲，供下一次停录落盘时补写进笔记。 */
    fun consumeOrphanRecoveryMarkdown(): String {
        val (texts, count) = synchronized(orphanRecoveryLock) {
            val t = orphanRecoveryTexts
            val c = orphanChunkCount
            orphanRecoveryTexts = emptyList()
            orphanChunkCount = 0
            t to c
        }
        return buildOrphanRecoveryMarkdown(count, texts)
    }

    /** 恢复补记 Markdown（纯函数，便于单测）。 */
    fun buildOrphanRecoveryMarkdown(chunkCount: Int, recoveredSegments: List<String>): String {
        // 空白段一律不落盘：ASR 可能返回空串，不能让笔记里出现空 bullet
        val usable = recoveredSegments.map { it.trim() }.filter { it.isNotBlank() }
        if (chunkCount <= 0 && usable.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("### 停录恢复补记\n\n")
        if (usable.isNotEmpty()) {
            sb.append("检测到上次录音异常中断，已从残留实时分片恢复 ")
                .append(usable.size)
                .append(" 段课堂语音：\n\n")
            usable.forEach { sb.append("- ").append(it).append('\n') }
        } else {
            sb.append("检测到上次录音异常中断，残留 ")
                .append(chunkCount.coerceAtLeast(0))
                .append(" 个实时分片未能恢复文字（缺少可用 ASR 配置或识别失败）。\n")
        }
        return sb.toString()
    }

    internal fun resetDrainGateForTest() = resetDrainGate()

    internal fun drainPhaseForTest(): DrainPhase = drainPhase

    internal fun clearOrphanRecoveryForTest() {
        synchronized(orphanRecoveryLock) {
            orphanRecoveryTexts = emptyList()
            orphanChunkCount = 0
        }
    }

    internal fun orphanRecoveryTextsForTest(): List<String> = synchronized(orphanRecoveryLock) {
        orphanRecoveryTexts
    }

    const val DEFAULT_LIVE_CHUNK_DRAIN_TIMEOUT_MS = 8_000L
    const val DEFAULT_ORPHAN_CHUNK_MAX_AGE_MS = 6 * 60 * 60 * 1000L
    private fun formatSec(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return String.format(java.util.Locale.US, "%02d:%02d", m, s)
    }
}
