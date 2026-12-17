package com.kejipad.app

import com.kejipad.app.alarm.ClassAlarmScheduler
import com.kejipad.app.data.AppRepository
import com.kejipad.app.excel.ExcelScheduleCodec
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.UnscheduledCourse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class ExcelScheduleCodecTest {

    private fun makeSyntheticXls(sheetName: String, rows: List<List<String>>): ByteArray {
        val stream = ByteArrayOutputStream()
        val workbook = jxl.Workbook.createWorkbook(stream)
        val sheet = workbook.createSheet(sheetName, 0)
        rows.forEachIndexed { row, values ->
            values.forEachIndexed { col, value -> sheet.addCell(jxl.write.Label(col, row, value)) }
        }
        workbook.write()
        workbook.close()
        return stream.toByteArray()
    }

    @Test
    fun parseLegacyXlsWithSyntheticUnscheduledLessons() {
        val bytes = makeSyntheticXls("Mock unscheduled", listOf(
            listOf("课程名称", "课程编号", "授课教师", "上课班级", "备注"),
            listOf("演示实验甲", "MOCK-01", "演示教师甲", "演示班", "练习说明"),
            listOf("演示实验乙", "MOCK-02", "演示教师乙", "演示班", "待安排")
        ))
        val result = ExcelScheduleCodec.parseExcel(ByteArrayInputStream(bytes), "mock-unscheduled.xls",
            AppRepository.defaultPeriodSlots())
        assertEquals(0, result.scheduledCourses.size)
        assertEquals(listOf("演示实验甲", "演示实验乙"), result.unscheduledCourses.map { it.name })
        assertEquals("MOCK-01", result.unscheduledCourses.first().code)
        assertEquals("演示教师甲", result.unscheduledCourses.first().teacher)
        assertEquals("练习说明", result.unscheduledCourses.first().groupInfo)
    }

    @Test
    fun parseLegacyXlsWithSyntheticScheduledLessons() {
        val bytes = makeSyntheticXls("Mock scheduled", listOf(
            listOf("学年学期：2030-2031-1"),
            listOf("课程名称", "授课教师", "星期", "节次", "上课时间", "周次", "教室"),
            listOf("模拟课甲", "演示教师甲", "星期一", "3-4", "09:45-11:25", "1-5,7-10,12-17(周)", "演示室甲"),
            listOf("模拟课乙", "演示教师乙", "星期二", "9-11", "19:20-21:55", "1-16(周)", "演示室乙")
        ))
        val result = ExcelScheduleCodec.parseExcel(ByteArrayInputStream(bytes), "mock-scheduled.xls",
            AppRepository.defaultPeriodSlots())
        assertEquals("2030-2031-1", result.detectedSemesterName)
        assertEquals(2, result.scheduledCourses.size)
        val first = result.scheduledCourses.single { it.name == "模拟课甲" }
        assertEquals(0, first.dayOfWeek)
        assertEquals(3, first.startNode)
        assertEquals(2, first.step)
        assertFalse(first.isActiveInWeek(6))
        assertFalse(first.isActiveInWeek(11))
        assertTrue(first.isActiveInWeek(13))
        val second = result.scheduledCourses.single { it.name == "模拟课乙" }
        assertEquals(1, second.dayOfWeek)
        assertEquals(3, second.step)
        assertEquals("21:55", second.endTime)
    }

    @Test
    fun exportAndReimportXlsxRoundTrip() {
        val slots = AppRepository.defaultPeriodSlots()
        val courses = listOf(
            CourseItem(
                id = "c1",
                name = "拟例课04",
                teacher = "拟例师甲",
                room = "MOCK-R02",
                dayOfWeek = 0,
                slotId = "3-4",
                startTime = "09:45",
                endTime = "11:25",
                weeksText = "1-5,7-10,12-17(周)",
                activeWeeks = (1..5).toSet() + (7..10).toSet() + (12..17).toSet(),
                keywords = "耕地占补平衡"
            ),
            CourseItem(
                id = "c2",
                name = "拟例课10",
                teacher = "拟例师甴",
                room = "MOCK-R01",
                dayOfWeek = 3,
                slotId = "3-4",
                startTime = "09:45",
                endTime = "11:25",
                weeksText = "1-4,6-8(周)",
                activeWeeks = (1..4).toSet() + (6..8).toSet()
            )
        )
        val unscheduled = listOf(
            UnscheduledCourse("u1", "J00375", "拟例课05", "拟例师甲", "土地资源管理2024-2班")
        )

        val baos = ByteArrayOutputStream()
        ExcelScheduleCodec.exportCoursesToXlsx(baos, courses, unscheduled)
        val xlsxBytes = baos.toByteArray()
        assertTrue(xlsxBytes.size > 500)

        val imported = ExcelScheduleCodec.parseExcel(
            inputStream = ByteArrayInputStream(xlsxBytes),
            fileName = "export.xlsx",
            slots = slots
        )

        assertEquals(2, imported.scheduledCourses.size)
        assertEquals("拟例课04", imported.scheduledCourses[0].name)
        assertFalse(imported.scheduledCourses[0].isActiveInWeek(6))
        assertTrue(imported.scheduledCourses[0].isActiveInWeek(13))
        assertEquals("拟例课10", imported.scheduledCourses[1].name)
    }

    @Test
    fun exportDocxAndCleanTextHaveNoMarkdownSymbols() {
        val note = ClassNote(
            id = "n_test",
            courseName = "拟例课10",
            title = "第 13 周 · 斑块-廊道-基质模型",
            createdAtText = "2026-11-27 09:45",
            room = "MOCK-R01",
            summaryMarkdown = """
                ### 一、核心概念
                景观是由 **斑块**、**廊道** 和 **基质** 组成的异质空间。[05:15]
                - **边缘效应**：边界处的生境特征与内部显著不同。
            """.trimIndent(),
            anchors = listOf(BookmarkAnchor(315, "重点：记住廊道连接度指数"))
        )

        val plain = NoteExportEngine.toCleanPlainText(note)
        assertFalse(plain.contains("###"))
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("[05:15]"))
        assertFalse(plain.contains("课堂重点时间戳"))
        assertTrue(plain.contains("【一、核心概念】"))
        assertTrue(plain.contains("斑块"))

        val plainWithAppendix = NoteExportEngine.toCleanPlainText(
            note,
            includeTimestampsInBody = true,
            includeAnchorsAppendix = true
        )
        assertTrue(plainWithAppendix.contains("[05:15]"))
        assertTrue(plainWithAppendix.contains("课堂重点时间戳"))

        val docxOut = ByteArrayOutputStream()
        NoteExportEngine.exportToDocx(docxOut, note)
        val docxBytes = docxOut.toByteArray()
        assertTrue(docxBytes.size > 500)

        var documentXml = ""
        ZipInputStream(ByteArrayInputStream(docxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    documentXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zis.nextEntry
            }
        }
        assertTrue(documentXml.isNotBlank())
        assertFalse(documentXml.contains("###"))
        assertFalse(documentXml.contains("**"))
        assertFalse(documentXml.contains("[05:15]"))
        assertFalse(documentXml.contains("课堂重点时间戳"))
        assertTrue(documentXml.contains("<w:b/>"))
        assertTrue(documentXml.contains("拟例课10"))
    }

    @Test
    fun computeNextTriggerRespectsLeadMinutes() {
        val course = CourseItem(
            id = "c1",
            name = "测试课程",
            teacher = "教师",
            room = "教室",
            dayOfWeek = 1,
            slotId = "5-6",
            startTime = "14:30",
            endTime = "16:10"
        )
        val now = 1700000000000L
        val trigger = ClassAlarmScheduler.computeNextTriggerMillis(course, 3, now)
        assertTrue(trigger > now)
    }

    @Test
    fun parseActiveWeeksSupportsMixedOddEvenAndScatteredNumbers() {
        val mixed = ExcelScheduleCodec.parseActiveWeeks("1-8(单),9-16(双)")
        assertEquals(setOf(1, 3, 5, 7, 10, 12, 14, 16), mixed)

        val scatteredOdd = ExcelScheduleCodec.parseActiveWeeks("1,3,4(单周)")
        assertEquals(setOf(1, 3), scatteredOdd)

        assertEquals(emptySet<Int>(), ExcelScheduleCodec.parseActiveWeeks("35-40"))
        assertEquals(emptySet<Int>(), ExcelScheduleCodec.parseActiveWeeks("35-2"))
        assertEquals(emptySet<Int>(), ExcelScheduleCodec.parseActiveWeeks("10-2"))
        assertEquals(setOf(1, 3, 5, 7, 8), ExcelScheduleCodec.parseActiveWeeks("1-7(单),8"))
        assertEquals(setOf(2, 4, 6, 8, 10, 11), ExcelScheduleCodec.parseActiveWeeks("2-10(双),11"))
        assertEquals(setOf(1, 3, 5, 7, 10, 11, 13, 15), ExcelScheduleCodec.parseActiveWeeks("1-8(单),10,11-15(单)"))
    }

    @Test
    fun parseXlsxRejectsSparseExtremeCoordinatesWithoutOom() {
        val xlsxBytes = ByteArrayOutputStream().also { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                fun put(name: String, xml: String) {
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(xml.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "[Content_Types].xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="xml" ContentType="application/xml"/></Types>"""
                )
                put(
                    "xl/worksheets/sheet1.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    <row r="1"><c r="A1" t="inlineStr"><is><t>节次</t></is></c></row>
    <row r="1048576"><c r="XFD1048576" t="inlineStr"><is><t>CellBomb</t></is></c></row>
  </sheetData>
  <mergeCells><mergeCell ref="A1:XFD1048576"/></mergeCells>
</worksheet>"""
                )
            }
        }.toByteArray()

        val result = ExcelScheduleCodec.parseExcel(
            inputStream = ByteArrayInputStream(xlsxBytes),
            fileName = "cell_bomb.xlsx",
            slots = AppRepository.defaultPeriodSlots()
        )
        assertTrue(result.scheduledCourses.isEmpty())
    }

    @Test
    fun exportAndReimportSanitizesXmlControlCharsAndPreservesEmoji() {
        val slots = AppRepository.defaultPeriodSlots()
        val course = CourseItem(
            id = "c_ctrl",
            name = "高等数学\u0000📌\u0007",
            teacher = "张老师\u001F",
            room = "MOCK-R03",
            dayOfWeek = 0,
            slotId = "1",
            startNode = 1,
            step = 2,
            startTime = "07:40",
            endTime = "09:20",
            weeksText = "1-16(周)",
            activeWeeks = (1..16).toSet()
        )
        val baos = ByteArrayOutputStream()
        ExcelScheduleCodec.exportCoursesToXlsx(baos, listOf(course), emptyList())

        val imported = ExcelScheduleCodec.parseExcel(
            inputStream = ByteArrayInputStream(baos.toByteArray()),
            fileName = "ctrl_chars.xlsx",
            slots = slots
        )
        assertEquals(1, imported.scheduledCourses.size)
        assertEquals("高等数学📌", imported.scheduledCourses[0].name)
        assertEquals("张老师", imported.scheduledCourses[0].teacher)
    }

    @Test
    fun exportAndReimportPreservesSingleStepAutoRecordAndKeywords() {
        val slots = AppRepository.defaultPeriodSlots()
        val singleCourse = CourseItem(
            id = "c_single",
            name = "拟例课06",
            teacher = "王老师",
            room = "MOCK-R04",
            dayOfWeek = 2,
            slotId = "5",
            startNode = 5,
            step = 1,
            startTime = "14:30",
            endTime = "15:15",
            weeksText = "1-8(单),9-16(双)",
            activeWeeks = ExcelScheduleCodec.parseActiveWeeks("1-8(单),9-16(双)"),
            autoRecord = false,
            keywords = "空间插值, Kriging, DEM"
        )
        val baos = ByteArrayOutputStream()
        ExcelScheduleCodec.exportCoursesToXlsx(baos, listOf(singleCourse), emptyList())

        val imported = ExcelScheduleCodec.parseExcel(
            inputStream = ByteArrayInputStream(baos.toByteArray()),
            fileName = "single_roundtrip.xlsx",
            slots = slots
        )
        assertEquals(1, imported.scheduledCourses.size)
        val c = imported.scheduledCourses.first()
        assertEquals(5, c.startNode)
        assertEquals(1, c.step)
        assertEquals("14:30", c.startTime)
        assertEquals("15:15", c.endTime)
        assertFalse(c.autoRecord)
        assertEquals("空间插值, Kriging, DEM", c.keywords)
        assertEquals(setOf(1, 3, 5, 7, 10, 12, 14, 16), c.activeWeeks)
    }

    @Test
    fun parseMatrixXlsxKeepsSameCourseOnSameDayDifferentNodesWithoutSectionTag() {
        val xlsxBytes = ByteArrayOutputStream().also { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                fun put(name: String, xml: String) {
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(xml.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "[Content_Types].xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="xml" ContentType="application/xml"/></Types>"""
                )
                put(
                    "xl/worksheets/sheet1.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    <row r="1">
      <c r="A1" t="inlineStr"><is><t>节次</t></is></c>
      <c r="B1" t="inlineStr"><is><t>星期一</t></is></c>
      <c r="C1" t="inlineStr"><is><t>星期二</t></is></c>
      <c r="D1" t="inlineStr"><is><t>星期三</t></is></c>
    </row>
    <row r="2">
      <c r="A2" t="inlineStr"><is><t>1-2节 07:40-09:20</t></is></c>
      <c r="B2" t="inlineStr"><is><t>工程测量&#10;张老师&#10;1-16(周)&#10;A201</t></is></c>
    </row>
    <row r="3">
      <c r="A3" t="inlineStr"><is><t>5-6节 14:30-16:10</t></is></c>
      <c r="B3" t="inlineStr"><is><t>工程测量&#10;张老师&#10;1-16(周)&#10;A201</t></is></c>
    </row>
  </sheetData>
</worksheet>"""
                )
            }
        }.toByteArray()

        val result = ExcelScheduleCodec.parseExcel(
            inputStream = ByteArrayInputStream(xlsxBytes),
            fileName = "matrix_same_day.xlsx",
            slots = AppRepository.defaultPeriodSlots()
        )
        assertEquals(2, result.scheduledCourses.size)
        assertEquals(listOf(1, 5), result.scheduledCourses.map { it.startNode }.sorted())
    }

    @Test
    fun b4MultiSheetXlsxEnumeratesAndParsesSelectedSheetByIndex() {
        val multiXlsx = ByteArrayOutputStream().also { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                fun put(name: String, xml: String) {
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(xml.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "[Content_Types].xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="xml" ContentType="application/xml"/><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/></Types>"""
                )
                put(
                    "xl/workbook.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="拟例课08" sheetId="1" r:id="rId1"/>
    <sheet name="拟例课07" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""
                )
                put(
                    "xl/_rels/workbook.xml.rels",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
</Relationships>"""
                )
                put(
                    "xl/worksheets/sheet1.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    <row r="1">
      <c r="A1" t="inlineStr"><is><t>节次</t></is></c>
      <c r="B1" t="inlineStr"><is><t>星期一</t></is></c>
      <c r="C1" t="inlineStr"><is><t>星期二</t></is></c>
      <c r="D1" t="inlineStr"><is><t>星期三</t></is></c>
    </row>
    <row r="2">
      <c r="A2" t="inlineStr"><is><t>1-2节 07:40-09:20</t></is></c>
      <c r="B2" t="inlineStr"><is><t>旧学期课程&#10;王老师&#10;1-8(周)&#10;1-101</t></is></c>
    </row>
  </sheetData>
</worksheet>"""
                )
                put(
                    "xl/worksheets/sheet2.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    <row r="1">
      <c r="A1" t="inlineStr"><is><t>节次</t></is></c>
      <c r="B1" t="inlineStr"><is><t>星期一</t></is></c>
      <c r="C1" t="inlineStr"><is><t>星期二</t></is></c>
      <c r="D1" t="inlineStr"><is><t>星期三</t></is></c>
    </row>
    <row r="2">
      <c r="A2" t="inlineStr"><is><t>3-4节 09:45-11:25</t></is></c>
      <c r="C2" t="inlineStr"><is><t>拟例课12&#10;谷秀兰&#10;1-16(周)&#10;2-224</t></is></c>
    </row>
  </sheetData>
</worksheet>"""
                )
            }
        }.toByteArray()

        val slots = AppRepository.defaultPeriodSlots()
        val sheets = ExcelScheduleCodec.listExcelSheets(multiXlsx, "multi.xlsx", slots)
        assertEquals(2, sheets.size)
        assertEquals("拟例课08", sheets[0].name)
        assertEquals("拟例课07", sheets[1].name)

        val picked = ExcelScheduleCodec.parseExcelSheetByIndex(multiXlsx, "multi.xlsx", 1, slots)
        assertEquals(1, picked.scheduledCourses.size)
        assertEquals("拟例课12", picked.scheduledCourses[0].name)
        assertEquals(1, picked.scheduledCourses[0].dayOfWeek)
    }
}
