package com.kejipad.app.ui.components

import com.kejipad.app.ui.theme.KeJiRadius
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kejipad.app.export.LatexMathEngine
import com.kejipad.app.export.MathNode

/**
 * 原生矢量 LaTeX 公式绘制器（同时服务 Compose 端内讲义卡片与 PdfDocument 原生导出，无 WebView 卡顿）。
 */
object LatexCanvasDrawer {

    data class BoxMetrics(
        val width: Float,
        val ascent: Float,
        val descent: Float
    ) {
        val height: Float get() = ascent + descent
    }

    private fun makePaint(fontSize: Float, colorInt: Int, italic: Boolean, bold: Boolean): Paint {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontSize
            color = colorInt
            typeface = Typeface.create(Typeface.SERIF, style)
        }
    }

    private fun makeStrokePaint(colorInt: Int, strokeW: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt
        strokeWidth = strokeW.coerceAtLeast(0.9f)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun measure(node: MathNode, fontSize: Float, colorInt: Int): BoxMetrics = when (node) {
        is MathNode.Text -> {
            val p = makePaint(fontSize, colorInt, node.italic, node.bold)
            val fm = p.fontMetrics
            val w = p.measureText(node.value)
            BoxMetrics(w, -fm.ascent, fm.descent)
        }
        is MathNode.Row -> {
            var w = 0f
            var asc = fontSize * 0.72f
            var desc = fontSize * 0.22f
            node.children.forEach { child ->
                val m = measure(child, fontSize, colorInt)
                w += m.width
                if (m.ascent > asc) asc = m.ascent
                if (m.descent > desc) desc = m.descent
            }
            BoxMetrics(w, asc, desc)
        }
        is MathNode.Frac -> {
            val subSize = fontSize * 0.82f
            val nm = measure(node.num, subSize, colorInt)
            val dm = measure(node.den, subSize, colorInt)
            val gap = fontSize * 0.16f
            val axisOffset = fontSize * 0.28f
            val w = maxOf(nm.width, dm.width) + fontSize * 0.32f
            val asc = axisOffset + gap + nm.height
            val desc = (gap + dm.height - axisOffset).coerceAtLeast(dm.height * 0.55f)
            BoxMetrics(w, asc, desc)
        }
        is MathNode.Sqrt -> {
            val bm = measure(node.body, fontSize, colorInt)
            val radicalW = fontSize * 0.65f
            val idxW = node.index?.let { measure(it, fontSize * 0.58f, colorInt).width * 0.7f } ?: 0f
            val topPad = fontSize * 0.22f
            BoxMetrics(idxW + radicalW + bm.width + fontSize * 0.16f, bm.ascent + topPad, bm.descent)
        }
        is MathNode.Script -> {
            val bm = measure(node.base, fontSize, colorInt)
            val sSize = fontSize * 0.68f
            val subM = node.sub?.let { measure(it, sSize, colorInt) }
            val supM = node.sup?.let { measure(it, sSize, colorInt) }
            val scriptW = maxOf(subM?.width ?: 0f, supM?.width ?: 0f)
            val asc = maxOf(bm.ascent, (supM?.height ?: 0f) + fontSize * 0.34f)
            val desc = maxOf(bm.descent, (subM?.height ?: 0f) + fontSize * 0.08f)
            BoxMetrics(bm.width + scriptW + fontSize * 0.05f, asc, desc)
        }
        is MathNode.BigOp -> {
            val opSize = fontSize * (if (node.symbol.length == 1) 1.48f else 1.08f)
            val opP = makePaint(opSize, colorInt, italic = false, bold = false)
            val opW = opP.measureText(node.symbol)
            val opFm = opP.fontMetrics
            val opAsc = -opFm.ascent
            val opDesc = opFm.descent
            val limSize = fontSize * 0.66f
            val subM = node.sub?.let { measure(it, limSize, colorInt) }
            val supM = node.sup?.let { measure(it, limSize, colorInt) }
            if (node.stackedLimits) {
                val w = maxOf(opW, subM?.width ?: 0f, supM?.width ?: 0f) + fontSize * 0.24f
                val asc = opAsc + (supM?.height?.plus(fontSize * 0.1f) ?: 0f)
                val desc = opDesc + (subM?.height?.plus(fontSize * 0.1f) ?: 0f)
                BoxMetrics(w, asc, desc)
            } else {
                val limW = maxOf(subM?.width ?: 0f, supM?.width ?: 0f)
                val asc = maxOf(opAsc, (supM?.height ?: 0f) + fontSize * 0.35f)
                val desc = maxOf(opDesc, (subM?.height ?: 0f) + fontSize * 0.2f)
                BoxMetrics(opW + limW + fontSize * 0.18f, asc, desc)
            }
        }
        is MathNode.Accent -> {
            val bm = measure(node.base, fontSize, colorInt)
            BoxMetrics(bm.width + fontSize * 0.06f, bm.ascent + fontSize * 0.28f, bm.descent)
        }
        is MathNode.Delimited -> {
            val bm = measure(node.body, fontSize, colorInt)
            val lW = if (node.leftDelim.isNotEmpty()) fontSize * 0.42f else 0f
            val rW = if (node.rightDelim.isNotEmpty()) fontSize * 0.42f else 0f
            BoxMetrics(lW + bm.width + rW, bm.ascent + fontSize * 0.06f, bm.descent + fontSize * 0.06f)
        }
        is MathNode.Matrix -> {
            val cellSize = fontSize * 0.88f
            val colGap = fontSize * 0.65f
            val rowGap = fontSize * 0.28f
            val colCount = node.rows.maxOfOrNull { it.size } ?: 0
            val colWidths = FloatArray(colCount)
            val rowHeights = FloatArray(node.rows.size)
            node.rows.forEachIndexed { r, row ->
                var rh = cellSize
                row.forEachIndexed { c, cell ->
                    val m = measure(cell, cellSize, colorInt)
                    if (m.width > colWidths[c]) colWidths[c] = m.width
                    if (m.height > rh) rh = m.height
                }
                rowHeights[r] = rh
            }
            val innerW = colWidths.sum() + (colCount - 1).coerceAtLeast(0) * colGap
            val totalH = rowHeights.sum() + (node.rows.size - 1).coerceAtLeast(0) * rowGap
            val delimW = (if (node.leftDelim.isNotEmpty()) fontSize * 0.5f else 0f) +
                (if (node.rightDelim.isNotEmpty()) fontSize * 0.5f else 0f)
            BoxMetrics(innerW + delimW + fontSize * 0.2f, totalH / 2f + fontSize * 0.26f, (totalH / 2f - fontSize * 0.26f).coerceAtLeast(fontSize * 0.25f))
        }
    }

    fun draw(canvas: Canvas, node: MathNode, x: Float, baselineY: Float, fontSize: Float, colorInt: Int) {
        when (node) {
            is MathNode.Text -> {
                val p = makePaint(fontSize, colorInt, node.italic, node.bold)
                canvas.drawText(node.value, x, baselineY, p)
            }
            is MathNode.Row -> {
                var cx = x
                node.children.forEach { child ->
                    val m = measure(child, fontSize, colorInt)
                    draw(canvas, child, cx, baselineY, fontSize, colorInt)
                    cx += m.width
                }
            }
            is MathNode.Frac -> {
                val subSize = fontSize * 0.82f
                val nm = measure(node.num, subSize, colorInt)
                val dm = measure(node.den, subSize, colorInt)
                val totalW = maxOf(nm.width, dm.width) + fontSize * 0.32f
                val gap = fontSize * 0.16f
                val barY = baselineY - fontSize * 0.28f
                val strokeP = makeStrokePaint(colorInt, fontSize * 0.06f)
                canvas.drawLine(x + fontSize * 0.08f, barY, x + totalW - fontSize * 0.08f, barY, strokeP)

                val numX = x + (totalW - nm.width) / 2f
                val numBaseline = barY - gap - nm.descent
                draw(canvas, node.num, numX, numBaseline, subSize, colorInt)

                val denX = x + (totalW - dm.width) / 2f
                val denBaseline = barY + gap + dm.ascent
                draw(canvas, node.den, denX, denBaseline, subSize, colorInt)
            }
            is MathNode.Sqrt -> {
                val bm = measure(node.body, fontSize, colorInt)
                val radicalW = fontSize * 0.65f
                val idxW = node.index?.let { measure(it, fontSize * 0.58f, colorInt).width * 0.7f } ?: 0f
                val topY = baselineY - bm.ascent - fontSize * 0.12f
                val botY = baselineY + bm.descent * 0.65f
                val strokeP = makeStrokePaint(colorInt, fontSize * 0.065f)
                val rx = x + idxW

                node.index?.let { idx ->
                    draw(canvas, idx, x, baselineY - bm.ascent * 0.45f, fontSize * 0.58f, colorInt)
                }

                val path = Path().apply {
                    moveTo(rx, baselineY - bm.ascent * 0.28f)
                    lineTo(rx + radicalW * 0.24f, baselineY - bm.ascent * 0.34f)
                    lineTo(rx + radicalW * 0.52f, botY)
                    lineTo(rx + radicalW * 0.92f, topY)
                    lineTo(rx + radicalW + bm.width + fontSize * 0.12f, topY)
                }
                canvas.drawPath(path, strokeP)
                draw(canvas, node.body, rx + radicalW, baselineY, fontSize, colorInt)
            }
            is MathNode.Script -> {
                val bm = measure(node.base, fontSize, colorInt)
                draw(canvas, node.base, x, baselineY, fontSize, colorInt)
                val sSize = fontSize * 0.68f
                val sx = x + bm.width + fontSize * 0.03f
                node.sup?.let { sup ->
                    val supM = measure(sup, sSize, colorInt)
                    draw(canvas, sup, sx, baselineY - fontSize * 0.42f - supM.descent * 0.25f, sSize, colorInt)
                }
                node.sub?.let { sub ->
                    val subM = measure(sub, sSize, colorInt)
                    draw(canvas, sub, sx, baselineY + subM.ascent * 0.55f, sSize, colorInt)
                }
            }
            is MathNode.BigOp -> {
                val opSize = fontSize * (if (node.symbol.length == 1) 1.48f else 1.08f)
                val opP = makePaint(opSize, colorInt, italic = false, bold = false)
                val opW = opP.measureText(node.symbol)
                val opFm = opP.fontMetrics
                val limSize = fontSize * 0.66f
                val subM = node.sub?.let { measure(it, limSize, colorInt) }
                val supM = node.sup?.let { measure(it, limSize, colorInt) }
                if (node.stackedLimits) {
                    val totalW = maxOf(opW, subM?.width ?: 0f, supM?.width ?: 0f) + fontSize * 0.24f
                    val opX = x + (totalW - opW) / 2f
                    canvas.drawText(node.symbol, opX, baselineY + fontSize * 0.1f, opP)
                    node.sup?.let { sup ->
                        val sm = supM!!
                        draw(canvas, sup, x + (totalW - sm.width) / 2f, baselineY + opFm.ascent - sm.descent + fontSize * 0.08f, limSize, colorInt)
                    }
                    node.sub?.let { sub ->
                        val sm = subM!!
                        draw(canvas, sub, x + (totalW - sm.width) / 2f, baselineY + opFm.descent + sm.ascent + fontSize * 0.1f, limSize, colorInt)
                    }
                } else {
                    canvas.drawText(node.symbol, x + fontSize * 0.04f, baselineY + fontSize * 0.12f, opP)
                    val lx = x + opW + fontSize * 0.08f
                    node.sup?.let { sup ->
                        draw(canvas, sup, lx, baselineY - fontSize * 0.55f, limSize, colorInt)
                    }
                    node.sub?.let { sub ->
                        draw(canvas, sub, lx, baselineY + fontSize * 0.45f, limSize, colorInt)
                    }
                }
            }
            is MathNode.Accent -> {
                val bm = measure(node.base, fontSize, colorInt)
                draw(canvas, node.base, x, baselineY, fontSize, colorInt)
                val topY = baselineY - bm.ascent - fontSize * 0.08f
                val strokeP = makeStrokePaint(colorInt, fontSize * 0.06f)
                when (node.accent) {
                    "¯" -> canvas.drawLine(x, topY, x + bm.width, topY, strokeP)
                    "→" -> {
                        canvas.drawLine(x, topY, x + bm.width, topY, strokeP)
                        canvas.drawLine(x + bm.width - fontSize * 0.14f, topY - fontSize * 0.1f, x + bm.width, topY, strokeP)
                        canvas.drawLine(x + bm.width - fontSize * 0.14f, topY + fontSize * 0.1f, x + bm.width, topY, strokeP)
                    }
                    else -> {
                        val ap = makePaint(fontSize * 0.78f, colorInt, italic = false, bold = false)
                        val aw = ap.measureText(node.accent)
                        canvas.drawText(node.accent, x + (bm.width - aw) / 2f, topY + fontSize * 0.12f, ap)
                    }
                }
            }
            is MathNode.Delimited -> {
                val bm = measure(node.body, fontSize, colorInt)
                val topY = baselineY - bm.ascent - fontSize * 0.04f
                val botY = baselineY + bm.descent + fontSize * 0.04f
                var cx = x
                if (node.leftDelim.isNotEmpty()) {
                    drawTallDelimiter(canvas, node.leftDelim, cx, topY, botY, fontSize * 0.36f, colorInt, fontSize * 0.065f)
                    cx += fontSize * 0.42f
                }
                draw(canvas, node.body, cx, baselineY, fontSize, colorInt)
                cx += bm.width
                if (node.rightDelim.isNotEmpty()) {
                    drawTallDelimiter(canvas, node.rightDelim, cx, topY, botY, fontSize * 0.36f, colorInt, fontSize * 0.065f)
                }
            }
            is MathNode.Matrix -> {
                val cellSize = fontSize * 0.88f
                val colGap = fontSize * 0.65f
                val rowGap = fontSize * 0.28f
                val colCount = node.rows.maxOfOrNull { it.size } ?: 0
                val colWidths = FloatArray(colCount)
                val rowMetrics = Array(node.rows.size) { r ->
                    node.rows[r].map { measure(it, cellSize, colorInt) }
                }
                val rowHeights = FloatArray(node.rows.size)
                val rowAscents = FloatArray(node.rows.size)
                rowMetrics.forEachIndexed { r, cols ->
                    var rh = cellSize
                    var ra = cellSize * 0.75f
                    cols.forEachIndexed { c, m ->
                        if (m.width > colWidths[c]) colWidths[c] = m.width
                        if (m.height > rh) rh = m.height
                        if (m.ascent > ra) ra = m.ascent
                    }
                    rowHeights[r] = rh
                    rowAscents[r] = ra
                }
                val innerW = colWidths.sum() + (colCount - 1).coerceAtLeast(0) * colGap
                val totalH = rowHeights.sum() + (node.rows.size - 1).coerceAtLeast(0) * rowGap
                val centerY = baselineY - fontSize * 0.26f
                val topY = centerY - totalH / 2f
                val botY = centerY + totalH / 2f

                var startX = x + fontSize * 0.1f
                if (node.leftDelim.isNotEmpty()) {
                    drawTallDelimiter(canvas, node.leftDelim, startX, topY, botY, fontSize * 0.4f, colorInt, fontSize * 0.065f)
                    startX += fontSize * 0.5f
                }

                var curY = topY
                node.rows.forEachIndexed { r, row ->
                    var cx = startX
                    val rowBaseY = curY + rowAscents[r]
                    row.forEachIndexed { c, cell ->
                        val cm = rowMetrics[r][c]
                        val cellX = cx + (colWidths[c] - cm.width) / 2f
                        draw(canvas, cell, cellX, rowBaseY, cellSize, colorInt)
                        cx += colWidths[c] + colGap
                    }
                    curY += rowHeights[r] + rowGap
                }

                if (node.rightDelim.isNotEmpty()) {
                    drawTallDelimiter(canvas, node.rightDelim, startX + innerW + fontSize * 0.06f, topY, botY, fontSize * 0.4f, colorInt, fontSize * 0.065f)
                }
            }
        }
    }

    private fun drawTallDelimiter(
        canvas: Canvas,
        delim: String,
        x: Float,
        topY: Float,
        botY: Float,
        w: Float,
        colorInt: Int,
        strokeW: Float
    ) {
        val p = makeStrokePaint(colorInt, strokeW)
        val midY = (topY + botY) / 2f
        val path = Path()
        when (delim) {
            "(" -> {
                path.moveTo(x + w, topY)
                path.quadTo(x, midY, x + w, botY)
            }
            ")" -> {
                path.moveTo(x, topY)
                path.quadTo(x + w, midY, x, botY)
            }
            "[" -> {
                path.moveTo(x + w, topY)
                path.lineTo(x + w * 0.25f, topY)
                path.lineTo(x + w * 0.25f, botY)
                path.lineTo(x + w, botY)
            }
            "]" -> {
                path.moveTo(x, topY)
                path.lineTo(x + w * 0.75f, topY)
                path.lineTo(x + w * 0.75f, botY)
                path.lineTo(x, botY)
            }
            "{" -> {
                path.moveTo(x + w, topY)
                path.quadTo(x + w * 0.35f, topY, x + w * 0.45f, midY - w * 0.3f)
                path.lineTo(x, midY)
                path.lineTo(x + w * 0.45f, midY + w * 0.3f)
                path.quadTo(x + w * 0.35f, botY, x + w, botY)
            }
            "}" -> {
                path.moveTo(x, topY)
                path.quadTo(x + w * 0.65f, topY, x + w * 0.55f, midY - w * 0.3f)
                path.lineTo(x + w, midY)
                path.lineTo(x + w * 0.55f, midY + w * 0.3f)
                path.quadTo(x + w * 0.65f, botY, x, botY)
            }
            "|" -> {
                path.moveTo(x + w * 0.5f, topY)
                path.lineTo(x + w * 0.5f, botY)
            }
            "‖" -> {
                path.moveTo(x + w * 0.3f, topY)
                path.lineTo(x + w * 0.3f, botY)
                path.moveTo(x + w * 0.7f, topY)
                path.lineTo(x + w * 0.7f, botY)
            }
            else -> {
                val tp = makePaint((botY - topY).coerceIn(14f, 26f), colorInt, italic = false, bold = false)
                canvas.drawText(delim, x, midY + tp.textSize * 0.32f, tp)
                return
            }
        }
        canvas.drawPath(path, p)
    }
}

@Composable
fun LatexFormulaBlock(
    latex: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
    fontScale: Float = 1f,
    modifier: Modifier = Modifier
) {
    val ast = remember(latex) { LatexMathEngine.parse(latex) }
    val density = LocalDensity.current
    val fontSizePx = with(density) { (17f * fontScale).dp.toPx() }
    val colorInt = textColor.toArgb()
    val metrics = remember(ast, fontSizePx, colorInt) {
        LatexCanvasDrawer.measure(ast, fontSizePx, colorInt)
    }
    val padPx = with(density) { 10.dp.toPx() }
    val widthDp = with(density) { (metrics.width + padPx * 2).coerceAtLeast(60f).toDp() }
    val heightDp = with(density) { (metrics.height + padPx * 2).coerceAtLeast(36f).toDp() }

    Surface(
        shape = RoundedCornerShape(KeJiRadius.Card),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            ComposeCanvas(modifier = Modifier.width(widthDp).height(heightDp)) {
                LatexCanvasDrawer.draw(
                    canvas = drawContext.canvas.nativeCanvas,
                    node = ast,
                    x = padPx,
                    baselineY = padPx + metrics.ascent,
                    fontSize = fontSizePx,
                    colorInt = colorInt
                )
            }
        }
    }
}
