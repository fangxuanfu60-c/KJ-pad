package com.kejipad.app.service

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import java.io.ByteArrayOutputStream

internal fun liveVoiceThreshold(enhanced: Boolean) = if (enhanced) 300 else 240

internal data class LivePcmSlice(val startSec: Int, val bytes: ByteArray)

/** Accumulates only samples meant for chunk-based live ASR, on the encoder thread. */
internal class PendingLivePcm(private val sampleRate: Int) {
    private val data = ByteArrayOutputStream()
    var startSec: Int? = null
        private set
    private var peak = 0

    val size: Int get() = data.size()

    fun append(bytes: ByteArray, length: Int, firstSample: Long, peakAbs: Int) {
        if (length <= 0) return
        if (startSec == null) startSec = (firstSample / sampleRate).toInt()
        data.write(bytes, 0, length)
        peak = maxOf(peak, peakAbs)
    }

    /** A sufficiently long quiet chunk is consumed without allocating a byte-array copy. */
    fun take(voiceThreshold: Int, minBytes: Int = 1): LivePcmSlice? {
        val start = startSec ?: return null
        if (size < minBytes) return null
        val result = if (peak > voiceThreshold) LivePcmSlice(start, data.toByteArray()) else null
        clear()
        return result
    }

    fun clear() {
        data.reset()
        startSec = null
        peak = 0
    }
}

internal const val MAX_QUEUED_LIVE_CHUNKS = 4

/** Keep the most recent classroom speech when live ASR falls behind; the M4A is independent. */
internal fun <T> boundedLiveChunks(onDiscard: (T) -> Unit): Channel<T> =
    Channel(MAX_QUEUED_LIVE_CHUNKS, BufferOverflow.DROP_OLDEST, onUndeliveredElement = onDiscard)
