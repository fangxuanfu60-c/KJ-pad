package com.kejipad.app.ai

import com.kejipad.app.ai.AiHttpSupport.formatSec
import com.kejipad.app.ai.AiHttpSupport.isDeepRelayEndpoint
import com.kejipad.app.ai.AiHttpSupport.optNonNullString
import com.kejipad.app.ai.AiHttpSupport.resolveDeepRelayReasoningEffort
import com.kejipad.app.ai.AiHttpSupport.runCatchingCancellable
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.InClassWebCitation
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * 随堂问答流式请求、课后总结、课表解析及「截断识问」大模型客户端。
 */
internal object ClassroomAskClient {

    fun countEffectiveTranscriptChars(transcriptText: String): Int {
        return transcriptText
            .replace(Regex("""\[\d{1,3}:\d{2}]"""), "")
            .replace(Regex("""[\s\p{P}\p{S}]"""), "")
            .length
    }

    fun buildSummaryUserContent(
        courseName: String,
        keywords: String,
        anchorsBlock: String,
        transcriptText: String,
        settings: AppSettings = AppSettings()
    ): String = AiPromptCatalog.buildLectureSummaryPrompts(
        courseName = courseName,
        keywords = keywords,
        anchorsBlock = anchorsBlock,
        transcriptText = transcriptText,
        settings = settings
    ).second

    fun formatAnchorsBlock(bookmarks: List<BookmarkAnchor>): String {
        val manualAnchors = bookmarks.filter { it.label.contains("手动") }
        val rollCallNoise = listOf("来了吗", "没来吗", "签了", "没签", "签到", "814", "812", "叫什么名字", "下课了吗")
        val autoAnchors = bookmarks
            .filterNot { it.label.contains("手动") }
            .filterNot { b -> rollCallNoise.any { k -> b.label.contains(k) } }
            .take(15 - manualAnchors.size.coerceAtMost(10))
        val selectedBookmarks = (manualAnchors + autoAnchors).sortedBy { it.timeSec }.take(15)
        return if (selectedBookmarks.isEmpty()) {
            "无特别标记锚点"
        } else {
            selectedBookmarks.joinToString("\n") {
                "- [${formatSec(it.timeSec)}] ${it.label}"
            }
        }
    }

    fun formatSlidesOcrBlock(attachments: List<SlideAttachment>, maxChars: Int = 18_000): String {
        val valid = attachments.filter { it.visionAnalysis.isNotBlank() }
        if (valid.isEmpty()) return ""
        val sb = StringBuilder()
        valid.forEachIndexed { idx, att ->
            if (sb.length >= maxChars) return@forEachIndexed
            val title = att.caption.ifBlank { "课件板书 ${idx + 1}" }
            val body = att.visionAnalysis.trim().take(2800)
            sb.append("[${formatSec(att.timeSec)}] $title\n$body\n\n")
        }
        return sb.toString().trim().take(maxChars)
    }

    private fun executeSingleTurnSummaryCall(
        sysPrompt: String,
        userContent: String,
        settings: AppSettings,
        temperature: Double = 0.25
    ): String {
        val apiKey = settings.deepseekApiKey.trim()
        if (apiKey.isBlank()) {
            error("请先在设置页填写总结大模型 API Key")
        }
        val model = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", temperature)
            if (isDeepRelayEndpoint(settings.deepseekBaseUrl)) {
                put("reasoning_effort", resolveDeepRelayReasoningEffort(model, enableThinking = false))
            }
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", sysPrompt)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userContent)
                })
            })
        }
        val url = "${settings.deepseekBaseUrl.trimEnd('/')}/chat/completions"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return AiHttpSupport.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("LLM HTTP ${resp.code}: ${raw.take(240)}")
            }
            val choices = JSONObject(raw).optJSONArray("choices")
                ?: error("模型返回格式缺少 choices")
            val rawText = choices.getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
            AiPromptCatalog.validateSummaryModelOutput(rawText).getOrThrow()
        }
    }

    suspend fun summarizeWithDeepSeek(
        courseName: String,
        keywords: String,
        transcriptText: String,
        bookmarks: List<BookmarkAnchor>,
        settings: AppSettings,
        ocrNotesBlock: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            if (countEffectiveTranscriptChars(transcriptText) < 12) {
                return@runCatchingCancellable "> 未检测到有效教学语音内容（有效转写文字过少，已跳过提纲生成）。"
            }
            val anchorsBlock = formatAnchorsBlock(bookmarks)
            val (sysPrompt, userContent) = AiPromptCatalog.buildLectureSummaryPrompts(
                courseName = courseName,
                keywords = keywords,
                anchorsBlock = anchorsBlock,
                transcriptText = transcriptText,
                settings = settings,
                ocrNotesBlock = ocrNotesBlock
            )
            executeSingleTurnSummaryCall(sysPrompt, userContent, settings, temperature = 0.3)
        }
    }

    suspend fun generateLectureRecordWithDeepSeek(
        courseName: String,
        keywords: String,
        transcriptText: String,
        bookmarks: List<BookmarkAnchor>,
        settings: AppSettings,
        ocrNotesBlock: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            if (countEffectiveTranscriptChars(transcriptText) < 12) {
                return@runCatchingCancellable "> 未检测到有效教学语音内容（有效转写文字过少，已跳过课堂记录生成）。"
            }
            val anchorsBlock = formatAnchorsBlock(bookmarks)
            val (sysPrompt, userContent) = AiPromptCatalog.buildLectureRecordPrompts(
                courseName = courseName,
                keywords = keywords,
                anchorsBlock = anchorsBlock,
                transcriptText = transcriptText,
                settings = settings,
                ocrNotesBlock = ocrNotesBlock
            )
            executeSingleTurnSummaryCall(sysPrompt, userContent, settings, temperature = 0.25)
        }
    }

    /**
     * 基于完全一致的前缀底座直接依据原始逐字稿+OCR+锚点同步产出「课堂记录」与「背诵提纲」，
     * 既不丧失原稿信息，又让第二路生成自动命中前缀缓存。
     */
    suspend fun generateDualLectureDocuments(
        courseName: String,
        keywords: String,
        transcriptText: String,
        bookmarks: List<BookmarkAnchor>,
        settings: AppSettings,
        ocrNotesBlock: String = "",
        onRecordDone: (suspend (Result<String>) -> Unit)? = null
    ): DeepSeekAndAsrClient.DualLectureOutput = withContext(Dispatchers.IO) {
        if (countEffectiveTranscriptChars(transcriptText) < 12) {
            val skipSummary = Result.success("> 未检测到有效教学语音内容（有效转写文字过少，已跳过提纲生成）。")
            val skipRecord = Result.success("> 未检测到有效教学语音内容（有效转写文字过少，已跳过课堂记录生成）。")
            return@withContext DeepSeekAndAsrClient.DualLectureOutput(
                summaryResult = skipSummary,
                recordResult = skipRecord
            )
        }
        val anchorsBlock = formatAnchorsBlock(bookmarks)
        val dual = AiPromptCatalog.buildSharedDualLecturePrompts(
            courseName = courseName,
            keywords = keywords,
            anchorsBlock = anchorsBlock,
            transcriptText = transcriptText,
            settings = settings,
            ocrNotesBlock = ocrNotesBlock
        )
        val recordRes = runCatchingCancellable {
            executeSingleTurnSummaryCall(dual.sharedSystemPrompt, dual.recordUserPrompt, settings, temperature = 0.25)
        }
        onRecordDone?.invoke(recordRes)
        val summaryRes = runCatchingCancellable {
            executeSingleTurnSummaryCall(dual.sharedSystemPrompt, dual.summaryUserPrompt, settings, temperature = 0.3)
        }
        DeepSeekAndAsrClient.DualLectureOutput(
            summaryResult = summaryRes,
            recordResult = recordRes
        )
    }

    suspend fun parseScheduleWithDeepSeek(
        rawTableText: String,
        slots: List<PeriodSlot>,
        settings: AppSettings
    ): Result<List<CourseItem>> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val apiKey = settings.deepseekApiKey.trim()
            if (apiKey.isBlank()) error("请先配置总结大模型 API Key")

            val (sysPrompt, userPrompt) = AiPromptCatalog.buildScheduleParsePrompts(rawTableText, slots)

            val model = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.1)
                if (isDeepRelayEndpoint(settings.deepseekBaseUrl)) {
                    put("reasoning_effort", resolveDeepRelayReasoningEffort(model, enableThinking = false))
                }
                put("messages", JSONArray().apply {
                    put(JSONObject().apply { put("role", "system"); put("content", sysPrompt) })
                    put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
                })
            }

            val req = Request.Builder()
                .url("${settings.deepseekBaseUrl.trimEnd('/')}/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            AiHttpSupport.client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${raw.take(200)}")
                val content = JSONObject(raw)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                AiPromptCatalog.parseScheduleCoursesJson(content, slots).getOrThrow()
            }
        }
    }

    suspend fun testConnection(settings: AppSettings): Result<String> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val apiKey = settings.deepseekApiKey.trim()
            if (apiKey.isBlank()) error("API Key 不能为空")
            val model = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
            val payload = JSONObject().apply {
                put("model", model)
                put("max_tokens", 16)
                if (isDeepRelayEndpoint(settings.deepseekBaseUrl)) {
                    put("reasoning_effort", resolveDeepRelayReasoningEffort(model, enableThinking = false))
                }
                put("messages", JSONArray().apply {
                    put(JSONObject().apply { put("role", "user"); put("content", "回复OK") })
                })
            }
            val req = Request.Builder()
                .url("${settings.deepseekBaseUrl.trimEnd('/')}/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            AiHttpSupport.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.body?.string()?.take(160)}")
            }
            val tavilyKey = settings.tavilyApiKey.trim()
            if (tavilyKey.isBlank()) {
                "连接正常 ($model)"
            } else {
                val tavilyStatus = TavilySearchClient.fetchTavilyUsageSummary(tavilyKey).fold(
                    onSuccess = { it },
                    onFailure = { err -> "Tavily 异常：${err.message?.take(48).orEmpty()}" }
                )
                "连接正常 ($model) · $tavilyStatus"
            }
        }
    }

    fun formatUsageBadge(promptTokens: Int, cacheHitTokens: Int, completionTokens: Int): String {
        if (promptTokens <= 0 && completionTokens <= 0) return ""
        fun fmtTok(v: Int): String = if (v >= 1000) String.format(Locale.US, "%.1fK", v / 1000.0) else "$v"
        val pct = if (promptTokens > 0) ((cacheHitTokens.toLong() * 100L) / promptTokens).toInt().coerceIn(0, 100) else 0
        return buildString {
            if (promptTokens > 0) {
                if (cacheHitTokens > 0) {
                    append("缓存命中 $pct% (${fmtTok(cacheHitTokens)}/${fmtTok(promptTokens)})")
                } else {
                    append("首轮建缓存 ${fmtTok(promptTokens)}")
                }
            }
            if (completionTokens > 0) {
                if (isNotEmpty()) append(" · ")
                append("输出 ${fmtTok(completionTokens)}")
            }
        }
    }

    private fun parseUsageFromJson(root: JSONObject): DeepSeekAndAsrClient.ClassroomUsageStats? {
        val u = root.optJSONObject("usage") ?: return null
        val prompt = u.optInt("prompt_tokens", 0)
        val completion = u.optInt("completion_tokens", 0)
        val directHit = u.optInt("prompt_cache_hit_tokens", -1)
        val detailHit = u.optJSONObject("prompt_tokens_details")?.optInt("cached_tokens", 0) ?: 0
        val hit = (if (directHit >= 0) directHit else detailHit).coerceIn(0, prompt.coerceAtLeast(0))
        if (prompt <= 0 && completion <= 0 && hit <= 0) return null
        return DeepSeekAndAsrClient.ClassroomUsageStats(
            promptTokens = prompt,
            cacheHitTokens = hit,
            completionTokens = completion
        )
    }

    fun buildClassroomSystemPrompt(
        courseName: String,
        keywords: String,
        compactFloatingMode: Boolean,
        settings: AppSettings = AppSettings()
    ): String = AiPromptCatalog.buildClassroomSystemPrompt(
        courseName = courseName,
        keywords = keywords,
        compactFloatingMode = compactFloatingMode,
        settings = settings
    )

    internal fun shouldTriggerWebSearch(
        question: String,
        hasImage: Boolean = false
    ): Boolean {
        val clean = question.trim()
        if (clean.isBlank()) return false
        val explicitSearchKeywords = listOf(
            "最新", "近期", "最近", "今年", "2024", "2025", "2026",
            "新闻", "政策", "规定", "法条", "条文", "原文", "出处",
            "官网", "排名", "价格", "标准", "规范", "谁提出", "哪一年",
            "搜索", "查一下", "搜一下", "联网", "百科", "求证", "对比一下最新"
        )
        if (explicitSearchKeywords.any { clean.contains(it, ignoreCase = true) }) {
            return true
        }
        if (hasImage) return false
        val localOrConceptCues = listOf(
            "总结", "刚刚", "老师", "这段", "这张", "这道", "翻译",
            "正在", "现在", "讲到哪", "刚才", "这会儿",
            "解释", "什么意思", "怎么算", "推导", "公式", "原理",
            "区别", "对比", "举个例", "举例", "为什么", "是不是",
            "怎么理解", "是什么", "干什么", "讲了什么", "什么生物"
        )
        if (localOrConceptCues.any { clean.contains(it, ignoreCase = true) }) {
            return false
        }
        return clean.length in 2..16
    }

    fun formatTranscriptCompactForLlm(
        segments: List<TranscriptSegment>,
        maxChars: Int = Int.MAX_VALUE
    ): String {
        if (segments.isEmpty()) return ""
        val sb = StringBuilder()
        var lastBucketMinute = -1
        for (seg in segments) {
            val clean = seg.text.trim()
            if (clean.isBlank()) continue
            val minute = seg.timeSec / 60
            val piece = if (minute != lastBucketMinute) {
                lastBucketMinute = minute
                if (sb.isEmpty()) "[${formatSec(seg.timeSec)}] $clean"
                else "\n[${formatSec(seg.timeSec)}] $clean"
            } else {
                " $clean"
            }
            if (sb.length + piece.length > maxChars) break
            sb.append(piece)
        }
        return sb.toString().trim()
    }

    fun buildCacheFriendlySystemPrompt(
        baseSystemPrompt: String,
        lectureContext: String
    ): String = AiPromptCatalog.buildCacheFriendlySystemPrompt(
        baseSystemPrompt = baseSystemPrompt,
        lectureContext = lectureContext
    )

    fun buildClassroomChatPayload(
        model: String,
        systemPrompt: String,
        history: List<DeepSeekAndAsrClient.ClassroomAskHistoryTurn>,
        currentUserPrompt: String,
        enableWebSearch: Boolean,
        enableThinking: Boolean,
        allowDeepSeekExtensions: Boolean,
        allowWebSearchExtension: Boolean = allowDeepSeekExtensions,
        includeStreamUsage: Boolean = true,
        maxHistoryTurns: Int = 50,
        useReasoningEffort: Boolean = false,
        allowQwenThinkingControl: Boolean = false,
        allowQwenSearchControl: Boolean = false,
        allowQwenSearchOptions: Boolean = allowQwenSearchControl,
        streamResponse: Boolean = true
    ): JSONObject {
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            history.takeLast(maxHistoryTurns.coerceAtLeast(1)).forEach { turn ->
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", turn.question)
                })
                put(JSONObject().apply {
                    put("role", "assistant")
                    put("content", turn.answer)
                    val callsRaw = turn.serverToolCallsJson?.trim().orEmpty()
                    if (allowDeepSeekExtensions && !useReasoningEffort && enableWebSearch && allowWebSearchExtension && callsRaw.startsWith("[")) {
                        runCatching { JSONArray(callsRaw) }.getOrNull()?.let { arr ->
                            put("server_tool_calls", arr)
                        }
                    }
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", currentUserPrompt)
            })
        }

        return JSONObject().apply {
            put("model", model.trim().ifBlank { "deepseek-flash" })
            put("stream", streamResponse)
            if (streamResponse && includeStreamUsage) {
                put("stream_options", JSONObject().apply {
                    put("include_usage", true)
                })
            }
            if (!(enableThinking && (allowDeepSeekExtensions || useReasoningEffort || allowQwenThinkingControl))) {
                put("temperature", 0.25)
            }
            if (useReasoningEffort) {
                put("reasoning_effort", resolveDeepRelayReasoningEffort(model, enableThinking))
            } else if (allowDeepSeekExtensions) {
                put("thinking", JSONObject().apply {
                    put("type", if (enableThinking) "enabled" else "disabled")
                })
                if (enableWebSearch && allowWebSearchExtension) {
                    put("tools", JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "deepseek_web_search")
                            put("name", "deepseek_web_search")
                        })
                    })
                }
            } else if (allowQwenThinkingControl || allowQwenSearchControl) {
                if (allowQwenThinkingControl) {
                    put("enable_thinking", enableThinking)
                }
                if (allowQwenSearchControl && enableWebSearch) {
                    put("enable_search", true)
                    if (allowQwenSearchOptions) {
                        put("search_options", JSONObject().apply {
                            put("enable_source", true)
                            put("forced_search", true)
                        })
                    }
                }
            }
            put("messages", messages)
        }
    }

    fun parseClassroomSseLine(rawLine: String): DeepSeekAndAsrClient.ClassroomSseChunk? {
        val line = rawLine.trim()
        if (line.isBlank() || line.startsWith(":")) return null
        val payload = if (line.startsWith("data:")) line.removePrefix("data:").trim() else return null
        if (payload == "[DONE]") return DeepSeekAndAsrClient.ClassroomSseChunk(isDone = true)
        if (!payload.startsWith("{")) return null

        val root = runCatching { JSONObject(payload) }.getOrNull() ?: return null
        val choices = root.optJSONArray("choices")
        val choice = if (choices != null && choices.length() > 0) choices.optJSONObject(0) else null
        val delta = choice?.optJSONObject("delta")

        val contentDelta = delta?.optNonNullString("content").orEmpty()
        val reasoningDelta = delta?.optNonNullString("reasoning_content").orEmpty()

        val toolEvent = choice?.optJSONObject("server_tool_event")
            ?: delta?.optJSONObject("server_tool_event")
            ?: root.optJSONObject("server_tool_event")
        val statusHint = when (toolEvent?.optNonNullString("type")?.lowercase(Locale.US)) {
            "call_started" -> "正在联网检索权威资料…"
            "step_reasoning_done" -> "已完成思考，正在整理输出…"
            "call_completed" -> "已获取联网检索结果，正在输出…"
            else -> if (reasoningDelta.isNotEmpty() && contentDelta.isEmpty()) "正在深度推理…" else null
        }

        val citations = mutableListOf<InClassWebCitation>()
        fun collectCitationFromObj(obj: JSONObject?) {
            if (obj == null) return
            val url = obj.optNonNullString("url").ifBlank { obj.optNonNullString("link") }.trim()
            val title = obj.optNonNullString("title").ifBlank { obj.optNonNullString("name") }.ifBlank { url }.trim()
            if (url.startsWith("http", ignoreCase = true) && citations.none { it.url == url }) {
                citations.add(InClassWebCitation(title = title.take(64), url = url))
            }
            obj.optJSONObject("url_citation")?.let { uc -> collectCitationFromObj(uc) }
            val results = obj.optJSONArray("results")
            if (results != null) {
                for (i in 0 until results.length()) {
                    collectCitationFromObj(results.optJSONObject(i))
                }
            }
        }

        listOf(
            root.optJSONArray("citations"),
            choice?.optJSONArray("annotations"),
            delta?.optJSONArray("annotations"),
            choice?.optJSONObject("message")?.optJSONArray("annotations"),
            root.optJSONObject("search_info")?.optJSONArray("search_results"),
            choice?.optJSONObject("search_info")?.optJSONArray("search_results"),
            choice?.optJSONObject("message")?.optJSONObject("search_info")?.optJSONArray("search_results")
        ).forEach { arr ->
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    when (val item = arr.opt(i)) {
                        is JSONObject -> collectCitationFromObj(item)
                        is String -> if (item.startsWith("http", ignoreCase = true) && citations.none { it.url == item }) {
                            citations.add(InClassWebCitation(title = item.take(64), url = item))
                        }
                    }
                }
            }
        }

        val serverToolCallsArr = choice?.optJSONArray("server_tool_calls")
            ?: choice?.optJSONObject("message")?.optJSONArray("server_tool_calls")
            ?: root.optJSONArray("server_tool_calls")
        if (serverToolCallsArr != null) {
            for (i in 0 until serverToolCallsArr.length()) {
                val tc = serverToolCallsArr.optJSONObject(i) ?: continue
                collectCitationFromObj(tc)
                tc.optJSONObject("output")?.let { collectCitationFromObj(it) }
                val rawOut = tc.optNonNullString("output")
                if (rawOut.trim().startsWith("{")) {
                    runCatching { JSONObject(rawOut) }.getOrNull()?.let { collectCitationFromObj(it) }
                } else if (rawOut.trim().startsWith("[")) {
                    runCatching { JSONArray(rawOut) }.getOrNull()?.let { arr ->
                        for (j in 0 until arr.length()) collectCitationFromObj(arr.optJSONObject(j))
                    }
                }
            }
        }

        val usage = parseUsageFromJson(root)
        return DeepSeekAndAsrClient.ClassroomSseChunk(
            contentDelta = contentDelta,
            reasoningDelta = reasoningDelta,
            statusHint = statusHint,
            citations = citations,
            serverToolCallsJson = serverToolCallsArr?.toString(),
            usage = usage,
            isDone = false
        )
    }

    fun resolveClassroomWebSearchMode(
        baseUrl: String,
        model: String,
        tavilyApiKey: String,
        enableWebSearch: Boolean
    ): DeepSeekAndAsrClient.ClassroomWebSearchMode {
        if (!enableWebSearch) return DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE
        val base = baseUrl.trim()
        val isOfficialDeepSeek = base.contains("deepseek.com", ignoreCase = true)
        if (isOfficialDeepSeek) return DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_DEEPSEEK
        val isDashScopeQwen = base.contains("dashscope", ignoreCase = true) &&
            model.trim().contains("qwen", ignoreCase = true)
        if (isDashScopeQwen) return DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN
        if (tavilyApiKey.trim().isNotBlank()) return DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY
        val isDeepRelay = isDeepRelayEndpoint(base)
        val isDeepSeekModel = model.trim().contains("deepseek", ignoreCase = true)
        return if (!isDeepRelay && isDeepSeekModel) {
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_DEEPSEEK
        } else {
            DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE
        }
    }

    suspend fun streamClassroomAskWithDeepSeek(
        question: String,
        courseName: String,
        keywords: String,
        lectureContext: String,
        history: List<DeepSeekAndAsrClient.ClassroomAskHistoryTurn>,
        settings: AppSettings,
        enableWebSearch: Boolean = true,
        enableThinking: Boolean = false,
        compactFloatingMode: Boolean = false,
        onStatusUpdate: (String) -> Unit = {},
        onReasoningDelta: (String) -> Unit = {},
        onContentDelta: (String) -> Unit = {},
        webSearchQuery: String = ""
    ): Result<DeepSeekAndAsrClient.ClassroomStreamResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val apiKey = settings.deepseekApiKey.trim()
            if (apiKey.isBlank()) error("请先在「设置 → 总结大模型 API」填写 DeepSeek API Key")
            val base = settings.deepseekBaseUrl.trim().trimEnd('/')
            if (base.isBlank()) error("请先在设置页填写请求地址（Base URL）")

            val model = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
            val baseSystemPrompt = buildClassroomSystemPrompt(courseName, keywords, compactFloatingMode, settings)
            val effectiveSystemPrompt = buildCacheFriendlySystemPrompt(baseSystemPrompt, lectureContext)
            val baseUserPrompt = question.trim()

            val tavilyKey = settings.tavilyApiKey.trim()
            var effectiveUserPrompt = baseUserPrompt
            var tavilyCitations = emptyList<InClassWebCitation>()

            val url = "$base/chat/completions"
            val isOfficialDeepSeek = base.contains("deepseek.com", ignoreCase = true)
            val isDeepRelay = isDeepRelayEndpoint(base)
            val isDashScopeOrQwen = base.contains("dashscope", ignoreCase = true) ||
                model.contains("qwen", ignoreCase = true)
            val rawSearchMode = resolveClassroomWebSearchMode(
                baseUrl = base,
                model = model,
                tavilyApiKey = tavilyKey,
                enableWebSearch = enableWebSearch
            )
            val needWebSearchNow = enableWebSearch && (
                rawSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN ||
                    shouldTriggerWebSearch(
                        question = webSearchQuery.trim().ifBlank { baseUserPrompt },
                        hasImage = false
                    )
                )
            val webSearchMode = resolveClassroomWebSearchMode(
                baseUrl = base,
                model = model,
                tavilyApiKey = tavilyKey,
                enableWebSearch = needWebSearchNow
            )

            if (enableWebSearch && !needWebSearchNow) {
                onStatusUpdate("本题无需联网，已直连模型快速作答…")
            } else if (webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY) {
                val rawSearchCandidate = webSearchQuery.trim().ifBlank {
                    if (compactFloatingMode) "" else baseUserPrompt
                }
                val searchQuery = TavilySearchClient.buildTavilySearchQuery(rawSearchCandidate, courseName)
                if (searchQuery.isNotBlank()) {
                    onStatusUpdate("正在通过 Tavily 联网检索最新资料…")
                    TavilySearchClient.fetchTavilySearchHits(searchQuery, tavilyKey, maxResults = 5).fold(
                        onSuccess = { hits ->
                            if (hits.isNotEmpty()) {
                                tavilyCitations = hits.map {
                                    InClassWebCitation(title = it.title.ifBlank { it.url }.take(64), url = it.url)
                                }
                                effectiveUserPrompt = TavilySearchClient.appendTavilyContextToUserPrompt(baseUserPrompt, hits)
                                onStatusUpdate("已获取 ${hits.size} 条 Tavily 网页参考，正在整理作答…")
                            } else {
                                onStatusUpdate("Tavily 未检出相关网页，已切换纯模型作答…")
                            }
                        },
                        onFailure = { err ->
                            onStatusUpdate("Tavily 检索暂不可用（${err.message?.take(28).orEmpty()}），已切换纯模型作答…")
                        }
                    )
                }
            } else if (enableWebSearch && webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE && isDeepRelay) {
                onStatusUpdate("未配置 Tavily 搜索 Key（DeepRelay 当前未接服务端联网），按纯模型作答…")
            } else if (enableWebSearch && needWebSearchNow && webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE) {
                onStatusUpdate("当前接口未识别为官方联网端点且未配置 Tavily Key，按纯模型作答…")
            }

            val allowNativeDeepSeekSearch = webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_DEEPSEEK
            val allowNativeQwenSearch = webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN
            val useExtensionsFirst = isOfficialDeepSeek ||
                (!isDeepRelay && (allowNativeDeepSeekSearch || (model.contains("deepseek", ignoreCase = true) && enableThinking)))

            suspend fun executeAttempt(
                allowExt: Boolean,
                allowWebExt: Boolean = allowExt && allowNativeDeepSeekSearch,
                includeUsage: Boolean = true,
                allowReasoningEffort: Boolean = isDeepRelay,
                allowQwenThinking: Boolean = isDashScopeOrQwen && !allowReasoningEffort && !allowExt,
                allowQwenSearch: Boolean = allowNativeQwenSearch && !allowReasoningEffort && !allowExt,
                allowQwenSearchOptions: Boolean = allowQwenSearch,
                forceFreshConnection: Boolean = false,
                streamMode: Boolean = true
            ): Pair<Int, DeepSeekAndAsrClient.ClassroomStreamResult?> {
                val payload = buildClassroomChatPayload(
                    model = model,
                    systemPrompt = effectiveSystemPrompt,
                    history = history,
                    currentUserPrompt = effectiveUserPrompt,
                    enableWebSearch = allowNativeDeepSeekSearch || allowQwenSearch,
                    enableThinking = enableThinking,
                    allowDeepSeekExtensions = allowExt,
                    allowWebSearchExtension = allowWebExt,
                    includeStreamUsage = includeUsage,
                    useReasoningEffort = allowReasoningEffort,
                    allowQwenThinkingControl = allowQwenThinking,
                    allowQwenSearchControl = allowQwenSearch,
                    allowQwenSearchOptions = allowQwenSearchOptions,
                    streamResponse = streamMode
                )
                val reqBuilder = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .addHeader("Content-Type", "application/json")
                if (streamMode) {
                    reqBuilder.addHeader("Accept", "text/event-stream")
                }
                if (forceFreshConnection) {
                    reqBuilder.addHeader("Connection", "close")
                }
                val req = reqBuilder
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                val streamClient = AiHttpSupport.streamingClient(enableThinking)
                val call = streamClient.newCall(req)
                val reqStartMs = System.nanoTime() / 1_000_000L
                runCatching {
                    android.util.Log.i(
                        "ClassroomAsk",
                        "START model=$model stream=$streamMode usage=$includeUsage effort=$allowReasoningEffort fresh=$forceFreshConnection"
                    )
                }
                val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                    if (cause is CancellationException) call.cancel()
                }
                try {
                    val headerLimitMs = if (enableThinking) 60_000L else 35_000L
                    val resp = kotlinx.coroutines.withTimeoutOrNull(headerLimitMs) {
                        val timeoutCancel = coroutineContext[Job]?.invokeOnCompletion { cause ->
                            if (cause != null) call.cancel()
                        }
                        try {
                            call.execute()
                        } finally {
                            timeoutCancel?.dispose()
                        }
                    } ?: run {
                        call.cancel()
                        throw java.net.SocketTimeoutException("等待服务端响应头超时 (${headerLimitMs / 1000}s)")
                    }
                    resp.use { r ->
                        val headerMs = (System.nanoTime() / 1_000_000L) - reqStartMs
                        runCatching { android.util.Log.i("ClassroomAsk", "RESP model=$model code=${r.code} headersMs=$headerMs stream=$streamMode") }
                        if (!r.isSuccessful) {
                            val errBody = r.body?.string().orEmpty()
                            if ((allowExt || allowReasoningEffort || includeUsage || allowQwenThinking || allowQwenSearch || allowQwenSearchOptions) && (r.code == 400 || r.code == 422)) {
                                return r.code to null
                            }
                            error("HTTP ${r.code}: ${errBody.take(220)}")
                        }

                        val body = r.body ?: error("模型返回空响应体")
                        val contentType = r.header("Content-Type").orEmpty().lowercase(Locale.US)
                        if (!streamMode || !contentType.contains("event-stream")) {
                            val raw = body.string()
                            val rootObj = JSONObject(raw)
                            val msgObj = rootObj.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                            val reasoning = msgObj.optNonNullString("reasoning_content").trim()
                            val msg = msgObj.optNonNullString("content").trim()
                            val usageStats = parseUsageFromJson(rootObj) ?: DeepSeekAndAsrClient.ClassroomUsageStats()
                            if (reasoning.isNotEmpty()) onReasoningDelta(reasoning)
                            if (msg.isNotEmpty()) onContentDelta(msg)
                            return r.code to DeepSeekAndAsrClient.ClassroomStreamResult(
                                fullAnswer = msg,
                                citations = tavilyCitations,
                                serverToolCallsJson = null,
                                fullReasoning = reasoning,
                                usage = usageStats
                            )
                        }

                        val fullSb = StringBuilder()
                        val reasoningSb = StringBuilder()
                        val pendingContentSb = StringBuilder()
                        val pendingReasoningSb = StringBuilder()
                        var lastUiFlushMs = System.nanoTime() / 1_000_000L
                        fun flushDeltas(force: Boolean) {
                            val now = System.nanoTime() / 1_000_000L
                            if (!force && (now - lastUiFlushMs) < 65L &&
                                pendingContentSb.length < 32 && pendingReasoningSb.length < 48
                            ) {
                                return
                            }
                            if (pendingReasoningSb.isNotEmpty()) {
                                val r = pendingReasoningSb.toString()
                                pendingReasoningSb.setLength(0)
                                onReasoningDelta(r)
                            }
                            if (pendingContentSb.isNotEmpty()) {
                                val c = pendingContentSb.toString()
                                pendingContentSb.setLength(0)
                                onContentDelta(c)
                            }
                            lastUiFlushMs = now
                        }
                        val allCitations = tavilyCitations.toMutableList()
                        var lastToolCallsJson: String? = null
                        var lastUsage = DeepSeekAndAsrClient.ClassroomUsageStats()
                        val source = body.source()
                        while (!source.exhausted()) {
                            coroutineContext.ensureActive()
                            val line = source.readUtf8Line() ?: break
                            val chunk = parseClassroomSseLine(line) ?: continue
                            if (chunk.isDone) break
                            chunk.statusHint?.let { onStatusUpdate(it) }
                            if (chunk.citations.isNotEmpty()) {
                                chunk.citations.forEach { c ->
                                    if (allCitations.none { it.url == c.url }) allCitations.add(c)
                                }
                            }
                            if (!chunk.serverToolCallsJson.isNullOrBlank()) {
                                lastToolCallsJson = chunk.serverToolCallsJson
                            }
                            chunk.usage?.let { lastUsage = it }
                            if (chunk.reasoningDelta.isNotEmpty()) {
                                reasoningSb.append(chunk.reasoningDelta)
                                pendingReasoningSb.append(chunk.reasoningDelta)
                            }
                            if (chunk.contentDelta.isNotEmpty()) {
                                fullSb.append(chunk.contentDelta)
                                pendingContentSb.append(chunk.contentDelta)
                            }
                            flushDeltas(force = false)
                        }
                        flushDeltas(force = true)
                        return r.code to DeepSeekAndAsrClient.ClassroomStreamResult(
                            fullAnswer = fullSb.toString().trim(),
                            citations = allCitations,
                            serverToolCallsJson = lastToolCallsJson,
                            fullReasoning = reasoningSb.toString().trim(),
                            usage = lastUsage
                        )
                    }
                } finally {
                    cancelHandle?.dispose()
                }
            }

            val (_, firstRes) = try {
                executeAttempt(
                    allowExt = useExtensionsFirst,
                    allowWebExt = useExtensionsFirst && allowNativeDeepSeekSearch,
                    includeUsage = !isDeepRelay
                )
            } catch (timeout: java.net.SocketTimeoutException) {
                onStatusUpdate(
                    if (isDeepRelay) "流式首包超时，已自动切换非流式直连…"
                    else "首包连接超时，正在新建连接快速重试…"
                )
                executeAttempt(
                    allowExt = useExtensionsFirst,
                    allowWebExt = useExtensionsFirst && allowNativeDeepSeekSearch,
                    includeUsage = false,
                    forceFreshConnection = true,
                    streamMode = !isDeepRelay
                )
            }
            if (firstRes != null) return@runCatchingCancellable firstRes

            if (useExtensionsFirst && enableThinking && allowNativeDeepSeekSearch) {
                onStatusUpdate("接口未开启联网搜索工具，已切换「保留深度思考」模式…")
                val (_, thinkingOnlyRes) = executeAttempt(allowExt = true, allowWebExt = false, includeUsage = true)
                if (thinkingOnlyRes != null) return@runCatchingCancellable thinkingOnlyRes
            }

            if (allowNativeQwenSearch) {
                // 优先保留联网参数，先去掉可能不被部分千问型号（如 qwen-long/qwen-max）支持的 enable_thinking
                val (_, qwenSearchNoThinkRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = true,
                    allowQwenThinking = false,
                    allowQwenSearch = true,
                    allowQwenSearchOptions = true
                )
                if (qwenSearchNoThinkRes != null) return@runCatchingCancellable qwenSearchNoThinkRes

                // 兼容仅支持 enable_search=true、不支持 search_options（forced_search/enable_source）的千问型号
                val (_, qwenBasicSearchRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = true,
                    allowQwenThinking = isDashScopeOrQwen && !isDeepRelay && enableThinking,
                    allowQwenSearch = true,
                    allowQwenSearchOptions = false
                )
                if (qwenBasicSearchRes != null) return@runCatchingCancellable qwenBasicSearchRes

                if (enableThinking) {
                    val (_, qwenBasicSearchNoThinkRes) = executeAttempt(
                        allowExt = false,
                        allowWebExt = false,
                        includeUsage = true,
                        allowQwenThinking = false,
                        allowQwenSearch = true,
                        allowQwenSearchOptions = false
                    )
                    if (qwenBasicSearchNoThinkRes != null) return@runCatchingCancellable qwenBasicSearchNoThinkRes
                }

                onStatusUpdate("当前千问模型未开启原生联网参数，已切换直答…")
                val (_, qwenNoSearchRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = true,
                    allowQwenThinking = false,
                    allowQwenSearch = false,
                    allowQwenSearchOptions = false
                )
                if (qwenNoSearchRes != null) return@runCatchingCancellable qwenNoSearchRes
            }

            if (useExtensionsFirst) {
                onStatusUpdate("当前接口未开启思考/联网扩展参数，已切换标准直答…")
                val (_, stdRes) = executeAttempt(allowExt = false, allowWebExt = false, includeUsage = true)
                if (stdRes != null) return@runCatchingCancellable stdRes
            }

            if (isDeepRelay) {
                val (_, relayNoUsageRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = false,
                    allowReasoningEffort = true
                )
                if (relayNoUsageRes != null) return@runCatchingCancellable relayNoUsageRes
            }

            val (retryCode, minimalRes) = executeAttempt(
                allowExt = false,
                allowWebExt = false,
                includeUsage = false,
                allowReasoningEffort = false,
                allowQwenThinking = false,
                allowQwenSearch = false
            )
            minimalRes ?: error("HTTP $retryCode: 接口不支持流式请求参数")
        }
    }

    fun buildManualCutQuestionPrompt(
        courseName: String,
        keywords: String,
        priorLectureContext: String,
        slideContext: String,
        latestSpeechSegment: String,
        maxOptions: Int = 4
    ): Pair<String, String> = AiPromptCatalog.buildManualCutQuestionPrompt(
        courseName = courseName,
        keywords = keywords,
        priorLectureContext = priorLectureContext,
        slideContext = slideContext,
        latestSpeechSegment = latestSpeechSegment,
        maxOptions = maxOptions
    )

    fun parseManualCutQuestionsResponse(
        rawContent: String,
        fallbackUtterance: String,
        maxOptions: Int = 4
    ): DeepSeekAndAsrClient.ManualCutQuestionExtractionResult = AiPromptCatalog.parseManualCutQuestionsResponse(
        rawContent = rawContent,
        fallbackUtterance = fallbackUtterance,
        maxOptions = maxOptions
    )

    suspend fun extractManualCutQuestionsWithContext(
        courseName: String,
        keywords: String,
        priorLectureContext: String,
        slideContext: String,
        latestSpeechSegment: String,
        settings: AppSettings,
        maxOptions: Int = 4
    ): Result<DeepSeekAndAsrClient.ManualCutQuestionExtractionResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val apiKey = settings.deepseekApiKey.trim()
            if (apiKey.isBlank()) error("请先在「设置 → 总结大模型 API」填写 API Key")
            val base = settings.deepseekBaseUrl.trim().trimEnd('/')
            if (base.isBlank()) error("请先在设置页填写请求地址（Base URL）")

            val model = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
            val (sysPrompt, userPrompt) = buildManualCutQuestionPrompt(
                courseName = courseName,
                keywords = keywords,
                priorLectureContext = priorLectureContext,
                slideContext = slideContext,
                latestSpeechSegment = latestSpeechSegment,
                maxOptions = maxOptions
            )
            val isDeepRelay = isDeepRelayEndpoint(base)
            val isDeepSeekFamily = !isDeepRelay && (base.contains("deepseek.com", ignoreCase = true) ||
                model.contains("deepseek", ignoreCase = true))

            suspend fun executeAttempt(
                includeThinkingDisable: Boolean,
                includeReasoningEffortDisable: Boolean = isDeepRelay
            ): Pair<Int, DeepSeekAndAsrClient.ManualCutQuestionExtractionResult?> {
                val payload = JSONObject().apply {
                    put("model", model)
                    put("temperature", 0.1)
                    put("max_tokens", 600)
                    if (includeReasoningEffortDisable) {
                        put("reasoning_effort", resolveDeepRelayReasoningEffort(model, enableThinking = false))
                    } else if (includeThinkingDisable) {
                        put("thinking", JSONObject().apply { put("type", "disabled") })
                    }
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply { put("role", "system"); put("content", sysPrompt) })
                        put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
                    })
                }
                val req = Request.Builder()
                    .url("$base/chat/completions")
                    .addHeader("Authorization", "Bearer $apiKey")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                val call = AiHttpSupport.client.newCall(req)
                val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                    if (cause is CancellationException) call.cancel()
                }
                try {
                    call.execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            if ((includeThinkingDisable || includeReasoningEffortDisable) &&
                                (resp.code == 400 || resp.code == 422)
                            ) {
                                return resp.code to null
                            }
                            error("HTTP ${resp.code}: ${raw.take(200)}")
                        }
                        val content = JSONObject(raw)
                            .getJSONArray("choices")
                            .getJSONObject(0)
                            .getJSONObject("message")
                            .optNonNullString("content")
                        return resp.code to parseManualCutQuestionsResponse(
                            rawContent = content,
                            fallbackUtterance = latestSpeechSegment,
                            maxOptions = maxOptions
                        )
                    }
                } finally {
                    cancelHandle?.dispose()
                }
            }

            val first = executeAttempt(
                includeThinkingDisable = isDeepSeekFamily,
                includeReasoningEffortDisable = isDeepRelay
            )
            if (first.second != null) return@runCatchingCancellable first.second!!
            val fallback = executeAttempt(includeThinkingDisable = false, includeReasoningEffortDisable = false)
            fallback.second ?: error("问题识别模型请求失败（HTTP ${fallback.first}）")
        }
    }
}
