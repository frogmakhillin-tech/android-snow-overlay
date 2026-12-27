package com.example.snowoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button

class SnowOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var snowView: SnowOverlayView
    private lateinit var toggleButton: Button
    private lateinit var snowParams: WindowManager.LayoutParams
    private var isEraseMode = false

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        snowView = SnowOverlayView(this)

        snowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        windowManager.addView(snowView, snowParams)

        // Плаваюча кнопка для перемикання режиму стирання снігу
        toggleButton = Button(this).apply {
            text = "❄️ Стирати: ВИМК"
            textSize = 12f
            setBackgroundColor(Color.argb(180, 15, 23, 42))
            setTextColor(Color.WHITE)
            setOnClickListener {
                isEraseMode = !isEraseMode
                text = if (isEraseMode) "🧹 Стирати: УВІМК" else "❄️ Стирати: ВИМК"
                updateTouchableState()
            }
        }

        val btnParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 120
        }

        windowManager.addView(toggleButton, btnParams)
    }

    private fun updateTouchableState() {
        snowParams.flags = if (isEraseMode) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        windowManager.updateViewLayout(snowView, snowParams)
    }

    private fun startForegroundNotification() {
        val channelId = "snow_overlay_channel"
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(channelId, "Снігопад", NotificationManager.IMPORTANCE_LOW)
        )
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("Снігопад активний")
            .setContentText("Сніг падає поверх екрану")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::snowView.isInitialized) windowManager.removeView(snowView)
        if (::toggleButton.isInitialized) windowManager.removeView(toggleButton)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
