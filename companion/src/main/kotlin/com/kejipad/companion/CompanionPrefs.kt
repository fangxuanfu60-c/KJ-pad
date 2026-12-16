package com.kejipad.companion

import android.content.Context
import android.os.Build
import java.security.SecureRandom

object CompanionPrefs {
    private const val PREF_NAME = "kejipad_companion_prefs"
    private const val KEY_PIN = "pairing_pin"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_BT_FAST_MODE = "bt_fast_mode"
    private const val KEY_AUTO_OPEN_CAMERA = "auto_open_camera"

    fun getPin(context: Context): String {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val existing = sp.getString(KEY_PIN, null)?.trim().orEmpty()
        if (existing.length in 4..8) return existing
        val generated = generatePin()
        sp.edit().putString(KEY_PIN, generated).apply()
        return generated
    }

    fun setPin(context: Context, pin: String) {
        val clean = pin.trim().take(8).ifBlank { generatePin() }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PIN, clean)
            .apply()
    }

    fun regeneratePin(context: Context): String {
        val next = generatePin()
        setPin(context, next)
        return next
    }

    fun getDeviceName(context: Context): String {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val saved = sp.getString(KEY_DEVICE_NAME, null)?.trim().orEmpty()
        if (saved.isNotBlank()) return saved
        val defaultName = Build.MODEL?.trim().orEmpty().ifBlank { "安卓拍照手机" }
        sp.edit().putString(KEY_DEVICE_NAME, defaultName).apply()
        return defaultName
    }

    fun setDeviceName(context: Context, name: String) {
        val clean = name.trim().ifBlank { Build.MODEL ?: "安卓拍照手机" }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DEVICE_NAME, clean)
            .apply()
    }

    fun isBluetoothFastMode(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BT_FAST_MODE, true)

    fun setBluetoothFastMode(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BT_FAST_MODE, enabled)
            .apply()
    }

    fun isAutoOpenCamera(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_OPEN_CAMERA, true)

    fun setAutoOpenCamera(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_OPEN_CAMERA, enabled)
            .apply()
    }

    private val pinRng = SecureRandom()
    private const val PIN_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    private fun generatePin(): String =
        (1..6).map { PIN_ALPHABET[pinRng.nextInt(PIN_ALPHABET.length)] }.joinToString("")
}
