package fitwithform.app.workout

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.sin

internal fun celebration(reps: Int): String = when {
    reps <= 0 -> ""
    reps <= 10 -> "Good rep 💪"
    reps <= 20 -> "Amazing 🔥"
    reps <= 30 -> "Extraordinary ⚡"
    reps <= 40 -> "Insane 🤯"
    reps <= 50 -> "Unstoppable 🚀"
    reps <= 60 -> "Legendary 🏆"
    else -> listOf("Incredible 🌟", "Phenomenal 💥", "Superhuman 🦸", "Iconic 👑")[
        ((reps - 61) / 10) % 4
    ]
}

/** Decorative layer above the preview. Touch events still reach the calibration overlay. */
internal class RepOverlay(context: Context, private val title: String, private val goal: Int) : View(context) {
    private val lime = Color.rgb(215, 255, 30)
    private val track = Path()
    private val progress = Path()
    private val measure = PathMeasure()
    private val shade = Paint()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        setShadowLayer(6f, 0f, 2f, Color.BLACK)
    }
    private var unit = 1f
    private var reps = -1
    private var feedback = ""
    private var fraction = 0f
    private var pulse = 0f
    private var animation: ValueAnimator? = null

    fun display(count: Int, message: String) {
        if (count == reps && message == feedback) return
        val animate = reps >= 0 && count > reps
        reps = count
        feedback = message
        val next = (count.toFloat() / goal).coerceIn(0f, 1f)
        contentDescription = "$title, $count of $goal reps. $feedback"
        animation?.cancel()
        pulse = 0f
        if (animate) {
            val start = fraction
            animation = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 380
                addUpdateListener {
                    val t = it.animatedValue as Float
                    fraction = start + (next - start) * t
                    pulse = sin(t * Math.PI).toFloat()
                    invalidate()
                }
                start()
            }
        } else {
            fraction = next
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        animation?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        unit = minOf(w / 360f, h / 480f, resources.displayMetrics.density * 1.5f)
        val inset = 5 * unit
        line.strokeWidth = 5 * unit
        track.rewind()
        track.addRoundRect(inset, inset, w - inset, h - inset, 19 * unit, 19 * unit, Path.Direction.CW)
        measure.setPath(track, true)
        shade.shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
            intArrayOf(0xc0000000.toInt(), Color.TRANSPARENT, Color.TRANSPARENT, 0xda000000.toInt()),
            floatArrayOf(0f, 0.32f, 0.73f, 1f), Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPaint(shade)
        line.color = 0x42ffffff
        canvas.drawPath(track, line)
        line.color = lime
        progress.rewind()
        measure.getSegment(0f, measure.length * fraction, progress, true)
        canvas.drawPath(progress, line)
        fun draw(value: String, baseline: Float, size: Float, color: Int) {
            text.textSize = size * unit
            text.color = color
            val length = text.measureText(value)
            if (length > width - 40 * unit) text.textSize *= (width - 40 * unit) / length
            canvas.drawText(value, width / 2f, baseline, text)
        }
        draw(title.uppercase(), 31 * unit, 14f, Color.WHITE)
        draw(reps.toString(), 109 * unit, 86f + pulse * 9, Color.WHITE)
        draw(feedback, height - 51 * unit, 28f, Color.WHITE)
        val remaining = goal - reps
        val label = when {
            remaining > 0 -> "$remaining LEFT"
            remaining == 0 -> "GOAL REACHED"
            else -> "+${-remaining} BEYOND GOAL"
        }
        draw(label, height - 24 * unit, 16f, lime)
    }
}
