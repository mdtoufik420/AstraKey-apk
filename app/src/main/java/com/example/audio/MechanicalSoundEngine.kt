package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.prefs.MechanicalSwitchProfile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class KeySoundKind {
    ALPHA,
    SPACE,
    ENTER,
    BACKSPACE,
    MODIFIER,
}

/**
 * Zero-latency procedural mechanical switch audio engine backed by [SoundPool].
 * Synthesizes 16-bit PCM WAV transients in memory/cache for 4 authentic switch profiles
 * (Cherry MX Blue, Cherry MX Brown, Cherry MX Red, Vintage Typewriter) with key-specific
 * stabilizer bass boost (0.72x pitch + deeper resonance) and subtle alpha pitch randomization.
 */
class MechanicalSoundEngine(context: Context) {

    private val soundPool: SoundPool
    private val alphaSoundIds = HashMap<MechanicalSwitchProfile, Int>(4)
    private val stabilizerSoundIds = HashMap<MechanicalSwitchProfile, Int>(4)
    private var typewriterBellSoundId: Int = 0
    private val released = AtomicBoolean(false)

    init {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(attributes)
            .build()

        val cacheDir = context.applicationContext.cacheDir
        MechanicalSwitchProfile.entries.forEach { profile ->
            alphaSoundIds[profile] = loadOrSynthesize(
                cacheDir = cacheDir,
                fileName = "astra_v3_${profile.id}_key.wav",
            ) {
                synthesizeSwitchProfileWav(profile = profile, isStabilizer = false)
            }
            stabilizerSoundIds[profile] = loadOrSynthesize(
                cacheDir = cacheDir,
                fileName = "astra_v3_${profile.id}_stab.wav",
            ) {
                synthesizeSwitchProfileWav(profile = profile, isStabilizer = true)
            }
        }
        typewriterBellSoundId = loadOrSynthesize(
            cacheDir = cacheDir,
            fileName = "astra_v3_typewriter_bell.wav",
        ) {
            synthesizeTypewriterBellWav()
        }
    }

    /**
     * Legacy helper kept compatible while defaulting to [MechanicalSwitchProfile.MX_BROWN].
     */
    fun playKeyClick(kind: KeySoundKind, volume: Float) {
        playKeyClick(
            profile = MechanicalSwitchProfile.MX_BROWN,
            kind = kind,
            volume = volume,
            enabled = true,
        )
    }

    fun playKeyClick(
        profile: MechanicalSwitchProfile,
        kind: KeySoundKind,
        volume: Float,
        enabled: Boolean = true,
    ) {
        if (released.get() || !enabled || volume <= 0.01f) return
        val clampedVol = volume.coerceIn(0f, 1f)
        val isStabilizer = kind == KeySoundKind.SPACE || kind == KeySoundKind.ENTER || kind == KeySoundKind.BACKSPACE

        val soundId = if (isStabilizer) {
            stabilizerSoundIds[profile] ?: 0
        } else {
            alphaSoundIds[profile] ?: 0
        }

        if (soundId > 0) {
            val pitch = when {
                isStabilizer -> STABILIZER_PITCH_SHIFT * (0.985f + Random.nextFloat() * 0.03f)
                kind == KeySoundKind.ALPHA -> 0.96f + Random.nextFloat() * 0.08f
                else -> 0.97f + Random.nextFloat() * 0.06f
            }
            soundPool.play(soundId, clampedVol, clampedVol, 1, 0, pitch)
        }

        if (profile == MechanicalSwitchProfile.TYPEWRITER && kind == KeySoundKind.ENTER && typewriterBellSoundId > 0) {
            val bellVol = (clampedVol * 0.85f).coerceIn(0f, 1f)
            soundPool.play(typewriterBellSoundId, bellVol, bellVol, 2, 0, 1.0f)
        }
    }

    fun release() {
        if (released.compareAndSet(false, true)) {
            soundPool.release()
        }
    }

    private inline fun loadOrSynthesize(
        cacheDir: File,
        fileName: String,
        generator: () -> ByteArray,
    ): Int {
        return try {
            val wavFile = File(cacheDir, fileName)
            if (!wavFile.exists() || wavFile.length() < 100L) {
                val pcmBytes = generator()
                FileOutputStream(wavFile).use { it.write(pcmBytes) }
            }
            soundPool.load(wavFile.absolutePath, 1)
        } catch (_: Throwable) {
            0
        }
    }

    companion object {
        const val SAMPLE_RATE = 44100
        const val STABILIZER_PITCH_SHIFT = 0.72f

        fun synthesizeSwitchProfileWav(
            profile: MechanicalSwitchProfile,
            isStabilizer: Boolean,
        ): ByteArray {
            val durationMs = when (profile) {
                MechanicalSwitchProfile.MX_BLUE -> if (isStabilizer) 38 else 28
                MechanicalSwitchProfile.MX_BROWN -> if (isStabilizer) 36 else 26
                MechanicalSwitchProfile.MX_RED -> if (isStabilizer) 34 else 24
                MechanicalSwitchProfile.TYPEWRITER -> if (isStabilizer) 44 else 34
            }
            val sampleCount = (SAMPLE_RATE * durationMs) / 1000
            val out = ByteArrayOutputStream(44 + sampleCount * 2)
            writeWavHeader(out, sampleCount)

            val rng = Random(profile.ordinal * 997 + if (isStabilizer) 31 else 7)
            val bassScale = if (isStabilizer) 1.38 else 1.0

            for (i in 0 until sampleCount) {
                val t = i.toDouble() / SAMPLE_RATE
                val noise = (rng.nextDouble() * 2.0 - 1.0)
                val rawSample = when (profile) {
                    MechanicalSwitchProfile.MX_BLUE -> {
                        // Crisp dual-click jacket transient (2.8 kHz - 4.2 kHz) + short housing bottom-out
                        val t2 = (t - 0.0038).coerceAtLeast(0.0)
                        val env1 = exp(-t * 480.0)
                        val env2 = if (t >= 0.0038) exp(-t2 * 420.0) else 0.0
                        val click1 = (sin(2.0 * PI * 3250.0 * t) * 0.50 + sin(2.0 * PI * 4150.0 * t) * 0.34) * env1
                        val click2 = (sin(2.0 * PI * 2850.0 * t2) * 0.44 + noise * 0.16) * env2
                        val thock = sin(2.0 * PI * (if (isStabilizer) 210.0 else 315.0) * t) * 0.42 * bassScale * exp(-t * 155.0)
                        click1 + click2 + thock
                    }
                    MechanicalSwitchProfile.MX_BROWN -> {
                        // Mid-frequency rounded tactile bump (1.4 kHz - 2.0 kHz) muted thock without high click
                        val bumpEnv = exp(-t * 235.0)
                        val thockEnv = exp(-t * 135.0)
                        val bump = (sin(2.0 * PI * 1450.0 * t) * 0.42 + sin(2.0 * PI * 1950.0 * t) * 0.24) * bumpEnv
                        val thock = (sin(2.0 * PI * (if (isStabilizer) 185.0 else 270.0) * t) * 0.65 * bassScale +
                            noise * 0.08 * exp(-t * 320.0)) * thockEnv
                        bump + thock
                    }
                    MechanicalSwitchProfile.MX_RED -> {
                        // Deep smooth low-frequency bottom-out thock (350 Hz - 750 Hz)
                        val thudEnv = exp(-t * 125.0)
                        val low = sin(2.0 * PI * (if (isStabilizer) 240.0 else 360.0) * t) * 0.68 * bassScale
                        val warmMid = sin(2.0 * PI * (if (isStabilizer) 480.0 else 720.0) * t) * 0.30
                        (low + warmMid) * thudEnv
                    }
                    MechanicalSwitchProfile.TYPEWRITER -> {
                        // Classic metallic striker clack (~2.2 kHz resonant metallic ping + mechanical strike)
                        val strikeEnv = exp(-t * 195.0)
                        val ringEnv = exp(-t * 95.0)
                        val ping = (sin(2.0 * PI * 2200.0 * t) * 0.48 + sin(2.0 * PI * 3180.0 * t) * 0.22) * ringEnv
                        val striker = (noise * 0.34 * exp(-t * 360.0)) +
                            sin(2.0 * PI * (if (isStabilizer) 260.0 else 390.0) * t) * 0.45 * bassScale * strikeEnv
                        ping + striker
                    }
                }
                val pcm = (rawSample.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt()
                writeShortLE(out, pcm)
            }
            return out.toByteArray()
        }

        fun synthesizeTypewriterBellWav(): ByteArray {
            val durationMs = 210
            val sampleCount = (SAMPLE_RATE * durationMs) / 1000
            val out = ByteArrayOutputStream(44 + sampleCount * 2)
            writeWavHeader(out, sampleCount)

            for (i in 0 until sampleCount) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = exp(-t * 18.5)
                val attack = (1.0 - exp(-t * 950.0))
                val bell = (
                    sin(2.0 * PI * 3400.0 * t) * 0.62 +
                        sin(2.0 * PI * 6800.0 * t) * 0.22 +
                        sin(2.0 * PI * 5110.0 * t) * 0.14
                    ) * env * attack
                val pcm = (bell.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt()
                writeShortLE(out, pcm)
            }
            return out.toByteArray()
        }

        private fun writeWavHeader(out: ByteArrayOutputStream, sampleCount: Int) {
            val pcmDataSize = sampleCount * 2
            out.write("RIFF".toByteArray(Charsets.US_ASCII))
            writeIntLE(out, 36 + pcmDataSize)
            out.write("WAVE".toByteArray(Charsets.US_ASCII))
            out.write("fmt ".toByteArray(Charsets.US_ASCII))
            writeIntLE(out, 16)
            writeShortLE(out, 1) // PCM
            writeShortLE(out, 1) // Mono
            writeIntLE(out, SAMPLE_RATE)
            writeIntLE(out, SAMPLE_RATE * 2)
            writeShortLE(out, 2)
            writeShortLE(out, 16)
            out.write("data".toByteArray(Charsets.US_ASCII))
            writeIntLE(out, pcmDataSize)
        }

        private fun writeIntLE(out: ByteArrayOutputStream, value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 24) and 0xFF)
        }

        private fun writeShortLE(out: ByteArrayOutputStream, value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
        }
    }
}
