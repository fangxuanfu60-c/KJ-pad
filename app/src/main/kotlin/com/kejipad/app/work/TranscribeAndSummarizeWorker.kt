package com.kejipad.app.work

import android.content.Context
import com.kejipad.app.ui.notes.NoteBatchWorker
import com.kejipad.app.ui.notes.TRANSCRIBE
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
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
import com.kejipad.app.data.AcademicTaskStore
import com.kejipad.app.model.academicTaskSignals
import com.kejipad.app.model.stripAcademicTaskEvidence
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.RecordingKnowledge
import com.kejipad.app.model.RecordingRecognition
import com.kejipad.app.model.classifyCompletedRecognition
import com.kejipad.app.model.isKnowledgeNote
import com.kejipad.app.model.knowledgeSummary
import com.kejipad.app.model.withRecordingOutcome
import com.kejipad.app.model.organized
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
        val sem = AppRepository.semesters.value.firstOrNull { semester -> semester.notes.any { it.id == noteId } }
            ?: return Result.failure(workDataOf("reason" to "课堂已移除"))
        var note = sem.notes.first { it.id == noteId }
        val audio = File(job.audioPath)
        val settings = AppRepository.settings.value
        val keywords = sem.courses.find { it.id == job.courseId || it.name == job.courseName }?.keywords.orEmpty()
        val dir = com.kejipad.app.ai.resolveLectureCheckpointDir(ctx.filesDir, ctx.cacheDir, noteId)
        val long = job.durationSec >= 1800 || audio.length() > 16000000
        val keepPriorEdits = note.recordingKnowledge == RecordingKnowledge.MANUAL ||
            (note.recordingKnowledge == null && note.isKnowledgeNote())
        fun update(state: String, error: String = "") {
            AppRepository.changePendingAudioJob(ctx, noteId, job.audioPath) { current ->
                current.copy(state = state, lastError = error, updatedAt = System.currentTimeMillis())
            }
        }
        suspend fun phase(text: String) {
            reportLecture(text, long)
            RecordingSessionManager.updatePipeline(text, 0f)
        }
        suspend fun save(after: ClassNote) {
            currentCoroutineContext().ensureActive()
            val latest = AppRepository.findNoteById(note.id) ?: error("课堂已变更")
            if (latest.copy(title = note.title) != note) error("课堂已变更")
            val merged = if (latest.title == note.title) after else after.copy(title=latest.title)
            if (!AppRepository.commitOrganizedNote(ctx,sem.id,latest,merged)) error("课堂已变更")
            note = merged.organized()
        }
        var warning = job.lastError.takeIf { it.startsWith("空白分段") }.orEmpty()
        var silentNote = note.metricsText.split(" · ").firstOrNull { it.startsWith("静音跳过") }.orEmpty()
        var transcribed = job.state == "ASR_DONE" && note.transcript.isNotEmpty()
        try {
            if (!transcribed) {
                check(audio.isFile && audio.length() > 0 && note.audioPath == job.audioPath) { "录音缺失或已变更" }
                phase(if (job.dashScopeTaskId.isBlank()) "正在转写 · ${formatDuration(job.durationSec)}" else "继续查询云端转写")
                var last = 0
                var timestamped = false
                val blankRanges = mutableListOf<com.kejipad.app.ai.BlankAsrRange>()
                val result = DeepSeekAndAsrClient.transcribeAudio(
                    audio, settings, keywords, existingTaskId = job.dashScopeTaskId,
                    onTaskSubmitted = { tid ->
                        AppRepository.changePendingAudioJob(ctx, noteId, job.audioPath) { current ->
                            current.copy(dashScopeTaskId = tid, state = "POLLING", updatedAt = System.currentTimeMillis())
                        }
                        setProgressAsync(workDataOf("updated" to System.currentTimeMillis(),"phase" to "已上传 · 等待云端转写"))
                    },
                    checkpoint = dir,
                    onTimestampedResult = { timestamped = true },
                    onBlankRange = { blankRanges.add(it) },
                    onProgress = { sec ->
                        if (sec < 0) {
                            setProgressAsync(workDataOf("updated" to System.currentTimeMillis(),"phase" to "云端转写中 · 已等待 " + formatDuration(-sec)))
                        } else if (sec - last >= 15) {
                            last = sec
                            setProgressAsync(workDataOf("updated" to System.currentTimeMillis(),"phase" to "已转写 · ${formatDuration(sec)} / ${formatDuration(job.durationSec)}"))
                        }
                    })
                when (classifyCompletedRecognition(result)) {
                    RecordingRecognition.RETRY -> throw checkNotNull(result.exceptionOrNull())
                    RecordingRecognition.NO_SPEECH -> {
                        check(blankRanges.none { !it.silent }) { "有分段未识别，原音已保留，可重试" }
                        val after = note.withRecordingOutcome(RecordingKnowledge.NO_SPEECH)
                        val reason = "未识别到有效语音 · 原音已保留"
                        save(after.copy(status = if (after.recordingKnowledge == RecordingKnowledge.NO_SPEECH) reason else note.status))
                        AppRepository.changePendingAudioJob(ctx, noteId, job.audioPath) { null }
                        return Result.success(workDataOf("detail" to reason))
                    }
                    RecordingRecognition.CONTENT -> Unit
                }
                val segments = result.getOrThrow()
                val reviewed = com.kejipad.app.ai.reviewAsrRanges(segments, job.durationSec, blankRanges, timestamped)
                warning = com.kejipad.app.ai.formatBlankRangesWarning(reviewed)
                silentNote = com.kejipad.app.ai.formatSilentRangesSummary(reviewed)
                val asrMetrics = listOf(warning, silentNote).filter(String::isNotBlank).joinToString(" · ")
                save(note.withRecordingOutcome(RecordingKnowledge.TRANSCRIPT).copy(
                    transcript = segments, summaryMarkdown = note.knowledgeSummary(),
                    status = "已转写，整理中", metricsText = asrMetrics))
                update("ASR_DONE", warning)
                transcribed = true
            }
            val breakRanges = if (note.audioPath == job.audioPath && note.scheduleCourseId == job.courseId) {
                com.kejipad.app.storage.ScheduledBreakContext.audioRanges(job.scheduledBreaks, note.recordedSpans)
            } else emptyList()
            val raw = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(note.transcript, breakRanges = breakRanges)
            // Short, recognized speech can be a useful source; only skip speculative AI expansion.
            if (com.kejipad.app.ai.ClassroomAskClient.countEffectiveTranscriptChars(raw) < 12) {
                val detail = "简短逐字稿已收录 · 未扩写"
                save(note.copy(status = detail))
                AppRepository.changePendingAudioJob(ctx, noteId, job.audioPath) { null }
                return Result.success(workDataOf("detail" to detail))
            }
            phase("正在处理课件")
            val slides = DeepSeekAndAsrClient.ensureSlideAttachmentsAnalyzed(note.attachments, note.courseName,
                keywords,note.transcript,note.recordedSpans.firstOrNull()?.wallStartMs,settings)
            if (slides != note.attachments) save(note.copy(attachments = slides))
            val contentSettings = com.kejipad.app.model.CoursePromptPolicy.forNote(settings, sem, note)
            val taskCourse = sem.courses.singleOrNull { it.id == job.courseId }.takeIf {
                job.academicTaskZoneId.isNotBlank() && job.semesterId == sem.id &&
                    job.audioPath == note.audioPath && note.scheduleCourseId == job.courseId &&
                    note.derivedFromNoteId == null && warning.isBlank()
            }
            val output = DeepSeekAndAsrClient.generateDualLectureDocuments(note.courseName,keywords,raw,note.anchors,contentSettings,
                DeepSeekAndAsrClient.formatSlidesOcrBlock(slides), com.kejipad.app.model.savedAnswers(note,settings),
                onRecordDone = { record ->
                    val text = stripAcademicTaskEvidence(record.getOrThrow())
                    val recordBody = if (keepPriorEdits)
                        note.lectureRecordMarkdown.ifBlank { text } else text
                    save(note.copy(lectureRecordMarkdown = recordBody, status = "课堂记录已保存，提炼讲义中"))
                }, checkpoint = dir, progress = ::phase,
                nominateAcademicTaskEvidence = taskCourse != null)
            val summary = output.summaryResult.getOrThrow()
            val title = if (!keepPriorEdits &&
                (note.title.endsWith("课堂录音") || note.title.endsWith("课堂笔记")))
                com.kejipad.app.ai.AiPromptCatalog.buildConciseNoteTitle(job.week,note.courseName,summary,note.lectureRecordMarkdown,note.title)
                else note.title
            val source = com.kejipad.app.ai.asrSourceLabel(warning, silentNote, transcribed)
            val summaryBody = if (keepPriorEdits)
                note.knowledgeSummary().ifBlank { summary } else summary
            save(note.copy(title = title,summaryMarkdown = summaryBody, status = if (warning.isBlank()) "双文档已总结" else "已整理 · 转写待核对",
                metricsText = "$source · ${settings.deepseekModel} 总结 · ${note.sizeMb}"))
            currentCoroutineContext().ensureActive()
            val taskSyncFailed = if (taskCourse == null) false else runCatching {
                val signals = academicTaskSignals(output.recordResult.getOrThrow(), note, taskCourse, job.academicTaskZoneId, noteId)
                AcademicTaskStore(ctx, sem.id).applySignals(signals)
            }.isFailure
            AppRepository.changePendingAudioJob(ctx, noteId, job.audioPath) { null }
            if (warning.isNotBlank()) return Result.success(workDataOf("reason" to "$warning · 可在文件库补跑"))
            dir.deleteRecursively()
            if (settings.studyAutoGenerate) {
                com.kejipad.app.ui.notes.LectureQueue.schedule(ctx,listOf(com.kejipad.app.ui.notes.Plan(
                    noteId, listOf(com.kejipad.app.ui.notes.QUIZ),auto = true)), completing = id)
            }
            val taskDetail = if (taskSyncFailed) " · 待办未同步" else ""
            return Result.success(workDataOf("detail" to "$source · 记录和讲义已保存$taskDetail"))
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            val message = e.message.orEmpty()
            val expired = "百炼查询任务失败 HTTP 404" in message || "百炼查询任务失败 HTTP 410" in message
            if (expired || "百炼转写任务失败" in message) {
                AppRepository.changePendingAudioJob(ctx, noteId, job.audioPath) { it.copy(dashScopeTaskId = "") }
            }
            val reason = when {
                expired -> "云端任务已失效，继续处理会重新提交并可能计费"
                "本地保存失败" in message -> "本地保存失败，请检查存储空间后重试"
                "课堂已变更" in message -> "课堂已变更，已停止写入"
                "录音缺失" in message -> "录音缺失或已变更"
                "有分段未识别" in message -> "有分段未识别，原音已保留，可重试"
                "429" in message -> "模型限流"
                "401" in message -> "请检查接口密钥"
                "超时" in message || e is SocketTimeoutException -> "请求超时"
                e is IOException -> "网络或文件读写异常"
                "过大" in message || "8 MB" in message || "8MB" in message -> "音频过大，请选择长音频转写接口"
                "不完整" in message -> "模型输出不完整"
                transcribed -> "文档生成失败，逐字稿已保存"
                else -> "转写失败，请检查语音模型与配置"
            }
            if (runAttemptCount < 4 && (e is IOException || "429" in message || "HTTP 5" in message || "超时" in message)) {
                update(if (transcribed) "ASR_DONE" else "RETRYING",warning.ifBlank { reason })
                return Result.retry()
            }
            update(if (transcribed) "ASR_DONE" else "FAILED",warning.ifBlank { reason })
            if ("课堂已变更" !in message && "本地保存失败" !in message) {
                runCatching {
                    AppRepository.commitOrganizedNote(ctx, sem.id, note, note.withRecordingOutcome(
                        if (transcribed) RecordingKnowledge.TRANSCRIPT else RecordingKnowledge.RETRY
                    ).copy(status = if (transcribed) "已转写，整理未完成" else "待转写/可重试",
                        metricsText = listOf(reason, silentNote).filter(String::isNotBlank).joinToString(" · ")))
                }
            }
            return Result.failure(workDataOf("reason" to reason))
        } finally {
            RecordingSessionManager.updatePipeline(null,0f)
        }
    }

    private fun formatDuration(sec: Int): String = String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)

    companion object {
        const val KEY_NOTE_ID = "key_note_id"

        fun fromExisting(context: Context, note: ClassNote) {
            val sem = AppRepository.semesters.value.firstOrNull { note in it.notes } ?: return
            if (AppRepository.getPendingJob(note.id) == null) {
                AppRepository.upsertPendingJob(context, com.kejipad.app.model.PendingTranscriptionJob(
                    note.id,sem.id,sem.name,note.scheduleCourseId,note.courseName,note.room,note.audioPath,
                    note.durationSec,AppRepository.resolveEffectiveWeek(sem),updatedAt = System.currentTimeMillis()))
            }
            enqueue(context,note.id)
        }

        fun enqueue(context: Context, noteId: String) {
            val item = AppRepository.findNoteById(noteId) ?: return
            val req = OneTimeWorkRequestBuilder<TranscribeAndSummarizeWorker>()
                .addTag(NoteBatchWorker.TAG).addTag(TRANSCRIBE).addTag("note:$noteId")
                .addTag("batch:${System.currentTimeMillis()}").addTag("label:${item.courseName} · ${item.createdAtText}")
                .keepResultsForAtLeast(7,TimeUnit.DAYS)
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
                .enqueueUniqueWork("kejipad_transcribe_$noteId", ExistingWorkPolicy.KEEP, req)
        }
    }
}

// 与转写任务隔离；不回扫历史笔记，关闭开关后排队任务也不再上传。
class BuildStudyBankWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        AppRepository.ensureInitialized(ctx)
        val settings = AppRepository.settings.value
        if (!settings.studyAutoGenerate || settings.deepseekApiKey.isBlank()) return Result.success()
        val id = inputData.getString(TranscribeAndSummarizeWorker.KEY_NOTE_ID) ?: return Result.failure()
        com.kejipad.app.ui.notes.LectureQueue.schedule(ctx,listOf(com.kejipad.app.ui.notes.Plan(
            id, listOf(com.kejipad.app.ui.notes.QUIZ), auto = true)))
        return Result.success()
    }
}
