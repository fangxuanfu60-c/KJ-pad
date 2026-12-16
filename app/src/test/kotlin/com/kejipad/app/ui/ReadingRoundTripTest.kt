package com.kejipad.app.ui

import com.kejipad.app.data.AppRepository
import com.kejipad.app.ui.components.formulaStages
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ReadingRoundTripTest {
    @Test fun oldAndNewSourcesKeepTheirMeaningAndOrder() {
        val turns = JSONArray()
        for (key in listOf("old", "free", "joint")) {
            val row = JSONObject().put("id", key).put("question", "原问题")
            if (key == "free") row.put("sourceNoteIds", JSONArray())
            if (key == "joint") row.put("sourceNoteIds", JSONArray().put("s2").put("s1").put("s3"))
            turns.put(row)
        }
        val session = JSONObject().put("id", "s").put("title", "测试").put("turns", turns)
        val note = AppRepository.jsonToNote(JSONObject().put("id","local").put("aiStudySessions", JSONArray().put(session)))
        val saved = note.aiStudySessions.single().turns
        assertNull(saved[0].sourceNoteIds)
        assertEquals(emptyList<String>(), saved[1].sourceNoteIds)
        assertEquals(listOf("s2","s1","s3"), saved[2].sourceNoteIds)
    }

    @Test fun shortOrAmbiguousMatchesAreNotNavigable() {
        val blocks = listOf("土地资源管理学", "土地资源管理专业")
        assertNull(uniqueExcerptIndex("土地资源管理", blocks))
        assertNull(uniqueExcerptIndex("资源", blocks))
        assertNull(uniqueExcerptIndex("不存在的句子", blocks))
        assertEquals(0, uniqueExcerptIndex("土地资源，管理学。", blocks))
    }

    @Test fun revealOnlyCompletedStepsOfAnExistingEquality() {
        assertEquals(listOf("a = b", "a = b = c"), formulaStages("a = b = c"))
        assertEquals(listOf("x = \\frac{a=b}{c}", "x = \\frac{a=b}{c} = y"), formulaStages("x = \\frac{a=b}{c} = y"))
        for (input in listOf("x = y", "a = (b", "a >= b = c", "a = b = ", "x = \\begin{align}a=b\\end{align}")) {
            assertTrue(formulaStages(input).isEmpty())
        }
    }
}
