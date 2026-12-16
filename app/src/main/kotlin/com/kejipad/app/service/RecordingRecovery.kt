package com.kejipad.app.service

import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast

internal fun canResumeRecording(now: Long, heartbeat: Long, until: Long, paused: Boolean): Boolean =
    heartbeat > 0 && now - heartbeat in 0L..90_000L && now < until && !paused

/** Only an explicit foreground return may restart the mic after a process death. */
internal object RecordingRecovery {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("recording_resume_v1", Context.MODE_PRIVATE)
    fun begin(ctx: Context, course: String, name: String, teacher: String, room: String,
              end: String, desc: String, until: Long) {
        prefs(ctx).edit().clear().putString("course",course).putString("name",name)
            .putString("teacher",teacher).putString("room",room).putString("end",end)
            .putString("desc",desc).putLong("until",until).putLong("seen",System.currentTimeMillis()).apply()
    }
    fun clear(ctx: Context) { prefs(ctx).edit().clear().apply() }
    fun touch(ctx: Context, paused: Boolean) {
        val p = prefs(ctx)
        if (p.contains("seen")) p.edit().putLong("seen",System.currentTimeMillis()).putBoolean("paused",paused).apply()
    }
    fun resume(ctx: Context): Boolean {
        if (RecordingSessionManager.state.value.isRecording) return false
        val p = prefs(ctx)
        fun value(key: String) = p.getString(key,"").orEmpty()
        if (!p.contains("seen")) return false
        if (!canResumeRecording(System.currentTimeMillis(),p.getLong("seen",0),p.getLong("until",0),p.getBoolean("paused",false)) ||
            ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (!p.getBoolean("paused",false)) {
                Toast.makeText(ctx,"上次录音中断，未自动续录。请在文件库检查旧录音。",Toast.LENGTH_LONG).show()
            }
            clear(ctx)
            return false
        }
        val args = listOf("course","name","teacher","room","end","desc").map(::value)
        clear(ctx)
        return try {
            if (!ClassRecordingService.startRecording(ctx,args[0],args[1],args[2],args[3],args[4],args[5])) return false
            Toast.makeText(ctx,"检测到录音中断，正在新建分段续录 · 可在录音台停止", Toast.LENGTH_LONG).show()
            true
        } catch (_: RuntimeException) {
            Toast.makeText(ctx,"续录启动失败，请在录音台手动开始",Toast.LENGTH_LONG).show()
            false
        }
    }
}
