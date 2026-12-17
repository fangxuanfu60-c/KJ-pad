package com.kejipad.app.widget

import android.content.Context

internal enum class TimetableWidgetTheme(val title: String) {
    APP("跟随课记 Pad"), SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色")
}

internal data class TimetableWidgetOptions(
    val theme: TimetableWidgetTheme = TimetableWidgetTheme.APP,
    val showWeekend: Boolean = true
) {
    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("kejipad_timetable_layout", Context.MODE_PRIVATE)
        fun read(context: Context, id: Int): TimetableWidgetOptions {
            val p = prefs(context)
            val mode = p.getString("theme_$id", null)
            return TimetableWidgetOptions(TimetableWidgetTheme.entries.find { it.name == mode } ?: TimetableWidgetTheme.APP,
                p.getBoolean("weekend_$id", true))
        }
        fun save(context: Context, id: Int, value: TimetableWidgetOptions) {
            prefs(context).edit().putString("theme_$id", value.theme.name).putBoolean("weekend_$id", value.showWeekend).apply()
        }
        fun forget(context: Context, ids: IntArray) {
            val editor = prefs(context).edit()
            ids.forEach { editor.remove("theme_$it").remove("weekend_$it") }
            editor.apply()
        }
    }
}
internal data class TimetableWidgetThemeState(val dark: Boolean, val followsSystem: Boolean)

internal fun timetableWidgetThemeState(
    theme: TimetableWidgetTheme,
    appMode: String,
    systemDark: Boolean
): TimetableWidgetThemeState = when (theme) {
    TimetableWidgetTheme.SYSTEM -> TimetableWidgetThemeState(systemDark, true)
    TimetableWidgetTheme.LIGHT -> TimetableWidgetThemeState(false, false)
    TimetableWidgetTheme.DARK -> TimetableWidgetThemeState(true, false)
    TimetableWidgetTheme.APP -> when (appMode) {
        "dark" -> TimetableWidgetThemeState(true, false)
        "light", "warm" -> TimetableWidgetThemeState(false, false)
        else -> TimetableWidgetThemeState(systemDark, true)
    }
}
