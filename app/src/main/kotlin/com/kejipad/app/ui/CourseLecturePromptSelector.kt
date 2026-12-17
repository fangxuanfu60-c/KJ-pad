package com.kejipad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.PromptPreset

@Composable
internal fun CourseLecturePromptSelector(
    courseId: String,
    week: Int,
    recurringId: String?,
    overrideId: String?,
    presets: List<PromptPreset>,
    onSelect: (String?, Int?) -> Unit
) {
    val recurring = presets.firstOrNull { it.id == recurringId }
    val exception = presets.firstOrNull { it.id == overrideId }
    val options = presets.map { it.id to if (it.id == "default") "听课" else it.name }
    fun label(id: String?) = options.firstOrNull { it.first == id }?.second ?: "听课"

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("总结 / 记录模板", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        PromptChoiceRow(
            key = courseId, tag = "course-prompt-recurring", title = "这个位置每周",
            current = label(recurring?.id), selectedId = recurring?.id ?: "default",
            options = options, onSelect = { onSelect(it?.takeUnless { id -> id == "default" }, null) }
        )
        PromptChoiceRow(
            key = "$courseId:$week", tag = "course-prompt-exception", title = "仅第 $week 周这节",
            current = if (exception != null) label(exception.id) else "跟随每周",
            selectedId = exception?.id,
            options = listOf(null to "跟随每周") + options,
            onSelect = { onSelect(it, week) }
        )
        if ((recurringId != null && recurring == null) || (overrideId != null && exception == null)) {
            Text("原方案已删除，已回退到上一级模板。", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PromptChoiceRow(
    key: String, tag: String, title: String, current: String, selectedId: String?,
    options: List<Pair<String?, String>>, onSelect: (String?) -> Unit
) {
    var expanded by remember(key) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.testTag(tag)) {
                Text(current, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ExpandMore, contentDescription = null)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (id, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        expanded = false
                        onSelect(id)
                    }, trailingIcon = if (id == selectedId) ({ Icon(Icons.Default.Check, contentDescription = null) }) else null)
                }
            }
        }
    }
}
