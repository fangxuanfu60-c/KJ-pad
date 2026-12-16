package com.kejipad.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.SavedModelProfile

internal enum class TutorSideTab(val title: String) { EVIDENCE("依据"), SCOPE("资料"), HISTORY("历史"), AUDIO("原声") }

internal data class TutorPlayback(
    val positionSec: Int,
    val durationSec: Int,
    val playing: Boolean,
    val speed: Float,
    val toggle: () -> Unit,
    val seek: (Int) -> Unit,
    val cycleSpeed: () -> Unit,
    val markers: List<Pair<Int, String>> = emptyList()
)

internal fun tutorUsesDock(width: Dp): Boolean = width >= 700.dp

@Composable
internal fun TutorPaperTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val dark = base.surface.luminance() < .32f
    val colors = remember(base, dark) {
        val accent = if (dark) Color(0xFFA2D2B3) else Color(0xFF286650)
        val wash = if (dark) Color(0xFF344A3C) else Color(0xFFE6F1E7)
        val paper = if (dark) Color(0xFF222D27) else Color(0xFFFCFDF9)
        val workspace = if (dark) Color(0xFF191F1B) else Color(0xFFF1F3ED)
        val ink = if (dark) Color(0xFFE7EFE8) else Color(0xFF222F29)
        val quiet = if (dark) Color(0xFFB5C5B9) else Color(0xFF54675C)
        val rule = if (dark) Color(0xFF425448) else Color(0xFFD8DED4)
        base.copy(
            primary = accent, onPrimary = if (dark) Color(0xFF172D21) else Color.White,
            primaryContainer = wash, onPrimaryContainer = accent,
            background = workspace, onBackground = ink,
            surface = paper, onSurface = ink, onSurfaceVariant = quiet,
            surfaceVariant = if (dark) Color(0xFF304037) else Color(0xFFEFF3EC),
            outline = rule, outlineVariant = rule,
            surfaceContainerLowest = paper,
            surfaceContainerLow = if (dark) Color(0xFF29352D) else Color(0xFFF7F9F3),
            surfaceContainer = workspace,
            surfaceContainerHigh = if (dark) Color(0xFF35443B) else Color(0xFFE8EEE5),
            surfaceContainerHighest = if (dark) Color(0xFF3D4E43) else Color(0xFFE3ECE2)
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
internal fun TutorToolBar(
    range: String, busy: Boolean, hasAudio: Boolean, active: TutorSideTab?,
    openTab: (TutorSideTab) -> Unit, newChat: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val paperWidth = maxWidth
        val historyText = paperWidth >= 445.dp
        val padding = if (maxWidth >= 480.dp) 16.dp else 6.dp
        Row(
            Modifier.fillMaxWidth().padding(horizontal = padding, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (maxWidth >= 420.dp) 5.dp else 0.dp)
        ) {
            Box(Modifier.weight(1f)) {
                FilledTonalButton(
                    onClick = { openTab(TutorSideTab.SCOPE) }, enabled = !busy,
                    modifier = Modifier.testTag("tutor-scope").heightIn(min = 44.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.primaryContainer, contentColor = colors.primary
                    ),
                    contentPadding = PaddingValues(horizontal = if (paperWidth >= 430.dp) 11.dp else 7.dp, vertical = 3.dp)
                ) {
                    Icon(Icons.Outlined.MenuBook, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(range, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (paperWidth >= 350.dp) {
                        Spacer(Modifier.width(1.dp))
                        Icon(Icons.Outlined.ExpandMore, null, Modifier.size(13.dp))
                    }
                }
            }
            IconButton(
                onClick = { openTab(TutorSideTab.AUDIO) }, enabled = hasAudio,
                modifier = Modifier.testTag("tutor-audio")
            ) {
                Icon(Icons.Outlined.Headphones, "原声回放", Modifier.size(19.dp),
                    tint = if (!hasAudio) colors.onSurfaceVariant.copy(alpha = .42f) else if (active == TutorSideTab.AUDIO) colors.primary else colors.onSurfaceVariant)
            }
            if (historyText) {
                TextButton(onClick = { openTab(TutorSideTab.HISTORY) }, enabled = !busy,
                    modifier = Modifier.testTag("tutor-history"), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Outlined.History, null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.width(5.dp))
                    Text("历史", color = colors.onSurfaceVariant, maxLines = 1)
                }
            } else IconButton(onClick = { openTab(TutorSideTab.HISTORY) }, enabled = !busy, modifier = Modifier.testTag("tutor-history")) {
                Icon(Icons.Outlined.History, "历史会话", Modifier.size(19.dp), tint = colors.onSurfaceVariant)
            }
            OutlinedButton(
                onClick = newChat, enabled = !busy, modifier = Modifier.testTag("tutor-new"),
                border = BorderStroke(1.dp, colors.outline), shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text("新对话", style = MaterialTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1)
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TutorComposer(
    draft: String, edit: (String) -> Unit, focus: (Boolean) -> Unit,
    busy: Boolean, hasImage: Boolean, submit: () -> Unit, stop: () -> Unit,
    web: Boolean, toggleWeb: () -> Unit, think: Boolean, toggleThink: () -> Unit,
    model: SavedModelProfile?, selectModel: (SavedModelProfile?) -> Unit, settings: AppSettings,
    pictureActions: List<Pair<String, () -> Unit>>,
    playback: TutorPlayback?, showPlayBar: Boolean, openAudio: () -> Unit,
    attachments: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var editorFocused by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, top = 4.dp, bottom = 5.dp)) {
        if (showPlayBar && playback?.playing == true) {
            Surface(color = colors.primaryContainer, shape = RoundedCornerShape(9.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = playback.toggle, modifier = Modifier.size(42.dp)) {
                        Icon(Icons.Outlined.Pause, "暂停原声", Modifier.size(17.dp), tint = colors.primary)
                    }
                    Text("原声 · "+tutorTime(playback.positionSec), Modifier.weight(1f), color = colors.primary, style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = openAudio) { Text("展开") }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = colors.surface,
            border = BorderStroke(if (editorFocused) 1.5.dp else 1.dp, if (editorFocused) colors.primary else colors.outline)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 1.dp)) {
                attachments()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(onClick = { menu = "attach" }, modifier = Modifier.semantics {
                            contentDescription = "添加附件与提问选项"
                        }) {
                            Icon(Icons.Default.Add, null, tint = colors.onSurfaceVariant)
                        }
                        DropdownMenu(menu == "attach", { menu = "" }) {
                            pictureActions.forEach { (label, action) ->
                                DropdownMenuItem({ Text(label) }, { menu = ""; action() })
                            }
                            HorizontalDivider()
                            DropdownMenuItem({ Text(if (web) "关闭联网" else "启用联网") }, { menu = ""; toggleWeb() })
                            DropdownMenuItem({ Text(if (think) "关闭深度思考" else "启用深度思考") }, { menu = ""; toggleThink() })
                        }
                    }
                    BasicTextField(
                        draft, edit, modifier = Modifier.weight(1f).testTag("tutor-composer")
                            .onFocusChanged { editorFocused = it.isFocused; focus(it.isFocused) }
                            .semantics { contentDescription = "向 AI 提问" },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                        singleLine = !editorFocused, maxLines = if (editorFocused) 5 else 1,
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { if (!busy) submit() }),
                        decorationBox = { field ->
                            Box(Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 3.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                                if (draft.isEmpty()) Text("问一个问题，或接着追问…", color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                field()
                            }
                        }
                    )
                    TutorSend(busy, draft.isNotBlank() || hasImage, submit, stop)
                }
            }
        }
        val effectiveModel = model?.name?.takeIf { it.isNotBlank() }
            ?: settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 1.dp, end = 1.dp)) {
            val short = maxWidth < 360.dp
            Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Surface(
                        onClick = { menu = "model" }, shape = RoundedCornerShape(6.dp), color = colors.surface
                    ) {
                        Row(
                            Modifier.heightIn(min = 32.dp).padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(effectiveModel, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Outlined.ExpandMore, "选择模型", Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                        }
                    }
                    DropdownMenu(menu == "model", { menu = "" }) {
                        DropdownMenuItem({ Text((if (model == null) "✓ " else "") + "跟随设置 · " + settings.deepseekModel.trim().ifBlank { "deepseek-flash" }) },
                            { selectModel(null); menu = "" })
                        settings.savedModelProfiles.filter { it.targetType == "llm" && it.apiKey.isNotBlank() }.forEach { profile ->
                            DropdownMenuItem({ Text((if (model?.id == profile.id) "✓ " else "") + profile.name) },
                                { selectModel(profile); menu = "" })
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.widthIn(max = if (short) 128.dp else 210.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (short) 5.dp else 10.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("联网"+if (web) "开" else "关", style = MaterialTheme.typography.labelMedium,
                        color = if (web) colors.primary else colors.onSurfaceVariant)
                    Text((if (short) "思考" else "深度思考")+if (think) "开" else "关", style = MaterialTheme.typography.labelMedium,
                        color = if (think) colors.primary else colors.onSurfaceVariant)
                }
            }
        }
    }
}

internal fun tutorTime(seconds: Int): String {
    val sec = seconds.coerceAtLeast(0)
    return (sec / 60).toString().padStart(2, '0') + ":" + (sec % 60).toString().padStart(2, '0')
}
