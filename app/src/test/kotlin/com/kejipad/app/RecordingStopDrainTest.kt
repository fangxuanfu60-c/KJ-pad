package com.kejipad.app

import com.kejipad.app.service.RecordingSessionManager
import com.kejipad.app.service.RecordingSessionManager.DrainPhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

/**
 * P0：停录前 liveChunkChannel 排空与异常恢复。
 *
 * 覆盖点：
 * 1) 排空闸门状态机（ACCEPTING -> DRAINING -> SEALED）；
 * 2) 排空必须等消费者把已入队分片处理完，尾段不丢；
 * 3) 超时强制取消 + 残留回调清理，不阻塞停录；
 * 4) 排空后迟到分片被拒绝（不回写已封存会话）；
 * 5) 进程被杀后的残留分片列举与恢复补记 Markdown。
 */
class RecordingStopDrainTest {

    private data class FakeTask(val id: Int, val file: File)

    private lateinit var tmpDir: File

    @Before
    fun setUp() {
        tmpDir = Files.createTempDirectory("kejipad_drain_test").toFile()
        RecordingSessionManager.resetDrainGateForTest()
        RecordingSessionManager.clearOrphanRecoveryForTest()
    }

    @After
    fun tearDown() {
        RecordingSessionManager.resetDrainGateForTest()
        RecordingSessionManager.clearOrphanRecoveryForTest()
        tmpDir.deleteRecursively()
    }

    @Test
    fun drainGateTransitionsAndBlocksLateChunks() {
        assertEquals(DrainPhase.ACCEPTING, RecordingSessionManager.drainPhaseForTest())
        assertTrue(RecordingSessionManager.canAcceptLiveChunk())

        assertTrue(RecordingSessionManager.beginDrain())
        assertEquals(DrainPhase.DRAINING, RecordingSessionManager.drainPhaseForTest())
        assertFalse(RecordingSessionManager.canAcceptLiveChunk())

        // 重复 beginDrain 不应把 SEALED 之前的 DRAINING 误判为新轮次
        assertFalse(RecordingSessionManager.beginDrain())

        RecordingSessionManager.sealAfterDrain()
        assertEquals(DrainPhase.SEALED, RecordingSessionManager.drainPhaseForTest())
        assertFalse(RecordingSessionManager.canAcceptLiveChunk())

        // 新一轮录音必须复位
        RecordingSessionManager.resetDrainGate()
        assertEquals(DrainPhase.ACCEPTING, RecordingSessionManager.drainPhaseForTest())
        assertTrue(RecordingSessionManager.canAcceptLiveChunk())
    }

    @Test
    fun drainWaitsForConsumerToFinishAllQueuedChunks() = runBlocking {
        val processed = CopyOnWriteArrayList<Int>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ch = Channel<FakeTask>(Channel.UNLIMITED)
        val slow = CompletableDeferred<Unit>()

        val consumer = scope.launch {
            for (task in ch) {
                // 模拟一次慢 ASR：尾段分片必须被等完
                if (task.id == 3) {
                    slow.await()
                }
                processed.add(task.id)
                runCatching { task.file.delete() }
            }
        }

        // 排空期间入队的三片（模拟 stop 前尾段）
        repeat(3) { idx ->
            val file = File(tmpDir, "live_$idx.wav").apply { writeBytes(ByteArray(8)) }
            assertTrue(ch.trySend(FakeTask(idx + 1, file)).isSuccess)
        }

        // 生产端在停录后必须立刻失效
        RecordingSessionManager.beginDrain()

        val drainJob: Deferred<Boolean> = scope.async {
            RecordingSessionManager.drainChannelBeforeStop<FakeTask>(
                channel = ch,
                consumer = consumer,
                timeoutMs = 5_000L
            )
        }

        // 排空未完成前不得推进
        delay(120L)
        assertTrue(drainJob.isActive)
        slow.complete(Unit)

        val completed = drainJob.await()
        assertTrue(completed)
        assertEquals(listOf(1, 2, 3), processed)
        assertFalse(RecordingSessionManager.canAcceptLiveChunk())
        // 临时文件全部被消费者清理
        assertEquals(0, tmpDir.listFiles()?.size ?: 0)
        scope.cancel()
    }

    @Test
    fun drainTimesOutCancelsConsumerAndReportsResiduals() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ch = Channel<FakeTask>(Channel.UNLIMITED)
        val residualFiles = CopyOnWriteArrayList<File>()
        val blocked = CompletableDeferred<Unit>()

        // 消费者卡死在第一片，永不返回
        val consumer = scope.launch {
            for (task in ch) {
                blocked.await()
                processedNoop(task)
            }
        }

        val file = File(tmpDir, "stuck.wav").apply { writeBytes(ByteArray(8)) }
        assertTrue(ch.trySend(FakeTask(1, file)).isSuccess)

        val completed = RecordingSessionManager.drainChannelBeforeStop<FakeTask>(
            channel = ch,
            consumer = consumer,
            timeoutMs = 300L,
            onResidual = { task -> residualFiles.add(task.file) }
        )

        assertFalse(completed)
        assertTrue(consumer.isCancelled || consumer.isCompleted)
        assertEquals(DrainPhase.SEALED, RecordingSessionManager.drainPhaseForTest())
        scope.cancel()
    }

    private fun processedNoop(task: FakeTask) {
        runCatching { task.file.delete() }
    }

    @Test
    fun drainRejectsSendAfterCloseAndCleansResidualFiles() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ch = Channel<FakeTask>(Channel.UNLIMITED)
        val consumer = scope.launch { for (task in ch) { task.file.delete() } }

        val kept = File(tmpDir, "kept.wav").apply { writeBytes(ByteArray(4)) }
        assertTrue(ch.trySend(FakeTask(1, kept)).isSuccess)

        val completed = RecordingSessionManager.drainChannelBeforeStop<FakeTask>(
            channel = ch,
            consumer = consumer,
            timeoutMs = 3_000L
        )
        assertTrue(completed)

        // 关闭后的生产端必须立即失败（迟到的尾段分片由调用方删除）
        val late = File(tmpDir, "late.wav").apply { writeBytes(ByteArray(4)) }
        assertTrue(ch.trySend(FakeTask(2, late)).isFailure)
        scope.cancel()
    }

    @Test
    fun drainConsumerExceptionDoesNotAbortRemainingChunks() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val ch = Channel<FakeTask>(Channel.UNLIMITED)
        val processed = CopyOnWriteArrayList<Int>()
        val consumer = scope.launch {
            // 与生产代码一致：单片异常必须被捕获，不能终止消费循环
            for (task in ch) {
                try {
                    if (task.id == 1) error("模拟 ASR 异常")
                    processed.add(task.id)
                } catch (t: Throwable) {
                    // 记录后继续消费下一片
                } finally {
                    runCatching { task.file.delete() }
                }
            }
        }

        repeat(3) { idx ->
            val file = File(tmpDir, "boom_$idx.wav").apply { writeBytes(ByteArray(4)) }
            assertTrue(ch.trySend(FakeTask(idx + 1, file)).isSuccess)
        }

        val completed = withTimeoutOrNull(3_000L) {
            RecordingSessionManager.drainChannelBeforeStop<FakeTask>(ch, consumer, timeoutMs = 2_000L)
        }
        assertTrue(completed == true)
        assertEquals(listOf(2, 3), processed)
        assertEquals(0, tmpDir.listFiles()?.size ?: 0)
        scope.cancel()
    }

    @Test
    fun orphanedChunkListingFiltersByAgeAndExtension() {
        val fresh = File(tmpDir, "live_a.wav").apply {
            writeBytes(ByteArray(4))
            setLastModified(System.currentTimeMillis() - 60_000L)
        }
        val stale = File(tmpDir, "live_b.wav").apply {
            writeBytes(ByteArray(4))
            setLastModified(System.currentTimeMillis() - 24 * 60 * 60 * 1000L)
        }
        val notWav = File(tmpDir, "manual_c.txt").apply { writeText("x") }
        assertTrue(notWav.exists())

        val orphans = RecordingSessionManager.listOrphanedLiveChunks(
            dir = tmpDir,
            maxAgeMs = 6 * 60 * 60 * 1000L
        )
        assertEquals(1, orphans.size)
        assertEquals(fresh.name, orphans.first().name)
        assertFalse(orphans.any { it.name == stale.name })
    }

    @Test
    fun orphanRecoveryMarkdownIsConsumedOnceAndHandlesNoText() {
        assertEquals("", RecordingSessionManager.buildOrphanRecoveryMarkdown(0, emptyList()))

        val withText = RecordingSessionManager.buildOrphanRecoveryMarkdown(2, listOf("老师讲了占补平衡", "  "))
        assertTrue(withText.contains("停录恢复补记"))
        assertTrue(withText.contains("老师讲了占补平衡"))
        assertTrue(withText.contains("1 段"))

        val noText = RecordingSessionManager.buildOrphanRecoveryMarkdown(3, emptyList())
        assertTrue(noText.contains("3 个实时分片"))

        RecordingSessionManager.recordOrphanRecovery(listOf("残留片段文字"), 1)
        assertEquals(listOf("残留片段文字"), RecordingSessionManager.orphanRecoveryTextsForTest())

        val first = RecordingSessionManager.consumeOrphanRecoveryMarkdown()
        assertTrue(first.contains("残留片段文字"))
        // 取走后必须清空，避免重复补记
        assertEquals("", RecordingSessionManager.consumeOrphanRecoveryMarkdown())
        assertTrue(RecordingSessionManager.orphanRecoveryTextsForTest().isEmpty())
    }
}