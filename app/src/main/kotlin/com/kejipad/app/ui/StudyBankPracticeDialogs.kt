package com.kejipad.app.ui

import com.kejipad.app.ui.theme.onTint
import com.kejipad.app.ui.theme.keJiColors
import android.media.MediaPlayer
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.ClozeSegment
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyQuestionType
import com.kejipad.app.model.StudyRating
import com.kejipad.app.storage.RecordedSpanMapper
import com.kejipad.app.ui.components.KeJiStatusTag
import com.kejipad.app.ui.components.KeJiStatusTone
import com.kejipad.app.ui.components.LocalKeJiFeedback
import com.kejipad.app.ui.components.RichNoteContent
import com.kejipad.app.ui.components.SlideImageLightboxDialog
import com.kejipad.app.ui.components.keJiConfirmPop
import com.kejipad.app.ui.components.keJiShake
import com.kejipad.app.ui.components.rememberDecodedImageBitmap
import com.kejipad.app.ui.components.rememberKeJiHaptics
import com.kejipad.app.ui.theme.KeJiRadius
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

private val circledNumbers = listOf("①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨", "⑩")

private fun formatStudyTimestamp(sec: Int): String =
    String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60)

private fun blankNumberBadge(index: Int): String =
    circledNumbers.getOrNull(index - 1) ?: "$index"

@Stable
internal class StudyAudioSnippetPlayer {
    private var mediaPlayer: MediaPlayer? = null
    var playingQuestionId by mutableStateOf<String?>(null)
        private set
    var clipStartSec by mutableIntStateOf(0)
        private set
    var currentSec by mutableIntStateOf(0)
        private set
    var clipEndSec by mutableIntStateOf(0)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    fun toggle(questionId: String, audioPath: String, anchorSec: Int) {
        if (playingQuestionId == questionId) {
            stop()
            return
        }
        stop()
        if (audioPath.isBlank() || !File(audioPath).exists()) {
            errorMessage = "当前笔记未保留本地录音文件"
            return
        }
        val startSec = (anchorSec - 3).coerceAtLeast(0)
        val endLimitSec = startSec + 35
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(audioPath)
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    errorMessage = "录音片段播放失败"
                    true
                }
                prepare()
                val durationSec = (duration / 1000).coerceAtLeast(1)
                val targetMs = (startSec.coerceAtMost(durationSec - 1) * 1000).coerceAtLeast(0)
                seekTo(targetMs)
                start()
            }
            mediaPlayer = mp
            playingQuestionId = questionId
            clipStartSec = startSec
            currentSec = startSec
            clipEndSec = endLimitSec
            errorMessage = null
        }.onFailure { err ->
            stop()
            errorMessage = "无法播放录音片段：${err.message}"
        }
    }

    fun pollAndStopIfExpired() {
        val mp = mediaPlayer ?: return
        runCatching {
            if (!mp.isPlaying) {
                stop()
                return
            }
            val sec = mp.currentPosition / 1000
            currentSec = sec
            if (sec >= clipEndSec) {
                stop()
            }
        }.onFailure {
            stop()
        }
    }

    fun stop() {
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        playingQuestionId = null
    }
}

@Composable
private fun rememberStudyAudioSnippetPlayer(activeQuestionId: String, isActiveScreen: Boolean): StudyAudioSnippetPlayer {
    val player = remember { StudyAudioSnippetPlayer() }
    val feedback = LocalKeJiFeedback.current
    LaunchedEffect(activeQuestionId, isActiveScreen) {
        if (!isActiveScreen || (player.playingQuestionId != null && player.playingQuestionId != activeQuestionId)) {
            player.stop()
        }
    }
    LaunchedEffect(player.playingQuestionId) {
        while (player.playingQuestionId != null) {
            delay(250L)
            player.pollAndStopIfExpired()
        }
    }
    LaunchedEffect(player.errorMessage) {
        val msg = player.errorMessage
        if (!msg.isNullOrBlank()) {
            feedback?.show(msg, KeJiStatusTone.WARNING)
            player.errorMessage = null
        }
    }
    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }
    return player
}

private class StudyKeyBindings {
    var onSpace: (() -> Unit)? = null
    var onNumber: ((Int) -> Unit)? = null
    var onToggleAudio: (() -> Unit)? = null
    var onUndo: (() -> Unit)? = null
    var onToggleHint: (() -> Unit)? = null
    var isTypingInField by mutableStateOf(false)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudyPracticeStage(
    question: StudyBankQuestion,
    lectureTitle: String,
    position: Int,
    total: Int,
    useWordBankDefault: Boolean,
    showHintByDefault: Boolean,
    autoAdvanceChoice: Boolean,
    isGeneratingCurrentNote: Boolean,
    showMobileBack: Boolean,
    onMobileBack: () -> Unit,
    onOpenSource: () -> Unit,
    onUpgradeLectureWithAi: () -> Unit,
    onToggleStar: () -> Unit,
    onDeleteQuestion: (() -> Unit)?,
    demo: Boolean,
    misses: Set<String>,
    onRateWithMisses: (StudyRating, Set<String>) -> Unit,
    onRate: (StudyRating?) -> Unit,
    note: ClassNote? = null,
    settings: AppSettings = AppSettings(),
    isActiveScreen: Boolean = true,
    canUndo: Boolean = false,
    onUndo: () -> Unit = {},
    canStepQueue: Boolean = false,
    onStepPrev: () -> Unit = {},
    onStepNext: () -> Unit = {},
    onOpenSourceAt: ((Int?, String) -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberKeJiHaptics()
    val askScope = rememberCoroutineScope()
    val reviewPrefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("question_review", 0)
    var disputed by remember(question.id) { mutableStateOf(reviewPrefs.getBoolean(question.id,false)) }
    var moreMenu by remember(question.id) { mutableStateOf(false) }
    var previewSlide by remember(question.id) { mutableStateOf<SlideAttachment?>(null) }
    val keyBindings = remember(question.id) { StudyKeyBindings() }
    val stageFocusRequester = remember { FocusRequester() }
    val cardEnterAlpha = remember(question.id) { Animatable(0.35f) }
    val cardEnterOffset = remember(question.id) { Animatable(10f) }

    var inlineAskExpanded by remember(question.id) { mutableStateOf(false) }
    var inlineAskQuestion by remember(question.id) { mutableStateOf("") }
    var inlineAskDraft by remember(question.id) { mutableStateOf("") }
    var inlineAskAnswer by remember(question.id) { mutableStateOf("") }
    var inlineAskLoading by remember(question.id) { mutableStateOf(false) }
    var inlineAskError by remember(question.id) { mutableStateOf<String?>(null) }
    var activeAskJob by remember(question.id) { mutableStateOf<Job?>(null) }
    DisposableEffect(question.id) {
        onDispose { activeAskJob?.cancel() }
    }

    fun triggerInlineAsk(rawPrompt: String) {
        val cleanQ = rawPrompt.trim()
        if (cleanQ.isBlank()) return
        activeAskJob?.cancel()
        inlineAskExpanded = true
        inlineAskQuestion = cleanQ
        inlineAskDraft = ""
        inlineAskAnswer = ""
        inlineAskError = null
        inlineAskLoading = true
        val contextBlock = buildInlineQuestionContext(question, note)
        activeAskJob = askScope.launch {
            val res = DeepSeekAndAsrClient.streamClassroomAskWithDeepSeek(
                question = cleanQ,
                courseName = note?.courseName?.ifBlank { question.courseName } ?: question.courseName,
                keywords = "",
                lectureContext = contextBlock,
                history = emptyList(),
                settings = settings,
                enableWebSearch = false,
                enableThinking = false,
                compactFloatingMode = false,
                onResetStream = { inlineAskAnswer = "" },
                onContentDelta = { delta -> inlineAskAnswer += delta }
            )
            inlineAskLoading = false
            res.onSuccess { sr ->
                if (inlineAskAnswer.isBlank() && sr.fullAnswer.isNotBlank()) {
                    inlineAskAnswer = sr.fullAnswer
                }
            }.onFailure { err ->
                if (err !is kotlinx.coroutines.CancellationException) {
                    inlineAskError = err.message ?: "模型请求失败，请检查设置"
                }
            }
        }
    }

    LaunchedEffect(question.id) {
        cardEnterAlpha.animateTo(1f, animationSpec = tween(170, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(question.id) {
        cardEnterOffset.animateTo(0f, animationSpec = tween(190, easing = FastOutSlowInEasing))
    }

    val matchedAnchor = remember(question.id, question.matchedSec, note?.anchors) {
        if (demo) null else StudyAiQuestionGenerator.findMatchedAnchor(question, note)
    }
    val matchedSlide = remember(question.id, question.matchedSec, note?.attachments) {
        if (demo) null else StudyAiQuestionGenerator.findRelevantSlide(question, note)
    }
    val audioPath = note?.audioPath.orEmpty()
    val hasLocalAudio by produceState(initialValue = false, key1 = note?.id, key2 = audioPath) {
        value = withContext(Dispatchers.IO) {
            audioPath.isNotBlank() && File(audioPath).exists()
        }
    }
    val snippetPlayer = rememberStudyAudioSnippetPlayer(question.id, isActiveScreen)

    fun openSourceAt(sec: Int?, quote: String) {
        snippetPlayer.stop()
        if (onOpenSourceAt != null) onOpenSourceAt(sec, quote) else onOpenSource()
    }

    keyBindings.onToggleAudio = if (!demo && hasLocalAudio && question.matchedSec != null) {
        { snippetPlayer.toggle(question.id, audioPath, question.matchedSec) }
    } else null
    keyBindings.onUndo = if (!demo && canUndo) {
        {
            haptics.tick()
            onUndo()
        }
    } else null

    LaunchedEffect(isActiveScreen, question.id, previewSlide, moreMenu) {
        if (isActiveScreen && previewSlide == null && !moreMenu && !keyBindings.isTypingInField) {
            runCatching { stageFocusRequester.requestFocus() }
        }
    }

    val inlineAiCard: @Composable () -> Unit = {
        AnimatedVisibility(visible = inlineAskExpanded && !demo) {
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = cs.surface,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(15.dp), tint = cs.primary)
                            Text(
                                text = "题内助教追问",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                activeAskJob?.cancel()
                                inlineAskLoading = false
                                inlineAskExpanded = false
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "关闭追问", modifier = Modifier.size(15.dp))
                        }
                    }

                    val quickChips = remember(question.id, question.questionType) {
                        if (question.questionType == StudyQuestionType.CHOICE) {
                            listOf("解析易混干扰项", "为何选这个答案？", "考场如何快速排除")
                        } else {
                            listOf("用通俗例子讲懂", "编一句好记口诀", "最容易漏掉哪一点？")
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickChips.forEach { chip ->
                            Surface(
                                shape = RoundedCornerShape(KeJiRadius.Control),
                                color = cs.primaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)),
                                modifier = Modifier.clickable(enabled = !inlineAskLoading) {
                                    haptics.tick()
                                    triggerInlineAsk(chip)
                                }
                            ) {
                                Text(
                                    text = chip,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.primary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (inlineAskQuestion.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = cs.background,
                            border = BorderStroke(1.dp, cs.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "问：$inlineAskQuestion",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurfaceVariant
                                )
                                when {
                                    inlineAskError != null -> Text(
                                        text = inlineAskError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.error
                                    )
                                    inlineAskLoading && inlineAskAnswer.isBlank() -> Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Text("正在结合本题与课堂上下文解答…", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                                    }
                                    inlineAskAnswer.isNotBlank() -> RichNoteContent(
                                        markdown = com.kejipad.app.ui.components.liveMarkdown(inlineAskAnswer, inlineAskLoading),
                                        onTimestampClick = { sec -> openSourceAt(sec, question.sourceQuote) }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = inlineAskDraft,
                            onValueChange = { inlineAskDraft = it },
                            placeholder = {
                                Text("针对这道题继续追问…", style = MaterialTheme.typography.bodySmall)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { keyBindings.isTypingInField = it.isFocused },
                            shape = RoundedCornerShape(KeJiRadius.Control)
                        )
                        if (inlineAskLoading) {
                            OutlinedButton(
                                onClick = {
                                    activeAskJob?.cancel()
                                    inlineAskLoading = false
                                },
                                shape = RoundedCornerShape(KeJiRadius.Control)
                            ) {
                                Text("停止", color = cs.error)
                            }
                        } else {
                            Button(
                                onClick = { triggerInlineAsk(inlineAskDraft) },
                                enabled = inlineAskDraft.isNotBlank(),
                                shape = RoundedCornerShape(KeJiRadius.Control)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("问")
                            }
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.surface)
            .focusRequester(stageFocusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (!isActiveScreen || previewSlide != null || moreMenu || keyBindings.isTypingInField) {
                    return@onPreviewKeyEvent false
                }
                if (ev.type != KeyEventType.KeyDown || ev.nativeKeyEvent.repeatCount > 0) {
                    return@onPreviewKeyEvent false
                }
                if (ev.isCtrlPressed && !ev.isAltPressed && !ev.isMetaPressed &&
                    ev.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_Z
                ) {
                    val cb = keyBindings.onUndo ?: return@onPreviewKeyEvent false
                    cb()
                    return@onPreviewKeyEvent true
                }
                if (ev.isCtrlPressed || ev.isAltPressed || ev.isMetaPressed) {
                    return@onPreviewKeyEvent false
                }
                when (ev.nativeKeyEvent.keyCode) {
                    AndroidKeyEvent.KEYCODE_SPACE, AndroidKeyEvent.KEYCODE_ENTER -> {
                        val cb = keyBindings.onSpace ?: return@onPreviewKeyEvent false
                        cb()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_1, AndroidKeyEvent.KEYCODE_NUMPAD_1 -> {
                        val cb = keyBindings.onNumber ?: return@onPreviewKeyEvent false
                        cb(1)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_2, AndroidKeyEvent.KEYCODE_NUMPAD_2 -> {
                        val cb = keyBindings.onNumber ?: return@onPreviewKeyEvent false
                        cb(2)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_3, AndroidKeyEvent.KEYCODE_NUMPAD_3 -> {
                        val cb = keyBindings.onNumber ?: return@onPreviewKeyEvent false
                        cb(3)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_4, AndroidKeyEvent.KEYCODE_NUMPAD_4 -> {
                        val cb = keyBindings.onNumber ?: return@onPreviewKeyEvent false
                        cb(4)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_H -> {
                        val cb = keyBindings.onToggleHint ?: return@onPreviewKeyEvent false
                        cb()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DEL -> {
                        val cb = keyBindings.onUndo ?: return@onPreviewKeyEvent false
                        cb()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_S -> {
                        if (!demo) {
                            onToggleStar()
                            true
                        } else false
                    }
                    AndroidKeyEvent.KEYCODE_P -> {
                        val cb = keyBindings.onToggleAudio ?: return@onPreviewKeyEvent false
                        cb()
                        true
                    }
                    else -> false
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showMobileBack) {
                IconButton(onClick = onMobileBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回题单", modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = if (demo) "示例 · 不记进度" else "本轮 $position / $total",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = cs.primary
            )
            if (!demo && !showMobileBack) {
                val animatedProgress by animateFloatAsState(
                    targetValue = if (total > 0) (position - 1).toFloat() / total else 0f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "studyStageProgress"
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.width(68.dp).height(4.dp).clip(RoundedCornerShape(999.dp)),
                    color = cs.primary,
                    trackColor = cs.outlineVariant.copy(alpha = 0.6f)
                )
            }
            if (matchedAnchor != null && !demo) {
                KeJiStatusTag(
                    text = if (matchedAnchor.label.contains("手动")) "★ 手标重点" else "★ 课中重点",
                    tone = KeJiStatusTone.WARNING
                )
            }
            Text(lectureTitle, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            if (!demo && canUndo) {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = keJiColors.warning.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, keJiColors.warning.copy(alpha = 0.42f)),
                    modifier = Modifier.clickable {
                        haptics.tick()
                        onUndo()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "撤回上题",
                            modifier = Modifier.size(13.dp),
                            tint = keJiColors.warning
                        )
                        Text(
                            text = "撤回",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = keJiColors.warning
                        )
                    }
                }
            }
            if (!demo && canStepQueue) {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = cs.background,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { haptics.tick(); onStepPrev() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "上一题", modifier = Modifier.size(18.dp))
                        }
                        Box(modifier = Modifier.width(1.dp).height(14.dp).background(cs.outlineVariant))
                        IconButton(
                            onClick = { haptics.tick(); onStepNext() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "下一题", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (disputed) Text("待复核", color = cs.error)
            if (!demo && onDeleteQuestion != null && !question.isLocalFallback) {
                TextButton(
                    onClick = {
                        haptics.tick()
                        onDeleteQuestion()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("屏蔽此题", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
            }
            if (!demo) IconButton(onClick = { haptics.tick(); onToggleStar() }) {
                Icon(if (question.starred) Icons.Default.Star else Icons.Default.StarBorder, "收藏此题",
                    tint = if (question.starred) keJiColors.warning else cs.onSurfaceVariant)
            }
            if (!demo)
            Box {
                IconButton(onClick = { moreMenu = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "更多操作", modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                    DropdownMenuItem(text = { Text(if (disputed) "取消待复核标记" else "答案存疑 · 标记待复核") },
                        onClick = {
                            disputed = !disputed
                            reviewPrefs.edit().putBoolean(question.id, disputed).apply()
                            moreMenu = false
                        })
                    DropdownMenuItem(
                        text = { Text("查看来源笔记") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(17.dp)) },
                        onClick = { moreMenu = false; openSourceAt(question.matchedSec, question.sourceQuote) }
                    )
                    DropdownMenuItem(
                        text = { Text("本轮跳过此题") },
                        onClick = { moreMenu = false; onRate(null) }
                    )
                    if (onDeleteQuestion != null && !question.isLocalFallback) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("归档此题", color = cs.error) },
                            leadingIcon = { Icon(Icons.Default.DeleteOutline, null, Modifier.size(17.dp), tint = cs.error) },
                            onClick = { moreMenu = false; onDeleteQuestion() }
                        )
                    }
                }
            }
        }

        val framework = question.questionType == StudyQuestionType.CLOZE && question.rubricPoints.isNotEmpty()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer {
                    alpha = cardEnterAlpha.value
                    translationX = cardEnterOffset.value.dp.toPx()
                }
        ) {
        Text(if (question.questionType == StudyQuestionType.CLOZE && !framework) "理解填空" else question.conceptName, Modifier.padding(horizontal = 26.dp, vertical = 4.dp),
            fontSize = 25.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
        val recordedSpans = note?.recordedSpans.orEmpty()
        if (framework || question.questionType == StudyQuestionType.SHORT_ANSWER) {
            FrameworkBody(
                q = question,
                cloze = framework,
                demo = demo,
                misses = misses,
                preferWords = useWordBankDefault,
                matchedAnchor = matchedAnchor,
                matchedSlide = matchedSlide,
                recordedSpans = recordedSpans,
                hasLocalAudio = hasLocalAudio,
                audioPath = audioPath,
                snippetPlayer = snippetPlayer,
                keyBindings = keyBindings,
                inlineAiExpanded = inlineAskExpanded,
                onToggleInlineAi = if (demo) null else ({ inlineAskExpanded = !inlineAskExpanded }),
                inlineAiContent = inlineAiCard,
                onPreviewSlide = { previewSlide = it },
                openSource = { openSourceAt(question.matchedSec, question.sourceQuote) },
                rate = onRateWithMisses
            )
        } else {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(26.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    when (question.questionType) {
                        StudyQuestionType.CLOZE -> ClozeCardBody(
                            question = question,
                            useWordBankDefault = useWordBankDefault,
                            showHintByDefault = showHintByDefault,
                            isGeneratingCurrentNote = isGeneratingCurrentNote,
                            matchedAnchor = matchedAnchor,
                            matchedSlide = matchedSlide,
                            recordedSpans = recordedSpans,
                            hasLocalAudio = hasLocalAudio,
                            audioPath = audioPath,
                            snippetPlayer = snippetPlayer,
                            keyBindings = keyBindings,
                            inlineAiExpanded = inlineAskExpanded,
                            onToggleInlineAi = if (demo) null else ({ inlineAskExpanded = !inlineAskExpanded }),
                            inlineAiContent = inlineAiCard,
                            onPreviewSlide = { previewSlide = it },
                            onOpenSource = { openSourceAt(question.matchedSec, question.sourceQuote) },
                            onUpgradeLectureWithAi = onUpgradeLectureWithAi,
                            onRate = onRate
                        )
                        StudyQuestionType.CHOICE -> ChoiceCardBody(
                            question = question,
                            position = position,
                            total = total,
                            autoAdvanceChoice = autoAdvanceChoice,
                            isGeneratingCurrentNote = isGeneratingCurrentNote,
                            matchedAnchor = matchedAnchor,
                            matchedSlide = matchedSlide,
                            recordedSpans = recordedSpans,
                            hasLocalAudio = hasLocalAudio,
                            audioPath = audioPath,
                            snippetPlayer = snippetPlayer,
                            keyBindings = keyBindings,
                            inlineAiExpanded = inlineAskExpanded,
                            onToggleInlineAi = if (demo) null else ({ inlineAskExpanded = !inlineAskExpanded }),
                            inlineAiContent = inlineAiCard,
                            onPreviewSlide = { previewSlide = it },
                            onOpenSource = { openSourceAt(question.matchedSec, question.sourceQuote) },
                            onUpgradeLectureWithAi = onUpgradeLectureWithAi,
                            onRate = onRate
                        )
                        StudyQuestionType.SHORT_ANSWER -> Unit
                    }
            }
        }
        }
    }

    previewSlide?.let { slide ->
        SlideImageLightboxDialog(
            attachment = slide,
            recordedSpans = note?.recordedSpans.orEmpty(),
            isAnalyzing = false,
            onDismiss = { previewSlide = null },
            onJumpTimestamp = { sec ->
                previewSlide = null
                openSourceAt(sec, question.sourceQuote)
            },
            onAnalyze = null,
            onAppendToSummary = null,
            onAskWithSlide = null,
            onSaveCaption = null,
            onDelete = null
        )
    }
}

internal fun buildInlineQuestionContext(question: StudyBankQuestion, note: ClassNote?): String = buildString {
    append("【所属章节】").append(question.chapterTitle).append('\n')
    append("【核心概念】").append(question.conceptName).append('\n')
    append("【题型】").append(question.questionType.label).append('\n')
    append("【题干】").append(question.stem).append('\n')
    when (question.questionType) {
        StudyQuestionType.CHOICE -> {
            if (question.options.isNotEmpty()) {
                appendLine("以以下显示顺序解释字母，回答时同时写出选项含义。参考标记仅供核查，若题干不足以排除其他选项，应明确指出缺失条件。")
                if (question.explanation.isNotBlank()) appendLine(question.explanation)
                append("【选项与解析】\n")
                question.options.forEachIndexed { idx, opt ->
                    val prefix = if (idx == question.correctIndex) "(正确)" else "(干扰)"
                    val reason = question.optionReasons.getOrNull(idx).orEmpty()
                    append("${'A' + idx}. $opt $prefix")
                    if (reason.isNotBlank()) append(" — $reason")
                    append('\n')
                }
            }
        }
        StudyQuestionType.CLOZE -> {
            if (question.clozeTemplate.isNotBlank()) {
                append("【挖空原文】").append(question.clozeTemplate).append('\n')
            }
            if (question.rubricPoints.isNotEmpty()) {
                append("【要素列表】\n").append(question.rubricPoints.joinToString("\n")).append('\n')
            }
        }
        StudyQuestionType.SHORT_ANSWER -> {
            if (question.rubricPoints.isNotEmpty()) {
                append("【得分要点】\n").append(question.rubricPoints.joinToString("\n")).append('\n')
            }
            if (question.referenceAnswer.isNotBlank()) {
                append("【参考答案】").append(question.referenceAnswer).append('\n')
            }
        }
    }
    if (question.sourceQuote.isNotBlank()) {
        append("【课堂原句引用】").append(question.sourceQuote).append('\n')
    }
    val matchedSec = question.matchedSec
    if (note != null && matchedSec != null && note.transcript.isNotEmpty()) {
        val nearby = note.transcript
            .filter { kotlin.math.abs(it.timeSec - matchedSec) <= 90 }
            .sortedBy { it.timeSec }
            .joinToString("\n") { "[${formatStudyTimestamp(it.timeSec)}] ${it.text.trim()}" }
        if (nearby.isNotBlank()) {
            append("【相邻课堂转写上下文】\n").append(nearby.take(2500))
        }
    }
}

@Composable
private fun FrameworkSegmentedSwitch(
    options: List<Pair<Boolean, String>>,
    selected: Boolean,
    onSelect: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Control),
        color = cs.background,
        border = BorderStroke(1.dp, cs.outlineVariant)
    ) {
        Row(modifier = Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            options.forEach { (value, label) ->
                val active = selected == value
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = if (active) cs.primary else Color.Transparent,
                    modifier = Modifier.clickable { onSelect(value) }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) cs.onPrimary else cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.FrameworkBody(
    q: StudyBankQuestion,
    cloze: Boolean,
    demo: Boolean,
    misses: Set<String>,
    preferWords: Boolean,
    matchedAnchor: BookmarkAnchor?,
    matchedSlide: SlideAttachment?,
    recordedSpans: List<com.kejipad.app.model.RecordedSpan>,
    hasLocalAudio: Boolean,
    audioPath: String,
    snippetPlayer: StudyAudioSnippetPlayer,
    keyBindings: StudyKeyBindings,
    inlineAiExpanded: Boolean = false,
    onToggleInlineAi: (() -> Unit)? = null,
    inlineAiContent: @Composable () -> Unit = {},
    onPreviewSlide: (SlideAttachment) -> Unit,
    openSource: () -> Unit,
    rate: (StudyRating, Set<String>) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberKeJiHaptics()
    val points = q.rubricPoints
    val progressSaver = listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<String>, String>(
        save = { it.toList() }, restore = { it.toMutableStateList() })
    val opened = rememberSaveable(q.id, saver = progressSaver) { mutableStateListOf<String>() }
    val checked = rememberSaveable(q.id, saver = progressSaver) { mutableStateListOf<String>() }
    val drag = remember(q.id) { CardDrag() }
    val scroll = rememberScrollState()
    EdgeScroll(drag, scroll)
    var selected by rememberSaveable(q.id) { mutableStateOf<String?>(null) }
    var wrong by remember(q.id) { mutableStateOf<String?>(null) }
    val missed = rememberSaveable(q.id, saver = progressSaver) { mutableStateListOf<String>() }
    var reverse by rememberSaveable(q.id) { mutableStateOf(false) }
    var focus by rememberSaveable(q.id) { mutableStateOf(misses.isNotEmpty() && misses.size < points.size) }
    var words by rememberSaveable(q.id) { mutableStateOf(preferWords) }
    var reveal by rememberSaveable(q.id) { mutableStateOf(false) }
    var skeletonHint by rememberSaveable(q.id) { mutableStateOf(false) }
    var error by rememberSaveable(q.id) { mutableStateOf("") }
    var draft by rememberSaveable(q.id) { mutableStateOf("") }
    var write by rememberSaveable(q.id) { mutableStateOf(false) }
    val targets = points.filter { !focus || it in misses }
    val active = nextSlot(targets.filterNot { it in opened },selected)
    val shown = reveal || (cloze && active == null)
    val bank = rememberSaveable(q.id, focus) { ArrayList(targets.shuffled()) }
    fun reset() { opened.clear(); checked.clear(); missed.clear(); selected=null; wrong=null; drag.clear(); reveal = false; error = "" }
    fun submitRating(rating: StudyRating) {
        when (rating) {
            StudyRating.MASTERED -> haptics.confirm()
            StudyRating.PARTIAL -> haptics.tick()
            StudyRating.FORGOT -> haptics.reject()
        }
        val missing = targets.toSet() - checked.toSet()
        rate(rating, when (rating) {
            StudyRating.MASTERED -> emptySet()
            StudyRating.FORGOT -> targets.toSet()
            StudyRating.PARTIAL -> missing.ifEmpty { targets.toSet() }
        })
    }

    keyBindings.onSpace = if (!shown) {
        {
            if (cloze && active != null && !words) {
                haptics.confirm()
                opened.add(active)
                error = ""
            } else {
                haptics.tick()
                reveal = true
            }
        }
    } else null
    keyBindings.onToggleHint = if (!cloze && !shown && points.isNotEmpty()) {
        {
            haptics.tick()
            skeletonHint = !skeletonHint
        }
    } else null
    keyBindings.onNumber = if (shown) {
        { num ->
            when (num) {
                1 -> submitRating(StudyRating.FORGOT)
                2 -> submitRating(StudyRating.PARTIAL)
                3 -> submitRating(StudyRating.MASTERED)
            }
        }
    } else null

    var pickedCardWord by remember(q.id) { mutableStateOf<String?>(null) }
    fun submitFrameworkWord(word: String, target: String) {
        if (target in targets && target !in opened) {
            selected = target
            if (target.substringBefore('：') == word) {
                haptics.confirm()
                if (target !in missed) checked.add(target)
                opened.add(target)
                selected = null
                pickedCardWord = null
                error = ""
                wrong = null
            } else {
                haptics.reject()
                if (target !in missed) missed.add(target)
                wrong = word
                pickedCardWord = null
                error = "第 ${points.indexOf(target)+1} 空不匹配，再试一次"
            }
        }
    }

    Column(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { drag.viewport=it.boundsInWindow() }.verticalScroll(scroll)
        .padding(horizontal = 26.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(q.stem, fontSize = 19.sp, lineHeight = 31.sp)
        if (cloze && !shown) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
            ) {
                FrameworkSegmentedSwitch(
                    options = listOf(false to "遮名称", true to "遮解释"),
                    selected = reverse,
                    onSelect = { next ->
                        if (next != reverse) {
                            haptics.tick()
                            reverse = next
                            reset()
                        }
                    }
                )
                if (!reverse) {
                    FrameworkSegmentedSwitch(
                        options = listOf(false to "点按揭晓", true to "词卡填空"),
                        selected = words,
                        onSelect = { next ->
                            if (next != words) {
                                haptics.tick()
                                words = next
                                reset()
                            }
                        }
                    )
                }
                if (misses.isNotEmpty() && misses.size < points.size) {
                    FrameworkSegmentedSwitch(
                        options = listOf(false to "练全部", true to "只练遗漏(${misses.size})"),
                        selected = focus,
                        onSelect = { next ->
                            if (next != focus) {
                                haptics.tick()
                                focus = next
                                reset()
                            }
                        }
                    )
                }
            }
        } else if (!shown) {
            Spacer(Modifier.height(6.dp))
            Text("先脱离提示作答，再按得分点自查（或点下方「提示骨架」先回忆框架）。", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (skeletonHint && points.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Card),
                    color = cs.primaryContainer.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.32f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Lightbulb, null, modifier = Modifier.size(14.dp), tint = cs.primary)
                            Text(
                                text = "提纲骨架提示（仅显维度词，尝试口述后半句 · H 键收起）",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary
                            )
                        }
                        points.forEachIndexed { idx, row ->
                            val prefix = row.substringBefore('：').takeIf { it != row && it.isNotBlank() }
                                ?: row.take(8).let { if (row.length > 8) "$it…" else it }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = (idx + 1).toString().padStart(2, '0'),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary
                                )
                                Text(
                                    text = "$prefix：＿＿＿＿＿＿＿＿",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface
                                )
                            }
                        }
                    }
                }
            }
            if (write) OutlinedTextField(
                draft, { draft = it.take(3000) },
                Modifier.fillMaxWidth().onFocusChanged { keyBindings.isTypingInField = it.isFocused },
                minLines = 4, maxLines = 8,
                placeholder = { Text("写下关键词，或直接口述…") },
                shape = RoundedCornerShape(KeJiRadius.Card)
            )
            else TextButton(onClick = { write = true }, shape = RoundedCornerShape(KeJiRadius.Control)) { Text("＋  写下我的回答") }
        }
        if (shown) {
            keyBindings.isTypingInField = false
            if (draft.isNotBlank()) Text("我的回答：$draft")
            if (!cloze && q.referenceAnswer != points.joinToString("\n")) Text(q.referenceAnswer, fontSize = 17.sp)
            Text("勾选独立答出的要点   " + checked.size + " / " + targets.size, color = cs.primary, fontWeight = FontWeight.Bold)
        }
        if (cloze || shown) {
            points.forEachIndexed { i, row ->
                val targeted = row in targets
                val hidden = !shown && row !in opened && targeted
                val interactive = cloze && hidden && !reverse && words
                val isSpotlight = interactive && row == (drag.hover ?: active)
                val hit = row in checked
                val term = row.substringBefore('：')
                val meaning = row.substringAfter('：', "")
                fun toggle() {
                    if (shown) {
                        haptics.tick()
                        if (!checked.remove(row)) checked.add(row)
                    } else if (interactive) {
                        val chosenWord = pickedCardWord
                        if (chosenWord != null) {
                            submitFrameworkWord(chosenWord, row)
                        } else {
                            haptics.tick()
                            selected = row
                            wrong = null
                            error = ""
                        }
                    } else if (hidden) {
                        haptics.confirm()
                        opened.add(row)
                        error = ""
                    }
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = .58f))
                val rowModifier = Modifier
                    .fillMaxWidth()
                    .answerZone(drag,row,interactive)
                    .keJiConfirmPop(row in opened)
                    .then(
                        if (isSpotlight) {
                            Modifier
                                .clip(RoundedCornerShape(KeJiRadius.Control))
                                .background(cs.primaryContainer.copy(alpha = 0.28f))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        } else {
                            Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        }
                    )
                    .clickable(enabled = targeted && (shown || hidden)) { toggle() }
                Row(
                    modifier = rowModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (shown && targeted) Checkbox(hit, null)
                    else Text((i + 1).toString().padStart(2, '0'), color = if (row in misses) keJiColors.warning else cs.primary, fontWeight = FontWeight.Bold)
                    if (meaning.isNotBlank()) {
                        val slotText = when {
                            isSpotlight -> if (drag.hover == row) "松手填入" else "待填入"
                            interactive -> "＋  选此空"
                            hidden && !reverse -> "点按揭晓"
                            else -> term
                        }
                        Text(
                            text = slotText,
                            modifier = Modifier
                                .weight(.31f)
                                .background(
                                    color = when {
                                        isSpotlight -> cs.primary.copy(.18f)
                                        hidden && !reverse -> cs.primary.copy(.09f)
                                        else -> Color.Transparent
                                    },
                                    shape = RoundedCornerShape(KeJiRadius.Control)
                                )
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            color = cs.primary,
                            fontSize = if (isSpotlight) 15.sp else 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (hidden && reverse) "点按回忆含义" else meaning.ifBlank { term },
                        modifier = Modifier.weight(.69f),
                        fontSize = 17.sp,
                        lineHeight = 26.sp,
                        color = if (hidden && reverse) cs.primary else cs.onSurface
                    )
                }
            }
        }
        if (shown) {
            if (q.explanation.isNotBlank()) StudyExplanation(q.explanation)
            MemoryAidsBlock(q)
            if (!demo) ProvenanceCard(
                question = q,
                matchedAnchor = matchedAnchor,
                matchedSlide = matchedSlide,
                recordedSpans = recordedSpans,
                hasLocalAudio = hasLocalAudio,
                audioPath = audioPath,
                snippetPlayer = snippetPlayer,
                inlineAiExpanded = inlineAiExpanded,
                onToggleInlineAi = onToggleInlineAi,
                inlineAiContent = inlineAiContent,
                onPreviewSlide = onPreviewSlide,
                onOpenSource = openSource
            )
        }
    }
    if (cloze && !shown && !reverse && words && active != null) {
        val frameworkWordHint = if (pickedCardWord != null) {
            "已选「$pickedCardWord」，点一下上面的解释填入"
        } else {
            "词卡  ${targets.count { it in opened }}/${targets.size}  · 点一下词、再点一下解释配对（也可拖动）"
        }
        WordCards(
            drag = drag,
            cards = bank.filterNot { it in opened }.map { it.substringBefore('：') }.distinct(),
            active = active,
            title = frameworkWordHint,
            error = error,
            wrong = wrong,
            selectedWord = pickedCardWord,
            onSelectWord = { w ->
                haptics.tick()
                pickedCardWord = w
                wrong = null
                error = ""
            }
        ) { word, target ->
            submitFrameworkWord(word, target)
        }
    }
    HorizontalDivider(color = cs.outlineVariant.copy(.65f))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!shown) {
            Button(onClick = { reveal = true }, shape = RoundedCornerShape(KeJiRadius.Control)) {
                Text(if (cloze) "全部揭晓" else "查看答案与得分点")
            }
            if (!cloze && points.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        haptics.tick()
                        skeletonHint = !skeletonHint
                    },
                    shape = RoundedCornerShape(KeJiRadius.Control)
                ) {
                    Icon(Icons.Default.Lightbulb, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (skeletonHint) "收起骨架" else "提示骨架 (H)")
                }
            }
            Text(
                text = if (cloze && words && !reverse) "点空位切换目标 · 拖动词卡自由填入" else if (cloze) "点按任一行单独揭晓 · Space 渐进" else "不用打字也能自测 · Space 看答案",
                color = cs.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            val missing = targets.toSet() - checked.toSet()
            CompactThreeTierRating(when {
                missing.isEmpty() -> StudyRating.MASTERED
                checked.isEmpty() -> StudyRating.FORGOT
                else -> StudyRating.PARTIAL
            }) { rating -> submitRating(rating) }
        }
    }
}

@Composable
private fun CardFooterRow(
    question: StudyBankQuestion,
    isGeneratingCurrentNote: Boolean,
    onOpenSource: () -> Unit,
    onUpgradeLectureWithAi: () -> Unit,
    trailingAction: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.7f))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (question.isLocalFallback) {
            TextButton(
                enabled = !isGeneratingCurrentNote,
                onClick = onUpgradeLectureWithAi,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(KeJiRadius.Control)
            ) {
                if (isGeneratingCurrentNote) {
                    CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("正在从原声精编…", style = MaterialTheme.typography.labelMedium)
                } else {
                    Icon(Icons.Default.AutoAwesome, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("本地速刷 · AI 原声精编本讲", style = MaterialTheme.typography.labelMedium)
                }
            }
        } else if (question.noteId != "__example") {
            TextButton(
                onClick = onOpenSource,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                shape = RoundedCornerShape(KeJiRadius.Control)
            ) {
                Text("查看原笔记", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
        }
        trailingAction()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClozeCardBody(
    question: StudyBankQuestion,
    useWordBankDefault: Boolean,
    showHintByDefault: Boolean,
    isGeneratingCurrentNote: Boolean,
    matchedAnchor: BookmarkAnchor?,
    matchedSlide: SlideAttachment?,
    recordedSpans: List<com.kejipad.app.model.RecordedSpan>,
    hasLocalAudio: Boolean,
    audioPath: String,
    snippetPlayer: StudyAudioSnippetPlayer,
    keyBindings: StudyKeyBindings,
    inlineAiExpanded: Boolean = false,
    onToggleInlineAi: (() -> Unit)? = null,
    inlineAiContent: @Composable () -> Unit = {},
    onPreviewSlide: (SlideAttachment) -> Unit,
    onOpenSource: () -> Unit,
    onUpgradeLectureWithAi: () -> Unit,
    onRate: (StudyRating?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberKeJiHaptics()
    val segments = remember(question.clozeTemplate) {
        StudyBankQuestion.parseClozeSegments(question.clozeTemplate)
    }
    val blanks = remember(segments) { segments.filterIsInstance<ClozeSegment.Blank>() }
    val multiBlank = blanks.size > 1
    val revealedIndices = remember(question.id) { mutableStateListOf<Int>() }
    var wrongTapWord by remember(question.id) { mutableStateOf<String?>(null) }
    var madeMistake by remember(question.id) { mutableStateOf(false) }

    val wordBank = remember(question.id) {
        if (question.isLocalFallback && blanks.size < 2) emptyList()
        else (blanks.map { it.answer } + question.distractorWords)
            .distinct()
            .shuffled(Random(question.id.hashCode()))
    }
    val wordBankMode = useWordBankDefault && wordBank.size >= 2
    val allRevealed = blanks.isNotEmpty() && blanks.all { it.index in revealedIndices }
    var chosen by rememberSaveable(question.id) { mutableStateOf<Int?>(null) }
    val drag = remember(question.id) { CardDrag() }
    val pending = blanks.filterNot { it.index in revealedIndices }
    val activeBlank = pending.firstOrNull { it.index == chosen } ?: pending.firstOrNull()
    val slots = remember(question.id) { mutableMapOf<String,IntRange>() }
    slots.clear()
    var layout by remember(question.id) { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }

    keyBindings.onSpace = if (!allRevealed && activeBlank != null) {
        {
            haptics.confirm()
            revealedIndices.add(activeBlank.index)
        }
    } else null
    keyBindings.onNumber = if (allRevealed) {
        { num ->
            when (num) {
                1 -> { haptics.reject(); onRate(StudyRating.FORGOT) }
                2 -> { haptics.tick(); onRate(StudyRating.PARTIAL) }
                3 -> { haptics.confirm(); onRate(StudyRating.MASTERED) }
            }
        }
    } else null

    // 试卷风格干净空括号：单空 （　　　　），多空 （ ①　　　）
    val revealedColor = keJiColors.success.onTint(0.1f)
    val annotated = buildAnnotatedString {
        segments.forEach { seg ->
            when (seg) {
                is ClozeSegment.Plain -> append(seg.text)
                is ClozeSegment.Blank -> {
                    val isRev = seg.index in revealedIndices
                    if (isRev) {
                        withStyle(
                            SpanStyle(
                                color = revealedColor,
                                fontWeight = FontWeight.Bold,
                                textDecoration = TextDecoration.Underline
                            )
                        ) {
                            append("（ ${seg.answer} ）")
                        }
                    } else {
                        val isCurrent = wordBankMode && (drag.hover?.toIntOrNull() ?: activeBlank?.index) == seg.index
                        val placeholder = if (multiBlank) {
                            "（ ${blankNumberBadge(seg.index)}　　　）"
                        } else {
                            "（　　　　）"
                        }
                        withStyle(
                            SpanStyle(
                                color = if (isCurrent) cs.primary else cs.onSurfaceVariant,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                background = if (isCurrent) cs.primaryContainer.copy(alpha = 0.5f) else Color.Transparent
                            )
                        ) {
                            slots[seg.index.toString()] = length until length + placeholder.length
                            append(placeholder)
                        }
                    }
                }
            }
        }
    }

    var clozePickedWord by remember(question.id) { mutableStateOf<String?>(null) }
    fun submitClozeWord(word: String, id: String) {
        pending.find { it.index.toString() == id }?.let { slot ->
            chosen = slot.index
            if (word == slot.answer) {
                haptics.confirm()
                revealedIndices.add(slot.index)
                wrongTapWord = null
                clozePickedWord = null
            } else {
                haptics.reject()
                wrongTapWord = word
                clozePickedWord = null
                madeMistake = true
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = cs.background.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.8f)),
        modifier = Modifier
            .fillMaxWidth()
            .keJiConfirmPop(allRevealed)
            .clickable(enabled = !allRevealed && !wordBankMode) {
                activeBlank?.let {
                    haptics.confirm()
                    revealedIndices.add(it.index)
                }
            }
    ) {
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.5.sp, lineHeight = 30.sp),
            color = cs.onSurface,
            onTextLayout = { layout = it },
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp)
                .onGloballyPositioned { coords ->
                    drag.zones.clear()
                    slots.forEach { (id, range) ->
                        drag.zones[id] = {
                            val result = layout
                            coords.isAttached && result != null && result.layoutInput.text.text == annotated.text &&
                                coords.boundsInWindow().contains(drag.finger) &&
                                range.any { result.getBoundingBox(it).contains(coords.windowToLocal(drag.finger)) }
                        }
                    }
                }.then(if (!wordBankMode) Modifier else Modifier.pointerInput(annotated.text,layout,clozePickedWord) {
                    detectTapGestures { pos ->
                        val offset = layout?.getOffsetForPosition(pos) ?: return@detectTapGestures
                        slots.entries.firstOrNull { offset in it.value }?.let { entry ->
                            val w = clozePickedWord
                            if (w != null) {
                                submitClozeWord(w, entry.key)
                            } else {
                                chosen = entry.key.toInt()
                                wrongTapWord = null
                                haptics.tick()
                            }
                        }
                    }
                })
        )
    }

    if (!allRevealed) {
        if (wordBankMode && activeBlank != null) {
            val hintText = if (showHintByDefault && activeBlank.hint.isNotBlank() && activeBlank.hint != question.conceptName) {
                " · 提示：${activeBlank.hint}"
            } else ""
            val titleHint = if (clozePickedWord != null) {
                "已选「$clozePickedWord」，点一下上面的空位填入$hintText"
            } else {
                "点一下词、再点上面空位配对（也可拖动）$hintText"
            }
            WordCards(
                drag = drag,
                cards = wordBank.filter { word -> blanks.none { it.answer == word } || pending.any { it.answer == word } },
                active = activeBlank.index.toString(),
                title = titleHint,
                error = if (wrongTapWord == null) "" else "词卡不匹配，请再试一次",
                wrong = wrongTapWord,
                selectedWord = clozePickedWord,
                onSelectWord = { w ->
                    haptics.tick()
                    clozePickedWord = w
                    wrongTapWord = null
                }
            ) { word, id ->
                submitClozeWord(word, id)
            }
        } else if (multiBlank || showHintByDefault) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                blanks.forEach { b ->
                    val isRev = b.index in revealedIndices
                    val cleanHint = b.hint.takeIf { showHintByDefault && it.isNotBlank() && it != question.conceptName }
                    Surface(
                        shape = RoundedCornerShape(KeJiRadius.Control),
                        color = if (isRev) keJiColors.success.copy(alpha = 0.10f) else cs.background,
                        border = BorderStroke(1.dp, if (isRev) keJiColors.success.copy(alpha = 0.45f) else cs.outlineVariant),
                        modifier = Modifier.clickable {
                            if (!isRev) revealedIndices.add(b.index)
                        }
                    ) {
                        Text(
                            text = if (isRev) {
                                "✓ ${if (multiBlank) blankNumberBadge(b.index) + " " else ""}${b.answer}"
                            } else {
                                val base = if (multiBlank) "揭晓 ${blankNumberBadge(b.index)}" else "点此揭晓"
                                if (cleanHint != null) "$base · $cleanHint" else base
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isRev) keJiColors.success.onTint(0.10f) else cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        } else {
            Text(
                text = "默念后点击题干区域或右下角按钮揭晓答案",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }

    AnimatedVisibility(visible = allRevealed) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudyExplanation(question.explanation)
            MemoryAidsBlock(question)
            ProvenanceCard(
                question = question,
                matchedAnchor = matchedAnchor,
                matchedSlide = matchedSlide,
                recordedSpans = recordedSpans,
                hasLocalAudio = hasLocalAudio,
                audioPath = audioPath,
                snippetPlayer = snippetPlayer,
                inlineAiExpanded = inlineAiExpanded,
                onToggleInlineAi = onToggleInlineAi,
                inlineAiContent = inlineAiContent,
                onPreviewSlide = onPreviewSlide,
                onOpenSource = onOpenSource
            )
        }
    }

    CardFooterRow(
        question = question,
        isGeneratingCurrentNote = isGeneratingCurrentNote,
        onOpenSource = onOpenSource,
        onUpgradeLectureWithAi = onUpgradeLectureWithAi
    ) {
        if (!allRevealed) {
            Button(
                onClick = {
                    blanks.forEach { if (it.index !in revealedIndices) revealedIndices.add(it.index) }
                },
                shape = RoundedCornerShape(KeJiRadius.Control),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
            ) {
                Text("显示答案")
            }
        } else {
            CompactThreeTierRating(
                recommended = if (madeMistake) StudyRating.PARTIAL else StudyRating.MASTERED,
                onRate = { rating ->
                    when (rating) {
                        StudyRating.MASTERED -> haptics.confirm()
                        StudyRating.PARTIAL -> haptics.tick()
                        StudyRating.FORGOT -> haptics.reject()
                    }
                    onRate(rating)
                }
            )
        }
    }
}

@Composable
private fun ChoiceCardBody(
    question: StudyBankQuestion,
    position: Int,
    total: Int,
    autoAdvanceChoice: Boolean,
    isGeneratingCurrentNote: Boolean,
    matchedAnchor: BookmarkAnchor?,
    matchedSlide: SlideAttachment?,
    recordedSpans: List<com.kejipad.app.model.RecordedSpan>,
    hasLocalAudio: Boolean,
    audioPath: String,
    snippetPlayer: StudyAudioSnippetPlayer,
    keyBindings: StudyKeyBindings,
    inlineAiExpanded: Boolean = false,
    onToggleInlineAi: (() -> Unit)? = null,
    inlineAiContent: @Composable () -> Unit = {},
    onPreviewSlide: (SlideAttachment) -> Unit,
    onOpenSource: () -> Unit,
    onUpgradeLectureWithAi: () -> Unit,
    onRate: (StudyRating?) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberKeJiHaptics()
    var picked by rememberSaveable(question.id) { mutableIntStateOf(-1) }
    val displayOrder = question.options.indices.toList()
    val displayCorrectIndex = question.correctIndex
    var showExplanation by remember(question.id) { mutableStateOf(false) }

    fun pickOption(displayIdx: Int) {
        if (picked >= 0) return
        picked = displayIdx
        if (displayIdx == displayCorrectIndex) {
            haptics.confirm()
        } else {
            haptics.reject()
        }
    }

    keyBindings.onNumber = if (picked < 0) {
        { num ->
            val idx = num - 1
            if (idx in displayOrder.indices) pickOption(idx)
        }
    } else null
    keyBindings.onSpace = if (picked >= 0) {
        { onRate(if (picked == displayCorrectIndex) StudyRating.MASTERED else StudyRating.FORGOT) }
    } else null

    LaunchedEffect(picked, autoAdvanceChoice, displayCorrectIndex, showExplanation, inlineAiExpanded) {
        if (showExplanation || inlineAiExpanded) return@LaunchedEffect
        if (autoAdvanceChoice && picked >= 0 && picked == displayCorrectIndex) {
            delay(850L)
            onRate(StudyRating.MASTERED)
        }
    }

    Text(
        text = question.stem,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 31.sp),
        color = cs.onSurface
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        displayOrder.forEachIndexed { displayIdx, origIdx ->
            val opt = question.options[origIdx]
            val isRight = picked >= 0 && displayIdx == displayCorrectIndex
            val isWrong = picked == displayIdx && !isRight
            Surface(
                shape = RoundedCornerShape(KeJiRadius.Card),
                color = androidx.compose.animation.animateColorAsState(when {
                    isRight -> keJiColors.success.copy(alpha = 0.10f)
                    isWrong -> cs.errorContainer.copy(alpha = 0.65f)
                    else -> cs.background.copy(alpha = 0.65f)
                }, tween(155), label = "choiceFeedback").value,
                border = BorderStroke(
                    1.dp,
                    when {
                        isRight -> keJiColors.success.copy(alpha = 0.65f)
                        isWrong -> cs.error.copy(alpha = 0.65f)
                        else -> cs.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .keJiConfirmPop(isRight && picked == displayIdx)
                    .clickable(enabled = picked < 0) { pickOption(displayIdx) }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${'A' + displayIdx}.  $opt" + when {
                            isRight -> "   ✓"
                            isWrong -> "   ×"
                            else -> ""
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
                        fontWeight = if (isRight) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            isRight -> keJiColors.success.onTint(0.10f)
                            isWrong -> cs.error
                            else -> cs.onSurface
                        }
                    )
                    if (picked >= 0 && (picked == displayCorrectIndex || (!isWrong && !isRight)) && origIdx < question.optionReasons.size) {
                        Text(
                            text = "解析：" + question.optionReasons[origIdx].removePrefix("解析："),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(visible = picked in displayOrder.indices && picked != displayCorrectIndex &&
        displayCorrectIndex in displayOrder.indices) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(picked, displayCorrectIndex).forEach { index ->
                val option = displayOrder.getOrNull(index)
                if (option != null) {
                    val correct = index == displayCorrectIndex
                    val reason = question.optionReasons.getOrNull(option).orEmpty().removePrefix("解析：")
                    Text((if (correct) "正确答案  " else "你的选择  ") + ('A' + index) + "  " + question.options[option],
                        color = if (correct) cs.primary else cs.error, fontWeight = FontWeight.SemiBold)
                    if (reason.isNotBlank()) Text(reason, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (picked >= 0 && question.explanation.isNotBlank()) {
        if (picked != displayCorrectIndex || !autoAdvanceChoice || showExplanation) {
            StudyExplanation(question.explanation)
        } else TextButton(onClick = { showExplanation = true }) { Text("查看解析并暂停切题") }
    }
    AnimatedVisibility(visible = picked >= 0 && question.noteId != "__example") {
        ProvenanceCard(
            question = question,
            matchedAnchor = matchedAnchor,
            matchedSlide = matchedSlide,
            recordedSpans = recordedSpans,
            hasLocalAudio = hasLocalAudio,
            audioPath = audioPath,
            snippetPlayer = snippetPlayer,
            inlineAiExpanded = inlineAiExpanded,
            onToggleInlineAi = onToggleInlineAi,
            inlineAiContent = inlineAiContent,
            onPreviewSlide = onPreviewSlide,
            onOpenSource = onOpenSource
        )
    }

    CardFooterRow(
        question = question,
        isGeneratingCurrentNote = isGeneratingCurrentNote,
        onOpenSource = onOpenSource,
        onUpgradeLectureWithAi = onUpgradeLectureWithAi
    ) {
        if (picked < 0) {
            Text(
                text = "点击选项作答",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )
        } else {
            Button(
                onClick = {
                    onRate(if (picked == displayCorrectIndex) StudyRating.MASTERED else StudyRating.FORGOT)
                },
                shape = RoundedCornerShape(KeJiRadius.Control),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
            ) {
                Text(if (position == total) "完成本轮" else "下一题")
            }
        }
    }
}

@Composable
internal fun StudySessionSummaryStage(
    moduleLabel: String,
    scopeTitle: String = "",
    completedCount: Int,
    masteredCount: Int,
    partialCount: Int,
    forgotCount: Int,
    skippedCount: Int,
    hasWeakToRetry: Boolean,
    onRetryWeak: () -> Unit,
    onRestartAll: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val haptics = rememberKeJiHaptics()
    var slipVisible by remember { mutableStateOf(false) }
    var stampVisible by remember { mutableStateOf(false) }
    val stampScale = remember { Animatable(1.65f) }
    val stampAlpha = remember { Animatable(0f) }

    LaunchedEffect(moduleLabel, completedCount, masteredCount, forgotCount) {
        slipVisible = true
        delay(210L)
        stampVisible = true
        haptics.confirm()
        stampAlpha.animateTo(1f, animationSpec = tween(140))
    }
    LaunchedEffect(stampVisible) {
        if (stampVisible) {
            stampScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    val stampColor = when {
        forgotCount == 0 && partialCount == 0 && completedCount > 0 -> keJiColors.success
        forgotCount == 0 -> cs.primary
        else -> keJiColors.warning
    }
    val stampLabel = when {
        forgotCount == 0 && partialCount == 0 && completedCount > 0 -> "全胜通关"
        forgotCount == 0 -> "已审定"
        else -> "待复盘"
    }
    val todayLabel = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy.MM.dd")) }

    Box(
        modifier = Modifier.fillMaxSize().background(cs.background).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = slipVisible,
            enter = slideInVertically(animationSpec = tween(240, easing = FastOutSlowInEasing)) { it / 6 } +
                fadeIn(animationSpec = tween(220))
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                shape = RoundedCornerShape(KeJiRadius.Container),
                color = cs.surface,
                border = BorderStroke(1.dp, cs.outlineVariant),
                shadowElevation = 2.dp
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "KEJIPAD · STUDY RECEIPT",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = cs.primary
                            )
                            Text(
                                text = todayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = cs.outlineVariant)
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = stampColor,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (scopeTitle.isNotBlank()) "$scopeTitle · $moduleLabel" else "$moduleLabel · 本轮完成",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "已审定作答 $completedCount 题" + if (skippedCount > 0) "  ·  跳过 $skippedCount 题（不计分）" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            SummaryMetric("完全掌握", "$masteredCount", keJiColors.success)
                            SummaryMetric("部分掌握", "$partialCount", keJiColors.warning)
                            SummaryMetric("需重练", "$forgotCount", cs.error)
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.65f))
                        Text(
                            text = when {
                                forgotCount > 0 -> "薄弱考点已自动保留在「只练本轮薄弱题」与「薄弱」队列，明日将优先唤醒。"
                                partialCount > 0 -> "漏答得分点已标黄锁定，下次打开该题默认先攻克遗漏项。"
                                else -> "本轮记忆曲线已推进至下一间隔周期，保持当前复习节奏。"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (hasWeakToRetry) {
                                Button(
                                    onClick = { haptics.tick(); onRetryWeak() },
                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                    modifier = Modifier.weight(1f)
                                ) { Text("只练本轮薄弱题") }
                                OutlinedButton(
                                    onClick = { haptics.tick(); onRestartAll() },
                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                    modifier = Modifier.weight(1f)
                                ) { Text("本模块全部题") }
                            } else {
                                Button(
                                    onClick = { haptics.tick(); onRestartAll() },
                                    shape = RoundedCornerShape(KeJiRadius.Control),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("再练本模块全部题") }
                            }
                        }
                    }

                    // 学术小票右上角矢量审定印章
                    if (stampVisible) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 44.dp, end = 22.dp)
                                .size(76.dp)
                                .graphicsLayer {
                                    alpha = stampAlpha.value * 0.88f
                                    scaleX = stampScale.value
                                    scaleY = stampScale.value
                                    rotationZ = -14f
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension / 2f
                                drawCircle(
                                    color = stampColor.copy(alpha = 0.82f),
                                    radius = r - 2.dp.toPx(),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                                drawCircle(
                                    color = stampColor.copy(alpha = 0.45f),
                                    radius = r - 7.dp.toPx(),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                            Text(
                                text = stampLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = stampColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProvenanceCard(
    question: StudyBankQuestion,
    matchedAnchor: BookmarkAnchor? = null,
    matchedSlide: SlideAttachment? = null,
    recordedSpans: List<com.kejipad.app.model.RecordedSpan> = emptyList(),
    hasLocalAudio: Boolean = false,
    audioPath: String = "",
    snippetPlayer: StudyAudioSnippetPlayer? = null,
    inlineAiExpanded: Boolean = false,
    onToggleInlineAi: (() -> Unit)? = null,
    inlineAiContent: @Composable () -> Unit = {},
    onPreviewSlide: (SlideAttachment) -> Unit = {},
    onOpenSource: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isPlayingThis = snippetPlayer != null && snippetPlayer.playingQuestionId == question.id
    val playSecLabel = if (isPlayingThis) {
        formatStudyTimestamp(snippetPlayer.currentSec)
    } else {
        question.matchedSec?.let { formatStudyTimestamp(it) }.orEmpty()
    }
    Surface(
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = cs.background.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = buildString {
                            append("课堂依据 · ")
                            append(question.sourceSection.ifBlank { question.chapterTitle })
                            question.matchedSec?.let {
                                val dual = RecordedSpanMapper.formatDualTimestamp(it, recordedSpans)
                                append(" · 录音 $dual")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onToggleInlineAi != null) {
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (inlineAiExpanded) cs.primary else cs.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.clickable(onClick = onToggleInlineAi)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = if (inlineAiExpanded) cs.onPrimary else cs.primary
                                )
                                Text(
                                    text = if (inlineAiExpanded) "收起追问" else "追问此题",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (inlineAiExpanded) cs.onPrimary else cs.primary
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = onOpenSource,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(KeJiRadius.Control)
                    ) {
                        Text("回看笔记", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            inlineAiContent()
            if ((hasLocalAudio && question.matchedSec != null && snippetPlayer != null) || matchedAnchor != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasLocalAudio && question.matchedSec != null && snippetPlayer != null) {
                        val haptics = rememberKeJiHaptics()
                        val elapsedSnippet = (snippetPlayer.currentSec - snippetPlayer.clipStartSec).coerceIn(0, 35)
                        val fillFraction by animateFloatAsState(
                            targetValue = if (isPlayingThis) (elapsedSnippet / 35f).coerceIn(0.05f, 1f) else 0f,
                            animationSpec = tween(durationMillis = 240),
                            label = "liquidAudioFill"
                        )
                        Surface(
                            shape = RoundedCornerShape(KeJiRadius.Control),
                            color = if (isPlayingThis) cs.primary.copy(alpha = 0.08f) else cs.surface,
                            border = BorderStroke(1.dp, if (isPlayingThis) cs.primary else cs.outlineVariant),
                            modifier = Modifier.clickable {
                                haptics.tick()
                                snippetPlayer.toggle(question.id, audioPath, question.matchedSec)
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(IntrinsicSize.Max)
                                    .height(IntrinsicSize.Min)
                            ) {
                                if (fillFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fillFraction)
                                            .fillMaxHeight()
                                            .background(cs.primary.copy(alpha = 0.16f))
                                    )
                                }
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlayingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlayingThis) "停止原声试听" else "听课堂原声",
                                        tint = cs.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    if (isPlayingThis) {
                                        MiniAudioWaveBars(color = cs.primary)
                                    }
                                    Text(
                                        text = if (isPlayingThis) {
                                            "$playSecLabel · ${elapsedSnippet}s/35s"
                                        } else {
                                            "听原声 $playSecLabel"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.primary
                                    )
                                }
                            }
                        }
                    }
                    if (matchedAnchor != null) {
                        val anchorKind = if (matchedAnchor.label.contains("手动")) "★ 课中手标重点" else "★ 自动识别重点"
                        KeJiStatusTag(
                            text = "$anchorKind · ${formatStudyTimestamp(matchedAnchor.timeSec)}",
                            tone = KeJiStatusTone.WARNING
                        )
                    }
                }
            }
            if (question.sourceQuote.isNotBlank()) {
                Text(
                    text = "「${question.sourceQuote}」",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            if (matchedSlide != null) {
                val thumb = rememberDecodedImageBitmap(matchedSlide.imagePath, sampleSize = 4)
                val slideTime = RecordedSpanMapper.formatDualTimestamp(matchedSlide.timeSec, recordedSpans)
                Surface(
                    shape = RoundedCornerShape(KeJiRadius.Control),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.fillMaxWidth().clickable { onPreviewSlide(matchedSlide) }
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(KeJiRadius.Badge))
                                .background(cs.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb,
                                    contentDescription = matchedSlide.caption,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("板书", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = matchedSlide.caption.ifBlank { "关联课堂板书/课件" },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "课堂时刻 $slideTime · 点击查看大图与解析",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "看原图 ›",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryAidsBlock(question: StudyBankQuestion) {
    val cs = MaterialTheme.colorScheme
    if (question.commonOmissions.isNotBlank()) {
        Surface(
            shape = RoundedCornerShape(KeJiRadius.Control),
            color = keJiColors.warning.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, keJiColors.warning.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "易漏提醒：${question.commonOmissions}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
    if (question.memoryTip.isNotBlank()) {
        Surface(
            shape = RoundedCornerShape(KeJiRadius.Control),
            color = cs.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "一句话记忆：${question.memoryTip}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun CompactThreeTierRating(
    recommended: StudyRating? = null,
    onRate: (StudyRating) -> Unit
) {
    val shape = RoundedCornerShape(KeJiRadius.Control)
    val pad = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (recommended == StudyRating.FORGOT) {
            Button(onClick = { onRate(StudyRating.FORGOT) }, shape = shape, contentPadding = pad) { Text("没记住") }
        } else {
            OutlinedButton(onClick = { onRate(StudyRating.FORGOT) }, shape = shape, contentPadding = pad) { Text("没记住") }
        }
        if (recommended == StudyRating.PARTIAL) {
            Button(onClick = { onRate(StudyRating.PARTIAL) }, shape = shape, contentPadding = pad) { Text("部分掌握") }
        } else {
            OutlinedButton(onClick = { onRate(StudyRating.PARTIAL) }, shape = shape, contentPadding = pad) { Text("部分掌握") }
        }
        if (recommended == StudyRating.MASTERED || recommended == null) {
            Button(onClick = { onRate(StudyRating.MASTERED) }, shape = shape, contentPadding = pad) { Text("完全掌握") }
        } else {
            OutlinedButton(onClick = { onRate(StudyRating.MASTERED) }, shape = shape, contentPadding = pad) { Text("完全掌握") }
        }
    }
}

@Composable
private fun MiniAudioWaveBars(color: Color) {
    val transition = rememberInfiniteTransition(label = "liquidBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(tween(300), RepeatMode.Reverse),
        label = "b3"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(12.dp)
    ) {
        listOf(bar1, bar2, bar3).forEach { ratio ->
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight(ratio)
                    .clip(RoundedCornerShape(999.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun StudyExplanation(text: String) {
    if (text.isBlank()) return
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.055f)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("解析：", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(text.removePrefix("解析："), style = MaterialTheme.typography.bodyMedium, lineHeight = 23.sp)
        }
    }
}
