package com.kejipad.app.widget

import android.content.Context

internal object WidgetPrivacy {
    private const val FILE = "kejipad_widget_display"
    private const val HIDE_NAMES = "hide_course_names"

    fun hideCourseNames(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(HIDE_NAMES, false)

    fun setHideCourseNames(context: Context, hide: Boolean) {
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(HIDE_NAMES, hide).apply()
        TimetableWidgetProvider.requestUpdate(context)
        RecorderWidget.refresh(context)
    }
}
