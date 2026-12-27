package com.example.snowoverlay

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private var flakeCount = 180
    private var speedMultiplier = 1.2f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        statusText = TextView(this).apply {
            textSize = 16f
            setPadding(0, 0, 0, 32)
        }

        val permissionBtn = Button(this).apply {
            text = "1. Надати дозвіл поверх вікон"
            setOnClickListener {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        val startBtn = Button(this).apply {
            text = "2. Запустити снігопад"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startForegroundService(Intent(this@MainActivity, SnowOverlayService::class.java))
                    sendSettingsToService()
                } else {
                    statusText.text = "Спочатку надайте дозвіл!"
                }
            }
        }

        val stopBtn = Button(this).apply {
            text = "Зупинити снігопад"
            setOnClickListener {
                stopService(Intent(this@MainActivity, SnowOverlayService::class.java))
            }
        }

        val densityLabel = TextView(this).apply {
            text = "Густота снігу: $flakeCount"
            setPadding(0, 36, 0, 8)
        }
        val densitySeek = SeekBar(this).apply {
            max = 400
            progress = flakeCount
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    flakeCount = progress.coerceAtLeast(30)
                    densityLabel.text = "Густота снігу: $flakeCount"
                    sendSettingsToService()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val speedLabel = TextView(this).apply {
            text = "Швидкість снігу: ${String.format("%.1fx", speedMultiplier)}"
            setPadding(0, 24, 0, 8)
        }
        val speedSeek = SeekBar(this).apply {
            max = 26
            progress = 8
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    speedMultiplier = 0.4f + progress * 0.1f
                    speedLabel.text = "Швидкість снігу: ${String.format("%.1fx", speedMultiplier)}"
                    sendSettingsToService()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val usageBtn = Button(this).apply {
            text = "Дозвіл ховати квадратики в програмах"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }

        layout.addView(statusText)
        layout.addView(permissionBtn)
        layout.addView(usageBtn)
        layout.addView(startBtn)
        layout.addView(stopBtn)
        layout.addView(densityLabel)
        layout.addView(densitySeek)
        layout.addView(speedLabel)
        layout.addView(speedSeek)
        setContentView(layout)
    }

    private fun sendSettingsToService() {
        if (!Settings.canDrawOverlays(this)) return
        val intent = Intent(this, SnowOverlayService::class.java).apply {
            action = SnowOverlayService.ACTION_UPDATE_SETTINGS
            putExtra(SnowOverlayService.EXTRA_FLAKE_COUNT, flakeCount)
            putExtra(SnowOverlayService.EXTRA_SPEED, speedMultiplier)
        }
        startService(intent)
    }

    override fun onResume() {
        super.onResume()
        val hasPermission = Settings.canDrawOverlays(this)
        statusText.text = if (hasPermission) {
            "Дозвіл надано. Можна запускати снігопад!"
        } else {
            "Потрібен дозвіл «Поверх інших додатків»"
        }
    }
}
