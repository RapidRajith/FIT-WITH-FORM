package fitwithform.app.camera

data class XY(val x: Double, val y: Double)

/** Affine part of a CameraX sensor transform, copied before its image is released. */
data class SensorMap(val a: Double, val b: Double, val x: Double,
                     val c: Double, val d: Double, val y: Double) {
    private val determinant = a * d - b * c
    val valid get() = determinant.isFinite() && determinant != 0.0 && x.isFinite() && y.isFinite()
    fun map(p: XY) = XY(a * p.x + b * p.y + x, c * p.x + d * p.y + y)
    fun undo(p: XY) = XY((d * (p.x - x) - b * (p.y - y)) / determinant,
                         (a * (p.y - y) - c * (p.x - x)) / determinant)
}

data class CameraMaps(val buffer: SensorMap, val preview: SensorMap)

// Image boundaries use edge coordinates. CameraX supplies the crop in sensor buffer space.
data class Geometry(val rawWidth: Int, val rawHeight: Int, val rotation: Int, val mirrored: Boolean,
                    val left: Int, val top: Int, val right: Int, val bottom: Int,
                    val maps: CameraMaps? = null) {
    val width = if (rotation % 180 == 0) rawWidth else rawHeight
    val height = if (rotation % 180 == 0) rawHeight else rawWidth

    fun rotate(p: XY): XY = when (rotation) {
        0 -> p
        90 -> XY(rawHeight - p.y, p.x)
        180 -> XY(rawWidth - p.x, rawHeight - p.y)
        270 -> XY(p.y, rawWidth - p.x)
        else -> error("Unexpected camera rotation")
    }

    fun unrotate(p: XY): XY = when (rotation) {
        90 -> XY(p.y, rawHeight - p.x)
        270 -> XY(rawWidth - p.y, p.x)
        else -> rotate(p)
    }
}

class PreviewTransform(private val g: Geometry, private val width: Int, height: Int) {
    private val a = g.rotate(XY(g.left.toDouble(), g.top.toDouble()))
    private val b = g.rotate(XY(g.right.toDouble(), g.bottom.toDouble()))
    private val scale = minOf(width / kotlin.math.abs(b.x - a.x), height / kotlin.math.abs(b.y - a.y))
    private val dx = (width - (a.x + b.x) * scale) / 2
    private val dy = (height - (a.y + b.y) * scale) / 2
    private val mirror = g.mirrored
    private fun flip(x: Double) = if (mirror) width - x else x
    // CameraX's preview matrix already includes display rotation, crop and mirroring.
    // Undo the bitmap rotation once, then use the sensor as the shared coordinate space.
    fun project(p: XY): XY {
        val maps = g.maps ?: return XY(flip(p.x * scale + dx), p.y * scale + dy)
        return maps.preview.map(maps.buffer.undo(g.unrotate(p)))
    }

    fun inverse(p: XY): XY {
        val maps = g.maps ?: return XY((flip(p.x) - dx) / scale, (p.y - dy) / scale)
        return g.rotate(maps.buffer.map(maps.preview.undo(p)))
    }
}
