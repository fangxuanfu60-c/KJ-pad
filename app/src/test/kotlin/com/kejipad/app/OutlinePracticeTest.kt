package com.kejipad.app

import com.kejipad.app.ui.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class OutlinePracticeTest {
    private fun parse(s:String, id:String="a") = OutlinePractice.parse(id,"课程","某讲",s)
    private val line = "- **概念**：定义与关系"
    @Test fun onlyTeaching() {
        val p = parse("## 作业要求\n$line\n### 细节\n$line\n## 教学\n$line\n## 案例\n- 范围：298 平方公里")
        assertEquals(listOf(false,true), p.map { it.example })
        assertEquals("概念",p.first().topic)
    }
    @Test fun separateDeadlinesFromPrinciples() {
        val pts = parse("# 课程 · 案例汇报评分标准与开题审查\n## 考核评价权重结构\n$line\n## 研究方法\n$line")
        assertEquals(1,pts.size)
        assertTrue(pts.single().example)
        assertTrue(parse("## 考核进度与备考安排\n- 考试定档：下周五").isEmpty())
    }
    @Test fun sharedScopeIndependentScores() {
        val pool = (1..18).map { parse("- 术语$it：对应内容$it").single() }
        val d = LocalDate.of(2026,12,12)
        val scores = pool.associate { ChoicePractice.progressKey(it,true) to ReviewStep(1,d.plusDays(1)) }
        assertEquals(pool,OutlinePractice.queue(pool,scores,0,d))
        pool.forEach { p ->
            val q = ChoicePractice.question(p,pool,5)
            assertEquals(4,q.options.distinct().size)
            assertEquals(p.topic,q.options[q.correct])
            assertEquals(p.key,ChoicePractice.progressKey(p,false))
        }
    }
    @Test fun onePointStillHasChoice() {
        val p = parse(line).single()
        val q = ChoicePractice.question(p,listOf(p),4)
        assertTrue(q.options.size >= 2)
        assertEquals(p.topic,q.options[q.correct])
    }
    @Test fun stableKeys() {
        val key = parse(line).single().key
        assertEquals(key,parse("$line\n$line").single().key)
        assertNotEquals(key,parse(line,"b").single().key)
        assertNotEquals(key,parse(line+"变化").single().key)
    }
    @Test fun table() {
        val p = parse("|概念|特点|\n|---|---|\n|边界|限定范围|").single()
        assertEquals("特点：限定范围",p.text)
    }
    @Test fun noFallback() {
        assertTrue(parse("生成失败：请重新生成").isEmpty())
        assertTrue(parse("~~~\n$line\n~~~").isEmpty())
    }
    @Test fun completeAndDue() {
        val pts = (1..12).map { parse(line,"$it").single() }
        val d = LocalDate.of(2026,12,12)
        val m = mapOf(pts[0].key to ReviewStep(0,d.plusDays(1)),pts[1].key to ReviewStep(2,d))
        assertEquals(pts.drop(2)+pts[1], OutlinePractice.queue(pts,m,0,d))
        assertEquals(pts.take(1), OutlinePractice.queue(pts,m,1,d))
        assertEquals(pts, OutlinePractice.queue(pts+pts,m,2,d))
    }
}
