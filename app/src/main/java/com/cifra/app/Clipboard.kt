package com.cifra.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

object Clipboard {
    private fun manager(context: Context): ClipboardManager? =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    fun read(context: Context): String? {
        val clip = manager(context)?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).text?.toString()?.takeIf { it.isNotBlank() }
    }

    fun write(context: Context, text: String) {
        manager(context)?.setPrimaryClip(ClipData.newPlainText("Cifra", text))
    }
}
