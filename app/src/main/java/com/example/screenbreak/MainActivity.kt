package com.example.screenbreak

import android.Manifest
import android.app.Activity
import android.content.*
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import android.graphics.Color
import android.os.Handler
import android.os.Looper

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var ring: RingView
    private lateinit var button: Button

    private val loop = object : Runnable {
        override fun run() {
            ring.used = getSharedPreferences("timer", MODE_PRIVATE).getLong("used", 0)
            button.text = if (UsageService.running) "計測中" else "開始する"
            button.isEnabled = !UsageService.running
            button.alpha = if (UsageService.running) 0.6f else 1f
            handler.postDelayed(this, 1000)
        }
    }

    private fun label(s: String, size: Float, color: Int) = TextView(this).apply {
        text = s; textSize = size; gravity = Gravity.CENTER; setTextColor(color)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ring = RingView(this)
        button = pill("開始する", true).apply { setOnClickListener { start() } }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = gradient()
            fitsSystemWindows = true
            setPadding(dp(32), dp(24), dp(32), dp(24))
            addView(label("ScreenBreak", 28f, Color.WHITE))
            addView(label("目と心に、ひと休みを", 14f, MUTED))
            addView(ring, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(label("2時間使うと休憩 ・ 30分休むとリセット", 13f, MUTED).apply {
                setPadding(0, 0, 0, dp(16))
            })
            addView(button, LinearLayout.LayoutParams(-1, dp(56)))
        })
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
    }

    override fun onResume() {
        super.onResume()
        handler.post(loop)
    }

    override fun onPause() {
        handler.removeCallbacks(loop)
        super.onPause()
    }

    private fun start() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "「他のアプリの上に重ねて表示」を許可して、もう一度押してください",
                Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
            return
        }
        startForegroundService(Intent(this, UsageService::class.java))
        Toast.makeText(this, "計測を開始しました", Toast.LENGTH_SHORT).show()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Settings.canDrawOverlays(context))
            context.startForegroundService(Intent(context, UsageService::class.java))
    }
}
