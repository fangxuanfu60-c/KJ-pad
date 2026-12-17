package com.kejipad.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import android.view.View
import com.kejipad.app.MainActivity
import com.kejipad.app.R
import com.kejipad.app.data.AppRepository
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class TimetableWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshFromBroadcast(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) = refreshFromBroadcast(context)

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        TimetableWidgetOptions.forget(context, appWidgetIds)
        super.onDeleted(context, appWidgetIds)
    }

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
                updateWidgets(context.applicationContext)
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
            val app = context.applicationContext
            engine.execute { updateWidgets(app) }
        }

        private fun updateWidgets(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, TimetableWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val zone = ZoneId.systemDefault()
                val now = LocalDateTime.now(zone)
                val semester = AppRepository.readWidgetSemester(context)
                val hidden = WidgetPrivacy.hideCourseNames(context)
                val config = context.resources.configuration
                val appearance = WidgetAppearance.load(context)
                val systemDark = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                val screen = context.resources.displayMetrics
                val open = PendingIntent.getActivity(
                    context, 10, Intent(context, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_OPEN_WIDGET_AGENDA)
                        .putExtra(MainActivity.EXTRA_INITIAL_TAB, 0),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val dags = mutableMapOf<Boolean, Pair<WidgetAgenda, WeekWidgetTable>>()
                var nextRefresh: LocalDateTime? = null

                for (id in ids) {
                    val style = TimetableWidgetOptions.read(context, id)
                    val (agenda, week) = dags.getOrPut(style.showWeekend) {
                        resolveWidgetAgenda(semester, now, style.showWeekend) to
                            resolveWeekWidget(semester, now, hidden, style.showWeekend)
                    }
                    val theme = timetableWidgetThemeState(style.theme, appearance.mode, systemDark)
                    val ink = timetableWidgetInk(theme.dark, appearance.accent, appearance.oled)
                    val alternate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && theme.followsSystem)
                        timetableWidgetInk(!theme.dark, appearance.accent, appearance.oled) else null
                    val optionsUi = PendingIntent.getActivity(
                        context, id, Intent(context, TimetableWidgetOptionsActivity::class.java)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    val classPreparation = semester?.let { term ->
                        agenda.next?.let { widgetClassKey(term.id, it) }
                    }?.let { key ->
                        val address = Uri.Builder().scheme(WIDGET_CLASS_SCHEME).authority(WIDGET_CLASS_HOST)
                            .appendPath(key).build()
                        PendingIntent.getActivity(context, 12,
                            Intent(context, WidgetClassPreparationActivity::class.java)
                                .setAction(WIDGET_CLASS_ACTION).setData(address),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    }
                    val options = manager.getAppWidgetOptions(id)
                    val (portrait, landscape) = estimatedSizes(options)
                    val exact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) preciseSizes(options) else emptyList()
                    val sizes = if (exact.isEmpty()) listOf(portrait, landscape).distinct() else exact
                    val hasWeek = sizes.any {
                        timetableWidgetFace(it.width.roundToInt(), it.height.roundToInt(), config.fontScale, week.slots.size) == AgendaFace.WEEK
                    }
                    if (hasWeek || agenda.next != null || agenda.ongoing != null || agenda.today.isNotEmpty()) {
                        nextRefresh = nextRefresh?.let { minOf(it, agenda.boundary) } ?: agenda.boundary
                    }
                    val perPicture = timetableRasterBudget(screen.widthPixels, screen.heightPixels,
                        sizes.size * (if (alternate != null) 2 else 1))

                    fun forSize(size: SizeF, native: Boolean): RemoteViews {
                        val w = size.width.roundToInt().coerceIn(96, 1400)
                        val h = size.height.roundToInt().coerceIn(84, 1000)
                        val face = timetableWidgetFace(w, h, config.fontScale, week.slots.size)
                        val hit = widgetClassHit(face, w.toFloat(), h.toFloat(), classPreparation != null)
                        val visual = TimetableWidgetPresentation(face, agenda, week, hidden, config.fontScale, ink, hit,
                            showWeekend = style.showWeekend, settingsGear = true)
                        val other = alternate?.let { visual.copy(ink = it) }
                        val views = if (native && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            nativeTimetableWidget(context, visual, other, w, h)
                        } else {
                            RemoteViews(context.packageName, R.layout.widget_timetable_rendered).apply {
                                val current = renderTimetableWidget(context, visual, w, h, perPicture)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && other != null) {
                                    val night = renderTimetableWidget(context, other, w, h, perPicture)
                                    setIcon(R.id.timetable_drawing, "setImageIcon",
                                        Icon.createWithBitmap(if (theme.dark) night else current),
                                        Icon.createWithBitmap(if (theme.dark) current else night))
                                } else setImageViewBitmap(R.id.timetable_drawing, current)
                            }
                        }
                        views.setContentDescription(android.R.id.background, visual.accessibility())
                        views.setOnClickPendingIntent(android.R.id.background,
                            if (hit == WidgetClassHit.WHOLE_CARD) classPreparation ?: open else open)
                        views.setContentDescription(R.id.timetable_widget_options, "自定义这个课表小组件")
                        views.setOnClickPendingIntent(R.id.timetable_widget_options, optionsUi)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alternate != null) {
                            fun icon(color: Int) = Icon.createWithResource(context, R.drawable.widget_options_gear).setTint(color)
                            views.setIcon(R.id.timetable_widget_options, "setImageIcon",
                                icon(if (theme.dark) alternate.muted else ink.muted),
                                icon(if (theme.dark) ink.muted else alternate.muted))
                        } else {
                            views.setInt(R.id.timetable_widget_options, "setColorFilter", ink.muted)
                        }
                        if (hit == WidgetClassHit.BUTTON && classPreparation != null) {
                            views.setViewVisibility(R.id.timetable_class_shortcut, View.VISIBLE)
                            views.setContentDescription(R.id.timetable_class_shortcut, WIDGET_CLASS_SHORTCUT_DESCRIPTION)
                            views.setOnClickPendingIntent(R.id.timetable_class_shortcut, classPreparation)
                        } else views.setViewVisibility(R.id.timetable_class_shortcut, View.GONE)
                        return views
                    }

                    fun combined(native: Boolean): RemoteViews =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && exact.size > 1)
                            RemoteViews(exact.associateWith { forSize(it, native) })
                        else if (exact.size == 1) forSize(exact.first(), native)
                        else if (portrait != landscape) RemoteViews(forSize(landscape, native), forSize(portrait, native))
                        else forSize(portrait, native)

                    fun guardedUpdate(views: RemoteViews): Boolean {
                        // Never publish an outdated visible name or outdated instance preference.
                        if ((!hidden && WidgetPrivacy.hideCourseNames(context)) ||
                            TimetableWidgetOptions.read(context, id) != style) return true
                        return runCatching { manager.updateAppWidget(id, views) }.isSuccess
                    }

                    val nativeSent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && runCatching {
                        val candidate = combined(native = true)
                        timetableParcelSize(candidate) <= TIMETABLE_PARCEL_BUDGET && guardedUpdate(candidate)
                    }.getOrDefault(false)
                    if (!nativeSent) {
                        val rasterSent = runCatching { guardedUpdate(combined(native = false)) }.getOrDefault(false)
                        if (!rasterSent) {
                            val minimal = RemoteViews(context.packageName, R.layout.widget_agenda_next).apply {
                                setTextViewText(R.id.agenda_label, "课记 · 课表")
                                setTextViewText(R.id.agenda_time, "打开课表")
                                setTextViewTextSize(R.id.agenda_time, android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
                                setTextViewText(R.id.agenda_title, "")
                                setContentDescription(android.R.id.background, "打开课表")
                                setOnClickPendingIntent(android.R.id.background, open)
                            }
                            guardedUpdate(minimal)
                        }
                    }
                }
                val alarm = context.getSystemService(AlarmManager::class.java)
                val tick = boundaryIntent(context)
                val boundary = nextRefresh
                if (boundary != null) {
                    alarm?.set(AlarmManager.RTC, boundary.atZone(zone).toInstant().toEpochMilli(), tick)
                } else alarm?.cancel(tick)
            }
        }

        @Suppress("DEPRECATION")
        private fun preciseSizes(options: Bundle): List<SizeF> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
            return options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
                .filter { it.width.isFinite() && it.height.isFinite() && it.width in 80f..1400f && it.height in 70f..1000f }
                .distinct().take(4)
        }

        private fun estimatedSizes(options: Bundle): Pair<SizeF, SizeF> {
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, WIDGET_MIN_WIDTH_DP).coerceIn(96, 1400)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, WIDGET_MIN_HEIGHT_DP).coerceIn(84, 1000)
            val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minW).coerceIn(minW, 1400)
            val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minH).coerceIn(minH, 1000)
            return SizeF(minW.toFloat(), maxH.toFloat()) to SizeF(maxW.toFloat(), minH.toFloat())
        }
    }
}
