package com.kejipad.app.ui

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.*
import com.kejipad.app.ui.components.SchemeBadgeKind
import com.kejipad.app.ui.theme.KeJiPadTheme

/** Opt-in fixture variant only: no production activity, storage, account, mic, or network. */
@OptIn(ExperimentalComposeUiApi::class)
class TutorFixtureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val portrait = intent.getStringExtra("orientation") == "portrait"
        requestedOrientation = if (portrait) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.statusBars())
        val dark = intent.getBooleanExtra("dark", false)
        val scene = intent.getStringExtra("scene") ?: "long"
        setContent {
            KeJiPadTheme(themeMode = if (dark) "dark" else "light", oledDark = false) {
                Surface(Modifier.fillMaxSize().navigationBarsPadding().imePadding().semantics { testTagsAsResourceId = true }) {
                    Column(Modifier.fillMaxSize()) {
                        Text("演示资料 · 普通物理｜简谐振动", modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 7.dp),
                            style = MaterialTheme.typography.titleSmall)
                        HorizontalDivider()
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.widthIn(max = if (portrait) 650.dp else 1120.dp).fillMaxSize()) { FixturePane(scene) }
                        }
                    }
                }
            }
        }
    }
}

private val sample = ClassNote(
    id = "fixture-lecture", courseName = "普通物理", title = "简谐振动：位置、速度与能量", createdAtText = "2026-01-01",
    room = "演示教室", durationSec = 1420,
    summaryMarkdown = "回复力的方向总是指向平衡位置。动能和势能在振动过程中相互转换。",
    lectureRecordMarkdown = "经过平衡位置时速度最大，回复力为零。",
    transcript = listOf(TranscriptSegment(132, "经过平衡位置时，速度最大而回复力为零。"))
)
private val longAnswer = InClassQaEntry(
    id = "fixture-answer", timeSec = 0, question = "1", usedWebSearch = false,
    answerModelLabel = "qwen3.8-flash", sourceNoteIds = listOf(sample.id),
    answerMarkdown = """
        **速度回答「现在跑多快」，加速度回答「现在变速多快」。**

        到达平衡位置的一瞬间，速度已经达到最大，但不再增大。

        1. **接近平衡位置：** 回复力和速度同向，振子越来越快。
        2. **经过平衡位置：** 弹簧既不拉也不推，回复力为零，加速度也为零。之前积累的速度不会消失。
        3. **离开平衡位置：** 回复力转而和速度反向，振子开始减速。

        用能量理解也一样：在平衡位置，弹性势能最小，动能最大。

        课堂模拟片段：02:12。

        **检验自己的理解：** 如果把弹簧向右拉到最远后松手，你能分别指出这一刻的速度和加速度吗？
    """.trimIndent()
)

@Composable
private fun FixturePane(scene: String) {
    var turns by remember { mutableStateOf(when (scene) {
        "empty" -> emptyList()
        "short" -> listOf(longAnswer.copy(answerMarkdown = "收到。你想问本讲的哪一点？"))
        else -> listOf(longAnswer)
    }) }
    var refs by remember { mutableStateOf(listOf(sample.id)) }
    var draft by remember { mutableStateOf("") }
    var quote by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf(false) }
    var think by remember { mutableStateOf(true) }
    TutorPane(
        note = sample, semester = "fixture-semester", library = listOf(sample), refs = refs,
        setRefs = { refs = it; turns = emptyList(); draft = "" },
        branch = { draft = it.question; turns = emptyList() },
        turns = turns, history = listOf(AiStudySession("fixture-session", "平衡位置与速度", "2026-01-01", listOf(longAnswer))),
        routedBadges = mapOf(longAnswer.id to SchemeBadgeKind.QWEN),
        open = { turns = it?.turns.orEmpty(); draft = "" },
        delete = {}, legacy = {}, jump = {}, seek = {}, draft = draft, edit = { draft = it },
        send = {}, stop = {}, web = web, toggleWeb = { web = !web }, think = think, toggleThink = { think = !think },
        model = null, selectModel = {}, settings = AppSettings(deepseekModel = "qwen3.8-flash"),
        quote = quote, setQuote = { quote = it }, segment = null, clearSegment = {},
        image = null, clearImage = {}, camera = {}, gallery = {}, paste = {}, phone = {},
        focus = {}, hasLocalAudio = true
    )
}
