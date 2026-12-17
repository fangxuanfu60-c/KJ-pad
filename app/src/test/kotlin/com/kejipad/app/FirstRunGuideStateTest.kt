package com.kejipad.app

import com.kejipad.app.ui.FirstRunGuideStatus
import com.kejipad.app.ui.resolveFirstRunGuide
import com.kejipad.app.ui.shouldPresentFirstRunGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstRunGuideStateTest {
    @Test
    fun freshInstallShowsOnlyAtOrdinaryIdleLaunch() {
        val status = resolveFirstRunGuide(null, isUpgrade = false, hasLocalRecords = false)
        assertEquals(FirstRunGuideStatus.PENDING, status)
        assertTrue(shouldPresentFirstRunGuide(status, isOrdinaryLaunch = true, hasRecordingInProgress = false))
        assertFalse(shouldPresentFirstRunGuide(status, isOrdinaryLaunch = false, hasRecordingInProgress = false))
        assertFalse(shouldPresentFirstRunGuide(status, isOrdinaryLaunch = true, hasRecordingInProgress = true))
    }

    @Test
    fun upgradeAndRestoredRecordsDoNotShowAutomatically() {
        val upgrade = resolveFirstRunGuide(null, isUpgrade = true, hasLocalRecords = false)
        val restored = resolveFirstRunGuide(null, isUpgrade = false, hasLocalRecords = true)
        assertEquals(FirstRunGuideStatus.FINISHED, upgrade)
        assertEquals(FirstRunGuideStatus.FINISHED, restored)
    }

    @Test
    fun skippedOrCompletedGuideStaysClosedWhileAnUnfinishedGuideSurvivesLocalInitialization() {
        val closed = resolveFirstRunGuide(FirstRunGuideStatus.FINISHED, isUpgrade = false, hasLocalRecords = false)
        assertFalse(shouldPresentFirstRunGuide(closed, isOrdinaryLaunch = true, hasRecordingInProgress = false))
        val interrupted = resolveFirstRunGuide(FirstRunGuideStatus.PENDING, isUpgrade = false, hasLocalRecords = true)
        assertTrue(shouldPresentFirstRunGuide(interrupted, isOrdinaryLaunch = true, hasRecordingInProgress = false))
    }
}
