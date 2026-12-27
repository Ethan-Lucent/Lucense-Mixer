package com.lucense.mixer.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * ITU-R BS.1770-4 K-weighted loudness meter:
 * - Momentary (400 ms sliding window)
 * - Short-Term (3 s sliding window)
 * - Integrated gated LUFS (-70 LUFS absolute gate, -10 LU relative gate)
 * - True Peak (dBTP) using 4x Catmull-Rom cubic inter-sample interpolation.
 */
class LoudnessMeter(private val sampleRate: Int = 44_100) {
    private val stage1 = BiquadFilter() // K-weighting high-shelf (+4 dB @ ~1681 Hz)
    private val stage2 = BiquadFilter() // K-weighting RLB high-pass (~38 Hz)

    // 100 ms energy blocks (75% overlap for 400 ms momentary and 3 s short-term)
    private val blockSize = (sampleRate * 0.1).toInt().coerceAtLeast(64)
    private var blockAccum = 0.0
    private var blockCount = 0

    private val momentaryRing = DoubleArray(4)  // 4 x 100 ms = 400 ms
    private var momIdx = 0
    private var momFilled = 0

    private val shortTermRing = DoubleArray(30) // 30 x 100 ms = 3.0 s
    private var stIdx = 0
    private var stFilled = 0

    private val gatedBlocks = ArrayList<Double>(2048)

    // History for 4x cubic True Peak estimation
    private val histL = FloatArray(4)
    private val histR = FloatArray(4)

    @Volatile
    var momentaryLufs: Float = -70f
        private set

    @Volatile
    var shortTermLufs: Float = -70f
        private set

    @Volatile
    var integratedLufs: Float = -70f
        private set

    @Volatile
    var maxTruePeakDbtp: Float = -96f
        private set

    @Volatile
    var recentTruePeakDbtp: Float = -96f
        private set

    init {
        configureKWeighting(sampleRate.toDouble())
    }

    private fun configureKWeighting(fs: Double) {
        // Stage 1: pre-filter high shelf (bilinear transform per ITU-R BS.1770-4 Annex 1)
        val f0 = 1681.974450955533
        val g = 3.999843853973347
        val q = 0.7071752369554196
        val k = tan(PI * f0 / fs)
        val vh = 10.0.pow(g / 20.0)
        val vb = vh.pow(0.4996667741545416)
        val a0 = 1.0 + k / q + k * k
        stage1.setRaw(
            b0 = (vh + vb * k / q + k * k) / a0,
            b1 = 2.0 * (k * k - vh) / a0,
            b2 = (vh - vb * k / q + k * k) / a0,
            a1 = 2.0 * (k * k - 1.0) / a0,
            a2 = (1.0 - k / q + k * k) / a0
        )

        // Stage 2: RLB high-pass
        val f0h = 38.13547087602444
        val qh = 0.5003270373238773
        val kh = tan(PI * f0h / fs)
        val a0h = 1.0 + kh / qh + kh * kh
        stage2.setRaw(
            b0 = 1.0 / a0h,
            b1 = -2.0 / a0h,
            b2 = 1.0 / a0h,
            a1 = 2.0 * (kh * kh - 1.0) / a0h,
            a2 = (1.0 - kh / qh + kh * kh) / a0h
        )
    }

    fun reset() {
        stage1.reset()
        stage2.reset()
        blockAccum = 0.0
        blockCount = 0
        momentaryRing.fill(0.0); momIdx = 0; momFilled = 0
        shortTermRing.fill(0.0); stIdx = 0; stFilled = 0
        gatedBlocks.clear()
        histL.fill(0f); histR.fill(0f)
        momentaryLufs = -70f
        shortTermLufs = -70f
        integratedLufs = -70f
        maxTruePeakDbtp = -96f
        recentTruePeakDbtp = -96f
    }

    fun processBlock(left: FloatArray, right: FloatArray, frames: Int, trackIntegrated: Boolean = true) {
        var blockTp = 0f

        for (i in 0 until frames) {
            val l = left[i]
            val r = right[i]

            // 4x Catmull-Rom inter-sample True Peak estimation
            val tpL = updateTruePeak(histL, l)
            val tpR = updateTruePeak(histR, r)
            val tp = max(tpL, tpR)
            if (tp > blockTp) blockTp = tp

            // K-weighted energy
            val kl = stage2.processLeft(stage1.processLeft(l)).toDouble()
            val kr = stage2.processRight(stage1.processRight(r)).toDouble()
            blockAccum += kl * kl + kr * kr
            blockCount++

            if (blockCount >= blockSize) {
                val meanSq = blockAccum / blockCount
                blockAccum = 0.0
                blockCount = 0

                momentaryRing[momIdx] = meanSq
                momIdx = (momIdx + 1) % momentaryRing.size
                if (momFilled < momentaryRing.size) momFilled++
                var momSum = 0.0
                for (k in 0 until momFilled) momSum += momentaryRing[k]
                val momEnergy = momSum / momFilled.coerceAtLeast(1)
                momentaryLufs = energyToLufs(momEnergy)

                shortTermRing[stIdx] = meanSq
                stIdx = (stIdx + 1) % shortTermRing.size
                if (stFilled < shortTermRing.size) stFilled++
                var stSum = 0.0
                for (k in 0 until stFilled) stSum += shortTermRing[k]
                shortTermLufs = energyToLufs(stSum / stFilled.coerceAtLeast(1))

                if (trackIntegrated && momFilled == momentaryRing.size && momEnergy > 1e-10) {
                    if (gatedBlocks.size < 60_000) gatedBlocks.add(momEnergy)
                    if (gatedBlocks.size % 5 == 0 || gatedBlocks.size <= 10) {
                        integratedLufs = computeGatedIntegrated()
                    }
                }
            }
        }

        val tpDb = if (blockTp <= 1e-6f) -96f else (20.0 * log10(blockTp.toDouble())).toFloat()
        recentTruePeakDbtp = tpDb
        if (tpDb > maxTruePeakDbtp) maxTruePeakDbtp = tpDb
    }

    fun finalizeIntegrated(): Float {
        if (blockCount > 0 && gatedBlocks.isEmpty()) {
            val meanSq = blockAccum / blockCount
            if (meanSq > 1e-10) gatedBlocks.add(meanSq)
        }
        integratedLufs = computeGatedIntegrated()
        return integratedLufs
    }

    private fun computeGatedIntegrated(): Float {
        if (gatedBlocks.isEmpty()) return -70f
        val absThresh = 10.0.pow((-70.0 + 0.691) / 10.0)
        var sum1 = 0.0
        var cnt1 = 0
        for (e in gatedBlocks) {
            if (e >= absThresh) {
                sum1 += e
                cnt1++
            }
        }
        if (cnt1 == 0) return -70f
        val relLufs = -0.691 + 10.0 * log10(sum1 / cnt1) - 10.0
        val relThresh = 10.0.pow((relLufs + 0.691) / 10.0)
        var sum2 = 0.0
        var cnt2 = 0
        for (e in gatedBlocks) {
            if (e >= absThresh && e >= relThresh) {
                sum2 += e
                cnt2++
            }
        }
        return if (cnt2 == 0) -70f else energyToLufs(sum2 / cnt2)
    }

    private fun energyToLufs(energy: Double): Float {
        if (energy <= 1e-12) return -70f
        return (-0.691 + 10.0 * log10(energy)).toFloat().coerceIn(-70f, 6f)
    }

    private fun updateTruePeak(h: FloatArray, x: Float): Float {
        val y0 = h[0]; val y1 = h[1]; val y2 = h[2]; val y3 = x
        h[0] = y1; h[1] = y2; h[2] = y3
        var peak = max(abs(y1), abs(y2))
        // Sample at t = 0.25, 0.5, 0.75 between y1 and y2
        val a0 = -0.5f * y0 + 1.5f * y1 - 1.5f * y2 + 0.5f * y3
        val a1 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
        val a2 = -0.5f * y0 + 0.5f * y2
        val a3 = y1
        for (step in 1..3) {
            val t = step * 0.25f
            val v = abs(((a0 * t + a1) * t + a2) * t + a3)
            if (v > peak) peak = v
        }
        return peak
    }

    companion object {
        /** Computes integrated BS.1770-4 LUFS for a stereo buffer in a single call. */
        fun measureIntegrated(left: FloatArray, right: FloatArray, sampleRate: Int = 44_100): Pair<Float, Float> {
            val meter = LoudnessMeter(sampleRate)
            val total = minOf(left.size, right.size)
            val block = 4096
            val bL = FloatArray(block)
            val bR = FloatArray(block)
            var pos = 0
            while (pos < total) {
                val n = minOf(block, total - pos)
                System.arraycopy(left, pos, bL, 0, n)
                System.arraycopy(right, pos, bR, 0, n)
                meter.processBlock(bL, bR, n, trackIntegrated = true)
                pos += n
            }
            return meter.finalizeIntegrated() to meter.maxTruePeakDbtp
        }
    }
}
