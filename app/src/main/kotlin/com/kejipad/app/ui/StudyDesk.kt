package com.kejipad.app.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.StudyBankQuestion
import com.kejipad.app.model.StudyRating
import com.kejipad.app.model.StudyQuestionType
import com.kejipad.app.model.StudySpacing
import org.json.JSONObject
import java.time.LocalDate

/**
 * 学习台状态仓库：
 * - 正式 AI 题库持久化于 SQLite `study_question_bank`（KeJiDatabaseHelper v3）；
 * - 兼容保留旧版 SharedPreferences 内的本地兜底进度与提纲范围选择。
 */
internal class StudyStore(context: Context, val semester: String) {
    private val appContext = context.applicationContext
    private val data = context.getSharedPreferences("study_desk_v1", Context.MODE_PRIVATE)
    private val cardPrefix = "r:${semester.length}:$semester:"
    private val scopePrefix = "s:${semester.length}:$semester:"
    private val starPrefix = "star:${semester.length}:$semester:"

    private val navigation = context.getSharedPreferences("study_navigation_v1", Context.MODE_PRIVATE)
    private val prefix = semester.length.toString() + ":" + semester + ":"
    fun lastModule() = StudyQuestionType.fromWire(navigation.getString(prefix + "active", "").orEmpty())

    fun readTrack(type: StudyQuestionType, today: LocalDate) =
        StudyTrack.decode(navigation.getString(prefix + type.wire, null), today)

    fun saveTrack(type: StudyQuestionType, track: StudyTrack, today: LocalDate) {
        navigation.edit().putString(prefix + "active", type.wire)
            .putString(prefix + type.wire, track.encode(today)).apply()
    }

    val selection = mutableStateMapOf<String, Boolean>()
    val stages = mutableStateMapOf<String, ReviewStep>()
    val localStars = mutableStateMapOf<String, Boolean>()
    val bankQuestions = mutableStateListOf<StudyBankQuestion>()

    init {
        data.all.forEach { (key, raw) ->
            runCatching {
                when {
                    key.startsWith(scopePrefix) -> selection[key.removePrefix(scopePrefix)] = raw as Boolean
                    key.startsWith(starPrefix) -> localStars[key.removePrefix(starPrefix)] = raw as Boolean
                    key.startsWith(cardPrefix) -> {
                        val parts = raw.toString().split(',')
                        stages[key.removePrefix(cardPrefix)] =
                            ReviewStep(parts[0].toInt(), LocalDate.ofEpochDay(parts[1].toLong()))
                    }
                }
            }
        }
        reloadBank()
    }

    fun confirm(points: List<StudyPoint>, chosen: Set<String>) {
        val edit = data.edit()
        points.forEach { p ->
            val include = p.key in chosen
            selection[p.key] = include
            edit.putBoolean(scopePrefix + p.key, include)
        }
        edit.apply()
    }

    fun reloadBank() {
        val loaded = AppRepository.loadStudyBankQuestions(appContext, semester)
        bankQuestions.clear()
        bankQuestions.addAll(loaded.filter { !it.archived })
    }

    fun saveLectureBank(noteId: String, incoming: List<StudyBankQuestion>): Boolean {
        val ok = AppRepository.replaceNoteStudyBankQuestions(appContext, semester, noteId, incoming)
        if (ok) reloadBank()
        return ok
    }

    fun rateBankQuestion(q: StudyBankQuestion, rating: StudyRating, today: LocalDate) {
        if (q.isLocalFallback) {
            val cur = stages[q.id]?.level ?: 0
            val (nextLevel, nextDueDay) = StudySpacing.nextReview(cur, rating, today)
            data.edit().putString(cardPrefix + q.id, "$nextLevel,$nextDueDay").apply()
            stages[q.id] = ReviewStep(nextLevel, LocalDate.ofEpochDay(nextDueDay))
            return
        }
        val (nextLevel, nextDueDay) = StudySpacing.nextReview(q.reviewLevel, rating, today)
        AppRepository.updateStudyBankReview(appContext, q.id, nextLevel, nextDueDay)
        val idx = bankQuestions.indexOfFirst { it.id == q.id }
        if (idx >= 0) {
            bankQuestions[idx] = bankQuestions[idx].copy(
                reviewLevel = nextLevel,
                nextDueDay = nextDueDay,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun restoreQuestionReview(
        qId: String,
        prevReviewLevel: Int,
        prevNextDueDay: Long,
        prevUpdatedAt: Long,
        missesQuestion: StudyBankQuestion?,
        prevMisses: Set<String>,
        isLocalFallback: Boolean
    ) {
        if (isLocalFallback) {
            if (prevNextDueDay > 0L || prevReviewLevel > 0) {
                data.edit().putString(cardPrefix + qId, "$prevReviewLevel,$prevNextDueDay").apply()
                stages[qId] = ReviewStep(prevReviewLevel, LocalDate.ofEpochDay(prevNextDueDay))
            } else {
                data.edit().remove(cardPrefix + qId).apply()
                stages.remove(qId)
            }
        } else {
            AppRepository.updateStudyBankReview(appContext, qId, prevReviewLevel, prevNextDueDay)
            val idx = bankQuestions.indexOfFirst { it.id == qId }
            if (idx >= 0) {
                bankQuestions[idx] = bankQuestions[idx].copy(
                    reviewLevel = prevReviewLevel,
                    nextDueDay = prevNextDueDay,
                    updatedAt = prevUpdatedAt
                )
            }
        }
        if (missesQuestion != null && missesQuestion.rubricPoints.isNotEmpty()) {
            rememberMisses(missesQuestion, prevMisses)
        }
    }

    private fun missesKey(q: StudyBankQuestion) =
        "miss:$semester:" + q.noteId + ":" + q.questionType.wire + ":" + q.conceptName

    fun misses(q: StudyBankQuestion): Set<String> =
        data.getStringSet(missesKey(q), emptySet()).orEmpty().intersect(q.rubricPoints.toSet())

    fun rememberMisses(q: StudyBankQuestion, values: Set<String>) {
        data.edit().putStringSet(missesKey(q), values.toSet()).apply()
    }

    fun toggleStar(q: StudyBankQuestion) {
        val next = !q.starred
        if (q.isLocalFallback) {
            data.edit().putBoolean(starPrefix + q.id, next).apply()
            localStars[q.id] = next
            return
        }
        AppRepository.updateStudyBankFlags(appContext, q.id, starred = next)
        val idx = bankQuestions.indexOfFirst { it.id == q.id }
        if (idx >= 0) {
            bankQuestions[idx] = bankQuestions[idx].copy(starred = next)
        }
    }

    fun archiveOrDelete(q: StudyBankQuestion) {
        if (q.isLocalFallback) return
        AppRepository.updateStudyBankFlags(appContext, q.id, archived = true)
        bankQuestions.removeAll { it.id == q.id }
    }

    fun restoreArchived(q: StudyBankQuestion) {
        if (q.isLocalFallback) return
        AppRepository.updateStudyBankFlags(appContext, q.id, archived = false)
        reloadBank()
    }
}

@Composable
internal fun StudyDesk(
    active: Boolean,
    openNote: (String) -> Unit,
    openNoteAt: (String, Int?, String, String) -> Unit = { id, _, _, _ -> openNote(id) },
    jumpCourse: String = "",
    jumpNoteId: String = "",
    jumpQuestionId: String = "",
    jumpNonce: Int = 0,
    @Suppress("UNUSED_PARAMETER") openFolder: (String) -> Unit,
    navigate: (Int) -> Unit
) {
    val sem by AppRepository.activeSemester.collectAsState()
    val settings by AppRepository.settings.collectAsState()
    val context = LocalContext.current

    key(sem.id) {
        val store = remember { StudyStore(context.applicationContext, sem.id) }
        val revision by AppRepository.studyRevision.collectAsState()
        androidx.compose.runtime.LaunchedEffect(active, revision) { if (active) store.reloadBank() }
        val today by androidx.compose.runtime.produceState(LocalDate.now(), active) {
            while (active) {
                value = LocalDate.now()
                kotlinx.coroutines.delay(60_000L)
            }
        }
        val notes = remember(sem.notes) { sem.notes.sortedByDescending { it.createdAtText } }
        StudyWorkspace(
            semesterName = sem.name,
            notes = notes,
            store = store,
            settings = settings,
            today = today,
            active = active,
            openNote = openNote,
            openNoteAt = openNoteAt,
            jumpCourse = jumpCourse,
            jumpNoteId = jumpNoteId,
            jumpQuestionId = jumpQuestionId,
            jumpNonce = jumpNonce,
            openLibrary = { navigate(1) }
        )
    }
}
