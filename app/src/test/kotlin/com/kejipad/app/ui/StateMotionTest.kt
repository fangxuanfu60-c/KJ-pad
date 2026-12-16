package com.kejipad.app.ui

import com.kejipad.app.ui.CaptionFollowMotion.ANIMATE
import com.kejipad.app.ui.CaptionFollowMotion.KEEP_POSITION
import com.kejipad.app.ui.CaptionFollowMotion.SNAP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StateMotionTest {
    @Test fun recordingAndPauseOverrideBackgroundPipeline() {
        assertEquals("录音中", ambientPipelineStage(true, false, "正在转写", "FAILED", 1))
        assertEquals("已暂停", ambientPipelineStage(true, true, "正在转写", null, 0))
        assertEquals("待重试", ambientPipelineStage(false, false, null, "FAILED", 0))
        assertEquals("读课件", ambientPipelineStage(false, false, "正在处理课件", "POLLING", 1))
        assertEquals("排队中", ambientPipelineStage(false, false, "已入后台持久化队列", "PENDING", 1))
    }

    @Test fun recordingTimerChangesTheLabelButNotTheTransitionKey() {
        val stage = ambientPipelineStage(true, false, null, null, 0)
        assertEquals("01:00", ambientPipelineDisplay(stage, "01:00", compact = false))
        assertEquals("录音中 01:01", ambientPipelineDisplay(stage, "01:01", compact = true))
        assertEquals("录音中", stage)
        assertEquals("已暂停", ambientPipelineDisplay("已暂停", "01:02", compact = true))
    }

    @Test fun captionFollowRespectsReaderPositionAndMotionPreference() {
        assertEquals(KEEP_POSITION, captionFollowMotion(false, 5, true))
        assertEquals(KEEP_POSITION, captionFollowMotion(true, 0, true))
        assertEquals(ANIMATE, captionFollowMotion(true, 5, true))
        assertEquals(SNAP, captionFollowMotion(true, 5, false))
        assertEquals(SNAP, captionFollowMotion(true, 5, true, draftGrowth = true))
    }

    @Test fun accentOnlyPlaysForANewConfirmedLineWhileFollowingInTheVisibleTab() {
        assertTrue(shouldHighlightConfirmedCaption("old", "new", true, true, true))
        assertFalse(shouldHighlightConfirmedCaption("same", "same", true, true, true))
        assertFalse(shouldHighlightConfirmedCaption("old", null, true, true, true))
        assertFalse(shouldHighlightConfirmedCaption("old", "new", false, true, true))
        assertFalse(shouldHighlightConfirmedCaption("old", "new", true, false, true))
        assertFalse(shouldHighlightConfirmedCaption("old", "new", true, true, false))
    }
}
