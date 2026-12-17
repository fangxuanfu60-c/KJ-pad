package com.kejipad.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kejipad.app.MainActivity
import com.kejipad.app.R
import com.kejipad.app.ai.DashScopeRealtimeAsrStream
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.LECTURE_ID_PREFIX
import com.kejipad.app.model.RecordingKnowledge
import com.kejipad.app.model.isKnowledgeNote
import com.kejipad.app.model.knowledgeSummary
import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.PendingTranscriptionJob
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.storage.RecordedSpanMapper
import com.kejipad.app.work.TranscribeAndSummarizeWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ClassRecordingService : Service() {

    private data class LiveChunkTask(
        val wavFile: File,
        val chunkStartSec: Int,
        val courseName: String,
        val keywords: String
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pcmRecorder: PcmToM4aRecorder? = null
    private var fallbackMediaRecorder: MediaRecorder? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var tickerJob: Job? = null

    private var liveChunkConsumerJob: Job? = null
    private var liveChunkChannel: Channel<LiveChunkTask>? = null
    private var realtimeStream: DashScopeRealtimeAsrStream? = null
    private var currentFile: File? = null
    @Volatile
    private var recordingSemesterId: String = ""
    @Volatile
    private var recordingSemesterName: String = ""
    @Volatile
    private var recordingWeek: Int = 13
    @Volatile
    private var isStopping = false

    override fun onCreate() {
        super.onCreate()
        scope.launch(Dispatchers.IO) {
            RecordingSessionManager.state.map { Triple(it.isRecording, it.isPaused, it.courseName) }
                .distinctUntilChanged().collect { com.kejipad.app.widget.RecorderWidget.refresh(this@ClassRecordingService) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppRepository.ensureInitialized(this)
        when (intent?.action) {
            ACTION_START -> {
                val courseId = intent.getStringExtra(EXTRA_COURSE_ID).orEmpty()
                val courseName = intent.getStringExtra(EXTRA_COURSE_NAME) ?: "课堂录音"
                val teacher = intent.getStringExtra(EXTRA_TEACHER) ?: "授课教师"
                val room = intent.getStringExtra(EXTRA_ROOM) ?: "教室"
                val endTime = intent.getStringExtra(EXTRA_END_TIME) ?: ""
                val scheduleDesc = intent.getStringExtra(EXTRA_SCHEDULE_DESC) ?: "正在录制课堂内容"
                startForegroundAndRecord(courseId, courseName, teacher, room, endTime, scheduleDesc,
                    intent.getStringExtra(EXTRA_PROMPT_SEMESTER_ID), intent.getIntExtra(EXTRA_PROMPT_WEEK, 0))
            }
            ACTION_PAUSE_RESUME -> togglePauseResume()
            ACTION_SET_WIDGET_PAUSED -> {
                val current = RecordingSessionManager.state.value
                if (!isStopping && com.kejipad.app.widget.allowRecordingWidgetAction(
                    current.isRecording, current.sessionNoteId, intent.getStringExtra(EXTRA_WIDGET_SESSION),
                    current.isPaused, intent.getBooleanExtra(EXTRA_WIDGET_PAUSE, false)
                )) togglePauseResume()
            }
            ACTION_AUTO_RESUME_FROM_BREAK -> performAutoResumeFromBreak()
            ACTION_CANCEL_AUTO_RESUME -> cancelAutoResumeForPause()
            ACTION_BOOKMARK -> RecordingSessionManager.addBookmark()
            ACTION_TOGGLE_LIVE -> {
                val cur = RecordingSessionManager.state.value
                val next = !cur.liveTranscriptActive
                val st = AppRepository.settings.value
                val hasAsr = st.asrApiKey.isNotBlank() || st.asrApiSecret.isNotBlank()
                val useWs = shouldUseRealtimeWsStream(st)
                if (next && hasAsr && useWs) {
                    startRealtimeStream()
                } else if (!next) {
                    stopRealtimeStream()
                }
                val hint = when {
                    !next -> "实时速记已暂停（仍正常录制完整 .m4a 音频）"
                    !hasAsr -> "未填写 ASR API Key，实时速记待命中"
                    useWs -> "极速流式听讲已开启（${st.liveAsrModel.ifBlank { "paraformer-realtime-v2" }} · 秒级出字）"
                    else -> "实时听讲已开启（约每 ${formatChunkLabel(st.liveChunkSeconds)} 整段识别）"
                }
                RecordingSessionManager.setLiveTranscriptActive(next, hint)
            }
            ACTION_MANUAL_CUT_QUESTION -> handleManualCutQuestion()
            ACTION_STOP_AND_PROCESS -> scope.launch { stopRecordingAndProcess() }
            else -> {
                if (!RecordingSessionManager.state.value.isRecording) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * 进程被杀 / 异常退出后的录音恢复：
     * live_chunks 目录里仍存活的临时 .wav 说明上次录音没有走完停录流程（尾段实时文字丢失）。
     * 这里在后台用当前 ASR 配置补识别一次，把文字缓冲进 RecordingSessionManager，
     * 由下一次停录落盘时写入笔记"停录恢复补记"，避免整段课中实时文字凭空消失。
     * 无 ASR 配置时只登记残留数量，识别不出文字也不影响完整 .m4a。
     */
    private fun recoverOrphanedLiveChunks() {
        val chunkDir = File(cacheDir, "live_chunks")
        val orphans = RecordingSessionManager.listOrphanedLiveChunks(chunkDir)
        if (orphans.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val settings = AppRepository.settings.value
            val hasAsr = settings.asrEngineMode == "local_sherpa" ||
                settings.asrApiKey.isNotBlank() ||
                settings.asrApiSecret.isNotBlank()
            if (!hasAsr) {
                RecordingSessionManager.recordOrphanRecovery(emptyList(), orphans.size)
                orphans.forEach { runCatching { it.delete() } }
                return@launch
            }
            val recovered = mutableListOf<String>()
            for (wav in orphans) {
                val res = runCatching {
                    DeepSeekAndAsrClient.transcribeAudio(wav, settings, "")
                }.getOrNull()
                if (res != null) {
                    res.onSuccess { segs ->
                        val text = segs.joinToString("") { it.text.trim() }.trim()
                        if (text.isNotBlank()) recovered.add(text)
                    }
                }
                runCatching { wav.delete() }
            }
            RecordingSessionManager.recordOrphanRecovery(recovered, orphans.size)
        }
    }

    private fun startForegroundAndRecord(
        courseId: String,
        courseName: String,
        teacher: String,
        room: String,
        endTime: String,
        scheduleDesc: String,
        promptSemesterId: String?,
        promptWeek: Int
    ) {
        if (RecordingSessionManager.state.value.isRecording || isStopping) return



        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) {
            RecordingSessionManager.setError("麦克风权限未开启。请在系统的应用权限中允许「课记 Pad」使用麦克风，再回到录音台开始。")
            stopSelf()
            return
        }

        createNotificationChannel()
        val notification = buildNotification(courseName, "00:00 · 准备中")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: RuntimeException) {
            if (e !is SecurityException && e !is IllegalStateException) throw e
            recordingDenied(this)
            stopSelf()
            return
        }
        recoverOrphanedLiveChunks()

        val sem = AppRepository.activeSemester.value
        val effectiveWeek = AppRepository.resolveEffectiveWeek(sem)
        recordingSemesterId = sem.id
        recordingSemesterName = sem.name
        recordingWeek = effectiveWeek
        val file = CourseStorageManager.createRecordingFile(
            context = this,
            semesterName = sem.name,
            courseName = courseName,
            week = effectiveWeek
        )
        currentFile = file

        val settings = AppRepository.settings.value
        val course = sem.courses.find { it.id == courseId }
        val keywords = course?.keywords.orEmpty()
        val templateWeek = promptWeek.takeIf {
            promptSemesterId == sem.id && it in 1..30 && course?.isActiveInWeek(it) == true
        } ?: effectiveWeek
        val lecturePromptSnapshot = com.kejipad.app.model.CoursePromptPolicy.freeze(settings, sem.courses, courseId, templateWeek)
        val isLocalOffline = settings.asrEngineMode == "local_sherpa"
        val hasAsr = isLocalOffline || settings.asrApiKey.isNotBlank() || settings.asrApiSecret.isNotBlank()

        startLiveChunkConsumer()
        val pcmStarted = startPcmRecorder(file, courseName, keywords)
        val started = if (pcmStarted) {
            true
        } else {
            startFallbackMediaRecorder(file)
        }

        if (!started) {
            abortLiveChunkConsumer()
            stopRealtimeStream()
            if (file.exists() && file.length() == 0L) {
                runCatching { file.delete() }
            }
            currentFile = null
            RecordingSessionManager.setError("无法启动麦克风，请检查录音权限是否已授权")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        if (pcmStarted && settings.liveTranscriptEnabled && shouldUseRealtimeWsStream(settings)) {
            startRealtimeStream()
        }

        acquireWakeLock(6 * 60 * 60 * 1000L)

        val oneTimeLecture = courseId.startsWith(LECTURE_ID_PREFIX)
        val effectiveEndTime = if (oneTimeLecture) "" else if (course != null) {
            ClassAlarmScheduler.resolveMergedEndTime(
                course = course,
                allCourses = AppRepository.courses.value,
                currentWeek = effectiveWeek,
                mergeEnabled = settings.mergeConsecutiveClasses
            )
        } else {
            endTime
        }
        val nowMs = System.currentTimeMillis()
        val recordingClockZone = java.time.ZoneId.systemDefault()
        val classEndsAt = scheduledEndReferenceMillis(course, effectiveEndTime, nowMs, recordingClockZone, effectiveWeek)
        val plannedSec = if (classEndsAt > 0L) ((classEndsAt - nowMs) / 1000L).toInt().coerceAtLeast(0) else 0
        ClassAlarmScheduler.cancelLegacyAutoStop(this)

        val useWs = shouldUseRealtimeWsStream(settings)
        val liveHint = when {
            !pcmStarted -> "兼容录音模式（暂不支持实时字幕，课后完整转写）"
            !settings.liveTranscriptEnabled -> "实时速记已关闭（点击右上胶囊可随时开启）"
            !hasAsr -> "未填写 ASR API Key，实时速记待命中（不影响本地录音）"
            isLocalOffline -> "端侧离线 SenseVoice 听讲中（零网络消耗 · 每 ${formatChunkLabel(settings.liveChunkSeconds)} 切分识别）"
            useWs -> "极速流式听讲中（${settings.liveAsrModel.ifBlank { "paraformer-realtime-v2" }} · 秒级出字）"
            else -> "实时听讲中（约每 ${formatChunkLabel(settings.liveChunkSeconds)} 整段识别，句尾自然切分）"
        }

        val resumeAnchors = if (classEndsAt == 0L) emptyList() else RecordedSpanMapper.computeSessionResumeAnchors(
            courseId = courseId,
            courseName = courseName,
            allCourses = AppRepository.courses.value,
            slots = AppRepository.slots.value,
            currentWeek = effectiveWeek,
            mergeEnabled = settings.mergeConsecutiveClasses,
            scheduledClassEndAtMillis = classEndsAt,
            sessionStartWallMs = nowMs
        )
        val scheduledBreaks = if (classEndsAt == 0L) emptyList() else
            com.kejipad.app.storage.ScheduledBreakContext.fromSchedule(
                courseId, AppRepository.courses.value, AppRepository.slots.value, effectiveWeek,
                settings.mergeConsecutiveClasses, nowMs, recordingClockZone
            )
        RecordingSessionManager.beginSession(
            courseId = courseId,
            courseName = courseName,
            teacher = teacher,
            room = room,
            scheduleDesc = scheduleDesc,
            plannedDurationSec = plannedSec,
            audioPath = file.absolutePath,
            liveEnabled = pcmStarted && settings.liveTranscriptEnabled,
            liveHint = liveHint,
            scheduledClassEndAtMillis = classEndsAt,
            nowMillis = nowMs,
            resumeAnchors = resumeAnchors,
            scheduledBreaks = scheduledBreaks,
            recordingClockZone = recordingClockZone,
            lecturePromptSnapshot = lecturePromptSnapshot
        )

        RecordingRecovery.begin(this, if (classEndsAt == 0L) Long.MAX_VALUE else classEndsAt)
        startLoops(courseName)
    }

    private fun startPcmRecorder(outFile: File, courseName: String, keywords: String): Boolean {
        val chunkDir = File(cacheDir, "live_chunks")
        val initialSettings = AppRepository.settings.value
        val rec = PcmToM4aRecorder(
            outM4aFile = outFile,
            chunkCacheDir = chunkDir,
            chunkDurationSecProvider = { AppRepository.settings.value.liveChunkSeconds },
            liveEnabledProvider = { RecordingSessionManager.state.value.liveTranscriptActive },
            chunkFallbackEnabledProvider = { !shouldUseRealtimeWsStream(AppRepository.settings.value) },
            audioSourceModeProvider = { AppRepository.settings.value.recordingAudioSource },
            audioEnhanceEnabledProvider = { AppRepository.settings.value.audioEnhanceEnabled },
            bitRateBps = initialSettings.audioBitrateKbps.coerceIn(32, 128) * 1000,
            onPcmFrame = { pcmBytes, length ->
                realtimeStream?.offerPcmFrame(pcmBytes, length)
            },
            onAudioLevelPeak = { peak ->
                RecordingSessionManager.reportPcmPeak(peak)
            },
            onChunkReady = { wavFile, chunkStartSec ->
                handleLiveChunk(wavFile, chunkStartSec, courseName, keywords)
            },
            onManualCutReady = { wavFile, chunkStartSec ->
                RecordingSessionManager.processManualCutAudioAndExtractQuestions(
                    wavFile = wavFile,
                    chunkStartSec = chunkStartSec,
                    courseName = courseName,
                    keywords = keywords
                )
            },
            onError = { err ->
                scope.launch(Dispatchers.Main) {
                    RecordingSessionManager.setError("录音编码中断：${err.message ?: "音频设备异常"}")
                    if (RecordingSessionManager.state.value.isRecording && !isStopping) {
                        stopRecordingAndProcess()
                    }
                }
            }
        )
        return if (rec.start()) {
            pcmRecorder = rec
            true
        } else {
            false
        }
    }

    private fun startRealtimeStream() {
        if (realtimeStream != null) return

        val stream = DashScopeRealtimeAsrStream(
            settingsProvider = { AppRepository.settings.value },
            elapsedSecProvider = { RecordingSessionManager.state.value.elapsedSec },
            onPartialSentence = { timeSec, text ->

                RecordingSessionManager.updateLivePartial(timeSec, text)
            },
            onFinalSentence = { timeSec, text ->
                RecordingSessionManager.pushLiveChunkResult(timeSec, text, emptyList())
                RecordingSessionManager.setLiveStatusHint("极速流式听讲中（最近更新于 ${formatDuration(timeSec)}）")
            },
            onStatusHint = { hint ->
                RecordingSessionManager.setLiveStatusHint(hint)
            }
        )
        realtimeStream = stream
        stream.start()
    }

    private fun stopRealtimeStream() {

        val s = realtimeStream
        realtimeStream = null
        s?.stop()
    }

    private fun startLiveChunkConsumer() {
        abortLiveChunkConsumer()
        // 新一轮录音前复位排空闸门，避免上一轮 SEALED 状态把本次分片全部丢弃
        RecordingSessionManager.resetDrainGate()
        val ch = boundedLiveChunks<LiveChunkTask> { dropped -> runCatching { dropped.wavFile.delete() } }
        liveChunkChannel = ch
        liveChunkConsumerJob = scope.launch(Dispatchers.IO) {
            for (task in ch) {
                try {
                    processSingleLiveChunk(task)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (err: Throwable) {
                    // 单个分片异常不得终止消费循环，否则停录排空会整段丢字
                    RecordingSessionManager.setLiveStatusHint("实时片段处理异常已跳过：${err.message?.take(36)}")
                    runCatching { task.wavFile.delete() }
                }
            }
        }
    }

    /**
     * 立即放弃排空（用于 onDestroy / 启动失败等非正常路径）：
     * 关闭生产端、取消消费者、清理残留临时 wav。
     */
    private fun abortLiveChunkConsumer() {
        val ch = liveChunkChannel
        liveChunkChannel = null
        ch?.close()
        while (true) {
            val residual = ch?.tryReceive()?.getOrNull() ?: break
            runCatching { residual.wavFile.delete() }
        }
        liveChunkConsumerJob?.cancel()
        liveChunkConsumerJob = null
        RecordingSessionManager.sealAfterDrain()
    }

    /**
     * 停录前排空：关闭生产端后等待消费者把已入队的尾段分片全部处理完，
     * 保证最后一段语音不丢；超时则强制取消并清理残留，绝不阻塞停录。
     *
     * @return true=完整排空；false=超时已强制取消
     */
    private suspend fun drainLiveChunkConsumerBeforeStop(timeoutMs: Long = RecordingSessionManager.DEFAULT_LIVE_CHUNK_DRAIN_TIMEOUT_MS): Boolean {
        val ch = liveChunkChannel ?: run {
            RecordingSessionManager.sealAfterDrain()
            return true
        }
        liveChunkChannel = null
        val consumer = liveChunkConsumerJob
        liveChunkConsumerJob = null
        RecordingSessionManager.beginDrain()
        return RecordingSessionManager.drainChannelBeforeStop(
            channel = ch,
            consumer = consumer,
            timeoutMs = timeoutMs,
            onResidual = { task -> runCatching { task.wavFile.delete() } }
        )
    }

    private fun handleLiveChunk(wavFile: File, chunkStartSec: Int, courseName: String, keywords: String) {
        val curSettings = AppRepository.settings.value
        val hasAsr = curSettings.asrEngineMode == "local_sherpa" ||
            curSettings.asrApiKey.isNotBlank() ||
            curSettings.asrApiSecret.isNotBlank()
        if (!hasAsr) {
            wavFile.delete()
            return
        }
        // 停录排空期间不再接受新分片：迟到分片必须丢弃，防止回写进已封存会话
        if (!RecordingSessionManager.canAcceptLiveChunk()) {
            wavFile.delete()
            return
        }
        val ch = liveChunkChannel
        if (ch == null || ch.trySend(LiveChunkTask(wavFile, chunkStartSec, courseName, keywords)).isFailure) {
            wavFile.delete()
        }
    }

    private suspend fun processSingleLiveChunk(task: LiveChunkTask) {
        val curSettings = AppRepository.settings.value
        val hasAsr = curSettings.asrEngineMode == "local_sherpa" ||
            curSettings.asrApiKey.isNotBlank() ||
            curSettings.asrApiSecret.isNotBlank()
        if (!hasAsr) {
            task.wavFile.delete()
            return
        }
        try {
            RecordingSessionManager.setLiveStatusHint("正在整理近 ${formatChunkLabel(curSettings.liveChunkSeconds)} 课堂语音...")
            val res = DeepSeekAndAsrClient.transcribeAudio(task.wavFile, curSettings, "${task.courseName}, ${task.keywords}")
            res.onSuccess { segs ->
                val mergedParagraph = segs.joinToString("") { it.text.trim() }.trim()
                val keyAnchors = emptyList<ExtractedKeyAnchor>()
                if (mergedParagraph.isNotBlank() || keyAnchors.isNotEmpty()) {
                    RecordingSessionManager.pushLiveChunkResult(
                        chunkStartSec = task.chunkStartSec,
                        paragraphText = mergedParagraph,
                        keyAnchors = keyAnchors
                    )
                }
                RecordingSessionManager.setLiveStatusHint("实时听讲中（最近更新于 ${formatDuration(task.chunkStartSec)}）")
            }.onFailure { err ->
                RecordingSessionManager.setLiveStatusHint("实时片段识别跳过：${err.message?.take(36)}")
            }
        } finally {
            task.wavFile.delete()
        }
    }

    private fun startFallbackMediaRecorder(outFile: File): Boolean {
        val st = AppRepository.settings.value
        val sources = PcmToM4aRecorder.resolveAudioSourcePriority(st.recordingAudioSource)
        val targetBitRate = st.audioBitrateKbps.coerceIn(32, 128) * 1000
        for (src in sources) {
            try {
                val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(this)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                mr.setAudioSource(src)
                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mr.setAudioSamplingRate(16_000)
                mr.setAudioEncodingBitRate(targetBitRate)
                mr.setAudioChannels(1)
                mr.setOutputFile(outFile.absolutePath)
                mr.setOnErrorListener { failed, _, _ ->
                    scope.launch(Dispatchers.Main) {
                        if (failed === fallbackMediaRecorder && RecordingSessionManager.state.value.isRecording && !isStopping) {
                            RecordingSessionManager.setError("录音设备中断，正在尝试保存已录部分")
                            stopRecordingAndProcess()
                        }
                    }
                }
                mr.prepare()
                mr.start()
                fallbackMediaRecorder = mr
                return true
            } catch (_: Exception) {
                runCatching { fallbackMediaRecorder?.release() }
                fallbackMediaRecorder = null
            }
        }
        return false
    }

    private fun togglePauseResume() {
        val cur = RecordingSessionManager.state.value
        if (!cur.isRecording) return
        val nextPaused = !cur.isPaused
        RecordingRecovery.touch(this,nextPaused)
        val nowMs = System.currentTimeMillis()
        val settings = AppRepository.settings.value
        if (nextPaused) {
            pcmRecorder?.setPaused(true)
            fallbackMediaRecorder?.let { mr -> runCatching { mr.pause() } }
            RecordingSessionManager.setPaused(true, nowMs, settings.autoResumeBreakEnabled)
            val updated = RecordingSessionManager.state.value
            if (updated.nextAutoResumeAtMillis > nowMs) {
                ClassAlarmScheduler.scheduleAutoResume(this, updated.nextAutoResumeAtMillis)
            }
            refreshStatusNotification(updated)
        } else {
            ClassAlarmScheduler.cancelAutoResume(this)
            pcmRecorder?.setPaused(false)
            fallbackMediaRecorder?.let { mr -> runCatching { mr.resume() } }
            RecordingSessionManager.setPaused(false, nowMs, settings.autoResumeBreakEnabled)
            refreshStatusNotification(RecordingSessionManager.state.value)
        }
    }

    private fun performAutoResumeFromBreak(nowMs: Long = System.currentTimeMillis()) {
        val cur = RecordingSessionManager.state.value
        val settings = AppRepository.settings.value
        if (!cur.isRecording || !cur.isPaused || cur.autoResumeCancelledThisPause || !settings.autoResumeBreakEnabled) {
            return
        }
        if (cur.nextAutoResumeAtMillis > 0L && nowMs + 5_000L < cur.nextAutoResumeAtMillis) {
            return
        }
        ClassAlarmScheduler.cancelAutoResume(this)
        pcmRecorder?.setPaused(false)
        fallbackMediaRecorder?.let { mr -> runCatching { mr.resume() } }
        RecordingSessionManager.setPaused(false, nowMs, settings.autoResumeBreakEnabled)
        RecordingRecovery.touch(this,false)
        val hhmm = RecordedSpanMapper.formatWallClockHHmm(nowMs)
        RecordingSessionManager.addBookmark("⏰ $hhmm 课间结束自动续录")
        if (settings.autoResumeVibrate) {
            vibrateBriefly(25L)
        }
        val after = RecordingSessionManager.state.value
        refreshStatusNotification(after, extraSuffix = "（已于 $hhmm 自动复录）")
    }

    private fun cancelAutoResumeForPause() {
        ClassAlarmScheduler.cancelAutoResume(this)
        RecordingSessionManager.cancelAutoResumeForCurrentPause()
        refreshStatusNotification(RecordingSessionManager.state.value)
    }

    private fun handleManualCutQuestion() {
        val cur = RecordingSessionManager.state.value
        if (!cur.isRecording || isStopping) {
            RecordingSessionManager.dismissManualCutDialog()
            return
        }
        if (!cur.manualCutDialog.visible) {
            RecordingSessionManager.beginManualCutDialog()
        }
        val rec = pcmRecorder
        if (rec != null && !cur.isPaused) {
            rec.requestManualCut()
        } else {
            val keywords = AppRepository.courses.value
                .find { it.id == cur.courseId || it.name == cur.courseName }
                ?.keywords.orEmpty()
            RecordingSessionManager.processManualCutAudioAndExtractQuestions(
                wavFile = null,
                chunkStartSec = cur.elapsedSec,
                courseName = cur.courseName,
                keywords = keywords
            )
        }
    }

    private fun vibrateBriefly(durationMs: Long) {
        runCatching {
            val effect = VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.vibrate(effect)
            }
        }
    }

    private fun refreshStatusNotification(st: RecordingUiState, extraSuffix: String = "") {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val text = when {
            st.isPaused && st.nextAutoResumeAtMillis > 0L ->
                "已暂停 · 将在 ${st.nextAutoResumeLabel} 自动续录"
            st.isPaused ->
                "已手动暂停（${formatDuration(st.elapsedSec)}）"
            else ->
                "${formatDuration(st.elapsedSec)} · 正在录音$extraSuffix"
        }
        nm.notify(
            NOTIFICATION_ID,
            buildNotification(
                courseName = st.courseName,
                contentText = text,
                isPaused = st.isPaused,
                autoResumeArmed = st.isPaused && st.nextAutoResumeAtMillis > 0L
            )
        )
    }

    private fun startLoops(courseName: String) {
        tickerJob?.cancel()

        tickerJob = scope.launch {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            while (isActive && RecordingSessionManager.state.value.isRecording) {
                delay(1000L)
                val st = RecordingSessionManager.state.value
                val nowMs = System.currentTimeMillis()
                if (!st.isPaused) {
                    RecordingSessionManager.tickSecond(nowMs)
                    val sec = st.elapsedSec + 1
                    if (sec % 15 == 0) RecordingRecovery.touch(this@ClassRecordingService,false)
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            courseName = courseName,
                            contentText = "${formatDuration(sec)} · " + when {
                                st.scheduledClassEndAtMillis in 1..nowMs -> "已到课表下课时间 · 仍在录音"
                                sec >= 3600 -> "已录超过 1 小时 · 不需要时请手动结束"
                                else -> "正在录音 · 手动结束"
                            },
                            isPaused = false,
                            autoResumeArmed = false
                        )
                    )
                } else {
                    RecordingSessionManager.tickWallClock(nowMs)
                    if (st.nextAutoResumeAtMillis > 0L &&
                        !st.autoResumeCancelledThisPause &&
                        AppRepository.settings.value.autoResumeBreakEnabled &&
                        nowMs >= st.nextAutoResumeAtMillis
                    ) {
                        performAutoResumeFromBreak(nowMs)
                    }
                }
            }
        }
    }

    private suspend fun stopRecordingAndProcess() {
        val audioFile: File?
        val lockedSemId: String
        val lockedSemName: String
        val lockedWeek: Int
        synchronized(this) {
            if (isStopping) return
            val recActive = RecordingSessionManager.state.value.isRecording
            audioFile = currentFile
            if (!recActive && audioFile == null) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }
            RecordingRecovery.clear(this)
            isStopping = true
            currentFile = null
            lockedSemId = recordingSemesterId
            lockedSemName = recordingSemesterName
            lockedWeek = recordingWeek
            recordingSemesterId = ""
            recordingSemesterName = ""
        }

        tickerJob?.cancel()

        RecordingSessionManager.dismissManualCutDialog()
        stopRealtimeStream()
        FloatingCaptionService.stop(this)
        ClassAlarmScheduler.cancelLegacyAutoStop(this)
        ClassAlarmScheduler.cancelAutoResume(this)

        // P0：先停录制器（此后不再产生新分片），再完整排空 liveChunkChannel，
        // 保证最后一段实时语音不被 closeLiveChunkConsumer() 当作残留直接删除。
        val stopWallMs = System.currentTimeMillis()
        val pcm = pcmRecorder.also { pcmRecorder = null }
        val fallback = fallbackMediaRecorder.also { fallbackMediaRecorder = null }
        withContext(Dispatchers.IO) {
            pcm?.stop()
            runCatching { fallback?.stop() }
            runCatching { fallback?.release() }
        }

        // 排空在 IO 线程进行，避免 ASR 网络回调阻塞主线程；带超时兜底，绝不阻塞停录。
        val drainedCompletely = try {
            withContext(Dispatchers.IO) {
                drainLiveChunkConsumerBeforeStop()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            abortLiveChunkConsumer()
            throw ce
        } catch (err: Throwable) {
            RecordingSessionManager.setLiveStatusHint("停录排空异常已兜底：${err.message?.take(36)}")
            abortLiveChunkConsumer()
            false
        }
        if (!drainedCompletely) {
            RecordingSessionManager.setLiveStatusHint("实时尾段排队超时，已安全丢弃剩余分片（完整录音不受影响）")
        }

        val finalSpans = RecordingSessionManager.finalizeSpansSnapshot(stopWallMs)
        val snapshot = RecordingSessionManager.state.value
        RecordingSessionManager.markRecordingStopped()

        if (audioFile == null || !audioFile.exists() || audioFile.length() == 0L) {
            if (audioFile != null && audioFile.exists() && audioFile.length() == 0L) {
                runCatching { audioFile.delete() }
            }
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            isStopping = false
            stopSelf()
            return
        }

        // B1：同步公开目录 + 写入占位笔记与 PendingTranscriptionJob，随即交由 WorkManager 持久化后台队列托管（防 ZUI 杀进程丢失）
        scope.launch(Dispatchers.IO) {
            try {
                enqueueBackgroundTranscription(
                    courseId = snapshot.courseId,
                    courseName = snapshot.courseName,
                    room = snapshot.room,
                    durationSec = snapshot.elapsedSec.coerceAtLeast(1),
                    audioFile = audioFile,
                    bookmarks = snapshot.bookmarks,
                    liveFeed = snapshot.liveFeed,
                    sessionNoteId = snapshot.sessionNoteId,
                    archivedTurnIds = snapshot.archivedQaTurnIds,
                    qaRecords = snapshot.qaHistory.filter { it.answerMarkdown.isNotBlank() && it.errorMsg == null }
                        .map { it.copy(isStreaming = false) },
                    trailingPartialSec = snapshot.livePartialSec,
                    trailingPartialText = snapshot.livePartialText,
                    recordedSpans = finalSpans,
                    scheduledBreaks = snapshot.scheduledBreaks,
                    lecturePromptSnapshot = snapshot.lecturePromptSnapshot,
                    targetSemesterId = lockedSemId,
                    targetSemesterName = lockedSemName,
                    targetWeek = lockedWeek
                )
            } finally {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                isStopping = false
                stopSelf()
            }
        }
    }

    private fun enqueueBackgroundTranscription(
        courseId: String,
        courseName: String,
        room: String,
        durationSec: Int,
        audioFile: File,
        bookmarks: List<com.kejipad.app.model.BookmarkAnchor>,
        liveFeed: List<com.kejipad.app.model.LiveFeedItem>,
        sessionNoteId: String = "",
        archivedTurnIds: Set<String> = emptySet(),
        qaRecords: List<com.kejipad.app.model.InClassQaEntry> = emptyList(),
        trailingPartialSec: Int = 0,
        trailingPartialText: String = "",
        recordedSpans: List<RecordedSpan> = emptyList(),
        scheduledBreaks: List<com.kejipad.app.model.ScheduledClassBreak> = emptyList(),
        lecturePromptSnapshot: com.kejipad.app.model.LecturePromptSnapshot? = null,
        targetSemesterId: String = "",
        targetSemesterName: String = "",
        targetWeek: Int = 0
    ) {
        val activeSem = AppRepository.activeSemester.value
        val semKey = targetSemesterId.ifBlank { targetSemesterName.ifBlank { activeSem.id } }
        val semName = targetSemesterName.ifBlank { activeSem.name }
        val semWeek = if (targetWeek > 0) targetWeek else AppRepository.resolveEffectiveWeek(activeSem)
        CourseStorageManager.syncToPublicDocuments(
            context = this,
            sourceFile = audioFile,
            semesterName = semName,
            courseName = courseName,
            mimeType = "audio/mp4"
        )

        val sizeMb = String.format(Locale.US, "%.2f MB", audioFile.length() / (1024f * 1024f))
        val sessionStartWall = recordedSpans.firstOrNull()?.wallStartMs ?: System.currentTimeMillis()
        val capturedZone = java.time.ZoneId.systemDefault()
        val capturedDay = java.time.Instant.ofEpochMilli(sessionStartWall).atZone(capturedZone).toLocalDate()
        val createdAt = SimpleDateFormat("yyyy-MM-dd E HH:mm", Locale.CHINA).format(Date(sessionStartWall))
        val noteId = sessionNoteId.ifBlank { "n_${UUID.randomUUID().toString().take(8)}" }

        val speechOnly = liveFeed
            .filter { it.type == LiveFeedType.SPEECH }
            .sortedBy { it.timeSec }
            .map { TranscriptSegment(it.timeSec, it.text) }
        val baseSegments = speechOnly.ifEmpty {
            liveFeed
                .filter { it.type != LiveFeedType.MANUAL }
                .sortedBy { it.timeSec }
                .map { TranscriptSegment(it.timeSec, it.text) }
        }
        val cleanTrailing = trailingPartialText.trim()
        val liveSegments = if (cleanTrailing.isNotBlank() && baseSegments.lastOrNull()?.text != cleanTrailing) {
            baseSegments + TranscriptSegment(trailingPartialSec.coerceAtLeast(0), cleanTrailing)
        } else {
            baseSegments
        }

        // 若课中已提前手动归档过会话组，则保留已归档组，并仅把尚未手动保存过的课堂提问自动追加为一个独立会话组
        val prevNote = AppRepository.allNotesWithSemester().firstOrNull { it.second.id == noteId }?.second
        val existingSessions = prevNote?.aiStudySessions.orEmpty()
        val unarchivedTurns = qaRecords.filter { it.id !in archivedTurnIds }
        val mergedSessions = if (unarchivedTurns.isNotEmpty()) {
            val timeLabel = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date())
            val titleSample = unarchivedTurns.first().question.trim().take(20).ifBlank { "课中随堂速查" }
            existingSessions + AiStudySession(
                id = "sess_${UUID.randomUUID().toString().take(8)}",
                title = "课中：$titleSample",
                createdAtText = timeLabel,
                turns = unarchivedTurns
            )
        } else {
            existingSessions
        }

        // P0：上次录音被系统杀进程时遗留的实时分片恢复结果，本次停录落盘时补写进笔记
        val orphanRecoveryMarkdown = RecordingSessionManager.consumeOrphanRecoveryMarkdown()

        val matchedCourse = if (courseId.startsWith(LECTURE_ID_PREFIX)) null else
            AppRepository.courses.value.firstOrNull { it.id == courseId }
                ?: AppRepository.courses.value.firstOrNull { it.name.trim() == courseName.trim() }
        val effectiveSpans = recordedSpans.ifEmpty { prevNote?.recordedSpans.orEmpty() }
        val consecutiveAnchors = if (matchedCourse != null) {
            ClassAlarmScheduler.computeConsecutiveBoundaryAnchors(
                course = matchedCourse,
                allCourses = AppRepository.courses.value,
                currentWeek = semWeek,
                mergeEnabled = AppRepository.settings.value.mergeConsecutiveClasses,
                recordedSpans = effectiveSpans
            )
        } else emptyList()
        val mergedAnchors = (bookmarks + consecutiveAnchors)
            .distinctBy { it.timeSec to it.label }
            .sortedBy { it.timeSec }

        val placeholderNote = ClassNote(
            scheduleCourseId = courseId,
            lessonDate = capturedDay.toString(),
            id = noteId,
            courseName = courseName,
            title = prevNote?.title ?: "第 $semWeek 周 · $courseName 课堂笔记",
            createdAtText = prevNote?.createdAtText?.ifBlank { createdAt } ?: createdAt,
            room = room,
            audioPath = audioFile.absolutePath,
            durationSec = durationSec,
            sizeMb = sizeMb,
            status = "后台队列转写中…",
            metricsText = "录音已保存（$sizeMb）· 已交给 WorkManager 持久化队列处理",
            summaryMarkdown = listOfNotNull(prevNote?.knowledgeSummary(), orphanRecoveryMarkdown)
                .filter { it.isNotBlank() }.joinToString("\n\n"),
            lectureRecordMarkdown = prevNote?.lectureRecordMarkdown.orEmpty(),
            classAffairsMarkdown = prevNote?.classAffairsMarkdown.orEmpty(),
            anchors = (prevNote?.anchors.orEmpty() + mergedAnchors).distinct().sortedBy { it.timeSec },
            transcript = liveSegments.ifEmpty { prevNote?.transcript.orEmpty() },
            aiQaRecords = prevNote?.aiQaRecords.orEmpty(),
            aiStudySessions = mergedSessions,
            attachments = (prevNote?.attachments.orEmpty() + RecordingSessionManager.state.value.attachments).distinctBy { it.id },
            recordedSpans = effectiveSpans,
            // Explicit in-class archives and existing edits must stay visible independently of ASR.
            recordingKnowledge = prevNote?.recordingKnowledge
                ?: if (prevNote?.isKnowledgeNote() == true) RecordingKnowledge.MANUAL else RecordingKnowledge.PENDING,
            savedAtMillis = prevNote?.savedAtMillis ?: 0L,
            lecturePromptSnapshot = lecturePromptSnapshot ?: prevNote?.lecturePromptSnapshot
        )
        val persisted = AppRepository.persistRecordedTranscription(
            this,
            semKey,
            placeholderNote,
            PendingTranscriptionJob(
                noteId = noteId,
                semesterId = activeSem.id.takeIf { targetSemesterId.isBlank() } ?: targetSemesterId,
                semesterName = semName,
                courseId = courseId,
                courseName = courseName,
                room = room,
                audioPath = audioFile.absolutePath,
                durationSec = durationSec,
                week = semWeek,
                state = "PENDING",
                updatedAt = System.currentTimeMillis(),
                scheduledBreaks = scheduledBreaks,
                academicTaskZoneId = capturedZone.id.takeIf { courseId.isNotBlank() && recordedSpans.isNotEmpty() }.orEmpty()
            )
        )
        if (!persisted) return
        RecordingSessionManager.updatePipeline("已入后台持久化队列，即使切出或锁屏也能稳妥完成总结", 0.35f)
        TranscribeAndSummarizeWorker.enqueue(this, noteId)
    }

    private fun acquireWakeLock(timeoutMs: Long = 3 * 60 * 60 * 1000L) {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KeJiPad::ClassRecordingLock").apply {
            acquire(timeoutMs)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun buildProcessingNotification(courseName: String): Notification {
        val mainPi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("正在转写与整理笔记…")
            .setContentText("《$courseName》录音已安全保存，正在后台识别与整理知识提纲")
            .setOngoing(true)
            .setContentIntent(mainPi)
            .build()
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "课堂自动录音服务", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "保持课中息屏稳定录制 .m4a 音频"
                }
            )
        }
    }

    private fun buildNotification(
        courseName: String,
        contentText: String,
        isPaused: Boolean = false,
        autoResumeArmed: Boolean = false
    ): Notification {
        val mainPi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val bookmarkPi = PendingIntent.getService(
            this, 1, Intent(this, ClassRecordingService::class.java).apply { action = ACTION_BOOKMARK },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getService(
            this, 2, Intent(this, ClassRecordingService::class.java).apply { action = ACTION_STOP_AND_PROCESS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resumePi = PendingIntent.getService(
            this, 3, Intent(this, ClassRecordingService::class.java).apply { action = ACTION_PAUSE_RESUME },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelAutoPi = PendingIntent.getService(
            this, 4, Intent(this, ClassRecordingService::class.java).apply { action = ACTION_CANCEL_AUTO_RESUME },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (isPaused) "课间暂停中：《$courseName》" else "正在录制：《$courseName》")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(mainPi)

        if (isPaused) {
            builder.addAction(0, "▶ 恢复录音", resumePi)
            if (autoResumeArmed) {
                builder.addAction(0, "取消自动续录", cancelAutoPi)
            }
            builder.addAction(0, "结束并总结", stopPi)
        } else {
            builder.addAction(0, "★ 标重点", bookmarkPi)
            builder.addAction(0, "结束并总结", stopPi)
        }
        return builder.build()
    }

    private fun formatDuration(sec: Int): String = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)

    private fun formatChunkLabel(sec: Int): String = when {
        sec % 60 == 0 -> "${sec / 60} 分钟"
        else -> "$sec 秒"
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val session = RecordingSessionManager.state.value
        if (session.isRecording && !isStopping) {
            runCatching { RecordingRecovery.touch(this, session.isPaused) }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isStopping = true
        currentFile = null
        recordingSemesterId = ""
        recordingSemesterName = ""
        tickerJob?.cancel()

        RecordingSessionManager.dismissManualCutDialog()
        // 进程被系统回收：不排空，直接放弃并清理残留临时 wav（完整 .m4a 不受影响）
        abortLiveChunkConsumer()
        stopRealtimeStream()
        FloatingCaptionService.stop(this)
        scope.cancel()

        val rec = pcmRecorder
        pcmRecorder = null
        runCatching { rec?.stop() }

        val mr = fallbackMediaRecorder
        fallbackMediaRecorder = null
        runCatching { mr?.stop() }
        runCatching { mr?.release() }

        if (RecordingSessionManager.state.value.isRecording) {
            RecordingSessionManager.markRecordingStopped()
        }
        if (RecordingSessionManager.state.value.pipelineStatus != null) {
            RecordingSessionManager.updatePipeline(null, 0f)
        }
        releaseWakeLock()
        com.kejipad.app.widget.RecorderWidget.refresh(this)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "class_recording_channel"
        private const val NOTIFICATION_ID = 20261
        const val ACTION_START = "com.kejipad.app.REC_START"
        const val ACTION_PAUSE_RESUME = "com.kejipad.app.REC_PAUSE_RESUME"
        private const val ACTION_SET_WIDGET_PAUSED = "com.kejipad.app.REC_WIDGET_SET_PAUSED"
        private const val EXTRA_WIDGET_SESSION = "extra_widget_session"
        private const val EXTRA_WIDGET_PAUSE = "extra_widget_pause"
        const val ACTION_AUTO_RESUME_FROM_BREAK = "com.kejipad.app.REC_AUTO_RESUME_BREAK"
        const val ACTION_CANCEL_AUTO_RESUME = "com.kejipad.app.REC_CANCEL_AUTO_RESUME"
        const val ACTION_BOOKMARK = "com.kejipad.app.REC_BOOKMARK"
        const val ACTION_TOGGLE_LIVE = "com.kejipad.app.REC_TOGGLE_LIVE"
        const val ACTION_MANUAL_CUT_QUESTION = "com.kejipad.app.REC_MANUAL_CUT_QUESTION"
        const val ACTION_STOP_AND_PROCESS = "com.kejipad.app.REC_STOP_PROCESS"

        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_COURSE_NAME = "extra_course_name"
        const val EXTRA_TEACHER = "extra_teacher"
        const val EXTRA_ROOM = "extra_room"
        const val EXTRA_END_TIME = "extra_end_time"
        const val EXTRA_SCHEDULE_DESC = "extra_schedule_desc"
        private const val EXTRA_PROMPT_SEMESTER_ID = "extra_prompt_semester"
        private const val EXTRA_PROMPT_WEEK = "extra_prompt_week"

        private fun recordingDenied(context: Context) {
            if (RecordingSessionManager.state.value.isRecording) return
            val message = "系统未允许启动麦克风，尚未录音。请解锁并在录音台点击开始。"
            RecordingSessionManager.setError(message)
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
        }

        fun startRecording(
            context: Context,
            courseId: String,
            courseName: String,
            teacher: String,
            room: String,
            endTime: String,
            scheduleDesc: String,
            promptSemesterId: String? = null,
            promptWeek: Int = 0
        ): Boolean {
            if (RecordingSessionManager.state.value.isRecording) return false
            RecordingSessionManager.setError(null)
            val intent = Intent(context, ClassRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_COURSE_ID, courseId)
                putExtra(EXTRA_COURSE_NAME, courseName)
                putExtra(EXTRA_TEACHER, teacher)
                putExtra(EXTRA_ROOM, room)
                putExtra(EXTRA_END_TIME, endTime)
                putExtra(EXTRA_SCHEDULE_DESC, scheduleDesc)
                if (promptSemesterId != null && promptWeek in 1..30) {
                    putExtra(EXTRA_PROMPT_SEMESTER_ID, promptSemesterId)
                    putExtra(EXTRA_PROMPT_WEEK, promptWeek)
                }
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: RuntimeException) {
                if (e !is SecurityException && e !is IllegalStateException) throw e
                recordingDenied(context)
                false
            }
        }

        internal fun setWidgetPaused(context: Context, sessionId: String?, pause: Boolean): Boolean {
            val current = RecordingSessionManager.state.value
            if (!com.kejipad.app.widget.allowRecordingWidgetAction(
                current.isRecording, current.sessionNoteId, sessionId, current.isPaused, pause
            )) return false
            return runCatching {
                context.startService(Intent(context, ClassRecordingService::class.java).apply {
                    action = ACTION_SET_WIDGET_PAUSED
                    putExtra(EXTRA_WIDGET_SESSION, sessionId)
                    putExtra(EXTRA_WIDGET_PAUSE, pause)
                }) != null
            }.getOrDefault(false)
        }

        fun togglePause(context: Context) {
            if (!RecordingSessionManager.state.value.isRecording) return
            runCatching {
                context.startService(Intent(context, ClassRecordingService::class.java).apply { action = ACTION_PAUSE_RESUME })
            }
        }

        fun autoResumeFromBreak(context: Context) {
            if (!RecordingSessionManager.state.value.isRecording) return
            runCatching {
                context.startService(Intent(context, ClassRecordingService::class.java).apply { action = ACTION_AUTO_RESUME_FROM_BREAK })
            }
        }

        fun cancelAutoResume(context: Context) {
            if (!RecordingSessionManager.state.value.isRecording) return
            runCatching {
                context.startService(Intent(context, ClassRecordingService::class.java).apply { action = ACTION_CANCEL_AUTO_RESUME })
            }
        }

        fun toggleLiveTranscript(context: Context) {
            if (!RecordingSessionManager.state.value.isRecording) return
            runCatching {
                context.startService(Intent(context, ClassRecordingService::class.java).apply { action = ACTION_TOGGLE_LIVE })
            }
        }

        fun triggerManualCutQuestion(context: Context) {
            val st = RecordingSessionManager.state.value
            if (!st.isRecording) return
            RecordingSessionManager.beginManualCutDialog()
            runCatching {
                context.startService(Intent(context, ClassRecordingService::class.java).apply {
                    action = ACTION_MANUAL_CUT_QUESTION
                })
            }.onFailure {
                RecordingSessionManager.processManualCutAudioAndExtractQuestions(
                    wavFile = null,
                    chunkStartSec = st.elapsedSec,
                    courseName = st.courseName,
                    keywords = AppRepository.courses.value
                        .find { c -> c.id == st.courseId || c.name == st.courseName }
                        ?.keywords.orEmpty()
                )
            }
        }

        fun stopAndProcess(context: Context) {
            if (!RecordingSessionManager.state.value.isRecording) return
            runCatching {
                context.startService(Intent(context, ClassRecordingService::class.java).apply { action = ACTION_STOP_AND_PROCESS })
            }
        }

        fun shouldUseRealtimeWsStream(settings: AppSettings): Boolean {
            if (settings.asrEngineMode == "local_sherpa") return false
            return settings.liveAsrMode != "chunk_http" &&
                DashScopeRealtimeAsrStream.isDashScopeCompatible(settings.asrBaseUrl) &&
                settings.asrApiKey.isNotBlank()
        }

        /**
         * 课间不断录阶段小结：不中断底层 .m4a 录音，仅读取截至此刻已经识别的实时文字与重点，
         * 由 DeepSeek 整理上半节背诵结构化提纲，供课间立刻预览。
         */
        suspend fun generateBreakSnapshotSummary(context: Context): Result<String> {
            AppRepository.ensureInitialized(context)
            val snap = RecordingSessionManager.state.value
            if (snap.isGeneratingBreakSummary) {
                return Result.failure(IllegalStateException("正在整理上半节要点，请稍候..."))
            }
            val settings = AppRepository.settings.value
            val courseKeywords = AppRepository.courses.value
                .find { it.id == snap.courseId || it.name == snap.courseName }
                ?.keywords.orEmpty()

            val orderedSegments = snap.liveFeed
                .filter { it.type == LiveFeedType.SPEECH }
                .sortedBy { it.timeSec }
                .map { TranscriptSegment(it.timeSec, it.text) }
                .toMutableList()
            if (snap.livePartialText.isNotBlank()) {
                orderedSegments.add(TranscriptSegment(snap.livePartialSec, snap.livePartialText))
            }
            if (orderedSegments.isEmpty()) {
                return Result.failure(IllegalStateException("当前尚未捕获到足够的实时语音文本，请先等待老师讲课或检查 ASR 配置"))
            }

            RecordingSessionManager.setBreakSummaryLoading(true)
            val res = DeepSeekAndAsrClient.summarizeWithDeepSeek(
                courseName = snap.courseName,
                keywords = courseKeywords,
                transcriptText = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(
                    orderedSegments, breakRanges = RecordingSessionManager.scheduledBreakAudioRanges(snap)
                ),
                bookmarks = snap.bookmarks,
                settings = snap.lecturePromptSnapshot?.applyTo(settings) ?: settings
            )
            return res.onSuccess { md ->
                val stamp = String.format(Locale.US, "%02d:%02d:%02d", snap.elapsedSec / 3600, (snap.elapsedSec % 3600) / 60, snap.elapsedSec % 60)
                RecordingSessionManager.setBreakSummaryResult(md, stamp)
            }.onFailure {
                RecordingSessionManager.setBreakSummaryLoading(false)
            }
        }
    }
}
