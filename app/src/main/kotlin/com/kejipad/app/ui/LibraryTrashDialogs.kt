package com.kejipad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.storage.LibraryTrashContents
import com.kejipad.app.storage.LibraryTrashEntry
import com.kejipad.app.storage.LibraryTrashResult
import com.kejipad.app.storage.LibraryTrashStatus
import com.kejipad.app.ui.components.KeJiAlertDialog

internal fun LibraryTrashStatus.userLabel(): String = when (this) {
    LibraryTrashStatus.MOVED -> "已移到回收站"
    LibraryTrashStatus.RESTORED -> "已恢复到原位置"
    LibraryTrashStatus.PROTECTED -> "原记录仍在引用、等待整理或正在录音"
    LibraryTrashStatus.OUTSIDE -> "不在可管理的课记Pad目录里，或为链接"
    LibraryTrashStatus.MISSING -> "文件不存在或已变动"
    LibraryTrashStatus.CONFLICT -> "原位置已有同名文件，未覆盖"
    LibraryTrashStatus.FAILED -> "未能移动文件，原件未永久删除"
}

@Composable
internal fun LibraryTrashDialog(
    contents: LibraryTrashContents?,
    busy: Boolean,
    loadFailed: Boolean,
    lastResult: LibraryTrashResult?,
    onRestore: (LibraryTrashEntry) -> Unit,
    onClose: () -> Unit
) {
    KeJiAlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("文件库回收站") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("恢复会移回原位置，不会覆盖现有文件。", style = MaterialTheme.typography.bodySmall)
                lastResult?.let {
                    Text("${it.name}：${it.status.userLabel()}", style = MaterialTheme.typography.bodySmall,
                        color = if (it.status == LibraryTrashStatus.RESTORED) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error)
                }
                when {
                    loadFailed -> Text("暂时无法读取回收站，请关闭后重试。")
                    contents == null -> Text("正在读取回收站…")
                    contents.items.isEmpty() -> Text("回收站没有可恢复的文件。")
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 330.dp)) {
                        items(contents.items, key = { it.id }) { entry ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium)
                                    Text(entry.original.substringBeforeLast('/').replace("/", " / "),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { onRestore(entry) }, enabled = !busy) { Text("恢复") }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                if ((contents?.unreadable ?: 0) > 0) {
                    Text("有 ${contents?.unreadable} 项暂时无法读取，文件仍保留在回收站。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose, enabled = !busy) { Text("关闭") } }
    )
}

@Composable
internal fun LibraryTrashReport(results: List<LibraryTrashResult>, onClose: () -> Unit, onOpenTrash: () -> Unit) {
    val moved = results.count { it.status == LibraryTrashStatus.MOVED }
    val skipped = results.filterNot { it.status == LibraryTrashStatus.MOVED }
    KeJiAlertDialog(
        onDismissRequest = onClose,
        title = { Text("已移动 $moved 项，未移动 ${skipped.size} 项") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (moved > 0) Text("可从文件库回收站恢复。")
                skipped.forEach { item ->
                    Text("${item.name} · ${item.status.userLabel()}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = if (moved > 0) onOpenTrash else onClose) {
                Text(if (moved > 0) "查看回收站" else "关闭")
            }
        },
        dismissButton = {
            if (moved > 0) TextButton(onClick = onClose) { Text("关闭") }
        }
    )
}
