package com.kejipad.app.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import java.util.ArrayDeque
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 原生「思维导图 + 流程图」矢量绘图器：统一服务于 Compose Canvas 卡片、PDF 矢量导出与 Word 高清内嵌图。
 */
object FrameworkCanvasRenderer {

    fun estimateHeightDp(spec: FrameworkSpec): Float = when (spec) {
        is FrameworkSpec.Mindmap -> {
            val leaves = countLeaves(spec.root).coerceAtLeast(1)
            (58f + leaves * 36f).coerceIn(190f, 520f)
        }
        is FrameworkSpec.Flow -> {
            val layers = computeFlowLayers(spec).size.coerceAtLeast(1)
            (62f + layers * 64f).coerceIn(190f, 500f)
        }
    }

    fun drawFramework(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        spec: FrameworkSpec,
        palette: ChartRenderPalette = ChartRenderPalette.lightDefault(),
        scaleFactor: Float = 1f
    ) {
        if (width < 40f || height < 40f) return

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
        val pad = 14f * scaleFactor
        val titleY = top + pad + titlePaint.textSize
        canvas.drawText(spec.title, left + pad, titleY, titlePaint)

        val areaTop = titleY + 14f * scaleFactor
        val areaBottom = top + height - pad
        val areaLeft = left + pad
        val areaRight = left + width - pad
        if (areaRight - areaLeft < 40f || areaBottom - areaTop < 40f) return

        when (spec) {
            is FrameworkSpec.Mindmap -> drawMindmap(
                canvas = canvas,
                area = RectF(areaLeft, areaTop, areaRight, areaBottom),
                root = spec.root,
                palette = palette,
                scale = scaleFactor
            )
            is FrameworkSpec.Flow -> drawFlow(
                canvas = canvas,
                area = RectF(areaLeft, areaTop, areaRight, areaBottom),
                flow = spec,
                palette = palette,
                scale = scaleFactor
            )
        }
    }

    private fun countLeaves(node: MindmapNode): Int {
        if (node.children.isEmpty()) return 1
        return node.children.sumOf { countLeaves(it) }
    }

    private fun maxDepth(node: MindmapNode): Int {
        if (node.children.isEmpty()) return 1
        return 1 + node.children.maxOf { maxDepth(it) }
    }

    private fun drawMindmap(
        canvas: Canvas,
        area: RectF,
        root: MindmapNode,
        palette: ChartRenderPalette,
        scale: Float
    ) {
        val depth = maxDepth(root).coerceIn(1, 5)
        val totalLeaves = countLeaves(root).coerceAtLeast(1)
        val colW = area.width() / depth.toFloat()
        val leafStep = area.height() / totalLeaves.toFloat()

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textColor
            textSize = 10f * scale
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textColor
            textSize = 10.5f * scale
            isFakeBoldText = true
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * scale
        }
        val boxBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * scale
        }

        data class NodeBox(val rect: RectF, val centerY: Float)

        var nextLeafIdx = 0
        fun layoutAndDraw(node: MindmapNode, level: Int, branchIdx: Int): NodeBox {
            val childBoxes = node.children.mapIndexed { cIdx, child ->
                layoutAndDraw(child, level + 1, if (level == 0) cIdx else branchIdx)
            }
            val centerY = if (childBoxes.isEmpty()) {
                val y = area.top + (nextLeafIdx + 0.5f) * leafStep
                nextLeafIdx++
                y
            } else {
                (childBoxes.first().centerY + childBoxes.last().centerY) / 2f
            }

            val tp = if (level == 0) boldPaint else textPaint
            val maxNodeW = (colW - 18f * scale).coerceAtLeast(48f * scale)
            val labelClipped = ellipsize(node.label, tp, maxNodeW - 14f * scale)
            val textW = tp.measureText(labelClipped)
            val boxW = (textW + 16f * scale).coerceIn(44f * scale, maxNodeW)
            val boxH = min(24f * scale, (leafStep * 0.85f).coerceAtLeast(18f * scale))
            val boxLeft = area.left + level * colW
            val rect = RectF(boxLeft, centerY - boxH / 2f, boxLeft + boxW, centerY + boxH / 2f)

            val accent = palette.seriesColors[(if (level == 0) 0 else branchIdx) % palette.seriesColors.size]
            linePaint.color = accent
            childBoxes.forEach { cb ->
                val startX = rect.right
                val endX = cb.rect.left
                val midX = (startX + endX) / 2f
                val path = Path().apply {
                    moveTo(startX, centerY)
                    cubicTo(midX, centerY, midX, cb.centerY, endX, cb.centerY)
                }
                canvas.drawPath(path, linePaint)
            }

            boxBgPaint.color = if (level == 0) {
                Color.argb(42, Color.red(accent), Color.green(accent), Color.blue(accent))
            } else {
                Color.argb(22, Color.red(accent), Color.green(accent), Color.blue(accent))
            }
            boxStrokePaint.color = accent
            canvas.drawRoundRect(rect, 7f * scale, 7f * scale, boxBgPaint)
            canvas.drawRoundRect(rect, 7f * scale, 7f * scale, boxStrokePaint)
            canvas.drawText(
                labelClipped,
                rect.left + (rect.width() - textW) / 2f,
                centerY + tp.textSize * 0.35f,
                tp
            )
            return NodeBox(rect, centerY)
        }

        layoutAndDraw(root, 0, 0)
    }

    private fun computeFlowLayers(flow: FrameworkSpec.Flow): List<List<FlowNode>> {
        val byId = flow.nodes.associateBy { it.id }
        val inDegree = HashMap<String, Int>()
        val adj = HashMap<String, MutableList<String>>()
        flow.nodes.forEach {
            inDegree[it.id] = 0
            adj[it.id] = mutableListOf()
        }
        flow.edges.forEach { e ->
            adj[e.from]?.add(e.to)
            inDegree[e.to] = (inDegree[e.to] ?: 0) + 1
        }

        val depthMap = HashMap<String, Int>()
        val q = ArrayDeque<String>()
        flow.nodes.filter { (inDegree[it.id] ?: 0) == 0 }.forEach {
            depthMap[it.id] = 0
            q.addLast(it.id)
        }
        if (q.isEmpty() && flow.nodes.isNotEmpty()) {
            depthMap[flow.nodes.first().id] = 0
            q.addLast(flow.nodes.first().id)
        }
        var guard = 0
        while (q.isNotEmpty() && guard++ < flow.nodes.size * 4) {
            val cur = q.removeFirst()
            val d = depthMap[cur] ?: 0
            adj[cur]?.forEach { nxt ->
                val prev = depthMap[nxt] ?: -1
                if (d + 1 > prev && d + 1 < flow.nodes.size) {
                    depthMap[nxt] = d + 1
                    q.addLast(nxt)
                }
            }
        }
        val maxLayer = (depthMap.values.maxOrNull() ?: 0)
        flow.nodes.forEachIndexed { idx, n ->
            if (!depthMap.containsKey(n.id)) depthMap[n.id] = idx.coerceAtMost(maxLayer + 1)
        }
        return flow.nodes.groupBy { depthMap[it.id] ?: 0 }
            .toSortedMap()
            .values
            .map { list -> list.mapNotNull { byId[it.id] } }
    }

    private fun drawFlow(
        canvas: Canvas,
        area: RectF,
        flow: FrameworkSpec.Flow,
        palette: ChartRenderPalette,
        scale: Float
    ) {
        val layers = computeFlowLayers(flow)
        if (layers.isEmpty()) return

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.textColor
            textSize = 10f * scale
            isFakeBoldText = true
        }
        val edgeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.mutedTextColor
            textSize = 9f * scale
        }
        val boxBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * scale
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.axisColor
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * scale
        }
        val arrowHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.axisColor
            style = Paint.Style.FILL
        }

        val rects = HashMap<String, RectF>()
        val rowCount = layers.size.coerceAtLeast(1)
        val rowH = area.height() / rowCount.toFloat()

        layers.forEachIndexed { rIdx, rowNodes ->
            val colW = area.width() / rowNodes.size.coerceAtLeast(1).toFloat()
            val boxH = min(30f * scale, rowH * 0.56f).coerceAtLeast(20f * scale)
            val cy = area.top + (rIdx + 0.5f) * rowH
            rowNodes.forEachIndexed { cIdx, node ->
                val cx = area.left + (cIdx + 0.5f) * colW
                val maxW = (colW - 14f * scale).coerceAtLeast(48f * scale)
                val lbl = ellipsize(node.label, textPaint, maxW - 14f * scale)
                val boxW = (textPaint.measureText(lbl) + 20f * scale).coerceIn(40f * scale, maxW)
                rects[node.id] = RectF(cx - boxW / 2f, cy - boxH / 2f, cx + boxW / 2f, cy + boxH / 2f)
            }
        }

        // 先画边与箭头
        flow.edges.forEach { edge ->
            val fromR = rects[edge.from] ?: return@forEach
            val toR = rects[edge.to] ?: return@forEach
            val sx = fromR.centerX()
            val sy = fromR.bottom
            val ex = toR.centerX()
            val ey = toR.top
            canvas.drawLine(sx, sy, ex, ey, arrowPaint)
            drawArrowHead(canvas, sx, sy, ex, ey, 5.5f * scale, arrowHeadPaint)
            if (edge.label.isNotBlank()) {
                val mx = (sx + ex) / 2f + 4f * scale
                val my = (sy + ey) / 2f + edgeLabelPaint.textSize * 0.35f
                canvas.drawText(edge.label, mx, my, edgeLabelPaint)
            }
        }

        // 再画节点卡片
        flow.nodes.forEach { node ->
            val rect = rects[node.id] ?: return@forEach
            val accent = palette.seriesColors[(if (node.kind == "decision") 1 else 0) % palette.seriesColors.size]
            boxBgPaint.color = Color.argb(30, Color.red(accent), Color.green(accent), Color.blue(accent))
            boxStrokePaint.color = accent
            val radius = if (node.kind == "start" || node.kind == "end") rect.height() / 2f else 7f * scale
            canvas.drawRoundRect(rect, radius, radius, boxBgPaint)
            canvas.drawRoundRect(rect, radius, radius, boxStrokePaint)
            val lbl = ellipsize(node.label, textPaint, rect.width() - 10f * scale)
            val tw = textPaint.measureText(lbl)
            canvas.drawText(lbl, rect.centerX() - tw / 2f, rect.centerY() + textPaint.textSize * 0.35f, textPaint)
        }
    }

    private fun drawArrowHead(canvas: Canvas, sx: Float, sy: Float, ex: Float, ey: Float, size: Float, paint: Paint) {
        val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
        val p1x = (ex - size * cos(angle - Math.PI / 6.0)).toFloat()
        val p1y = (ey - size * sin(angle - Math.PI / 6.0)).toFloat()
        val p2x = (ex - size * cos(angle + Math.PI / 6.0)).toFloat()
        val p2y = (ey - size * sin(angle + Math.PI / 6.0)).toFloat()
        val path = Path().apply {
            moveTo(ex, ey)
            lineTo(p1x, p1y)
            lineTo(p2x, p2y)
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth || text.length <= 2) return text
        var end = text.length - 1
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    fun renderToPngBytes(spec: FrameworkSpec, widthPx: Int = 1120): ByteArray {
        val heightDp = estimateHeightDp(spec)
        val heightPx = (heightDp * (widthPx / 500f)).toInt().coerceIn(420, 1250)
        val bmp = runCatching { Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888) }.getOrNull()
            ?: return ByteArray(0)
        return try {
            val canvas = Canvas(bmp)
            drawFramework(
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
}
