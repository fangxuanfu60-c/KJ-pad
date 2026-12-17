package com.kejipad.app

import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.PromptDefaults
import com.kejipad.app.model.PromptPreset
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.service.RecordingUiState
import com.kejipad.app.ui.LEGACY_IN_CLASS_SESSION_ID
import com.kejipad.app.ui.buildFocusedSegmentQuestionPrompt
import com.kejipad.app.ui.buildNoteStudyContext
import com.kejipad.app.ui.resolveSavedStudySessions
import com.kejipad.app.ui.sanitizeHistoryQuestionForKnowledgeBase
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekClassroomStreamTest {

    @Test
    fun defaultModelUpgradedToDeepSeekFlash() {
        assertEquals("deepseek-flash", AppSettings().deepseekModel)
    }

    @Test
    fun buildClassroomChatPayloadIncludesWebSearchThinkingAndToolCalls() {
        val history = listOf(
            DeepSeekAndAsrClient.ClassroomAskHistoryTurn(
                question = "占补平衡是什么？",
                answer = "非农建设占多少补多少。",
                serverToolCallsJson = """[{"id":"call_1","type":"deepseek_web_search"}]"""
            )
        )
        val payload = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = "系统提示",
            history = history,
            currentUserPrompt = "进出平衡呢？",
            enableWebSearch = true,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )

        assertEquals("deepseek-flash", payload.getString("model"))
        assertTrue(payload.getBoolean("stream"))
        assertEquals("disabled", payload.getJSONObject("thinking").getString("type"))
        assertFalse(payload.has("reasoning_effort"))

        val tools = payload.getJSONArray("tools")
        assertEquals(1, tools.length())
        assertEquals("deepseek_web_search", tools.getJSONObject(0).getString("type"))
        assertFalse(tools.getJSONObject(0).has("name"))

        val webOnlyPayload = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = "系统提示",
            history = emptyList(),
            currentUserPrompt = "查一下最新标准",
            enableWebSearch = true,
            enableThinking = false,
            allowDeepSeekExtensions = false,
            allowWebSearchExtension = true
        )
        assertFalse(webOnlyPayload.has("thinking"))
        assertEquals(1, webOnlyPayload.getJSONArray("tools").length())

        val msgs = payload.getJSONArray("messages")
        assertEquals(4, msgs.length())
        assertTrue(msgs.getJSONObject(2).has("server_tool_calls"))
    }

    @Test
    fun buildClassroomChatPayloadStripsExtensionsInCompatibilityFallbackMode() {
        val payload = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "custom-openai-model",
            systemPrompt = "系统提示",
            history = listOf(
                DeepSeekAndAsrClient.ClassroomAskHistoryTurn("q1", "a1", """[{"id":"1"}]""")
            ),
            currentUserPrompt = "q2",
            enableWebSearch = true,
            enableThinking = true,
            allowDeepSeekExtensions = false
        )

        assertFalse(payload.has("tools"))
        assertFalse(payload.has("thinking"))
        assertFalse(payload.getJSONArray("messages").getJSONObject(2).has("server_tool_calls"))
    }

    @Test
    fun parseClassroomSseLineParsesContentToolEventsCitationsAndDone() {
        val chunk1 = DeepSeekAndAsrClient.parseClassroomSseLine(
            """data: {"choices":[{"delta":{"content":"**直答结论：**"},"server_tool_event":{"type":"call_started"}}]}"""
        )
        assertNotNull(chunk1)
        assertEquals("**直答结论：**", chunk1!!.contentDelta)
        assertEquals("正在联网检索权威资料…", chunk1.statusHint)

        val chunk2 = DeepSeekAndAsrClient.parseClassroomSseLine(
            """data: {"choices":[{"delta":{},"annotations":[{"url_citation":{"title":"自然资源部通知","url":"https://www.mnr.gov.cn/demo"}}],"server_tool_calls":[{"id":"c1","type":"deepseek_web_search"}]}]}"""
        )
        assertNotNull(chunk2)
        assertEquals(1, chunk2!!.citations.size)
        assertEquals("自然资源部通知", chunk2.citations[0].title)
        assertEquals("https://www.mnr.gov.cn/demo", chunk2.citations[0].url)
        assertTrue(!chunk2.serverToolCallsJson.isNullOrBlank())

        val done = DeepSeekAndAsrClient.parseClassroomSseLine("data: [DONE]")
        assertTrue(done?.isDone == true)
    }

    @Test
    fun pauseCountdownFollowsWallClockStopTimeWithoutAddingPauseDuration() {
        val startMs = 1_700_000_000_000L
        val plannedSec = 5400 // 90 分钟课程
        val stopAtMs = startMs + plannedSec * 1000L

        // 上课 10 分钟后（第 600 秒）开始暂停，暂停了 15 分钟（900 秒）
        // 距离下课真实剩余时间应为 (90 - 10 - 15) = 65 分钟 = 3900 秒，而不是 (90 - 10) = 4800 秒
        val afterPauseWallMs = startMs + (600L + 900L) * 1000L
        val st = RecordingUiState(
            isRecording = true,
            isPaused = true,
            elapsedSec = 600,
            plannedDurationSec = plannedSec,
            scheduledClassEndAtMillis = stopAtMs,
            wallNowMillis = afterPauseWallMs
        )
        assertEquals(3900, RecordingSessionManager.computeRemainingSeconds(st))

        // 超过计划下课时间后归零，不出现负数
        val overdue = st.copy(wallNowMillis = stopAtMs + 120_000L)
        assertEquals(0, RecordingSessionManager.computeRemainingSeconds(overdue))
    }

    @Test
    fun buildClassroomChatPayloadRetainsUpToFiftyHistoryTurnsAndStudyContextSupportsThreeLessons() {
        val turns = (1..55).map { idx ->
            DeepSeekAndAsrClient.ClassroomAskHistoryTurn("问题$idx", "回答$idx")
        }
        val payload = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = "sys",
            history = turns,
            currentUserPrompt = "最新问题",
            enableWebSearch = false,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )
        // system(1) + takeLast(50) * 2 (100) + currentUser(1) = 102（避免 11~50 轮内早裁切头部打穿前缀缓存）
        val msgs = payload.getJSONArray("messages")
        assertEquals(102, msgs.length())
        assertEquals("问题6", msgs.getJSONObject(1).getString("content"))
        assertTrue(payload.getJSONObject("stream_options").getBoolean("include_usage"))

        val segs = (1..50).map { i ->
            TranscriptSegment(
                timeSec = i * 30,
                text = "第${i}段课堂讲解内容关于核心定理推导。"
            )
        }
        val currentNote = ClassNote(
            id = "n_cur",
            courseName = "城市生态学",
            title = "第3讲 生态系统服务",
            createdAtText = "2026-11-30 10:00",
            room = "A-101",
            summaryMarkdown = "## 生态系统服务价值",
            transcript = segs
        )
        val prevNote1 = ClassNote(
            id = "n_prev_1",
            courseName = "城市生态学",
            title = "第2讲 城市热岛效应",
            createdAtText = "2026-11-23 10:00",
            room = "A-101",
            summaryMarkdown = "## 热岛效应机制",
            transcript = listOf(TranscriptSegment(0, "上一讲讨论了植被降温与通风廊道。"))
        )
        val prevNote2 = ClassNote(
            id = "n_prev_2",
            courseName = "城市生态学",
            title = "第1讲 城市格局演变",
            createdAtText = "2026-11-16 10:00",
            room = "A-101",
            summaryMarkdown = "## 景观格局指数",
            transcript = listOf(TranscriptSegment(0, "第一节课介绍了斑块-廊道-基质模型。"))
        )

        val studyCtx = buildNoteStudyContext(
            currentNote = currentNote,
            allSameCourseNotes = listOf(currentNote, prevNote1, prevNote2),
            focusedSegment = segs[24],
            includeMultiLessonContext = true
        )
        // 确认不再被截断在 24 句，且包含当前聚焦片段与同课前序课程上下文
        assertTrue(studyCtx.contains("第50段课堂讲解内容"))
        assertTrue(studyCtx.contains("第25段课堂讲解内容"))
        assertTrue(studyCtx.contains("第2讲 城市热岛效应"))
        assertTrue(studyCtx.contains("第1讲 城市格局演变"))

        // 验证直播间上下文也突破了原 24 句限制
        RecordingSessionManager.beginSession(
            courseId = "c1",
            courseName = "城市生态学",
            teacher = "教师",
            room = "教室",
            scheduleDesc = "测试",
            plannedDurationSec = 5400,
            audioPath = "",
            liveEnabled = true,
            liveHint = "ready"
        )
        for (i in 1..40) {
            RecordingSessionManager.pushLiveChunkResult(i * 10, "直播实录第${i}句内容。", emptyList())
        }
        val liveCtx = RecordingSessionManager.buildLectureContextForAi()
        assertTrue(liveCtx.contains("直播实录第1句内容"))
        assertTrue(liveCtx.contains("直播实录第40句内容"))
    }

    @Test
    fun parseClassroomSseLineIgnoresJsonNullContentAndParsesReasoningDelta() {
        val thinkingChunk = DeepSeekAndAsrClient.parseClassroomSseLine(
            """data: {"choices":[{"delta":{"content":null,"reasoning_content":"先梳理人地关系地域系统。"}}]}"""
        )
        assertNotNull(thinkingChunk)
        assertEquals("", thinkingChunk!!.contentDelta)
        assertEquals("先梳理人地关系地域系统。", thinkingChunk.reasoningDelta)
        assertEquals("正在深度推理…", thinkingChunk.statusHint)
    }

    @Test
    fun buildClassroomChatPayloadOmitsTemperatureWhenThinkingEnabledAndSupportsThinkingOnlyFallback() {
        val payload = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = "sys",
            history = emptyList(),
            currentUserPrompt = "q",
            enableWebSearch = true,
            enableThinking = true,
            allowDeepSeekExtensions = true,
            allowWebSearchExtension = false
        )
        assertFalse(payload.has("temperature"))
        assertEquals("enabled", payload.getJSONObject("thinking").getString("type"))
        assertFalse(payload.has("tools"))
    }

    @Test
    fun resolveSavedStudySessionsMergesSavedAndLegacyInClassQa() {
        val note = ClassNote(
            id = "n_s1",
            courseName = "国土空间规划原理",
            title = "第一讲",
            createdAtText = "2026-11-30 20:00",
            room = "A-101",
            aiQaRecords = listOf(InClassQaEntry("qa_leg", 30, "课中问题", answerMarkdown = "课中解答")),
            aiStudySessions = listOf(
                AiStudySession("s1", "知识链梳理", "11-30 20:30", listOf(InClassQaEntry("qa1", 0, "梳理知识链", answerMarkdown = "A1"))),
                AiStudySession("s2", "考点对比", "11-30 21:00", listOf(InClassQaEntry("qa2", 0, "对比", answerMarkdown = "A2")))
            )
        )
        val merged = resolveSavedStudySessions(note)
        assertEquals(3, merged.size)
        assertEquals("s2", merged[0].id)
        assertEquals("s1", merged[1].id)
        assertEquals(LEGACY_IN_CLASS_SESSION_ID, merged[2].id)
    }

    @Test
    fun prefixCacheSystemBaseRemainsByteIdenticalAcrossTurnsAndDifferentFocusedSegments() {
        val segs = (0..30).map { i ->
            TranscriptSegment(timeSec = i * 20, text = "第${i}句讲解内容。")
        }
        val note = ClassNote(
            id = "n_cache",
            courseName = "国土空间规划原理",
            title = "人地关系",
            createdAtText = "2026-12-01 10:00",
            room = "A-101",
            summaryMarkdown = "## 人地关系地域系统",
            transcript = segs
        )
        val ctxA = buildNoteStudyContext(note, listOf(note), focusedSegment = segs[3], includeMultiLessonContext = false)
        val ctxB = buildNoteStudyContext(note, listOf(note), focusedSegment = segs[25], includeMultiLessonContext = false)
        // 不同定位片段不影响静态底座，保障 Prefix Caching 100% 字节级命中
        assertEquals(ctxA, ctxB)

        val sys1 = DeepSeekAndAsrClient.buildCacheFriendlySystemPrompt("基础规则", ctxA)
        val sys2 = DeepSeekAndAsrClient.buildCacheFriendlySystemPrompt("基础规则", ctxB)
        assertEquals(sys1, sys2)

        val p1 = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = sys1,
            history = emptyList(),
            currentUserPrompt = buildFocusedSegmentQuestionPrompt(note, segs[3], "这段什么意思？"),
            enableWebSearch = false,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )
        val p2 = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = sys2,
            history = listOf(DeepSeekAndAsrClient.ClassroomAskHistoryTurn("这段什么意思？", "这是人地关系定义。")),
            currentUserPrompt = buildFocusedSegmentQuestionPrompt(note, segs[25], "那后面这句呢？"),
            enableWebSearch = false,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )
        assertEquals(
            p1.getJSONArray("messages").getJSONObject(0).getString("content"),
            p2.getJSONArray("messages").getJSONObject(0).getString("content")
        )
        val user2 = p2.getJSONArray("messages").getJSONObject(3).getString("content")
        assertTrue(user2.contains("第25句讲解内容"))
        assertTrue(user2.contains("那后面这句呢？"))
    }

    @Test
    fun formatTranscriptCompactForLlmEliminatesIntraMinuteDuplicateTimestamps() {
        val segs = listOf(
            TranscriptSegment(5, "第一句"),
            TranscriptSegment(22, "第二句"),
            TranscriptSegment(48, "第三句"),
            TranscriptSegment(62, "第四句"),
            TranscriptSegment(95, "第五句")
        )
        val compact = DeepSeekAndAsrClient.formatTranscriptCompactForLlm(segs)
        assertTrue(compact.contains("[00:05]"))
        assertTrue(compact.contains("[01:02]"))
        assertFalse(compact.contains("[00:22]"))
        assertFalse(compact.contains("[00:48]"))
        assertFalse(compact.contains("[01:35]"))
        assertTrue(compact.contains("第一句") && compact.contains("第三句") && compact.contains("第五句"))
    }

    @Test
    fun incrementalLiveAppendOnlyChatPreservesByteIdenticalPrefixAcrossLectureGrowth() {
        // liveFeed 为头部插入（最新在前）
        val feedStage1 = listOf(
            LiveFeedItem("f3", 1200, "第三段：耗散结构定义。", LiveFeedType.SPEECH),
            LiveFeedItem("f2", 600, "第二段：系统非线性特征。", LiveFeedType.SPEECH),
            LiveFeedItem("f1", 60, "第一段：人地关系地域系统。", LiveFeedType.SPEECH)
        )
        val turn1 = RecordingSessionManager.buildIncrementalLiveUserTurn(
            liveFeed = feedStage1,
            alreadySentSpeechIds = emptySet(),
            livePartialText = "半句草稿不进常驻历史",
            cleanQuestion = "人地关系的核心要素有哪些？",
            isQuickTeacherQuestion = false,
            includeContext = true
        )
        assertTrue(turn1.wireUserPrompt.contains("【本节课实录（截至当前）】"))
        assertTrue(turn1.wireUserPrompt.contains("第一段：人地关系地域系统"))
        assertTrue(turn1.wireUserPrompt.contains("第三段：耗散结构定义"))
        assertFalse(turn1.wireUserPrompt.contains("半句草稿"))
        assertEquals(setOf("f1", "f2", "f3"), turn1.newlyIncludedSpeechIds)

        // 老师继续讲了 2 段新内容，同时准备问第 2 个问题
        val feedStage2 = listOf(
            LiveFeedItem("f5", 1800, "第五段：保存主义与保护主义区别。", LiveFeedType.SPEECH),
            LiveFeedItem("f4", 1500, "第四段：浪漫主义与黄石国家公园。", LiveFeedType.SPEECH)
        ) + feedStage1
        val turn2 = RecordingSessionManager.buildIncrementalLiveUserTurn(
            liveFeed = feedStage2,
            alreadySentSpeechIds = turn1.newlyIncludedSpeechIds,
            livePartialText = "",
            cleanQuestion = "保存主义和保护主义区别是啥？",
            isQuickTeacherQuestion = false,
            includeContext = true
        )
        assertTrue(turn2.wireUserPrompt.contains("【新增课堂实录（承接上文）】"))
        assertTrue(turn2.wireUserPrompt.contains("第四段：浪漫主义"))
        assertTrue(turn2.wireUserPrompt.contains("第五段：保存主义"))
        // 绝不重复发送前 20 分钟实录，保障增量省 Token
        assertFalse(turn2.wireUserPrompt.contains("第一段：人地关系"))
        assertEquals(setOf("f4", "f5"), turn2.newlyIncludedSpeechIds)

        // 构建第 1 轮与第 2 轮实际请求体，验证 messages[0..1] 字节级 100% 一致
        val sys = DeepSeekAndAsrClient.buildClassroomSystemPrompt("国土空间规划原理", "人地关系", false)
        val payload1 = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = sys,
            history = emptyList(),
            currentUserPrompt = turn1.wireUserPrompt,
            enableWebSearch = false,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )
        val payload2 = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = sys,
            history = listOf(DeepSeekAndAsrClient.ClassroomAskHistoryTurn(turn1.wireUserPrompt, "回答1")),
            currentUserPrompt = turn2.wireUserPrompt,
            enableWebSearch = false,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )
        assertEquals(
            payload1.getJSONArray("messages").getJSONObject(0).toString(),
            payload2.getJSONArray("messages").getJSONObject(0).toString()
        )
        assertEquals(
            payload1.getJSONArray("messages").getJSONObject(1).toString(),
            payload2.getJSONArray("messages").getJSONObject(1).toString()
        )

        // 紧接着无新话时再追问第 3 轮：不加任何冗余实录头，直接干净短问题
        val turn3 = RecordingSessionManager.buildIncrementalLiveUserTurn(
            liveFeed = feedStage2,
            alreadySentSpeechIds = turn1.newlyIncludedSpeechIds + turn2.newlyIncludedSpeechIds,
            livePartialText = "",
            cleanQuestion = "举个国内案例",
            isQuickTeacherQuestion = false,
            includeContext = true
        )
        assertEquals("举个国内案例", turn3.wireUserPrompt)
        assertTrue(turn3.newlyIncludedSpeechIds.isEmpty())
    }

    @Test
    fun parseClassroomSseLineParsesDeepSeekAndOpenAiCacheHitUsageAndBadge() {
        val dsChunk = DeepSeekAndAsrClient.parseClassroomSseLine(
            """data: {"choices":[],"usage":{"prompt_tokens":32000,"completion_tokens":680,"prompt_cache_hit_tokens":30720,"prompt_cache_miss_tokens":1280}}"""
        )
        val dsUsage = requireNotNull(dsChunk?.usage)
        assertEquals(32000, dsUsage.promptTokens)
        assertEquals(30720, dsUsage.cacheHitTokens)
        assertEquals(680, dsUsage.completionTokens)
        assertEquals(96, dsUsage.cacheHitPercent)
        assertEquals(
            "缓存命中 96% (30.7K/32.0K) · 输出 680",
            DeepSeekAndAsrClient.formatUsageBadge(32000, 30720, 680)
        )

        val qwenChunk = DeepSeekAndAsrClient.parseClassroomSseLine(
            """data: {"choices":[],"usage":{"prompt_tokens":20000,"completion_tokens":400,"prompt_tokens_details":{"cached_tokens":18000}}}"""
        )
        val qwenUsage = requireNotNull(qwenChunk?.usage)
        assertEquals(18000, qwenUsage.cacheHitTokens)
        assertEquals(90, qwenUsage.cacheHitPercent)
    }

    @Test
    fun sanitizeHistoryQuestionStripsLegacyInClassTranscriptBlobsAndPreservesKbFocus() {
        val inClassEntry = InClassQaEntry(
            id = "ic_1",
            timeSec = 300,
            question = "保护主义是谁提出的？",
            wireUserPrompt = "【本节课实录（按时间顺序累计）】\n[00:05] 很多实时转写文本...\n\n【我的问题】\n保护主义是谁提出的？"
        )
        assertEquals("保护主义是谁提出的？", sanitizeHistoryQuestionForKnowledgeBase(inClassEntry))

        val deltaEntry = InClassQaEntry(
            id = "ic_2",
            timeSec = 600,
            question = "再对比保存主义",
            wireUserPrompt = "【新增课堂实录（承接上文）】\n[10:00] 新增内容...\n\n【我的问题】\n再对比保存主义"
        )
        assertEquals("再对比保存主义", sanitizeHistoryQuestionForKnowledgeBase(deltaEntry))

        val kbFocusEntry = InClassQaEntry(
            id = "kb_1",
            timeSec = 0,
            question = "解释这句话",
            wireUserPrompt = "【本次重点定位的逐字稿片段】\n👉 [05:00] 关键句\n\n【我的问题】\n解释这句话"
        )
        assertEquals(kbFocusEntry.wireUserPrompt, sanitizeHistoryQuestionForKnowledgeBase(kbFocusEntry))
    }

    @Test
    fun buildClassroomChatPayloadStripsHistoricalServerToolCallsWhenWebSearchDisabled() {
        val historyWithToolCall = listOf(
            DeepSeekAndAsrClient.ClassroomAskHistoryTurn(
                question = "查最新政策",
                answer = "2026年最新政策如下。",
                serverToolCallsJson = """[{"id":"call_1","type":"search"}]"""
            )
        )
        val payloadOff = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = "系统提示词",
            history = historyWithToolCall,
            currentUserPrompt = "继续解释第一条",
            enableWebSearch = false,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )
        val assistantOff = payloadOff.getJSONArray("messages").getJSONObject(2)
        assertFalse(assistantOff.has("server_tool_calls"))

        val payloadOn = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deepseek-flash",
            systemPrompt = "系统提示词",
            history = historyWithToolCall,
            currentUserPrompt = "继续联网查第二条",
            enableWebSearch = true,
            enableThinking = false,
            allowDeepSeekExtensions = true
        )
        val assistantOn = payloadOn.getJSONArray("messages").getJSONObject(2)
        assertTrue(assistantOn.has("server_tool_calls"))
    }

    @Test
    fun customPromptTemplatesInjectCourseAndKeywordsWithSafeFallbackPrefix() {
        val customSettings = AppSettings(
            companionPrompt = "只返回三点核心推导，重点标注{{keywords}}，课程是{{course}}。",
            floatingPrompt = "极简回答，不带占位符测试"
        )
        val renderedCompanion = DeepSeekAndAsrClient.buildClassroomSystemPrompt(
            courseName = "拟例课11",
            keywords = "庇古税, 外部性",
            compactFloatingMode = false,
            settings = customSettings
        )
        assertTrue(renderedCompanion.contains("拟例课11"))
        assertTrue(renderedCompanion.contains("庇古税, 外部性"))
        assertFalse(renderedCompanion.contains("{{course}}"))

        // 当用户自定义浮窗 Prompt 漏写 {{course}} 时，系统自动锁定前置课程名避免丢上下文
        val renderedFloating = DeepSeekAndAsrClient.buildClassroomSystemPrompt(
            courseName = "拟例课04",
            keywords = "",
            compactFloatingMode = true,
            settings = customSettings
        )
        assertTrue(renderedFloating.startsWith("当前课程：《拟例课04》"))
        assertTrue(renderedFloating.contains("极简回答，不带占位符测试"))
        assertEquals("default", PromptDefaults.BUILT_IN_PRESETS.first().id)
    }

    @Test
    fun buildManualCutQuestionPromptCombinesPriorLectureAndSlidesWithLatestSegment() {
        val (sys, user) = DeepSeekAndAsrClient.buildManualCutQuestionPrompt(
            courseName = "国土空间规划",
            keywords = "三区三线, 刚性传导",
            priorLectureContext = "[00:10] 我们今天讲总规向下传导时的刚性约束与弹性留白指标。",
            slideContext = "[05:00] 传导机制对比图\n表2对比了约束性指标与预期性指标。",
            latestSpeechSegment = "大家思考一下，在这种情况下为什么它不能直接被市场指标替代？"
        )
        assertTrue(sys.contains("国土空间规划"))
        assertTrue(sys.contains("三区三线, 刚性传导"))
        assertTrue(user.contains("<PRIOR_LECTURE_CONTEXT>"))
        assertTrue(user.contains("刚性约束与弹性留白"))
        assertTrue(user.contains("<OCR_SLIDE_NOTES>"))
        assertTrue(user.contains("约束性指标与预期性指标"))
        assertTrue(user.contains("<LATEST_SPEECH_SEGMENT>"))
        assertTrue(user.contains("为什么它不能直接被市场指标替代"))
    }

    @Test
    fun parseManualCutQuestionsResponseHandlesJsonArrayFencesAndDeduplication() {
        val rawFenced = """
            <think>内部推理</think>
            ```json
            {
              "latest_summary": "老师提问刚性约束为何不能被市场指标替代",
              "questions": [
                {"tag": "指代还原", "question": "在总规向下传导中，刚性约束为何不能被市场弹性指标替代？"},
                {"tag": "原话直问", "question": "约束性指标与预期性指标在考核权重上有何差异？"},
                {"tag": "指代还原", "question": "在总规向下传导中，刚性约束为何不能被市场弹性指标替代？"},
                {"tag": "衍生追问", "question": "若地方突破底线刚性指标，规划实施评估会触发什么纠偏机制？"},
                {"tag": "补充角度", "question": "如何界定生态保护红线内的允许人为活动清单？"},
                {"tag": "多出截断", "question": "第五条应当被 maxOptions=4 截掉"}
              ]
            }
            ```
        """.trimIndent()
        val parsed = DeepSeekAndAsrClient.parseManualCutQuestionsResponse(
            rawContent = rawFenced,
            fallbackUtterance = "备用原话",
            maxOptions = 4
        )
        assertEquals("老师提问刚性约束为何不能被市场指标替代", parsed.latestSummary)
        assertEquals(4, parsed.options.size)
        assertEquals("指代还原", parsed.options[0].hintTag)
        // 未知 tag（如“补充角度”）按契约降级为空标签，不允许把任意模型文本直接当徽标显示
        assertEquals("", parsed.options[3].hintTag)
        assertFalse(parsed.options.any { it.question.contains("第五条") })

        val emptyFallback = DeepSeekAndAsrClient.parseManualCutQuestionsResponse(
            rawContent = "",
            fallbackUtterance = "请问刚才的线性模型边界条件是什么？",
            maxOptions = 4
        )
        // 空输出或无可识别问句时不得利用 fallbackUtterance 伪造候选问题
        assertTrue(emptyFallback.options.isEmpty())
    }

    @Test
    fun manualCutContextBundleIncludesPriorContextSlidesAndFallbackRecentWindow() {
        val feedNewestFirst = listOf(
            LiveFeedItem("sp_3", 210, "那为什么在这种情况下它还会失效呢？", LiveFeedType.SPEECH),
            LiveFeedItem("sp_2", 160, "刚才我们讲了高斯定理适用的对称性条件。", LiveFeedType.SPEECH),
            LiveFeedItem("sp_1", 30, "今天课程从麦克斯韦方程组的高斯定理开始。", LiveFeedType.SPEECH)
        )
        val slides = listOf(
            SlideAttachment(
                id = "sl_1",
                timeSec = 155,
                imagePath = "/tmp/s1.jpg",
                caption = "高斯定理边界",
                visionAnalysis = "闭合曲面对称性条件与电荷分布假设"
            )
        )

        // 1) 刚手动截断出短尾句时，自动把前文压入 priorLectureContext 且保留 slides
        val freshBundle = RecordingSessionManager.buildManualCutContextBundle(
            liveFeed = feedNewestFirst,
            livePartialText = "",
            attachments = slides,
            liveSpans = emptyList(),
            freshCutText = "那为什么在这种情况下它还会失效呢？",
            freshCutStartSec = 210
        )
        assertFalse(freshBundle.usedFallbackRecentContext)
        assertTrue(freshBundle.priorLectureContext.contains("麦克斯韦方程组"))
        assertTrue(freshBundle.slideContext.contains("闭合曲面对称性条件"))
        assertTrue(freshBundle.latestSpeechSegment.contains("它还会失效呢"))

        // 2) 缓冲区静音无新音频 -> 回退抓取最近 ~65s 字幕（sp_2 与 sp_3），前文 sp_1 仍保留于上下文
        val fallbackBundle = RecordingSessionManager.buildManualCutContextBundle(
            liveFeed = feedNewestFirst,
            livePartialText = "大家思考一下",
            attachments = slides,
            liveSpans = emptyList(),
            freshCutText = ""
        )
        assertTrue(fallbackBundle.usedFallbackRecentContext)
        assertTrue(fallbackBundle.priorLectureContext.contains("麦克斯韦方程组"))
        assertTrue(fallbackBundle.latestSpeechSegment.contains("高斯定理适用的对称性条件"))
        assertTrue(fallbackBundle.latestSpeechSegment.contains("大家思考一下"))
    }

    @Test
    fun deepRelayReasoningEffortControlsThinkingAndStripsOfficialOnlyExtensions() {
        assertTrue(DeepSeekAndAsrClient.isDeepRelayEndpoint("https://api.deeprelay.ai/v1"))
        assertFalse(DeepSeekAndAsrClient.isDeepRelayEndpoint("https://api.deepseek.com/v1"))

        assertEquals(
            "none",
            DeepSeekAndAsrClient.resolveDeepRelayReasoningEffort("deeprelay/deepseek-v4.1-flash", enableThinking = false)
        )
        assertEquals(
            "high",
            DeepSeekAndAsrClient.resolveDeepRelayReasoningEffort("deeprelay/deepseek-v4.1-flash", enableThinking = true)
        )
        assertEquals(
            "minimal",
            DeepSeekAndAsrClient.resolveDeepRelayReasoningEffort("deeprelay/deepseek-v4-pro", enableThinking = false)
        )
        assertEquals(
            "low",
            DeepSeekAndAsrClient.resolveDeepRelayReasoningEffort("deeprelay/qwen3.5-9b", enableThinking = false)
        )

        val history = listOf(
            DeepSeekAndAsrClient.ClassroomAskHistoryTurn(
                question = "问题1",
                answer = "回答1",
                serverToolCallsJson = """[{"id":"c1","type":"deepseek_web_search"}]"""
            )
        )
        val offPayload = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deeprelay/deepseek-v4.1-flash",
            systemPrompt = "sys",
            history = history,
            currentUserPrompt = "问题2",
            enableWebSearch = true,
            enableThinking = false,
            allowDeepSeekExtensions = false,
            allowWebSearchExtension = false,
            useReasoningEffort = true
        )
        assertEquals("none", offPayload.getString("reasoning_effort"))
        assertFalse(offPayload.has("thinking"))
        assertFalse(offPayload.has("tools"))
        assertTrue(offPayload.has("temperature"))
        assertFalse(offPayload.getJSONArray("messages").getJSONObject(2).has("server_tool_calls"))

        val onPayload = DeepSeekAndAsrClient.buildClassroomChatPayload(
            model = "deeprelay/deepseek-v4.1-flash",
            systemPrompt = "sys",
            history = history,
            currentUserPrompt = "问题2",
            enableWebSearch = false,
            enableThinking = true,
            allowDeepSeekExtensions = false,
            allowWebSearchExtension = false,
            useReasoningEffort = true
        )
        assertEquals("high", onPayload.getString("reasoning_effort"))
        assertFalse(onPayload.has("thinking"))
        assertFalse(onPayload.has("temperature"))

        val visionPayload = DeepSeekAndAsrClient.buildSlideVisionPayload(
            model = "deeprelay/deepseek-v4.1-flash",
            base64Jpeg = "AA==",
            courseName = "高数",
            keywords = "",
            surroundingTranscript = "",
            needWatermarkTime = false,
            reasoningEffort = "none"
        )
        assertEquals("none", visionPayload.getString("reasoning_effort"))
    }

    @Test
    fun tavilyActivatesOnlyWhenProviderLacksNativeWebSearchAndParsesResultsSafely() {
        // 1) 官方 DeepSeek 已有自带联网，即使填了 Tavily Key 也仍优先走原生联网，不白烧 Tavily 额度
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_DEEPSEEK,
            DeepSeekAndAsrClient.resolveClassroomWebSearchMode(
                baseUrl = "https://api.deepseek.com/v1",
                model = "deepseek-flash",
                tavilyApiKey = "tvly-test-key",
                enableWebSearch = true
            )
        )
        // 2) 阿里云百炼 Qwen 原生支持 enable_search，即使填了 Tavily Key 也优先走原生千问联网，不烧 Tavily 额度
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN,
            DeepSeekAndAsrClient.resolveClassroomWebSearchMode(
                baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
                model = "qwen4-max",
                tavilyApiKey = "tvly-test-key",
                enableWebSearch = true
            )
        )
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN,
            DeepSeekAndAsrClient.resolveClassroomWebSearchMode(
                baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
                model = "qwen-flash",
                tavilyApiKey = "",
                enableWebSearch = true
            )
        )
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY,
            com.kejipad.app.ai.ClassroomAskClient.resolveClassroomWebSearchMode(
                baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
                model = "qwen4-max",
                tavilyApiKey = "tvly-test-key",
                enableWebSearch = true,
                preferTavilyWhenConfigured = true
            )
        )
        // 3) DeepRelay 等无服务端原生联网的中转站，启用联网且填了 Tavily Key -> 走 Tavily
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY,
            DeepSeekAndAsrClient.resolveClassroomWebSearchMode(
                baseUrl = "https://api.deeprelay.ai/v1",
                model = "deeprelay/deepseek-v4.1-flash",
                tavilyApiKey = "tvly-test-key",
                enableWebSearch = true
            )
        )
        // 3) 关闭联网开关或未填 Tavily Key 时，DeepRelay 不走联网
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE,
            DeepSeekAndAsrClient.resolveClassroomWebSearchMode(
                baseUrl = "https://api.deeprelay.ai/v1",
                model = "deeprelay/deepseek-v4.1-flash",
                tavilyApiKey = "tvly-test-key",
                enableWebSearch = false
            )
        )
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE,
            DeepSeekAndAsrClient.resolveClassroomWebSearchMode(
                baseUrl = "https://api.deeprelay.ai/v1",
                model = "deeprelay/deepseek-v4.1-flash",
                tavilyApiKey = "",
                enableWebSearch = true
            )
        )

        // 4) 查询清洗、basic 省额度载荷与结果去重注入验证
        assertEquals(
            "宏观经济学 GDP",
            DeepSeekAndAsrClient.buildTavilySearchQuery("  [提问]  GDP  ", "宏观经济学")
        )
        val reqPayload = DeepSeekAndAsrClient.buildTavilyRequestPayload("占补平衡政策最新要求", maxResults = 5)
        assertEquals("basic", reqPayload.getString("search_depth"))
        assertFalse(reqPayload.getBoolean("include_answer"))
        assertFalse(reqPayload.getBoolean("include_raw_content"))
        assertFalse(reqPayload.has("api_key"))

        val mockJson = """
            {
              "results": [
                {"title": "自然资源部通知", "url": "https://www.mnr.gov.cn/a", "content": "占补平衡新规要点。"},
                {"title": "重复链接应去重", "url": "https://www.mnr.gov.cn/a", "content": "不应重复出现。"},
                {"title": "非法协议过滤", "url": "ftp://invalid.local/x", "content": "ignored"},
                {"title": "政策解读", "url": "https://www.gov.cn/b", "content": "坚持以补定占。"}
              ]
            }
        """.trimIndent()
        val hits = DeepSeekAndAsrClient.parseTavilySearchResponse(mockJson)
        assertEquals(2, hits.size)
        assertEquals("https://www.mnr.gov.cn/a", hits[0].url)
        assertEquals("https://www.gov.cn/b", hits[1].url)

        val injected = DeepSeekAndAsrClient.appendTavilyContextToUserPrompt("占补平衡是什么？", hits)
        assertTrue(injected.startsWith("占补平衡是什么？"))
        assertTrue(injected.contains("[1] 自然资源部通知 (https://www.mnr.gov.cn/a)"))
        assertTrue(injected.contains("坚持以补定占。"))

        // 5) 真实 /usage 结构中 key.limit 常为 null，应成对回落至 account.plan_usage / account.plan_limit
        val usageJsonNullLimit = """
            {"key":{"usage":3,"limit":null},"account":{"current_plan":"Researcher","plan_usage":12,"plan_limit":1000}}
        """.trimIndent()
        assertEquals("Tavily 剩余 988/1000 次", DeepSeekAndAsrClient.parseTavilyUsageSummary(usageJsonNullLimit))
        val usageJsonKeyLimit = """
            {"key":{"usage":20,"limit":200},"account":{"plan_usage":50,"plan_limit":1000}}
        """.trimIndent()
        assertEquals("Tavily 剩余 180/200 次", DeepSeekAndAsrClient.parseTavilyUsageSummary(usageJsonKeyLimit))
    }

    @Test
    fun offlinePunctuationModelPathResolvesSiblingWithoutPollutingSenseVoiceScan() {
        val tempRoot = kotlin.io.path.createTempDirectory("kejipad_punct_test").toFile()
        try {
            val senseVoiceInner = java.io.File(tempRoot, "offline_asr/sensevoice-int8/sherpa-sv").apply { mkdirs() }
            val svModel = java.io.File(senseVoiceInner, "model.int8.onnx").apply {
                writeBytes(ByteArray(11 * 1024 * 1024) { 1 })
            }
            val svTokens = java.io.File(senseVoiceInner, "tokens.txt").apply {
                writeText("a 0\nb 1\n" + "x 2\n".repeat(40))
            }

            val punctInner = java.io.File(tempRoot, "offline_asr/punct-ct-int8/sherpa-punct").apply { mkdirs() }
            val punctModel = java.io.File(punctInner, "model.int8.onnx").apply {
                writeBytes(ByteArray(6 * 1024 * 1024) { 2 })
            }

            val resolvedSv = com.kejipad.app.ai.LocalSherpaAsrEngine.resolveReadyModelFiles(
                java.io.File(tempRoot, "offline_asr/sensevoice-int8")
            )
            assertNotNull(resolvedSv)
            assertEquals(svModel.absolutePath, resolvedSv!!.modelFile.absolutePath)
            assertEquals(svTokens.absolutePath, resolvedSv.tokensFile.absolutePath)

            val resolvedPunct = com.kejipad.app.ai.LocalSherpaAsrEngine.resolveReadyPunctModelFileFromAsrDir(
                resolvedSv.rootDir
            )
            assertNotNull(resolvedPunct)
            assertEquals(punctModel.absolutePath, resolvedPunct!!.absolutePath)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun summaryPromptRejectsFabricatedOutlinesOnNonTeachingTestAudio() {
        assertEquals(0, DeepSeekAndAsrClient.countEffectiveTranscriptChars("[00:05] 。。。  "))
        assertTrue(DeepSeekAndAsrClient.countEffectiveTranscriptChars("[00:00] 我是林德志，测试一下") >= 8)

        val prompt = DeepSeekAndAsrClient.buildSummaryUserContent(
            courseName = "拟例课04",
            keywords = "占补平衡",
            anchorsBlock = "无特别标记锚点",
            transcriptText = "[00:00] 我是林德志，这个离线的模型有这种效果。"
        )
        assertFalse(prompt.contains("严禁拒答"))
        assertTrue(prompt.contains("严禁脱离原文脑补"))
        assertTrue(prompt.contains("未检测到有效教学知识点"))
        assertTrue(prompt.contains("跨学科串课兜底"))
    }

    @Test
    fun chartDslGuideIsDisabledByDefaultAndEnabledViaSetting() {
        val defaultSys = com.kejipad.app.ai.ClassroomAskClient.buildClassroomSystemPrompt(
            courseName = "自然资源权籍管理",
            keywords = "不动产登记",
            compactFloatingMode = false,
            settings = AppSettings()
        )
        // 默认开启数学图表/GeoGebra，默认关闭思维导图/流程图
        assertTrue(defaultSys.contains("```chart"))
        assertFalse(defaultSys.contains("```mindmap"))
        assertTrue(defaultSys.contains("<think>"))

        val enabledSys = com.kejipad.app.ai.ClassroomAskClient.buildClassroomSystemPrompt(
            courseName = "自然资源权籍管理",
            keywords = "不动产登记",
            compactFloatingMode = false,
            settings = AppSettings(enableChartDsl = true, enableMindmapDsl = true)
        )
        assertTrue(enabledSys.contains("```chart"))
        assertTrue(enabledSys.contains("```mindmap"))
    }

    @Test
    fun qwenThinkingControlLocksEnableThinkingParameter() {
        val offPayload = com.kejipad.app.ai.ClassroomAskClient.buildClassroomChatPayload(
            model = "qwen3.8-flash",
            systemPrompt = "sys",
            history = emptyList(),
            currentUserPrompt = "hi",
            enableWebSearch = false,
            enableThinking = false,
            allowDeepSeekExtensions = false,
            allowQwenThinkingControl = true
        )
        assertFalse(offPayload.getBoolean("enable_thinking"))

        val onPayload = com.kejipad.app.ai.ClassroomAskClient.buildClassroomChatPayload(
            model = "qwen4-max",
            systemPrompt = "sys",
            history = emptyList(),
            currentUserPrompt = "hi",
            enableWebSearch = true,
            enableThinking = true,
            allowDeepSeekExtensions = false,
            allowQwenThinkingControl = true,
            allowQwenSearchControl = true
        )
        assertTrue(onPayload.getBoolean("enable_thinking"))
        assertTrue(onPayload.getBoolean("enable_search"))
        val searchOpts = onPayload.getJSONObject("search_options")
        assertTrue(searchOpts.getBoolean("enable_source"))
        assertTrue(searchOpts.getBoolean("forced_search"))

        val qwenSse = """data: {"choices":[{"delta":{"content":"答案"}}],"search_info":{"search_results":[{"title":"阿里云文档","url":"https://help.aliyun.com/qwen"}]}}"""
        val parsedQwen = com.kejipad.app.ai.ClassroomAskClient.parseClassroomSseLine(qwenSse)
        assertNotNull(parsedQwen)
        assertEquals(1, parsedQwen!!.citations.size)
        assertEquals("https://help.aliyun.com/qwen", parsedQwen.citations[0].url)

        val qwenOutputSse = """data: {"choices":[{"delta":{"content":"答案"}}],"output":{"search_info":{"search_results":[{"title":"自然资源部标准","url":"https://www.mnr.gov.cn/std"}]}}}"""
        val parsedOutputQwen = com.kejipad.app.ai.ClassroomAskClient.parseClassroomSseLine(qwenOutputSse)
        assertNotNull(parsedOutputQwen)
        assertEquals(1, parsedOutputQwen!!.citations.size)
        assertEquals("https://www.mnr.gov.cn/std", parsedOutputQwen.citations[0].url)
        val qwenBasicSearchPayload = com.kejipad.app.ai.ClassroomAskClient.buildClassroomChatPayload(
            model = "qwen-long",
            systemPrompt = "sys",
            history = emptyList(),
            currentUserPrompt = "hi",
            enableWebSearch = true,
            enableThinking = false,
            allowDeepSeekExtensions = false,
            allowQwenThinkingControl = false,
            allowQwenSearchControl = true,
            allowQwenSearchOptions = false
        )
        assertFalse(qwenBasicSearchPayload.has("enable_thinking"))
        assertTrue(qwenBasicSearchPayload.getBoolean("enable_search"))
        assertFalse(qwenBasicSearchPayload.has("search_options"))

        val qwenSysPrompt = com.kejipad.app.ai.ClassroomAskClient.buildClassroomSystemPrompt(
            courseName = "地籍学",
            keywords = "不动产",
            compactFloatingMode = false
        )
        assertTrue(qwenSysPrompt.contains("原生联网检索"))
        assertTrue(qwenSysPrompt.contains("最近 1~3 分钟"))
    }

    @Test
    fun smartWebSearchSkipsLocalQuestionsAndTriggersOnExplicitLookup() {
        assertFalse(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("刚才老师这段话什么意思？", hasImage = false))
        assertFalse(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("正在讲什么", hasImage = false))
        assertFalse(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("现在讲到哪了", hasImage = false))
        assertFalse(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("这是什么生物", hasImage = true))
        assertFalse(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("请总结一下刚才的公式推导", hasImage = false))
        assertTrue(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("2026年自然资源部最新不动产登记政策规定是什么？", hasImage = false))
        assertTrue(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("地籍调查规程", hasImage = false))
        assertTrue(com.kejipad.app.ai.ClassroomAskClient.shouldTriggerWebSearch("土地利用现状图制图时最小上图面积和比例尺怎么确定", hasImage = false))
    }

    @Test
    fun endpointCapabilityDetectionDoesNotMisclassifyThirdPartyEndpointsByModelName() {
        // 第三方兼容端点即使模型名包含 deepseek 或 qwen，也不能误判为支持官方原生联网
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY,
            com.kejipad.app.ai.ClassroomAskClient.resolveClassroomWebSearchMode(
                baseUrl = "https://openrouter.ai/api/v1",
                model = "deepseek/deepseek-chat",
                tavilyApiKey = "tvly-key",
                enableWebSearch = true
            )
        )
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE,
            com.kejipad.app.ai.ClassroomAskClient.resolveClassroomWebSearchMode(
                baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
                model = "deepseek-v3",
                tavilyApiKey = "",
                enableWebSearch = true
            )
        )
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE,
            com.kejipad.app.ai.ClassroomAskClient.resolveClassroomWebSearchMode(
                baseUrl = "https://api-inference.modelscope.cn/v1",
                model = "qwen3-max",
                tavilyApiKey = "",
                enableWebSearch = true
            )
        )
        assertFalse(AppSettings().preferTavilyWhenConfigured)
    }

    private fun buildMockSseClient(
        handler: (index: Int, bodyJson: org.json.JSONObject) -> Pair<Int, String>
    ): Pair<(Boolean) -> okhttp3.OkHttpClient, MutableList<org.json.JSONObject>> {
        val capturedPayloads = mutableListOf<org.json.JSONObject>()
        val client = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buf = okio.Buffer()
                req.body?.writeTo(buf)
                val bodyJson = org.json.JSONObject(buf.readUtf8())
                val idx = capturedPayloads.size
                capturedPayloads.add(bodyJson)
                val (code, rawBody) = handler(idx, bodyJson)
                val mediaType = if (code == 200) "text/event-stream; charset=utf-8" else "application/json; charset=utf-8"
                okhttp3.Response.Builder()
                    .request(req)
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 200) "OK" else "Error")
                    .header("Content-Type", mediaType)
                    .body(rawBody.toResponseBody(mediaType.toMediaType()))
                    .build()
            }
            .build()
        return ({ _: Boolean -> client }) to capturedPayloads
    }

    @Test
    fun nativeSearchSuccessNeverCallsTavilyAndTracksRealExecutionStates() = kotlinx.coroutines.runBlocking {
        var tavilyCalls = 0
        val states = mutableListOf<DeepSeekAndAsrClient.ClassroomWebSearchState>()
        val sseOk = listOf(
            """data: {"choices":[{"delta":{},"server_tool_event":{"type":"call_started"}}]}""",
            """data: {"choices":[{"delta":{"content":"最新标准是 TD/T 1055-2019。"},"server_tool_event":{"type":"call_completed"}}],"search_info":{"search_results":[{"title":"自然资源部","url":"https://www.mnr.gov.cn/1"}]}}""",
            "data: [DONE]"
        ).joinToString("\n") + "\n"

        val (clientFactory, payloads) = buildMockSseClient { _, _ -> 200 to sseOk }
        val settings = AppSettings(
            deepseekBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            deepseekApiKey = "sk-test",
            deepseekModel = "qwen4-max",
            tavilyApiKey = "tvly-backup-key"
        )
        val res = com.kejipad.app.ai.ClassroomAskClient.streamClassroomAskWithDeepSeek(
            question = "2026年最新地籍调查标准是什么？",
            courseName = "拟例课04",
            keywords = "",
            lectureContext = "",
            history = emptyList(),
            settings = settings,
            enableWebSearch = true,
            onWebSearchState = { states.add(it) },
            httpClientFactory = clientFactory,
            tavilyFetcher = { _, _, _ ->
                tavilyCalls++
                Result.success(emptyList())
            }
        ).getOrThrow()

        assertEquals(0, tavilyCalls)
        assertEquals(1, payloads.size)
        assertTrue(payloads[0].getBoolean("enable_search"))
        assertTrue(res.webSearchActive)
        assertEquals(DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE, res.webSearchState)
        assertEquals(1, res.citations.size)
        assertTrue(states.contains(DeepSeekAndAsrClient.ClassroomWebSearchState.ALLOWED))
        assertTrue(states.contains(DeepSeekAndAsrClient.ClassroomWebSearchState.SEARCHING))
        assertTrue(states.contains(DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE))
    }

    @Test
    fun nativeHttp200WithoutSearchExecutionTriggersTavilyFallbackAndResetsStream() = kotlinx.coroutines.runBlocking {
        var tavilyCalls = 0
        var resetCount = 0
        val modelUpdates = mutableListOf<String>()
        val sseSilentNoSearch = listOf(
            """data: {"model":"initial-route","choices":[{"delta":{"content":"我没有联网工具。"}}]}""",
            "data: [DONE]"
        ).joinToString("\n") + "\n"
        val sseAfterTavily = listOf(
            """data: {"model":"fallback-route","choices":[{"delta":{"content":"依据 Tavily 检索，现行规程为 TD/T 1055-2019。"}}]}""",
            "data: [DONE]"
        ).joinToString("\n") + "\n"

        val (clientFactory, payloads) = buildMockSseClient { idx, _ ->
            if (idx == 0) 200 to sseSilentNoSearch else 200 to sseAfterTavily
        }
        val settings = AppSettings(
            deepseekBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            deepseekApiKey = "sk-test",
            deepseekModel = "qwen4-max",
            tavilyApiKey = "tvly-backup-key"
        )
        val res = com.kejipad.app.ai.ClassroomAskClient.streamClassroomAskWithDeepSeek(
            question = "2026年最新制图标准是什么？",
            courseName = "拟例课04",
            keywords = "",
            lectureContext = "",
            history = emptyList(),
            settings = settings,
            enableWebSearch = true,
            onResetStream = { resetCount++ },
            onAnswerModel = { modelUpdates.add(it) },
            httpClientFactory = clientFactory,
            tavilyFetcher = { _, _, _ ->
                tavilyCalls++
                Result.success(
                    listOf(
                        DeepSeekAndAsrClient.TavilySearchHit("自然资源部规程", "https://www.mnr.gov.cn/rule", "TD/T 1055-2019 条文")
                    )
                )
            }
        ).getOrThrow()

        assertEquals(1, tavilyCalls)
        assertEquals(1, resetCount)
        assertEquals(listOf("qwen4-max", "initial-route", "qwen4-max", "fallback-route"), modelUpdates)
        assertEquals("fallback-route", res.answerModelId)
        assertEquals(2, payloads.size)
        assertTrue(payloads[0].getBoolean("enable_search"))
        assertFalse(payloads[1].has("enable_search"))
        assertTrue(res.webSearchActive)
        assertEquals(DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY, res.webSearchState)
        assertEquals(1, res.citations.size)
        assertEquals("https://www.mnr.gov.cn/rule", res.citations[0].url)
        assertTrue(res.fullAnswer.contains("TD/T 1055-2019"))
    }

    @Test
    fun nativeRejectedWith400FallsBackToTavilyAndReportsFailureHonestyWhenTavilyFails() = kotlinx.coroutines.runBlocking {
        // 1) 原生 400 被拒后成功走 Tavily 兜底
        var tavilyCalls = 0
        val sseTavilyOk = """data: {"choices":[{"delta":{"content":"Tavily 兜底回答"}}]}""" + "\ndata: [DONE]\n"
        val (clientFactoryOk, _) = buildMockSseClient { _, body ->
            if (body.has("tools") || body.has("thinking")) 400 to """{"error":"unsupported"}"""
            else 200 to sseTavilyOk
        }
        val dsSettings = AppSettings(
            deepseekBaseUrl = "https://api.deepseek.com/v1",
            deepseekApiKey = "sk-test",
            deepseekModel = "deepseek-chat",
            tavilyApiKey = "tvly-backup"
        )
        val okRes = com.kejipad.app.ai.ClassroomAskClient.streamClassroomAskWithDeepSeek(
            question = "2026年最新土地法条",
            courseName = "法学",
            keywords = "",
            lectureContext = "",
            history = emptyList(),
            settings = dsSettings,
            enableWebSearch = true,
            httpClientFactory = clientFactoryOk,
            tavilyFetcher = { _, _, _ ->
                tavilyCalls++
                Result.success(listOf(DeepSeekAndAsrClient.TavilySearchHit("法条", "https://www.npc.gov.cn/law", "正文")))
            }
        ).getOrThrow()
        assertEquals(1, tavilyCalls)
        assertTrue(okRes.webSearchActive)
        assertEquals(DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY, okRes.webSearchState)

        // 2) DeepRelay 走 Tavily 失败后，绝不谎报联网成功
        val (clientFactoryFail, _) = buildMockSseClient { _, _ ->
            200 to """data: {"choices":[{"delta":{"content":"纯模型回答"}}]}""" + "\ndata: [DONE]\n"
        }
        val relaySettings = AppSettings(
            deepseekBaseUrl = "https://api.deeprelay.ai/v1",
            deepseekApiKey = "sk-relay",
            deepseekModel = "deeprelay/deepseek-v4.1-flash",
            tavilyApiKey = "tvly-bad"
        )
        val failRes = com.kejipad.app.ai.ClassroomAskClient.streamClassroomAskWithDeepSeek(
            question = "2026年最新政策是什么",
            courseName = "经济学",
            keywords = "",
            lectureContext = "",
            history = emptyList(),
            settings = relaySettings,
            enableWebSearch = true,
            httpClientFactory = clientFactoryFail,
            tavilyFetcher = { _, _, _ -> Result.failure(RuntimeException("Tavily 额度已耗尽")) }
        ).getOrThrow()
        assertFalse(failRes.webSearchActive)
        assertEquals(DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED, failRes.webSearchState)
        assertTrue(failRes.citations.isEmpty())
    }

    @Test
    fun ordinaryLocalQuestionDoesNotTriggerNativeOrTavilyEvenWhenWebSwitchIsOn() = kotlinx.coroutines.runBlocking {
        var tavilyCalls = 0
        val (clientFactory, payloads) = buildMockSseClient { _, _ ->
            200 to """data: {"choices":[{"delta":{"content":"老师刚才讲了生态位概念。"}}]}""" + "\ndata: [DONE]\n"
        }
        val settings = AppSettings(
            deepseekBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            deepseekApiKey = "sk-test",
            deepseekModel = "qwen4-max",
            tavilyApiKey = "tvly-backup"
        )
        val res = com.kejipad.app.ai.ClassroomAskClient.streamClassroomAskWithDeepSeek(
            question = "刚才老师这段话什么意思？",
            courseName = "生态学",
            keywords = "",
            lectureContext = "",
            history = emptyList(),
            settings = settings,
            enableWebSearch = true,
            httpClientFactory = clientFactory,
            tavilyFetcher = { _, _, _ ->
                tavilyCalls++
                Result.success(emptyList())
            }
        ).getOrThrow()

        assertEquals(0, tavilyCalls)
        assertEquals(1, payloads.size)
        assertFalse(payloads[0].has("enable_search"))
        assertFalse(payloads[0].has("tools"))
        assertFalse(res.webSearchActive)
        assertEquals(DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED, res.webSearchState)
    }

    @Test
    fun dashScopeCompatibleModeSendsIncludeToolUsageAndDetectsXToolsSearchCount() = kotlinx.coroutines.runBlocking {
        // 还原真实百炼 compatible-mode：响应体不返回 search_info，仅当请求传 include_tool_usage=true 时在末包返回 usage.x_tools
        var tavilyCalls = 0
        val sseDashScopeXTools = listOf(
            """data: {"choices":[{"delta":{"content":"根据最新检索，现行规范如下。"}}]}""",
            """data: {"choices":[],"usage":{"prompt_tokens":1200,"completion_tokens":80,"total_tokens":1280,"x_tools":{"web_search":{"count":1}}}}""",
            "data: [DONE]"
        ).joinToString("\n") + "\n"

        val (clientFactory, payloads) = buildMockSseClient { _, _ -> 200 to sseDashScopeXTools }
        val settings = AppSettings(
            deepseekBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
            deepseekApiKey = "sk-test",
            deepseekModel = "qwen4-max",
            tavilyApiKey = ""
        )
        val res = com.kejipad.app.ai.ClassroomAskClient.streamClassroomAskWithDeepSeek(
            question = "2026年最新地籍调查规范是什么？",
            courseName = "拟例课04",
            keywords = "",
            lectureContext = "",
            history = emptyList(),
            settings = settings,
            enableWebSearch = true,
            httpClientFactory = clientFactory,
            tavilyFetcher = { _, _, _ ->
                tavilyCalls++
                Result.success(emptyList())
            }
        ).getOrThrow()

        assertEquals(0, tavilyCalls)
        assertEquals(1, payloads.size)
        assertTrue(payloads[0].getBoolean("enable_search"))
        assertTrue(payloads[0].getBoolean("include_tool_usage"))
        assertTrue(res.webSearchActive)
        assertEquals(DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE, res.webSearchState)
        assertEquals(1200, res.usage.promptTokens)
        assertEquals(80, res.usage.completionTokens)

        // 同时验证 x_tools.search.count 格式、数组格式及 maas 区域域名识别
        assertEquals(
            1,
            com.kejipad.app.ai.ClassroomAskClient.extractUsageWebSearchCount(
                org.json.JSONObject("""{"x_tools":{"search":{"count":1}}}""")
            )
        )
        assertEquals(
            2,
            com.kejipad.app.ai.ClassroomAskClient.extractUsageWebSearchCount(
                org.json.JSONObject("""{"x_tools":[{"type":"web_search","count":2}]}""")
            )
        )
        assertEquals(
            0,
            com.kejipad.app.ai.ClassroomAskClient.extractUsageWebSearchCount(
                org.json.JSONObject("""{"x_tools":{"web_search":{"count":0}}}""")
            )
        )
        assertEquals(
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN,
            com.kejipad.app.ai.ClassroomAskClient.resolveClassroomWebSearchMode(
                baseUrl = "https://ws123.cn-beijing.maas.aliyuncs.com/compatible-mode/v1",
                model = "qwen4-max",
                tavilyApiKey = "tvly-key",
                enableWebSearch = true
            )
        )
    }
}
