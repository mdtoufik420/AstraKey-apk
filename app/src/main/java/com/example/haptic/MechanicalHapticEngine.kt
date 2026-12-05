package com.example.haptic

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.prefs.MechanicalSwitchProfile
import kotlin.math.roundToInt

data class HapticPulseSpec(
    val durationMs: Long,
    val amplitude: Int,
    val isDualPulse: Boolean = false,
)

/**
 * Custom mechanical haptic engine tailoring tactile waveforms to each switch profile
 * (MX Blue crisp snap, MX Brown tactile bump, MX Red soft linear thud, Typewriter heavy impulse)
 * with safe fallbacks for devices lacking hardware amplitude control.
 */
class MechanicalHapticEngine(context: Context) {

    private val vibrator: Vibrator? = resolveVibrator(context.applicationContext)

    fun triggerKeyHaptic(
        profile: MechanicalSwitchProfile,
        intensity: Float,
        isRepeat: Boolean = false,
        isStabilizer: Boolean = false,
    ) {
        if (intensity <= 0.01f) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val spec = computeHapticSpec(
            profile = profile,
            intensity = intensity,
            isRepeat = isRepeat,
            isStabilizer = isStabilizer,
        )
        if (spec.amplitude <= 0 || spec.durationMs <= 0L) return

        val effect = if (vib.hasAmplitudeControl()) {
            if (spec.isDualPulse && !isRepeat) {
                val secondAmp = (spec.amplitude * 0.65f).roundToInt().coerceIn(1, 255)
                VibrationEffect.createWaveform(
                    longArrayOf(0L, spec.durationMs, 8L, 6L),
                    intArrayOf(0, spec.amplitude, 0, secondAmp),
                    -1,
                )
            } else {
                VibrationEffect.createOneShot(spec.durationMs, spec.amplitude)
            }
        } else {
            if (spec.isDualPulse && !isRepeat) {
                VibrationEffect.createWaveform(
                    longArrayOf(0L, spec.durationMs, 8L, 6L),
                    -1,
                )
            } else {
                VibrationEffect.createOneShot(spec.durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            }
        }
        vib.vibrate(effect)
    }

    private fun resolveVibrator(appContext: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    companion object {
        fun computeHapticSpec(
            profile: MechanicalSwitchProfile,
            intensity: Float,
            isRepeat: Boolean = false,
            isStabilizer: Boolean = false,
        ): HapticPulseSpec {
            val clampedIntensity = intensity.coerceIn(0f, 1f)
            if (clampedIntensity <= 0.01f) {
                return HapticPulseSpec(durationMs = 0L, amplitude = 0, isDualPulse = false)
            }

            val baseDuration = profile.hapticDurationMs
            val durationMs = when {
                isRepeat -> (baseDuration * 0.65f).roundToInt().toLong().coerceAtLeast(5L)
                isStabilizer -> (baseDuration + 2L).coerceAtMost(24L)
                else -> baseDuration
            }

            val rawAmp = profile.hapticAmplitude * clampedIntensity * (if (isRepeat) 0.55f else 1f)
            val amplitude = rawAmp.roundToInt().coerceIn(1, 255)
            val isDualPulse = !isRepeat && (
                (profile == MechanicalSwitchProfile.MX_BLUE && isStabilizer) ||
                    (profile == MechanicalSwitchProfile.TYPEWRITER && isStabilizer)
                )

            return HapticPulseSpec(
                durationMs = durationMs,
                amplitude = amplitude,
                isDualPulse = isDualPulse,
            )
        }
    }
}
