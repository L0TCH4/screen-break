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
    companion object { var running = false }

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
        running = true
        timer = UsageTimer(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("warn", "残り時間のお知らせ", NotificationManager.IMPORTANCE_HIGH))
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
        running = false
        handler.removeCallbacks(loop)
        unregisterReceiver(screen)
        hide()
        super.onDestroy()
    }

    private fun update() {
        val active = getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val before = timer.used
        timer.tick(active)
        // 今回の更新で境目をまたいだら通知する
        listOf(60, 30, 15, 10, 5).forEach { min ->
            val at = LIMIT_MS - min * 60_000L
            if (at > 0 && before < at && timer.used >= at) warn(min)
        }
        // 着信・通話中と緊急電話の猶予中はブロックしない
        val exempt = audio.mode != AudioManager.MODE_NORMAL ||
            SystemClock.elapsedRealtime() < emergencyUntil
        if (timer.blocked && active && !exempt) show() else hide()
        if (overlay != null) countdown.text = "リセットまで ${format(timer.resetIn)}"
        getSystemService(NotificationManager::class.java).notify(1, notification())
    }

    private fun warn(min: Int) {
        val label = if (min == 60) "あと1時間" else "あと${min}分"
        getSystemService(NotificationManager::class.java).notify(2,
            Notification.Builder(this, "warn")
                .setSmallIcon(R.drawable.ic_fg)
                .setColor(ACCENT)
                .setContentTitle(label)
                .setContentText("${label}で休憩の時間になります")
                .setAutoCancel(true)
                .setTimeoutAfter(60_000)
                .build())
    }

    private fun notification() = Notification.Builder(this, "timer")
        .setSmallIcon(R.drawable.ic_fg)
        .setContentTitle("利用時間 ${format(timer.used)}")
        .setOngoing(true).setOnlyAlertOnce(true)
        .build()

    private fun text(s: String, size: Float) = TextView(this).apply {
        text = s; textSize = size; gravity = Gravity.CENTER
        setTextColor(Color.WHITE); setPadding(32, 24, 32, 24)
    }

    private fun show() {
        if (overlay != null || !Settings.canDrawOverlays(this)) return
        countdown = text("", 22f).apply { setTextColor(ACCENT) }
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = gradient()
            setPadding(dp(32), dp(32), dp(32), dp(32))
            addView(ImageView(context).apply { setImageResource(R.drawable.ic_fg) },
                LinearLayout.LayoutParams(dp(128), dp(128)))
            addView(text("休憩の時間です", 32f))
            addView(text("2時間利用しました。\nスマホを置いて休みましょう。", 18f))
            addView(countdown)
            addView(pill("緊急電話(60秒解除)", false).apply {
                setOnClickListener {
                    emergencyUntil = SystemClock.elapsedRealtime() + 60_000
                    hide()
                    startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(32) })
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
