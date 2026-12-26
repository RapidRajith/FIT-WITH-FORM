package fitwithform.app.camera

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

internal class SkeletonOverlay(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 3 * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
    }
    private var frame: Detection? = null
    var barY: Double? = null
        private set

    fun show(next: Detection?) {
        if (next?.geometry != frame?.geometry) barY = null
        frame = next
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        barY = null
    }

    fun calibrate(x: Float, y: Float) {
        val g = frame?.geometry ?: return
        val transform = PreviewTransform(g, width, height)
        barY = transform.inverse(XY(x.toDouble(), y.toDouble())).y
        invalidate()
    }

    fun demoBar(y: Double) {
        barY = y
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val current = frame ?: return
        val transform = PreviewTransform(current.geometry, width, height)
        fun point(key: String) = current.pose.point(key)?.let { transform.project(XY(it.x, it.y)) }
        paint.color = Color.rgb(62, 244, 177)
        for ((a, b) in edges) {
            val p = point(a) ?: continue
            val q = point(b) ?: continue
            canvas.drawLine(p.x.toFloat(), p.y.toFloat(), q.x.toFloat(), q.y.toFloat(), paint)
        }
        paint.color = Color.WHITE
        for (joint in joints) {
            val p = point(joint) ?: continue
            canvas.drawCircle(p.x.toFloat(), p.y.toFloat(), paint.strokeWidth, paint)
        }
        barY?.let {
            paint.color = Color.rgb(255, 201, 49)
            val y = transform.project(XY(0.0, it)).y.toFloat()
            canvas.drawLine(0f, y, width.toFloat(), y, paint)
        }
    }

    companion object {
        private val edges = buildList {
            add("left_shoulder" to "right_shoulder")
            add("left_hip" to "right_hip")
            for (side in listOf("left", "right")) {
                val chain = "wrist elbow shoulder hip knee ankle heel foot_index".split(" ")
                addAll(chain.map { "${side}_$it" }.zipWithNext())
                add("${side}_ankle" to "${side}_foot_index")
            }
        }
        private val joints = edges.flatMap { listOf(it.first, it.second) }.distinct()
    }
}
