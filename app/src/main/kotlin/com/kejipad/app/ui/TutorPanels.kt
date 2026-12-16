package com.kejipad.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.ui.components.extractTimestampMatches
import java.time.LocalDate

internal fun tutorHasEvidence(turn: InClassQaEntry, notes: Set<String>, cueTimes: Set<Int>): Boolean =
    turn.sourceNoteIds.orEmpty().any { it in notes } ||
        tutorWebReferences(turn.citations).isNotEmpty() ||
        (cueTimes.isNotEmpty() && extractTimestampMatches(turn.answerMarkdown).any { it.second in cueTimes })

@Composable
internal fun TutorSidePanel(
    tab: TutorSideTab, selectTab: (TutorSideTab) -> Unit, close: () -> Unit, modifier: Modifier = Modifier,
    docked: Boolean, busy: Boolean, note: ClassNote, library: List<ClassNote>, course: List<ClassNote>, refs: List<String>,
    setRefs: (List<String>) -> Unit, history: List<AiStudySession>, open: (AiStudySession?) -> Unit,
    renameOrPin: (AiStudySession) -> Unit, delete: (AiStudySession) -> Unit, legacy: () -> Unit,
    evidence: InClassQaEntry?, libraryById: Map<String, ClassNote>, localCueTimes: Set<Int>, jump: (String) -> Unit,
    listen: (Int) -> Unit, playback: TutorPlayback?
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier.testTag("tutor-panel"), shape = RoundedCornerShape(13.dp), color = cs.surfaceContainerLow,
        border = if (docked) BorderStroke(1.dp, cs.outline) else null
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 11.dp, end = 11.dp, bottom = 5.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.MenuBook, null, Modifier.size(17.dp), tint = cs.primary)
                Spacer(Modifier.width(8.dp))
                Text("对话侧栏", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = close) { Icon(Icons.Outlined.Close, "收起对话侧栏", Modifier.size(18.dp), tint = cs.onSurfaceVariant) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                TutorSideTab.entries.forEach { option ->
                    val selected = option == tab
                    Surface(
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).selectable(selected, role = Role.Tab) { selectTab(option) },
                        shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                        color = if (selected) cs.primaryContainer else cs.surfaceContainerLow
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Text(option.title, Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.labelLarge,
                                color = if (selected) cs.primary else cs.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
                            HorizontalDivider(thickness = if (selected) 2.dp else 1.dp, color = if (selected) cs.primary else cs.outlineVariant)
                        }
                    }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (tab) {
                    TutorSideTab.EVIDENCE -> TutorEvidencePanel(evidence, note, libraryById, localCueTimes, jump, listen)
                    TutorSideTab.SCOPE -> TutorScopePanel(note, library, course, refs, setRefs, busy)
                    TutorSideTab.HISTORY -> TutorHistoryPanel(history, busy, open, renameOrPin, delete, legacy)
                    TutorSideTab.AUDIO -> TutorAudioPanel(playback)
                }
            }
        }
    }
}

@Composable
private fun TutorPanelTitle(title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 7.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TutorPanelSection(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(start = 4.dp, top = 9.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun TutorPanelEntry(title: String, detail: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 47.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, overflow = TextOverflow.Ellipsis, maxLines = 2,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        if (detail != null) Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun TutorEvidencePanel(
    turn: InClassQaEntry?, note: ClassNote, sources: Map<String, ClassNote>, localCues: Set<Int>,
    jump: (String) -> Unit, listen: (Int) -> Unit
) {
    val uri = LocalUriHandler.current
    val ids = turn?.sourceNoteIds.orEmpty().distinct()
    val web = remember(turn?.citations) { tutorWebReferences(turn?.citations.orEmpty()) }
    val plannedCues = remember(turn, note.id, localCues) {
        val reliable = turn?.let { tutorLocalCuesForTurn(it, note.id, localCues) }.orEmpty()
        turn?.answerMarkdown?.let { body -> extractTimestampMatches(body).filter { it.second in reliable }.distinctBy { it.second } }.orEmpty()
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 4.dp), contentPadding = PaddingValues(bottom = 11.dp)) {
        item {
            TutorPanelTitle("回答依据", if (turn == null) "点一条回答底下的「查看依据」，只看那一轮。" else "课堂资料是本轮提供给 AI 的背景，不是逐条引文。")
        }
        if (ids.isNotEmpty()) {
            item { TutorPanelSection("课堂资料") }
            items(ids, key = { "note:" + it }) { id ->
                val source = sources[id]
                TutorPanelEntry(source?.title ?: "课堂资料已移除或不可用", source?.courseName, enabled = source != null) { jump(id) }
            }
        }
        if (plannedCues.isNotEmpty()) {
            item { TutorPanelSection("可核对的原声") }
            items(plannedCues, key = { "cue:" + it.second }) { (label, seconds) ->
                TutorPanelEntry("听原声 $label", "本讲 · 可定位") { listen(seconds) }
            }
        }
        if (web.isNotEmpty()) {
            item { TutorPanelSection("联网返回的来源") }
            items(web, key = { "web:" + it.url }) { source ->
                TutorPanelEntry(source.title.ifBlank { source.url }) { runCatching { uri.openUri(source.url) } }
            }
        }
        if (turn != null && ids.isEmpty() && web.isEmpty() && plannedCues.isEmpty()) item {
            Text("这轮没有可核对的来源。", Modifier.padding(6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TutorScopePanel(
    note: ClassNote, library: List<ClassNote>, course: List<ClassNote>, refs: List<String>,
    choose: (List<String>) -> Unit, busy: Boolean
) {
    var custom by rememberSaveable { mutableStateOf(false) }
    var picked by remember(refs) { mutableStateOf(refs.toSet()) }
    if (custom) {
        Column(Modifier.fillMaxSize()) {
            TutorPanelTitle("自定义资料", "勾选要带入新对话的讲次。")
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(library, key = { it.id }) { source ->
                    val enabled = source.id in picked
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(enabled = !busy) {
                            picked = if (enabled) picked - source.id else picked + source.id
                        }.padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Checkbox(enabled, onCheckedChange = null)
                        Text(source.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { custom = false }) { Text("取消") }
                TextButton(onClick = { choose(picked.toList()) }, enabled = !busy) { Text("应用资料") }
            }
        }
        return
    }
    val options = listOf(
        Triple("本讲资料", "只参考当前这一讲", listOf(note.id)),
        Triple("最近 3 讲", "本科目最近的课程", course.take(3).map { it.id }),
        Triple("本科目全部", course.size.toString()+" 讲", course.map { it.id }),
        Triple("自由对话", "不带入课堂资料", emptyList())
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 10.dp)) {
        item { TutorPanelTitle("参考范围", "更换资料会开一段新对话，原会话仍可在历史中查看。") }
        items(options, key = { it.first }) { (title, detail, ids) ->
            val enabled = !busy && (ids.isNotEmpty() || title == "自由对话")
            val current = refs.toSet() == ids.toSet() && (ids.isNotEmpty() || title == "自由对话")
            TutorPanelEntry(title, if (current) "当前范围 · $detail" else detail, enabled) { choose(ids) }
        }
        item { TutorPanelEntry("自定义联合学习", "从知识库选择讲次", enabled = !busy) { custom = true; picked = refs.toSet() } }
    }
}

@Composable
private fun TutorHistoryPanel(
    history: List<AiStudySession>, busy: Boolean, open: (AiStudySession?) -> Unit,
    renameOrPin: (AiStudySession) -> Unit, delete: (AiStudySession) -> Unit, legacy: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var renamed by remember { mutableStateOf<AiStudySession?>(null) }
    val now = LocalDate.now()
    val groups = remember(history, query, now) {
        history.filter { it.title.contains(query, true) ||
            it.turns.any { turn -> turn.question.contains(query, true) || turn.answerMarkdown.contains(query, true) } }
            .groupBy {
                when {
                    it.pinned -> "置顶"
                    it.createdAtText.startsWith(now.toString()) -> "今天"
                    it.createdAtText.startsWith(now.minusDays(1).toString()) -> "昨天"
                    else -> "更早"
                }
            }
    }
    Column(Modifier.fillMaxSize()) {
        TutorPanelTitle("本讲会话", "打开历史时会恢复该会话的资料范围。")
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 3.dp),
            placeholder = { Text("搜索标题和对话") }, singleLine = true, shape = RoundedCornerShape(9.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 10.dp)) {
            item { TextButton(onClick = legacy, enabled = !busy) { Text("查看本课程联合学习记录") } }
            if (groups.isEmpty()) item { TutorPanelSection("暂无匹配会话") }
            listOf("置顶", "今天", "昨天", "更早").forEach { bucket ->
                val sessions = groups[bucket].orEmpty()
                if (sessions.isNotEmpty()) item { TutorPanelSection(bucket) }
                items(sessions, key = { it.id }) { session ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).heightIn(min = 45.dp).clickable(enabled = !busy) { open(session) }
                            .padding(horizontal = 6.dp, vertical = 7.dp), verticalArrangement = Arrangement.Center) {
                            Text(session.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(session.createdAtText+" · "+session.turns.size+" 轮", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        var menu by remember(session.id) { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }, enabled = !busy) { Icon(Icons.Default.MoreHoriz, "会话管理") }
                            DropdownMenu(menu, { menu = false }) {
                                if (session.id != LEGACY_IN_CLASS_SESSION_ID) {
                                    DropdownMenuItem({ Text(if (session.pinned) "取消置顶" else "置顶") }, {
                                        menu = false; renameOrPin(session.copy(pinned = !session.pinned))
                                    })
                                    DropdownMenuItem({ Text("重命名") }, { menu = false; renamed = session })
                                }
                                DropdownMenuItem({ Text("删除", color = MaterialTheme.colorScheme.error) }, { menu = false; delete(session) })
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
    renamed?.let { session ->
        var title by remember(session.id) { mutableStateOf(session.title) }
        AlertDialog(
            onDismissRequest = { renamed = null }, title = { Text("重命名") },
            text = { OutlinedTextField(title, { title = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = {
                renameOrPin(session.copy(title = title.trim())); renamed = null
            }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { renamed = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun TutorAudioPanel(playback: TutorPlayback?) {
    val cs = MaterialTheme.colorScheme
    var dragging by remember(playback?.durationSec) { mutableStateOf(false) }
    var preview by remember(playback?.durationSec) { mutableFloatStateOf(0f) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 10.dp)) {
        item {
            TutorPanelTitle("本讲原声", if (playback == null) "本讲没有可回放的本地录音。" else "录音回放与课堂资料分开；打开面板不会播放。")
        }
        if (playback != null) {
            item {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Text(tutorTime(if (dragging) preview.toInt() else playback.positionSec)+" / "+tutorTime(playback.durationSec),
                        Modifier.padding(top = 10.dp), color = cs.primary, style = MaterialTheme.typography.titleMedium)
                    Slider(
                        value = (if (dragging) preview else playback.positionSec.toFloat()).coerceIn(0f, playback.durationSec.coerceAtLeast(1).toFloat()),
                        onValueChange = { preview = it; dragging = true },
                        onValueChangeFinished = { if (dragging) playback.seek(preview.toInt()); dragging = false },
                        valueRange = 0f..playback.durationSec.coerceAtLeast(1).toFloat()
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { playback.seek(playback.positionSec - 10) }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("-10 秒") }
                        FilledIconButton(onClick = playback.toggle) {
                            Icon(if (playback.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (playback.playing) "暂停原声" else "播放原声")
                        }
                        TextButton(onClick = { playback.seek(playback.positionSec + 10) }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("+10 秒") }
                        TextButton(onClick = playback.cycleSpeed, contentPadding = PaddingValues(horizontal = 5.dp)) { Text(playback.speed.toString()+"×") }
                    }
                }
            }
            if (playback.markers.isNotEmpty()) {
                item { TutorPanelSection("重点刻度") }
                items(playback.markers, key = { it.first }) { (time, label) ->
                    TutorPanelEntry(tutorTime(time), label) { playback.seek(time) }
                }
            }
        }
    }
}
