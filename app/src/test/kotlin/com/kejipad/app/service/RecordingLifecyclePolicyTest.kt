package com.kejipad.app.service

import com.kejipad.app.model.CourseItem
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingLifecyclePolicyTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun time(value: String) = LocalDateTime.parse(value).atZone(zone).toInstant().toEpochMilli()
    private val synthetic = CourseItem(id = "class_demo", name = "材料实验", teacher = "", room = "",
        dayOfWeek = 0, slotId = "2", startTime = "09:15", endTime = "10:30")

    @Test fun usesRealClassEndAsReferenceRatherThanAGracePeriodOrFallbackTimer() {
        val morning = time("2030-09-02T09:20")
        val end = time("2030-09-02T10:30")
        assertEquals(end, scheduledEndReferenceMillis(synthetic, "10:30", morning, zone, 4))
        assertEquals(end, scheduledEndReferenceMillis(synthetic, "10:30", end + 11_000L, zone, 4))
        assertEquals(0L, scheduledEndReferenceMillis(synthetic, "invalid", morning, zone, 4))
        assertEquals(0L, scheduledEndReferenceMillis(null, "10:30", morning, zone, 4))
        assertEquals(0L, scheduledEndReferenceMillis(synthetic, "10:30", time("2030-09-03T09:20"), zone, 4))
        assertEquals(time("2030-09-03T00:20"), scheduledEndReferenceMillis(
            synthetic.copy(startTime = "23:10"), "0:20", time("2030-09-02T23:30"), zone, 4))
    }

    @Test fun crossingScheduledEndDoesNotChangeActiveOrPausedState() {
        val start = time("2030-09-02T09:20")
        val end = time("2030-09-02T10:30")
        try {
            RecordingSessionManager.beginSession(courseId = synthetic.id, courseName = synthetic.name, teacher = "",
                room = "", scheduleDesc = "", plannedDurationSec = 4200, audioPath = "", liveEnabled = false,
                liveHint = "", scheduledClassEndAtMillis = end, nowMillis = start)
            RecordingSessionManager.tickSecond(end + 1000L)
            assertTrue(RecordingSessionManager.state.value.isRecording)
            assertEquals(0, RecordingSessionManager.computeRemainingSeconds())
            RecordingSessionManager.setPaused(true, end + 2000L)
            RecordingSessionManager.tickWallClock(end + 5000L)
            assertTrue(RecordingSessionManager.state.value.isRecording)
            assertTrue(RecordingSessionManager.state.value.isPaused)
            RecordingSessionManager.markRecordingStopped()
            assertFalse(RecordingSessionManager.state.value.isRecording)
        } finally {
            RecordingSessionManager.markRecordingStopped()
        }
    }

    @Test fun relaunchOnlyOffersManualStartOrCheckingSavedAudio() {
        val now = 100_000L
        val end = 150_000L
        assertEquals(RecordingRelaunch.SUGGEST_MANUAL_START, recordingRelaunch(now, now - 1000L, end, false, false))
        assertEquals(RecordingRelaunch.NO_INTERRUPTION, recordingRelaunch(now, now - 1000L, end, false, true))
        assertEquals(RecordingRelaunch.NO_INTERRUPTION, recordingRelaunch(now, 0L, end, false, false))
        assertEquals(RecordingRelaunch.CHECK_SAVED_AUDIO, recordingRelaunch(now, now - 1000L, end, true, false))
        assertEquals(RecordingRelaunch.CHECK_SAVED_AUDIO, recordingRelaunch(end + 1, end - 1000L, end, false, false))
        assertEquals(RecordingRelaunch.CHECK_SAVED_AUDIO, recordingRelaunch(now, now - 95_000L, end, false, false))
    }
}
