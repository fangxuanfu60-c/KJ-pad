package com.kejipad.app.ui

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class QaDraftTest {
    private val data = mutableMapOf<String, String>()
    private val editor = proxy<SharedPreferences.Editor> { instance, method, args ->
        when (method) {
            "putString" -> { data[args[0] as String] = args[1] as String; instance }
            "remove" -> { data.remove(args[0]); instance }
            "apply" -> null
            else -> error(method)
        }
    }
    private val prefs = proxy<SharedPreferences> { _, method, args ->
        when (method) {
            "getString" -> data[args[0]] ?: args[1]
            "edit" -> editor
            else -> error(method)
        }
    }

    private inline fun <reified T> proxy(crossinline handler: (Any, String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { obj, method, args ->
            handler(obj, method.name, args ?: emptyArray())
        } as T

    @Test fun readingAndSwitchingNotesDoNotConsumeTheDraft() {
        data["n1"] = "原问题"
        repeat(2) { assertEquals("原问题", QaDraft(prefs, "n1").combined) }
        val recording = QaDraft(prefs, "n1")
        recording.text.value = "改过的问题"
        recording.quote.value = "引用"
        assertEquals("", QaDraft(prefs, "n2").combined)
        val restored = QaDraft(prefs, "n1")
        assertEquals("「引用」\n改过的问题", restored.combined)
        restored.replace("")
        assertTrue(data.isEmpty())
    }

    @Test fun blankKeyNeverWritesAndClearingOneDraftPreservesOthers() {
        QaDraft(prefs, " ").replace("无关联")
        QaDraft(prefs, "n2").replace("另一讲")
        QaDraft(prefs, "n1").replace("问题")
        QaDraft(prefs, "n1").replace("")
        assertEquals(mapOf("n2" to "另一讲"), data)
    }
}
