package com.lucense.mixer.update

import org.json.JSONArray

/** One file attached to a GitHub release. */
data class ReleaseAsset(val name: String, val url: String, val size: Long)

/** The newest release on GitHub, with what it carries for an in-place delta update. */
data class UpdateRelease(
    val version: String,
    val page: String,
    val assets: List<ReleaseAsset>
) {
    fun asset(name: String): ReleaseAsset? = assets.firstOrNull { it.name == name }

    /** `Lucense-Mixer-<version>-<platform>-manifest.json`. */
    fun manifestFor(platform: String): ReleaseAsset? =
        asset("Lucense-Mixer-$version-$platform-manifest.json")

    companion object {
        private val TAG = Regex("""v?([0-9]+(?:\.[0-9]+){1,3}(?:-[A-Za-z0-9]+(?:\.[A-Za-z0-9]+)*)?)""")

        /**
         * First non-draft release in GitHub's releases list (includes pre-releases,
         * which `/releases/latest` omits).
         */
        fun parse(body: String): UpdateRelease? = runCatching {
            val releases = JSONArray(body)
            for (i in 0 until releases.length()) {
                val release = releases.optJSONObject(i) ?: continue
                if (release.optBoolean("draft", false)) continue
                val version = TAG.matchEntire(release.optString("tag_name").trim())
                    ?.groupValues?.get(1) ?: continue
                val page = release.optString("html_url")
                    .takeIf { it.startsWith("https://github.com/") }
                    ?: "https://github.com/${MixerUpdates.REPOSITORY}/releases"
                val list = release.optJSONArray("assets") ?: JSONArray()
                val assets = (0 until list.length()).mapNotNull { index ->
                    val asset = list.optJSONObject(index) ?: return@mapNotNull null
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.isEmpty() || url.isEmpty()) null
                    else ReleaseAsset(name, url, asset.optLong("size", -1L))
                }
                return@runCatching UpdateRelease(version, page, assets)
            }
            null
        }.getOrNull()
    }
}

object MixerUpdates {
    const val REPOSITORY = "Ethan-Lucent/Lucense-Mixer"
    const val RELEASES_URL = "https://api.github.com/repos/$REPOSITORY/releases?per_page=8"
    const val RELEASES_PAGE = "https://github.com/$REPOSITORY/releases"
    const val USER_AGENT = "Lucense-Mixer-Updater/1.0"

    private val VERSION_REGEX =
        Regex("""[0-9]+(?:\.[0-9]+){1,3}(?:-[A-Za-z0-9]+(?:\.[A-Za-z0-9]+)*)?""")

    fun isVersion(text: String): Boolean = VERSION_REGEX.matches(text)

    /**
     * SemVer-aware comparison supporting both numeric (`0.4.0`) and pre-release (`0.4.0-alpha.2`).
     * Stable > pre-release for the same numeric core; pre-release identifiers compare numerically
     * when both are integers (`alpha.2 > alpha.1`) and lexicographically otherwise (`beta > alpha`).
     */
    fun isNewer(candidate: String, current: String): Boolean {
        if (!isVersion(candidate) || !isVersion(current)) return false
        val cParts = candidate.split("-", limit = 2)
        val oParts = current.split("-", limit = 2)
        val theirs = cParts[0].split(".").mapNotNull { it.toIntOrNull() }
        val ours = oParts[0].split(".").mapNotNull { it.toIntOrNull() }
        if (theirs.isEmpty() || ours.isEmpty()) return false
        for (i in 0 until maxOf(theirs.size, ours.size)) {
            val a = theirs.getOrElse(i) { 0 }
            val b = ours.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        val cPre = cParts.getOrNull(1)
        val oPre = oParts.getOrNull(1)
        if (cPre == oPre) return false
        if (cPre == null) return true   // stable > prerelease
        if (oPre == null) return false  // prerelease < stable
        val ca = cPre.split(".")
        val oa = oPre.split(".")
        for (i in 0 until maxOf(ca.size, oa.size)) {
            val a = ca.getOrNull(i) ?: return false
            val b = oa.getOrNull(i) ?: return true
            val ai = a.toIntOrNull()
            val bi = b.toIntOrNull()
            if (ai != null && bi != null) {
                if (ai != bi) return ai > bi
            } else {
                val cmp = a.compareTo(b)
                if (cmp != 0) return cmp > 0
            }
        }
        return false
    }
}
