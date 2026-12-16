package com.kejipad.app

import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.ui.computeTimetableNeedleNodeOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class UiPolishAndInteractionTest {

    @Test
    fun timetableNeedleComputesInterpolatedSlotPositionAndRespectsBounds() {
        val slots = listOf(
            PeriodSlot("1", "第一节", "08:00", "08:45"),
            PeriodSlot("2", "第二节", "08:55", "09:40")
        )
        assertNull(computeTimetableNeedleNodeOffset(LocalTime.of(7, 0), slots))
        assertEquals(0.04f, computeTimetableNeedleNodeOffset(LocalTime.of(7, 45), slots)!!, 0.001f)
        assertEquals(0.5f, computeTimetableNeedleNodeOffset(LocalTime.of(8, 22), slots)!!, 0.03f)
        assertEquals(1.0f, computeTimetableNeedleNodeOffset(LocalTime.of(8, 50), slots)!!, 0.001f)
        assertEquals(1.5f, computeTimetableNeedleNodeOffset(LocalTime.of(9, 17), slots)!!, 0.03f)
        assertEquals(1.96f, computeTimetableNeedleNodeOffset(LocalTime.of(9, 50), slots)!!, 0.001f)
        assertNull(computeTimetableNeedleNodeOffset(LocalTime.of(10, 15), slots))
    }

    @Test
    fun addBookmarkAtStampsOnceAndDeduplicatesNearbyIdenticalLabel() {
        val beforeCount = RecordingSessionManager.state.value.bookmarks.size
        val uniqueSuffix = System.nanoTime().toString()
        val labelA = "★ 重点：空间开发边界_$uniqueSuffix"
        val labelB = "★ 重点：资源承载力_$uniqueSuffix"
        val first = RecordingSessionManager.addBookmarkAt(125, labelA)
        val duplicate = RecordingSessionManager.addBookmarkAt(126, labelA)
        val different = RecordingSessionManager.addBookmarkAt(240, labelB)

        assertTrue(first)
        assertFalse(duplicate)
        assertTrue(different)

        val bookmarks = RecordingSessionManager.state.value.bookmarks
        assertNotNull(bookmarks.firstOrNull { it.timeSec == 125 && it.label == labelA })
        assertEquals(beforeCount + 2, bookmarks.size)
        // Clean up the two inserted bookmarks from global singleton state
        RecordingSessionManager.removeBookmark(0)
        RecordingSessionManager.removeBookmark(0)
    }

    @Test
    fun pcmPeakNormalizesMonotonicallyAndRespectsSilenceFloor() {
        assertEquals(0f, RecordingSessionManager.normalizePcmPeakToLevel(0), 0.0001f)
        assertEquals(0f, RecordingSessionManager.normalizePcmPeakToLevel(80), 0.0001f)
        val softSpeech = RecordingSessionManager.normalizePcmPeakToLevel(600)
        val normalSpeech = RecordingSessionManager.normalizePcmPeakToLevel(3500)
        val loudPeak = RecordingSessionManager.normalizePcmPeakToLevel(20000)
        assertTrue(softSpeech > 0.1f)
        assertTrue(normalSpeech > softSpeech)
        assertEquals(1.0f, loudPeak, 0.0001f)
    }

    @Test
    fun manualBookmarkMemoUpdatesBothFeedItemAndBookmarkAnchor() {
        val beforeBookmarkCount = RecordingSessionManager.state.value.bookmarks.size
        val feedId = RecordingSessionManager.addManualBookmarkAndReturnFeedId()
        assertFalse(RecordingSessionManager.updateManualBookmarkMemo(feedId, "   "))

        val updated = RecordingSessionManager.updateManualBookmarkMemo(feedId, "必考重点")
        assertTrue(updated)

        val stateAfter = RecordingSessionManager.state.value
        val feedItem = stateAfter.liveFeed.firstOrNull { it.id == feedId }
        assertNotNull(feedItem)
        assertEquals("★ 必考重点", feedItem?.text)
        assertEquals("★ 必考重点", stateAfter.bookmarks.firstOrNull()?.label)
        assertEquals(beforeBookmarkCount + 1, stateAfter.bookmarks.size)

        // Clean up inserted manual bookmark & feed item
        RecordingSessionManager.removeLiveFeedItem(feedId)
        RecordingSessionManager.removeBookmark(0)
    }
}
