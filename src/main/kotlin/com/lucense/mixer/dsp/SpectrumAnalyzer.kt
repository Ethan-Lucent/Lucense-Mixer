package com.lucense.mixer.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 2048-point Hann-windowed radix-2 FFT spectrum analyzer outputting
 * 48 smoothed logarithmic bands (20 Hz .. 20 kHz) normalized to 0..1.
 */
class SpectrumAnalyzer(
    private val sampleRate: Int = 44_100,
    val bands: Int = 48
) {
    private val fftSize = 2048
    private val window = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }
    private val ring = FloatArray(fftSize)
    private var ringIdx = 0
    private val re = FloatArray(fftSize)
    private val im = FloatArray(fftSize)
    private val smoothed = FloatArray(bands)

    private val bandEdges: IntArray = IntArray(bands + 1) { b ->
        val fMin = 24.0
        val fMax = (sampleRate * 0.48).coerceAtMost(20_000.0)
        val freq = fMin * (fMax / fMin).pow(b.toDouble() / bands)
        ((freq * fftSize) / sampleRate).toInt().coerceIn(1, fftSize / 2 - 1)
    }

    fun reset() {
        ring.fill(0f)
        ringIdx = 0
        smoothed.fill(0f)
    }

    fun push(left: FloatArray, right: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            ring[ringIdx] = 0.5f * (left[i] + right[i])
            if (++ringIdx >= fftSize) ringIdx = 0
        }
    }

    fun snapshot(): FloatArray {
        for (i in 0 until fftSize) {
            val idx = (ringIdx + i) % fftSize
            re[i] = ring[idx] * window[i]
            im[i] = 0f
        }
        fft(re, im)

        val out = FloatArray(bands)
        val norm = 2.0 / fftSize
        for (b in 0 until bands) {
            val lo = bandEdges[b]
            val hi = maxOf(lo + 1, bandEdges[b + 1])
            var maxMag = 0.0
            for (k in lo until hi) {
                val m = sqrt(re[k].toDouble() * re[k] + im[k].toDouble() * im[k]) * norm
                if (m > maxMag) maxMag = m
            }
            val db = if (maxMag > 1e-6) 20.0 * log10(maxMag) else -90.0
            // Slight tilt compensation so highs look musically balanced
            val tilt = (b.toDouble() / bands) * 8.0
            val v = ((db + tilt + 68.0) / 62.0).toFloat().coerceIn(0f, 1f)
            val prev = smoothed[b]
            smoothed[b] = if (v > prev) prev * 0.35f + v * 0.65f else prev * 0.80f + v * 0.20f
            out[b] = smoothed[b]
        }
        return out
    }

    private fun fft(real: FloatArray, imag: FloatArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenR = cos(ang).toFloat()
            val wLenI = sin(ang).toFloat()
            val half = len shr 1
            var i = 0
            while (i < n) {
                var wR = 1f
                var wI = 0f
                for (k in 0 until half) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + half] * wR - imag[i + k + half] * wI
                    val vI = real[i + k + half] * wI + imag[i + k + half] * wR
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + half] = uR - vR
                    imag[i + k + half] = uI - vI
                    val nextR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextR
                }
                i += len
            }
            len = len shl 1
        }
    }
}
