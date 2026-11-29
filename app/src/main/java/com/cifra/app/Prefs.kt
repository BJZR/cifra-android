package com.cifra.app

import android.content.Context

object Prefs {
    private const val NAME = "cifra_settings"
    const val AUTO_START = "auto_start"

    fun getBoolean(context: Context, key: String, default: Boolean = false): Boolean =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getBoolean(key, default)

    fun setBoolean(context: Context, key: String, value: Boolean) {
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(key, value).apply()
    }
}
