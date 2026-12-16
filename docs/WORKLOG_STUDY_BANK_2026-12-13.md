# KJ-pad 学习台重构工作记录（2026-12-13）

> 面向协作者（GPT / 后续维护者）的完整变更档案。记录本次将学习台从「按行提纲解析」升级为「智能挖空为主 + SQLite 持久题库 + 双源单次 AI 命题」的全部架构决策、文件改动、验证结果与遗留边界。

---

## 一、核心架构决策与取舍

1. **题型收敛（禁止 10 题型膨胀）**：
   - 收敛为 **3 种低摩擦题型**：`CLOZE`（智能挖空，默认第一主力，占 ~70%）、`CHOICE`（辨析选择，带 4 项逐项错因解析，占 ~15%）、`SHORT_ANSWER`（踩分背诵，带可勾选得分点 + 易漏提醒 + 一句话记忆，占 ~15%）。
   - `CLOZE` 严禁平板打字精确判分，提供 **点击遮罩逐个揭晓** 与 **词库胶囊点选** 两种零打字交互。
2. **单次双源命题 + Kotlin 本地规则校验（砍掉多段串行 AI 审题）**：
   - 每节课仅发起 **1 次** LLM 请求，同时投喂 `summaryMarkdown`（定范围）+ `lectureRecordMarkdown`（补逻辑、条件与反例）+ `aiQaRecords / aiStudySessions`（课中追问标为 `priority = 1` 个人盲区）。
   - 质量审核全部在 Kotlin 本地完成（拦截作业通知、检查 `CLOZE` 挖空数量 1~3 / 单空 2~18 字 / 挖空占比 ≤ 48%、检查 `CHOICE` 4 选项去重且无题干泄露答案、按题干相似度去重）。
   - **禁止 AI 编造录音时间戳**：`matchedSec` 由本地代码基于 `sourceQuote` 与 `conceptName` 在 `note.transcript` 中真实匹配，未命中则为 `null`。
3. **存储从 `SharedPreferences` 迁至 SQLite v3**：
   - `KeJiDatabaseHelper` 升至 `DB_VERSION = 3`，新增 `study_question_bank` 表（含 `source_hash` 支持增量重编判定，重编时保留已星标/已归档条目并按 `concept_name|question_type` 继承已有复习进度）。
   - 旧 `SharedPreferences("study_desk_v1")` 中的 `tasks` / `selection` / `stages` 保持兼容，未做破坏性清空。

---

## 二、文件改动清单

### 新增文件
| 文件 | 职责 |
|---|---|
| `app/src/main/kotlin/com/kejipad/app/model/StudyBankModels.kt` | `StudyQuestionType`、`StudyRating`（三档自评：`FORGOT/PARTIAL/MASTERED`）、`ClozeSegment`、`StudyBankQuestion`（含 `{{1\|答案\|提示}}` 解析器与 JSON 编解码）、`StudySpacing` 三档间隔复习算法 |
| `app/src/main/kotlin/com/kejipad/app/ui/StudyBankPracticeDialogs.kt` | `StudyBankQuestionDialog` 统一路由 + `ClozePracticeDialog`（点击揭晓 & 词库点选双模式）+ `BankChoiceDialog`（逐项 A/B/C/D 错因解析）+ `ShortAnswerDialog`（可勾选得分点 Checkbox 清单 + 自动推荐自评档位）+ `ProvenanceCard` 课堂依据回源卡片 |
| `app/src/test/kotlin/com/kejipad/app/StudyBankEngineTest.kt` | 单元测试：覆盖挖空语法解析与 JSON 往返、规则校验器拦截（过长挖空/作业噪音/答案泄露）、本地转写时间戳匹配、本地挖空兜底与三档间隔复习算法 |

### 修改文件
| 文件 | 改动摘要 |
|---|---|
| `app/src/main/kotlin/com/kejipad/app/data/KeJiDatabaseHelper.kt` | `DB_VERSION: 2 -> 3`；新增 `study_question_bank` 表及索引 `idx_study_bank_scope`；新增 `loadStudyQuestions`、`replaceNoteStudyQuestions`（保留星标与进度继承）、`updateStudyQuestionReview`、`updateStudyQuestionFlags`、`deleteStudyQuestion` |
| `app/src/main/kotlin/com/kejipad/app/data/AppRepository.kt` | 暴露 5 个 SQLite 题库访问封装方法，复用单例 `KeJiDatabaseHelper` |
| `app/src/main/kotlin/com/kejipad/app/ui/StudyAiQuestionGenerator.kt` | 新增 `computeNoteSourceHash`、`matchTranscriptTimestampSec`、`validateAndParseLectureQuestions`、`generateForLecture`（单次双源命题）、`buildLocalClozeFallback`（零成本本地挖空兜底）；保留旧 `parseAiQuestionsJson` 兼容既有单测 |
| `app/src/main/kotlin/com/kejipad/app/ui/StudyDesk.kt` | `StudyStore` 新增 `bankQuestions`（SQLite 驱动）、`localStars`、`reloadBank`、`saveLectureBank`、`rateBankQuestion`、`toggleStar`、`deleteBankQuestion` |
| `app/src/main/kotlin/com/kejipad/app/ui/StudyWorkspace.kt` | 首页去技术化：顶部仅保留「今日复习 + 题库管理」与课程/讲次筛选；默认展示 `智能挖空` 首位、统计主卡（待复习/新知识/薄弱/掌握率）、复习策略（系统学习/薄弱巩固/我的收藏/完整自测）、按知识章节折叠的进度列表；新增 `StudyBankManagerDialog` 收拢按讲次 AI 增量精编、笔记变更提示（`sourceHash` 比对）与本地兜底范围核对 |

---

## 三、验证与真机状态

- **构建与测试命令（PowerShell 5.1）**：
  ```powershell
  $env:JAVA_HOME = "D:\Android\jdk-21\jdk-21.0.13+9"
  Set-Location "D:\WorkBuddy\2026-12-04-21-34-15\KeJiPad-redesign"
  & "C:\Users\Administrator\.gradle\wrapper\dists\gradle-9.1.0-bin\a7zz1zpvyl3jaouarz82m4yky\gradle-9.1.0\bin\gradle.bat" :protocol:test :app:testDebugUnitTest :app:assembleDebug --console=plain
  ```
- **验证结果**：`BUILD SUCCESSFUL in 30s`（`:protocol:test`、`:app:testDebugUnitTest` 含 `StudyQuestionEngineTest` 与 `StudyBankEngineTest` 全部通过，零编译警告）。
- **真机部署**：已通过 `adb -s HA1YHKMZ install -r` 安装最新 `app/build/outputs/apk/debug/app-debug.apk` 并拉起运行（`PID: 24207`）。

---

## 四、给后续维护者（GPT）的延伸边界（暂未做，按需迭代）

1. **回看笔记自动定位录音秒数**：当前 `ProvenanceCard` 展示真实匹配到的 `matchedSec`（如 `32:16`），点击「回看笔记」已直达 `NotesScreen` 对应 `noteId`；若需点击后自动滚动到对应小节并 seek 音频播放器至 `matchedSec`，可在 `MainScreen.kt` 的 `onOpenNoteById` 透传可选 `seekSec: Int?` 给 `NotesScreen`。
2. **题库导出考前复习卷**：可复用 `NoteExportEngine.kt`，将 `study_question_bank` 中「全部错题 / 星标必考 / P1 核心题」一键导出为 Markdown / PDF（题目版 + 含解析答案版）。
3. **手工编辑单题**：目前支持收藏、跳过与按讲次重编；如需要用户在「题库管理」里直接删除或微调单道题干，可在 `StudyBankManagerDialog` 展开某讲题目列表并接入已写好的 `store.deleteBankQuestion(id)`。


---

## 五、第二阶段重构记录（UI 风格统一 + 双栏工作台 + 待办归位课表 + 命题解耦）

> 针对真机首版验收反馈（学习台 UI 与全站割裂、右侧课表/待办/近期课程/知识章节冗余、弹窗做题局促、挖空占位符过于抢眼、原总结 Prompt 电报体导致出题生硬），完成以下彻底重构：

### 1. 模块职责归位与界面统一
- **彻底清理学习台冗余**：删除学习台内的「下一节课」「近期课程」「最近笔记」「课程资料弹窗」「历史问答弹窗」及「知识章节」大列表，回归纯粹的刷题与复习工作台。
- **作业待办无缝迁入课表**：新增 `app/src/main/kotlin/com/kejipad/app/ui/ScheduleTasksDialog.kt`（复用原 `study_desk_v1` 的 `t:<len>:<sem>:` 前缀，既有待办数据零丢失），在 `ScheduleScreen.kt` 顶栏加入带未完成数字角标的「待办」入口。
- **学习台改造成全站统一的双栏工作台**：
  - 严格对齐 `KeJiRadius`（Container `16.dp` / Card `12.dp` / Control `8.dp`）与 `1.dp outlineVariant` 细边框，清除无边框大圆角与大块半透明蓝底。
  - **顶栏单行克制**：左「学习台 + 课程/讲次紧凑筛选」，右仅「题库管理 + `⋯` 更多菜单（学习偏好 / 导出考前自测卷 / 刷新题库）」。
  - **平板双栏沉浸刷题（`>= 720.dp`）**：左 30% 题单索引（状态胶囊 + 题型筛选 + 双行题单，行内零按钮墙），右 70% 居中限宽（`maxWidth = 680.dp`）沉浸刷题区（告别居中黑框弹窗）+ `AnimatedContent` 顺滑切题 + 本轮复习结算页（`StudySessionSummaryStage`，支持一键重刷本轮薄弱题）+ 单题删除带 Snackbar 撤销。

### 2. 试卷风挖空占位符与全局「学习偏好」
- `ClozeStageContent` 占位符改为干净的试卷风 **`（　　　　）`**（多空显示 **`（ ①　　　）`**），不再把提示词塞进句子正文破坏阅读流畅度。
- `AppSettings`（`Models.kt` & `AppRepository.kt`）新增并持久化 3 项学习偏好：
  - `studyClozeWordBankDefault`（智能挖空默认开启词库点选）
  - `studyShowClozeHint`（挖空默认显示简短语义提示）
  - `studyAutoAdvanceChoice`（辨析选择答对自动切下一题）

### 3. 命题与背诵提纲彻底解耦 + 考前自测卷导出
- **独立第 5 栏 Prompt**：`AppSettings` 新增 `studyQuestionPrompt`，在 `SettingsScreen.kt` 的「Prompt 工作台」新增第 5 个标签「学习台命题」，不干扰现有 4 栏及用户自定义预设。
- **AI 双源主次翻转**：`StudyAiQuestionGenerator.generateForLecture` 明确以 AI 整理后的 `lectureRecordMarkdown`（课堂记录）为完整自然句蓝本，以 `summaryMarkdown`（背诵提纲）为考点清单，严禁照抄电报体残句与表格拼接串；原始 ASR `note.transcript` 不进 AI 提示词，仅在本地用于真实时间戳回溯匹配。
- **本地兜底复用加粗答案词**：`OutlinePractice.kt` 的 `StudyPoint` 新增 `boldTerms` 保留提纲正文里的 `**核心词**`，`buildLocalClozeFallback` 优先挖这些精准答案词。
- **一键导出考前自测卷**：`StudyAiQuestionGenerator.exportReviewSheetMarkdown` 生成「前半空白试题（`（ ＿＿＿＿ ）`）+ 后半答案/逐项错因/踩分点」Markdown 并通过 `CourseStorageManager` 同步保存与分享。

### 4. 最新验证与实机状态
- 新增 `outlineBoldTermsDriveLocalClozeAndReviewSheetExportsBothParts` 单测，`:protocol:test`、`:app:testDebugUnitTest`、`:app:assembleDebug` 零警告通过（`BUILD SUCCESSFUL in 1m 31s`）。
- 已通过 `adb -s HA1YHKMZ install -r` 安装最新 `app-debug.apk` 并拉起运行（`PID: 29041`）。


---

## 六、第三阶段精修记录（实机截屏审视驱动：视觉重心重排 + 原始转写优先主源 + 考点坐标锚定）

> 通过 `adb exec-out screencap` 获取实机前后对比截屏（`D:\Projects\KJ-pad-backup\2026-12-13-ui-review\study_current.png` vs `study_after_v3_loaded.png`），直接修复以下三类实机问题：

1. **数据源脱离个人阅读偏好绑架（原始转写优先）**
   - `StudyAiQuestionGenerator.generateForLecture` 调整输入优先级：**优先直接读取 `note.transcript`（经 `formatTranscriptCompactForLlm` 压缩的原始课堂语音实录）+ 课件/板书 OCR + 课中追问**；仅在无原始转写的纯文本老笔记上降级使用 `lectureRecordMarkdown` / `summaryMarkdown`。
   - 系统提示词强制「脱离笔记独立可读」规则，要求 `conceptName` 为明确考查目标、`clozeTemplate` 为自带完整主语和语境的自然书面句、`distractorWords` 与空词保持严格同词性。
   - 同步更新 `PromptDefaults.DEFAULT_STUDY_QUESTION_PROMPT` 与 `computeNoteSourceHash`（纳入 `transcript` 指纹）。
2. **消除本地兜底的“弱智词库”与废话前缀**
   - `buildLocalClozeFallback` 不再把同课其他小节标题塞进 `distractorWords`（词库点选仅在 AI 精编题启用）；移除正文重复前缀与和标题同名的废话提示词。
3. **视觉重心与信息层级重构（实机截屏验证通过）**
   - **题型筛选上移顶栏**，左侧题单顶部精简为单行 4 态切换（`待复习 / 薄弱 / 收藏 / 全部`），每行副标题改显真实所属讲次与小节（不再复读课程名和题型名）。
   - **右侧重构为“柔和暖米画布 + 垂直居中纸质考题卡”**：彻底消除 60% 死白空洞与底部通栏巨长绿条；卡头置顶醒目**考点坐标面包屑**（`课程 › 讲次 › 小节` + `考查：...`），正文放大至 `17.5sp / 行高 30sp` 搭配纯净试卷风空括号 `（　　　　）`，底栏左侧提供「本地速刷 · AI 原声精编本讲」一键升级入口，右侧为紧凑主按钮。
- **最新构建与实机状态**：`BUILD SUCCESSFUL in 49s`（零警告，全单测通过），已安装至 `HA1YHKMZ` 并拉起运行（`PID: 31211`），实机截屏 `study_after_v3_loaded.png` 验证通过。


---

## 七、第四阶段交叉审计与缺陷修复（在 GPT 整块母题版基础上定点补齐 4 处工程缺陷）

> 保留 GPT 6.3 Astra 完成的「整块考点母题（`points[]` 派生简答 / 框架挖空 / 辨析选择）」与干净的讲次目录界面，针对真机数据库实测（`live_check.db`）与代码逐行审计发现的 4 项工程缺陷定点修复：

1. **修复选择题 100% 答案坍缩到 A（`correctIndex = 0`）**：
   - 真机 `study_question_bank` 实测此前 15/15 道 `CHOICE` 题全部为 `correctIndex = 0`。
   - 在 `StudyAiQuestionGenerator.kt` 新增基于 SHA-256 确定性种子的 `deterministicOptionOrder` 与 `shuffleChoiceOptions`，在 `parseConcepts` 落库前同步重排 `(options, optionReasons, correctIndex)`，并修正 `systemPrompt` 示例与 `optionReasons` 禁止带入 A/B/C/D 编号。
   - 在 `StudyBankPracticeDialogs.kt` 的 `ChoiceCardBody` 渲染层同步按 `deterministicOptionOrder("choice-view|${question.id}", size)` 做确定性展示重排并对齐 `optionReasons[origIdx]` 与自动切题判定，使平板上已有的 15 道历史选择题无需重编即可立即均匀分布至 A/B/C/D。
2. **修复 `lectureParts()` 长讲次多源按字符比例错位拼接**：
   - 改为短讲次（`<= limit`）整体单次请求；超长讲次按来源独立语义切块——`课堂实录` 按 `TranscriptSegment` 时间顺序切分并按 `timeSec` 精确对齐 `课件与板书`，`课堂记录` 独立成段，每块仅附带截断后的紧凑 `提纲索引`，彻底消除跨文档位置错配与重复膨胀。
3. **放宽 `sourceQuote` 刚性连续子串校验为“局部锚点 + 局部窗口二元组覆盖率”**：
   - 在 `StudyAiQuestionGenerator.kt` 新增 `isQuoteAnchored(quote, evidenceFlat)`：精确去标点子串直接放行；否则要求命中 3~4 字局部锚点且在局部窗口内达到 `>= 65%` 字符二元组覆盖率，既允许模型轻度清理 ASR 口癖（“啊/呢/对吧/然后”），又拦截跨段拼凑与幻觉；同步将 `matchedSec` 匹配回退到 `matchTranscriptTimestampSec`，并微调 `systemPrompt` 允许删除口语语气词。
4. **修复边界缺陷**：
   - `StudyBankPracticeDialogs.kt` 的 `circledNumbers` 从 `①..⑤` 扩展至 `①..⑩`，完整覆盖六项原则等多点框架挖空。
   - `StudyAiQuestionGenerator.kt` 抽出 `mergeConceptGroups`，将 `.maxBy { ... }` 改为 `.maxByOrNull { ... } ?: group.maxByOrNull { ... } ?: group.first()`，杜绝无 `SHORT_ANSWER` 分组时抛出 `NoSuchElementException`。
5. **回归测试与实机部署**：
   - 在 `StudyConceptTest.kt` 新增 4 组回归测试（选择题洗牌与解析对齐、ASR 去口癖引文锚定与跨段拼凑拦截、长讲次分流与课件按时间戳对齐、无简答分组归并安全）。
   - 执行 `:protocol:test :app:testDebugUnitTest :app:assembleDebug --console=plain` 全通过（`:app` 共 `17` 套件 `162` 项测试，`Failures=0, Errors=0, Skipped=0`，`BUILD SUCCESSFUL in 8s`）。
   - 已安装更新至真机 `HA1YHKMZ`（`app-debug.apk` `99,126,876` 字节，运行 `PID: 9605`，无崩溃日志，实机截屏 `D:\Projects\KJ-pad-backup\2026-12-13-ui-review\after_audit_fix.png`）。

## 2026-12-13 10:19 · 学习台按练习模块分开
- 旧版顶栏默认「全部题型」，做题区按钮只换当前考点，下一题仍取混合队列。现在 StudyWorkspace 的常驻模块栏、按讲次目录、全部/新学/到期/薄弱/收藏/掌握和导出统一使用所选题型。顶部为本学期已练题数，侧栏是当前课程讲次筛选统计，右侧为本轮进度。没有某种题型时不补造、不自动跳模块。
- StudyModules.kt 中 StudyTrack 维护每个模块的课程、讲次、筛选、题目、当日作答/跳过和本轮错题子集。StudyDesk 用独立 study_navigation_v1 按学期和题型保存；跨天重置当轮统计，保留位置。未提交草稿、揭晓与勾选用于切模块时恢复，不写入题库。保留原有 AI 生成、出处、题型独立评分、收藏和间隔复习。
- StudyBankPracticeDialogs：答对自动前进仅限选择模块。本轮完成停在结算，可单独重练本轮薄弱题。示例隔离，不循环、不记分。实机发现本地函数引用可捕获旧位置，改用直接回调，禁止切换时覆盖离开模块的进度。
- StudyModulesTest 新增 7 项。:protocol:test (5) :app:testDebugUnitTest (172) :app:assembleDebug 及 :companion:compileDebugKotlin 全通过，零失败、零跳过。
- 同签名覆盖安装 APK SHA-256 a9311967704c9dfc21e0150f84e219eebd765e1f52c4e74455922b9a349aca7c。实机验证第四个考点揭晓一项后切选择再返回、示例选择收尾、挖空薄弱队列跳过至 2/2、切模块与冷启动续练、跳过末题停留结算，已返回挖空全部。未给正式题打分、未发起命题。前后主库、课堂 JSON、原偏好文件和 92 个媒体文件哈希一致；题库 14 挖空、15 选择、19 背诵。


---

## 八、2026-12-13 12:55 · 跨模块闭环飞轮与交互精修（双向定位 + 页内原声微听 + 标重点/板书唤醒 + 键盘快捷键）

> 在保留 GPT 现有页面结构、三主题视觉令牌（`KeJiRadius` / `keJiColors`）与按模块独立复习模型的基础上，打通「学习台 ↔ 知识库 ↔ 录音采集数据」四处高价值跨模块体验断点：

1. **错题卡页内「▶ 听原声 35 秒微听」+ 关联板书图**：
   - `StudyBankPracticeDialogs.kt` 新增生命周期安全的 `StudyAudioSnippetPlayer`（音频存在性异步在 `Dispatchers.IO` 校验，起播提前 3 秒上下文、35 秒自动停播，切题/离页/销毁自动释放 `MediaPlayer`）。
   - `SlideAttachmentsUi.kt` 开放 `internal SlideImageLightboxDialog` 与 `rememberDecodedImageBitmap`，在考题揭示后的 `ProvenanceCard` 中直接展示强相关板书/课件缩略图，点击全屏捏合缩放并可携带时间戳回跳知识库。
2. **「学习台 ↔ 知识库」双向带坐标穿梭**：
   - `MainScreen.kt` / `StudyDesk.kt` / `StudyWorkspace.kt` / `NotesScreen.kt` 打通 `openNoteAt(noteId, seekSec, quote, conceptName)` 与 `onOpenStudyForNote(courseName, noteId)`。
   - **刷题 → 回看笔记**：携带 `matchedSec` 自动切至 `课堂记录 → 原始逐字稿` 并将音频进度条静默预定位至 `(sec - 3)`（不自动外放打扰自习室），`LazyColumn` 挂载后 `scrollToItem` 精准停靠目标时间块与高亮句子，顶部显示可一键原声试听及 **`← 返回刷题`** 的轻量回溯条。
   - **知识库 → 学习台**：知识库详情顶栏（宽屏）与 `⋮` 更多菜单（全尺寸）新增 **`练本讲·N / 去出题`** 入口，直达目标讲次刷题或生成封面（无损保留各模块当天作答游标与未提交进度）。
3. **唤醒课中 `★ 标重点` 锚点并防误拍过滤板书图**：
   - `StudyAiQuestionGenerator.kt` 新增 `extractPriorityAnchors`、`findMatchedAnchor` 与 `findRelevantSlide`：
     - 区分并优先提取 `★ 手动标记` 与 `★ 自动重点`（15 秒桶去重并排除数十条普通提问碎片），在命题提示词注入重点时刻，命中手标锚点 ±40 秒的题目自动提权 `priority = 1`，并在题卡头部及依据卡展示 `★ 手标重点 / 课中重点` 徽章（同时兼容平板既有 48 条库存题）。
     - 依据时间接近度 + 关键词重叠筛选最相关板书图，严格剔除 `误拍/未包含课程/教室桌椅` 等无效截图。
4. **知识库顺序「揭晓下一词」与平板磁吸键盘快捷键**：
   - `NotesScreen.kt` 遮词背诵条新增 **`揭晓下一词`**，免去逐个点按小词块。
   - `StudyPracticeStage` 与 `NotesScreen` 基于 Android `KeyEvent` keycode 与文本框焦点隔离（`isTypingInField` / `isSearchFocused` / `isQaInputFocused`）安全接入外接键盘快捷键：学习台支持 `Space` 揭晓/下一题、`1~4` 选词与三档自评、`P` 听原声、`S` 收藏；知识库支持 `Space` 播/停、`[` / `]` 快退进 10 秒、`M` 切换遮词。
5. **回归测试与实机全链路验收**：
   - `StudyConceptTest.kt` 新增 2 组单测验证锚点提权去重与误拍板书剔除；全仓编译零警告。
   - 完整测试通过：`:protocol:test`（1 套件 5 项全通过）、`:app:testDebugUnitTest`（19 套件 **174 项全通过**，0 失败 0 跳过）、`:app:assembleDebug`（`app-debug.apk` `99,211,868` 字节，SHA-256 `9a60902d23536982d91911566d4714b1bb5b7964e3e76e7ca6a2569750d9f99b`）及 `:companion:compileDebugKotlin` 通过。
   - 真机 `HA1YHKMZ` 安装拉起（`PID: 30330`，无崩溃异常），实机截屏验证通过：
     - 学习台卡片内联原声倒计时播放（`verify_3_playing.png`）
     - `回看笔记` 精准滚动锁定 `59:02-59:53` 原声句与 `← 返回刷题` 回溯条（`verify_5_notes_exact.png`）
     - `← 返回刷题` 无损恢复揭示状态（`verify_6_returned.png`）
     - 知识库 `揭晓下一词 (2/27)` 与 `练本讲` 直达指定课程讲次（`verify_10_reveal_next.png`、`verify_11_notes_to_study.png`）
