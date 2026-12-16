package com.kejipad.app.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*

internal class QaDraft(private val prefs: SharedPreferences, private val id: String) {
    private val quoteKey = "quote:$id"
    private val body = mutableStateOf("")
    private val citation = mutableStateOf<String?>(null)
    val combined: String get() = combineDraft(body.value, citation.value)
    val text = object : MutableState<String> by body {
        override var value: String
            get() = body.value
            set(value) = store(value, citation.value)
    }
    val quote = object : MutableState<String?> by citation {
        override var value: String?
            get() = citation.value
            set(value) = store(body.value, value)
    }

    init { reload() }

    fun replace(value: String) = store(value, null)

    fun reload() {
        if (id.isBlank()) return
        body.value = prefs.getString(id, "").orEmpty()
        citation.value = prefs.getString(quoteKey, null)
    }

    private fun store(value: String, ref: String?) {
        body.value = value
        citation.value = ref
        if (id.isBlank()) return
        prefs.edit().apply {
            if (value.isEmpty()) remove(id) else putString(id, value)
            if (ref.isNullOrBlank()) remove(quoteKey) else putString(quoteKey, ref)
        }.apply()
    }

    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == id || key == quoteKey || key == null) reload()
    }
}

internal fun combineDraft(text: String, quote: String?): String =
    if (quote.isNullOrBlank()) text else "「$quote」\n$text"

@Composable
internal fun rememberQaDraft(context: Context, noteId: String?): QaDraft {
    val prefs = remember(context) {
        context.getSharedPreferences("kejipad_unsent_qa_draft", Context.MODE_PRIVATE)
    }
    val draft = remember(prefs, noteId) { QaDraft(prefs, noteId.orEmpty()) }
    DisposableEffect(draft) {
        prefs.registerOnSharedPreferenceChangeListener(draft.listener)
        draft.reload()
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(draft.listener) }
    }
    return draft
}
