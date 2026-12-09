package com.kejipad.app.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.service.RecordingSessionManager
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 持久化后台转写与总结 Worker：
 * 即使下课后系统杀死 App 进程，重启/恢复网络后 WorkManager 仍会自动拉起，
 * 并通过 PendingTranscriptionJob 中保存的 dashScopeTaskId 实现断点续轮询，防丢笔记。
 */
class TranscribeAndSummarizeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        AppRepository.ensureInitialized(ctx)

        val noteId = inputData.getString(KEY_NOTE_ID).orEmpty()
        if (noteId.isBlank()) return Result.failure()

        val job = AppRepository.getPendingJob(noteId) ?: return Result.success()
        val audioFile = File(job.audioPath)
        val settings = AppRepository.settings.value
        val course = AppRepository.semesters.value
            .find { it.id == job.semesterId || it.name == job.semesterName }
            ?.courses?.find { it.id == job.courseId }
            ?: AppRepository.courses.value.find { it.id == job.courseId }
        val keywords = course?.keywords.orEmpty()

        val existingNote = AppRepository.allNotesWithSemester()
            .firstOrNull { it.second.id == noteId }?.second
        val fallbackLiveSegments = existingNote?.transcript.orEmpty()
        val bookmarks = existingNote?.anchors.orEmpty()
        val sizeMb = if (audioFile.exists()) {
            String.format(Locale.US, "%.2f MB", audioFile.length() / (1024f * 1024f))
        } else {
            existingNote?.sizeMb ?: "0.0 MB"
        }
        val createdAt = existingNote?.createdAtText?.ifBlank { null }
            ?: SimpleDateFormat("yyyy-MM-dd E HH:mm", Locale.CHINA).format(Date())

        if (!audioFile.exists() || audioFile.length() == 0L) {
            val failedNote = (existingNote ?: ClassNote(
                id = noteId,
                courseName = job.courseName,
                title = "第 ${job.week} 周 · ${job.courseName} 课堂录音",
                createdAtText = createdAt,
                room = job.room,
                audioPath = job.audioPath,
                durationSec = job.durationSec,
                sizeMb = sizeMb
            )).copy(
                status = "录音缺失",
                metricsText = "未找到本地录音文件，请检查「文件库」",
                summaryMarkdown = "### 未找到本地录音文件\n\n对应路径 `${job.audioPath}` 不存在或为空。"
            )
            AppRepository.addOrUpdateNoteInSemester(ctx, job.semesterId.ifBlank { job.semesterName }, failedNote)
            AppRepository.removePendingJob(ctx, noteId)
            RecordingSessionManager.updatePipeline(null, 0f)
            return Result.failure()
        }

        RecordingSessionManager.updatePipeline("1/2 后台正在进行高精度语音转写（支持断点续传）...", 0.35f)
        val asrRes = DeepSeekAndAsrClient.transcribeAudio(
            audioFile = audioFile,
            settings = settings,
            courseKeywords = keywords,
            existingTaskId = job.dashScopeTaskId,
            onTaskSubmitted = { tid ->
                AppRepository.upsertPendingJob(
                    ctx,
                    job.copy(
                        dashScopeTaskId = tid,
                        state = "POLLING",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        )

        if (asrRes.isFailure) {
            val err = asrRes.exceptionOrNull()
            val errDetail = err?.message.orEmpty()
            val retryable = err is IOException || err is SocketTimeoutException ||
                errDetail.contains("HTTP 5") ||
                errDetail.contains("超时")
            if (retryable && runAttemptCount < 4) {
                AppRepository.upsertPendingJob(
                    ctx,
                    job.copy(
                        state = "RETRYING",
                        lastError = errDetail.ifBlank { "网络波动" },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                RecordingSessionManager.updatePipeline(null, 0f)
                return Result.retry()
            }

            if (fallbackLiveSegments.isEmpty()) {
                val errMsg = errDetail.ifBlank { "ASR 未配置或转写失败" }
                val failNote = (existingNote ?: ClassNote(
                    id = noteId,
                    courseName = job.courseName,
                    title = "第 ${job.week} 周 · ${job.courseName} 课堂录音",
                    createdAtText = createdAt,
                    room = job.room,
                    audioPath = audioFile.absolutePath,
                    durationSec = job.durationSec,
                    sizeMb = sizeMb,
                    anchors = bookmarks
                )).copy(
                    status = "待转写/可重试",
                    metricsText = "录音已保存（$sizeMb）· $errMsg",
                    summaryMarkdown = "### 录音已安全保存（转写暂未完成）\n\n原因：$errMsg\n\n请在「设置」确认 ASR 配置及网络后，点击上方 **后台重试转写** 或 **重写提纲**。"
                )
                AppRepository.addOrUpdateNoteInSemester(ctx, job.semesterId.ifBlank { job.semesterName }, failNote)
                AppRepository.upsertPendingJob(
                    ctx,
                    job.copy(state = "FAILED", lastError = errMsg, updatedAt = System.currentTimeMillis())
                )
                RecordingSessionManager.updatePipeline(null, 0f)
                return Result.failure()
            }
        }

        val fullAsrSegments = if (asrRes.isSuccess) asrRes.getOrDefault(emptyList()) else emptyList()
        val usedFullAsr = fullAsrSegments.isNotEmpty()
        val segments = if (usedFullAsr) fullAsrSegments else fallbackLiveSegments
        val rawTranscript = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(segments)
        val ocrNotesBlock = DeepSeekAndAsrClient.formatSlidesOcrBlock(existingNote?.attachments.orEmpty())

        RecordingSessionManager.updatePipeline("2/2 正在基于原始逐字稿生成「课堂记录」与「背诵提纲」...", 0.72f)
        val transcriptTag = if (usedFullAsr) {
            "${settings.asrModel.substringAfterLast('/')} 全量高精度转写"
        } else {
            "实时流式兜底文稿"
        }
        val baseNote = (existingNote ?: ClassNote(
            id = noteId,
            courseName = job.courseName,
            title = "第 ${job.week} 周 · ${job.courseName} 课堂笔记",
            createdAtText = createdAt,
            room = job.room,
            audioPath = audioFile.absolutePath,
            durationSec = job.durationSec,
            sizeMb = sizeMb,
            anchors = bookmarks
        )).copy(
            title = existingNote?.title?.takeIf { !it.endsWith("课堂录音") }
                ?: "第 ${job.week} 周 · ${job.courseName} 课堂笔记",
            transcript = segments.ifEmpty { listOf(TranscriptSegment(0, rawTranscript)) }
        )

        val dualOut = DeepSeekAndAsrClient.generateDualLectureDocuments(
            courseName = job.courseName,
            keywords = keywords,
            transcriptText = rawTranscript,
            bookmarks = bookmarks,
            settings = settings,
            ocrNotesBlock = ocrNotesBlock,
            onRecordDone = { recRes ->
                recRes.onSuccess { recMd ->
                    AppRepository.addOrUpdateNoteInSemester(
                        ctx,
                        job.semesterId.ifBlank { job.semesterName },
                        baseNote.copy(
                            status = "课堂记录已就绪，提炼背诵提纲中…",
                            metricsText = "$transcriptTag · ${settings.deepseekModel} 生成中 · $sizeMb",
                            lectureRecordMarkdown = recMd
                        )
                    )
                }
                RecordingSessionManager.updatePipeline("2/2 课堂记录已保存，正在提炼「背诵提纲」...", 0.88f)
            }
        )

        val sumRes = dualOut.summaryResult
        val recRes = dualOut.recordResult
        val summaryMd = sumRes.getOrElse { err ->
            "### 逐字稿已生成（背诵提纲生成失败）\n\n原因：${err.message}\n\n请在设置中检查总结大模型 Key 后点击 **重写提纲**。"
        }
        val recordMd = recRes.getOrElse { err ->
            existingNote?.lectureRecordMarkdown?.takeIf { it.isNotBlank() }
                ?: "### 课堂记录暂未完成\n\n原因：${err.message}\n\n可进入「课堂记录」点击 **重写记录** 重试。"
        }
        val finalStatus = when {
            sumRes.isSuccess && recRes.isSuccess -> "双文档已总结"
            sumRes.isSuccess -> "背诵提纲已总结"
            recRes.isSuccess -> "课堂记录已总结"
            else -> "ASR 已转写"
        }

        val finalNote = baseNote.copy(
            status = finalStatus,
            metricsText = "$transcriptTag · ${settings.deepseekModel} 总结 · $sizeMb",
            summaryMarkdown = summaryMd,
            lectureRecordMarkdown = recordMd
        )
        AppRepository.addOrUpdateNoteInSemester(ctx, job.semesterId.ifBlank { job.semesterName }, finalNote)
        AppRepository.removePendingJob(ctx, noteId)
        RecordingSessionManager.updatePipeline(null, 1f)
        return Result.success()
    }

    private fun formatDuration(sec: Int): String = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)

    companion object {
        const val KEY_NOTE_ID = "key_note_id"

        fun enqueue(context: Context, noteId: String) {
            val req = OneTimeWorkRequestBuilder<TranscribeAndSummarizeWorker>()
                .setInputData(workDataOf(KEY_NOTE_ID to noteId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .addTag("kejipad_transcribe_$noteId")
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("kejipad_transcribe_$noteId", ExistingWorkPolicy.REPLACE, req)
        }
    }
}
