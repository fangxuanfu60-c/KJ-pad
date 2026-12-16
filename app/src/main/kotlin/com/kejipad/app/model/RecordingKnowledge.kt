package com.kejipad.app.model

/** Audio and its processing payload can exist without becoming a knowledge note. null = old data or ordinary notes. */
enum class RecordingKnowledge { PENDING, RETRY, NO_SPEECH, TRANSCRIPT, MANUAL }

private fun legacyQueueSummary(size: String) =
    "### 录音已安全保存，正在后台转写与整理…\n\n完整课堂录音（$size）已同步保存到文件库，并交由系统后台持久化队列处理（即使息屏或切出应用也不会中断）。"

private fun ClassNote.isLegacyQueueDraft(): Boolean {
    return recordingKnowledge == null && (
        summaryMarkdown.startsWith(legacyQueueSummary(sizeMb)) ||
            (audioPath.isNotBlank() && room == "文件库导入" && summaryMarkdown.isBlank() &&
                status in setOf("待转写", "待转写/可重试"))
        )
}

internal fun ClassNote.knowledgeSummary(): String =
    summaryMarkdown.removePrefix(legacyQueueSummary(sizeMb)).trim()

private fun ClassNote.hasAuthoredMaterial(): Boolean =
    knowledgeSummary().isNotBlank() || lectureRecordMarkdown.isNotBlank() || classAffairsMarkdown.isNotBlank() ||
        attachments.isNotEmpty() || aiQaRecords.isNotEmpty() || aiStudySessions.any { !it.title.startsWith("课中：") }

internal fun ClassNote.isKnowledgeNote(): Boolean = when (recordingKnowledge) {
    RecordingKnowledge.MANUAL, RecordingKnowledge.TRANSCRIPT -> true
    RecordingKnowledge.PENDING, RecordingKnowledge.RETRY, RecordingKnowledge.NO_SPEECH -> false
    null -> !isLegacyQueueDraft() || hasAuthoredMaterial() ||
        status.startsWith("已转写") || status == "课堂记录已保存，提炼讲义中" ||
        !(title.startsWith("第 ") && (title.endsWith("$courseName 课堂笔记") || title.endsWith("$courseName 课堂录音"))) ||
        anchors.any { !it.isAutomatic() && !it.label.startsWith("📌 第 ") }
}

internal fun ClassNote.knowledgeTranscript(): List<TranscriptSegment> = when (recordingKnowledge) {
    RecordingKnowledge.PENDING, RecordingKnowledge.RETRY, RecordingKnowledge.NO_SPEECH -> emptyList()
    null -> if (isLegacyQueueDraft() && !status.startsWith("已转写") && lectureRecordMarkdown.isBlank()) emptyList() else transcript
    else -> transcript
}

internal fun ClassNote.isKnowledgeSource(): Boolean =
    isKnowledgeNote() && (knowledgeSummary().isNotBlank() || lectureRecordMarkdown.isNotBlank() ||
        classAffairsMarkdown.isNotBlank() || attachments.any { it.visionAnalysis.isNotBlank() } ||
        knowledgeTranscript().any { it.text.isNotBlank() })

/** A failed request is not evidence of silence. A short successful phrase can be valuable. */
internal enum class RecordingRecognition { CONTENT, NO_SPEECH, RETRY }

private val asrNonWords = setOf("nospeech", "noaudio", "inaudible", "unintelligible", "um", "uh", "hmm",
    "无语音", "无有效语音", "听不清")
private val asrEventTags = asrNonWords + setOf("silence", "silent", "noise", "music", "applause", "blank",
    "静音", "无声", "空白", "背景音", "噪音", "音乐", "掌声")
private val asrTimestamp = Regex("""\[\d{1,3}:\d{2}(?::\d{2})?]""")
private val asrBracket = Regex("""\[[^\]]*]|【[^】]*】|\([^)]*\)|（[^）]*）|<[^>]*>""")
private fun transcriptLetters(text: String) = text.filter { it.isLetterOrDigit() }.lowercase()

internal fun classifyCompletedRecognition(result: Result<List<TranscriptSegment>>): RecordingRecognition {
    val segments = result.getOrNull() ?: return RecordingRecognition.RETRY
    return if (segments.any { segment ->
        val withoutEvents = asrBracket.replace(asrTimestamp.replace(segment.text, "")) {
            if (transcriptLetters(it.value) in asrEventTags) "" else it.value
        }
        val text = transcriptLetters(withoutEvents)
        text.isNotEmpty() && text !in asrNonWords && text.any { it !in "嗯啊呃额哦唔" }
    }) RecordingRecognition.CONTENT else RecordingRecognition.NO_SPEECH
}

internal fun ClassNote.withRecordingOutcome(outcome: RecordingKnowledge): ClassNote =
    copy(recordingKnowledge = when {
        recordingKnowledge == RecordingKnowledge.MANUAL -> RecordingKnowledge.MANUAL
        recordingKnowledge == RecordingKnowledge.TRANSCRIPT -> RecordingKnowledge.TRANSCRIPT
        // A retry or another look at the audio cannot demote previous notes or user edits.
        recordingKnowledge == null && isKnowledgeNote() -> null
        else -> outcome
    })
