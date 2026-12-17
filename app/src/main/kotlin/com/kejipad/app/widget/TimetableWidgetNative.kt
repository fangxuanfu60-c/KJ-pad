package com.kejipad.app.widget

import android.annotation.TargetApi
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Parcel
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews
import com.kejipad.app.R

/** Lightweight drawable resources and native TextViews are painted by the launcher at display density. */
@TargetApi(Build.VERSION_CODES.S)
internal fun nativeTimetableWidget(
    context: Context,
    presentation: TimetableWidgetPresentation,
    alternate: TimetableWidgetPresentation?,
    widthDp: Int,
    heightDp: Int
): RemoteViews {
    val radius = context.resources.getDimension(R.dimen.widget_card_radius) /
        context.resources.displayMetrics.density
    val activeIsDark = presentation.ink.dark
    val light = if (alternate != null && activeIsDark) alternate else presentation
    val night = if (alternate != null) if (activeIsDark) presentation else alternate else null
    val scene = timetableScenes(light, night, widthDp, heightDp, radius)
    val parent = RemoteViews(context.packageName, R.layout.widget_timetable_native)
    parent.removeAllViews(R.id.timetable_native_layer)
    scene.forEach { (element, nightColor) ->
        val item = when (element) {
            is TimetablePrimitive.Shape -> {
                val r = when {
                    element.corner >= 16f -> R.drawable.widget_native_surface
                    element.corner >= 12f -> R.drawable.widget_native_pill
                    element.corner >= 4f -> R.drawable.widget_native_round
                    element.corner > 0f -> R.drawable.widget_native_stripe
                    else -> R.drawable.widget_native_square
                }
                val lightIcon = Icon.createWithResource(context, r).setTint(element.color)
                RemoteViews(context.packageName, R.layout.widget_timetable_native_shape).apply {
                    if (nightColor == null) setIcon(R.id.timetable_native_shape, "setImageIcon", lightIcon)
                    else setIcon(R.id.timetable_native_shape, "setImageIcon", lightIcon,
                        Icon.createWithResource(context, r).setTint(nightColor))
                    setViewLayoutHeight(R.id.timetable_native_shape, element.height, TypedValue.COMPLEX_UNIT_DIP)
                    positionTimetableChild(R.id.timetable_native_shape, element.x, element.y, element.width)
                }
            }
            is TimetablePrimitive.Label -> {
                val r = when {
                    element.bold && element.maxLines == 2 -> R.layout.widget_timetable_native_label_bold_wrap
                    element.bold -> R.layout.widget_timetable_native_label_bold
                    element.maxLines == 2 -> R.layout.widget_timetable_native_label_wrap
                    else -> R.layout.widget_timetable_native_label
                }
                val textId = R.id.timetable_native_label
                RemoteViews(context.packageName, r).apply {
                    setTextViewText(textId, element.text)
                    // The painter already accounts for font scale; dp avoids applying it twice.
                    setTextViewTextSize(textId, TypedValue.COMPLEX_UNIT_DIP, element.size)
                    if (nightColor == null) setTextColor(textId, element.color)
                    else setColorInt(textId, "setTextColor", element.color, nightColor)
                    val align = when (element.align) {
                        WidgetTextAlign.LEFT -> Gravity.LEFT
                        WidgetTextAlign.CENTER -> Gravity.CENTER_HORIZONTAL
                        WidgetTextAlign.RIGHT -> Gravity.RIGHT
                    }
                    setInt(textId, "setGravity", Gravity.TOP or align)
                    positionTimetableChild(textId, element.x, element.y, element.width)
                }
            }
        }
        parent.addView(R.id.timetable_native_layer, item)
    }
    return parent
}

@TargetApi(Build.VERSION_CODES.S)
private fun RemoteViews.positionTimetableChild(id: Int, x: Float, y: Float, width: Float) {
    setViewLayoutWidth(id, width, TypedValue.COMPLEX_UNIT_DIP)
    setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, x, TypedValue.COMPLEX_UNIT_DIP)
    setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, y, TypedValue.COMPLEX_UNIT_DIP)
}

internal fun timetableParcelSize(views: RemoteViews): Int {
    val parcel = Parcel.obtain()
    return try {
        views.writeToParcel(parcel, 0)
        parcel.dataSize()
    } finally { parcel.recycle() }
}

internal const val TIMETABLE_PARCEL_BUDGET = 420_000
