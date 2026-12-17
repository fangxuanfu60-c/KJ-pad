package com.kejipad.app

import com.kejipad.app.ai.DeepSeekAndAsrClient
import com.kejipad.app.ai.LocalSherpaAsrEngine
import com.kejipad.app.data.AppRepository
import com.kejipad.app.data.KnowledgeBackupCodec
import com.kejipad.app.model.AiStudySession
import com.kejipad.app.model.AppSettings
import com.kejipad.app.model.BookmarkAnchor
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.InClassQaEntry
import com.kejipad.app.model.PendingTranscriptionJob
import com.kejipad.app.model.SavedModelProfile
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.SlideAttachment
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.service.ClassroomAudioProcessor
import com.kejipad.app.storage.AudioSegmentMerger
import com.kejipad.app.storage.CourseStorageManager
import com.kejipad.app.storage.ExternalSlideIntakeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.time.LocalDate

class AppRepositoryAndStorageTest {

    @Test
    fun sanitizeSegmentTrimsTrailingDotsAfterTruncationAndFiltersTraversal() {
        val raw = "../../../课记_很长很长很长很长很长很长很长很长很长很长很长很长很长很长很长..."
        val sanitized = CourseStorageManager.sanitizeSegment(raw, "默认")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.endsWith("."))
        assertFalse(sanitized.endsWith("_"))
        assertFalse(sanitized.endsWith(" "))
        assertTrue(sanitized.length <= 48)

        val dotsAtBoundary = "a".repeat(47) + "...bbb"
        val res = CourseStorageManager.sanitizeSegment(dotsAtBoundary, "默认")
        assertFalse(res.endsWith("."))
        assertEquals("a".repeat(47), res)

        val ctrlInput = "课记\u0000名称\t测试\u001F\u007F"
        val safeCtrl = CourseStorageManager.sanitizeSegment(ctrlInput, "未命名")
        assertFalse(safeCtrl.any { it.code < 0x20 || it.code == 0x7F })
        assertEquals("课记_名称_测试", safeCtrl)
        assertEquals("未命名", CourseStorageManager.sanitizeSegment("\u0000\t\u001F", "未命名"))

        val tmpDir = Files.createTempDirectory("kejipad_seg_file_test").toFile()
        try {
            val f = File(tmpDir, "$safeCtrl.txt")
            f.writeText("ok", Charsets.UTF_8)
            assertTrue(f.exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun validateCompatibleBase64SizeRejectsOver8MbAndAllowsSmallFiles() {
        val tmpDir = Files.createTempDirectory("kejipad_size_test").toFile()
        try {
            val smallFile = File(tmpDir, "small.m4a").apply { writeBytes(ByteArray(1024)) }
            DeepSeekAndAsrClient.validateCompatibleBase64AudioSize(smallFile)

            val largeFile = File(tmpDir, "large.m4a")
            RandomAccessFile(largeFile, "rw").use { raf ->
                raf.setLength(DeepSeekAndAsrClient.MAX_COMPATIBLE_BASE64_AUDIO_BYTES + 1024L)
            }
            val err = runCatching {
                DeepSeekAndAsrClient.validateCompatibleBase64AudioSize(largeFile)
            }.exceptionOrNull()
            assertNotNull(err)
            assertTrue(err!!.message!!.contains("filetrans"))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun parseIflytekPollStatusValidatesErrorCode() {
        val errJson = """{"code":"10105","descInfo":"illegal access","content":{}}"""
        val ex = runCatching { DeepSeekAndAsrClient.parseIflytekPollStatus(errJson) }.exceptionOrNull()
        assertNotNull(ex)
        assertTrue(ex!!.message!!.contains("10105"))

        val okJson = """{"code":"000000","content":{"orderInfo":{"status":4},"orderResult":"{}"}}"""
        val (status, result) = DeepSeekAndAsrClient.parseIflytekPollStatus(okJson)
        assertEquals(4, status)
        assertEquals("{}", result)
    }

    @Test
    fun appRepositoryAtomicSaveAndBackupRecoveryPreservesCorruptFile() {
        val tmpDir = Files.createTempDirectory("kejipad_repo_test").toFile()
        try {
            // 1. 第一次保存，然后第二次保存生成 .bak 且不留 .tmp
            AppRepository.saveJsonAtomically(tmpDir, "kejipad_data.json", """{"version":2,"tag":"v1"}""")
            AppRepository.saveJsonAtomically(tmpDir, "kejipad_data.json", """{"version":2,"tag":"v2"}""")

            val mainFile = File(tmpDir, "kejipad_data.json")
            val bakFile = File(tmpDir, "kejipad_data.json.bak")
            assertTrue(mainFile.exists())
            assertTrue(bakFile.exists())
            assertTrue(mainFile.readText().contains("v2"))
            assertTrue(bakFile.readText().contains("v1"))
            assertTrue(tmpDir.listFiles()?.none { it.name.endsWith(".tmp") } == true)

            // 2. 损坏主文件，应自动从 .bak 恢复并转存损坏文件为 .corrupt.<ts>.json
            mainFile.writeText("{corrupt_json", Charsets.UTF_8)
            var loadedPayload = ""
            val msgFromBak = AppRepository.loadWithBackupRecovery(
                dir = tmpDir,
                fileName = "kejipad_data.json",
                nowMillis = 123456L
            ) { raw ->
                if (!raw.contains("version")) error("bad json")
                loadedPayload = raw
            }
            assertNotNull(msgFromBak)
            assertTrue(loadedPayload.contains("v1"))
            assertTrue(File(tmpDir, "kejipad_data.json.corrupt.123456.json").exists())
            assertTrue(mainFile.readText().contains("v1"))

            // 3. 主文件与备份同时损坏时，转存主文件而不覆写为示例数据
            mainFile.writeText("{corrupt_again", Charsets.UTF_8)
            bakFile.writeText("{corrupt_bak", Charsets.UTF_8)
            val msgBothBad = AppRepository.loadWithBackupRecovery(
                dir = tmpDir,
                fileName = "kejipad_data.json",
                nowMillis = 999999L
            ) { raw ->
                if (!raw.contains("version")) error("bad json")
            }
            assertNotNull(msgBothBad)
            val preserved = File(tmpDir, "kejipad_data.json.corrupt.999999.json")
            assertTrue(preserved.exists())
            assertEquals("{corrupt_again", preserved.readText(Charsets.UTF_8))
            assertFalse(mainFile.exists())

            // 4. 主文件缺失但 .bak 存在时，自动从 .bak 恢复并重建主文件
            mainFile.delete()
            bakFile.writeText("""{"version":2,"tag":"from_bak_when_main_missing"}""", Charsets.UTF_8)
            var recoveredTag = ""
            val missingMainMsg = AppRepository.loadWithBackupRecovery(tmpDir, "kejipad_data.json") { raw ->
                if (!raw.contains("version")) error("bad json")
                recoveredTag = raw
            }
            assertNotNull(missingMainMsg)
            assertTrue(recoveredTag.contains("from_bak_when_main_missing"))
            assertTrue(mainFile.exists())
            assertTrue(mainFile.readText(Charsets.UTF_8).contains("from_bak_when_main_missing"))

            // 5. initializeFromDirectory 在主文件缺失且合法 .bak 存在时不覆盖示例数据，而是自动恢复真实数据
            val repoInitDir = Files.createTempDirectory("kejipad_repo_init_bak_test").toFile()
            try {
                val initMain = File(repoInitDir, "kejipad_data.json")
                val initBak = File(repoInitDir, "kejipad_data.json.bak")
                initBak.writeText(
                    """{"version":2,"activeSemesterId":"sem_bak","semesters":[{"id":"sem_bak","name":"备份学期","termCode":"2026-2027-1","startDate":"2026-09-07","currentWeek":8,"slots":[],"courses":[],"unscheduled":[],"notes":[]}],"settings":{}}""",
                    Charsets.UTF_8
                )
                val needsInitialSave = AppRepository.initializeFromDirectory(repoInitDir)
                assertFalse(needsInitialSave)
                assertEquals("sem_bak", AppRepository.activeSemesterId.value)
                assertEquals("备份学期", AppRepository.activeSemester.value.name)
                assertTrue(initMain.exists())
                assertTrue(initMain.readText(Charsets.UTF_8).contains("备份学期"))
            } finally {
                repoInitDir.deleteRecursively()
            }

            // 6. 正常文件加载返回 null
            AppRepository.saveJsonAtomically(tmpDir, "kejipad_data.json", """{"version":2,"tag":"ok"}""")
            val okMsg = AppRepository.loadWithBackupRecovery(tmpDir, "kejipad_data.json") { raw ->
                assertTrue(raw.contains("ok"))
            }
            assertNull(okMsg)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun b3KnowledgeBackupPreviewMergeAndPendingJobState() {
        val existing = listOf(
            SemesterData(
                id = "sem_1",
                name = "2026-2027-1",
                termCode = "2026-2027-1",
                notes = listOf(
                    ClassNote(
                        id = "n_conflict",
                        courseName = "拟例课10",
                        title = "本地旧版标题",
                        createdAtText = "2026-11-20",
                        room = "2-209",
                        summaryMarkdown = "本地正文"
                    )
                )
            )
        )
        val backupJson = """
            {
              "semesters": [
                {
                  "semester": "2026-2027-1",
                  "termCode": "2026-2027-1",
                  "notes": [
                    {
                      "id": "n_conflict",
                      "courseName": "拟例课10",
                      "title": "备份新版标题",
                      "createdAtText": "2026-11-20",
                      "room": "2-209",
                      "summaryMarkdown": "备份覆盖正文"
                    },
                    {
                      "id": "n_new",
                      "courseName": "拟例课04",
                      "title": "新增知识库笔记",
                      "createdAtText": "2026-11-21",
                      "room": "2-135",
                      "summaryMarkdown": "全新知识点"
                    }
                  ]
                },
                {
                  "semester": "2025-2026-2",
                  "termCode": "2025-2026-2",
                  "notes": [
                    {
                      "id": "n_prev_sem",
                      "courseName": "测量学",
                      "title": "跨学期恢复",
                      "createdAtText": "2026-05-10",
                      "room": "1-101",
                      "summaryMarkdown": "跨学期笔记"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val preview = KnowledgeBackupCodec.previewBackup(backupJson, existing).getOrThrow()
        assertEquals(2, preview.semesterCount)
        assertEquals(3, preview.totalNotesCount)
        assertEquals(2, preview.newNotesCount)
        assertEquals(1, preview.conflictNotesCount)

        // 1. 不覆盖冲突：保留本地 n_conflict，新增 n_new 与跨学期 n_prev_sem（共写入 2 篇）
        val (keepMerged, keepCount) = KnowledgeBackupCodec.mergeBackup(backupJson, existing, overwriteConflicts = false).getOrThrow()
        assertEquals(2, keepCount)
        assertEquals(2, keepMerged.size)
        val sem1Keep = keepMerged.first { it.termCode == "2026-2027-1" }
        assertEquals("本地旧版标题", sem1Keep.notes.first { it.id == "n_conflict" }.title)
        assertEquals(2, sem1Keep.notes.size)

        // 2. 覆盖冲突：更新 n_conflict 并新增 2 篇（共写入/更新 3 篇）
        val (overMerged, overCount) = KnowledgeBackupCodec.mergeBackup(backupJson, existing, overwriteConflicts = true).getOrThrow()
        assertEquals(3, overCount)
        val sem1Over = overMerged.first { it.termCode == "2026-2027-1" }
        assertEquals("备份新版标题", sem1Over.notes.first { it.id == "n_conflict" }.title)

        // 3. 验证 PendingTranscriptionJob 断点任务数据模型
        val job = PendingTranscriptionJob(
            noteId = "n_job",
            semesterId = "sem_1",
            semesterName = "2026-2027-1",
            courseId = "c_1",
            courseName = "形势与政策7",
            room = "3-B203",
            audioPath = "/tmp/a.m4a",
            durationSec = 1800,
            week = 13,
            dashScopeTaskId = "task_12345",
            state = "POLLING"
        )
        assertEquals("task_12345", job.dashScopeTaskId)
        assertEquals("POLLING", job.state)
    }

    @Test
    fun semesterStartDateMondayAlignmentAndWeekCalibration() {
        // 1. 支持不同分隔符并自动吸附到该周周一（2026-09-02 为周三 -> 对齐到 2026-08-31 周一）
        val aligned = AppRepository.normalizeAndAlignMonday("2026/9/2", alignToMonday = true).getOrThrow()
        assertEquals("2026-08-31", aligned)

        // 2. 2026-11-27（周五，所在周周一为 2026-11-23）：
        // 若开学第1周周一是 2026-09-07，则为第 12 周；若开学第1周周一是 2026-08-31，则为第 13 周
        val nov27 = LocalDate.of(2026, 11, 27)
        assertEquals(12, AppRepository.calculateWeekFromDate("2026-09-07", today = nov27))
        assertEquals(13, AppRepository.calculateWeekFromDate("2026-08-31", today = nov27))

        // 3. 当用户今天（2026-11-27）反推校准为第 13 周时，应自动算出第1周周一 = 2026-08-31
        val inferred = AppRepository.inferStartDateFromCurrentWeek(13, today = nov27)
        assertEquals("2026-08-31", inferred)
    }

    @Test
    fun freshInstallSeedsBlankStateWithoutPersonalOrSchoolInfo() {
        val dir = Files.createTempDirectory("kejipad_clean_seed_").toFile()
        try {
            val loaded = AppRepository.initializeFromDirectory(dir)
            assertTrue(loaded)
            assertTrue(AppRepository.courses.value.isEmpty())
            assertTrue(AppRepository.notes.value.isEmpty())
            assertTrue(AppRepository.allDeletedNotesWithSemester().isEmpty())
            assertEquals("", AppRepository.settings.value.lastEduUrl)
            assertFalse(AppRepository.activeSemester.value.name.contains("海"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun recycleBinSoftDeleteAndRestorePureRoundTrip() {
        val note1 = ClassNote(
            id = "n_trash_1",
            courseName = "高等数学",
            title = "极限与连续",
            createdAtText = "2026-11-30 10:00",
            room = "A-101",
            aiQaRecords = listOf(
                InClassQaEntry(
                    id = "qa_1",
                    timeSec = 120,
                    question = "洛必达法则前提是什么？",
                    answerMarkdown = "0/0或∞/∞型未定式且邻域可导"
                )
            )
        )
        val note2 = ClassNote(
            id = "n_keep_2",
            courseName = "高等数学",
            title = "导数",
            createdAtText = "2026-11-30 11:00",
            room = "A-101"
        )
        val semesters = listOf(
            SemesterData(id = "sem_1", name = "当前学期", termCode = "default", notes = listOf(note1, note2))
        )

        val trashed = AppRepository.moveNoteToTrashPure(semesters, "n_trash_1", nowMillis = 123456789L)
        assertEquals(1, trashed.first().notes.size)
        assertEquals("n_keep_2", trashed.first().notes.first().id)
        assertEquals(1, trashed.first().deletedNotes.size)
        assertEquals("n_trash_1", trashed.first().deletedNotes.first().id)
        assertEquals(123456789L, trashed.first().deletedNotes.first().deletedAtMillis)
        assertEquals(1, trashed.first().deletedNotes.first().aiQaRecords.size)

        val restored = AppRepository.restoreNoteFromTrashPure(trashed, "n_trash_1")
        assertEquals(2, restored.first().notes.size)
        assertTrue(restored.first().deletedNotes.isEmpty())
        val restoredNote = restored.first().notes.first { it.id == "n_trash_1" }
        assertEquals(0L, restoredNote.deletedAtMillis)
        assertEquals("洛必达法则前提是什么？", restoredNote.aiQaRecords.first().question)
    }

    @Test
    fun savedModelProfilesAndAiQaRecordsPersistAcrossDirectoryReload() {
        val dir = Files.createTempDirectory("kejipad_persist_").toFile()
        try {
            AppRepository.initializeFromDirectory(dir)
            val customSettings = AppSettings(
                deepseekApiKey = "sk-test",
                deepseekModel = "deepseek-flash",
                lastEduUrl = "",
                recordingAudioSource = "unprocessed",
                audioEnhanceEnabled = false,
                audioBitrateKbps = 64,
                savedModelProfiles = listOf(
                    SavedModelProfile(
                        id = "prof_llm_1",
                        name = "DeepSeek极速",
                        targetType = "llm",
                        baseUrl = "https://api.deepseek.com",
                        apiKey = "sk-test",
                        model = "deepseek-flash"
                    ),
                    SavedModelProfile(
                        id = "prof_asr_1",
                        name = "阿里百炼Paraformer",
                        targetType = "asr",
                        baseUrl = "https://dashscope.aliyuncs.com/api/v1",
                        apiKey = "sk-asr",
                        model = "paraformer-v2",
                        liveAsrMode = "dashscope_ws",
                        liveAsrModel = "paraformer-realtime-v2"
                    )
                )
            )
            val noteWithQa = ClassNote(
                id = "n_qa_persist",
                courseName = "土地经济学",
                title = "地租理论",
                createdAtText = "2026-11-30 09:00",
                room = "1-202",
                aiQaRecords = listOf(
                    InClassQaEntry(
                        id = "qa_persist_1",
                        timeSec = 310,
                        question = "级差地租 I 与 II 的区别？",
                        wireUserPrompt = "【片段】级差地租 I 与 II 的区别？",
                        fromFloatingCompact = true,
                        reasoningMarkdown = "先对比产生条件，再归纳归属对象。",
                        answerMarkdown = "前者源于肥力与位置差异，后者源于连续追加投资生产率差异。",
                        promptTokens = 24000,
                        cacheHitTokens = 21600,
                        completionTokens = 512
                    )
                ),
                aiStudySessions = listOf(
                    AiStudySession(
                        id = "sess_p1",
                        title = "核心概念归纳",
                        createdAtText = "11-30 22:20",
                        turns = listOf(
                            InClassQaEntry(
                                id = "qa_sess_turn_1",
                                timeSec = 0,
                                question = "帮我梳理级差地租逻辑",
                                reasoningMarkdown = "推演边际土地决定原则。",
                                answerMarkdown = "直答结论：劣等地生产价格决定农产品社会价格。"
                            )
                        )
                    )
                )
            )
            val sem = SemesterData(
                id = "sem_p1",
                name = "测试学期",
                notes = listOf(noteWithQa)
            )
            AppRepository.persistDirectorySnapshotForTest(dir, customSettings, listOf(sem))

            // 清空内存状态，再模拟重启从原目录重新加载
            AppRepository.resetForTest()
            assertTrue(AppRepository.notes.value.isEmpty())
            assertTrue(AppRepository.settings.value.savedModelProfiles.isEmpty())

            // 命中已有快照文件时 initializeFromDirectory 返回 false（无需重新 seed）
            assertFalse(AppRepository.initializeFromDirectory(dir))
            val reloaded = AppRepository.settings.value
            assertEquals(2, reloaded.savedModelProfiles.size)
            assertEquals("unprocessed", reloaded.recordingAudioSource)
            assertFalse(reloaded.audioEnhanceEnabled)
            assertEquals(64, reloaded.audioBitrateKbps)
            assertEquals("DeepSeek极速", reloaded.savedModelProfiles[0].name)
            assertEquals("asr", reloaded.savedModelProfiles[1].targetType)
            assertEquals("paraformer-realtime-v2", reloaded.savedModelProfiles[1].liveAsrModel)

            val reloadedNote = AppRepository.notes.value.first { it.id == "n_qa_persist" }
            assertEquals(1, reloadedNote.aiQaRecords.size)
            assertEquals("级差地租 I 与 II 的区别？", reloadedNote.aiQaRecords.first().question)
            assertEquals("【片段】级差地租 I 与 II 的区别？", reloadedNote.aiQaRecords.first().wireUserPrompt)
            assertTrue(reloadedNote.aiQaRecords.first().fromFloatingCompact)
            assertEquals(24000, reloadedNote.aiQaRecords.first().promptTokens)
            assertEquals(21600, reloadedNote.aiQaRecords.first().cacheHitTokens)
            assertEquals(512, reloadedNote.aiQaRecords.first().completionTokens)
            assertEquals("先对比产生条件，再归纳归属对象。", reloadedNote.aiQaRecords.first().reasoningMarkdown)
            assertEquals(310, reloadedNote.aiQaRecords.first().timeSec)
            assertEquals(1, reloadedNote.aiStudySessions.size)
            assertEquals("核心概念归纳", reloadedNote.aiStudySessions.first().title)
            assertEquals("推演边际土地决定原则。", reloadedNote.aiStudySessions.first().turns.first().reasoningMarkdown)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun mergeClassNotesPureOffsetsTimelineAndCombinesAiSessions() {
        val part1 = ClassNote(
            id = "n_p1",
            courseName = "城市规划管理与法规",
            title = "第 14 周 · 城市规划管理与法规 课堂笔记",
            createdAtText = "2026-11-30 19:20",
            room = "3-B203",
            durationSec = 2400,
            lectureRecordMarkdown = "首段原文",
            summaryMarkdown = "上半节重点：行政许可法基础。",
            anchors = listOf(BookmarkAnchor(300, "重点一")),
            transcript = listOf(TranscriptSegment(120, "第一段开头"), TranscriptSegment(1800, "第一段尾声")),
            aiQaRecords = listOf(InClassQaEntry("q1", 600, "上半节问题", answerMarkdown = "A1")),
            aiStudySessions = listOf(AiStudySession("s1", "课中：行政许可", "11-30 19:35", listOf(InClassQaEntry("qa1", 600, "Q1", answerMarkdown = "A1"))))
        )
        val part2 = ClassNote(
            id = "n_p2",
            courseName = "城市规划管理与法规",
            title = "第 14 周 · 城市规划管理与法规 课堂笔记",
            createdAtText = "2026-11-30 20:20",
            room = "3-B203",
            durationSec = 2700,
            lectureRecordMarkdown = "次段原文",
            summaryMarkdown = "下半节重点：两规合一制度。",
            anchors = listOf(BookmarkAnchor(450, "重点二")),
            transcript = listOf(TranscriptSegment(60, "第二段开头")),
            aiStudySessions = listOf(AiStudySession("s2", "课中：多规合一", "11-30 20:55", listOf(InClassQaEntry("qa2", 60, "Q2", answerMarkdown = "A2"))))
        )

        val merged = AudioSegmentMerger.mergeClassNotesPure(
            orderedNotes = listOf(part1, part2),
            newId = "n_merged",
            mergedAudioPath = "/tmp/merged.m4a",
            mergedSizeMb = "18.50 MB"
        )

        assertEquals("n_merged", merged.id)
        assertTrue(merged.lectureRecordMarkdown.contains("首段原文"))
        assertTrue(merged.lectureRecordMarkdown.contains("次段原文"))
        assertEquals(5100, merged.durationSec)
        assertFalse(merged.title.contains("含2段合并"))
        assertTrue(merged.metricsText.contains("2 段同课记录合并"))
        assertEquals(2, merged.anchors.size)
        assertEquals(300, merged.anchors[0].timeSec)
        assertEquals(2400 + 450, merged.anchors[1].timeSec)

        assertEquals(3, merged.transcript.size)
        assertEquals(120, merged.transcript[0].timeSec)
        assertEquals(2400 + 60, merged.transcript[2].timeSec)

        assertEquals(1, merged.aiQaRecords.size)
        assertEquals(2, merged.aiStudySessions.size)
        assertEquals("s1", merged.aiStudySessions[0].id)
        assertEquals("s2", merged.aiStudySessions[1].id)
        assertTrue(merged.summaryMarkdown.contains("上半节重点"))
        assertTrue(merged.summaryMarkdown.contains("下半节重点"))
    }

    @Test
    fun classroomAudioProcessorAttenuatesLowFreqBoostsWeakSpeechAndLimitsPeaks() {
        fun buildSinePcm(freqHz: Double, amp: Double, samples: Int = 1024): ByteArray {
            val bytes = ByteArray(samples * 2)
            for (i in 0 until samples) {
                val v = (amp * kotlin.math.sin(2.0 * Math.PI * freqHz * i / 16_000.0)).toInt().coerceIn(-32767, 32767)
                bytes[i * 2] = (v and 0xFF).toByte()
                bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
            }
            return bytes
        }

        // 1) 强直流偏置 + 25Hz 超低频轰鸣在仅启用高通(不开AGC)时被显著衰减
        val hpOnly = ClassroomAudioProcessor(sampleRateHz = 16_000, cutoffHz = 90f)
        var lowStats = ClassroomAudioProcessor.FrameStats(0, 0f, 1f)
        repeat(6) {
            val lowFreq = buildSinePcm(25.0, 2400.0)
            lowStats = hpOnly.processInPlace(lowFreq, lowFreq.size, applyAgcAndLimiter = false)
        }
        assertTrue("Expected 25Hz low-freq rumble to be attenuated below 900 RMS, got ${lowStats.rmsAfter}", lowStats.rmsAfter < 900f)

        // 2) 远场弱 1kHz 人声信号（amp=450, raw RMS ≈ 318）经平滑 AGC 帧预热后显著拉升音量
        val agcProc = ClassroomAudioProcessor(sampleRateHz = 16_000, cutoffHz = 90f)
        var speechStats = ClassroomAudioProcessor.FrameStats(0, 0f, 1f)
        repeat(35) {
            val weakSpeech = buildSinePcm(1000.0, 450.0)
            speechStats = agcProc.processInPlace(weakSpeech, weakSpeech.size, applyAgcAndLimiter = true)
        }
        assertTrue("Expected AGC gain > 2.5x on weak far-field speech, got ${speechStats.gain}", speechStats.gain > 2.5f)
        assertTrue("Expected boosted RMS > 900, got ${speechStats.rmsAfter}", speechStats.rmsAfter > 900f)
        assertTrue(speechStats.peak <= 32767)

        // 3) 突然大幅拍桌爆音（amp=32000）经过软限幅与快速收缩不超 32767 削波上限
        val burst = buildSinePcm(1000.0, 32000.0)
        val burstStats = agcProc.processInPlace(burst, burst.size, applyAgcAndLimiter = true)
        assertTrue(burstStats.peak in 1000..32767)
    }

    @Test
    fun knowledgeBackupRestorePreservesAiStudySessionsAndQaRecords() {
        val dir = Files.createTempDirectory("kejipad_backup_ai_").toFile()
        try {
            val note = ClassNote(
                id = "n_backup_ai",
                courseName = "国土空间规划原理",
                title = "浪漫主义与保护主义",
                createdAtText = "2026-12-01 10:00",
                room = "3-B203",
                summaryMarkdown = "### 一、核心思想\n- **保存主义**：约翰·缪尔主张保护荒野。",
                aiQaRecords = listOf(
                    InClassQaEntry(
                        id = "legacy_q1",
                        timeSec = 185,
                        question = "保存主义代表人物是谁？",
                        wireUserPrompt = "【本节课实录】保存主义代表人物是谁？",
                        reasoningMarkdown = "检索课程核心人物",
                        answerMarkdown = "约翰·缪尔（John Muir）。",
                        promptTokens = 12000,
                        cacheHitTokens = 10800,
                        completionTokens = 128
                    )
                ),
                aiStudySessions = listOf(
                    AiStudySession(
                        id = "sess_b1",
                        title = "课中：保护主义对比",
                        createdAtText = "12-01 10:15",
                        turns = listOf(
                            InClassQaEntry(
                                id = "turn_b1",
                                timeSec = 600,
                                question = "对比保存主义与保护主义",
                                wireUserPrompt = "【新增课堂实录（承接上文）】对比保存主义与保护主义",
                                fromFloatingCompact = true,
                                reasoningMarkdown = "从价值取向与利用方式两维度对比。",
                                answerMarkdown = "前者强调原生生态零开发，后者主张合理可持续利用。",
                                promptTokens = 18000,
                                cacheHitTokens = 16200,
                                completionTokens = 260
                            )
                        )
                    )
                )
            )
            val sem = SemesterData(
                id = "sem_backup",
                name = "2026-2027-1",
                termCode = "2026-2027-1",
                notes = listOf(note)
            )
            AppRepository.persistDirectorySnapshotForTest(dir, AppSettings(), listOf(sem))
            val backupJson = AppRepository.exportKnowledgeBaseJson()

            val (restoredSems, count) = KnowledgeBackupCodec.mergeBackup(
                rawJson = backupJson,
                existingSemesters = emptyList(),
                overwriteConflicts = true
            ).getOrThrow()

            assertEquals(1, count)
            val restoredNote = restoredSems.first().notes.first { it.id == "n_backup_ai" }
            assertEquals(1, restoredNote.aiQaRecords.size)
            assertEquals("约翰·缪尔（John Muir）。", restoredNote.aiQaRecords.first().answerMarkdown)
            assertEquals(10800, restoredNote.aiQaRecords.first().cacheHitTokens)
            assertEquals(1, restoredNote.aiStudySessions.size)
            val restoredSess = restoredNote.aiStudySessions.first()
            assertEquals("课中：保护主义对比", restoredSess.title)
            assertEquals(1, restoredSess.turns.size)
            assertEquals("从价值取向与利用方式两维度对比。", restoredSess.turns.first().reasoningMarkdown)
            assertTrue(restoredSess.turns.first().fromFloatingCompact)
            assertEquals(16200, restoredSess.turns.first().cacheHitTokens)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun slideAttachmentsPersistAcrossReloadBackupAndSegmentMerge() {
        val dir = Files.createTempDirectory("kejipad_slides_").toFile()
        try {
            val part1 = ClassNote(
                id = "n_s1",
                courseName = "遥感技术",
                title = "上半节",
                createdAtText = "2026-12-01 08:00",
                room = "2-224",
                durationSec = 1800,
                attachments = listOf(
                    SlideAttachment("att_1", 120, "/tmp/slide1.jpg", "大气窗口示意图", "08:02")
                )
            )
            val part2 = ClassNote(
                id = "n_s2",
                courseName = "遥感技术",
                title = "下半节",
                createdAtText = "2026-12-01 08:40",
                room = "2-224",
                durationSec = 1800,
                attachments = listOf(
                    SlideAttachment("att_2", 300, "/tmp/slide2.jpg", "辐射定标公式", "08:45")
                )
            )
            val merged = AudioSegmentMerger.mergeClassNotesPure(listOf(part1, part2), newId = "n_s_merged")
            assertEquals(2, merged.attachments.size)
            assertEquals(120, merged.attachments[0].timeSec)
            assertEquals(1800 + 300, merged.attachments[1].timeSec)
            assertEquals("辐射定标公式", merged.attachments[1].caption)

            AppRepository.persistDirectorySnapshotForTest(
                dir,
                AppSettings(),
                listOf(SemesterData("sem_s", "2026-2027-1", notes = listOf(merged)))
            )
            val backupJson = AppRepository.exportKnowledgeBaseJson()
            val (restored, count) = KnowledgeBackupCodec.mergeBackup(backupJson, emptyList(), overwriteConflicts = true).getOrThrow()
            assertEquals(1, count)
            val noteBack = restored.first().notes.first()
            assertEquals(2, noteBack.attachments.size)
            assertEquals("/tmp/slide2.jpg", noteBack.attachments[1].imagePath)
            assertEquals(2100, noteBack.attachments[1].timeSec)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun localSherpaAsrEngineUtilitiesCleanTagsConvertPcmAndValidateModelDir() {
        assertEquals(
            "今天学习土地利用总体规划。",
            LocalSherpaAsrEngine.cleanSenseVoiceOutput("<|zh|><|NEUTRAL|><|Speech|><|woitn|>今天学习土地利用总体规划。")
        )

        // 48kHz 双声道 0.1s (4800 frames * 4 bytes) 重采样到 16kHz 单声道应得 1600 采样点
        val pcm48Stereo = ByteArray(4800 * 4)
        for (i in 0 until 4800) {
            val v = 16384
            val base = i * 4
            pcm48Stereo[base] = (v and 0xFF).toByte()
            pcm48Stereo[base + 1] = ((v shr 8) and 0xFF).toByte()
            pcm48Stereo[base + 2] = (v and 0xFF).toByte()
            pcm48Stereo[base + 3] = ((v shr 8) and 0xFF).toByte()
        }
        val mono16k = LocalSherpaAsrEngine.pcm16LeBytesToMono16kFloat(pcm48Stereo, sampleRate = 48_000, channels = 2)
        assertEquals(1600, mono16k.size)
        assertEquals(0.5f, mono16k[100], 0.01f)

        // 验证 resolveReadyModelFiles 拒绝空目录或过小损坏模型
        val tmpDir = Files.createTempDirectory("kejipad_sherpa_check_").toFile()
        try {
            assertEquals(null, LocalSherpaAsrEngine.resolveReadyModelFiles(tmpDir))
            File(tmpDir, "model.int8.onnx").writeBytes(ByteArray(1024))
            File(tmpDir, "tokens.txt").writeText("0 <blk>\n".repeat(30))
            assertEquals(null, LocalSherpaAsrEngine.resolveReadyModelFiles(tmpDir))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun uiThemeModePersistsAcrossSnapshotReloadAndSanitizesUnknownValues() {
        val dir = Files.createTempDirectory("kejipad_theme_mode_").toFile()
        try {
            // 旧版 uiThemeMode = "warm" 无损迁移为洁净浅色外壳 + 羊皮暖纸面
            AppRepository.persistDirectorySnapshotForTest(
                dir,
                AppSettings(uiThemeMode = "warm"),
                emptyList()
            )
            val legacyJsonFile = File(dir, "kejipad_data.json")
            val legacyRoot = org.json.JSONObject(legacyJsonFile.readText())
            legacyRoot.optJSONObject("settings")?.remove("readingPaperTone")
            legacyJsonFile.writeText(legacyRoot.toString())
            AppRepository.resetForTest()
            assertFalse(AppRepository.initializeFromDirectory(dir))
            assertEquals("light", AppRepository.settings.value.uiThemeMode)
            assertEquals("warm", AppRepository.settings.value.readingPaperTone)

            AppRepository.persistDirectorySnapshotForTest(
                dir,
                AppSettings(
                    uiThemeMode = "dark",
                    uiOledDark = true,
                    readingPaperTone = "sage",
                    readingFontScale = 1.10f,
                    readingFontFamily = "serif",
                    readingLineHeightMode = "relaxed",
                    readingPageWidthMode = "wide",
                    readingHighlightStyle = "marker"
                ),
                emptyList()
            )
            AppRepository.resetForTest()
            assertFalse(AppRepository.initializeFromDirectory(dir))
            assertEquals("dark", AppRepository.settings.value.uiThemeMode)
            assertTrue(AppRepository.settings.value.uiOledDark)
            assertEquals("sage", AppRepository.settings.value.readingPaperTone)
            assertEquals(1.10f, AppRepository.settings.value.readingFontScale, 0.001f)
            assertEquals("serif", AppRepository.settings.value.readingFontFamily)
            assertEquals("relaxed", AppRepository.settings.value.readingLineHeightMode)
            assertEquals("wide", AppRepository.settings.value.readingPageWidthMode)
            assertEquals("marker", AppRepository.settings.value.readingHighlightStyle)

            val jsonFile = File(dir, "kejipad_data.json")
            jsonFile.writeText(
                jsonFile.readText()
                    .replace("\"dark\"", "\"invalid_mode\"")
                    .replace("\"sage\"", "\"invalid_paper\"")
                    .replace("\"serif\"", "\"invalid_font\"")
                    .replace("\"relaxed\"", "\"invalid_line\"")
                    .replace("\"wide\"", "\"invalid_width\"")
                    .replace("\"marker\"", "\"invalid_style\"")
            )
            AppRepository.resetForTest()
            assertFalse(AppRepository.initializeFromDirectory(dir))
            assertEquals("system", AppRepository.settings.value.uiThemeMode)
            assertEquals("system", AppRepository.settings.value.readingPaperTone)
            assertEquals("sans", AppRepository.settings.value.readingFontFamily)
            assertEquals("balanced", AppRepository.settings.value.readingLineHeightMode)
            assertEquals("standard", AppRepository.settings.value.readingPageWidthMode)
            assertEquals("accent", AppRepository.settings.value.readingHighlightStyle)

            // 验证自定义 Prompt 场景预设与多角色提示词完整持久化回环
            AppRepository.persistDirectorySnapshotForTest(
                dir,
                AppSettings(
                    summaryPrompt = "自定义总结{{course}}",
                    companionPrompt = "自定义陪学{{course}}",
                    floatingPrompt = "自定义浮窗{{course}}",
                    activePromptPresetId = "pp_eco",
                    customPromptPresets = listOf(
                        com.kejipad.app.model.PromptPreset(
                            id = "pp_eco",
                            name = "拟例课11专项",
                            summaryPrompt = "自定义总结{{course}}",
                            companionPrompt = "自定义陪学{{course}}",
                            floatingPrompt = "自定义浮窗{{course}}",
                            studyQuestionPrompt = "环境案例命题"
                        )
                    )
                ),
                emptyList()
            )
            AppRepository.resetForTest()
            assertFalse(AppRepository.initializeFromDirectory(dir))
            assertEquals("pp_eco", AppRepository.settings.value.activePromptPresetId)
            assertEquals(1, AppRepository.settings.value.customPromptPresets.size)
            assertEquals("环境案例命题", AppRepository.settings.value.customPromptPresets.single().studyQuestionPrompt)
            assertEquals("拟例课11专项", AppRepository.settings.value.customPromptPresets.first().name)
            assertEquals("自定义陪学{{course}}", AppRepository.settings.value.companionPrompt)

            // 验证旧配置 v1 中遗留的 preferTavilyWhenConfigured=true 经加载后安全迁回原生联网优先（false）
            val dataFile = File(dir, "kejipad_data.json")
            val rawRoot = org.json.JSONObject(dataFile.readText())
            rawRoot.getJSONObject("settings").apply {
                remove("webSearchPolicyVersion")
                put("preferTavilyWhenConfigured", true)
            }
            dataFile.writeText(rawRoot.toString())
            AppRepository.resetForTest()
            assertFalse(AppRepository.initializeFromDirectory(dir))
            assertFalse(AppRepository.settings.value.preferTavilyWhenConfigured)
            assertEquals(2, AppRepository.settings.value.webSearchPolicyVersion)

            // v2 下用户显式主动开启的例外配置应被持久化保留
            AppRepository.persistDirectorySnapshotForTest(
                dir,
                AppRepository.settings.value.copy(preferTavilyWhenConfigured = true, webSearchPolicyVersion = 2),
                emptyList()
            )
            AppRepository.resetForTest()
            assertFalse(AppRepository.initializeFromDirectory(dir))
            assertTrue(AppRepository.settings.value.preferTavilyWhenConfigured)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun externalSlideIntakeFiltersMimesAndFormatsUserMessagesCleanly() {
        // 标准图与中转站/文件管理器通配 MIME 放行，纯文本拖拽拦截避免输入框误触发遮罩
        assertTrue(ExternalSlideIntakeHelper.isSupportedDragMimeList(listOf("image/jpeg")))
        assertTrue(ExternalSlideIntakeHelper.isSupportedDragMimeList(listOf("image/*")))
        assertTrue(ExternalSlideIntakeHelper.isSupportedDragMimeList(listOf("application/octet-stream")))
        assertTrue(ExternalSlideIntakeHelper.isSupportedDragMimeList(listOf("text/uri-list")))
        assertFalse(ExternalSlideIntakeHelper.isSupportedDragMimeList(listOf("text/plain", "text/html")))
        assertFalse(ExternalSlideIntakeHelper.isSupportedDragMimeList(emptyList()))

        assertTrue(ExternalSlideIntakeHelper.isSupportedExternalImageMime("image/png"))
        assertTrue(ExternalSlideIntakeHelper.isSupportedExternalImageMime("*/*"))
        assertTrue(ExternalSlideIntakeHelper.isSupportedExternalImageMime(null))
        assertFalse(ExternalSlideIntakeHelper.isSupportedExternalImageMime("video/mp4"))
        assertFalse(ExternalSlideIntakeHelper.isSupportedExternalImageMime("application/pdf"))
        assertFalse(ExternalSlideIntakeHelper.isSupportedExternalImageMime("text/plain"))

        val okVisionMsg = ExternalSlideIntakeHelper.formatIntakeResultMessage(
            savedCount = 2,
            lastAnchorSec = 125,
            hasVisionKey = true,
            errorMsg = null,
            sourceLabel = "拖拽"
        )
        assertTrue(okVisionMsg.contains("拖拽"))
        assertTrue(okVisionMsg.contains("2 张"))
        assertTrue(okVisionMsg.contains("02:05"))
        assertTrue(okVisionMsg.contains("识图"))

        val errMsg = ExternalSlideIntakeHelper.formatIntakeResultMessage(
            savedCount = 0,
            lastAnchorSec = 0,
            hasVisionKey = true,
            errorMsg = "请先开始录音再导入课堂图片",
            sourceLabel = "分享"
        )
        assertEquals("请先开始录音再导入课堂图片", errMsg)
    }

    @Test
    fun resolveEffectiveWeekStrictlyFollowsWeekOneMondayOverDriftedCurrentWeek() {
        // 假设第 1 周周一为 2026-08-31，第 15 周周五为 2026-12-11；即便 currentWeek 曾被翻课表漂移为 16，仍必须回到第 15 周
        val driftedSem = SemesterData(
            id = "sem_w15",
            name = "2026秋",
            startDate = "2026-08-31",
            currentWeek = 16
        )
        val fridayWeek15 = java.time.LocalDate.of(2026, 12, 11)
        assertEquals(15, AppRepository.resolveEffectiveWeek(driftedSem, fridayWeek15))

        // 若 startDate 无效，则安全回退到 currentWeek
        val invalidStartSem = driftedSem.copy(startDate = "invalid-date", currentWeek = 14)
        assertEquals(14, AppRepository.resolveEffectiveWeek(invalidStartSem, fridayWeek15))
    }
}
