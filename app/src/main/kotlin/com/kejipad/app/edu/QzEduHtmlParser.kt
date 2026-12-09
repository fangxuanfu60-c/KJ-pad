package com.kejipad.app.edu

import com.kejipad.app.excel.ExcelScheduleCodec
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.ExcelImportResult
import com.kejipad.app.model.PeriodSlot
import com.kejipad.app.model.UnscheduledCourse
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.Locale
import java.util.UUID

object QzEduHtmlParser {

    /**
     * 根据当前任意强智教务 URL（兼容校内直连及 WebVPN 代理前缀）推导轻量级学期理论课表直达 URL。
     */
    fun deriveJsxsdTimetableUrl(currentUrl: String?): String? {
        val u = currentUrl?.trim().orEmpty()
        if (u.isBlank()) return null
        val lower = u.lowercase()
        val idx = lower.indexOf("/jsxsd/")
        if (idx >= 0) {
            return u.substring(0, idx) + "/jsxsd/xskb/xskb_list.do"
        }
        if (lower.endsWith("/jsxsd")) {
            return "$u/xskb/xskb_list.do"
        }
        if (lower.contains("jxgl.hainanu.edu.cn")) {
            return "https://jxgl.hainanu.edu.cn/jsxsd/xskb/xskb_list.do"
        }
        return null
    }

    /**
     * 判断当前 URL 是否已经通过登录并进入强智学生主框架页（如 xsMainV.htmlx）。
     */
    fun isPostLoginFrameworkUrl(currentUrl: String?): Boolean {
        val lower = currentUrl?.lowercase().orEmpty()
        if (lower.contains("xskb_list.do")) return false
        return lower.contains("/jsxsd/framework/xsmain") ||
            lower.contains("/jsxsd/framework/main")
    }

    /**
     * 修正后的 DOM 抽取脚本：
     * 1. 彻底摒弃对 display:none 游离节点调用 innerText，改为 <br>->\n + textContent，100% 读取隐藏的 div.kbcontent。
     * 2. 自动抽取 <select id="xnxq01id"> 中所有可选学年学期。
     * 3. 递归遍历所有同源 iframe，并兼容 .kbcontent / .kbcontent1 以及周次/节次拆分的 <font> 标签。
     */
    val EXTRACT_JS = """
        (function() {
          function collectDocs(win) {
            var docs = [];
            try { if (win.document) docs.push(win.document); } catch (e) {}
            try {
              for (var i = 0; i < win.frames.length; i++) {
                docs = docs.concat(collectDocs(win.frames[i]));
              }
            } catch (e) {}
            return docs;
          }

          function htmlToLines(doc, html) {
            var tmp = doc.createElement('div');
            tmp.innerHTML = (html || '')
              .replace(/<br\s*\/?>/gi, '\n')
              .replace(/<\/(div|p|li|tr)>/gi, '\n');
            return (tmp.textContent || '')
              .replace(/\u00a0/g, ' ')
              .split(/\r?\n/)
              .map(function(s) { return s.trim(); })
              .filter(Boolean);
          }

          function matchDayFromHeader(txt) {
            var map = [
              ['星期一',0],['周一',0],['Mon',0],
              ['星期二',1],['周二',1],['Tue',1],
              ['星期三',2],['周三',2],['Wed',2],
              ['星期四',3],['周四',3],['Thu',3],
              ['星期五',4],['周五',4],['Fri',4],
              ['星期六',5],['周六',5],['Sat',5],
              ['星期日',6],['星期天',6],['周日',6],['周天',6],['Sun',6]
            ];
            for (var i = 0; i < map.length; i++) {
              if (txt.indexOf(map[i][0]) >= 0) return map[i][1];
            }
            return -1;
          }

          var docs = collectDocs(window);
          var items = [];
          var unscheduled = [];
          var term = '';
          var availableTerms = [];
          var slotsMeta = [];

          for (var d = 0; d < docs.length; d++) {
            var doc = docs[d];
            var selectEl = doc.querySelector('#xnxq01id, select[name="xnxq01id"]');
            if (selectEl && selectEl.options) {
              for (var oi = 0; oi < selectEl.options.length; oi++) {
                var opt = selectEl.options[oi];
                var v = (opt.value || '').trim();
                if (v && availableTerms.indexOf(v) < 0) availableTerms.push(v);
                if (opt.selected && v && !term) term = v;
              }
            }

            var bodyTxt = (doc.body && doc.body.textContent) ? doc.body.textContent : '';
            if (!term) {
              var tm = bodyTxt.match(/学年学期[：:\s]*([0-9]{4}-[0-9]{4}-[12])/);
              if (tm) term = tm[1];
            }

            var kbCells = doc.querySelectorAll('.kbcontent');
            if (kbCells.length === 0) {
              kbCells = doc.querySelectorAll('.kbcontent1');
            }
            if (kbCells.length > 0) {
              var table = kbCells[0].closest('table');
              var dayColMap = {};
              if (table) {
                var headerRows = table.querySelectorAll('tr');
                for (var hr = 0; hr < Math.min(headerRows.length, 4); hr++) {
                  var ths = headerRows[hr].children;
                  for (var hc = 0; hc < ths.length; hc++) {
                    var dy = matchDayFromHeader(ths[hc].textContent || '');
                    if (dy >= 0) dayColMap[hc] = dy;
                  }
                }
              }

              kbCells.forEach(function(cell) {
                var td = cell.closest('td');
                var tr = td ? td.parentElement : null;
                var colIdx = td ? td.cellIndex : -1;
                var day = (dayColMap[colIdx] !== undefined) ? dayColMap[colIdx] : (colIdx - 1);
                if (day < 0 || day > 6) return;

                var rowHeader = (tr && tr.children.length > 0)
                  ? htmlToLines(doc, tr.children[0].innerHTML).join('\n')
                  : '';
                if (rowHeader) slotsMeta.push(rowHeader);

                var htmlParts = (cell.innerHTML || '').split(/----+/i);
                htmlParts.forEach(function(part) {
                  var plainLines = htmlToLines(doc, part);
                  if (plainLines.length === 0) return;

                  var tmp = doc.createElement('div');
                  tmp.innerHTML = part;
                  var teacherEl = tmp.querySelector('font[title*="老师"], font[title*="教师"]');
                  var weekEl = tmp.querySelector('font[title*="周次"], font[title*="周数"]');
                  var secEl = tmp.querySelector('font[title="节次"]');
                  var roomEl = tmp.querySelector('font[title*="教室"], font[title*="地点"]');

                  var teacher = teacherEl ? (teacherEl.textContent || '').trim() : '';
                  var weekRaw = weekEl ? (weekEl.textContent || '').trim() : '';
                  var secExtra = secEl ? (secEl.textContent || '').trim() : '';
                  if (secExtra && weekRaw.indexOf('[') < 0) {
                    weekRaw = weekRaw + (secExtra.indexOf('[') === 0 ? secExtra : '[' + secExtra + ']');
                  }
                  var room = roomEl ? (roomEl.textContent || '').trim() : '';

                  tmp.querySelectorAll('font').forEach(function(f) { f.remove(); });
                  var nameLines = htmlToLines(doc, tmp.innerHTML);
                  var name = nameLines.length > 0 ? nameLines[0] : plainLines[0];

                  if (name && name !== '&nbsp;') {
                    items.push({
                      day: day,
                      name: name,
                      teacher: teacher,
                      weekRaw: weekRaw,
                      room: room,
                      rowHeader: rowHeader,
                      rawPlain: plainLines.join('\n')
                    });
                  }
                });
              });

              var bzMatch = bodyTxt.match(/(?:备注|说明|附)[:：]\s*([^\n]*周[^\n]*)|：([^；;\n]*周[^\n]*[;；].*)/);
              var bzContent = bzMatch ? (bzMatch[1] || bzMatch[2] || '') : '';
              if (bzContent) {
                bzContent.split(/[;；]/).forEach(function(seg) {
                  var s = seg.trim();
                  if (s) unscheduled.push(s);
                });
              }
            }
          }

          return JSON.stringify({
            term: term,
            availableTerms: availableTerms,
            slotsMeta: slotsMeta,
            items: items,
            unscheduled: unscheduled
          });
        })();
    """.trimIndent()

    /**
     * 使用当前 WebView 的登录态 Cookie 直接在后台请求强智 /jsxsd/xskb/xskb_list.do，
     * 无需等待笨重的 xsMainV.htmlx 框架加载，1~2 秒内即可拉回完整 HTML 课表。
     */
    fun fetchTimetableHtmlWithCookies(
        timetableUrl: String,
        cookieHeader: String,
        userAgent: String,
        targetTerm: String? = null,
        trustedHosts: Set<String> = emptySet()
    ): Result<String> = runCatching {
        val client = EduTlsTrustManager.buildScopedClient(trustedHosts, timetableUrl)
        val reqBuilder = Request.Builder()
            .url(timetableUrl)
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9")
        if (cookieHeader.isNotBlank()) {
            reqBuilder.header("Cookie", cookieHeader)
        }
        val req = if (!targetTerm.isNullOrBlank()) {
            val form = FormBody.Builder()
                .add("xnxq01id", targetTerm)
                .add("sfFD", "1")
                .build()
            reqBuilder.post(form).build()
        } else {
            reqBuilder.get().build()
        }
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val finalUrl = resp.request.url.toString()
            if (!resp.isSuccessful) {
                error("教务课表接口返回 HTTP ${resp.code}")
            }
            if (body.isBlank()) {
                error("教务课表接口返回空内容")
            }
            if (isLoginOrAuthPage(body, finalUrl)) {
                error("教务登录态已失效（已跳转至统一认证/WebVPN 登录页），请在浏览器重新登录后再抓取")
            }
            body
        }
    }

    internal fun isLoginOrAuthPage(html: String, finalUrl: String = ""): Boolean {
        if (html.contains("kbcontent", ignoreCase = true)) return false
        val lowerUrl = finalUrl.lowercase(Locale.US)
        val urlLooksLikeLogin = lowerUrl.contains("authserver") ||
            lowerUrl.contains("cas/login") ||
            lowerUrl.contains("logintoxk") ||
            (lowerUrl.contains("webvpn") && lowerUrl.contains("login"))
        if (urlLooksLikeLogin) return true

        val lowerHtml = html.lowercase(Locale.US)
        return lowerHtml.contains("logintoxk") ||
            lowerHtml.contains("id=\"useraccount\"") ||
            lowerHtml.contains("name=\"useraccount\"") ||
            lowerHtml.contains("casloginform") ||
            lowerHtml.contains("authserver") ||
            lowerHtml.contains("id=\"pwdlogindiv\"") ||
            (lowerHtml.contains("webvpn") && lowerHtml.contains("type=\"password\""))
    }

    /**
     * B4：基于 Jsoup DOM 树精准解析强智 xskb_list.do HTML（彻底支持嵌套 <div> 与跨行 rowspan 表格）。
     */
    fun parseRawHtml(
        html: String,
        defaultNodeSlots: List<PeriodSlot>
    ): ExcelImportResult {
        if (html.isBlank()) {
            return ExcelImportResult(
                emptyList(), emptyList(), "",
                "网页内容为空，请确认网络连接正常"
            )
        }

        // 检测是否被重定向回了强智/CAS/WebVPN 登录页
        if (isLoginOrAuthPage(html)) {
            return ExcelImportResult(
                emptyList(), emptyList(), html.take(200),
                "当前尚未登录教务系统（或登录态已过期跳转统一认证），请先完成账号登录"
            )
        }

        val doc = Jsoup.parse(html)

        // 1. 解析可选学年学期列表与当前选中学期
        val availableTerms = mutableListOf<String>()
        var detectedTerm: String? = null
        val selectEl = doc.selectFirst("#xnxq01id, select[name=xnxq01id]")
        if (selectEl != null) {
            selectEl.select("option").forEach { opt ->
                val termVal = opt.attr("value").trim()
                if (termVal.isNotBlank()) {
                    if (!availableTerms.contains(termVal)) availableTerms.add(termVal)
                    if (opt.hasAttr("selected") && detectedTerm == null) {
                        detectedTerm = termVal
                    }
                }
            }
        }
        val bodyText = doc.body().text()
        if (detectedTerm == null) {
            detectedTerm = Regex("学年学期[：:\\s]*([0-9]{4}-[0-9]{4}-[12])").find(bodyText)?.groupValues?.get(1)
        }

        // 2. 优先从包含 .kbcontent / .kbcontent1 的课表 <table> 中提取，结合 rowspan 追踪精准映射星期列
        val dayColMap = mutableMapOf<Int, Int>()
        val slotsMeta = mutableListOf<String>()
        val rawItems = mutableListOf<RawCourseItem>()

        val targetTables = doc.select("table").filter {
            it.select(".kbcontent, .kbcontent1").isNotEmpty()
        }.ifEmpty { doc.select("table") }

        for (table in targetTables) {
            val occupiedRowspans = mutableMapOf<Int, Int>()
            val rows = table.select("> tbody > tr, > tr").ifEmpty { table.select("tr") }
            for (tr in rows) {
                val cellEls = tr.select("> th, > td")
                if (cellEls.isEmpty()) continue

                val positionedCells = mutableListOf<Pair<Int, Element>>()
                var cursorCol = 0
                for (cell in cellEls) {
                    while ((occupiedRowspans[cursorCol] ?: 0) > 0) {
                        cursorCol++
                    }
                    positionedCells.add(cursorCol to cell)
                    val colspan = cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val rowspan = cell.attr("rowspan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                    if (rowspan > 1) {
                        for (c in cursorCol until cursorCol + colspan) {
                            occupiedRowspans[c] = rowspan
                        }
                    }
                    cursorCol += colspan
                }
                // 本行结束，所有 rowspan 计数减 1
                occupiedRowspans.keys.toList().forEach { k ->
                    val rem = (occupiedRowspans[k] ?: 0) - 1
                    if (rem <= 0) occupiedRowspans.remove(k) else occupiedRowspans[k] = rem
                }

                // 识别星期表头行
                val tempHeaderMap = mutableMapOf<Int, Int>()
                positionedCells.forEach { (colIdx, cellEl) ->
                    val day = matchDayFromHeader(elementToLines(cellEl).joinToString(" "))
                    if (day >= 0 && !tempHeaderMap.containsValue(day)) {
                        tempHeaderMap[colIdx] = day
                    }
                }
                if (tempHeaderMap.size >= 5) {
                    dayColMap.clear()
                    dayColMap.putAll(tempHeaderMap)
                    continue
                }

                if (tr.select(".kbcontent, .kbcontent1").isEmpty()) continue

                val rowHeader = elementToLines(cellEls.first()!!).joinToString("\n")
                if (rowHeader.isNotBlank()) slotsMeta.add(rowHeader)

                positionedCells.forEach { (colIdx, cellEl) ->
                    if (colIdx == 0) return@forEach
                    val day = dayColMap[colIdx] ?: (colIdx - 1)
                    if (day !in 0..6) return@forEach

                    val kbDivs = cellEl.select(".kbcontent").ifEmpty { cellEl.select(".kbcontent1") }
                    kbDivs.forEach { divEl ->
                        val divHtml = divEl.html()
                        divHtml.split(Regex("-{4,}")).forEach { part ->
                            val parsed = parseCourseBlockWithJsoup(part, day, rowHeader)
                            if (parsed != null) rawItems.add(parsed)
                        }
                    }
                }
            }
        }

        // 3. 解析底部无排课备注（兼容英文 ; 与中文 ；）
        val unscheduledRaw = mutableListOf<String>()
        val plainAll = elementToLines(doc.body()).joinToString("\n")
        val bzMatch = Regex("(?:备注|说明|附)[:：]\\s*([^\\n]*周[^\\n]*)|：([^；;\\n]*周[^\\n]*[;；].*)").find(plainAll)
        val bzContent = bzMatch?.let { m ->
            m.groupValues[1].ifBlank { m.groupValues[2] }
        }
        if (!bzContent.isNullOrBlank()) {
            bzContent.split(';', '；').map { it.trim() }.filter { it.isNotBlank() }.forEach {
                unscheduledRaw.add(it)
            }
        }

        return buildImportResult(
            term = detectedTerm,
            availableTerms = availableTerms,
            slotsMeta = slotsMeta,
            rawItems = rawItems,
            unscheduledRaw = unscheduledRaw,
            defaultNodeSlots = defaultNodeSlots,
            sourceLabel = "强智课表直拉"
        )
    }

    private fun elementToLines(el: Element): List<String> {
        val clone = el.clone()
        clone.select("br").after("\\n")
        clone.select("p, div, li, tr").after("\\n")
        return clone.text()
            .replace("\u00a0", " ")
            .replace("\\n", "\n")
            .split(Regex("\\r?\\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    private fun parseCourseBlockWithJsoup(partHtml: String, day: Int, rowHeader: String): RawCourseItem? {
        val frag = Jsoup.parseBodyFragment(partHtml).body()
        val plainLines = elementToLines(frag)
        if (plainLines.isEmpty()) return null

        var teacher = ""
        var weekRaw = ""
        var secExtra = ""
        var room = ""

        frag.select("font[title]").forEach { font ->
            val title = font.attr("title")
            val text = font.text().replace("\u00a0", " ").trim()
            when {
                title.contains("老师") || title.contains("教师") -> if (teacher.isBlank()) teacher = text
                title.contains("周次") || title.contains("周数") -> if (weekRaw.isBlank()) weekRaw = text
                title.contains("节次") -> if (secExtra.isBlank()) secExtra = text
                title.contains("教室") || title.contains("地点") -> if (room.isBlank()) room = text
            }
        }
        if (secExtra.isNotBlank() && !weekRaw.contains("[")) {
            weekRaw = weekRaw + if (secExtra.startsWith("[")) secExtra else "[$secExtra]"
        }

        val nameFrag = frag.clone()
        nameFrag.select("font").remove()
        val nameLines = elementToLines(nameFrag)
        val name = (nameLines.firstOrNull() ?: plainLines.firstOrNull()).orEmpty().trim()
        if (name.isBlank()) return null

        return RawCourseItem(
            day = day,
            name = name,
            teacher = teacher,
            weekRaw = weekRaw,
            room = room,
            rowHeader = rowHeader
        )
    }

    fun parseExtractedJson(
        rawEvalResult: String,
        defaultNodeSlots: List<PeriodSlot>
    ): ExcelImportResult {
        val unwrapped = runCatching {
            val tok = JSONTokener(rawEvalResult).nextValue()
            if (tok is String) tok else rawEvalResult
        }.getOrDefault(rawEvalResult)

        val root = runCatching { JSONObject(unwrapped) }.getOrNull()
            ?: return ExcelImportResult(
                emptyList(), emptyList(), unwrapped.take(300),
                "当前页面未检测到标准强智课表 DOM，请确认已点进「个人课表」页面后再抓取"
            )

        val term = root.optString("term").takeIf { it.isNotBlank() }
        val availableTerms = mutableListOf<String>()
        val termsArr = root.optJSONArray("availableTerms") ?: JSONArray()
        for (i in 0 until termsArr.length()) {
            val t = termsArr.optString(i).trim()
            if (t.isNotBlank() && !availableTerms.contains(t)) availableTerms.add(t)
        }

        val slotsMeta = mutableListOf<String>()
        val slotsArr = root.optJSONArray("slotsMeta") ?: JSONArray()
        for (i in 0 until slotsArr.length()) {
            val s = slotsArr.optString(i).trim()
            if (s.isNotBlank()) slotsMeta.add(s)
        }

        val rawItems = mutableListOf<RawCourseItem>()
        val arr = root.optJSONArray("items") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val day = o.optInt("day", -1)
            val name = o.optString("name").trim()
            if (day in 0..6 && name.isNotBlank()) {
                rawItems.add(
                    RawCourseItem(
                        day = day,
                        name = name,
                        teacher = o.optString("teacher").trim(),
                        weekRaw = o.optString("weekRaw").trim(),
                        room = o.optString("room").trim(),
                        rowHeader = o.optString("rowHeader").trim()
                    )
                )
            }
        }

        val unscheduledRaw = mutableListOf<String>()
        val uArr = root.optJSONArray("unscheduled") ?: JSONArray()
        for (i in 0 until uArr.length()) {
            val s = uArr.optString(i).trim()
            if (s.isNotBlank()) unscheduledRaw.add(s)
        }

        return buildImportResult(
            term = term,
            availableTerms = availableTerms,
            slotsMeta = slotsMeta,
            rawItems = rawItems,
            unscheduledRaw = unscheduledRaw,
            defaultNodeSlots = defaultNodeSlots,
            sourceLabel = "强智教务 DOM 直抓"
        )
    }

    private data class RawCourseItem(
        val day: Int,
        val name: String,
        val teacher: String,
        val weekRaw: String,
        val room: String,
        val rowHeader: String
    )

    private fun buildImportResult(
        term: String?,
        availableTerms: List<String>,
        slotsMeta: List<String>,
        rawItems: List<RawCourseItem>,
        unscheduledRaw: List<String>,
        defaultNodeSlots: List<PeriodSlot>,
        sourceLabel: String
    ): ExcelImportResult {
        val detectedSlots = extractNodesFromMeta(slotsMeta, defaultNodeSlots)
        if (rawItems.isEmpty()) {
            val hint = if (availableTerms.isNotEmpty()) {
                "当前学期（${term ?: "默认"}）暂无排课记录，可尝试在上方切换其他学年学期重新抓取"
            } else {
                "未在当前网页检测到课程表内容（请先登录并进入个人课表页）"
            }
            return ExcelImportResult(
                scheduledCourses = emptyList(),
                unscheduledCourses = emptyList(),
                rawTablePreview = hint,
                diagnosticMessage = hint,
                detectedSemesterName = term,
                detectedSlots = detectedSlots,
                availableTerms = availableTerms
            )
        }

        val scheduled = mutableListOf<CourseItem>()
        val seenKeys = mutableSetOf<String>()
        val colorMap = mutableMapOf<String, Int>()
        val scheduledNames = mutableSetOf<String>()

        rawItems.forEach { item ->
            val name = item.name.replace(Regex("[\\[【].*?[\\]】]"), "").trim()
            if (name.isBlank()) return@forEach

            val teacher = item.teacher.ifBlank { "授课教师" }
            val room = item.room.ifBlank { "教室" }
            val weekRaw = item.weekRaw
            val rowHeader = item.rowHeader

            val weeksText = weekRaw.substringBefore("[").trim().ifBlank { "1-16周" }
            val sectionPart = Regex("\\[(.*?)]").find(weekRaw)?.groupValues?.get(1).orEmpty()

            val secNums = Regex("\\d+").findAll(sectionPart).mapNotNull { it.value.toIntOrNull() }.toList()
                .ifEmpty {
                    val timeStr = Regex("\\d{2}:\\d{2}").find(rowHeader)?.value
                    val beforeTime = if (timeStr != null) rowHeader.substringBefore(timeStr) else rowHeader
                    Regex("\\d+").findAll(beforeTime)
                        .mapNotNull { it.value.toIntOrNull() }
                        .filter { it in 1..15 }
                        .distinct()
                        .toList()
                }
            val startNode = (secNums.firstOrNull() ?: 1).coerceIn(1, 15)
            val endNode = (secNums.lastOrNull() ?: (startNode + 1)).coerceIn(startNode, 15)
            val step = (endNode - startNode + 1).coerceAtLeast(1)

            val dedupeKey = "${item.day}|$name|$weeksText|$startNode|$sectionPart|$room"
            if (!seenKeys.add(dedupeKey)) return@forEach

            val startTime = resolveSlotTime(startNode, detectedSlots, isEnd = false)
            val endTime = resolveSlotTime(endNode, detectedSlots, isEnd = true)

            val activeWeeks = ExcelScheduleCodec.parseActiveWeeks(weeksText)
            val (sw, ew, wt) = ExcelScheduleCodec.parseWeeksRange(weeksText)
            val colorIdx = colorMap.getOrPut(name) { colorMap.size % 8 }
            scheduledNames.add(name)

            scheduled.add(
                CourseItem(
                    id = "c_${UUID.randomUUID().toString().take(8)}",
                    name = name,
                    teacher = teacher,
                    room = room,
                    dayOfWeek = item.day,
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
                    colorIndex = colorIdx
                )
            )
        }

        val unscheduled = mutableListOf<UnscheduledCourse>()
        unscheduledRaw.forEach { raw ->
            val tokens = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.size >= 2 && !scheduledNames.contains(tokens[0])) {
                unscheduled.add(
                    UnscheduledCourse(
                        id = "u_${UUID.randomUUID().toString().take(8)}",
                        code = tokens.getOrNull(2).orEmpty(),
                        name = tokens[0],
                        teacher = tokens.getOrNull(1).orEmpty(),
                        className = "实践/选修",
                        groupInfo = tokens.drop(2).joinToString(" ")
                    )
                )
            }
        }

        return ExcelImportResult(
            scheduledCourses = scheduled,
            unscheduledCourses = unscheduled.distinctBy { it.name },
            rawTablePreview = "${sourceLabel}课程数：${scheduled.size}",
            diagnosticMessage = buildString {
                append("${sourceLabel}成功，共获取 ${scheduled.size} 条课程记录")
                if (term != null) append("（学期 $term）")
            },
            detectedSemesterName = term,
            detectedSlots = detectedSlots,
            availableTerms = availableTerms
        )
    }

    private fun matchDayFromHeader(txt: String): Int {
        val pairs = listOf(
            "星期一" to 0, "周一" to 0, "Mon" to 0,
            "星期二" to 1, "周二" to 1, "Tue" to 1,
            "星期三" to 2, "周三" to 2, "Wed" to 2,
            "星期四" to 3, "周四" to 3, "Thu" to 3,
            "星期五" to 4, "周五" to 4, "Fri" to 4,
            "星期六" to 5, "周六" to 5, "Sat" to 5,
            "星期日" to 6, "星期天" to 6, "周日" to 6, "周天" to 6, "Sun" to 6
        )
        return pairs.firstOrNull { txt.contains(it.first, ignoreCase = true) }?.second ?: -1
    }

    private fun extractNodesFromMeta(slotsList: List<String>, fallback: List<PeriodSlot>): List<PeriodSlot> {
        val map = linkedMapOf<Int, PeriodSlot>()
        slotsList.forEach { raw ->
            val tm = Regex("(\\d{2}:\\d{2})\\s*[-~]\\s*(\\d{2}:\\d{2})").find(raw) ?: return@forEach
            val st = tm.groupValues[1]
            val et = tm.groupValues[2]
            if (raw.contains("中午")) return@forEach
            val nums = Regex("\\d+").findAll(raw.substringBefore(st))
                .mapNotNull { it.value.toIntOrNull() }
                .filter { it in 1..15 }
                .distinct()
                .sorted()
                .toList()
            if (nums.isEmpty()) return@forEach
            val startMin = toMinutes(st)
            val endMin = toMinutes(et)
            val count = nums.size
            if (count == 1 || endMin <= startMin) {
                val n = nums.first()
                map.putIfAbsent(n, PeriodSlot(n.toString(), "第 $n 节", st, et))
            } else {
                val gap = 10
                val dur = ((endMin - startMin - (count - 1) * gap) / count).coerceAtLeast(30)
                nums.forEachIndexed { idx, n ->
                    val s = startMin + idx * (dur + gap)
                    val e = if (idx == count - 1) endMin else s + dur
                    map.putIfAbsent(n, PeriodSlot(n.toString(), "第 $n 节", fromMinutes(s), fromMinutes(e)))
                }
            }
        }
        return if (map.isNotEmpty()) map.entries.sortedBy { it.key }.map { it.value } else fallback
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

    private fun toMinutes(hhmm: String): Int {
        val p = hhmm.split(":")
        return (p.getOrNull(0)?.toIntOrNull() ?: 8) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun fromMinutes(m: Int): String =
        String.format(Locale.US, "%02d:%02d", (m / 60).coerceIn(0, 23), (m % 60).coerceIn(0, 59))
}
