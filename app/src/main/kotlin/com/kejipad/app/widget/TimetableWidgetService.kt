package com.kejipad.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Binder
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.kejipad.app.R
import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import java.util.Calendar

private data class WidgetDaySummary(
    val dayIndex: Int,
    val dayLabel: String,
    val isToday: Boolean,
    val coursesText: String,
    val hasClasses: Boolean
)

/**
 * 七天课表桌面微件列表数据源：展示周一至周日全部本周活跃课程，并自动高亮当天。
 */
class TimetableWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TimetableRemoteViewsFactory(applicationContext)
    }
}

private class TimetableRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private val dayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private var rows: List<WidgetDaySummary> = emptyList()

    override fun onCreate() {
        reloadData()
    }

    override fun onDataSetChanged() {
        val token = Binder.clearCallingIdentity()
        try {
            reloadData()
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    private fun reloadData() {
        AppRepository.ensureInitialized(context)
        val sem = AppRepository.activeSemester.value
        val settings = AppRepository.settings.value
        val todayIndex = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7

        val allActive = sem.courses.filter { it.isActiveInWeek(sem.currentWeek) }
        if (allActive.isEmpty()) {
            rows = emptyList()
            return
        }

        rows = (0..6).map { day ->
            val dayCourses = allActive
                .filter { it.dayOfWeek == day }
                .filterNot {
                    ClassAlarmScheduler.isMergedContentContinuation(
                        course = it,
                        allCourses = sem.courses,
                        currentWeek = sem.currentWeek,
                        mergeEnabled = settings.mergeConsecutiveClasses
                    )
                }
                .sortedBy { it.startNode }

            val coursesText = if (dayCourses.isEmpty()) {
                "今日无课"
            } else {
                dayCourses.joinToString("\n") { c ->
                    val endTime = ClassAlarmScheduler.resolveMergedEndTime(
                        course = c,
                        allCourses = sem.courses,
                        currentWeek = sem.currentWeek,
                        mergeEnabled = settings.mergeConsecutiveClasses
                    )
                    val roomShort = c.room.replace("(观澜湖)", "").trim()
                    if (roomShort.isNotBlank()) {
                        "${c.startTime}-$endTime ${c.name} ($roomShort)"
                    } else {
                        "${c.startTime}-$endTime ${c.name}"
                    }
                }
            }
            val isToday = day == todayIndex
            WidgetDaySummary(
                dayIndex = day,
                dayLabel = if (isToday) "今天" else dayLabels[day],
                isToday = isToday,
                coursesText = coursesText,
                hasClasses = dayCourses.isNotEmpty()
            )
        }
    }

    override fun onDestroy() {
        rows = emptyList()
    }

    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_timetable_day_item)
        val item = rows.getOrNull(position) ?: return views
        views.setInt(R.id.widget_day_row, "setBackgroundResource", if (item.isToday) R.drawable.widget_today else android.R.color.transparent)
        views.setTextViewText(R.id.widget_day_label, item.dayLabel)
        views.setTextViewText(R.id.widget_day_courses, item.coursesText)
        views.setTextColor(
            R.id.widget_day_label,
            if (item.isToday) widgetAccent() else Color.parseColor("#1E293B")
        )
        views.setTextColor(
            R.id.widget_day_courses,
            if (item.hasClasses) Color.parseColor("#0F172A") else Color.parseColor("#94A3B8")
        )
        views.setOnClickFillInIntent(R.id.widget_day_row, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = true
}
