package com.lucense.mixer.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal fun shouldAnnounce(
    settingOn: Boolean,
    skippedVersion: String,
    state: UpdateState,
    alreadyShownThisLaunch: Boolean,
    isMainWindow: Boolean = true
): Boolean {
    if (!settingOn || alreadyShownThisLaunch || !isMainWindow) return false
    val version = announceableVersion(state) ?: return false
    return !isSkipped(version, skippedVersion)
}

internal fun announceableVersion(state: UpdateState): String? = when (state) {
    is UpdateState.Available -> state.release.version.takeIf { state.canDelta && state.summary != null }
    is UpdateState.Ready -> state.version.takeIf { !state.deferred && state.note == null }
    else -> null
}

internal fun isSkipped(version: String, skipped: String): Boolean =
    UpdateManifest.isVersion(skipped) && !MixerUpdates.isNewer(version, skipped)

sealed interface NoticeView {
    data object Hidden : NoticeView
    data class Offer(val version: String, val size: String, val needsAdmin: Boolean, val downloaded: Boolean) : NoticeView
    data class Progress(val text: String, val fraction: Float?) : NoticeView
    data object Installing : NoticeView
    data object Cancelled : NoticeView
    data class Failed(val message: String, val canRetry: Boolean = true) : NoticeView
    data class Result(val message: String, val ok: Boolean) : NoticeView
}

internal fun offerLine(offer: NoticeView.Offer): String {
    val first = if (offer.downloaded) "Already downloaded." else "Delta update: ${offer.size}."
    val password = if (offer.needsAdmin) " You'll be asked for your password once." else ""
    return "$first Installs in place and restarts Lucense Mixer.$password"
}

class UpdateNotice(
    private val updater: UpdateController,
    private val settingOn: () -> Boolean,
    private val skippedVersion: () -> String,
    private val saveSkipped: (String) -> Unit
) {
    var armed by mutableStateOf(false)
        private set
    var announced by mutableStateOf<String?>(null)
        private set

    private var hidden by mutableStateOf(false)
    private var engaged by mutableStateOf(false)
    private var result by mutableStateOf<NoticeView.Result?>(null)

    fun launchLookup(): Boolean {
        armed = settingOn()
        val looked = updater.startupCheck(armed) { if (!updater.newer) armed = false }
        if (!looked) armed = false
        return looked
    }

    fun evaluate(isMainWindow: Boolean = true) {
        if (!armed) return
        val state = updater.state
        if (state is UpdateState.Downloading || state is UpdateState.Applying || state is UpdateState.Failed) {
            armed = false
            return
        }
        if (shouldAnnounce(settingOn(), skippedVersion(), state, announced != null, isMainWindow)) {
            announced = announceableVersion(state)
            armed = false
        }
    }

    fun view(): NoticeView {
        result?.let { return it }
        val version = announced ?: return NoticeView.Hidden
        if (hidden) return NoticeView.Hidden
        val state = updater.state
        if (engaged) {
            when (state) {
                is UpdateState.Downloading -> return NoticeView.Progress(
                    UpdateText.downloading(state.done, state.total, state.bytesDone, state.bytesTotal),
                    if (state.bytesTotal > 0) state.bytesDone.toFloat() / state.bytesTotal else null
                )
                is UpdateState.Ready -> return if (state.note != null) NoticeView.Cancelled else NoticeView.Installing
                UpdateState.Applying -> return NoticeView.Installing
                is UpdateState.Failed -> return NoticeView.Failed(state.message, state.canRetry)
                else -> Unit
            }
        }
        if (!settingOn()) return NoticeView.Hidden
        val size = when (state) {
            is UpdateState.Available -> state.summary?.let { UpdateText.transfer(it.transferBytes, it.transferExact) }
            else -> ""
        } ?: return NoticeView.Hidden
        return when {
            state is UpdateState.Available && state.canDelta && state.release.version == version ->
                NoticeView.Offer(version, size, updater.needsAdmin, downloaded = false)
            state is UpdateState.Ready && !state.deferred && state.note == null && state.version == version ->
                NoticeView.Offer(version, size, updater.needsAdmin, downloaded = true)
            else -> NoticeView.Hidden
        }
    }

    fun updateNow() {
        engaged = true
        updater.updateNow()
    }

    fun later() { hidden = true }

    fun skip() {
        announced?.let(saveSkipped)
        hidden = true
    }

    fun cancel() {
        engaged = false
        updater.cancel()
    }

    fun notNow() {
        updater.later()
        hidden = true
    }

    fun showResult(message: String, ok: Boolean) { result = NoticeView.Result(message, ok) }
    fun dismissResult() { result = null }
}
