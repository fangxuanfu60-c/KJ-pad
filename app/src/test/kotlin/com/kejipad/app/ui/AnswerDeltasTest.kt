package com.kejipad.app.ui

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AnswerDeltasTest {
    private val seen = mutableListOf<Pair<String, String>>()
    private fun collector(scope: CoroutineScope) = AnswerDeltas(scope) { a, b -> seen.add(a to b) }

    @Test fun scheduledBatchSeparatesChannels() = runBlocking {
        coroutineScope {
            val d = collector(this)
            d.append("a")
            d.append("r", true)
            d.append("b")
        }
        assertEquals(listOf("ab" to "r"), seen)
    }

    @Test fun resetDropsBothChannelsAndAllowsRetry() = runBlocking {
        coroutineScope {
            val d = collector(this)
            d.append("old")
            d.append("old", true)
            d.reset()
            d.append("retry")
        }
        assertEquals(listOf("retry" to ""), seen)
    }

    @Test fun finishIsSynchronousAndIdempotent() = runBlocking {
        val d = collector(this)
        d.append("tail")
        d.finish()
        assertEquals(listOf("tail" to ""), seen)
        d.finish()
        d.append("late")
        assertEquals(1, seen.size)
    }

    @Test fun manualStopPreservesPendingTail() = runBlocking {
        val owner = CoroutineScope(coroutineContext + Job())
        val d = collector(owner)
        d.append("尾段")
        owner.cancel()
        d.finish()
        assertEquals(listOf("尾段" to ""), seen)
    }

    @Test fun separateRequestsNeverShareBuffers() = runBlocking {
        coroutineScope {
            val a = collector(this)
            val b = collector(this)
            a.append("1")
            b.append("2")
            a.finish()
            b.append("3")
        }
        assertEquals(listOf("1" to "", "23" to ""), seen)
    }

    @Test fun operatorsDistinguishFormulas() {
        assertEquals(1, uniqueExcerptIndex("abc + def", listOf("abc-def", "abc+def")))
        assertNull(uniqueExcerptIndex("abc=def", listOf("abc≠def")))
    }
}
