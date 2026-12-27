package com.lucense.mixer.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

sealed interface Elevation {
    data object None : Elevation
    data class Pkexec(val program: File) : Elevation
    data object RunAs : Elevation
    data class Impossible(val reason: String) : Elevation
}

sealed interface HelperStart {
    data object Ready : HelperStart
    data object Cancelled : HelperStart
    data class Failed(val message: String) : HelperStart
}

data class ApplyResult(val ok: Boolean, val version: String, val error: String?)

data class HelperRequest(
    val pid: Long,
    val root: File,
    val staging: File,
    val version: String,
    val plan: File,
    val result: File,
    val launcher: String,
    val windows: Boolean,
    val elevation: Elevation,
    val script: File? = null,
    val token: String = UpdateApplier.newToken()
)

/**
 * Detached update applier sharing Lucense Desktop's security model:
 * elevated helpers always receive their script text in memory from the app jar,
 * never from the user-writable staging folder.
 */
object UpdateApplier {
    const val SH = "apply-update.sh"
    const val PS1 = "apply-update.ps1"
    const val ELEVATE_PS1 = "apply-update-elevate.ps1"
    const val PLAN = "apply-plan.tsv"
    const val STATE = "apply.state"
    const val LOG = "apply.log"
    const val SH_NAME = "apply-update"
    const val MAX_SH_BYTES = 100 * 1024
    const val MAX_WINDOWS_COMMAND_LINE = 32_000
    const val ELEVATED_ENV = "LUCENSE_UPDATE_ELEVATED"

    val POWERSHELL_OPTIONS = listOf("-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden")

    fun findOnPath(name: String): File? {
        val path = System.getenv("PATH").orEmpty()
        if (path.isBlank()) return null
        val sep = File.pathSeparator
        return path.split(sep).asSequence()
            .filter { it.isNotBlank() }
            .map { File(it, name) }
            .firstOrNull { it.isFile && it.canExecute() }
    }

    fun planText(plan: UpdatePlan): String = buildString {
        for (file in plan.toFetch) {
            require(UpdateManifest.isSafePath(file.path)) { "unsafe path" }
            append(file.path).append('\t').append(file.sha256).append('\t').append(if (file.exec) '1' else '0').append('\n')
        }
        for (path in plan.stale) {
            require(UpdateManifest.isSafePath(path) && path.endsWith(".jar", ignoreCase = true)) { "unsafe stale path" }
            append("stale\t").append(path).append('\n')
        }
    }

    fun touchedPaths(plan: UpdatePlan): List<String> = plan.toFetch.map { it.path } + plan.stale

    fun elevation(layout: InstallLayout, plan: UpdatePlan, findProgram: (String) -> File?): Elevation = when {
        layout.isWritable(touchedPaths(plan)) -> Elevation.None
        layout.windows -> Elevation.RunAs
        else -> findProgram("pkexec")?.let { Elevation.Pkexec(it) }
            ?: Elevation.Impossible("Updating needs administrator rights, and pkexec was not found: use the installer.")
    }

    fun checkArgument(value: String): String {
        require(value.isNotEmpty()) { "empty argument" }
        require(value.none { it < ' ' || it == '\u007f' || it == '"' }) { "unsafe character in argument" }
        require(!value.endsWith("\\")) { "trailing backslash in argument" }
        return value
    }

    fun arguments(request: HelperRequest): List<String> {
        val mode = when (request.elevation) {
            Elevation.None -> "run"
            is Elevation.Pkexec, Elevation.RunAs -> "run-elevated"
            is Elevation.Impossible -> throw IllegalArgumentException("no way to elevate")
        }
        require(UpdateManifest.isVersion(request.version)) { "bad version" }
        require(UpdateManifest.isSafePath(request.launcher)) { "bad launcher" }
        return listOf(
            mode,
            request.pid.toString(),
            request.root.absolutePath,
            request.staging.absolutePath,
            request.version,
            request.plan.absolutePath,
            request.result.absolutePath,
            request.launcher
        ).map(::checkArgument)
    }

    fun command(
        request: HelperRequest,
        setsid: File? = null,
        powershell: String = "powershell.exe",
        ids: () -> Pair<Long, Long> = ::userIds
    ): List<String> {
        val arguments = arguments(request)
        if (request.windows) {
            if (request.elevation == Elevation.RunAs) {
                val step = invocation(scriptText(ELEVATE_PS1), elevateArguments(request))
                return listOf(powershell) + POWERSHELL_OPTIONS + listOf("-EncodedCommand", encodeCommand(step))
            }
            val script = checkArgument(requireNotNull(request.script) { "no staged script" }.absolutePath)
            return listOf(powershell) + POWERSHELL_OPTIONS + listOf("-File", script) + arguments
        }
        val elevated = if (request.elevation is Elevation.Pkexec) {
            val (uid, gid) = ids()
            pkexecCommand(request, uid, gid)
        } else emptyList()
        return listOfNotNull(setsid?.absolutePath, "/bin/sh", "-c", scriptText(SH), SH_NAME) + arguments + elevated
    }

    fun pkexecCommand(request: HelperRequest, uid: Long, gid: Long): List<String> {
        val elevation = request.elevation as? Elevation.Pkexec ?: throw IllegalArgumentException("not a pkexec request")
        val arguments = arguments(request)
        return listOf(checkArgument(elevation.program.absolutePath), "/bin/sh", "-c", scriptText(SH), SH_NAME, "swap") +
            arguments.subList(1, 8) + listOf("-", uid.toString(), gid.toString())
    }

    fun environment(request: HelperRequest): Map<String, String> =
        if (request.windows && request.elevation == Elevation.RunAs) mapOf(ELEVATED_ENV to elevatedEncoded(request)) else emptyMap()

    fun elevatedEncoded(request: HelperRequest): String {
        val arguments = arguments(request)
        return encodeCommand(packedInvocation(scriptText(PS1), listOf("swap") + arguments.subList(1, 8) + checkToken(request.token)))
    }

    private fun elevateArguments(request: HelperRequest): List<String> {
        val arguments = arguments(request)
        return listOf(arguments[2], arguments[3], arguments[4], arguments[6], arguments[7], checkToken(request.token))
    }

    fun newToken(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private fun checkToken(token: String): String {
        require(Regex("[0-9a-f]{32}").matches(token)) { "bad token" }
        return token
    }

    fun encodeCommand(code: String): String = Base64.getEncoder().encodeToString(code.toByteArray(Charsets.UTF_16LE))

    fun invocation(script: String, arguments: List<String>): String =
        "& {\n" + compact(script) + "\n} " + arguments.joinToString(" ") { powershellLiteral(checkArgument(it)) }

    fun packedInvocation(script: String, arguments: List<String>): String {
        val packed = ByteArrayOutputStream()
        GZIPOutputStream(packed).use { it.write(compact(script).toByteArray(Charsets.UTF_8)) }
        val blob = Base64.getEncoder().encodeToString(packed.toByteArray())
        return "\$z = New-Object System.IO.Compression.GZipStream((New-Object System.IO.MemoryStream(, [System.Convert]::FromBase64String('$blob'))), " +
            "[System.IO.Compression.CompressionMode]::Decompress)\n" +
            "\$t = (New-Object System.IO.StreamReader(\$z, (New-Object System.Text.UTF8Encoding(\$false)))).ReadToEnd()\n" +
            "& ([scriptblock]::Create(\$t)) " + arguments.joinToString(" ") { powershellLiteral(checkArgument(it)) }
    }

    fun unpack(invocation: String): String {
        val blob = Regex("""FromBase64String\('([A-Za-z0-9+/=]+)'\)""").find(invocation)?.groupValues?.get(1)
            ?: throw IllegalArgumentException("not a packed invocation")
        return GZIPInputStream(Base64.getDecoder().decode(blob).inputStream()).use { String(it.readBytes(), Charsets.UTF_8) }
    }

    fun powershellLiteral(value: String): String {
        require(value.none { it in "\u2018\u2019\u201a\u201b" }) { "unsafe quote in argument" }
        return "'" + value.replace("'", "''") + "'"
    }

    fun compact(script: String): String =
        script.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.joinToString("\n")

    fun scriptText(name: String): String {
        val bytes = UpdateApplier::class.java.getResourceAsStream("/update/$name")?.use { it.readBytes() }
            ?: throw UpdateException("The update helper is missing from this build.")
        if (name == SH) check(bytes.size <= MAX_SH_BYTES) { "the update helper is too long to pass as one argument" }
        return String(bytes, Charsets.UTF_8)
    }

    fun userIds(): Pair<Long, Long> {
        val status = File("/proc/self/status").readLines()
        fun id(key: String) = status.first { it.startsWith("$key:") }.substringAfter(':').trim().split(Regex("\\s+")).first().toLong()
        return id("Uid") to id("Gid")
    }

    fun writeScript(staging: File): File {
        val target = File(staging, PS1)
        val temp = File(staging, "$PS1.tmp")
        temp.writeText(scriptText(PS1), Charsets.UTF_8)
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return target
    }

    fun writePlan(plan: UpdatePlan, staging: File): File {
        val target = File(staging, PLAN)
        target.writeText(planText(plan), Charsets.UTF_8)
        return target
    }

    fun start(command: List<String>, staging: File, environment: Map<String, String> = emptyMap()): Process {
        File(staging, STATE).delete()
        val log = File(staging, LOG)
        return ProcessBuilder(command)
            .directory(staging)
            .redirectInput(ProcessBuilder.Redirect.from(File(if (File.separatorChar == '\\') "NUL" else "/dev/null")))
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log))
            .redirectErrorStream(true)
            .also { it.environment().putAll(environment) }
            .start()
    }

    suspend fun awaitStart(process: Process, staging: File, timeoutMs: Long): HelperStart = withContext(Dispatchers.IO) {
        watch(process, staging, timeoutMs)
    }

    private suspend fun watch(process: Process, staging: File, timeoutMs: Long): HelperStart {
        val state = File(staging, STATE)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            when (state.takeIf { it.isFile }?.readText()?.trim()) {
                "ready" -> return HelperStart.Ready
                "cancelled" -> return HelperStart.Cancelled
                "denied" -> return HelperStart.Failed("Lucense Mixer didn't get administrator rights: use the installer.")
                "failed" -> return HelperStart.Failed("The update helper stopped: ${lastLogLine(staging)}")
            }
            if (!process.isAlive) {
                if (state.isFile) continue
                return HelperStart.Failed("The update helper stopped: ${lastLogLine(staging)}")
            }
            if (System.currentTimeMillis() > deadline) {
                process.descendants().forEach { it.destroy() }
                process.destroy()
                return HelperStart.Failed("The update helper didn't start in time.")
            }
            delay(150)
        }
    }

    private fun lastLogLine(staging: File): String = runCatching {
        staging.listFiles().orEmpty()
            .filter { it.name.startsWith("apply") && it.name.endsWith(".log") && it.length() > 0 }
            .maxByOrNull { it.lastModified() }
            ?.readLines()?.lastOrNull { it.isNotBlank() }
    }.getOrNull()?.substringAfter("apply-update: ")?.take(300) ?: "no reason given"

    fun readResult(file: File): ApplyResult? = runCatching {
        if (!file.isFile || file.length() > 64 * 1024) return null
        val json = JSONObject(file.readText())
        ApplyResult(json.getBoolean("ok"), json.optString("version"), json.optString("error").ifBlank { null })
    }.getOrNull()
}
