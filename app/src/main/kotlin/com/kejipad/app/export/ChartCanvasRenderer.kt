package com.kejipad.app.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ChartRenderPalette(
    val backgroundColor: Int,
    val borderColor: Int,
    val gridColor: Int,
    val axisColor: Int,
    val textColor: Int,
    val mutedTextColor: Int,
    val seriesColors: List<Int>
) {
    companion object {
        fun lightDefault(): ChartRenderPalette = ChartRenderPalette(
            backgroundColor = Color.parseColor("#FFFFFF"),
            borderColor = Color.parseColor("#CBD5E1"),
            gridColor = Color.parseColor("#E2E8F0"),
            axisColor = Color.parseColor("#64748B"),
            textColor = Color.parseColor("#0F172A"),
            mutedTextColor = Color.parseColor("#475569"),
            seriesColors = listOf(
                Color.parseColor("#2563EB"),
                Color.parseColor("#D97706"),
                Color.parseColor("#059669"),
                Color.parseColor("#DC2626"),
                Color.parseColor("#7C3AED"),
                Color.parseColor("#0891B2")
            )
        )
    }
}

/**
 * 原生矢量图表绘制引擎：统一向 Compose Canvas、Android PdfDocument 矢量画布、Word 导出高清 PNG 位图输出，
 * 避免网页/SVG 字体与折行失效导致导出断链。
 */
object ChartCanvasRenderer {

    fun drawChart(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        spec: ChartSpec,
        palette: ChartRenderPalette = ChartRenderPalette.lightDefault(),
        scaleFactor: Float = 1f
    ) {
        if (width < 40f || height < 40f || spec.series.isEmpty()) return

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.backgroundColor
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.borderColor
            style = Paint.Style.STROKE
            strokeWidth = 1f * scaleFactor
        }
        val cardRect = RectF(left, top, left + width, top + height)
        canvas.drawRoundRect(cardRect, 10f * scaleFactor, 10f * scaleFactor, bgPaint)
        canvas.drawRoundRect(cardRect, 10f * scaleFactor, 10f * scaleFactor, borderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textColor
            textSize = 12.5f * scaleFactor
            isFakeBoldText = true
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.mutedTextColor
            textSize = 9.5f * scaleFactor
        }
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.gridColor
            strokeWidth = 0.8f * scaleFactor
            style = Paint.Style.STROKE
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.axisColor
            strokeWidth = 1.2f * scaleFactor
            style = Paint.Style.STROKE
        }

        val padX = 14f * scaleFactor
        val padTop = 12f * scaleFactor
        val titleY = top + padTop + titlePaint.textSize
        canvas.drawText(spec.title, left + padX, titleY, titlePaint)

        // 图例一行紧凑平铺在标题下方
        var legendX = left + padX
        val legendY = titleY + 14f * scaleFactor
        spec.series.forEachIndexed { idx, s ->
            val sColor = resolveSeriesColor(s, idx, palette)
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sColor
                style = Paint.Style.FILL
            }
            val itemW = 12f * scaleFactor + labelPaint.measureText(s.name) + 12f * scaleFactor
            if (legendX + itemW <= left + width - padX) {
                canvas.drawCircle(legendX + 4f * scaleFactor, legendY - 3f * scaleFactor, 3.5f * scaleFactor, dotPaint)
                canvas.drawText(s.name, legendX + 11f * scaleFactor, legendY, labelPaint)
                legendX += itemW
            }
        }

        val plotLeft = left + 46f * scaleFactor
        val plotRight = left + width - 16f * scaleFactor
        val plotTop = legendY + 12f * scaleFactor
        val bottomExtra = when {
            spec.categories.isNotEmpty() && spec.xLabel.isNotBlank() -> 40f
            spec.categories.isNotEmpty() -> 32f
            spec.xLabel.isNotBlank() -> 34f
            else -> 24f
        }
        val plotBottom = top + height - bottomExtra * scaleFactor
        if (plotRight - plotLeft < 30f || plotBottom - plotTop < 30f) return

        val isCategoryBar = spec.type == ChartType.BAR
        val categoryCount = max(
            spec.categories.size,
            spec.series.maxOfOrNull { it.data.size } ?: 0
        ).coerceAtLeast(1)

        val allY = buildList {
            spec.series.forEach { s -> s.data.forEach { add(it.y) } }
            spec.points.forEach { add(it.y) }
            if (isCategoryBar) add(0.0)
        }
        val (baseYMin, baseYMax) = computeNiceBounds(allY.minOrNull() ?: 0.0, allY.maxOrNull() ?: 1.0, includeZero = isCategoryBar)

        val (xMin, xMax, yMin, yMax) = if (!isCategoryBar) {
            val allX = buildList {
                spec.series.forEach { s -> s.data.forEach { add(it.x) } }
                spec.points.forEach { add(it.x) }
            }
            val (rawXMin, rawXMax) = computeNiceBounds(allX.minOrNull() ?: 0.0, allX.maxOrNull() ?: 1.0, includeZero = false)
            if (spec.equalAspect) {
                val plotW = (plotRight - plotLeft).toDouble().coerceAtLeast(1.0)
                val plotH = (plotBottom - plotTop).toDouble().coerceAtLeast(1.0)
                val dx = (rawXMax - rawXMin).coerceAtLeast(1e-6)
                val dy = (baseYMax - baseYMin).coerceAtLeast(1e-6)
                val xMid = (rawXMin + rawXMax) / 2.0
                val yMid = (baseYMin + baseYMax) / 2.0
                if (dx / dy < plotW / plotH) {
                    val targetDx = dy * (plotW / plotH)
                    listOf(xMid - targetDx / 2.0, xMid + targetDx / 2.0, baseYMin, baseYMax)
                } else {
                    val targetDy = dx * (plotH / plotW)
                    listOf(rawXMin, rawXMax, yMid - targetDy / 2.0, yMid + targetDy / 2.0)
                }
            } else {
                listOf(rawXMin, rawXMax, baseYMin, baseYMax)
            }
        } else {
            listOf(0.0, 1.0, baseYMin, baseYMax)
        }

        val ySteps = 4
        // 绘制横向网格线与 Y 轴刻度（已在等比扩展后计算，确保与曲线坐标 100% 同步）
        for (i in 0..ySteps) {
            val ratio = i.toFloat() / ySteps.toFloat()
            val py = plotBottom - ratio * (plotBottom - plotTop)
            canvas.drawLine(plotLeft, py, plotRight, py, gridPaint)
            val tickVal = yMin + (yMax - yMin) * ratio.toDouble()
            val tickTxt = ChartDslEngine.formatNum(tickVal)
            val tw = labelPaint.measureText(tickTxt)
            canvas.drawText(tickTxt, plotLeft - 6f * scaleFactor - tw, py + labelPaint.textSize * 0.35f, labelPaint)
        }

        if (spec.yLabel.isNotBlank()) {
            canvas.drawText(spec.yLabel, plotLeft, plotTop - 4f * scaleFactor, labelPaint)
        }

        // 绘制 X/Y 坐标主轴
        canvas.drawLine(plotLeft, plotTop, plotLeft, plotBottom, axisPaint)
        canvas.drawLine(plotLeft, plotBottom, plotRight, plotBottom, axisPaint)

        if (isCategoryBar) {
            drawBars(
                canvas = canvas,
                spec = spec,
                palette = palette,
                scaleFactor = scaleFactor,
                plotLeft = plotLeft,
                plotRight = plotRight,
                plotTop = plotTop,
                plotBottom = plotBottom,
                yMin = yMin,
                yMax = yMax,
                categoryCount = categoryCount,
                labelPaint = labelPaint
            )
        } else {
            val effYMin = yMin
            val effYMax = yMax

            // X 轴刻度
            val xTicks = min(5, max(2, categoryCount - 1))
            if (spec.categories.isNotEmpty()) {
                val n = spec.categories.size
                val stride = max(1, ceil(n / 6.0).toInt())
                for (i in 0 until n step stride) {
                    val px = if (n == 1) (plotLeft + plotRight) / 2f
                    else plotLeft + (i.toFloat() / (n - 1).toFloat()) * (plotRight - plotLeft)
                    val txt = spec.categories[i]
                    val tw = labelPaint.measureText(txt)
                    val minDrawX = plotLeft - 8f
                    canvas.drawText(txt, (px - tw / 2f).coerceIn(minDrawX, maxOf(minDrawX, plotRight - tw)), plotBottom + 12f * scaleFactor, labelPaint)
                }
            } else {
                for (i in 0..xTicks) {
                    val ratio = i.toFloat() / xTicks.toFloat()
                    val px = plotLeft + ratio * (plotRight - plotLeft)
                    canvas.drawLine(px, plotTop, px, plotBottom, gridPaint)
                    val valX = xMin + (xMax - xMin) * ratio.toDouble()
                    val txt = ChartDslEngine.formatNum(valX)
                    val tw = labelPaint.measureText(txt)
                    val minDrawX = plotLeft - 6f
                    canvas.drawText(txt, (px - tw / 2f).coerceIn(minDrawX, maxOf(minDrawX, plotRight - tw)), plotBottom + 12f * scaleFactor, labelPaint)
                }
            }

            fun mapX(x: Double): Float {
                val span = (xMax - xMin).takeIf { it > 1e-9 } ?: 1.0
                return plotLeft + ((x - xMin) / span).toFloat() * (plotRight - plotLeft)
            }

            fun mapY(y: Double): Float {
                val span = (effYMax - effYMin).takeIf { it > 1e-9 } ?: 1.0
                return plotBottom - ((y - effYMin) / span).toFloat() * (plotBottom - plotTop)
            }

            // 过原点的零点虚线参考轴（极坐标心形线、函数零点位置一目了然）
            if (0.0 in xMin..xMax) {
                val zeroX = mapX(0.0)
                canvas.drawLine(zeroX, plotTop, zeroX, plotBottom, axisPaint)
            }
            if (0.0 in effYMin..effYMax) {
                val zeroY = mapY(0.0)
                canvas.drawLine(plotLeft, zeroY, plotRight, zeroY, axisPaint)
            }

            spec.series.forEachIndexed { idx, s ->
                val sColor = resolveSeriesColor(s, idx, palette)
                // 保持原始序列顺序绘制（严禁按 x 排序，否则极坐标心形线、圆和参数闭合曲线会被撕成锯齿波浪）
                val pts = s.data.map { mapX(it.x) to mapY(it.y) }
                if (pts.isEmpty()) return@forEachIndexed

                if (spec.type == ChartType.SCATTER) {
                    val scPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sColor; style = Paint.Style.FILL }
                    pts.forEach { (px, py) ->
                        canvas.drawCircle(px, py, 3.6f * scaleFactor, scPaint)
                    }
                } else {
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = sColor
                        style = Paint.Style.STROKE
                        strokeWidth = 2.1f * scaleFactor
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    val path = if ((spec.type == ChartType.SMOOTH) && pts.size in 3..39) {
                        buildSmoothPath(pts, plotTop, plotBottom)
                    } else {
                        Path().apply {
                            moveTo(pts.first().first, pts.first().second)
                            for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
                        }
                    }

                    if (spec.type == ChartType.AREA && pts.size >= 2) {
                        val fillPath = Path(path).apply {
                            lineTo(pts.last().first, plotBottom)
                            lineTo(pts.first().first, plotBottom)
                            close()
                        }
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.argb(45, Color.red(sColor), Color.green(sColor), Color.blue(sColor))
                            style = Paint.Style.FILL
                        }
                        canvas.drawPath(fillPath, fillPaint)
                    }
                    canvas.drawPath(path, strokePaint)

                    if (pts.size <= 18 && spec.type != ChartType.SMOOTH) {
                        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sColor; style = Paint.Style.FILL }
                        pts.forEach { (px, py) -> canvas.drawCircle(px, py, 2.8f * scaleFactor, dotPaint) }
                    }
                }
            }

            // 绘制高亮标注点（均衡点 / 极值点 / 拐点）
            if (spec.points.isNotEmpty()) {
                val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.axisColor
                    style = Paint.Style.STROKE
                    strokeWidth = 0.9f * scaleFactor
                    pathEffect = DashPathEffect(floatArrayOf(4f * scaleFactor, 4f * scaleFactor), 0f)
                }
                val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#DC2626")
                    style = Paint.Style.FILL
                }
                val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.backgroundColor
                    style = Paint.Style.FILL
                }
                val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#B91C1C")
                    textSize = 9.5f * scaleFactor
                    isFakeBoldText = true
                }
                spec.points.forEach { pt ->
                    val px = mapX(pt.x).coerceIn(plotLeft, plotRight)
                    val py = mapY(pt.y).coerceIn(plotTop, plotBottom)
                    canvas.drawLine(px, py, px, plotBottom, dashPaint)
                    canvas.drawCircle(px, py, 4f * scaleFactor, pinPaint)
                    val bw = badgeTextPaint.measureText(pt.label) + 8f * scaleFactor
                    val bx = (px + 5f * scaleFactor).coerceAtMost(plotRight - bw)
                    val by = (py - 16f * scaleFactor).coerceAtLeast(plotTop)
                    canvas.drawRoundRect(
                        RectF(bx, by, bx + bw, by + 13f * scaleFactor),
                        4f * scaleFactor,
                        4f * scaleFactor,
                        badgeBgPaint
                    )
                    canvas.drawText(pt.label, bx + 4f * scaleFactor, by + 9.5f * scaleFactor, badgeTextPaint)
                }
            }
        }

        if (spec.xLabel.isNotBlank()) {
            val xw = labelPaint.measureText(spec.xLabel)
            canvas.drawText(spec.xLabel, plotRight - xw, top + height - 6f * scaleFactor, labelPaint)
        }
    }

    private fun drawBars(
        canvas: Canvas,
        spec: ChartSpec,
        palette: ChartRenderPalette,
        scaleFactor: Float,
        plotLeft: Float,
        plotRight: Float,
        plotTop: Float,
        plotBottom: Float,
        yMin: Double,
        yMax: Double,
        categoryCount: Int,
        labelPaint: Paint
    ) {
        val groupW = (plotRight - plotLeft) / categoryCount.toFloat()
        val seriesCount = spec.series.size.coerceAtLeast(1)
        val innerPad = groupW * 0.16f
        val availW = (groupW - innerPad * 2f).coerceAtLeast(4f * scaleFactor)
        val singleBarW = (availW / seriesCount.toFloat()).coerceAtMost(32f * scaleFactor)
        val totalBarsW = singleBarW * seriesCount
        val span = (yMax - yMin).takeIf { it > 1e-9 } ?: 1.0
        val zeroY = (plotBottom - ((0.0 - yMin) / span).toFloat() * (plotBottom - plotTop)).coerceIn(plotTop, plotBottom)

        for (cIdx in 0 until categoryCount) {
            val groupStart = plotLeft + cIdx * groupW + (groupW - totalBarsW) / 2f
            spec.series.forEachIndexed { sIdx, s ->
                val valY = s.data.getOrNull(cIdx)?.y ?: return@forEachIndexed
                val barY = (plotBottom - ((valY - yMin) / span).toFloat() * (plotBottom - plotTop)).coerceIn(plotTop, plotBottom)
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = resolveSeriesColor(s, sIdx, palette)
                    style = Paint.Style.FILL
                }
                val bxLeft = groupStart + sIdx * singleBarW + 1f * scaleFactor
                val bxRight = (bxLeft + singleBarW - 2f * scaleFactor).coerceAtLeast(bxLeft + 2f)
                val topY = min(barY, zeroY)
                val botY = max(barY, zeroY)
                canvas.drawRoundRect(RectF(bxLeft, topY, bxRight, botY), 3f * scaleFactor, 3f * scaleFactor, barPaint)

                if (seriesCount == 1 && categoryCount <= 10) {
                    val vTxt = ChartDslEngine.formatNum(valY)
                    val vw = labelPaint.measureText(vTxt)
                    canvas.drawText(vTxt, ((bxLeft + bxRight) - vw) / 2f, (topY - 3f * scaleFactor).coerceAtLeast(plotTop + 8f), labelPaint)
                }
            }

            val catLabel = spec.categories.getOrNull(cIdx) ?: ChartDslEngine.formatNum(spec.series.first().data.getOrNull(cIdx)?.x ?: cIdx.toDouble())
            drawWrappedCategoryLabel(
                canvas = canvas,
                text = catLabel,
                centerX = plotLeft + cIdx * groupW + groupW / 2f,
                topY = plotBottom + 11f * scaleFactor,
                maxWidth = groupW * 0.92f,
                minX = plotLeft - 8f,
                maxX = plotRight,
                labelPaint = labelPaint,
                lineStep = 10.5f * scaleFactor
            )
        }
    }

    private fun drawWrappedCategoryLabel(
        canvas: Canvas,
        text: String,
        centerX: Float,
        topY: Float,
        maxWidth: Float,
        minX: Float,
        maxX: Float,
        labelPaint: Paint,
        lineStep: Float
    ) {
        val cw = labelPaint.measureText(text)
        if (cw <= maxWidth || text.length <= 2) {
            val x = (centerX - cw / 2f).coerceIn(minX, (maxX - cw).coerceAtLeast(minX))
            canvas.drawText(text, x, topY, labelPaint)
            return
        }
        val mid = (text.length + 1) / 2
        val line1 = text.substring(0, mid)
        val line2 = text.substring(mid)
        val w1 = labelPaint.measureText(line1)
        val w2 = labelPaint.measureText(line2)
        val x1 = (centerX - w1 / 2f).coerceIn(minX, (maxX - w1).coerceAtLeast(minX))
        val x2 = (centerX - w2 / 2f).coerceIn(minX, (maxX - w2).coerceAtLeast(minX))
        canvas.drawText(line1, x1, topY, labelPaint)
        canvas.drawText(line2, x2, topY + lineStep, labelPaint)
    }

    private fun buildSmoothPath(pts: List<Pair<Float, Float>>, minY: Float, maxY: Float): Path {
        val path = Path()
        path.moveTo(pts.first().first, pts.first().second)
        for (i in 0 until pts.lastIndex) {
            val p0 = pts[max(0, i - 1)]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[min(pts.lastIndex, i + 2)]
            val cp1x = p1.first + (p2.first - p0.first) / 6f
            val cp1y = (p1.second + (p2.second - p0.second) / 6f).coerceIn(minY, maxY)
            val cp2x = p2.first - (p3.first - p1.first) / 6f
            val cp2y = (p2.second - (p3.second - p1.second) / 6f).coerceIn(minY, maxY)
            path.cubicTo(cp1x, cp1y, cp2x, cp2y, p2.first, p2.second)
        }
        return path
    }

    private fun resolveSeriesColor(series: ChartSeries, index: Int, palette: ChartRenderPalette): Int {
        val parsed = series.colorHex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
        return parsed ?: palette.seriesColors[index % palette.seriesColors.size]
    }

    internal fun computeNiceBounds(rawMin: Double, rawMax: Double, includeZero: Boolean): Pair<Double, Double> {
        var lo = if (includeZero) min(0.0, rawMin) else rawMin
        var hi = if (includeZero) max(0.0, rawMax) else rawMax
        if (kotlin.math.abs(hi - lo) < 1e-6) {
            val pad = max(1.0, kotlin.math.abs(lo) * 0.2)
            lo -= pad
            hi += pad
        } else {
            val margin = (hi - lo) * 0.08
            if (!includeZero || lo < 0.0) lo -= margin
            hi += margin
        }
        val range = hi - lo
        val step = 10.0.pow(floor(log10(range / 4.0)))
        val niceStep = when {
            range / (4.0 * step) <= 1.5 -> step
            range / (4.0 * step) <= 3.0 -> 2.0 * step
            range / (4.0 * step) <= 7.0 -> 5.0 * step
            else -> 10.0 * step
        }
        val niceLo = floor(lo / niceStep) * niceStep
        val niceHi = ceil(hi / niceStep) * niceStep
        return niceLo to max(niceLo + niceStep, niceHi)
    }

    fun renderChartToPngBytes(
        spec: ChartSpec,
        widthPx: Int = 1120,
        heightPx: Int = 620
    ): ByteArray {
        val bmp = createMutableBitmapOrNull(widthPx, heightPx) ?: return ByteArray(0)
        return try {
            val canvas = Canvas(bmp)
            drawChart(
                canvas = canvas,
                left = 0f,
                top = 0f,
                width = widthPx.toFloat(),
                height = heightPx.toFloat(),
                spec = spec,
                palette = ChartRenderPalette.lightDefault(),
                scaleFactor = widthPx / 500f
            )
            ByteArrayOutputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
                out.toByteArray()
            }
        } finally {
            bmp.recycle()
        }
    }

    private fun createMutableBitmapOrNull(widthPx: Int, heightPx: Int): Bitmap? {
        return runCatching { Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888) }.getOrNull()
    }
}
