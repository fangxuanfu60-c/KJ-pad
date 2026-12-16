package com.kejipad.app.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Coalesce token callbacks. Only the owner coroutine writes composed UI state. */
internal class AnswerDeltas(
    private val scope: CoroutineScope,
    private val display: (String, String) -> Unit
) {
    private val answer = StringBuilder()
    private val reasoning = StringBuilder()
    private var scheduled: Job? = null
    private var closed = false

    @Synchronized fun append(text: String, thinking: Boolean = false) {
        if (closed || text.isEmpty()) return
        (if (thinking) reasoning else answer).append(text)
        if (scheduled == null) scheduled = scope.launch {
            delay(48)
            flush()
        }
    }

    @Synchronized private fun flush() {
        scheduled = null
        if (answer.isEmpty() && reasoning.isEmpty()) return
        display(answer.toString(), reasoning.toString())
        answer.clear()
        reasoning.clear()
    }

    @Synchronized fun reset() {
        scheduled?.cancel()
        scheduled = null
        answer.clear()
        reasoning.clear()
    }

    @Synchronized fun finish() {
        closed = true
        scheduled?.cancel()
        flush()
    }
}
