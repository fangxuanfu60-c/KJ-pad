package com.kejipad.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

private data class GuideStep(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val location: String
)

private val guideSteps = listOf(
    GuideStep(
        Icons.Default.CalendarMonth, "先把课表放进来",
        "在课表右上角的菜单里，可以从教务系统或 Excel 导入，也能手动加课。现在不导入，也可以录音。",
        "课表 · 右上角菜单"
    ),
    GuideStep(
        Icons.Default.Mic, "上课时手动开录",
        "在录音台点「开始课堂记录」。下课不会自动停；结束时先解开安全锁，再点「结束」。",
        "录音台 · 开始课堂记录"
    ),
    GuideStep(
        Icons.AutoMirrored.Outlined.MenuBook, "课后回看这一节",
        "在知识库里打开对应课次，查看录音和课堂记录。生成讲义后，也能在同一课次找到它。",
        "知识库 · 打开课次"
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FirstRunGuide(onClose: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val step = guideSteps[page.coerceIn(guideSteps.indices)]
    val scroll = rememberScrollState()
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(page) { scroll.scrollTo(0) }
    Dialog(onDismissRequest = onClose) {
        Surface(
            modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            tonalElevation = 3.dp
        ) {
            Column(
                Modifier.verticalScroll(scroll).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("课记 Pad · 使用引导", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = colors.primaryContainer) {
                        Icon(step.icon, contentDescription = null, tint = colors.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp).size(22.dp))
                    }
                    Text("第 ${page + 1} 步，共 ${guideSteps.size} 步",
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                }
                Text(step.title, style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                Text(step.description, style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
                Surface(
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryContainer
                ) {
                    Text(step.location, modifier = Modifier.padding(12.dp), color = colors.onSecondaryContainer,
                        style = MaterialTheme.typography.labelLarge)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onClose) { Text("跳过") }
                    if (page > 0) TextButton(onClick = { page-- }) { Text("上一步") }
                    Button(onClick = { if (page < guideSteps.lastIndex) page++ else onClose() }) {
                        Text(if (page < guideSteps.lastIndex) "继续" else "开始使用")
                    }
                }
            }
        }
    }
}

@Composable
internal fun FirstRunGuideSettingsCard(modifier: Modifier = Modifier) {
    var showing by rememberSaveable { mutableStateOf(false) }
    Surface(modifier, shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("首次使用引导", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("三步了解导入课表、课堂录音和课后回看。",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { showing = true }) { Text("重看引导") }
        }
    }
    if (showing) FirstRunGuide(onClose = { showing = false })
}
