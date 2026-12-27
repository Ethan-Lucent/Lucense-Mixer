package com.lucense.mixer.update

internal object UpdateTransfer {
    fun compressedSizes(plan: UpdatePlan, zip: ZipOverHttp): List<Long>? =
        plan.toFetch.map { zip.entries[plan.manifest.prefix + it.path]?.compressedSize ?: return null }

    fun shown(plan: UpdatePlan, compressed: List<Long>, installedDone: Long): Long {
        var left = installedDone
        var sum = 0L
        for ((index, file) in plan.toFetch.withIndex()) {
            if (left <= 0) break
            if (left >= file.size) {
                sum += compressed[index]
                left -= file.size
            } else {
                sum += (compressed[index].toDouble() * left / file.size).toLong()
                left = 0
            }
        }
        return sum
    }
}
