package com.kejipad.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kejipad.app.ui.components.KeJiAlertDialog
import com.kejipad.app.ui.theme.KeJiPadTheme

/** Reopens settings for exactly one existing desktop widget, without touching the course data. */
class TimetableWidgetOptionsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val provider = ComponentName(this, TimetableWidgetProvider::class.java)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider != provider) {
            finish()
            return
        }
        val initial = TimetableWidgetOptions.read(this, id)
        enableEdgeToEdge()
        setContent {
            KeJiPadTheme {
                var theme by rememberSaveable { mutableStateOf(initial.theme) }
                var showWeekend by rememberSaveable { mutableStateOf(initial.showWeekend) }
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                KeJiAlertDialog(
                    onDismissRequest = ::finish,
                    title = { Text("桌面课表外观", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("只影响这个小组件，不改课表或其他小组件。", style = MaterialTheme.typography.bodySmall)
                            Text("配色", Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold)
                            Column(Modifier.selectableGroup()) {
                                TimetableWidgetTheme.entries.forEach { option ->
                                    Row(Modifier.fillMaxWidth().selectable(theme == option, role = Role.RadioButton) { theme = option }
                                        .padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(11.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(selected = theme == option, onClick = null)
                                        Text(option.title, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            Text("显示日期", Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold)
                            Column(Modifier.selectableGroup()) {
                                listOf(true to "显示周末", false to "只看工作日（周一至周五）").forEach { (value, label) ->
                                    Row(Modifier.fillMaxWidth().selectable(showWeekend == value, role = Role.RadioButton) { showWeekend = value }
                                        .padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(11.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(selected = showWeekend == value, onClick = null)
                                        Text(label, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    },
                    dismissButton = { TextButton(::finish) { Text("取消") } },
                    confirmButton = { Button(onClick = {
                        if (AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider == provider) {
                            TimetableWidgetOptions.save(this, id, TimetableWidgetOptions(theme, showWeekend))
                            TimetableWidgetProvider.requestUpdate(this)
                        }
                        finish()
                    }) { Text("保存") } }
                )
            }
        }
    }
}
