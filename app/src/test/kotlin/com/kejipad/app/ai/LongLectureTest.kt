package com.kejipad.app.ai

import com.kejipad.app.service.canResumeRecording
import com.kejipad.app.model.splitAffairs
import com.kejipad.app.model.AppSettings
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking

class LongLectureTest {
    @Test fun reconstruct() {
        for (raw in listOf("讲解。".repeat(20000), "学".repeat(13999)+"🌷"+"长".repeat(14491),"甲".repeat(14001))) {
            val parts = lectureParts(raw)
            assertEquals(raw,parts.joinToString(""))
            assertTrue(parts.all { it.length <= 14511 && !it.last().isHighSurrogate() })
        }
    }
    @Test fun checkpointAfterFailure() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        try {
            val p = LectureParts(dir)
            p.loadOrGenerate("s","u","m") { "课堂记录" }
            assertThrows(IllegalStateException::class.java) { p.loadOrGenerate("s","u2","m") { error("timeout") } }
            assertEquals("课堂记录",LectureParts(dir).loadOrGenerate("s","u","m") { error("重复请求") })
            assertEquals("新内容",p.loadOrGenerate("s","u2","m") { "新内容" })
            assertEquals("换模型",p.loadOrGenerate("s","u","m2") { "换模型" })
        } finally { dir.deleteRecursively() }
    }
    @Test fun separateAffairs() {
        val (main,extra) = splitAffairs(assembleLecture(listOf("核心概念\n<!-- CLASS_AFFAIRS_START -->周五交图<!-- CLASS_AFFAIRS_END -->","第二个概念")))
        assertTrue("核心概念" in main && "第二个概念" in main && "周五" !in main && "周五" in extra)
    }
    @Test fun shortTranscriptIsNotSuccess() = runBlocking {
        val result = ClassroomAskClient.generateDualLectureDocuments("测试","","[03:00] 太短",emptyList(),AppSettings())
        assertTrue(result.recordResult.isFailure && result.summaryResult.isFailure)
    }
    @Test fun resumeOnlyRecentActiveSession() {
        assertTrue(canResumeRecording(10000,5000,12000,false))
        assertFalse(canResumeRecording(10000,5000,12000,true))
        assertFalse(canResumeRecording(10000,5000,9999,false))
        assertFalse(canResumeRecording(10000,0,12000,false))
        assertFalse(canResumeRecording(300000,5000,500000,false))
    }
}
