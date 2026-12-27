package com.lucense.mixer

import com.lucense.mixer.update.InstallLayout
import com.lucense.mixer.update.ManifestException
import com.lucense.mixer.update.ManifestFile
import com.lucense.mixer.update.MixerUpdates
import com.lucense.mixer.update.NoticeView
import com.lucense.mixer.update.UpdateApplier
import com.lucense.mixer.update.UpdateHttp
import com.lucense.mixer.update.UpdateManifest
import com.lucense.mixer.update.UpdatePlan
import com.lucense.mixer.update.UpdatePlanner
import com.lucense.mixer.update.UpdateRelease
import com.lucense.mixer.update.UpdateStager
import com.lucense.mixer.update.UpdateState
import com.lucense.mixer.update.UrlPolicy
import com.lucense.mixer.update.ZipOverHttp
import com.lucense.mixer.update.isSkipped
import com.lucense.mixer.update.offerLine
import com.lucense.mixer.update.shouldAnnounce
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class UpdaterTest {

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `semver comparison handles numeric and prerelease tags`() {
        assertTrue(MixerUpdates.isNewer("0.4.0-alpha.1", "0.3.0-alpha.1"))
        assertTrue(MixerUpdates.isNewer("0.4.0-alpha.2", "0.4.0-alpha.1"))
        assertTrue(MixerUpdates.isNewer("0.4.0-alpha.10", "0.4.0-alpha.2"))
        assertTrue(MixerUpdates.isNewer("0.4.0-beta.1", "0.4.0-alpha.9"))
        assertTrue(MixerUpdates.isNewer("0.4.0", "0.4.0-alpha.1"))
        assertFalse(MixerUpdates.isNewer("0.4.0-alpha.1", "0.4.0"))
        assertFalse(MixerUpdates.isNewer("0.4.0-alpha.1", "0.4.0-alpha.1"))
        assertFalse(MixerUpdates.isNewer("dev", "0.4.0"))
    }

    @Test
    fun `release parser skips drafts and finds platform manifest`() {
        val json = """
            [
              {"draft": true, "tag_name": "v9.9.9", "html_url": "https://github.com/Ethan-Lucent/Lucense-Mixer/releases/tag/v9.9.9", "assets": []},
              {
                "draft": false,
                "tag_name": "v0.4.0-alpha.1",
                "html_url": "https://github.com/Ethan-Lucent/Lucense-Mixer/releases/tag/v0.4.0-alpha.1",
                "assets": [
                  {"name": "Lucense-Mixer-0.4.0-alpha.1-linux-x64-manifest.json", "browser_download_url": "https://github.com/Ethan-Lucent/Lucense-Mixer/releases/download/v0.4.0-alpha.1/Lucense-Mixer-0.4.0-alpha.1-linux-x64-manifest.json", "size": 1234},
                  {"name": "Lucense-Mixer-0.4.0-alpha.1-linux-x64.zip", "browser_download_url": "https://github.com/Ethan-Lucent/Lucense-Mixer/releases/download/v0.4.0-alpha.1/Lucense-Mixer-0.4.0-alpha.1-linux-x64.zip", "size": 99999}
                ]
              }
            ]
        """.trimIndent()
        val rel = UpdateRelease.parse(json)
        assertNotNull(rel)
        assertEquals("0.4.0-alpha.1", rel.version)
        assertNotNull(rel.manifestFor("linux-x64"))
        assertEquals(null, rel.manifestFor("windows-x64"))
    }

    @Test
    fun `manifest validation rejects unsafe paths duplicates and bad hashes`() {
        val goodHash = "a".repeat(64)
        val valid = UpdateManifest(
            version = "0.4.0-alpha.1",
            platform = "linux-x64",
            zip = "Lucense-Mixer-0.4.0-alpha.1-linux-x64.zip",
            prefix = "Lucense-Mixer/",
            files = listOf(ManifestFile("bin/Lucense-Mixer", 10, goodHash, true))
        )
        val roundTripped = UpdateManifest.fromJson(valid.toJson())
        assertEquals(valid, roundTripped)

        assertFalse(UpdateManifest.isSafePath("../evil"))
        assertFalse(UpdateManifest.isSafePath("/abs/path"))
        assertFalse(UpdateManifest.isSafePath("a/b\tc"))
        assertFalse(UpdateManifest.isSafePath("a/bad."))

        assertFailsWith<ManifestException> {
            UpdateManifest.fromJson(valid.copy(files = listOf(
                ManifestFile("lib/app/A.jar", 1, goodHash, false),
                ManifestFile("lib/app/a.jar", 1, goodHash, false)
            )).toJson())
        }
        assertFailsWith<ManifestException> {
            UpdateManifest.fromJson(valid.copy(files = listOf(
                ManifestFile("lib/app/a.jar", 1, "not-a-hash", false)
            )).toJson())
        }
    }

    @Test
    fun `planner finds changed files and stale jars`() = runBlocking {
        val root = Files.createTempDirectory("lmixer-plan-").toFile()
        try {
            val appDir = File(root, "lib/app").apply { mkdirs() }
            val binDir = File(root, "bin").apply { mkdirs() }
            val launcher = File(binDir, "Lucense-Mixer").apply { writeText("launcher"); setExecutable(true) }
            val unchangedBytes = "same".toByteArray()
            File(appDir, "keep.jar").writeBytes(unchangedBytes)
            File(appDir, "old-123.jar").writeText("stale")

            val newBytes = "updated-bytes".toByteArray()
            val manifest = UpdateManifest(
                version = "0.5.0",
                platform = "linux-x64",
                zip = "Lucense-Mixer-0.5.0-linux-x64.zip",
                prefix = "Lucense-Mixer/",
                files = listOf(
                    ManifestFile("bin/Lucense-Mixer", launcher.length(), sha256(launcher.readBytes()), true),
                    ManifestFile("lib/app/keep.jar", unchangedBytes.size.toLong(), sha256(unchangedBytes), false),
                    ManifestFile("lib/app/new.jar", newBytes.size.toLong(), sha256(newBytes), false)
                )
            )
            val layout = InstallLayout(root, launcher, windows = false, version = "0.4.0")
            val plan = UpdatePlanner.plan(manifest, layout)
            assertEquals(1, plan.toFetch.size)
            assertEquals("lib/app/new.jar", plan.toFetch[0].path)
            assertEquals(listOf("lib/app/old-123.jar"), plan.stale)
            assertEquals(2, plan.unchanged)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `helper scripts load and packed invocation round trips`() {
        val sh = UpdateApplier.scriptText(UpdateApplier.SH)
        val ps1 = UpdateApplier.scriptText(UpdateApplier.PS1)
        val elevate = UpdateApplier.scriptText(UpdateApplier.ELEVATE_PS1)
        assertTrue(sh.isNotBlank() && sh.length <= UpdateApplier.MAX_SH_BYTES)
        assertTrue(ps1.isNotBlank() && elevate.isNotBlank())
        val packed = UpdateApplier.packedInvocation(ps1, listOf("swap", "123", "C:\\App"))
        assertEquals(UpdateApplier.compact(ps1), UpdateApplier.unpack(packed))
        assertTrue(packed.length < UpdateApplier.MAX_WINDOWS_COMMAND_LINE)
    }

    @Test
    fun `zip over http stages and verifies ranged entry end to end`() = runBlocking {
        val payload = "Hello delta updater! ".repeat(500).toByteArray()
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zos ->
            zos.putNextEntry(ZipEntry("Lucense-Mixer/lib/app/new.jar"))
            zos.write(payload)
            zos.closeEntry()
        }
        val zipBytes = zipOut.toByteArray()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/app.zip") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=")) {
                val (s, e) = range.removePrefix("bytes=").split("-").map { it.toInt() }
                val slice = zipBytes.copyOfRange(s, e + 1)
                ex.responseHeaders.set("Content-Range", "bytes $s-$e/${zipBytes.size}")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.sendResponseHeaders(200, zipBytes.size.toLong())
                ex.responseBody.use { it.write(zipBytes) }
            }
        }
        server.start()
        val tmpRoot = Files.createTempDirectory("lmixer-stage-").toFile()
        val installRoot = Files.createTempDirectory("lmixer-inst-").toFile()
        try {
            val port = server.address.port
            val http = UpdateHttp(
                UrlPolicy(
                    trustedHosts = setOf("127.0.0.1"),
                    plainHttpHosts = setOf("127.0.0.1"),
                    startPrefixes = emptyList()
                )
            )
            val zip = ZipOverHttp(http.Ranged("http://127.0.0.1:$port/app.zip"))
            zip.open()
            assertEquals(1, zip.entries.size)

            val file = ManifestFile("lib/app/new.jar", payload.size.toLong(), sha256(payload), false)
            val manifest = UpdateManifest("0.5.0", "linux-x64", "app.zip", "Lucense-Mixer/", listOf(file))
            val plan = UpdatePlan(manifest, listOf(file), emptyList(), 0)
            val stager = UpdateStager(tmpRoot)
            stager.stage(plan, zip, installRoot)
            assertTrue(stager.isComplete(plan))
            assertEquals(payload.toList(), stager.staged("0.5.0", "lib/app/new.jar").readBytes().toList())
        } finally {
            server.stop(0)
            tmpRoot.deleteRecursively()
            installRoot.deleteRecursively()
        }
    }

    @Test
    fun `notice rules handle skipping and offer text`() {
        assertTrue(isSkipped("0.4.0-alpha.1", "0.4.0-alpha.1"))
        assertTrue(isSkipped("0.3.0-alpha.1", "0.4.0-alpha.1"))
        assertFalse(isSkipped("0.5.0-alpha.1", "0.4.0-alpha.1"))
        val offer = NoticeView.Offer("0.4.0-alpha.1", "3.2 MB", needsAdmin = true, downloaded = false)
        assertTrue(offerLine(offer).contains("3.2 MB"))
        assertTrue(offerLine(offer).contains("password"))
        assertFalse(shouldAnnounce(false, "", UpdateState.Idle, false))
    }
}
