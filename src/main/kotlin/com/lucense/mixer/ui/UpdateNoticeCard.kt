package com.lucense.mixer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.update.MixerUpdates
import com.lucense.mixer.update.NoticeView
import com.lucense.mixer.update.UpdateController
import com.lucense.mixer.update.UpdateNotice
import com.lucense.mixer.update.offerLine
import kotlinx.coroutines.delay

internal const val NOTICE_RESULT_MS = 8_000L

@Composable
fun UpdateNoticeHost(
    updater: UpdateController,
    notice: UpdateNotice,
    palette: MixerPalette,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state = updater.state
    LaunchedEffect(state, notice.armed) {
        notice.evaluate(isMainWindow = true)
    }

    val view = notice.view()
    LaunchedEffect(view) {
        if (view is NoticeView.Result) {
            delay(NOTICE_RESULT_MS)
            notice.dismissResult()
        }
    }

    AnimatedVisibility(
        visible = view != NoticeView.Hidden,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        UpdateNoticeCard(
            view = view,
            palette = palette,
            onUpdate = notice::updateNow,
            onLater = notice::later,
            onSkip = notice::skip,
            onCancel = notice::cancel,
            onTryAgain = notice::updateNow,
            onNotNow = notice::notNow,
            onOpenReleases = { onOpenUrl(updater.release?.page ?: MixerUpdates.RELEASES_PAGE) },
            onDismiss = notice::dismissResult
        )
    }
}

@Composable
private fun UpdateNoticeCard(
    view: NoticeView,
    palette: MixerPalette,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
    onCancel: () -> Unit,
    onTryAgain: () -> Unit,
    onNotNow: () -> Unit,
    onOpenReleases: () -> Unit,
    onDismiss: () -> Unit
) {
    if (view == NoticeView.Hidden) return
    val tint = when {
        view is NoticeView.Result && view.ok -> palette.ok.copy(alpha = 0.14f)
        view is NoticeView.Result || view is NoticeView.Failed -> palette.danger.copy(alpha = 0.14f)
        else -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .width(400.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceRaised)
            .background(tint)
            .border(1.dp, palette.lineStrong, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        when (view) {
            NoticeView.Hidden -> Unit
            is NoticeView.Offer -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Lucense Mixer ${view.version} is ready", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(offerLine(view), color = palette.textDim, fontSize = 11.5.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NoticeBtn("Update now", primary = true, palette = palette, onClick = onUpdate)
                    NoticeBtn("Later", primary = false, palette = palette, onClick = onLater)
                    NoticeBtn("Skip", primary = false, palette = palette, onClick = onSkip)
                }
            }
            is NoticeView.Progress -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(view.text, color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    NoticeBtn("Cancel", primary = false, palette = palette, onClick = onCancel)
                }
                if (view.fraction != null) {
                    LinearProgressIndicator(
                        progress = { view.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = palette.accent,
                        trackColor = palette.bg
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = palette.accent,
                        trackColor = palette.bg
                    )
                }
            }
            NoticeView.Installing -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Installing… Lucense Mixer will restart", color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = palette.accent,
                    trackColor = palette.bg
                )
            }
            NoticeView.Cancelled -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Update cancelled", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("The downloaded update is saved for when you're ready.", color = palette.textDim, fontSize = 11.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoticeBtn("Try again", primary = true, palette = palette, onClick = onTryAgain)
                    NoticeBtn("Not now", primary = false, palette = palette, onClick = onNotNow)
                }
            }
            is NoticeView.Failed -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Update didn't finish", color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(view.message, color = palette.textDim, fontSize = 11.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (view.canRetry) NoticeBtn("Try again", primary = true, palette = palette, onClick = onTryAgain)
                    NoticeBtn("Releases page", primary = false, palette = palette, onClick = onOpenReleases)
                }
            }
            is NoticeView.Result -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(view.message, color = palette.text, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(24.dp).clip(CircleShape).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = palette.textDim, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun NoticeBtn(label: String, primary: Boolean, palette: MixerPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (primary) palette.accent else palette.bg)
            .border(1.dp, if (primary) palette.accent else palette.lineStrong, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            label,
            color = if (primary) palette.accentInk else palette.text,
            fontSize = 11.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}
