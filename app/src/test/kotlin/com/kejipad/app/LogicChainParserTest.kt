package com.kejipad.app.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicChainParserTest {

    @Test
    fun parsesMultiModuleNestedTreeWithLeadContextAndFormulaLine() {
        val raw = """
上节课：建设用地总量预测（时间序列 / BP神经网络 / 模糊方法）
   │
   ▼
模块一：耕地保有量预测
   ├─ 需求端：人口 × 人均粮食需求 ÷ 单产 × 复种指数 × 粮作比
   ├─ 减少端：建设占用 + 农业结构调整 + 灾毁
   └─ 平衡：保有量 = 现状 - 减少 + 补充 → 结合上级管控目标调整
   │
   ▼
模块二：三类空间总量确定
   建设用地总量 + 耕地保有量 → 生态空间 ≈ 全域面积 - 前两者
   │
   ▼
模块四：规划实施评估
   ├─ 定位：中期评估 + 末期评估 → 动态维护
   └─ 指标体系：新发展理念（创新·协调·绿色·开放·共享）+ 安全
   │    ├─ 6个一级指标 / 18个二级指标 / 101个具体指标
   │    └─ 预期性 vs 约束性
        """.trimIndent()

        val steps = LogicChainParser.parseIfAsciiLogicTree(raw, "")
        assertNotNull(steps)
        assertEquals(4, steps!!.size)

        assertEquals("上节课", steps[0].badge)
        assertTrue(steps[0].title.startsWith("建设用地总量预测"))
        assertTrue(steps[0].items.isEmpty())

        assertEquals("模块一", steps[1].badge)
        assertEquals("耕地保有量预测", steps[1].title)
        assertEquals(3, steps[1].items.size)
        assertEquals("需求端", steps[1].items[0].leadLabel)
        assertEquals(0, steps[1].items[0].depth)
        assertEquals("平衡", steps[1].items[2].leadLabel)

        assertEquals("模块二", steps[2].badge)
        assertEquals(1, steps[2].items.size)
        assertEquals("", steps[2].items[0].leadLabel)
        assertTrue(steps[2].items[0].text.contains("全域面积"))

        assertEquals("模块四", steps[3].badge)
        assertEquals(4, steps[3].items.size)
        assertEquals(0, steps[3].items[1].depth)
        assertEquals("指标体系", steps[3].items[1].leadLabel)
        assertEquals(1, steps[3].items[2].depth)
        assertEquals("", steps[3].items[2].leadLabel)
        assertTrue(steps[3].items[2].text.startsWith("6个一级指标"))
        assertEquals(1, steps[3].items[3].depth)
        assertEquals("预期性 vs 约束性", steps[3].items[3].text)
    }

    @Test
    fun parsesPureTreeWithoutTrunkArrowsAndIntegratesWithNoteExportEngine() {
        val md = """
### 知识模块与逻辑关系

```
核心架构
├─ 输入层：语音转写 + 课件识别
└─ 输出层：结构化讲义与题库
```
        """.trimIndent()

        val blocks = NoteExportEngine.parseMarkdownBlocks(md)
        val lc = blocks.filterIsInstance<MdBlock.LogicChain>().firstOrNull()
        assertNotNull(lc)
        assertEquals(1, lc!!.steps.size)
        assertEquals("01", lc.steps[0].badge)
        assertEquals("核心架构", lc.steps[0].title)
        assertEquals(2, lc.steps[0].items.size)
        assertEquals("输入层", lc.steps[0].items[0].leadLabel)
    }

    @Test
    fun doesNotMisclassifyRealCodeBlocks() {
        val py = """
def calc(x):
    # ├─ branch comment
    return x + 1
        """.trimIndent()
        assertNull(LogicChainParser.parseIfAsciiLogicTree(py, "python"))
        assertNull(LogicChainParser.parseIfAsciiLogicTree(py, ""))

        val sql = """
SELECT id, name
FROM courses
WHERE active = 1;
        """.trimIndent()
        assertNull(LogicChainParser.parseIfAsciiLogicTree(sql, "sql"))
        assertNull(LogicChainParser.parseIfAsciiLogicTree(sql, ""))

        val blocks = NoteExportEngine.parseMarkdownBlocks("```python\n$py\n```")
        assertTrue(blocks.filterIsInstance<MdBlock.LogicChain>().isEmpty())
        val para = blocks.filterIsInstance<MdBlock.Paragraph>().firstOrNull()
        assertNotNull(para)
        assertTrue(para!!.spans.single().code)
    }

    @Test
    fun doesNotSplitTimestampsOrUrlsAsLeadLabels() {
        val raw = """
课堂记录链
├─ 19:20 开始讲解耕地预测
└─ https://example.com/policy 参考标准
        """.trimIndent()

        val steps = LogicChainParser.parseIfAsciiLogicTree(raw, "")
        assertNotNull(steps)
        assertEquals("", steps!![0].items[0].leadLabel)
        assertTrue(steps[0].items[0].text.startsWith("19:20"))
        assertEquals("", steps[0].items[1].leadLabel)
        assertTrue(steps[0].items[1].text.startsWith("https://"))
    }

    @Test
    fun plainTextParagraphWithoutTreeGlyphsReturnsNull() {
        val plain = """
这是一段普通引用文本
    第二行缩进说明
        """.trimIndent()
        assertNull(LogicChainParser.parseIfAsciiLogicTree(plain, ""))
        assertNull(LogicChainParser.parseIfAsciiLogicTree("   ", ""))
    }
}
