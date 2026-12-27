package com.lucense.mixer.audio

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class DecodedAudio(
    val sampleRate: Int,
    val left: FloatArray,
    val right: FloatArray,
    val waveformPeaks: FloatArray,
    val sourceLabel: String
) {
    val frames: Int get() = minOf(left.size, right.size)
    val durationSec: Double get() = frames.toDouble() / sampleRate.coerceAtLeast(1)
}

enum class ExportFormat(val label: String, val ext: String, val requiresFfmpeg: Boolean) {
    WAV_24("WAV 24-bit", "wav", false),
    WAV_16("WAV 16-bit", "wav", false),
    FLAC("FLAC (Lossless)", "flac", true),
    MP3_320("MP3 320 kbps", "mp3", true)
}

object AudioFileIo {
    const val SUPPORTED_EXTENSIONS = "wav, mp3, flac, ogg, m4a, aac, opus, aiff, webm"

    fun hasFfmpeg(): Boolean = ffmpegPath() != null

    private val cachedFfmpeg: String? by lazy {
        val candidates = listOf("ffmpeg", "/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg")
        for (c in candidates) {
            val ok = runCatching {
                val p = ProcessBuilder(c, "-version").redirectErrorStream(true).start()
                val exit = p.waitFor()
                exit == 0
            }.getOrDefault(false)
            if (ok) return@lazy c
        }
        null
    }

    fun ffmpegPath(): String? = cachedFfmpeg

    /**
     * Decodes [file] to planar stereo Float32 at [targetRate] (default 44.1 kHz).
     * Tries pure-JVM WAV reader first, then Java Sound SPI (mp3/flac/ogg), then system `ffmpeg`.
     */
    fun decode(file: File, targetRate: Int = 44_100): DecodedAudio {
        require(file.isFile) { "Audio file not found: ${file.absolutePath}" }
        val ext = file.extension.lowercase()

        if (ext == "wav" || ext == "wave") {
            runCatching { decodeWavPure(file, targetRate) }.getOrNull()?.let { return it }
        }

        val ffmpeg = ffmpegPath()
        if (ext in setOf("m4a", "aac", "opus", "webm", "wma", "alac", "mkv") && ffmpeg != null) {
            return decodeViaFfmpeg(ffmpeg, file, targetRate)
        }

        runCatching { decodeViaJavaSound(file, targetRate) }.getOrNull()?.let { return it }

        if (ffmpeg != null) {
            return decodeViaFfmpeg(ffmpeg, file, targetRate)
        }

        error("Could not decode ${file.name}. Supported natively: WAV, MP3, FLAC, OGG, AIFF. Install ffmpeg for M4A/Opus/AAC.")
    }

    fun buildWaveformPeaks(left: FloatArray, right: FloatArray, bars: Int = 512): FloatArray {
        val n = minOf(left.size, right.size)
        if (n == 0 || bars <= 0) return FloatArray(bars)
        val peaks = FloatArray(bars)
        val step = n.toDouble() / bars
        var globalMax = 1e-4f
        for (b in 0 until bars) {
            val s = (b * step).toInt().coerceIn(0, n - 1)
            val e = (((b + 1) * step).toInt()).coerceIn(s + 1, n)
            val stride = max(1, (e - s) / 128)
            var p = 0f
            var i = s
            while (i < e) {
                val m = max(abs(left[i]), abs(right[i]))
                if (m > p) p = m
                i += stride
            }
            peaks[b] = p
            if (p > globalMax) globalMax = p
        }
        val norm = if (globalMax > 0.01f) 1f / globalMax else 1f
        for (b in 0 until bars) peaks[b] = (peaks[b] * norm).coerceIn(0f, 1f)
        return peaks
    }

    private fun decodeWavPure(file: File, targetRate: Int): DecodedAudio {
        val bytes = file.readBytes()
        require(bytes.size >= 44) { "WAV too small" }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        require(riff == "RIFF" && wave == "WAVE") { "Not RIFF WAVE" }

        var audioFormat = 1
        var channels = 2
        var sampleRate = 44_100
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = bb.getInt(pos + 4)
            val body = pos + 8
            if (size < 0 || body + size > bytes.size) break
            when (id) {
                "fmt " -> {
                    require(size >= 16)
                    audioFormat = bb.getShort(body).toInt() and 0xFFFF
                    channels = (bb.getShort(body + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                    sampleRate = bb.getInt(body + 4)
                    bitsPerSample = bb.getShort(body + 14).toInt() and 0xFFFF
                    if (audioFormat == 0xFFFE && size >= 40) {
                        val subFormat = bb.getShort(body + 24).toInt() and 0xFFFF
                        audioFormat = subFormat
                    }
                }
                "data" -> {
                    dataOffset = body
                    dataSize = size
                    break
                }
            }
            pos = body + size + (size and 1)
        }
        require(dataOffset >= 0 && dataSize > 0) { "Missing WAV data chunk" }
        require(audioFormat == 1 || audioFormat == 3) { "Unsupported WAV encoding: $audioFormat" }

        val bytesPerSample = bitsPerSample / 8
        require(bytesPerSample in setOf(1, 2, 3, 4)) { "Unsupported bit depth: $bitsPerSample" }
        val frameBytes = bytesPerSample * channels
        val inFrames = dataSize / frameBytes
        val rawL = FloatArray(inFrames)
        val rawR = FloatArray(inFrames)

        var p = dataOffset
        for (i in 0 until inFrames) {
            val l = readSample(bytes, p, audioFormat, bitsPerSample)
            val r = if (channels >= 2) readSample(bytes, p + bytesPerSample, audioFormat, bitsPerSample) else l
            rawL[i] = l.coerceIn(-1.5f, 1.5f)
            rawR[i] = r.coerceIn(-1.5f, 1.5f)
            p += frameBytes
        }

        val (outL, outR) = resampleIfNeeded(rawL, rawR, sampleRate, targetRate)
        val label = "WAV ${bitsPerSample}-bit ${sampleRate / 1000.0}kHz"
        return DecodedAudio(targetRate, outL, outR, buildWaveformPeaks(outL, outR), label)
    }

    private fun readSample(b: ByteArray, pos: Int, format: Int, bits: Int): Float = when {
        format == 3 && bits == 32 -> {
            val raw = (b[pos].toInt() and 0xFF) or
                ((b[pos + 1].toInt() and 0xFF) shl 8) or
                ((b[pos + 2].toInt() and 0xFF) shl 16) or
                ((b[pos + 3].toInt() and 0xFF) shl 24)
            Float.fromBits(raw)
        }
        bits == 8 -> ((b[pos].toInt() and 0xFF) - 128) / 128f
        bits == 16 -> {
            val s = ((b[pos].toInt() and 0xFF) or (b[pos + 1].toInt() shl 8)).toShort()
            s / 32_768f
        }
        bits == 24 -> {
            var v = (b[pos].toInt() and 0xFF) or
                ((b[pos + 1].toInt() and 0xFF) shl 8) or
                ((b[pos + 2].toInt() and 0xFF) shl 16)
            if (v and 0x800000 != 0) v = v or -0x1000000
            v / 8_388_608f
        }
        bits == 32 -> {
            val v = (b[pos].toInt() and 0xFF) or
                ((b[pos + 1].toInt() and 0xFF) shl 8) or
                ((b[pos + 2].toInt() and 0xFF) shl 16) or
                ((b[pos + 3].toInt() and 0xFF) shl 24)
            v / 2_147_483_648f
        }
        else -> 0f
    }

    private fun decodeViaJavaSound(file: File, targetRate: Int): DecodedAudio {
        AudioSystem.getAudioInputStream(BufferedInputStream(FileInputStream(file), 65_536)).use { rawStream ->
            val srcFmt = rawStream.format
            val channels = srcFmt.channels.coerceIn(1, 2)
            val srcRate = if (srcFmt.sampleRate > 1f) srcFmt.sampleRate.roundToInt() else targetRate
            val pcmFmt = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                srcRate.toFloat(),
                16,
                channels,
                channels * 2,
                srcRate.toFloat(),
                false
            )
            AudioSystem.getAudioInputStream(pcmFmt, rawStream).use { pcm ->
                val rawBytes = pcm.readBytes()
                val frameBytes = channels * 2
                val frames = rawBytes.size / frameBytes
                require(frames > 0) { "Empty decoded audio" }
                val rawL = FloatArray(frames)
                val rawR = FloatArray(frames)
                val inv = 1f / 32_768f
                var p = 0
                for (i in 0 until frames) {
                    val l = ((rawBytes[p].toInt() and 0xFF) or (rawBytes[p + 1].toInt() shl 8)).toShort() * inv
                    val r = if (channels >= 2) {
                        ((rawBytes[p + 2].toInt() and 0xFF) or (rawBytes[p + 3].toInt() shl 8)).toShort() * inv
                    } else l
                    rawL[i] = l
                    rawR[i] = r
                    p += frameBytes
                }
                val (outL, outR) = resampleIfNeeded(rawL, rawR, srcRate, targetRate)
                val label = "${file.extension.uppercase()} ${srcRate / 1000.0}kHz"
                return DecodedAudio(targetRate, outL, outR, buildWaveformPeaks(outL, outR), label)
            }
        }
    }

    private fun decodeViaFfmpeg(ffmpeg: String, file: File, targetRate: Int): DecodedAudio {
        val proc = ProcessBuilder(
            ffmpeg, "-hide_banner", "-loglevel", "error", "-nostdin",
            "-i", file.absolutePath, "-vn",
            "-f", "f32le", "-ar", targetRate.toString(), "-ac", "2", "pipe:1"
        ).redirectError(ProcessBuilder.Redirect.PIPE).start()

        val stderr = StringBuilder()
        val errThread = Thread({
            runCatching { stderr.append(proc.errorStream.bufferedReader().readText()) }
        }, "mixer-ffmpeg-err").apply { isDaemon = true; start() }

        val raw = proc.inputStream.buffered(65_536).use { it.readBytes() }
        val exit = proc.waitFor()
        errThread.join(2_000)
        if (exit != 0 || raw.size < 8) {
            error("ffmpeg failed decoding ${file.name}: ${stderr.toString().trim().take(240)}")
        }
        val frames = raw.size / 8
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            left[i] = bb.getFloat()
            right[i] = bb.getFloat()
        }
        return DecodedAudio(targetRate, left, right, buildWaveformPeaks(left, right), "${file.extension.uppercase()} (ffmpeg)")
    }

    fun resampleIfNeeded(left: FloatArray, right: FloatArray, srcRate: Int, dstRate: Int): Pair<FloatArray, FloatArray> {
        if (srcRate <= 0 || srcRate == dstRate) return left to right
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outFrames = ((left.size / ratio).toInt()).coerceAtLeast(1)
        val outL = FloatArray(outFrames)
        val outR = FloatArray(outFrames)
        val maxIdx = left.size - 1
        for (i in 0 until outFrames) {
            val srcPos = i * ratio
            val idx = srcPos.toInt().coerceIn(0, maxIdx)
            val next = (idx + 1).coerceAtMost(maxIdx)
            val frac = (srcPos - idx).toFloat()
            outL[i] = left[idx] + (left[next] - left[idx]) * frac
            outR[i] = right[idx] + (right[next] - right[idx]) * frac
        }
        return outL to outR
    }

    fun writeWav(file: File, left: FloatArray, right: FloatArray, sampleRate: Int, bitDepth: Int) {
        require(bitDepth == 16 || bitDepth == 24) { "bitDepth must be 16 or 24" }
        val frames = minOf(left.size, right.size)
        val bytesPerSample = bitDepth / 8
        val blockAlign = bytesPerSample * 2
        val dataBytes = frames.toLong() * blockAlign
        file.parentFile?.mkdirs()

        BufferedOutputStream(FileOutputStream(file), 65_536).use { out ->
            val hdr = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            hdr.put("RIFF".toByteArray(Charsets.US_ASCII))
            hdr.putInt((36L + dataBytes).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            hdr.put("WAVE".toByteArray(Charsets.US_ASCII))
            hdr.put("fmt ".toByteArray(Charsets.US_ASCII))
            hdr.putInt(16)
            hdr.putShort(1) // PCM
            hdr.putShort(2) // Stereo
            hdr.putInt(sampleRate)
            hdr.putInt(sampleRate * blockAlign)
            hdr.putShort(blockAlign.toShort())
            hdr.putShort(bitDepth.toShort())
            hdr.put("data".toByteArray(Charsets.US_ASCII))
            hdr.putInt(dataBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            out.write(hdr.array())

            val bufFrames = 4096
            val buf = ByteArray(bufFrames * blockAlign)
            var pos = 0
            while (pos < frames) {
                val n = minOf(bufFrames, frames - pos)
                var b = 0
                if (bitDepth == 16) {
                    for (i in 0 until n) {
                        val l = (left[pos + i].coerceIn(-1f, 1f) * 32_767f).roundToInt().coerceIn(-32_768, 32_767)
                        val r = (right[pos + i].coerceIn(-1f, 1f) * 32_767f).roundToInt().coerceIn(-32_768, 32_767)
                        buf[b++] = l.toByte(); buf[b++] = (l shr 8).toByte()
                        buf[b++] = r.toByte(); buf[b++] = (r shr 8).toByte()
                    }
                } else {
                    for (i in 0 until n) {
                        val l = (left[pos + i].coerceIn(-1f, 1f) * 8_388_607f).roundToInt().coerceIn(-8_388_608, 8_388_607)
                        val r = (right[pos + i].coerceIn(-1f, 1f) * 8_388_607f).roundToInt().coerceIn(-8_388_608, 8_388_607)
                        buf[b++] = l.toByte(); buf[b++] = (l shr 8).toByte(); buf[b++] = (l shr 16).toByte()
                        buf[b++] = r.toByte(); buf[b++] = (r shr 8).toByte(); buf[b++] = (r shr 16).toByte()
                    }
                }
                out.write(buf, 0, n * blockAlign)
                pos += n
            }
        }
    }

    fun export(
        file: File,
        left: FloatArray,
        right: FloatArray,
        sampleRate: Int,
        format: ExportFormat
    ) {
        when (format) {
            ExportFormat.WAV_24 -> writeWav(file, left, right, sampleRate, 24)
            ExportFormat.WAV_16 -> writeWav(file, left, right, sampleRate, 16)
            ExportFormat.FLAC, ExportFormat.MP3_320 -> {
                val ffmpeg = ffmpegPath() ?: error("Exporting ${format.label} requires ffmpeg on PATH. Use WAV 24-bit or install ffmpeg.")
                val tmpWav = File.createTempFile("lucense-mixer-export-", ".wav", file.parentFile)
                try {
                    writeWav(tmpWav, left, right, sampleRate, 24)
                    val encArgs = when (format) {
                        ExportFormat.FLAC -> listOf("-c:a", "flac", "-compression_level", "5")
                        ExportFormat.MP3_320 -> listOf("-c:a", "libmp3lame", "-b:a", "320k")
                        else -> emptyList()
                    }
                    val cmd = listOf(ffmpeg, "-hide_banner", "-loglevel", "error", "-y", "-i", tmpWav.absolutePath) +
                        encArgs + listOf(file.absolutePath)
                    val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
                    val log = proc.inputStream.bufferedReader().readText()
                    val code = proc.waitFor()
                    if (code != 0) error("ffmpeg export failed ($code): ${log.trim().take(240)}")
                } finally {
                    tmpWav.delete()
                }
            }
        }
    }
}
