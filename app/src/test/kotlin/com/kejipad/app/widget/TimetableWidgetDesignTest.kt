package com.kejipad.app.widget

import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.OneTimeLecture
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.WeekType
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Line2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.time.LocalDate
import javax.imageio.ImageIO
import org.junit.Assert.*
import org.junit.Test

class TimetableWidgetDesignTest {
    private val monday = widgetWeekMonday(LocalDate.of(2030, 9, 2))
    private val current = monday.plusDays(2).atTime(10, 8)
    private val demoSlots = listOf(
        "08:10" to "08:55", "09:05" to "09:50", "10:00" to "10:45", "10:55" to "11:40",
        "13:30" to "14:15", "14:25" to "15:10", "15:25" to "16:10", "16:20" to "17:05",
        "18:30" to "19:15", "19:25" to "20:10"
    ).mapIndexed { idx, (a, b) -> PeriodSlot((idx + 1).toString(), "节次", a, b) }

    private fun course(title: String, day: Int, slot: Int, size: Int, accent: Int) =
        CourseItem("demo-$day-$slot-$accent", title, "虚构教师", "不在桌面显示的虚构地点", day,
            slot.toString(), startNode = slot, step = size,
            startTime = demoSlots[slot - 1].startTime, endTime = demoSlots[slot + size - 2].endTime,
            colorIndex = accent)

    private fun demo() = SemesterData("demo", "虚构学期", startDate = monday.minusWeeks(3).toString(),
        currentWeek = 4, slots = demoSlots, courses = listOf(
            course("风与声实验", 0, 1, 2, 0), course("植物观察", 0, 6, 2, 2),
            course("绘本叙事", 1, 3, 2, 4), course("光学工坊", 1, 8, 1, 3),
            course("色彩练习", 2, 2, 2, 1), course("材料小实验", 2, 6, 2, 5),
            course("模型制作", 3, 1, 2, 3), course("地图表达", 3, 5, 2, 0),
            course("展览叙事", 4, 4, 3, 5), course("周末工作坊", 5, 3, 2, 2)
        ))

    @Test fun wideTallLayoutUsesWeekAndNarrowOrShortOrLargeFontUsesAgenda() {
        assertEquals(AgendaFace.WEEK, timetableWidgetFace(535, 342, 1f, 10))
        assertEquals(AgendaFace.TODAY_TALL, timetableWidgetFace(428, 342, 1f, 10))
        assertEquals(AgendaFace.TODAY_TALL, timetableWidgetFace(550, 205, 1f, 10))
        assertEquals(AgendaFace.TODAY_TALL, timetableWidgetFace(570, 450, 1.5f, 10))
        assertEquals(AgendaFace.TODAY_TALL, timetableWidgetFace(570, 282, 1f, 18))
        assertEquals(AgendaFace.NEXT, timetableWidgetFace(120, 110, 1f, 10))
    }

    @Test fun weekKeepsCalendarDaySpanAndParityAndCountsCollisionsWithoutExposingProtectedLabels() {
        val missingThisWeek = course("仅奇数周", 2, 1, 1, 5).copy(weekType = WeekType.ODD)
        val overlapping = course("叠在同一节", 2, 3, 1, 7)
        val onlySkipRecording = course("仍然排课", 6, 1, 1, 2).copy(skippedWeeks = setOf(4))
        val term = demo().copy(courses = demo().courses + listOf(missingThisWeek, overlapping, onlySkipRecording))
        val real = resolveWeekWidget(term, current, false)
        assertEquals(4, real.teachingWeek)
        assertEquals(2, real.todayColumn)
        assertEquals(monday, real.monday)
        assertFalse(real.blocks.any { it.title == "仅奇数周" })
        val wednesday = real.blocks.single { it.title == "色彩练习" }
        assertEquals(1, wednesday.firstRow)
        assertEquals(3, wednesday.endRow)
        assertEquals(1, wednesday.overlapping)
        assertTrue(wednesday.ongoing)
        assertTrue(real.blocks.single { it.title == "仍然排课" }.skipped)
        val hidden = resolveWeekWidget(term, current, true)
        assertTrue(hidden.blocks.all { it.title == "课程" })
        val visuals = TimetableWidgetPresentation(AgendaFace.WEEK, resolveWidgetAgenda(term, current),
            hidden, true, 1f, timetableWidgetInk(false, "松石青"))
        assertFalse(visuals.accessibility().contains("色彩练习"))
        val tracker = TextRecorder()
        visuals.draw(tracker, 520f, 330f, 16f)
        assertFalse(tracker.labels.any { it.contains("色彩练习") || it.contains("虚构地点") || it.contains("虚构教师") })
        assertTrue(tracker.labels.any { it.contains("今天") })
    }

    @Test fun emptyStateAndLightDarkCourseTokensGiveDistinctReadableDrawing() {
        val empty = resolveWeekWidget(null, current, true)
        assertTrue(empty.blocks.isEmpty())
        assertEquals("还没有课表", empty.emptyMessage)
        val pre = resolveWeekWidget(demo().copy(startDate = monday.plusWeeks(1).toString()), current, false)
        assertTrue(pre.beforeSemester)
        assertTrue(pre.blocks.isEmpty())
        val light = timetableWidgetInk(false, "松石青")
        val dark = timetableWidgetInk(true, "松石青")
        assertNotEquals(light.surface, dark.surface)
        assertNotEquals(light.course(0), dark.course(0))
        assertNotEquals(light.colorBlock(0), dark.colorBlock(0))
        assertNotEquals(dark.colorBlock(0), dark.colorBlock(0, false))
        val tracker = TextRecorder()
        TimetableWidgetPresentation(AgendaFace.WEEK, resolveWidgetAgenda(null, current), empty, true, 1f, dark)
            .draw(tracker, 530f, 340f, 16f)
        assertTrue(tracker.labels.contains("还没有课表"))
        assertTrue(tracker.labels.contains("点按打开课表"))
    }

    @Test fun shortcutBindsExactOccurrenceAndFallsBackForChangedOrRemovedLessons() {
        val term = demo()
        val next = requireNotNull(resolveWidgetAgenda(term, current).next)
        val key = requireNotNull(widgetClassKey(term.id, next))
        assertTrue(isWidgetClassKey(key))
        assertFalse(key.contains(next.stableId))
        assertEquals(next, resolveWidgetClassTarget(term, key, current))
        assertEquals(next, resolveWidgetClassTarget(term, key, next.start.plusMinutes(1)))
        assertNull(resolveWidgetClassTarget(term, key, next.end!!.plusMinutes(1)))
        assertNull(resolveWidgetClassTarget(term.copy(id = "switched"), key, current))
        assertNull(resolveWidgetClassTarget(term.copy(courses = term.courses.filterNot { it.id == next.stableId }), key, current))
        assertNull(resolveWidgetClassTarget(term.copy(courses = term.courses.map {
            if (it.id == next.stableId) it.copy(startTime = "14:47") else it
        }), key, current))
        assertNull(resolveWidgetClassTarget(term, "invalid", current))
    }

    @Test fun tomorrowAndEndedClassesCannotStartAndOneTimeLectureResolvesItsOwnId() {
        val talk = OneTimeLecture("lecture_demo", "云影讲座", current.toLocalDate().plusDays(1).toString(), "09:15")
        val term = demo().copy(courses = emptyList(), lectures = listOf(talk))
        val next = requireNotNull(resolveWidgetAgenda(term, current).next)
        val key = requireNotNull(widgetClassKey(term.id, next))
        assertEquals(talk, resolveWidgetClassTarget(term, key, current)?.lecture)
        assertFalse(canStartWidgetClass(next, current))
        assertTrue(canStartWidgetClass(next, next.start.plusMinutes(1)))
        assertEquals(next, resolveWidgetClassTarget(term, key, next.start.plusMinutes(1)))
        assertNull(resolveWidgetClassTarget(term, key, next.start.plusDays(1)))
        val timed = requireNotNull(resolveWidgetAgenda(demo(), current).next)
        assertFalse(canStartWidgetClass(timed, timed.end!!))
    }

    @Test fun clickModesKeepProtectedTextOutAndDoNotOfferAnActionWithoutNextClass() {
        assertEquals(WidgetClassHit.WHOLE_CARD, widgetClassHit(AgendaFace.NEXT, 104f, 92f, true))
        assertEquals(WidgetClassHit.BUTTON, widgetClassHit(AgendaFace.NEXT, 198f, 108f, true))
        assertEquals(WidgetClassHit.NONE, widgetClassHit(AgendaFace.NEXT, 198f, 108f, false))
        assertEquals(WidgetClassHit.NONE, widgetClassHit(AgendaFace.WEEK, 550f, 370f, true))
        val term = demo()
        listOf(false, true).forEach { dark ->
            val covered = TimetableWidgetPresentation(AgendaFace.NEXT, resolveWidgetAgenda(term, current),
                resolveWeekWidget(term, current, true), true, 1f, timetableWidgetInk(dark, "松石青"),
                WidgetClassHit.WHOLE_CARD)
            val tracker = TextRecorder()
            covered.draw(tracker, 104f, 92f, 16f)
            assertTrue(tracker.labels.contains("14:25"))
            assertTrue(tracker.labels.contains("课程"))
            assertTrue(tracker.labels.any { it.contains("上课准备") })
            assertFalse(tracker.labels.any { it.contains("材料小实验") || it.contains("虚构") })
            assertTrue(covered.accessibility().contains("不会立即录音"))
            assertFalse(covered.accessibility().contains("材料小实验"))
            val ended = covered.copy(agenda = resolveWidgetAgenda(null, current), classHit = WidgetClassHit.NONE)
            val noClass = TextRecorder()
            ended.draw(noClass, 104f, 92f, 16f)
            assertFalse(noClass.labels.any { it.contains("上课准备") })
        }
    }

    @Test fun renderSyntheticPreviewWhenRequested() {
        val out = System.getenv("KEJIPAD_TIMETABLE_PREVIEW_DIR")?.takeIf { it.isNotBlank() }?.let(::File) ?: return
        assertTrue(out.isDirectory || out.mkdirs())
        val image = BufferedImage(1728, 915, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.scale(1.35, 1.35)
        val p = DesktopDrawing(g)
        p.rect(0f, 0f, 1280f, 678f, 0xFFE9EEEA.toInt())
        p.text("课记 Pad · 桌面课表", 66f, 23f, 600f, 29f, 0xFF163B30.toInt(), true)
        p.text("虚构课程 · 同一绘制逻辑的离线预览（不是桌面截图）", 67f, 65f, 900f, 13f, 0xFF52645A.toInt())
        p.text("01  浅色周视图", 67f, 104f, 510f, 13f, 0xFF254D40.toInt(), true)
        p.text("02  深色周视图", 660f, 104f, 520f, 13f, 0xFF254D40.toInt(), true)
        val term = demo()
        val agenda = resolveWidgetAgenda(term, current)
        val week = resolveWeekWidget(term, current, false)
        val light = timetableWidgetInk(false, "松石青")
        val dark = timetableWidgetInk(true, "鸢尾紫")

        fun widget(face: AgendaFace, ink: TimetableWidgetInk, x: Float, y: Float, w: Float, h: Float, hidden: Boolean = false) {
            val child = g.create() as Graphics2D
            p.rect(x, y + 4f, w, h, 0xFFD0DCD5.toInt(), 17f)
            child.translate(x.toDouble(), y.toDouble())
            val hit = widgetClassHit(face, w, h, agenda.next != null)
            TimetableWidgetPresentation(face, agenda, week, hidden, 1f, ink, hit).draw(DesktopDrawing(child), w, h, 17f)
            child.dispose()
        }
        widget(AgendaFace.WEEK, light, 66f, 126f, 555f, 363f)
        widget(AgendaFace.WEEK, dark, 659f, 126f, 555f, 363f)
        p.text("03  今日安排", 67f, 513f, 274f, 13f, 0xFF254D40.toInt(), true)
        widget(AgendaFace.TODAY, light, 66f, 534f, 284f, 108f)
        p.text("04  下一节 · 整卡入口", 390f, 513f, 168f, 13f, 0xFF254D40.toInt(), true)
        widget(AgendaFace.NEXT, light, 388f, 534f, 140f, 97f)
        p.text("05  下一节 · 隐私开启", 556f, 513f, 210f, 13f, 0xFF254D40.toInt(), true)
        widget(AgendaFace.NEXT, dark, 555f, 534f, 202f, 108f, hidden = true)
        p.text("先打开上课准备，再手动开始录音。", 795f, 548f, 426f, 15f, 0xFF163B30.toInt(), true)
        p.text("窄版点整卡，稍宽版有独立入口。", 795f, 581f, 415f, 13f, 0xFF52645A.toInt())
        p.text("隐私开启后，桌面仅显示通用课程名。", 795f, 603f, 415f, 13f, 0xFF52645A.toInt())
        g.dispose()
        assertTrue(ImageIO.write(image, "png", File(out, "课记Pad_桌面课表与上课准备_虚构预览.png")))
    }

    @Test fun renderSyntheticResolutionComparisonWhenRequested() {
        val folder = System.getenv("KEJIPAD_WIDGET_DETAIL_PREVIEW")?.let(::File) ?: return
        val term = demo()
        val agenda = resolveWidgetAgenda(term, current)
        val week = resolveWeekWidget(term, current, false)
        val light = timetableWidgetInk(false, "松石青")
        val dark = timetableWidgetInk(true, "鸢尾紫")
        val base = TimetableWidgetPresentation(AgendaFace.WEEK, agenda, week, false, 1f, light)
        val nativeStyle = base.copy(settingsGear = true)
        val weekdays = nativeStyle.copy(ink = dark, showWeekend = false,
            week = resolveWeekWidget(term, current, false, showWeekend = false))
        fun sample(look: TimetableWidgetPresentation, cw: Int, ch: Int, w: Float, h: Float): BufferedImage =
            BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB).also { frame ->
                val gg = frame.createGraphics()
                gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                gg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                gg.scale(cw / w.toDouble(), ch / h.toDouble())
                look.draw(DesktopDrawing(gg), w, h, 16f)
                if (look.settingsGear) {
                    val cx = w - 19.5
                    val cy = 13.5
                    val gear = java.awt.geom.Path2D.Double(java.awt.geom.Path2D.WIND_EVEN_ODD)
                    for (i in 0..7) {
                        listOf(0.0 to 5.5, .18 to 5.5, .29 to 6.8, .66 to 6.8, .78 to 5.5).forEach { (phase, radius) ->
                            val angle = (i + phase) * Math.PI / 4
                            val x = cx + radius * kotlin.math.cos(angle)
                            val y = cy + radius * kotlin.math.sin(angle)
                            if (i == 0 && phase == 0.0) gear.moveTo(x,y) else gear.lineTo(x,y)
                        }
                    }
                    gear.closePath()
                    gear.append(java.awt.geom.Ellipse2D.Double(cx-1.9,cy-1.9,3.8,3.8), false)
                    gg.color = java.awt.Color(look.ink.muted, true)
                    gg.fill(gear)
                }
                gg.dispose()
            }
        val old = sample(base, 540, 416, 893f, 688f)
        val oldDisplay = BufferedImage(1608,1238,BufferedImage.TYPE_INT_RGB).also {
            val gg=it.createGraphics()
            gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            gg.drawImage(old,0,0,1608,1238,null)
            gg.dispose()
        }
        val clear = sample(nativeStyle,1608,1238,893f,688f)
        val simple = sample(weekdays,620,393,620f,393f)
        val full = sample(nativeStyle,620,393,620f,393f)
        val page = BufferedImage(1550,970,BufferedImage.TYPE_INT_RGB)
        val g = page.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        val p = DesktopDrawing(g)
        val title = 0xFF13352D.toInt()
        val caption = 0xFF436158.toInt()
        p.rect(0f,0f,1550f,970f,0xFFEBF1ED.toInt())
        p.text("课记 Pad · 桌面课表清晰度对照",54f,33f,1460f,43f,title,true)
        p.text("全部虚构课程。根据实测组件尺寸作等比例模拟，并非真实桌面截图。",57f,95f,1450f,19f,caption)
        p.text("旧版 · 约 540×416 像素拉伸",55f,164f,710f,21f,title,true)
        p.text("新版 · 原生字与网格，高密度画法示意",824f,164f,703f,21f,title,true)
        g.drawImage(oldDisplay.getSubimage(10,7,657,187),55,210,676,193,null)
        g.drawImage(clear.getSubimage(10,7,657,187),824,210,676,193,null)
        p.text("浅色 · 保留周末",55f,465f,660f,21f,title,true)
        p.text("深色 · 只看工作日",824f,465f,660f,21f,title,true)
        g.drawImage(full,55,511,653,414,null)
        g.drawImage(simple,824,511,653,414,null)
        g.dispose()
        assertTrue(ImageIO.write(page,"png",File(folder,"课记Pad_桌面课表清晰度与外观_虚构对照.png")))
    }

    private class TextRecorder : WidgetDrawing {
        val labels = mutableListOf<String>()
        override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, radius: Float) {}
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, thickness: Float) {}
        override fun text(label: String, x: Float, y: Float, width: Float, size: Float, color: Int,
            bold: Boolean, align: WidgetTextAlign, maxLines: Int) { labels += label }
    }

    /** Preview only: same layout code, with desktop fonts in place of Android system fonts. */
    private class DesktopDrawing(private val graphics: Graphics2D) : WidgetDrawing {
        private val fontName = "Microsoft YaHei UI"
        override fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, radius: Float) {
            if (w <= 0f || h <= 0f) return
            graphics.color = Color(color, true)
            if (radius > 0f) graphics.fill(RoundRectangle2D.Float(x, y, w, h, 2 * radius, 2 * radius))
            else graphics.fill(Rectangle2D.Float(x, y, w, h))
        }
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, thickness: Float) {
            graphics.color = Color(color, true)
            graphics.stroke = BasicStroke(thickness)
            graphics.draw(Line2D.Float(x1, y1, x2, y2))
        }
        override fun text(label: String, x: Float, y: Float, width: Float, size: Float, color: Int,
            bold: Boolean, align: WidgetTextAlign, maxLines: Int) {
            if (width < 1 || label.isBlank()) return
            graphics.font = Font(fontName, if (bold) Font.BOLD else Font.PLAIN, 10).deriveFont(size)
            graphics.color = Color(color, true)
            val fm = graphics.fontMetrics
            var rest = label
            repeat(maxLines) { row ->
                if (rest.isEmpty()) return
                var part = rest
                if (fm.stringWidth(part) > width) {
                    val suffix = if (row == maxLines - 1) "…" else ""
                    while (part.isNotEmpty() && fm.stringWidth(part + suffix) > width) part = part.dropLast(1)
                    if (part.isEmpty()) return
                    rest = rest.drop(part.length)
                    part += suffix
                } else rest = ""
                val offset = when (align) {
                    WidgetTextAlign.CENTER -> (width - fm.stringWidth(part)) / 2f
                    WidgetTextAlign.RIGHT -> width - fm.stringWidth(part)
                    else -> 0f
                }
                graphics.drawString(part, x + offset, y + fm.ascent + row * fm.height)
            }
        }
    }
}
