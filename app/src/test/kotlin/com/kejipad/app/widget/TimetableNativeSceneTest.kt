package com.kejipad.app.widget

import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.SemesterData
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class TimetableNativeSceneTest {
    private val term = SemesterData("widget_demo", "虚构学期", startDate = "2030-09-02",
        slots = (1..10).map { n -> PeriodSlot(n.toString(), "课时", "${7+n}:10", "${7+n}:55") },
        courses = listOf(
            CourseItem("demo_mon", "折纸几何", "虚构教师", "虚构地点", 0, "1",
                startNode = 1, step = 2, startTime = "08:10", endTime = "09:55"),
            CourseItem("demo_fri", "声音实验", "", "", 4, "4",
                startNode = 4, step = 2, startTime = "11:10", endTime = "12:55"),
            CourseItem("demo_sat", "周末素描", "", "", 5, "6",
                startNode = 6, step = 2, startTime = "13:10", endTime = "14:55"),
            CourseItem("demo_sun", "纸桥练习", "", "", 6, "3",
                startNode = 3, step = 2, startTime = "10:10", endTime = "11:55")
        ))
    private val now = LocalDateTime.of(2030, 9, 7, 9, 45)

    private fun presentation(showWeekend: Boolean, hide: Boolean = false, face: AgendaFace = AgendaFace.WEEK) =
        TimetableWidgetPresentation(face, resolveWidgetAgenda(term, now, showWeekend),
            resolveWeekWidget(term, now, hide, showWeekend), hide, 1f, timetableWidgetInk(false, "松石青"),
            showWeekend = showWeekend, settingsGear = true)

    @Test fun nativeWeekUsesHostGeometryNotABitmapAndThemesShareTheGeometry() {
        val visual = presentation(true)
        for ((w,h) in listOf(900 to 690, 520 to 820, 495 to 310)) {
            val scene = timetableScenes(visual, visual.copy(ink = timetableWidgetInk(true,"松石青")), w,h,22f)
            val labels = scene.map { it.first }.filterIsInstance<TimetablePrimitive.Label>()
            assertTrue(labels.any { it.text == "折纸几何" })
            assertTrue(labels.any { it.text == "周六" })
            assertTrue(labels.any { it.text == "周日" })
            assertTrue(labels.all { it.width > 0f && it.y < h })
            assertTrue(scene.any { it.first is TimetablePrimitive.Shape && it.first.color != it.second })
            assertTrue(scene.any { it.first is TimetablePrimitive.Label && it.first.color != it.second })
        }
    }

    @Test fun onlyWeekdaysWidensTheColumnsAndNeverUsesWeekendAsTodayOrNext() {
        val full = presentation(true)
        val work = presentation(false)
        assertTrue(full.week.blocks.any { it.day == 5 })
        assertTrue(work.week.blocks.all { it.day < 5 })
        assertEquals(5, work.week.todayColumn) // Saturday is outside the drawing range, not aliased to Friday.
        assertEquals("周末素描", full.agenda.next?.title)
        assertEquals("折纸几何", work.agenda.next?.title)
        val lock = requireNotNull(widgetClassKey(term.id, requireNotNull(work.agenda.next)))
        assertEquals("折纸几何", resolveWidgetClassTarget(term, lock, now)?.title)
        val normalLabels = timetableScenes(full, null, 900,690,22f).map { it.first }.filterIsInstance<TimetablePrimitive.Label>()
        val workLabels = timetableScenes(work, null, 900,690,22f).map { it.first }.filterIsInstance<TimetablePrimitive.Label>()
        assertFalse(workLabels.any { it.text in listOf("周六","周日","周末素描","纸桥练习") || "今天" in it.text })
        assertTrue(workLabels.single { it.text == "周一" }.width > normalLabels.single { it.text == "周一" }.width)
    }

    @Test fun privateLayersStayRedactedWithNewLayoutAndCompactDoesNotLoseText() {
        val wide = presentation(true, hide = true)
        val compact = presentation(true, hide = true, face = AgendaFace.NEXT).copy(classHit = WidgetClassHit.WHOLE_CARD)
        listOf(wide to (900 to 690),compact to (108 to 94)).forEach { (p,s) ->
            val labels = timetableScenes(p,null,s.first,s.second,18f).map { it.first }.filterIsInstance<TimetablePrimitive.Label>()
            assertTrue(labels.any { it.text == "课程" })
            assertFalse(labels.any { "虚构" in it.text || it.text in listOf("折纸几何","声音实验","周末素描","纸桥练习") })
            assertFalse(p.accessibility().contains("周末素描"))
        }
    }

    @Test fun legacyFallbackRespectsRealDisplayDensityAndAggregateMemoryBudget() {
        val normal = timetableRasterSize(140, 100, 1f, 500_000)
        assertEquals(WidgetRasterSize(140,100), normal)
        val density = timetableRasterSize(140, 100, 2.75f, 500_000)
        assertEquals(WidgetRasterSize(385,275), density)
        val perView = timetableRasterBudget(1840, 2944, 8)
        val fit = timetableRasterSize(893, 688, 1.8f, perView)
        assertTrue(fit.pxWidth * fit.pxHeight.toLong() * 8 <= 1840L * 2944)
        assertTrue(fit.pxWidth > timetableRasterSize(893,688,1.8f,290_000).pxWidth)
    }

    @Test fun widgetThemeOverrideDoesNotChangeTheAppThemeAndDefaultsStayCompatible() {
        assertEquals(TimetableWidgetOptions(TimetableWidgetTheme.APP, true), TimetableWidgetOptions())
        assertEquals(TimetableWidgetThemeState(true, false), timetableWidgetThemeState(TimetableWidgetTheme.APP, "dark", false))
        assertEquals(TimetableWidgetThemeState(false, true), timetableWidgetThemeState(TimetableWidgetTheme.SYSTEM, "dark", false))
        assertEquals(TimetableWidgetThemeState(true, true), timetableWidgetThemeState(TimetableWidgetTheme.SYSTEM, "light", true))
        assertEquals(TimetableWidgetThemeState(false, false), timetableWidgetThemeState(TimetableWidgetTheme.LIGHT, "dark", true))
        assertEquals(TimetableWidgetThemeState(true, false), timetableWidgetThemeState(TimetableWidgetTheme.DARK, "light", false))
    }
}
