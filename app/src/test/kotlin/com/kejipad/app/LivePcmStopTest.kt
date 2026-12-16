package com.kejipad.app

import com.kejipad.app.service.MAX_QUEUED_LIVE_CHUNKS
import com.kejipad.app.service.PendingLivePcm
import com.kejipad.app.service.boundedLiveChunks
import com.kejipad.app.service.liveVoiceThreshold
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LivePcmStopTest {
    @Test
    fun voicedTailBelowTheLiveChunkDurationIsEmittedOnceAtItsFirstSample() {
        val pending = PendingLivePcm(16000)
        val pcm = byteArrayOf(1, 2, 3, 4)
        pending.append(pcm, pcm.size, 16000L * 16, 500)
        val tail = requireNotNull(pending.take(voiceThreshold = liveVoiceThreshold(true)))
        assertEquals(16, tail.startSec)
        assertArrayEquals(pcm, tail.bytes)
        assertNull(pending.take(voiceThreshold = liveVoiceThreshold(true)))
    }

    @Test
    fun shortSpeechSurvivesAnEarlyManualCutAndQuietAudioDoesNotEmit() {
        val pending = PendingLivePcm(16000)
        val pcm = byteArrayOf(1, 2)
        pending.append(pcm, pcm.size, 0, 500)
        assertNull(pending.take(voiceThreshold = 220, minBytes = 32000))
        assertEquals(0, requireNotNull(pending.take(voiceThreshold = liveVoiceThreshold(true))).startSec)
        pending.append(pcm, pcm.size, 16000L * 3, 100)
        assertNull(pending.take(voiceThreshold = liveVoiceThreshold(true)))
        assertEquals(0, pending.size)
    }

    @Test
    fun firstChunkAfterResumingDoesNotInheritTheDiscardedAudioTimestampOrPeak() {
        val pending = PendingLivePcm(16000)
        val pcm = byteArrayOf(1, 2)
        pending.append(pcm, pcm.size, 16000L, 500)
        pending.clear()
        pending.append(pcm, pcm.size, 16000L * 72, 100)
        assertNull(pending.take(voiceThreshold = liveVoiceThreshold(true)))
        pending.append(pcm, pcm.size, 16000L * 73, 500)
        assertEquals(73, requireNotNull(pending.take(voiceThreshold = liveVoiceThreshold(true))).startSec)
    }

    @Test
    fun slowAsrRetainsOnlyRecentChunksAndDiscardsTheOldest() {
        val dropped = ArrayList<Int>()
        val queue = boundedLiveChunks<Int> { dropped.add(it) }
        repeat(MAX_QUEUED_LIVE_CHUNKS + 2) { check(queue.trySend(it).isSuccess) }
        queue.close()
        assertEquals(listOf(0, 1), dropped)
        assertEquals((2 until MAX_QUEUED_LIVE_CHUNKS + 2).toList(),
            List(MAX_QUEUED_LIVE_CHUNKS) { queue.tryReceive().getOrThrow() })
        assertEquals(true, queue.tryReceive().isClosed)
    }
}
