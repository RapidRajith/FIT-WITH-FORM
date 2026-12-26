package fitwithform.app.camera

import kotlin.test.*

class CameraTest {
    @Test fun rotationCropAndMirrorRoundTrip() {
        for (rotation in listOf(0, 90, 180, 270)) for (mirror in listOf(false, true)) {
            val geometry = Geometry(640, 480, rotation, mirror, 80, 40, 560, 440)
            val transform = PreviewTransform(geometry, 300, 500)
            val center = transform.project(XY(geometry.width / 2.0, geometry.height / 2.0))
            assertEquals(150.0, center.x, 0.001)
            assertEquals(250.0, center.y, 0.001)
            val raw = XY(120.0, 80.0)
            val upright = geometry.rotate(raw)
            val recovered = transform.inverse(transform.project(upright))
            assertEquals(upright.x, recovered.x, 0.001)
            assertEquals(upright.y, recovered.y, 0.001)
            if (rotation == 90) assertEquals(XY(400.0, 120.0), upright)
            assertEquals(mirror, transform.project(XY(0.0, 0.0)).x > center.x)
        }
    }

    @Test fun releaseOnFailureCancellationAndStaleFrames() {
        val gate = FrameGate()
        var closed = 0
        var processed = 0
        fun submit(ms: Long, cancelled: Boolean = false, fail: Boolean = false) =
            gate.process(ms, cancelled, { closed++ }) {
                processed++
                if (fail) error("fake detector failure")
                ms
            }
        assertEquals(10L, submit(10))
        assertNull(submit(10))
        assertNull(submit(9))
        assertNull(submit(11, cancelled = true))
        assertFailsWith<IllegalStateException> { submit(12, fail = true) }
        assertEquals(5, closed)
        assertEquals(2, processed)
    }

    @Test fun deniedPermissionAndMissingCameraHaveRecovery() {
        var calls = 0
        assertEquals(Problem.PERMISSION, tryCamera(false) { calls++ })
        assertEquals(0, calls)
        assertEquals(Problem.CAMERA, tryCamera(true) { error("unavailable") })
        assertEquals(Problem.PERMISSION, tryCamera(true) { throw SecurityException() })
        assertNull(tryCamera(true) { calls++ })
        assertEquals(1, calls)
    }
}
