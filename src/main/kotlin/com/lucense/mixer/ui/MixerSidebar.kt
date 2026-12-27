package com.lucense.mixer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.AppPage
import com.lucense.mixer.audio.MixerTrack
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.SFX_PRESETS

private data class NavEntry(val page: AppPage, val icon: ImageVector)

private val SIDEBAR_NAV = listOf(
    NavEntry(AppPage.HOME, Icons.Rounded.Home),
    NavEntry(AppPage.VOICE, Icons.Rounded.ContentCut),
    NavEntry(AppPage.SFX, Icons.Rounded.AutoAwesome),
    NavEntry(AppPage.MIXER, Icons.Rounded.Tune),
    NavEntry(AppPage.MASTER, Icons.Rounded.GraphicEq),
    NavEntry(AppPage.EXPORT, Icons.Rounded.Download)
)

/**
 * Persistent left navigation rail styled after Lucense Desktop's NavigationRail:
 * accent dot + title, rounded active pill with 2.5 dp left indicator bar,
 * scrollable "Your tracks" quick list, and Easy/Pro + Settings footer.
 */
@Composable
fun MixerSidebar(
    state: MixerUiState,
    palette: MixerPalette,
    compact: Boolean,
    glassEnabled: Boolean = false,
    glassSeeThrough: Float = 0.5f,
    onSelectPage: (AppPage) -> Unit,
    onImportTracks: () -> Unit,
    onSelectTrack: (String) -> Unit
) {
    val totalClips = state.tracks.sumOf { it.clips.size }
    val paneShape = RoundedCornerShape(14.dp)
    val containerMod = if (glassEnabled) {
        val tintAlpha = glassPaneAlpha(glassSeeThrough, 0.54f)
        Modifier
            .width(if (compact) 62.dp else 212.dp)
            .fillMaxHeight()
            .clip(paneShape)
            .background(palette.sidebar.copy(alpha = tintAlpha))
            .border(1.dp, glassEdgeBrush(palette.isLight), paneShape)
    } else {
        Modifier
            .width(if (compact) 62.dp else 212.dp)
            .fillMaxHeight()
            .background(palette.sidebar)
    }

    Row(modifier = containerMod) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(top = 14.dp, bottom = 10.dp)
        ) {
            // Brand header (mirrors Lucense's accent dot + title)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .padding(horizontal = if (compact) 21.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(palette.accent))
                if (!compact) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Lucense Mixer",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.text,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Primary scrollable area: nav items + "Your tracks"
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                SIDEBAR_NAV.forEach { entry ->
                    val badge = when (entry.page) {
                        AppPage.VOICE -> if (totalClips > 0) totalClips.toString() else null
                        AppPage.SFX -> if (compact) null else SFX_PRESETS.size.toString()
                        AppPage.MIXER -> if (state.tracks.isNotEmpty()) state.tracks.size.toString() else null
                        else -> null
                    }
                    SidebarItem(
                        label = entry.page.label,
                        icon = entry.icon,
                        selected = state.activePage == entry.page,
                        badge = badge,
                        compact = compact,
                        palette = palette,
                        onClick = { onSelectPage(entry.page) }
                    )
                }

                if (!compact) {
                    SidebarDivider(palette)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Your tracks",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClick = onImportTracks),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Import tracks", tint = palette.textDim, modifier = Modifier.size(15.dp))
                        }
                    }

                    if (state.tracks.isEmpty()) {
                        Text(
                            "Drop audio or try a demo",
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                        )
                    } else {
                        state.tracks.forEach { track ->
                            SidebarTrackRow(
                                track = track,
                                selected = track.id == state.selectedTrackId && (state.activePage == AppPage.MIXER || state.activePage == AppPage.VOICE),
                                palette = palette,
                                onClick = {
                                    onSelectTrack(track.id)
                                    if (state.activePage != AppPage.VOICE && state.activePage != AppPage.MIXER) {
                                        onSelectPage(AppPage.MIXER)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            SidebarDivider(palette)

            // Settings + Easy/Pro mode footer (mirrors Lucense's RailSettingsFooter)
            SidebarSettingsFooter(
                proMode = state.proMode,
                selected = state.activePage == AppPage.SETTINGS,
                compact = compact,
                palette = palette,
                onClick = { onSelectPage(AppPage.SETTINGS) }
            )
        }

        // Right hairline divider (hidden when floating as a rounded glass pane)
        if (!glassEnabled) {
            Box(Modifier.width(1.dp).fillMaxHeight().background(palette.line))
        }
    }
}

@Composable
private fun SidebarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badge: String?,
    compact: Boolean,
    palette: MixerPalette,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(8.dp)
    val bg by animateColorAsState(
        when {
            selected -> palette.accent.copy(alpha = 0.14f)
            hovered -> palette.surfaceHover
            else -> Color.Transparent
        },
        tween(120)
    )
    val accent = palette.accent

    Box(
        modifier = Modifier
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 2.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bg)
                .then(if (selected) Modifier.border(1.dp, accent.copy(alpha = 0.24f), shape) else Modifier)
                .drawWithContent {
                    drawContent()
                    if (selected) {
                        val barW = 2.5.dp.toPx()
                        val barH = minOf(size.height * 0.48f, 15.dp.toPx())
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(2.dp.toPx(), (size.height - barH) * 0.5f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW * 0.5f)
                        )
                    }
                }
                .hoverable(interaction)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (compact) {
                Spacer(Modifier.weight(1f))
                Icon(icon, contentDescription = label, tint = if (selected) accent else palette.textDim, modifier = Modifier.size(19.dp))
                Spacer(Modifier.weight(1f))
            } else {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (selected) accent else if (hovered) palette.text else palette.textDim,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(11.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = when {
                        selected -> palette.text
                        hovered -> palette.text
                        else -> palette.textDim
                    },
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (badge != null) {
                    Text(
                        badge,
                        color = if (selected) accent else palette.textMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarTrackRow(
    track: MixerTrack,
    selected: Boolean,
    palette: MixerPalette,
    onClick: () -> Unit
) {
    val roleColor = Color(track.role.colorHex)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(7.dp)

    Row(
        modifier = Modifier
            .padding(horizontal = 10.dp, vertical = 1.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    selected -> palette.surfaceRaised
                    hovered -> palette.surfaceHover.copy(alpha = 0.7f)
                    else -> Color.Transparent
                }
            )
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(roleColor.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(roleColor))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.name,
                color = if (track.settings.muted) palette.textMuted else palette.text,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val clipLabel = if (track.clips.size > 1) "${track.clips.size} clips" else track.role.label
            Text(
                if (track.settings.muted) "$clipLabel · Muted" else clipLabel,
                color = palette.textMuted,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SidebarSettingsFooter(
    proMode: Boolean,
    selected: Boolean,
    compact: Boolean,
    palette: MixerPalette,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        modifier = Modifier
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 2.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(
                when {
                    selected -> palette.accent.copy(alpha = 0.14f)
                    hovered -> palette.surfaceHover
                    else -> Color.Transparent
                }
            )
            .then(if (selected) Modifier.border(1.dp, palette.accent.copy(alpha = 0.24f), shape) else Modifier)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (compact) {
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = if (selected) palette.accent else palette.textDim, modifier = Modifier.size(19.dp))
            Spacer(Modifier.weight(1f))
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (proMode) palette.accent.copy(alpha = 0.2f) else palette.surfaceRaised)
                    .border(1.dp, if (proMode) palette.accent.copy(alpha = 0.6f) else palette.lineStrong, RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    if (proMode) "PRO" else "EASY",
                    color = if (proMode) palette.accent else palette.textDim,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(9.dp))
            Text(
                "Settings",
                color = if (selected) palette.text else palette.textDim,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.Settings, contentDescription = null, tint = if (selected) palette.accent else palette.textDim, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun SidebarDivider(palette: MixerPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .height(1.dp)
            .background(palette.line)
    )
}
