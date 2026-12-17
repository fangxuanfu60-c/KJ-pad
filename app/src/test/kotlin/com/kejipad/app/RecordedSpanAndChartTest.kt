package com.kejipad.app

import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.data.AppRepository
import com.kejipad.app.export.ChartCanvasRenderer
import com.kejipad.app.export.ChartDslEngine
import com.kejipad.app.export.ChartType
import com.kejipad.app.export.FrameworkCanvasRenderer
import com.kejipad.app.export.FrameworkDiagramEngine
import com.kejipad.app.export.FrameworkSpec
import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.ui.components.GeoGebraCommandHelper
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.CourseItem
import com.kejipad.app.model.LiveFeedItem
import com.kejipad.app.model.LiveFeedType
import com.kejipad.app.model.RecordedSpan
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.storage.RecordedSpanMapper
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Calendar

class RecordedSpanAndChartTest {

    private fun todayAt(hour: Int, minute: Int, second: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 2)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun wallClockToAudioOffsetMapsAcrossBreakPauseGapsAndMerges() {
        val part1 = ClassNote(
            id = "n1",
            courseName = "计量经济学",
            title = "第一讲",
            createdAtText = "2026-12-02 07:40",
            room = "A201",
            durationSec = 2700, // 第1节 45分钟 (0..2700s)
            recordedSpans = listOf(
                RecordedSpan(
                    wallStartMs = todayAt(7, 40),
                    wallEndMs = todayAt(8, 25),
                    audioStartSec = 0,
                    audioEndSec = 2700
                )
            )
        )
        val part2 = ClassNote(
            id = "n2",
            courseName = "计量经济学",
            title = "第二讲",
            createdAtText = "2026-12-02 08:35",
            room = "A201",
            durationSec = 2700, // 第2节 45分钟 (合并后对应 2700..5400s)
            recordedSpans = listOf(
                RecordedSpan(
                    wallStartMs = todayAt(8, 35),
                    wallEndMs = todayAt(9, 20),
                    audioStartSec = 0,
                    audioEndSec = 2700
                )
            )
        )

        val mergedSpans = RecordedSpanMapper.mergeRecordedSpans(listOf(part1, part2))
        assertEquals(2, mergedSpans.size)
        assertEquals(2700, mergedSpans[1].audioStartSec)
        assertEquals(5400, mergedSpans[1].audioEndSec)

        // 08:45 属于第二节开课 10 分钟，实际音频位置应为 45+10=55 分钟（3300 秒），而非 08:45-07:40=65 分钟
        val duringSecondClass = RecordedSpanMapper.wallMillisToAudioOffset(
            wallMillis = todayAt(8, 45),
            spans = mergedSpans,
            maxDurationSec = 5400
        )
        assertNotNull(duringSecondClass)
        assertFalse(duringSecondClass!!.duringGap)
        assertEquals(3300, duringSecondClass.audioTimeSec)

        // 课间 08:30 拍的板书照片应自动归位到复录起点 2700s 并标记 duringGap=true
        val breakPhoto = RecordedSpanMapper.wallMillisToAudioOffset(
            wallMillis = todayAt(8, 30),
            spans = mergedSpans,
            maxDurationSec = 5400
        )
        assertNotNull(breakPhoto)
        assertTrue(breakPhoto!!.duringGap)
        assertEquals(2700, breakPhoto.audioTimeSec)

        // 反向映射 & 双时间格式化 [55:00 | 08:45]
        val dual = RecordedSpanMapper.formatDualTimestamp(3300, mergedSpans)
        assertEquals("55:00 | 08:45", dual)

        // 另一天的旧截图不应强行映射到今天音轨上
        assertNull(
            RecordedSpanMapper.wallMillisToAudioOffset(
                wallMillis = todayAt(8, 45) - 24 * 3600_000L,
                spans = mergedSpans,
                maxDurationSec = 5400
            )
        )
    }

    @Test
    fun computeSessionResumeAnchorsRespectsShortAndLongBreaksAcrossThreePeriods() {
        val slots = AppRepository.defaultPeriodSlots() // 1:07:40-08:25, 2:08:35-09:20, 3:09:45-10:30
        val threePeriodCourse = CourseItem(
            id = "c_math",
            name = "高等数学",
            teacher = "张教授",
            room = "理201",
            dayOfWeek = Calendar.getInstance().apply { timeInMillis = todayAt(7, 40) }.let {
                val dow = it.get(Calendar.DAY_OF_WEEK)
                if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
            },
            slotId = "1",
            startNode = 1,
            step = 3,
            startTime = "07:40",
            endTime = "10:30"
        )

        val anchors = RecordedSpanMapper.computeSessionResumeAnchors(
            courseId = threePeriodCourse.id,
            courseName = threePeriodCourse.name,
            allCourses = listOf(threePeriodCourse),
            slots = slots,
            currentWeek = 13,
            mergeEnabled = true,
            scheduledClassEndAtMillis = todayAt(10, 30),
            sessionStartWallMs = todayAt(7, 40)
        )

        assertEquals(2, anchors.size)
        assertEquals(todayAt(8, 35), anchors[0].startWallMillis) // 10分钟小课间
        assertEquals(todayAt(9, 45), anchors[1].startWallMillis) // 25分钟大课间
    }

    @Test
    fun visionEndpointAndWatermarkParsingHandleProFallbackAndShortTimestamps() {
        val proSettings = AppSettings(
            deepseekApiKey = "sk-test",
            deepseekModel = "deepseek-v4-pro",
            visionModel = ""
        )
        val (_, url, model) = DeepSeekAndAsrClient.resolveVisionEndpoint(proSettings)
        assertTrue(url.endsWith("/chat/completions"))
        assertEquals("deepseek-flash", model)

        val customVision = proSettings.copy(visionModel = "qwen3-vl-flash")
        assertEquals("qwen3-vl-flash", DeepSeekAndAsrClient.resolveVisionEndpoint(customVision).third)

        val rawVisionText = """
            WATERMARK_TIME: 09:48:30
            CAPTION: IS-LM 均衡推导

            ### 板书核心结论
            货币需求曲线右移抬高均衡利率。
        """.trimIndent()
        val parsed = DeepSeekAndAsrClient.parseSlideVisionResponse(
            rawContent = rawVisionText,
            referenceDayMillis = todayAt(7, 40),
            usedModel = "deepseek-flash"
        )
        assertEquals("IS-LM 均衡推导", parsed.captionSuggestion)
        assertEquals(todayAt(9, 48, 30), parsed.watermarkWallMillis)
        assertFalse(parsed.markdown.contains("WATERMARK_TIME"))
        assertTrue(parsed.markdown.contains("货币需求曲线右移抬高均衡利率"))
    }

    @Test
    fun chartDslParsesCurvesBarsAndDocxAndNoteSerializationRoundtripWorks() {
        val md = """
            ### 供需均衡示意图
            ```chart
            {
              "type": "smooth",
              "title": "商品市场供需曲线",
              "xLabel": "产量 Q",
              "yLabel": "价格 P",
              "series": [
                {"name": "需求 D", "data": [[10, 90], [30, 50], [50, 20]]},
                {"name": "供给 S", "data": [[10, 20], [30, 50], [50, 90]]}
              ],
              "points": [{"x": 30, "y": 50, "label": "均衡点 E"}]
            }
            ```
        """.trimIndent()

        val blocks = NoteExportEngine.parseMarkdownBlocks(md)
        val chartBlock = blocks.filterIsInstance<MdBlock.Chart>().firstOrNull()
        assertNotNull(chartBlock)
        val spec = chartBlock!!.spec
        assertNotNull(spec)
        assertEquals(ChartType.SMOOTH, spec!!.type)
        assertEquals(2, spec.series.size)
        assertEquals("均衡点 E", spec.points.first().label)

        val parsedDsl = ChartDslEngine.parse("""{"type":"bar","title":"对比","categories":["甲","乙"],"series":[{"name":"得分","data":[80,92,],},]}""")
        assertNotNull(parsedDsl)
        assertEquals(ChartType.BAR, parsedDsl!!.type)

        val note = ClassNote(
            id = "n_chart",
            courseName = "微观经济学",
            title = "供需均衡",
            createdAtText = "2026-12-02 08:00",
            room = "B102",
            summaryMarkdown = md,
            recordedSpans = listOf(RecordedSpan(todayAt(8, 0), todayAt(8, 45), 0, 2700)),
            attachments = listOf(
                SlideAttachment(
                    id = "s1",
                    timeSec = 1200,
                    imagePath = "/tmp/a.jpg",
                    caption = "黑板曲线",
                    wallTakenMillis = todayAt(8, 20),
                    capturedDuringPause = false,
                    visionAnalysis = "平衡点 E",
                    timeSourceTag = "EXIF"
                )
            )
        )

        val baos = ByteArrayOutputStream()
        NoteExportEngine.exportToDocx(baos, note)
        assertTrue(baos.size() > 100)
        assertTrue(NoteExportEngine.toCleanPlainText(note).contains("商品市场供需曲线"))

        val jsonNote = JSONObject().apply {
            put("id", note.id)
            put("courseName", note.courseName)
            put("title", note.title)
            put("createdAtText", note.createdAtText)
            put("room", note.room)
            put("recordedSpans", org.json.JSONArray().apply {
                put(JSONObject().apply {
                    put("wallStartMs", note.recordedSpans[0].wallStartMs)
                    put("wallEndMs", note.recordedSpans[0].wallEndMs)
                    put("audioStartSec", 0)
                    put("audioEndSec", 2700)
                })
            })
        }
        val decoded = AppRepository.jsonToNote(jsonNote)
        assertEquals(1, decoded.recordedSpans.size)
        assertEquals(2700, decoded.recordedSpans[0].audioEndSec)
    }

    @Test
    fun incrementalLiveUserTurnInjectsParsedSlidesOnceWithoutBreakingPrefixCache() {
        val slide1 = SlideAttachment(
            id = "att_case1",
            timeSec = 600,
            imagePath = "/tmp/case1.jpg",
            caption = "PPT案例：长三角耕地占补平衡",
            visionAnalysis = "表格显示2025年补充耕地指标缺口 12 万亩，核心难点在占优补优。"
        )
        val liveSpans = listOf(RecordedSpan(todayAt(8, 0), todayAt(8, 30), 0, 1800))
        val speechFeed = listOf(LiveFeedItem("sp1", 590, "大家看屏幕上的第一个案例。", LiveFeedType.SPEECH))

        val turn1 = RecordingSessionManager.buildIncrementalLiveUserTurn(
            liveFeed = speechFeed,
            alreadySentSpeechIds = emptySet(),
            livePartialText = "",
            cleanQuestion = "帮我分析这张案例的核心矛盾",
            isQuickTeacherQuestion = false,
            includeContext = true,
            attachments = listOf(slide1),
            alreadySentSlideIds = emptySet(),
            liveSpans = liveSpans
        )
        assertTrue(turn1.wireUserPrompt.contains("PPT案例：长三角耕地占补平衡"))
        assertTrue(turn1.wireUserPrompt.contains("10:00 | 08:10"))
        assertTrue(turn1.wireUserPrompt.contains("补充耕地指标缺口 12 万亩"))
        assertEquals(setOf("att_case1"), turn1.newlyIncludedSlideIds)

        // 第二轮追问时，旧课件不再重复重发正文（由服务端历史消息吃满前缀缓存）
        val turn2 = RecordingSessionManager.buildIncrementalLiveUserTurn(
            liveFeed = speechFeed,
            alreadySentSpeechIds = turn1.newlyIncludedSpeechIds,
            livePartialText = "",
            cleanQuestion = "第二个对策是什么？",
            isQuickTeacherQuestion = false,
            includeContext = true,
            attachments = listOf(slide1),
            alreadySentSlideIds = turn1.newlyIncludedSlideIds,
            liveSpans = liveSpans
        )
        assertFalse(turn2.wireUserPrompt.contains("补充耕地指标缺口 12 万亩"))
        assertTrue(turn2.newlyIncludedSlideIds.isEmpty())
        assertTrue(turn2.hasSlideContext)
    }

    @Test
    fun flatRootDataBarJsonAndUntaggedChartFencesRenderAsChartBlocks() {
        // 实机截图暴露的真实大模型输出（根级 categories + data 未嵌套 series）
        val realWorldJson = """
            {"type":"bar","title":"拟例课09业务风险管理知识结构（按讲授顺序）","xLabel":"模块","yLabel":"课程推进程度","categories":["风险分类","赔偿案例","风险全景","风险识别","风险防范"],"data":[2,6,3,4,5]}
        """.trimIndent()
        val parsedFlat = ChartDslEngine.parse(realWorldJson)
        assertNotNull(parsedFlat)
        assertEquals(ChartType.BAR, parsedFlat!!.type)
        assertEquals(5, parsedFlat.categories.size)
        assertEquals(1, parsedFlat.series.size)
        assertEquals(listOf(2.0, 6.0, 3.0, 4.0, 5.0), parsedFlat.series[0].data.map { it.y })

        // 即便大模型省略 ```chart 标签只写 ``` 或 ```json，也能识别渲染；普通 JSON 示例不会被误劫持
        val blocks = NoteExportEngine.parseMarkdownBlocks(
            """
            ```json
            $realWorldJson
            ```
            
            ```json
            {"id": 1001, "name": "普通示例数据"}
            ```
            """.trimIndent()
        )
        val charts = blocks.filterIsInstance<MdBlock.Chart>()
        assertEquals(1, charts.size)
        assertNotNull(charts[0].spec)
        assertEquals(1, blocks.filterIsInstance<MdBlock.Paragraph>().size)
    }

    @Test
    fun markdownTablePreservesLatexBackslashesLimitsAndCasesExpressions() {
        val md = """
            | 函数 | 表达式/定义 | 性质 |
            | --- | --- | --- |
            | Weierstrass | \(f(x)=\sum\limits_{n=0}^{\infty}a^{n}\cos(b^{n}\pi x)\) | 处处连续、处处不可导 |
            | Dirichlet | \(D(x)=\begin{cases}1,&x\in\mathbb{Q}\\0,&x\notin\mathbb{Q}\end{cases}\) | 处处不连续 |
            | 绝对值测试 | $|x| + |y| \ge 0$ | 竖线不被误切列 |
        """.trimIndent()

        val table = NoteExportEngine.parseMarkdownBlocks(md).filterIsInstance<MdBlock.Table>().single()
        assertEquals(3, table.rows.size)

        val weierCell = table.rows[0][1].joinToString("") { it.text }
        assertTrue(weierCell.contains("∑"))
        assertTrue(weierCell.contains("ₙ₌₀"))
        assertTrue(weierCell.contains("^∞"))
        assertFalse(weierCell.contains("sumlimits"))

        val dirichletCell = table.rows[1][1].joinToString("") { it.text }
        assertTrue(dirichletCell.contains("∈"))
        assertTrue(dirichletCell.contains("ℚ"))
        assertTrue(dirichletCell.contains("∉"))
        assertFalse(dirichletCell.contains("begin{cases}"))
        assertFalse(dirichletCell.contains("mathbb"))

        val absCell = table.rows[2][1].joinToString("") { it.text }
        assertTrue(absCell.contains("|x|"))
        assertTrue(absCell.contains("≥"))
    }

    @Test
    fun polarAndParametricAndRectangularExpressionsSampleClosedLoopsCorrectly() {
        // 极坐标心脏线 r = 1 - cos(t)（原生转直角坐标 + 1:1 比例，保留闭环点序而非按 x 重排撕成波浪）
        val polarJson = """
            {"type":"polar","title":"心脏线 r = 1 - cosθ","series":[{"name":"r = 1 - cosθ","r":"1 - cos(t)","domain":[0,6.2831853]}]}
        """.trimIndent()
        val polarSpec = ChartDslEngine.parse(polarJson)
        assertNotNull(polarSpec)
        assertEquals(ChartType.POLAR, polarSpec!!.type)
        assertTrue(polarSpec.equalAspect)
        val pts = polarSpec.series.single().data
        assertEquals(181, pts.size)
        // t = 0 -> (0, 0); t = π/2 (idx=45) -> (0, 1); t = π (idx=90) -> (-2, 0); t = 3π/2 (idx=135) -> (0, -1)
        assertEquals(0.0, pts[0].x, 1e-4)
        assertEquals(0.0, pts[0].y, 1e-4)
        assertEquals(0.0, pts[45].x, 1e-3)
        assertEquals(1.0, pts[45].y, 1e-3)
        assertEquals(-2.0, pts[90].x, 1e-3)
        assertEquals(0.0, pts[90].y, 1e-3)
        assertEquals(0.0, pts[135].x, 1e-3)
        assertEquals(-1.0, pts[135].y, 1e-3)

        // 直角坐标隐式乘法公式：2x + cos(x)
        val fnJson = """{"type":"line","title":"函数","series":[{"name":"y","fn":"2x+cos(x)","domain":[0,3.1415926]}]}"""
        val fnSpec = ChartDslEngine.parse(fnJson)
        assertNotNull(fnSpec)
        val fnPts = fnSpec!!.series.single().data
        assertEquals(1.0, fnPts.first().y, 1e-4) // 2*0 + cos(0) = 1
        assertEquals(2.0 * Math.PI - 1.0, fnPts.last().y, 1e-3)
    }

    @Test
    fun boldNestedLatexFrameworkDiagramsAndGeoGebraExtractionWorkEndToEnd() {
        // 1) 加粗内嵌 LaTeX 不再露出原始 \sum 或 $ 符号
        val boldMathSpans = NoteExportEngine.parseInlineSpans("**重要结论：\\(\\sum_{n=1}^{\\infty} x_n\\) 且 \$a^2+b^2=c^2\$**")
        assertTrue(boldMathSpans.any { it.bold && it.math && it.text.contains("∑") })
        assertTrue(boldMathSpans.any { it.bold && it.math && it.text.contains("a") && it.text.contains("c") })
        assertFalse(boldMathSpans.joinToString("") { it.text }.contains("$"))
        assertFalse(boldMathSpans.joinToString("") { it.text }.contains("\\("))

        // 2) 原生思维框架：支持 JSON 脑图、缩进文本树、以及流程图
        val mindmapMd = """
            ```mindmap
            - 房产经纪风控
              - 风险分类
                - 外部政策
                - 内部操作
              - 防范手段
                - 承诺标准化
            ```
            
            ```flow
            条件验证 -> 洛必达法则 -> 极限结果
            ```
        """.trimIndent()
        val parsedBlocks = NoteExportEngine.parseMarkdownBlocks(mindmapMd)
        val fwBlocks = parsedBlocks.filterIsInstance<MdBlock.Framework>()
        assertEquals(2, fwBlocks.size)
        val mm = fwBlocks[0].spec as FrameworkSpec.Mindmap
        assertEquals("房产经纪风控", mm.root.label)
        assertEquals(2, mm.root.children.size)
        assertTrue(FrameworkDiagramEngine.toPlainSummary(mm).contains("承诺标准化"))
        val flow = fwBlocks[1].spec as FrameworkSpec.Flow
        assertEquals(3, flow.nodes.size)
        assertEquals(2, flow.edges.size)

        // 3) GeoGebra 指令提取与 3D 检测
        val ggbMd = """
            ```geogebra
            a = Slider(0, 2, 0.1)
            z = x^2 - y^2
            ```
        """.trimIndent()
        val (mode, cmds) = GeoGebraCommandHelper.extractSeedCommandsFromMarkdown(ggbMd)
        assertEquals("3d", mode)
        assertEquals(2, cmds.size)
        assertEquals("((a)/(b))", GeoGebraCommandHelper.sanitizeToGgbCommand("\\frac{a}{b}"))
        assertEquals("sqrt(1-x^2)", GeoGebraCommandHelper.sanitizeToGgbCommand("\\sqrt{1-x^2}"))
        assertEquals(
            "Curve((1 - cos(t))*cos(t), (1 - cos(t))*sin(t), t, 0, 2*pi)",
            GeoGebraCommandHelper.toExecutableGgbCommand("r = 1 - cos(theta)")
        )
        assertEquals(
            "Curve((a * (1 - cos(t)))*cos(t), (a * (1 - cos(t)))*sin(t), t, 0, 2*pi)",
            GeoGebraCommandHelper.toExecutableGgbCommand("r = a * (1 - cos(θ))")
        )
        assertEquals("2*x + 3*y = 6", GeoGebraCommandHelper.toExecutableGgbCommand("2x + 3y = 6"))
        assertEquals("(x^(2) + y^(2) - 1)^(3) = 0", GeoGebraCommandHelper.toExecutableGgbCommand("（x^{2} + y^{2} - 1）^{3} ＝ 0"))
        assertTrue(GeoGebraCommandHelper.is3dCommand("z = x^2 - y^2"))
        assertFalse(GeoGebraCommandHelper.is3dCommand("y = x^2 - 1"))

        // 4) 爱心函数卡片解析与窄画布绘制边界不抛异常
        val heartReply = """
            **心脏线方程：\(r = 1 - \cos\theta\)**
            ```chart
            {"type":"polar","title":"心脏线","series":[{"name":"r=1-cosθ","r":"1-cos(t)","domain":[0,6.2832]}]}
            ```
        """.trimIndent()
        val (heartMode, heartCmds) = GeoGebraCommandHelper.extractSeedCommandsFromMarkdown(heartReply)
        assertEquals("graphing", heartMode)
        assertTrue(heartCmds.any { it.contains("cos(t)") })
        val heartBlocks = NoteExportEngine.parseMarkdownBlocks(heartReply)
        val heartSpec = heartBlocks.filterIsInstance<MdBlock.Chart>().single().spec!!
        ChartCanvasRenderer.drawChart(android.graphics.Canvas(), 0f, 0f, 120f, 120f, heartSpec)
        val narrowFlow = FrameworkDiagramEngine.parse(
            """{"title":"窄栏分支","nodes":[{"id":"1","label":"A"},{"id":"2","label":"B"},{"id":"3","label":"C"},{"id":"4","label":"D"}],"edges":[]}""",
            "flow"
        )!!
        FrameworkCanvasRenderer.drawFramework(android.graphics.Canvas(), 0f, 0f, 180f, 160f, narrowFlow)
    }
}
