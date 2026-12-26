package com.example.audio

import kotlin.math.abs
import kotlin.math.sqrt

data class PitchResult(
    val frequencyHz: Double,
    val confidence: Double,
    val rms: Double
)

/**
 * High-precision YIN fundamental frequency estimator tuned for brass & woodwind registers
 * (roughly 52 Hz low tuba/bass trombone through 1400 Hz soprano sax/trumpet high register).
 */
class PitchDetector(private val sampleRate: Int = 44100) {
    private val minFreqHz = 52.0
    private val maxFreqHz = 1400.0
    private val yinThreshold = 0.14
    private val rmsNoiseGate = 0.009

    fun detect(samples: ShortArray, count: Int): PitchResult? {
        if (count < 1024) return null

        // Convert to normalized floats and compute RMS energy
        var sumSq = 0.0
        for (i in 0 until count) {
            val v = samples[i] / 32768.0
            sumSq += v * v
        }
        val rms = sqrt(sumSq / count)
        if (rms < rmsNoiseGate) return null

        val halfSize = (count / 2).coerceAtMost(2048)
        val minTau = (sampleRate / maxFreqHz).toInt().coerceAtLeast(16)
        val maxTau = (sampleRate / minFreqHz).toInt().coerceAtMost(halfSize - 2)
        if (maxTau <= minTau + 4) return null

        val diff = DoubleArray(maxTau + 2)
        // Step 1: Difference function
        for (tau in minTau..maxTau + 1) {
            var sum = 0.0
            var i = 0
            // Stride of 1 for low latency & high accuracy on brass harmonics
            val limit = halfSize
            while (i < limit) {
                val delta = (samples[i] - samples[i + tau]) / 32768.0
                sum += delta * delta
                i++
            }
            diff[tau] = sum
        }

        // Step 2: Cumulative mean normalized difference (CMND)
        val cmnd = DoubleArray(maxTau + 2)
        cmnd[0] = 1.0
        var runningSum = 0.0
        for (tau in 1..maxTau + 1) {
            runningSum += diff[tau]
            cmnd[tau] = if (runningSum > 0.0) diff[tau] * tau / runningSum else 1.0
        }

        // Step 3: Absolute threshold dip search
        var bestTau = -1
        var tau = minTau
        while (tau <= maxTau) {
            if (cmnd[tau] < yinThreshold) {
                while (tau + 1 <= maxTau && cmnd[tau + 1] < cmnd[tau]) {
                    tau++
                }
                bestTau = tau
                break
            }
            tau++
        }

        // Fallback: global minimum if no dip strictly below threshold
        if (bestTau == -1) {
            var minVal = Double.MAX_VALUE
            var minIdx = -1
            for (t in minTau..maxTau) {
                if (cmnd[t] < minVal) {
                    minVal = cmnd[t]
                    minIdx = t
                }
            }
            if (minIdx == -1 || minVal > 0.36) return null
            bestTau = minIdx
        }

        // Step 4: Parabolic interpolation for sub-sample frequency precision (< 0.5 cents!)
        val refinedTau = if (bestTau in (minTau + 1) until maxTau) {
            val s0 = cmnd[bestTau - 1]
            val s1 = cmnd[bestTau]
            val s2 = cmnd[bestTau + 1]
            val denom = 2.0 * (2.0 * s1 - s2 - s0)
            if (abs(denom) > 1e-9) {
                val shift = (s2 - s0) / denom
                bestTau + shift.coerceIn(-1.0, 1.0)
            } else {
                bestTau.toDouble()
            }
        } else {
            bestTau.toDouble()
        }

        val frequency = sampleRate / refinedTau
        if (frequency < minFreqHz || frequency > maxFreqHz) return null

        val confidence = (1.0 - cmnd[bestTau]).coerceIn(0.0, 1.0)
        return PitchResult(frequencyHz = frequency, confidence = confidence, rms = rms)
    }
}
