# KJ-pad (KeJiPad)

面向平板与大屏设备的课堂实时语音转写、AI 问答与知识库复习辅助应用（Android / Kotlin + Jetpack Compose）。

## 核心功能

- **课表管理与导入**：支持周视图课表管理、强智教务网页抓取导入与 `.xls` 课表文件解析。
- **课堂实时录音与端云双模 ASR**：
  - 离线端侧推理：基于 `sherpa-onnx`（按需下载 SenseVoice-small int8 与 ct-transformer 标点模型）。
  - 云端流式/分片转写：支持 DashScope / 讯飞等语音识别服务。
- **课堂实时 AI 问答与划词引用**：支持流式 SSE 问答、联网搜索（千问原生联网 / Tavily）、以及在笔记与问答卡片中划词「引用提问」。
- **课后双文档生成与跨课联学**：自动生成「背诵提纲」与「课堂记录」双文档，并提供课程级「AI 陪学」面板与 SQLite FTS 全文检索。
- **课件视觉理解与 GeoGebra 数学实验室**：支持课件拍照识图解析，以及内置离线 GeoGebra HTML5 2D/3D 交互图板。
- **手机伴侣端远程拍照**：通过 `:companion` 与 `:protocol` 模块支持手机端与平板端局域网扫码配对、远程拍照传图。
- **多格式导出**：支持笔记与图表导出（含 `.docx` 等格式）。

## 下载与安装

前往 [Releases](https://github.com/fangxuanfu60-c/KJ-pad/releases/latest) 直接下载预编译 APK（Android 8.0+ / API 26+）：

- `KJ-pad-v1.0.0-debug.apk`：平板主端应用
- `KJ-pad-companion-v1.0.0-debug.apk`：手机拍照助手伴侣端（可选，用于局域网/蓝牙配对远程拍照传图）

## 项目结构

```text
KJ-pad/
├── app/          # 主应用（Android 平板端，Jetpack Compose）
├── companion/    # 手机伴侣端（远程拍照传图）
├── protocol/     # 局域网发现与 HTTP 传输协议模块
└── gradle/       # Gradle Wrapper 与版本目录 (libs.versions.toml)
```

## 构建环境与运行

- **JDK**: 17+（推荐 JDK 21）
- **Android SDK**: `compileSdk = 36`, `minSdk = 26`, `targetSdk = 35`
- **Kotlin / AGP**: Kotlin `2.3.20`, AGP `9.0.1`

在项目根目录配置 `local.properties`（指向本机 Android SDK 路径，已被 `.gitignore` 忽略）后执行：

```bash
# 运行单元测试
./gradlew :app:testDebugUnitTest :protocol:test

# 构建 Debug APK
./gradlew :app:assembleDebug :companion:assembleDebug
```

## 模型与 API 配置说明

- 本仓库**不包含**任何预设 API Key。大模型（DeepSeek / DashScope 等）、视觉模型、云端 ASR 及联网搜索 Key 均在应用内「设置」页面由用户自行填写并保存在本地。
- 离线语音模型默认从 [k2-fsa/sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/releases) 官方 Release 拉取，亦可在设置页填写自定义镜像地址。

## 开源协议

本项目自有源码采用 [Apache License 2.0](LICENSE) 开源。内置第三方组件与资源（如 `app/src/main/assets/geogebra/` 与 `app/libs/sherpa-onnx-2.0.3.aar`）遵循其各自原始协议，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
