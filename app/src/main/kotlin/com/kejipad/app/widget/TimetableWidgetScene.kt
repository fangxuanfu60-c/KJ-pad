package com.kejipad.app.widget

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal sealed interface TimetablePrimitive {
    val x: Float
    val y: Float
    val width: Float
    val color: Int

    data class Shape(override val x: Float, override val y: Float, override val width: Float,
        val height: Float, override val color: Int, val corner: Float) : TimetablePrimitive
    data class Label(val text: String, override val x: Float, override val y: Float, override val width: Float,
        val size: Float, override val color: Int, val bold: Boolean, val align: WidgetTextAlign,
        val maxLines: Int) : TimetablePrimitive
}

internal class TimetableScene : WidgetDrawing {
    val elements = ArrayList<TimetablePrimitive>()

    override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, radius: Float) {
        if (w > 0f && h > 0f) elements += TimetablePrimitive.Shape(x, y, w, h, color, radius)
    }

    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, thickness: Float) {
        val thick = thickness.coerceAtLeast(0.7f)
        when {
            abs(x1 - x2) < 0.01f -> rect(x1, minOf(y1, y2), thick, abs(y2 - y1), color)
            abs(y1 - y2) < 0.01f -> rect(minOf(x1, x2), y1, abs(x2 - x1), thick, color)
            else -> error("Only orthogonal timetable dividers are supported")
        }
    }

    override fun text(label: String, x: Float, y: Float, width: Float, size: Float, color: Int,
        bold: Boolean, align: WidgetTextAlign, maxLines: Int) {
        if (width >= 1f && label.isNotBlank()) {
            elements += TimetablePrimitive.Label(label.replace('\n', ' ').replace('\r', ' '),
                x, y, width, size, color, bold, align, maxLines.coerceIn(1, 2))
        }
    }
}

internal fun timetableScenes(
    lightOrFixed: TimetableWidgetPresentation,
    dark: TimetableWidgetPresentation?,
    w: Int,
    h: Int,
    radius: Float
): List<Pair<TimetablePrimitive, Int?>> {
    fun render(p: TimetableWidgetPresentation) = TimetableScene().apply { p.draw(this, w.toFloat(), h.toFloat(), radius) }.elements
    val first = render(lightOrFixed)
    if (dark == null) return first.map { it to null }
    val second = render(dark)
    require(first.size == second.size)
    return first.zip(second).map { (base, night) ->
        // Theme changes colors, not structure, text, or hit area.
        val recolored = when (base) {
            is TimetablePrimitive.Shape -> base.copy(color = night.color)
            is TimetablePrimitive.Label -> base.copy(color = night.color)
        }
        require(recolored == night)
        base to night.color
    }
}

internal data class WidgetRasterSize(val pxWidth: Int, val pxHeight: Int)

internal fun timetableRasterSize(wDp: Int, hDp: Int, density: Float, pixelBudget: Int): WidgetRasterSize {
    val w = wDp.coerceAtLeast(1)
    val h = hDp.coerceAtLeast(1)
    val budget = pixelBudget.coerceAtLeast(1)
    val deviceScale = if (density.isFinite() && density > 0f) density else 1f
    val naturalW = (w * deviceScale).roundToInt().coerceAtLeast(1)
    val naturalH = (h * deviceScale).roundToInt().coerceAtLeast(1)
    if (naturalW.toLong() * naturalH <= budget) return WidgetRasterSize(naturalW, naturalH)
    val scale = sqrt(budget.toDouble() / (w.toLong() * h))
    val width = floor(w * scale).toInt().coerceIn(1, budget)
    val height = floor(h * scale).toInt().coerceIn(1, budget / width)
    return WidgetRasterSize(width, height)
}

internal fun timetableRasterBudget(screenWidth: Int, screenHeight: Int, pictureCount: Int): Int {
    // Stay below Android's 1.5 screenful budget even if every responsive day/night picture is retained.
    val area = screenWidth.coerceAtLeast(1).toLong() * screenHeight.coerceAtLeast(1)
    return (area / pictureCount.coerceAtLeast(1)).coerceIn(1, 3_000_000L).toInt()
}
