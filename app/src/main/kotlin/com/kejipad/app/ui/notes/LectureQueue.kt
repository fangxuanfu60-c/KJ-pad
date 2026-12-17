package com.kejipad.app.ui.notes

import android.content.Context
import android.widget.Toast
import androidx.work.*
import com.kejipad.app.data.AppRepository as Repo
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

internal const val RECORD_ONLY = "整理记录"
internal const val SUMMARY_ONLY = "整理讲义"
internal const val TRANSCRIBE = "录音整理"
internal const val MERGE = "合并分段"
internal const val EXTRA = "回答命题"
internal const val DOC = NoteBatchWorker.DOCS
internal const val DERIVE = "按模板另存"
internal const val QUIZ = NoteBatchWorker.BANK
internal data class Plan(val id: String, val steps: List<String>, val sources: List<String> = emptyList(),
    val trash: Boolean = false, val auto: Boolean = false, val turn: String = "") {
    val keys get() = sources + id
}
internal data class Stage(val batch: Long, val note: String, val label: String, val step: String, val status: String,
    val pending: Boolean, val failed: Boolean, val sources: List<String>, val turn: String, val auto: Boolean, val updatedAt: Long = 0L) {
    val keys get() = sources + note
}

internal fun stageOf(job: WorkInfo): Stage? {
    fun value(prefix: String) = job.tags.find { it.startsWith(prefix) }?.removePrefix(prefix).orEmpty()
    val legacy = value("kejipad_transcribe_")
    val note = value("note:").ifBlank { legacy }.ifBlank { return null }
    val action = listOf(MERGE,DOC,QUIZ,EXTRA,TRANSCRIBE,RECORD_ONLY,SUMMARY_ONLY,DERIVE).firstOrNull { it in job.tags }
        ?: if (legacy.isNotEmpty() && !job.state.isFinished) TRANSCRIBE else return null
    val reason = job.outputData.getString("reason")
    val pending = !job.state.isFinished
    val failed = !pending && (job.state != WorkInfo.State.SUCCEEDED || reason != null)
    val phase = when {
        failed -> reason ?: if (job.state == WorkInfo.State.CANCELLED) "已取消" else "执行中断"
        !pending -> job.outputData.getString("detail") ?: "成功"
        job.state == WorkInfo.State.RUNNING -> {
            val updated = job.progress.getLong("updated",0L)
            val time = if (updated > 0L) " · " + java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.CHINA).format(java.util.Date(updated)) else ""
            (job.progress.getString("phase") ?: "处理中") + time
        }
        job.state == WorkInfo.State.BLOCKED -> "排队中"
        job.runAttemptCount > 0 -> "等待重试 · 第 ${job.runAttemptCount} 次"
        action == TRANSCRIBE -> "等待网络或系统调度"
        else -> "等待执行"
    }
    return Stage(value("batch:").toLongOrNull() ?: 0L, note, value("label:"), action, phase, pending, failed,
        job.tags.filter { it.startsWith("source:") }.map { it.removePrefix("source:") }, value("turn:"), "auto-bank" in job.tags,
        if (job.state == WorkInfo.State.RUNNING) job.progress.getLong("updated", 0L) else 0L)
}

internal fun availablePlans(plans: List<Plan>, occupied: Set<String>): List<Plan> {
    val busy = occupied.toMutableSet()
    return plans.filter { plan ->
        (plan.steps.isNotEmpty() && plan.keys.none { it in busy }).also { if (it) busy.addAll(plan.keys) }
    }
}

internal val lectureQuery = WorkQuery.Builder.fromTags(listOf(NoteBatchWorker.TAG,
    com.kejipad.app.work.TranscribeAndSummarizeWorker::class.java.name)).build()

internal object LectureQueue {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastBatch = 0L
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun submit(context: Context, plans: List<Plan>) {
        val app = context.applicationContext
        scope.launch {
            val message = try {
                val accepted = schedule(app,plans)
                when {
                    accepted == 0 -> "这些课堂已有任务，可在任务记录查看进度"
                    accepted < plans.size -> "已加入 $accepted 讲，跳过 ${plans.size-accepted} 讲进行中的任务"
                    else -> "已加入后台任务，可在任务记录查看进度"
                }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { "部分任务未能提交，请查看任务记录" }
            withContext(Dispatchers.Main) { Toast.makeText(app,message,Toast.LENGTH_SHORT).show() }
        }
    }

    // Serialize the read and enqueue operations across all screens and automatic workers.
    suspend fun schedule(context: Context, plans: List<Plan>, completing: java.util.UUID? = null): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            val wm = WorkManager.getInstance(context)
            val pending = wm.getWorkInfos(lectureQuery).get().filterNot { it.state.isFinished || it.id == completing }
            val active = pending.mapNotNull(::stageOf)
            val ready = availablePlans(plans, active.flatMap { it.keys }.toSet())
            val stamp = maxOf(System.currentTimeMillis(),lastBatch+1)
            lastBatch = stamp
            val sizes = IntArray(2) { lane -> pending.count { "lane:$lane" in it.tags } }
            for (plan in ready) {
                val first = Repo.findNoteById(plan.sources.firstOrNull() ?: plan.id)
                val label = first?.let { "${it.courseName} · ${it.createdAtText}  ${it.title}".take(110) } ?: "课堂已移除"
                val lane = if (sizes[0] <= sizes[1]) 0 else 1
                val requests = plan.steps.map { step ->
                    val data = workDataOf("note" to plan.id,"step" to step,"sources" to plan.sources.toTypedArray(),
                        "trash" to plan.trash,"auto" to plan.auto,"turn" to plan.turn, "batchId" to stamp)
                    val builder = if (step == MERGE) OneTimeWorkRequestBuilder<MergeLectureWorker>()
                        else OneTimeWorkRequestBuilder<NoteBatchWorker>().setConstraints(network)
                    builder.setInputData(data).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,15,TimeUnit.SECONDS)
                        .keepResultsForAtLeast(7,TimeUnit.DAYS)
                        .addTag(NoteBatchWorker.TAG).addTag(step).addTag("note:${plan.id}").addTag("batch:$stamp")
                        .addTag("label:$label").apply {
                            if (plan.sources.isEmpty()) addTag("lane:$lane")
                            if (step == MERGE) plan.sources.forEach { addTag("source:$it") }
                            if (plan.auto) addTag("auto-bank")
                            if (plan.turn.isNotEmpty()) addTag("turn:${plan.turn}")
                        }.build()
                }
                if (plan.sources.isEmpty()) sizes[lane] += requests.size
                val name = if (plan.sources.isNotEmpty()) "merge-${plan.id}" else "lecture-lane-$lane"
                var chain = wm.beginUniqueWork(name,ExistingWorkPolicy.APPEND_OR_REPLACE,requests.first())
                for (next in requests.drop(1)) chain = chain.then(next)
                chain.enqueue().result.get()
            }
            ready.size
        }
    }
}
