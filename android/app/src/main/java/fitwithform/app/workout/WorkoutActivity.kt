package fitwithform.app.workout

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.graphics.Matrix
import android.view.TextureView
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.view.PreviewView
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.WindowInsetsCompat
import fitwithform.app.camera.*

class WorkoutActivity : ComponentActivity() {
    private val vm by viewModels<WorkoutViewModel>()
    private val history by lazy { History(this) }
    private var speech: OfflineVoice? = null
    private var spoken = 0
    private lateinit var root: LinearLayout
    private lateinit var preview: PreviewView
    private lateinit var videoView: TextureView
    private lateinit var skeleton: SkeletonOverlay
    private lateinit var status: TextView
    private lateinit var action: TextView
    private lateinit var toggle: TextView
    private lateinit var liveTotal: TextView
    private lateinit var repOverlay: RepOverlay
    private val numbers = mutableListOf<TextView>()
    private var camera: CameraPoseSource? = null
    private var videoSource: VideoPoseSource? = null
    private var videoUri: Uri? = null
    private val cameraPrefs by lazy { getSharedPreferences("camera", MODE_PRIVATE) }
    private var preferredLens: Lens = Lens.REAR
    private lateinit var flip: Button
    private lateinit var workoutHeading: TextView
    private var geometry: Geometry? = null
    private var visible = false
    private val mint = Color.rgb(76, 235, 181)
    private val ink = Color.rgb(11, 21, 28)
    private val panel = Color.rgb(30, 46, 56)
    private val muted = Color.rgb(176, 199, 210)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (vm.stage == Stage.ACTIVE && !vm.demo && videoUri == null) {
            if (it) screen() else failed(Problem.PERMISSION)
        }
    }
    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            videoUri = uri
            val error = vm.invalidInput()
            if (error != null) return@registerForActivityResult Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            vm.start(false)
            screen()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun box(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(14).toFloat()
    }
    private fun label(value: String, size: Int, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
        }
    private fun button(value: String, primary: Boolean = false, click: () -> Unit) =
        Button(this).apply {
            text = value
            isAllCaps = false
            textSize = 15f
            setTextColor(if (primary) ink else Color.WHITE)
            background = box(if (primary) mint else panel)
            minHeight = dp(50)
            minimumWidth = 0
            setPadding(dp(4), 0, dp(4), 0)
            setOnClickListener { click() }
        }
    private fun LinearLayout.gap(height: Int) = addView(View(this@WorkoutActivity), 1, dp(height))
    private fun row(vararg items: View) = LinearLayout(this).apply {
        items.forEachIndexed { i, item ->
            addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (i > 0) marginStart = dp(6)
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (cameraPrefs.getBoolean("use_front", false)) preferredLens = Lens.FRONT
        root = column().apply { setBackgroundColor(ink) }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left + dp(16), bars.top + dp(10), bars.right + dp(16), bars.bottom + dp(12))
            insets
        }
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (vm.history) {
                    vm.history = false
                    screen()
                    return
                }
                when (vm.stage) {
                    Stage.SETUP -> return finish()
                    Stage.FINISHED -> vm.setup()
                    Stage.ACTIVE -> vm.pause()
                    Stage.PAUSED -> vm.finish()
                }
                screen()
            }
        })
        screen()
    }

    private fun screen() {
        stopInput()
        numbers.clear()
        root.removeAllViews()
        if (vm.history) return historyPage()
        when (vm.stage) {
            Stage.SETUP -> setup()
            Stage.FINISHED -> summary()
            else -> workout()
        }
    }

    private fun page(): LinearLayout {
        val content = column()
        root.addView(ScrollView(this).apply { addView(content, -1, -2) }, -1, -1)
        content.gap(18)
        content.addView(label("FIT WITH FORM", 14, mint, true))
        content.gap(14)
        return content
    }

    private fun guidance() = when {
        vm.exercise == Exercise.LUNGE -> "Keep your ${vm.side} foot planted. Step back with the other leg, then return to standing."
        vm.exercise == Exercise.SPLIT -> "Keep your ${vm.side} foot forward and rear foot elevated. Keep both feet visible."
        vm.alternate && vm.exercise == Exercise.SQUAT -> "Start standing. Hold the bottom position for one second before rising."
        vm.alternate && vm.exercise == Exercise.PUSH -> "Show your ${vm.side} side. Keep your knees supported and visible."
        vm.alternate && vm.exercise == Exercise.PULL -> "Tap the bar, then start from a hang. Shoulder height estimates chest clearance."
        vm.exercise == Exercise.PULL -> "Face the camera. Keep the bar and arms visible. Tap the bar in the preview, then start from a hang."
        vm.front && vm.exercise == Exercise.SQUAT -> "Face the camera. Stand upright with both feet and knees visible."
        vm.front -> "Place the camera in front of your head. Start with both arms straight."
        vm.exercise == Exercise.SQUAT -> "Turn your ${vm.side} side to the camera. Keep your whole body and feet visible."
        else -> "Turn your ${vm.side} side to the camera. Start in a straight plank with hands and feet visible."
    }

    private fun setup() {
        val page = page()
        fun heading(value: String) {
            page.gap(12)
            page.addView(label(value, 14, muted, true))
            page.gap(9)
        }
        fun select(type: Exercise = vm.exercise, front: Boolean = vm.front, side: String = vm.side) {
            vm.select(type, front, side)
            screen()
        }
        page.addView(row(label("Workout", 27, bold = true), button("History") {
            vm.historyDemo = false
            vm.history = true
            screen()
        }))
        heading("Exercise")
        Exercise.entries.chunked(3).forEach { group ->
            page.addView(row(*group.map { type ->
                button(type.title, type == vm.exercise) { select(type) }
            }.toTypedArray()))
            page.gap(6)
        }
        vm.exercise.variation?.let { name ->
            heading("Variation")
            page.addView(row(button("Standard", !vm.alternate) {
                vm.select(vm.exercise, vm.front, vm.side, false); screen()
            }, button(name, vm.alternate) {
                vm.select(vm.exercise, vm.front, vm.side, true); screen()
            }))
        }
        heading("Camera angle")
        if (vm.exercise == Exercise.PULL) page.addView(label("Front view required", 17))
        else if (vm.exercise.unilateral || vm.exercise == Exercise.PUSH && vm.alternate)
            page.addView(label("Side view required", 17))
        else page.addView(row(button("Front", vm.front) { select(front = true) },
                              button("Side", !vm.front) { select(front = false) }))
        if (!vm.front || vm.exercise == Exercise.PULL) {
            heading(if (vm.exercise.unilateral) "Lead leg" else if (vm.front) "Arm to track" else "Side facing camera")
            page.addView(row(button("Left", vm.side == "left") { select(side = "left") },
                             button("Right", vm.side == "right") { select(side = "right") }))
        }
        page.gap(24)
        page.addView(label(guidance(), 16).apply {
            background = box(panel)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        })
        page.gap(12)
        fun field(title: String, value: String, hint: String, change: (String) -> Unit) = column().apply {
            addView(label(title, 13, muted, true))
            addView(EditText(this@WorkoutActivity).apply {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                setTextColor(Color.WHITE)
                setHintTextColor(muted)
                setText(value)
                this.hint = hint
                backgroundTintList = android.content.res.ColorStateList.valueOf(mint)
                doAfterTextChanged { change(it.toString()) }
            })
        }
        page.addView(row(field("Total load (kg)", vm.loadText, "Optional") { vm.loadText = it },
            field(if (vm.dropTarget) "Target drop (%)" else "Target angle (°)",
                vm.targetText, "Default ${vm.defaultTarget}") { vm.targetText = it }))
        page.addView(field("Rep goal", vm.goalText, "Default 15") { vm.goalText = it }.apply {
            (getChildAt(1) as EditText).inputType = android.text.InputType.TYPE_CLASS_NUMBER
        })
        page.addView(Switch(this).apply {
            text = "Offline voice feedback"
            setTextColor(Color.WHITE)
            isChecked = vm.voice
            minHeight = dp(48)
            setOnCheckedChangeListener { _, value -> vm.voice = value }
        })
        fun begin(demo: Boolean, milestones: Boolean = false) {
            videoUri = null
            val error = vm.invalidInput()
            if (error != null) return Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            vm.start(demo, milestones)
            screen()
        }
        page.addView(row(button("Start camera", true) { begin(false) }, button("Run demo") { begin(true) }))
        page.gap(8)
        page.addView(button("Pick video") { pickVideo.launch("video/*") })
        page.gap(8)
        page.addView(button("Preview milestones  •  35 attempts") { begin(true, true) })
        page.gap(10)
        page.addView(label("Demo uses simulated movements. No camera needed.", 13, muted))
    }

    private fun counters(): View {
        val fields = listOf("Unflagged", "Flagged", "Incomplete", "Unclear").mapIndexed { i, title ->
            column().apply {
                val value = label("0", 24, if (i == 0) mint else Color.WHITE, true)
                numbers.add(value)
                value.gravity = Gravity.CENTER
                addView(value)
                addView(label(title, 12, muted).apply { gravity = Gravity.CENTER })
            }
        }
        return row(*fields.toTypedArray()).apply {
            background = box(panel)
            setPadding(0, dp(10), 0, dp(10))
        }
    }

    private fun updateCounts() {
        val t = vm.totals
        if (vm.stage != Stage.FINISHED) repOverlay.display(t.completed, vm.lastFeedback)
        if (vm.stage != Stage.FINISHED && liveTotal.text != "${t.completed} reps") {
            liveTotal.text = "${t.completed} reps"
        }
        listOf(t.clean, t.flagged, t.incomplete, t.unknown).forEachIndexed { i, count ->
            if (numbers[i].text.toString() != count.toString()) numbers[i].text = count.toString()
        }
    }

    private fun errorText(errors: Map<String, Int>) = errors.entries.joinToString("  •  ") {
        it.key.replace('_', ' ') + " ×" + it.value
    }

    private fun historyPage() {
        val page = page()
        page.addView(row(label("History", 26, bold = true), button("Back") { vm.history = false; screen() }))
        page.gap(12)
        page.addView(row(button("Workouts", !vm.historyDemo) { vm.historyDemo = false; screen() },
            button("Demos", vm.historyDemo) { vm.historyDemo = true; screen() }))
        val records = history.read(vm.historyDemo)
        page.gap(18)
        if (records.isEmpty()) {
            page.addView(label("No sessions here yet. Finish a set to save your results.", 16, muted))
            return
        }
        fun card(title: String, body: String) {
            page.gap(10)
            page.addView(column().apply {
                background = box(panel)
                setPadding(dp(14), dp(14), dp(14), dp(14))
                addView(label(title, 15, mint, true))
                gap(6)
                addView(label(body, 14))
            })
        }
        page.addView(label("By exercise and variation", 19, bold = true))
        records.groupBy { it.group }.forEach { (name, group) ->
            val mistakes = mutableMapOf<String, Int>()
            group.forEach { record ->
                record.errors.forEach { (k, v) -> mistakes[k] = (mistakes[k] ?: 0) + v }
            }
            val sessions = if (group.size == 1) "1 session" else "${group.size} sessions"
            card(name, "$sessions  •  ${group.sumOf { it.totals.completed }} reps  •  " +
                "${group.sumOf { it.duration } / 1000}s\n${group.sumOf { it.totals.flagged }} flagged  •  " +
                "${group.sumOf { it.totals.incomplete }} incomplete  •  ${group.sumOf { it.totals.unknown }} unclear\n" +
                "Observed score ${weightedScore(group).displayScore()}" +
                if (mistakes.isEmpty()) "" else "\n" + errorText(mistakes))
        }
        page.gap(20)
        page.addView(label("Recent sessions", 19, bold = true))
        val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        for (record in records) {
            val t = record.totals
            card(record.group, date.format(java.util.Date(record.date)) +
                (record.load?.let { "  •  $it kg" } ?: "") + (record.lead?.let { "  •  $it lead" } ?: "") +
                "\n${t.completed} reps  •  ${t.flagged} flagged  •  ${t.incomplete} incomplete  •  ${t.unknown} unclear" +
                "\nScore ${record.score.displayScore()}" + if (record.target.isEmpty()) "" else "  •  Target ${record.target}")
        }
    }

    private fun summary() {
        history.save(vm)
        val page = page()
        page.addView(label(if (vm.demo) "Demo summary" else "Workout summary", 30, bold = true))
        page.gap(12)
        page.addView(label(description(), 17, muted))
        page.gap(26)
        page.addView(label("${vm.totals.completed} reps", 44, mint, true))
        page.addView(label("Goal ${vm.goal}  •  Completed includes flagged reps", 15, muted))
        if (vm.totals.completed > 10) page.addView(label(celebration(vm.totals.completed), 21, mint, true))
        page.gap(18)
        page.addView(counters())
        updateCounts()
        page.gap(16)
        page.addView(label("Observed score  ${vm.score.average.displayScore()}  •  ${vm.score.count} scored", 16, mint))
        page.addView(label("Experimental. Only observed checks on completed reps count.", 13, muted))
        page.gap(12)
        page.addView(label("Target ${vm.target}${if (vm.dropTarget) "%" else "°"}" +
            (vm.load?.let { "   •   $it kg total" } ?: "") +
            (if (vm.exercise.unilateral) "   •   ${vm.side} lead" else ""), 15))
        if (vm.errors.isNotEmpty()) page.addView(label(errorText(vm.errors), 15, muted))
        page.gap(16)
        page.addView(label("Unclear attempts lost tracking. Unflagged reps had no detected errors in the available checks.", 15, muted))
        page.gap(32)
        page.addView(button("New workout", true) { vm.setup(); screen() })
        page.gap(8)
        page.addView(button("History") { vm.historyDemo = vm.demo; vm.history = true; screen() })
    }

    private fun description() = (if (vm.alternate) vm.variant + " " else "") + vm.exercise.title + "  /  " +
        (if (vm.front) "Front view" else "Side view") +
        (if (!vm.front || vm.exercise == Exercise.PULL) " • ${vm.side}" else "")

    private fun workoutTitle(): String {
        val source = when {
            vm.demo -> "DEMO"
            videoUri != null -> "VIDEO"
            preferredLens == Lens.REAR -> "Rear camera"
            else -> "Front camera"
        }
        return "$source   /   " + description()
    }

    private fun workout() {
        val wide = resources.configuration.screenWidthDp > resources.configuration.screenHeightDp
        val body = if (wide) LinearLayout(this) else column()
        root.addView(body, -1, -1)
        preview = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            if (vm.demo || videoUri != null) visibility = View.INVISIBLE
        }
        videoView = TextureView(this@WorkoutActivity).apply {
            visibility = if (videoUri != null) View.VISIBLE else View.GONE
        }
        skeleton = SkeletonOverlay(this)
        repOverlay = RepOverlay(this, if (vm.alternate) vm.variant + " " + vm.exercise.title else vm.exercise.title, vm.goal)
        val surface = FrameLayout(this).apply {
            background = box(Color.rgb(16, 31, 40))
            clipToOutline = true
            addView(preview, -1, -1)
            addView(videoView, -1, -1)
            addView(skeleton, -1, -1)
            addView(repOverlay, -1, -1)
            if (!vm.demo && videoUri == null) {
                flip = button("Flip ?") {
                    preferredLens = preferredLens.opposite()
                    vm.freshInput()
                    screen()
                }.apply {
                    visibility = View.GONE
                    background = box(Color.argb(210, 11, 21, 28))
                    setTextColor(mint)
                }
                addView(flip, FrameLayout.LayoutParams(dp(72), dp(48), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(14)
                    marginEnd = dp(14)
                })
            }
        }
        val controls = column()
        if (wide) {
            body.addView(surface, LinearLayout.LayoutParams(0, -1, 1f))
            body.addView(ScrollView(this).apply { addView(controls, -1, -2) }, dp(340), -1)
            controls.setPadding(dp(12), 0, 0, 0)
        } else {
            body.addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
            body.addView(controls, -1, -2)
        }
        controls.gap(10)
        val heading = LinearLayout(this)
        workoutHeading = label(workoutTitle(), 14, mint, true)
        heading.addView(workoutHeading,
            LinearLayout.LayoutParams(0, -2, 1f))
        liveTotal = label("", 17, bold = true)
        heading.addView(liveTotal)
        controls.addView(heading)
        controls.gap(8)
        controls.addView(counters())
        updateCounts()
        status = label("", 15).apply {
            minLines = 3
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(6))
        }
        controls.addView(status)
        if (vm.voice) {
            val voiceStatus = label("", 13, muted)
            controls.addView(voiceStatus)
            spoken = vm.voiceEvent
            if (vm.stage == Stage.ACTIVE) speech = OfflineVoice(this) { voiceStatus.text = it }
        }
        action = button("") {}.apply { visibility = View.GONE }
        controls.addView(action)
        toggle = button(if (vm.stage == Stage.PAUSED) "Resume" else "Pause") {
            if (vm.stage == Stage.ACTIVE) vm.pause() else vm.resume()
            screen()
        }
        controls.gap(8)
        controls.addView(row(toggle, button("Reset") { vm.reset(); screen() },
                            button("Finish", true) { vm.finish(); screen() }))
        skeleton.setOnTouchListener { v, event ->
            if (!vm.demo && vm.exercise == Exercise.PULL && event.action == MotionEvent.ACTION_UP) {
                skeleton.calibrate(event.x, event.y)
                skeleton.barY?.let {
                    vm.calibrate(it)
                    updateStatus()
                }
                v.performClick()
            }
            true
        }
        surface.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or, ob ->
            if (v.isAttachedToWindow && (r-l != or-ol || b-t != ob-ot)) {
                if (camera != null) {
                    stopInput()
                    vm.freshInput()
                }
                v.post { if (v.isAttachedToWindow) startInput() }
            }
        }
        if (vm.stage == Stage.PAUSED) {
            status.text = "Paused. Resume from the starting position."
            surface.addView(label("Paused", 26, mint, true).apply {
                gravity = Gravity.CENTER
            }, -1, -1)
        }
    }

    private fun updateStatus() {
        updateCounts()
        if (spoken != vm.voiceEvent) {
            speech?.speak(vm.cue)
            spoken = vm.voiceEvent
        }
        val pushHint = vm.pushUpHint()
        val message = when {
            vm.needsBar -> "Tap the pull-up bar to calibrate."
            pushHint != null -> pushHint
            !vm.tracking && vm.exercise == Exercise.PULL && !vm.demo ->
                "Bar marked. Face the camera with your arms and face visible."
            !vm.tracking -> "Tracking lost. " + guidance()
            vm.cue.isNotEmpty() -> vm.cue
            else -> "Tracking • Start from the ready position"
        }
        if (status.text != message) status.text = message
    }

    private val playback = object : Runnable {
        override fun run() {
            if (!visible || !vm.demo || vm.stage != Stage.ACTIVE) return
            if (speech?.initializing == true) {
                status.text = "Preparing demo…"
                root.postDelayed(this, Demo.STEP)
                return
            }
            if (vm.demoIndex >= Demo.length(vm)) {
                status.text = "Demo complete. Finish to review or reset to replay."
                toggle.isEnabled = false
                toggle.alpha = 0.45f
                return
            }
            val frame = Demo.frame(vm)
            val width = skeleton.width
            val height = skeleton.height
            val scale = minOf(width / 420.0, height / 860.0)
            val points = frame.landmarks.mapValues { (_, p) ->
                p.copy(x = width / 2 + (p.x - 200) * scale, y = height * 0.55 + (p.y - 250) * scale)
            }
            val display = Geometry(width, height, 0, false, 0, 0, width, height)
            skeleton.show(Detection(display, frame.copy(landmarks = points)), live = false)
            if (vm.exercise == Exercise.PULL) skeleton.demoBar(height * 0.55 + (Demo.BAR - 250) * scale)
            vm.accept(vm.generation, frame)
            updateStatus()
            root.postDelayed(this, if (vm.milestoneDemo) 65L else Demo.STEP)
        }
    }

    override fun onStart() {
        super.onStart()
        visible = true
        root.post { startInput() }
    }

    override fun onStop() {
        visible = false
        stopInput()
        if (vm.stage == Stage.ACTIVE) vm.pause()
        super.onStop()
    }

    override fun onRestart() {
        super.onRestart()
        if (vm.stage == Stage.PAUSED) screen()
    }

    private fun stopInput() {
        if (::flip.isInitialized) flip.visibility = View.GONE
        speech?.close()
        speech = null
        root.removeCallbacks(playback)
        videoSource?.close()
        videoSource = null
        camera?.close()
        camera = null
        geometry = null
        if (::skeleton.isInitialized) skeleton.show(null)
    }

    private fun permitted() = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startInput() {
        if (!visible || vm.stage != Stage.ACTIVE || camera != null ||
            !skeleton.isAttachedToWindow || skeleton.width == 0 || skeleton.height == 0) return
        if (vm.demo) {
            root.removeCallbacks(playback)
            root.post(playback)
            return
        }
        val uri = videoUri
        if (uri != null) {
            if (videoSource != null) return
            preview.visibility = View.INVISIBLE
            videoView.visibility = View.VISIBLE
            if (status.text.isEmpty()) status.text = "Analyzing video…"
            videoSource = VideoPoseSource(this, videoView, uri, { vm.generation }, { vw, vh ->
                val viewW = videoView.width.toFloat()
                val viewH = videoView.height.toFloat()
                if (viewW > 0 && viewH > 0) {
                    val scale = minOf(viewW / vw, viewH / vh)
                    val sx = vw * scale / viewW
                    val sy = vh * scale / viewH
                    val dx = (viewW - vw * scale) / 2f
                    val dy = (viewH - vh * scale) / 2f
                    videoView.setTransform(Matrix().apply {
                        setScale(sx, sy)
                        postTranslate(dx, dy)
                    })
                }
            }, { token, result ->
                skeleton.show(result, live = false)
                vm.accept(token, result.pose)
                updateStatus()
            }, {
                status.text = "Video complete. Finish to review or reset."
            }, ::failed).also { it.start() }
            return
        }
        if (action.visibility == View.VISIBLE) return
        if (!permitted()) {
            prompt("Allow camera access for offline tracking.", "Allow camera") {
                permission.launch(Manifest.permission.CAMERA)
            }
            return
        }
        if (status.text.isEmpty()) status.text = "Starting offline tracking…"
        val source = CameraPoseSource(this, preview, preferredLens, { active, canFlip ->
            preferredLens = active
            workoutHeading.text = workoutTitle()
            if (canFlip) {
                cameraPrefs.edit().putBoolean("use_front", active == Lens.FRONT).apply()
                flip.contentDescription = if (active == Lens.REAR) "Flip to front camera" else "Flip to rear camera"
                flip.visibility = View.VISIBLE
            }
        }, { vm.generation }, { token, result ->
            if (geometry != null && result.geometry != geometry) {
                vm.freshInput()
            }
            geometry = result.geometry
            skeleton.show(result)
            vm.accept(token, result.pose)
            updateStatus()
        }, ::failed)
        camera = source
        tryCamera(permitted()) { source.start() }?.let(::failed)
    }

    private fun failed(problem: Problem) {
        stopInput()
        vm.freshInput()
        when (problem) {
            Problem.PERMISSION -> prompt("Camera access is off. Enable it in app settings.", "Open settings") {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            Problem.CAMERA -> prompt("Camera unavailable. Close other camera apps.", "Retry") { screen() }
            Problem.MODEL -> prompt("Could not load the offline pose model.", "Retry") { screen() }
            Problem.INFERENCE -> prompt("Pose processing stopped.", "Retry") { screen() }
        }
    }

    private fun prompt(message: String, title: String, click: () -> Unit) {
        status.text = message
        action.text = title
        action.visibility = View.VISIBLE
        action.setOnClickListener { click() }
    }
}



