package com.example.navigation

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Lightweight on-device Android TextToSpeech turn-by-turn voice guidance helper.
 * Supports Greek and English, navigation audio ducking, pending pre-init queue, and
 * duplicate-suppression across all maneuver thresholds.
 */
class NavigationVoiceGuide(
    context: Context,
    initialGreek: Boolean
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val lock = Any()

    @Volatile
    private var isGreek: Boolean = initialGreek
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false
    @Volatile
    private var isShutdown: Boolean = false
    private var isInitializing: Boolean = false

    private var _isMuted: Boolean = true
    var isMuted: Boolean
        get() = synchronized(lock) { _isMuted }
        set(value) {
            synchronized(lock) {
                _isMuted = value
                if (value) {
                    pendingUtterance = null
                    try {
                        tts?.stop()
                    } catch (_: Throwable) {}
                    abandonAudioFocusLocked()
                }
            }
        }

    private val spokenKeys = HashSet<String>(32)
    private var pendingUtterance: Pair<String, String>? = null
    private var startAnnouncementUntilMs: Long = 0L
    private var audioFocusRequest: AudioFocusRequest? = null

    private val navAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /**
     * Lazily initializes Android TextToSpeech only when the first turn-by-turn cue is spoken.
     * Avoids binding the TTS service synchronously when the user merely opens the History Map.
     */
    private fun ensureInitializedLocked() {
        if (isShutdown || isReady || isInitializing || tts != null) return
        isInitializing = true
        try {
            var createdEngine: TextToSpeech? = null
            createdEngine = TextToSpeech(appContext) { status ->
                try {
                    val toSpeakAfterInit: Pair<String, String>?
                    synchronized(lock) {
                        isInitializing = false
                        val engine = tts ?: createdEngine
                        if (isShutdown) {
                            try {
                                engine?.stop()
                                engine?.shutdown()
                            } catch (_: Throwable) {}
                            tts = null
                            isReady = false
                            return@TextToSpeech
                        }
                        if (status == TextToSpeech.SUCCESS && engine != null) {
                            tts = engine
                            configureEngineLocked(engine)
                            isReady = true
                            toSpeakAfterInit = if (!_isMuted) pendingUtterance else null
                            pendingUtterance = null
                        } else {
                            isReady = false
                            toSpeakAfterInit = null
                        }
                    }
                    if (toSpeakAfterInit != null) {
                        speakNow(toSpeakAfterInit.first, toSpeakAfterInit.second, queueAdd = false)
                    }
                } catch (_: Throwable) {
                    synchronized(lock) {
                        isInitializing = false
                        isReady = false
                    }
                }
            }
            if (isShutdown) {
                isInitializing = false
                try {
                    createdEngine.stop()
                    createdEngine.shutdown()
                } catch (_: Throwable) {}
            } else if (tts == null) {
                tts = createdEngine
            }
        } catch (_: Throwable) {
            isInitializing = false
            isReady = false
        }
    }

    private fun configureEngineLocked(engine: TextToSpeech) {
        try {
            engine.setAudioAttributes(navAudioAttributes)
        } catch (_: Throwable) {}
        applyLanguageLocked(engine, isGreek)
        try {
            engine.setSpeechRate(1.04f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    synchronized(lock) { abandonAudioFocusLocked() }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    synchronized(lock) { abandonAudioFocusLocked() }
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    synchronized(lock) { abandonAudioFocusLocked() }
                }
            })
        } catch (_: Throwable) {}
    }

    private fun applyLanguageLocked(engine: TextToSpeech, greek: Boolean) {
        try {
            val targetLocale = if (greek) Locale("el", "GR") else Locale.US
            val res = engine.setLanguage(targetLocale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        } catch (_: Throwable) {}
    }

    fun setLanguage(greek: Boolean) {
        synchronized(lock) {
            if (isGreek == greek) return
            isGreek = greek
            val engine = tts
            if (isReady && engine != null && !isShutdown) {
                try {
                    applyLanguageLocked(engine, greek)
                } catch (_: Throwable) {}
            }
        }
    }

    fun announceStart(route: ComputedRoute) {
        val greek = isGreek
        val etaStr = NavGeoMath.formatSpokenDuration(route.totalDurationSeconds, greek)
        val firstStep = route.steps.firstOrNull()
        val firstInstruction = firstStep?.instruction.orEmpty()
        val text = if (greek) {
            "Έναρξη πλοήγησης. Εκτιμώμενος χρόνος $etaStr. $firstInstruction"
        } else {
            "Starting navigation. Estimated time $etaStr. $firstInstruction"
        }
        startAnnouncementUntilMs = System.currentTimeMillis() + 4_500L
        speakOnce("start_${route.destinationTitle}", text, queueAdd = false)
    }

    fun announceProgress(route: ComputedRoute, live: LiveNavigationState) {
        val greek = isGreek
        if (live.hasArrived) {
            val arrivalMsg = if (greek) "Φτάσατε στον προορισμό σας." else "You have arrived at your destination."
            speakOnce("arrived", arrivalMsg, queueAdd = false)
            return
        }
        if (live.isRerouting) return
        val step = route.steps.getOrNull(live.currentStepIndex) ?: return
        val dist = live.distanceToNextTurnMeters
        val isArriveStep = step.maneuverType == NavManeuverType.ARRIVE

        val bucket = when {
            dist <= 40.0 -> if (isArriveStep) return else "now"
            dist in 70.0..135.0 -> "100m"
            dist in 250.0..340.0 -> "300m"
            else -> return
        }
        val key = "step_${live.currentStepIndex}_$bucket"
        synchronized(lock) {
            if (key in spokenKeys) return
        }

        val spoken = if (isArriveStep) {
            val roundedM = ((dist / 50.0).roundToInt() * 50).coerceAtLeast(50)
            if (greek) {
                "Σε $roundedM μέτρα θα φτάσετε στον προορισμό σας."
            } else {
                "In $roundedM meters, you will arrive at your destination."
            }
        } else {
            when (bucket) {
                "now" -> step.instruction
                "100m" -> if (greek) "Σε 100 μέτρα, ${step.instruction}" else "In 100 meters, ${step.instruction}"
                else -> if (greek) "Σε 300 μέτρα, ${step.instruction}" else "In 300 meters, ${step.instruction}"
            }
        }
        val queueAdd = System.currentTimeMillis() < startAnnouncementUntilMs
        speakOnce(key, spoken, queueAdd = queueAdd)
    }

    fun announceRerouting() {
        val greek = isGreek
        val msg = if (greek) "Επαναϋπολογισμός διαδρομής." else "Rerouting."
        speakOnce("reroute_${System.currentTimeMillis() / 5000L}", msg, queueAdd = false)
    }

    private fun speakOnce(key: String, text: String, queueAdd: Boolean) {
        if (text.isBlank()) return
        val shouldSpeakNow: Boolean
        synchronized(lock) {
            if (isShutdown || _isMuted) return
            if (!spokenKeys.add(key)) return
            if (!isReady || tts == null) {
                pendingUtterance = key to text
                ensureInitializedLocked()
                shouldSpeakNow = false
            } else {
                shouldSpeakNow = true
            }
        }
        if (shouldSpeakNow) {
            speakNow(key, text, queueAdd)
        }
    }

    private fun speakNow(key: String, text: String, queueAdd: Boolean) {
        synchronized(lock) {
            if (isShutdown || _isMuted || !isReady) return
            val engine = tts ?: return
            requestAudioFocusLocked()
            val mode = if (queueAdd) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
            try {
                engine.speak(text, mode, null, key)
            } catch (_: Throwable) {
                abandonAudioFocusLocked()
            }
        }
    }

    private fun requestAudioFocusLocked() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(navAudioAttributes)
                    .setOnAudioFocusChangeListener {}
                    .build()
                    .also { audioFocusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Throwable) {}
    }

    private fun abandonAudioFocusLocked() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Throwable) {}
    }

    fun reset() {
        synchronized(lock) {
            spokenKeys.clear()
            pendingUtterance = null
            startAnnouncementUntilMs = 0L
            try {
                tts?.stop()
            } catch (_: Throwable) {}
            abandonAudioFocusLocked()
        }
    }

    fun shutdown() {
        synchronized(lock) {
            isShutdown = true
            isReady = false
            isInitializing = false
            pendingUtterance = null
            spokenKeys.clear()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Throwable) {}
            tts = null
            abandonAudioFocusLocked()
        }
    }
}
