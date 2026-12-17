package com.kejipad.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.kejipad.app.R

/** Actual RemoteViews bitmap; use a low bounded pixel budget for every responsive size. */
internal fun renderTimetableWidget(
    context: Context, presentation: TimetableWidgetPresentation, widthDp: Int, heightDp: Int,
    pixelBudget: Int = 290_000
): Bitmap {
    val density = context.resources.displayMetrics.density
    val size = timetableRasterSize(widthDp, heightDp, density, pixelBudget)
    val bitmap = Bitmap.createBitmap(size.pxWidth, size.pxHeight, Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    c.scale(bitmap.width.toFloat() / widthDp, bitmap.height.toFloat() / heightDp)
    val radius = context.resources.getDimension(R.dimen.widget_card_radius) / density
    presentation.draw(AndroidWidgetDrawing(c), widthDp.toFloat(), heightDp.toFloat(), radius)
    return bitmap
}

private class AndroidWidgetDrawing(private val canvas: Canvas) : WidgetDrawing {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val boldFont = Typeface.create("sans-serif-medium", Typeface.BOLD)
    private val regularFont = Typeface.create("sans-serif", Typeface.NORMAL)

    override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, radius: Float) {
        if (w <= 0f || h <= 0f) return
        paint.color = color
        if (radius > 0f) canvas.drawRoundRect(x, y, x + w, y + h, radius, radius, paint)
        else canvas.drawRect(x, y, x + w, y + h, paint)
    }

    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, thickness: Float) {
        paint.color = color
        paint.strokeWidth = thickness
        canvas.drawLine(x1, y1, x2, y2, paint)
    }

    override fun text(
        label: String, x: Float, y: Float, width: Float, size: Float, color: Int,
        bold: Boolean, align: WidgetTextAlign, maxLines: Int
    ) {
        if (width < 1f || label.isBlank()) return
        val singleLineText = label.replace('\n', ' ').replace('\r', ' ')
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) boldFont else regularFont
        }
        val alignment = when (align) {
            WidgetTextAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
            WidgetTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            WidgetTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        val layout = StaticLayout.Builder.obtain(singleLineText, 0, singleLineText.length, textPaint, width.toInt())
            .setAlignment(alignment)
            .setMaxLines(maxLines)
            .setIncludePad(false)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
