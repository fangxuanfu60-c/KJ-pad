package com.kejipad.app.service

import android.content.Context

/** Keep only an interruption marker; restoring the file never restores microphone access. */
internal object RecordingRecovery {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("recording_resume_v1", Context.MODE_PRIVATE)

    fun begin(ctx: Context, classEndsAt: Long) {
        prefs(ctx).edit().clear().putLong("until", classEndsAt)
            .putLong("seen", System.currentTimeMillis()).apply()
    }

    fun clear(ctx: Context) { prefs(ctx).edit().clear().apply() }

    fun touch(ctx: Context, paused: Boolean) {
        val p = prefs(ctx)
        if (p.contains("seen")) p.edit().putLong("seen", System.currentTimeMillis())
            .putBoolean("paused", paused).apply()
    }

    fun takeInterruption(ctx: Context): RecordingRelaunch {
        if (RecordingSessionManager.state.value.isRecording) return RecordingRelaunch.NO_INTERRUPTION
        val p = prefs(ctx)
        if (!p.contains("seen")) return RecordingRelaunch.NO_INTERRUPTION
        val hint = recordingRelaunch(System.currentTimeMillis(), p.getLong("seen", 0L),
            p.getLong("until", 0L), p.getBoolean("paused", false), false)
        clear(ctx)
        return hint
    }
}
