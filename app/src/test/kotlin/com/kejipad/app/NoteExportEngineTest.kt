package com.kejipad.app

import com.kejipad.app.export.ExportDocumentTarget
import com.kejipad.app.export.LatexMathEngine
import com.kejipad.app.export.MathNode
import com.kejipad.app.export.MdBlock
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.ui.components.collectAllClozeKeys
import com.kejipad.app.ui.components.extractHeadingToc
import com.kejipad.app.ui.components.extractTimestampMatches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class NoteExportEngineTest {

    @Test
    fun exportDocxSanitizesXmlControlCharactersAndProducesValidXml() {
        val note = ClassNote(
            id = "n_xml",
            courseName = "数值分析\u0000",
            title = "第 1 周\u0007 · 误差与复杂度\u001F",
            createdAtText = "2026-11-27 10:00",
            room = "3-A101",
            summaryMarkdown = """
                ### 一、数学幂次与代码块
                计算复杂度为 2**3 次方，且保留行内代码 `**bold**` 原始符号。[05:15]
                - 包含非法控制字符：测试\u0001\u000B内容
            """.trimIndent().replace("\\u0001", "\u0001").replace("\\u000B", "\u000B"),
            anchors = listOf(BookmarkAnchor(315, "重点\u0002标记"))
        )

        val plain = NoteExportEngine.toCleanPlainText(note)
        assertTrue(plain.contains("2**3"))
        assertTrue(plain.contains("**bold**"))

        val baos = ByteArrayOutputStream()
        NoteExportEngine.exportToDocx(baos, note, includeTimestampsInBody = false, includeAnchorsAppendix = true)
        var documentXmlBytes: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    documentXmlBytes = zis.readBytes()
                    break
                }
                entry = zis.nextEntry
            }
        }
        assertTrue(documentXmlBytes != null)
        // 验证生成的 word/document.xml 可被标准 XML 解析器合法解析（无非法控制字符报错）
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(documentXmlBytes))
        assertEquals("w:document", doc.documentElement.tagName)
        val xmlText = documentXmlBytes!!.toString(Charsets.UTF_8)
        assertFalse(xmlText.contains("\u0000"))
        assertFalse(xmlText.contains("\u0007"))
        assertFalse(xmlText.contains("\u001F"))
        assertTrue(xmlText.contains("2**3"))
    }

    @Test
    fun cleanTextAndTimestampExtractorSupportOver100MinutesAndHours() {
        val sample = "长课回顾：第一部分 [105:12] 到结尾 [01:05:10] 的核心推导。"
        val matches = extractTimestampMatches(sample)
        assertEquals(2, matches.size)
        assertEquals("[105:12]" to (105 * 60 + 12), matches[0])
        assertEquals("[01:05:10]" to (1 * 3600 + 5 * 60 + 10), matches[1])

        val note = ClassNote(
            id = "n_ts",
            courseName = "物理化学",
            title = "长课笔记",
            createdAtText = "2026-11-27",
            room = "2-101",
            summaryMarkdown = sample
        )
        val cleaned = NoteExportEngine.toCleanPlainText(note, includeTimestampsInBody = false)
        assertFalse(cleaned.contains("[105:12]"))
        assertFalse(cleaned.contains("[01:05:10]"))
        assertTrue(cleaned.contains("第一部分 到结尾 的核心推导。"))
    }

    @Test
    fun computePdfLineSlicesSplitsOversizedParagraphAcrossPagesWithoutDroppingLines() {
        // 模拟 60 行、每行高 20px 的超长段落（总高 1200px > 单页可用高度 738px）
        val lineCount = 60
        val lineTops = (0 until lineCount).map { it * 20 }
        val lineBottoms = (0 until lineCount).map { (it + 1) * 20 }

        val slices = NoteExportEngine.computePdfLineSlices(
            lineTops = lineTops,
            lineBottoms = lineBottoms,
            initialY = 200f,
            topMargin = 50f,
            bottomLimit = 788f
        )

        assertTrue(slices.size >= 2)
        // 验证每一行都被连续且完整覆盖，无遗漏、无重叠
        assertEquals(0, slices.first().startLine)
        assertEquals(lineCount - 1, slices.last().endLine)
        for (i in 1 until slices.size) {
            assertEquals(slices[i - 1].endLine + 1, slices[i].startLine)
            assertTrue(slices[i].pageOffset > slices[i - 1].pageOffset)
        }
    }

    @Test
    fun exportDocxPreservesEmojiAndHandlesPowerExpressionsVsDigitAdjacentBold() {
        val note = ClassNote(
            id = "n_emoji_math",
            courseName = "数学与重点📌",
            title = "重点📌笔记📝测试",
            createdAtText = "2026-11-27 12:00",
            room = "2-201",
            summaryMarkdown = """
                代数公式 a**b + x**2 与 (x+1)**2
                **重点**1 与 第1**重点**
            """.trimIndent()
        )

        val plain = NoteExportEngine.toCleanPlainText(note)
        assertTrue(plain.contains("代数公式 a**b + x**2 与 (x+1)**2"))
        assertTrue(plain.contains("重点1 与 第1重点"))
        assertTrue(plain.contains("📌"))
        assertTrue(plain.contains("📝"))

        val baos = ByteArrayOutputStream()
        NoteExportEngine.exportToDocx(baos, note)
        var documentXmlBytes: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    documentXmlBytes = zis.readBytes()
                    break
                }
                entry = zis.nextEntry
            }
        }
        assertTrue(documentXmlBytes != null)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(documentXmlBytes))
        assertEquals("w:document", doc.documentElement.tagName)
        val xmlText = documentXmlBytes!!.toString(Charsets.UTF_8)
        assertTrue(xmlText.contains("📌"))
        assertTrue(xmlText.contains("📝"))
        assertTrue(xmlText.contains("a**b + x**2"))
        assertTrue(xmlText.contains("(x+1)**2"))
        assertTrue(xmlText.contains("<w:b/>"))
        assertFalse(xmlText.contains("**重点**"))
    }

    @Test
    fun exportTranscriptToTxtSupportsWithAndWithoutTimestampsAndEmptyFallback() {
        val noteWithTranscript = ClassNote(
            id = "n_asr_txt",
            courseName = "遥感技术与应用",
            title = "第 13 周 · 多源信息复合",
            createdAtText = "2026-11-27 周五 20:59",
            room = "(观澜湖)2-224",
            transcript = listOf(
                TranscriptSegment(15, "今天我们讲解多源影像的几何配准流程。"),
                TranscriptSegment(95, "注意 Base Image 应选具有几何基础的 SPOT 影像。"),
                TranscriptSegment(180, "   ")
            )
        )

        val baosWithTs = ByteArrayOutputStream()
        NoteExportEngine.exportTranscriptToTxt(baosWithTs, noteWithTranscript, includeTimestamps = true)
        val txtWithTs = baosWithTs.toByteArray().toString(Charsets.UTF_8)
        assertTrue(txtWithTs.contains("课程：遥感技术与应用"))
        assertTrue(txtWithTs.contains("【ASR 课堂逐字稿】（共 3 段）"))
        assertTrue(txtWithTs.contains("[00:15] 今天我们讲解多源影像的几何配准流程。"))
        assertTrue(txtWithTs.contains("[01:35] 注意 Base Image 应选具有几何基础的 SPOT 影像。"))

        val baosPlain = ByteArrayOutputStream()
        NoteExportEngine.exportTranscriptToTxt(baosPlain, noteWithTranscript, includeTimestamps = false)
        val txtPlain = baosPlain.toByteArray().toString(Charsets.UTF_8)
        assertFalse(txtPlain.contains("[00:15]"))
        assertTrue(txtPlain.contains("今天我们讲解多源影像的几何配准流程。"))

        val emptyNote = noteWithTranscript.copy(transcript = emptyList())
        val emptyTxt = NoteExportEngine.toAsrTranscriptText(emptyNote)
        assertTrue(emptyTxt.contains("暂无 ASR 逐字稿内容。"))
    }

    @Test
    fun parsesAndExportsMarkdownTablesToCleanTextAndDocxTable() {
        val mdWithTable = """
            ### （三）土地部门分类体系的历史沿革
            | 阶段 | 分类体系 | 主要特点与服务对象 |
            |---|---|---|
            | 1984年 | **八大分类** | 由农业区划委员会提出；侧重农用地 |
            | 2020年 | 国土空间指南 | 纳入海域与地下空间，强调`耕地保护优先` |
        """.trimIndent()

        val blocks = NoteExportEngine.parseMarkdownBlocks(mdWithTable)
        val table = blocks.filterIsInstance<MdBlock.Table>().firstOrNull()
        assertTrue(table != null)
        assertEquals(3, table!!.headers.size)
        assertEquals(2, table.rows.size)
        assertEquals("阶段", table.headers[0].joinToString("") { it.text })
        assertTrue(table.rows[0][1].any { it.bold && it.text == "八大分类" })

        val note = ClassNote(
            id = "n_tbl",
            courseName = "土地资源学",
            title = "分类沿革表",
            createdAtText = "2026-11-30",
            room = "3-B308",
            summaryMarkdown = mdWithTable
        )
        val plain = NoteExportEngine.toCleanPlainText(note)
        assertFalse(plain.contains("|---|"))
        assertTrue(plain.contains("【阶段 ｜ 分类体系 ｜ 主要特点与服务对象】"))
        assertTrue(plain.contains("1984年"))
        assertTrue(plain.contains("分类体系：八大分类"))

        val baos = ByteArrayOutputStream()
        NoteExportEngine.exportToDocx(baos, note)
        var docXml = ""
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    docXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zis.nextEntry
            }
        }
        assertTrue(docXml.contains("<w:tbl>"))
        assertTrue(docXml.contains("<w:tblHeader/>"))
        assertTrue(docXml.contains("八大分类"))
        assertFalse(docXml.contains("|---|"))
    }

    @Test
    fun tableColumnWeightsAndWidthNormalizationPreventNarrowFourCharWrappingAndOverflow() {
        val md = """
            | 流派 | 核心主张与生态哲学 | 代表人物与经典实践案例 | 历史地位与规划启示 |
            |---|---|---|---|
            | 浪漫主义 | 反对工业化对自然景观的机械破坏，推崇诗意与荒野审美 | 卢梭、华兹华斯以及北美自然文学代表作家群 | 开启现代风景园林与生态保护思潮 |
            | 保护主义 | 主张自然资源应当科学规划并实现世代可持续利用 | 吉福德·平肖与美国林务局早期管理体系 | 奠定资源型国土空间统筹利用基础 |
        """.trimIndent()
        val table = NoteExportEngine.parseMarkdownBlocks(md).filterIsInstance<MdBlock.Table>().first()
        val weights = NoteExportEngine.computeTableColumnWeights(table)
        assertEquals(4, weights.size)

        val pdfWidths = NoteExportEngine.normalizeColumnWidths(weights, totalWidth = 507f, minWidth = 64f)
        assertEquals(4, pdfWidths.size)
        // 4 字首列（浪漫主义）在 507pt 纸宽下必须获得 >= 64pt 宽度，避免折成“浪漫主\n义”
        assertTrue("Expected col 0 width >= 64pt, got ${pdfWidths[0]}", pdfWidths[0] >= 64f)
        // 总列宽必须精确等于内容宽度，绝不撑破表格右边框
        assertEquals(507f, pdfWidths.sum(), 0.05f)
    }

    @Test
    fun exportWithAiStudyAppendixIncludesSavedSessionsAcrossTextMarkdownAndDocx() {
        val note = ClassNote(
            id = "n_ai_exp",
            courseName = "国土空间规划原理",
            title = "生态思想演进",
            createdAtText = "2026-12-01 10:00",
            room = "3-B203",
            summaryMarkdown = "### 一、核心要点\n- **保存主义**主张原生态荒野零干扰。",
            aiStudySessions = listOf(
                AiStudySession(
                    id = "s_exp",
                    title = "期末考题拆解",
                    createdAtText = "12-01 22:10",
                    turns = listOf(
                        InClassQaEntry(
                            id = "t_exp",
                            timeSec = 120,
                            question = "保存主义和保护主义简答题怎么答？",
                            answerMarkdown = "**核心得分点**：前者由缪尔提出强调生态本位，后者由平肖提出强调可持续利用。"
                        )
                    )
                )
            )
        )

        val plainWithout = NoteExportEngine.toCleanPlainText(note, includeAiStudyAppendix = false)
        assertFalse(plainWithout.contains("期末考题拆解"))

        val plainWith = NoteExportEngine.toCleanPlainText(note, includeAiStudyAppendix = true)
        assertTrue(plainWith.contains("【本课 AI 陪学记录】"))
        assertTrue(plainWith.contains("期末考题拆解"))
        assertTrue(plainWith.contains("保存主义和保护主义简答题怎么答？"))
        assertTrue(plainWith.contains("核心得分点"))

        val mdOut = ByteArrayOutputStream()
        NoteExportEngine.exportToMarkdown(mdOut, note, includeAiStudyAppendix = true)
        val mdStr = mdOut.toByteArray().toString(Charsets.UTF_8)
        assertTrue(mdStr.contains("## 本课 AI 陪学记录"))
        assertTrue(mdStr.contains("#### Q1：保存主义和保护主义简答题怎么答？"))

        val docxOut = ByteArrayOutputStream()
        NoteExportEngine.exportToDocx(docxOut, note, includeAiStudyAppendix = true)
        var docXmlBytes: ByteArray? = null
        ZipInputStream(ByteArrayInputStream(docxOut.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    docXmlBytes = zis.readBytes()
                    break
                }
                entry = zis.nextEntry
            }
        }
        val bytes = requireNotNull(docXmlBytes)
        val parsedDoc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        assertEquals("w:document", parsedDoc.documentElement.tagName)
        val xmlStr = bytes.toString(Charsets.UTF_8)
        assertTrue(xmlStr.contains("本课 AI 陪学记录"))
        assertTrue(xmlStr.contains("期末考题拆解"))
        assertTrue(xmlStr.contains("核心得分点"))
    }

    @Test
    fun latexMathParserAndMarkdownExportHandleDisplayInlineAndSkipCurrencyPrices() {
        val md = """
            ### 一、方差与二次公式
            标准差满足 $\alpha + \beta = 1$，但商品价格从 $100 涨到了 $200 不应被误判为公式。

            $$
            x = \frac{-b \pm \sqrt{b^2 - 4ac}}{2a}
            $$

            $$\sum_{i=1}^{n} x_i^2$$
        """.trimIndent()

        val blocks = NoteExportEngine.parseMarkdownBlocks(md)
        val formulas = blocks.filterIsInstance<MdBlock.Formula>()
        assertEquals(2, formulas.size)
        assertTrue(formulas[0].latex.contains("\\frac"))
        assertTrue(formulas[1].latex.contains("\\sum"))

        val para = blocks.filterIsInstance<MdBlock.Paragraph>().first()
        assertTrue(para.spans.any { it.math && it.text.contains("α") && it.text.contains("β") })
        val fullParaText = para.spans.joinToString("") { it.text }
        assertTrue(fullParaText.contains("$100"))
        assertTrue(fullParaText.contains("$200"))

        val fracAst = LatexMathEngine.parse("""\frac{-b \pm \sqrt{b^2 - 4ac}}{2a}""")
        assertTrue(fracAst is MathNode.Frac)
        val matAst = LatexMathEngine.parse("""\begin{pmatrix} 1 & 2 \\ 3 & 4 \end{pmatrix}""")
        assertTrue(matAst is MathNode.Matrix)
        assertEquals(2, (matAst as MathNode.Matrix).rows.size)

        val readable = LatexMathEngine.toReadableUnicode("""\sum_{i=1}^{n} x_i^2""")
        assertTrue(readable.contains("∑"))
        assertTrue(readable.contains("²"))

        val note = ClassNote(
            id = "n_math",
            courseName = "概率统计",
            title = "公式测试",
            createdAtText = "2026-12-01",
            room = "A101",
            summaryMarkdown = md
        )
        val plain = NoteExportEngine.toCleanPlainText(note)
        assertTrue(plain.contains("±"))
        assertTrue(plain.contains("√"))
        assertTrue(plain.contains("∑"))
        assertFalse(plain.contains("\\frac"))
    }

    @Test
    fun extractHeadingTocAndCollectAllClozeKeysIdentifyHeadingsAndBoldTargets() {
        val md = """
            ## 一、核心框架
            - **保存主义**主张原生态荒野保护
            - **保护主义**强调可持续利用
            ### 二、对比表
            | 流派 | 主张 |
            |---|---|
            | 浪漫主义 | 推崇**荒野美学** |
        """.trimIndent()
        val blocks = NoteExportEngine.parseMarkdownBlocks(md)
        val toc = extractHeadingToc(blocks)
        assertEquals(2, toc.size)
        assertEquals("一、核心框架", toc[0].second)
        assertEquals("二、对比表", toc[1].second)

        val clozeKeys = collectAllClozeKeys(blocks)
        assertEquals(3, clozeKeys.size)
    }

    @Test
    fun groupTranscriptByTimeIntervalsCompressesHundredsOfSegmentsUnderOneHundred() {
        // 模拟 45 分钟课程共 300 句短句逐字稿（每 9 秒一句）
        val class45m = (0 until 300).map { i ->
            TranscriptSegment(timeSec = i * 9, text = "第${i}句课程讲解内容。")
        }
        val res45m = NoteExportEngine.groupTranscriptByTimeIntervals(class45m)
        assertEquals(60, res45m.intervalSec)
        assertTrue("Expected < 100 groups, got ${res45m.blocks.size}", res45m.blocks.size in 40..50)
        assertEquals(300, res45m.blocks.sumOf { it.segments.size })
        assertTrue(res45m.blocks.first().combinedText.contains("第0句课程讲解内容。"))
        assertTrue(res45m.blocks.last().combinedText.contains("第299句课程讲解内容。"))

        // 模拟 150 分钟多段合并超长课程共 650 句
        val classLong = (0 until 650).map { i ->
            TranscriptSegment(timeSec = i * 14, text = "片段$i")
        }
        val resLong = NoteExportEngine.groupTranscriptByTimeIntervals(classLong)
        assertTrue(resLong.intervalSec >= 120)
        assertTrue("Expected <= 75 groups, got ${resLong.blocks.size}", resLong.blocks.size <= 75)
        assertEquals(650, resLong.blocks.sumOf { it.segments.size })

        // 模拟无时间戳的 200 句文本回退分段
        val noTimestamps = (0 until 200).map { i ->
            TranscriptSegment(timeSec = 0, text = "无时间戳句$i")
        }
        val resFlat = NoteExportEngine.groupTranscriptByTimeIntervals(noTimestamps)
        assertTrue(resFlat.blocks.size in 10..45)
        assertEquals(200, resFlat.blocks.sumOf { it.segments.size })
    }

    @Test
    fun exportToDocxAppliesCustomHighlightColorAndFallsBackSafely() {
        val note = ClassNote(
            id = "n-color",
            courseName = "高数",
            title = "泰勒公式笔记",
            createdAtText = "12-06",
            room = "A101",
            durationSec = 100,
            summaryMarkdown = "# 一、核心展开式\n\n| 项 | 系数 |\n| --- | --- |\n| x^2 | 1/2 |"
        )
        fun readDocXml(hex: String): String {
            val out = ByteArrayOutputStream()
            NoteExportEngine.exportToDocx(out, note, highlightColorHex = hex)
            ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name == "word/document.xml") {
                        return zis.readBytes().toString(Charsets.UTF_8)
                    }
                }
            }
            return ""
        }
        val amberXml = readDocXml("#D97706")
        assertTrue(amberXml.contains("w:val=\"D97706\""))
        assertFalse(amberXml.contains("w:val=\"1D4ED8\""))
        assertFalse(amberXml.contains("w:val=\"1E3A8A\""))

        val defaultXml = readDocXml("invalid-hex")
        assertTrue(defaultXml.contains("w:val=\"1D4ED8\""))
        assertTrue(defaultXml.contains("w:val=\"1E3A8A\""))
    }

    @Test
    fun parseMarkdownBlocksAndExportSeparateLectureRecordVsSummaryOutlineWithSlides() {
        val note = ClassNote(
            id = "n_record_slides",
            courseName = "土地资源学",
            title = "地籍调查",
            createdAtText = "2026-12-11 08:00",
            room = "2-135",
            summaryMarkdown = "# 核心概念\n\n**权属调查** 包括界址认定。\n\n![误插提纲图](slide://att_1)",
            lectureRecordMarkdown = "# 课堂过程\n\n[03:20] 老师展示地籍权属图。\n\n![权属图示例](slide://att_1)\n\n[03:45] 接着讲解界址点精度要求。",
            attachments = listOf(
                SlideAttachment(
                    id = "att_1",
                    timeSec = 200,
                    imagePath = "",
                    caption = "地籍权属界址示意图",
                    timeSourceTag = "问答拍照归档",
                    visionAnalysis = "展示了宗地编号、界址点与邻宗关系。"
                )
            )
        )

        val blocks = NoteExportEngine.parseMarkdownBlocks(note.lectureRecordMarkdown)
        assertTrue(blocks.any { it is MdBlock.SlideImage && it.slideId == "att_1" && it.caption == "权属图示例" })

        // 背诵提纲导出：不包含任何图片标签与图片解读
        val outlineTxt = NoteExportEngine.toCleanPlainText(note, target = ExportDocumentTarget.SUMMARY_OUTLINE)
        assertTrue(outlineTxt.contains("权属调查"))
        assertFalse(outlineTxt.contains("课堂过程"))
        assertFalse(outlineTxt.contains("图片标签"))
        assertFalse(outlineTxt.contains("展示了宗地编号"))
        assertFalse(outlineTxt.contains("slide://att_1"))

        val outlineMdOut = ByteArrayOutputStream()
        NoteExportEngine.exportToMarkdown(outlineMdOut, note, target = ExportDocumentTarget.SUMMARY_OUTLINE)
        val outlineMd = outlineMdOut.toString(Charsets.UTF_8.name())
        assertFalse(outlineMd.contains("slide://att_1"))
        assertFalse(outlineMd.contains("图片解读"))

        // 课堂记录单独导出：保留时间戳，并附带图片标签与图片解读
        val recordTxt = NoteExportEngine.toCleanPlainText(
            note,
            includeTimestampsInBody = true,
            target = ExportDocumentTarget.LECTURE_RECORD
        )
        assertTrue(recordTxt.contains("课堂过程"))
        assertTrue(recordTxt.contains("[03:20]"))
        assertTrue(recordTxt.contains("[图片标签]"))
        assertTrue(recordTxt.contains("权属图示例"))
        assertTrue(recordTxt.contains("展示了宗地编号、界址点与邻宗关系"))
        assertFalse(recordTxt.contains("核心概念"))

        val recordDocx = ByteArrayOutputStream()
        NoteExportEngine.exportToDocx(
            recordDocx,
            note,
            includeTimestampsInBody = true,
            target = ExportDocumentTarget.LECTURE_RECORD
        )
        var docXml = ""
        ZipInputStream(ByteArrayInputStream(recordDocx.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "word/document.xml") {
                    docXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
            }
        }
        assertTrue(docXml.contains("课堂记录"))
        assertTrue(docXml.contains("图片标签"))
        assertTrue(docXml.contains("展示了宗地编号"))
    }
}
