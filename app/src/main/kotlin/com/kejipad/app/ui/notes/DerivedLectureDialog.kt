package com.kejipad.app.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CoursePromptPolicy
import com.kejipad.app.model.PromptPreset

@Composable
internal fun DerivedLectureDialog(
    note: ClassNote, mode: String, presets: List<PromptPreset>, onDismiss: () -> Unit, onSubmit: (String) -> Unit
) {
    var selected by remember(note.id, mode) { mutableStateOf(DerivedLecture.ORIGINAL) }
    val documentLabel = when (mode) { "record" -> "课堂记录"; "outline" -> "课程讲义"; else -> "记录和讲义" }
    val options = listOf(DerivedLecture.ORIGINAL to (if (note.lecturePromptSnapshot != null)
        "沿用本节 · " + DerivedLecture.originalLabel(note) else DerivedLecture.originalLabel(note))) +
        presets.map { DerivedLecture.fromPreset(it) to CoursePromptPolicy.label(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("另存$documentLabel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("用已有逐字稿生成一份新笔记，不重新转写，不覆盖原稿。模板仅这次使用。",
                    style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.heightIn(max = 288.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
                    options.forEach { (id, label) ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected == id, onClick = { selected = id }, role = Role.RadioButton),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioButton(selected = selected == id, onClick = null)
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSubmit(selected) }) { Text("生成并另存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
