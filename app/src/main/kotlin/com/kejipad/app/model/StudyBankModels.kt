package com.kejipad.app.model

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

enum class StudyQuestionType(val wire: String, val label: String) {
    CLOZE("CLOZE", "理解填空"),
    CHOICE("CHOICE", "辨析选择"),
    SHORT_ANSWER("SHORT_ANSWER", "踩分背诵");

    companion object {
        fun fromWire(raw: String): StudyQuestionType = when (raw.trim().uppercase()) {
            "CLOZE" -> CLOZE
            "CHOICE" -> CHOICE
            "SHORT_ANSWER", "SHORT", "RECITE" -> SHORT_ANSWER
            else -> CLOZE
        }
    }
}

enum class StudyRating {
    FORGOT,
    PARTIAL,
    MASTERED
}

sealed interface ClozeSegment {
    data class Plain(val text: String) : ClozeSegment
    data class Blank(val index: Int, val answer: String, val hint: String) : ClozeSegment
}

data class StudyBankQuestion(
    val id: String,
    val semesterId: String,
    val courseName: String,
    val noteId: String,
    val chapterTitle: String,
    val conceptName: String,
    val questionType: StudyQuestionType,
    val priority: Int = 2, // 1 = 核心必考/课中追问盲区, 2 = 常规巩固
    val sourceHash: String = "",
    // Shared provenance & memory aids
    val sourceSection: String = "",
    val sourceQuote: String = "",
    val matchedSec: Int? = null,
    val memoryTip: String = "",
    val commonOmissions: String = "",
    // CLOZE fields
    val clozeTemplate: String = "",
    val distractorWords: List<String> = emptyList(),
    // CHOICE fields
    val stem: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = -1,
    val explanation: String = "",
    val optionReasons: List<String> = emptyList(),
    // SHORT_ANSWER fields
    val referenceAnswer: String = "",
    val rubricPoints: List<String> = emptyList(),
    // Progress & user state
    val reviewLevel: Int = 0,
    val nextDueDay: Long = 0L,
    val starred: Boolean = false,
    val archived: Boolean = false,
    val updatedAt: Long = 0L,
    val isLocalFallback: Boolean = false
) {
    val isPracticed: Boolean get() = nextDueDay > 0L
    val isWeak: Boolean get() = isPracticed && reviewLevel == 0

    fun isDue(today: LocalDate): Boolean =
        isPracticed && nextDueDay <= today.toEpochDay()

    fun payloadToJson(): String {
        val obj = JSONObject()
            .put("sourceSection", sourceSection)
            .put("sourceQuote", sourceQuote)
            .put("memoryTip", memoryTip)
            .put("commonOmissions", commonOmissions)
            .put("clozeTemplate", clozeTemplate)
            .put("stem", stem)
            .put("correctIndex", correctIndex)
            .put("referenceAnswer", referenceAnswer)
            .put("distractorWords", JSONArray(distractorWords))
            .put("options", JSONArray(options))
            .put("explanation", explanation)
            .put("optionReasons", JSONArray(optionReasons))
            .put("rubricPoints", JSONArray(rubricPoints))
        if (matchedSec != null && matchedSec >= 0) {
            obj.put("matchedSec", matchedSec)
        }
        return obj.toString()
    }

    companion object {
        private val clozePattern = Regex("\\{\\{\\s*(\\d+)\\s*\\|\\s*([^|}]+?)\\s*(?:\\|\\s*([^}]*?))?\\s*\\}\\}")

        fun parseClozeSegments(template: String): List<ClozeSegment> {
            if (template.isBlank()) return emptyList()
            val out = mutableListOf<ClozeSegment>()
            var cursor = 0
            clozePattern.findAll(template).forEach { match ->
                if (match.range.first > cursor) {
                    out += ClozeSegment.Plain(template.substring(cursor, match.range.first))
                }
                val idx = match.groupValues[1].toIntOrNull() ?: (out.count { it is ClozeSegment.Blank } + 1)
                val ans = match.groupValues[2].trim()
                val hint = match.groupValues.getOrNull(3)?.trim().orEmpty()
                if (ans.isNotEmpty()) {
                    out += ClozeSegment.Blank(idx, ans, hint)
                }
                cursor = match.range.last + 1
            }
            if (cursor < template.length) {
                out += ClozeSegment.Plain(template.substring(cursor))
            }
            return out
        }

        fun stripClozeToPlainText(template: String): String =
            parseClozeSegments(template).joinToString("") { seg ->
                when (seg) {
                    is ClozeSegment.Plain -> seg.text
                    is ClozeSegment.Blank -> seg.answer
                }
            }

        private fun JSONArray?.toStringList(): List<String> {
            if (this == null) return emptyList()
            return (0 until length()).mapNotNull { i ->
                optString(i, "").trim().takeIf { it.isNotEmpty() && it != "null" }
            }
        }

        fun fromPayloadJson(
            id: String,
            semesterId: String,
            courseName: String,
            noteId: String,
            chapterTitle: String,
            conceptName: String,
            questionTypeWire: String,
            priority: Int,
            payloadJson: String,
            sourceHash: String,
            reviewLevel: Int,
            nextDueDay: Long,
            starred: Boolean,
            archived: Boolean,
            updatedAt: Long
        ): StudyBankQuestion {
            val obj = runCatching { JSONObject(payloadJson) }.getOrElse { JSONObject() }
            val matchedSec = if (obj.has("matchedSec") && !obj.isNull("matchedSec")) {
                obj.optInt("matchedSec", -1).takeIf { it >= 0 }
            } else null
            return StudyBankQuestion(
                id = id,
                semesterId = semesterId,
                courseName = courseName,
                noteId = noteId,
                chapterTitle = chapterTitle,
                conceptName = conceptName,
                questionType = StudyQuestionType.fromWire(questionTypeWire),
                priority = priority.coerceIn(1, 2),
                sourceHash = sourceHash,
                sourceSection = obj.optString("sourceSection", ""),
                sourceQuote = obj.optString("sourceQuote", ""),
                matchedSec = matchedSec,
                memoryTip = obj.optString("memoryTip", ""),
                commonOmissions = obj.optString("commonOmissions", ""),
                clozeTemplate = obj.optString("clozeTemplate", ""),
                distractorWords = obj.optJSONArray("distractorWords").toStringList(),
                stem = obj.optString("stem", ""),
                options = obj.optJSONArray("options").toStringList(),
                correctIndex = obj.optInt("correctIndex", -1),
                explanation = obj.optString("explanation", ""),
                optionReasons = obj.optJSONArray("optionReasons").toStringList(),
                referenceAnswer = obj.optString("referenceAnswer", ""),
                rubricPoints = obj.optJSONArray("rubricPoints").toStringList(),
                reviewLevel = reviewLevel,
                nextDueDay = nextDueDay,
                starred = starred,
                archived = archived,
                updatedAt = updatedAt
            )
        }
    }
}

object StudySpacing {
    private val intervalsDays = listOf(1L, 3L, 7L, 14L, 30L)

    fun nextReview(currentLevel: Int, rating: StudyRating, today: LocalDate): Pair<Int, Long> {
        return when (rating) {
            StudyRating.FORGOT -> 0 to today.plusDays(1L).toEpochDay()
            StudyRating.PARTIAL -> {
                val nextLevel = (currentLevel - 1).coerceAtLeast(0)
                nextLevel to today.plusDays(2L).toEpochDay()
            }
            StudyRating.MASTERED -> {
                val nextLevel = (currentLevel.coerceIn(0, 3) + 1)
                nextLevel to today.plusDays(intervalsDays[nextLevel]).toEpochDay()
            }
        }
    }
}
