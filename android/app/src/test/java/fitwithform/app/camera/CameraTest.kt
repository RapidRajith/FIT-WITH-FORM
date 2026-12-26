package fitwithform.app.camera

import kotlin.test.*

class CameraTest {
    @Test fun lensSelectionRespectsPreferenceAndAvailability() {
        for (lens in Lens.values()) {
            assertEquals(lens, lens.available(true, true))
            assertEquals(Lens.REAR, lens.available(true, false))
            assertEquals(Lens.FRONT, lens.available(false, true))
            assertFailsWith<IllegalStateException> { lens.available(false, false) }
        }
        assertEquals(Lens.FRONT, Lens.REAR.opposite())
        assertEquals(Lens.REAR, Lens.FRONT.opposite())
    }

    @Test fun sensorProjectionMatchesKnownJointsWithAsymmetricCrop() {
        // A sensor point at (640, 480) maps to (120, 80) in the raw buffer.
        val buffer = SensorMap(0.25, 0.0, -40.0, 0.0, 0.25, -40.0)
        for (rotation in listOf(0, 90, 180, 270)) for (mirror in listOf(false, true)) {
            val sensor = when (rotation) {
                0 -> SensorMap(0.5, 0.0, -120.0, 0.0, 0.5, -100.0)
                90 -> SensorMap(0.0, -0.5, 600.0, 0.5, 0.0, -120.0)
                180 -> SensorMap(-0.5, 0.0, 420.0, 0.0, -0.5, 600.0)
                else -> SensorMap(0.0, 0.5, -100.0, -0.5, 0.0, 420.0)
            }
            val view = if (mirror) sensor.copy(a = -sensor.a, b = -sensor.b, x = 300 - sensor.x) else sensor
            val g = Geometry(640, 480, rotation, mirror, 20, 10, 550, 460, CameraMaps(buffer, view))
            val transform = PreviewTransform(g, 300, 500)
            val joint = g.rotate(XY(120.0, 80.0))
            val expected = view.map(XY(640.0, 480.0))
            assertEquals(expected, transform.project(joint))
            assertEquals(joint, transform.inverse(expected))
        }
        assertFalse(SensorMap(0.0, 0.0, 0.0, 0.0, 0.0, 0.0).valid)
    }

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
