package com.kejipad.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.ui.theme.SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseJointStudyPane(
    courseName: String,
    semesterLabel: String,
    courseNotes: List<ClassNote>,
    excludedNoteIds: Set<String>,
    onToggleNoteIncluded: (String) -> Unit,
    onExitJointStudy: () -> Unit,
    savedSessions: List<AiStudySession>,
    draftTurns: List<InClassQaEntry>,
    activeSavedSessionId: String?,
    streamingQa: InClassQaEntry?,
    qaDraft: String,
    onQaDraftChange: (String) -> Unit,
    quotedText: String?,
    onQuoteText: (String) -> Unit,
    onClearQuote: () -> Unit,
    enableWeb: Boolean,
    onToggleWeb: () -> Unit,
    enableThink: Boolean,
    onToggleThink: () -> Unit,
    pendingImagePath: String?,
    onClearImage: () -> Unit,
    onCameraImage: () -> Unit,
    onRemoteCameraImage: () -> Unit,
    onGalleryImage: () -> Unit,
    onPasteImage: () -> Unit,
    onSubmitAsk: (String) -> Unit,
    onStopAsk: () -> Unit,
    onSaveDraftSession: () -> Unit,
    onClearDraftSession: () -> Unit,
    onOpenFreshWindow: () -> Unit,
    onSelectSavedSession: (String) -> Unit,
    onDeleteSavedSession: (AiStudySession) -> Unit,
    onDeleteTurn: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var expandedSavedId by remember(courseName) { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }

    val includedNotes = remember(courseNotes, excludedNoteIds) {
        courseNotes.filterNot { it.id in excludedNoteIds }
    }
    val activeSavedSession = remember(savedSessions, activeSavedSessionId) {
        savedSessions.firstOrNull { it.id == activeSavedSessionId }
    }
    val windowTurns = if (activeSavedSession != null) activeSavedSession.turns else draftTurns
    val displayQa = remember(windowTurns, streamingQa) {
        if (streamingQa != null) windowTurns + streamingQa else windowTurns
    }

    LaunchedEffect(displayQa.size, streamingQa?.answerMarkdown?.length) {
        if (streamingQa != null && displayQa.isNotEmpty()) {
            runCatching { listState.scrollToItem(displayQa.size + savedSessions.size + 1) }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 顶栏：课程联合学习身份 + 纳入课次芯片
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onExitJointStudy, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("单课笔记")
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "《$courseName》联合学习 · $semesterLabel",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "已纳入 ${includedNotes.size}/${courseNotes.size} 节课（点击课次标签可临时排除/恢复，会话独立保存于本课程）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    courseNotes.forEachIndexed { idx, note ->
                        val included = note.id !in excludedNoteIds
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (included) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.background,
                            border = BorderStroke(
                                1.dp,
                                if (included) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.clickable { onToggleNoteIncluded(note.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (included) "✓ ${idx + 1}. ${note.title.take(14)}" else "${idx + 1}. ${note.title.take(14)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (included) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 对话主卡片区
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            activeSavedSession != null -> "续问课程档案「${activeSavedSession.title}」"
                            windowTurns.isNotEmpty() -> "联合学习草稿 (${windowTurns.size}轮 · 未保存)"
                            else -> "课程联合陪学工作台"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (activeSavedSession != null) SuccessGreen else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeSavedSession == null) {
                        if (windowTurns.isNotEmpty() && streamingQa?.isStreaming != true) {
                            Button(
                                onClick = onSaveDraftSession,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("保存记录", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = onClearDraftSession,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("清空", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenFreshWindow,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("新开窗口", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (savedSessions.isNotEmpty()) {
                        item(key = "__joint_saved_hdr__") {
                            Text(
                                text = "《$courseName》联合陪学档案 (${savedSessions.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(savedSessions, key = { "js_${it.id}" }) { sess ->
                            val isExp = expandedSavedId == sess.id
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isExp) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f) else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    1.dp,
                                    if (isExp) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expandedSavedId = if (isExp) null else sess.id }
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isExp) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "${sess.createdAtText.ifBlank { "已保存" }} · ${sess.title}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${sess.turns.size}轮",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (isExp) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                modifier = Modifier.clickable {
                                                    onSelectSavedSession(sess.id)
                                                    expandedSavedId = null
                                                }
                                            ) {
                                                Text(
                                                    text = "在此续问",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteSavedSession(sess) }, modifier = Modifier.size(28.dp)) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "删除联合记录",
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (isExp) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            sess.turns.forEach { turn ->
                                                QaAnnotationCard(
                                                    entry = turn,
                                                    onQuoteText = onQuoteText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (displayQa.isEmpty()) {
                        item(key = "__joint_empty__") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("《$courseName》跨课联合学习已就绪", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "已自动聚合已选 ${includedNotes.size} 节课的背诵提纲与课堂记录，可自由追问跨章节联系、总复习对比或题型串联。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        "帮我按教学顺序串联这门课的核心知识脉络",
                                        "汇总各节课里最容易混淆对比的概念和公式",
                                        "结合这几次课的记录，整理一份考前总复习检查清单"
                                    ).forEach { promptPreset ->
                                        QaTogglePill(
                                            text = promptPreset,
                                            selected = false,
                                            onClick = { onSubmitAsk(promptPreset) }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(displayQa, key = { it.id }) { qa ->
                            QaAnnotationCard(
                                entry = qa,
                                onQuoteText = onQuoteText,
                                onDelete = if (!qa.isStreaming) { { onDeleteTurn(qa.id) } } else null
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (!pendingImagePath.isNullOrBlank()) {
                        val previewBmp by produceState<ImageBitmap?>(initialValue = null, key1 = pendingImagePath) {
                            value = withContext(Dispatchers.IO) {
                                runCatching {
                                    BitmapFactory.decodeFile(pendingImagePath)?.asImageBitmap()
                                }.getOrNull()
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                previewBmp?.let { bmp ->
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "待发送图片预览",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp))
                                    )
                                }
                                Text(
                                    text = "已停驻待提问图片（直接发送即可识图解答）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onClearImage, modifier = Modifier.size(26.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "移除图片", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QaTogglePill(
                            text = if (enableWeb) "✓ 联网" else "联网:关",
                            selected = enableWeb,
                            onClick = onToggleWeb
                        )
                        QaTogglePill(
                            text = if (enableThink) "✓ 思考:开" else "思考:关",
                            selected = enableThink,
                            onClick = onToggleThink
                        )
                        quotedText?.takeIf { it.isNotBlank() }?.let { qSnippet ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier.clickable { onClearQuote() }
                            ) {
                                Text(
                                    text = "❝ 引用「${qSnippet.replace('\n', ' ').take(20)}」 ✕",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(40.dp).clickable { showAttachMenu = true }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Add, contentDescription = "添图提问", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                                DropdownMenuItem(text = { Text("📷 拍照提问") }, onClick = { showAttachMenu = false; onCameraImage() })
                                DropdownMenuItem(text = { Text("📱 手机协同拍摄") }, onClick = { showAttachMenu = false; onRemoteCameraImage() })
                                DropdownMenuItem(text = { Text("🖼 从相册选图") }, onClick = { showAttachMenu = false; onGalleryImage() })
                                DropdownMenuItem(text = { Text("📋 粘贴剪贴板图片") }, onClick = { showAttachMenu = false; onPasteImage() })
                            }
                        }
                        OutlinedTextField(
                            value = qaDraft,
                            onValueChange = onQaDraftChange,
                            placeholder = {
                                Text(
                                    when {
                                        !pendingImagePath.isNullOrBlank() -> "可选：补充对图片的提问，或直接发送…"
                                        !quotedText.isNullOrBlank() -> "针对上方引用句继续追问…"
                                        else -> "结合《$courseName》全部已选课节提问或梳理…"
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (streamingQa?.isStreaming != true && (qaDraft.isNotBlank() || !pendingImagePath.isNullOrBlank())) {
                                        val q = qaDraft
                                        onQaDraftChange("")
                                        onSubmitAsk(q)
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        if (streamingQa?.isStreaming == true) {
                            OutlinedButton(onClick = onStopAsk, shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(4.dp))
                                Text("停止", color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            Button(
                                onClick = {
                                    val q = qaDraft
                                    onQaDraftChange("")
                                    onSubmitAsk(q)
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("发送")
                            }
                        }
                    }
                }
            }
        }
    }
}
