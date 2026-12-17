# KeJiPad
[中文](README.md)

An Android toolkit for classroom recording, transcription, note-taking, and review. The main tablet app handles timetables, audio, the knowledge base, study practice and files. An optional phone companion, KeJiPad Remote Capture, sends photos of slides or a board to the current note or question on the tablet.

![Sharper timetable widget comparison using synthetic data](docs/previews/timetable-sharpness.png)

## Everyday use

- **Before class: timetable and widget.** Import an Excel timetable or a supported academic portal timetable. Larger home-screen widgets show the week; small ones show today or the next class. Use the gear to choose a theme or hide weekends for that instance. The next-class shortcut only opens preparation; it does not turn on the microphone.
- **During class: recording, transcription and overlay.** An active recording can be paused and is normally ended with Stop in the recorder or the foreground notification. Leaving the app, normally swiping it from Recents, or reaching the scheduled class end no longer stops it automatically. Android force-stop, revoked microphone permission, or a system kill can still interrupt it. The AI may deemphasize chatter during reliably matched breaks without deleting audio or transcript; the collapsed overlay shows status and elapsed time.
- **Templates per class.** Open the correct week and course cell, then Document template (`总结 / 记录模板`). Set a recurring template at this timetable position or an override for only this week. Follow the recurring template clears the one-week override. Same-name classes in different slots are independent. Practicum templates include real preparation, procedure, checks and outcomes without inventing steps. Changing a template never adds a recording alarm.
- **After class: notes, study desk and tasks.** From a note with a transcript, use More → Save a copy with a template (`按模板另存`) to create a separate record or handout. Review questions link to evidence in the same class rather than an unrelated handout. Timetable → Tasks automatically collects only newly processed homework submissions, exams and exam registrations with source wording, a stable name or number, and a definite date. Tasks do not occupy class periods or backfill old notes. Edit, complete, reopen, or confirm deletion per item.
- **File recovery and help.** Multi-select files in the library to move them to the recycle bin; restore them there if needed. Referenced files, active recordings, and queued or running jobs are skipped. Restore does not overwrite an existing name. Reopen the onboarding guide under Settings → Help (`设置 → 使用帮助`).

More previews: [Timetable and class preparation](docs/previews/next-class-widget.png) · [Recording overlay](docs/previews/recording-overlay.png) · [Preview SHA-256](docs/previews/SHA256SUMS). All use synthetic data.

## Phone companion

1. Open the phone companion (`com.kejipad.companion`) and check its current pairing code (`配对码`).
2. From the tablet recorder's image controls, open Remote Capture (`课记随拍`). Choose Hotspot / Wi-Fi (`热点 / Wi-Fi`) and put both devices on the same trusted network. Find and select the phone, then enter its code. You can also copy the connection details from the phone and paste them on the tablet.
3. If network isolation blocks discovery, pair the devices in Android Bluetooth settings and choose Bluetooth Direct (`蓝牙直连`) on the tablet. Confirm and capture on the phone; the image returns to the tablet. Do not expose the service to the public internet or share the pairing code.

## Build and test

- `app/`: main Android app (`com.kejipad.app`); `companion/`: phone app; `protocol/`: shared protocol; `gradle/`: Wrapper and dependency versions.
- Build with JDK 21 targeting JVM 17, Android SDK 36, minimum API 26, and target API 35. Configure Android Studio with your SDK or set `sdk.dir` in your untracked `local.properties`.

~~~powershell
.\gradlew.bat --console=plain --no-parallel :app:testDebugUnitTest :protocol:test :app:compileDebugAndroidTestKotlin
.\gradlew.bat :app:assembleFast :companion:assembleDebug
~~~

Use `--offline` when dependencies are cached. On macOS and Linux use `./gradlew`. Fast main app output goes under `app/build/outputs/apk/fast/`; companion Debug output goes under `companion/build/outputs/apk/debug/`. Existing packages are in [Releases](https://github.com/fangxuanfu60-c/KJ-pad/releases). This source update adds no APKs or Release. Your local build may use a different signer from an installed copy; do not uninstall or clear app data simply to force an upgrade.

## Data and license

Test workbooks are generated from synthetic data. The repository contains no real timetable fixtures, classroom recordings, private signing keys, or model caches. Local Sherpa can transcribe offline after the model is downloaded; use the alternate download source when needed. If you enable a cloud ASR or generation service, relevant data goes to the configured service. Confirm the applicable rules and consent before recording or sharing classroom materials.

First-party code is [Apache 2.0](LICENSE); bundled runtime components, fonts and icons are described in [Third-party notices](THIRD_PARTY_NOTICES.md).
