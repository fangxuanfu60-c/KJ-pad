package com.kejipad.app

import com.kejipad.app.ui.notes.*
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.*
import com.kejipad.app.storage.AudioSegmentMerger
import org.junit.Assert.*
import org.junit.Test

class LectureTasksTest {
    private fun stage(action:String, pending:Boolean=false, failed:Boolean=false, batch:Long=1L) =
        Stage(batch,"n","课程",action,"",pending,failed,emptyList(),"",false)

    @Test fun cleaningHistoryPreservesPendingAndDoesNotRetryTranscriptionAsQuiz() {
        val ended = LectureTasks(listOf(stage(TRANSCRIBE,failed=true)),setOf("1:n"))
        assertTrue(ended.latest.isEmpty())
        assertTrue(ended.retryPlans(ended.reports).isEmpty())
        val active = LectureTasks(listOf(stage(TRANSCRIBE,pending=true)),setOf("1:n"))
        assertTrue("n" in active.busy && active.latest["n"]!!.pending)
    }

    @Test fun sameLectureCannotBeQueuedTwice() {
        val a = Plan("a",listOf(QUIZ))
        val b = Plan("b",listOf(DOC,QUIZ))
        assertEquals(listOf(b),availablePlans(listOf(a,b,b),setOf("a")))
        val merge = Plan("new",listOf(MERGE,DOC),listOf("a","b"))
        assertEquals(listOf(merge),availablePlans(listOf(merge,a,b),emptySet()))
        assertTrue(availablePlans(listOf(merge),setOf("b")).isEmpty())
    }

    @Test fun countsLecturesNotStepsAndRetriesOnlyFailedSteps() {
        val tasks = LectureTasks(listOf(stage(DOC),stage(QUIZ,failed=true)))
        assertEquals(1,tasks.reports.size)
        assertEquals(listOf(Plan("n",listOf(QUIZ))),tasks.retryPlans(tasks.reports))
        val replaced = LectureTasks(listOf(stage(DOC),stage(QUIZ,failed=true),stage(QUIZ,batch=2L)))
        assertTrue(replaced.retryPlans(replaced.reports).isEmpty())
        val both = LectureTasks(listOf(stage(QUIZ,failed=true),stage(DOC,failed=true)))
        assertEquals(listOf(DOC,QUIZ),both.retryPlans(both.reports).single().steps)
    }

    @Test fun pendingMergeProtectsOriginalsAndNeverReplaysAudioOnRetry() {
        val merge = stage(MERGE,pending=true).copy(sources=listOf("a","b"))
        val active = LectureTasks(listOf(merge,stage(DOC,pending=true)))
        assertEquals(setOf("a","b","n"),active.busy)
        val later = LectureTasks(listOf(merge.copy(pending=false),stage(DOC,failed=true)))
        assertEquals(listOf(DOC),later.retryPlans(later.reports).single().steps)
    }

    @Test fun mergeOnlyCommitsIfBothOriginalsAreUnchanged() {
        val first = ClassNote("a","课","上","","",classAffairsMarkdown="作业")
        val second = first.copy(id="b",title="下",classAffairsMarkdown="通知")
        val sources = listOf(first,second)
        val sem = SemesterData("s","秋季",notes=sources)
        val output = AudioSegmentMerger.mergeClassNotesPure(sources,"n")
        assertTrue("作业" in output.classAffairsMarkdown && "通知" in output.classAffairsMarkdown)
        val result = AppRepository.mergedSemester(sem,sources,output,true)!!
        assertEquals(listOf(output),result.notes)
        assertEquals(2,result.deletedNotes.size)
        assertEquals(3,AppRepository.mergedSemester(sem,sources,output,false)!!.notes.size)
        assertNull(AppRepository.mergedSemester(sem,listOf(first.copy(title="改"),second),output,true))
        assertNull(AppRepository.mergedSemester(result,sources,output,true))
    }
}
