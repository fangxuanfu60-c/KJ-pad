package com.kejipad.app.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kejipad.app.data.AppRepository
import com.kejipad.app.widget.TimetableWidgetProvider

class BootAndAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        AppRepository.ensureInitialized(context)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                AppRepository.syncCurrentWeekFromStartDateIfEnabled(context)
                ClassAlarmScheduler.rescheduleAll(context)
                TimetableWidgetProvider.requestUpdate(context)
            }
        }
    }

    companion object {
        const val ALERT_NOTIFICATION_ID = 10086
    }
}
