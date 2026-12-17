package com.kejipad.app.ui

import com.kejipad.app.ui.theme.KeJiAiGlyphs
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kejipad.app.data.AppRepository as Repo
import com.kejipad.app.model.*
import com.kejipad.app.ui.components.*
import com.kejipad.app.ui.notes.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TutorPane(
    note: ClassNote, semester: String, library: List<ClassNote>, refs: List<String>, setRefs: (List<String>) -> Unit,
    branch: (InClassQaEntry) -> Unit,
    turns: List<InClassQaEntry>, history: List<AiStudySession>, routedBadges: Map<String, SchemeBadgeKind>,
    open: (AiStudySession?) -> Unit,
    delete: (AiStudySession) -> Unit, legacy: () -> Unit, jump: (String) -> Unit, seek: (Int) -> Unit,
    draft: String, edit: (String) -> Unit, send: (String) -> Unit, stop: () -> Unit,
    web: Boolean, toggleWeb: () -> Unit, think: Boolean, toggleThink: () -> Unit,
    model: SavedModelProfile?, selectModel: (SavedModelProfile?) -> Unit, settings: AppSettings,
    quote: String?, setQuote: (String?) -> Unit, segment: String?, clearSegment: () -> Unit,
    image: String?, clearImage: () -> Unit, camera: () -> Unit, gallery: () -> Unit, paste: () -> Unit, phone: () -> Unit,
    focus: (Boolean) -> Unit, hasLocalAudio: Boolean, playback: TutorPlayback? = null
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = turns.lastOrNull()?.isStreaming == true
    val savedTurnIds = remember(history) { history.flatMap { it.turns }.map { it.id }.toHashSet() }
    val creating = note.id in rememberLectureTasks().busy
    val libraryById = remember(library) { library.associateBy { it.id } }
    val included = remember(libraryById, refs) { refs.mapNotNull(libraryById::get) }
    val course = remember(library, note.courseName) {
        library.filter { it.courseName == note.courseName }.sortedByDescending { it.knowledgeDateSortMillis() }
    }
    val localCueTimes = remember(note, hasLocalAudio) { tutorLocalCues(note, hasLocalAudio) }
    val range = when {
        refs.isEmpty() -> "自由对话"
        refs == listOf(note.id) && included.isEmpty() -> "本讲暂无资料"
        refs == listOf(note.id) -> "本讲资料"
        else -> "联合学习 · " + included.size + " 讲"
    }
    var side by rememberSaveable(note.id) { mutableStateOf<TutorSideTab?>(null) }
    var evidenceId by rememberSaveable(note.id) { mutableStateOf<String?>(null) }
    val evidence = turns.firstOrNull { it.id == evidenceId }
    val scroll = rememberLazyListState()
    var follow by remember(note.id) { mutableStateOf(true) }
    fun closePanel() { side = null }
    fun showTab(tab: TutorSideTab) {
        if (tab == TutorSideTab.EVIDENCE && evidence == null) {
            evidenceId = turns.lastOrNull { reply ->
                !reply.isStreaming && tutorHasEvidence(reply, libraryById.keys, tutorLocalCuesForTurn(reply, note.id, localCueTimes))
            }?.id
        }
        side = tab
    }
    fun toggleTab(tab: TutorSideTab) { if (side == tab) closePanel() else showTab(tab) }
    fun openWindow(session: AiStudySession?) {
        if (busy) return
        closePanel(); follow = true; evidenceId = null; open(session)
    }
    fun choose(ids: List<String>) {
        if (busy) return
        closePanel()
        if (ids.toSet() == refs.toSet()) return
        follow = true; evidenceId = null; setRefs(ids); clearSegment()
    }
    fun submitPrompt(question: String) {
        if (!busy) { follow = true; send(question) }
    }
    fun submit() { if (draft.isNotBlank() || image != null) submitPrompt(draft) }
    fun revise(session: AiStudySession) {
        val latest = Repo.findNoteById(note.id) ?: return
        Repo.updateNoteAcrossSemesters(ctx, latest.copy(aiStudySessions = latest.aiStudySessions.map { if (it.id == session.id) session else it }))
    }

    val latestTurns by rememberUpdatedState(turns)
    LaunchedEffect(scroll) {
        scroll.interactionSource.interactions.collect { event ->
            if (event is androidx.compose.foundation.interaction.DragInteraction.Start) follow = false
        }
    }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.layoutInfo.totalItemsCount > 0 && !scroll.canScrollForward && !scroll.isScrollInProgress }.collect { bottom ->
            if (bottom && latestTurns.lastOrNull()?.isStreaming == true) follow = true
        }
    }
    LaunchedEffect(scroll, follow) {
        if (!follow) return@LaunchedEffect
        snapshotFlow {
            val last = latestTurns.lastOrNull()
            Triple(last?.id, last?.answerMarkdown?.length, last?.isStreaming)
        }.collect { (_, _, streaming) ->
            if (streaming == true) delay(80)
            withFrameNanos { }
            if (follow && !scroll.isScrollInProgress && latestTurns.isNotEmpty()) {
                // A reader who scrolled up stays where they are; follow streaming only from the bottom.
                scroll.scrollToItem(latestTurns.lastIndex, if (streaming == true) 100000 else 0)
            }
        }
    }
    val starterNote = included.firstOrNull { it.id == note.id } ?: included.firstOrNull()
    val starters = remember(starterNote, included.size) { buildLessonStarterQuestions(starterNote ?: note, included.size) }

    TutorPaperTheme {
        val cs = MaterialTheme.colorScheme
        BoxWithConstraints(Modifier.fillMaxSize().background(cs.background)) {
            val dock = tutorUsesDock(maxWidth)
            val sideWidth = if (maxWidth >= 950.dp) 318.dp else 302.dp
            val sheetHeight = (maxHeight * .84f).coerceAtMost(670.dp)
            val openTab = side
            BackHandler(enabled = dock && openTab != null, onBack = ::closePanel)
            val panel: @Composable (Modifier, Boolean) -> Unit = { modifier, docked ->
                if (openTab != null) {
                    TutorSidePanel(
                        tab = openTab, selectTab = ::showTab, close = ::closePanel,
                        modifier = modifier, docked = docked, busy = busy, note = note, library = library,
                        course = course, refs = refs, setRefs = ::choose, history = history, open = ::openWindow,
                        renameOrPin = ::revise, delete = { closePanel(); delete(it) }, legacy = { closePanel(); legacy() },
                        evidence = evidence, libraryById = libraryById, localCueTimes = localCueTimes,
                        jump = { closePanel(); jump(it) },
                        listen = { seek(it); side = TutorSideTab.AUDIO }, playback = playback
                    )
                }
            }

            Row(
                Modifier.fillMaxSize().padding(horizontal = if (maxWidth >= 570.dp) 9.dp else 4.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Surface(
                        Modifier.widthIn(max = 766.dp).fillMaxSize().testTag("tutor-paper"),
                        shape = RoundedCornerShape(15.dp), border = BorderStroke(1.dp, cs.outline), color = cs.surface
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            TutorToolBar(range, busy, hasLocalAudio, openTab, ::toggleTab) { openWindow(null) }
                            BoxWithConstraints(
                                Modifier.weight(1f).fillMaxWidth().testTag("tutor-thread"),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                val gutter = if (maxWidth >= 500.dp) 23.dp else 13.dp
                                if (turns.isEmpty()) {
                                    TutorEmpty(
                                        if (included.isEmpty()) "先写下想弄懂的问题" else
                                            if (included.size == 1) "从本讲资料开始" else "参考 " + included.size + " 讲资料",
                                        starters, edit, Modifier.align(Alignment.Center)
                                    )
                                } else {
                                    LazyColumn(
                                        Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(
                                            horizontal = gutter, vertical = 15.dp
                                        ), verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        items(turns, key = { it.id }) { qa ->
                                            val cueTimes = tutorLocalCuesForTurn(qa, note.id, localCueTimes)
                                            val hasEvidence = remember(qa, libraryById, cueTimes) { tutorHasEvidence(qa, libraryById.keys, cueTimes) }
                                            if (turns.firstOrNull()?.id != qa.id) HorizontalDivider(color = cs.outlineVariant.copy(alpha = .62f))
                                            QaAnnotationCard(
                                                entry = qa, recordedSpans = note.recordedSpans,
                                                onTimestampClick = { if (it in cueTimes) { seek(it); side = TutorSideTab.AUDIO } },
                                                onQuoteText = setQuote,
                                                onRetry = if (qa.imageUri == null && !busy) ({ submitPrompt(qa.question) }) else null,
                                                preferAnswer = true, allowedTimestampSeconds = cueTimes,
                                                tutorScopeLabel = when {
                                                    qa.sourceNoteIds == listOf(note.id) -> "结合本讲"
                                                    !qa.sourceNoteIds.isNullOrEmpty() -> "结合课堂资料"
                                                    else -> null
                                                },
                                                tutorAvatar = { TutorModelAvatar(tutorSchemeBadgeKind(routedBadges[qa.id], qa.answerModelLabel)) },
                                                tutorFooter = { showThinking, openGraph ->
                                                    TutorAnswerFooter(qa, hasEvidence, {
                                                        evidenceId = qa.id; side = TutorSideTab.EVIDENCE
                                                    }, actions = buildList {
                                                        add(TutorMenuAction("引用回答追问") { setQuote(qa.answerMarkdown) })
                                                        add(TutorMenuAction("加入课堂记录") {
                                                            val latest = Repo.findNoteById(note.id) ?: return@TutorMenuAction
                                                            val extra = "\n\n## AI 补充 · " + qa.question.take(48) + "\n\n" + qa.answerMarkdown
                                                            if (!latest.lectureRecordMarkdown.contains(extra))
                                                                Repo.updateNoteAcrossSemesters(ctx, latest.copy(lectureRecordMarkdown = latest.lectureRecordMarkdown + extra))
                                                            android.widget.Toast.makeText(ctx, "已加入本讲课堂记录", android.widget.Toast.LENGTH_SHORT).show()
                                                        })
                                                        add(TutorMenuAction(if (creating) "后台处理中…" else "生成习题", !creating && !busy) {
                                                            LectureQueue.submit(ctx, listOf(Plan(note.id, listOf(EXTRA), turn = qa.id)))
                                                        })
                                                        if (qa.imageUri == null) add(TutorMenuAction("重新生成", !busy) { submitPrompt(qa.question) })
                                                        add(TutorMenuAction("编辑问题", !busy) { edit(qa.question) })
                                                        if (qa.imageUri == null) add(TutorMenuAction("从此处新开分支",
                                                            !busy && draft.isBlank() && image == null && quote == null && qa.id in savedTurnIds) { branch(qa) })
                                                        if (openGraph != null) add(TutorMenuAction("打开交互图板", run = openGraph))
                                                        if (showThinking != null) add(TutorMenuAction("查看思考过程", run = showThinking))
                                                    })
                                                }
                                            )
                                        }
                                    }
                                }
                                if (!follow && scroll.canScrollForward && turns.isNotEmpty()) FilledTonalIconButton(
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                                    onClick = { scope.launch { scroll.scrollToItem(turns.lastIndex, 100000); follow = busy } }
                                ) { Icon(Icons.Default.KeyboardArrowDown, "回到最新内容") }
                            }
                            TutorComposer(
                                draft = draft, edit = edit, focus = focus, busy = busy,
                                hasImage = image != null, submit = ::submit, stop = stop, web = web, toggleWeb = toggleWeb,
                                think = think, toggleThink = toggleThink, model = model, selectModel = selectModel, settings = settings,
                                pictureActions = listOf("拍照" to camera, "从相册选图" to gallery, "粘贴图片" to paste, "手机协同拍摄" to phone),
                                playback = playback, showPlayBar = openTab != TutorSideTab.AUDIO, openAudio = { showTab(TutorSideTab.AUDIO) }
                            ) {
                                if (image != null || segment != null || quote != null) Row(Modifier.horizontalScroll(rememberScrollState())) {
                                    if (image != null) TextButton(onClick = clearImage) { Text("已附图片 ×") }
                                    if (segment != null) TextButton(onClick = clearSegment) { Text("片段 $segment ×") }
                                    if (quote != null) {
                                        TextButton(onClick = { setQuote(null) }) { Text("引用 " + quote.take(22) + " ×", maxLines = 1) }
                                        if (draft.isBlank() && !busy && image == null) listOf(
                                            "讲清楚" to "请把引用的这段话逐步讲清楚。", "举例" to "请用一个具体例子说明引用的内容。",
                                            "出题" to "请针对引用内容出一道练习题，先不要给出答案。"
                                        ).forEach { (label, prompt) -> TextButton(onClick = { edit(prompt) }) { Text(label) } }
                                    }
                                }
                            }
                        }
                    }
                }
                if (dock && openTab != null) panel(Modifier.width(sideWidth).fillMaxHeight(), true)
            }
            if (!dock && openTab != null) {
                ModalBottomSheet(
                    onDismissRequest = ::closePanel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = cs.surfaceContainerLow, contentColor = cs.onSurface,
                    dragHandle = { BottomSheetDefaults.DragHandle(color = cs.outline) }
                ) {
                    panel(Modifier.fillMaxWidth().height(sheetHeight), false)
                }
            }
        }
    }
}

@Composable
private fun TutorEmpty(subtitle: String, starters: List<String>, edit: (String) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.testTag("tutor-empty").verticalScroll(rememberScrollState()).padding(horizontal = 17.dp, vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(shape = RoundedCornerShape(10.dp), color = cs.primaryContainer) {
            Icon(KeJiAiGlyphs.Conversation, null, Modifier.padding(10.dp).size(22.dp), tint = cs.primary)
        }
        Text("今天想弄懂什么？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(3.dp))
        starters.forEach { question ->
            Surface(
                onClick = { edit(question) }, modifier = Modifier.widthIn(max = 345.dp).fillMaxWidth(),
                shape = RoundedCornerShape(9.dp), color = cs.surfaceContainerLow, border = BorderStroke(1.dp, cs.outlineVariant)
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 43.dp).padding(horizontal = 11.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(question, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("↗", color = cs.primary)
                }
            }
        }
    }
}

private data class TutorMenuAction(val name: String, val enabled: Boolean = true, val run: () -> Unit)

internal fun tutorLocalCues(note: ClassNote, hasLocalAudio: Boolean): Set<Int> =
    if (!hasLocalAudio) emptySet() else note.knowledgeTranscript().asSequence()
        .filter { it.text.isNotBlank() && it.timeSec in 0 until note.durationSec }
        .distinctBy { it.timeSec / 60 }.map { it.timeSec }.toSet()

internal fun tutorLocalCuesForTurn(turn: InClassQaEntry, noteId: String, cueTimes: Set<Int>): Set<Int> =
    if (turn.sourceNoteIds == listOf(noteId)) cueTimes else emptySet()

internal fun tutorWebReferences(citations: List<InClassWebCitation>): List<InClassWebCitation> =
    citations.filter {
        val uri = runCatching { java.net.URI(it.url) }.getOrNull()
        uri != null && uri.scheme?.lowercase() in setOf("http", "https") &&
            !uri.host.isNullOrBlank() && uri.userInfo == null
    }.distinctBy { it.url }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TutorAnswerFooter(
    qa: InClassQaEntry, hasEvidence: Boolean, openEvidence: () -> Unit, actions: List<TutorMenuAction>
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var showActions by remember(qa.id) { mutableStateOf(false) }
    fun copy(markdown: Boolean) {
        val body = if (markdown) qa.answerMarkdown else qa.answerMarkdown
            .replace(Regex("""(?m)^#{1,6}\s+"""), "")
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace("**", "").replace("\u0060", "")
        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("AI 回答", body))
    }
    val buttonPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp)
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { copy(false) }, contentPadding = buttonPadding) {
            Icon(Icons.Outlined.ContentCopy, null, Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp)); Text("复制", style = MaterialTheme.typography.labelLarge)
        }
        if (hasEvidence) FilledTonalButton(
            onClick = openEvidence, modifier = Modifier.testTag("tutor-evidence"),
            shape = RoundedCornerShape(8.dp), contentPadding = buttonPadding,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = cs.primaryContainer, contentColor = cs.primary)
        ) {
            Icon(Icons.Outlined.MenuBook, null, Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp)); Text("查看依据", style = MaterialTheme.typography.labelLarge)
        }
        Box {
            TextButton(onClick = { showActions = true }, contentPadding = buttonPadding) {
                Icon(Icons.Default.MoreHoriz, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(4.dp)); Text("更多", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            }
            DropdownMenu(showActions, { showActions = false }) {
                DropdownMenuItem({ Text("复制 Markdown") }, { showActions = false; copy(true) })
                actions.forEach { action ->
                    DropdownMenuItem({ Text(action.name) }, { showActions = false; action.run() }, enabled = action.enabled)
                }
            }
        }
        if (!hasEvidence) Text(
            if (qa.sourceNoteIds == null) "没有可核对的来源记录" else "未取得可核对的来源",
            style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 3.dp)
        )
    }
}

@Composable
internal fun TutorSend(busy: Boolean, ready: Boolean, send: () -> Unit, stop: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    FilledIconButton(
        enabled = busy || ready, onClick = if (busy) stop else send,
        modifier = Modifier.semantics { contentDescription = if (busy) "停止" else "发送" },
        shape = RoundedCornerShape(10.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = cs.primary, contentColor = cs.onPrimary,
            disabledContainerColor = cs.primaryContainer, disabledContentColor = cs.onSurfaceVariant
        )
    ) {
        if (LocalKeJiMotionAllowed.current) AnimatedContent(
            targetState = busy, transitionSpec = {
                (fadeIn(tween(125)) + scaleIn(tween(160), initialScale = .76f)) togetherWith
                    (fadeOut(tween(85)) + scaleOut(tween(95), targetScale = .8f))
            }, label = "tutorSendState"
        ) { responding -> Icon(if (responding) Icons.Default.Stop else Icons.Default.ArrowUpward, null) }
        else Icon(if (busy) Icons.Default.Stop else Icons.Default.ArrowUpward, null)
    }
}

internal fun buildLessonStarterQuestions(note: ClassNote, includedCount: Int): List<String> {
    if (includedCount <= 0 || !note.isKnowledgeSource()) {
        return listOf("把我接下来发的内容讲明白", "用一个简单例子帮我理解概念", "帮我把问题拆成几步")
    }
    val src = sequenceOf(note.summaryMarkdown, note.lectureRecordMarkdown).filter { it.isNotBlank() }.joinToString("\n")
    val heading = Regex("""^(?:#{1,6}\s+|\*\*(?!\s))""")
    val cleanTitles = src.lineSequence().map { it.trim() }
        .filter { it.startsWith("#") || (it.startsWith("**") && it.endsWith("**") && it.length in 6..42) }
        .map { line ->
            line.replace(heading, "").replace("**", "")
                .replace(Regex("""^[一二三四五六七八九十0-9]+[、.．\s]+"""), "")
                .trim().trimEnd('：', ':')
        }
        .filter { it.length in 2..23 && !it.contains("录音已安全保存") && !it.contains("待转写") }
        .distinct().take(2).toList()
    if (cleanTitles.isEmpty()) {
        return if (includedCount > 1) listOf("梳理我选中的几讲有哪些联系", "比较这些资料中的核心概念", "按资料列出适合复习的三个问题")
        else listOf("梳理本讲资料里出现的重点", "把本讲最难的概念用例子讲清楚", "按本讲已有资料列三个复习问题")
    }
    val first = cleanTitles[0]
    val second = cleanTitles.getOrNull(1)
    return listOf(
        "把「$first」用自己的话讲透",
        if (second != null) "「$first」和「$second」有什么区别与联系？" else "「$first」有哪些容易理解错的地方？",
        if (includedCount > 1) "「$first」在选中的几讲里是怎么串起来的？" else "围绕「$first」出 3 道复习题"
    )
}
