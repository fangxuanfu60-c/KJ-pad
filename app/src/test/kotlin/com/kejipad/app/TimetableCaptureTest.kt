package com.kejipad.app

import com.kejipad.app.data.AppRepository
import com.kejipad.app.edu.QzEduHtmlParser
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TimetableCaptureTest {
    private val slots = AppRepository.defaultPeriodSlots()

    @Test fun htmlKeepsWeekdayAfterRowspanAndCombinesEquivalentDuplicates() {
        val html = requireNotNull(javaClass.getResource("/fixtures/qz_merged_synthetic.html")).readText()
        val result = QzEduHtmlParser.parseRawHtml(html, slots)
        val byName = result.scheduledCourses.associateBy { it.name }
        assertEquals(3, result.scheduledCourses.size)
        assertEquals(0, byName.getValue("合成课程甲").dayOfWeek)
        assertEquals(2, byName.getValue("合成课程甲").step)
        assertEquals(setOf(1, 3), byName.getValue("合成课程甲").activeWeeks)
        assertEquals("08:10", byName.getValue("合成课程甲").startTime)
        assertEquals(1, byName.getValue("合成课程乙").dayOfWeek)
        assertEquals(2, byName.getValue("合成课程乙").startNode)
        assertEquals(setOf(2, 4), byName.getValue("合成课程乙").activeWeeks)
        assertEquals("09:05", byName.getValue("合成课程乙").startTime)
        assertEquals(4, byName.getValue("合成课程丙").dayOfWeek)
        assertEquals(listOf("2030-2031-1"), result.availableTerms)
        assertFalse(result.rawTablePreview.contains("SYN-PROFILE"))
    }

    @Test fun fallbackAddressIsOnlyDerivedFromTheActualPagePath() {
        assertEquals("https://timetable.invalid/proxy/jsxsd/xskb/xskb_list.do",
            QzEduHtmlParser.deriveJsxsdTimetableUrl("https://timetable.invalid/proxy/jsxsd/framework/xsMain?state=SYNTHETIC#view"))
        assertNull(QzEduHtmlParser.deriveJsxsdTimetableUrl("https://timetable.invalid/landing?next=/jsxsd/"))
        assertNull(QzEduHtmlParser.deriveJsxsdTimetableUrl("https://timetable.invalid/"))
        assertNull(QzEduHtmlParser.deriveJsxsdTimetableUrl("about:blank"))
        assertFalse(QzEduHtmlParser.isPostLoginFrameworkUrl("https://timetable.invalid/?next=/jsxsd/framework/xsMain"))
    }

    @Test fun incompleteOrInvalidDataDoesNotExposePageDetailsOrImportEmptySchedule() {
        val fakeValue = "SYN-PRIVATE-PLACEHOLDER"
        val badDom = QzEduHtmlParser.parseExtractedJson("<html>$fakeValue</html>", slots)
        assertTrue(badDom.scheduledCourses.isEmpty())
        assertFalse(badDom.rawTablePreview.contains(fakeValue))
        val badItem = JSONObject().put("term", fakeValue)
            .put("availableTerms", JSONArray().put(fakeValue))
            .put("items", JSONArray().put(42).put(JSONObject().put("day", 20).put("name", fakeValue)))
        val preview = QzEduHtmlParser.parseExtractedJson(badItem.toString(), slots)
        assertTrue(preview.scheduledCourses.isEmpty())
        assertTrue(preview.availableTerms.isEmpty())
        assertNull(preview.detectedSemesterName)
        assertFalse(preview.diagnosticMessage.contains(fakeValue))
    }

    @Test fun captureWaitsForRenderedDataAndRejectsResultIfThePageChanges() = runTest {
        val goodDom = JSONObject().put("term", "2030-2031-1")
            .put("items", JSONArray().put(JSONObject().put("day", 1).put("name", "合成课程")
                .put("weekRaw", "1-3周[2节]"))).toString()
        var requests = 0
        val settled = QzEduHtmlParser.captureStableDom(slots, isCurrentPage = { true }, evaluate = {
            if (requests++ == 0) "{}" else goodDom
        }, gapMs = 20L)
        assertEquals(3, requests)
        assertEquals("合成课程", settled!!.scheduledCourses.single().name)

        var current = true
        val old = QzEduHtmlParser.captureStableDom(slots, isCurrentPage = { current }, evaluate = {
            current = false
            goodDom
        }, gapMs = 20L)
        assertNull(old)
    }
}
