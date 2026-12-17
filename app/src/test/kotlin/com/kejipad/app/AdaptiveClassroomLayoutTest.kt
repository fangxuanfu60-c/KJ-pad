package com.kejipad.app

import androidx.compose.ui.unit.dp
import com.kejipad.app.ui.theme.KeJiLayout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveClassroomLayoutTest {
    @Test fun navigationDecisionUsesSafeAvailableWidthAndActualRailWidth() {
        assertFalse(KeJiLayout.useNavigationRail(390.dp))
        assertFalse(KeJiLayout.useNavigationRail(600.dp))
        assertFalse(KeJiLayout.useNavigationRail(804.dp))
        assertTrue(KeJiLayout.useNavigationRail(805.dp))
        assertTrue(KeJiLayout.useNavigationRail(1280.dp))
    }

    @Test fun recorderAdaptsToPortraitLandscapeAndShortSplitScreen() {
        assertFalse(KeJiLayout.useRecorderSplit(411.dp, 860.dp))
        assertFalse(KeJiLayout.useRecorderSplit(680.dp, 900.dp))
        assertFalse(KeJiLayout.useRecorderSplit(1000.dp, 390.dp))
        assertFalse(KeJiLayout.useRecorderSplit(720.dp, 479.dp))
        assertTrue(KeJiLayout.useRecorderSplit(720.dp, 480.dp))
        assertTrue(KeJiLayout.useRecorderSplit(1100.dp, 760.dp))
    }
}
