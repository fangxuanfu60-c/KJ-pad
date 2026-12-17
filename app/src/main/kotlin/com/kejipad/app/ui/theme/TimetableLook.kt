package com.kejipad.app.ui.theme

/** Timetable visual vocabulary used by the in-app grid and the launcher widget. */
internal object TimetableLook {
    val weekDays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    const val gridAlpha = 0.28f
    const val timeAxisGridAlpha = 0.40f
    const val todayColumnAlpha = 0.035f
    const val stripeDp = 4f
    fun cardAlpha(dark: Boolean, active: Boolean = true): Float =
        if (!active) 0.045f else if (dark) 0.22f else 0.105f
}
