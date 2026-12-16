package com.kejipad.app.ui

import java.time.LocalTime

internal fun lessonProgress(start: String, end: String, now: LocalTime): Float? {
    val a = runCatching { LocalTime.parse(start).toSecondOfDay() }.getOrNull() ?: return null
    val b = runCatching { LocalTime.parse(end).toSecondOfDay() }.getOrNull() ?: return null
    val t = now.toSecondOfDay()
    if (t !in a until b) return null
    return (t - a).toFloat() / (b - a)
}

internal fun pipelineLabel(status: String?, jobState: String?, jobCount: Int): String {
    val phase = status.orEmpty()
    return when {
        "失败" in phase -> "待重试"
        "出题" in phase || "生成题" in phase -> "出题中"
        "转写" in phase || "识别" in phase -> "转写中"
        "课件" in phase -> "读课件"
        "讲义" in phase -> "写讲义"
        "总结" in phase || "整理" in phase -> "整理中"
        "队列" in phase || "排队" in phase -> "排队中"
        phase.isNotBlank() -> "处理中"
        jobState == "FAILED" -> "待重试"
        jobState == "RETRYING" -> "重试中"
        jobState == "ASR_DONE" -> "待整理"
        jobState == "POLLING" -> "转写中"
        jobCount > 0 -> "排队中"
        else -> "就绪"
    }
}


internal fun ambientPipelineStage(
    recording: Boolean,
    paused: Boolean,
    pipelineStatus: String?,
    jobState: String?,
    activeJobCount: Int
): String = when {
    recording && paused -> "已暂停"
    recording -> "录音中"
    else -> pipelineLabel(pipelineStatus, jobState, activeJobCount)
}

internal fun ambientPipelineDisplay(stage: String, timerText: String, compact: Boolean): String = when {
    stage != "录音中" -> stage
    compact -> "录音中 $timerText"
    else -> timerText
}

internal enum class CaptionFollowMotion { KEEP_POSITION, SNAP, ANIMATE }

internal fun captionFollowMotion(
    following: Boolean,
    itemCount: Int,
    motionAllowed: Boolean,
    draftGrowth: Boolean = false
): CaptionFollowMotion = when {
    !following || itemCount <= 0 -> CaptionFollowMotion.KEEP_POSITION
    !motionAllowed || draftGrowth -> CaptionFollowMotion.SNAP
    else -> CaptionFollowMotion.ANIMATE
}

internal fun shouldHighlightConfirmedCaption(
    previousId: String?,
    latestId: String?,
    visible: Boolean,
    following: Boolean,
    motionAllowed: Boolean
): Boolean = latestId != null && latestId != previousId && visible && following && motionAllowed
