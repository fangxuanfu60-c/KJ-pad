package com.kejipad.app

import com.kejipad.app.model.*
import com.kejipad.app.ui.StudyPlan
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StudyPlanTest {
    private val day = LocalDate.of(2026,12,7)
    private val course = CourseItem("1","地理","教师","教室",0,"1",startTime="08:00",endTime="09:00")
    private val sem = SemesterData("a","秋",startDate=day.toString(),courses=listOf(course))

    @Test fun ongoingThenNextWeek() {
        assertEquals(day,StudyPlan.agenda(sem,emptySet(),day.atTime(8,30)).first().day)
        assertEquals(day.plusDays(7),StudyPlan.agenda(sem,emptySet(),day.atTime(9,0)).first().day)
    }
    @Test fun holidayAndSkip() {
        assertTrue(StudyPlan.agenda(sem.copy(courses=listOf(course.copy(skippedWeeks=setOf(2)))),
            setOf(day.toString()), day.atStartOfDay()).isEmpty())
    }
    @Test fun beforeTermAndOddWeeks() {
        val odd = sem.copy(courses=listOf(course.copy(weekType=WeekType.ODD)))
        assertEquals(day,StudyPlan.agenda(odd,emptySet(),day.minusDays(7).atStartOfDay()).single().day)
        assertEquals(day.plusDays(14),StudyPlan.agenda(odd,emptySet(),day.plusDays(7).atStartOfDay()).single().day)
    }
    @Test fun reviewIntervals() {
        assertEquals(day.plusDays(3),StudyPlan.next(0,true,day).due)
        assertEquals(day.plusDays(30),StudyPlan.next(4,true,day).due)
        assertEquals(day.plusDays(1),StudyPlan.next(3,false,day).due)
        assertEquals(0,StudyPlan.next(3,false,day).level)
    }
    @Test fun onlyCompletedQa() {
        val q=InClassQaEntry("a",0,"什么是空间自相关？",answerMarkdown="回答")
        val n=ClassNote("n","数学","标题","","",aiQaRecords=listOf(q,q.copy(id="short",question="这是什么"),q.copy(id="b",isStreaming=true),
            q.copy(id="c",errorMsg="error"),q.copy(id="d",answerMarkdown="")),
            aiStudySessions=listOf(AiStudySession("s","","",listOf(q))))
        assertEquals("n:a",StudyPlan.recalls(listOf(n)).single().key)
    }
    @get:org.junit.Rule val folder = org.junit.rules.TemporaryFolder()
    @Test fun materialCopyPreservesNamesAndOriginals() {
        val dir = folder.newFolder("study")
        val store = com.kejipad.app.storage.HandoutImport
        val one = store.store("first".byteInputStream(),dir,"第一讲.pdf")
        val two = store.store("second".byteInputStream(),dir,"第一讲.pdf")
        assertEquals("第一讲 (2).pdf", two.name)
        assertEquals("first",one.readText())
        assertEquals("second",two.readText())
        assertTrue(runCatching { store.store("".byteInputStream(),dir,"empty.pdf") }.isFailure)
        assertTrue(runCatching { store.store("test".byteInputStream(),dir,"bad.exe") }.isFailure)
        assertEquals(2,dir.listFiles()!!.size)
    }
}
