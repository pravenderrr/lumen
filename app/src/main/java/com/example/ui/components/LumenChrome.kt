package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.sp
import com.example.config.AppConfig
import com.example.model.ChannelItem
import com.example.model.CollectionViewMode
import com.example.model.FormatUtils
import com.example.model.PlaylistItem
import com.example.model.VideoItem
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.LocalShowThumbnailResumeBars
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.applePressScale
import com.example.ui.theme.rememberShouldAnimateInfinite

@Composable
fun QualityBadgePill(
    label: String,
    modifier: Modifier = Modifier,
) {
    if (label.isBlank()) return
    val extras = LocalLumenExtras.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = extras.crimsonSoft,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun OfflineStatusPill(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("offline_status_pill"),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, LocalLumenExtras.current.glassHairline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = "Offline",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "Offline · Downloads playable",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun CollectionViewToggleButton(
    mode: CollectionViewMode,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onToggle,
        modifier = modifier.testTag("collection_view_toggle"),
    ) {
        Icon(
            imageVector = if (mode == CollectionViewMode.GRID) Icons.Rounded.ViewList else Icons.Rounded.GridView,
            contentDescription = if (mode == CollectionViewMode.GRID) "Switch to list view" else "Switch to grid view",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun HeaderSearchButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Search",
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    IconButton(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier.testTag("header_search_button"),
    ) {
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Rounded.Search,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(23.dp),
        )
    }
}

/**
 * Full-width cinematic video card.
 * Rounded corner clipping is applied STRICTLY to the thumbnail container—never the outer Column wrapping text.
 */
@Composable
fun LumenVideoCard(
    video: VideoItem,
    onClick: () -> Unit,
    onChannelClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    trailingMenu: (@Composable () -> Unit)? = null,
    useRelativeUploadDates: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    val showResumeBar = LocalShowThumbnailResumeBars.current && video.resumeFraction > 0.02f
    val cornerDp = AppConfig.FEED_CARD_CORNER_DP.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .applePressScale(shape = RoundedCornerShape(cornerDp), onClick = onClick)
            .testTag("video_card_${video.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(cornerDp))
                .border(0.5.dp, extras.glassHairline, RoundedCornerShape(cornerDp)),
        ) {
            LumenArtworkImage(
                url = video.thumbnailUrl,
                videoId = video.id,
                localPath = video.localThumbnailPath,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
            )
            if (video.isLive) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            } else if (video.durationSeconds > 0L) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.80f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = if (showResumeBar) 8.dp else 6.dp),
                ) {
                    Text(
                        text = FormatUtils.formatDuration(video.durationSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = true),
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
            if (video.isOfflineAvailable) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded offline",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(14.dp),
                    )
                }
            }
            if (showResumeBar) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomStart)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.resumeFraction)
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(AppConfig.FEED_THUMB_TO_TITLE_GAP_DP.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppConfig.FEED_TEXT_HORIZONTAL_PADDING_DP.dp)
                .wrapContentHeight(),
            verticalAlignment = Alignment.Top,
        ) {
            if (video.channelAvatarUrl.isNotBlank()) {
                LumenArtworkImage(
                    url = video.channelAvatarUrl,
                    contentDescription = video.channelName,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .then(if (onChannelClick != null) Modifier.clickable { onChannelClick() } else Modifier),
                )
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 2.dp),
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        lineHeight = 20.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(AppConfig.FEED_TITLE_TO_META_GAP_DP.dp))
                val metaParts = buildList {
                    if (video.viewCount >= 0L) add(FormatUtils.formatCount(video.viewCount, "views"))
                    val formattedDate = if (useRelativeUploadDates) {
                        com.example.util.DateTimeFormatters.formatSubscriptionCardDate(video.publishedAtMs)
                    } else {
                        com.example.util.DateTimeFormatters.formatDisplayDate(video.uploadDateText)
                    }
                    if (formattedDate.isNotBlank()) add(formattedDate)
                }.joinToString(" · ")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (video.channelName.isNotBlank()) {
                        Text(
                            text = if (metaParts.isNotBlank()) "${video.channelName} · " else video.channelName,
                            style = MaterialTheme.typography.bodySmall.copy(
                                lineHeight = 16.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = true),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (onChannelClick != null) {
                                Modifier.clickable(onClick = onChannelClick)
                            } else Modifier,
                        )
                    }
                    if (metaParts.isNotBlank()) {
                        Text(
                            text = metaParts,
                            style = MaterialTheme.typography.bodySmall.copy(
                                lineHeight = 16.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = true),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }

            when {
                trailingMenu != null -> trailingMenu()
                onMoreClick != null -> {
                    IconButton(onClick = onMoreClick) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LumenCompactVideoRow(
    video: VideoItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onChannelClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    alphaBadge: String? = null,
) {
    val extras = LocalLumenExtras.current
    val showResumeBar = LocalShowThumbnailResumeBars.current && video.resumeFraction > 0.02f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .heightIn(min = 68.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(152.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .border(0.5.dp, extras.glassHairline, RoundedCornerShape(8.dp)),
        ) {
            LumenArtworkImage(
                url = video.thumbnailUrl,
                videoId = video.id,
                localPath = video.localThumbnailPath,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
            )
            if (video.durationSeconds > 0L && !video.isLive) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.80f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = if (showResumeBar) 6.dp else 4.dp),
                ) {
                    Text(
                        text = FormatUtils.formatDuration(video.durationSeconds),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                            platformStyle = PlatformTextStyle(includeFontPadding = true),
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            if (showResumeBar) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomStart)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.resumeFraction)
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    lineHeight = 18.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (video.channelName.isNotBlank()) {
                Text(
                    text = video.channelName,
                    style = MaterialTheme.typography.bodySmall.copy(
                        lineHeight = 16.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onChannelClick != null) {
                        Modifier.clickable(onClick = onChannelClick)
                    } else Modifier,
                )
            }
            if (video.viewCount >= 0L) {
                Text(
                    text = FormatUtils.formatCount(video.viewCount, "views"),
                    style = MaterialTheme.typography.labelMedium.copy(
                        lineHeight = 15.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
            if (!alphaBadge.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                QualityBadgePill(label = alphaBadge)
            }
        }
        if (trailing != null) trailing()
    }
}

/** Single high-res cover playlist card (never 2x2 collages). */
@Composable
fun LumenPlaylistCard(
    playlist: PlaylistItem,
    isGrid: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    if (isGrid) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .applePressScale(shape = RoundedCornerShape(10.dp), onClick = onClick)
                .testTag("playlist_card_${playlist.id}"),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.5.dp, extras.glassHairline, RoundedCornerShape(10.dp)),
            ) {
                LumenArtworkImage(
                    url = playlist.thumbnailUrl,
                    contentDescription = playlist.name,
                    modifier = Modifier.fillMaxSize(),
                )
                if (playlist.isPinned) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = "PINNED",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                ) {
                    Text(
                        text = if (playlist.isDownloaded) {
                            "${playlist.videoCount} · ${FormatUtils.formatBytes(playlist.totalSizeBytes)}"
                        } else {
                            "${playlist.videoCount} videos"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                    Text(
                        text = playlist.uploaderName.ifBlank { if (playlist.isDownloaded) "Offline Playlist" else "Playlist" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                if (trailing != null) trailing()
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp)
                .testTag("playlist_row_${playlist.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(8.dp))
                    .border(0.5.dp, extras.glassHairline, RoundedCornerShape(8.dp)),
            ) {
                LumenArtworkImage(
                    url = playlist.thumbnailUrl,
                    contentDescription = playlist.name,
                    modifier = Modifier.fillMaxSize(),
                )
                if (playlist.isPinned) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp),
                    ) {
                        Text(
                            text = "PIN",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f).padding(bottom = 4.dp)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val detail = if (playlist.isDownloaded) {
                    "${playlist.videoCount} videos · ${FormatUtils.formatBytes(playlist.totalSizeBytes)}"
                } else {
                    "${playlist.uploaderName.ifBlank { "Playlist" }} · ${playlist.videoCount} videos"
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun LumenChannelCard(
    channel: ChannelItem,
    isGrid: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    if (isGrid) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .applePressScale(shape = RoundedCornerShape(18.dp), onClick = onClick)
                .testTag("channel_card_${channel.id}"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, extras.glassHairline),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LumenArtworkImage(
                    url = channel.avatarUrl,
                    contentDescription = channel.name,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(0.5.dp, extras.glassHairline, CircleShape),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (channel.isVerified) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Verified",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                if (channel.subscriberCount >= 0L) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = FormatUtils.formatCount(channel.subscriberCount, "subs"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp)
                .testTag("channel_row_${channel.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LumenArtworkImage(
                url = channel.avatarUrl,
                contentDescription = channel.name,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .border(0.5.dp, extras.glassHairline, CircleShape),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (channel.subscriberCount >= 0L) {
                    Text(
                        text = FormatUtils.formatCount(channel.subscriberCount, "subscribers"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun ShimmerVideoCard(modifier: Modifier = Modifier) {
    val shouldAnimate = rememberShouldAnimateInfinite()
    val progressState = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "shimmer")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
            label = "shimmer_x",
        )
    } else {
        null
    }
    val base = MaterialTheme.colorScheme.surfaceVariant
    val highlight = MaterialTheme.colorScheme.surfaceContainerHigh

    val shimmerModifier = Modifier.drawWithCache {
        val width = size.width.coerceAtLeast(1f)
        val brush = Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(-width * 0.6f, 0f),
            end = Offset(width * 0.2f, size.height * 0.5f),
        )
        onDrawBehind {
            drawRect(color = base)
            val p = progressState?.value ?: return@onDrawBehind
            val translateX = p * (width * 2.2f)
            withTransform({ translate(left = translateX, top = 0f) }) {
                drawRect(
                    brush = brush,
                    topLeft = Offset(-width * 1.2f, 0f),
                    size = androidx.compose.ui.geometry.Size(width * 2.4f, size.height),
                )
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .then(shimmerModifier),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .then(shimmerModifier),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerModifier),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerModifier),
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = LocalLumenExtras.current.crimsonSoft,
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun PrimaryActionPillButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            0.5.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else extras.glassHairline,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/**
 * Reusable frosted circular scroll-to-top button (44.dp visual inside a 48.dp touch target).
 */
@Composable
fun FloatingScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "scroll_to_top_button",
) {
    val extras = LocalLumenExtras.current
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MotionTokens.enterTween(MotionTokens.MICRO_MS)) +
            scaleIn(initialScale = 0.86f, animationSpec = MotionTokens.enterTween(MotionTokens.MICRO_MS)),
        exit = fadeOut(MotionTokens.exitTween(MotionTokens.MICRO_EXIT_MS)) +
            scaleOut(targetScale = 0.86f, animationSpec = MotionTokens.exitTween(MotionTokens.MICRO_EXIT_MS)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
                .testTag(testTag),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = extras.glassScrim.copy(alpha = 0.86f),
                border = BorderStroke(0.5.dp, extras.glassHairline),
                shadowElevation = 6.dp,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Scroll to top",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

