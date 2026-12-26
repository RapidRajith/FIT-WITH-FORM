package fitwithform.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import fitwithform.app.camera.*

class MainActivity : ComponentActivity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: SkeletonOverlay
    private lateinit var status: TextView
    private lateinit var action: Button
    private var source: CameraPoseSource? = null
    private var active = false
    private val request = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) start() else denied()
    }

    private fun permitted() = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(13, 23, 30))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        root.addView(TextView(this).apply {
            text = "FIT WITH FORM    /    Camera check"
            setTextColor(Color.rgb(62, 244, 177))
            setPadding(pad, pad, pad, pad)
            textSize = 17f
        })
        preview = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        overlay = SkeletonOverlay(this)
        val surface = FrameLayout(this).apply {
            addView(preview, -1, -1)
            addView(this@MainActivity.overlay, -1, -1)
        }
        root.addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
        status = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 16f
            minLines = 2
            setPadding(pad, pad, pad, pad)
        }
        root.addView(status, -1, -2)
        action = Button(this)
        root.addView(action)
        overlay.setOnTouchListener { view, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                overlay.calibrate(event.x, event.y)
                view.performClick()
            }
            true
        }
        preview.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (source != null && (r - l != or - ol || b - t != ob - ot)) {
                stopCamera()
                preview.post { start() }
            }
        }
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        active = true
        preview.post { start() }
    }

    override fun onStop() {
        active = false
        stopCamera()
        super.onStop()
    }

    private fun stopCamera() {
        source?.close()
        source = null
        overlay.show(null)
    }

    private fun start() {
        if (!active || source != null || preview.width == 0 || preview.height == 0) return
        if (!permitted()) {
            prompt("Allow camera access to track your pose on this device.", "Allow camera") {
                request.launch(Manifest.permission.CAMERA)
            }
            return
        }
        action.visibility = View.GONE
        status.text = "Starting offline pose detection…"
        val camera = CameraPoseSource(this, preview, { detection ->
            overlay.show(detection)
            val next = when {
                detection.pose.landmarks.isEmpty() -> "Camera ready. Step into view with your whole body visible."
                overlay.barY == null -> "Tracking pose. For pull-ups, tap the bar to mark its height."
                else -> "Tracking pose. Tap again to adjust the bar."
            }
            if (status.text != next) status.text = next
        }, ::failed)
        source = camera
        tryCamera(permitted()) { camera.start() }?.let(::failed)
    }

    private fun failed(problem: Problem) {
        stopCamera()
        val message = when (problem) {
            Problem.PERMISSION -> return denied()
            Problem.CAMERA -> "Camera unavailable. Close other camera apps and retry."
            Problem.MODEL -> "Could not load the offline pose model."
            Problem.INFERENCE -> "Pose processing stopped. Restart the camera to try again."
        }
        prompt(message, "Retry") { start() }
    }

    private fun denied() {
        prompt("Camera access is off. Enable it in app settings.", "Open settings") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun prompt(message: String, label: String, click: () -> Unit) {
        status.text = message
        action.text = label
        action.visibility = View.VISIBLE
        action.setOnClickListener { click() }
    }
}
