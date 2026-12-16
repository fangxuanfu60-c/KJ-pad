package com.kejipad.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.kejipad.app.MainActivity
import com.kejipad.app.R
import com.kejipad.app.data.AppRepository
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors

class TimetableWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshFromBroadcast(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) = refreshFromBroadcast(context)

    override fun onDisabled(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        alarm?.cancel(boundaryIntent(context))
        super.onDisabled(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH_WIDGET || intent.action == ACTION_BOUNDARY) {
            refreshFromBroadcast(context)
        } else {
            super.onReceive(context, intent)
        }
    }

    private fun refreshFromBroadcast(context: Context) {
        val pending = goAsync()
        engine.execute {
            try {
                requestUpdate(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.kejipad.app.ACTION_REFRESH_WIDGET"
        private const val ACTION_BOUNDARY = "com.kejipad.app.widget.DATE_BOUNDARY"
        private val engine = Executors.newSingleThreadExecutor()

        private fun boundaryIntent(context: Context) = PendingIntent.getBroadcast(
            context, 311, Intent(context, TimetableWidgetProvider::class.java).setAction(ACTION_BOUNDARY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun requestUpdate(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, TimetableWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val zone = ZoneId.systemDefault()
                val agenda = resolveWidgetAgenda(AppRepository.readWidgetSemester(context), LocalDateTime.now(zone))
                val hideNames = WidgetPrivacy.hideCourseNames(context)
                val roomyText = context.resources.configuration.fontScale < 1.45f
                val open = PendingIntent.getActivity(
                    context, 10, Intent(context, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_OPEN_WIDGET_AGENDA)
                        .putExtra(MainActivity.EXTRA_INITIAL_TAB, 0),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val compact = agendaViews(context, AgendaFace.NEXT, agenda, hideNames, roomyText, open)
                val wide = agendaViews(context, AgendaFace.TODAY, agenda, hideNames, roomyText, open)
                val tall = agendaViews(context, AgendaFace.TODAY_TALL, agenda, hideNames, roomyText, open)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    manager.updateAppWidget(ids, RemoteViews(linkedMapOf(
                        SizeF(WIDGET_MIN_WIDTH_DP.toFloat(), WIDGET_MIN_HEIGHT_DP.toFloat()) to compact,
                        SizeF(WIDGET_TODAY_WIDTH_DP.toFloat(), WIDGET_MIN_HEIGHT_DP.toFloat()) to wide,
                        SizeF(WIDGET_TODAY_WIDTH_DP.toFloat(), WIDGET_TODAY_TALL_HEIGHT_DP.toFloat()) to tall
                    )))
                } else {
                    for (id in ids) {
                        val options = manager.getAppWidgetOptions(id)
                        val face = agendaFace(
                            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WIDGET_MIN_WIDTH_DP),
                            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, WIDGET_MIN_HEIGHT_DP)
                        )
                        manager.updateAppWidget(id, when (face) {
                            AgendaFace.NEXT -> compact
                            AgendaFace.TODAY -> wide
                            AgendaFace.TODAY_TALL -> tall
                        })
                    }
                }
                val alarm = context.getSystemService(AlarmManager::class.java)
                val tick = boundaryIntent(context)
                if (agenda.next != null || agenda.ongoing != null || agenda.today.isNotEmpty()) {
                    // One inexact, non-wakeup redraw. The widget's periodic update is still the fallback.
                    alarm?.set(AlarmManager.RTC, agenda.boundary.atZone(zone).toInstant().toEpochMilli(), tick)
                } else {
                    alarm?.cancel(tick)
                }
            }
        }

        private fun agendaViews(
            context: Context, face: AgendaFace, agenda: WidgetAgenda, hideNames: Boolean,
            roomyText: Boolean, open: PendingIntent
        ): RemoteViews {
            val compact = face == AgendaFace.NEXT
            val views = RemoteViews(context.packageName,
                if (compact) R.layout.widget_agenda_next else R.layout.widget_agenda_today)
            views.setOnClickPendingIntent(android.R.id.background, open)
            val today = agenda.now.toLocalDate()
            val next = agenda.next
            val ongoing = agenda.ongoing
            var accessible: String
            if (compact) {
                val lesson = next ?: ongoing ?: agenda.startedWithoutEnd
                if (lesson == null) {
                    val heading = if (agenda.today.isNotEmpty()) "今天已下课" else "暂无排课"
                    views.setTextViewText(R.id.agenda_label, "课记 · 课表")
                    views.setTextViewText(R.id.agenda_time, heading)
                    views.setTextViewTextSize(R.id.agenda_time, android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
                    views.setTextViewText(R.id.agenda_title, "打开课表")
                    accessible = heading + "，打开课表"
                } else {
                    val label = when {
                        lesson.endUnknown && next == null -> "今天 · 结束待定"
                        lesson.endUnknown -> agendaDay(lesson.start.toLocalDate(), today) + " · 结束待定"
                        next == null -> "上课中"
                        else -> "下一节 · " + agendaDay(lesson.start.toLocalDate(), today)
                    }
                    val time = agendaTime(lesson.start)
                    val title = agendaCourseTitle(lesson.title, hideNames, if (lesson.lecture != null) "临时讲座" else "课程")
                    views.setTextViewText(R.id.agenda_label, label)
                    views.setTextViewText(R.id.agenda_time, time)
                    views.setTextViewText(R.id.agenda_title, title)
                    accessible = listOf(label, time, title, "打开课表").joinToString("，")
                }
            } else {
                val remaining = agenda.todayRemaining
                val limit = if (roomyText) face.rowLimit else 1
                val visible = remaining.take(limit)
                val header = if (remaining.isEmpty()) "今天" else "今天 · " + remaining.size + " 节"
                views.setTextViewText(R.id.agenda_label, header)
                val visibleRows = ArrayList<String>()
                val rowIds = intArrayOf(R.id.agenda_row_one, R.id.agenda_row_two, R.id.agenda_row_three)
                val timeIds = intArrayOf(R.id.agenda_time_one, R.id.agenda_time_two, R.id.agenda_time_three)
                val titleIds = intArrayOf(R.id.agenda_title_one, R.id.agenda_title_two, R.id.agenda_title_three)
                val positionIds = intArrayOf(R.id.agenda_position_one, R.id.agenda_position_two, R.id.agenda_position_three)
                rowIds.forEachIndexed { i, row ->
                    val lesson = visible.getOrNull(i)
                    views.setViewVisibility(row, if (lesson == null) View.GONE else View.VISIBLE)
                    if (lesson != null) {
                        val time = agendaTime(lesson.start)
                        val title = agendaCourseTitle(lesson.title, hideNames, if (lesson.lecture != null) "临时讲座" else "课程")
                        val position = when {
                            lesson.endUnknown -> "结束待定"
                            lesson == ongoing -> "上课中"
                            lesson == next -> "下一节"
                            else -> ""
                        }
                        views.setTextViewText(timeIds[i], time)
                        views.setTextViewText(titleIds[i], title)
                        views.setTextViewText(positionIds[i], position)
                        views.setViewVisibility(positionIds[i], if ((roomyText || lesson.endUnknown) && position.isNotEmpty()) View.VISIBLE else View.GONE)
                        visibleRows += listOf(time, title, position).filter { it.isNotBlank() }.joinToString(" ")
                    }
                }
                val empty = if (agenda.today.isEmpty()) "今天没有排课" else "今天已下课"
                views.setViewVisibility(R.id.agenda_empty, if (visible.isEmpty()) View.VISIBLE else View.GONE)
                views.setTextViewText(R.id.agenda_empty, empty)
                val footer = when {
                    remaining.size > visible.size -> "另有 " + (remaining.size - visible.size) + " 节"
                    visible.isEmpty() && next != null -> agendaDay(next.start.toLocalDate(), today) + " " +
                        agendaTime(next.start) + " · " + agendaCourseTitle(next.title, hideNames, if (next.lecture != null) "临时讲座" else "课程") +
                        if (next.endUnknown) " · 结束待定" else ""
                    else -> null
                }
                views.setViewVisibility(R.id.agenda_footer, if (footer == null) View.GONE else View.VISIBLE)
                views.setTextViewText(R.id.agenda_footer, footer.orEmpty())
                accessible = (listOf(header) + visibleRows.ifEmpty { listOf(empty) } +
                    listOfNotNull(footer, "打开课表")).joinToString("，")
            }
            views.setContentDescription(android.R.id.background, accessible)
            return views
        }
    }
}
