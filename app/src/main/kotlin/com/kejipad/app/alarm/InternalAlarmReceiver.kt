package com.kejipad.app.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.kejipad.app.R
import com.kejipad.app.data.AppRepository
import com.kejipad.app.service.ClassRecordingService
import com.kejipad.app.ui.PreClassAlertActivity

/**
 * 仅限应用内部触发的课前闹钟与下课自动停录广播接收器（exported="false"）。
 */
class InternalAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        AppRepository.ensureInitialized(context)
        when (intent.action) {
            ClassAlarmScheduler.ACTION_PRE_CLASS_ALERT -> {
                val courseId = intent.getStringExtra(ClassAlarmScheduler.EXTRA_COURSE_ID).orEmpty()
                val settings = AppRepository.settings.value
                val now = System.currentTimeMillis()
                if (!ClassAlarmScheduler.isHolidayDate(now, settings.holidayDates) &&
                    !ClassAlarmScheduler.isCourseSkippedOnDate(context, courseId, now)
                ) {
                    showPreClassAlert(context, courseId)
                }
                ClassAlarmScheduler.rescheduleAll(context)
            }

            ClassAlarmScheduler.ACTION_AUTO_STOP_RECORDING -> {
                val state = com.kejipad.app.service.RecordingSessionManager.state.value
                if (state.isRecording && state.plannedStopAtMillis > 0L &&
                    System.currentTimeMillis() >= state.plannedStopAtMillis) {
                    ClassRecordingService.stopAndProcess(context)
                }
            }

            LectureReminderScheduler.ACTION -> LectureReminderScheduler.handle(context, intent)

            ClassAlarmScheduler.ACTION_AUTO_RESUME_RECORDING -> {
                ClassRecordingService.autoResumeFromBreak(context)
            }

            ClassAlarmScheduler.ACTION_DAILY_WEEK_SYNC -> {
                AppRepository.syncCurrentWeekFromStartDateIfEnabled(context)
                ClassAlarmScheduler.scheduleDailyWeekSync(context)
                com.kejipad.app.widget.TimetableWidgetProvider.requestUpdate(context)
            }
        }
    }

    private fun showPreClassAlert(context: Context, courseId: String) {
        val courses = AppRepository.courses.value
        val course = if (courseId.isNotBlank()) {
            courses.find { it.id == courseId } ?: return
        } else {
            courses.firstOrNull() ?: return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "pre_class_alert"
        if (nm.getNotificationChannel(channelId) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "课前自动录音提醒",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "课前 3 分钟全屏弹窗提醒并准备自动开启录音"
                    enableVibration(true)
                }
            )
        }

        val alertIntent = Intent(context, PreClassAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ClassAlarmScheduler.EXTRA_COURSE_ID, course.id)
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            course.id.hashCode(),
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("即将上课：《${course.name}》")
            .setContentText("${course.startTime} · ${course.room} · 准备自动开启课堂录音")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setFullScreenIntent(fullScreenPi, true)
            .build()

        nm.notify(BootAndAlarmReceiver.ALERT_NOTIFICATION_ID, notification)

        // 若系统允许后台弹出界面（如 ZUI 已授权），直接拉起弹窗 Activity
        runCatching { context.startActivity(alertIntent) }
    }
}
