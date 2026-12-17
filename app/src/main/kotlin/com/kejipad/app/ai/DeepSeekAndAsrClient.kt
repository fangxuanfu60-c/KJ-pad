package com.kejipad.app.ai

import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.InClassWebCitation
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import org.json.JSONObject
import java.io.File

/**
 * 统一 AI 与 ASR 门面（向后兼容历史调用方与单测）：
 * 实际实现已按职责拆分为 [CloudAsrClient]、[TavilySearchClient]、[SlideVisionClient] 与 [ClassroomAskClient]。
 */
object DeepSeekAndAsrClient {

    internal const val MAX_COMPATIBLE_BASE64_AUDIO_BYTES = CloudAsrClient.MAX_COMPATIBLE_BASE64_AUDIO_BYTES

    data class ClassroomAskHistoryTurn(
        val question: String,
        val answer: String,
        val serverToolCallsJson: String? = null
    )

    data class ClassroomUsageStats(
        val promptTokens: Int = 0,
        val cacheHitTokens: Int = 0,
        val completionTokens: Int = 0
    ) {
        val cacheHitPercent: Int
            get() = if (promptTokens > 0) ((cacheHitTokens.toLong() * 100L) / promptTokens).toInt().coerceIn(0, 100) else 0
    }

    enum class ClassroomWebSearchState {
        DISABLED,
        ALLOWED,
        SEARCHING,
        COMPLETED_NATIVE,
        COMPLETED_TAVILY,
        NOT_TRIGGERED,
        FAILED
    }

    internal data class ClassroomSseChunk(
        val contentDelta: String = "",
        val reasoningDelta: String = "",
        val statusHint: String? = null,
        val citations: List<InClassWebCitation> = emptyList(),
        val serverToolCallsJson: String? = null,
        val usage: ClassroomUsageStats? = null,
        val isDone: Boolean = false,
        val hasNativeSearchSignal: Boolean = false,
        val isSearchingSignal: Boolean = false,
        val answerModelId: String? = null
    )

    data class ClassroomStreamResult(
        val fullAnswer: String,
        val citations: List<InClassWebCitation>,
        val serverToolCallsJson: String?,
        val fullReasoning: String = "",
        val usage: ClassroomUsageStats = ClassroomUsageStats(),
        val webSearchActive: Boolean = false,
        val webSearchState: ClassroomWebSearchState = ClassroomWebSearchState.DISABLED,
        val webSearchNotice: String? = null,
        val answerModelId: String? = null
    )

    data class ManualCutQuestionOption(
        val id: String,
        val question: String,
        val hintTag: String = ""
    )

    data class ManualCutQuestionExtractionResult(
        val latestSummary: String,
        val options: List<ManualCutQuestionOption>
    )

    internal enum class ClassroomWebSearchMode {
        NONE,
        NATIVE_DEEPSEEK,
        NATIVE_QWEN,
        TAVILY
    }

    data class TavilySearchHit(
        val title: String,
        val url: String,
        val snippet: String
    )

    data class SlideVisionAnalysisResult(
        val markdown: String,
        val captionSuggestion: String,
        val watermarkWallMillis: Long?,
        val usedModel: String
    )

    // ---- ASR 语音转写 ----

    internal fun validateCompatibleBase64AudioSize(audioFile: File) =
        CloudAsrClient.validateCompatibleBase64AudioSize(audioFile)

    internal fun parseIflytekPollStatus(rawJson: String): Pair<Int, String> =
        CloudAsrClient.parseIflytekPollStatus(rawJson)

    internal fun shouldUseDashScopeFileTrans(baseUrl: String, model: String): Boolean =
        CloudAsrClient.shouldUseDashScopeFileTrans(baseUrl, model)

    internal fun resolveDashScopeOrigin(baseUrl: String): String =
        CloudAsrClient.resolveDashScopeOrigin(baseUrl)

    internal fun parseDashScopeTranscriptionJson(rawJson: String): List<TranscriptSegment> =
        CloudAsrClient.parseDashScopeTranscriptionJson(rawJson)

    suspend fun transcribeAudio(
        audioFile: File,
        settings: AppSettings,
        courseKeywords: String,
        existingTaskId: String = "",
        onTaskSubmitted: ((String) -> Unit)? = null,
        onProgress: (Int) -> Unit = {},
        checkpoint: File? = null,
        onBlankPart: (Int) -> Unit = {},
        onBlankRange: ((BlankAsrRange) -> Unit)? = null,
        onTimestampedResult: () -> Unit = {}
    ): Result<List<TranscriptSegment>> =
        CloudAsrClient.transcribeAudio(audioFile, settings, courseKeywords, existingTaskId, onTaskSubmitted, onProgress, checkpoint, onBlankPart, onBlankRange, onTimestampedResult)

    suspend fun testAsrConnection(settings: AppSettings): Result<String> =
        CloudAsrClient.testAsrConnection(settings)

    // ---- 总结 / 课表解析 / 连通性测试 ----

    internal fun countEffectiveTranscriptChars(transcriptText: String): Int =
        ClassroomAskClient.countEffectiveTranscriptChars(transcriptText)

    internal fun buildSummaryUserContent(
        courseName: String,
        keywords: String,
        anchorsBlock: String,
        transcriptText: String
    ): String = ClassroomAskClient.buildSummaryUserContent(courseName, keywords, anchorsBlock, transcriptText)

    data class DualLectureOutput(
        val summaryResult: Result<String>,
        val recordResult: Result<String>
    )

    internal fun formatSlidesOcrBlock(attachments: List<SlideAttachment>): String =
        ClassroomAskClient.formatSlidesOcrBlock(attachments)

    suspend fun ensureSlideAttachmentsAnalyzed(
        attachments: List<SlideAttachment>,
        courseName: String,
        keywords: String,
        transcriptSegments: List<TranscriptSegment>,
        referenceDayMillis: Long?,
        settings: AppSettings
    ): List<SlideAttachment> = ClassroomAskClient.ensureSlideAttachmentsAnalyzed(
        attachments = attachments,
        courseName = courseName,
        keywords = keywords,
        transcriptSegments = transcriptSegments,
        referenceDayMillis = referenceDayMillis,
        settings = settings
    )

    suspend fun summarizeWithDeepSeek(
        courseName: String,
        keywords: String,
        transcriptText: String,
        bookmarks: List<BookmarkAnchor>,
        settings: AppSettings,
        ocrNotesBlock: String = "",
        savedQaBlock: String = ""
    ): Result<String> = ClassroomAskClient.summarizeWithDeepSeek(
        courseName = courseName,
        keywords = keywords,
        transcriptText = transcriptText,
        bookmarks = bookmarks,
        settings = settings,
        ocrNotesBlock = ocrNotesBlock,
        savedQaBlock = savedQaBlock
    )

    suspend fun generateLectureRecordWithDeepSeek(
        courseName: String,
        keywords: String,
        transcriptText: String,
        bookmarks: List<BookmarkAnchor>,
        settings: AppSettings,
        ocrNotesBlock: String = "",
        savedQaBlock: String = ""
    ): Result<String> = ClassroomAskClient.generateLectureRecordWithDeepSeek(
        courseName = courseName,
        keywords = keywords,
        transcriptText = transcriptText,
        bookmarks = bookmarks,
        settings = settings,
        ocrNotesBlock = ocrNotesBlock,
        savedQaBlock = savedQaBlock
    )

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
    ): DualLectureOutput = ClassroomAskClient.generateDualLectureDocuments(
        courseName = courseName,
        keywords = keywords,
        transcriptText = transcriptText,
        bookmarks = bookmarks,
        settings = settings,
        ocrNotesBlock = ocrNotesBlock,
        savedQaBlock = savedQaBlock,
        onRecordDone = onRecordDone, checkpoint = checkpoint, progress = progress, onlyRecord = onlyRecord, onlySummary = onlySummary,
        nominateAcademicTaskEvidence = nominateAcademicTaskEvidence
    )

    suspend fun parseScheduleWithDeepSeek(
        rawTableText: String,
        slots: List<PeriodSlot>,
        settings: AppSettings
    ): Result<List<CourseItem>> = ClassroomAskClient.parseScheduleWithDeepSeek(rawTableText, slots, settings)

    suspend fun testConnection(settings: AppSettings): Result<String> =
        ClassroomAskClient.testConnection(settings)

    // ---- 随堂流式问答 / 提示词与推理控制 ----

    fun formatUsageBadge(promptTokens: Int, cacheHitTokens: Int, completionTokens: Int): String =
        ClassroomAskClient.formatUsageBadge(promptTokens, cacheHitTokens, completionTokens)

    internal fun buildClassroomSystemPrompt(
        courseName: String,
        keywords: String,
        compactFloatingMode: Boolean,
        settings: AppSettings = AppSettings()
    ): String = ClassroomAskClient.buildClassroomSystemPrompt(courseName, keywords, compactFloatingMode, settings)

    internal fun formatTranscriptCompactForLlm(
        segments: List<TranscriptSegment>,
        maxChars: Int = Int.MAX_VALUE,
        breakRanges: List<com.kejipad.app.storage.BreakAudioRange> = emptyList()
    ): String = ClassroomAskClient.formatTranscriptCompactForLlm(segments, maxChars, breakRanges)

    internal fun buildCacheFriendlySystemPrompt(
        baseSystemPrompt: String,
        lectureContext: String
    ): String = ClassroomAskClient.buildCacheFriendlySystemPrompt(baseSystemPrompt, lectureContext)

    internal fun isDeepRelayEndpoint(baseUrl: String): Boolean =
        AiHttpSupport.isDeepRelayEndpoint(baseUrl)

    internal fun resolveDeepRelayReasoningEffort(model: String, enableThinking: Boolean): String =
        AiHttpSupport.resolveDeepRelayReasoningEffort(model, enableThinking)

    internal fun buildClassroomChatPayload(
        model: String,
        systemPrompt: String,
        history: List<ClassroomAskHistoryTurn>,
        currentUserPrompt: String,
        enableWebSearch: Boolean,
        enableThinking: Boolean,
        allowDeepSeekExtensions: Boolean,
        allowWebSearchExtension: Boolean = allowDeepSeekExtensions,
        includeStreamUsage: Boolean = true,
        maxHistoryTurns: Int = 50,
        useReasoningEffort: Boolean = false
    ): JSONObject = ClassroomAskClient.buildClassroomChatPayload(
        model = model,
        systemPrompt = systemPrompt,
        history = history,
        currentUserPrompt = currentUserPrompt,
        enableWebSearch = enableWebSearch,
        enableThinking = enableThinking,
        allowDeepSeekExtensions = allowDeepSeekExtensions,
        allowWebSearchExtension = allowWebSearchExtension,
        includeStreamUsage = includeStreamUsage,
        maxHistoryTurns = maxHistoryTurns,
        useReasoningEffort = useReasoningEffort
    )

    internal fun parseClassroomSseLine(rawLine: String): ClassroomSseChunk? =
        ClassroomAskClient.parseClassroomSseLine(rawLine)

    internal fun resolveClassroomWebSearchMode(
        baseUrl: String,
        model: String,
        tavilyApiKey: String,
        enableWebSearch: Boolean,
        preferTavilyWhenConfigured: Boolean = false
    ): ClassroomWebSearchMode =
        ClassroomAskClient.resolveClassroomWebSearchMode(
            baseUrl = baseUrl,
            model = model,
            tavilyApiKey = tavilyApiKey,
            enableWebSearch = enableWebSearch,
            preferTavilyWhenConfigured = preferTavilyWhenConfigured
        )

    suspend fun streamClassroomAskWithDeepSeek(
        question: String,
        courseName: String,
        keywords: String,
        lectureContext: String,
        history: List<ClassroomAskHistoryTurn>,
        settings: AppSettings,
        enableWebSearch: Boolean = true,
        enableThinking: Boolean = false,
        compactFloatingMode: Boolean = false,
        onStatusUpdate: (String) -> Unit = {},
        onWebSearchState: (ClassroomWebSearchState) -> Unit = {},
        onResetStream: () -> Unit = {},
        onReasoningDelta: (String) -> Unit = {},
        onContentDelta: (String) -> Unit = {},
        webSearchQuery: String = "",
        onAnswerModel: (String) -> Unit = {}
    ): Result<ClassroomStreamResult> = ClassroomAskClient.streamClassroomAskWithDeepSeek(
        question = question,
        courseName = courseName,
        keywords = keywords,
        lectureContext = lectureContext,
        history = history,
        settings = settings,
        enableWebSearch = enableWebSearch,
        enableThinking = enableThinking,
        compactFloatingMode = compactFloatingMode,
        onStatusUpdate = onStatusUpdate,
        onWebSearchState = onWebSearchState,
        onResetStream = onResetStream,
        onReasoningDelta = onReasoningDelta,
        onContentDelta = onContentDelta,
        webSearchQuery = webSearchQuery,
        onAnswerModel = onAnswerModel
    )

    // ---- Tavily 联网检索 ----

    internal fun buildTavilySearchQuery(rawQuery: String, courseName: String): String =
        TavilySearchClient.buildTavilySearchQuery(rawQuery, courseName)

    internal fun buildTavilyRequestPayload(query: String, maxResults: Int = 5): JSONObject =
        TavilySearchClient.buildTavilyRequestPayload(query, maxResults)

    internal fun parseTavilySearchResponse(rawJson: String): List<TavilySearchHit> =
        TavilySearchClient.parseTavilySearchResponse(rawJson)

    internal fun appendTavilyContextToUserPrompt(baseUserPrompt: String, hits: List<TavilySearchHit>): String =
        TavilySearchClient.appendTavilyContextToUserPrompt(baseUserPrompt, hits)

    internal fun parseTavilyUsageSummary(rawJson: String): String =
        TavilySearchClient.parseTavilyUsageSummary(rawJson)

    suspend fun fetchTavilyUsageSummary(tavilyApiKey: String): Result<String> =
        TavilySearchClient.fetchTavilyUsageSummary(tavilyApiKey)

    suspend fun fetchTavilySearchHits(
        query: String,
        tavilyApiKey: String,
        maxResults: Int = 5
    ): Result<List<TavilySearchHit>> = TavilySearchClient.fetchTavilySearchHits(query, tavilyApiKey, maxResults)

    // ---- 手动截断识问 ----

    internal fun buildManualCutQuestionPrompt(
        courseName: String,
        keywords: String,
        priorLectureContext: String,
        slideContext: String,
        latestSpeechSegment: String,
        maxOptions: Int = 4
    ): Pair<String, String> = ClassroomAskClient.buildManualCutQuestionPrompt(
        courseName, keywords, priorLectureContext, slideContext, latestSpeechSegment, maxOptions
    )

    internal fun parseManualCutQuestionsResponse(
        rawContent: String,
        fallbackUtterance: String,
        maxOptions: Int = 4
    ): ManualCutQuestionExtractionResult =
        ClassroomAskClient.parseManualCutQuestionsResponse(rawContent, fallbackUtterance, maxOptions)

    suspend fun extractManualCutQuestionsWithContext(
        courseName: String,
        keywords: String,
        priorLectureContext: String,
        slideContext: String,
        latestSpeechSegment: String,
        settings: AppSettings,
        maxOptions: Int = 4
    ): Result<ManualCutQuestionExtractionResult> = ClassroomAskClient.extractManualCutQuestionsWithContext(
        courseName, keywords, priorLectureContext, slideContext, latestSpeechSegment, settings, maxOptions
    )

    // ---- 板书 / PPT 视觉解析 ----

    internal fun resolveVisionEndpoint(settings: AppSettings): Triple<String, String, String> =
        SlideVisionClient.resolveVisionEndpoint(settings)

    internal fun buildSlideVisionPayload(
        model: String,
        base64Jpeg: String,
        courseName: String,
        keywords: String,
        surroundingTranscript: String,
        needWatermarkTime: Boolean,
        reasoningEffort: String? = null
    ): JSONObject = SlideVisionClient.buildSlideVisionPayload(
        model, base64Jpeg, courseName, keywords, surroundingTranscript, needWatermarkTime, reasoningEffort
    )

    internal fun parseSlideVisionResponse(
        rawContent: String,
        referenceDayMillis: Long?,
        usedModel: String
    ): SlideVisionAnalysisResult = SlideVisionClient.parseSlideVisionResponse(rawContent, referenceDayMillis, usedModel)

    suspend fun analyzeSlideImageWithVision(
        imageFile: File,
        courseName: String,
        keywords: String,
        surroundingTranscript: String,
        referenceDayMillis: Long?,
        needWatermarkTime: Boolean,
        settings: AppSettings
    ): Result<SlideVisionAnalysisResult> = SlideVisionClient.analyzeSlideImageWithVision(
        imageFile, courseName, keywords, surroundingTranscript, referenceDayMillis, needWatermarkTime, settings
    )
}
