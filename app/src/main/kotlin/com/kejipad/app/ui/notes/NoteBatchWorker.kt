package com.kejipad.app.ui.notes

import android.content.Context
import com.kejipad.app.work.reportLecture
import androidx.work.*
import com.kejipad.app.ai.DeepSeekAndAsrClient as AI
import com.kejipad.app.data.AppRepository as Repo
import com.kejipad.app.ui.StudyAiQuestionGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive

class NoteBatchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        const val TAG = "knowledge-batch"
        const val DOCS = "同步整理"
        const val BANK = "生成习题库"

        fun enqueue(context: Context, ids: List<String>, docs: Boolean, bank: Boolean) {
            val steps = listOfNotNull(DOCS.takeIf { docs }, BANK.takeIf { bank })
            LectureQueue.submit(context, ids.distinct().map { Plan(it, steps) })
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        Repo.ensureInitialized(ctx)
        val id = inputData.getString("note").orEmpty()
        val step = inputData.getString("step")
        // Report a failed step as data so the next lecture can still run.
        val batch = inputData.getLong("batchId",0L)
        fun failed(reason: String) = Result.success(workDataOf("failedId" to id, "reason" to reason, "failedBatch" to batch))
        fun done(detail: String) = Result.success(workDataOf("detail" to detail))
        val auto = inputData.getBoolean("auto",false)
        if (auto && !Repo.settings.value.studyAutoGenerate) return@withContext done("已关闭自动命题")
        if (inputData.getString("failedId") == id && inputData.getLong("failedBatch",0L) == batch)
            return@withContext failed(if (step == BANK) "整理失败，未命题" else "合并失败，未整理")
        val sem = Repo.semesters.value.firstOrNull { it.notes.any { n -> n.id == id } }
            ?: return@withContext failed("课堂已移除")
        val note = sem.notes.first { it.id == id }
        val settings = Repo.settings.value
        if (settings.deepseekApiKey.isBlank()) return@withContext failed("请配置模型")
        fun unchanged() = Repo.semesters.value.any { it.id == sem.id && note in it.notes }
        fun hasBank() = Repo.loadStudyBankQuestions(ctx,sem.id).any { it.noteId == id }
        if (auto && hasBank()) return@withContext done("已有题库，已跳过")
        try {
            if (step == DERIVE) {
                val modeAndChoice = inputData.getString("turn").orEmpty()
                val mode = modeAndChoice.substringBefore('|')
                if (mode !in setOf("record", "outline", "both")) return@withContext failed("未选择另存内容")
                val choice = modeAndChoice.substringAfter('|', "")
                val snapshot = DerivedLecture.resolve(note, choice, settings)
                    ?: return@withContext failed("模板不可用，请重新选择")
                val resultId = "derived_${this@NoteBatchWorker.id}"
                if (sem.notes.any { it.id == resultId && it.derivedFromNoteId == note.id })
                    return@withContext done("已另存新笔记")
                val raw = AI.formatTranscriptCompactForLlm(note.transcript)
                if (com.kejipad.app.ai.ClassroomAskClient.countEffectiveTranscriptChars(raw) < 12)
                    return@withContext failed("没有足够的原逐字稿，未创建新笔记")
                val keywords = sem.courses.singleOrNull { it.id == note.scheduleCourseId }?.keywords.orEmpty()
                val checkpoint = java.io.File(ctx.cacheDir, resultId)
                val output = AI.generateDualLectureDocuments(note.courseName, keywords, raw, note.anchors,
                    snapshot.applyTo(settings), checkpoint = checkpoint, progress = { reportLecture(it, raw.length > 10000) },
                    onlyRecord = mode == "record", onlySummary = mode == "outline")
                val derived = DerivedLecture.create(note, resultId, snapshot,
                    record = if (mode == "outline") "" else output.recordResult.getOrThrow(),
                    summary = if (mode == "record") "" else output.summaryResult.getOrThrow(),
                    savedAtMillis = System.currentTimeMillis(), mode = mode)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (!Repo.saveDerivedLecture(ctx, sem.id, note, derived))
                    return@withContext failed("原笔记已变化，未另存")
                checkpoint.deleteRecursively()
                done("已另存新笔记：${snapshot.presetName.ifBlank { "原模板" }}")
            } else if (step == DOCS || step == RECORD_ONLY || step == SUMMARY_ONLY) {
                val raw = AI.formatTranscriptCompactForLlm(note.transcript)
                    .ifBlank { note.lectureRecordMarkdown }.ifBlank { note.summaryMarkdown }
                if (com.kejipad.app.ai.ClassroomAskClient.countEffectiveTranscriptChars(raw) < 12)
                    return@withContext failed("有效转写过短，原文已保留")
                val dir = java.io.File(ctx.cacheDir,"lecture-" + java.util.UUID.nameUUIDFromBytes(id.toByteArray()))
                val kw = sem.courses.find { it.name == note.courseName }?.keywords.orEmpty()
                reportLecture("处理课件", raw.length > 10000)
                val slides = AI.ensureSlideAttachmentsAnalyzed(note.attachments, note.courseName, kw,
                    note.transcript, note.recordedSpans.firstOrNull()?.wallStartMs, settings)
                val ocr = AI.formatSlidesOcrBlock(slides)
                if (raw.isBlank() && ocr.isBlank()) return@withContext failed("请先转写录音")
                setProgress(workDataOf("updated" to System.currentTimeMillis(),"phase" to "生成记录和讲义"))
                val contentSettings = com.kejipad.app.model.CoursePromptPolicy.forNote(settings, sem, note)
                val pair = AI.generateDualLectureDocuments(note.courseName, kw, raw, note.anchors, contentSettings, ocr,
                savedQaBlock = com.kejipad.app.model.savedAnswers(note, settings),
                checkpoint = dir, progress = { reportLecture(it,raw.length > 10000) },
                onlyRecord = step == RECORD_ONLY, onlySummary = step == SUMMARY_ONLY)
                val record = if (step == SUMMARY_ONLY) note.lectureRecordMarkdown else pair.recordResult.getOrThrow()
                val summary = if (step == RECORD_ONLY) note.summaryMarkdown else pair.summaryResult.getOrThrow()
                check((step == SUMMARY_ONLY || record.isNotBlank()) && (step == RECORD_ONLY || summary.isNotBlank()))
                if (!unchanged()) return@withContext failed("课堂已变更")
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (!Repo.commitOrganizedNote(ctx, sem.id, note, note.copy(attachments = slides,
                    lectureRecordMarkdown = record, summaryMarkdown = summary,
                    title = if (inputData.getStringArray("sources").isNullOrEmpty()) note.title else com.kejipad.app.ai.AiPromptCatalog.buildConciseNoteTitle(
                        Repo.resolveEffectiveWeek(sem), note.courseName, summary, record, note.title),
                    status = "已整理"))) return@withContext failed("课堂已变更")
                dir.deleteRecursively()
                done(if (step == DOCS) "已更新讲义和记录" else "已更新")
            } else if (step == EXTRA) {
                val turn = inputData.getString("turn")
                val qa = (note.aiStudySessions.flatMap { it.turns } + note.aiQaRecords).find { it.id == turn }
                    ?: return@withContext failed("回答已移除或尚未保存")
                val material = note.copy(transcript=emptyList(),attachments=emptyList(),anchors=emptyList(),aiStudySessions=emptyList(),
                    aiQaRecords=emptyList(),summaryMarkdown=qa.answerMarkdown,lectureRecordMarkdown=qa.answerMarkdown)
                val fresh = StudyAiQuestionGenerator.generateForLecture(sem.id,material,settings,runAttemptCount>0).getOrThrow()
                if (!unchanged()) return@withContext failed("课堂已变更")
                val hash = StudyAiQuestionGenerator.computeNoteSourceHash(note)
                check(Repo.appendStudyQuestions(ctx,sem.id,id,fresh.map { it.copy(sourceHash=hash,matchedSec=null,
                    sourceSection="AI 陪学 · "+qa.question.take(32)) }))
                done("已提交 ${fresh.size} 题，重复题自动跳过")
            } else {
                setProgress(workDataOf("updated" to System.currentTimeMillis(),"phase" to "正在命题"))
                val questions = StudyAiQuestionGenerator.generateForLecture(sem.id, note, settings, runAttemptCount > 0) { index, total ->
                    setProgress(workDataOf("updated" to System.currentTimeMillis(),"phase" to "命题中 · 第 $index/$total 段"))
                }.getOrThrow()
                check(questions.isNotEmpty())
                if (!unchanged()) return@withContext failed("课堂已变更")
                if (auto && (!Repo.settings.value.studyAutoGenerate || hasBank())) return@withContext done("已跳过")
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val archived = Repo.loadStudyBankQuestions(ctx, sem.id).filter { old ->
                    old.noteId == id && old.isPracticed && !old.archived && !old.starred &&
                        questions.none { it.id == old.id || (it.conceptName == old.conceptName && it.questionType == old.questionType) }
                }.map { it.copy(archived = true) }
                check(Repo.replaceNoteStudyBankQuestions(ctx, sem.id, id, questions + archived))
                done("已生成 ${questions.size} 题")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else failed(when (e) {
                is java.net.SocketTimeoutException -> "模型请求超时"
                is java.io.IOException -> "网络或文件读写异常"
                is org.json.JSONException -> "模型返回格式不完整"
                else -> when {
                    "401" in e.message.orEmpty() -> "模型密钥验证失败"
                    "429" in e.message.orEmpty() -> "模型限流，请稍后再试"
                    "校验" in e.message.orEmpty() -> "题目未通过校验"
                    "不完整" in e.message.orEmpty() -> "模型输出不完整"
                    else -> "重试后仍失败，原内容已保留"
                }
            })
        }
    }
}
