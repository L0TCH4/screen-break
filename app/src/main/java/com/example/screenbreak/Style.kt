package com.example.screenbreak

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button

val ACCENT = Color.parseColor("#8C9EFF")
val MUTED = Color.parseColor("#9AA0C3")

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun gradient() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
    intArrayOf(Color.parseColor("#1B1F3B"), Color.parseColor("#0B0D1A")))

fun Context.pill(label: String, filled: Boolean) = Button(this).apply {
    text = label
    textSize = 16f
    isAllCaps = false
    stateListAnimator = null
    setTextColor(if (filled) Color.parseColor("#0B0D1A") else ACCENT)
    background = GradientDrawable().apply {
        cornerRadius = dp(28).toFloat()
        if (filled) setColor(ACCENT) else setStroke(dp(1), ACCENT)
    }
}

/** 残り時間を表示する円形ゲージ */
class RingView(context: Context) : View(context) {
    var used = 0L
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val size = minOf(width, height).toFloat()
        val stroke = size * 0.06f
        val cx = width / 2f
        val cy = height / 2f
        val r = size / 2 - stroke
        val left = (LIMIT_MS - used).coerceAtLeast(0)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.parseColor("#2A2F55")
        canvas.drawCircle(cx, cy, r, paint)
        // 残り15分を切ると色を変える
        paint.color = if (left <= 15 * 60_000L) Color.parseColor("#FF8A80") else ACCENT
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, 360f * left / LIMIT_MS, false, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.textSize = size * 0.16f
        canvas.drawText(format(left), cx, cy + size * 0.05f, paint)
        paint.color = MUTED
        paint.textSize = size * 0.055f
        canvas.drawText("残り時間", cx, cy - size * 0.16f, paint)
        canvas.drawText("利用 ${format(used)}", cx, cy + size * 0.18f, paint)
    }
}
