package com.kejipad.app.ai

import kotlinx.coroutines.ensureActive
import com.kejipad.app.model.isAutomatic
import com.kejipad.app.model.splitAffairs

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
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext
import com.kejipad.app.storage.BreakAudioRange
import com.kejipad.app.storage.SCHEDULED_BREAK_CUE
import kotlin.math.abs

/**
 * 随堂问答流式请求、课后总结、课表解析及「截断识问」大模型客户端。
 */
internal object ClassroomAskClient {

    fun countEffectiveTranscriptChars(transcriptText: String): Int {
        return transcriptText
            .replace(SCHEDULED_BREAK_CUE, "")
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
        val selectedBookmarks = bookmarks.filterNot { it.isAutomatic() }.sortedBy { it.timeSec }.take(15)
        return if (selectedBookmarks.isEmpty()) {
            "无特别标记锚点"
        } else {
            selectedBookmarks.joinToString("\n") {
                "- [${formatSec(it.timeSec)}] ${it.label}"
            }
        }
    }

    suspend fun ensureSlideAttachmentsAnalyzed(
        attachments: List<SlideAttachment>,
        courseName: String,
        keywords: String,
        transcriptSegments: List<TranscriptSegment>,
        referenceDayMillis: Long?,
        settings: AppSettings
    ): List<SlideAttachment> {
        if (attachments.isEmpty()) return attachments
        if (settings.deepseekApiKey.isBlank() && settings.visionApiKey.isBlank()) return attachments
        var changed = false
        val enriched = attachments.map { att ->
            if (att.visionAnalysis.isNotBlank()) return@map att
            val imgFile = att.imagePath.trim().takeIf { it.isNotBlank() }?.let(::File)
                ?.takeIf { it.exists() && it.length() > 0L } ?: return@map att
            val nearby = transcriptSegments
                .filter { abs(it.timeSec - att.timeSec) <= 60 }
                .sortedBy { it.timeSec }
                .joinToString("\n") { "[${formatSec(it.timeSec)}] ${it.text.trim()}" }
            val vr = SlideVisionClient.analyzeSlideImageWithVision(
                imageFile = imgFile,
                courseName = courseName,
                keywords = keywords,
                surroundingTranscript = nearby,
                referenceDayMillis = referenceDayMillis,
                needWatermarkTime = att.wallTakenMillis <= 0L,
                settings = settings
            ).getOrNull() ?: return@map att
            changed = true
            val isGenericCaption = att.caption.isBlank() ||
                att.caption.startsWith("课堂课件图") ||
                att.caption.startsWith("课堂提问图") ||
                att.caption.startsWith("课件/板书")
            att.copy(
                caption = if (isGenericCaption && vr.captionSuggestion.isNotBlank()) vr.captionSuggestion else att.caption,
                visionAnalysis = vr.markdown,
                wallTakenMillis = if (att.wallTakenMillis <= 0L && vr.watermarkWallMillis != null) vr.watermarkWallMillis else att.wallTakenMillis,
                timeSourceTag = if (att.wallTakenMillis <= 0L && vr.watermarkWallMillis != null) "相机水印" else att.timeSourceTag
            )
        }
        return if (changed) enriched else attachments
    }

    fun formatSlidesOcrBlock(attachments: List<SlideAttachment>, maxChars: Int = 18_000): String {
        val valid = attachments.filter { it.visionAnalysis.isNotBlank() || it.imagePath.isNotBlank() }
        if (valid.isEmpty()) return ""
        val sb = StringBuilder()
        valid.forEachIndexed { idx, att ->
            if (sb.length >= maxChars) return@forEachIndexed
            val title = att.caption.ifBlank { "课件板书 ${idx + 1}" }
            val sourceTag = att.timeSourceTag.ifBlank { "课堂图片" }
            val body = att.visionAnalysis.trim()
                .ifBlank { "（暂未生成视觉文本缓存，请结合相邻 [${formatSec(att.timeSec)}] 讲解内容判断图片落点）" }
                .take(2800)
            sb.append("[${formatSec(att.timeSec)}] $title（图片ID:${att.id} · 来源:$sourceTag）\n$body\n\n")
        }
        return sb.toString().trim().take(maxChars)
    }

    internal fun buildSummaryRequestPayload(
        model: String,
        sysPrompt: String,
        userContent: String,
        baseUrl: String,
        temperature: Double,
        includeMaxTokens: Boolean = true,
        includeQwenDisableThinking: Boolean = true
    ): JSONObject {
        val cleanModel = model.trim().ifBlank { "deepseek-flash" }
        val lowerModel = cleanModel.lowercase(Locale.US)
        val isDashScope = baseUrl.contains("dashscope.aliyuncs.com", ignoreCase = true)
        val isLegacyQwenNoThinkParam = lowerModel.contains("qwen-long") ||
            lowerModel.contains("qwen-turbo") ||
            lowerModel == "qwen-plus" ||
            lowerModel == "qwen-max"
        return JSONObject().apply {
            put("model", cleanModel)
            put("temperature", temperature)
            if (includeMaxTokens) {
                put("max_tokens", 8192)
            }
            if (isDeepRelayEndpoint(baseUrl)) {
                put("reasoning_effort", resolveDeepRelayReasoningEffort(cleanModel, enableThinking = false))
            } else if (includeQwenDisableThinking && isDashScope && !isLegacyQwenNoThinkParam) {
                put("enable_thinking", false)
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
        val url = "${settings.deepseekBaseUrl.trimEnd('/')}/chat/completions"

        fun perform(includeMaxTokens: Boolean, includeQwenDisableThinking: Boolean): Pair<Int, String> {
            val payload = buildSummaryRequestPayload(
                model = settings.deepseekModel,
                sysPrompt = sysPrompt,
                userContent = userContent,
                baseUrl = settings.deepseekBaseUrl,
                temperature = temperature,
                includeMaxTokens = includeMaxTokens,
                includeQwenDisableThinking = includeQwenDisableThinking
            )
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            return AiHttpSupport.client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        var (code, raw) = perform(includeMaxTokens = true, includeQwenDisableThinking = true)
        if (code == 400 || code == 422) {
            val noThinkFallback = perform(includeMaxTokens = true, includeQwenDisableThinking = false)
            code = noThinkFallback.first
            raw = noThinkFallback.second
        }
        if (code == 400 || code == 422) {
            val minimalFallback = perform(includeMaxTokens = false, includeQwenDisableThinking = false)
            code = minimalFallback.first
            raw = minimalFallback.second
        }
        if (code !in 200..299) {
            error("LLM HTTP $code: ${raw.take(240)}")
        }
        val choices = JSONObject(raw).optJSONArray("choices")
            ?: error("模型返回格式缺少 choices")
        check(choices.getJSONObject(0).optString("finish_reason") != "length") { "模型输出不完整" }
        val rawText = choices.getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
        return AiPromptCatalog.validateSummaryModelOutput(rawText).getOrThrow()
    }

    suspend fun summarizeWithDeepSeek(
        courseName: String,
        keywords: String,
        transcriptText: String,
        bookmarks: List<BookmarkAnchor>,
        settings: AppSettings,
        ocrNotesBlock: String = "",
        savedQaBlock: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            if (countEffectiveTranscriptChars(transcriptText) < 12) {
                error("有效转写过短，已保留原文")
            }
            val anchorsBlock = formatAnchorsBlock(bookmarks)
            val (sysPrompt, userContent) = AiPromptCatalog.buildLectureSummaryPrompts(
                courseName = courseName,
                keywords = keywords,
                anchorsBlock = anchorsBlock,
                transcriptText = transcriptText,
                settings = settings,
                ocrNotesBlock = ocrNotesBlock,
                savedQaBlock = savedQaBlock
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
        ocrNotesBlock: String = "",
        savedQaBlock: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            if (countEffectiveTranscriptChars(transcriptText) < 12) {
                error("有效转写过短，已保留原文")
            }
            val anchorsBlock = formatAnchorsBlock(bookmarks)
            val (sysPrompt, userContent) = AiPromptCatalog.buildLectureRecordPrompts(
                courseName = courseName,
                keywords = keywords,
                anchorsBlock = anchorsBlock,
                transcriptText = transcriptText,
                settings = settings,
                ocrNotesBlock = ocrNotesBlock,
                savedQaBlock = savedQaBlock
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
        savedQaBlock: String = "",
        onRecordDone: (suspend (Result<String>) -> Unit)? = null,
        checkpoint: java.io.File? = null,
        progress: suspend (String) -> Unit = {},
        onlyRecord: Boolean = false, onlySummary: Boolean = false,
        nominateAcademicTaskEvidence: Boolean = false
    ): DeepSeekAndAsrClient.DualLectureOutput = withContext(Dispatchers.IO) {
        if (countEffectiveTranscriptChars(transcriptText) < 12) {
            val skipped = Result.failure<String>(IllegalArgumentException("有效转写过短，已保留原文"))
            return@withContext DeepSeekAndAsrClient.DualLectureOutput(skipped, skipped)
        }
        val parts = lectureParts(transcriptText)
        val cache = checkpoint?.let { LectureParts(it) }
        val anchors = formatAnchorsBlock(bookmarks)
        val records = mutableListOf<String>()
        suspend fun generate(record: Boolean): Result<String> = runCatchingCancellable {
            val output = mutableListOf<String>()
            for ((i,part) in parts.withIndex()) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val phase = if (record) "课堂记录" else "课程讲义"
                progress("生成$phase · 第 ${i+1}/${parts.size} 段")
                val dual = AiPromptCatalog.buildSharedDualLecturePrompts(
                    courseName, keywords, anchors, part, settings,
                    ocrNotesBlock = ocrNotesBlock, savedQaBlock = savedQaBlock)
                val system = dual.sharedSystemPrompt + if (parts.size == 1) "" else
                    "\n这是连续课堂的第 ${i+1}/${parts.size} 段。仅整理本段内容，课件与问答仅用于印证相关内容，保留原始时间，不重复全课导言。"
                val user = if (record) dual.recordUserPrompt + (if (nominateAcademicTaskEvidence) academicEvidenceInstruction else "")
                else records.getOrNull(i)?.let {
                    AiPromptCatalog.attachRecordAnchorToSummaryUserPrompt(dual.summaryUserPrompt, splitAffairs(it).first)
                } ?: dual.summaryUserPrompt
                fun request() = executeSingleTurnSummaryCall(system,user,settings,if (record) 0.25 else 0.22)
                val text = cache?.loadOrGenerate(system,user,settings.deepseekModel + settings.deepseekBaseUrl,generate = ::request) ?: request()
                if (record) records.add(text)
                output.add(text)
            }
            assembleLecture(output)
        }
        val record = if (onlySummary) Result.success("") else generate(true)
        onRecordDone?.invoke(record)
        val summary = if (onlyRecord) Result.success("") else if (record.isFailure && parts.size > 1) Result.failure<String>(record.exceptionOrNull()!!) else generate(false)
        DeepSeekAndAsrClient.DualLectureOutput(summary,record)
    }

    private const val academicEvidenceInstruction = """
【本机课表待办证据】仅当老师确实宣布作业提交日期、考试日期、考试报名日期，或明确改期/取消时，在相应作业/考核事实下、事务块内独立一行输出 <!-- SCHEDULE_EVIDENCE: 逐字稿的一整个原句 -->。只复制当前段原逐字稿的完整句（不要摘取半句，不要改字、数字或相对日期，不要带时间戳），须在同句包含事项名称、指令与日期；取消可无日期。旧安排与明确改期/取消分别引用，按原顺序。学生提问/闲聊、课件/AI补充、假设例子、备考范围、无明确日期的普通事务不能标注；拿不准说话身份或无法逐字复制时省略。不要添加新的事务。"""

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
        return clean.length >= 2
    }

    fun formatTranscriptCompactForLlm(
        segments: List<TranscriptSegment>,
        maxChars: Int = Int.MAX_VALUE,
        breakRanges: List<BreakAudioRange> = emptyList()
    ): String {
        if (segments.isEmpty()) return ""
        val sb = StringBuilder()
        var lastBucketMinute = -1
        var lastBreakCue = false
        for (seg in segments) {
            val clean = seg.text.trim()
            if (clean.isBlank()) continue
            val minute = seg.timeSec / 60
            val inBreak = breakRanges.any { seg.timeSec in it }
            val piece = if (minute != lastBucketMinute || inBreak != lastBreakCue) {
                lastBucketMinute = minute
                lastBreakCue = inBreak
                val cue = if (inBreak) "$SCHEDULED_BREAK_CUE " else ""
                if (sb.isEmpty()) "[${formatSec(seg.timeSec)}] $cue$clean"
                else "\n[${formatSec(seg.timeSec)}] $cue$clean"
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
        allowQwenExtendedSearchOptions: Boolean = allowQwenSearchOptions,
        allowQwenToolUsage: Boolean = allowQwenSearchControl,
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
            } else if (allowQwenThinkingControl || allowQwenSearchControl) {
                if (allowQwenThinkingControl) {
                    put("enable_thinking", enableThinking)
                }
                if (allowQwenSearchControl && enableWebSearch) {
                    put("enable_search", true)
                    if (allowQwenToolUsage) {
                        put("include_tool_usage", true)
                    }
                    if (allowQwenSearchOptions) {
                        put("search_options", JSONObject().apply {
                            put("enable_source", true)
                            put("forced_search", true)
                            if (allowQwenExtendedSearchOptions) {
                                put("enable_citation", true)
                                put("search_strategy", "turbo")
                            }
                        })
                    }
                }
            }
            if (!useReasoningEffort && !allowQwenSearchControl && enableWebSearch && allowWebSearchExtension) {
                put("tools", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "deepseek_web_search")
                    })
                })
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
            root.optJSONObject("output")?.optJSONObject("search_info")?.optJSONArray("search_results"),
            delta?.optJSONObject("search_info")?.optJSONArray("search_results"),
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

        val isSearching = toolEvent?.optNonNullString("type")?.equals("call_started", ignoreCase = true) == true
        val hasToolEventSignal = toolEvent != null
        val usageObj = root.optJSONObject("usage")
            ?: root.optJSONObject("output")?.optJSONObject("usage")
        val usageWebSearchCount = extractUsageWebSearchCount(usageObj)
        val deltaToolCalls = delta?.optJSONArray("tool_calls") ?: choice?.optJSONObject("message")?.optJSONArray("tool_calls")
        val hasWebToolCall = if (deltaToolCalls != null) {
            (0 until deltaToolCalls.length()).any { idx ->
                val tc = deltaToolCalls.optJSONObject(idx) ?: return@any false
                val t = tc.optNonNullString("type").lowercase(Locale.US)
                val fn = tc.optJSONObject("function")?.optNonNullString("name")?.lowercase(Locale.US).orEmpty()
                t.contains("search") || t.contains("web") || fn.contains("search") || fn.contains("web")
            }
        } else false

        val usage = parseUsageFromJson(root)
        val hasNativeSignal = hasToolEventSignal ||
            citations.isNotEmpty() ||
            (serverToolCallsArr != null && serverToolCallsArr.length() > 0) ||
            usageWebSearchCount > 0 ||
            hasWebToolCall
        return DeepSeekAndAsrClient.ClassroomSseChunk(
            contentDelta = contentDelta,
            reasoningDelta = reasoningDelta,
            statusHint = statusHint,
            citations = citations,
            serverToolCallsJson = serverToolCallsArr?.toString(),
            usage = usage,
            isDone = false,
            hasNativeSearchSignal = hasNativeSignal,
            isSearchingSignal = isSearching,
            answerModelId = root.responseAnswerModelId()
        )
    }

    private fun extractNormalizedHost(baseUrl: String): String {
        val raw = baseUrl.trim()
        if (raw.isBlank()) return ""
        return runCatching {
            val normalized = if (raw.contains("://")) raw else "https://$raw"
            java.net.URI(normalized).host.orEmpty().lowercase(Locale.US)
        }.getOrDefault("")
    }

    internal fun isOfficialDeepSeekEndpoint(baseUrl: String): Boolean {
        val host = extractNormalizedHost(baseUrl)
        return host == "deepseek.com" || host.endsWith(".deepseek.com")
    }

    internal fun extractUsageWebSearchCount(usageObj: JSONObject?): Int {
        if (usageObj == null) return 0
        val pluginCount = usageObj.optJSONObject("plugins")
            ?.optJSONObject("search")
            ?.optInt("search_count", 0) ?: 0
        if (pluginCount > 0) return pluginCount

        val directCount = usageObj.optInt("web_search_requests", 0)
        if (directCount > 0) return directCount

        val xToolsObj = usageObj.optJSONObject("x_tools")
        if (xToolsObj != null) {
            var total = 0
            val keys = xToolsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!key.contains("search", ignoreCase = true)) continue
                val entry = xToolsObj.optJSONObject(key)
                if (entry != null) {
                    val c = maxOf(
                        entry.optInt("count", 0),
                        entry.optInt("search_count", 0),
                        entry.optInt("calls", 0)
                    )
                    if (c > 0) total += c
                } else {
                    val scalar = xToolsObj.optInt(key, 0)
                    if (scalar > 0) total += scalar
                }
            }
            if (total > 0) return total
        }

        val xToolsArr = usageObj.optJSONArray("x_tools")
        if (xToolsArr != null) {
            var total = 0
            for (i in 0 until xToolsArr.length()) {
                val item = xToolsArr.optJSONObject(i) ?: continue
                val name = (item.optNonNullString("type") + " " +
                    item.optNonNullString("name") + " " +
                    item.optNonNullString("tool")).lowercase(Locale.US)
                if (!name.contains("search")) continue
                val c = maxOf(
                    item.optInt("count", 0),
                    item.optInt("search_count", 0),
                    item.optInt("calls", 0)
                )
                if (c > 0) total += c
            }
            if (total > 0) return total
        }
        return 0
    }

    internal fun isDashScopeEndpoint(baseUrl: String): Boolean {
        val host = extractNormalizedHost(baseUrl)
        return host == "dashscope.aliyuncs.com" ||
            host == "dashscope-intl.aliyuncs.com" ||
            host == "maas.aliyuncs.com" ||
            host.endsWith(".dashscope.aliyuncs.com") ||
            host.endsWith(".dashscope-intl.aliyuncs.com") ||
            host.endsWith(".maas.aliyuncs.com") ||
            (host.contains("dashscope") && host.endsWith(".aliyuncs.com"))
    }

    fun resolveClassroomWebSearchMode(
        baseUrl: String,
        model: String,
        tavilyApiKey: String,
        enableWebSearch: Boolean,
        preferTavilyWhenConfigured: Boolean = false
    ): DeepSeekAndAsrClient.ClassroomWebSearchMode {
        if (!enableWebSearch) return DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE
        if (preferTavilyWhenConfigured && tavilyApiKey.trim().isNotBlank()) {
            return DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY
        }
        val base = baseUrl.trim()
        if (isOfficialDeepSeekEndpoint(base)) {
            return DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_DEEPSEEK
        }
        if (isDashScopeEndpoint(base) && model.trim().contains("qwen", ignoreCase = true)) {
            return DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN
        }
        if (tavilyApiKey.trim().isNotBlank()) {
            return DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY
        }
        return DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE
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
        onWebSearchState: (DeepSeekAndAsrClient.ClassroomWebSearchState) -> Unit = {},
        onResetStream: () -> Unit = {},
        onReasoningDelta: (String) -> Unit = {},
        onContentDelta: (String) -> Unit = {},
        webSearchQuery: String = "",
        httpClientFactory: (Boolean) -> okhttp3.OkHttpClient = { thinking -> AiHttpSupport.streamingClient(thinking) },
        tavilyFetcher: suspend (String, String, Int) -> Result<List<DeepSeekAndAsrClient.TavilySearchHit>> = { q, k, n ->
            TavilySearchClient.fetchTavilySearchHits(q, k, n)
        },
        onAnswerModel: (String) -> Unit = {}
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
            val isOfficialDeepSeek = isOfficialDeepSeekEndpoint(base)
            val isDeepRelay = isDeepRelayEndpoint(base)
            val isDashScopeOrQwen = isDashScopeEndpoint(base)
            val rawSearchMode = resolveClassroomWebSearchMode(
                baseUrl = base,
                model = model,
                tavilyApiKey = tavilyKey,
                enableWebSearch = enableWebSearch,
                preferTavilyWhenConfigured = settings.preferTavilyWhenConfigured
            )
            // 统一联网开关语义：所有服务商在允许联网时均走一致的搜索意图判断
            val needWebSearchNow = enableWebSearch && shouldTriggerWebSearch(
                question = webSearchQuery.trim().ifBlank { baseUserPrompt },
                hasImage = false
            )
            var webSearchMode = resolveClassroomWebSearchMode(
                baseUrl = base,
                model = model,
                tavilyApiKey = tavilyKey,
                enableWebSearch = needWebSearchNow,
                preferTavilyWhenConfigured = settings.preferTavilyWhenConfigured
            )

            var webSearchNotice: String? = null
            var tavilyAttempted = false
            var tavilyFailedReason: String? = null

            if (!enableWebSearch) {
                onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.DISABLED)
            }

            suspend fun runTavilyFallback(reasonPrefix: String = ""): Boolean {
                if (tavilyKey.isBlank() || tavilyAttempted) return false
                tavilyAttempted = true
                val rawSearchCandidate = webSearchQuery.trim().ifBlank {
                    if (compactFloatingMode) "" else baseUserPrompt
                }
                val searchQuery = TavilySearchClient.buildTavilySearchQuery(rawSearchCandidate, courseName)
                if (searchQuery.isBlank()) {
                    tavilyFailedReason = "未提取到有效联网检索词"
                    onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED)
                    return false
                }
                onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.SEARCHING)
                onStatusUpdate("${reasonPrefix}正在通过 Tavily 联网检索最新资料…")
                var success = false
                tavilyFetcher(searchQuery, tavilyKey, 5).fold(
                    onSuccess = { hits ->
                        if (hits.isNotEmpty()) {
                            tavilyCitations = hits.map {
                                InClassWebCitation(title = it.title.ifBlank { it.url }.take(64), url = it.url)
                            }
                            effectiveUserPrompt = TavilySearchClient.appendTavilyContextToUserPrompt(baseUserPrompt, hits)
                            onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY)
                            onStatusUpdate("已获取 ${hits.size} 条 Tavily 网页参考，正在整理作答…")
                            success = true
                        } else {
                            tavilyFailedReason = "Tavily 未检出相关网页"
                            webSearchNotice = tavilyFailedReason
                            onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED)
                            onStatusUpdate("Tavily 未检出相关网页，按纯模型作答…")
                        }
                    },
                    onFailure = { err ->
                        val msg = err.message?.take(28).orEmpty()
                        tavilyFailedReason = "Tavily 检索失败（$msg）"
                        webSearchNotice = tavilyFailedReason
                        onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED)
                        onStatusUpdate("Tavily 检索暂不可用（$msg），按纯模型作答…")
                    }
                )
                return success
            }

            if (enableWebSearch && !needWebSearchNow) {
                webSearchNotice = "本题无需联网"
                onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED)
                onStatusUpdate("本题无需联网，已直连模型快速作答…")
            } else if (webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.TAVILY) {
                val tavilyOk = runTavilyFallback()
                if (!tavilyOk && !settings.preferTavilyWhenConfigured) {
                    // 当非原生端点 Tavily 不可用时，保留错误状态，不误报联网成功
                    webSearchMode = DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE
                } else if (!tavilyOk && settings.preferTavilyWhenConfigured) {
                    val nativeFallback = resolveClassroomWebSearchMode(
                        baseUrl = base,
                        model = model,
                        tavilyApiKey = "",
                        enableWebSearch = true,
                        preferTavilyWhenConfigured = false
                    )
                    if (nativeFallback != DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE) {
                        webSearchMode = nativeFallback
                        webSearchNotice = null
                        onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.ALLOWED)
                        onStatusUpdate("Tavily 暂不可用，已切换模型原生联网…")
                    } else {
                        webSearchMode = DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE
                    }
                }
            } else if (enableWebSearch && webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE && isDeepRelay) {
                webSearchNotice = "DeepRelay 无原生联网且未配 Tavily Key"
                onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED)
                onStatusUpdate("未配置 Tavily 搜索 Key（DeepRelay 当前未接服务端联网），按纯模型作答…")
            } else if (enableWebSearch && needWebSearchNow && webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NONE) {
                webSearchNotice = "当前接口无原生联网且未配 Tavily Key"
                onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED)
                onStatusUpdate("当前接口未识别为官方联网端点且未配置 Tavily Key，按纯模型作答…")
            }

            val allowNativeDeepSeekSearch = webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_DEEPSEEK
            val allowNativeQwenSearch = webSearchMode == DeepSeekAndAsrClient.ClassroomWebSearchMode.NATIVE_QWEN
            val useExtensionsFirst = isOfficialDeepSeek ||
                (!isDeepRelay && allowNativeDeepSeekSearch)

            suspend fun executeAttempt(
                allowExt: Boolean,
                allowWebExt: Boolean = allowExt && allowNativeDeepSeekSearch,
                includeUsage: Boolean = true,
                allowReasoningEffort: Boolean = isDeepRelay,
                allowQwenThinking: Boolean = isDashScopeOrQwen && !allowReasoningEffort && !allowExt,
                allowQwenSearch: Boolean = allowNativeQwenSearch && !allowReasoningEffort && !allowExt,
                allowQwenSearchOptions: Boolean = allowQwenSearch,
                allowQwenExtendedSearchOptions: Boolean = allowQwenSearchOptions,
                allowQwenToolUsage: Boolean = allowQwenSearch && includeUsage,
                forceFreshConnection: Boolean = false,
                streamMode: Boolean = true
            ): Pair<Int, DeepSeekAndAsrClient.ClassroomStreamResult?> {
                val usedNativeSearchThisAttempt = allowWebExt || allowQwenSearch
                if (usedNativeSearchThisAttempt && tavilyCitations.isEmpty()) {
                    onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.ALLOWED)
                    onStatusUpdate("已允许原生联网，正在连接模型…")
                }
                val payload = buildClassroomChatPayload(
                    model = model,
                    systemPrompt = effectiveSystemPrompt,
                    history = history,
                    currentUserPrompt = effectiveUserPrompt,
                    enableWebSearch = allowWebExt || allowQwenSearch,
                    enableThinking = enableThinking,
                    allowDeepSeekExtensions = allowExt,
                    allowWebSearchExtension = allowWebExt,
                    includeStreamUsage = includeUsage,
                    useReasoningEffort = allowReasoningEffort,
                    allowQwenThinkingControl = allowQwenThinking,
                    allowQwenSearchControl = allowQwenSearch,
                    allowQwenSearchOptions = allowQwenSearchOptions,
                    allowQwenExtendedSearchOptions = allowQwenExtendedSearchOptions,
                    allowQwenToolUsage = allowQwenToolUsage,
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

                val streamClient = httpClientFactory(enableThinking)
                val call = streamClient.newCall(req)
                var answerModelId = model
                onAnswerModel(answerModelId)
                fun acceptModel(reported: String?) {
                    if (reported != null && reported != answerModelId) {
                        answerModelId = reported
                        onAnswerModel(reported)
                    }
                }
                val reqStartMs = System.nanoTime() / 1_000_000L
                runCatching {
                    android.util.Log.i(
                        "ClassroomAsk",
                        "START model=$model webMode=$webSearchMode enableWeb=$enableWebSearch tavilyHits=${tavilyCitations.size} stream=$streamMode usage=$includeUsage"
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
                            if ((allowExt || allowReasoningEffort || includeUsage || allowQwenThinking || allowQwenSearch || allowQwenSearchOptions || allowQwenToolUsage) && (r.code == 400 || r.code == 422)) {
                                return r.code to null
                            }
                            error("HTTP ${r.code}: ${errBody.take(220)}")
                        }

                        val body = r.body ?: error("模型返回空响应体")
                        val contentType = r.header("Content-Type").orEmpty().lowercase(Locale.US)
                        if (!streamMode || !contentType.contains("event-stream")) {
                            val raw = body.string()
                            val rootObj = JSONObject(raw)
                            acceptModel(rootObj.responseAnswerModelId())
                            val choiceObj = rootObj.optJSONArray("choices")?.optJSONObject(0)
                            val msgObj = choiceObj?.optJSONObject("message")
                            val reasoning = msgObj?.optNonNullString("reasoning_content")?.trim().orEmpty()
                            val msg = msgObj?.optNonNullString("content")?.trim().orEmpty()
                            val usageStats = parseUsageFromJson(rootObj) ?: DeepSeekAndAsrClient.ClassroomUsageStats()
                            val nonStreamCitations = tavilyCitations.toMutableList()
                            fun collectNonStream(obj: JSONObject?) {
                                if (obj == null) return
                                val cUrl = obj.optNonNullString("url").ifBlank { obj.optNonNullString("link") }.trim()
                                val cTitle = obj.optNonNullString("title").ifBlank { obj.optNonNullString("name") }.ifBlank { cUrl }.trim()
                                if (cUrl.startsWith("http", ignoreCase = true) && nonStreamCitations.none { it.url == cUrl }) {
                                    nonStreamCitations.add(InClassWebCitation(title = cTitle.take(64), url = cUrl))
                                }
                                obj.optJSONObject("url_citation")?.let { collectNonStream(it) }
                            }
                            listOf(
                                rootObj.optJSONArray("citations"),
                                choiceObj?.optJSONArray("annotations"),
                                msgObj?.optJSONArray("annotations"),
                                rootObj.optJSONObject("search_info")?.optJSONArray("search_results"),
                                rootObj.optJSONObject("output")?.optJSONObject("search_info")?.optJSONArray("search_results"),
                                choiceObj?.optJSONObject("search_info")?.optJSONArray("search_results"),
                                msgObj?.optJSONObject("search_info")?.optJSONArray("search_results")
                            ).forEach { arr ->
                                if (arr != null) {
                                    for (i in 0 until arr.length()) collectNonStream(arr.optJSONObject(i))
                                }
                            }
                            val nonStreamToolCalls = choiceObj?.optJSONArray("server_tool_calls")
                                ?: msgObj?.optJSONArray("server_tool_calls")
                                ?: rootObj.optJSONArray("server_tool_calls")
                            val nonStreamUsageSearchCount = extractUsageWebSearchCount(
                                rootObj.optJSONObject("usage") ?: rootObj.optJSONObject("output")?.optJSONObject("usage")
                            )
                            val nativeConfirmed = usedNativeSearchThisAttempt && (
                                (nonStreamCitations.size > tavilyCitations.size) ||
                                    (nonStreamToolCalls != null && nonStreamToolCalls.length() > 0) ||
                                    nonStreamUsageSearchCount > 0
                                )
                            val finalState = when {
                                tavilyCitations.isNotEmpty() -> DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY
                                nativeConfirmed -> DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE
                                !enableWebSearch -> DeepSeekAndAsrClient.ClassroomWebSearchState.DISABLED
                                !needWebSearchNow -> DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED
                                usedNativeSearchThisAttempt -> DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED
                                tavilyFailedReason != null -> DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED
                                else -> DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED
                            }
                            val finalActive = finalState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE ||
                                finalState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY
                            val finalNotice = if (finalActive) null else (webSearchNotice ?: "原生联网未实际触发")
                            onWebSearchState(finalState)
                            if (reasoning.isNotEmpty()) onReasoningDelta(reasoning)
                            if (msg.isNotEmpty()) onContentDelta(msg)
                            return r.code to DeepSeekAndAsrClient.ClassroomStreamResult(
                                fullAnswer = msg,
                                citations = nonStreamCitations,
                                serverToolCallsJson = nonStreamToolCalls?.toString(),
                                fullReasoning = reasoning,
                                usage = usageStats,
                                webSearchActive = finalActive,
                                webSearchState = finalState,
                                webSearchNotice = finalNotice,
                                answerModelId = answerModelId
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
                        var nativeSearchConfirmed = false
                        val source = body.source()
                        while (!source.exhausted()) {
                            coroutineContext.ensureActive()
                            val line = source.readUtf8Line() ?: break
                            val chunk = parseClassroomSseLine(line) ?: continue
                            if (chunk.isDone) break
                            acceptModel(chunk.answerModelId)
                            if (usedNativeSearchThisAttempt && chunk.isSearchingSignal && !nativeSearchConfirmed) {
                                onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.SEARCHING)
                            }
                            if (usedNativeSearchThisAttempt && chunk.hasNativeSearchSignal) {
                                if (!nativeSearchConfirmed) {
                                    nativeSearchConfirmed = true
                                    onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE)
                                }
                            }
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
                        val finalState = when {
                            tavilyCitations.isNotEmpty() -> DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY
                            nativeSearchConfirmed -> DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE
                            !enableWebSearch -> DeepSeekAndAsrClient.ClassroomWebSearchState.DISABLED
                            !needWebSearchNow -> DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED
                            usedNativeSearchThisAttempt -> DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED
                            tavilyFailedReason != null -> DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED
                            else -> DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED
                        }
                        val finalActive = finalState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE ||
                            finalState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_TAVILY
                        val finalNotice = if (finalActive) null else (webSearchNotice ?: if (usedNativeSearchThisAttempt) "原生联网未实际触发" else null)
                        onWebSearchState(finalState)
                        runCatching {
                            android.util.Log.i(
                                "ClassroomAsk",
                                "DONE model=$model webMode=$webSearchMode state=$finalState cites=${allCitations.size} webActive=$finalActive"
                            )
                        }
                        return r.code to DeepSeekAndAsrClient.ClassroomStreamResult(
                            fullAnswer = fullSb.toString().trim(),
                            citations = allCitations,
                            serverToolCallsJson = lastToolCallsJson,
                            fullReasoning = reasoningSb.toString().trim(),
                            usage = lastUsage,
                            webSearchActive = finalActive,
                            webSearchState = finalState,
                            webSearchNotice = finalNotice,
                            answerModelId = answerModelId
                        )
                    }
                } finally {
                    cancelHandle?.dispose()
                }
            }

            /**
             * 当原生联网返回 HTTP 200 但未实际触发任何搜索事件或有效结果（静默未触发）时，
             * 按规则启动 Tavily 兜底；若原生搜索已成功，禁止再次调用 Tavily。
             */
            suspend fun resolveSilentNativeFailureIfNeeded(
                res: DeepSeekAndAsrClient.ClassroomStreamResult
            ): DeepSeekAndAsrClient.ClassroomStreamResult {
                if (!needWebSearchNow) return res
                if (res.webSearchActive || res.webSearchState == DeepSeekAndAsrClient.ClassroomWebSearchState.COMPLETED_NATIVE) {
                    return res
                }
                if (tavilyKey.isBlank()) {
                    val notice = res.webSearchNotice ?: "原生联网未实际触发（未配置 Tavily 备用 Key）"
                    return res.copy(
                        webSearchActive = false,
                        webSearchState = DeepSeekAndAsrClient.ClassroomWebSearchState.NOT_TRIGGERED,
                        webSearchNotice = notice
                    )
                }
                if (tavilyAttempted) return res
                val tavilyOk = runTavilyFallback("原生联网未触发，")
                if (!tavilyOk) {
                    val notice = tavilyFailedReason ?: "原生联网未触发且 Tavily 不可用"
                    return res.copy(
                        webSearchActive = false,
                        webSearchState = DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED,
                        webSearchNotice = notice
                    )
                }
                onResetStream()
                val (_, tavilyRes) = executeAttempt(
                    allowExt = useExtensionsFirst,
                    allowWebExt = false,
                    includeUsage = !isDeepRelay,
                    allowQwenThinking = isDashScopeOrQwen && !isDeepRelay && enableThinking,
                    allowQwenSearch = false,
                    allowQwenSearchOptions = false,
                    allowQwenExtendedSearchOptions = false
                )
                return tavilyRes ?: res.copy(
                    webSearchActive = false,
                    webSearchState = DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED,
                    webSearchNotice = "Tavily 补充检索后请求模型失败"
                )
            }

            val (_, firstRes) = try {
                executeAttempt(
                    allowExt = useExtensionsFirst,
                    allowWebExt = allowNativeDeepSeekSearch,
                    includeUsage = !isDeepRelay
                )
            } catch (timeout: java.net.SocketTimeoutException) {
                onStatusUpdate(
                    if (isDeepRelay) "流式首包超时，已自动切换非流式直连…"
                    else "首包连接超时，正在新建连接快速重试…"
                )
                executeAttempt(
                    allowExt = useExtensionsFirst,
                    allowWebExt = allowNativeDeepSeekSearch,
                    includeUsage = false,
                    forceFreshConnection = true,
                    streamMode = !isDeepRelay
                )
            }
            if (firstRes != null) return@runCatchingCancellable resolveSilentNativeFailureIfNeeded(firstRes)

            if (allowNativeDeepSeekSearch && useExtensionsFirst) {
                // 优先去掉 thinking 扩展，保留 deepseek_web_search 工具
                val (_, webOnlyRes) = executeAttempt(allowExt = false, allowWebExt = true, includeUsage = true)
                if (webOnlyRes != null) return@runCatchingCancellable resolveSilentNativeFailureIfNeeded(webOnlyRes)
            }

            if (useExtensionsFirst && enableThinking && allowNativeDeepSeekSearch) {
                if (runTavilyFallback("当前模型未开启原生联网，")) {
                    val (_, tavilyThinkRes) = executeAttempt(allowExt = true, allowWebExt = false, includeUsage = true)
                    if (tavilyThinkRes != null) return@runCatchingCancellable tavilyThinkRes
                }
                onStatusUpdate("接口未开启联网搜索工具，已切换「保留深度思考」模式…")
                webSearchNotice = tavilyFailedReason ?: "当前模型不支持原生联网工具（且未配 Tavily Key）"
                onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED)
                val (_, thinkingOnlyRes) = executeAttempt(allowExt = true, allowWebExt = false, includeUsage = true)
                if (thinkingOnlyRes != null) return@runCatchingCancellable thinkingOnlyRes
            }

            if (allowNativeQwenSearch) {
                // 优先去掉可能不被部分千问型号支持的 search_strategy/enable_citation 扩展字段
                val (_, qwenCoreOptsRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = true,
                    allowQwenThinking = isDashScopeOrQwen && !isDeepRelay && enableThinking,
                    allowQwenSearch = true,
                    allowQwenSearchOptions = true,
                    allowQwenExtendedSearchOptions = false
                )
                if (qwenCoreOptsRes != null) return@runCatchingCancellable resolveSilentNativeFailureIfNeeded(qwenCoreOptsRes)

                // 再去掉可能不被部分千问型号（如 qwen-long/qwen-max）支持的 enable_thinking
                val (_, qwenSearchNoThinkRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = true,
                    allowQwenThinking = false,
                    allowQwenSearch = true,
                    allowQwenSearchOptions = true,
                    allowQwenExtendedSearchOptions = false
                )
                if (qwenSearchNoThinkRes != null) return@runCatchingCancellable resolveSilentNativeFailureIfNeeded(qwenSearchNoThinkRes)

                // 兼容仅支持 enable_search=true、不支持 search_options（forced_search/enable_source）的千问型号
                val (_, qwenBasicSearchRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = true,
                    allowQwenThinking = isDashScopeOrQwen && !isDeepRelay && enableThinking,
                    allowQwenSearch = true,
                    allowQwenSearchOptions = false,
                    allowQwenExtendedSearchOptions = false
                )
                if (qwenBasicSearchRes != null) return@runCatchingCancellable resolveSilentNativeFailureIfNeeded(qwenBasicSearchRes)

                if (enableThinking) {
                    val (_, qwenBasicSearchNoThinkRes) = executeAttempt(
                        allowExt = false,
                        allowWebExt = false,
                        includeUsage = true,
                        allowQwenThinking = false,
                        allowQwenSearch = true,
                        allowQwenSearchOptions = false
                    )
                    if (qwenBasicSearchNoThinkRes != null) return@runCatchingCancellable resolveSilentNativeFailureIfNeeded(qwenBasicSearchNoThinkRes)
                }

                // 若个别兼容接口拒绝 include_tool_usage，则降级仅保留 enable_search=true
                val (_, qwenBasicNoToolUsageRes) = executeAttempt(
                    allowExt = false,
                    allowWebExt = false,
                    includeUsage = true,
                    allowQwenThinking = false,
                    allowQwenSearch = true,
                    allowQwenSearchOptions = false,
                    allowQwenToolUsage = false
                )
                if (qwenBasicNoToolUsageRes != null) return@runCatchingCancellable resolveSilentNativeFailureIfNeeded(qwenBasicNoToolUsageRes)

                runTavilyFallback("千问原生联网不可用，")
                if (tavilyCitations.isEmpty()) {
                    webSearchNotice = tavilyFailedReason ?: "当前千问型号不支持原生联网（且未配 Tavily Key）"
                    onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED)
                    onStatusUpdate("当前千问模型未开启原生联网参数，已切换直答…")
                }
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
                if (allowNativeDeepSeekSearch) {
                    runTavilyFallback("当前模型原生联网不可用，")
                    if (tavilyCitations.isEmpty()) {
                        webSearchNotice = tavilyFailedReason ?: "当前模型不支持原生联网工具（且未配 Tavily Key）"
                        onWebSearchState(DeepSeekAndAsrClient.ClassroomWebSearchState.FAILED)
                    }
                }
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
