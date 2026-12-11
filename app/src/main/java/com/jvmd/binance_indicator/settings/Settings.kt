package com.jvmd.binance_indicator.settings

import android.content.Context
import androidx.core.content.edit

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher("api_key")

    var tickContent: String
        get() = prefs.getString(TICK, null) ?: TickContent.DEFAULT
        set(value) = prefs.edit { putString(TICK, value) }

    var apiKey: String
        get() = prefs.getString(KEY, null)?.let { runCatching { cipher.decrypt(it) }.getOrNull() }.orEmpty()
        set(value) = prefs.edit { if (value.isEmpty()) remove(KEY) else putString(KEY, cipher.encrypt(value)) }

    private companion object {
        const val TICK = "tick"
        const val KEY = "key"
    }
}
