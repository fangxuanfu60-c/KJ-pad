package com.kejipad.app.widget

import androidx.compose.ui.graphics.toArgb
import com.kejipad.app.ui.theme.TimetableLook
import com.kejipad.app.ui.theme.resolveKeJiColorScheme
import com.kejipad.app.ui.theme.timetableCourseAccent

internal enum class WidgetTextAlign { LEFT, CENTER, RIGHT }

internal interface WidgetDrawing {
    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, radius: Float = 0f)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, thickness: Float = 1f)
    fun text(
        label: String, x: Float, y: Float, width: Float, size: Float, color: Int,
        bold: Boolean = false, align: WidgetTextAlign = WidgetTextAlign.LEFT, maxLines: Int = 1
    )
}

internal class TimetableWidgetInk(
    val surface: Int, val background: Int, val outline: Int, val primary: Int, val text: Int, val muted: Int,
    val dark: Boolean, private val accents: List<Int>
) {
    fun course(index: Int): Int = accents[Math.floorMod(index, accents.size)]
    fun colorBlock(index: Int, active: Boolean = true): Int =
        widgetTint(surface, course(index), TimetableLook.cardAlpha(dark, active))
}

internal fun timetableWidgetInk(dark: Boolean, accent: String, oled: Boolean = false): TimetableWidgetInk {
    val c = resolveKeJiColorScheme(dark, oled, accent)
    return TimetableWidgetInk(c.surface.toArgb(), c.background.toArgb(), c.outlineVariant.toArgb(),
        c.primary.toArgb(), c.onSurface.toArgb(), c.onSurfaceVariant.toArgb(), dark,
        List(8) { timetableCourseAccent(it, dark).toArgb() })
}

internal fun widgetTint(base: Int, color: Int, strength: Float): Int {
    fun component(shift: Int): Int {
        val a = (base ushr shift) and 255
        val b = (color ushr shift) and 255
        return (a + (b - a) * strength.coerceIn(0f, 1f) + 0.5f).toInt() shl shift
    }
    return (0xFF shl 24) or component(16) or component(8) or component(0)
}

internal data class TimetableWidgetPresentation(
    val face: AgendaFace,
    val agenda: WidgetAgenda,
    val week: WeekWidgetTable,
    val hideNames: Boolean,
    val fontScale: Float,
    val ink: TimetableWidgetInk,
    val classHit: WidgetClassHit = WidgetClassHit.NONE,
    val showWeekend: Boolean = true,
    val settingsGear: Boolean = false
) {
    private val dayCount get() = if (showWeekend) 7 else 5
    private val viableBlocks get() = week.blocks.filter { it.day in 0 until dayCount }
    private fun emptyWeekMessage() = if (!showWeekend && week.blocks.isNotEmpty()) "本周工作日无课" else week.emptyMessage
    private fun title(lesson: AgendaLesson) =
        agendaCourseTitle(lesson.title, hideNames, if (lesson.lecture == null) "课程" else "临时讲座")

    fun accessibility(): String {
        val prefix = when (face) {
            AgendaFace.WEEK -> (week.teachingWeek?.let { "第 ${it} 周课表" } ?: "本周课表") +
                if (showWeekend) "" else "，仅工作日"
            AgendaFace.NEXT -> "下一节课"
            else -> "今天的课"
        }
        val items = when (face) {
            AgendaFace.NEXT -> listOfNotNull(agenda.next ?: agenda.ongoing ?: agenda.startedWithoutEnd)
            AgendaFace.WEEK -> agenda.today.take(3)
            else -> agenda.todayRemaining.take(face.rowLimit)
        }
        val summary = if (items.isNotEmpty()) items.joinToString("，") { agendaTime(it.start) + " " + title(it) }
        else if (face == AgendaFace.WEEK && viableBlocks.isNotEmpty()) "今天没有排课，本周有课程"
        else if (face == AgendaFace.WEEK) emptyWeekMessage() else "没有待上课程"
        val hint = if (classHit == WidgetClassHit.WHOLE_CARD) WIDGET_CLASS_SHORTCUT_DESCRIPTION else "点按打开课表"
        return "$prefix。$summary。$hint"
    }

    fun draw(p: WidgetDrawing, width: Float, height: Float, corner: Float) {
        p.rect(0f, 0f, width, height, ink.surface, corner)
        when (face) {
            AgendaFace.WEEK -> drawWeek(p, width, height)
            AgendaFace.NEXT -> drawNext(p, width, height)
            else -> drawToday(p, width, height)
        }
    }

    private fun font(base: Float, ceiling: Float = 1.3f) = base * fontScale.coerceIn(0.85f, ceiling)

    private fun dateText(day: java.time.LocalDate) = "${day.monthValue}/${day.dayOfMonth}"
    private fun drawWeek(p: WidgetDrawing, w: Float, h: Float) {
        val edge = 11f
        val inner = w - edge * 2f
        val ruler = if (w >= 530f) 45f else 36f
        val column = (inner - ruler) / dayCount
        val top = 44f
        val head = 28f
        val bodyY = top + head
        val bodyH = (h - bodyY - 10f).coerceAtLeast(1f)
        val bodyEnd = bodyY + bodyH
        val date = dateText(week.monday) + "–" + dateText(week.monday.plusDays((dayCount - 1).toLong()))
        val settingsGap = if (settingsGear) 31f else 0f
        val weekTitle = week.teachingWeek?.let { "第 ${it} 周" } ?: "本周"
        p.text("课记 · 周课表", edge + 2f, 8f, inner - 10f, font(10.5f), ink.muted, true)
        p.text(weekTitle, edge + 2f, 20f, 124f, font(18f), ink.text, true)
        p.text(date, w - 165f - settingsGap, 11f, 150f, font(11f), ink.muted, true, WidgetTextAlign.RIGHT)
        val more = if (week.unplaced > 0) "另有 ${week.unplaced} 项安排 ›" else "打开课表 ›"
        p.text(more, w - 185f - settingsGap, 26f, 170f, font(10f), ink.primary, true, WidgetTextAlign.RIGHT)

        p.rect(edge, top, inner, head, widgetTint(ink.surface, ink.background, 0.65f), 8f)
        p.rect(edge, bodyY, ruler, bodyH, widgetTint(ink.surface, ink.background, 0.56f))
        if (week.todayColumn in 0 until dayCount) {
            val todayX = edge + ruler + column * week.todayColumn
            p.rect(todayX + 1f, top + 1f, column - 2f, head - 1f, widgetTint(ink.surface, ink.primary, if (ink.dark) 0.15f else 0.1f), 6f)
            p.rect(todayX, bodyY, column, bodyH, widgetTint(ink.surface, ink.primary, TimetableLook.todayColumnAlpha))
        }
        p.text("节次", edge, top + 9f, ruler, font(10f), ink.muted, true, WidgetTextAlign.CENTER)

        for (d in 0 until dayCount) {
            val x = edge + ruler + d * column
            val today = d == week.todayColumn
            p.text(TimetableLook.weekDays[d], x + 1, top + 3f, column - 2f, font(11f, 1.2f),
                if (today) ink.primary else ink.text, true, WidgetTextAlign.CENTER)
            val sub = if (today) dateText(week.monday.plusDays(d.toLong())) + " · 今天" else dateText(week.monday.plusDays(d.toLong()))
            p.text(sub, x, top + 15f, column, font(8.9f, 1.12f), if (today) ink.primary else ink.muted,
                today, WidgetTextAlign.CENTER)
        }

        val grid = widgetTint(ink.surface, ink.outline, TimetableLook.gridAlpha)
        val axisGrid = widgetTint(ink.surface, ink.outline, TimetableLook.timeAxisGridAlpha)
        p.line(edge, bodyY, w - edge, bodyY, ink.outline, 0.85f)
        for (d in 0..dayCount) {
            val x = edge + ruler + d * column
            p.line(x, bodyY, x, bodyEnd, grid, 0.7f)
        }
        if (viableBlocks.isEmpty()) {
            p.text(emptyWeekMessage(), edge + ruler + 5f, bodyY + bodyH * 0.35f, inner - ruler - 10f,
                font(16f), ink.text, true, WidgetTextAlign.CENTER)
            p.text("点按打开课表", edge + ruler + 6f, bodyY + bodyH * 0.35f + 27f, inner - ruler - 12f,
                font(11f), ink.muted, false, WidgetTextAlign.CENTER)
            return
        }
        val rowH = bodyH / week.slots.size.coerceAtLeast(1)
        week.slots.forEachIndexed { index, s ->
            val y = bodyY + index * rowH
            if (index > 0) {
                p.line(edge, y, edge + ruler, y, axisGrid, 0.65f)
                p.line(edge + ruler, y, w - edge, y, grid, 0.65f)
            }
            val tall = rowH >= 25f && s.start.isNotBlank()
            val labelSize = font(if (tall) 9.5f else 10f, 1.15f)
            p.text(s.number.toString(), edge, y + if (tall) 2f else (rowH - labelSize) / 2f - 0.5f,
                ruler, labelSize, ink.text, true, WidgetTextAlign.CENTER)
            if (tall) p.text(s.start, edge + 1f, y + 12f, ruler - 2f, font(8.2f, 1.15f),
                ink.muted, false, WidgetTextAlign.CENTER)
            if (tall && rowH >= 36f) p.text(s.end, edge + 1f, y + 23f, ruler - 2f, font(8.2f, 1.15f),
                ink.muted, false, WidgetTextAlign.CENTER)
        }
        viableBlocks.forEach { block ->
            val x = edge + ruler + block.day * column + 1.5f
            val y = bodyY + block.firstRow * rowH + 1.3f
            val bw = column - 3f
            val bh = (block.endRow - block.firstRow) * rowH - 2.6f
            if (bh < 5f) return@forEach
            paintedCard(p, x, y, bw, bh, block.accent, !block.skipped, if (block.ongoing) ink.primary else null)
            val extra = block.overlapping
            val titleSize = font(if (w >= 560f) 12f else 10.7f, 1.14f)
            val maxLines = if (bh >= titleSize * 2.35f) 2 else 1
            val reserv = if (extra > 0 && bh < 40f) 15f else 0f
            val textTop = if (maxLines == 1 && bh < 21f) maxOf(1f, (bh - titleSize) / 2f - 0.6f) else 3f
            p.text(block.title, x + 6f, y + textTop, bw - 9f - reserv, titleSize,
                if (block.skipped) ink.muted else ink.text, true, maxLines = maxLines)
            if (extra > 0) {
                p.text("+$extra", x + 2f, y + if (bh < 40f) textTop + 1f else bh - 14f,
                    bw - 5f, font(8.4f, 1.05f), ink.primary, true, WidgetTextAlign.RIGHT)
            } else if (bh > 48f) {
                val info = if (block.ongoing) "上课中" else if (block.skipped) "已跳过录音"
                    else week.slots[block.firstRow].start
                p.text(info, x + 6f, y + bh - 14f, bw - 9f, font(8.7f, 1.1f),
                    if (block.ongoing) ink.primary else ink.muted, block.ongoing)
            }
        }
    }

    private fun paintedCard(
        p: WidgetDrawing, x: Float, y: Float, w: Float, h: Float, colorIndex: Int, active: Boolean, border: Int? = null
    ) {
        if (border != null) p.rect(x, y, w, h, border, 7f)
        val inset = if (border != null) 0.8f else 0f
        p.rect(x + inset, y + inset, w - 2f * inset, h - 2f * inset, ink.colorBlock(colorIndex, active), 7f)
        val stripe = if (active) ink.course(colorIndex) else widgetTint(ink.surface, ink.course(colorIndex), 0.40f)
        p.rect(x + 1.3f + inset, y + 2.2f, TimetableLook.stripeDp - 1.3f, h - 4.4f, stripe, 1.3f)
    }

    private fun drawNext(p: WidgetDrawing, w: Float, h: Float) {
        val edge = if (w < 134f) 8f else 11f
        val lesson = agenda.next ?: agenda.ongoing ?: agenda.startedWithoutEnd
        val wIn = w - 2f * edge
        val bodyY = if (h < 111f) 23f else 30f
        val endPadding = if (classHit == WidgetClassHit.WHOLE_CARD && h < 100f) 5f else edge
        val bodyH = minOf(h - bodyY - endPadding, 95f)
        p.text(if (settingsGear && w < 124f) "课表" else "课记 · 课表",
            edge + 2f, 9f, wIn - 4f - if (settingsGear) 24f else 0f, font(10f), ink.muted, true)
        if (lesson == null) {
            paintedCard(p, edge, bodyY, wIn, bodyH, 0, false)
            val msg = if (agenda.today.isNotEmpty()) "今天已下课" else "暂无排课"
            p.text(msg, edge + 8f, bodyY + 8f, wIn - 13f, font(14f, 1.2f), ink.text, true)
            p.text("打开课表 ›", edge + 8f, bodyY + 28f, wIn - 12f, font(9.5f), ink.muted)
            return
        }
        val whenText = when {
            lesson.endUnknown && agenda.next == null -> "结束待定"
            agenda.next == null -> "上课中"
            else -> agendaDay(lesson.start.toLocalDate(), agenda.now.toLocalDate()) + " · 下一节"
        }
        paintedCard(p, edge, bodyY, wIn, bodyH, lesson.course?.colorIndex ?: 6, true)
        val x = edge + 8f
        val split = classHit == WidgetClassHit.BUTTON
        val whole = classHit == WidgetClassHit.WHOLE_CARD
        val labelWidth = if (split) w - 99f - x else wIn - 11f
        val shift = if (whole && bodyH < 61f) -1f else 0f
        p.text(whenText, x, bodyY + 3f + shift, labelWidth, font(8.8f, 1.23f), ink.muted)
        val tight = whole && h < 102f
        p.text(agendaTime(lesson.start), x, bodyY + 14f + shift, labelWidth,
            font(if (tight) 18f else 19f, if (tight) 1.1f else 1.18f), ink.primary, true)
        val titleY = bodyY + if (whole) if (tight) 32f else 36f else if (bodyH < 61f) 37f else 43f
        p.text(title(lesson), x, titleY, labelWidth, font(11.4f, if (tight) 1.1f else 1.2f), ink.text,
            true, maxLines = if (!whole && bodyH >= 73f) 2 else 1)
        if (whole) {
            p.text(WIDGET_CLASS_SHORTCUT_LABEL + " ›", x, (titleY + 14f).coerceAtMost(h - 15f), labelWidth,
                font(9.5f, 1.1f), ink.primary, true)
        } else if (split) {
            val startX = w - 93f
            val startY = h / 2f - 14f
            val buttonBg = widgetTint(ink.surface, ink.primary, if (ink.dark) 0.22f else 0.14f)
            p.rect(startX, startY, 80f, 28f, buttonBg, 14f)
            p.text(WIDGET_CLASS_SHORTCUT_LABEL + " ›", startX + 3f, startY + 7f, 74f,
                font(10.5f, 1.12f), ink.primary, true, WidgetTextAlign.CENTER)
        }
    }

    private fun drawToday(p: WidgetDrawing, w: Float, h: Float) {
        val edge = 11f
        val inside = w - edge * 2f
        val remaining = agenda.todayRemaining
        val limit = if (fontScale >= 1.4f) 1 else face.rowLimit
        val visible = remaining.take(limit)
        val today = agenda.now.toLocalDate()
        val head = TimetableLook.weekDays[today.dayOfWeek.value - 1] + " " + dateText(today)
        p.text("今天", edge + 1f, 9f, inside - 90f, font(15f), ink.text, true)
        p.text(head, w - edge - 93f - if (settingsGear) 25f else 0f, 12f, 92f, font(10f), ink.primary, true, WidgetTextAlign.RIGHT)
        if (visible.isEmpty()) {
            val empty = if (agenda.today.isEmpty()) "今天没有排课" else "今天已下课"
            paintedCard(p, edge, 32f, inside, minOf(59f, h - 40f), 0, false)
            p.text(empty, edge + 9f, 37f, inside - 13f, font(15f), ink.text, true)
            val next = agenda.next?.let { agendaDay(it.start.toLocalDate(), today) + " " + agendaTime(it.start) + " · " + title(it) }
            p.text(next ?: "打开课表 ›", edge + 9f, 59f, inside - 13f, font(10f), ink.muted)
        } else {
            val more = remaining.size - visible.size
            val countH = if (more > 0) 13f else 0f
            val rowH = minOf(38f, (h - 38f - countH) / visible.size)
            visible.forEachIndexed { i, lesson ->
                val y = 30f + i * rowH
                val x = edge + 9f
                val start = agendaTime(lesson.start)
                val status = when {
                    lesson.endUnknown -> "结束待定"
                    lesson == agenda.ongoing -> "上课中"
                    else -> ""
                }
                paintedCard(p, edge, y, inside, rowH - 2f, lesson.course?.colorIndex ?: 6, true)
                val textSize = font(if (rowH < 27f) 11f else 13f, 1.19f)
                val keepStatus = status.isNotEmpty() && w >= 240f
                p.text(start, x, y + (rowH - textSize) / 2f - 1f, 42f, textSize, ink.primary, true)
                p.text(title(lesson), x + 45f, y + (rowH - textSize) / 2f - 1f, inside - 59f - if (keepStatus) 47f else 0f,
                    textSize, ink.text, true)
                if (keepStatus) p.text(status, w - 71f, y + (rowH - 10f) / 2f, 54f, font(8.5f), ink.muted,
                    align = WidgetTextAlign.RIGHT)
            }
            if (more > 0) p.text("另有 $more 节 · 打开课表", edge + 1f, 31f + rowH * visible.size,
                inside - 2f, font(9f), ink.muted)
        }
    }
}
