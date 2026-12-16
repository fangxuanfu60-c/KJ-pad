package com.kejipad.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.kejipad.app.ai.AiHttpSupport.isDeepRelayEndpoint
import com.kejipad.app.ai.AiHttpSupport.resolveDeepRelayReasoningEffort
import com.kejipad.app.ai.AiHttpSupport.runCatchingCancellable
import com.kejipad.app.model.AppSettings
import com.kejipad.app.storage.RecordedSpanMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * 课堂板书与 PPT 课件多模态视觉解析客户端。
 */
internal object SlideVisionClient {

    private val visionHttpClient: OkHttpClient by lazy {
        AiHttpSupport.client.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    fun resolveVisionEndpoint(settings: AppSettings): Triple<String, String, String> {
        val apiKey = settings.visionApiKey.trim().ifBlank { settings.deepseekApiKey.trim() }
        val baseUrl = settings.visionBaseUrl.trim().trimEnd('/')
            .ifBlank { settings.deepseekBaseUrl.trim().trimEnd('/').ifBlank { "https://api.deepseek.com/v1" } }
        val configuredVision = settings.visionModel.trim()
        val mainModel = settings.deepseekModel.trim().ifBlank { "deepseek-flash" }
        val resolvedModel = when {
            configuredVision.isNotBlank() -> configuredVision
            mainModel.equals("deepseek-v4-pro", ignoreCase = true) && baseUrl.contains("deepseek.com", ignoreCase = true) ->
                "deepseek-flash"
            else -> mainModel
        }
        return Triple(apiKey, "$baseUrl/chat/completions", resolvedModel)
    }

    fun buildSlideVisionPayload(
        model: String,
        base64Jpeg: String,
        courseName: String,
        keywords: String,
        surroundingTranscript: String,
        needWatermarkTime: Boolean,
        reasoningEffort: String? = null,
        stream: Boolean = false,
        enableChartDsl: Boolean = false,
        enableMindmapDsl: Boolean = false
    ): JSONObject {
        val (sys, userText) = AiPromptCatalog.buildSlideAnalysisPrompts(
            courseName = courseName,
            keywords = keywords,
            surroundingTranscript = surroundingTranscript,
            needWatermarkTime = needWatermarkTime,
            enableChartDsl = enableChartDsl,
            enableMindmapDsl = enableMindmapDsl
        )
        val userContent = JSONArray().apply {
            put(JSONObject().apply {
                put("type", "text")
                put("text", userText)
            })
            put(JSONObject().apply {
                put("type", "image_url")
                put("image_url", JSONObject().apply {
                    put("url", "data:image/jpeg;base64,$base64Jpeg")
                    put("detail", "high")
                })
            })
        }
        return JSONObject().apply {
            put("model", model)
            put("temperature", 0.2)
            if (stream) {
                put("stream", true)
            }
            if (!reasoningEffort.isNullOrBlank()) {
                put("reasoning_effort", reasoningEffort)
            }
            put("messages", JSONArray().apply {
                put(JSONObject().apply { put("role", "system"); put("content", sys) })
                put(JSONObject().apply { put("role", "user"); put("content", userContent) })
            })
        }
    }

    fun parseSlideVisionResponse(
        rawContent: String,
        referenceDayMillis: Long?,
        usedModel: String
    ): DeepSeekAndAsrClient.SlideVisionAnalysisResult = AiPromptCatalog.parseSlideVisionResponse(
        rawContent = rawContent,
        referenceDayMillis = referenceDayMillis,
        usedModel = usedModel
    )

    suspend fun analyzeSlideImageWithVision(
        imageFile: File,
        courseName: String,
        keywords: String,
        surroundingTranscript: String,
        referenceDayMillis: Long?,
        needWatermarkTime: Boolean,
        settings: AppSettings
    ): Result<DeepSeekAndAsrClient.SlideVisionAnalysisResult> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val (apiKey, endpointUrl, model) = resolveVisionEndpoint(settings)
            require(apiKey.isNotBlank()) { "请先在「设置 → 大模型 API」填写 API Key" }
            require(imageFile.exists() && imageFile.length() > 0L) { "本地图片文件不存在或为空" }

            val base64Jpeg = encodeBitmapAsBase64Jpeg(imageFile, maxSide = 1440, quality = 82)
            val effort = if (isDeepRelayEndpoint(endpointUrl)) {
                resolveDeepRelayReasoningEffort(model, enableThinking = false)
            } else {
                null
            }
            val payload = buildSlideVisionPayload(
                model = model,
                base64Jpeg = base64Jpeg,
                courseName = courseName,
                keywords = keywords,
                surroundingTranscript = surroundingTranscript,
                needWatermarkTime = needWatermarkTime,
                reasoningEffort = effort,
                stream = true,
                enableChartDsl = settings.enableChartDsl,
                enableMindmapDsl = settings.enableMindmapDsl
            ).apply {
                if (endpointUrl.contains("dashscope.aliyuncs.com", ignoreCase = true)) {
                    put("enable_thinking", false)
                }
            }
            val req = Request.Builder()
                .url(endpointUrl)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "text/event-stream, application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            visionHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val rawBody = resp.body?.string().orEmpty()
                    val msg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty().ifBlank { rawBody.take(200) }
                    error("看图请求失败 ($model HTTP ${resp.code}): $msg")
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase(java.util.Locale.US)
                val body = resp.body ?: error("看图接口返回空响应体")
                val content = if (contentType.contains("text/event-stream")) {
                    val sb = StringBuilder()
                    BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (!trimmed.startsWith("data:")) continue
                            val data = trimmed.removePrefix("data:").trim()
                            if (data.isBlank() || data == "[DONE]") continue
                            val root = runCatching { JSONObject(data) }.getOrNull() ?: continue
                            root.optJSONObject("error")?.let { errObj ->
                                error("看图流返回错误：${errObj.optString("message", data).take(180)}")
                            }
                            val delta = root.optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("delta")
                            if (delta != null) {
                                val piece = delta.optString("content", "")
                                if (piece.isNotEmpty() && piece != "null") sb.append(piece)
                            } else {
                                val msgObj = root.optJSONArray("choices")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("message")
                                val full = msgObj?.optString("content", "").orEmpty()
                                if (full.isNotEmpty() && full != "null") sb.append(full)
                            }
                        }
                    }
                    sb.toString().trim()
                } else {
                    val rawBody = body.string()
                    JSONObject(rawBody)
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content")
                }
                require(content.isNotBlank()) { "看图接口未返回有效文本内容" }
                parseSlideVisionResponse(content, referenceDayMillis, model)
            }
        }
    }

    /**
     * 随堂聊天框独立看图问答（自动路由至独立视觉模型，如百炼 qwen3.8-flash；
     * 默认剥离课堂转录上下文，避免与当前课程强行串台；支持空文本仅发图）。
     */
    suspend fun streamVisionChatTurn(
        imageFile: File,
        userQuestion: String,
        settings: AppSettings,
        enableThinking: Boolean = false,
        courseName: String = "",
        keywords: String = "",
        nearbyTranscript: String = "",
        onStatusUpdate: (String) -> Unit = {},
        onReasoningDelta: (String) -> Unit = {},
        onContentDelta: (String) -> Unit = {},
        onAnswerModel: (String) -> Unit = {}
    ): Result<DeepSeekAndAsrClient.ClassroomStreamResult> = withContext(Dispatchers.IO) {
        AiHttpSupport.runCatchingCancellable {
            require(imageFile.exists() && imageFile.length() > 0L) { "待发送图片文件不存在或为空" }
            val (apiKey, endpointUrl, model) = resolveVisionEndpoint(settings)
            val base64Jpeg = encodeBitmapAsBase64Jpeg(imageFile)
            val isDashScopeOrQwen = endpointUrl.contains("dashscope", ignoreCase = true) ||
                model.contains("qwen", ignoreCase = true)
            val isDeepRelay = AiHttpSupport.isDeepRelayEndpoint(endpointUrl)
            val (sysPrompt, effectiveUserQuestion) = AiPromptCatalog.buildImageQuestionPrompts(
                userQuestion = userQuestion,
                courseName = courseName,
                keywords = keywords,
                nearbyTranscript = nearbyTranscript,
                enableChartDsl = settings.enableChartDsl,
                enableMindmapDsl = settings.enableMindmapDsl
            )

            val statusPrefix = if (settings.visionModel.isBlank()) "正在直连主模型 ($model) 识图作答…" else "正在调用视觉模型 ($model) 识图作答…"
            onStatusUpdate(statusPrefix)

            val payload = JSONObject().apply {
                put("model", model)
                put("stream", true)
                put("stream_options", JSONObject().apply { put("include_usage", true) })
                if (!enableThinking) {
                    put("temperature", 0.25)
                }
                if (isDeepRelay) {
                    put("reasoning_effort", AiHttpSupport.resolveDeepRelayReasoningEffort(model, enableThinking))
                } else if (isDashScopeOrQwen) {
                    put("enable_thinking", enableThinking)
                } else if (model.contains("deepseek", ignoreCase = true)) {
                    put("thinking", JSONObject().apply {
                        put("type", if (enableThinking) "enabled" else "disabled")
                    })
                }
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", sysPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", effectiveUserQuestion)
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$base64Jpeg")
                                })
                            })
                        })
                    })
                })
            }

            val req = Request.Builder()
                .url(endpointUrl)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "text/event-stream, application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val call = visionHttpClient.newCall(req)
            var answerModelId = model
            onAnswerModel(answerModelId)
            fun acceptModel(reported: String?) {
                if (reported != null && reported != answerModelId) {
                    answerModelId = reported
                    onAnswerModel(reported)
                }
            }
            val cancelHandle = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion { cause ->
                if (cause is kotlinx.coroutines.CancellationException) call.cancel()
            }
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val rawBody = resp.body?.string().orEmpty()
                        error("看图请求失败 ($model HTTP ${resp.code}): ${rawBody.take(220)}")
                    }
                    val body = resp.body ?: error("看图接口返回空响应体")
                    val contentType = resp.header("Content-Type").orEmpty().lowercase(java.util.Locale.US)
                    if (!contentType.contains("event-stream")) {
                        val raw = body.string()
                        val rootObj = JSONObject(raw)
                        acceptModel(rootObj.responseAnswerModelId())
                        val msgObj = rootObj.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                        val reasoning = AiHttpSupport.run { msgObj.optString("reasoning_content", "").takeIf { it != "null" }.orEmpty().trim() }
                        val msg = msgObj.optString("content", "").takeIf { it != "null" }.orEmpty().trim()
                        if (reasoning.isNotEmpty()) onReasoningDelta(reasoning)
                        if (msg.isNotEmpty()) onContentDelta(msg)
                        return@runCatchingCancellable DeepSeekAndAsrClient.ClassroomStreamResult(
                            fullAnswer = msg,
                            citations = emptyList(),
                            serverToolCallsJson = null,
                            fullReasoning = reasoning,
                            answerModelId = answerModelId
                        )
                    }
                    val fullSb = StringBuilder()
                    val reasoningSb = StringBuilder()
                    var lastUsage = DeepSeekAndAsrClient.ClassroomUsageStats()
                    val source = body.source()
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        val chunk = ClassroomAskClient.parseClassroomSseLine(line) ?: continue
                        if (chunk.isDone) break
                        acceptModel(chunk.answerModelId)
                        chunk.statusHint?.let(onStatusUpdate)
                        chunk.usage?.let { lastUsage = it }
                        if (chunk.reasoningDelta.isNotEmpty()) {
                            reasoningSb.append(chunk.reasoningDelta)
                            onReasoningDelta(chunk.reasoningDelta)
                        }
                        if (chunk.contentDelta.isNotEmpty()) {
                            fullSb.append(chunk.contentDelta)
                            onContentDelta(chunk.contentDelta)
                        }
                    }
                    DeepSeekAndAsrClient.ClassroomStreamResult(
                        fullAnswer = fullSb.toString().trim(),
                        citations = emptyList(),
                        serverToolCallsJson = null,
                        fullReasoning = reasoningSb.toString().trim(),
                        usage = lastUsage,
                        answerModelId = answerModelId
                    )
                }
            } finally {
                cancelHandle?.dispose()
            }
        }
    }

    private fun encodeBitmapAsBase64Jpeg(file: File, maxSide: Int = 1440, quality: Int = 82): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val rawMax = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        val mime = bounds.outMimeType.orEmpty().lowercase(java.util.Locale.US)
        if (mime == "image/jpeg" && rawMax in 2..maxSide && file.length() in 1L..900_000L) {
            return Base64.getEncoder().encodeToString(file.readBytes())
        }
        var sample = 1
        while (rawMax / (sample * 2) >= maxSide) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
            ?: error("无法解码图片：${file.name}")
        val scaled = if (maxOf(bmp.width, bmp.height) > maxSide) {
            val scale = maxSide.toFloat() / maxOf(bmp.width, bmp.height).toFloat()
            Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * scale).toInt().coerceAtLeast(1),
                (bmp.height * scale).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== bmp) bmp.recycle() }
        } else {
            bmp
        }
        return try {
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            Base64.getEncoder().encodeToString(baos.toByteArray())
        } finally {
            scaled.recycle()
        }
    }
}
