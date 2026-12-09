package com.kejipad.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.kejipad.app.MainActivity
import com.kejipad.app.R
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository

class TimetableWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAllWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, TimetableWidgetProvider::class.java))
            updateAllWidgets(context, mgr, ids)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.kejipad.app.ACTION_REFRESH_WIDGET"

        fun requestUpdate(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, TimetableWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    updateAllWidgets(context, mgr, ids)
                }
            }
        }

        private fun updateAllWidgets(context: Context, mgr: AppWidgetManager, ids: IntArray) {
            AppRepository.ensureInitialized(context)
            val sem = AppRepository.activeSemester.value
            val settings = AppRepository.settings.value
            val next = ClassAlarmScheduler.getNextUpcomingCourse(sem.courses, sem.currentWeek, settings.leadMinutes)

            val launchPi = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_INITIAL_TAB, 0)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val refreshPi = PendingIntent.getBroadcast(
                context,
                11,
                Intent(context, TimetableWidgetProvider::class.java).apply { action = ACTION_REFRESH_WIDGET },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (appWidgetId in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_timetable)
                views.setTextViewText(R.id.widget_title, "${sem.name} · 第 ${sem.currentWeek} 周")
                views.setTextViewText(
                    R.id.widget_subtitle,
                    if (next != null) {
                        "下节自动录：${next.dayLabel} ${next.course.startTime}《${next.course.name}》（${next.triggerTimeText} 弹窗）"
                    } else {
                        "本周暂无待触发的自动录音课程"
                    }
                )
                views.setOnClickPendingIntent(R.id.widget_root, launchPi)
                views.setOnClickPendingIntent(R.id.widget_btn_refresh, refreshPi)

                val serviceIntent = Intent(context, TimetableWidgetService::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
                }
                @Suppress("DEPRECATION")
                views.setRemoteAdapter(R.id.widget_list, serviceIntent)
                views.setEmptyView(R.id.widget_list, R.id.widget_empty)
                views.setPendingIntentTemplate(R.id.widget_list, launchPi)

                mgr.updateAppWidget(appWidgetId, views)
                @Suppress("DEPRECATION")
                mgr.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list)
            }
        }
    }
}
