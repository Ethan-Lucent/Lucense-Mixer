package com.lucense.mixer.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

data class UpdateSummary(
    val files: Int,
    val bytes: Long,
    val stale: Int,
    val transferBytes: Long = bytes,
    val transferExact: Boolean = true
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(
        val release: UpdateRelease,
        val summary: UpdateSummary?,
        val canDelta: Boolean,
        val whyNot: String?
    ) : UpdateState
    data class Downloading(
        val version: String,
        val done: Int,
        val total: Int,
        val bytesDone: Long,
        val bytesTotal: Long
    ) : UpdateState
    data class Ready(val version: String, val note: String? = null, val deferred: Boolean = false) : UpdateState
    data object Applying : UpdateState
    data class Failed(val message: String, val canRetry: Boolean) : UpdateState
}

/**
 * In-app delta auto-updater for Lucense Mixer: checks GitHub Releases, computes changed files
 * against the local manifest, fetches only those entries via HTTP Range requests, verifies
 * CRC-32 & SHA-256, and hands off atomic swap + restart to the detached helper.
 */
class UpdateController(
    private val scope: CoroutineScope,
    private val currentVersion: String,
    private val layout: InstallLayout? = InstallLayout.detect(version = currentVersion),
    private val updatesRoot: File = defaultUpdatesDir(),
    private val http: UpdateHttp = UpdateHttp(),
    private val releasesUrl: String = MixerUpdates.RELEASES_URL,
    private val findProgram: (String) -> File? = UpdateApplier::findOnPath,
    private val exitApp: () -> Unit = {},
    private val helperEnvironment: Map<String, String> = emptyMap(),
    private val pid: Long = ProcessHandle.current().pid(),
    private val now: () -> Long = System::currentTimeMillis
) {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set
    var release by mutableStateOf<UpdateRelease?>(null)
        private set
    var note by mutableStateOf<String?>(null)
        private set
    var needsAdmin by mutableStateOf(false)
        private set
    var lastResultOk by mutableStateOf<Boolean?>(null)
        private set

    private val stager = UpdateStager(updatesRoot)
    private var plan: UpdatePlan? = null
    private var job: Job? = null
    private var transfer: List<Long>? = null
    private var applyWhenReady = false

    val resultFile: File get() = File(updatesRoot, RESULT)
    val canUpdateInPlace: Boolean get() = layout != null
    val newer: Boolean get() = release?.let { MixerUpdates.isNewer(it.version, currentVersion) } == true

    fun check(onDone: (UpdateRelease?) -> Unit = {}) {
        if (state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Applying) return
        state = UpdateState.Checking
        job = scope.launch {
            val found = try {
                withContext(Dispatchers.IO) {
                    http.getText(releasesUrl, MAX_RELEASES_BYTES, "application/vnd.github+json")?.let(UpdateRelease::parse)
                }
            } catch (e: CancellationException) {
                state = UpdateState.Idle
                throw e
            } catch (_: IOException) {
                null
            }
            if (found == null) {
                note = "Could not reach GitHub."
                state = UpdateState.Idle
                onDone(null)
                return@launch
            }
            release = found
            if (!MixerUpdates.isNewer(found.version, currentVersion)) {
                note = "Up to date."
                plan = null
                state = UpdateState.Idle
                withContext(Dispatchers.IO) { cleanStaging(keep = null) }
                onDone(found)
                return@launch
            }
            note = "Version ${found.version} is out."
            onDone(found)
            try {
                prepare(found)
            } catch (e: CancellationException) {
                plan = null
                state = UpdateState.Idle
                throw e
            }
        }
    }

    private suspend fun prepare(found: UpdateRelease) {
        val layout = layout
        if (layout == null) {
            state = UpdateState.Available(found, null, false, "This copy wasn't installed by an installer — download from Releases.")
            return
        }
        val manifestAsset = found.manifestFor(layout.platform)
        if (manifestAsset == null) {
            state = UpdateState.Available(found, null, false, "This release has no delta update files for ${layout.platform}.")
            return
        }
        state = UpdateState.Available(found, null, true, null)
        transfer = null
        try {
            val made = withContext(Dispatchers.IO) {
                val text = http.getText(manifestAsset.url, UpdateManifest.MAX_BYTES)
                    ?: throw UpdateException("Couldn't download the update manifest.")
                val manifest = UpdateManifest.fromJson(text)
                checkManifest(manifest, found, layout)
                if (found.asset(manifest.zip) == null) throw UpdateException("The release has no ${manifest.zip}.")
                UpdatePlanner.plan(manifest, layout)
            }
            if (made.isEmpty) {
                plan = null
                state = UpdateState.Available(found, null, false, "Installed files already match ${found.version}.")
                return
            }
            plan = made
            val complete = withContext(Dispatchers.IO) {
                cleanStaging(keep = made.version)
                stager.isComplete(made)
            }
            needsAdmin = withContext(Dispatchers.IO) { UpdateApplier.elevation(layout, made, findProgram) !is Elevation.None }
            if (!complete) transfer = compressedSizesOf(found, made)
            state = if (complete) UpdateState.Ready(made.version) else UpdateState.Available(found, summaryOf(made), true, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            plan = null
            state = UpdateState.Available(found, null, false, e.message ?: "Couldn't read update manifest.")
        }
    }

    private suspend fun compressedSizesOf(found: UpdateRelease, made: UpdatePlan): List<Long>? {
        val asset = found.asset(made.manifest.zip) ?: return null
        return try {
            withContext(Dispatchers.IO) {
                val zip = ZipOverHttp(http.Ranged(asset.url))
                zip.open()
                UpdateTransfer.compressedSizes(made, zip)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun checkManifest(manifest: UpdateManifest, found: UpdateRelease, layout: InstallLayout) {
        if (manifest.version != found.version) throw ManifestException("Update list is for ${manifest.version}, not ${found.version}.")
        if (!MixerUpdates.isNewer(manifest.version, currentVersion)) throw ManifestException("Update list isn't newer than this version.")
        if (manifest.platform != layout.platform) throw ManifestException("Update list is for ${manifest.platform}.")
    }

    fun download() {
        val available = state as? UpdateState.Available ?: return
        val made = plan ?: return
        val layout = layout ?: return
        if (!available.canDelta) return
        val zipAsset = available.release.asset(made.manifest.zip) ?: return
        val sizes = transfer
        val shownTotal = sizes?.sum() ?: made.bytes
        state = UpdateState.Downloading(made.version, 0, made.toFetch.size, 0, shownTotal)
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val zip = ZipOverHttp(http.Ranged(zipAsset.url))
                    zip.open()
                    var lastReport = 0L
                    stager.stage(made, zip, layout.root) { p ->
                        val at = now()
                        if (at - lastReport >= 100 || p.filesDone == p.filesTotal) {
                            lastReport = at
                            val shown = if (sizes == null) p.bytesDone else UpdateTransfer.shown(made, sizes, p.bytesDone)
                            state = UpdateState.Downloading(made.version, p.filesDone, p.filesTotal, shown, shownTotal)
                        }
                    }
                    if (!stager.isComplete(made)) throw UpdateException("Downloaded files failed verification.")
                }
                state = UpdateState.Ready(made.version)
                if (applyWhenReady) {
                    applyWhenReady = false
                    applyAndRestart()
                }
            } catch (e: CancellationException) {
                applyWhenReady = false
                state = UpdateState.Available(available.release, summaryOf(made), true, null)
                throw e
            } catch (e: RangesUnsupportedException) {
                applyWhenReady = false
                state = UpdateState.Failed(e.message ?: "ranges unsupported", canRetry = false)
            } catch (e: Exception) {
                applyWhenReady = false
                state = UpdateState.Failed(e.message ?: "The download failed.", canRetry = true)
            }
        }
    }

    fun cancel() { job?.cancel() }

    fun later() {
        val ready = state as? UpdateState.Ready ?: return
        state = ready.copy(deferred = true, note = null)
    }

    fun retry() {
        val made = plan
        val found = release
        if (made == null || found == null) {
            state = UpdateState.Idle
            check()
            return
        }
        job = scope.launch {
            val complete = withContext(Dispatchers.IO) { stager.isComplete(made) }
            state = if (complete) UpdateState.Ready(made.version) else UpdateState.Available(found, summaryOf(made), true, null)
            if (!complete) download()
            else if (applyWhenReady) {
                applyWhenReady = false
                applyAndRestart()
            }
        }
    }

    fun updateNow() {
        when (val cur = state) {
            is UpdateState.Ready -> applyAndRestart()
            is UpdateState.Available -> {
                applyWhenReady = true
                download()
                if (state !is UpdateState.Downloading) applyWhenReady = false
            }
            is UpdateState.Failed -> if (cur.canRetry && plan != null) {
                applyWhenReady = true
                retry()
            }
            else -> Unit
        }
    }

    fun startupCheck(enabled: Boolean, onDone: (UpdateRelease?) -> Unit = {}): Boolean {
        if (!enabled) return false
        check(onDone)
        return true
    }

    fun applyAndRestart() {
        val ready = state as? UpdateState.Ready ?: return
        val made = plan ?: return
        val layout = layout ?: return
        state = UpdateState.Applying
        job = scope.launch {
            val outcome = try {
                withContext(Dispatchers.IO) { startHelper(made, layout) }
            } catch (e: CancellationException) {
                state = ready
                throw e
            } catch (e: Exception) {
                HelperStart.Failed(e.message ?: "The update helper couldn't be started.")
            }
            when (outcome) {
                HelperStart.Ready -> exitApp()
                HelperStart.Cancelled -> state = UpdateState.Ready(made.version, note = "Update cancelled.")
                is HelperStart.Failed -> state = UpdateState.Failed(outcome.message, canRetry = true)
            }
        }
    }

    private suspend fun startHelper(made: UpdatePlan, layout: InstallLayout): HelperStart {
        if (!stager.isComplete(made)) throw UpdateException("Staged files changed; please download again.")
        val elevation = UpdateApplier.elevation(layout, made, findProgram)
        if (elevation is Elevation.Impossible) return HelperStart.Failed(elevation.reason)
        val staging = stager.folder(made.version)
        val script = if (layout.windows && elevation == Elevation.None) UpdateApplier.writeScript(staging) else null
        val planFile = UpdateApplier.writePlan(made, staging)
        resultFile.delete()
        val request = HelperRequest(
            pid = pid,
            root = layout.root,
            staging = staging,
            version = made.version,
            plan = planFile,
            result = resultFile,
            launcher = layout.launcherPath,
            windows = layout.windows,
            elevation = elevation,
            script = script
        )
        val command = UpdateApplier.command(request, setsid = if (layout.windows) null else findProgram("setsid"))
        val process = UpdateApplier.start(command, staging, helperEnvironment + UpdateApplier.environment(request))
        val timeout = if (elevation == Elevation.None) 30_000L else 5 * 60_000L
        return UpdateApplier.awaitStart(process, staging, timeout)
    }

    fun startup(): String? {
        val result = UpdateApplier.readResult(resultFile)
        val message = result?.let {
            if (it.ok) UpdateText.updated(it.version) else UpdateText.rolledBack(it.version, it.error ?: "no reason given")
        }
        if (resultFile.exists()) {
            result?.version?.takeIf(UpdateManifest::isVersion)?.let { v ->
                File(updatesRoot, "$v/${UpdateApplier.LOG}").takeIf { it.isFile }?.let { log ->
                    runCatching { log.copyTo(File(updatesRoot, LAST_LOG), overwrite = true) }
                }
            }
            resultFile.delete()
        }
        if (message != null) note = message
        lastResultOk = result?.ok
        cleanStaging(keep = null, onlyOld = true)
        return message
    }

    fun cleanStaging(keep: String?, onlyOld: Boolean = false) {
        val week = 7L * 24 * 60 * 60 * 1000
        updatesRoot.listFiles().orEmpty().filter { it.isDirectory }.forEach { folder ->
            val name = folder.name
            val stale = now() - folder.lastModified() > week
            val overtaken = !UpdateManifest.isVersion(name) || !MixerUpdates.isNewer(name, currentVersion)
            val remove = when {
                stale -> true
                onlyOld -> overtaken
                else -> name != keep
            }
            if (remove) deleteTree(folder.toPath())
        }
    }

    private fun summaryOf(made: UpdatePlan): UpdateSummary {
        val sizes = transfer
        return UpdateSummary(made.toFetch.size, made.bytes, made.stale.size, sizes?.sum() ?: made.bytes, sizes != null)
    }

    companion object {
        const val RESULT = "result.json"
        const val LAST_LOG = "last-update.log"
        private const val MAX_RELEASES_BYTES = 4 * 1024 * 1024

        fun defaultUpdatesDir(): File {
            val os = System.getProperty("os.name").orEmpty()
            return if (os.startsWith("Windows")) {
                val base = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                    ?: File(System.getProperty("user.home"), "AppData/Local").path
                File(base, "Lucense-Mixer/update")
            } else {
                val base = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                    ?: File(System.getProperty("user.home"), ".local/share").path
                File(base, "Lucense-Mixer/update")
            }
        }

        fun deleteTree(root: Path) {
            if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return
            runCatching {
                Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        Files.deleteIfExists(file)
                        return FileVisitResult.CONTINUE
                    }
                    override fun visitFileFailed(file: Path, exc: IOException) = FileVisitResult.CONTINUE
                    override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                        runCatching { Files.deleteIfExists(dir) }
                        return FileVisitResult.CONTINUE
                    }
                })
            }
        }
    }
}
