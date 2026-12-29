package com.example.screenbreak

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.*

class UsageService : Service() {
    private lateinit var timer: UsageTimer
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: LinearLayout? = null
    private lateinit var countdown: TextView
    private var emergencyUntil = 0L

    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .build()
    }

    private val loop = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 1000)
        }
    }
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = update()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        timer = UsageTimer(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("timer", "利用時間", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, notification())
        registerReceiver(screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        handler.post(loop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacks(loop)
        unregisterReceiver(screen)
        hide()
        super.onDestroy()
    }

    private fun update() {
        val active = getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        timer.tick(active)
        // 着信・通話中と緊急電話の猶予中はブロックしない
        val exempt = audio.mode != AudioManager.MODE_NORMAL ||
            SystemClock.elapsedRealtime() < emergencyUntil
        if (timer.blocked && active && !exempt) show() else hide()
        if (overlay != null) countdown.text = "リセットまで ${format(timer.resetIn)}"
        getSystemService(NotificationManager::class.java).notify(1, notification())
    }

    private fun notification() = Notification.Builder(this, "timer")
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("利用時間 ${format(timer.used)}")
        .setOngoing(true).setOnlyAlertOnce(true)
        .build()

    private fun text(s: String, size: Float) = TextView(this).apply {
        text = s; textSize = size; gravity = Gravity.CENTER
        setTextColor(Color.WHITE); setPadding(32, 24, 32, 24)
    }

    private fun show() {
        if (overlay != null || !Settings.canDrawOverlays(this)) return
        countdown = text("", 28f)
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            addView(text("休憩の時間です", 32f))
            addView(text("2時間利用しました。\nスマホを置いて休みましょう。", 18f))
            addView(countdown)
            addView(Button(context).apply {
                text = "緊急電話(60秒解除)"
                setOnClickListener {
                    emergencyUntil = SystemClock.elapsedRealtime() + 60_000
                    hide()
                    startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, LinearLayout.LayoutParams(-2, -2))
        }
        val params = WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE)
        if (Build.VERSION.SDK_INT >= 28) params.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        getSystemService(WindowManager::class.java).addView(view, params)
        audio.requestAudioFocus(focus)  // 再生中の動画・音楽を止める
        overlay = view
    }

    private fun hide() {
        val view = overlay ?: return
        getSystemService(WindowManager::class.java).removeView(view)
        audio.abandonAudioFocusRequest(focus)
        overlay = null
    }
}
