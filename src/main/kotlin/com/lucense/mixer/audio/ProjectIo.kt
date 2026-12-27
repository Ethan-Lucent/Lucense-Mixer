package com.lucense.mixer.audio

import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.MasterSettings
import com.lucense.mixer.dsp.TrackRole
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedTrack(
    val name: String,
    val role: TrackRole,
    val filePath: String?,
    val settings: ChannelSettings
)

data class SavedProject(
    val name: String,
    val sampleRate: Int,
    val master: MasterSettings,
    val tracks: List<SavedTrack>
)

/**
 * Reads & writes `.lmix` JSON session files preserving track paths, roles,
 * channel strip EQ/dynamics/sends, and full master rack settings.
 */
object ProjectIo {
    fun save(file: File, project: SavedProject) {
        val root = JSONObject().apply {
            put("format", "lucense-mixer-project")
            put("version", 1)
            put("name", project.name)
            put("sampleRate", project.sampleRate)
            put("master", JSONObject().apply {
                val m = project.master
                put("enabled", m.enabled)
                put("presetId", m.presetId)
                put("targetLufs", m.targetLufs.toDouble())
                put("eqEnabled", m.eqEnabled)
                put("eqLowDb", m.eqLowDb.toDouble())
                put("eqLowMidDb", m.eqLowMidDb.toDouble())
                put("eqPresenceDb", m.eqPresenceDb.toDouble())
                put("eqAirDb", m.eqAirDb.toDouble())
                put("tiltDb", m.tiltDb.toDouble())
                put("glueEnabled", m.glueEnabled)
                put("glueAmount", m.glueAmount.toDouble())
                put("warmthEnabled", m.warmthEnabled)
                put("warmthAmount", m.warmthAmount.toDouble())
                put("imagerEnabled", m.imagerEnabled)
                put("stereoWidth", m.stereoWidth.toDouble())
                put("monoBass", m.monoBass)
                put("limiterEnabled", m.limiterEnabled)
                put("limiterDriveDb", m.limiterDriveDb.toDouble())
                put("limiterCeilingDb", m.limiterCeilingDb.toDouble())
                put("reverbRoomSize", m.reverbRoomSize.toDouble())
                put("reverbDamping", m.reverbDamping.toDouble())
            })
            val arr = JSONArray()
            project.tracks.forEach { t ->
                val s = t.settings
                arr.put(JSONObject().apply {
                    put("name", t.name)
                    put("role", t.role.name)
                    put("filePath", t.filePath ?: JSONObject.NULL)
                    put("settings", JSONObject().apply {
                        put("gainDb", s.gainDb.toDouble())
                        put("pan", s.pan.toDouble())
                        put("muted", s.muted)
                        put("solo", s.solo)
                        put("hpfHz", s.hpfHz.toDouble())
                        put("eqLowDb", s.eqLowDb.toDouble())
                        put("eqMidDb", s.eqMidDb.toDouble())
                        put("eqHighDb", s.eqHighDb.toDouble())
                        put("compAmount", s.compAmount.toDouble())
                        put("stereoWidth", s.stereoWidth.toDouble())
                        put("reverbSend", s.reverbSend.toDouble())
                        put("offsetMs", s.offsetMs)
                        put("presetName", s.presetName)
                    })
                })
            }
            put("tracks", arr)
        }
        file.parentFile?.mkdirs()
        file.writeText(root.toString(2), Charsets.UTF_8)
    }

    fun load(file: File): SavedProject {
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val mObj = root.optJSONObject("master") ?: JSONObject()
        val master = MasterSettings(
            enabled = mObj.optBoolean("enabled", true),
            presetId = mObj.optString("presetId", "streaming"),
            targetLufs = mObj.optDouble("targetLufs", -14.0).toFloat(),
            eqEnabled = mObj.optBoolean("eqEnabled", true),
            eqLowDb = mObj.optDouble("eqLowDb", 0.5).toFloat(),
            eqLowMidDb = mObj.optDouble("eqLowMidDb", -0.3).toFloat(),
            eqPresenceDb = mObj.optDouble("eqPresenceDb", 0.5).toFloat(),
            eqAirDb = mObj.optDouble("eqAirDb", 0.8).toFloat(),
            tiltDb = mObj.optDouble("tiltDb", 0.0).toFloat(),
            glueEnabled = mObj.optBoolean("glueEnabled", true),
            glueAmount = mObj.optDouble("glueAmount", 0.28).toFloat(),
            warmthEnabled = mObj.optBoolean("warmthEnabled", true),
            warmthAmount = mObj.optDouble("warmthAmount", 0.18).toFloat(),
            imagerEnabled = mObj.optBoolean("imagerEnabled", true),
            stereoWidth = mObj.optDouble("stereoWidth", 1.06).toFloat(),
            monoBass = mObj.optBoolean("monoBass", true),
            limiterEnabled = mObj.optBoolean("limiterEnabled", true),
            limiterDriveDb = mObj.optDouble("limiterDriveDb", 2.5).toFloat(),
            limiterCeilingDb = mObj.optDouble("limiterCeilingDb", -1.0).toFloat(),
            reverbRoomSize = mObj.optDouble("reverbRoomSize", 0.72).toFloat(),
            reverbDamping = mObj.optDouble("reverbDamping", 0.45).toFloat()
        )
        val arr = root.optJSONArray("tracks") ?: JSONArray()
        val tracks = (0 until arr.length()).map { i ->
            val tObj = arr.getJSONObject(i)
            val sObj = tObj.optJSONObject("settings") ?: JSONObject()
            val role = runCatching { TrackRole.valueOf(tObj.optString("role", "OTHER")) }.getOrDefault(TrackRole.OTHER)
            val fp = if (tObj.isNull("filePath")) null else tObj.optString("filePath").takeIf { it.isNotBlank() }
            SavedTrack(
                name = tObj.optString("name", "Track ${i + 1}"),
                role = role,
                filePath = fp,
                settings = ChannelSettings(
                    gainDb = sObj.optDouble("gainDb", 0.0).toFloat(),
                    pan = sObj.optDouble("pan", 0.0).toFloat(),
                    muted = sObj.optBoolean("muted", false),
                    solo = sObj.optBoolean("solo", false),
                    hpfHz = sObj.optDouble("hpfHz", 0.0).toFloat(),
                    eqLowDb = sObj.optDouble("eqLowDb", 0.0).toFloat(),
                    eqMidDb = sObj.optDouble("eqMidDb", 0.0).toFloat(),
                    eqHighDb = sObj.optDouble("eqHighDb", 0.0).toFloat(),
                    compAmount = sObj.optDouble("compAmount", 0.0).toFloat(),
                    stereoWidth = sObj.optDouble("stereoWidth", 1.0).toFloat(),
                    reverbSend = sObj.optDouble("reverbSend", 0.0).toFloat(),
                    offsetMs = sObj.optLong("offsetMs", 0L),
                    presetName = sObj.optString("presetName", "Flat")
                )
            )
        }
        return SavedProject(
            name = root.optString("name", file.nameWithoutExtension),
            sampleRate = root.optInt("sampleRate", 44_100),
            master = master,
            tracks = tracks
        )
    }
}
