package com.kejipad.app.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.workDataOf

internal suspend fun CoroutineWorker.reportLecture(phase: String, longRunning: Boolean = true) {
    setProgress(workDataOf("updated" to System.currentTimeMillis(),"phase" to phase))
    if (!longRunning) return
    val ctx = applicationContext
    val channel = "lecture_processing"
    if (Build.VERSION.SDK_INT >= 26) ctx.getSystemService(NotificationManager::class.java)
        .createNotificationChannel(NotificationChannel(channel,"课后整理", NotificationManager.IMPORTANCE_LOW))
    val notification = NotificationCompat.Builder(ctx, channel)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle("课记 · 后台整理").setContentText(phase)
        .setOngoing(true).setOnlyAlertOnce(true).build()
    val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
    try {
        setForeground(ForegroundInfo(id.hashCode() or 1, notification, type))
    } catch (cancel: kotlinx.coroutines.CancellationException) {
        throw cancel
    } catch (_: IllegalStateException) {
        // Background promotion may be restricted. WorkManager can still run the job.
    }
}
