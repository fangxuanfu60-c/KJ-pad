package com.kejipad.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.kejipad.app.MainActivity
import com.kejipad.app.R
import com.kejipad.app.data.AppRepository
import com.kejipad.app.service.ClassRecordingService
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.ui.theme.accents

internal fun widgetAccent() = (accents[AppRepository.settings.value.uiAccent] ?: accents.values.first()).toArgb()

class RecorderWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_SET_PAUSED) {
            if (!ClassRecordingService.setWidgetPaused(context, intent.getStringExtra(SESSION), intent.getBooleanExtra(PAUSE, false))) {
                refresh(context)
            }
        }
    }

    companion object {
        private const val ACTION_SET_PAUSED = "com.kejipad.app.widget.SET_PAUSED"
        private const val SESSION = "widget_record_session"
        private const val PAUSE = "widget_requested_pause"

        fun refresh(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, RecorderWidget::class.java))
                if (ids.isEmpty()) return
                val rec = RecordingSessionManager.state.value
                val open = PendingIntent.getActivity(
                    context, 312, Intent(context, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_OPEN_WIDGET_RECORDER)
                        .putExtra(MainActivity.EXTRA_INITIAL_TAB, 2),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val hasSession = rec.isRecording && rec.sessionNoteId.isNotBlank()
                val status = when {
                    !rec.isRecording -> "课记 · 录音"
                    rec.isPaused -> "已暂停"
                    else -> "正在录音"
                }
                val statusColor = when {
                    !rec.isRecording -> R.color.widget_muted
                    rec.isPaused -> R.color.widget_paused
                    else -> R.color.widget_recording
                }
                val title = if (!rec.isRecording) "录音台"
                else agendaCourseTitle(rec.courseName, WidgetPrivacy.hideCourseNames(context), "课堂录音")
                val command = if (!hasSession) open else {
                    val pause = !rec.isPaused
                    val uri = Uri.Builder().scheme("kejipad").authority("record-widget")
                        .appendPath(rec.sessionNoteId).appendPath(if (pause) "pause" else "resume").build()
                    PendingIntent.getBroadcast(
                        context, 313, Intent(context, RecorderWidget::class.java).setAction(ACTION_SET_PAUSED)
                            .setData(uri).putExtra(SESSION, rec.sessionNoteId).putExtra(PAUSE, pause),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                }

                val views = RemoteViews(context.packageName, R.layout.widget_recorder)
                views.setTextViewText(R.id.rec_status, status)
                views.setTextColor(R.id.rec_status, ContextCompat.getColor(context, statusColor))
                views.setTextViewText(R.id.rec_course, title)
                val action = if (!hasSession) "打开" else if (rec.isPaused) "继续" else "暂停"
                views.setTextViewText(R.id.rec_action, action)
                views.setContentDescription(R.id.rec_action, if (!hasSession) "打开录音台" else action + "录音")
                views.setViewVisibility(R.id.rec_clock, if (rec.isRecording) View.VISIBLE else View.GONE)
                views.setChronometer(R.id.rec_clock,
                    SystemClock.elapsedRealtime() - if (rec.isRecording) rec.elapsedSec * 1000L else 0L,
                    null, rec.isRecording && !rec.isPaused)
                views.setOnClickPendingIntent(android.R.id.background, open)
                views.setOnClickPendingIntent(R.id.rec_action, command)
                manager.updateAppWidget(ids, views)
            }
        }
    }
}
