package com.kejipad.app.ui.notes

import android.content.Context
import androidx.work.*
import com.kejipad.app.data.AppRepository as Repo
import com.kejipad.app.storage.AudioSegmentMerger
import com.kejipad.app.storage.CourseStorageManager
import kotlinx.coroutines.*
import java.io.File
import java.util.Locale

class MergeLectureWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        Repo.ensureInitialized(ctx)
        val target = inputData.getString("note").orEmpty()
        fun failed(reason: String) = Result.success(workDataOf("reason" to reason,"failedId" to target,
            "failedBatch" to inputData.getLong("batchId",0L)))
        val ids = inputData.getStringArray("sources").orEmpty().distinct()
        if (Repo.findNoteById(target) != null) return@withContext Result.success(workDataOf("detail" to "已合并"))
        if (ids.size < 2) return@withContext failed("请选择至少两段")
        val sem = Repo.semesters.value.find { s -> ids.all { key -> s.notes.any { it.id == key } } }
            ?: return@withContext failed("分段已移除或不在同一学期")
        val parts = ids.map { key -> sem.notes.first { it.id == key } }
        val course = parts.first().courseName
        if (parts.any { it.courseName != course }) return@withContext failed("请选择同一门课")
        val files = parts.mapNotNull { it.audioPath.takeIf(String::isNotBlank)?.let(::File) }
        if (files.isNotEmpty() && (files.size != parts.size || files.any { !it.isFile || it.length() == 0L }))
            return@withContext failed("部分录音缺失，已保留原分段")
        var audio: File? = null
        try {
            if (files.isNotEmpty()) {
                setProgress(workDataOf("phase" to "拼接 ${parts.size} 段录音"))
                val out = CourseStorageManager.createRecordingFile(ctx,sem.name,course,sem.currentWeek)
                audio = File(out.parentFile, out.nameWithoutExtension + "_" + target.takeLast(8) + ".m4a")
                AudioSegmentMerger.mergeM4aFiles(files,audio).getOrThrow()
                check(audio.length() > 0L)
            }
            ensureActive()
            setProgress(workDataOf("phase" to "对齐字幕与课件"))
            val result = AudioSegmentMerger.mergeClassNotesPure(parts, target, audio?.absolutePath.orEmpty(),
                audio?.let { String.format(Locale.US,"%.2f MB",it.length()/1048576f) } ?: "纯笔记已合并")
            ensureActive()
            if (!Repo.commitMerge(ctx,sem.id,parts,result,inputData.getBoolean("trash",false)))
                return@withContext failed("原分段已更改，请重新选择")
            val publicSynced = if (audio != null) {
                CourseStorageManager.syncToPublicDocuments(ctx, audio, sem.name, course, "audio/mp4")
            } else true
            if (publicSynced) {
                Result.success(workDataOf("detail" to "已合并 ${parts.size} 段"))
            } else {
                Result.success(workDataOf("detail" to "已合并 ${parts.size} 段（应用内已保存，公共文档目录同步失败）", "publicSyncFailed" to true))
            }
        } catch (e: CancellationException) { throw e }
          catch (_: Exception) { failed("合并异常，请检查录音和剩余空间") }
        finally {
            if (Repo.findNoteById(target) == null) audio?.delete()
        }
    }
}
