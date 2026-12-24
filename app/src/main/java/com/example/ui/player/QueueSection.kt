package com.example.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.config.AppConfig
import com.example.model.FormatUtils
import com.example.model.LumenRepeatMode
import com.example.model.PlaybackScope
import com.example.model.VideoItem
import com.example.ui.components.LumenArtworkImage
import com.example.ui.theme.LocalLumenExtras

@Composable
fun QueueHeaderRow(
    scope: PlaybackScope,
    isShuffleEnabled: Boolean,
    repeatMode: LumenRepeatMode,
    canSaveAsPlaylist: Boolean = false,
    onSaveQueueAsPlaylist: (() -> Unit)? = null,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp, start = 2.dp, end = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Up Next",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (scope == PlaybackScope.PLAYLIST) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, extras.glassHairline),
                modifier = Modifier.padding(end = 2.dp),
            ) {
                Text(
                    text = "Playlist",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        if (canSaveAsPlaylist && onSaveQueueAsPlaylist != null) {
            IconButton(
                onClick = onSaveQueueAsPlaylist,
                modifier = Modifier.testTag("save_queue_as_playlist_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlaylistAdd,
                    contentDescription = "Save Up Next as playlist",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onToggleShuffle) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle queue",
                tint = if (isShuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onCycleRepeat) {
            Icon(
                imageVector = if (repeatMode == LumenRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = "Repeat mode",
                tint = if (repeatMode != LumenRepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Tight, larger Up Next suggestion row (156.dp 16:9 thumbnail from AppConfig) with
 * artwork-only corner clipping, tabular duration badge, crimson resume bar,
 * animated equalizer bars, and clickable channel name.
 */
@Composable
fun QueueVideoRow(
    item: VideoItem,
    isCurrent: Boolean,
    isPast: Boolean,
    isPlaying: Boolean,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    onSelect: () -> Unit,
    onChannelClick: (() -> Unit)? = null,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    val containerColor = when {
        isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest
        isCurrent -> extras.crimsonSoft
        else -> Color.Transparent
    }
    val borderStroke = when {
        isDragging -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
        isCurrent -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        else -> null
    }
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = borderStroke,
        shadowElevation = if (isDragging) 8.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragOffsetY
                val scale = if (isDragging) 1.02f else 1f
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (isPast && !isDragging) 0.62f else 1f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppConfig.UP_NEXT_ROW_MIN_HEIGHT_DP.dp)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(AppConfig.UP_NEXT_THUMBNAIL_WIDTH_DP.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                LumenArtworkImage(
                    url = item.thumbnailUrl,
                    videoId = item.id,
                    localPath = item.localThumbnailPath,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                )

                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayingEqualizerBars(isPlaying = isPlaying)
                    }
                }

                if (item.durationSeconds > 0L && !item.isLive) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color.Black.copy(alpha = 0.80f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 4.dp, bottom = if (com.example.ui.theme.LocalShowThumbnailResumeBars.current && item.resumeFraction > 0.02f) 5.dp else 4.dp),
                    ) {
                        Text(
                            text = FormatUtils.formatDuration(item.durationSeconds),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                                platformStyle = PlatformTextStyle(includeFontPadding = true),
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                } else if (item.isLive) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }

                if (com.example.ui.theme.LocalShowThumbnailResumeBars.current && item.resumeFraction > 0.02f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(item.resumeFraction)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }

            Spacer(Modifier.width(AppConfig.UP_NEXT_INNER_GAP_DP.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        lineHeight = 18.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.channelName.isNotBlank()) {
                    Text(
                        text = item.channelName,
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
                if (item.viewCount >= 0L) {
                    Text(
                        text = FormatUtils.formatCount(item.viewCount, "views"),
                        style = MaterialTheme.typography.labelMedium.copy(
                            lineHeight = 15.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = true),
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!isCurrent) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Long-press row to reorder",
                    tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(20.dp),
                )
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("queue_remove_${item.id}"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove from queue", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PlayingEqualizerBars(isPlaying: Boolean) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(18.dp),
    ) {
        val heights = if (isPlaying) listOf(bar1, bar2, bar3) else listOf(0.35f, 0.55f, 0.35f)
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight(frac)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}
