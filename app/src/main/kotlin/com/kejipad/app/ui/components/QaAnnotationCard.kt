package com.kejipad.app.ui.components

import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import com.kejipad.app.ui.theme.KeJiRadius
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.storage.RecordedSpanMapper

@Composable
fun QaTogglePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Control),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QaAnnotationCard(
    entry: InClassQaEntry,
    recordedSpans: List<RecordedSpan> = emptyList(),
    onTimestampClick: (Int) -> Unit = {},
    onDelete: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onSaveSingle: (() -> Unit)? = null,
    onQuoteText: ((String) -> Unit)? = null,
    preferAnswer: Boolean = false,
    allowedTimestampSeconds: Set<Int>? = null,
    tutorScopeLabel: String? = null,
    tutorAvatar: (@Composable () -> Unit)? = null,
    tutorFooter: (@Composable (showThinking: (() -> Unit)?, openGraph: (() -> Unit)?) -> Unit)? = null
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var copyMenu by remember(entry.id) { mutableStateOf(false) }
    var showSources by remember(entry.id) { mutableStateOf(false) }
    var showThinking by remember(entry.id) { mutableStateOf(false) }
    var showGgbLab by remember(entry.id) { mutableStateOf(false) }
    val ggbSeed = remember(entry.answerMarkdown, entry.isStreaming) {
        if (entry.isStreaming || entry.answerMarkdown.isBlank()) null
        else GeoGebraCommandHelper.extractSeedCommandsFromMarkdown(entry.answerMarkdown).takeIf { it.second.isNotEmpty() }
    }
    val showThinkingPanel = entry.reasoningMarkdown.isNotBlank() &&
        ((entry.usedThinking && entry.isStreaming && entry.answerMarkdown.isBlank()) || showThinking)

    val tutorTurn = preferAnswer && tutorFooter != null
    Surface(color = androidx.compose.ui.graphics.Color.Transparent) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
            Surface(
                shape = if (tutorTurn) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp) else RoundedCornerShape(18.dp,18.dp,4.dp,18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tutorTurn) .93f else .68f),
                modifier = Modifier.align(Alignment.CenterEnd).then(
                    if (tutorTurn) Modifier.widthIn(max = maxWidth * .78f) else Modifier.fillMaxWidth(.83f)
                )
            ) {
                Row(Modifier.padding(horizontal = if (tutorTurn) 14.dp else 16.dp, vertical = if (tutorTurn) 9.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f, fill = !tutorTurn), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (entry.timeSec > 0 && (allowedTimestampSeconds == null ||
                            entry.timeSec in allowedTimestampSeconds)) Text(RecordedSpanMapper.formatDualTimestamp(entry.timeSec, recordedSpans),
                            style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary,
                            modifier=Modifier.clickable {onTimestampClick(entry.timeSec)})
                        Text(
                            text = entry.question,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 21.sp
                        )
                    }
                    if (onSaveSingle != null && !entry.isStreaming && entry.answerMarkdown.isNotBlank() && entry.errorMsg == null) {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.clickable(onClick = onSaveSingle)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Default.BookmarkAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "仅存此条",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (onDelete != null && !entry.isStreaming) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除该条记录",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }



            }

            // AI 伴学 stays on the shared sheet; the recorder and joint-study cards keep their old presentation.
            val showTutorHeader = tutorTurn &&
                (entry.isStreaming || entry.answerMarkdown.isNotBlank() || entry.errorMsg != null)
            Column(
                modifier = Modifier.fillMaxWidth().then(
                    if (tutorTurn) Modifier.padding(start = 1.dp, end = 1.dp, top = 14.dp, bottom = 3.dp)
                    else Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ),
                verticalArrangement = Arrangement.spacedBy(if (tutorTurn) 8.dp else 10.dp)
            ) {
                if (showTutorHeader) TutorAnswerHeader(entry, tutorScopeLabel, tutorAvatar)
                if ((!preferAnswer && entry.isStreaming) || entry.errorMsg != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = entry.errorMsg ?: entry.statusLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.errorMsg != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        if (entry.errorMsg != null && !entry.isStreaming && onRetry != null) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                                modifier = Modifier.clickable(onClick = onRetry)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "重试",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                if (!preferAnswer && entry.reasoningMarkdown.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(keJiColors.warning.copy(alpha = 0.8f))
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = when {
                                        entry.isStreaming && entry.answerMarkdown.isBlank() -> "深度思考推理中（正文输出后自动折叠） ▾"
                                        showThinkingPanel -> "收起深度思考过程 ▲"
                                        else -> "查看深度思考过程（${entry.reasoningMarkdown.length} 字） ▾"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = keJiColors.warning,
                                    modifier = Modifier.fillMaxWidth().clickable { showThinking = !showThinking }
                                )
                                if (showThinkingPanel) {
                                    Text(
                                        text = entry.reasoningMarkdown,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }
                    }
                }

                if (entry.answerMarkdown.isNotBlank()) {
                    if (preferAnswer && !tutorTurn) Text("AI 回答", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RichNoteContent(
                        markdown = liveMarkdown(entry.answerMarkdown, entry.isStreaming),
                        onTimestampClick = onTimestampClick,
                        readingConfig = StudyReadingConfig(
                            selectable = !entry.isStreaming, onAskSnippet = onQuoteText, allowedTimestampSeconds = allowedTimestampSeconds,
                            fontScale = if (tutorTurn) 1.045f else 1f,
                            lineHeightMode = if (tutorTurn) "relaxed" else "balanced"
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (entry.isStreaming) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(entry.statusLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (preferAnswer && !entry.isStreaming && entry.reasoningMarkdown.isNotBlank()) {
                    if (tutorFooter == null) {
                        TextButton(onClick = { showThinking = true }) { Text("思考过程") }
                    }
                    if (showThinking) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showThinking = false },
                            title = { Text("思考过程") },
                            text = {
                                Text(entry.reasoningMarkdown, modifier = Modifier.heightIn(max = 420.dp)
                                    .verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium)
                            },
                            confirmButton = { TextButton(onClick = { showThinking = false }) { Text("关闭") } }
                        )
                    }
                }
                if (!entry.isStreaming && entry.answerMarkdown.isNotBlank() && tutorFooter != null) {
                    tutorFooter(
                        if (entry.reasoningMarkdown.isNotBlank()) ({ showThinking = true }) else null,
                        if (ggbSeed != null) ({ showGgbLab = true }) else null
                    )
                    if (showGgbLab && ggbSeed != null) {
                        GeoGebraLabDialog(initialCommands = ggbSeed.second, initialMode = ggbSeed.first,
                            onDismiss = { showGgbLab = false })
                    }
                }
                if (!entry.isStreaming && entry.answerMarkdown.isNotBlank() && tutorFooter == null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (entry.citations.isNotEmpty()) {
                            Text(
                                text = if (showSources) "收起 ${entry.citations.size} 条参考来源 ▲" else "参考来源 (${entry.citations.size} 篇网页) ▾",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { showSources = !showSources }
                            )
                        } else {
                            Text(
                                text = if(entry.usedWebSearch) "已联网" else if(entry.usedThinking) "深度思考" else "AI 回答",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (ggbSeed != null) {
                                Surface(
                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier.clickable { showGgbLab = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Functions, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text("交互图板", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.clickable { copyMenu=true }
                            ) {
                                androidx.compose.material3.DropdownMenu(copyMenu,{copyMenu=false}){
                                    listOf("复制纯文本","复制 Markdown").forEachIndexed { i,label ->
                                        androidx.compose.material3.DropdownMenuItem({Text(label)},{
                                            val body=if(i==1) entry.answerMarkdown else entry.answerMarkdown
                                                .replace(Regex("""(?m)^#{1,6}\s+"""),"")
                                                .replace(Regex("""\[([^\]]+)]\([^)]+\)"""),"$1")
                                                .replace("**","").replace("`","")
                                            val cm=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("课记",body))
                                            copyMenu=false
                                        })
                                    }
                                }
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("复制", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    if (showGgbLab && ggbSeed != null) {
                        GeoGebraLabDialog(
                            initialCommands = ggbSeed.second,
                            initialMode = ggbSeed.first,
                            onDismiss = { showGgbLab = false }
                        )
                    }

                    if (showSources && entry.citations.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                entry.citations.forEachIndexed { idx, c ->
                                    Text(
                                        text = "${idx + 1}. ${c.title}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable { runCatching { uriHandler.openUri(c.url) } }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TutorAnswerHeader(
    entry: InClassQaEntry,
    scopeLabel: String?,
    avatar: (@Composable () -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        if (avatar != null) avatar() else TutorModelAvatar(SchemeBadgeKind.CUSTOM)
        FlowRow(
            modifier = Modifier.weight(1f).padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.answerModelLabel ?: if (entry.isStreaming) "连接模型…" else "AI 陪学",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            scopeLabel?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QaMetaTag(
    text: String,
    accent: Color? = null,
    bold: Boolean = false
) {
    val bgColor = accent?.copy(alpha = 0.11f) ?: MaterialTheme.colorScheme.background
    val borderColor = accent?.copy(alpha = 0.35f) ?: MaterialTheme.colorScheme.outlineVariant
    val textColor = accent?.onTint(0.13f) ?: MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Badge),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = textColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
        )
    }
}

@Composable
internal fun liveMarkdown(raw: String, streaming: Boolean): String {
    if (!streaming) return raw
    val latest = androidx.compose.runtime.rememberUpdatedState(raw)
    val frame = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(raw) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { latest.value }.collect {
            frame.value = latest.value
            kotlinx.coroutines.delay(90)
        }
    }
    return androidx.compose.runtime.remember(frame.value) {
        var text = frame.value
        val ticks = "```"
        if (text.lineSequence().count { it.trimStart().startsWith(ticks) } % 2 == 1) text + "\n" + ticks
        else {
            val tail = text.substringAfterLast('\n')
            if (tail.endsWith('*') && !tail.endsWith("**")) text = text.dropLast(1)
            if (tail.count { it == '`' } % 2 != 0) text += "`"
            if (tail.windowed(2).count { it == "**" } % 2 != 0)
                text = if (text.endsWith("**")) text.dropLast(2) else text + "**"
            text
        }
    }
}
