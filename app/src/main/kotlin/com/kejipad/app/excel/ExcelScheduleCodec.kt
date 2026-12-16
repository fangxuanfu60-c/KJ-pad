package com.kejipad.app.excel

import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.ExcelImportResult
import com.kejipad.app.model.ExcelSheetSummary
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.UnscheduledCourse
import com.kejipad.app.model.WeekType
import jxl.Workbook
import jxl.WorkbookSettings
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

object ExcelScheduleCodec {

    private val DAY_PATTERNS = listOf(
        0 to listOf("星期一", "周一", "Mon"),
        1 to listOf("星期二", "周二", "Tue"),
        2 to listOf("星期三", "周三", "Wed"),
        3 to listOf("星期四", "周四", "Thu"),
        4 to listOf("星期五", "周五", "Fri"),
        5 to listOf("星期六", "周六", "Sat"),
        6 to listOf("星期日", "星期天", "周日", "周天", "Sun")
    )

    fun parseExcel(
        inputStream: InputStream,
        fileName: String,
        slots: List<PeriodSlot>
    ): ExcelImportResult {
        val bytes = inputStream.readBytes()
        return parseExcelSheetByIndex(bytes, fileName, sheetIndex = 0, slots = slots)
    }

    /**
     * B4：枚举 .xls / .xlsx 文件内的所有工作表摘要（支持多 Sheet 按学期批量导入向导）。
     */
    fun listExcelSheets(
        bytes: ByteArray,
        fileName: String,
        slots: List<PeriodSlot>
    ): List<ExcelSheetSummary> {
        val isXlsx = isXlsxFormat(bytes, fileName)
        val rawSheets: List<Pair<String, List<List<String>>>> = if (isXlsx) {
            readAllXlsxSheets(bytes)
        } else {
            readAllXlsSheets(bytes)
        }
        return rawSheets.mapIndexed { idx, (name, grid) ->
            val preview = buildRawPreview(grid)
            val parsed = analyzeGrid(grid, slots, preview)
            ExcelSheetSummary(
                index = idx,
                name = name.ifBlank { "Sheet${idx + 1}" },
                rowCount = grid.size,
                courseCount = parsed.scheduledCourses.size
            )
        }
    }

    fun parseExcelSheetByIndex(
        bytes: ByteArray,
        fileName: String,
        sheetIndex: Int,
        slots: List<PeriodSlot>
    ): ExcelImportResult {
        val isXlsx = isXlsxFormat(bytes, fileName)
        val sheets = if (isXlsx) readAllXlsxSheets(bytes) else readAllXlsSheets(bytes)
        val chosen = sheets.getOrNull(sheetIndex) ?: sheets.firstOrNull()
        val grid = chosen?.second.orEmpty()
        val rawPreview = buildRawPreview(grid)
        val res = analyzeGrid(grid, slots, rawPreview)
        return if (chosen != null && res.detectedSemesterName.isNullOrBlank()) {
            res.copy(detectedSemesterName = chosen.first.takeIf { it.isNotBlank() && !it.startsWith("Sheet") })
        } else {
            res
        }
    }

    private fun isXlsxFormat(bytes: ByteArray, fileName: String): Boolean =
        fileName.lowercase(Locale.US).endsWith(".xlsx") ||
            (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())

    private fun buildRawPreview(grid: List<List<String>>): String =
        grid.take(30)
            .filter { row -> row.any { it.isNotBlank() } }
            .joinToString("\n") { row ->
                row.map { it.replace("\n", " / ").trim() }.joinToString(" | ")
            }

    private fun readAllXlsSheets(bytes: ByteArray): List<Pair<String, List<List<String>>>> {
        val wb = try {
            val ws = WorkbookSettings().apply { encoding = "GBK" }
            Workbook.getWorkbook(ByteArrayInputStream(bytes), ws)
        } catch (_: Exception) {
            Workbook.getWorkbook(ByteArrayInputStream(bytes))
        }
        return try {
            (0 until wb.numberOfSheets).map { sIdx ->
                val sheet = wb.getSheet(sIdx)
                val rows = sheet.rows.coerceAtMost(MAX_SHEET_ROWS)
                val cols = sheet.columns.coerceAtMost(MAX_SHEET_COLS)
                val matrix = MutableList(rows) { r ->
                    MutableList(cols) { c ->
                        sheet.getCell(c, r).contents?.trim().orEmpty()
                    }
                }
                for (range in sheet.mergedCells) {
                    val tl = range.topLeft
                    val br = range.bottomRight
                    val value = matrix.getOrNull(tl.row)?.getOrNull(tl.column).orEmpty()
                    if (value.isNotBlank()) {
                        val endR = minOf(br.row, rows - 1)
                        val endC = minOf(br.column, cols - 1)
                        for (r in tl.row.coerceAtLeast(0)..endR) {
                            for (c in tl.column.coerceAtLeast(0)..endC) {
                                if (r in matrix.indices && c in matrix[r].indices && matrix[r][c].isBlank()) {
                                    matrix[r][c] = value
                                }
                            }
                        }
                    }
                }
                sheet.name to matrix
            }
        } finally {
            wb.close()
        }
    }

    private const val MAX_XML_ENTRY_BYTES = 10 * 1024 * 1024
    private const val MAX_TOTAL_UNZIP_BYTES = 20 * 1024 * 1024
    private const val MAX_SHEET_ROWS = 2000
    private const val MAX_SHEET_COLS = 100

    private fun readAllXlsxSheets(bytes: ByteArray): List<Pair<String, List<List<String>>>> {
        var sharedStringsBytes: ByteArray? = null
        var workbookBytes: ByteArray? = null
        var workbookRelsBytes: ByteArray? = null
        val sheetBytesMap = linkedMapOf<String, ByteArray>()
        var totalRead = 0

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val key = entry.name.lowercase(Locale.US)
                    val isUseful = key == "xl/sharedstrings.xml" ||
                        key == "xl/workbook.xml" ||
                        key == "xl/_rels/workbook.xml.rels" ||
                        (key.startsWith("xl/worksheets/sheet") && key.endsWith(".xml"))
                    if (isUseful) {
                        val remaining = (MAX_TOTAL_UNZIP_BYTES - totalRead).coerceAtLeast(0)
                        val limit = minOf(MAX_XML_ENTRY_BYTES, remaining)
                        val content = readBoundedBytes(zis, limit)
                        totalRead += content.size
                        when (key) {
                            "xl/sharedstrings.xml" -> sharedStringsBytes = content
                            "xl/workbook.xml" -> workbookBytes = content
                            "xl/_rels/workbook.xml.rels" -> workbookRelsBytes = content
                            else -> sheetBytesMap[key] = content
                        }
                    }
                }
                entry = zis.nextEntry
            }
        }
        val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(it) } ?: emptyList()
        if (sheetBytesMap.isEmpty()) return emptyList()

        val relMap = parseWorkbookRels(workbookRelsBytes)
        val orderedMeta = parseWorkbookSheetNames(workbookBytes, relMap)
        if (orderedMeta.isNotEmpty()) {
            val mapped = orderedMeta.mapNotNull { (name, targetPath) ->
                val raw = sheetBytesMap[targetPath.lowercase(Locale.US)] ?: return@mapNotNull null
                name to parseWorksheetXml(raw, sharedStrings)
            }
            if (mapped.isNotEmpty()) return mapped
        }

        // 回退按 xl/worksheets/sheet1.xml, sheet2.xml ... 顺序输出
        return sheetBytesMap.entries
            .sortedBy { entry ->
                Regex("sheet(\\d+)\\.xml").find(entry.key)?.groupValues?.get(1)?.toIntOrNull() ?: 999
            }
            .mapIndexed { idx, (_, raw) ->
                "Sheet${idx + 1}" to parseWorksheetXml(raw, sharedStrings)
            }
    }

    private fun parseWorkbookRels(relsBytes: ByteArray?): Map<String, String> {
        if (relsBytes == null) return emptyMap()
        return runCatching {
            val doc = createSafeDocumentBuilder().parse(ByteArrayInputStream(relsBytes))
            val nodes = doc.getElementsByTagName("Relationship")
            val map = mutableMapOf<String, String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val id = el.getAttribute("Id")
                val target = el.getAttribute("Target").trimStart('/')
                if (id.isNotBlank() && target.isNotBlank()) {
                    val normalized = if (target.startsWith("xl/", ignoreCase = true)) target else "xl/$target"
                    map[id] = normalized
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun parseWorkbookSheetNames(wbBytes: ByteArray?, relMap: Map<String, String>): List<Pair<String, String>> {
        if (wbBytes == null) return emptyList()
        return runCatching {
            val doc = createSafeDocumentBuilder().parse(ByteArrayInputStream(wbBytes))
            val nodes = doc.getElementsByTagName("sheet")
            val list = mutableListOf<Pair<String, String>>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val name = el.getAttribute("name")
                val rId = el.getAttribute("r:id").ifBlank { el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id") }
                val target = relMap[rId] ?: "xl/worksheets/sheet${i + 1}.xml"
                list.add(name to target)
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                error("Excel XML 体积超过安全上限（${maxBytes / (1024 * 1024)} MB）")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun createSafeDocumentBuilder() = DocumentBuilderFactory.newInstance().apply {
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        isXIncludeAware = false
        isExpandEntityReferences = false
    }.newDocumentBuilder()

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val doc = createSafeDocumentBuilder()
            .parse(ByteArrayInputStream(xmlBytes))
        val sis = doc.getElementsByTagName("si")
        for (i in 0 until sis.length) {
            val el = sis.item(i) as? Element ?: continue
            val ts = el.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until ts.length) {
                sb.append(ts.item(j).textContent.orEmpty())
            }
            result.add(sb.toString().trim())
        }
        return result
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val cellMap = mutableMapOf<Pair<Int, Int>, String>()
        val merges = mutableListOf<String>()
        var maxRow = 0
        var maxCol = 0

        val doc = createSafeDocumentBuilder()
            .parse(ByteArrayInputStream(xmlBytes))
        val cells = doc.getElementsByTagName("c")
        for (i in 0 until cells.length) {
            val cEl = cells.item(i) as? Element ?: continue
            val ref = cEl.getAttribute("r")
            val type = cEl.getAttribute("t")
            val rc = parseCellRef(ref) ?: continue
            if (rc.first >= MAX_SHEET_ROWS || rc.second >= MAX_SHEET_COLS) continue
            val text = if (type == "inlineStr") {
                val ts = cEl.getElementsByTagName("t")
                (0 until ts.length).joinToString("") { ts.item(it).textContent.orEmpty() }.trim()
            } else {
                val vs = cEl.getElementsByTagName("v")
                val raw = if (vs.length > 0) vs.item(0).textContent.orEmpty().trim() else ""
                if (type == "s") raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty() else raw
            }
            if (text.isNotBlank()) cellMap[rc] = text
            if (rc.first > maxRow) maxRow = rc.first
            if (rc.second > maxCol) maxCol = rc.second
        }

        if (cellMap.isEmpty()) return emptyList()

        val mergeNodes = doc.getElementsByTagName("mergeCell")
        for (i in 0 until mergeNodes.length) {
            val mEl = mergeNodes.item(i) as? Element ?: continue
            val ref = mEl.getAttribute("ref")
            if (ref.isNotBlank()) merges.add(ref)
        }

        val safeRowCount = (maxRow + 1).coerceAtMost(MAX_SHEET_ROWS)
        val safeColCount = (maxCol + 1).coerceAtMost(MAX_SHEET_COLS)
        val matrix = MutableList(safeRowCount) { MutableList(safeColCount) { "" } }
        for ((rc, text) in cellMap) {
            if (rc.first in 0 until safeRowCount && rc.second in 0 until safeColCount) {
                matrix[rc.first][rc.second] = text
            }
        }
        for (ref in merges) {
            val parts = ref.split(":")
            if (parts.size == 2) {
                val tl = parseCellRef(parts[0])
                val br = parseCellRef(parts[1])
                if (tl != null && br != null) {
                    val startR = tl.first.coerceAtLeast(0)
                    val endR = minOf(br.first, safeRowCount - 1)
                    val startC = tl.second.coerceAtLeast(0)
                    val endC = minOf(br.second, safeColCount - 1)
                    if (startR <= endR && startC <= endC) {
                        val valTop = matrix.getOrNull(startR)?.getOrNull(startC).orEmpty()
                        if (valTop.isNotBlank()) {
                            for (r in startR..endR) {
                                for (c in startC..endC) {
                                    if (r in matrix.indices && c in matrix[r].indices && matrix[r][c].isBlank()) {
                                        matrix[r][c] = valTop
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return matrix
    }

    private fun parseCellRef(ref: String): Pair<Int, Int>? {
        if (ref.isBlank()) return null
        var col = 0
        var idx = 0
        while (idx < ref.length && ref[idx].isLetter()) {
            col = col * 26 + (ref[idx].uppercaseChar() - 'A' + 1)
            if (col > 1_000_000) return null
            idx++
        }
        val row = ref.substring(idx).toIntOrNull() ?: return null
        if (col <= 0 || row <= 0) return null
        return (row - 1) to (col - 1)
    }

    private fun analyzeGrid(
        grid: List<List<String>>,
        defaultSlots: List<PeriodSlot>,
        rawPreview: String
    ): ExcelImportResult {
        if (grid.isEmpty()) {
            return ExcelImportResult(emptyList(), emptyList(), rawPreview, "表格为空或未读取到有效单元格")
        }

        // 0. 探测学年学期编号（如 学年学期：2026-2027-1）
        val detectedTerm = detectSemesterTerm(grid)

        // 1. 检测是否为二维矩阵课表（某一行存在 >= 3 个星期表头）
        for (r in 0 until minOf(grid.size, 8)) {
            val dayCols = mutableMapOf<Int, Int>()
            grid[r].forEachIndexed { c, cell ->
                val day = matchDay(cell)
                if (day != null && !dayCols.containsValue(day)) {
                    dayCols[c] = day
                }
            }
            if (dayCols.size >= 3) {
                val detectedSlots = extractMatrixSlots(grid, r + 1, dayCols, defaultSlots)
                val effectiveSlots = detectedSlots.ifEmpty { defaultSlots }
                val (parsed, extraUnscheduled) = parseMatrixSchedule(grid, r + 1, dayCols, effectiveSlots)
                return ExcelImportResult(
                    scheduledCourses = parsed,
                    unscheduledCourses = extraUnscheduled,
                    rawTablePreview = rawPreview,
                    diagnosticMessage = buildString {
                        append("识别为二维矩阵课表，共提取 ${parsed.size} 门排课课程")
                        if (detectedTerm != null) append("（学期 $detectedTerm）")
                        if (extraUnscheduled.isNotEmpty()) append("、${extraUnscheduled.size} 门实践/备注课程")
                    },
                    detectedSemesterName = detectedTerm,
                    detectedSlots = effectiveSlots
                )
            }
        }

        // 2. 检测列表式表头（优先匹配明确包含"课程名称"/"课程名"，避免标题行如"无课表课程"误触发）
        var headerRowIdx = -1
        for (r in 0 until minOf(grid.size, 6)) {
            val distinctCols = grid[r].map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (distinctCols.size >= 2 && distinctCols.any { it.contains("课程名称") || it.contains("课程名") }) {
                headerRowIdx = r
                break
            }
        }
        if (headerRowIdx < 0) {
            for (r in 0 until minOf(grid.size, 6)) {
                val distinctCols = grid[r].map { it.trim() }.filter { it.isNotBlank() }.distinct()
                if (distinctCols.size >= 3 && distinctCols.any { it == "课程" || it == "课名" }) {
                    headerRowIdx = r
                    break
                }
            }
        }
        if (headerRowIdx < 0) {
            return ExcelImportResult(
                emptyList(),
                emptyList(),
                rawPreview,
                "未自动识别到标准星期/课程名称列，可使用“DeepSeek 智能解析”尝试转换",
                detectedSemesterName = detectedTerm
            )
        }

        val headers = grid[headerRowIdx].map { it.trim() }
        val colName = findCol(headers, listOf("课程名称", "课程名", "课程"))
        val colCode = findCol(headers, listOf("课程编号", "课程代码", "课号"))
        val colTeacher = findCol(headers, listOf("授课教师", "任课教师", "教师"))
        val colClass = findCol(headers, listOf("上课班级", "班级"))
        val colGroup = findCol(headers, listOf("网课群号", "群号", "备注"))
        val colDay = findCol(headers, listOf("星期", "上课星期", "周几"))
        val colSlot = findCol(headers, listOf("节次", "上课节次", "时间段"))
        val colTime = findCol(headers, listOf("上课时间", "时间"))
        val colWeeks = findCol(headers, listOf("周次", "起止周"))
        val colRoom = findCol(headers, listOf("教室", "上课地点", "地点"))
        val colAutoRecord = findCol(headers, listOf("自动录音", "自动录"))
        val colKeywords = findCol(headers, listOf("专业术语热词", "术语热词", "热词", "关键词"))

        // 若没有星期和节次列，视为“无排课时间实践课清单”（如 无课表课程.xls）
        if (colDay < 0 && colSlot < 0) {
            val unscheduled = mutableListOf<UnscheduledCourse>()
            for (r in (headerRowIdx + 1) until grid.size) {
                val row = grid[r]
                val name = row.getOrNull(colName)?.trim().orEmpty()
                if (name.isBlank()) continue
                unscheduled.add(
                    UnscheduledCourse(
                        id = "u_${UUID.randomUUID().toString().take(8)}",
                        code = row.getOrNull(colCode)?.trim().orEmpty(),
                        name = name,
                        teacher = row.getOrNull(colTeacher)?.trim().orEmpty(),
                        className = row.getOrNull(colClass)?.trim().orEmpty(),
                        groupInfo = row.getOrNull(colGroup)?.trim().orEmpty()
                    )
                )
            }
            return ExcelImportResult(
                scheduledCourses = emptyList(),
                unscheduledCourses = unscheduled,
                rawTablePreview = rawPreview,
                diagnosticMessage = "识别为无固定排课时间的实践课程清单，共提取 ${unscheduled.size} 门课程",
                detectedSemesterName = detectedTerm
            )
        }

        // 列表式正式课表（含我们自己导出的标准 .xlsx）
        val scheduled = mutableListOf<CourseItem>()
        val extraUnscheduled = mutableListOf<UnscheduledCourse>()
        val colorMap = mutableMapOf<String, Int>()
        for (r in (headerRowIdx + 1) until grid.size) {
            val row = grid[r]
            val name = row.getOrNull(colName)?.trim().orEmpty()
            if (name.isBlank() || name.startsWith("---")) continue
            val dayStr = row.getOrNull(colDay).orEmpty()
            val day = matchDay(dayStr)
            if (day == null) {
                if (dayStr.contains("无固定")) {
                    extraUnscheduled.add(
                        UnscheduledCourse(
                            id = "u_${UUID.randomUUID().toString().take(8)}",
                            code = row.getOrNull(colSlot)?.trim().orEmpty(),
                            name = name,
                            teacher = row.getOrNull(colTeacher)?.trim().orEmpty(),
                            className = row.getOrNull(colTime)?.trim().orEmpty(),
                            groupInfo = row.getOrNull(colWeeks)?.trim().orEmpty()
                        )
                    )
                }
                continue
            }
            val slotText = row.getOrNull(colSlot).orEmpty()
            val slotNums = Regex("\\d+").findAll(slotText).mapNotNull { it.value.toIntOrNull() }.toList()
            val maxNode = maxOf(15, defaultSlots.size)
            val startNode = slotNums.firstOrNull()?.coerceIn(1, maxNode) ?: 1
            val step = when {
                slotNums.size >= 2 -> (slotNums.last() - slotNums.first() + 1).coerceIn(1, maxNode)
                slotNums.size == 1 -> 1
                else -> 2
            }
            val startTimeDefault = resolveSlotTime(startNode, defaultSlots, isEnd = false)
            val endTimeDefault = resolveSlotTime(startNode + step - 1, defaultSlots, isEnd = true)
            val timeRaw = row.getOrNull(colTime).orEmpty()
            val timeMatch = Regex("(\\d{2}:\\d{2})\\s*[-~]\\s*(\\d{2}:\\d{2})").find(timeRaw)
            val startTime = timeMatch?.groupValues?.get(1) ?: startTimeDefault
            val endTime = timeMatch?.groupValues?.get(2) ?: endTimeDefault
            val weeksRaw = row.getOrNull(colWeeks).orEmpty().ifBlank { "1-16周" }
            val activeWeeks = parseActiveWeeks(weeksRaw)
            val (sw, ew, wt) = parseWeeksRange(weeksRaw)
            val colorIdx = colorMap.getOrPut(name) { colorMap.size % 8 }
            val autoRaw = if (colAutoRecord >= 0) row.getOrNull(colAutoRecord)?.trim().orEmpty() else ""
            val autoRecord = if (autoRaw.isBlank()) {
                true
            } else {
                !(autoRaw.contains("关") || autoRaw.equals("false", ignoreCase = true) ||
                    autoRaw.contains("否") || autoRaw.contains("手动"))
            }
            val keywords = if (colKeywords >= 0) row.getOrNull(colKeywords)?.trim().orEmpty() else ""

            scheduled.add(
                CourseItem(
                    id = "c_${UUID.randomUUID().toString().take(8)}",
                    name = name,
                    teacher = row.getOrNull(colTeacher)?.trim().orEmpty().ifBlank { "待补充" },
                    room = row.getOrNull(colRoom)?.trim().orEmpty().ifBlank { "待定教室" },
                    dayOfWeek = day,
                    slotId = startNode.toString(),
                    startNode = startNode,
                    step = step,
                    startTime = startTime,
                    endTime = endTime,
                    weeksText = weeksRaw,
                    startWeek = sw,
                    endWeek = ew,
                    weekType = wt,
                    activeWeeks = activeWeeks,
                    colorIndex = colorIdx,
                    autoRecord = autoRecord,
                    keywords = keywords
                )
            )
        }
        return ExcelImportResult(
            scheduledCourses = scheduled,
            unscheduledCourses = extraUnscheduled,
            rawTablePreview = rawPreview,
            diagnosticMessage = "识别为列表式课表，共提取 ${scheduled.size} 门定时课程",
            detectedSemesterName = detectedTerm
        )
    }

    private fun detectSemesterTerm(grid: List<List<String>>): String? {
        for (r in 0 until minOf(grid.size, 4)) {
            val line = grid[r].joinToString(" ")
            val m = Regex("学年学期[：:]\\s*([0-9\\-]+)").find(line)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    private fun extractMatrixSlots(
        grid: List<List<String>>,
        startRow: Int,
        dayCols: Map<Int, Int>,
        fallbackSlots: List<PeriodSlot>
    ): List<PeriodSlot> {
        val nodeMap = linkedMapOf<Int, PeriodSlot>()
        for (r in startRow until grid.size) {
            val row = grid[r]
            val col0 = row.getOrNull(0)?.trim().orEmpty()
            if (col0.isBlank()) continue
            val timeMatch = Regex("(\\d{2}:\\d{2})\\s*[-~]\\s*(\\d{2}:\\d{2})").find(col0) ?: continue
            val startTime = timeMatch.groupValues[1]
            val endTime = timeMatch.groupValues[2]
            val hasCoursesInRow = dayCols.keys.any { c -> row.getOrNull(c)?.isNotBlank() == true }
            if (col0.contains("中午") && !hasCoursesInRow) continue

            val nums = Regex("\\d+").findAll(col0.substringBefore(startTime))
                .mapNotNull { it.value.toIntOrNull() }
                .filter { it in 1..15 }
                .distinct()
                .sorted()
                .toList()
            if (nums.isEmpty()) continue
            val expanded = expandBlockIntoNodes(nums, startTime, endTime)
            expanded.forEach { (nodeIdx, slot) ->
                nodeMap.putIfAbsent(nodeIdx, slot)
            }
        }
        return if (nodeMap.isNotEmpty()) {
            nodeMap.entries.sortedBy { it.key }.map { it.value }
        } else {
            fallbackSlots
        }
    }

    private fun expandBlockIntoNodes(nums: List<Int>, startTime: String, endTime: String): List<Pair<Int, PeriodSlot>> {
        val startMin = toMinutes(startTime)
        val endMin = toMinutes(endTime)
        val count = nums.size
        if (count == 1 || endMin <= startMin) {
            val n = nums.first()
            return listOf(n to PeriodSlot(n.toString(), "第 $n 节", startTime, endTime))
        }
        val gap = 10
        val totalSpan = endMin - startMin
        val eachDur = ((totalSpan - (count - 1) * gap) / count).coerceAtLeast(30)
        return nums.mapIndexed { idx, nodeNum ->
            val s = startMin + idx * (eachDur + gap)
            val e = if (idx == count - 1) endMin else s + eachDur
            nodeNum to PeriodSlot(nodeNum.toString(), "第 $nodeNum 节", fromMinutes(s), fromMinutes(e))
        }
    }

    private fun toMinutes(hhmm: String): Int {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    private fun resolveSlotTime(node: Int, slots: List<PeriodSlot>, isEnd: Boolean): String {
        slots.find { it.id == node.toString() }?.let { return if (isEnd) it.endTime else it.startTime }
        val lastSlot = slots.lastOrNull()
        val lastNode = lastSlot?.id?.toIntOrNull() ?: slots.size
        if (lastSlot != null && node > lastNode) {
            val diff = node - lastNode
            val baseEndMin = toMinutes(lastSlot.endTime)
            val startMin = baseEndMin + (diff - 1) * 55 + 10
            val endMin = startMin + 45
            return fromMinutes(if (isEnd) endMin else startMin)
        }
        return if (isEnd) (lastSlot?.endTime ?: "09:20") else (slots.firstOrNull()?.startTime ?: "07:40")
    }

    private fun fromMinutes(total: Int): String =
        String.format(Locale.US, "%02d:%02d", (total / 60).coerceIn(0, 23), (total % 60).coerceIn(0, 59))

    internal fun parseMatrixSchedule(
        grid: List<List<String>>,
        startRow: Int,
        dayCols: Map<Int, Int>,
        slots: List<PeriodSlot>
    ): Pair<List<CourseItem>, List<UnscheduledCourse>> {
        val result = mutableListOf<CourseItem>()
        val extraUnscheduled = mutableListOf<UnscheduledCourse>()
        val seenKeys = mutableSetOf<String>()
        val colorMap = mutableMapOf<String, Int>()
        val scheduledNames = mutableSetOf<String>()

        for (r in startRow until grid.size) {
            val row = grid[r]
            val col0 = row.getOrNull(0)?.trim().orEmpty()
            val timeMatch = Regex("(\\d{2}:\\d{2})\\s*[-~]\\s*(\\d{2}:\\d{2})").find(col0)
            val noonLabel = "中午" in col0 || "午休" in col0
            val explicitNums = if (timeMatch != null) {
                val beforeTime = col0.substringBefore(timeMatch.value)
                Regex("\\d+").findAll(beforeTime).mapNotNull { it.value.toIntOrNull() }.filter { it in 1..15 }.toList()
            } else emptyList()
            val noonStart = timeMatch?.groupValues?.get(1)?.let { com.kejipad.app.model.parseScheduleClock(it) }
            val noonEnd = timeMatch?.groupValues?.get(2)?.let { com.kejipad.app.model.parseScheduleClock(it) }
            val exactNoon = noonLabel && noonStart != null && noonEnd != null && noonEnd > noonStart
            val rowNums = explicitNums.ifEmpty {
                // Numeric position is display-only. The visible/source clock always wins for a timed noon row.
                if (!exactNoon) emptyList() else listOfNotNull(
                    (slots.firstOrNull { com.kejipad.app.model.parseScheduleClock(it.startTime)?.let { t -> t >= checkNotNull(noonStart) } == true }
                        ?: slots.lastOrNull())?.id?.toIntOrNull()
                )
            }

            if (noonLabel && (!exactNoon || rowNums.isEmpty())) {
                // The row contains no reliable interval; preserve class names for confirmation, not an invented alarm.
                for (colIdx in dayCols.keys) {
                    val cell = row.getOrNull(colIdx).orEmpty()
                    for (block in cell.split(Regex("\\r?\\n\\s*\\r?\\n"))) {
                        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        val name = lines.firstOrNull() ?: continue
                        extraUnscheduled.add(UnscheduledCourse(
                            id = "u_${UUID.randomUUID().toString().take(8)}", code = "", name = name,
                            teacher = lines.getOrNull(1).orEmpty(), className = "原表中午，待确认时间", groupInfo = col0
                        ))
                    }
                }
                continue
            }
            if (rowNums.isEmpty()) {
                val rowText = row.filter { it.isNotBlank() }.joinToString(" ")
                if (rowText.contains(";") && rowText.contains("周")) {
                    rowText.trimStart('：', ':', ' ').split(';').forEach { part ->
                        val clean = part.trim()
                        if (clean.isNotBlank()) {
                            val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
                            if (tokens.size >= 2) {
                                val cName = tokens[0]
                                if (!scheduledNames.contains(cName)) {
                                    extraUnscheduled.add(
                                        UnscheduledCourse(
                                            id = "u_${UUID.randomUUID().toString().take(8)}",
                                            code = tokens.getOrNull(2).orEmpty(),
                                            name = cName,
                                            teacher = tokens.getOrNull(1).orEmpty(),
                                            className = "实践/选修",
                                            groupInfo = tokens.drop(2).joinToString(" ")
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                continue
            }

            for ((colIdx, day) in dayCols) {
                val cellText = row.getOrNull(colIdx)?.trim().orEmpty()
                if (cellText.isBlank()) continue

                val blocks = cellText.split(Regex("\\r?\\n\\s*\\r?\\n"))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }

                for (block in blocks) {
                    val lines = block.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotBlank() }
                    if (lines.isEmpty()) continue

                    val courseName = lines[0].replace(Regex("[\\[【].*?[\\]】]"), "").trim()
                    if (courseName.isBlank()) continue

                    val weekSectionLine = lines.firstOrNull { it.contains("周") || it.contains("节") } ?: ""
                    val weeksText = weekSectionLine.substringBefore("[").trim().ifBlank { "1-16周" }
                    val sectionPart = Regex("\\[(.*?)]").find(weekSectionLine)?.groupValues?.get(1).orEmpty()

                    val secNums = Regex("\\d+").findAll(sectionPart).mapNotNull { it.value.toIntOrNull() }.toList()
                        .ifEmpty { rowNums }
                    val startNode = secNums.first().coerceIn(1, 15)
                    val endNode = secNums.last().coerceIn(startNode, 15)
                    val step = (endNode - startNode + 1).coerceAtLeast(1)

                    val dedupeKey = "$day|$courseName|$weeksText|$startNode|$sectionPart"
                    if (!seenKeys.add(dedupeKey)) continue

                    val activeWeeks = parseActiveWeeks(weeksText)
                    val (sw, ew, wt) = parseWeeksRange(weeksText)

                    val startTime = if (exactNoon) checkNotNull(timeMatch).groupValues[1]
                        else resolveSlotTime(startNode, slots, isEnd = false)
                    val endTime = if (exactNoon) checkNotNull(timeMatch).groupValues[2]
                        else resolveSlotTime(endNode, slots, isEnd = true)

                    val teacherLine = lines.getOrNull(1)?.takeIf { it != weekSectionLine } ?: "授课教师"
                    val roomLine = lines.lastOrNull { l -> l != lines[0] && l != teacherLine && l != weekSectionLine }
                        ?: lines.getOrNull(3) ?: "教室"

                    val colorIdx = colorMap.getOrPut(courseName) { colorMap.size % 8 }
                    scheduledNames.add(courseName)

                    result.add(
                        CourseItem(
                            id = "c_${UUID.randomUUID().toString().take(8)}",
                            name = courseName,
                            teacher = teacherLine,
                            room = roomLine,
                            dayOfWeek = day,
                            slotId = startNode.toString(),
                            startNode = startNode,
                            step = step,
                            startTime = startTime,
                            endTime = endTime,
                            weeksText = weeksText,
                            startWeek = sw,
                            endWeek = ew,
                            weekType = wt,
                            activeWeeks = activeWeeks,
                            spanSlots = step,
                            colorIndex = colorIdx,
                            autoRecord = !exactNoon
                        )
                    )
                }
            }
        }
        return result to extraUnscheduled.distinctBy { it.name }
    }

    private fun matchSlotFromHeaderCell(col0: String, slots: List<PeriodSlot>): PeriodSlot? {
        if (col0.isBlank()) return null
        val timeMatch = Regex("(\\d{2}:\\d{2})\\s*[-~]\\s*(\\d{2}:\\d{2})").find(col0)
        if (timeMatch != null) {
            val st = timeMatch.groupValues[1]
            slots.firstOrNull { it.startTime == st }?.let { return it }
        }
        return matchSlot(col0.lineSequence().firstOrNull().orEmpty(), slots)
    }

    private fun matchSlotBySectionNum(sec: Int, slots: List<PeriodSlot>): PeriodSlot? {
        // 先检查每个 slot.id 如 "1-2" 或 "9-11" 的数值范围
        for (slot in slots) {
            val bounds = Regex("\\d+").findAll(slot.id).mapNotNull { it.value.toIntOrNull() }.toList()
            if (bounds.size >= 2 && sec in bounds.first()..bounds.last()) {
                return slot
            }
        }
        return matchSlot(sec.toString(), slots)
    }

    fun parseActiveWeeks(text: String): Set<Int> {
        val clean = text.substringBefore("[").replace("(周)", "").replace("周", "").trim()
        val parts = clean.split(',', '，', '、').map { it.trim() }.filter { it.isNotBlank() }
        if (parts.isEmpty()) return emptySet()

        val partFlags = parts.map { p ->
            when {
                p.contains("单") -> WeekType.ODD
                p.contains("双") -> WeekType.EVEN
                else -> null
            }
        }
        val hasConflict = partFlags.filterNotNull().distinct().size > 1
        // 仅当整串仅在末尾分段带单一全局标记（前面分段均未自带单/双）时，才作为整串尾标应用到未标分段
        val onlyTrailingGlobalMarker = !hasConflict &&
            partFlags.lastOrNull() != null &&
            partFlags.dropLast(1).all { it == null }
        val fallbackGlobalWt = if (onlyTrailingGlobalMarker) partFlags.last()!! else WeekType.ALL

        val set = linkedSetOf<Int>()
        parts.forEachIndexed { idx, p ->
            val partWt = partFlags[idx] ?: fallbackGlobalWt
            val rangeMatch = Regex("(\\d+)\\s*[-~至]\\s*(\\d+)").find(p)
            if (rangeMatch != null) {
                val a = rangeMatch.groupValues[1].toIntOrNull() ?: return@forEachIndexed
                val b = rangeMatch.groupValues[2].toIntOrNull() ?: return@forEachIndexed
                if (a > b || b < 1 || a > 30) return@forEachIndexed
                val start = maxOf(a, 1)
                val end = minOf(b, 30)
                for (w in start..end) {
                    val ok = when (partWt) {
                        WeekType.ALL -> true
                        WeekType.ODD -> w % 2 == 1
                        WeekType.EVEN -> w % 2 == 0
                    }
                    if (ok) set.add(w)
                }
            } else {
                Regex("\\d+").find(p)?.value?.toIntOrNull()?.let { w ->
                    val ok = when (partWt) {
                        WeekType.ALL -> true
                        WeekType.ODD -> w % 2 == 1
                        WeekType.EVEN -> w % 2 == 0
                    }
                    if (w in 1..30 && ok) set.add(w)
                }
            }
        }
        return set
    }

    private fun findCol(headers: List<String>, candidates: List<String>): Int {
        for (cand in candidates) {
            val idx = headers.indexOfFirst { it.contains(cand, ignoreCase = true) }
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun matchDay(text: String): Int? {
        val clean = text.trim()
        if (clean.isBlank()) return null
        for ((dayIdx, keys) in DAY_PATTERNS) {
            if (keys.any { clean.contains(it, ignoreCase = true) }) return dayIdx
        }
        return null
    }

    private fun matchSlot(text: String, slots: List<PeriodSlot>): PeriodSlot? {
        val nums = Regex("\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
        if (nums.isEmpty()) {
            return slots.firstOrNull { text.contains(it.id) || text.contains(it.label) }
        }
        val firstNum = nums.first()
        for (slot in slots) {
            val bounds = Regex("\\d+").findAll(slot.id).mapNotNull { it.value.toIntOrNull() }.toList()
            if (bounds.size >= 2 && firstNum in bounds.first()..bounds.last()) {
                return slot
            }
        }
        return when {
            firstNum in 1..2 -> slots.getOrNull(0)
            firstNum in 3..4 -> slots.getOrNull(1)
            firstNum in 5..6 -> slots.getOrNull(2)
            firstNum in 7..8 -> slots.getOrNull(3)
            firstNum >= 9 -> slots.getOrNull(4) ?: slots.lastOrNull()
            else -> slots.firstOrNull()
        }
    }

    fun parseWeeksRange(text: String): Triple<Int, Int, WeekType> {
        val wt = when {
            text.contains("单") -> WeekType.ODD
            text.contains("双") -> WeekType.EVEN
            else -> WeekType.ALL
        }
        val active = parseActiveWeeks(text)
        if (active.isNotEmpty()) {
            return Triple(active.min(), active.max(), wt)
        }
        val nums = Regex("\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
        val sw = nums.firstOrNull()?.coerceIn(1, 30) ?: 1
        val ew = nums.getOrNull(1)?.coerceIn(sw, 30) ?: 16
        return Triple(sw, ew, wt)
    }

    fun exportCoursesToXlsx(
        outputStream: OutputStream,
        courses: List<CourseItem>,
        unscheduled: List<UnscheduledCourse>
    ) {
        val dayNames = listOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
        val rows = mutableListOf<List<String>>()
        rows.add(listOf("课程名称", "授课教师", "星期", "节次", "上课时间", "周次", "教室", "自动录音", "专业术语热词"))
        for (c in courses) {
            val endNode = (c.startNode + c.step - 1).coerceAtLeast(c.startNode)
            val secLabel = if (endNode > c.startNode) "${c.startNode}-$endNode" else "${c.startNode}"
            rows.add(
                listOf(
                    c.name,
                    c.teacher,
                    dayNames.getOrElse(c.dayOfWeek) { "星期一" },
                    secLabel,
                    "${c.startTime}-${c.endTime}",
                    c.weeksText,
                    c.room,
                    if (c.autoRecord) "开启" else "关闭",
                    c.keywords
                )
            )
        }
        if (unscheduled.isNotEmpty()) {
            rows.add(listOf("--- 以下为无固定排课时间实践课程 ---", "", "", "", "", "", "", "", ""))
            for (u in unscheduled) {
                rows.add(listOf(u.name, u.teacher, "无固定时间", u.code, u.className, u.groupInfo, "实践课", "手动", ""))
            }
        }

        val sheetXml = buildSheetXml(rows)
        ZipOutputStream(outputStream).use { zos ->
            writeZipEntry(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""
            )
            writeZipEntry(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zos,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="个人课表" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
            )
            writeZipEntry(
                zos,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""
            )
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    private fun buildSheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            row.forEachIndexed { cIdx, cellVal ->
                val ref = "${colLetter(cIdx)}$rNum"
                sb.append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(cellVal)}</t></is></c>""")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            val validXml10 = cp == 0x9 || cp == 0xA || cp == 0xD ||
                (cp in 0x20..0xD7FF) ||
                (cp in 0xE000..0xFFFD) ||
                (cp in 0x10000..0x10FFFF)
            if (!validXml10) continue
            when (cp) {
                '&'.code -> sb.append("&amp;")
                '<'.code -> sb.append("&lt;")
                '>'.code -> sb.append("&gt;")
                '"'.code -> sb.append("&quot;")
                '\''.code -> sb.append("&apos;")
                else -> sb.appendCodePoint(cp)
            }
        }
        return sb.toString()
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }
}
