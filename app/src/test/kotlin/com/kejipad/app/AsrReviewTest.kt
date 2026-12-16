package com.kejipad.app

import com.kejipad.app.ai.BlankAsrRange
import com.kejipad.app.ai.reviewAsrRanges
import com.kejipad.app.model.TranscriptSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrReviewTest {

    private fun seg(text: String, timeSec: Int) = TranscriptSegment(timeSec = timeSec, text = text)

    @Test
    fun chunkedUploadWithUntimestampedSegmentsDoesNotReportGaps() {
        val segments = (0 until 8).map { seg("分片识别文本 $it", it * 150) }
        val result = reviewAsrRanges(
            segments = segments,
            durationSec = 1200,
            explicit = emptyList(),
            timestamped = false
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun singleSegmentWithoutTimestampsDoesNotReportGaps() {
        val segments = listOf(seg("一整段没有时间戳的识别结果", 0))
        val result = reviewAsrRanges(
            segments = segments,
            durationSec = 900,
            explicit = emptyList(),
            timestamped = true
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun trueTimestampedGapIsKeptForReview() {
        val segments = listOf(
            seg("开头", 5),
            seg("中段", 150),
            seg("结尾", 300)
        )
        val result = reviewAsrRanges(
            segments = segments,
            durationSec = 320,
            explicit = emptyList(),
            timestamped = true
        )
        assertEquals(listOf(BlankAsrRange(5, 150), BlankAsrRange(150, 300)), result)
    }

    @Test
    fun explicitSilentRangesArePreserved() {
        val explicit = listOf(
            BlankAsrRange(10, 30, silent = true),
            BlankAsrRange(200, 230, silent = true)
        )
        val result = reviewAsrRanges(
            segments = listOf(seg("片段", 0)),
            durationSec = 300,
            explicit = explicit,
            timestamped = true
        )
        assertTrue(result.containsAll(explicit))
    }

    @Test
    fun missingChunkSurvives() {
        val missing = listOf(BlankAsrRange(150, 300))
        assertEquals(missing, reviewAsrRanges(listOf(seg("完整片", 0)), 300, missing, false))
    }

    @Test
    fun silenceIsInformationalEvenAfterSummary() {
        val silent = listOf(BlankAsrRange(0, 60, true))
        val warning = com.kejipad.app.ai.formatBlankRangesWarning(silent)
        val summary = com.kejipad.app.ai.formatSilentRangesSummary(silent)
        assertTrue(warning.isBlank())
        assertEquals("完整转写 · 静音跳过 1 段（约 01:00）", com.kejipad.app.ai.asrSourceLabel(warning, summary, true))
    }
}
