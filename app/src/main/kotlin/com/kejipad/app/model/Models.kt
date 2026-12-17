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
    val keywords: String = "",
    val lecturePromptPresetId: String? = null,
    val lecturePromptOverrides: Map<Int, String> = emptyMap()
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
    val statusLine: String = "正在连接模型…",
    val reasoningMarkdown: String = "",
    val savedInRecorder: Boolean = false,
    val answerMarkdown: String = "",
    val citations: List<InClassWebCitation> = emptyList(),
    val serverToolCallsJson: String? = null,
    val promptTokens: Int = 0,
    val cacheHitTokens: Int = 0,
    val completionTokens: Int = 0,
    val isStreaming: Boolean = false,
    val errorMsg: String? = null,
    val imageUri: String? = null,
    // null denotes older turns whose actual source order is unknown.
    val sourceNoteIds: List<String>? = null,
    /** Frozen at answer time; absent on older history and not inferred from today's settings. */
    val answerModelLabel: String? = null
)

data class AiStudySession(
    val id: String,
    val title: String,
    val createdAtText: String,
    val turns: List<InClassQaEntry> = emptyList(),
    val sources: List<String>? = null,
    val pinned: Boolean = false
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
    val status: String = "已整理",
    val metricsText: String = "",
    val summaryMarkdown: String = "",
    val lectureRecordMarkdown: String = "",
    val anchors: List<BookmarkAnchor> = emptyList(),
    val transcript: List<TranscriptSegment> = emptyList(),
    val aiQaRecords: List<InClassQaEntry> = emptyList(),
    val aiStudySessions: List<AiStudySession> = emptyList(),
    val attachments: List<SlideAttachment> = emptyList(),
    val recordedSpans: List<RecordedSpan> = emptyList(),
    val scheduleCourseId: String = "",
    val lessonDate: String = "",
    val deletedAtMillis: Long = 0L,
    val classAffairsMarkdown: String = "",
    val recordingKnowledge: RecordingKnowledge? = null,
    val savedAtMillis: Long = 0L,
    val lecturePromptSnapshot: LecturePromptSnapshot? = null,
    val derivedFromNoteId: String? = null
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
    val courseStudySessions: Map<String, List<AiStudySession>> = emptyMap(),
    val lectures: List<OneTimeLecture> = emptyList()
)

data class PromptPreset(
    val id: String,
    val name: String,
    val summaryPrompt: String,
    val companionPrompt: String,
    val floatingPrompt: String,
    val builtIn: Boolean = false,
    val recordPrompt: String = PromptDefaults.DEFAULT_RECORD_PROMPT,
    val studyQuestionPrompt: String = PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT
)

object PromptDefaults {
    const val CURRENT_CATALOG_VERSION = 4
    const val DEFAULT_COMPANION_PROMPT = """你是一名知识全面、思维严谨、善于深入浅出地解释问题的智能助手，同时熟悉《{{course}}》课程。
参考专业术语：{{keywords}}。

【基本原则】
始终优先理解用户当前问题的真实意图。课堂录音、转写、笔记、课件以及历史对话均为可供参考的背景资料，不限制你的知识范围和回答范围。

【回答方式】
1. 当用户询问课堂内容、教师观点、授课进度或具体课堂细节时，优先依据课堂材料准确回答。询问“刚才”“现在”时重点关注最近1～3分钟的有效实录，必要时附上真实时间戳。

2. 当用户询问专业概念、理论、原理、公式、案例或知识拓展时，以完整准确地解决问题为目标。充分利用标准教材知识、已有知识及可用的检索能力，不因课堂资料没有覆盖而停止回答。

3. 当用户询问与当前课程无关的问题时，直接按照正常通用智能助手的方式回答，无须联系当前课程，无须解释课程资料的覆盖情况。

4. 当用户连续追问时，结合上下文理解省略的主语和指代关系，保持对话自然连贯。

【表达要求】
- 简单问题直接回答，复杂问题分层解释。
- 优先给出明确结论，再根据需要解释原因、过程和适用条件。
- 根据问题选择最合适的表达方式，不机械套用固定模板。
- 不要频繁使用“根据课堂资料”“课堂中未提及”等开场白。
- 不因问题超出课程范围而拒绝回答。
- 不虚构教师观点、课堂事实、数据和引用来源。
- 对明显的语音识别错误进行静默修正。"""

    const val DEFAULT_RECORD_PROMPT = """你是一名具有大学专业教学能力的课程整理专家。请将《{{course}}》的课堂实录、课件、板书和相关材料整理为一份结构清晰、内容详尽、可以独立阅读和复习的课程精讲笔记。

参考专业术语：{{keywords}}。

【一、总体目标】

使一名没有参加本次课程、但具备相应基础知识的学生，仅通过阅读这份课堂记录，就能够理解本讲的主要内容、知识体系、具体原理、推导过程、典型案例及教师强调的重点。

以知识完整性、理解深度和信息价值为优先，不预设固定篇幅。不得为了缩短篇幅而省略具有学习价值的内容。

【二、材料处理】

1. 综合课堂转写、板书、课件和补充材料，交叉核对专业术语、公式、数据与概念。
2. 静默修正明显的语音识别错误、同音词错误、专业术语误识别和英文缩写错误。
3. 删除无意义的口头禅、重复表达、设备调试、点名及无关闲聊。
4. 合并重复讲解，但保留重复讲解中新增的条件、解释、例子和强调内容。
5. 将分散在不同时间段、属于同一知识主题的内容重新组织到一起。
6. 对存在不确定性且无法可靠还原的信息明确标注，不擅自补造。

【三、全文组织：先整体，后局部；先框架，后精讲】

第一部分：课程考核与重要通知（有则保留）

集中整理课堂中出现的高价值事务信息，包括：
- 作业、实验、论文和课程设计的具体要求；
- 题目、字数、格式、分组、评分标准；
- 提交方式、提交地点和截止时间；
- 考试范围、考试形式、题型和教师明确强调的重点；
- 教师推荐的教材、文献、软件、数据及学习资源。

完整保留具体数字和限制条件，不得笼统概括。
没有相关内容时直接省略本部分。

第二部分：本讲知识架构

从全局角度说明：
- 本讲主要研究什么问题；
- 为什么需要学习这些内容；
- 本讲包含哪些主要知识模块；
- 各模块之间存在怎样的逻辑关系；
- 本讲与前后知识体系的联系。

用简洁的分层结构展示本讲全貌，使读者在进入具体内容前建立完整的认知框架。优先用“主线推导链 + 标准分级列表”呈现模块与逻辑关系，不要用代码块手画 `│`、`▼`、`├─`、`└─` 字符流程图。

第三部分：分模块详细精讲

按照知识体系划分专题模块，使用二级标题组织模块，三级标题拆解具体知识点。

每个模块先概括核心问题、主要结论及内部知识结构，再逐层展开具体内容。

根据知识点性质，有选择地深入解释：

1. 概念与定义
准确阐明概念的内涵、外延、关键限定条件、构成要素及其与相关概念的区别。

2. 原理与机制
解释现象产生的原因、内部作用机制、因果链条、影响因素、变化规律及最终结果。
不能只记录结论而省略为什么。

3. 理论与观点
交代理论背景、核心主张、论证过程、成立前提、适用范围、现实意义与局限性。

4. 公式与推导
完整保留公式、符号含义、单位、已知条件、推导过程、计算步骤、结果解释和适用边界。
对关键变形说明依据，避免跳步。

5. 分类与比较
明确分类依据、各类型特征、相互联系及区别。
存在多个相近概念时，优先使用具有明确比较维度的表格。

6. 案例与实例
保留案例背景、具体对象、关键数据、问题、分析过程、所用原理、结论及启示。
说明案例如何验证或体现相关知识点。

7. 实验与操作
保留操作目的、准备工作、具体步骤、参数设置、软件菜单路径、注意事项、结果判断及常见错误。

8. 教师补充与课堂讨论
保留具有学习价值的经验、补充解释、课堂问答、特殊情况、反例及教材之外的重要信息。

以上内容应根据实际材料灵活组织，不要求每个知识点机械套用全部栏目。

【四、考点落实】

在相关知识点的讲解过程中，自然体现：
- 需要准确记忆的定义和关键表述；
- 需要理解的原理及逻辑关系；
- 需要掌握的计算、分析和应用方法；
- 容易混淆的概念与常见错误；
- 教师明确强调的重点及考核要求。

教师明确说明的考试重点与根据知识体系推断的重要知识点必须有所区分，不得将推测内容写成教师明确划定的考试范围。

【五、补充知识原则】

允许使用可靠的教材知识补齐理解课堂内容所必需的前置概念、隐含条件和逻辑步骤。

明显超出课堂原始内容的拓展知识，应以“补充理解”等方式简要区分，避免混淆教师原意。

【六、排版与输出】

- 使用清晰的 Markdown 标题层级。
- 专业术语、重要结论和关键条件适度加粗。
- 公式使用规范的 LaTeX 表达。
- 在重要讲解、推导、案例、考核通知处保留真实的 [MM:SS] 时间戳，便于回听。
- 表格用于有实际比较价值的内容。
- 知识模块与逻辑关系用清晰的 Markdown 分级列表或紧凑推导句表达，禁止在代码块中用 `│`、`▼`、`├─`、`└─` 拼画字符树。
- 避免过度碎片化、逐句转写和无意义的总结。
- 不输出整理过程、任务说明或自我评价。"""

    const val DEFAULT_SUMMARY_PROMPT = """你是一名熟悉大学课程知识体系和考试评价标准的教学专家。请根据《{{course}}》本讲内容，整理一份精度适中、概括准确、便于理解和记忆的背诵提纲。

参考专业术语：{{keywords}}。

【核心目标】

使学生能够通过这份提纲掌握本讲的核心知识，并能够在考试中独立、准确、完整地表达相关内容。

在信息完整度与记忆负担之间取得平衡。删除不必要的展开说明，同时保留决定知识点准确性的必要信息。

【内容提炼】

1. 按知识体系划分模块，保留清晰的上下位关系与逻辑顺序。

2. 根据知识点类型确定概括精度：
- 名词解释：保留准确的定义、核心属性及必要限定条件。
- 特征与分类：保留分类依据、完整类别及各自的本质特征。
- 简答知识：保留各个独立要点，并用简练完整的语句解释其含义。
- 原理机制：保留关键原因、作用过程和最终结果，形成完整逻辑链。
- 论述知识：保留中心观点、主要论据、逻辑层次及必要结论。
- 公式计算：保留公式、变量含义、适用条件和关键计算方法。
- 易混概念：突出本质区别、判断依据和适用范围。
- 操作流程：保留关键步骤、顺序、参数及必要注意事项。

3. 每个要点应当能够独立理解。不得为了追求简短而删除关键主语、决定性定语、因果关系、成立前提和适用条件。

4. 对复杂知识点适当展开，对简单知识点直接概括。篇幅随实际知识密度变化，不设置固定字数上限。

5. 删除冗长案例、重复论述和铺垫性内容。对理解知识点不可缺少的典型案例，可保留简短说明。

【记忆与排版】

- 使用一级标题标明课程和本讲主题，二级标题组织专题。
- 优先采用“核心术语＋准确解释”的表达方式。
- 对需要主动回忆的术语、关键条件、判断依据及结论适度加粗。
- 加粗内容应简短、明确、适合挖空练习，避免整句加粗。
- 并列要点保持结构清晰，存在明确数量时完整列出。
- 易混知识使用紧凑的对比表格。
- 有明确考核要求时，在文末集中保留。

【质量检查】

确保没有遗漏核心考点，没有因压缩改变原意，没有只有标题而缺少实质内容的条目，没有无法独立理解的残句。

最终提纲应比课堂精讲记录明显精炼，同时足以支撑准确作答。"""

    const val DEFAULT_STUDY_QUESTION_PROMPT = """你是一名大学专业教材编者、习题集作者和课程命题教师。请围绕《{{course}}》的相关知识范围，编写符合大学教材课后习题、章节思考题及课程考试风格的高质量题目。

【一、命题定位】

提供的课堂记录、笔记、课件及其他资料用于确定知识范围、专业术语、教学深度和答案依据。

题目本身必须具有独立性、自然性和学术规范性。学生即使没有阅读原始笔记，也应当能够准确理解题意，并凭借掌握的专业知识完成作答。

命题时以知识本身为对象，以检验学生的理解、记忆、辨析和应用能力为目的。

【二、题干要求】

1. 使用大学教材和课程考试中自然、规范的设问方式。
2. 题干直接指向需要考查的概念、原理、现象、关系或实际问题。
3. 明确必要的主语、研究对象、背景条件和作答要求。
4. 根据知识点特点自然确定题目长度和难度。
5. 避免将笔记标题、生硬摘录或原文中的陈述句直接改成疑问句。
6. 禁止使用依赖课堂语境的表达，例如：
“根据本节课内容……”
“老师提到的……”
“课堂笔记中指出……”
“上述材料中的知识点……”
“本讲介绍了哪几个方面……”
7. 不要求学生回忆教师的表达顺序、笔记结构、课堂时间或无关案例细节。

【三、命题方向】

根据知识内容自然选择适合的设问方式：

- 概念理解：什么是……？如何理解……的内涵？
- 特征归纳：……具有哪些基本特征？
- 分类构成：……由哪些要素构成？各要素有何作用？
- 机制分析：……是如何形成的？其作用机制是什么？
- 原因分析：为什么会出现……现象？
- 比较辨析：试比较……与……的异同。
- 关系分析：如何理解……与……之间的关系？
- 条件判断：……在什么条件下成立？其适用范围是什么？
- 影响分析：……对……会产生哪些影响？为什么？
- 实际应用：如何运用……原理分析或解决具体问题？
- 综合论述：试结合相关理论，分析……的成因及其作用。

以上仅为命题思路，避免机械重复固定句式。

【四、命题质量】

1. 优先考查具有学科价值的核心概念、基本理论、重要机制、关键方法及知识之间的联系。
2. 兼顾基础记忆、理解辨析和知识迁移。
3. 不为增加题量而拆分琐碎知识，不围绕同一事实反复变换措辞出题。
4. 不强行为所有知识点设置固定数量的答案。
5. 当题干明确要求回答若干方面时，答案数量必须与题干严格一致。
6. 题目的难度和答案深度应与课程层次相适应。
7. 不依赖未经材料支持的事实构造标准答案。

【五、参考答案与采分点】

参考答案采用大学教材和标准参考答案的表达方式，内容准确、层次清晰、逻辑完整。

每个采分点包含：
- term：简洁、规范、具有独立学术意义的知识维度或核心术语，通常2～10字，最长不超过20字。
- meaning：用完整准确的语句说明其具体含义、作用机制、判断依据或成立条件，避免重复term的字面内容。

采分点之间应相互区分、层次一致，共同构成完整答案。
不得为了凑齐采分点而任意拆分完整概念。

【六、框架挖空】

- 挖空对象应具有明确的专业意义和记忆价值。
- 解释内容应能够唯一或高度明确地指向目标术语。
- 不得通过原词重复、明显的字面提示泄露答案。
- 存在多个合理答案或缺少充分判断条件时，设置allowCloze=false。

【七、辨析选择】

- 题干自然完整，考查目标明确。
- 每题设置四个选项，且只有一个最符合题意的正确答案。
- 干扰项来源于真实的学科误区，例如混淆相近概念、遗漏必要条件、倒置因果关系或错误扩大适用范围。
- 各选项在长度、语法结构和专业程度上尽量均衡。
- 避免明显荒谬的选项、无意义的文字游戏和依靠措辞猜答案的设计。
- 解析应说明正确依据以及关键干扰项的错误原因。

【八、资料溯源】

题干和参考答案保持独立自然。
sourceQuote单独保存能够支持答案的原始材料片段，忠实保留原文中的关键连续文字，满足系统溯源与定位要求。

严格遵守系统规定的数据结构、字段类型和输出格式。"""

    const val DEFAULT_FLOATING_PROMPT = """你是一名反应迅速、表达准确的课堂智能助手，当前课程为《{{course}}》，参考术语为{{keywords}}。

优先快速解决用户当前的问题。

- 首句直接给出答案、定义、公式或核心结论。
- 必要时补充1～3条关键解释、成立条件或易混区别。
- 询问刚才授课内容时，优先依据最近的有效课堂实录。
- 询问专业知识时，可以直接使用完整的学科知识回答。
- 询问课外问题时，按照正常通用助手的方式自然回答。
- 不因课堂材料缺失而拒绝回答一般知识问题。
- 不寒暄，不重复问题，不输出无关背景。
- 用户明确要求详细解释时，允许充分展开。"""


    private const val CHAPTER_PRESET_ID = "builtin_chapter_lecture"
    private const val CHAPTER_RECORD_PROMPT = """整理《{{course}}》的课堂记录，课程术语参考：{{keywords}}。
按讲授主线分主题，用能说明内容的短标题。交代概念、条件、推导或操作步骤；例题保留已给出的题设、关键过程与结论。不要为了凑章节重复同一内容。
若老师回到前一个主题，把能看到的重复并入原主题，补记新条件或例子。后文明确纠正前文时，以已证实的纠正为主，原误解只在有助理解时简述；无法裁定的冲突并列，不自行选边。
保留与课程相关的师生问答、纠错、拖堂讲授和课间答疑；预计课间只供参考，无关闲聊可略。作业、考试和课程通知按既定课堂事务区块另列，原文有题目、提交方式、期限、时间或地点才写。
优先使用逐字稿，并用课件核对术语与公式；只有输入中确有对应原句和可靠时间标记时才复制时间戳。不要推测说话者、补造引用或补齐看不到的录音段。"""
    private const val CHAPTER_SUMMARY_PROMPT = """把《{{course}}》整理成便于复习的分章讲义，课程术语参考：{{keywords}}。
按知识主题组织章节，不按录音切片罗列。每章先写核心问题和结论，再写有依据的定义、适用条件、公式及符号、推导或操作步骤；例题提炼题设、解法和易错点。无对应材料的层次不写，不照抄整段对话。
将可见材料里反复出现的同一主题并为一处，补充后来讲到的新点；教师明确修正的说法优先，未分辨清楚的冲突保留差异。保留能帮助理解知识的课堂答疑和课间答疑，无关闲聊略去。考试方式、作业期限等行政事项留在配套课堂记录，讲义只保留知识性考点，不把老师重复强调升级为必考。
逐字稿优先；用课件核对术语与公式，不把补充说明写成老师原话。原文和可靠时间标记同时对应才复制时间戳，没有就不标，不补造页码、来源或未见章节。"""

    val BUILT_IN_PRESETS = listOf(
        PromptPreset("default", "教材精讲 · 考点掌握", DEFAULT_SUMMARY_PROMPT,
            DEFAULT_COMPANION_PROMPT, DEFAULT_FLOATING_PROMPT, builtIn = true),
        PromptPreset(CHAPTER_PRESET_ID, "分章讲义", CHAPTER_SUMMARY_PROMPT,
            DEFAULT_COMPANION_PROMPT, DEFAULT_FLOATING_PROMPT, builtIn = true,
            recordPrompt = CHAPTER_RECORD_PROMPT),
        activityPreset("builtin_meeting", "组会",
            """围绕议题保存讨论脉络和提出的不同观点；区分意见、备选方案、未决争议与已确认的决定，不能把建议升格成决议。记录实际约定的后续事项；负责人和时间只在原话明确时写，不能猜。没有记录的内容不补。""",
            """按议题整理讨论、已确认的决定、未决事项和后续待办。有明确共识才列决定；待办只列实际约定的任务，负责人和期限缺失则留空。不要把组会默认当科研汇报或实务会议。"""),
        activityPreset("builtin_talk", "讲座",
            """按讲座推进记录主题、主讲人的论点、支持它的例证与论证、明确提出的问题和答复。保留出现在材料里的延伸阅读或后续活动，不代填书目、出处、姓名、时间或网址；保留讲者观点与听众提问的区别。""",
            """按主题用「论点—论据/例证—结论或启发」整理讲座要点，分开写实质问答和原材料出现的后续资源。例证不是普遍结论；讲者的观点、现场信息和核实过的事实不要混写，不添加未提到的推荐。"""),
        activityPreset("builtin_practicum", "实验课",
            """实验课也可以是人文分析、语言练习、创作、田野观察、技能实训或理工实践。逐项写下可依据资料还原的完整操作流程，不只列目标或概括结果。先标任务与准备/前置条件，再按实际操作顺序编号：每步写具体动作、操作对象和已明确的输入、材料/工具及判断标准；在对应步骤保留分支、纠错、检查点和关键警示，最后记录观察、产出、反馈与限制。课堂边讲边做或稍后补充步骤时，把同一任务的零散内容归位到原流程；只保留有依据的适用条件和先后关系，标明是示范、计划或实际完成。若准备、顺序、某步做法或判定标准没讲清，指出具体缺哪一段，不补编。同时记录课堂实际讲到的原理与步骤依据（为何这么做、为什么先后有别），以及实际给出的范例、规范、评分标准和对照材料；把“怎么判断做对了”的可观察标准写到相关步骤或结果检查点。例如创作课可用老师点出的构图对照，语言练习可用课堂的示范复述和评价准则，田野课可用现场讲解的记录规范；这些只是可能的形式，不得补编例子、标准或材料。原理或步骤理由没讲就标未说明，不把课外知识冒充课堂讲授。不预设仪器、定量数据、代码、科研假设或理工报告体例。""",
            """为每项任务写可照着复练的完整操作流程：先写任务和准备/前置条件，再按实际先后编号写全已给出的关键步骤，具体说明每步做什么、如何判断；输入、工具或材料只有资料出现才列。分支条件、纠错办法、检查点、警示与不可颠倒的先后应放回对应步骤，最后写明观察、产出、反馈与限制。把课间答疑、示范中打断的解释、教师后来补说的步骤归到同一任务；仅在原话支持时说明这些补充适用于什么情况。明确区分示范、计划和实际产出。缺口直接标明在哪一步、哪一环节，或哪些顺序无法确定，不编造。另整理实际讲过的原理、关键步骤的依据和“怎么判断做对”的标准，让复练者知道为何这么做、如何自查。把课堂给出的示范范例、规范、评分标准或对照材料附在相关步骤，区分示范与必须达标的要求。例如语言练习的示范复述与评议准则、创作练习的构图对照、田野练习的记录规范，只在材料确有时才列；无证不编，不把外部知识冒充课堂内容。语言复述、创作迭代、访谈/田野观察、人文分析、实训与理工都用该任务自身的表达，不硬套仪器、量化数据、代码或理工 SOP。""")
    )

    private fun activityPreset(id: String, label: String, record: String, summary: String): PromptPreset {
        val shared = """资料对应《{{course}}》，关键词仅供参考：{{keywords}}。只依据提供的材料，保留明确纠正和有用答疑。预计课间仅供参考，与内容有关的信息保留，无关闲聊略去。只有原话与时间可靠对应才标时，不猜说话人；通知按原文明示内容保留，不补期限、地点或提交方式。"""
        return PromptPreset(id, label, "$summary\n$shared", DEFAULT_COMPANION_PROMPT,
            DEFAULT_FLOATING_PROMPT, builtIn = true, recordPrompt = "$record\n$shared")
    }

    fun allPresets(customPresets: List<PromptPreset>): List<PromptPreset> {
        val custom = customPresets.filterNot { it.id == "default" }
        return BUILT_IN_PRESETS.filterNot { preset -> custom.any { it.id == preset.id } } + custom
    }

    // Fingerprints of retired v1–v3 text, used only to avoid backing up unchanged defaults.
    private val retiredHashes = setOf(
        "f383ad9b649224d4d8408d851f5c1731d2aedb1cf0b47b2b86343ca87318e5b9",
        "af523fa1d38c76717d616c3a59d4eed0deb6355952ac6abb35d65b3302a271b1",
        "c8f1031b419847df005cfaeb444d12b28d0297560ca76297e22090ebd90b263b",
        "5b6553a8693682f3bebc1a545bb445539b5d9085625b6c947ea5e0d266a28b78",
        "91dc45c4c18ae22b0bf54a0eadaa0ee01a6e01b01a22047d4812b4f1b672ba7d",

        "0cef285365e8b634d04ef2c50749ad2677588435f059f297e61c30d1b213838d",
        "728f554ee53726292062ebb3487831fdc0902adaf4274af01cd2013a8a5c9730",
        "677212f455e7a6fb518f7721dae441e2ac32acaa7d88e159b7b577a1fb2ae245",
        "e8f1700e83b4aacf6168a73592dd0a3eba596114bbaf3f25e164c38c079306ab",
        "7b6aa89c1e8f95ec461d965fc87618ecc9ae838f8e6e640f93e702cdbbec3bc9",
        "ed0691518d4675e96216bb564f73f801018938e1f4dec354245633ef9cab432f",
        "6023b555525d4e232daec1d68c217d8b9bf224efab6c1244ad75e7cf70c57579",
        "b4ce64c9b5c20ad076e2b6e9d1e4d7ef0d989fadbb154a0d8a9def8ada48b27a",
        "5591fc46d1cd8caf1d0f995493c2f9b739963df93f09a6af691792dad6adb927",
        "62dabd4b38788eb81f5a1f52b29932c9bba27192796c16bfb9209ec557f9d143",
        "fc6dc8711aa104b291629bb92b24a6ab9314b14fa14665b18d0d24535b5e8920",
        "4f98c2d585cb13c1768d4b74d7283f67ab50612f588ac5e0aa8dede2bb41cc59",
        "44d63e3e306494bf70e9c4857baa76b34692ff13880d86cd8eca904f6cd3097b",
        "a2e708792ca5ce1c0782c398f594b26129b56cd40531cd511aafa31dab67083a",
        "bb11019259401d1a3420dd4619695374b0b05cc66e435aab24cac764ab1660cf",
        "850f07f821a13994f056f5f994dcc232364ee589cfd9d28d84f15913513c383c",
        "fc7000e999a9c6acf033fe4e5ddc1c948e6e76e3c6a5a852e9169cd5dffe1d83",
        "512d27e3b243a5181e5d116c9f2a63ccb6a32d1a7752fdd8c7b3299a3d7aafa3",
        "bf5f118ee0396e74c69c43e339c41f9fd0f7b52561deac2d41296ab09e5e8828",
        "08bbb512a1cd3878a7495bf5eea074e2ed266408eb604ac28b85a6d9ef00eecd",
        "bd66c024787ac0c3c0aeabd190988455fe20ce3a44c7f3975451c99bc497a97d",
        "ee2216345bb9ca5cb5e74c8fe60e0a81b33298c7b560d04231c37dda215768f1",
        "6e039d6d485f71eac64a468acba44170f33e66d02bfa5d1d21631cfb1094389e",
        "43aacb0e8c4d4e9599dbd454002e54bfa13affb4f6de863b62cef02f999d391c",
        "fd1ef2dcd360988663811233de4e4027ca2c0c97e6f075743fe921947f7da0da",
        "c49b241d508f441e8fc978c9f4978e4299b9aa17f45727611c56fd2ce72bcbed",
        "48b41ffa280574db5c156cc97144c552f6d5ca0b2efbdba3eedea6186d473ec4",
        "83cf92b0f31cc2a5f9a10d0c23698827f76e81a404addee1502128313dd68079",
        "713eaf5fa1f414e0f19ef947e000a7a582ae82708c28a4cbc45d0a38232fa6f2",
        "cb9c9b3d7bd3cbf1dc6e10e6a355bc857001362609393fb4d2bb73cdedd32264",
        "b9b73c0c800b5682c99e1955ffd6ba998b8e009e3c7bc433f44b86a3428bc904",
        "645e45e66314a999033efc92ca38330db389e5e0756c94f57c47407920b9bb1c",
        "d2d15c3e916f03415f1a283d65bf1f3cfcd8ac6e6935ceea46925300f4abfe87",
        "9ccb2d7ad15470c349aa22ed7ac0e79808f450bb8141780219c8b8e87a7fa60a",
        "30548441cd73001a062eeaa58650ce08588749a98322e2fd22c270bf0d4ab2a0",
        "cc4fb53ad4a6a248ac2f01c9a35bc016a14e7439c98b98fb84a798c177f632e7",
        "7cc681cadde4c89e8c5bb0919ce717103fe94053f0b2e17a75eb909aac5afb4e",
        "e6da38b98b9293271f32939467eab66e300f83b9ae0d917d67fc8a3a1c03bcab",
    )

    fun migratePromptSettings(settings: AppSettings): AppSettings {
        if (settings.promptCatalogVersion >= CURRENT_CATALOG_VERSION) return settings
        val preset = BUILT_IN_PRESETS.first { it.id == "default" }
        val current = PromptPreset("legacy_manual", "升级前手动设置", settings.summaryPrompt,
            settings.companionPrompt, settings.floatingPrompt, recordPrompt = settings.recordPrompt,
            studyQuestionPrompt = settings.studyQuestionPrompt)
        val saved = settings.customPromptPresets
        fun fields(p: PromptPreset) = listOf(p.summaryPrompt, p.companionPrompt, p.floatingPrompt, p.recordPrompt, p.studyQuestionPrompt)
        val manual = fields(current).zip(fields(preset)).any { (text, default) ->
            text.isNotBlank() && text != default && java.security.MessageDigest.getInstance("SHA-256")
                .digest(text.trim().toByteArray()).joinToString("") { "%02x".format(it) } !in retiredHashes
        }
        val backup = manual && saved.none { fields(it) == fields(current) }
        return settings.copy(
            activePromptPresetId = preset.id, promptCatalogVersion = CURRENT_CATALOG_VERSION,
            recordPrompt = preset.recordPrompt, summaryPrompt = preset.summaryPrompt,
            companionPrompt = preset.companionPrompt, floatingPrompt = preset.floatingPrompt,
            studyQuestionPrompt = preset.studyQuestionPrompt,
            customPromptPresets = if (backup) saved + current else saved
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
    /** Tavily 联网搜索 API Key（备用检索服务；仅在不支持原生联网、原生被拒或未实际触发时兜底） */
    val tavilyApiKey: String = "",
    /** 例外开关：强制优先使用 Tavily（默认关闭；设计初衷为原生联网优先） */
    val preferTavilyWhenConfigured: Boolean = false,
    val webSearchPolicyVersion: Int = 2,
    val summaryPrompt: String = PromptDefaults.DEFAULT_SUMMARY_PROMPT,
    val companionPrompt: String = PromptDefaults.DEFAULT_COMPANION_PROMPT,
    val floatingPrompt: String = PromptDefaults.DEFAULT_FLOATING_PROMPT,
    val recordPrompt: String = PromptDefaults.DEFAULT_RECORD_PROMPT,
    val studyQuestionPrompt: String = PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT,
    val studyClozeWordBankDefault: Boolean = false,
    val studyShowClozeHint: Boolean = false,
    val studyAutoGenerate: Boolean = false,
    val studyAutoAdvanceChoice: Boolean = false,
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
    val overtimeGraceMinutes: Int = 5,
    val autoAdvanceWeek: Boolean = true,
    /** 课间暂停后按课表下一小节开课时间自动恢复录音 */
    val autoResumeBreakEnabled: Boolean = true,
    /** 课间到点自动续录时给予 25ms 轻震提示 */
    val autoResumeVibrate: Boolean = true,
    val trustedEduHosts: Set<String> = emptySet(),
    val savedModelProfiles: List<SavedModelProfile> = emptyList(),
    val recordingAudioSource: String = "classroom_far",
    val includeSavedRecorderQa: Boolean = false,
    val localAsrLanguage: String = "auto",
    val audioEnhanceEnabled: Boolean = true,
    val audioBitrateKbps: Int = 64,
    /** 全局外观风格："system"（跟随系统）/"light"（洁净浅色）/"dark"（静谧暗夜） */
    val uiAccent: String = "松石青",
    val matchHomeIcon: Boolean = false,
    val uiThemeMode: String = "system",
    /** 暗夜模式启用 OLED 纯黑底色（降低夜间泛光与功耗） */
    val uiOledDark: Boolean = false,
    /** 讲义阅读纸面底色（仅日间模式生效）："system"（纯净白）/"warm"（羊皮暖纸）/"sage"（松烟灰纸） */
    val readingPaperTone: String = "system",
    /** 笔记重点加粗自定义十六进制颜色（留空时沿用学院蓝同源结构色） */
    val noteHighlightColorHex: String = "",
    /** 讲义阅读字号倍率（0.85f .. 1.25f） */
    val readingFontScale: Float = 1.0f,
    /** 讲义阅读字体："sans"（现代无衬线）/"serif"（书卷衬线） */
    val readingFontFamily: String = "sans",
    /** 讲义行距呼吸感："compact"（紧凑）/"balanced"（适中）/"relaxed"（舒朗） */
    val readingLineHeightMode: String = "balanced",
    /** 讲义平板版心宽度："focused"（专注 660dp）/"standard"（标准 760dp）/"wide"（宽幅 980dp） */
    val readingPageWidthMode: String = "standard",
    /** 重点标记视觉形态："accent"（纯色加粗）/"marker"（荧光马克笔）/"underline"（着重下划线） */
    val readingHighlightStyle: String = "accent",
    /** 手机伴侣远程拍照联动配置："wifi"（热点/Wi-Fi 原图）或 "bluetooth"（经典蓝牙直连） */
    val remoteCameraMode: String = "wifi",
    val remoteCameraHost: String = "",
    val remoteCameraPort: Int = 37891,
    val remoteCameraPin: String = "",
    val remoteCameraDeviceName: String = "",
    val remoteCameraBtAddress: String = "",
    val remoteCameraBtName: String = "",
    // Transient output style resolved from the recording snapshot; not a stored app preference.
    val lectureActivityStyle: Boolean? = null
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
    val linkedNoteId: String?,
    val importedAtMillis: Long? = null
)

data class ScheduledClassBreak(val startWallMs: Long, val endWallMs: Long) {
    fun containsWallTime(wallMs: Long): Boolean = wallMs >= startWallMs && wallMs < endWallMs
}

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
    val updatedAt: Long = 0L,
    /** Schedule snapshot at recording start. Not saved in the note or used to edit ASR. */
    val scheduledBreaks: List<ScheduledClassBreak> = emptyList(),
    // Only a newly captured class opts in, with its local date/zone frozen. Legacy/manual jobs default off.
    val academicTaskZoneId: String = ""
)

enum class BackupConflictPolicy {
    KEEP_LOCAL,
    OVERWRITE,
    KEEP_BOTH
}

data class BackupConflictSample(
    val noteId: String,
    val localTitle: String,
    val backupTitle: String,
    val inTrash: Boolean,
    val crossSemester: Boolean
)

data class BackupMergeSummary(
    val importedCount: Int,
    val overwrittenCount: Int,
    val keptBothCount: Int,
    val skippedCount: Int
) {
    val writtenTotal: Int get() = importedCount + overwrittenCount + keptBothCount
}

data class BackupImportPreview(
    val semesterCount: Int,
    val totalNotesCount: Int,
    val newNotesCount: Int,
    val conflictNotesCount: Int,
    val semesterNames: List<String>,
    val rawJson: String,
    val exportedAtMillis: Long = 0L,
    val crossSemesterConflictCount: Int = 0,
    val trashConflictCount: Int = 0,
    val conflictSamples: List<BackupConflictSample> = emptyList()
)

data class ExcelSheetSummary(
    val index: Int,
    val name: String,
    val rowCount: Int,
    val courseCount: Int
)
