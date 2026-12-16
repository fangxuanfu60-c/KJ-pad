package com.kejipad.app

import com.kejipad.app.ai.BlankAsrRange
import com.kejipad.app.ai.LectureParts
import com.kejipad.app.ai.LecturePcm
import com.kejipad.app.ai.SILENCE_RMS_THRESHOLD
import com.kejipad.app.ai.computeSliceRms
import com.kejipad.app.ai.detectTranscriptGaps
import com.kejipad.app.ai.formatBlankRangesWarning
import com.kejipad.app.ai.formatSilentRangesSummary
import com.kejipad.app.ai.resolveLectureCheckpointDir
import com.kejipad.app.ai.sliceContentHash
import com.kejipad.app.data.KnowledgeBackupCodec
import com.kejipad.app.model.AFFAIRS_CURRENT_MARK
import com.kejipad.app.model.AFFAIRS_HISTORY_MARK
import com.kejipad.app.model.BackupConflictPolicy
import com.kejipad.app.model.ClassNote
import com.kejipad.app.model.SemesterData
import com.kejipad.app.model.TranscriptSegment
import com.kejipad.app.model.affairsForReading
import com.kejipad.app.model.organized
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class RecoveryR7Phase1Test {

    private val baseNote = ClassNote(
        id = "n_r7",
        courseName = "软件工程",
        title = "第3讲",
        createdAtText = "2026-12-15 10:00",
        sizeMb = "1.0 MB",
        room = "",
        lessonDate = "2026-12-15"
    )

    // ---- 1. 作业冲突与事务修订 ----

    @Test
    fun postponedSameAssignmentPreservesHandwrittenAndIsIdempotent() {
        val withHandwritten = baseNote.copy(classAffairsMarkdown = "手写备注：记得附实验截图")
        fun applyExtraction(n: ClassNote, body: String) = n.copy(
            lectureRecordMarkdown = "正文内容\n<!-- CLASS_AFFAIRS_START -->$body<!-- CLASS_AFFAIRS_END -->"
        ).organized()

        val first = applyExtraction(withHandwritten, "周五提交")
        val second = applyExtraction(first, "延期至周一提交")
        val third = applyExtraction(second, "延期至周一提交")

        assertEquals("重复运行三次必须幂等", second, third)
        assertTrue("必须保留用户手写备注", second.classAffairsMarkdown.contains("手写备注：记得附实验截图"))
        assertTrue("应标注当前生效要求", second.classAffairsMarkdown.contains("$AFFAIRS_CURRENT_MARK 延期至周一提交"))
        assertTrue("应保留历史依据", second.classAffairsMarkdown.contains("$AFFAIRS_HISTORY_MARK 周五提交"))
        assertTrue("阅读视图应提示多个提交日期", affairsForReading(second.classAffairsMarkdown).contains("多个提交日期"))
    }

    @Test
    fun distinctNamedAssignmentsAreNotMergedOrFalselyFlagged() {
        val note = baseNote.copy(
            lectureRecordMarkdown = """
                课堂正文
                <!-- CLASS_AFFAIRS_START -->
                实验一：本周五提交

                大作业二：下周一提交
                <!-- CLASS_AFFAIRS_END -->
            """.trimIndent()
        ).organized()

        assertTrue(note.classAffairsMarkdown.contains("实验一：本周五提交"))
        assertTrue(note.classAffairsMarkdown.contains("大作业二：下周一提交"))
        assertFalse("不同作业不应被误标为修订冲突", note.classAffairsMarkdown.contains(AFFAIRS_HISTORY_MARK))
        assertFalse("不同作业的不同截止日不应误报单作业冲突", affairsForReading(note.classAffairsMarkdown).contains("多个提交日期"))
    }

    @Test
    fun sameNamedAssignmentRevisionMarksCurrentAndHistory() {
        val first = baseNote.copy(
            lectureRecordMarkdown = "正文\n<!-- CLASS_AFFAIRS_START -->实验一：本周五提交<!-- CLASS_AFFAIRS_END -->"
        ).organized()
        val revised = first.copy(
            lectureRecordMarkdown = "正文\n<!-- CLASS_AFFAIRS_START -->实验一：延期至下周一提交<!-- CLASS_AFFAIRS_END -->"
        ).organized()
        val repeat = revised.copy(
            lectureRecordMarkdown = "正文\n<!-- CLASS_AFFAIRS_START -->实验一：延期至下周一提交<!-- CLASS_AFFAIRS_END -->"
        ).organized()

        assertEquals(revised, repeat)
        assertTrue(revised.classAffairsMarkdown.contains("$AFFAIRS_CURRENT_MARK 实验一：延期至下周一提交"))
        assertTrue(revised.classAffairsMarkdown.contains("$AFFAIRS_HISTORY_MARK 实验一：本周五提交"))
        assertTrue(affairsForReading(revised.classAffairsMarkdown).contains("多个提交日期"))
    }

    // ---- 2. 备份导入冲突、预览、保留双份与跳过统计 ----

    @Test
    fun backupPreviewAndMergeHandleTrashCrossSemesterKeepBothAndSkipCounts() {
        val sem1 = SemesterData(
            id = "s1",
            name = "2026秋",
            termCode = "2026-1",
            notes = listOf(baseNote.copy(id = "n_same", title = "本地现役版")),
            deletedNotes = listOf(baseNote.copy(id = "n_trash", title = "本地回收站版"))
        )
        val sem2 = SemesterData(
            id = "s2",
            name = "2026春",
            termCode = "2025-2",
            notes = listOf(baseNote.copy(id = "n_other", title = "他学期版本"))
        )
        val backupJson = """
            {
              "app": "KeJiPad",
              "exportedAt": 1765800000000,
              "semesters": [
                {
                  "semester": "2026秋",
                  "termCode": "2026-1",
                  "notes": [
                    { "id": "n_same", "courseName": "软件工程", "title": "备份新版" },
                    { "id": "n_trash", "courseName": "软件工程", "title": "备份回收站同ID" },
                    { "id": "n_other", "courseName": "软件工程", "title": "备份跨学期同ID" },
                    { "id": "n_fresh", "courseName": "软件工程", "title": "全新笔记" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val preview = KnowledgeBackupCodec.previewBackup(backupJson, listOf(sem1, sem2)).getOrThrow()
        assertEquals(1765800000000L, preview.exportedAtMillis)
        assertEquals(4, preview.totalNotesCount)
        assertEquals(1, preview.newNotesCount)
        assertEquals(3, preview.conflictNotesCount)
        assertEquals(1, preview.trashConflictCount)
        assertEquals(1, preview.crossSemesterConflictCount)
        assertEquals(3, preview.conflictSamples.size)

        // KEEP_LOCAL: 新增 1，跳过 3
        val (keepSems, keepSum) = KnowledgeBackupCodec.mergeBackupDetailed(
            backupJson, listOf(sem1, sem2), BackupConflictPolicy.KEEP_LOCAL
        ).getOrThrow()
        assertEquals(1, keepSum.importedCount)
        assertEquals(0, keepSum.overwrittenCount)
        assertEquals(0, keepSum.keptBothCount)
        assertEquals(3, keepSum.skippedCount)
        assertEquals("本地现役版", keepSems.first { it.id == "s1" }.notes.first { it.id == "n_same" }.title)

        // OVERWRITE: 仅覆盖本学期现役 n_same，回收站与跨学期同 ID 安全跳过（skipped=2）
        val (overSems, overSum) = KnowledgeBackupCodec.mergeBackupDetailed(
            backupJson, listOf(sem1, sem2), BackupConflictPolicy.OVERWRITE
        ).getOrThrow()
        assertEquals(1, overSum.importedCount)
        assertEquals(1, overSum.overwrittenCount)
        assertEquals(0, overSum.keptBothCount)
        assertEquals(2, overSum.skippedCount)
        assertEquals("备份新版", overSems.first { it.id == "s1" }.notes.first { it.id == "n_same" }.title)
        assertFalse("回收站同ID不应在覆盖模式下静默形成双份", overSems.first { it.id == "s1" }.notes.any { it.id == "n_trash" })

        // KEEP_BOTH: 新增 1 + 保留双份副本 3，跳过 0
        val (bothSems, bothSum) = KnowledgeBackupCodec.mergeBackupDetailed(
            backupJson, listOf(sem1, sem2), BackupConflictPolicy.KEEP_BOTH
        ).getOrThrow()
        assertEquals(1, bothSum.importedCount)
        assertEquals(0, bothSum.overwrittenCount)
        assertEquals(3, bothSum.keptBothCount)
        assertEquals(0, bothSum.skippedCount)
        val s1Notes = bothSems.first { it.id == "s1" }.notes
        assertEquals(5, s1Notes.size)
        assertEquals(3, s1Notes.count { it.title.endsWith("（导入副本）") })
    }

    @Test
    fun backupAmbiguousSameNameSemestersCreateSeparateSemester() {
        val dup1 = SemesterData(id = "a", name = "春季学期", termCode = "2025-2")
        val dup2 = SemesterData(id = "b", name = "春季学期", termCode = "2026-2")
        val backupJson = """
            {
              "semesters": [
                {
                  "semester": "春季学期",
                  "termCode": "",
                  "notes": [{ "id": "n_amb", "courseName": "高数", "title": "第1讲" }]
                }
              ]
            }
        """.trimIndent()
        val (merged, summary) = KnowledgeBackupCodec.mergeBackupDetailed(
            backupJson, listOf(dup1, dup2), BackupConflictPolicy.KEEP_LOCAL
        ).getOrThrow()
        assertEquals(3, merged.size)
        assertEquals(1, summary.importedCount)
        assertTrue(merged[0].notes.isEmpty() && merged[1].notes.isEmpty())
        assertEquals(1, merged[2].notes.size)
    }

    // ---- 3. 长课空段全区间清单、静音 vs 漏识 & 离线中断恢复 ----

    @Test
    fun blankRangesReportShowsAllSuspectRangesAndSeparatesSilence() {
        val ranges = (0 until 7).map { i -> BlankAsrRange(i * 60, i * 60 + 25, silent = false) } +
            listOf(BlankAsrRange(500, 525, silent = true), BlankAsrRange(525, 550, silent = true))

        val warning = formatBlankRangesWarning(ranges)
        assertTrue(warning.startsWith("空白分段 7 处"))
        // 全部 7 处（包括第 6、7 处 05:00-05:25 与 06:00-06:25）均必须展示，不得截断为 5 处
        assertTrue(warning.contains("05:00-05:25"))
        assertTrue(warning.contains("06:00-06:25"))
        assertFalse("纯静音区间不应混入漏识别告警", warning.contains("08:20-08:45"))

        val silentOnly = listOf(BlankAsrRange(60, 85, silent = true))
        assertEquals("", formatBlankRangesWarning(silentOnly))
        assertTrue(formatSilentRangesSummary(silentOnly).contains("静音跳过 1 段"))
    }

    @Test
    fun detectTranscriptGapsFindsLeadingMiddleAndTrailingMissingChunks() {
        val segs = listOf(
            TranscriptSegment(150, "第一段"),
            TranscriptSegment(400, "第二段")
        )
        val gaps = detectTranscriptGaps(segs, totalDurationSec = 600, minGapSec = 120)
        assertEquals(
            listOf(
                BlankAsrRange(0, 150, silent = false),
                BlankAsrRange(150, 400, silent = false),
                BlankAsrRange(400, 600, silent = false)
            ),
            gaps
        )
    }

    @Test
    fun offlineSliceHashRmsSilenceAndResumeSkipCachedInference() {
        val rate = 16000
        val chunkSec = 5
        // 合成 15 秒 PCM：0-5s 语音正弦波、5-10s 纯静音、10-15s 另一频率语音正弦波
        fun makeTonePcm(sec: Int, freqHz: Double, amp: Double): ByteArray {
            val samples = rate * sec
            val buf = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until samples) {
                val v = (sin(2.0 * PI * freqHz * i / rate) * amp * 32767.0).toInt().coerceIn(-32768, 32767)
                buf.putShort(v.toShort())
            }
            return buf.array()
        }
        val audioBytes = makeTonePcm(5, 440.0, 0.25) + makeTonePcm(5, 440.0, 0.0) + makeTonePcm(5, 880.0, 0.25)

        val tempRoot = kotlin.io.path.createTempDirectory("r7_offline_ckpt").toFile()
        try {
            val filesDir = File(tempRoot, "files").apply { mkdirs() }
            val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
            val ckptDir = resolveLectureCheckpointDir(filesDir, cacheDir, "note_3h")
            assertTrue("断点目录应落在 filesDir 而非 cacheDir", ckptDir.canonicalPath.startsWith(filesDir.canonicalPath))

            val parts = LectureParts(ckptDir)
            var inferCallsRun1 = 0
            var silentCountRun1 = 0
            val run1Segments = mutableListOf<TranscriptSegment>()

            // 第 1 次运行：模拟处理完前 2 个切片（语音1 + 静音）后进程中断，第 3 片未完成
            val pcm1 = LecturePcm.withOffset(rate, rate * chunkSec) { slice, startSec, startSample ->
                if (computeSliceRms(slice) < SILENCE_RMS_THRESHOLD) {
                    silentCountRun1++
                    return@withOffset
                }
                if (startSec >= 10) return@withOffset // 模拟在 10 秒处强杀中断
                val key = "pcm:$startSample:${slice.size}:${sliceContentHash(slice)}"
                val text = parts.loadOrGenerate("audio_fp", key, "local-v2", acceptEmpty = true) {
                    inferCallsRun1++
                    "片@$startSec"
                }
                if (text.isNotBlank()) run1Segments.add(TranscriptSegment(startSec, text))
            }
            pcm1.feed(audioBytes, audioBytes.size, rate, 1)
            pcm1.finish()

            assertEquals(1, inferCallsRun1)
            assertEquals(1, silentCountRun1)
            assertEquals(1, run1Segments.size)

            // 清空 cacheDir，验证 filesDir 断点不受影响
            cacheDir.deleteRecursively()

            // 第 2 次运行：从头 feed，第 1 片命中缓存（0 推理），第 2 片静音跳过，第 3 片执行推理（1 次）
            var inferCallsRun2 = 0
            val run2Segments = mutableListOf<TranscriptSegment>()
            val pcm2 = LecturePcm.withOffset(rate, rate * chunkSec) { slice, startSec, startSample ->
                if (computeSliceRms(slice) < SILENCE_RMS_THRESHOLD) return@withOffset
                val key = "pcm:$startSample:${slice.size}:${sliceContentHash(slice)}"
                val text = parts.loadOrGenerate("audio_fp", key, "local-v2", acceptEmpty = true) {
                    inferCallsRun2++
                    "片@$startSec"
                }
                if (text.isNotBlank()) run2Segments.add(TranscriptSegment(startSec, text))
            }
            pcm2.feed(audioBytes, audioBytes.size, rate, 1)
            pcm2.finish()

            assertEquals("第1片应复用缓存，仅第3片触发推理", 1, inferCallsRun2)
            assertEquals(2, run2Segments.size)
            assertTrue("时间戳必须严格单调", run2Segments[0].timeSec < run2Segments[1].timeSec)
            assertEquals("片@0", run2Segments[0].text)
            assertTrue(run2Segments[1].text.startsWith("片@"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
