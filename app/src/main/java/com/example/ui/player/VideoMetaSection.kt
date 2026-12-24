package com.example.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AudioTrackKind
import com.example.model.FormatUtils
import com.example.ui.theme.FixedIconSwap
import com.example.model.VideoItem
import com.example.playback.PlaybackController
import com.example.playback.PlaybackUiState
import com.example.ui.components.LumenArtworkImage
import com.example.ui.theme.LocalLumenExtras
import com.example.util.DateTimeFormatters
import com.example.util.DescriptionParser
import com.example.util.DescriptionSpan
import java.util.Locale

@Composable
fun VideoMetaTitleBlock(
    activeVideo: VideoItem,
    state: PlaybackUiState,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(activeVideo.id) { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = activeVideo.title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                platformStyle = PlatformTextStyle(includeFontPadding = true),
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = if (expanded) 6 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        val formattedDate = DateTimeFormatters.formatDisplayDate(activeVideo.uploadDateText)
        val meta = buildList {
            if (activeVideo.viewCount >= 0L) add(FormatUtils.formatCount(activeVideo.viewCount, "views"))
            if (formattedDate.isNotBlank()) add(formattedDate)
        }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun VideoChannelBar(
    activeVideo: VideoItem,
    subscriberCount: Long,
    isSubscribed: Boolean,
    onOpenChannel: (String) -> Unit,
    onToggleSubscribe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                if (activeVideo.channelUrl.isNotBlank()) onOpenChannel(activeVideo.channelUrl)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LumenArtworkImage(
            url = activeVideo.channelAvatarUrl,
            contentDescription = activeVideo.channelName,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = activeVideo.channelName,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subscriberCount >= 0L) {
                Text(
                    text = FormatUtils.formatCount(subscriberCount, "subscribers"),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Button(
            onClick = onToggleSubscribe,
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                contentColor = if (isSubscribed) MaterialTheme.colorScheme.onSurface else Color.White,
            ),
            modifier = Modifier.height(34.dp),
        ) {
            Text(
                text = if (isSubscribed) "Subscribed" else "Subscribe",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun VideoActionPillsRow(
    context: Context,
    activeVideo: VideoItem,
    state: PlaybackUiState,
    controller: PlaybackController,
    onOpenDownloadPicker: () -> Unit,
    onOpenPlaylistPicker: () -> Unit,
    onOpenQualitySheet: () -> Unit = {},
) {
    val extras = LocalLumenExtras.current
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showCaptionsDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }

    val qualityShort = remember(state.sessionQualityOverride, state.selectedQualityLabel, state.actualPlayingHeight, state.isAudioOnly) {
        when {
            state.isAudioOnly || state.selectedQualityLabel.equals("Audio Only", ignoreCase = true) -> "AUDIO"
            !state.sessionQualityOverride.isNullOrBlank() -> {
                if (state.actualPlayingHeight > 0) "${state.actualPlayingHeight}P"
                else state.sessionQualityOverride.uppercase(Locale.US)
            }
            state.actualPlayingHeight > 0 -> "AUTO (${state.actualPlayingHeight}P)"
            else -> "AUTO"
        }
    }
    val speedLabel = remember(state.basePlaybackSpeed) {
        if (state.basePlaybackSpeed % 1f == 0f) "${state.basePlaybackSpeed.toInt()}.0x"
        else String.format(Locale.US, "%.2fx", state.basePlaybackSpeed).trimEnd('0')
    }
    val audioShort = remember(state.selectedAudioTrack) {
        val track = state.selectedAudioTrack
        when {
            track == null -> "Audio"
            track.trackKind == AudioTrackKind.ORIGINAL -> "Original"
            else -> track.label.substringBefore(' ').take(10).ifBlank { "Audio" }
        }
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 4.dp),
    ) {
        // 1. Segmented Like | Dislike pill with thin divider
        item(key = "act_like_dislike") {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, extras.glassHairline),
                modifier = Modifier.height(34.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clickable { controller.toggleLikeActiveVideo() }
                            .padding(horizontal = 10.dp)
                            .height(34.dp)
                            .testTag("action_like_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        FixedIconSwap(
                            targetState = state.isActiveVideoLiked,
                            boxSize = 18.dp,
                            label = "like_icon",
                        ) { liked ->
                            Icon(
                                imageVector = if (liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                contentDescription = "Like",
                                tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = if (state.likeCount > 0L) FormatUtils.formatCount(state.likeCount) else "Like",
                            style = compactPillTextStyle(),
                            color = if (state.isActiveVideoLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .height(18.dp)
                            .background(extras.glassHairline),
                    )
                    Row(
                        modifier = Modifier
                            .clickable { controller.toggleDislikeActiveVideo() }
                            .padding(horizontal = 10.dp)
                            .height(34.dp)
                            .testTag("action_dislike_button"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FixedIconSwap(
                            targetState = state.isActiveVideoDisliked,
                            boxSize = 18.dp,
                            label = "dislike_icon",
                        ) { disliked ->
                            Icon(
                                imageVector = if (disliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                                contentDescription = "Dislike",
                                tint = if (disliked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
        // 2. Save (multi-playlist picker)
        item(key = "act_save") {
            CompactWatchPill(
                icon = Icons.Outlined.PlaylistAdd,
                label = "Save",
                onClick = onOpenPlaylistPicker,
                tag = "action_save_playlist_button",
            )
        }
        // 3. Watch Later
        item(key = "act_wl") {
            CompactWatchPill(
                icon = Icons.Outlined.WatchLater,
                label = "Watch Later",
                selected = state.isActiveVideoWatchLater,
                onClick = { controller.toggleWatchLaterActiveVideo() },
                tag = "action_watch_later_button",
            )
        }
        // 4. Download
        item(key = "act_dl") {
            CompactWatchPill(
                icon = Icons.Outlined.Download,
                label = "Download",
                onClick = onOpenDownloadPicker,
                tag = "action_download_button",
            )
        }
        // 5. Quality
        item(key = "act_quality") {
            CompactWatchPill(
                icon = Icons.Outlined.HighQuality,
                label = qualityShort,
                onClick = onOpenQualitySheet,
                tag = "action_quality_button",
            )
        }
        // 6. Speed
        item(key = "act_speed") {
            CompactWatchPill(
                icon = Icons.Outlined.Speed,
                label = speedLabel,
                selected = state.basePlaybackSpeed != 1.0f,
                onClick = { showSpeedDialog = true },
                tag = "action_speed_button",
            )
        }
        // 7. Captions (CC)
        item(key = "act_cc") {
            CompactWatchPill(
                icon = if (state.subtitlesEnabled) Icons.Rounded.ClosedCaption else Icons.Outlined.ClosedCaption,
                label = "CC",
                selected = state.subtitlesEnabled,
                onClick = { showCaptionsDialog = true },
                tag = "action_captions_button",
            )
        }
        // 8. Audio
        item(key = "act_audio") {
            CompactWatchPill(
                icon = Icons.Outlined.GraphicEq,
                label = audioShort,
                onClick = { showAudioDialog = true },
                tag = "action_audio_button",
            )
        }
        // 9. Share
        item(key = "act_share") {
            CompactWatchPill(
                icon = Icons.Outlined.Share,
                label = "Share",
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, activeVideo.url)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, activeVideo.title))
                },
                tag = "action_share_button",
            )
        }
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed") },
            text = {
                Column {
                    speeds.forEach { sp ->
                        val lbl = if (sp % 1f == 0f) "${sp.toInt()}.0x" else "${sp}x"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    controller.setManualPlaybackSpeed(sp)
                                    showSpeedDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = state.basePlaybackSpeed == sp,
                                onClick = {
                                    controller.setManualPlaybackSpeed(sp)
                                    showSpeedDialog = false
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (sp == 1.0f) "Normal (1.0x)" else lbl)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Close") }
            },
        )
    }

    if (showCaptionsDialog) {
        AlertDialog(
            onDismissRequest = { showCaptionsDialog = false },
            title = { Text("Captions") },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                controller.selectSubtitle(null)
                                showCaptionsDialog = false
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = !state.subtitlesEnabled,
                            onClick = {
                                controller.selectSubtitle(null)
                                showCaptionsDialog = false
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Off")
                    }
                    if (state.availableSubtitles.isEmpty()) {
                        Text(
                            text = "No captions available for this video.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    } else {
                        state.availableSubtitles.forEach { sub ->
                            val lbl = if (sub.isAutoGenerated) "${sub.label} (Auto-generated)" else sub.label
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        controller.selectSubtitle(sub)
                                        showCaptionsDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = state.subtitlesEnabled && state.selectedSubtitle?.id == sub.id,
                                    onClick = {
                                        controller.selectSubtitle(sub)
                                        showCaptionsDialog = false
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(lbl, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCaptionsDialog = false }) { Text("Close") }
            },
        )
    }

    if (showAudioDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            title = { Text("Audio Track") },
            text = {
                Column {
                    if (state.availableAudioTracks.isEmpty()) {
                        Text(
                            text = "Default audio stream active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        state.availableAudioTracks.forEach { track ->
                            val suffix = track.badgeLabel?.let { " · $it" }.orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        controller.selectAudioTrack(track)
                                        showAudioDialog = false
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = state.selectedAudioTrack?.id == track.id,
                                    onClick = {
                                        controller.selectAudioTrack(track)
                                        showAudioDialog = false
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${track.label}$suffix",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun CompactWatchPill(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    tag: String? = null,
) {
    val extras = LocalLumenExtras.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 0.5.dp,
            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else extras.glassHairline,
        ),
        modifier = Modifier
            .height(34.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = compactPillTextStyle(),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun compactPillTextStyle() = MaterialTheme.typography.labelMedium.copy(
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = true),
)

@Composable
fun VideoExpandersBlock(
    state: PlaybackUiState,
    showDescription: Boolean,
    onToggleDescription: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenChapters: () -> Unit,
    onSeekToMs: (Long) -> Unit = {},
    onCopyDescription: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    val context = LocalContext.current
    val activeVideo = state.activeVideo
    val detailDate = state.uploadDateDetailText
        .ifBlank { activeVideo?.uploadDateDetailText.orEmpty() }
        .ifBlank { DateTimeFormatters.formatDisplayDate(activeVideo?.uploadDateText) }
    val parsedDescription = remember(state.description, state.descriptionType) {
        DescriptionParser.parse(state.description, state.descriptionType)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.description.isNotBlank() || state.chapters.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, extras.glassHairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleDescription)
                            .testTag("description_header_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Description",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (showDescription) "Less" else "More",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                        Icon(
                            imageVector = if (showDescription) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (showDescription) "Collapse description" else "Expand description",
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    if (parsedDescription.text.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        if (showDescription) {
                            val headerParts = buildList {
                                if (activeVideo != null && activeVideo.viewCount >= 0L) {
                                    add(FormatUtils.formatCount(activeVideo.viewCount, "views"))
                                }
                                if (detailDate.isNotBlank()) add(detailDate)
                            }.joinToString(" · ")
                            if (headerParts.isNotBlank()) {
                                Text(
                                    text = headerParts,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                            SelectionContainer {
                                FormattedDescriptionText(
                                    rawDescription = state.description,
                                    descriptionType = state.descriptionType,
                                    expanded = true,
                                    onSeekToMs = onSeekToMs,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Video Description", parsedDescription.text))
                                        onCopyDescription(parsedDescription.text)
                                    },
                                    modifier = Modifier.testTag("copy_description_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy Description")
                                }
                            }
                        } else {
                            FormattedDescriptionText(
                                rawDescription = state.description,
                                descriptionType = state.descriptionType,
                                expanded = false,
                                onSeekToMs = onSeekToMs,
                                modifier = Modifier.clickable(onClick = onToggleDescription),
                            )
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onOpenComments,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, extras.glassHairline),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (state.commentsTotalCount > 0) "Comments (${FormatUtils.formatCount(state.commentsTotalCount.toLong())})" else "Comments",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(10.dp),
                )
            }
            if (state.chapters.isNotEmpty()) {
                Surface(
                    onClick = onOpenChapters,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, extras.glassHairline),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Chapters (${state.chapters.size})",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun FormattedDescriptionText(
    rawDescription: String,
    descriptionType: String,
    expanded: Boolean,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val linkColor = MaterialTheme.colorScheme.primary
    val baseColor = MaterialTheme.colorScheme.onSurfaceVariant

    val annotated = remember(rawDescription, descriptionType, linkColor) {
        val parsed = DescriptionParser.parse(rawDescription, descriptionType)
        buildAnnotatedString {
            append(parsed.text)
            val linkStyles = TextLinkStyles(
                style = SpanStyle(
                    color = linkColor,
                    fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.Underline,
                ),
            )
            val timestampStyles = TextLinkStyles(
                style = SpanStyle(
                    color = linkColor,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            parsed.spans.forEach { span ->
                when (span) {
                    is DescriptionSpan.Url -> {
                        addLink(
                            clickable = LinkAnnotation.Clickable(
                                tag = "url",
                                styles = linkStyles,
                                linkInteractionListener = {
                                    runCatching { uriHandler.openUri(span.url) }
                                },
                            ),
                            start = span.start,
                            end = span.end,
                        )
                    }
                    is DescriptionSpan.Timestamp -> {
                        addLink(
                            clickable = LinkAnnotation.Clickable(
                                tag = "timestamp",
                                styles = timestampStyles,
                                linkInteractionListener = { onSeekToMs(span.millis) },
                            ),
                            start = span.start,
                            end = span.end,
                        )
                    }
                }
            }
        }
    }

    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 22.sp,
            color = baseColor,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        ),
        maxLines = if (expanded) Int.MAX_VALUE else 4,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth(),
    )
}
