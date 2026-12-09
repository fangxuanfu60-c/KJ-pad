package com.kejipad.app.model

import java.io.File

enum class WeekType(val label: String) {
    ALL("每周"),
    ODD("单周"),
    EVEN("双周")
}

data class PeriodSlot(
    val id: String,
    val label: String,
    val startTime: String,
    val endTime: String
)

data class CourseItem(
    val id: String,
    val name: String,
    val teacher: String,
    val room: String,
    val dayOfWeek: Int, // 0 = 周一 .. 6 = 周日
    val slotId: String,
    val startNode: Int = 1,
    val step: Int = 2,
    val startTime: String,
    val endTime: String,
    val weeksText: String = "1-16周",
    val startWeek: Int = 1,
    val endWeek: Int = 16,
    val weekType: WeekType = WeekType.ALL,
    val activeWeeks: Set<Int> = emptySet(),
    val spanSlots: Int = 1,
    val colorIndex: Int = 0,
    val autoRecord: Boolean = true,
    val skipWeekNumber: Int = -1,
    val skippedWeeks: Set<Int> = emptySet(),
    val keywords: String = ""
) {
    fun isActiveInWeek(week: Int): Boolean {
        if (activeWeeks.isNotEmpty()) {
            return activeWeeks.contains(week)
        }
        if (week < startWeek || week > endWeek) return false
        return when (weekType) {
            WeekType.ALL -> true
            WeekType.ODD -> week % 2 == 1
            WeekType.EVEN -> week % 2 == 0
        }
    }

    fun isSkippedInWeek(week: Int): Boolean = skippedWeeks.contains(week) || skipWeekNumber == week
}

data class UnscheduledCourse(
    val id: String,
    val code: String,
    val name: String,
    val teacher: String,
    val className: String,
    val groupInfo: String = ""
)

data class BookmarkAnchor(
    val timeSec: Int,
    val label: String
)

data class RecordedSpan(
    val wallStartMs: Long,
    val wallEndMs: Long,
    val audioStartSec: Int,
    val audioEndSec: Int
)

data class SlideAttachment(
    val id: String,
    val timeSec: Int,
    val imagePath: String,
    val caption: String = "",
    val createdAtText: String = "",
    val wallTakenMillis: Long = 0L,
    val capturedDuringPause: Boolean = false,
    val visionAnalysis: String = "",
    val timeSourceTag: String = ""
)

data class TranscriptSegment(
    val timeSec: Int,
    val text: String
)

enum class LiveFeedType {
    SPEECH,
    QUESTION,
    HIGHLIGHT,
    MANUAL
}

data class LiveFeedItem(
    val id: String,
    val timeSec: Int,
    val text: String,
    val type: LiveFeedType
)

data class InClassWebCitation(
    val title: String,
    val url: String
)

data class InClassQaEntry(
    val id: String,
    val timeSec: Int,
    val question: String,
    val wireUserPrompt: String = "",
    val fromFloatingCompact: Boolean = false,
    val isQuickTeacherQuestion: Boolean = false,
    val usedContext: Boolean = true,
    val usedWebSearch: Boolean = true,
    val usedThinking: Boolean = false,
    val statusLine: String = "正在连接 DeepSeek…",
    val reasoningMarkdown: String = "",
    val answerMarkdown: String = "",
    val citations: List<InClassWebCitation> = emptyList(),
    val serverToolCallsJson: String? = null,
    val promptTokens: Int = 0,
    val cacheHitTokens: Int = 0,
    val completionTokens: Int = 0,
    val isStreaming: Boolean = false,
    val errorMsg: String? = null,
    val imageUri: String? = null
)

data class AiStudySession(
    val id: String,
    val title: String,
    val createdAtText: String,
    val turns: List<InClassQaEntry> = emptyList()
)

data class SavedModelProfile(
    val id: String,
    val name: String,
    val targetType: String, // "llm" 或 "asr"
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val appId: String = "",
    val apiSecret: String = "",
    val liveAsrMode: String = "dashscope_ws",
    val liveAsrModel: String = "paraformer-realtime-v2"
)

data class ClassNote(
    val id: String,
    val courseName: String,
    val title: String,
    val createdAtText: String,
    val room: String,
    val audioPath: String = "",
    val durationSec: Int = 0,
    val sizeMb: String = "0.0 MB",
    val status: String = "DeepSeek 已总结",
    val metricsText: String = "",
    val summaryMarkdown: String = "",
    val lectureRecordMarkdown: String = "",
    val anchors: List<BookmarkAnchor> = emptyList(),
    val transcript: List<TranscriptSegment> = emptyList(),
    val aiQaRecords: List<InClassQaEntry> = emptyList(),
    val aiStudySessions: List<AiStudySession> = emptyList(),
    val attachments: List<SlideAttachment> = emptyList(),
    val recordedSpans: List<RecordedSpan> = emptyList(),
    val deletedAtMillis: Long = 0L
)

data class SemesterData(
    val id: String,
    val name: String,
    val termCode: String = "",
    val startDate: String = "2026-09-07",
    val currentWeek: Int = 13,
    val slots: List<PeriodSlot> = emptyList(),
    val courses: List<CourseItem> = emptyList(),
    val unscheduledCourses: List<UnscheduledCourse> = emptyList(),
    val notes: List<ClassNote> = emptyList(),
    val deletedNotes: List<ClassNote> = emptyList(),
    val courseStudySessions: Map<String, List<AiStudySession>> = emptyMap()
)

data class PromptPreset(
    val id: String,
    val name: String,
    val summaryPrompt: String,
    val companionPrompt: String,
    val floatingPrompt: String,
    val builtIn: Boolean = false
)

object PromptDefaults {
    const val CURRENT_CATALOG_VERSION: Int = 2

    internal const val LEGACY_V1_DEFAULT_SUMMARY_PROMPT: String =
        "你是高校期末复习讲义整理专家。请将课堂内容整理为结构清晰、语言精炼、可直接拿来背诵的知识提纲。要求：1) 自动静默修正明显的语音同音错字，直接写出正确术语，严禁单列“转写校正说明”或解释纠错过程；2) 彻底剔除课堂点名、签到、催交作业闲聊与口水话；3) 按「一、核心知识框架」「二、必背核心考点（条目化并加粗关键词）」「三、作业与考试要求（若本课无则省略）」结构输出；4) 不要强行套用“公式”或“易混点”，若无相关内容直接跳过；5) 不要在正文中插入密集的 [MM:SS] 时间戳，不要写“仅供参考/不宜绝对化”等免责套话。"

    internal const val LEGACY_V1_DEFAULT_COMPANION_PROMPT: String =
        "你是《{{course}}》随堂助教（参考专业术语：{{keywords}}）。\n" +
            "输入中可能附带老师实时语音转写的课堂实录（可能含同音错别字，按语境静默理解即可）以及学生的具体提问。\n" +
            "请根据问题本身自然作答，用清晰易读的 Markdown 排版；严禁寒暄套话，严禁在正文中输出思考过程、草稿推导或 <think> 标签。"

    internal const val LEGACY_V1_DEFAULT_FLOATING_PROMPT: String =
        "你是《{{course}}》随堂助教（参考术语：{{keywords}}），学生正在平板悬浮窗查看简短答疑。\n" +
            "请直接用精炼、清晰的中文回答问题本身，总字数尽量控制在 130 字以内；严禁寒暄、免责声明或输出 <think> 标签。"

    internal val LEGACY_V1_PRESETS: List<PromptPreset> = listOf(
        PromptPreset(
            id = "default",
            name = "极简模式（默认）",
            summaryPrompt = LEGACY_V1_DEFAULT_SUMMARY_PROMPT,
            companionPrompt = LEGACY_V1_DEFAULT_COMPANION_PROMPT,
            floatingPrompt = LEGACY_V1_DEFAULT_FLOATING_PROMPT,
            builtIn = true
        ),
        PromptPreset(
            id = "stem_derivation",
            name = "理工数理推导",
            summaryPrompt = "你是理工科专业课助教。请将《{{course}}》课堂整理为严密可复现的公式推导与解题讲义。要求：1) 静默修正口语同音错词；2) 剔除点名与闲聊；3) 按「一、物理/数学模型与假设」「二、核心公式与推导链（使用规范 LaTeX $$...$$ 块级公式，明确物理意义与量纲）」「三、典型题型与易错边界」组织，关键结论**加粗**。",
            companionPrompt = "你是理工科《{{course}}》助教（参考词：{{keywords}}）。输入可能含课堂实录与提问；涉及计算或推导时优先给出清晰公式（LaTeX）、边界条件与常见计算坑点；严禁寒暄与 <think> 标签。",
            floatingPrompt = LEGACY_V1_DEFAULT_FLOATING_PROMPT,
            builtIn = true
        ),
        PromptPreset(
            id = "lab_procedure",
            name = "实验操作清单",
            summaryPrompt = "你是高校实验课助教。请将《{{course}}》实验课内容整理为清晰可执行的实验手册：1) 实验目的与原理简述；2) 仪器器材、参数设置与操作步骤清单；3) 数据记录要求、安全注意事项与提交规范。",
            companionPrompt = "你是《{{course}}》实验课助教（参考词：{{keywords}}）。请严格依据课堂实录按步骤、器材参数、数据要求与注意事项简明列出，严禁臆测不存在的考试考点；严禁寒暄与 <think> 标签。",
            floatingPrompt = LEGACY_V1_DEFAULT_FLOATING_PROMPT,
            builtIn = true
        ),
        PromptPreset(
            id = "humanities_essay",
            name = "人文社科思辨",
            summaryPrompt = "你是人文社科专业课整理专家。请将《{{course}}》梳理为逻辑严密、可直接用于论述与研讨的讲义：1) 静默修正术语错字；2) 梳理核心论点、理论脉络与学派对比；3) 保留关键案例与文献线索，重点词**加粗**。",
            companionPrompt = "你是人文社科《{{course}}》助教（参考词：{{keywords}}）。请结合课堂实录梳理核心论点、理论脉络、多视角对比与案例佐证，语言清晰克制；严禁寒暄与 <think> 标签。",
            floatingPrompt = LEGACY_V1_DEFAULT_FLOATING_PROMPT,
            builtIn = true
        ),
        PromptPreset(
            id = "law_case",
            name = "法学法条案例",
            summaryPrompt = "你是法学专业课助教。请将《{{course}}》整理为规范化的法条与案例讲义：1) 核心法律规范与法理基础；2) 构成要件与适用边界拆解；3) 典型案例事实、争议焦点与裁判思路，关键法条与要件**加粗**。",
            companionPrompt = "你是法学《{{course}}》助教（参考词：{{keywords}}）。请优先结合规范依据、构成要件与实务争议点精准作答；严禁寒暄与 <think> 标签。",
            floatingPrompt = LEGACY_V1_DEFAULT_FLOATING_PROMPT,
            builtIn = true
        ),
        PromptPreset(
            id = "exam_cram",
            name = "考前速刷冲刺",
            summaryPrompt = "你是考前冲刺提分教练。请将《{{course}}》压缩为超高密度考前背诵清单：1) 删除一切过渡铺垫与闲聊；2) 只保留会考的定义、判断陷阱、对比区分（用对比表）和老师反复强调点；3) 每条控制在 1~2 句且核心答案**加粗**，便于开挖空模式直接默写。",
            companionPrompt = "你是《{{course}}》期末冲刺教练（参考词：{{keywords}}）。直接给出核心考点与答案，并补充最容易丢分的判断坑点、对比差异与记忆口诀；严禁寒暄与 <think> 标签。",
            floatingPrompt = LEGACY_V1_DEFAULT_FLOATING_PROMPT,
            builtIn = true
        )
    )

    const val DEFAULT_SUMMARY_PROMPT: String =
        "将《{{course}}》本节实录整理为忠实、可复习、保留教学脉络的课堂知识记录（术语参考：{{keywords}}）。" +
            "要求：按实际讲授情况保留主题结构、核心概念与关系、原理推导/因果逻辑、方法步骤/参数、老师讲过的案例例题及明确交代的作业考试安排；" +
            "本课未讲到的内容直接省略，不强行压缩成期末背诵清单，不把常规讲解擅自标成“必考”；关键词**加粗**，关键节点可留少量 `[MM:SS]`。"

    const val DEFAULT_COMPANION_PROMPT: String =
        "《{{course}}》学科风格偏好（术语：{{keywords}}）：优先贴合本节课老师实际讲授逻辑，用清晰结构解释定义、机制与案例对照；先给核心结论再分点展开，语气温和专业。"

    const val DEFAULT_FLOATING_PROMPT: String =
        "《{{course}}》悬浮窗偏好（术语：{{keywords}}）：用精炼中文直接给结论、核心区别或关键条件，确保课中一眼看懂。"

    val BUILT_IN_PRESETS: List<PromptPreset> = listOf(
        PromptPreset(
            id = "default",
            name = "课堂记录（默认）",
            summaryPrompt = DEFAULT_SUMMARY_PROMPT,
            companionPrompt = DEFAULT_COMPANION_PROMPT,
            floatingPrompt = DEFAULT_FLOATING_PROMPT,
            builtIn = true
        ),
        PromptPreset(
            id = "stem_derivation",
            name = "理工数理推导",
            summaryPrompt = "学科侧重（《{{course}}》，词表：{{keywords}}）：突出模型假设、物理/数学含义、规范 LaTeX（`$$...$$`）公式推导链、单位量纲、成立条件与课堂例题演算；未讲到的公式边界严禁凭空补写。",
            companionPrompt = "理工数理偏好（《{{course}}》，词表：{{keywords}}）：涉及计算与推导时优先列出已知条件、核心公式、关键代换与边界条件；若实录缺少必要参数须先指明缺项。",
            floatingPrompt = "理工悬浮速答（《{{course}}》，词表：{{keywords}}）：首句给出核心公式或定性结论，并保留决定性成立条件与量纲，不删关键前提。",
            builtIn = true
        ),
        PromptPreset(
            id = "lab_procedure",
            name = "实验操作清单",
            summaryPrompt = "实验课记录偏好（《{{course}}》，词表：{{keywords}}）：忠实记录本课讲到的实验目的、原理简述、仪器器材、实操步骤顺序、参数设定、数据记录要求及安全/提交注意事项；未讲环节勿按通用手册补全。",
            companionPrompt = "实验课陪学偏好（《{{course}}》，词表：{{keywords}}）：按实操流程、参数依据、异常排查与安全规范解答；未在实录中出现的软件菜单或按钮不得编造。",
            floatingPrompt = "实验悬浮速答（《{{course}}》，词表：{{keywords}}）：直接回答对应操作步骤、关键参数值或安全禁忌，条理简明。",
            builtIn = true
        ),
        PromptPreset(
            id = "humanities_essay",
            name = "人文社科思辨",
            summaryPrompt = "人文社科偏好（《{{course}}》，词表：{{keywords}}）：忠实保留核心论点、理论演进脉络、不同学派观点对比及课堂案例文献线索；明确区分老师个人观点、学界争议与客观史实。",
            companionPrompt = "人文社科陪学偏好（《{{course}}》，词表：{{keywords}}）：从概念边界、理论脉络与多视角比较切入分析，严谨区分不同学者立场，避免武断下结论。",
            floatingPrompt = "人文悬浮速答（《{{course}}》，词表：{{keywords}}）：首句给出核心论点或概念辨析，最多列 2~3 个关键学派/维度差异。",
            builtIn = true
        ),
        PromptPreset(
            id = "law_case",
            name = "法学法条案例",
            summaryPrompt = "法学记录偏好（《{{course}}》，词表：{{keywords}}）：准确保留实录可确认的法律规范与条文名称、构成要件拆解、适用边界及课堂案例争点与裁判思路；原文未念出具体条号时严禁自行补编条号。",
            companionPrompt = "法学陪学偏好（《{{course}}》，词表：{{keywords}}）：围绕规范依据、构成要件与案件争议焦点层层拆解；区分实录提及的规范与通用法理补充，时效法规未联网时明示局限。",
            floatingPrompt = "法学悬浮速答（《{{course}}》，词表：{{keywords}}）：首句明确适用规则或构成要件结论，简要标出适用边界与除外情形。",
            builtIn = true
        ),
        PromptPreset(
            id = "exam_cram",
            name = "考前速刷冲刺",
            summaryPrompt = "考前冲刺偏好（《{{course}}》，词表：{{keywords}}）：提炼实录中老师明确强调点、高频概念定义、易混对比表与判题陷阱；答案要点**加粗**方便挖空默写，但仍严禁把未证实内容标为必考。",
            companionPrompt = "考前冲刺陪学偏好（《{{course}}》，词表：{{keywords}}）：直接锁定高频考点与标准表述，点破易混对比项与常见丢分坑点，语言极度凝练。",
            floatingPrompt = "考前悬浮速答（《{{course}}》，词表：{{keywords}}）：直给标准定义/答案与最易错混淆点区分，方便考前快速对照。",
            builtIn = true
        )
    )

    fun allPresets(customPresets: List<PromptPreset>): List<PromptPreset> =
        BUILT_IN_PRESETS + customPresets.filterNot { cp -> BUILT_IN_PRESETS.any { it.id == cp.id } }

    /**
     * 将旧版内置默认或内置预设提示词安全迁移至 v2，严禁覆盖任何用户自定义文本与 customPromptPresets。
     */
    fun migratePromptSettingsToV2(settings: AppSettings): AppSettings {
        if (settings.promptCatalogVersion >= CURRENT_CATALOG_VERSION) return settings

        val summaryMap = buildMap<String, String> {
            LEGACY_V1_PRESETS.forEach { legacy ->
                val v2 = BUILT_IN_PRESETS.firstOrNull { it.id == legacy.id } ?: return@forEach
                put(legacy.summaryPrompt.trim(), v2.summaryPrompt)
            }
        }
        val companionMap = buildMap<String, String> {
            LEGACY_V1_PRESETS.forEach { legacy ->
                val v2 = BUILT_IN_PRESETS.firstOrNull { it.id == legacy.id } ?: return@forEach
                put(legacy.companionPrompt.trim(), v2.companionPrompt)
            }
        }
        val floatingMap = buildMap<String, String> {
            val activeV2Floating = BUILT_IN_PRESETS.firstOrNull { it.id == settings.activePromptPresetId }?.floatingPrompt
                ?: DEFAULT_FLOATING_PROMPT
            LEGACY_V1_PRESETS.forEach { legacy ->
                val v2 = BUILT_IN_PRESETS.firstOrNull { it.id == legacy.id } ?: return@forEach
                putIfAbsent(legacy.floatingPrompt.trim(), activeV2Floating)
            }
            put(LEGACY_V1_DEFAULT_FLOATING_PROMPT.trim(), activeV2Floating)
        }

        val curSum = settings.summaryPrompt.trim()
        val newSum = when {
            curSum.isBlank() || curSum.startsWith("你是高校专业课助教") -> DEFAULT_SUMMARY_PROMPT
            summaryMap.containsKey(curSum) -> summaryMap.getValue(curSum)
            else -> settings.summaryPrompt
        }

        val curComp = settings.companionPrompt.trim()
        val newComp = when {
            curComp.isBlank() || curComp.startsWith("你是高校随堂讲义与资料检索助教") -> DEFAULT_COMPANION_PROMPT
            companionMap.containsKey(curComp) -> companionMap.getValue(curComp)
            else -> settings.companionPrompt
        }

        val curFloat = settings.floatingPrompt.trim()
        val newFloat = when {
            curFloat.isBlank() || curFloat.startsWith("你是高校随堂助教，学生正在平板上边看课件") ->
                BUILT_IN_PRESETS.firstOrNull { it.id == settings.activePromptPresetId }?.floatingPrompt
                    ?: DEFAULT_FLOATING_PROMPT
            floatingMap.containsKey(curFloat) -> floatingMap.getValue(curFloat)
            else -> settings.floatingPrompt
        }

        return settings.copy(
            summaryPrompt = newSum,
            companionPrompt = newComp,
            floatingPrompt = newFloat,
            promptCatalogVersion = CURRENT_CATALOG_VERSION
        )
    }

    fun renderTemplate(
        template: String,
        courseName: String,
        keywords: String,
        ensureCoursePrefixWhenMissing: Boolean = false
    ): String {
        val safeCourse = courseName.trim().ifBlank { "当前课程" }
        val safeKeywords = keywords.trim().ifBlank { "无额外指定词表" }
        val rendered = template
            .replace("{{course}}", safeCourse)
            .replace("{{keywords}}", safeKeywords)
            .trim()
        if (!ensureCoursePrefixWhenMissing || template.contains("{{course}}")) {
            return rendered
        }
        return "当前课程：《$safeCourse》\n$rendered"
    }
}

data class AppSettings(
    val llmProvider: String = "deepseek",
    val deepseekBaseUrl: String = "https://api.deepseek.com/v1",
    val deepseekApiKey: String = "",
    val deepseekModel: String = "deepseek-flash",
    /** 识图视觉模型（留空时自动随主模型；若主模型为 deepseek-v4-pro 等纯文本模型则自动回落 deepseek-flash） */
    val visionModel: String = "",
    /** 独立看图请求地址与 API Key（留空时复用上方主模型配置，可单独配百炼 qwen3.8-flash 看图） */
    val visionBaseUrl: String = "",
    val visionApiKey: String = "",
    /** Tavily 联网搜索 API Key（免费版每月 1000 次，留空时不触发 Tavily） */
    val tavilyApiKey: String = "",
    val summaryPrompt: String = PromptDefaults.DEFAULT_SUMMARY_PROMPT,
    val companionPrompt: String = PromptDefaults.DEFAULT_COMPANION_PROMPT,
    val floatingPrompt: String = PromptDefaults.DEFAULT_FLOATING_PROMPT,
    val promptCatalogVersion: Int = PromptDefaults.CURRENT_CATALOG_VERSION,
    val enableChartDsl: Boolean = true,
    val enableMindmapDsl: Boolean = false,
    val activePromptPresetId: String = "default",
    val customPromptPresets: List<PromptPreset> = emptyList(),
    val asrProvider: String = "aliyun_bailian",
    val asrEngineMode: String = "cloud_openai",
    val asrBaseUrl: String = "https://dashscope.aliyuncs.com/compatible-mode/v1",
    val asrApiKey: String = "",
    val asrAppId: String = "",
    val asrApiSecret: String = "",
    val asrModel: String = "qwen3-asr-flash",
    val liveAsrMode: String = "dashscope_ws",
    val liveAsrModel: String = "paraformer-realtime-v2",
    val localAsrModelDir: String = "",
    val lastEduUrl: String = "",
    val liveTranscriptEnabled: Boolean = true,
    val liveChunkSeconds: Int = 60,
    val leadMinutes: Int = 3,
    val alertCountdownSec: Int = 10,
    val semesterStartDate: String = "2026-09-07",
    val currentWeek: Int = 13,
    val holidayDates: Set<String> = emptySet(),
    val mergeConsecutiveClasses: Boolean = true,
    val autoAdvanceWeek: Boolean = true,
    /** 课间暂停后按课表下一小节开课时间自动恢复录音 */
    val autoResumeBreakEnabled: Boolean = true,
    /** 课间到点自动续录时给予 25ms 轻震提示 */
    val autoResumeVibrate: Boolean = true,
    val trustedEduHosts: Set<String> = emptySet(),
    val savedModelProfiles: List<SavedModelProfile> = emptyList(),
    val recordingAudioSource: String = "classroom_far",
    val audioEnhanceEnabled: Boolean = true,
    val audioBitrateKbps: Int = 64,
    /** 全局外观风格："system"（跟随系统）/"light"（洁净浅色）/"warm"（护眼暖米）/"dark"（静谧暗夜） */
    val uiThemeMode: String = "system",
    /** 笔记重点加粗自定义十六进制颜色（留空时沿用主题主色调蓝） */
    val noteHighlightColorHex: String = "",
    /** 手机伴侣远程拍照联动配置："wifi"（热点/Wi-Fi 原图）或 "bluetooth"（经典蓝牙直连） */
    val remoteCameraMode: String = "wifi",
    val remoteCameraHost: String = "",
    val remoteCameraPort: Int = 37891,
    val remoteCameraPin: String = "",
    val remoteCameraDeviceName: String = "",
    val remoteCameraBtAddress: String = "",
    val remoteCameraBtName: String = ""
)

data class ExcelImportResult(
    val scheduledCourses: List<CourseItem>,
    val unscheduledCourses: List<UnscheduledCourse>,
    val rawTablePreview: String,
    val diagnosticMessage: String,
    val detectedSemesterName: String? = null,
    val detectedSlots: List<PeriodSlot> = emptyList(),
    val availableTerms: List<String> = emptyList()
)

data class UpcomingCourseInfo(
    val course: CourseItem,
    val triggerTimeMillis: Long,
    val triggerTimeText: String,
    val dayLabel: String
)

data class StoredFileItem(
    val file: File,
    val semesterName: String,
    val courseName: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isAudio: Boolean,
    val linkedNoteId: String?
)

data class PendingTranscriptionJob(
    val noteId: String,
    val semesterId: String,
    val semesterName: String,
    val courseId: String,
    val courseName: String,
    val room: String,
    val audioPath: String,
    val durationSec: Int,
    val week: Int,
    val dashScopeTaskId: String = "",
    val state: String = "PENDING",
    val lastError: String = "",
    val updatedAt: Long = 0L
)

data class BackupImportPreview(
    val semesterCount: Int,
    val totalNotesCount: Int,
    val newNotesCount: Int,
    val conflictNotesCount: Int,
    val semesterNames: List<String>,
    val rawJson: String
)

data class ExcelSheetSummary(
    val index: Int,
    val name: String,
    val rowCount: Int,
    val courseCount: Int
)
