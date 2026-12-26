package com.example.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

enum class HapticProfile {
    AUTO,
    LRA_PRECISION,
    STANDARD_MOTOR
}

object HapticHelper {

    fun isLraSupported(context: Context): Boolean {
        return try {
            val vibrator = getVibrator(context) ?: return false
            if (!vibrator.hasVibrator()) return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val hasAmplitude = vibrator.hasAmplitudeControl()
                val hasPrimitives = vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                )
                hasAmplitude && hasPrimitives
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.hasAmplitudeControl()
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun getRecommendedProfile(context: Context): HapticProfile {
        return if (isLraSupported(context)) HapticProfile.LRA_PRECISION else HapticProfile.STANDARD_MOTOR
    }

    fun getEffectiveProfile(context: Context, profile: HapticProfile): HapticProfile {
        return if (profile == HapticProfile.AUTO) {
            getRecommendedProfile(context)
        } else {
            profile
        }
    }

    fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
    }

    internal val sportsCarFallbackTimings = longArrayOf(
        // Starter cranks (3 pulses)
        0, 24, 34, 26, 30, 28,
        // Ignition bark & initial swell
        20, 68, 12,
        // Accelerating RPM rev pulses (shrinking gaps, peak amplitude)
        28, 22, 22, 20, 16, 18, 13, 18, 11, 14, 22, 10, 42,
        // Throttle lift-off & exhaust burble pops
        26, 34, 36, 18, 44, 14
    )

    internal val sportsCarFallbackAmplitudes = intArrayOf(
        0, 145, 0, 175, 0, 205,
        0, 255, 0,
        215, 0, 230, 0, 242, 0, 252, 0, 255, 0, 255, 0, 240,
        0, 165, 0, 115, 0, 75
    )

    fun performAlignmentTick(context: Context, profile: HapticProfile) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            val effective = getEffectiveProfile(context, profile)

            if (effective == HapticProfile.LRA_PRECISION &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_THUD
                )
            ) {
                vibrator.vibrate(
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1.0f, 0)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 0)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 10)
                        .compose()
                )
            } else if (effective == HapticProfile.LRA_PRECISION &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                )
            ) {
                vibrator.vibrate(
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1.0f, 0)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 0)
                        .compose()
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 45, 20, 50)
                val amplitudes = intArrayOf(0, 255, 0, 255)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(50)
            }
        } catch (_: Throwable) {}
    }

    fun performClickTick(context: Context, profile: HapticProfile) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            val effective = getEffectiveProfile(context, profile)

            if (effective == HapticProfile.LRA_PRECISION &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) {
                vibrator.vibrate(
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 0)
                        .compose()
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(20, 200))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(20)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Single crisp tactile click for Floor Level buttons without any secondary woop or rise.
     */
    fun performFloorButtonClick(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) {
                val comp = VibrationEffect.startComposition()
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f, 0)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(18, 200))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(18)
            }
        } catch (_: Throwable) {}
    }

    /**
     * AirTag / Find Hub style precision proximity heartbeat pulse.
     * Intensity scales from 0.25f (moderate signal) to 1.0f (right next to the device).
     */
    fun performProximityPulse(context: Context, intensity: Float, isImmediate: Boolean = false) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            val clamped = intensity.coerceIn(0.25f, 1.0f)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK
                )
            ) {
                val comp = VibrationEffect.startComposition()
                if (isImmediate) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 0)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.95f, 55)
                } else if (clamped >= 0.72f) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, clamped, 0)
                } else {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, clamped, 0)
                }
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK
                )
            ) {
                val comp = VibrationEffect.startComposition()
                if (isImmediate) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 0)
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.95f, 55)
                } else if (clamped >= 0.72f) {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, clamped, 0)
                } else {
                    comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, clamped, 0)
                }
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = (clamped * 255f).toInt().coerceIn(55, 255)
                if (isImmediate) {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0, 22, 48, 26),
                            intArrayOf(0, amp, 0, amp),
                            -1
                        )
                    )
                } else {
                    val dur = (14 + clamped * 16f).toLong()
                    vibrator.vibrate(VibrationEffect.createOneShot(dur, amp))
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (isImmediate) 28 else 16)
            }
        } catch (_: Throwable) {}
    }

    fun performConfirmationHaptic(context: Context, profile: HapticProfile) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            val effective = getEffectiveProfile(context, profile)

            if (effective == HapticProfile.LRA_PRECISION &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_SPIN,
                    VibrationEffect.Composition.PRIMITIVE_THUD
                )
            ) {
                vibrator.vibrate(
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1.0f, 0)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 10)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, 1.0f, 20)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 30)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 40)
                        .compose()
                )
            } else if (effective == HapticProfile.LRA_PRECISION &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                )
            ) {
                vibrator.vibrate(
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1.0f, 0)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 16)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 40)
                        .compose()
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 50, 30, 70, 30, 80)
                val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 50, 30, 70, 30, 80), -1)
            }
        } catch (_: Throwable) {}
    }

    fun cancelVibration(context: Context) {
        try {
            getVibrator(context)?.cancel()
        } catch (_: Throwable) {}
    }

    /**
     * Car Headlight Flash Haptic:
     * Exclusively matches the double flashing of the headlights (Flash 1 at ~300ms, Flash 2 at ~750ms).
     * Two crisp, tactile light-switch clicks synchronized with the visual light bursts.
     */
    fun performCarEngineStartHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
                )
            ) {
                val comp = VibrationEffect.startComposition()
                // Flash 1 (starts at 150ms, peaks at 300ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.70f, 150)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f, 0)
                // Flash 2 (starts at 600ms, peaks at 750ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.75f, 300)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 0)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(
                    150, 32, // Flash 1 (light burst)
                    270, 32  // Flash 2 (light burst)
                )
                val amplitudes = intArrayOf(
                    0,   210,
                    0,   225
                )
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(150, 30, 270, 30), -1)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Enhanced LRA Waypoint Path Haptic (2.0s Organic Sequence):
     * Smooth, delicate gliding feedback matching the waypoint steering left (apex tick),
     * sweeping right (apex tick), moving to center, and a final bouncy tactile tick
     * when it points up and settles with its subtle spring oscillation.
     */
    fun performWaypointPathHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK
                )
            ) {
                val comp = VibrationEffect.startComposition()
                // 500ms: Left apex glide hit
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.70f, 500)
                // 1100ms: Right apex arch hit
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.75f, 600)
                // 1600ms - 1700ms: Reaches center pointing up and does its spring bounce;
                // tactile bouncy tick matching the upward snap & bounce
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 550)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(
                    500, 20,  // ~500ms left apex tick
                    580, 20,  // ~1100ms right apex tick
                    530, 16   // ~1650ms bouncy tactile tick matching upward center bounce
                )
                val amplitudes = intArrayOf(
                    0,   180,
                    0,   190,
                    0,   160
                )
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(500, 20, 580, 20, 530, 16), -1)
            }
        } catch (_: Throwable) {}
    }

    /**
     * History Clock Icon Haptic:
     * Tactile ticks triggered every 2 hours that the small arm (hour hand) crosses
     * while completing its 12-hour (360°) rotation (at hours 2, 4, 6, 8, 10, and 12),
     * followed by one final tactile tick when the icon returns to its original position (~2000ms).
     * Uses the exact same delicate tactile tick style (PRIMITIVE_TICK) as the waypoint icon.
     */
    fun performHistorySpinHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_TICK
                )
            ) {
                val comp = VibrationEffect.startComposition()
                // 6 distinct tactile ticks every 2 hours as crossed by the small hour hand:
                // Hour 2 (~455ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 455)
                // Hour 4 (~666ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 195)
                // Hour 6 (~850ms, peak velocity)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.70f, 168)
                // Hour 8 (~1034ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.70f, 168)
                // Hour 10 (~1245ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 195)
                // Hour 12 (~1700ms, full 12-hour rotation complete)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 439)
                // Return to original position (~2000ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.65f, 284)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(
                    455, 18,
                    195, 18,
                    168, 20,
                    168, 20,
                    195, 18,
                    439, 18,
                    284, 18
                )
                val amplitudes = intArrayOf(
                    0,   170,
                    0,   170,
                    0,   185,
                    0,   185,
                    0,   170,
                    0,   170,
                    0,   170
                )
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                val timings = longArrayOf(
                    455, 18,
                    195, 18,
                    168, 20,
                    168, 20,
                    195, 18,
                    439, 18,
                    284, 18
                )
                vibrator.vibrate(timings, -1)
            }
        } catch (_: Throwable) {}
    }

    /**
     * LRA Mechanical Gear Deceleration Haptic (2.0s Sequence):
     * Exclusively ultra-strong tactile clicks as each tooth hits while rotating and decelerating.
     * With 6 gear teeth rotating through 360°, exactly 6 teeth pass through the contact point,
     * producing 6 distinct ultra-strong tactile clicks with increasing intervals matching the deceleration.
     */
    fun performGearMechanicalClickHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                )
            ) {
                val comp = VibrationEffect.startComposition()
                // Exactly 6 mechanical tooth clicks + 1 final settling tick synchronized to the gear rotation:
                // 1. Initial mechanical pickup as inertia turns the gear to ~50°
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 365)
                // 2. Rapid accelerating tooth engagement leading into peak rotational speed (149ms interval)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 149)
                // 3. Peak angular velocity tooth click at ~195° (157ms interval)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 157)
                // 4. Deceleration tooth click as visual rotation noticeably slows at ~265° (199ms interval)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 199)
                // 5. Progressively slowed down tooth engagement at ~325° (288ms interval)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f, 288)
                // 6. Soft slowed-down tooth contact as the gear reaches ~358° (480ms interval)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f, 480)
                // 7. Final settling tick as the gear smoothly clicks into place returning to its starting position at 360° / 2000ms
                val finalPrimitive = if (vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)) {
                    VibrationEffect.Composition.PRIMITIVE_TICK
                } else {
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                comp.addPrimitive(finalPrimitive, 0.85f, 330)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Waveform of mechanical clicks ending with a final tick as the gear settles into start position
                // 26ms duration ensures standard ERM motors have sufficient spin-up time to register each distinct click
                val timings = longArrayOf(
                    365, 26,
                    131, 26,
                    139, 26,
                    181, 26,
                    270, 26,
                    462, 28,
                    328, 16
                )
                val amplitudes = intArrayOf(
                    0,   220,
                    0,   245,
                    0,   255,
                    0,   245,
                    0,   225,
                    0,   200,
                    0,   180
                )
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(365, 26, 131, 26, 139, 26, 181, 26, 270, 26, 462, 28, 328, 16), -1)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Mechanical Quarter-Turn Haptic (for History Search button 1/4 rotation & expand/retract):
     * Exactly three tactile clicks timed in an organic sequence matching takeoff, mid-turn, and lock-in.
     */
    fun performSearchQuarterTurnHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                )
            ) {
                val comp = VibrationEffect.startComposition()
                // Three clicks all together, organically timed across the slower 800ms rotation:
                // 1. Initial takeoff click as the squircle begins rotating (~60ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.80f, 60)
                // 2. Mid-turn apex click as it sweeps through the 45° mark (~320ms interval = 380ms)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 320)
                // 3. Final tactile tick/click as it locks into the 90° orientation (~360ms interval = 740ms)
                val finalPrimitive = if (vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)) {
                    VibrationEffect.Composition.PRIMITIVE_TICK
                } else {
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                comp.addPrimitive(finalPrimitive, 1.0f, 360)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(
                    60, 18,
                    320, 22,
                    360, 20
                )
                val amplitudes = intArrayOf(
                    0, 200,
                    0, 245,
                    0, 230
                )
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(60, 18, 320, 22, 360, 20), -1)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Strong haptic feedback released every 0.5s as timer circle is held down to reset
     */
    fun performHoldStepTick(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) {
                val comp = VibrationEffect.startComposition()
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(45)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Strong confirmation haptic burst when 3.0s hold completes and resets timer to 0
     */
    fun performResetConfirmation(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 70, 50, 140), -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(200)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Waypoint Degree Click:
     * Subtle, crisp tactile click (moderated strength) triggered for every 2 degrees met by the internal compass.
     */
    fun performWaypointDegreeClick(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) {
                val comp = VibrationEffect.startComposition()
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.5f)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(12, 140))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(10)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Waypoint Straight Ahead Haptic:
     * Just a single primitive click at maximum possible strength (1.0f scale / 255 max amplitude).
     */
    fun performWaypointStraightAheadHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) {
                // Just a single primitive click as strong as possible
                val comp = VibrationEffect.startComposition()
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(20, 255))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(20)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Mechanical tactile click triggered for every digit change while the user sets the timer.
     * Matches the exact mechanical click primitive from the Settings gear icon animation.
     */
    fun performTimerDigitChangeHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) {
                // Exact mechanical tooth click primitive used in gear animation on LRA engines
                val comp = VibrationEffect.startComposition()
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 0)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Available for all devices (including standard ERM motors):
                // 26ms pulse at 255 amplitude provides an instant, crisp mechanical click without rattling
                vibrator.vibrate(VibrationEffect.createOneShot(26, 255))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(26)
            }
        } catch (_: Throwable) {
            try {
                @Suppress("DEPRECATION")
                getVibrator(context)?.vibrate(26)
            } catch (_: Throwable) {}
        }
    }

    /**
     * Sports Car Engine Sound-to-Vibration Haptic (~720ms):
     * Translates the acoustic envelope of a sports car ignition & sharp throttle rev into tactile
     * vibration: 3 starter compression strokes -> deep combustion ignition bark -> accelerating
     * high-RPM cylinder firing-order sweep -> exhaust overrun crackle-pop settle.
     */
    fun performSportsCarEngineHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                    VibrationEffect.Composition.PRIMITIVE_THUD,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_SPIN,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
                )
            ) {
                val comp = VibrationEffect.startComposition()
                // Phase 1: Rapid starter motor compression cranks (chug-chug-chug)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.72f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.85f, 44)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.92f, 40)
                // Phase 2: Combustion catch & sports exhaust bark (VROOM!)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 1.0f, 18)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 0)
                // Phase 3: Accelerating high-RPM firing order sweep (shrinking intervals, rising intensity)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, 0.90f, 12)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.78f, 26)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.88f, 20)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.96f, 15)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 12)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, 1.0f, 10)
                // Phase 4: Throttle lift-off drop & twin exhaust burble crackles (pop-pop)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.82f, 16)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.62f, 38)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.42f, 46)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // High-resolution amplitude-modulated waveform matching the exact acoustic profile
                vibrator.vibrate(
                    VibrationEffect.createWaveform(sportsCarFallbackTimings, sportsCarFallbackAmplitudes, -1)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(
                    longArrayOf(0, 26, 32, 28, 26, 65, 16, 24, 16, 20, 12, 42, 32, 18),
                    -1
                )
            }
        } catch (_: Throwable) {}
    }

    /**
     * Motorcycle Sport-Twin Throttle Twist Haptic (~540ms):
     * Snappy, tighter high-revving twin-cylinder pulse with crisp wrist-twist throttle blip
     * and tight exhaust snap.
     */
    fun performMotorcycleEngineHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_TICK,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
                )
            ) {
                val comp = VibrationEffect.startComposition()
                // Crisp gear/throttle engagement snap
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f, 0)
                // Fast agile rev-up (braaap!)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.98f, 22)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.88f, 14)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.96f, 12)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 10)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 1.0f, 10)
                // Crisp exhaust drop & decel pop
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.78f, 18)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.52f, 34)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0, 20, 22, 42, 12, 18, 11, 16, 10, 28, 22, 16)
                val amplitudes = intArrayOf(0, 215, 0, 250, 0, 235, 0, 255, 0, 220, 0, 125)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 22, 22, 42, 14, 20, 12, 30, 24, 16), -1)
            }
        } catch (_: Throwable) {}
    }

    /**
     * Strong tactile lock-in confirmation haptic for confirming Vehicle Type selection.
     */
    fun performVehicleConfirmHaptic(context: Context) {
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            cancelVibration(context)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    VibrationEffect.Composition.PRIMITIVE_THUD
                )
            ) {
                val comp = VibrationEffect.startComposition()
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.85f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 16)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.92f, 36)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                )
            ) {
                val comp = VibrationEffect.startComposition()
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.85f, 0)
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 16)
                vibrator.vibrate(comp.compose())
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 28, 32, 44),
                        intArrayOf(0, 230, 0, 255),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 28, 32, 44), -1)
            }
        } catch (_: Throwable) {}
    }
}
