package com.example.screenbreak

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

const val LIMIT_MS = 2 * 60 * 60 * 1000L  // 利用上限
const val RESET_MS = 30 * 60 * 1000L      // この時間休むとリセット

class UsageTimer(context: Context) {
    private val prefs = context.getSharedPreferences("timer", Context.MODE_PRIVATE)
    private val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    var used = prefs.getLong("used", 0)
        private set
    private var lastUse = prefs.getLong("lastUse", SystemClock.elapsedRealtime())
    private var lastTick = 0L
    private var wasActive = false

    init {
        // 再起動をまたいだ場合は、時計の差分を休憩時間として扱う
        if (prefs.getInt("boot", boot) != boot) {
            val away = System.currentTimeMillis() - prefs.getLong("wall", 0)
            lastUse = SystemClock.elapsedRealtime() - away.coerceAtLeast(0)
        }
    }

    val blocked get() = used >= LIMIT_MS
    val resetIn get() = (RESET_MS - (SystemClock.elapsedRealtime() - lastUse)).coerceAtLeast(0)

    fun tick(active: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUse >= RESET_MS) used = 0
        // ブロック中は利用に数えない(画面を点けてもリセットは延びない)
        if (!blocked) {
            if (active && wasActive) used += (now - lastTick).coerceIn(0, 5000)
            if (active || wasActive) {
                lastUse = now
                prefs.edit().putLong("wall", System.currentTimeMillis()).apply()
            }
        }
        wasActive = active
        lastTick = now
        prefs.edit().putLong("used", used).putLong("lastUse", lastUse).putInt("boot", boot).apply()
    }
}

fun format(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}
