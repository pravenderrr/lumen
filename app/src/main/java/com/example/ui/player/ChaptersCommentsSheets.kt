package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import com.example.model.AudioTrackKind
import com.example.config.AppConfig
import com.example.model.FormatUtils
import com.example.model.PlaylistItem
import com.example.model.VideoItem
import com.example.playback.PlaybackController
import com.example.playback.PlaybackUiState
import com.example.playback.SponsorBlockController
import com.example.ui.components.LumenArtworkImage
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.sponsorSegmentColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualitySettingsSheet(
    state: PlaybackUiState,
    controller: PlaybackController,
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleLoudnessNorm: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val targetNetworkLabel = androidx.compose.runtime.remember { controller.activeDefaultNetworkLabel() }
    val isAudioOnlySelected = state.selectedQualityLabel == "Audio Only"
    val savedDefaultLabel = state.activeDefaultQualityLabel
    var alsoSetAsDefault by androidx.compose.runtime.remember(state.selectedQualityLabel, savedDefaultLabel) {
        androidx.compose.runtime.mutableStateOf(
            !isAudioOnlySelected && state.selectedQualityLabel == savedDefaultLabel,
        )
    }
    val actualLabel = when {
        state.isAudioOnly -> "Audio Only"
        state.actualPlayingHeight > 0 -> "${state.actualPlayingHeight}p"
        else -> ""
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Quality", style = MaterialTheme.typography.titleLarge)
                if (actualLabel.isNotBlank()) {
                    val modeTag = if (state.sessionQualityOverride != null) actualLabel else "Auto ($actualLabel)"
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = LocalLumenExtras.current.crimsonSoft,
                    ) {
                        Text(
                            text = "Playing $modeTag",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            state.qualityFallbackNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("quality_fallback_note"),
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val streamOpts = state.availableVideoOptions.map { "${it.effectiveTierHeight}p" }
                val options = (listOf("Auto") + streamOpts + listOf("Audio Only")).distinct()
                itemsIndexed(options) { _, opt ->
                    FilterChip(
                        selected = state.selectedQualityLabel == opt,
                        onClick = {
                            controller.selectQuality(opt, alsoSetAsDefault = alsoSetAsDefault)
                            onDismiss()
                        },
                        label = { Text(opt) },
                    )
                }
            }
            val onToggleDefault: (Boolean) -> Unit = { checked ->
                if (!isAudioOnlySelected) {
                    alsoSetAsDefault = checked
                    if (checked) {
                        controller.setQualityAsDefault(state.selectedQualityLabel)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isAudioOnlySelected) { onToggleDefault(!alsoSetAsDefault) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Also set as default ($targetNetworkLabel)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isAudioOnlySelected) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Text(
                        text = when {
                            isAudioOnlySelected -> "Audio Only is not saved as a network video default"
                            targetNetworkLabel == "Wi-Fi" -> "Applies to future videos on Wi-Fi (and Mobile when set to Same as Wi-Fi)"
                            else -> "Applies to future videos on Mobile Data"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = !isAudioOnlySelected && alsoSetAsDefault,
                    onCheckedChange = onToggleDefault,
                    enabled = !isAudioOnlySelected,
                    modifier = Modifier.testTag("quality_set_default_switch"),
                )
            }

            if (state.availableAudioTracks.size > 1 || state.availableAudioTracks.any { it.badgeLabel != null }) {
                Text("Audio Track", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.availableAudioTracks.forEach { track ->
                        val isSelected = state.selectedAudioTrack?.id == track.id
                        val badgeColor = when (track.trackKind) {
                            AudioTrackKind.ORIGINAL -> MaterialTheme.colorScheme.primary
                            AudioTrackKind.DUBBED -> MaterialTheme.colorScheme.tertiary
                            AudioTrackKind.DUBBED_AUTO -> MaterialTheme.colorScheme.onSurfaceVariant
                            AudioTrackKind.DESCRIPTIVE -> MaterialTheme.colorScheme.secondary
                            AudioTrackKind.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            onClick = {
                                controller.selectAudioTrack(track)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) LocalLumenExtras.current.crimsonSoft else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("audio_track_option_${track.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = track.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                track.badgeLabel?.let { badge ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = badgeColor.copy(alpha = 0.14f),
                                    ) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = "${track.bitrateKbps}k",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected audio track",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.availableSubtitles.isNotEmpty()) {
                Text("Captions (CC)", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = !state.subtitlesEnabled,
                            onClick = { controller.selectSubtitle(null) },
                            label = { Text("Off") },
                        )
                    }
                    itemsIndexed(state.availableSubtitles) { _, sub ->
                        FilterChip(
                            selected = state.subtitlesEnabled && state.selectedSubtitle?.id == sub.id,
                            onClick = { controller.selectSubtitle(sub) },
                            label = { Text(sub.label) },
                        )
                    }
                }
            }

            Text("Playback Speed", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f)
                itemsIndexed(speeds) { _, sp ->
                    FilterChip(
                        selected = state.basePlaybackSpeed == sp && !state.isTempSpeedBoostActive,
                        onClick = { controller.setManualPlaybackSpeed(sp) },
                        label = { Text("${sp}×") },
                    )
                }
            }

            Text("Sleep Timer", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val timers = listOf<Int?>(null, 15, 30, 45, 60)
                itemsIndexed(timers) { _, min ->
                    FilterChip(
                        selected = if (min == null) state.sleepTimerRemainingSec == null else false,
                        onClick = { controller.setSleepTimer(min) },
                        label = { Text(if (min == null) "Off" else "${min}m") },
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Volume Normalization", modifier = Modifier.weight(1f))
                Switch(checked = state.isLoudnessNormEnabled, onCheckedChange = onToggleLoudnessNorm)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Skip Silence", modifier = Modifier.weight(1f))
                Switch(checked = state.isSkipSilenceEnabled, onCheckedChange = onToggleSkipSilence)
            }
            val bgPlaySubtitle = if (state.videoBackgroundPlayOverride == null) {
                "Using default setting"
            } else {
                "Override for this video only"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { controller.setActiveVideoBackgroundPlay(!state.isBackgroundPlayEffective) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Background play (this video)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = bgPlaySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.isBackgroundPlayEffective,
                    onCheckedChange = { controller.setActiveVideoBackgroundPlay(it) },
                    modifier = Modifier.testTag("quality_background_play_switch"),
                )
            }
            if (state.sponsorSegments.isNotEmpty()) {
                SponsorBlockSummaryCard(
                    state = state,
                    onJumpToHighlight = { seg ->
                        controller.jumpToHighlight(seg)
                        onDismiss()
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SponsorBlockSummaryCard(
    state: PlaybackUiState,
    onJumpToHighlight: (com.example.model.SponsorSegment) -> Unit,
) {
    val grouped = state.sponsorSegments.groupBy { it.category }
    val totalSavedMs = state.sponsorSegments
        .filter { it.category != SponsorBlockController.CATEGORY_HIGHLIGHT }
        .sumOf { (it.endMs - it.startMs).coerceAtLeast(0L) }
    val savedLabel = if (totalSavedMs >= 1000L) {
        val totalSec = totalSavedMs / 1000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        if (min > 0L) "${min}m ${sec}s total" else "${sec}s total"
    } else {
        null
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, LocalLumenExtras.current.glassHairline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quality_sponsorblock_summary"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SponsorBlock",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                savedLabel?.let { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                grouped.forEach { (category, segments) ->
                    val sample = segments.first()
                    val color = sponsorSegmentColor(category)
                    val isHighlight = category == SponsorBlockController.CATEGORY_HIGHLIGHT
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = color.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, color.copy(alpha = 0.45f)),
                        modifier = if (isHighlight) {
                            Modifier.clickable { onJumpToHighlight(sample) }
                        } else {
                            Modifier
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                            Text(
                                text = if (isHighlight) {
                                    "Highlight · ${FormatUtils.formatDuration((sample.startMs / 1000L).coerceAtLeast(0L))}"
                                } else {
                                    "${segments.size} ${sample.displayName}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaptersSheet(
    state: PlaybackUiState,
    controller: PlaybackController,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Text("Chapters", style = MaterialTheme.typography.titleLarge) }
            itemsIndexed(state.chapters) { _, ch ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            controller.seekTo(ch.startMs)
                            onDismiss()
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = FormatUtils.formatDuration(ch.startSeconds),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(60.dp),
                    )
                    Text(text = ch.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    state: PlaybackUiState,
    controller: PlaybackController,
    onDismiss: () -> Unit,
) {
    val extras = LocalLumenExtras.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { Text("Comments", style = MaterialTheme.typography.titleLarge) }
            if (state.isLoadingComments && state.comments.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                itemsIndexed(state.comments, key = { idx, c -> "cmt_${idx}_${c.id}" }) { _, comment ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LumenArtworkImage(
                                url = comment.authorAvatarUrl,
                                contentDescription = comment.author,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape),
                            )
                            Text(comment.author, style = MaterialTheme.typography.titleSmall)
                            Text(comment.publishedTime, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                        HorizontalDivider(color = extras.glassHairline, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                if (state.commentsHasMore) {
                    item {
                        TextButton(onClick = { controller.loadMoreComments() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Load more comments")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadQualityDialog(
    activeVideo: VideoItem,
    onRequestDownload: (VideoItem, String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Download Quality",
    subtitle: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppConfig.DOWNLOAD_QUALITY_OPTIONS
                    .filter { it != "Ask every time" }
                    .forEach { q ->
                        Surface(
                            onClick = {
                                onRequestDownload(activeVideo, q)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_quality_option_${q.lowercase().replace(" ", "_")}"),
                        ) {
                            Text(
                                text = if (q == "Audio Only") "Audio Only (M4A)" else "$q MP4",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun AddToPlaylistDialog(
    activeVideo: VideoItem,
    playlists: List<PlaylistItem>,
    onAddToPlaylist: (String, String, VideoItem) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Playlist") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (playlists.isEmpty()) {
                    Text("Create a playlist in Library first.")
                } else {
                    playlists.forEach { pl ->
                        Surface(
                            onClick = {
                                onAddToPlaylist(pl.id, pl.name, activeVideo)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(pl.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(14.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
