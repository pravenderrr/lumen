package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import com.example.ui.theme.MotionTokens
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.config.AppConfig
import com.example.model.FormatUtils
import com.example.model.VideoItem
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.LocalShowThumbnailResumeBars

/**
 * Consistent top header bar for nested screens (History, Watch Later, Liked, Downloads, Playlist, Channel).
 * Enforces >=48dp Back button, single-line title + optional count subtitle, and compact action cluster.
 */
@Composable
fun LumenNestedHeader(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("nested_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        lineHeight = 16.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = true),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/**
 * Compact quick search / filter bar for collections (History, Watch Later, Liked, Playlists, Downloads).
 */
@Composable
fun CollectionSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Filter",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon = {
            if (query.isNotEmpty() || onClose != null) {
                IconButton(
                    onClick = {
                        if (query.isNotEmpty()) onQueryChange("") else onClose?.invoke()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (query.isNotEmpty()) "Clear filter" else "Close filter",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = LocalLumenExtras.current.glassHairline,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("collection_search_bar"),
    )
}

/**
 * Sticky top bar displayed during multi-select batch editing.
 */
@Composable
fun MultiSelectTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, extras.glassHairline),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDone) {
                Icon(Icons.Rounded.Close, contentDescription = "Exit selection")
            }
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onToggleSelectAll,
                modifier = Modifier.testTag("multiselect_select_all_button"),
            ) {
                Text(if (allSelected) "Deselect All" else "Select All")
            }
            TextButton(onClick = onDone) {
                Text("Done", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * Material 3 SwipeToDismissBox wrapper using rememberSwipeToDismissBoxState + onDismiss callback
 * (never deprecated confirmValueChange). Reveals a Crimson delete affordance on EndToStart swipe.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDismissVideoRow(
    enabled: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) { content() }
        return
    }
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        onDismiss = { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart) {
                onRemove()
            }
        },
        backgroundContent = {
            val bgColor by animateColorAsState(
                targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                },
                animationSpec = MotionTokens.enterTween(MotionTokens.MICRO_MS),
                label = "swipe_bg",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor, RoundedCornerShape(10.dp))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove",
                    tint = Color.White,
                )
            }
        },
        modifier = modifier,
        content = { content() },
    )
}

/**
 * Reusable 2-column grid video card used across History, Watch Later, Liked, Downloads,
 * Playlist Detail, and Channel screens when CollectionViewMode.GRID is active.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LumenVideoGridItem(
    video: VideoItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onChannelClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isMultiSelectMode: Boolean = false,
    alphaBadge: String? = null,
    trailingMenu: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    val showResumeBar = LocalShowThumbnailResumeBars.current && video.resumeFraction > 0.02f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .then(
                if (isSelected) Modifier
                    .background(extras.crimsonSoft, RoundedCornerShape(10.dp))
                    .padding(2.dp)
                else Modifier,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("video_grid_item_${video.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(AppConfig.FEED_CARD_CORNER_DP.dp))
                .border(
                    width = if (isSelected) 1.5.dp else 0.5.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else extras.glassHairline,
                    shape = RoundedCornerShape(AppConfig.FEED_CARD_CORNER_DP.dp),
                ),
        ) {
            LumenArtworkImage(
                url = video.thumbnailUrl,
                videoId = video.id,
                localPath = video.localThumbnailPath,
                contentDescription = video.title,
                modifier = Modifier.fillMaxSize(),
            )
            if (isMultiSelectMode) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = if (isSelected) "Selected" else "Not selected",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                )
            }
            if (video.isOfflineAvailable && !isMultiSelectMode) {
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
                            .size(12.dp),
                    )
                }
            }
            if (video.durationSeconds > 0L && !video.isLive) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.80f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 5.dp, bottom = if (showResumeBar) 6.dp else 5.dp),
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
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp, bottom = 4.dp),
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
                        modifier = if (onChannelClick != null && !isMultiSelectMode) {
                            Modifier.clickable(onClick = onChannelClick)
                        } else Modifier,
                    )
                }
                if (!alphaBadge.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    QualityBadgePill(label = alphaBadge)
                }
            }
            if (trailingMenu != null && !isMultiSelectMode) {
                trailingMenu()
            }
        }
    }
}

/**
 * Larger 9:16 vertical Shorts card (164.dp wide in rows, fillMaxWidth in 2-col grids).
 */
@Composable
fun LumenShortCard(
    video: VideoItem,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    Box(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(10.dp))
            .border(0.5.dp, extras.glassHairline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("short_card_${video.id}"),
    ) {
        LumenArtworkImage(
            url = video.thumbnailUrl,
            videoId = video.id,
            localPath = video.localThumbnailPath,
            contentDescription = video.title,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )
        if (onMoreClick != null) {
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    lineHeight = 17.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (video.viewCount >= 0L) {
                Text(
                    text = FormatUtils.formatCount(video.viewCount, "views"),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                )
            }
        }
    }
}
