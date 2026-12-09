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

    @Test
    fun parseRealUnscheduledXlsSample() {
        val stream = javaClass.classLoader!!.getResourceAsStream("unscheduled_sample.xls")
        requireNotNull(stream) { "unscheduled_sample.xls test resource missing" }

        val result = ExcelScheduleCodec.parseExcel(
            inputStream = stream,
            fileName = "无课表课程.xls",
            slots = AppRepository.defaultPeriodSlots()
        )

        assertEquals(0, result.scheduledCourses.size)
        assertEquals(2, result.unscheduledCourses.size)
        assertEquals("土地资源学实习", result.unscheduledCourses[0].name)
        assertEquals("宋晓丽", result.unscheduledCourses[0].teacher)
        assertEquals("J00375", result.unscheduledCourses[0].code)
        assertEquals("国土空间规划原理实习", result.unscheduledCourses[1].name)
        assertEquals("曾杰", result.unscheduledCourses[1].teacher)
        assertEquals("973341322", result.unscheduledCourses[1].groupInfo)
    }

    @Test
    fun parseRealHainanUniversityXlsSchedule() {
        val stream = javaClass.classLoader!!.getResourceAsStream("hainanu_schedule_sample.xls")
        requireNotNull(stream) { "hainanu_schedule_sample.xls test resource missing" }

        val result = ExcelScheduleCodec.parseExcel(
            inputStream = stream,
            fileName = "学生个人课表_sample.xls",
            slots = AppRepository.defaultPeriodSlots()
        )

        assertEquals("2026-2027-1", result.detectedSemesterName)
        assertTrue(result.detectedSlots.size >= 11)
        assertTrue(result.detectedSlots.any { it.id == "1" && it.startTime == "07:40" && it.endTime == "08:25" })
        assertTrue(result.detectedSlots.any { it.id == "11" && it.startTime == "21:10" && it.endTime == "21:55" })

        // 验证周四 5-6 节（dayOfWeek=3, startNode=5）包含全部 3 门不同周次的课
        val thuSlot56 = result.scheduledCourses.filter { it.dayOfWeek == 3 && it.startNode == 5 }
        assertEquals(3, thuSlot56.size)
        assertTrue(thuSlot56.any { it.name == "GPS原理与应用" && it.isActiveInWeek(6) && !it.isActiveInWeek(5) })
        assertTrue(thuSlot56.any { it.name == "区域分析与规划" && it.isActiveInWeek(15) })
        assertTrue(thuSlot56.any { it.name == "环境经济学" && it.isActiveInWeek(17) })

        // 验证周二晚课 [09-10-11节] step=3 与 [09-10节] step=2 精准区分下课时间
        val tueNight = result.scheduledCourses.filter { it.dayOfWeek == 1 && it.startNode == 9 }
        assertTrue(tueNight.any { it.step == 3 && it.endTime == "21:55" })
        assertTrue(tueNight.any { it.step == 2 && it.endTime == "21:00" })

        // 验证离散周次：土地资源学周一 3-4 节 1-5,7-10,12-17(周) 第6周不生效，第13周生效
        val monLand = result.scheduledCourses.first { it.dayOfWeek == 0 && it.name == "土地资源学" }
        assertEquals(3, monLand.startNode)
        assertEquals(2, monLand.step)
        assertFalse(monLand.isActiveInWeek(6))
        assertFalse(monLand.isActiveInWeek(11))
        assertTrue(monLand.isActiveInWeek(13))

        // 验证连堂课合并去重：周二 房地产经纪 [05-06-07-08节] 合并为 startNode=5, step=4, 14:30-18:15
        val tueRealty = result.scheduledCourses.filter { it.dayOfWeek == 1 && it.name == "房地产经纪" }
        assertEquals(1, tueRealty.size)
        assertEquals(5, tueRealty[0].startNode)
        assertEquals(4, tueRealty[0].step)
        assertEquals("14:30", tueRealty[0].startTime)
        assertEquals("18:15", tueRealty[0].endTime)

        // 验证底部实践课备注解析
        assertTrue(result.unscheduledCourses.any { it.name == "土地资源学实习" && it.teacher == "宋晓丽" })
        assertTrue(result.unscheduledCourses.any { it.name == "国土空间规划原理实习" && it.teacher == "曾杰" })
    }

    @Test
    fun exportAndReimportXlsxRoundTrip() {
        val slots = AppRepository.defaultPeriodSlots()
        val courses = listOf(
            CourseItem(
                id = "c1",
                name = "土地资源学",
                teacher = "宋晓丽",
                room = "(观澜湖)3-B308",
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
                name = "景观生态学",
                teacher = "朱丽蓉",
                room = "(观澜湖)2-209",
                dayOfWeek = 3,
                slotId = "3-4",
                startTime = "09:45",
                endTime = "11:25",
                weeksText = "1-4,6-8(周)",
                activeWeeks = (1..4).toSet() + (6..8).toSet()
            )
        )
        val unscheduled = listOf(
            UnscheduledCourse("u1", "J00375", "土地资源学实习", "宋晓丽", "土地资源管理2024-2班")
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
        assertEquals("土地资源学", imported.scheduledCourses[0].name)
        assertFalse(imported.scheduledCourses[0].isActiveInWeek(6))
        assertTrue(imported.scheduledCourses[0].isActiveInWeek(13))
        assertEquals("景观生态学", imported.scheduledCourses[1].name)
    }

    @Test
    fun exportDocxAndCleanTextHaveNoMarkdownSymbols() {
        val note = ClassNote(
            id = "n_test",
            courseName = "景观生态学",
            title = "第 13 周 · 斑块-廊道-基质模型",
            createdAtText = "2026-11-27 09:45",
            room = "(观澜湖)2-209",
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
        assertTrue(documentXml.contains("景观生态学"))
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
            room = "3-A101",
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
            name = "地理信息系统实验",
            teacher = "王老师",
            room = "实验楼402",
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
    <sheet name="大二下课表" sheetId="1" r:id="rId1"/>
    <sheet name="大三上新课表" sheetId="2" r:id="rId2"/>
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
      <c r="C2" t="inlineStr"><is><t>遥感技术与应用&#10;谷秀兰&#10;1-16(周)&#10;2-224</t></is></c>
    </row>
  </sheetData>
</worksheet>"""
                )
            }
        }.toByteArray()

        val slots = AppRepository.defaultPeriodSlots()
        val sheets = ExcelScheduleCodec.listExcelSheets(multiXlsx, "multi.xlsx", slots)
        assertEquals(2, sheets.size)
        assertEquals("大二下课表", sheets[0].name)
        assertEquals("大三上新课表", sheets[1].name)

        val picked = ExcelScheduleCodec.parseExcelSheetByIndex(multiXlsx, "multi.xlsx", 1, slots)
        assertEquals(1, picked.scheduledCourses.size)
        assertEquals("遥感技术与应用", picked.scheduledCourses[0].name)
        assertEquals(1, picked.scheduledCourses[0].dayOfWeek)
    }
}
