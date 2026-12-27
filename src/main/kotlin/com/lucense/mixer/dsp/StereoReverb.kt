package com.lucense.mixer.dsp

import kotlin.math.abs

/**
 * Stereo Schroeder/Freeverb send-bus reverb (wet-only output).
 * Tuned for smooth vocal & instrument tails with zero metallic ringing.
 */
class StereoReverb(sampleRate: Int = 44_100) {
    private val scale = sampleRate / 44_100.0
    private val combLengthsL = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        .map { (it * scale).toInt().coerceAtLeast(32) }
    private val combLengthsR = intArrayOf(1116 + 23, 1188 + 23, 1277 + 23, 1356 + 23, 1422 + 23, 1491 + 23, 1557 + 23, 1617 + 23)
        .map { (it * scale).toInt().coerceAtLeast(32) }
    private val allpassLengthsL = intArrayOf(556, 441, 341, 225).map { (it * scale).toInt().coerceAtLeast(16) }
    private val allpassLengthsR = intArrayOf(556 + 23, 441 + 23, 341 + 23, 225 + 23).map { (it * scale).toInt().coerceAtLeast(16) }

    private val combsL = Array(8) { Comb(combLengthsL[it]) }
    private val combsR = Array(8) { Comb(combLengthsR[it]) }
    private val allpassesL = Array(4) { Allpass(allpassLengthsL[it]) }
    private val allpassesR = Array(4) { Allpass(allpassLengthsR[it]) }

    private class Comb(size: Int) {
        private val buf = FloatArray(size)
        private var idx = 0
        private var filterStore = 0f

        fun reset() {
            buf.fill(0f); idx = 0; filterStore = 0f
        }

        fun process(input: Float, feedback: Float, damp1: Float, damp2: Float): Float {
            val out = buf[idx]
            filterStore = out * damp2 + filterStore * damp1
            if (abs(filterStore) < 1e-20f) filterStore = 0f
            buf[idx] = input + filterStore * feedback
            if (++idx >= buf.size) idx = 0
            return out
        }
    }

    private class Allpass(size: Int) {
        private val buf = FloatArray(size)
        private var idx = 0

        fun reset() {
            buf.fill(0f); idx = 0
        }

        fun process(input: Float): Float {
            val bufOut = buf[idx]
            val out = -input + bufOut
            buf[idx] = input + bufOut * 0.5f
            if (++idx >= buf.size) idx = 0
            return out
        }
    }

    fun reset() {
        combsL.forEach { it.reset() }
        combsR.forEach { it.reset() }
        allpassesL.forEach { it.reset() }
        allpassesR.forEach { it.reset() }
    }

    fun processAndAdd(
        inL: FloatArray,
        inR: FloatArray,
        outL: FloatArray,
        outR: FloatArray,
        frames: Int,
        roomSize: Float = 0.72f,
        damping: Float = 0.45f,
        returnLevel: Float = 0.38f
    ) {
        val feedback = 0.70f + roomSize.coerceIn(0f, 1f) * 0.25f
        val damp1 = damping.coerceIn(0f, 0.9f) * 0.45f
        val damp2 = 1f - damp1
        val inputGain = 0.015f

        for (i in 0 until frames) {
            val monoIn = (inL[i] + inR[i]) * inputGain
            var sumL = 0f
            var sumR = 0f
            for (c in 0 until 8) {
                sumL += combsL[c].process(monoIn, feedback, damp1, damp2)
                sumR += combsR[c].process(monoIn, feedback, damp1, damp2)
            }
            for (a in 0 until 4) {
                sumL = allpassesL[a].process(sumL)
                sumR = allpassesR[a].process(sumR)
            }
            outL[i] += sumL * returnLevel
            outR[i] += sumR * returnLevel
        }
    }
}
