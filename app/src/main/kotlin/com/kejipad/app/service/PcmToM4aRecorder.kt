package com.kejipad.app.service

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

class PcmToM4aRecorder(
    private val outM4aFile: File,
    private val chunkCacheDir: File,
    private val chunkDurationSecProvider: () -> Int,
    private val liveEnabledProvider: () -> Boolean,
    private val chunkFallbackEnabledProvider: () -> Boolean = { true },
    private val audioSourceModeProvider: () -> String = { "classroom_far" },
    private val audioEnhanceEnabledProvider: () -> Boolean = { true },
    private val bitRateBps: Int = 64_000,
    private val onPcmFrame: ((pcmBytes: ByteArray, length: Int) -> Unit)? = null,
    private val onAudioLevelPeak: ((peakAbs: Int) -> Unit)? = null,
    private val onChunkReady: (wavFile: File, chunkStartSec: Int) -> Unit,
    private val onManualCutReady: ((wavFile: File?, chunkStartSec: Int) -> Unit)? = null,
    private val onError: (Throwable) -> Unit = {}
) {
    private val sampleRate = 16_000
    private val channels = 1
    private val effectiveBitRate = bitRateBps.coerceIn(32_000, 128_000)

    companion object {
        fun resolveAudioSourcePriority(mode: String): List<Int> = when (mode) {
            "unprocessed" -> listOf(
                MediaRecorder.AudioSource.UNPROCESSED,
                MediaRecorder.AudioSource.CAMCORDER,
                MediaRecorder.AudioSource.MIC
            )
            "voice_recognition" -> listOf(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC
            )
            else -> listOf(
                MediaRecorder.AudioSource.CAMCORDER,
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                MediaRecorder.AudioSource.MIC
            )
        }
    }

    private var audioRecord: AudioRecord? = null
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private val rescue = AudioRescue(outM4aFile)

    @Volatile
    private var running = false
    @Volatile
    private var paused = false
    @Volatile
    private var manualCutRequested = false
    private var workerThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        // 清理残留实时切片临时 .wav 文件
        runCatching {
            chunkCacheDir.listFiles()?.filter { it.isFile && it.extension.equals("wav", ignoreCase = true) }?.forEach {
                it.delete()
            }
        }

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val sources = resolveAudioSourcePriority(audioSourceModeProvider())
        var rec: AudioRecord? = null
        for (src in sources) {
            val candidate = runCatching {
                AudioRecord(
                    src,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                rec = candidate
                break
            } else {
                runCatching { candidate?.release() }
            }
        }
        if (rec == null) return false

        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, effectiveBitRate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val mc = runCatching {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        }.getOrElse {
            rec.release()
            return false
        }

        val mx = runCatching {
            MediaMuxer(outM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }.getOrElse {
            runCatching { mc.stop(); mc.release() }
            rec.release()
            if (outM4aFile.exists() && outM4aFile.length() == 0L) {
                runCatching { outM4aFile.delete() }
            }
            return false
        }

        audioRecord = rec
        codec = mc
        muxer = mx
        trackIndex = -1
        muxerStarted = false
        running = true
        paused = false

        runCatching {
            rec.startRecording()
        }.onFailure {
            runCatching { mx.release() }
            runCatching { mc.stop(); mc.release() }
            runCatching { rec.release() }
            if (outM4aFile.exists() && outM4aFile.length() == 0L) {
                runCatching { outM4aFile.delete() }
            }
            return false
        }

        workerThread = thread(name = "KeJiPcmM4aEncoder") {
            encodeLoop(rec, mc, mx)
        }
        return true
    }

    fun setPaused(p: Boolean) {
        paused = p
    }

    /**
     * 立即请求将当前尚未满分片时长的内存 PCM 缓冲切出为临时 .wav 交给手动识问流程，
     * 不暂停也不打断底层 .m4a 编码写入。
     */
    fun requestManualCut() {
        if (!running) {
            onManualCutReady?.invoke(null, 0)
            return
        }
        manualCutRequested = true
    }

    fun stop() {
        running = false
        // Stop the capture first so a blocking read can return and the encoder can wrap up.
        runCatching { audioRecord?.stop() }
        runCatching { workerThread?.join(4000L) }
        workerThread = null
        runCatching { audioRecord?.release() }
        audioRecord = null
    }

    private fun encodeLoop(rec: AudioRecord, mc: MediaCodec, mx: MediaMuxer) {
        val readBuf = ByteArray(2048)
        val bufferInfo = MediaCodec.BufferInfo()
        val pendingPcm = PendingLivePcm(sampleRate)
        val audioProcessor = ClassroomAudioProcessor(sampleRateHz = sampleRate, cutoffHz = 90f)
        var consecutiveQuietFrames = 0
        var consecutiveReadErrors = 0
        var totalSamplesEncoded = 0L

        try {
            while (running) {
                val readBytes = rec.read(readBuf, 0, readBuf.size)
                if (!running) break
                if (readBytes < 0) {
                    consecutiveReadErrors++
                    if (consecutiveReadErrors >= 10) {
                        throw IllegalStateException("AudioRecord.read 连续失败（code=$readBytes）")
                    }
                    Thread.sleep(10L)
                    continue
                }
                if (readBytes == 0) {
                    Thread.sleep(5L)
                    continue
                }
                consecutiveReadErrors = 0

                if (paused) {
                    if (manualCutRequested) {
                        manualCutRequested = false
                        val emitStart = pendingPcm.startSec ?: (totalSamplesEncoded / sampleRate).toInt()
                        val slice = pendingPcm.take(minBytes = sampleRate * 2, voiceThreshold = 220)
                        pendingPcm.clear()
                        consecutiveQuietFrames = 0
                        val wav = slice?.let { writeTempWav(it.bytes, prefix = "manual_") }
                        onManualCutReady?.invoke(wav, emitStart)
                    }
                    Thread.sleep(20L)
                    continue
                }

                val sampleCount = readBytes / 2
                val enhanceActive = audioEnhanceEnabledProvider()
                val localPeak = if (enhanceActive) {
                    audioProcessor.processInPlace(readBuf, readBytes, applyAgcAndLimiter = true).peak
                } else {
                    var peak = 0
                    for (i in 0 until sampleCount) {
                        val lo = readBuf[i * 2].toInt() and 0xFF
                        val hi = readBuf[i * 2 + 1].toInt()
                        val absVal = kotlin.math.abs((hi shl 8) or lo)
                        if (absVal > peak) peak = absVal
                    }
                    peak
                }
                onAudioLevelPeak?.invoke(localPeak)

                // 送入 AAC 编码器（经端侧 90Hz 去底噪与 AGC 增强后编码，回放更清晰）
                val ptsUs = totalSamplesEncoded * 1_000_000L / sampleRate
                feedCodec(mc, mx, bufferInfo, readBuf, readBytes, ptsUs, 0)
                drainCodec(mc, mx, bufferInfo, endOfStream = false)
                totalSamplesEncoded += sampleCount

                // 实时速记：推送经 90Hz 去低频+AGC 均匀提音后的 PCM 帧，提升远场后排识别率
                if (liveEnabledProvider()) {
                    onPcmFrame?.invoke(readBuf, readBytes)
                    if (chunkFallbackEnabledProvider()) {
                        pendingPcm.append(readBuf, readBytes, totalSamplesEncoded - sampleCount, localPeak)
                        if (manualCutRequested) {
                            manualCutRequested = false
                            val emitStart = pendingPcm.startSec ?: (totalSamplesEncoded / sampleRate).toInt()
                            val slice = pendingPcm.take(
                                minBytes = sampleRate * 2, voiceThreshold = if (enhanceActive) 220 else 180
                            )
                            if (pendingPcm.size == 0) consecutiveQuietFrames = 0
                            val wav = slice?.let { writeTempWav(it.bytes, prefix = "manual_") }
                            onManualCutReady?.invoke(wav, emitStart)
                        } else {
                            val targetSec = chunkDurationSecProvider().coerceIn(15, 180)
                            val targetBytes = targetSec * sampleRate * 2
                            val maxBytes = (targetSec + 6) * sampleRate * 2

                            if (pendingPcm.size >= targetBytes) {
                                val quietFloor = if (enhanceActive) 300 else 220
                                if (localPeak < quietFloor) {
                                    consecutiveQuietFrames++
                                } else {
                                    consecutiveQuietFrames = 0
                                }
                                val foundNaturalPause = consecutiveQuietFrames >= 5 // 约 320ms 语音停顿
                                val reachedHardLimit = pendingPcm.size >= maxBytes
                                if (foundNaturalPause || reachedHardLimit) {
                                    val slice = pendingPcm.take(voiceThreshold = liveVoiceThreshold(enhanceActive))
                                    consecutiveQuietFrames = 0
                                    slice?.let { part -> writeTempWav(part.bytes)?.let { onChunkReady(it, part.startSec) } }
                                }
                            } else {
                                consecutiveQuietFrames = 0
                            }
                        }
                    } else {
                        pendingPcm.clear()
                        consecutiveQuietFrames = 0
                        if (manualCutRequested) {
                            manualCutRequested = false
                            onManualCutReady?.invoke(null, (totalSamplesEncoded / sampleRate).toInt())
                        }
                    }
                } else {
                    pendingPcm.clear()
                    consecutiveQuietFrames = 0
                    if (manualCutRequested) {
                        manualCutRequested = false
                        onManualCutReady?.invoke(null, (totalSamplesEncoded / sampleRate).toInt())
                    }
                }
            }

            // Hand off the final voiced samples before the service starts draining the channel.
            // A WAV/queue failure must not interrupt finalization of the primary M4A.
            if (liveEnabledProvider() && chunkFallbackEnabledProvider()) {
                runCatching {
                    pendingPcm.take(voiceThreshold = liveVoiceThreshold(audioEnhanceEnabledProvider()))?.let { part ->
                        writeTempWav(part.bytes)?.let { onChunkReady(it, part.startSec) }
                    }
                }
            }

            // 发送 EOS 并刷出尾部帧
            val eosPtsUs = totalSamplesEncoded * 1_000_000L / sampleRate
            feedCodec(mc, mx, bufferInfo, ByteArray(0), 0, eosPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            drainCodec(mc, mx, bufferInfo, endOfStream = true)
        } catch (e: Exception) {
            if (running) {
                running = false
                onError(e)
            }
        } finally {
            if (manualCutRequested) {
                manualCutRequested = false
                onManualCutReady?.invoke(null, pendingPcm.startSec ?: (totalSamplesEncoded / sampleRate).toInt())
            }
            runCatching { mc.stop() }
            runCatching { mc.release() }
            val sealedAudio = muxerStarted && runCatching { mx.stop() }.isSuccess
            rescue.finish(sealedAudio)
            runCatching { mx.release() }
            codec = null
            muxer = null
            if (outM4aFile.exists() && outM4aFile.length() == 0L) {
                runCatching { outM4aFile.delete() }
            }
        }
    }

    private fun feedCodec(
        mc: MediaCodec,
        mx: MediaMuxer,
        info: MediaCodec.BufferInfo,
        data: ByteArray,
        len: Int,
        ptsUs: Long,
        flags: Int
    ) {
        val isEos = (flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
        val maxRetries = if (isEos) 40 else 8
        for (attempt in 0 until maxRetries) {
            val inIdx = mc.dequeueInputBuffer(10_000L)
            if (inIdx >= 0) {
                val buf = mc.getInputBuffer(inIdx) ?: return
                buf.clear()
                if (len > 0) buf.put(data, 0, len)
                mc.queueInputBuffer(inIdx, 0, len, ptsUs, flags)
                return
            }
            if (inIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                drainCodec(mc, mx, info, endOfStream = false)
            } else {
                break
            }
        }
    }

    private fun drainCodec(mc: MediaCodec, mx: MediaMuxer, info: MediaCodec.BufferInfo, endOfStream: Boolean) {
        val timeout = if (endOfStream) 10_000L else 0L
        var eosTryAgainCount = 0
        while (true) {
            val outIdx = mc.dequeueOutputBuffer(info, timeout)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    eosTryAgainCount++
                    // 累计约 2 秒（200 * 10ms）未收到 EOS 强制跳出，防止死循环损坏 .m4a
                    if (eosTryAgainCount >= 200) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = mx.addTrack(mc.outputFormat)
                        mx.start()
                        muxerStarted = true
                    }
                }
                outIdx >= 0 -> {
                    eosTryAgainCount = 0
                    val outBuf: ByteBuffer? = mc.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val copy = outBuf.duplicate()
                        mx.writeSampleData(trackIndex, outBuf, info)
                        rescue.append(copy)
                    }
                    val eos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    mc.releaseOutputBuffer(outIdx, false)
                    if (eos) break
                }
                else -> break
            }
        }
    }

    private fun writeTempWav(pcmBytes: ByteArray, prefix: String = "live_"): File? {
        return runCatching {
            chunkCacheDir.mkdirs()
            val wav = File(chunkCacheDir, "${prefix}${System.currentTimeMillis()}.wav")
            FileOutputStream(wav).use { fos ->
                fos.write(buildWavHeader(pcmBytes.size, sampleRate, channels, 16))
                fos.write(pcmBytes)
            }
            wav
        }.getOrNull()
    }

    private fun buildWavHeader(pcmLen: Int, sampleRate: Int, channels: Int, bits: Int): ByteArray {
        val byteRate = sampleRate * channels * bits / 8
        val totalDataLen = pcmLen + 36
        val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray())
        bb.putInt(totalDataLen)
        bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray())
        bb.putInt(16)
        bb.putShort(1.toShort())
        bb.putShort(channels.toShort())
        bb.putInt(sampleRate)
        bb.putInt(byteRate)
        bb.putShort((channels * bits / 8).toShort())
        bb.putShort(bits.toShort())
        bb.put("data".toByteArray())
        bb.putInt(pcmLen)
        return bb.array()
    }
}
