package com.kejipad.app.ai

import com.kejipad.app.ai.AiHttpSupport.runCatchingCancellable
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.TranscriptSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 语音转文字（ASR）云端/端侧统一调度客户端：支持百炼 FileTrans、百炼多模态、讯飞、OpenAI Whisper 及端侧 SenseVoice。
 */
internal object CloudAsrClient {

    const val MAX_COMPATIBLE_BASE64_AUDIO_BYTES = 8L * 1024L * 1024L
    private const val ASYNC_POLL_WINDOW_MS = 10 * 60_000L
    private const val MAX_CONSECUTIVE_POLL_ERRORS = 5

    fun validateCompatibleBase64AudioSize(audioFile: File) {
        val len = audioFile.length()
        if (len > MAX_COMPATIBLE_BASE64_AUDIO_BYTES) {
            val sizeMb = String.format(Locale.US, "%.1f", len / (1024f * 1024f))
            error(
                "音频体积为 $sizeMb MB，已超过 compatible-mode Base64 直传 8 MB 限制（易超限或内存溢出）。" +
                    "请在「设置 → 语音转文字 ASR」将模型切换为 qwen-audio-3.1-asr-flash-filetrans（支持临时 OSS 直传长录音）"
            )
        }
    }

    fun parseIflytekPollStatus(rawJson: String): Pair<Int, String> {
        val obj = JSONObject(rawJson)
        val code = obj.optString("code")
        if (code.isNotBlank() && code != "000000") {
            error("讯飞查询失败 ($code)：${obj.optString("descInfo", rawJson.take(200))}")
        }
        val content = obj.optJSONObject("content")
        val status = content?.optJSONObject("orderInfo")?.optInt("status", 0) ?: 0
        val orderResult = content?.optString("orderResult").orEmpty()
        return status to orderResult
    }

    fun shouldUseDashScopeFileTrans(baseUrl: String, model: String): Boolean {
        val base = baseUrl.trim().lowercase()
        val m = model.trim().lowercase()
        if (!base.contains("dashscope")) return false
        if (base.contains("/services/audio/asr/transcription")) return true
        if (m.contains("filetrans") || m.contains("paraformer") || m.contains("sensevoice") || m.contains("fun-asr")) {
            return true
        }
        return base.contains("/api/v1") && !base.contains("compatible-mode")
    }

    fun resolveDashScopeOrigin(baseUrl: String): String {
        val endpoint = com.kejipad.app.security.SecureTransport.parseHttps(baseUrl)
            ?: throw IllegalArgumentException("语音识别只支持有效的 HTTPS 地址")
        return endpoint.newBuilder().encodedPath("/").query(null).fragment(null).build().toString().trimEnd('/')
    }

    internal fun buildDashScopeFileTransPayload(model: String, fileUrl: String): JSONObject =
        JSONObject().apply {
            put("model", model)
            put("input", JSONObject().apply {
                put("file_urls", JSONArray().apply { put(fileUrl) })
            })
            // Qwen Audio 3.1 FileTrans requires parameters even when no options are set.
            if (model.equals(BuiltInAsrPreset.MODEL, ignoreCase = true)) put("parameters", JSONObject())
        }

    fun parseDashScopeTranscriptionJson(rawJson: String): List<TranscriptSegment> {
        if (rawJson.isBlank()) return emptyList()
        val root = JSONObject(rawJson)
        val transcripts = root.optJSONArray("transcripts") ?: return emptyList()
        val segments = mutableListOf<TranscriptSegment>()
        for (i in 0 until transcripts.length()) {
            val tr = transcripts.optJSONObject(i) ?: continue
            val sentences = tr.optJSONArray("sentences")
            if (sentences != null && sentences.length() > 0) {
                for (j in 0 until sentences.length()) {
                    val s = sentences.optJSONObject(j) ?: continue
                    val text = s.optString("text").trim()
                    if (text.isNotBlank()) {
                        val beginSec = (s.optLong("begin_time", 0L) / 1000L).toInt().coerceAtLeast(0)
                        segments.add(TranscriptSegment(beginSec, text))
                    }
                }
            } else {
                val fallbackText = tr.optString("text").trim()
                if (fallbackText.isNotBlank()) {
                    segments.add(TranscriptSegment(0, fallbackText))
                }
            }
        }
        return segments
    }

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
    ): Result<List<TranscriptSegment>> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            val readyLocalDir = settings.localAsrModelDir.trim()
                .takeIf { it.isNotBlank() }
                ?.let { File(it) }
                ?.takeIf { LocalSherpaAsrEngine.resolveReadyModelFiles(it) != null }

            if (settings.asrEngineMode == "local_sherpa") {
                if (readyLocalDir == null) {
                    error("尚未下载或配置端侧离线语音模型，请前往「设置 → 语音转文字 ASR」按需下载 SenseVoice 模型")
                }
                return@runCatchingCancellable LocalSherpaAsrEngine.transcribeAudioFile(
                    readyLocalDir, audioFile, settings.localAsrLanguage, onProgress, checkpoint, onBlankPart, onBlankRange
                )
            }
            val base = settings.asrBaseUrl.trim().trimEnd('/')
            val model = settings.asrModel.trim()
            if (base.isBlank() || (settings.asrApiKey.trim().isBlank() && settings.asrAppId.trim().isBlank())) {
                if (readyLocalDir != null) {
                    return@runCatchingCancellable LocalSherpaAsrEngine.transcribeAudioFile(
                        readyLocalDir, audioFile, settings.localAsrLanguage, onProgress, checkpoint, onBlankPart, onBlankRange
                    )
                }
                error("请先在设置页填写语音转文字请求地址（Base URL）与 API Key，或下载端侧 SenseVoice 离线模型")
            }

            try {
                when {
                    base.contains("xfyun.cn", ignoreCase = true) && !base.contains("/v1") ->
                        transcribeIflytek(audioFile, settings, courseKeywords)
                            .also { onTimestampedResult() }

                    shouldUseDashScopeFileTrans(base, model) ->
                        transcribeDashScopeFileTrans(audioFile, settings, existingTaskId, onTaskSubmitted, onProgress)
                            .also { onTimestampedResult() }

                    (base.contains("compatible-mode", ignoreCase = true) || base.endsWith("/chat/completions")) &&
                        (model.contains("qwen", ignoreCase = true) ||
                            model.contains("audio", ignoreCase = true) ||
                            model.contains("gemini", ignoreCase = true)) ->
                        if (checkpoint != null && base.contains("compatible-mode") &&
                            model.contains("qwen",true) && audioFile.extension.equals("m4a",true) &&
                            audioFile.length() > 4L * 1024 * 1024) {
                            val missing = mutableListOf<BlankAsrRange>()
                            val output = mutableListOf<TranscriptSegment>()
                            val cache = LectureParts(checkpoint)
                            val source = "cloud-v2:"+audioFingerprint(audioFile)+"|"+courseKeywords
                            splitM4a(audioFile,checkpoint) { part,start,end ->
                                val startSec = (start/1000000).toInt().coerceAtLeast(0)
                                val endSec = (end/1000000).toInt().coerceAtLeast(startSec)
                                val text = cache.loadOrGenerate(source,"asr:$start-$end",base+model,acceptEmpty = true) {
                                    val result = transcribeAliyunBailian(part,settings,courseKeywords)
                                    result.joinToString(" ") { it.text }
                                }
                                if (text.isNotBlank()) output.add(TranscriptSegment(startSec,text))
                                else {
                                    missing.add(BlankAsrRange(startSec, endSec))
                                }
                                onProgress(endSec)
                            }
                            missing.forEach { onBlankPart(it.startSec); onBlankRange?.invoke(it) }
                            output
                        } else transcribeAliyunBailian(audioFile, settings, courseKeywords)

                    else -> transcribeOpenAiCompatible(audioFile, settings, courseKeywords)
                            .also { onTimestampedResult() }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (cloudErr: Throwable) {
                if (readyLocalDir != null) {
                    LocalSherpaAsrEngine.transcribeAudioFile(
                        readyLocalDir, audioFile, settings.localAsrLanguage, onProgress, checkpoint, onBlankPart, onBlankRange
                    )
                } else {
                    throw cloudErr
                }
            }
        }
    }

    suspend fun testAsrConnection(settings: AppSettings): Result<String> = withContext(Dispatchers.IO) {
        runCatchingCancellable {
            if (settings.asrEngineMode == "local_sherpa") {
                val dirPath = settings.localAsrModelDir.trim()
                val ready = if (dirPath.isNotBlank()) LocalSherpaAsrEngine.resolveReadyModelFiles(File(dirPath)) else null
                if (ready == null) {
                    error("未检测到有效的 SenseVoice 离线权重文件（model.int8.onnx 与 tokens.txt），请先点击按需下载")
                }
                val hasPunct = LocalSherpaAsrEngine.resolveReadyPunctModelFileFromAsrDir(ready.rootDir) != null
                val punctTag = if (hasPunct) " + 离线标点已就绪" else "（未下标点包，纯无标点模式）"
                return@runCatchingCancellable "端侧离线 SenseVoice 模型已就绪（${LocalSherpaAsrEngine.formatMb(ready.totalBytes)}$punctTag · 零网络与零流量消耗）"
            }
            val base = settings.asrBaseUrl.trim().trimEnd('/')
            val model = settings.asrModel.trim()
            val apiKey = settings.asrApiKey.trim()
            if (base.isBlank()) error("请先填写 ASR 请求地址（Base URL）")

            when {
                base.contains("xfyun.cn", ignoreCase = true) && !base.contains("/v1") -> {
                    if (settings.asrAppId.trim().isBlank() ||
                        settings.asrApiSecret.trim().ifBlank { apiKey }.isBlank()
                    ) {
                        error("讯飞官方接口需同时填写 AppID 与 SecretKey")
                    }
                    "讯飞参数校验通过（实际录音时发起签名上传）"
                }

                shouldUseDashScopeFileTrans(base, model) -> {
                    if (apiKey.isBlank()) error("请先填写百炼 API Key")
                    val m = model.ifBlank { "qwen-audio-3.1-asr-flash-filetrans" }
                    val origin = resolveDashScopeOrigin(base)
                    val encodedModel = URLEncoder.encode(m, "UTF-8")
                    val req = Request.Builder()
                        .url("$origin/api/v1/uploads?action=getPolicy&model=$encodedModel")
                        .addHeader("Authorization", "Bearer $apiKey")
                        .get()
                        .build()
                    AiHttpSupport.client.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            error("百炼凭证校验失败 HTTP ${resp.code}: ${raw.take(180)}")
                        }
                        "百炼 FileTrans 连通正常（$m，已支持本地录音自动直传）"
                    }
                }

                else -> {
                    if (apiKey.isBlank()) error("请先填写 ASR API Key")
                    val modelsUrl = if (base.endsWith("/audio/transcriptions")) {
                        base.removeSuffix("/audio/transcriptions") + "/models"
                    } else if (base.endsWith("/chat/completions")) {
                        base.removeSuffix("/chat/completions") + "/models"
                    } else {
                        "$base/models"
                    }
                    val req = Request.Builder()
                        .url(modelsUrl)
                        .addHeader("Authorization", "Bearer $apiKey")
                        .get()
                        .build()
                    AiHttpSupport.client.newCall(req).execute().use { resp ->
                        if (resp.code == 401 || resp.code == 403) {
                            error("鉴权失败 HTTP ${resp.code}：请检查 API Key 或模型权限")
                        }
                        if (!resp.isSuccessful && resp.code != 404) {
                            error("HTTP ${resp.code}: ${resp.body?.string()?.take(160)}")
                        }
                        "ASR 服务可达（${model.ifBlank { "默认模型" }}）"
                    }
                }
            }
        }
    }

    /**
     * 阿里云百炼 DashScope 原生异步文件转写完整闭环（支持传入 existingTaskId 实现断点续轮询）：
     * 1) /api/v1/uploads?action=getPolicy 获取临时 OSS 凭证（免自购 OSS）
     * 2) Multipart 上传本地音频至临时 OSS，得到 oss://...
     * 3) /api/v1/services/audio/asr/transcription (X-DashScope-Async + X-DashScope-OssResourceResolve)
     * 4) 轮询 /api/v1/tasks/{task_id} 并拉取 transcription_url 解析毫秒级逐句时间戳
     */
    private suspend fun transcribeDashScopeFileTrans(
        audioFile: File,
        settings: AppSettings,
        existingTaskId: String = "",
        onTaskSubmitted: ((String) -> Unit)? = null,
        onProgress: (Int) -> Unit = {}
    ): List<TranscriptSegment> {
        val apiKey = settings.asrApiKey.trim()
        if (apiKey.isBlank()) error("尚未填写阿里云百炼 ASR API Key")
        val model = settings.asrModel.trim().ifBlank { "qwen-audio-3.1-asr-flash-filetrans" }
        val origin = resolveDashScopeOrigin(settings.asrBaseUrl)

        val taskId = if (existingTaskId.isNotBlank()) {
            existingTaskId.trim()
        } else {
            val encodedModel = URLEncoder.encode(model, "UTF-8")
            val policyReq = Request.Builder()
                .url("$origin/api/v1/uploads?action=getPolicy&model=$encodedModel")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()

            val policyData = AiHttpSupport.client.newCall(policyReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("百炼获取上传凭证失败 HTTP ${resp.code}: ${raw.take(220)}")
                JSONObject(raw).optJSONObject("data")
                    ?: error("百炼上传凭证响应缺少 data 字段：${raw.take(180)}")
            }

            val uploadHost = policyData.getString("upload_host")
            val uploadDir = policyData.getString("upload_dir").trimEnd('/')
            val ext = audioFile.extension.ifBlank { "m4a" }.lowercase(Locale.US)
            val safeName = "kj_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext"
            val ossKey = "$uploadDir/$safeName"
            val mediaType = when (ext) {
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                else -> "audio/mp4"
            }.toMediaType()

            // 字段顺序需严格将 file 置于最后
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("OSSAccessKeyId", policyData.getString("oss_access_key_id"))
                .addFormDataPart("Signature", policyData.getString("signature"))
                .addFormDataPart("policy", policyData.getString("policy"))
                .addFormDataPart("x-oss-object-acl", policyData.optString("x_oss_object_acl", "private"))
                .addFormDataPart("x-oss-forbid-overwrite", policyData.optString("x_oss_forbid_overwrite", "true"))
                .addFormDataPart("key", ossKey)
                .addFormDataPart("success_action_status", "200")
                .addFormDataPart("file", safeName, audioFile.asRequestBody(mediaType))
                .build()

            val uploadReq = Request.Builder().url(uploadHost).post(multipart).build()
            AiHttpSupport.client.newCall(uploadReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    error("百炼临时 OSS 上传失败 HTTP ${resp.code}: ${raw.take(220)}")
                }
            }

            val ossUrl = "oss://$ossKey"
            val submitPayload = buildDashScopeFileTransPayload(model, ossUrl)
            val submitReq = Request.Builder()
                .url("$origin/api/v1/services/audio/asr/transcription")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("X-DashScope-Async", "enable")
                .addHeader("X-DashScope-OssResourceResolve", "enable")
                .post(submitPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            AiHttpSupport.client.newCall(submitReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("百炼提交转写任务失败 HTTP ${resp.code}: ${raw.take(240)}")
                val out = JSONObject(raw).optJSONObject("output")
                val id = out?.optString("task_id")?.takeIf { it.isNotBlank() }
                    ?: error("百炼返回缺少 task_id：${raw.take(200)}")
                onTaskSubmitted?.invoke(id)
                id
            }
        }

        val deadlineMs = System.currentTimeMillis() + ASYNC_POLL_WINDOW_MS
        var attempt = 0
        var consecutiveErrors = 0
        while (System.currentTimeMillis() < deadlineMs) {
            val pollInterval = when {
                attempt < 5 -> 800L
                attempt < 25 -> 1500L
                else -> 3000L
            }
            delay(pollInterval)
            attempt++
            if (attempt % 5 == 0) onProgress(-((System.currentTimeMillis() - (deadlineMs - ASYNC_POLL_WINDOW_MS)) / 1000).toInt())

            val pollReq = Request.Builder()
                .url("$origin/api/v1/tasks/$taskId")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            try {
                AiHttpSupport.client.newCall(pollReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        if (resp.code in 500..599) {
                            throw IOException("百炼查询任务暂不可用 HTTP ${resp.code}: ${raw.take(220)}")
                        }
                        error("百炼查询任务失败 HTTP ${resp.code}: ${raw.take(220)}")
                    }
                    consecutiveErrors = 0
                    val out = JSONObject(raw).optJSONObject("output")
                        ?: error("百炼任务响应缺少 output：${raw.take(200)}")
                    when (val status = out.optString("task_status").uppercase(Locale.US)) {
                        "SUCCEEDED" -> {
                            val transcriptionUrl = extractTranscriptionUrl(out)
                                ?: error("百炼任务已完成但未返回 transcription_url")
                            val trReq = Request.Builder().url(transcriptionUrl).get().build()
                            AiHttpSupport.client.newCall(trReq).execute().use { trResp ->
                                val trRaw = trResp.body?.string().orEmpty()
                                if (!trResp.isSuccessful) error("下载百炼转写结果失败 HTTP ${trResp.code}")
                                return parseDashScopeTranscriptionJson(trRaw)
                            }
                        }
                        "FAILED", "CANCELED" -> {
                            val errMsg = out.optString("message").ifBlank { out.optString("code", status) }
                            error("百炼转写任务失败 ($status)：$errMsg")
                        }
                    }
                }
            } catch (e: IOException) {
                consecutiveErrors++
                if (consecutiveErrors >= MAX_CONSECUTIVE_POLL_ERRORS) throw e
                val backoffMs = minOf(16_000L, 1000L shl (consecutiveErrors - 1))
                delay(backoffMs)
            }
        }
        error("百炼转写轮询超时（已等待 10 分钟），请稍后在笔记页重试")
    }

    private fun extractTranscriptionUrl(out: JSONObject): String? {
        out.optString("transcription_url").takeIf { it.isNotBlank() }?.let { return it }
        out.optJSONObject("result")?.optString("transcription_url")?.takeIf { it.isNotBlank() }?.let { return it }
        out.optJSONObject("output")?.optString("transcription_url")?.takeIf { it.isNotBlank() }?.let { return it }
        val results = out.optJSONArray("results") ?: out.optJSONObject("output")?.optJSONArray("results")
        if (results != null && results.length() > 0) {
            results.optJSONObject(0)?.optString("transcription_url")?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return null
    }

    private fun transcribeOpenAiCompatible(
        audioFile: File,
        settings: AppSettings,
        courseKeywords: String
    ): List<TranscriptSegment> {
        val apiKey = settings.asrApiKey.trim()
        if (apiKey.isBlank()) error("尚未填写语音转文字（ASR）API Key")
        val base = settings.asrBaseUrl.trim().trimEnd('/')
        val url = if (base.endsWith("/audio/transcriptions")) base else "$base/audio/transcriptions"

        val isWav = audioFile.extension.equals("wav", ignoreCase = true)
        val mediaType = if (isWav) "audio/wav".toMediaType() else "audio/mp4".toMediaType()

        val bodyBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", settings.asrModel.trim().ifBlank { "whisper-1" })
            .addFormDataPart("file", audioFile.name, audioFile.asRequestBody(mediaType))
        if (courseKeywords.isNotBlank()) {
            bodyBuilder.addFormDataPart("prompt", "课堂专业术语：$courseKeywords")
        }

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyBuilder.build())
            .build()

        AiHttpSupport.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("ASR HTTP ${resp.code}: ${raw.take(220)}")
            return parseOpenAiAsrResponse(raw)
        }
    }

    private fun transcribeAliyunBailian(
        audioFile: File,
        settings: AppSettings,
        courseKeywords: String
    ): List<TranscriptSegment> {
        val apiKey = settings.asrApiKey.trim()
        if (apiKey.isBlank()) error("尚未填写阿里云百炼 API Key")
        val base = settings.asrBaseUrl.trim().trimEnd('/')
        val model = settings.asrModel.trim().ifBlank { "qwen3-asr-flash" }

        if (base.contains("compatible-mode") && model.contains("qwen", ignoreCase = true)) {
            validateCompatibleBase64AudioSize(audioFile)
            val audioBase64 = Base64.getEncoder().encodeToString(audioFile.readBytes())
            val isWav = audioFile.extension.equals("wav", ignoreCase = true)
            val audioFmt = if (isWav) "wav" else "mp4"
            val promptHint = if (courseKeywords.isNotBlank()) "请逐字转写课堂音频，注意术语：$courseKeywords" else "请准确逐字转写这段课堂音频。"
            val contentArr = JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "input_audio")
                    put("input_audio", JSONObject().apply {
                        put("data", "data:audio/$audioFmt;base64,$audioBase64")
                        put("format", audioFmt)
                    })
                })
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", promptHint)
                })
            }
            val payload = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", contentArr)
                    })
                })
            }
            val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            AiHttpSupport.client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("百炼 ASR HTTP ${resp.code}: ${raw.take(240)}")
                val text = JSONObject(raw)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
                return if (text.isBlank()) emptyList() else listOf(TranscriptSegment(0, text))
            }
        }

        return transcribeOpenAiCompatible(audioFile, settings, courseKeywords)
    }

    private suspend fun transcribeIflytek(
        audioFile: File,
        settings: AppSettings,
        courseKeywords: String
    ): List<TranscriptSegment> {
        val base = settings.asrBaseUrl.trim().trimEnd('/')
        if (base.contains("/v1") || base.contains("transcriptions")) {
            return transcribeOpenAiCompatible(audioFile, settings, courseKeywords)
        }

        val appId = settings.asrAppId.trim()
        val secretKey = settings.asrApiSecret.trim().ifBlank { settings.asrApiKey.trim() }
        if (appId.isBlank() || secretKey.isBlank()) {
            error("使用科大讯飞官方接口需要填写 AppID 与 SecretKey")
        }

        val ts = (System.currentTimeMillis() / 1000L).toString()
        val signa = computeIflytekSigna(appId, ts, secretKey)
        val fileNameEnc = URLEncoder.encode(audioFile.name, "UTF-8")
        val signaEnc = URLEncoder.encode(signa, "UTF-8")

        val uploadUrl = "$base/upload?appId=$appId&signa=$signaEnc&ts=$ts&fileSize=${audioFile.length()}&fileName=$fileNameEnc&duration=200"
        val uploadReq = Request.Builder()
            .url(uploadUrl)
            .post(audioFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val orderId = AiHttpSupport.client.newCall(uploadReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("讯飞上传 HTTP ${resp.code}: ${raw.take(200)}")
            val obj = JSONObject(raw)
            if (obj.optString("code") != "000000") {
                error("讯飞上传失败：${obj.optString("descInfo", raw)}")
            }
            obj.getJSONObject("content").getString("orderId")
        }

        val deadlineMs = System.currentTimeMillis() + ASYNC_POLL_WINDOW_MS
        var consecutiveErrors = 0
        while (System.currentTimeMillis() < deadlineMs) {
            delay(3000L)
            val qTs = (System.currentTimeMillis() / 1000L).toString()
            val qSigna = URLEncoder.encode(computeIflytekSigna(appId, qTs, secretKey), "UTF-8")
            val resultUrl = "$base/getResult?appId=$appId&signa=$qSigna&ts=$qTs&orderId=$orderId&resultType=transfer"
            val qReq = Request.Builder().url(resultUrl).post("".toRequestBody(null)).build()
            try {
                AiHttpSupport.client.newCall(qReq).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        if (resp.code in 500..599) {
                            throw IOException("讯飞查询暂不可用 HTTP ${resp.code}: ${raw.take(200)}")
                        }
                        error("讯飞查询 HTTP ${resp.code}: ${raw.take(200)}")
                    }
                    consecutiveErrors = 0
                    val (status, orderResult) = parseIflytekPollStatus(raw)
                    if (status == 4) {
                        return parseIflytekOrderResult(orderResult)
                    } else if (status == -1) {
                        error("讯飞转写任务失败：${raw.take(240)}")
                    }
                }
            } catch (e: IOException) {
                consecutiveErrors++
                if (consecutiveErrors >= MAX_CONSECUTIVE_POLL_ERRORS) throw e
                val backoffMs = minOf(16_000L, 1000L shl (consecutiveErrors - 1))
                delay(backoffMs)
            }
        }
        error("讯飞转写轮询超时（已等待 10 分钟），请稍后在笔记页重试")
    }

    private fun computeIflytekSigna(appId: String, ts: String, secretKey: String): String {
        val md5Bytes = MessageDigest.getInstance("MD5").digest((appId + ts).toByteArray(Charsets.UTF_8))
        val md5Hex = md5Bytes.joinToString("") { "%02x".format(it) }
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(secretKey.toByteArray(Charsets.UTF_8), "HmacSHA1"))
        val rawHmac = mac.doFinal(md5Hex.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(rawHmac)
    }

    private fun parseIflytekOrderResult(orderResultJson: String): List<TranscriptSegment> {
        if (orderResultJson.isBlank()) return emptyList()
        val resultObj = JSONObject(orderResultJson)
        val lattice = resultObj.optJSONArray("lattice") ?: return emptyList()
        val segments = mutableListOf<TranscriptSegment>()
        for (i in 0 until lattice.length()) {
            val item = lattice.getJSONObject(i)
            val json1Best = runCatching { JSONObject(item.optString("json_1best")) }.getOrNull() ?: continue
            val st = json1Best.optJSONObject("st") ?: continue
            val bgMs = st.optString("bg", "0").toIntOrNull() ?: 0
            val rt = st.optJSONArray("rt") ?: continue
            val sb = StringBuilder()
            for (j in 0 until rt.length()) {
                val ws = rt.getJSONObject(j).optJSONArray("ws") ?: continue
                for (k in 0 until ws.length()) {
                    val cw = ws.getJSONObject(k).optJSONArray("cw") ?: continue
                    if (cw.length() > 0) sb.append(cw.getJSONObject(0).optString("w"))
                }
            }
            val txt = sb.toString().trim()
            if (txt.isNotBlank()) segments.add(TranscriptSegment(bgMs / 1000, txt))
        }
        return segments
    }

    private fun parseOpenAiAsrResponse(raw: String): List<TranscriptSegment> {
        val json = JSONObject(raw)
        val segArr = json.optJSONArray("segments")
        if (segArr != null && segArr.length() > 0) {
            return (0 until segArr.length()).mapNotNull { i ->
                val obj = segArr.getJSONObject(i)
                val txt = obj.optString("text").trim()
                if (txt.isBlank()) null
                else TranscriptSegment(obj.optDouble("start", 0.0).toInt(), txt)
            }
        }
        val text = json.optString("text").trim()
        return if (text.isBlank()) emptyList() else listOf(TranscriptSegment(0, text))
    }
}
