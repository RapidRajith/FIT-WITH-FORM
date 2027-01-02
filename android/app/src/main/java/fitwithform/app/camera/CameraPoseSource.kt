package fitwithform.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import fitwithform.core.Point
import fitwithform.core.PoseFrame
import java.util.concurrent.Executors

internal data class Detection(val geometry: Geometry, val pose: PoseFrame)

internal enum class Lens {
    REAR, FRONT;

    fun opposite() = if (this == REAR) FRONT else REAR

    fun available(rear: Boolean, front: Boolean): Lens = when {
        rear && front -> this
        rear -> REAR
        front -> FRONT
        else -> error("No camera available")
    }
}

private fun Matrix.sensorMap(): SensorMap? {
    val m = FloatArray(9)
    getValues(m)
    return SensorMap(m[0].toDouble(), m[1].toDouble(), m[2].toDouble(),
        m[3].toDouble(), m[4].toDouble(), m[5].toDouble()).takeIf { it.valid }
}

internal class CameraPoseSource(
    private val owner: LifecycleOwner,
    private val preview: PreviewView,
    private val preferred: Lens,
    private val onBound: (Lens, Boolean) -> Unit,
    private val generation: () -> Long,
    private val publish: (Long, Detection) -> Unit,
    private val failure: (Problem) -> Unit
) : AutoCloseable {
    private val context = preview.context.applicationContext
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor()
    private val gate = FrameGate()
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var stream: Preview? = null
    private var cameraInfo: CameraInfo? = null
    private var detector: PoseLandmarker? = null
    @Volatile private var closed = false

    fun start() {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!closed) tryCamera(true) { bind(future.get()) }?.let(failure)
        }, main)
    }

    private fun bind(camera: ProcessCameraProvider) {
        provider = camera
        val hasRear = camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
        val hasFront = camera.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        val selected = preferred.available(hasRear, hasFront)
        val front = selected == Lens.FRONT
        val lens = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val rotation = preview.display.rotation
        val surface = Preview.Builder().setTargetRotation(rotation).build()
        stream = surface
        surface.setSurfaceProvider(preview.surfaceProvider)
        val frames = ImageAnalysis.Builder().setTargetRotation(rotation)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        analysis = frames
        frames.setAnalyzer(worker) { proxy -> analyze(proxy, front) }
        val group = UseCaseGroup.Builder().setViewPort(checkNotNull(preview.viewPort))
            .addUseCase(surface).addUseCase(frames).build()
        val bound = camera.bindToLifecycle(owner, lens, group)
        cameraInfo = bound.cameraInfo
        onBound(selected, hasRear && hasFront)
        bound.cameraInfo.cameraState.observe(owner) { state ->
            if (!closed && state.error != null) failure(Problem.CAMERA)
        }
    }

    private fun analyze(proxy: ImageProxy, front: Boolean) {
        try {
            val token = generation()
            val ms = proxy.imageInfo.timestamp / 1_000_000
            val (result, buffer) = gate.process(ms, closed, proxy::close) {
                val engine = detector ?: createDetector(context).also { detector = it }
                val crop = proxy.cropRect
                val geometry = Geometry(proxy.width, proxy.height, proxy.imageInfo.rotationDegrees,
                    front, crop.left, crop.top, crop.right, crop.bottom)
                val raw = proxy.toBitmap()
                try {
                    val matrix = Matrix().apply { postRotate(geometry.rotation.toFloat()) }
                    val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, false)
                    try {
                        Detection(geometry, detect(engine, upright, ms)) to
                            proxy.imageInfo.sensorToBufferTransformMatrix.sensorMap()
                    } finally {
                        if (upright !== raw) upright.recycle()
                    }
                } finally {
                    raw.recycle()
                }
            } ?: return
            main.execute {
                if (closed || token != generation()) return@execute
                val view = preview.sensorToViewTransform?.sensorMap()
                val maps = if (view != null && buffer != null) CameraMaps(buffer, view) else null
                publish(token, result.copy(geometry = result.geometry.copy(maps = maps)))
            }
        } catch (e: Exception) {
            report(e)
        } catch (e: LinkageError) {
            report(e)
        }
    }

    private fun report(error: Throwable) {
        Log.e("CameraPoseSource", "Pose processing failed", error)
        val problem = if (detector == null) Problem.MODEL else Problem.INFERENCE
        main.execute { if (!closed) failure(problem) }
    }

    override fun close() {
        if (closed) return
        closed = true
        cameraInfo?.cameraState?.removeObservers(owner)
        analysis?.clearAnalyzer()
        provider?.unbind(*listOfNotNull(stream, analysis).toTypedArray())
        worker.execute { detector?.close() }
        worker.shutdown()
    }

    companion object {
        private val names = ("nose left_eye_inner left_eye left_eye_outer right_eye_inner " +
            "right_eye right_eye_outer left_ear right_ear left_mouth right_mouth " +
            "left_shoulder right_shoulder left_elbow right_elbow left_wrist right_wrist " +
            "left_pinky right_pinky left_index right_index left_thumb right_thumb " +
            "left_hip right_hip left_knee right_knee left_ankle right_ankle left_heel " +
            "right_heel left_foot_index right_foot_index").split(" ")

        internal fun createDetector(context: Context): PoseLandmarker {
            val base = BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build()
            val options = PoseLandmarker.PoseLandmarkerOptions.builder().setBaseOptions(base)
                .setRunningMode(RunningMode.VIDEO).setNumPoses(1).build()
            return PoseLandmarker.createFromOptions(context, options)
        }

        internal fun detect(engine: PoseLandmarker, bitmap: Bitmap, ms: Long): PoseFrame {
            val image = BitmapImageBuilder(bitmap).build()
            try {
                val points = mutableMapOf<String, Point>()
                engine.detectForVideo(image, ms).landmarks().firstOrNull()?.forEachIndexed { i, p ->
                    if (p.x() in 0f..1f && p.y() in 0f..1f) {
                        points[names[i]] = Point(p.x().toDouble() * bitmap.width,
                            p.y().toDouble() * bitmap.height,
                            minOf(p.visibility().orElse(0f), p.presence().orElse(0f)).toDouble())
                    }
                }
                return PoseFrame(ms, points)
            } finally {
                image.close()
            }
        }
    }
}
