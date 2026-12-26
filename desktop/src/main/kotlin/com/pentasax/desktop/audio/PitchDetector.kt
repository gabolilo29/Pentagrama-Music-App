package com.pentasax.desktop.audio

import kotlin.math.sqrt

data class PitchResult(
    val frequencyHz: Double,
    val confidence: Double,
    val rms: Double
)

/**
 * YIN autocorrelation pitch detector with parabolic interpolation for wind instruments.
 * Identical algorithm to the Android Penta Sax tuner engine.
 */
object PitchDetector {

    fun computeRms(samples: FloatArray, count: Int = samples.size): Double {
        if (count <= 0) return 0.0
        var sum = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sum += s * s
        }
        return sqrt(sum / count)
    }

    fun detectPitch(
        buffer: FloatArray,
        sampleRate: Int,
        minFreqHz: Double = 55.0,
        maxFreqHz: Double = 1400.0,
        threshold: Double = 0.14
    ): PitchResult? {
        val rms = computeRms(buffer)
        if (rms < 0.012) return null

        val halfSize = buffer.size / 2
        if (halfSize < 128) return null

        val minTau = (sampleRate / maxFreqHz).toInt().coerceAtLeast(2)
        val maxTau = (sampleRate / minFreqHz).toInt().coerceAtMost(halfSize - 2)
        if (minTau >= maxTau) return null

        val diff = DoubleArray(maxTau + 1)
        val cmnd = DoubleArray(maxTau + 1)
        cmnd[0] = 1.0

        for (tau in 1..maxTau) {
            var sum = 0.0
            for (i in 0 until halfSize) {
                val delta = (buffer[i] - buffer[i + tau]).toDouble()
                sum += delta * delta
            }
            diff[tau] = sum
        }

        var runningSum = 0.0
        for (tau in 1..maxTau) {
            runningSum += diff[tau]
            cmnd[tau] = if (runningSum > 0.0) diff[tau] * tau / runningSum else 1.0
        }

        var tauEstimate = -1
        for (tau in minTau..maxTau) {
            if (cmnd[tau] < threshold) {
                var current = tau
                while (current + 1 <= maxTau && cmnd[current + 1] < cmnd[current]) {
                    current++
                }
                tauEstimate = current
                break
            }
        }

        if (tauEstimate == -1) {
            var minVal = Double.MAX_VALUE
            var bestTau = -1
            for (tau in minTau..maxTau) {
                if (cmnd[tau] < minVal) {
                    minVal = cmnd[tau]
                    bestTau = tau
                }
            }
            if (bestTau != -1 && minVal < 0.35) {
                tauEstimate = bestTau
            } else {
                return null
            }
        }

        val betterTau = parabolicInterpolation(cmnd, tauEstimate)
        if (betterTau <= 0.0) return null

        val freqHz = sampleRate / betterTau
        if (freqHz !in minFreqHz..maxFreqHz) return null

        val confidence = (1.0 - cmnd[tauEstimate]).coerceIn(0.0, 1.0)
        return PitchResult(frequencyHz = freqHz, confidence = confidence, rms = rms)
    }

    private fun parabolicInterpolation(array: DoubleArray, tau: Int): Double {
        if (tau <= 0 || tau >= array.lastIndex) return tau.toDouble()
        val x0 = array[tau - 1]
        val x1 = array[tau]
        val x2 = array[tau + 1]
        val denom = x0 - 2.0 * x1 + x2
        if (kotlin.math.abs(denom) < 1e-12) return tau.toDouble()
        val shift = 0.5 * (x0 - x2) / denom
        return tau + shift.coerceIn(-1.0, 1.0)
    }
}
