package fitwithform.app.camera

data class XY(val x: Double, val y: Double)

// Image boundaries use edge coordinates. CameraX supplies the crop in sensor buffer space.
data class Geometry(val rawWidth: Int, val rawHeight: Int, val rotation: Int, val mirrored: Boolean,
                    val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width = if (rotation % 180 == 0) rawWidth else rawHeight
    val height = if (rotation % 180 == 0) rawHeight else rawWidth

    fun rotate(p: XY): XY = when (rotation) {
        0 -> p
        90 -> XY(rawHeight - p.y, p.x)
        180 -> XY(rawWidth - p.x, rawHeight - p.y)
        270 -> XY(p.y, rawWidth - p.x)
        else -> error("Unexpected camera rotation")
    }
}

class PreviewTransform(g: Geometry, private val width: Int, height: Int) {
    private val a = g.rotate(XY(g.left.toDouble(), g.top.toDouble()))
    private val b = g.rotate(XY(g.right.toDouble(), g.bottom.toDouble()))
    private val scale = maxOf(width / kotlin.math.abs(b.x - a.x), height / kotlin.math.abs(b.y - a.y))
    private val dx = (width - (a.x + b.x) * scale) / 2
    private val dy = (height - (a.y + b.y) * scale) / 2
    private val mirror = g.mirrored
    private fun flip(x: Double) = if (mirror) width - x else x
    fun project(p: XY) = XY(flip(p.x * scale + dx), p.y * scale + dy)
    fun inverse(p: XY) = XY((flip(p.x) - dx) / scale, (p.y - dy) / scale)
}
