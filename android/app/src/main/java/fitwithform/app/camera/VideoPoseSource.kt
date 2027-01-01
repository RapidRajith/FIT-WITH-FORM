package fitwithform.app.camera

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.core.content.ContextCompat
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal class VideoPoseSource(
    private val context: Context,
    private val textureView: TextureView,
    private val uri: Uri,
    private val generation: () -> Long,
    private val onVideoSize: (Int, Int) -> Unit,
    private val onResult: (Long, Detection) -> Unit,
    private val onComplete: () -> Unit,
    private val onFailure: (Problem) -> Unit
) : AutoCloseable {
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor()
    private var detector: PoseLandmarker? = null
    private var player: MediaPlayer? = null
    private var playerSurface: Surface? = null
    private val busy = AtomicBoolean(false)
    @Volatile private var closed = false
    @Volatile private var videoWidth = 0
    @Volatile private var videoHeight = 0

    private val frameListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
            if (!closed) startPlayer(st)
        }

        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}

        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
            releasePlayer()
            return true
        }

        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
            if (closed || videoWidth == 0 || videoHeight == 0) return
            if (!busy.compareAndSet(false, true)) return
            val mp = player ?: run { busy.set(false); return }
            val ms = try { mp.currentPosition.toLong() } catch (_: Exception) {
                busy.set(false); return
            }
            val token = generation()
            val scale = minOf(1f, 480f / maxOf(videoWidth, videoHeight))
val targetW = (videoWidth * scale).toInt().coerceAtLeast(1)
val targetH = (videoHeight * scale).toInt().coerceAtLeast(1)
val full = textureView.getBitmap(targetW, targetH)
                ?: run { busy.set(false); return }
            val w = full.width
            val h = full.height
            worker.execute {
                try {
                    val engine = detector ?: CameraPoseSource.createDetector(context).also { detector = it }
                    val pose = CameraPoseSource.detect(engine, full, ms)
                    val geometry = Geometry(w, h, 0, false, 0, 0, w, h)
                    val detection = Detection(geometry, pose)
                    main.execute {
                        if (!closed && token == generation()) onResult(token, detection)
                    }
                } catch (e: Exception) {
                    Log.e("VideoPoseSource", "Inference failed", e)
                } finally {
                    busy.set(false)
                }
            }
        }
    }

    fun start() {
        textureView.surfaceTextureListener = frameListener
        val st = textureView.surfaceTexture
        if (textureView.isAvailable && st != null) {
            startPlayer(st)
        }
    }

    private fun startPlayer(st: SurfaceTexture) {
        try {
            val s = Surface(st)
            playerSurface = s
            player = MediaPlayer().apply {
                setDataSource(context, uri)
                setSurface(s)
                setOnVideoSizeChangedListener { _, w, h ->
                    if (w > 0 && h > 0) {
                        this@VideoPoseSource.videoWidth = w
                        this@VideoPoseSource.videoHeight = h
                        onVideoSize(w, h)
                    }
                }
                setOnCompletionListener {
                    if (!closed) main.execute { onComplete() }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e("VideoPoseSource", "MediaPlayer error: what=$what extra=$extra")
                    if (!closed) main.execute { onFailure(Problem.INFERENCE) }
                    true
                }
                prepareAsync()
                setOnPreparedListener {
                    if (!closed) start()
                }
            }
        } catch (e: Exception) {
            Log.e("VideoPoseSource", "Failed to start MediaPlayer", e)
            onFailure(Problem.INFERENCE)
        }
    }

    private fun releasePlayer() {
        try { player?.stop() } catch (_: Exception) {}
        player?.release()
        player = null
        playerSurface?.release()
        playerSurface = null
    }

    override fun close() {
        if (closed) return
        closed = true
        textureView.surfaceTextureListener = null
        releasePlayer()
        worker.execute { detector?.close() }
        worker.shutdown()
    }
}



