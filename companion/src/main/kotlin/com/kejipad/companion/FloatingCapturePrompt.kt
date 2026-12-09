package com.kejipad.companion

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.kejipad.remotecam.protocol.RemoteCaptureSession

/**
 * Displays a crisp system-level floating confirmation card over any running app
 * when [Settings.canDrawOverlays] is granted, bypassing Android 10+ background activity
 * launch blocks on Chinese OEMs.
 */
object FloatingCapturePrompt {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var attachedView: View? = null
    private var currentRequestId: String? = null

    fun show(context: Context, session: RemoteCaptureSession) {
        val app = context.applicationContext
        if (!Settings.canDrawOverlays(app)) return

        mainHandler.post {
            dismissInternal(app)
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            val density = app.resources.displayMetrics.density
            fun dp(v: Int): Int = (v * density).toInt()

            val card = LinearLayout(app).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(18))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0F172A"))
                    cornerRadius = dp(22).toFloat()
                    setStroke(dp(1), Color.parseColor("#38BDF8"))
                }
                elevation = dp(12).toFloat()
            }

            val badgeRow = LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val dot = View(app).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#10B981"))
                }
            }
            badgeRow.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(8)
            })
            val badgeText = TextView(app).apply {
                text = "课记拍照助手 · 跨屏协同"
                setTextColor(Color.parseColor("#93C5FD"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, Typeface.BOLD)
            }
            badgeRow.addView(badgeText)
            card.addView(badgeRow)

            val title = TextView(app).apply {
                text = "平板请求借用手机相机"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dp(8), 0, dp(4))
            }
            card.addView(title)

            val info = TextView(app).apply {
                text = "来自：${session.requesterName}  |  课程：《${session.courseName}》"
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(0, 0, 0, dp(16))
            }
            card.addView(info)

            val btnRow = LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL
                weightSum = 2.4f
            }

            val rejectBtn = TextView(app).apply {
                text = "拒绝"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#FCA5A5"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1E293B"))
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), Color.parseColor("#475569"))
                }
                setOnClickListener {
                    dismissInternal(app)
                    RemoteCameraCoordinator.rejectRequest(session.requestId)
                }
            }
            btnRow.addView(
                rejectBtn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                    marginEnd = dp(10)
                }
            )

            val allowBtn = TextView(app).apply {
                text = "允许并拍照"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#2563EB"))
                    cornerRadius = dp(12).toFloat()
                }
                setOnClickListener {
                    dismissInternal(app)
                    runCatching {
                        app.startActivity(RemoteCameraShotActivity.createLaunchIntent(app, session.requestId))
                    }
                }
            }
            btnRow.addView(
                allowBtn,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f)
            )
            card.addView(btnRow)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val widthPx = (app.resources.displayMetrics.widthPixels * 0.90f).toInt()
            val params = WindowManager.LayoutParams(
                widthPx,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(48)
            }

            runCatching {
                wm.addView(card, params)
                attachedView = card
                currentRequestId = session.requestId
            }
        }
    }

    fun showDirectCameraChip(context: Context, session: RemoteCaptureSession) {
        val app = context.applicationContext
        if (!Settings.canDrawOverlays(app)) return

        mainHandler.post {
            dismissInternal(app)
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            val density = app.resources.displayMetrics.density
            fun dp(v: Int): Int = (v * density).toInt()

            val row = LinearLayout(app).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(12), dp(12))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0F172A"))
                    cornerRadius = dp(999).toFloat()
                    setStroke(dp(1), Color.parseColor("#38BDF8"))
                }
                elevation = dp(12).toFloat()
            }

            val label = TextView(app).apply {
                text = "📷 平板呼叫拍照 · 点此进相机"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 0, dp(10), 0)
                setOnClickListener {
                    dismissInternal(app)
                    runCatching {
                        app.startActivity(RemoteCameraShotActivity.createLaunchIntent(app, session.requestId))
                    }
                }
            }
            row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

            val closeBtn = TextView(app).apply {
                text = "✕"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    dismissInternal(app)
                    RemoteCameraCoordinator.rejectRequest(session.requestId)
                }
            }
            row.addView(closeBtn)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val widthPx = (app.resources.displayMetrics.widthPixels * 0.88f).toInt()
            val params = WindowManager.LayoutParams(
                widthPx,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(42)
            }

            runCatching {
                wm.addView(row, params)
                attachedView = row
                currentRequestId = session.requestId
            }
        }
    }

    fun dismiss(context: Context) {
        val app = context.applicationContext
        mainHandler.post { dismissInternal(app) }
    }

    private fun dismissInternal(app: Context) {
        val view = attachedView ?: return
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        runCatching { wm?.removeViewImmediate(view) }
        attachedView = null
        currentRequestId = null
    }
}
