package com.kejipad.app.ui

import android.content.Context

internal enum class FirstRunGuideStatus { PENDING, FINISHED }

internal fun resolveFirstRunGuide(
    savedStatus: FirstRunGuideStatus?,
    isUpgrade: Boolean,
    hasLocalRecords: Boolean
): FirstRunGuideStatus = savedStatus ?: if (isUpgrade || hasLocalRecords) {
    FirstRunGuideStatus.FINISHED
} else {
    FirstRunGuideStatus.PENDING
}

internal fun shouldPresentFirstRunGuide(
    status: FirstRunGuideStatus,
    isOrdinaryLaunch: Boolean,
    hasRecordingInProgress: Boolean
): Boolean = status == FirstRunGuideStatus.PENDING && isOrdinaryLaunch && !hasRecordingInProgress

internal class FirstRunGuideStore(context: Context) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("kejipad_first_run_guide_v1", Context.MODE_PRIVATE)

    // Resolve before the repository has a chance to create a blank database.
    fun prepare(): FirstRunGuideStatus {
        val saved = prefs.getString("status", null)?.let { value ->
            FirstRunGuideStatus.entries.firstOrNull { it.name == value }
        }
        if (saved != null) return saved
        @Suppress("DEPRECATION")
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val resolved = resolveFirstRunGuide(
            savedStatus = null,
            isUpgrade = info != null && info.firstInstallTime > 0 && info.lastUpdateTime > info.firstInstallTime,
            hasLocalRecords = context.getDatabasePath("kejipad_knowledge.db").exists() ||
                context.filesDir.resolve("kejipad_data.json").exists() ||
                context.filesDir.resolve("kejipad_data.json.bak").exists()
        )
        return resolved.also(::save)
    }

    fun finish() = save(FirstRunGuideStatus.FINISHED)

    private fun save(status: FirstRunGuideStatus) {
        prefs.edit().putString("status", status.name).apply()
    }
}
