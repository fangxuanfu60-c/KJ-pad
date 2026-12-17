# 课记Pad（KeJiPad）
[English](README.en.md)

面向高校课堂的 Android 录音、转写和复习工具。平板主端负责课表、课堂记录、知识库、学习台和文件管理；可选的手机陪伴端「课记随拍」可拍板书或 PPT，并把照片交给平板的当前笔记或问答。

![课表小组件高清对照（虚构数据）](docs/previews/timetable-sharpness.png)

## 日常使用

- **课前：课表和小组件。** 可导入 Excel 或兼容教务系统的课表。大尺寸小组件优先周视图，小尺寸显示今日或下一节。齿轮按组件独立设置配色、周末显示；下一节快捷键只打开录音准备，不会自动开麦。
- **课中：录音、转写、悬浮。** 开始录音后可暂停，正常结束需点录音台或前台通知的停止键。离开应用、普通划掉最近任务或到下课时间，不由应用自动停录；Android 强停、麦克风权限撤回或系统清理仍可能中断。在课表预估的课间降低 AI 对闲聊的权重，不删除原始录音或转写。悬浮窗收起时显示状态和时长。
- **课次模板。** 在课表翻到相应周并点课程块，从「总结 / 记录模板」设「这个位置每周」或「仅第 N 周这节」。选「跟随每周」可清除单周覆盖。不同位置的同名课各自保存。实验课模板按有据内容输出前置条件、实际流程、检查点与结果，不编造步骤。换模板不会新增自动开麦提醒。
- **课后：知识库、学习台和待办。** 有逐字稿的笔记可以在「更多 → 按模板另存」里临时换模板，生成独立课堂记录或讲义。学习台优先复习同一课次的有据正文或逐字稿，不跳无关讲义。「课表 → 待办」仅自动收录有原话、有明确名称或编号、日期清楚的新作业截止、考试和考试报名，不占课程格、不回填历史。每条可编辑、标完成或恢复、确认删除。
- **恢复、文件与帮助。** 文件库可多选移入回收站，按需恢复；被课堂引用、等待或正在整理、仍在录音的文件跳过。同名恢复不覆盖原文件。初次使用可走应用引导，之后从「设置 → 使用帮助」重看。

其他预览：[桌面课表和上课准备](docs/previews/next-class-widget.png) · [录音悬浮窗](docs/previews/recording-overlay.png) · [预览 SHA-256](docs/previews/SHA256SUMS)。这些图只使用虚构数据。

## 手机陪伴端

1. 手机打开陪伴端（`com.kejipad.companion`），查看当前「配对码」。
2. 平板在录音台图片入口打开「课记随拍」，选择「热点 / Wi-Fi」，让两端使用同一可信网络。点「查找设备」，选择手机和输入配对码；也可以在手机复制连接信息，粘贴到平板。
3. 网络隔离时，先在两端 Android 系统设置里配对，再在平板选择「蓝牙直连」。手机按提示确认和拍摄，照片返回平板。不要把服务端口暴露到公网，也不要把配对码分享给他人。

## 构建和测试

- `app/`：平板主应用（`com.kejipad.app`）；`companion/`：手机端；`protocol/`：共享通信协议；`gradle/`：Wrapper 与依赖版本定义。
- 以 JDK 21 构建，项目 JVM 目标为 17。Android SDK 36，最低 API 26，目标 API 35。用 Android Studio 配置本机 SDK，或在未追踪的 `local.properties` 中设置 `sdk.dir`。

~~~powershell
.\gradlew.bat --console=plain --no-parallel :app:testDebugUnitTest :protocol:test :app:compileDebugAndroidTestKotlin
.\gradlew.bat :app:assembleFast :companion:assembleDebug
~~~

依赖已缓存时可加 `--offline`。Windows 用 `.\gradlew.bat`，macOS/Linux 用 `./gradlew`。Fast 主包位于 `app/build/outputs/apk/fast/`，陪伴端 Debug 包位于 `companion/build/outputs/apk/debug/`。旧发行包见 [Releases](https://github.com/fangxuanfu60-c/KJ-pad/releases)；此次源代码更新没有新增 APK 或 Release。自行构建的签名可能与现有安装不同，不要为了强制升级而卸载或清除数据。

## 数据和许可证

测试工作簿在测试运行时以虚构资料生成；仓库不包括真实课表、录音、签名私钥或模型缓存。选本地 Sherpa 可在模型下载后离线转写；双源下载失败可切换线路。若启用云端转写或生成，相关内容交给使用者选定的配置服务；录制和分享课堂资料前请确认适用规则和同意。

自有代码遵循 [Apache 2.0](LICENSE)；内置运行时、字体和图标的授权见 [第三方声明](THIRD_PARTY_NOTICES.md)。
