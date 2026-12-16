package com.kejipad.app

import com.kejipad.app.ai.pauseBoundary
import com.kejipad.app.export.NoteExportEngine
import com.kejipad.app.model.*
import com.kejipad.app.ui.*
import java.io.File
import java.time.LocalDateTime
import java.util.zip.ZipFile
import org.junit.Assert.*
import org.junit.Test

class ReleaseWorkflowTest {
    private val note = ClassNote("note", "规划", "第一讲", "", "")
    @Test fun tutorSeesSameLetters() {
        val options = listOf("分类口径不一致","调查周期过长","改变土地所有权","遥感分辨率不足")
        for (offset in 0..3) {
            val order = options.drop(offset) + options.take(offset)
            val q = principleExample().first { it.questionType == StudyQuestionType.CHOICE }.copy(
                options = order, correctIndex = order.indexOf(options.first()), optionReasons = order.map { "依据$it" })
            val text = buildInlineQuestionContext(q,note)
            order.forEachIndexed { i,v ->
                val tag = if (v == options.first()) "(正确)" else "(干扰)"
                assertTrue("${'A'+i}. $v $tag — 依据$v" in text)
            }
        }
    }

    @Test fun manualOnly() {
        fun turn(id:String, saved:Boolean) = InClassQaEntry(id,0,"问题",answerMarkdown="结论$id",savedInRecorder=saved)
        val a = turn("A",true)
        val n = note.copy(aiStudySessions=listOf(AiStudySession("s","","",listOf(a,turn("B",false),turn("C",false),a))))
        assertEquals("",savedAnswers(n,AppSettings()))
        assertEquals(listOf("结论A"), Regex("结论[A-C]").findAll(savedAnswers(n,AppSettings(includeSavedRecorderQa=true))).map { it.value }.toList())
    }

    @Test fun lessonsAreSeparate() {
        val a = CourseItem("a","规划","","",0,"1",startTime="08:00",endTime="09:00")
        val b = a.copy(id="b",startTime="09:00",endTime="10:00")
        val first = "2026-09-07"
        val n = note.copy(scheduleCourseId="a",lessonDate=first)
        fun count(item:CourseItem,w:Int) = lessonNotes(listOf(n),listOf(a,b),first,w,item).size
        assertEquals(1,count(a,1))
        assertEquals(0,count(a,2))
        assertEquals(0,count(b,1))
    }

    @Test fun silenceBoundary() {
        val audio = FloatArray(3000){0.6f}
        audio.fill(0f,2200,2260)
        assertTrue(pauseBoundary(audio,0,2500,100) in 2200..2259)
        assertEquals(3000,pauseBoundary(audio,2240,2500,100))
    }

    @Test fun examIsOrderedAndNamed() {
        assertEquals("规划_本周_自测卷含解析_20261214_080000",ReviewPaper.filename("规划","本周",0,LocalDateTime.of(2026,12,14,8,0)))
        val f=File.createTempFile("exam",".docx")
        try {
            ReviewPaper.write(f,"规划",principleExample(),false,0,true,true)
            val xml=ZipFile(f).use { it.getInputStream(it.getEntry("word/document.xml")).bufferedReader().readText() }
            val (exam,key)=xml.split("<w:pageBreakBefore/>")
            for (s in listOf(exam,key)) {
                assertTrue("满分 15 分" in s && "一、单项选择题" in s && "二、填空题" in s && "三、简答题" in s)
            }
            assertTrue("姓名" in exam && "学号" in exam && "正确答案" !in exam && "正确答案" in key)
        } finally { f.delete() }
    }

    @Test fun cleanSlide() {
        val sample = "### **示意图**\n```chart\nSECRET_CONFIG\n```"
        val text = NoteExportEngine.analysisPreview(sample)
        assertTrue("示意图" in text && "SECRET_CONFIG" !in text && "**" !in text)
    }

    @Test fun separateDataBlocks() {
        fun request(on:Boolean) = com.kejipad.app.ai.AiPromptCatalog.buildSharedDualLecturePrompts(
            "规划","","","本节课内容",AppSettings(includeSavedRecorderQa=on),"课件资料","手动答案"
        ).sharedSystemPrompt
        assertFalse("手动答案" in request(false))
        assertTrue("手动答案" in request(true) && "SAVED_INCLASS_QA" in request(true))
    }

    @Test fun noteStyles() {
        val file = File.createTempFile("note",".docx")
        try {
            for (kind in listOf("accent","marker","underline")) {
                val style = NoteExportEngine.ReadingStyle("315AC4",true,1.2f,1.18f,kind, paper="FAF7F0")
                file.outputStream().use {
                    NoteExportEngine.exportToDocx(it,note.copy(summaryMarkdown="含有**重点**的正文"),reading=style)
                }
                val xml=ZipFile(file).use { it.getInputStream(it.getEntry("word/document.xml")).bufferedReader().readText() }
                assertTrue("FAF7F0" in xml && "Noto Serif SC" in xml && "重点" in xml)
                assertTrue(if (kind=="marker") style.markerFill in xml else "315AC4" in xml)
                assertEquals(kind=="underline", "<w:u " in xml)
            }
        } finally { file.delete() }
    }
}
