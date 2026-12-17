package com.kejipad.app.widget

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.kejipad.app.R
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.SemesterData
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 31)
class TimetableRemoteViewsTest {
    @Test fun launcherAppliesAndReappliesNativeTreeWithoutStaleCourseLabels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = LocalDateTime.of(2030, 9, 2, 8, 0)
        val term = SemesterData("synthetic", "虚构", startDate = "2030-09-02",
            slots = listOf(PeriodSlot("1", "第一节", "08:30", "09:20")),
            courses = listOf(CourseItem("synthetic", "折纸几何", "", "", 0, "1",
                startNode = 1, step = 1, startTime = "08:30", endTime = "09:20")))
        fun picture(hide: Boolean): TimetableWidgetPresentation =
            TimetableWidgetPresentation(AgendaFace.WEEK, resolveWidgetAgenda(term, now),
                resolveWeekWidget(term, now, hide), hide, 1f, timetableWidgetInk(false, "松石青"),
                settingsGear = true)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val first = picture(false)
            val native = nativeTimetableWidget(context, first, first.copy(ink = timetableWidgetInk(true,"松石青")), 893, 688)
            val host = FrameLayout(context)
            val inflated = native.apply(context, host)
            host.addView(inflated)
            val frame = inflated.findViewById<FrameLayout>(R.id.timetable_native_layer)
            fun labels(): List<String> = (0 until frame.childCount).mapNotNull { (frame.getChildAt(it) as? TextView)?.text?.toString() }
            assertTrue(labels().contains("折纸几何"))
            assertTrue(labels().contains("周六"))
            assertNull(inflated.findViewById<android.view.View>(R.id.timetable_drawing))
            assertTrue(timetableParcelSize(native) < TIMETABLE_PARCEL_BUDGET)
            val target = (0 until frame.childCount).map { frame.getChildAt(it) }
                .first { it is TextView && it.text.toString() == "折纸几何" }
            val p = target.layoutParams as FrameLayout.LayoutParams
            assertTrue(p.width > 24 && p.leftMargin > 20 && p.topMargin > 40)
            val masked = picture(true)
            nativeTimetableWidget(context, masked, null, 893, 688).reapply(context, inflated)
            assertFalse(labels().contains("折纸几何"))
            assertTrue(labels().contains("课程"))
        }
    }
}
