package com.kejipad.app.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.kejipad.app.MainActivity
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/** A user-toggled overlay for the app's own captions; no recording commands or other app content. */
class FloatingCaptionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var ui: Context
    private lateinit var windowManager: WindowManager
    private lateinit var palette: OverlayPalette
    private val tintBindings = mutableListOf<(OverlayPalette) -> Unit>()
    private var rootView: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var collapsed: FrameLayout? = null
    private var pillSurface: LinearLayout? = null
    private var expanded: BoundedCard? = null
    private var pillDot: View? = null
    private var pillLabel: TextView? = null
    private var pillTimer: TextView? = null
    private var headerDot: View? = null
    private var headerLabel: TextView? = null
    private var cardHeaderTime: TextView? = null
    private var aiButton: View? = null
    private var starButton: View? = null
    private var questionBanner: LinearLayout? = null
    private var questionTextView: TextView? = null
    private var aiResultBox: LinearLayout? = null
    private var aiStatusView: TextView? = null
    private var aiTextView: TextView? = null
    private var captionView: TextView? = null
    private var isExpanded = false
    private var currentStatus = OverlayStatus.IDLE
    private var currentActiveQuestion: LiveFeedItem? = null
    private var dismissedQuestionId: String? = null
    private var safe = OverlayFrame(0, 0, 1, 1)
    private var geometry = OverlayGeometry(1, 1, 1, 1)
    private var placement = OverlayPlacement(OverlayDock.RIGHT, 0.62f)
    private var dragging = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        ui = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else this
        windowManager = ui.getSystemService(WindowManager::class.java)
        palette = currentPalette()
        if (!buildOverlayUi()) { stopSelf(); return }
        RecordingSessionManager.setFloatingCaptionActive(true)
        observeSession()
        scope.launch {
            AppRepository.settings.collectLatest { applyPalette() }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (rootView != null) {
            applyPalette()
            rootView?.post { updateWindowGeometry() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopSelf()
            ACTION_TOGGLE_EXPAND -> showExpanded(!isExpanded)
        }
        return START_NOT_STICKY
    }

    private fun currentPalette(): OverlayPalette {
        val settings = AppRepository.settings.value
        val dark = when (settings.uiThemeMode) {
            "dark" -> true
            "light", "warm" -> false
            else -> ui.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        return floatingOverlayPalette(dark, settings.uiAccent, settings.uiOledDark)
    }

    private fun applyPalette() {
        val next = currentPalette()
        if (palette == next) return
        palette = next
        tintBindings.forEach { it(next) }
        updateStatusDots()
    }

    private fun updateStatusDots() {
        val color = palette.status(currentStatus)
        pillDot?.background = roundedBg(color, 99, Color.TRANSPARENT)
        headerDot?.background = roundedBg(color, 99, Color.TRANSPARENT)
    }

    private fun buildOverlayUi(): Boolean {
        val root = FrameLayout(ui).apply { layoutDirection = View.LAYOUT_DIRECTION_LTR }
        val panel = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(10))
        }
        val scroller = BoundedCard(ui).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
            visibility = View.GONE
            addView(panel, FrameLayout.LayoutParams(-1, -2))
        }
        bindTint { scroller.background = roundedBg(it.surface, 20, it.border); scroller.clipToOutline = true }

        val header = row()
        val dragArea = row().apply {
            minimumHeight = dp(OVERLAY_TARGET_DP)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        headerDot = dot()
        dragArea.addView(headerDot)
        val headerStack = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
        headerLabel = label(15f, true, 1) { it.ink }
        cardHeaderTime = label(12f, false, 1) { it.muted }.apply {
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
        }
        headerStack.addView(headerLabel)
        headerStack.addView(cardHeaderTime)
        dragArea.addView(headerStack, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(dragArea, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(action("收起", "收起录音悬浮窗", quiet = true) { showExpanded(false) })
        header.addView(action("关闭", "关闭悬浮窗，不改变录音状态", quiet = true) { stopSelf() })
        panel.addView(header, wide())

        val actions = row()
        val ask = action("问 AI", "就近期字幕问 AI", highlighted = true) {
            if (RecordingSessionManager.state.value.isRecording) RecordingSessionManager.askDeepSeekInFloating()
        }
        val bookmark = action("标重点", "在当前录音标记重点") {
            if (RecordingSessionManager.state.value.isRecording) {
                RecordingSessionManager.addBookmark()
                Toast.makeText(applicationContext, "已标记重点", Toast.LENGTH_SHORT).show()
            }
        }
        actions.addView(ask, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(7) })
        actions.addView(bookmark, LinearLayout.LayoutParams(0, -2, 1f))
        panel.addView(actions, wide(2))
        aiButton = ask
        starButton = bookmark

        val captions = insetCard()
        val capHead = row()
        capHead.addView(label(12f, true, 1) { it.muted }, LinearLayout.LayoutParams(0, -2, 1f))
        (capHead.getChildAt(0) as TextView).text = "实时字幕"
        capHead.addView(action("打开录音台", "返回课记录音台", quiet = true) { openRecorder() })
        captions.addView(capHead, wide())
        captionView = label(13f, false, 3) { it.ink }.apply {
            text = "等待实时字幕"
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, 0, 0, dp(5))
            setOnClickListener { openRecorder() }
        }
        captions.addView(captionView, wide())
        panel.addView(captions, wide(7))

        val question = insetCard().apply { visibility = View.GONE }
        val qHead = row()
        qHead.addView(label(12f, true, 1) { it.accentInk }.apply { text = "课堂提问" }, LinearLayout.LayoutParams(0, -2, 1f))
        qHead.addView(action("速答", "对这条课堂提问速答", quiet = true) {
            currentActiveQuestion?.text?.takeIf { it.isNotBlank() }?.let {
                RecordingSessionManager.askDeepSeekInFloating(questionOverride = it)
            }
        })
        qHead.addView(action("忽略", "隐藏这条提问", quiet = true) {
            dismissedQuestionId = currentActiveQuestion?.id
            questionBanner?.visibility = View.GONE
        })
        question.addView(qHead, wide())
        questionTextView = label(13f, false, 2) { it.ink }
        question.addView(questionTextView, wide())
        panel.addView(question, wide(7))
        questionBanner = question

        val answer = insetCard().apply { visibility = View.GONE }
        val ansHead = row()
        aiStatusView = label(12f, true, 1) { it.accentInk }.apply { text = "随堂速答" }
        ansHead.addView(aiStatusView, LinearLayout.LayoutParams(0, -2, 1f))
        ansHead.addView(action("隐藏", "隐藏这条速答", quiet = true) { RecordingSessionManager.hideFloatingAiResult() })
        answer.addView(ansHead, wide())
        aiTextView = label(13f, false, 6) { it.ink }.apply { setLineSpacing(dp(3).toFloat(), 1f) }
        answer.addView(aiTextView, wide())
        panel.addView(answer, wide(7))
        aiResultBox = answer

        val pill = FrameLayout(ui).apply {
            isClickable = true
            isFocusable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setOnClickListener { showExpanded(true) }
        }
        val strip = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), 0, dp(9), 0)
            isDuplicateParentStateEnabled = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        bindTint { strip.background = stateBg(it.surface, it.accentSurface, 99, it.border) }
        pillDot = dot()
        strip.addView(pillDot)
        pillLabel = label(12f, true, 1) { it.ink }
        strip.addView(pillLabel, LinearLayout.LayoutParams(0, -2, 1f))
        pillTimer = label(12f, true, 1) { it.muted }.apply {
            gravity = Gravity.END
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
        }
        strip.addView(pillTimer, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5) })
        strip.addView(label(15f, false, 1) { it.muted }.apply { text = "›" },
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(7) })
        pill.addView(strip, FrameLayout.LayoutParams(-1, dp(OVERLAY_PILL_VISUAL_DP), Gravity.CENTER))
        root.addView(pill, FrameLayout.LayoutParams(-1, -2))
        root.addView(scroller, FrameLayout.LayoutParams(-1, -2))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Use full display coordinates; the layout below applies the safe insets exactly once.
                setFitInsetsTypes(0)
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            setTitle("课记 Pad · 录音悬浮窗")
        }
        rootView = root
        params = lp
        collapsed = pill
        expanded = scroller
        pillSurface = strip
        safe = measureSafeFrame()
        placement = loadPlacement()
        updateWindowGeometry()
        attachDragAndTap(pill, canClick = true)
        attachDragAndTap(dragArea, canClick = false)
        root.setOnApplyWindowInsetsListener { v, insets ->
            v.post { updateWindowGeometry() }
            insets
        }
        root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) clampPosition()
        }
        updateStatusDots()
        return runCatching { windowManager.addView(root, lp) }.isSuccess
    }

    private fun openRecorder() {
        runCatching {
            startActivity(Intent(this, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_WIDGET_RECORDER)
                .putExtra(MainActivity.EXTRA_INITIAL_TAB, 2)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    private fun showExpanded(value: Boolean) {
        val card = expanded ?: return
        if (isExpanded == value) return
        isExpanded = value
        dragging = false
        card.visibility = if (value) View.VISIBLE else View.GONE
        collapsed?.visibility = if (value) View.GONE else View.VISIBLE
        updateWindowGeometry()
    }

    private fun windowHeight(): Int {
        if (!isExpanded) return geometry.touchHeight
        val card = expanded ?: return geometry.touchHeight
        card.measure(View.MeasureSpec.makeMeasureSpec(geometry.expandedWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(geometry.cardMaxHeight, View.MeasureSpec.AT_MOST))
        return card.measuredHeight.coerceIn(1, geometry.cardMaxHeight)
    }

    private fun widthForMode() = if (isExpanded) geometry.expandedWidth else geometry.closedWidth

    private fun updateWindowGeometry() {
        val root = rootView ?: return
        val lp = params ?: return
        val newSafe = measureSafeFrame()
        val newGeometry = overlayGeometry(newSafe, ui.resources.displayMetrics.density, ui.resources.configuration.fontScale)
        if (safe == newSafe && geometry == newGeometry && lp.width == widthForMode()) {
            clampPosition()
            return
        }
        safe = newSafe
        geometry = newGeometry
        expanded?.cap = geometry.cardMaxHeight
        collapsed?.minimumHeight = geometry.touchHeight
        pillSurface?.let { strip ->
            val h = (geometry.touchHeight - dp(OVERLAY_TARGET_DP - OVERLAY_PILL_VISUAL_DP))
                .coerceIn(1, geometry.touchHeight)
            val p = strip.layoutParams
            if (p.height != h) { p.height = h; strip.layoutParams = p }
        }
        val point = dockedOverlay(safe, widthForMode(), windowHeight(), dp(OVERLAY_EDGE_GAP_DP), placement)
        lp.width = widthForMode()
        lp.x = point.x
        lp.y = point.y
        if (root.isAttachedToWindow) runCatching { windowManager.updateViewLayout(root, lp) }
    }

    private fun clampPosition() {
        val lp = params ?: return
        val point = if (dragging) clampOverlay(safe, widthForMode(), windowHeight(), dp(OVERLAY_EDGE_GAP_DP), lp.x, lp.y)
            else dockedOverlay(safe, widthForMode(), windowHeight(), dp(OVERLAY_EDGE_GAP_DP), placement)
        setPosition(point)
    }

    private fun setPosition(point: OverlayPoint) {
        val root = rootView ?: return
        val lp = params ?: return
        if (lp.x == point.x && lp.y == point.y) return
        lp.x = point.x
        lp.y = point.y
        if (root.isAttachedToWindow) runCatching { windowManager.updateViewLayout(root, lp) }
    }

    @Suppress("DEPRECATION")
    private fun measureSafeFrame(): OverlayFrame {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val types = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                WindowInsets.Type.mandatorySystemGestures()
            val stable = metrics.windowInsets.getInsetsIgnoringVisibility(types)
            val ime = metrics.windowInsets.getInsets(WindowInsets.Type.ime())
            return OverlayFrame(stable.left, stable.top, (metrics.bounds.width() - stable.right).coerceAtLeast(stable.left + 1),
                (metrics.bounds.height() - maxOf(stable.bottom, ime.bottom)).coerceAtLeast(stable.top + 1))
        }
        val dm = DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(dm)
        val insets = rootView?.rootWindowInsets
        val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) insets?.displayCutout else null
        val left = maxOf(insets?.stableInsetLeft ?: 0, cutout?.safeInsetLeft ?: 0)
        val top = maxOf(insets?.stableInsetTop ?: dp(22), cutout?.safeInsetTop ?: 0)
        val end = maxOf(insets?.stableInsetRight ?: 0, cutout?.safeInsetRight ?: 0)
        val bottom = maxOf(insets?.stableInsetBottom ?: dp(22), insets?.systemWindowInsetBottom ?: 0,
            cutout?.safeInsetBottom ?: 0)
        return OverlayFrame(left, top, (dm.widthPixels - end).coerceAtLeast(left + 1),
            (dm.heightPixels - bottom).coerceAtLeast(top + 1))
    }

    private fun loadPlacement(): OverlayPlacement {
        val p = getSharedPreferences(PREFS_FLOATING_POS, Context.MODE_PRIVATE)
        if (p.contains("dock_v2")) {
            val dock = if (p.getBoolean("dock_v2", true)) OverlayDock.RIGHT else OverlayDock.LEFT
            return OverlayPlacement(dock, p.getFloat("fraction_v2", 0.62f))
        }
        if (!p.contains("x") || !p.contains("y")) return OverlayPlacement(OverlayDock.RIGHT, 0.62f)
        val g = overlayGeometry(safe, ui.resources.displayMetrics.density, ui.resources.configuration.fontScale)
        return overlayPlacement(safe, g.closedWidth, g.touchHeight, dp(OVERLAY_EDGE_GAP_DP), p.getInt("x", 0), p.getInt("y", 0))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragAndTap(target: View, canClick: Boolean) {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var tapArmed = false
        val slop = ViewConfiguration.get(ui).scaledTouchSlop
        target.setOnTouchListener { view, event ->
            val lp = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    dragging = false
                    tapArmed = canClick
                    if (canClick) view.isPressed = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (overlayDragExceeded(dx, dy, slop)) dragging = true
                    if (dragging) {
                        tapArmed = false
                        view.isPressed = false
                        setPosition(clampOverlay(safe, widthForMode(), windowHeight(), dp(OVERLAY_EDGE_GAP_DP),
                            startX + dx.roundToInt(), startY + dy.roundToInt()))
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.isPressed = false
                    if (dragging) {
                        placement = overlayPlacement(safe, widthForMode(), windowHeight(), dp(OVERLAY_EDGE_GAP_DP), lp.x, lp.y)
                        dragging = false
                        clampPosition()
                        getSharedPreferences(PREFS_FLOATING_POS, Context.MODE_PRIVATE).edit()
                            .putBoolean("dock_v2", placement.dock == OverlayDock.RIGHT)
                            .putFloat("fraction_v2", placement.yFraction).apply()
                    } else if (tapArmed && !overlayDragExceeded(event.rawX - downX, event.rawY - downY, slop)) {
                        view.performClick()
                    }
                    tapArmed = false
                    true
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                    view.isPressed = false
                    tapArmed = false
                    dragging = false
                    clampPosition()
                    true
                }
                else -> true
            }
        }
    }

    private fun observeSession() {
        scope.launch {
            RecordingSessionManager.state.collectLatest { st ->
                val baseTime = formatElapsedForPill(st.elapsedSec)
                val newStatus = overlayStatus(st.isRecording, st.isPaused)
                if (newStatus != currentStatus) {
                    currentStatus = newStatus
                    updateStatusDots()
                }
                val shownTime = if (st.isRecording) baseTime else "—:—"
                collapsed?.contentDescription = "${newStatus.label}，$shownTime，打开悬浮窗"
                pillLabel?.text = newStatus.label
                pillTimer?.text = shownTime
                headerLabel?.text = newStatus.label
                cardHeaderTime?.text = if (st.isPaused && st.nextAutoResumeAtMillis > 0L) {
                    "$shownTime · ${st.nextAutoResumeLabel} 续录"
                } else shownTime
                aiButton?.isEnabled = st.isRecording
                starButton?.isEnabled = st.isRecording

                val visibleQuestion = resolveVisibleFloatingQuestion(st, dismissedQuestionId)
                currentActiveQuestion = visibleQuestion
                questionBanner?.visibility = if (visibleQuestion == null) View.GONE else View.VISIBLE
                if (visibleQuestion != null) questionTextView?.text = visibleQuestion.text

                if (st.floatingAiVisible) {
                    aiResultBox?.visibility = View.VISIBLE
                    aiStatusView?.text = st.floatingAiStatus.ifBlank { "随堂速答" }
                    val cleanAnswer = st.floatingAiAnswer.replace("**", "")
                        .replace("### ", "").replace("## ", "").trim()
                    aiTextView?.text = cleanAnswer.ifBlank { "正在检索资料并整理直答结论…" }
                } else {
                    aiResultBox?.visibility = View.GONE
                }

                val lines = st.liveFeed.filter { it.type == LiveFeedType.SPEECH }.take(2)
                    .reversed().map { it.text }.toMutableList()
                if (st.livePartialText.isNotBlank()) lines.add("… ${st.livePartialText}")
                captionView?.text = when {
                    lines.isNotEmpty() -> lines.joinToString("\n")
                    st.isRecording -> st.liveStatusHint
                    else -> "当前未录音，可返回录音台"
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { rootView?.let { windowManager.removeView(it) } }
        rootView = null
        tintBindings.clear()
        RecordingSessionManager.setFloatingCaptionActive(false)
        super.onDestroy()
    }

    private fun row() = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun wide(top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun bindTint(binding: (OverlayPalette) -> Unit) { tintBindings += binding; binding(palette) }

    private fun label(sp: Float, heavy: Boolean, lines: Int, color: (OverlayPalette) -> Int) = TextView(ui).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (heavy) setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        bindTint { setTextColor(color(it)) }
    }

    private fun action(
        caption: String, detail: String, quiet: Boolean = false, highlighted: Boolean = false, onClick: () -> Unit
    ): TextView = label(if (quiet) 12f else 13f, true, 1) { if (highlighted) it.accentInk else it.ink }.apply {
        text = caption
        contentDescription = detail
        minWidth = dp(OVERLAY_TARGET_DP)
        minimumHeight = dp(OVERLAY_TARGET_DP)
        gravity = Gravity.CENTER
        setPadding(dp(if (quiet) 6 else 10), 0, dp(if (quiet) 6 else 10), 0)
        setOnClickListener { onClick() }
        bindTint {
            background = stateBg(if (quiet) Color.TRANSPARENT else if (highlighted) it.accentSurface else it.soft,
                if (highlighted) it.soft else it.accentSurface, 11, Color.TRANSPARENT)
            setTextColor(android.content.res.ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(it.muted, if (highlighted) it.accentInk else it.ink)))
        }
    }

    private fun insetCard() = LinearLayout(ui).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), 0, dp(10), dp(7))
        bindTint { background = roundedBg(it.soft, 12, Color.TRANSPARENT) }
    }

    private fun dot() = View(ui).apply {
        layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(7) }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun stateBg(fill: Int, pressed: Int, radius: Int, border: Int) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), roundedBg(pressed, radius, border))
        addState(intArrayOf(), roundedBg(fill, radius, border))
    }

    private fun roundedBg(fill: Int, radius: Int, border: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (border != Color.TRANSPARENT) setStroke(dp(1), border)
    }

    private fun dp(value: Int): Int = (value * ui.resources.displayMetrics.density).roundToInt()

    private class BoundedCard(context: Context) : ScrollView(context) {
        var cap: Int = Int.MAX_VALUE
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val callerLimit = if (View.MeasureSpec.getMode(heightMeasureSpec) == View.MeasureSpec.UNSPECIFIED)
                cap else minOf(cap, View.MeasureSpec.getSize(heightMeasureSpec))
            super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(callerLimit, View.MeasureSpec.AT_MOST))
        }
    }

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
