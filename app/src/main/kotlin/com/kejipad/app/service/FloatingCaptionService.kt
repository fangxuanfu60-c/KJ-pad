package com.kejipad.app.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.kejipad.app.MainActivity
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * 应用外极简迷你悬浮提词窗服务：
 * 1) 平时仅保留顶部极简控制条与 2~3 行实录，讲课过渡设问不弹框打扰；
 * 2) 仅在近期（<=45秒且老师尚未继续讲满2句）真互动提问时短时显示提示条，支持一键×关闭；
 * 3) 随时点击「⚡问AI」可基于最近几句实录就地召唤 DeepSeek V4.1 给出 3 行精炼结论。
 */
class FloatingCaptionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private var rootView: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null

    private var collapsedPill: LinearLayout? = null
    private var expandedCard: LinearLayout? = null
    private var pillDotView: View? = null
    private var pillTextView: TextView? = null
    private var cardHeaderTime: TextView? = null
    private var questionBanner: LinearLayout? = null
    private var questionTextView: TextView? = null
    private var aiResultBox: LinearLayout? = null
    private var aiStatusView: TextView? = null
    private var aiTextView: TextView? = null
    private var captionView: TextView? = null

    private var isExpanded = false
    private var currentActiveQuestion: LiveFeedItem? = null
    private var dismissedQuestionId: String? = null
    private var snapAnimator: android.animation.ValueAnimator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        buildOverlayUi()
        RecordingSessionManager.setFloatingCaptionActive(true)
        observeSession()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopSelf()
            ACTION_TOGGLE_EXPAND -> {
                isExpanded = !isExpanded
                applyExpandState()
            }
        }
        return START_NOT_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildOverlayUi() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        // 1. 展开态小提词卡（宽约 300dp，克制紧凑，不挡 PPT）
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.parseColor("#EB0F172A"), 16f, Color.parseColor("#5538BDF8"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            visibility = View.GONE
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTxt = TextView(this).apply {
            text = "老师正在讲"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val timerTxt = TextView(this).apply {
            text = "00:00"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, dp(6), 0)
        }
        val askAiBtn = TextView(this).apply {
            text = "⚡问AI"
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = roundedBg(Color.parseColor("#2563EB"), 8f, Color.TRANSPARENT)
            setPadding(dp(7), dp(3), dp(7), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(5) }
            setOnClickListener {
                RecordingSessionManager.askDeepSeekInFloating()
            }
        }
        val starBtn = TextView(this).apply {
            text = "★重点"
            setTextColor(Color.parseColor("#FBBF24"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            background = roundedBg(Color.parseColor("#25FBBF24"), 8f, Color.TRANSPARENT)
            setPadding(dp(6), dp(3), dp(6), dp(3))
            setOnClickListener {
                RecordingSessionManager.addBookmark()
                Toast.makeText(applicationContext, "已无声标重点", Toast.LENGTH_SHORT).show()
            }
        }
        val collapseBtn = TextView(this).apply {
            text = "收起"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(7), dp(3), dp(3), dp(3))
            setOnClickListener {
                isExpanded = false
                applyExpandState()
            }
        }
        val closeBtn = TextView(this).apply {
            text = "×"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(5), dp(2), dp(2), dp(2))
            setOnClickListener { stopSelf() }
        }
        headerRow.addView(titleTxt)
        headerRow.addView(timerTxt)
        headerRow.addView(askAiBtn)
        headerRow.addView(starBtn)
        headerRow.addView(collapseBtn)
        headerRow.addView(closeBtn)

        // 可自动消失 & 可手动关闭的短时点名提问提示条（默认隐藏，避免设问刷屏）
        val qBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.parseColor("#2E2563EB"), 10f, Color.parseColor("#4460A5FA"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val qTopRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val qTagTxt = TextView(this).apply {
            text = "？ 刚捕获点名/停顿提问"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val qQuickBtn = TextView(this).apply {
            text = "速答"
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = roundedBg(Color.parseColor("#2563EB"), 6f, Color.TRANSPARENT)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            setOnClickListener {
                val qText = currentActiveQuestion?.text.orEmpty()
                if (qText.isNotBlank()) {
                    RecordingSessionManager.askDeepSeekInFloating(questionOverride = qText)
                }
            }
        }
        val qDismissBtn = TextView(this).apply {
            text = "×"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(8), dp(1), dp(2), dp(1))
            setOnClickListener {
                dismissedQuestionId = currentActiveQuestion?.id
                qBanner.visibility = View.GONE
            }
        }
        qTopRow.addView(qTagTxt)
        qTopRow.addView(qQuickBtn)
        qTopRow.addView(qDismissBtn)

        val qTextView = TextView(this).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        }
        qBanner.addView(qTopRow)
        qBanner.addView(qTextView)

        // DeepSeek V4.1 悬浮速答精简结果盒
        val aiBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.parseColor("#221D4ED8"), 10f, Color.parseColor("#553B82F6"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        val aiHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val aiStatusTxt = TextView(this).apply {
            text = "随堂速答"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val aiHideBtn = TextView(this).apply {
            text = "隐藏"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(6), dp(1), dp(2), dp(1))
            setOnClickListener {
                RecordingSessionManager.hideFloatingAiResult()
            }
        }
        aiHeaderRow.addView(aiStatusTxt)
        aiHeaderRow.addView(aiHideBtn)

        val aiBodyTxt = TextView(this).apply {
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setLineSpacing(dp(2).toFloat(), 1.0f)
            maxLines = 6
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(3) }
        }
        aiBox.addView(aiHeaderRow)
        aiBox.addView(aiBodyTxt)

        val cView = TextView(this).apply {
            text = "正在等待老师说话字幕..."
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(dp(2).toFloat(), 1.0f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener {
                runCatching {
                    startActivity(
                        Intent(applicationContext, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                    )
                }
            }
        }

        card.addView(headerRow)
        card.addView(qBanner)
        card.addView(aiBox)
        card.addView(cView)

        // 2. 收起态：极小 42dp 半透明圆角悬浮按钮，贴边低调不惹眼
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = roundedBg(Color.parseColor("#CC1E293B"), 99f, Color.parseColor("#6638BDF8"))
            setPadding(dp(11), dp(8), dp(11), dp(8))
        }
        val dot = View(this).apply {
            background = roundedBg(Color.parseColor("#22C55E"), 99f, Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { rightMargin = dp(5) }
        }
        val pillTxt = TextView(this).apply {
            text = "记"
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        pill.addView(dot)
        pill.addView(pillTxt)

        val marginTop = LinearLayout.LayoutParams(dp(304), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        }
        container.addView(card, marginTop)
        container.addView(pill)

        val dm = resources.displayMetrics
        val posPrefs = getSharedPreferences(PREFS_FLOATING_POS, Context.MODE_PRIVATE)
        val defaultX = (dm.widthPixels - dp(96)).coerceAtLeast(16)
        val defaultY = (dm.heightPixels * 0.65f).toInt()
        val savedX = if (posPrefs.contains("x")) posPrefs.getInt("x", defaultX) else defaultX
        val savedY = if (posPrefs.contains("y")) posPrefs.getInt("y", defaultY) else defaultY
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX.coerceIn(0, (dm.widthPixels - dp(56)).coerceAtLeast(0))
            y = savedY.coerceIn(dp(24), (dm.heightPixels - dp(56)).coerceAtLeast(dp(24)))
        }

        attachDragAndTap(pill, lp, onTap = {
            isExpanded = !isExpanded
            applyExpandState()
        })
        attachDragAndTap(headerRow, lp, onTap = null)

        windowManager.addView(container, lp)
        rootView = container
        params = lp
        collapsedPill = pill
        expandedCard = card
        pillDotView = dot
        pillTextView = pillTxt
        cardHeaderTime = timerTxt
        questionBanner = qBanner
        questionTextView = qTextView
        aiResultBox = aiBox
        aiStatusView = aiStatusTxt
        aiTextView = aiBodyTxt
        captionView = cView
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTap(
        target: View,
        lp: WindowManager.LayoutParams,
        onTap: (() -> Unit)?
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val slop = dp(6).toFloat()

        target.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    snapAnimator = null
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        lp.x = (startX + dx.toInt()).coerceAtLeast(0)
                        lp.y = (startY + dy.toInt()).coerceAtLeast(dp(24))
                        runCatching { windowManager.updateViewLayout(rootView, lp) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onTap?.invoke()
                    } else {
                        snapFloatingToNearestEdge(lp)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun applyExpandState() {
        val card = expandedCard ?: return
        card.animate().cancel()
        if (isExpanded) {
            if (card.visibility != View.VISIBLE) {
                card.alpha = 0f
                card.translationY = -dp(6).toFloat()
            }
            card.visibility = View.VISIBLE
            card.animate().alpha(1f).translationY(0f).setDuration(155L).start()
        } else {
            card.animate().alpha(0f).translationY(-dp(6).toFloat()).setDuration(105L)
                .withEndAction { if (!isExpanded) card.visibility = View.GONE }.start()
        }
    }

    private fun observeSession() {
        scope.launch {
            RecordingSessionManager.state.collectLatest { st ->
                val baseTime = formatElapsedForPill(st.elapsedSec)
                cardHeaderTime?.text = if (st.isPaused && st.nextAutoResumeAtMillis > 0L) {
                    "$baseTime · ${st.nextAutoResumeLabel}续录"
                } else {
                    baseTime
                }
                pillTextView?.text = when {
                    !st.isRecording -> "记"
                    st.isPaused -> "暂停 $baseTime"
                    else -> baseTime
                }
                pillDotView?.background = roundedBg(
                    when {
                        !st.isRecording -> Color.parseColor("#94A3B8")
                        st.isPaused -> Color.parseColor("#F59E0B")
                        else -> Color.parseColor("#22C55E")
                    },
                    99f,
                    Color.TRANSPARENT
                )

                val visibleQuestion = resolveVisibleFloatingQuestion(st, dismissedQuestionId)
                currentActiveQuestion = visibleQuestion
                if (visibleQuestion != null) {
                    questionBanner?.visibility = View.VISIBLE
                    questionTextView?.text = visibleQuestion.text
                } else {
                    questionBanner?.visibility = View.GONE
                }

                if (st.floatingAiVisible) {
                    aiResultBox?.visibility = View.VISIBLE
                    aiStatusView?.text = st.floatingAiStatus.ifBlank { "随堂速答" }
                    val cleanAnswer = st.floatingAiAnswer
                        .replace("**", "")
                        .replace("### ", "")
                        .replace("## ", "")
                        .trim()
                    aiTextView?.text = cleanAnswer.ifBlank { "正在检索资料并整理直答结论…" }
                } else {
                    aiResultBox?.visibility = View.GONE
                }

                val recentSpeeches = st.liveFeed
                    .filter { it.type == LiveFeedType.SPEECH }
                    .take(2)
                    .reversed()
                    .map { it.text }
                val lines = recentSpeeches.toMutableList()
                if (st.livePartialText.isNotBlank()) {
                    lines.add("… ${st.livePartialText}")
                }
                captionView?.text = if (lines.isNotEmpty()) {
                    lines.joinToString("\n")
                } else if (st.isRecording) {
                    st.liveStatusHint
                } else {
                    "当前未在录音，点击卡片可回到课记 Pad"
                }
            }
        }
    }

    private fun snapFloatingToNearestEdge(lp: WindowManager.LayoutParams) {
        val dm = resources.displayMetrics
        val viewW = rootView?.width?.takeIf { it > 0 } ?: dp(96)
        val margin = dp(8)
        val leftX = margin
        val rightX = (dm.widthPixels - viewW - margin).coerceAtLeast(margin)
        val targetX = if (lp.x + viewW / 2 < dm.widthPixels / 2) leftX else rightX
        val clampedY = lp.y.coerceIn(dp(24), (dm.heightPixels - dp(56)).coerceAtLeast(dp(24)))
        lp.y = clampedY
        if (abs(lp.x - targetX) <= 2) {
            lp.x = targetX
            runCatching { windowManager.updateViewLayout(rootView, lp) }
            getSharedPreferences(PREFS_FLOATING_POS, Context.MODE_PRIVATE)
                .edit().putInt("x", targetX).putInt("y", clampedY).apply()
            return
        }
        snapAnimator?.cancel()
        snapAnimator = android.animation.ValueAnimator.ofInt(lp.x, targetX).apply {
            duration = 240L
            interpolator = android.view.animation.DecelerateInterpolator(1.8f)
            addUpdateListener { anim ->
                lp.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(rootView, lp) }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!cancelled) {
                        lp.x = targetX
                        runCatching { windowManager.updateViewLayout(rootView, lp) }
                        getSharedPreferences(PREFS_FLOATING_POS, Context.MODE_PRIVATE)
                            .edit().putInt("x", targetX).putInt("y", clampedY).apply()
                    }
                    if (snapAnimator === animation) snapAnimator = null
                }
            })
            start()
        }
    }

    override fun onDestroy() {
        snapAnimator?.cancel()
        snapAnimator = null
        scope.cancel()
        runCatching { rootView?.let { windowManager.removeView(it) } }
        rootView = null
        RecordingSessionManager.setFloatingCaptionActive(false)
        super.onDestroy()
    }

    private fun roundedBg(fillColor: Int, radiusDp: Float, strokeColor: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val ACTION_STOP = "com.kejipad.app.FLOAT_STOP"
        private const val ACTION_TOGGLE_EXPAND = "com.kejipad.app.FLOAT_TOGGLE_EXPAND"
        private const val PREFS_FLOATING_POS = "floating_caption_pos"
        private const val QUESTION_TTL_SEC = 45
        private const val MAX_SPEECH_AFTER_QUESTION = 2

        internal fun formatElapsedForPill(elapsedSec: Int): String {
            val s = elapsedSec.coerceAtLeast(0)
            val h = s / 3600
            val m = (s % 3600) / 60
            val sec = s % 60
            return if (h > 0) {
                String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
            } else {
                String.format(Locale.US, "%02d:%02d", m, sec)
            }
        }

        /**
         * 悬浮窗短时提问显示约束：
         * 1) 未被手动点击 × 忽略；
         * 2) 距捕获时间 <= 45 秒；
         * 3) 提问之后老师尚未继续连续讲满 2 句新实录（一旦接着往下讲课即自动隐藏，绝不霸屏）。
         */
        internal fun resolveVisibleFloatingQuestion(
            state: RecordingUiState,
            dismissedQuestionId: String?
        ): LiveFeedItem? {
            val latestQ = state.liveFeed.firstOrNull { it.type == LiveFeedType.QUESTION } ?: return null
            if (latestQ.id == dismissedQuestionId) return null
            val ageSec = state.elapsedSec - latestQ.timeSec
            if (ageSec < 0 || ageSec > QUESTION_TTL_SEC) return null
            val speechSinceQuestion = state.liveFeed
                .takeWhile { it.id != latestQ.id }
                .count { it.type == LiveFeedType.SPEECH }
            if (speechSinceQuestion >= MAX_SPEECH_AFTER_QUESTION) return null
            return latestQ
        }

        fun toggle(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            if (RecordingSessionManager.state.value.floatingCaptionActive) {
                stop(context)
            } else {
                start(context)
            }
            return true
        }

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            runCatching { context.startService(Intent(context, FloatingCaptionService::class.java)) }
            return true
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, FloatingCaptionService::class.java)) }
        }
    }
}
