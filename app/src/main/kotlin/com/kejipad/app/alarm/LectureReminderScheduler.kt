package com.kejipad.app.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.kejipad.app.MainActivity
import com.kejipad.app.R
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.lectureReminderMillis
import com.kejipad.app.model.nextLectureReminderMillis
import com.kejipad.app.model.resolveTime
import java.time.ZoneId

/** Reminders run independently of all recording actions; a tap opens the timetable, not the mic. */
internal object LectureReminderScheduler {
    const val ACTION = "com.kejipad.app.action.ONE_TIME_LECTURE"
    private const val EXTRA_AT = "lecture_at"
    private const val CHAN = "one_time_lecture"
    private const val NEXT_REQUEST = 4111

    private fun receiver(context: Context) = Intent(context, InternalAlarmReceiver::class.java).setAction(ACTION)

    fun scheduleNext(context: Context, now: Long = System.currentTimeMillis()) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val target = nextLectureReminderMillis(AppRepository.activeSemester.value.lectures, now, ZoneId.systemDefault())
        if (target == null) {
            PendingIntent.getBroadcast(context, NEXT_REQUEST, receiver(context),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
            return
        }
        val alarm = PendingIntent.getBroadcast(context, NEXT_REQUEST, receiver(context).putExtra(EXTRA_AT, target),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        ClassAlarmScheduler.scheduleExactSafe(context, alarms, target, alarm)
    }

    fun handle(context: Context, intent: Intent, now: Long = System.currentTimeMillis()) {
        val target = intent.getLongExtra(EXTRA_AT, 0)
        val zone = ZoneId.systemDefault()
        try {
            val notices = AppRepository.activeSemester.value.lectures.filter { lecture ->
                val ends = lecture.resolveTime()?.end?.atZone(zone)?.toInstant()?.toEpochMilli()
                target > 0 && now - target in 0L..60 * 60_000L &&
                    lectureReminderMillis(lecture, zone) == target && (ends == null || now < ends)
            }
            if (notices.isEmpty()) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (!nm.areNotificationsEnabled()) return
            nm.createNotificationChannel(NotificationChannel(CHAN, "临时讲座提醒", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 4112, Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(MainActivity.EXTRA_INITIAL_TAB, 0),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            notices.forEach { lecture ->
                nm.notify(lecture.id, 1, NotificationCompat.Builder(context, CHAN)
                    .setSmallIcon(R.mipmap.ic_launcher).setContentTitle("临时讲座 · " + lecture.title)
                    .setContentText(lecture.startTime + if (lecture.endTime.isBlank()) " · 结束待定" else "–" + lecture.endTime)
                    .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
            }
        } finally {
            scheduleNext(context, now)
        }
    }
}
