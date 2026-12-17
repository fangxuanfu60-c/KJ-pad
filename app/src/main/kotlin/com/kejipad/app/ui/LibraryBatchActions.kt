package com.kejipad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryBatchActions(
    count: Int,
    allVisibleSelected: Boolean,
    hasVisibleFiles: Boolean,
    busy: Boolean,
    onToggleVisible: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onClose: () -> Unit,
    onTrash: (() -> Unit)? = null
) {
    Text("已选 $count 项", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        TextButton(enabled = hasVisibleFiles && !busy, onClick = onToggleVisible) {
            Text(if (allVisibleSelected) "取消全选" else "全选当前列表")
        }
        OutlinedButton(enabled = count > 0 && !busy, onClick = onShare) { Text("批量分享") }
        OutlinedButton(enabled = count > 0 && !busy, onClick = onExport) { Text("导出 ZIP") }
        if (onTrash != null) TextButton(onClick = onTrash, enabled = count > 0 && !busy) {
            Text("移到回收站", color = if (count > 0 && !busy) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
        }
        TextButton(onClick = onClose, enabled = !busy) { Text("退出多选") }
        if (busy) CircularProgressIndicator(modifier = Modifier.padding(12.dp).size(20.dp), strokeWidth = 2.dp)
    }
}

@Composable
internal fun LibraryBatchFileRow(
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
        }
    }
}
