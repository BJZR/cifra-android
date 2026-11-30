package com.cifra.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.security.MessageDigest

class MainActivity : AppCompatActivity() {

    private lateinit var editPassword: EditText
    private lateinit var editInput: EditText
    private lateinit var textPasswordStatus: TextView
    private lateinit var textOutput: TextView
    private lateinit var textKeysStatus: TextView
    private lateinit var textOverlayStatus: TextView
    private lateinit var switchAutoStart: Switch
    private lateinit var textVersion: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        editPassword = findViewById(R.id.editPassword)
        editInput = findViewById(R.id.editInput)
        textPasswordStatus = findViewById(R.id.textPasswordStatus)
        textOutput = findViewById(R.id.textOutput)
        textKeysStatus = findViewById(R.id.textKeysStatus)
        textOverlayStatus = findViewById(R.id.textOverlayStatus)
        switchAutoStart = findViewById(R.id.switchAutoStart)
        textVersion = findViewById(R.id.textVersion)

        findViewById<Button>(R.id.btnSavePassword).setOnClickListener { savePassword() }
        findViewById<Button>(R.id.btnEncrypt).setOnClickListener { encryptText() }
        findViewById<Button>(R.id.btnDecrypt).setOnClickListener { decryptText() }
        findViewById<Button>(R.id.btnCopyOutput).setOnClickListener {
            val value = textOutput.text.toString()
            if (value.isEmpty()) toast(getString(R.string.error_empty_input)) else copy(value)
        }
        findViewById<Button>(R.id.btnGenerateKeys).setOnClickListener { generateKeys() }
        findViewById<Button>(R.id.btnCopyPublic).setOnClickListener {
            copySecret(SecureStore.KEY_PUBLIC, R.string.keys_missing)
        }
        findViewById<Button>(R.id.btnCopyPrivate).setOnClickListener {
            copySecret(SecureStore.KEY_PRIVATE, R.string.keys_missing)
        }
        findViewById<Button>(R.id.btnImportPublic).setOnClickListener {
            importKey(SecureStore.KEY_PUBLIC, publicKey = true)
        }
        findViewById<Button>(R.id.btnImportPrivate).setOnClickListener {
            importKey(SecureStore.KEY_PRIVATE, publicKey = false)
        }
        findViewById<Button>(R.id.btnOverlayPermission).setOnClickListener { openOverlaySettings() }
        findViewById<Button>(R.id.btnNotificationPermission).setOnClickListener {
            requestNotificationPermission()
        }
        findViewById<Button>(R.id.btnToggleOverlay).setOnClickListener { toggleOverlay() }
        findViewById<Button>(R.id.btnKeyboardEnable).setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        findViewById<Button>(R.id.btnKeyboardPicker).setOnClickListener {
            val manager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            manager.showInputMethodPicker()
        }

        val version = try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (error: Exception) {
            "?"
        }
        textVersion.text = getString(R.string.version_label, version)

        refreshStatus()
        switchAutoStart.setOnCheckedChangeListener { _, checked ->
            Prefs.setBoolean(this, Prefs.AUTO_START, checked)
        }
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    // ------------------------------------------------------------------ status UI

    private fun refreshStatus() {
        textPasswordStatus.text = if (SecureStore.get(this, SecureStore.KEY_PASSWORD) != null) {
            getString(R.string.password_saved)
        } else {
            getString(R.string.password_missing)
        }

        val publicKey = SecureStore.get(this, SecureStore.KEY_PUBLIC)
        textKeysStatus.text = if (publicKey != null) {
            getString(R.string.keys_ready, fingerprint(publicKey))
        } else {
            getString(R.string.keys_missing)
        }

        switchAutoStart.isChecked = Prefs.getBoolean(this, Prefs.AUTO_START)
        updateOverlayStatus()
    }

    private fun updateOverlayStatus() {
        val canDraw = Settings.canDrawOverlays(this)
        textOverlayStatus.text = when {
            !canDraw -> getString(R.string.overlay_permission_needed)
            OverlayService.isRunning -> getString(R.string.overlay_running)
            else -> getString(R.string.overlay_ready)
        }
        findViewById<Button>(R.id.btnToggleOverlay).text =
            getString(if (OverlayService.isRunning) R.string.stop_overlay else R.string.start_overlay)
    }

    private fun fingerprint(encoded: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(encoded.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    // ------------------------------------------------------------------ actions

    private fun savePassword() {
        val value = editPassword.text.toString().trim()
        if (value.length < 4) {
            toast(R.string.password_too_short)
            return
        }
        SecureStore.put(this, SecureStore.KEY_PASSWORD, value)
        editPassword.text?.clear()
        toast(R.string.password_saved)
        refreshStatus()
    }

    private fun encryptText() {
        val plain = editInput.text.toString()
        if (plain.isEmpty()) {
            toast(R.string.error_empty_input)
            return
        }
        val password = SecureStore.get(this, SecureStore.KEY_PASSWORD)
            ?: return toast(getString(R.string.error_no_password))
        val token = try {
            Crypto.encrypt(password, plain)
        } catch (error: Exception) {
            showError(error)
            return
        }
        textOutput.text = token
        copy(token, notify = false)
        toast(R.string.copied)
    }

    private fun decryptText() {
        val token = editInput.text.toString().trim()
        if (token.isEmpty()) {
            toast(R.string.error_empty_input)
            return
        }
        val plain = try {
            if (token.startsWith(Crypto.PREFIX_RSA, ignoreCase = true)) {
                val privateKey = SecureStore.get(this, SecureStore.KEY_PRIVATE)
                    ?: return toast(getString(R.string.error_no_private_key))
                Crypto.decryptWithPrivate(privateKey, token)
            } else {
                val password = SecureStore.get(this, SecureStore.KEY_PASSWORD)
                    ?: return toast(getString(R.string.error_no_password))
                Crypto.decrypt(password, token)
            }
        } catch (error: Exception) {
            showError(error)
            return
        }
        textOutput.text = plain
        copy(plain, notify = false)
        toast(R.string.copied)
    }

    private fun showError(error: Exception) {
        val detail = error.message?.take(160).orEmpty()
        textOutput.text = getString(R.string.error_crypto, detail)
    }

    private fun generateKeys() {
        val pair = try {
            Crypto.generateKeyPair()
        } catch (error: Exception) {
            showError(error)
            return
        }
        SecureStore.put(this, SecureStore.KEY_PUBLIC, Crypto.exportPublic(pair))
        SecureStore.put(this, SecureStore.KEY_PRIVATE, Crypto.exportPrivate(pair))
        toast(R.string.keys_generated)
        refreshStatus()
    }

    private fun copySecret(name: String, missingMessageRes: Int) {
        val value = SecureStore.get(this, name)
        if (value == null) {
            toast(missingMessageRes)
            return
        }
        copy(value)
    }

    private fun importKey(name: String, publicKey: Boolean) {
        val value = Clipboard.read(this)
        if (value == null) {
            toast(R.string.error_empty_clipboard)
            return
        }
        try {
            if (publicKey) Crypto.importPublic(value) else Crypto.importPrivate(value)
            SecureStore.put(this, name, value.trim())
            toast(R.string.keys_imported)
            refreshStatus()
        } catch (error: Exception) {
            showError(error)
        }
    }

    private fun copy(value: String, notify: Boolean = true) {
        Clipboard.write(this, value)
        if (notify) toast(R.string.copied)
    }

    // -------------------------------------------------------------- permissions

    private fun openOverlaySettings() {
        if (Settings.canDrawOverlays(this)) {
            toast(R.string.overlay_already_enabled)
            return
        }
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) return
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            REQUEST_NOTIFICATIONS
        )
    }

    private fun toggleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            openOverlaySettings()
            return
        }
        val intent = Intent(this, OverlayService::class.java)
        if (OverlayService.isRunning) {
            stopService(intent)
            toast(R.string.overlay_stopped)
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            toast(R.string.overlay_started)
        }
        textOverlayStatus.postDelayed({ updateOverlayStatus() }, 500)
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun toast(messageRes: Int) {
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 42
    }
}
