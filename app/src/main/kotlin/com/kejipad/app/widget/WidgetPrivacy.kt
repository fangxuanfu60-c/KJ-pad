package com.kejipad.app.widget

import android.content.Context

internal data class WidgetAppearance(val mode: String = "system", val accent: String = "", val oled: Boolean = false) {
    fun save(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences("kejipad_widget_display", Context.MODE_PRIVATE)
        if (load(context) != this) prefs.edit().putString("theme_mode", mode).putString("theme_accent", accent)
            .putBoolean("theme_oled", oled).apply()
    }
    companion object {
        fun load(context: Context): WidgetAppearance {
            val prefs = context.applicationContext.getSharedPreferences("kejipad_widget_display", Context.MODE_PRIVATE)
            return WidgetAppearance(prefs.getString("theme_mode", null) ?: "system",
                prefs.getString("theme_accent", null).orEmpty(), prefs.getBoolean("theme_oled", false))
        }
    }
}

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
