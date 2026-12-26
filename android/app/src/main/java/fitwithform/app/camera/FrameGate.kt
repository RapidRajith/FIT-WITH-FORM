package fitwithform.app.camera

internal class FrameGate {
    private var last = Long.MIN_VALUE

    fun <T> process(ms: Long, cancelled: Boolean, release: () -> Unit, detect: () -> T): T? {
        try {
            if (cancelled || ms <= last) return null
            last = ms
            return detect()
        } finally {
            release()
        }
    }
}

internal enum class Problem { CAMERA, PERMISSION, MODEL, INFERENCE }

internal fun tryCamera(granted: Boolean, bind: () -> Unit): Problem? {
    if (!granted) return Problem.PERMISSION
    return try {
        bind()
        null
    } catch (_: SecurityException) {
        Problem.PERMISSION
    } catch (_: Exception) {
        Problem.CAMERA
    }
}
