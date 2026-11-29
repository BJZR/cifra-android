package com.cifra.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlin.math.abs

/**
 * Foreground service that draws a small draggable bubble and a pop-up menu.
 * It never reads another app's text field: it only works on the clipboard,
 * which is stable, predictable and allowed on modern Android versions.
 */
class OverlayService : Service() {

    companion object {
        const val ACTION_STOP = "com.cifra.app.STOP_OVERLAY"
        private const val CHANNEL_ID = "cifra_overlay_channel"
        private const val NOTIFICATION_ID = 1001

        @Volatile
        var isRunning: Boolean = false
            private set
    }

    private lateinit var windowManager: WindowManager
    private var bubble: View? = null
    private var menu: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        addBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_STICKY
    }

    override fun onDestroy() {
        removeMenu()
        removeBubble()
        isRunning = false
        super.onDestroy()
    }

    // ------------------------------------------------------------ window plumbing

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun layoutParams(width: Int, height: Int): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            width,
            height,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
    }

    private fun addBubble() {
        if (bubble != null) return
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null)
        val params = layoutParams(dp(60), dp(60)).apply {
            x = dp(16)
            y = dp(140)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) + abs(dy) > 8) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    runCatching { windowManager.updateViewLayout(view, params) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleMenu()
                    true
                }

                else -> false
            }
        }

        bubble = view
        bubbleParams = params
        runCatching {
            windowManager.addView(view, params)
        }.onFailure {
            Toast.makeText(this, getString(R.string.overlay_add_failed), Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun removeBubble() {
        bubble?.let { runCatching { windowManager.removeView(it) } }
        bubble = null
        bubbleParams = null
    }

    private fun toggleMenu() {
        if (menu != null) removeMenu() else addMenu()
    }

    private fun addMenu() {
        val anchor = bubbleParams ?: return
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_menu, null)
        val maxX = (resources.displayMetrics.widthPixels - dp(272)).coerceAtLeast(0)
        val params = layoutParams(dp(260), WindowManager.LayoutParams.WRAP_CONTENT).apply {
            x = anchor.x.coerceIn(0, maxX)
            y = anchor.y + dp(68)
        }

        val status = view.findViewById<TextView>(R.id.menuStatus)
        view.findViewById<Button>(R.id.menuEncrypt).setOnClickListener {
            status.text = encryptClipboard()
        }
        view.findViewById<Button>(R.id.menuDecrypt).setOnClickListener {
            status.text = decryptClipboard()
        }
        view.findViewById<Button>(R.id.menuOpenApp).setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            removeMenu()
        }
        view.findViewById<Button>(R.id.menuClose).setOnClickListener { removeMenu() }

        menu = view
        runCatching {
            windowManager.addView(view, params)
        }.onFailure {
            menu = null
            Toast.makeText(this, getString(R.string.overlay_add_failed), Toast.LENGTH_LONG).show()
        }
    }

    private fun removeMenu() {
        menu?.let { runCatching { windowManager.removeView(it) } }
        menu = null
    }

    // --------------------------------------------------------------- clipboard ops

    private fun encryptClipboard(): String {
        val text = Clipboard.read(this)
            ?: return getString(R.string.error_empty_clipboard)
        val password = SecureStore.get(this, SecureStore.KEY_PASSWORD)
            ?: return getString(R.string.error_no_password)
        return runCatching {
            val token = Crypto.encrypt(password, text)
            Clipboard.write(this, token)
            getString(R.string.overlay_encrypted, token.length)
        }.getOrElse { getString(R.string.error_crypto, it.message.orEmpty()) }
    }

    private fun decryptClipboard(): String {
        val token = Clipboard.read(this)
            ?: return getString(R.string.error_empty_clipboard)
        return runCatching {
            val plain = if (token.trim().startsWith(Crypto.PREFIX_RSA, ignoreCase = true)) {
                val privateKey = SecureStore.get(this, SecureStore.KEY_PRIVATE)
                    ?: return getString(R.string.error_no_private_key)
                Crypto.decryptWithPrivate(privateKey, token)
            } else {
                val password = SecureStore.get(this, SecureStore.KEY_PASSWORD)
                    ?: return getString(R.string.error_no_password)
                Crypto.decrypt(password, token)
            }
            Clipboard.write(this, plain)
            getString(R.string.overlay_decrypted, plain.length)
        }.getOrElse { getString(R.string.error_crypto, it.message.orEmpty()) }
    }

    // --------------------------------------------------------------- notification

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        channel.description = getString(R.string.channel_description)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification() = run {
        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE
        } else {
            0
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or immutable

        val openApp = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = PendingIntent.getActivity(this, 0, openApp, flags)

        val stopIntent = Intent(this, OverlayService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(this, 1, stopIntent, flags)

        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_lock)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(contentIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.stop_overlay),
                stopPendingIntent
            )
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
