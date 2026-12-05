package com.example.ime

import kotlin.math.roundToInt

/**
 * Rolling live Words-Per-Minute (WPM) tracker with smooth idle decay
 * used to scale RGB animation speed and display a live WPM badge.
 */
class WpmTracker(
    private val windowMs: Long = 6_000L,
    private val idleDecayStartMs: Long = 1_600L,
    private val idleDecaySpanMs: Long = 3_400L,
) {
    private val timestamps = ArrayDeque<Long>()
    private var smoothedWpm: Float = 0f
    private var lastKeystrokeMs: Long = 0L

    fun recordKeystroke(nowMs: Long): Int {
        lastKeystrokeMs = nowMs
        timestamps.addLast(nowMs)
        pruneOld(nowMs)

        val instantWpm = computeWindowWpm(nowMs)
        smoothedWpm = if (smoothedWpm <= 1f) {
            instantWpm
        } else {
            smoothedWpm * 0.65f + instantWpm * 0.35f
        }
        return smoothedWpm.roundToInt().coerceAtLeast(0)
    }

    fun currentWpm(nowMs: Long): Int {
        if (lastKeystrokeMs == 0L) return 0
        pruneOld(nowMs)

        val elapsedSinceLast = (nowMs - lastKeystrokeMs).coerceAtLeast(0L)
        if (elapsedSinceLast <= idleDecayStartMs) {
            val instantWpm = computeWindowWpm(nowMs)
            if (instantWpm < smoothedWpm) {
                smoothedWpm = smoothedWpm * 0.92f + instantWpm * 0.08f
            }
            return smoothedWpm.roundToInt().coerceAtLeast(0)
        }

        val decayProgress = ((elapsedSinceLast - idleDecayStartMs).toFloat() / idleDecaySpanMs.toFloat())
            .coerceIn(0f, 1f)
        val decayed = smoothedWpm * (1f - decayProgress)
        if (decayProgress >= 1f) {
            smoothedWpm = 0f
            timestamps.clear()
            return 0
        }
        return decayed.roundToInt().coerceAtLeast(0)
    }

    fun speedMultiplier(nowMs: Long, enabled: Boolean, reactivityScale: Float): Float {
        if (!enabled) return 1f
        val wpm = currentWpm(nowMs)
        val boost = (wpm / 75f).coerceIn(0f, 1.6f) * reactivityScale.coerceIn(0.5f, 2.0f)
        return 1f + boost
    }

    fun reset() {
        timestamps.clear()
        smoothedWpm = 0f
        lastKeystrokeMs = 0L
    }

    private fun pruneOld(nowMs: Long) {
        val cutoff = nowMs - windowMs
        while (timestamps.isNotEmpty() && timestamps.first() < cutoff) {
            timestamps.removeFirst()
        }
    }

    private fun computeWindowWpm(nowMs: Long): Float {
        if (timestamps.size <= 1) return if (timestamps.isEmpty()) 0f else 18f
        val spanMs = (nowMs - timestamps.first()).coerceIn(900L, windowMs)
        val minutes = spanMs / 60_000f
        // Standard 5 keystrokes = 1 word
        return ((timestamps.size / 5f) / minutes).coerceIn(0f, 180f)
    }
}
