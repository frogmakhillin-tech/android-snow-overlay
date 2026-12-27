package com.example.snowoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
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
    private lateinit var collapseButton: Button
    private lateinit var modeButton: Button
    private lateinit var clearShelvesButton: Button
    private lateinit var snowParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var isMenuCollapsed = false
    private var modeIndex = 0
    private val modes = listOf(
        SnowOverlayView.Mode.PASS_THROUGH to "❄️ Звичайний",
        SnowOverlayView.Mode.ERASE to "🧹 Стирати",
        SnowOverlayView.Mode.EDIT_SHELVES to "⬜ Квадратики"
    )

    private val appCheckRunnable = object : Runnable {
        override fun run() {
            updateShelfVisibilityByForegroundApp()
            handler.postDelayed(this, 500L)
        }
    }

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
            gravity = Gravity.END
        }

        collapseButton = Button(this).apply {
            text = "👁️ Сховати меню"
            textSize = 11f
            setBackgroundColor(Color.argb(170, 15, 23, 42))
            setTextColor(Color.WHITE)
            setOnClickListener {
                isMenuCollapsed = !isMenuCollapsed
                if (isMenuCollapsed) {
                    text = "❄️"
                    modeButton.visibility = Button.GONE
                    clearShelvesButton.visibility = Button.GONE
                } else {
                    text = "👁️ Сховати меню"
                    modeButton.visibility = Button.VISIBLE
                    clearShelvesButton.visibility =
                        if (modes[modeIndex].first == SnowOverlayView.Mode.EDIT_SHELVES) {
                            Button.VISIBLE
                        } else {
                            Button.GONE
                        }
                }
            }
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
            text = "🗑️ Прибрати"
            textSize = 11f
            visibility = Button.GONE
            setBackgroundColor(Color.argb(190, 127, 29, 29))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snowView.clearShelves()
            }
        }

        val autoShelvesButton = Button(this).apply {
            text = "✨ Авто-сітка"
            textSize = 11f
            visibility = Button.GONE
            setBackgroundColor(Color.argb(190, 30, 58, 138))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snowView.autoPlaceShelves()
            }
        }

        val shapeButton = Button(this).apply {
            text = "🔷 Форма"
            textSize = 11f
            visibility = Button.GONE
            setBackgroundColor(Color.argb(190, 15, 23, 42))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snowView.cycleSelectedShelfShape()
            }
        }

        val sizePlusButton = Button(this).apply {
            text = "➕ Більше"
            textSize = 11f
            visibility = Button.GONE
            setBackgroundColor(Color.argb(190, 15, 23, 42))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snowView.resizeSelectedShelf(24f, 16f)
            }
        }

        val sizeMinusButton = Button(this).apply {
            text = "➖ Менше"
            textSize = 11f
            visibility = Button.GONE
            setBackgroundColor(Color.argb(190, 15, 23, 42))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snowView.resizeSelectedShelf(-24f, -16f)
            }
        }

        val editButtons = listOf(autoShelvesButton, shapeButton, sizePlusButton, sizeMinusButton, clearShelvesButton)

        modeButton.setOnClickListener {
            modeIndex = (modeIndex + 1) % modes.size
            val (mode, label) = modes[modeIndex]
            modeButton.text = label
            snowView.currentMode = mode
            val editVis = if (mode == SnowOverlayView.Mode.EDIT_SHELVES) Button.VISIBLE else Button.GONE
            editButtons.forEach { it.visibility = editVis }
            updateTouchableState(mode != SnowOverlayView.Mode.PASS_THROUGH)
        }

        collapseButton.setOnClickListener {
            isMenuCollapsed = !isMenuCollapsed
            if (isMenuCollapsed) {
                collapseButton.text = "❄️"
                modeButton.visibility = Button.GONE
                editButtons.forEach { it.visibility = Button.GONE }
            } else {
                collapseButton.text = "👁️ Сховати меню"
                modeButton.visibility = Button.VISIBLE
                val editVis =
                    if (modes[modeIndex].first == SnowOverlayView.Mode.EDIT_SHELVES) Button.VISIBLE else Button.GONE
                editButtons.forEach { it.visibility = editVis }
            }
        }

        controlPanel.addView(collapseButton)
        controlPanel.addView(modeButton)
        editButtons.forEach { controlPanel.addView(it) }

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
        handler.post(appCheckRunnable)
    }

    private fun updateShelfVisibilityByForegroundApp() {
        val usm = getSystemService(USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 10_000, now)
        val event = android.app.usage.UsageEvents.Event()
        var lastPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
                lastPkg = event.packageName
            }
        }
        val topPkg = lastPkg ?: return
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launcherPkg = packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        snowView.showShelves = (launcherPkg == null || topPkg == launcherPkg || topPkg == packageName)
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
        handler.removeCallbacks(appCheckRunnable)
        if (::snowView.isInitialized) windowManager.removeView(snowView)
        if (::controlPanel.isInitialized) windowManager.removeView(controlPanel)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
