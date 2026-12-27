package com.lucense.mixer.update

import java.io.File
import java.nio.file.Files

/**
 * Detects the jpackage install root for Lucense-Mixer:
 *  - Linux (.deb/.rpm/.tar.gz): `<root>/lib/app/resources` -> root `<root>`, launcher `bin/Lucense-Mixer`, jars `lib/app`.
 *  - Windows (.msi/.zip): `<root>\app\resources` -> root `<root>`, launcher `Lucense-Mixer.exe`, jars `app`.
 */
class InstallLayout(
    val root: File,
    val launcher: File,
    val windows: Boolean,
    val version: String
) {
    val appDir: String get() = if (windows) "app" else "lib/app"
    val platform: String get() = if (windows) "windows-x64" else "linux-x64"
    val launcherPath: String get() = if (windows) "Lucense-Mixer.exe" else "bin/Lucense-Mixer"

    fun file(path: String): File = File(root, path)

    fun isWritable(paths: Collection<String>): Boolean {
        val folders = LinkedHashSet<File>()
        folders += root
        for (path in paths) {
            val f = file(path)
            if (f.exists() && !Files.isWritable(f.toPath())) return false
            var folder = f.parentFile
            while (folder != null && !folder.isDirectory) folder = folder.parentFile
            if (folder == null) return false
            folders += folder
        }
        return folders.all { probe(it) }
    }

    private fun probe(folder: File): Boolean = runCatching {
        val made = Files.createTempFile(folder.toPath(), ".lucense-probe", ".tmp")
        Files.deleteIfExists(made)
        true
    }.getOrDefault(false)

    companion object {
        fun detect(
            resourcesDir: String? = System.getProperty("compose.application.resources.dir"),
            version: String? = System.getProperty("lucense.mixer.version"),
            osName: String = System.getProperty("os.name").orEmpty(),
            arch: String = System.getProperty("os.arch").orEmpty()
        ): InstallLayout? {
            if (resourcesDir.isNullOrBlank()) return null
            if (version == null || !UpdateManifest.isVersion(version)) return null
            if (arch.lowercase() !in setOf("amd64", "x86_64", "x64")) return null
            val resources = File(resourcesDir).absoluteFile.normalize()
            val appDir = resources.parentFile ?: return null
            if (resources.name != "resources" || appDir.name != "app" || !File(appDir, "Lucense-Mixer.cfg").isFile) return null
            return when {
                osName.startsWith("Windows") -> {
                    val root = appDir.parentFile ?: return null
                    val launcher = File(root, "Lucense-Mixer.exe")
                    if (launcher.isFile) InstallLayout(root, launcher, windows = true, version = version) else null
                }
                osName.startsWith("Linux") -> {
                    val lib = appDir.parentFile ?: return null
                    if (lib.name != "lib") return null
                    val root = lib.parentFile ?: return null
                    val launcher = File(root, "bin/Lucense-Mixer")
                    if (launcher.isFile) InstallLayout(root, launcher, windows = false, version = version) else null
                }
                else -> null
            }
        }
    }
}
