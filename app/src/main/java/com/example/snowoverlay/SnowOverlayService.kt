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
import android.widget.LinearLayout

class SnowOverlayService : Service() {

    companion object {
        const val ACTION_UPDATE_SETTINGS = "com.example.snowoverlay.UPDATE_SETTINGS"
        const val EXTRA_FLAKE_COUNT = "flake_count"
        const val EXTRA_SPEED = "speed"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var snowView: SnowOverlayView
    private lateinit var controlPanel: LinearLayout
    private lateinit var modeButton: Button
    private lateinit var clearShelvesButton: Button
    private lateinit var snowParams: WindowManager.LayoutParams

    private var modeIndex = 0
    private val modes = listOf(
        SnowOverlayView.Mode.PASS_THROUGH to "❄️ Звичайний",
        SnowOverlayView.Mode.ERASE to "🧹 Стирати",
        SnowOverlayView.Mode.EDIT_SHELVES to "⬜ Квадратики"
    )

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

        controlPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        modeButton = Button(this).apply {
            text = modes[0].second
            textSize = 12f
            setBackgroundColor(Color.argb(190, 15, 23, 42))
            setTextColor(Color.WHITE)
            setOnClickListener {
                modeIndex = (modeIndex + 1) % modes.size
                val (mode, label) = modes[modeIndex]
                text = label
                snowView.currentMode = mode
                clearShelvesButton.visibility =
                    if (mode == SnowOverlayView.Mode.EDIT_SHELVES) Button.VISIBLE else Button.GONE
                updateTouchableState(mode != SnowOverlayView.Mode.PASS_THROUGH)
            }
        }

        clearShelvesButton = Button(this).apply {
            text = "🗑️ Прибрати квадратики"
            textSize = 11f
            visibility = Button.GONE
            setBackgroundColor(Color.argb(190, 127, 29, 29))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snowView.clearShelves()
            }
        }

        controlPanel.addView(modeButton)
        controlPanel.addView(clearShelvesButton)

        val panelParams = WindowManager.LayoutParams(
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

        windowManager.addView(controlPanel, panelParams)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_UPDATE_SETTINGS) {
            snowView.flakeCount = intent.getIntExtra(EXTRA_FLAKE_COUNT, snowView.flakeCount)
            snowView.speedMultiplier = intent.getFloatExtra(EXTRA_SPEED, snowView.speedMultiplier)
        }
        return START_STICKY
    }

    private fun updateTouchableState(touchable: Boolean) {
        snowParams.flags = if (touchable) {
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
        if (::controlPanel.isInitialized) windowManager.removeView(controlPanel)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
