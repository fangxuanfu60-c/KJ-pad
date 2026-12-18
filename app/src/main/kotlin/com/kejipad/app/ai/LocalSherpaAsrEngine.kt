package com.kejipad.app.ai

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflinePunctuation
import com.k2fsa.sherpa.onnx.OfflinePunctuationConfig
import com.k2fsa.sherpa.onnx.OfflinePunctuationModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.kejipad.app.model.TranscriptSegment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit

data class OfflineModelReadyFiles(
    val rootDir: File,
    val modelFile: File,
    val tokensFile: File,
    val totalBytes: Long
)

enum class OfflineDownloadPhase {
    IDLE,
    DOWNLOADING,
    EXTRACTING,
    READY,
    ERROR
}

data class OfflineModelDownloadState(
    val phase: OfflineDownloadPhase = OfflineDownloadPhase.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val message: String = "",
    val modelDirPath: String = ""
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * 端侧离线免费语音识别引擎（Sherpa-ONNX + SenseVoice-small int8）：
 * - 非强制安装：APK 仅含轻量推理运行时，约 228 MB 权重按需在设置页下载，支持自定义镜像与一键卸载；
 * - 支持 WAV 快速直读与 M4A/AAC/MP3 MediaCodec 解码重采样至 16kHz 单声道；
 * - 长音频按 25 秒安全滑窗分段推理并附精确 [MM:SS] 时间戳。
 */
object LocalSherpaAsrEngine {

    const val DEFAULT_SENSEVOICE_INT8_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2"

    const val DEFAULT_PUNCT_INT8_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/punctuation-models/sherpa-onnx-punct-ct-transformer-zh-en-vocab272727-2024-04-12-int8.tar.bz2"


    private const val MODEL_SUBDIR = "offline_asr/sensevoice-int8"
    private const val PUNCT_SUBDIR = "offline_asr/punct-ct-int8"
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val CHUNK_SECONDS = 25
    private const val MIN_MODEL_BYTES = 10L * 1024L * 1024L
    private const val MIN_PUNCT_MODEL_BYTES = 5L * 1024L * 1024L

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recognizerLock = Any()
    private val punctLock = Any()

    @Volatile
    private var cachedModelPath: String = ""

    @Volatile
    private var cachedRecognizer: OfflineRecognizer? = null

    @Volatile
    private var cachedPunctModelPath: String = ""

    @Volatile
    private var cachedPunctuator: OfflinePunctuation? = null

    @Volatile
    private var activeDownloadJob: Job? = null

    @Volatile
    private var activePunctDownloadJob: Job? = null

    private val _downloadState = MutableStateFlow(OfflineModelDownloadState())
    val downloadState: StateFlow<OfflineModelDownloadState> = _downloadState.asStateFlow()

    private val _punctDownloadState = MutableStateFlow(OfflineModelDownloadState())
    val punctDownloadState: StateFlow<OfflineModelDownloadState> = _punctDownloadState.asStateFlow()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    // The one plain transport is only for two pre-pinned, unauthenticated model files.
    private val pinnedMirrorClient = downloadClient.newBuilder()
        .proxy(java.net.Proxy.NO_PROXY)
        .cookieJar(okhttp3.CookieJar.NO_COOKIES)
        .authenticator(okhttp3.Authenticator.NONE)
        .proxyAuthenticator(okhttp3.Authenticator.NONE)
        .addInterceptor { chain ->
            OfflineModelArchive.checkedUrl(chain.request().url.toString(), chain.request().url.toString())
            val req = chain.request()
            if (req.url.isHttps || req.method != "GET" || req.header("Authorization") != null ||
                req.header("Cookie") != null || req.header("Proxy-Authorization") != null) {
                throw java.io.IOException("固定模型镜像不允许凭据或其他请求")
            }
            chain.proceed(req)
        }
        .build()

    fun defaultModelDir(context: Context): File = File(context.filesDir, MODEL_SUBDIR)

    fun defaultPunctDir(context: Context): File = File(context.filesDir, PUNCT_SUBDIR)

    fun resolveReadyPunctModelFile(dir: File): File? {
        if (!dir.exists() || !dir.isDirectory) return null
        val candidates = collectFilesDepth2(dir)
        return candidates
            .filter { f ->
                val name = f.name.lowercase()
                name.endsWith(".onnx") && (name.contains("int8") || name == "model.onnx") && f.length() >= MIN_PUNCT_MODEL_BYTES
            }
            .sortedByDescending { it.name.lowercase().contains("int8") }
            .firstOrNull()
            ?: candidates.firstOrNull { it.name.lowercase().endsWith(".onnx") && it.length() >= MIN_PUNCT_MODEL_BYTES }
    }

    /**
     * 根据 SenseVoice 模型目录向上最多两级查找同级 `punct-ct-int8`（或子目录 `punct`）内的标点恢复 ONNX 文件。
     */
    fun resolveReadyPunctModelFileFromAsrDir(asrDir: File): File? {
        val searchCandidates = buildList {
            add(File(asrDir, "punct"))
            asrDir.parentFile?.let { p1 ->
                add(File(p1, "punct-ct-int8"))
                p1.parentFile?.let { p2 -> add(File(p2, "punct-ct-int8")) }
            }
        }
        return searchCandidates.firstNotNullOfOrNull { resolveReadyPunctModelFile(it) }
    }

    /**
     * 在给定目录（含最多 2 层子目录）中定位合法的 SenseVoice ONNX 权重与 tokens.txt。
     */
    fun resolveReadyModelFiles(dir: File): OfflineModelReadyFiles? {
        if (!dir.exists() || !dir.isDirectory) return null
        val candidates = collectFilesDepth2(dir)
        val modelFile = candidates
            .filter { f ->
                val name = f.name.lowercase()
                name.endsWith(".onnx") && (name.contains("int8") || name == "model.onnx") && f.length() >= MIN_MODEL_BYTES
            }
            .sortedByDescending { it.name.lowercase().contains("int8") }
            .firstOrNull()
            ?: candidates.firstOrNull { it.name.lowercase().endsWith(".onnx") && it.length() >= MIN_MODEL_BYTES }
            ?: return null

        val tokensFile = File(modelFile.parentFile, "tokens.txt").takeIf { it.exists() && it.length() > 100L }
            ?: candidates.firstOrNull { it.name.equals("tokens.txt", ignoreCase = true) && it.length() > 100L }
            ?: return null

        val totalSize = modelFile.length() + tokensFile.length()
        return OfflineModelReadyFiles(
            rootDir = modelFile.parentFile ?: dir,
            modelFile = modelFile,
            tokensFile = tokensFile,
            totalBytes = totalSize
        )
    }

    private fun collectFilesDepth2(root: File): List<File> {
        val result = mutableListOf<File>()
        root.listFiles()?.forEach { f1 ->
            if (f1.isFile) {
                result.add(f1)
            } else if (f1.isDirectory) {
                f1.listFiles()?.forEach { f2 ->
                    if (f2.isFile) result.add(f2)
                    else if (f2.isDirectory) {
                        f2.listFiles()?.filter { it.isFile }?.let { result.addAll(it) }
                    }
                }
            }
        }
        return result
    }

    fun startDownloadModel(
        context: Context,
        downloadUrl: String = DEFAULT_SENSEVOICE_INT8_URL,
        useMainlandMirror: Boolean = false,
        onReady: (String) -> Unit = {}
    ) {
        if (activeDownloadJob?.isActive == true) return
        val pinnedMirror = OfflineModelArchive.MAINLAND_SENSEVOICE_URL.takeIf { useMainlandMirror }
        val cleanUrl = pinnedMirror ?: downloadUrl.trim().ifBlank { DEFAULT_SENSEVOICE_INT8_URL }
        val appCtx = context.applicationContext
        activeDownloadJob = launchTarBz2Download(
            cleanUrl = cleanUrl,
            targetDir = defaultModelDir(appCtx),
            expectedSha256 = OfflineModelArchive.SENSEVOICE_SHA256,
            pinnedHttpUrl = pinnedMirror,
            tmpArchive = File(appCtx.cacheDir, "sensevoice_${UUID.randomUUID()}.tar.bz2"),
            tmpExtractDir = File(appCtx.filesDir, "${MODEL_SUBDIR}_tmp_${UUID.randomUUID()}"),
            stateFlow = _downloadState,
            connectingMsg = "正在连接模型源并拉取 SenseVoice-small (int8)…",
            extractingMsg = "下载完成，正在解压 SenseVoice ONNX 权重文件…",
            verifyAndSummarize = { dir ->
                val verified = resolveReadyModelFiles(dir)
                    ?: error("压缩包内未找到有效的 model.int8.onnx 与 tokens.txt")
                verified.totalBytes
            },
            readyMessage = { totalBytes -> "SenseVoice-small 离线模型已就绪（${formatMb(totalBytes)}）" },
            resolveFinalDir = { targetDir ->
                resolveReadyModelFiles(targetDir)?.rootDir ?: targetDir
            },
            onReady = onReady
        )
    }

    fun startDownloadPunctModel(
        context: Context,
        downloadUrl: String = DEFAULT_PUNCT_INT8_URL,
        useMainlandMirror: Boolean = false,
        onReady: (String) -> Unit = {}
    ) {
        if (activePunctDownloadJob?.isActive == true) return
        val pinnedMirror = OfflineModelArchive.MAINLAND_PUNCT_URL.takeIf { useMainlandMirror }
        val cleanUrl = pinnedMirror ?: downloadUrl.trim().ifBlank { DEFAULT_PUNCT_INT8_URL }
        val appCtx = context.applicationContext
        activePunctDownloadJob = launchTarBz2Download(
            cleanUrl = cleanUrl,
            targetDir = defaultPunctDir(appCtx),
            expectedSha256 = OfflineModelArchive.PUNCT_SHA256,
            pinnedHttpUrl = pinnedMirror,
            tmpArchive = File(appCtx.cacheDir, "punct_${UUID.randomUUID()}.tar.bz2"),
            tmpExtractDir = File(appCtx.filesDir, "${PUNCT_SUBDIR}_tmp_${UUID.randomUUID()}"),
            stateFlow = _punctDownloadState,
            connectingMsg = "正在连接模型源并拉取离线标点模型 (ct-transformer int8)…",
            extractingMsg = "下载完成，正在解压 ct-transformer ONNX 标点权重…",
            verifyAndSummarize = { dir ->
                val punctFile = resolveReadyPunctModelFile(dir)
                    ?: error("压缩包内未找到有效的标点 model.int8.onnx 文件")
                punctFile.length()
            },
            readyMessage = { totalBytes -> "离线标点模型已就绪（${formatMb(totalBytes)}）" },
            resolveFinalDir = { targetDir ->
                resolveReadyPunctModelFile(targetDir)?.parentFile ?: targetDir
            },
            onReady = onReady
        )
    }

    private fun openModelDownload(value: String, pinnedHttpUrl: String?): okhttp3.Response {
        val initial = OfflineModelArchive.checkedUrl(value, pinnedHttpUrl)
        var current = initial
        repeat(6) {
            val client = if (initial.isHttps) downloadClient else pinnedMirrorClient
            val response = client.newCall(Request.Builder().url(current).header("Accept-Encoding", "identity").build()).execute()
            if (response.code !in 300..399) return response
            val location = response.use { it.header("Location").orEmpty() }
            check(location.isNotBlank()) { "模型下载重定向缺少地址" }
            current = OfflineModelArchive.checkedRedirect(initial, current, location)
        }
        error("模型下载重定向次数过多")
    }

    private fun launchTarBz2Download(
        cleanUrl: String,
        targetDir: File,
        expectedSha256: String,
        pinnedHttpUrl: String?,
        tmpArchive: File,
        tmpExtractDir: File,
        stateFlow: MutableStateFlow<OfflineModelDownloadState>,
        connectingMsg: String,
        extractingMsg: String,
        verifyAndSummarize: (File) -> Long,
        readyMessage: (Long) -> String,
        resolveFinalDir: (File) -> File,
        onReady: (String) -> Unit
    ): Job = downloadScope.launch {
        try {
            if (targetDir.exists()) {
                val alreadyReady = runCatching { verifyAndSummarize(targetDir) }.getOrNull()
                    ?: error("现有模型目录无法识别；不会自动覆盖，请先检查本地目录")
                val installed = resolveFinalDir(targetDir)
                stateFlow.value = OfflineModelDownloadState(
                    phase = OfflineDownloadPhase.READY, downloadedBytes = alreadyReady,
                    totalBytes = alreadyReady, message = readyMessage(alreadyReady),
                    modelDirPath = installed.absolutePath
                )
                onReady(installed.absolutePath)
                return@launch
            }
            stateFlow.value = OfflineModelDownloadState(
                phase = OfflineDownloadPhase.DOWNLOADING,
                message = connectingMsg
            )
            openModelDownload(cleanUrl, pinnedHttpUrl).use { resp ->
                if (!resp.isSuccessful) {
                    error("模型下载 HTTP ${resp.code}，请尝试手动切换下载源")
                }
                val body = resp.body ?: error("模型响应体为空")
                val total = body.contentLength().coerceAtLeast(0L)
                require(total <= OfflineModelArchive.MAX_DOWNLOAD_BYTES) { "模型下载大小超限" }
                var readTotal = 0L
                var lastEmit = 0L
                tmpArchive.parentFile?.mkdirs()
                FileOutputStream(tmpArchive).use { fos ->
                    body.byteStream().use { inp ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            if (!isActive) throw CancellationException("用户取消下载")
                            val n = inp.read(buf)
                            if (n <= 0) break
                            require(readTotal <= OfflineModelArchive.MAX_DOWNLOAD_BYTES - n) { "模型下载大小超限" }
                            fos.write(buf, 0, n)
                            readTotal += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 200L) {
                                lastEmit = now
                                stateFlow.value = OfflineModelDownloadState(
                                    phase = OfflineDownloadPhase.DOWNLOADING,
                                    downloadedBytes = readTotal,
                                    totalBytes = total,
                                    message = formatDownloadProgress(readTotal, total)
                                )
                            }
                        }
                    }
                }
            }

            stateFlow.value = OfflineModelDownloadState(
                phase = OfflineDownloadPhase.EXTRACTING,
                downloadedBytes = tmpArchive.length(),
                totalBytes = tmpArchive.length(),
                message = extractingMsg
            )
            val pinnedContents = if (pinnedHttpUrl == OfflineModelArchive.MAINLAND_SENSEVOICE_URL) {
                OfflineModelArchive.senseVoiceMirrorPins()
            } else null
            OfflineModelArchive.verifyAndExtract(tmpArchive, tmpExtractDir, expectedSha256, pinnedContents) {
                coroutineContext.ensureActive()
            }

            val verifiedBytes = verifyAndSummarize(tmpExtractDir)

            coroutineContext.ensureActive()
            targetDir.parentFile?.mkdirs()
            Files.move(tmpExtractDir.toPath(), targetDir.toPath())
            val finalDir = resolveFinalDir(targetDir)
            stateFlow.value = OfflineModelDownloadState(
                phase = OfflineDownloadPhase.READY,
                downloadedBytes = verifiedBytes,
                totalBytes = verifiedBytes,
                message = readyMessage(verifiedBytes),
                modelDirPath = finalDir.absolutePath
            )
            onReady(finalDir.absolutePath)
        } catch (ce: CancellationException) {
            runCatching { tmpExtractDir.deleteRecursively() }
            stateFlow.value = OfflineModelDownloadState(
                phase = OfflineDownloadPhase.IDLE,
                message = "已取消模型下载"
            )
        } catch (t: Throwable) {
            runCatching { tmpExtractDir.deleteRecursively() }
            stateFlow.value = OfflineModelDownloadState(
                phase = OfflineDownloadPhase.ERROR,
                message = "下载或解压失败：${t.message ?: "网络异常"}"
            )
        } finally {
            runCatching { if (tmpArchive.exists()) tmpArchive.delete() }
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }

    fun cancelPunctDownload() {
        activePunctDownloadJob?.cancel()
        activePunctDownloadJob = null
    }

    fun deleteDownloadedModel(context: Context, customDirPath: String = ""): Boolean {
        cancelDownload()
        releaseCachedRecognizer()
        val deletedDefault = runCatching {
            val d = defaultModelDir(context)
            if (d.exists()) d.deleteRecursively() else true
        }.getOrDefault(false)
        if (customDirPath.isNotBlank()) {
            val custom = File(customDirPath)
            if (custom.exists() && custom.absolutePath.startsWith(context.filesDir.absolutePath)) {
                runCatching { custom.deleteRecursively() }
            }
        }
        _downloadState.value = OfflineModelDownloadState(
            phase = OfflineDownloadPhase.IDLE,
            message = "已卸载离线语音模型并释放本地空间"
        )
        return deletedDefault
    }

    fun deleteDownloadedPunctModel(context: Context): Boolean {
        cancelPunctDownload()
        releaseCachedPunctuator()
        val deleted = runCatching {
            val d = defaultPunctDir(context)
            if (d.exists()) d.deleteRecursively() else true
        }.getOrDefault(false)
        _punctDownloadState.value = OfflineModelDownloadState(
            phase = OfflineDownloadPhase.IDLE,
            message = "已卸载离线标点模型并释放本地空间"
        )
        return deleted
    }

    fun releaseCachedRecognizer() {
        synchronized(recognizerLock) {
            runCatching { cachedRecognizer?.release() }
            cachedRecognizer = null
            cachedModelPath = ""
        }
        releaseCachedPunctuator()
    }

    fun releaseCachedPunctuator() {
        synchronized(punctLock) {
            runCatching { cachedPunctuator?.release() }
            cachedPunctuator = null
            cachedPunctModelPath = ""
        }
    }

    private fun getOrCreateRecognizer(files: OfflineModelReadyFiles, language: String): OfflineRecognizer {
        synchronized(recognizerLock) {
            val existing = cachedRecognizer
            if (existing != null && cachedModelPath == files.modelFile.absolutePath + "|" + language) {
                return existing
            }
            runCatching { existing?.release() }
            val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
            val senseVoice = OfflineSenseVoiceModelConfig(
                model = files.modelFile.absolutePath,
                language = language,
                useInverseTextNormalization = true
            )
            val modelCfg = OfflineModelConfig(
                senseVoice = senseVoice,
                tokens = files.tokensFile.absolutePath,
                numThreads = threads,
                debug = false,
                provider = "cpu"
            )
            val recCfg = OfflineRecognizerConfig(modelConfig = modelCfg)
            val created = OfflineRecognizer(assetManager = null, config = recCfg)
            cachedRecognizer = created
            cachedModelPath = files.modelFile.absolutePath + "|" + language
            return created
        }
    }

    private fun getOrCreatePunctuator(punctModelFile: File): OfflinePunctuation {
        synchronized(punctLock) {
            val existing = cachedPunctuator
            if (existing != null && cachedPunctModelPath == punctModelFile.absolutePath) {
                return existing
            }
            runCatching { existing?.release() }
            val modelCfg = OfflinePunctuationModelConfig(
                ctTransformer = punctModelFile.absolutePath,
                numThreads = 2,
                debug = false,
                provider = "cpu"
            )
            val created = OfflinePunctuation(
                assetManager = null,
                config = OfflinePunctuationConfig(model = modelCfg)
            )
            cachedPunctuator = created
            cachedPunctModelPath = punctModelFile.absolutePath
            return created
        }
    }

    /**
     * 使用端侧 SenseVoice 离线识别完整音频文件（支持 .wav 与 .m4a/.aac/.mp3），返回带时间戳分段文本。
     */
    suspend fun transcribeAudioFile(
        modelDir: File,
        audioFile: File,
        language: String = "auto",
        onProgress: (Int) -> Unit = {},
        checkpoint: File? = null,
        onBlankPart: (Int) -> Unit = {},
        onBlankRange: ((BlankAsrRange) -> Unit)? = null
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val ready = resolveReadyModelFiles(modelDir)
            ?: error("端侧离线语音模型未下载或目录无效，请前往「设置 → 语音转文字 ASR」下载 SenseVoice 模型")
        if (!audioFile.exists() || audioFile.length() == 0L) {
            error("音频文件不存在或为空：${audioFile.name}")
        }
        val context = coroutineContext
        val segments = mutableListOf<TranscriptSegment>()
        val cache = checkpoint?.let { LectureParts(it) }
        val source = if (cache == null) "" else audioFingerprint(audioFile)
        val engine = "local-v2:$language:${ready.modelFile.path}:${ready.modelFile.lastModified()}"
        val pcm = LecturePcm.withOffset(
            TARGET_SAMPLE_RATE,
            TARGET_SAMPLE_RATE * CHUNK_SECONDS
        ) { slice, startSec, startSample ->
                context.ensureActive()
                val endSec = startSec + (slice.size / TARGET_SAMPLE_RATE).coerceAtLeast(1)
                if (computeSliceRms(slice) < SILENCE_RMS_THRESHOLD) {
                    onBlankRange?.invoke(BlankAsrRange(startSec, endSec, silent = true))
                    onProgress(endSec)
                    return@withOffset
                }
                fun infer(): String = synchronized(recognizerLock) {
                    val recognizer = getOrCreateRecognizer(ready, language.takeIf { it in listOf("zh", "en") } ?: "auto")
                    val punctuator = resolveReadyPunctModelFileFromAsrDir(ready.rootDir)
                        ?: resolveReadyPunctModelFileFromAsrDir(modelDir)
                    val punctEngine = punctuator?.let { pf -> runCatching { getOrCreatePunctuator(pf) }.getOrNull() }
                    val stream = recognizer.createStream()
                    try {
                        stream.acceptWaveform(slice, TARGET_SAMPLE_RATE)
                        recognizer.decode(stream)
                        val rawText = recognizer.getResult(stream).text.trim()
                        val cleaned = cleanSenseVoiceOutput(rawText)
                        val finalOutput = if (cleaned.isNotBlank() && punctEngine != null) {
                            runCatching { punctEngine.addPunctuation(cleaned).trim().ifBlank { cleaned } }
                                .getOrDefault(cleaned)
                        } else {
                            cleaned
                        }
                        finalOutput
                    } finally {
                        runCatching { stream.release() }
                    }
                }
                val sliceKey = "pcm:$startSample:${slice.size}:${sliceContentHash(slice)}"
                val text = cache?.loadOrGenerate(source, sliceKey, engine, acceptEmpty = true, generate = ::infer) ?: infer()
                if (text.isNotBlank()) {
                    val last = segments.lastOrNull()
                    val safeSec = if (last != null && startSec < last.timeSec) last.timeSec else startSec
                    if (last == null || last.text != text || safeSec - last.timeSec > 5) {
                        segments.add(TranscriptSegment(safeSec, text))
                    }
                } else {
                    onBlankPart(startSec)
                    onBlankRange?.invoke(BlankAsrRange(startSec, endSec, silent = false))
                }
                onProgress(endSec)
        }
        if (audioFile.extension.equals("wav", true)) {
            decodeWav(audioFile, pcm)
        } else decodeCompressedAudio(audioFile, pcm) { context.ensureActive() }
        pcm.finish()
        segments
    }

    internal fun cleanSenseVoiceOutput(raw: String): String {
        return raw
            .replace(Regex("<\\|[^|]+\\|>"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    internal fun pcm16LeBytesToMono16kFloat(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int
    ): FloatArray {
        val ch = channels.coerceAtLeast(1)
        val frameBytes = ch * 2
        val totalFrames = pcmBytes.size / frameBytes
        if (totalFrames <= 0) return FloatArray(0)
        val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        val mono = FloatArray(totalFrames)
        for (i in 0 until totalFrames) {
            var acc = 0f
            for (c in 0 until ch) {
                acc += bb.getShort(i * frameBytes + c * 2).toFloat() / 32768f
            }
            mono[i] = (acc / ch).coerceIn(-1f, 1f)
        }
        if (sampleRate == TARGET_SAMPLE_RATE || sampleRate <= 0) return mono
        val outLen = ((totalFrames.toLong() * TARGET_SAMPLE_RATE) / sampleRate).toInt().coerceAtLeast(1)
        val resampled = FloatArray(outLen)
        val ratio = sampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, totalFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, totalFrames - 1)
            val frac = (srcPos - idx0).toFloat()
            resampled[i] = mono[idx0] * (1f - frac) + mono[idx1] * frac
        }
        return resampled
    }

    private fun decodeWav(file: File, pcm: LecturePcm) {
        java.io.RandomAccessFile(file, "r").use { input ->
            fun intLE() = Integer.reverseBytes(input.readInt())
            input.seek(12)
            var rate = 0
            var channels = 0
            while (input.filePointer + 8 <= input.length()) {
                val tag = input.readInt()
                val size = intLE().toLong() and 0xffffffffL
                val start = input.filePointer
                if (tag == 0x666d7420) {
                    require(size >= 16 && input.readUnsignedShort() == 256) { "仅支持 PCM WAV" }
                    channels = java.lang.Short.reverseBytes(input.readShort()).toInt()
                    rate = intLE()
                    input.skipBytes(6)
                    require(input.readUnsignedShort() == 4096) { "仅支持 16 位 WAV" }
                } else if (tag == 0x64617461) {
                    require(channels in 1..32 && rate > 0)
                    val bytes = ByteArray(4096 * channels * 2)
                    var left = minOf(size, input.length() - start)
                    while (left > 0) {
                        val n = minOf(left, bytes.size.toLong()).toInt()
                        input.readFully(bytes, 0, n)
                        pcm.feed(bytes, n, rate, channels)
                        left -= n
                    }
                    return
                }
                input.seek(start + size + size % 2)
            }
            error("缺少 WAV 数据")
        }
    }

    private fun decodeCompressedAudio(audioFile: File, pcm: LecturePcm, checkActive: () -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(audioFile.absolutePath)
            var trackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIdx = i
                    format = f
                    break
                }
            }
            if (trackIdx < 0 || format == null) error("音频文件中未找到有效音轨")
            extractor.selectTrack(trackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("无法识别音频编码格式")
            var outSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else TARGET_SAMPLE_RATE
            var outChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            var stalls = 0
            val info = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false

            while (!sawOutputEos) {
                checkActive()
                check(++stalls < 1500) { "音频解码超时" }
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                stalls = 0
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            stalls = 0
                            pcm.feed(chunk, chunk.size, outSampleRate, outChannels)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val nf = codec.outputFormat
                        if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) outSampleRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) outChannels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }

        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun formatDownloadProgress(done: Long, total: Long): String {
        return if (total > 0L) {
            val pct = ((done * 100L) / total).toInt().coerceIn(0, 100)
            "正在下载模型：$pct%（${formatMb(done)} / ${formatMb(total)}）"
        } else {
            "正在下载模型：${formatMb(done)}"
        }
    }

    fun formatMb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f))
}

// Keep absolute sample offsets. Pick a sustained low-energy window near the end.
internal fun pauseBoundary(samples: FloatArray, start: Int, limit: Int, rate: Int): Int {
    val hard = minOf(start + limit, samples.size)
    if (hard == samples.size) return hard
    val frame = (rate / 5).coerceAtLeast(1)
    val first = maxOf(start + limit / 2, hard - 6 * rate)
    var best = hard
    var minimum = Double.MAX_VALUE
    var sum = 0.0
    var count = 0
    for (i in hard - frame downTo first step frame) {
        var energy = 0.0
        for (j in i until i + frame) energy += samples[j] * samples[j]
        if (energy < minimum) { minimum = energy; best = i + frame / 2 }
        sum += energy
        count++
    }
    return if (minimum * count < sum * 0.25) best else hard
}
