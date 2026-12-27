package com.lucense.mixer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucense.mixer.audio.ClipSource
import com.lucense.mixer.audio.MixerMeters
import com.lucense.mixer.audio.MixerTrack
import com.lucense.mixer.audio.MixerUiState
import com.lucense.mixer.audio.TimelineClip
import com.lucense.mixer.audio.TimelineTool
import com.lucense.mixer.audio.formatDb
import com.lucense.mixer.audio.formatTime
import com.lucense.mixer.dsp.ChannelSettings
import com.lucense.mixer.dsp.TrackRole
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val TRACK_HEADER_WIDTH = 178.dp
private val LANE_HEIGHT = 78.dp
private val RULER_HEIGHT = 30.dp

@Composable
fun VoiceTimelineWorkspace(
    state: MixerUiState,
    meters: MixerMeters,
    palette: MixerPalette,
    onAddTracks: () -> Unit,
    onLoadVoiceDemo: () -> Unit,
    onLoadMusicDemo: () -> Unit,
    onPreviewSfx: (String) -> Unit,
    onStitchSfx: (String) -> Unit,
    onInsertSource: (String) -> Unit,
    onSetTool: (TimelineTool) -> Unit,
    onToggleSnap: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomFit: () -> Unit,
    onSeekFrame: (Int) -> Unit,
    onSelectTrack: (String) -> Unit,
    onSelectClip: (String, String) -> Unit,
    onToggleLock: (String) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onRoleChange: (String, TrackRole) -> Unit,
    onUpdateTrackSettings: (String, (ChannelSettings) -> ChannelSettings) -> Unit,
    onAddLane: (String, TrackRole) -> Unit,
    onBeginDragUndo: () -> Unit,
    onMoveClip: (String, String, Int) -> Unit,
    onTrimClipLeft: (String, Int) -> Unit,
    onTrimClipRight: (String, Int) -> Unit,
    onSplitClip: (String, String, Int) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDuplicateClip: () -> Unit,
    onDeleteClip: (Boolean) -> Unit,
    onUpdateClip: (String, (TimelineClip) -> TimelineClip) -> Unit,
    onNormalizeClip: () -> Unit,
    onAddMarker: () -> Unit,
    onJumpMarker: (String) -> Unit,
    onRemoveMarker: (String) -> Unit,
    onUpdateDucking: ((com.lucense.mixer.dsp.DuckingConfig) -> com.lucense.mixer.dsp.DuckingConfig) -> Unit,
    onApplyDucking: () -> Unit,
    onClearDucking: () -> Unit,
    onOpenSfxBrowser: () -> Unit = {}
) {
    var showProBin by remember { mutableStateOf(state.proMode) }
    Row(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        // Left: Media & SFX Bin (only shown inline in Pro Mode; Easy Mode uses sidebar Sound FX page)
        if (state.proMode && showProBin) {
            SfxBinPanel(
                state = state,
                palette = palette,
                onImportFiles = onAddTracks,
                onPreviewSfx = onPreviewSfx,
                onStitchSfx = onStitchSfx,
                onInsertSource = onInsertSource
            )
        }

        // Center: Premiere-style Timeline & Tool Strip
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            TimelineToolStrip(
                state = state,
                palette = palette,
                showProBin = showProBin,
                onToggleProBin = { showProBin = !showProBin },
                onOpenSfxBrowser = onOpenSfxBrowser,
                onSetTool = onSetTool,
                onSplitAtPlayhead = onSplitAtPlayhead,
                onDuplicateClip = onDuplicateClip,
                onDeleteClip = onDeleteClip,
                onToggleSnap = onToggleSnap,
                onAddMarker = onAddMarker,
                onAddLane = onAddLane,
                onZoomIn = onZoomIn,
                onZoomOut = onZoomOut,
                onZoomFit = onZoomFit
            )

            if (state.tracks.isEmpty()) {
                TimelineEmptyState(
                    palette = palette,
                    onAddTracks = onAddTracks,
                    onLoadVoiceDemo = onLoadVoiceDemo,
                    onLoadMusicDemo = onLoadMusicDemo
                )
            } else {
                MultiTrackTimeline(
                    state = state,
                    palette = palette,
                    onSeekFrame = onSeekFrame,
                    onSelectTrack = onSelectTrack,
                    onSelectClip = onSelectClip,
                    onToggleLock = onToggleLock,
                    onRemoveTrack = onRemoveTrack,
                    onRoleChange = onRoleChange,
                    onUpdateTrackSettings = onUpdateTrackSettings,
                    onBeginDragUndo = onBeginDragUndo,
                    onMoveClip = onMoveClip,
                    onTrimClipLeft = onTrimClipLeft,
                    onTrimClipRight = onTrimClipRight,
                    onSplitClip = onSplitClip,
                    onJumpMarker = onJumpMarker,
                    onRemoveMarker = onRemoveMarker
                )
            }
        }

        // Right: Effect Controls / Auto-Duck / Live LUFS
        EffectControlsPanel(
            state = state,
            meters = meters,
            palette = palette,
            onUpdateClip = onUpdateClip,
            onNormalizeClip = onNormalizeClip,
            onSplitAtPlayhead = onSplitAtPlayhead,
            onDuplicateClip = onDuplicateClip,
            onDeleteClip = onDeleteClip,
            onUpdateTrackSettings = onUpdateTrackSettings,
            onUpdateDucking = onUpdateDucking,
            onApplyDucking = onApplyDucking,
            onClearDucking = onClearDucking
        )
    }
}

@Composable
private fun TimelineToolStrip(
    state: MixerUiState,
    palette: MixerPalette,
    showProBin: Boolean,
    onToggleProBin: () -> Unit,
    onOpenSfxBrowser: () -> Unit,
    onSetTool: (TimelineTool) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDuplicateClip: () -> Unit,
    onDeleteClip: (Boolean) -> Unit,
    onToggleSnap: () -> Unit,
    onAddMarker: () -> Unit,
    onAddLane: (String, TrackRole) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomFit: () -> Unit
) {
    var showAddLane by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(palette.surface)
            .border(1.dp, palette.line)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (state.proMode) {
            ToolChip(null, if (showProBin) "Hide Bin" else "SFX Bin", showProBin, palette, onClick = onToggleProBin)
        }
        ToolChip(Icons.Rounded.NearMe, if (state.proMode) "Select (V)" else "Select", state.activeTool == TimelineTool.SELECT, palette) {
            onSetTool(TimelineTool.SELECT)
        }
        ToolChip(Icons.Rounded.ContentCut, if (state.proMode) "Razor (C)" else "Cut", state.activeTool == TimelineTool.RAZOR, palette) {
            onSetTool(TimelineTool.RAZOR)
        }

        Spacer(Modifier.width(4.dp))
        ToolChip(Icons.Rounded.ContentCut, "Split", false, palette, enabled = state.tracks.isNotEmpty(), onClick = onSplitAtPlayhead)
        if (state.proMode) {
            ToolChip(Icons.Rounded.ContentCopy, "Dup", false, palette, enabled = state.selectedClipId != null, onClick = onDuplicateClip)
        }
        ToolChip(Icons.Rounded.Delete, "Del", false, palette, enabled = state.selectedClipId != null) { onDeleteClip(false) }

        if (!state.proMode) {
            Spacer(Modifier.width(4.dp))
            ToolChip(Icons.Rounded.Add, "Sound FX", false, palette, onClick = onOpenSfxBrowser)
        } else {
            Spacer(Modifier.width(4.dp))
            ToolChip(null, if (state.snapEnabled) "Snap ON" else "Snap", state.snapEnabled, palette, onClick = onToggleSnap)
            ToolChip(Icons.Rounded.BookmarkAdd, "Marker", false, palette, enabled = state.tracks.isNotEmpty(), onClick = onAddMarker)

            Box {
                ToolChip(Icons.Rounded.Add, "Lane", false, palette) { showAddLane = true }
                DropdownMenu(expanded = showAddLane, onDismissRequest = { showAddLane = false }) {
                    listOf(
                        "Voice Lane" to TrackRole.VOCALS,
                        "SFX Lane" to TrackRole.SFX,
                        "Ambience / Noise" to TrackRole.NOISE,
                        "Music Bed" to TrackRole.BEAT
                    ).forEach { (label, role) ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(role.colorHex)))
                                    Text(label, fontSize = 12.sp)
                                }
                            },
                            onClick = { onAddLane(label, role); showAddLane = false }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        if (state.proMode) {
            Text("${state.zoomPxPerSec.roundToInt()} px/s", color = palette.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
        }
        SmallIconBtn(Icons.Rounded.ZoomOut, "Zoom Out (-)", palette, onClick = onZoomOut)
        SmallIconBtn(Icons.Rounded.ZoomIn, "Zoom In (+)", palette, onClick = onZoomIn)
        SmallIconBtn(Icons.Rounded.FitScreen, "Fit Timeline", palette, onClick = onZoomFit)
    }
}

@Composable
private fun MultiTrackTimeline(
    state: MixerUiState,
    palette: MixerPalette,
    onSeekFrame: (Int) -> Unit,
    onSelectTrack: (String) -> Unit,
    onSelectClip: (String, String) -> Unit,
    onToggleLock: (String) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onRoleChange: (String, TrackRole) -> Unit,
    onUpdateTrackSettings: (String, (ChannelSettings) -> ChannelSettings) -> Unit,
    onBeginDragUndo: () -> Unit,
    onMoveClip: (String, String, Int) -> Unit,
    onTrimClipLeft: (String, Int) -> Unit,
    onTrimClipRight: (String, Int) -> Unit,
    onSplitClip: (String, String, Int) -> Unit,
    onJumpMarker: (String) -> Unit,
    onRemoveMarker: (String) -> Unit
) {
    val density = LocalDensity.current
    val sr = state.sampleRate.coerceAtLeast(1).toFloat()
    val pxPerSec = state.zoomPxPerSec
    val pxPerFrame = pxPerSec / sr
    val laneHeightPx = with(density) { LANE_HEIGHT.toPx() }
    val totalSec = max(16.0, (state.totalFrames.toDouble() / sr) + 6.0)
    val contentWidthDp = (totalSec * pxPerSec).dp

    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize()) {
        // Header row: corner spacer + scrollable time ruler
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(RULER_HEIGHT)
                .background(palette.surfaceRaised)
                .border(1.dp, palette.line)
        ) {
            Box(
                modifier = Modifier
                    .width(TRACK_HEADER_WIDTH)
                    .fillMaxHeight()
                    .background(palette.surface)
                    .border(1.dp, palette.line)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    state.projectName,
                    color = palette.textDim,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScroll)
            ) {
                Box(
                    modifier = Modifier
                        .width(contentWidthDp)
                        .fillMaxHeight()
                        .pointerInput(sr, pxPerSec) {
                            detectTapGestures { off ->
                                val f = (off.x / pxPerFrame).roundToInt().coerceAtLeast(0)
                                onSeekFrame(f)
                            }
                        }
                        .pointerInput(sr, pxPerSec) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val f = (change.position.x / pxPerFrame).roundToInt().coerceAtLeast(0)
                                onSeekFrame(f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val secStep = when {
                            pxPerSec < 32f -> 5
                            pxPerSec < 60f -> 2
                            else -> 1
                        }
                        val maxSec = totalSec.toInt() + 1
                        for (s in 0..maxSec) {
                            val x = s * pxPerSec
                            val major = s % secStep == 0
                            drawLine(
                                color = if (major) palette.lineStrong else palette.line,
                                start = Offset(x, if (major) size.height * 0.3f else size.height * 0.65f),
                                end = Offset(x, size.height),
                                strokeWidth = if (major) 1.5f else 1f
                            )
                        }
                        // Playhead triangle marker
                        val phX = state.positionFrames * pxPerFrame
                        drawLine(palette.accent, Offset(phX, 0f), Offset(phX, size.height), strokeWidth = 2f)
                    }
                    // Time labels
                    val labelStep = when {
                        pxPerSec < 32f -> 5
                        pxPerSec < 60f -> 2
                        else -> 1
                    }
                    var sec = 0
                    while (sec <= totalSec.toInt()) {
                        Text(
                            formatTime(sec.toDouble()).removePrefix("00:"),
                            color = palette.textMuted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.offset(x = (sec * pxPerSec + 4f).dp, y = 2.dp)
                        )
                        sec += labelStep
                    }
                    // Named timeline markers
                    state.markers.forEach { mk ->
                        val mkX = (mk.frame * pxPerFrame).dp
                        Row(
                            modifier = Modifier
                                .offset(x = mkX, y = 12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(mk.colorHex))
                                .clickable { onJumpMarker(mk.id) }
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(mk.label, color = Color(0xFF0B0D0F), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Delete marker",
                                tint = Color(0xFF0B0D0F),
                                modifier = Modifier.size(9.dp).clickable { onRemoveMarker(mk.id) }
                            )
                        }
                    }
                }
            }
        }

        // Track headers + clip lanes
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(vScroll)
        ) {
            // Track headers column
            Column(modifier = Modifier.width(TRACK_HEADER_WIDTH)) {
                state.tracks.forEach { track ->
                    TimelineTrackHeader(
                        track = track,
                        selected = track.id == state.selectedTrackId,
                        palette = palette,
                        onSelect = { onSelectTrack(track.id) },
                        onToggleLock = { onToggleLock(track.id) },
                        onRemove = { onRemoveTrack(track.id) },
                        onRoleChange = { onRoleChange(track.id, it) },
                        onSettingsChange = { fn -> onUpdateTrackSettings(track.id, fn) }
                    )
                }
            }

            // Scrollable clip lanes canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
            ) {
                Box(modifier = Modifier.width(contentWidthDp).height(LANE_HEIGHT * state.tracks.size)) {
                    // Lane backgrounds & clip blocks
                    Column(modifier = Modifier.fillMaxSize()) {
                        state.tracks.forEachIndexed { trackIdx, track ->
                            val isSelectedTrack = track.id == state.selectedTrackId
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(LANE_HEIGHT)
                                    .background(if (isSelectedTrack) palette.surfaceRaised.copy(alpha = 0.35f) else palette.bg)
                                    .border(0.5.dp, palette.line)
                                    .pointerInput(track.id, pxPerFrame, state.activeTool) {
                                        detectTapGestures { off ->
                                            onSelectTrack(track.id)
                                            if (state.activeTool == TimelineTool.SELECT) {
                                                val f = (off.x / pxPerFrame).roundToInt().coerceAtLeast(0)
                                                onSeekFrame(f)
                                            }
                                        }
                                    }
                            ) {
                                // Subtle second grid lines
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val maxSec = totalSec.toInt() + 1
                                    for (s in 0..maxSec) {
                                        val x = s * pxPerSec
                                        drawLine(palette.line.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                                    }
                                }

                                track.clips.forEach { clip ->
                                    TimelineClipBlock(
                                        clip = clip,
                                        track = track,
                                        trackIdx = trackIdx,
                                        allTracks = state.tracks,
                                        source = state.clipSources[clip.sourceId],
                                        selected = clip.id == state.selectedClipId,
                                        activeTool = state.activeTool,
                                        pxPerFrame = pxPerFrame,
                                        laneHeightPx = laneHeightPx,
                                        palette = palette,
                                        onSelect = { onSelectClip(track.id, clip.id) },
                                        onBeginDrag = onBeginDragUndo,
                                        onMove = onMoveClip,
                                        onTrimLeft = onTrimClipLeft,
                                        onTrimRight = onTrimClipRight,
                                        onSplit = { frame -> onSplitClip(track.id, clip.id, frame) }
                                    )
                                }
                            }
                        }
                    }

                    // Continuous vertical playhead line across all lanes
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val phX = state.positionFrames * pxPerFrame
                        drawLine(palette.accent, Offset(phX, 0f), Offset(phX, size.height), strokeWidth = 2f)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineTrackHeader(
    track: MixerTrack,
    selected: Boolean,
    palette: MixerPalette,
    onSelect: () -> Unit,
    onToggleLock: () -> Unit,
    onRemove: () -> Unit,
    onRoleChange: (TrackRole) -> Unit,
    onSettingsChange: ((ChannelSettings) -> ChannelSettings) -> Unit
) {
    val roleColor = Color(track.role.colorHex)
    var showRoles by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(LANE_HEIGHT)
            .background(if (selected) palette.surfaceRaised else palette.surface)
            .border(0.5.dp, if (selected) palette.accent else palette.line)
            .clickable(onClick = onSelect)
    ) {
        // Role color strip
        Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(roleColor))

        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    track.name,
                    color = palette.text,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Remove lane",
                    tint = palette.textMuted,
                    modifier = Modifier.size(13.dp).clickable(onClick = onRemove)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Text(
                        track.role.label,
                        color = roleColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(roleColor.copy(alpha = 0.16f))
                            .clickable { showRoles = true }
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                    DropdownMenu(expanded = showRoles, onDismissRequest = { showRoles = false }) {
                        TrackRole.entries.forEach { r ->
                            DropdownMenuItem(text = { Text(r.label, fontSize = 12.sp) }, onClick = { onRoleChange(r); showRoles = false })
                        }
                    }
                }
                Text(formatDb(track.settings.gainDb), color = palette.textMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TinyToggle("M", track.settings.muted, palette.danger, palette) {
                    onSettingsChange { it.copy(muted = !it.muted) }
                }
                TinyToggle("S", track.settings.solo, palette.warn, palette) {
                    onSettingsChange { it.copy(solo = !it.solo) }
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (track.locked) palette.accent.copy(alpha = 0.22f) else palette.bg)
                        .border(1.dp, if (track.locked) palette.accent else palette.line, RoundedCornerShape(4.dp))
                        .clickable(onClick = onToggleLock),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (track.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (track.locked) "Unlock lane" else "Lock lane",
                        tint = if (track.locked) palette.accent else palette.textMuted,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineClipBlock(
    clip: TimelineClip,
    track: MixerTrack,
    trackIdx: Int,
    allTracks: List<MixerTrack>,
    source: ClipSource?,
    selected: Boolean,
    activeTool: TimelineTool,
    pxPerFrame: Float,
    laneHeightPx: Float,
    palette: MixerPalette,
    onSelect: () -> Unit,
    onBeginDrag: () -> Unit,
    onMove: (String, String, Int) -> Unit,
    onTrimLeft: (String, Int) -> Unit,
    onTrimRight: (String, Int) -> Unit,
    onSplit: (Int) -> Unit
) {
    val density = LocalDensity.current
    val baseColor = Color(clip.colorHex ?: track.role.colorHex)
    val xPx = clip.startFrame * pxPerFrame
    val wPx = (clip.durationFrames * pxPerFrame).coerceAtLeast(18f)
    val wDp = with(density) { wPx.toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(xPx.roundToInt(), 5) }
            .width(wDp)
            .height(LANE_HEIGHT - 10.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (clip.muted) palette.surfaceRaised.copy(alpha = 0.55f) else baseColor.copy(alpha = 0.22f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) palette.accent else baseColor.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id, clip.startFrame, clip.durationFrames, activeTool, pxPerFrame, track.locked) {
                detectTapGestures { off ->
                    onSelect()
                    if (activeTool == TimelineTool.RAZOR && !track.locked) {
                        val splitFrame = clip.startFrame + (off.x / pxPerFrame).roundToInt()
                        onSplit(splitFrame)
                    }
                }
            }
            .pointerInput(clip.id, track.id, trackIdx, allTracks.size, activeTool, pxPerFrame, track.locked) {
                if (activeTool != TimelineTool.SELECT || track.locked) return@pointerInput
                var accX = 0f
                var accY = 0f
                var startFrameAtBegin = clip.startFrame
                detectDragGestures(
                    onDragStart = {
                        onSelect()
                        onBeginDrag()
                        accX = 0f
                        accY = 0f
                        startFrameAtBegin = clip.startFrame
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accX += dragAmount.x
                        accY += dragAmount.y
                        val nextStart = (startFrameAtBegin + (accX / pxPerFrame).roundToInt()).coerceAtLeast(0)
                        val laneDelta = (accY / laneHeightPx).roundToInt()
                        val targetIdx = (trackIdx + laneDelta).coerceIn(0, (allTracks.size - 1).coerceAtLeast(0))
                        onMove(clip.id, allTracks[targetIdx].id, nextStart)
                    }
                )
            }
    ) {
        // Clip waveform slice + fades + automation curve
        Canvas(modifier = Modifier.fillMaxSize().padding(top = 15.dp, bottom = 3.dp, start = 2.dp, end = 2.dp)) {
            val peaks = source?.waveformPeaks ?: track.waveformPeaks
            val srcFrames = max(1, source?.frames ?: track.frames)
            val midY = size.height / 2f
            if (peaks.isNotEmpty() && clip.durationFrames > 0) {
                val cols = (size.width / 2.6f).toInt().coerceIn(8, 220)
                val colW = size.width / cols
                for (c in 0 until cols) {
                    val u = c.toFloat() / cols
                    val srcFrame = clip.sourceInFrame + (u * clip.durationFrames).toInt()
                    val pkIdx = ((srcFrame.toFloat() / srcFrames) * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                    val h = (peaks[pkIdx] * size.height * 0.85f).coerceAtLeast(1.5f)
                    drawLine(
                        color = if (clip.muted) palette.textMuted.copy(alpha = 0.35f) else baseColor.copy(alpha = 0.82f),
                        start = Offset(c * colW + colW * 0.5f, midY - h / 2f),
                        end = Offset(c * colW + colW * 0.5f, midY + h / 2f),
                        strokeWidth = (colW * 0.65f).coerceIn(1f, 3f),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Fade-in ramp triangle
            if (clip.fadeInFrames > 0 && clip.durationFrames > 0) {
                val fiW = ((clip.fadeInFrames.toFloat() / clip.durationFrames) * size.width).coerceAtMost(size.width)
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(fiW, 0f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, palette.bg.copy(alpha = 0.45f))
                drawLine(palette.text.copy(alpha = 0.75f), Offset(0f, size.height), Offset(fiW, 0f), strokeWidth = 1.5f)
            }
            // Fade-out ramp triangle
            if (clip.fadeOutFrames > 0 && clip.durationFrames > 0) {
                val foW = ((clip.fadeOutFrames.toFloat() / clip.durationFrames) * size.width).coerceAtMost(size.width)
                val path = Path().apply {
                    moveTo(size.width, 0f)
                    lineTo(size.width - foW, 0f)
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path, palette.bg.copy(alpha = 0.45f))
                drawLine(palette.text.copy(alpha = 0.75f), Offset(size.width - foW, 0f), Offset(size.width, size.height), strokeWidth = 1.5f)
            }

            // Auto-Ducking automation curve overlay
            if (clip.automation.size >= 2) {
                val autoPath = Path()
                clip.automation.forEachIndexed { idx, pt ->
                    val ax = (((pt.frame - clip.startFrame).toFloat() / clip.durationFrames.coerceAtLeast(1)) * size.width)
                        .coerceIn(0f, size.width)
                    val normDb = (1f - (pt.gainDb / -24f).coerceIn(0f, 1f))
                    val ay = (1f - normDb) * (size.height * 0.78f) + 2f
                    if (idx == 0) autoPath.moveTo(ax, ay) else autoPath.lineTo(ax, ay)
                }
                drawPath(autoPath, color = Color(0xFFFACC15), style = Stroke(width = 2.2f))
            }
        }

        // Top header bar with clip label & gain badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(15.dp)
                .background(baseColor.copy(alpha = 0.42f))
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                clip.name,
                color = palette.text,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (abs(clip.gainDb) >= 0.1f) {
                Text(
                    "%+.1f".format(clip.gainDb),
                    color = palette.text,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // Left trim handle
        if (!track.locked && activeTool == TimelineTool.SELECT) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(7.dp)
                    .fillMaxHeight()
                    .pointerInput(clip.id, clip.startFrame, pxPerFrame) {
                        var startAtBegin = clip.startFrame
                        var dx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { onBeginDrag(); startAtBegin = clip.startFrame; dx = 0f },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                dx += amount
                                onTrimLeft(clip.id, startAtBegin + (dx / pxPerFrame).roundToInt())
                            }
                        )
                    }
            )
            // Right trim handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(7.dp)
                    .fillMaxHeight()
                    .pointerInput(clip.id, clip.endFrame, pxPerFrame) {
                        var endAtBegin = clip.endFrame
                        var dx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { onBeginDrag(); endAtBegin = clip.endFrame; dx = 0f },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                dx += amount
                                onTrimRight(clip.id, endAtBegin + (dx / pxPerFrame).roundToInt())
                            }
                        )
                    }
            )
        }
    }
}

@Composable
private fun TimelineEmptyState(
    palette: MixerPalette,
    onAddTracks: () -> Unit,
    onLoadVoiceDemo: () -> Unit,
    onLoadMusicDemo: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.lineStrong, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(28.dp)
        ) {
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(14.dp))
                    .background(palette.accent.copy(alpha = 0.16f))
                    .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = palette.accent, modifier = Modifier.size(28.dp))
            }
            Text("Voice & FX Timeline Studio", color = palette.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Drop voice recordings, podcasts, or stems — cut with Razor (C), stitch built-in SFX & ambient noises from the left bin, auto-duck music under speech, and master cleanly.",
                color = palette.textDim,
                fontSize = 12.5.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(palette.accent).clickable(onClick = onLoadVoiceDemo).padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = palette.accentInk, modifier = Modifier.size(16.dp))
                    Text("Load Voice & FX Demo", color = palette.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(palette.surfaceRaised).border(1.dp, palette.lineStrong, RoundedCornerShape(8.dp)).clickable(onClick = onAddTracks).padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Text("Import Audio Files", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(palette.surfaceRaised).border(1.dp, palette.line, RoundedCornerShape(8.dp)).clickable(onClick = onLoadMusicDemo).padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("4-Stem Music Demo", color = palette.textDim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ToolChip(
    icon: ImageVector?,
    label: String,
    active: Boolean,
    palette: MixerPalette,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) palette.accent.copy(alpha = 0.22f) else palette.bg)
            .border(1.dp, if (active) palette.accent else palette.line, RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = label,
                tint = when {
                    !enabled -> palette.textMuted.copy(alpha = 0.4f)
                    active -> palette.accent
                    else -> palette.textDim
                },
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            label,
            color = when {
                !enabled -> palette.textMuted.copy(alpha = 0.4f)
                active -> palette.accent
                else -> palette.textDim
            },
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun TinyToggle(label: String, active: Boolean, activeColor: Color, palette: MixerPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 24.dp, height = 20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor.copy(alpha = 0.24f) else palette.bg)
            .border(1.dp, if (active) activeColor else palette.lineStrong, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (active) activeColor else palette.textDim, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SmallIconBtn(icon: ImageVector, tooltip: String, palette: MixerPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(24.dp).clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = tooltip, tint = palette.textDim, modifier = Modifier.size(15.dp))
    }
}
