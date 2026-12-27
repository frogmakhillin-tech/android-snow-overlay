package com.example.snowoverlay

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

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
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }

        val startBtn = Button(this).apply {
            text = "2. Запустити снігопад"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startForegroundService(Intent(this@MainActivity, SnowOverlayService::class.java))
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

        layout.addView(statusText)
        layout.addView(permissionBtn)
        layout.addView(startBtn)
        layout.addView(stopBtn)
        setContentView(layout)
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
