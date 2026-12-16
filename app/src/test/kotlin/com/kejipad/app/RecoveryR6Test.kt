package com.kejipad.app

import com.kejipad.app.model.*
import com.kejipad.app.ui.LectureRange
import com.kejipad.app.ui.requestedPointCount
import com.kejipad.app.data.AppRepository
import com.kejipad.app.ai.LectureParts
import org.junit.Test
import org.junit.Assert.*

class RecoveryR6Test {
    private val note = ClassNote("x","课","旧","2026-10-11","",lessonDate="2026-09-08")

    @Test fun preserveBothVersions() {
        val sem = SemesterData("sem","学期",notes=listOf(note.copy(title="新")),deletedNotes=listOf(note))
        val items = AppRepository.restoreNoteFromTrashPure(listOf(sem),"x").single().notes
        assertEquals("新",items.single { it.id == "x" }.title)
        assertEquals(2,items.map { it.id }.distinct().size)
    }
    @Test fun protectedPathsIncludeAliases() {
        val paths = AppRepository.unreferencedAudio(listOf("x.m4a","b.m4a",""),listOf("./x.m4a"))
        assertEquals(setOf(java.io.File("b.m4a").canonicalPath),paths)
    }
    @Test fun periodFollowsLesson() {
        val r = LectureRange(weeks=1..1)
        assertTrue(r.contains(note,"2026-09-07"))
        assertTrue(r.contains(note.copy(lessonDate="",createdAtText="2026-9-8 10:00"),"2026-09-07"))
    }
    @Test fun emptyResponseNotReused() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        try {
            val parts = LectureParts(dir)
            assertEquals("",parts.loadOrGenerate("a","b","c",true){ "" })
            assertEquals("ok",parts.loadOrGenerate("a","b","c",true){ "ok" })
            assertEquals("ok",parts.loadOrGenerate("a","b","c",true){ error("duplicate") })
        } finally { dir.deleteRecursively() }
    }
    @Test fun correctedDeadlinesStayDistinct() {
        fun update(n:ClassNote,day:String) = n.copy(lectureRecordMarkdown="正文\n<!-- CLASS_AFFAIRS_START -->周"+day+"提交<!-- CLASS_AFFAIRS_END -->").organized()
        val corrected = update(update(note,"五"),"一")
        assertEquals(corrected,update(corrected,"一"))
        assertTrue(affairsForReading(corrected.classAffairsMarkdown).contains("多个提交日期"))
    }
    @Test fun quantity() {
        assertEquals(12,requestedPointCount("列出十二项要求"))
        assertEquals(20,requestedPointCount("简述二十种要素"))
        assertEquals(3,requestedPointCount("说明三阶段"))
        assertNull(requestedPointCount("2026年有哪些要求"))
    }
}
