package com.lucense.mixer.update

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One file of the app image, as the release manifest lists it. */
data class ManifestFile(
    val path: String,
    val size: Long,
    val sha256: String,
    val exec: Boolean
)

class ManifestException(message: String) : Exception(message)

/**
 * Per-file manifest of a release's app image (`Lucense-Mixer-<version>-<platform>-manifest.json`).
 */
data class UpdateManifest(
    val version: String,
    val platform: String,
    val zip: String,
    val prefix: String,
    val files: List<ManifestFile>
) {
    fun toJson(): String = JSONObject()
        .put("version", version)
        .put("platform", platform)
        .put("zip", zip)
        .put("prefix", prefix)
        .put("files", JSONArray().also { array ->
            files.forEach {
                array.put(
                    JSONObject()
                        .put("path", it.path)
                        .put("size", it.size)
                        .put("sha256", it.sha256)
                        .put("exec", it.exec)
                )
            }
        })
        .toString()

    companion object {
        const val MAX_BYTES = 2 * 1024 * 1024
        const val MAX_FILES = 5_000
        val PLATFORMS = setOf("linux-x64", "windows-x64")

        private val HEX64 = Regex("[0-9a-f]{64}")
        private const val FORBIDDEN = "\\:*?\"<>|"

        fun isSafePath(path: String): Boolean {
            if (path.isEmpty() || path.length > 1024) return false
            if (path.startsWith("/") || path.endsWith("/")) return false
            if (path.any { it < ' ' || it == '\u007f' || it in FORBIDDEN }) return false
            return path.split('/').all { part ->
                part.isNotEmpty() && part != "." && part != ".." && part.length <= 255 &&
                    !part.endsWith(".") && !part.endsWith(" ")
            }
        }

        fun isVersion(text: String): Boolean = MixerUpdates.isVersion(text)

        fun fromJson(text: String): UpdateManifest {
            if (text.length > MAX_BYTES) throw ManifestException("The update list is too large.")
            val root = try {
                JSONObject(text)
            } catch (e: JSONException) {
                throw ManifestException("The update list isn't valid: ${e.message}")
            }
            val version = root.optString("version")
            if (!isVersion(version)) throw ManifestException("The update list has no proper version number.")
            val platform = root.optString("platform")
            if (platform !in PLATFORMS) throw ManifestException("The update list is for an unknown system: $platform")
            val zip = root.optString("zip")
            if (zip.isEmpty() || !isSafePath(zip) || '/' in zip || !zip.endsWith(".zip")) {
                throw ManifestException("The update list names no proper zip.")
            }
            val prefix = root.optString("prefix", "")
            if (prefix.isNotEmpty() && !(prefix.endsWith("/") && isSafePath(prefix.dropLast(1)))) {
                throw ManifestException("The update list has a bad folder prefix.")
            }
            val array = root.optJSONArray("files") ?: throw ManifestException("The update list has no files.")
            if (array.length() == 0) throw ManifestException("The update list has no files.")
            if (array.length() > MAX_FILES) throw ManifestException("The update list has too many files.")
            val seen = HashSet<String>()
            val files = (0 until array.length()).map { index ->
                val entry = array.optJSONObject(index) ?: throw ManifestException("Entry $index of the update list is broken.")
                val path = entry.optString("path")
                if (!isSafePath(path)) throw ManifestException("The update list has an unsafe path: ${path.take(80)}")
                if (!seen.add(path.lowercase())) throw ManifestException("The update list names $path twice.")
                val size = entry.optLong("size", -1)
                if (size < 0 || size > 4L * 1024 * 1024 * 1024) throw ManifestException("The update list has a bad size for $path.")
                val sha = entry.optString("sha256").lowercase()
                if (!HEX64.matches(sha)) throw ManifestException("The update list has a bad checksum for $path.")
                ManifestFile(path, size, sha, entry.optBoolean("exec", false))
            }
            return UpdateManifest(version, platform, zip, prefix, files)
        }
    }
}
