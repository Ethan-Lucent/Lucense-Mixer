// Ported from FilmCraft (https://github.com/storytold/filmcraft),
// crates/audio-dsp/src/ducking.rs.
// Copyright (c) 2026 ArtCraft Team and the FilmCraft contributors.
// Licensed under the MIT License or the Apache License, Version 2.0, at your option.
// Used here under the MIT License — see THIRD_PARTY_NOTICES.md.

package com.lucense.mixer.dsp

import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Offline analysis for Essential Sound auto-ducking: level envelope of trigger audio
 * (dialogue, voice, SFX), activity detection with blip removal and gap bridging, and
 * volume keyframes that duck music/ambience beds under detected speech regions.
 */
object AutoDucking {
    /** Level floor (dBFS) for silence. */
    const val FLOOR_DB: Float = -120f

    /**
     * RMS level (dBFS) per hop: value `k` is the RMS of the window of [windowSec] seconds
     * centred on `k * hopSec` (clipped at signal edges), averaged over L/R channels.
     */
    fun envelopeDb(
        left: FloatArray,
        right: FloatArray,
        sampleRate: Int,
        hopSec: Float = 0.01f,
        windowSec: Float = 0.05f
    ): FloatArray {
        val len = min(left.size, right.size)
        if (len <= 0 || sampleRate <= 0) return FloatArray(0)
        val hop = (hopSec * sampleRate).roundToInt().coerceAtLeast(1)
        val half = (windowSec * sampleRate / 2f).roundToInt().coerceAtLeast(1)

        val pre = DoubleArray(len + 1)
        var acc = 0.0
        for (i in 0 until len) {
            val l = left[i].toDouble()
            val r = right[i].toDouble()
            acc += 0.5 * (l * l + r * r)
            pre[i + 1] = acc
        }

        val count = ceil(len.toDouble() / hop.toDouble()).toInt()
        val out = FloatArray(count)
        for (k in 0 until count) {
            val c = k * hop
            val a = max(0, c - half)
            val b = min(len, c + half)
            val ms = max(0.0, pre[b] - pre[a]) / max(1, b - a).toDouble()
            out[k] = if (ms <= 1e-12) FLOOR_DB else max(FLOOR_DB, (10.0 * log10(ms)).toFloat())
        }
        return out
    }

    /**
     * Regions `(startSec, endSec)` where [envDb] exceeds [thresholdDb].
     * Gaps shorter than [bridgeSec] are merged first, then regions shorter than [minOnSec] are dropped.
     */
    fun activity(
        envDb: FloatArray,
        hopSec: Float,
        thresholdDb: Float,
        minOnSec: Float,
        bridgeSec: Float
    ): List<Pair<Double, Double>> {
        val hop = (hopSec.toDouble() * 1e6).roundToInt() / 1e6
        val raw = ArrayList<Pair<Double, Double>>()
        var start: Int? = null
        for (k in envDb.indices) {
            val active = envDb[k] > thresholdDb
            if (active && start == null) {
                start = k
            } else if (!active && start != null) {
                raw.add((start * hop) to (k * hop))
                start = null
            }
        }
        if (start != null) {
            raw.add((start * hop) to (envDb.size * hop))
        }

        val merged = ArrayList<Pair<Double, Double>>()
        for (r in raw) {
            val last = merged.lastOrNull()
            if (last != null && r.first - last.second < bridgeSec.toDouble() - 1e-9) {
                merged[merged.lastIndex] = last.first to r.second
            } else {
                merged.add(r)
            }
        }
        return merged.filter { (a, b) -> b - a >= minOnSec.toDouble() - 1e-9 }
    }

    /**
     * Essential Sound ducking Sensitivity (`0..10`) to detection threshold in dBFS:
     * `-20 - 4 * s` (`5` -> `-40 dBFS`; higher sensitivity reacts to quieter triggers).
     */
    fun sensitivityThresholdDb(sensitivity: Float): Float =
        -20f - 4f * sensitivity.coerceIn(0f, 10f)

    /**
     * Volume keyframes `(timeSec, levelDb)` that duck by [reduceDb] under each region:
     * ramp from [baseDb] at `a - fade` down to `baseDb - reduceDb` at `a`, hold until `b`,
     * and ramp back up to [baseDb] at `b + fade`. Overlapping ramps are merged and clamped
     * to `[clipStartSec, clipEndSec]`.
     */
    fun duckKeyframes(
        regions: List<Pair<Double, Double>>,
        clipStartSec: Double,
        clipEndSec: Double,
        baseDb: Double,
        reduceDb: Double,
        fadeSec: Double
    ): List<Pair<Double, Double>> {
        val fade = max(fadeSec, 1e-3)
        val ducked = baseDb - kotlin.math.abs(reduceDb)
        val sorted = regions
            .filter { (a, b) -> b > a && b > clipStartSec && a < clipEndSec }
            .sortedBy { it.first }
        if (sorted.isEmpty()) return emptyList()

        val groups = ArrayList<Pair<Double, Double>>()
        for (r in sorted) {
            val g = groups.lastOrNull()
            if (g != null && r.first - fade <= g.second + fade) {
                groups[groups.lastIndex] = g.first to max(g.second, r.second)
            } else {
                groups.add(r)
            }
        }

        val out = ArrayList<Pair<Double, Double>>()
        fun push(t: Double, v: Double) {
            if (t < clipStartSec || t > clipEndSec) return
            val last = out.lastOrNull()
            if (last != null && t <= last.first + 1e-9) {
                out[out.lastIndex] = last.first to v
            } else {
                out.add(t to v)
            }
        }

        fun down(a: Double, t: Double): Double =
            baseDb + (ducked - baseDb) * ((t - (a - fade)) / fade).coerceIn(0.0, 1.0)

        fun up(b: Double, t: Double): Double =
            ducked + (baseDb - ducked) * ((t - b) / fade).coerceIn(0.0, 1.0)

        for ((a, b) in groups) {
            val rampStart = a - fade
            if (rampStart >= clipStartSec) {
                push(rampStart, baseDb)
            } else {
                push(clipStartSec, down(a, clipStartSec))
            }
            push(max(a, clipStartSec), ducked)
            push(min(b, clipEndSec), ducked)
            val rampEnd = b + fade
            if (rampEnd <= clipEndSec) {
                push(rampEnd, baseDb)
            } else {
                push(clipEndSec, up(b, clipEndSec))
            }
        }
        return out
    }

    /**
     * Evaluates linear gain multiplier at timeline [frame] using linear interpolation in dB.
     * Returns `1f` when [points] is empty.
     */
    fun evaluateAutomationGain(points: List<AutomationPoint>, frame: Int): Float {
        if (points.isEmpty()) return 1f
        val first = points.first()
        if (frame <= first.frame) return dbToGain(first.gainDb)
        val last = points.last()
        if (frame >= last.frame) return dbToGain(last.gainDb)

        // Binary search for surrounding interval
        var lo = 0
        var hi = points.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (points[mid].frame <= frame) lo = mid else hi = mid
        }
        val a = points[lo]
        val b = points[hi]
        val span = (b.frame - a.frame).coerceAtLeast(1)
        val t = (frame - a.frame).toFloat() / span.toFloat()
        val db = a.gainDb + (b.gainDb - a.gainDb) * t
        return dbToGain(db)
    }

    private fun dbToGain(db: Float): Float =
        if (db <= -60f) 0f else 10.0.pow(db.toDouble() / 20.0).toFloat()
}

data class DuckingConfig(
    val sensitivity: Float = 5f,
    val reduceDb: Float = 12f,
    val fadeMs: Float = 350f,
    val minOnMs: Float = 120f,
    val bridgeMs: Float = 400f
)

data class AutomationPoint(
    val frame: Int,
    val gainDb: Float
)
