package com.lucense.mixer

import com.lucense.mixer.audio.ProjectIo
import com.lucense.mixer.audio.SavedProject
import com.lucense.mixer.audio.SavedTrack
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.MasterSettings
import com.lucense.mixer.dsp.TrackRole
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectIoTest {
    @Test
    fun `lmix project saves and loads losslessly`() {
        val tmp = Files.createTempFile("lucense-mixer-proj-", ".lmix").toFile()
        try {
            val saved = SavedProject(
                name = "Night Drive",
                sampleRate = 48_000,
                master = MasterSettings(
                    presetId = "club",
                    targetLufs = -9.0f,
                    eqLowDb = 1.5f,
                    eqAirDb = 2.0f,
                    glueAmount = 0.45f,
                    warmthAmount = 0.3f,
                    stereoWidth = 1.15f,
                    monoBass = true,
                    limiterDriveDb = 6.2f,
                    limiterCeilingDb = -0.5f
                ),
                tracks = listOf(
                    SavedTrack(
                        name = "Vocals",
                        role = TrackRole.VOCALS,
                        filePath = "/tmp/vocals.wav",
                        settings = ChannelSettings(
                            gainDb = -1.5f, pan = 0.1f, hpfHz = 100f,
                            eqLowDb = -1.0f, eqMidDb = 2.5f, eqHighDb = 3.0f,
                            compAmount = 0.5f, stereoWidth = 1.05f, reverbSend = 0.25f,
                            presetName = "Vocal Presence"
                        )
                    ),
                    SavedTrack(
                        name = "Bass",
                        role = TrackRole.BASS,
                        filePath = "/tmp/bass.wav",
                        settings = ChannelSettings(gainDb = -3.0f, muted = true, solo = false)
                    )
                )
            )
            ProjectIo.save(tmp, saved)
            val loaded = ProjectIo.load(tmp)
            assertEquals("Night Drive", loaded.name)
            assertEquals(48_000, loaded.sampleRate)
            assertEquals("club", loaded.master.presetId)
            assertEquals(-9.0f, loaded.master.targetLufs)
            assertEquals(6.2f, loaded.master.limiterDriveDb)
            assertEquals(2, loaded.tracks.size)
            assertEquals(TrackRole.VOCALS, loaded.tracks[0].role)
            assertEquals(2.5f, loaded.tracks[0].settings.eqMidDb)
            assertEquals(0.25f, loaded.tracks[0].settings.reverbSend)
            assertEquals("Vocal Presence", loaded.tracks[0].settings.presetName)
            assertEquals(true, loaded.tracks[1].settings.muted)
        } finally {
            tmp.delete()
        }
    }
}
