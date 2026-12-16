package com.kejipad.app.ai

/** Keep one recognition window plus one lookahead sample for pauseBoundary. */
internal class LecturePcm private constructor(
    private val rate: Int,
    private val limit: Int,
    private val onSlice: (slice: FloatArray, startSec: Int, startSample: Long) -> Unit
) {
    constructor(rate: Int, limit: Int, emit: (FloatArray, Int) -> Unit) :
        this(rate, limit, { slice, startSec, _ -> emit(slice, startSec) })

    private val window = FloatArray(limit + 1)
    private var count = 0
    private var offset = 0L
    private var phase = 0L
    private var prev = 0f
    fun feed(data: ByteArray, size: Int, sourceRate: Int, channels: Int) {
        require(sourceRate > 0 && channels > 0 && size % (2 * channels) == 0)
        var i = 0
        while (i < size) {
            var sum = 0
            repeat(channels) {
                sum += (data[i].toInt() and 255) or (data[i + 1].toInt() shl 8)
                i += 2
            }
            val sample = sum / (32768f * channels)
            phase += rate
            while (phase >= sourceRate) {
                phase -= sourceRate
                window[count++] = sample + (prev - sample) * (phase.toFloat() / rate)
                if (count == window.size) drain(pauseBoundary(window, 0, limit, rate))
            }
            prev = sample
        }
    }
    private fun drain(n: Int) {
        require(n in 1..count)
        val slice = window.copyOf(n)
        val startSec = (offset / rate).toInt()
        val startSample = offset
        onSlice(slice, startSec, startSample)
        offset += n
        window.copyInto(window, 0, n, count)
        count -= n
    }
    fun finish() { if (count > 0) drain(count) }

    companion object {
        fun withOffset(
            rate: Int,
            limit: Int,
            onSlice: (slice: FloatArray, startSec: Int, startSample: Long) -> Unit
        ): LecturePcm = LecturePcm(rate, limit, onSlice)
    }
}
