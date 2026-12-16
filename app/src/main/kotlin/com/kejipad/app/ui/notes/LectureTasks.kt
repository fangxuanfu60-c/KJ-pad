package com.kejipad.app.ui.notes

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.work.WorkManager
import com.kejipad.app.data.AppRepository
import java.text.SimpleDateFormat
import java.util.*

internal data class LectureResult(val stages: List<Stage>) {
    val note = stages.first().note
    val batch = stages.first().batch
    val pending = stages.any { it.pending }
    val failed = stages.any { it.failed }
    val label = stages.first().label.ifBlank { AppRepository.findNoteById(note)?.title ?: "历史课堂" }
    val now = stages.firstOrNull { it.pending } ?: stages.firstOrNull { it.failed } ?: stages.last()
    val short = now.step + " · " + now.status
    fun retry(): Plan? {
        if (pending || !failed || stages.any { (it.step == MERGE || it.step == TRANSCRIBE) && it.failed }) return null
        val missing = stages.filter { it.failed }
        return Plan(note, missing.map { it.step }, turn = missing.first().turn, auto = missing.first().auto)
    }
}

internal class LectureTasks(stages: List<Stage>, val hidden: Set<String> = emptySet()) {
    val busy = stages.filter { it.pending }.flatMap { it.keys }.toSet()
    val reports = stages.groupBy { it.batch to it.note }.values.map { group ->
        LectureResult(group.sortedBy { listOf(MERGE,DOC,QUIZ,EXTRA).indexOf(it.step) })
    }.sortedByDescending { it.batch }
    val batches = reports.groupBy { it.batch }
    val latest = reports.flatMap { row -> row.stages.flatMap { it.keys }.distinct().map { it to row } }
        .asReversed().toMap().filterValues { it.pending || rowKeyOf(it) !in hidden }
    fun retryPlans(rows: List<LectureResult>): List<Plan> = rows.mapNotNull { row ->
        val plan = row.retry() ?: return@mapNotNull null
        if (row.note in busy) return@mapNotNull null
        val steps = plan.steps.filter { step ->
            reports.none { later -> later.note == row.note && later.batch > row.batch &&
                later.stages.any { it.step == step } }
        }
        if (steps.isEmpty()) null else plan.copy(steps = steps)
    }
}

@Composable
internal fun rememberLectureTasks(): LectureTasks {
    val ctx = LocalContext.current.applicationContext
    val jobs by remember(ctx) { WorkManager.getInstance(ctx).getWorkInfosFlow(lectureQuery) }
        .collectAsState(initial = emptyList())
    val prefs = remember(ctx) { ctx.getSharedPreferences(HIDDEN_PREFS,Context.MODE_PRIVATE) }
    var hidden by remember(ctx) { mutableStateOf(loadHidden(ctx)) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,key ->
            if (key == HIDDEN_KEY) hidden = loadHidden(ctx)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(jobs,hidden) { LectureTasks(jobs.mapNotNull(::stageOf),hidden) }
}

private const val HIDDEN_PREFS = "lecture_task_hidden"
private const val HIDDEN_KEY = "keys"
private const val HIDDEN_SEP = "\n"

private fun loadHidden(ctx: Context): Set<String> {
    val raw = ctx.getSharedPreferences(HIDDEN_PREFS, Context.MODE_PRIVATE).getString(HIDDEN_KEY, "").orEmpty()
    return raw.split(HIDDEN_SEP).filter { it.isNotBlank() }.toSet()
}

private fun saveHidden(ctx: Context, keys: Set<String>) {
    ctx.getSharedPreferences(HIDDEN_PREFS, Context.MODE_PRIVATE).edit()
        .putString(HIDDEN_KEY, keys.joinToString(HIDDEN_SEP)).apply()
}

private fun rowKeyOf(row: LectureResult): String = row.batch.toString() + ":" + row.note

@Composable
internal fun TaskHistory(tasks: LectureTasks) {
    if (tasks.reports.isEmpty()) return
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val hidden = tasks.hidden
    val visibleReports = tasks.reports.filter { it.pending || rowKeyOf(it) !in hidden }
    LaunchedEffect(tasks.reports) {
        val remaining = hidden.intersect(tasks.reports.map(::rowKeyOf).toSet())
        if (remaining != hidden) { saveHidden(ctx, remaining) }
    }
    if (visibleReports.isEmpty()) return
    val running = visibleReports.count { it.pending }
    val newest = visibleReports.groupBy { it.batch }.values.first()
    var open by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(0L) }
    val visibleBatches = visibleReports.groupBy { it.batch }
    val rows = visibleBatches[selected] ?: newest
    val retries = tasks.retryPlans(rows)
    val recentFailures = visibleReports.count { it.failed && !it.pending && tasks.latest[it.note] == it }
    Surface(onClick = {
        selected = visibleReports.firstOrNull { it.pending }?.batch
            ?: visibleReports.firstOrNull { it.failed && tasks.latest[it.note] == it }?.batch
            ?: newest.first().batch
        open = true
    }, modifier = Modifier.fillMaxWidth(), color = cs.primary.copy(alpha=.06f), shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp),verticalAlignment = Alignment.CenterVertically) {
            Text("任务记录", style = MaterialTheme.typography.labelLarge, color = cs.primary)
            Spacer(Modifier.width(10.dp))
            Text(when {
                running > 0 -> "处理中 $running 讲" + if (recentFailures > 0) " · 未完成 $recentFailures" else ""
                recentFailures > 0 -> "$recentFailures 讲未完成"
                else -> "最近完成 ${newest.size} 讲"
            }, Modifier.weight(1f), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text("查看  ›", color = cs.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (!open) return
    val hasUpdates = rows.any { r -> r.stages.any { it.updatedAt > 0L } }
    val now by produceState(System.currentTimeMillis(), hasUpdates) {
        while (hasUpdates) {
            value = System.currentTimeMillis()
            kotlinx.coroutines.delay(30_000)
        }
    }
    val formatter = remember { SimpleDateFormat("MM/dd HH:mm:ss", Locale.getDefault()) }
    val completed = rows.count { !it.pending && !it.failed }
    val failed = rows.count { it.failed && !it.pending }
    val endedRows = visibleReports.filter { !it.pending }
    val successRows = endedRows.filter { !it.failed }
    val allEnded = visibleReports.filter { !it.pending }
    var confirmClearAll by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<LectureResult?>(null) }
    Dialog(onDismissRequest = { open = false; confirmClearAll = false; confirmRemove = null }) {
        Surface(shape = RoundedCornerShape(24.dp),color = cs.surface) {
            Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("任务记录",Modifier.weight(1f),style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
                    TextButton(onClick = {open=false; confirmClearAll = false; confirmRemove = null}) { Text("关闭") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleBatches.forEach { (stamp,items) ->
                        FilterChip(selected = stamp == rows.first().batch,onClick = {selected=stamp},label = {
                            Text(formatter.format(Date(stamp)) + when {
                                items.any { it.pending } -> " · 进行中"
                                items.any { it.failed } -> " · 有失败"
                                else -> " · ${items.size} 讲"
                            })
                        })
                    }
                }
                Text("成功 $completed    未完成 $failed    处理中 ${rows.size-completed-failed}", style=MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(progress = { (completed+failed).toFloat()/rows.size },modifier=Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        if (successRows.isNotEmpty()) {
                            saveHidden(ctx, hidden + successRows.map { rowKeyOf(it) })
                        }
                    }, enabled = successRows.isNotEmpty()) { Text("清空成功记录") }
                    TextButton(onClick = {
                        confirmClearAll = true
                    }, enabled = allEnded.isNotEmpty()) { Text("清空全部已结束") }
                }
                LazyColumn(Modifier.weight(1f,fill=false)) {
                    items(rows.sortedBy { if(it.failed) 0 else if(it.pending) 1 else 2 },key={rowKeyOf(it)}) { row ->
                        Column(Modifier.fillMaxWidth().padding(vertical=12.dp), verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(row.label,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (!row.pending) {
                                    TextButton(onClick = { confirmRemove = row }) { Text("移除") }
                                }
                            }
                            row.stages.forEach { stage ->
                                val minutes = (now - stage.updatedAt) / 60_000L
                                val elapsed = if (stage.updatedAt > 0L && minutes >= 1) " · $minutes 分钟前更新" else ""
                                Text(stage.step+"  ·  "+stage.status + elapsed, style=MaterialTheme.typography.bodySmall,
                                    color=when {stage.failed -> cs.error;stage.pending -> cs.primary;else -> cs.onSurfaceVariant})
                            }
                            if (row.stages.any { it.step == MERGE && it.failed })
                                Text("请在合并页重新选择原分段",style=MaterialTheme.typography.bodySmall)
                            if (!row.pending && row.failed && row.note !in tasks.busy &&
                                row.now.step == TRANSCRIBE && AppRepository.getPendingJob(row.note) != null) {
                                TextButton(onClick = {
                                    com.kejipad.app.work.TranscribeAndSummarizeWorker.enqueue(ctx,row.note)
                                    open = false
                                }) { Text("继续处理") }
                            }
                            retries.find { it.id == row.note }?.let { plan ->
                                TextButton(onClick={LectureQueue.submit(ctx,listOf(plan)); open = false}) { Text("重试本讲") }
                            }
                        }
                        HorizontalDivider(color=cs.outlineVariant.copy(alpha=.6f))
                    }
                }
                if(retries.isNotEmpty()) Button(onClick={LectureQueue.submit(ctx,retries); open = false}, modifier=Modifier.fillMaxWidth()) {
                    Text("只重试失败项（${retries.size} 讲）")
                }
            }
        }
    }
    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("清空全部已结束记录") },
            text = { Text("将隐藏所有已结束任务记录（共 ${allEnded.size} 讲），进行中的任务不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    saveHidden(ctx, hidden + allEnded.map { rowKeyOf(it) })
                    confirmClearAll = false
                }) { Text("确认清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("取消") } }
        )
    }
    confirmRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("移除记录") },
            text = { Text("将移除「${target.label}」的一条已结束记录，不影响其它任务。") },
            confirmButton = {
                TextButton(onClick = {
                    saveHidden(ctx, hidden + rowKeyOf(target))
                    confirmRemove = null
                }) { Text("移除") }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("取消") } }
        )
    }
}