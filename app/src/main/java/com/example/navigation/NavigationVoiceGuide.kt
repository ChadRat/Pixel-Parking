package com.example.navigation

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lightweight on-device Android TextToSpeech turn-by-turn voice guidance helper.
 * Supports Greek and English and prevents duplicate announcements per maneuver threshold.
 */
class NavigationVoiceGuide(
    context: Context,
    private val isGreek: Boolean
) {
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady: Boolean = false
    @Volatile
    var isMuted: Boolean = false

    private var lastSpokenKey: String? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val targetLocale = if (isGreek) Locale("el", "GR") else Locale.US
                    val res = tts?.setLanguage(targetLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.setLanguage(Locale.US)
                    }
                    tts?.setSpeechRate(1.04f)
                    isReady = true
                }
            }
        } catch (_: Throwable) {
            isReady = false
        }
    }

    fun announceStart(route: ComputedRoute) {
        val etaStr = NavGeoMath.formatNavDuration(route.totalDurationSeconds, isGreek)
        val firstInstruction = route.steps.firstOrNull()?.instruction.orEmpty()
        val text = if (isGreek) {
            "Έναρξη πλοήγησης. Εκτιμώμενος χρόνος $etaStr. $firstInstruction"
        } else {
            "Starting navigation. Estimated time $etaStr. $firstInstruction"
        }
        speakOnce("start_${route.destinationTitle}", text)
    }

    fun announceProgress(route: ComputedRoute, live: LiveNavigationState) {
        if (live.hasArrived) {
            val arrivalMsg = if (isGreek) "Φτάσατε στον προορισμό σας." else "You have arrived at your destination."
            speakOnce("arrived", arrivalMsg)
            return
        }
        val step = route.steps.getOrNull(live.currentStepIndex) ?: return
        val dist = live.distanceToNextTurnMeters
        val bucket = when {
            dist <= 40.0 -> "now"
            dist <= 130.0 -> "100m"
            dist <= 320.0 -> "300m"
            else -> return
        }
        val key = "step_${live.currentStepIndex}_$bucket"
        if (key == lastSpokenKey) return

        val spoken = when (bucket) {
            "now" -> step.instruction
            "100m" -> if (isGreek) "Σε 100 μέτρα, ${step.instruction}" else "In 100 meters, ${step.instruction}"
            else -> if (isGreek) "Σε 300 μέτρα, ${step.instruction}" else "In 300 meters, ${step.instruction}"
        }
        speakOnce(key, spoken)
    }

    fun announceRerouting() {
        val msg = if (isGreek) "Επαναϋπολογισμός διαδρομής." else "Rerouting."
        speakOnce("reroute_${System.currentTimeMillis() / 5000L}", msg)
    }

    private fun speakOnce(key: String, text: String) {
        if (isMuted || !isReady || text.isBlank()) return
        if (key == lastSpokenKey) return
        lastSpokenKey = key
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, key)
        } catch (_: Throwable) {
        }
    }

    fun reset() {
        lastSpokenKey = null
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        isReady = false
    }
}
