
package com.kejipad.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LecturePcmTest {

    /** 工具：把 Float 数组按有小端 PCM16 打包成字节（用于 feed 输入）。 */
    private fun pcm16(channels: Int, vararg channelSamples: FloatArray): ByteArray {
        val n = channelSamples[0].size
        require(channelSamples.size == channels)
        val out = ByteArray(n * 2 * channels)
        var p = 0
        for (i in 0 until n) {
            for (c in 0 until channels) {
                val v = (channelSamples[c][i].coerceIn(-1f, 1f) * 32767f).toInt()
                out[p++] = (v and 0xFF).toByte()
                out[p++] = ((v shr 8) and 0xFF).toByte()
            }
        }
        return out
    }



    @Test
    fun resample_halfRate_andFrameEmitted() {
        val rate = 8000
        val limit = 4
        val emitted = mutableListOf<Pair<FloatArray, Int>>()
        val pcm = LecturePcm(rate, limit) { arr, ts -> emitted += arr to ts }

        val input = FloatArray(8) { it / 16f }
        val bytes = pcm16(1, input)
        pcm.feed(bytes, bytes.size, sourceRate = 16000, channels = 1)
        pcm.finish()

        val all = emitted.flatMap { it.first.toList() }
        assertEquals(4, all.size)

        assertTrue(all.zipWithNext().all { (a, b) -> b >= a })

        assertEquals(0, emitted.first().second)

        assertTrue(emitted.all { it.first.size <= limit })
    }



    @Test
    fun tail_flushedByFinish_timestampsMonotonic() {
        val rate = 16000
        val limit = 100
        val collected = mutableListOf<FloatArray>()
        val timestamps = mutableListOf<Int>()
        val pcm = LecturePcm(rate, limit) { arr, ts ->
            collected += arr
            timestamps += ts
        }

        val input = FloatArray(250) { (it % 17) / 32f }
        val bytes = pcm16(1, input)
        pcm.feed(bytes, bytes.size, sourceRate = rate, channels = 1)

        pcm.finish()

        val totalSamples = collected.sumOf { it.size }
        assertEquals(250, totalSamples)

        assertTrue(timestamps.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(0, timestamps.first())
    }


    @Test
    fun stereo_averaging() {
        val rate = 16000
        val limit = 16
        val collected = mutableListOf<FloatArray>()
        val pcm = LecturePcm(rate, limit) { arr, _ -> collected += arr }

        val L = floatArrayOf(0.5f, 0.5f, -0.25f, 0.25f)
        val R = floatArrayOf(-0.5f, 0.5f, 0.25f, -0.25f)

        val expected = floatArrayOf(0f, 0.5f, 0f, 0f)

        val bytes = pcm16(2, L, R)
        pcm.feed(bytes, bytes.size, sourceRate = rate, channels = 2)
        pcm.finish()

        val out = collected.flatMap { it.toList() }
        assertEquals(expected.size, out.size)
        for (i in expected.indices) {
            assertTrue(
                "sample[$i] expected ${expected[i]} got ${out[i]}",
                abs(out[i] - expected[i]) < 0.01f
            )
        }
    }







    @Test
    fun fourLessons_lowRate_boundedMemory_monotonicTimestamps() {
        val rate = 16000
        val limit = rate * 25
        val secondsPerLesson = 2700
        val lessons = 4
        val totalSamples = rate * secondsPerLesson * lessons

        var maxEmittedSize = 0
        var emittedFrames = 0
        var lastTs = -1
        var totalEmittedSamples = 0

        val pcm = LecturePcm(rate, limit) { arr, ts ->
            emittedFrames++
            maxEmittedSize = maxOf(maxEmittedSize, arr.size)
            assertTrue("frame size ${arr.size} > limit+1", arr.size <= limit + 1)
            assertTrue("timestamp not monotonic: $ts <= $lastTs", ts > lastTs)
            lastTs = ts
            totalEmittedSamples += arr.size
        }


        val chunkSamples = rate
        val chunk = ByteArray(chunkSamples * 2)
        for (i in 0 until chunkSamples) {

            val v = (0.4f * kotlin.math.sin(2.0 * Math.PI * 220.0 * i / rate) * 32767f).toInt()
            chunk[i * 2] = (v and 0xFF).toByte()
            chunk[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }

        val chunksPerLesson = secondsPerLesson
        repeat(lessons) {
            repeat(chunksPerLesson) {
                pcm.feed(chunk, chunk.size, sourceRate = rate, channels = 1)
            }
        }
        pcm.finish()

        assertEquals(totalSamples, totalEmittedSamples)

        assertTrue(maxEmittedSize <= limit + 1)


        val expectedMaxFrames = totalSamples / limit + lessons + 2
        assertTrue(
            "emittedFrames=$emittedFrames > upper bound $expectedMaxFrames",
            emittedFrames <= expectedMaxFrames
        )

        assertTrue(lastTs >= 0)
    }
}
