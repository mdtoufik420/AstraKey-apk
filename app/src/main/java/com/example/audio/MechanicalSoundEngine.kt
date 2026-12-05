package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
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
    MODIFIER,
}

/**
 * Low-latency mechanical switch sound engine backed by [SoundPool].
 * Synthesizes crisp tactile/clicky PCM switch transients on initialization so
 * keystrokes trigger with minimal audio latency and zero external asset dependencies.
 */
class MechanicalSoundEngine(context: Context) {

    private val soundPool: SoundPool
    private var alphaSoundId: Int = 0
    private var spaceSoundId: Int = 0
    private var modSoundId: Int = 0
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
        alphaSoundId = loadSynthClip(cacheDir, "switch_alpha.wav", durationMs = 24, clickFreq = 2650.0, thockFreq = 290.0)
        spaceSoundId = loadSynthClip(cacheDir, "switch_space.wav", durationMs = 34, clickFreq = 1850.0, thockFreq = 165.0)
        modSoundId = loadSynthClip(cacheDir, "switch_mod.wav", durationMs = 22, clickFreq = 2200.0, thockFreq = 225.0)
    }

    fun playKeyClick(kind: KeySoundKind, volume: Float) {
        if (released.get() || volume <= 0.01f) return
        val soundId = when (kind) {
            KeySoundKind.ALPHA -> alphaSoundId
            KeySoundKind.SPACE -> spaceSoundId
            KeySoundKind.MODIFIER -> modSoundId
        }
        if (soundId <= 0) return
        val clampedVol = volume.coerceIn(0f, 1f)
        val pitchJitter = 0.96f + Random.nextFloat() * 0.08f
        soundPool.play(soundId, clampedVol, clampedVol, 1, 0, pitchJitter)
    }

    fun release() {
        if (released.compareAndSet(false, true)) {
            soundPool.release()
        }
    }

    private fun loadSynthClip(
        cacheDir: File,
        fileName: String,
        durationMs: Int,
        clickFreq: Double,
        thockFreq: Double,
    ): Int {
        return try {
            val wavFile = File(cacheDir, fileName)
            if (!wavFile.exists() || wavFile.length() < 100L) {
                val pcmBytes = synthesizeMechanicalClickWav(durationMs, clickFreq, thockFreq)
                FileOutputStream(wavFile).use { it.write(pcmBytes) }
            }
            soundPool.load(wavFile.absolutePath, 1)
        } catch (_: Throwable) {
            0
        }
    }

    private fun synthesizeMechanicalClickWav(
        durationMs: Int,
        clickFreq: Double,
        thockFreq: Double,
    ): ByteArray {
        val sampleRate = 44100
        val sampleCount = (sampleRate * durationMs) / 1000
        val pcmDataSize = sampleCount * 2
        val out = ByteArrayOutputStream(44 + pcmDataSize)

        // Standard 44-byte RIFF/WAVE PCM mono 16-bit header
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, 36 + pcmDataSize)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, 16)
        writeShortLE(out, 1) // PCM
        writeShortLE(out, 1) // Mono
        writeIntLE(out, sampleRate)
        writeIntLE(out, sampleRate * 2)
        writeShortLE(out, 2)
        writeShortLE(out, 16)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, pcmDataSize)

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            // Sharp tactile click transient + bottom-out housing thock
            val clickEnv = exp(-t * 360.0)
            val thockEnv = exp(-t * 145.0)
            val clickWave = sin(2.0 * PI * clickFreq * t) * 0.58 * clickEnv
            val harmonicWave = sin(2.0 * PI * (clickFreq * 1.48) * t) * 0.25 * clickEnv
            val thockWave = sin(2.0 * PI * thockFreq * t) * 0.72 * thockEnv
            val sample = ((clickWave + harmonicWave + thockWave).coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt()
            writeShortLE(out, sample)
        }
        return out.toByteArray()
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
