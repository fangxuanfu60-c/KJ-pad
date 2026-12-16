package com.kejipad.app.ui.notes

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kejipad.app.data.AppRepository
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.isKnowledgeNote
import com.kejipad.app.model.knowledgeSummary
import com.kejipad.app.model.knowledgeTranscript
import com.kejipad.app.model.PendingTranscriptionJob
import com.kejipad.app.model.SemesterData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.io.File

data class KnowledgeNoteEntry(
    val semesterId: String,
    val semesterName: String,
    val note: ClassNote
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class NotesViewModel : ViewModel() {

    private val _selectedSemesterFilterId = MutableStateFlow("")
    val selectedSemesterFilterId: StateFlow<String> = _selectedSemesterFilterId.asStateFlow()

    private val _filterCourse = MutableStateFlow("全部")
    val filterCourse: StateFlow<String> = _filterCourse.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedNoteId = MutableStateFlow("")
    val selectedNoteId: StateFlow<String> = _selectedNoteId.asStateFlow()

    private val _mobileShowDetail = MutableStateFlow(false)
    val mobileShowDetail: StateFlow<Boolean> = _mobileShowDetail.asStateFlow()

    private val _jointStudyCourse = MutableStateFlow<String?>(null)
    val jointStudyCourse: StateFlow<String?> = _jointStudyCourse.asStateFlow()

    val semesters: StateFlow<List<SemesterData>> = AppRepository.semesters
    val activeSemester: StateFlow<SemesterData> = AppRepository.activeSemester
    val pendingJobs: StateFlow<List<PendingTranscriptionJob>> = AppRepository.pendingJobs

    val scopedEntries: StateFlow<List<KnowledgeNoteEntry>> = combine(
        AppRepository.semesters,
        AppRepository.activeSemester,
        _selectedSemesterFilterId
    ) { allSemesters, active, filterSemId ->
        val effectiveSemId = filterSemId.ifBlank { active.id }
        if (effectiveSemId == "ALL") {
            allSemesters.flatMap { sem -> sem.notes.filter { it.isKnowledgeNote() }.map { KnowledgeNoteEntry(sem.id, sem.name, it) } }
        } else {
            val targetSem = allSemesters.firstOrNull { it.id == effectiveSemId } ?: active
            targetSem.notes.filter { it.isKnowledgeNote() }.map { KnowledgeNoteEntry(targetSem.id, targetSem.name, it) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var appContext: Context? = null

    fun attachContext(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private val ftsMatchedIds: StateFlow<Pair<String, Set<String>>?> = combine(
        _searchQuery.debounce(180L),
        AppRepository.semesters
    ) { query, all ->
        query.trim() to all
    }.flatMapLatest { (q, _) ->
        flow {
            val ctx = appContext
            if (q.isBlank() || ctx == null) {
                emit(null)
            } else {
                emit(q to AppRepository.searchNoteIds(ctx, q))
            }
        }.flowOn(Dispatchers.IO)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val filteredEntries: StateFlow<List<KnowledgeNoteEntry>> = combine(
        scopedEntries,
        _filterCourse,
        _searchQuery,
        ftsMatchedIds
    ) { entries, course, query, ftsMatches ->
        val q = query.trim()
        entries.filter { entry ->
            val matchCourse = course == "全部" || entry.note.courseName == course
            val matchQuery = when {
                q.isBlank() -> true
                ftsMatches?.first == q && entry.note.id in ftsMatches.second -> true
                else -> entry.note.courseName.contains(q, ignoreCase = true) ||
                    entry.note.title.contains(q, ignoreCase = true) ||
                    entry.note.knowledgeSummary().contains(q, ignoreCase = true) ||
                    entry.note.lectureRecordMarkdown.contains(q, ignoreCase = true) ||
                    entry.note.classAffairsMarkdown.contains(q, ignoreCase = true) ||
                    entry.note.knowledgeTranscript().any { it.text.contains(q, ignoreCase = true) }
            }
            matchCourse && matchQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val audioExistsMap: StateFlow<Map<String, Boolean>> = scopedEntries
        .flatMapLatest { entries ->
            flow {
                val result = entries.associate { entry ->
                    val path = entry.note.audioPath
                    entry.note.id to (path.isNotBlank() && File(path).exists())
                }
                emit(result)
            }.flowOn(Dispatchers.IO)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun selectSemester(semesterId: String) {
        _selectedSemesterFilterId.value = semesterId
        _filterCourse.value = "全部"
        _jointStudyCourse.value = null
    }

    fun selectCourseFilter(course: String) {
        _filterCourse.value = course
        if (course == "全部") {
            _jointStudyCourse.value = null
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectNote(noteId: String, showMobileDetail: Boolean = false) {
        _jointStudyCourse.value = null
        _selectedNoteId.value = noteId
        if (showMobileDetail) {
            _mobileShowDetail.value = true
        }
    }

    fun openNoteById(noteId: String) {
        if (noteId.isBlank()) return
        _selectedSemesterFilterId.value = "ALL"
        _filterCourse.value = "全部"
        _searchQuery.value = ""
        _jointStudyCourse.value = null
        _selectedNoteId.value = noteId
        _mobileShowDetail.value = true
    }

    fun setMobileShowDetail(show: Boolean) {
        _mobileShowDetail.value = show
    }

    fun setJointStudyCourse(course: String?) {
        _jointStudyCourse.value = course
    }

    fun ensureValidSelection(entries: List<KnowledgeNoteEntry>) {
        if (entries.isEmpty()) return
        val cur = _selectedNoteId.value
        if (cur.isBlank() || entries.none { it.note.id == cur }) {
            _selectedNoteId.value = entries.first().note.id
        }
    }
}
