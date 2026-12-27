package com.lucense.mixer.audio

import com.lucense.mixer.dsp.AutomationPoint
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.DuckingConfig
import com.lucense.mixer.dsp.MasterSettings
import com.lucense.mixer.dsp.TrackRole
import com.lucense.mixer.dsp.VoiceFxMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class SavedClipSource(
    val id: String,
    val name: String,
    val filePath: String?,
    val sfxPresetId: String?,
    val durationSec: Double
)

data class SavedTrack(
    val name: String,
    val role: TrackRole,
    val filePath: String?,
    val settings: ChannelSettings,
    val locked: Boolean = false,
    val clips: List<TimelineClip> = emptyList()
)

data class SavedProject(
    val name: String,
    val sampleRate: Int,
    val master: MasterSettings,
    val tracks: List<SavedTrack>,
    val clipSources: List<SavedClipSource> = emptyList(),
    val markers: List<TimelineMarker> = emptyList(),
    val duckingConfig: DuckingConfig = DuckingConfig()
)

/**
 * Reads & writes `.lmix` JSON session files (schema v2 with full backwards compatibility for v1).
 * Preserves multi-clip timelines, fades, automation/ducking curves, SFX preset refs, markers,
 * voice FX settings, and master rack configuration.
 */
object ProjectIo {
    fun save(file: File, project: SavedProject) {
        val root = JSONObject().apply {
            put("format", "lucense-mixer-project")
            put("version", 2)
            put("name", project.name)
            put("sampleRate", project.sampleRate)
            put("duckingConfig", JSONObject().apply {
                val d = project.duckingConfig
                put("sensitivity", d.sensitivity.toDouble())
                put("reduceDb", d.reduceDb.toDouble())
                put("fadeMs", d.fadeMs.toDouble())
                put("minOnMs", d.minOnMs.toDouble())
                put("bridgeMs", d.bridgeMs.toDouble())
            })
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
            val srcArr = JSONArray()
            project.clipSources.forEach { src ->
                srcArr.put(JSONObject().apply {
                    put("id", src.id)
                    put("name", src.name)
                    put("filePath", src.filePath ?: JSONObject.NULL)
                    put("sfxPresetId", src.sfxPresetId ?: JSONObject.NULL)
                    put("durationSec", src.durationSec)
                })
            }
            put("clipSources", srcArr)

            val markersArr = JSONArray()
            project.markers.forEach { mk ->
                markersArr.put(JSONObject().apply {
                    put("id", mk.id)
                    put("frame", mk.frame)
                    put("label", mk.label)
                    put("colorHex", mk.colorHex)
                })
            }
            put("markers", markersArr)

            val arr = JSONArray()
            project.tracks.forEach { t ->
                val s = t.settings
                val clipsArr = JSONArray()
                t.clips.forEach { c ->
                    val autoArr = JSONArray()
                    c.automation.forEach { pt ->
                        autoArr.put(JSONObject().apply {
                            put("frame", pt.frame)
                            put("gainDb", pt.gainDb.toDouble())
                        })
                    }
                    clipsArr.put(JSONObject().apply {
                        put("id", c.id)
                        put("sourceId", c.sourceId)
                        put("name", c.name)
                        put("startFrame", c.startFrame)
                        put("sourceInFrame", c.sourceInFrame)
                        put("durationFrames", c.durationFrames)
                        put("gainDb", c.gainDb.toDouble())
                        put("fadeInFrames", c.fadeInFrames)
                        put("fadeOutFrames", c.fadeOutFrames)
                        put("fadeCurve", c.fadeCurve.name)
                        put("muted", c.muted)
                        put("colorHex", c.colorHex ?: JSONObject.NULL)
                        put("automation", autoArr)
                    })
                }
                arr.put(JSONObject().apply {
                    put("name", t.name)
                    put("role", t.role.name)
                    put("filePath", t.filePath ?: JSONObject.NULL)
                    put("locked", t.locked)
                    put("clips", clipsArr)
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
                        put("gateThresholdDb", s.gateThresholdDb.toDouble())
                        put("deEsserAmount", s.deEsserAmount.toDouble())
                        put("voiceFx", s.voiceFx.name)
                        put("duckingEnabled", s.duckingEnabled)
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
        val dObj = root.optJSONObject("duckingConfig")
        val ducking = if (dObj != null) {
            DuckingConfig(
                sensitivity = dObj.optDouble("sensitivity", 5.0).toFloat(),
                reduceDb = dObj.optDouble("reduceDb", 12.0).toFloat(),
                fadeMs = dObj.optDouble("fadeMs", 350.0).toFloat(),
                minOnMs = dObj.optDouble("minOnMs", 120.0).toFloat(),
                bridgeMs = dObj.optDouble("bridgeMs", 400.0).toFloat()
            )
        } else DuckingConfig()

        val srcArr = root.optJSONArray("clipSources") ?: JSONArray()
        val clipSources = (0 until srcArr.length()).map { i ->
            val o = srcArr.getJSONObject(i)
            SavedClipSource(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Source ${i + 1}"),
                filePath = if (o.isNull("filePath")) null else o.optString("filePath").takeIf { it.isNotBlank() },
                sfxPresetId = if (o.isNull("sfxPresetId")) null else o.optString("sfxPresetId").takeIf { it.isNotBlank() },
                durationSec = o.optDouble("durationSec", 1.0)
            )
        }

        val mkArr = root.optJSONArray("markers") ?: JSONArray()
        val markers = (0 until mkArr.length()).map { i ->
            val o = mkArr.getJSONObject(i)
            TimelineMarker(
                id = o.optString("id", UUID.randomUUID().toString()),
                frame = o.optInt("frame", 0).coerceAtLeast(0),
                label = o.optString("label", "Marker"),
                colorHex = o.optLong("colorHex", 0xFFFF742E)
            )
        }

        val arr = root.optJSONArray("tracks") ?: JSONArray()
        val tracks = (0 until arr.length()).map { i ->
            val tObj = arr.getJSONObject(i)
            val sObj = tObj.optJSONObject("settings") ?: JSONObject()
            val role = runCatching { TrackRole.valueOf(tObj.optString("role", "OTHER")) }.getOrDefault(TrackRole.OTHER)
            val voiceFx = runCatching { VoiceFxMode.valueOf(sObj.optString("voiceFx", "NONE")) }.getOrDefault(VoiceFxMode.NONE)
            val fp = if (tObj.isNull("filePath")) null else tObj.optString("filePath").takeIf { it.isNotBlank() }

            val clipsArr = tObj.optJSONArray("clips") ?: JSONArray()
            val clips = (0 until clipsArr.length()).map { ci ->
                val cObj = clipsArr.getJSONObject(ci)
                val curve = runCatching { FadeCurve.valueOf(cObj.optString("fadeCurve", "CONSTANT_POWER")) }
                    .getOrDefault(FadeCurve.CONSTANT_POWER)
                val autoArr = cObj.optJSONArray("automation") ?: JSONArray()
                val automation = (0 until autoArr.length()).map { ai ->
                    val pObj = autoArr.getJSONObject(ai)
                    AutomationPoint(pObj.optInt("frame", 0), pObj.optDouble("gainDb", 0.0).toFloat())
                }
                TimelineClip(
                    id = cObj.optString("id", UUID.randomUUID().toString()),
                    sourceId = cObj.optString("sourceId", ""),
                    name = cObj.optString("name", "Clip"),
                    startFrame = cObj.optInt("startFrame", 0).coerceAtLeast(0),
                    sourceInFrame = cObj.optInt("sourceInFrame", 0).coerceAtLeast(0),
                    durationFrames = cObj.optInt("durationFrames", 0).coerceAtLeast(0),
                    gainDb = cObj.optDouble("gainDb", 0.0).toFloat(),
                    fadeInFrames = cObj.optInt("fadeInFrames", 0).coerceAtLeast(0),
                    fadeOutFrames = cObj.optInt("fadeOutFrames", 0).coerceAtLeast(0),
                    fadeCurve = curve,
                    muted = cObj.optBoolean("muted", false),
                    colorHex = if (cObj.isNull("colorHex")) null else cObj.optLong("colorHex"),
                    automation = automation
                )
            }

            SavedTrack(
                name = tObj.optString("name", "Track ${i + 1}"),
                role = role,
                filePath = fp,
                locked = tObj.optBoolean("locked", false),
                clips = clips,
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
                    presetName = sObj.optString("presetName", "Flat"),
                    gateThresholdDb = sObj.optDouble("gateThresholdDb", -60.0).toFloat(),
                    deEsserAmount = sObj.optDouble("deEsserAmount", 0.0).toFloat(),
                    voiceFx = voiceFx,
                    duckingEnabled = sObj.optBoolean("duckingEnabled", false)
                )
            )
        }
        return SavedProject(
            name = root.optString("name", file.nameWithoutExtension),
            sampleRate = root.optInt("sampleRate", 44_100),
            master = master,
            tracks = tracks,
            clipSources = clipSources,
            markers = markers,
            duckingConfig = ducking
        )
    }
}
