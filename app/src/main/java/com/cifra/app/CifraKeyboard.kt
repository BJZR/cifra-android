package com.cifra.app

import android.content.Intent
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

/**
 * Custom IME: lets the user encrypt or decrypt the text already typed in
 * WhatsApp / Instagram without leaving the conversation.
 *
 * The user switches to this keyboard once, types normally, and taps the lock key.
 */
class CifraKeyboard : InputMethodService() {

    private var shift = false
    private var symbols = false
    private lateinit var rowsContainer: LinearLayout

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#12131A"))
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#202232"))
        }
        bar.addView(actionButton("🔒 Cifrar") { encryptField() }, keyParams(1.3f))
        bar.addView(actionButton("🔓 Descifrar") { decryptField() }, keyParams(1.3f))
        bar.addView(actionButton("📋 Pegar") { pasteClipboard() }, keyParams(1f))
        bar.addView(actionButton("⚙") { openApp() }, keyParams(0.5f))
        root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))

        rowsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(
            rowsContainer,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        buildRows()
        return root
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun keyParams(weight: Float): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(42), weight).apply {
            setMargins(dp(2), dp(3), dp(2), dp(3))
        }

    private fun actionButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 12f
        isAllCaps = false
        minimumWidth = 0
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#7C5CFC"))
        setOnClickListener { onClick() }
    }

    private fun keyButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 15f
        isAllCaps = false
        minimumWidth = 0
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#2A2C3D"))
        setOnClickListener { onClick() }
    }

    private fun buildRows() {
        rowsContainer.removeAllViews()

        val rows = if (symbols) {
            listOf(
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                listOf("-", "/", ":", ";", "(", ")", "¿", "?", "!", "."),
                listOf("@", "#", "$", "%", "&", "*", "+", "=", "'")
            )
        } else {
            listOf(
                listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                listOf("z", "x", "c", "v", "b", "n", "m", ",", ".")
            )
        }

        rows.forEach { characters ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER
            }
            characters.forEach { character ->
                val label = if (shift && !symbols) character.uppercase() else character
                row.addView(keyButton(label) { commit(label) }, keyParams(1f))
            }
            rowsContainer.addView(
                row,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
        }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }
        bottom.addView(keyButton(if (symbols) "ABC" else "123") {
            symbols = !symbols
            buildRows()
        }, keyParams(1.1f))
        bottom.addView(keyButton("⇧") {
            shift = !shift
            buildRows()
        }, keyParams(1f))
        bottom.addView(keyButton("espacio") { commit(" ") }, keyParams(2.8f))
        bottom.addView(keyButton("⌫") { backspace() }, keyParams(1.1f))
        bottom.addView(keyButton("↵") { enter() }, keyParams(1.1f))
        rowsContainer.addView(
            bottom,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
    }

    // ------------------------------------------------------------ input connection

    private fun commit(text: String) {
        currentInputConnection?.commitText(text, 1)
    }

    private fun backspace() {
        currentInputConnection?.deleteSurroundingText(1, 0)
    }

    private fun enter() {
        val connection = currentInputConnection ?: return
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    private fun fieldText(): Pair<String, String> {
        val connection = currentInputConnection ?: return Pair("", "")
        val before = connection.getTextBeforeCursor(10_000, 0)?.toString().orEmpty()
        val after = connection.getTextAfterCursor(10_000, 0)?.toString().orEmpty()
        return Pair(before, after)
    }

    private fun replaceField(newText: String) {
        val connection = currentInputConnection ?: return
        val (before, after) = fieldText()
        if (before.isNotEmpty() || after.isNotEmpty()) {
            connection.deleteSurroundingText(before.length, after.length)
        }
        connection.commitText(newText, 1)
    }

    // ------------------------------------------------------------------- actions

    private fun encryptField() {
        val (before, after) = fieldText()
        val plain = before + after
        if (plain.isBlank()) {
            toast(getString(R.string.keyboard_write_first))
            return
        }
        val password = SecureStore.get(this, SecureStore.KEY_PASSWORD)
        if (password == null) {
            toast(getString(R.string.keyboard_need_password))
            return
        }
        try {
            replaceField(Crypto.encrypt(password, plain))
            toast(getString(R.string.keyboard_encrypted))
        } catch (error: Exception) {
            toast(getString(R.string.error_crypto, error.message.orEmpty()))
        }
    }

    private fun decryptField() {
        val (before, after) = fieldText()
        val token = (before + after).trim()
        if (token.isEmpty()) {
            toast(getString(R.string.keyboard_write_first))
            return
        }
        try {
            val plain = if (token.startsWith(Crypto.PREFIX_RSA, ignoreCase = true)) {
                val privateKey = SecureStore.get(this, SecureStore.KEY_PRIVATE)
                    ?: return toast(getString(R.string.error_no_private_key))
                Crypto.decryptWithPrivate(privateKey, token)
            } else {
                val password = SecureStore.get(this, SecureStore.KEY_PASSWORD)
                    ?: return toast(getString(R.string.error_no_password))
                Crypto.decrypt(password, token)
            }
            replaceField(plain)
            toast(getString(R.string.keyboard_decrypted))
        } catch (error: Exception) {
            toast(getString(R.string.error_crypto, error.message.orEmpty()))
        }
    }

    private fun pasteClipboard() {
        val value = Clipboard.read(this)
        if (value == null) {
            toast(getString(R.string.error_empty_clipboard))
            return
        }
        commit(value)
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(intent)
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
