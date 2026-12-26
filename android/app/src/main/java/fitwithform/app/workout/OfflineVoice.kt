package fitwithform.app.workout

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech

class CueLimiter {
    private var last = -10000L
    private var previous = ""
    fun allow(text: String, now: Long): Boolean {
        if (text.isBlank() || now - last < (if (previous == text) 6000 else 2500)) return false
        previous = text
        last = now
        return true
    }
}

class OfflineVoice(context: Context, private val state: (String) -> Unit) : AutoCloseable {
    private val main = Handler(Looper.getMainLooper())
    private val limiter = CueLimiter()
    private var engine: TextToSpeech? = null
    private var ready = false
    private var closed = false
    var initializing = true
        private set
    private var pending: String? = null
    private val timeout = Runnable { if (!closed && !ready) unavailable() }
    private fun unavailable() {
        ready = false
        initializing = false
        pending = null
        state("Offline voice unavailable • Visual cues active")
    }
    init {
        state("Checking offline voice…")
        main.postDelayed(timeout, 10000)
        runCatching {
            engine = TextToSpeech(context.applicationContext) { status ->
                main.post {
                    if (closed) return@post
                    val tts = engine ?: return@post unavailable()
                    ready = runCatching {
                        val voice = tts.voices?.firstOrNull {
                            it.locale.language == "en" && !it.isNetworkConnectionRequired &&
                                "notInstalled" !in it.features.orEmpty()
                        }
                        status == TextToSpeech.SUCCESS && voice != null && tts.setVoice(voice) == TextToSpeech.SUCCESS
                    }.getOrDefault(false)
                    if (ready) {
                        initializing = false
                        state("Offline voice ready")
                        pending?.let { speak(it) }
                        pending = null
                    } else unavailable()
                }
            }
            engine?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    android.util.Log.d("OfflineVoice", "Local cue completed")
                }
                override fun onError(id: String?) { main.post { if (!closed) unavailable() } }
            })
        }.onFailure { unavailable() }
    }

    fun speak(text: String) {
        if (initializing && !closed) {
            pending = text
            return
        }
        if (!ready || closed || !limiter.allow(text, SystemClock.elapsedRealtime())) return
        if (runCatching { engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "form") }.getOrNull()
            != TextToSpeech.SUCCESS) unavailable()
    }
    override fun close() {
        closed = true
        main.removeCallbacks(timeout)
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
    }
}
