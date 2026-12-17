package com.kejipad.app.service

import androidx.compose.ui.graphics.toArgb
import com.kejipad.app.ui.theme.resolveKeJiColorScheme
import kotlin.math.roundToInt

internal data class OverlayFrame(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = (right - left).coerceAtLeast(1)
    val height get() = (bottom - top).coerceAtLeast(1)
}

internal data class OverlayPoint(val x: Int, val y: Int)
internal enum class OverlayDock { LEFT, RIGHT }
internal data class OverlayPlacement(val dock: OverlayDock, val yFraction: Float)
internal data class OverlayGeometry(val expandedWidth: Int, val closedWidth: Int, val touchHeight: Int, val cardMaxHeight: Int)
internal const val OVERLAY_PILL_VISUAL_DP = 36
internal const val OVERLAY_TARGET_DP = 48
internal const val OVERLAY_EDGE_GAP_DP = 8

internal fun overlayGeometry(safe: OverlayFrame, density: Float, fontScale: Float): OverlayGeometry {
    fun dp(value: Int) = (value * density).roundToInt()
    val usableW = (safe.width - dp(OVERLAY_EDGE_GAP_DP * 2)).coerceAtLeast(1)
    val usableH = (safe.height - dp(OVERLAY_EDGE_GAP_DP * 2)).coerceAtLeast(1)
    val font = fontScale.coerceIn(1f, 1.6f)
    val closedW = (dp(142) * font).roundToInt()
    val closedH = (dp(OVERLAY_TARGET_DP) * (1f + (font - 1f) * 0.35f)).roundToInt()
    return OverlayGeometry(dp(if (font >= 1.33f) 358 else 330).coerceAtMost(usableW),
        closedW.coerceAtMost(usableW), closedH.coerceAtMost(usableH), dp(380).coerceAtMost(usableH))
}

internal fun clampOverlay(safe: OverlayFrame, width: Int, height: Int, gap: Int, x: Int, y: Int): OverlayPoint {
    val loX = safe.left + gap
    val loY = safe.top + gap
    return OverlayPoint(x.coerceIn(loX, (safe.right - gap - width).coerceAtLeast(loX)),
        y.coerceIn(loY, (safe.bottom - gap - height).coerceAtLeast(loY)))
}

internal fun overlayPlacement(safe: OverlayFrame, width: Int, height: Int, gap: Int, x: Int, y: Int): OverlayPlacement {
    val point = clampOverlay(safe, width, height, gap, x, y)
    val space = (safe.height - 2 * gap - height).coerceAtLeast(1)
    return OverlayPlacement(if (point.x.toLong() * 2 + width < safe.left + safe.right) OverlayDock.LEFT else OverlayDock.RIGHT,
        ((point.y - safe.top - gap).toFloat() / space).coerceIn(0f, 1f))
}

internal fun dockedOverlay(safe: OverlayFrame, width: Int, height: Int, gap: Int, dock: OverlayPlacement): OverlayPoint {
    val x = if (dock.dock == OverlayDock.LEFT) safe.left + gap else safe.right - gap - width
    val space = (safe.height - 2 * gap - height).coerceAtLeast(0)
    val frac = if (dock.yFraction.isFinite()) dock.yFraction.coerceIn(0f, 1f) else 0.60f
    return clampOverlay(safe, width, height, gap, x, safe.top + gap + (space * frac).roundToInt())
}

internal fun overlayDragExceeded(dx: Float, dy: Float, slop: Int): Boolean =
    dx * dx + dy * dy > slop.toFloat() * slop

internal enum class OverlayStatus(val label: String) { IDLE("未录音"), RECORDING("录音中"), PAUSED("已暂停") }
internal fun overlayStatus(isRecording: Boolean, isPaused: Boolean): OverlayStatus = when {
    !isRecording -> OverlayStatus.IDLE
    isPaused -> OverlayStatus.PAUSED
    else -> OverlayStatus.RECORDING
}

internal data class OverlayPalette(
    val surface: Int, val ink: Int, val muted: Int, val border: Int, val soft: Int,
    val accentInk: Int, val accentSurface: Int, val recording: Int, val paused: Int
) {
    fun status(status: OverlayStatus) = when (status) {
        OverlayStatus.IDLE -> muted
        OverlayStatus.RECORDING -> recording
        OverlayStatus.PAUSED -> paused
    }
}

internal fun floatingOverlayPalette(dark: Boolean, accent: String, oled: Boolean): OverlayPalette {
    val scheme = resolveKeJiColorScheme(dark, oled, accent)
    return OverlayPalette(scheme.surface.toArgb(), scheme.onSurface.toArgb(), scheme.onSurfaceVariant.toArgb(),
        scheme.outlineVariant.toArgb(), scheme.surfaceContainer.toArgb(), scheme.onPrimaryContainer.toArgb(),
        scheme.primaryContainer.toArgb(), if (dark) 0xFFF4A499.toInt() else 0xFF9A3E36.toInt(),
        if (dark) 0xFFF2CB82.toInt() else 0xFF805312.toInt())
}
