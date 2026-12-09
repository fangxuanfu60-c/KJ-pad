# KJ-pad (KeJiPad)

面向 Android 平板与大屏设备的**课堂全流程实时语音转写、随堂 AI 助教与知识库复习系统**（Kotlin + Jetpack Compose），并配套提供手机端远程拍照伴侣应用（`课记拍照助手`）。

---

## 下载与安装

前往 [Releases](https://github.com/fangxuanfu60-c/KJ-pad/releases/latest) 直接下载预编译 APK（要求 Android 8.0+ / API 26+）：

- **`KJ-pad-v1.0.0-debug.apk`**：平板主端应用（核心课堂听记、AI 问答、知识库与导出）
- **`KJ-pad-companion-v1.0.0-debug.apk`**：手机拍照助手伴侣端（可选，用于平板不方便举起拍照时，通过手机局域网/蓝牙配对远程拍黑板/PPT 并直传平板）

---

## 核心使用场景与功能技能

### 1. 课前准备：课表导入与智能提醒
- **周视图课表与桌面微件**：支持按周次、节次展示课程安排，提供桌面课表微件（`TimetableWidget`）直接预览当日课程。
- **多种课表导入方式**：
  - **强智教务网页直抓**：内置教务网页导入器（`EduWebImportActivity` + `QzEduHtmlParser`），支持校内直连与 WebVPN 代理环境登录后一键解析课表与学年学期。
  - **Excel 课表导入**：支持直接解析标准 `.xls` 课表文件（`ExcelScheduleCodec`），自动识别周次、单双周与未排课课程。
- **课前提醒与后台保活**：支持设置课前提前提醒时间（`PreClassAlertActivity`），支持开机恢复闹钟调度及部分 OEM 设备后台保活指引。

### 2. 课中听记：低打扰实时转写与防误触设计
- **极简课堂录音台**：主控台整合「开始/暂停」「标重点」「课件图」「截断识问」「课间小结」「5秒安全锁」「结束」等高频操作，针对平板横屏布局优化，无需翻找二级菜单。
- **5 秒双层防误触安全锁**：暂停与结束录音均受 5 秒解锁窗口保护，避免课中误触导致录音意外中断。
- **端云双模语音识别（ASR）**：
  - **端侧离线免费引擎**：内置 `sherpa-onnx` 推理运行时，支持在设置页按需下载 **SenseVoice-small (int8)** 主模型（约 228 MB）与可选 **ct-transformer (int8)** 离线标点恢复模型，断网环境也可本地分段转写并保留 `[MM:SS]` 时间戳。
  - **云端流式 / 分片转写**：支持接入阿里云百炼 DashScope 实时流式语音识别或讯飞 / 兼容 REST ASR 接口。
- **悬浮窗极简模式**：支持开启系统级悬浮字幕与极简速答悬浮窗（`FloatingCaptionService`），在使用其他 App 看课件 PDF 时也能实时查看转写与快速提问。

### 3. 课中解惑：随堂 AI 问答、划词引用与多模态拍板
- **增量上下文与时效加权**：提问时自动按增量窗口注入课堂实录、课件 OCR 识别结果与已标重点；当提问包含「正在」「现在」「刚才」「讲到哪」等时效词时，优先聚焦实录最近 1~3 分钟与实时尾句作答，避免从头复述整节课。
- **课间工具技能**：
  - **截断识问**：一键截取当前最近片段并识别老师抛出的随堂提问，过滤点名/闲聊废话直给解题思路。
  - **课间小结**：对当前已录制内容快速生成阶段性要点梳理。
  - **划词「引用提问」**：在逐字稿、AI 回答卡片或课堂笔记中长按选中任意段落/公式/表格片段，直接弹出「引用提问」浮层，围绕该句发起追问。
- **联网检索与参考引用**：支持阿里百炼千问原生联网检索（`enable_search`）与 Tavily Search API，回答时保留来源标题与链接引用，降低时效性知识幻觉。
- **课件拍照理解 + 手机伴侣远程拍图**：
  - 支持直接拍照或导入本地/相册图片，调用视觉大模型解析 PPT 公式、图表与板书（`SlideVisionClient`）。
  - **手机拍照助手协同（`:companion` + `:protocol`）**：手机与平板通过扫码/UDP 组播/广播或蓝牙配对后，可在手机端一键拍照（含悬浮快捷拍照按钮），照片自动通过局域网 HTTP 通道回传至平板当前课堂会话并触发 AI 识别。

### 4. 课后复习：双文档笔记、跨课联学与科学渲染
- **课后双文档自动生成**：后台任务队列（`TranscribeAndSummarizeWorker`）在课后自动基于共享前缀提示词（支持大模型 Prefix Caching）生成两份互补文档：
  - **背诵提纲**：高密度考点目录与复习结构，支持「考前冲刺」等预设风格切换。
  - **课堂记录**：去除口癖与同音错字的忠实讲授脉络、推导因果与案例细节。
- **课程级「AI 陪学」与跨课联学**：在知识库中按课程聚合多节课的提纲与记录（`CourseJointStudyPane`），支持跨课对比、总复习追问并标注出处课次。
- **本地 SQLite FTS 全文检索与备份**：支持跨课程笔记全文检索，以及全量知识库/课表数据打包备份与恢复（`KnowledgeBackupCodec`）。
- **富文本与学科可视化渲染**：
  - **LaTeX 数学公式渲染**：原生排版行内与块级公式。
  - **统计图表与架构图 DSL**：支持解析渲染函数/统计图表（`ChartCanvasRenderer`）与知识框架/流程图（`FrameworkCanvasRenderer`）。
  - **内置离线 GeoGebra 数学实验室**：支持将笔记/问答中的 `geogebra` 指令一键拉起 2D/3D 交互图板（`GeoGebraLabActivity`），断网可直接操作。
- **文件库管理与多格式导出**：文件库支持按「全部 / 录音音频 / 导出笔记」分类及学期课程目录检索；支持将笔记连同公式与图表导出为 `.docx` 等格式（`NoteExportEngine`）。

---

## 模型与 API 配置说明

- 本仓库**不包含**任何预设或硬编码 API Key，所有密钥均由用户在应用「设置」页面自行填写并保存在本地。
- **大模型 / 视觉模型 / 云端 ASR**：设置页内置 DeepSeek 官方、阿里百炼千问官方（Compatible Mode / ASR 官方）等端点预设，亦支持自定义任意 OpenAI 兼容接口地址与模型名，并可保存多套配置方案一键切换。
- **离线语音模型**：默认从 [k2-fsa/sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/releases) 官方 Release 下载（国内网络可在设置页展开高级路径填写镜像加速地址）。

---

## 项目架构

```text
KJ-pad/
├── app/          # 平板主应用（Android / Kotlin + Jetpack Compose + WorkManager + SQLite FTS）
├── companion/    # 手机拍照助手伴侣端（远程相机拍照、局域网/蓝牙连接与悬浮触发）
├── protocol/     # 跨端通信协议层（HTTP 服务、分帧 RPC 编解码、会话存储、UDP 发现协议）
└── gradle/       # Gradle Wrapper 与版本目录 (libs.versions.toml)
```

---

## 本地构建与测试

- **环境要求**：JDK 17+（推荐 JDK 21）、Android SDK（`compileSdk = 36`, `minSdk = 26`, `targetSdk = 35`）、Kotlin `2.3.20`、AGP `9.0.1`
- 在项目根目录新建 `local.properties` 并配置本机 `sdk.dir`（已被 `.gitignore` 忽略），随后执行：

```bash
# 运行主端与协议模块单元测试
./gradlew :app:testDebugUnitTest :protocol:test

# 构建主端与伴侣端 Debug APK
./gradlew :app:assembleDebug :companion:assembleDebug
```

---

## 开源协议与第三方声明

本项目自有源码采用 [Apache License 2.0](LICENSE) 开源。内置第三方组件与资源（如 `app/src/main/assets/geogebra/` 与 `app/libs/sherpa-onnx-2.0.3.aar`）遵循其各自原始协议，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
