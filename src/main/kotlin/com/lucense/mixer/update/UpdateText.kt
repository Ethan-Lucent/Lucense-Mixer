package com.lucense.mixer.update

import java.util.Locale

object UpdateText {
    fun size(bytes: Long): String {
        val b = bytes.coerceAtLeast(0)
        return when {
            b < 1_000 -> "$b bytes"
            b < 999_500 -> "${(b + 500) / 1_000} KB"
            b < 999_950_000 -> String.format(Locale.ROOT, "%.1f MB", b / 1_000_000.0)
            else -> String.format(Locale.ROOT, "%.1f GB", b / 1_000_000_000.0)
        }
    }

    fun downloading(filesDone: Int, filesTotal: Int, bytesDone: Long, bytesTotal: Long): String {
        val current = (filesDone + 1).coerceAtMost(filesTotal).coerceAtLeast(if (filesTotal == 0) 0 else 1)
        val files = if (filesTotal == 1) "1 file" else "$current of $filesTotal files"
        val total = size(bytesTotal)
        val unit = total.substringAfter(' ')
        val done = size(bytesDone).let { if (it.substringAfter(' ') == unit) it.substringBefore(' ') else it }
        return "Downloading $files ($done of $total)"
    }

    fun transfer(bytes: Long, exact: Boolean = true): String = if (exact) size(bytes) else "up to ${size(bytes)}"

    fun updateButton(version: String, bytes: Long, exact: Boolean = true): String =
        "Update to $version (${transfer(bytes, exact)})"

    fun updated(version: String) = "Updated to $version."

    fun rolledBack(version: String, error: String) =
        "The update to $version didn't work, and your previous version was restored: $error"
}
