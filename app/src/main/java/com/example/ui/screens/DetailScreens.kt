package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.config.AppConfig
import com.example.model.ChannelItem
import com.example.model.ChannelTabKind
import com.example.model.CollectionViewMode
import com.example.model.FormatUtils
import com.example.model.PlaylistItem
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.VideoItem
import com.example.ui.components.BatchAction
import com.example.ui.components.BatchActionBar
import com.example.ui.components.CollectionSearchBar
import com.example.ui.components.CollectionViewToggleButton
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DownloadsOrganizeSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LumenArtworkImage
import com.example.ui.components.LumenCompactVideoRow
import com.example.ui.components.LumenNestedHeader
import com.example.ui.components.LumenPlaylistCard
import com.example.ui.components.LumenShortCard
import com.example.ui.components.LumenVideoCard
import com.example.ui.components.LumenVideoGridItem
import com.example.ui.components.MoveToPlaylistSubfolderDialog
import com.example.ui.components.MultiSelectTopBar
import com.example.ui.components.OrganizeBottomSheet
import com.example.ui.components.OrganizeButton
import com.example.ui.components.PlaylistCoverPickerDialog
import com.example.ui.components.PlaylistEditDialog
import com.example.ui.components.PlaylistOrganizerSheet
import com.example.ui.components.PrimaryActionPillButton
import com.example.ui.components.SwipeToDismissVideoRow
import com.example.ui.components.UnifiedVideoOverflowMenu
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.viewmodel.ChannelPageState
import com.example.ui.viewmodel.PlaylistPageState

@Composable
fun ChannelDetailScreen(
    state: ChannelPageState,
    isSubscribed: Boolean,
    viewMode: CollectionViewMode,
    bottomContentPadding: Dp,
    likedIds: Set<String> = emptySet(),
    watchLaterIds: Set<String> = emptySet(),
    onBack: () -> Unit,
    onToggleSubscribe: (ChannelItem) -> Unit,
    onSelectTab: (ChannelTabKind) -> Unit,
    onLoadMoreTab: () -> Unit,
    onSortChange: (SortPreference) -> Unit,
    onToggleViewMode: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onPlaylistClick: (PlaylistItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onSaveToPlaylist: (VideoItem) -> Unit = {},
    onToggleWatchLater: (VideoItem, Boolean) -> Unit = { _, _ -> },
    onToggleLike: (VideoItem) -> Unit = {},
    onRequestDownload: (VideoItem) -> Unit = {},
    groups: List<com.example.data.local.ChannelGroupEntity> = emptyList(),
    channelGroupIds: Set<Long> = emptySet(),
    onOpenAssignGroups: (ChannelItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val channel = state.channel
    val extras = LocalLumenExtras.current
    var showSortSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMoreCurrentTab, state.isLoadingMore, state.isLoadingTab, state.activeTab) {
        if (shouldLoadMore && state.hasMoreCurrentTab && !state.isLoadingMore && !state.isLoadingTab && state.activeTab != ChannelTabKind.ABOUT) {
            onLoadMoreTab()
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
        ) {
            item(key = "ch_banner") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (!channel?.bannerUrl.isNullOrBlank()) {
                        LumenArtworkImage(
                            url = channel!!.bannerUrl,
                            contentDescription = "${channel.name} banner",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 4.8f),
                        )
                    } else {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(64.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(10.dp),
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            if (channel != null) {
                item(key = "ch_info") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LumenArtworkImage(
                                url = channel.avatarUrl,
                                contentDescription = channel.name,
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = channel.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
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
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { onToggleSubscribe(channel) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                                    contentColor = if (isSubscribed) MaterialTheme.colorScheme.onSurface else Color.White,
                                ),
                                modifier = Modifier.testTag("channel_subscribe_button"),
                            ) {
                                Text(if (isSubscribed) "Subscribed" else "Subscribe")
                            }
                            if (isSubscribed) {
                                val assignedGroups = remember(groups, channelGroupIds) {
                                    groups.filter { it.groupId in channelGroupIds }
                                }
                                val pillLabel = when (assignedGroups.size) {
                                    0 -> "Add to group"
                                    1 -> assignedGroups.first().name
                                    else -> "${assignedGroups.size} groups"
                                }
                                Surface(
                                    onClick = { onOpenAssignGroups(channel) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (assignedGroups.isNotEmpty()) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        0.5.dp,
                                        if (assignedGroups.isNotEmpty()) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else extras.glassHairline,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("channel_groups_pill"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Outlined.FolderOpen,
                                            contentDescription = "Manage groups",
                                            tint = if (assignedGroups.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = pillLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (assignedGroups.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "ch_tabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            items(state.availableTabs, key = { "chtab_${it.name}" }) { tab ->
                                val selected = state.activeTab == tab
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectTab(tab) },
                                    label = { Text(tab.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = extras.crimsonSoft,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("channel_tab_${tab.name.lowercase()}"),
                                )
                            }
                        }
                        if (state.activeTab == ChannelTabKind.VIDEOS) {
                            OrganizeButton(
                                onClick = { showSortSheet = true },
                                isActive = state.sortPreference.option != SortOption.NEWEST_TO_OLDEST,
                                useSwapIcon = true,
                                contentDescription = "Sort channel videos",
                            )
                        }
                        if (state.activeTab == ChannelTabKind.VIDEOS ||
                            state.activeTab == ChannelTabKind.PLAYLISTS ||
                            state.activeTab == ChannelTabKind.LIVE
                        ) {
                            CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
                        }
                    }
                }
            }

            if (state.activeTab == ChannelTabKind.VIDEOS && (state.isAutoFetchingForSort || (state.hasMoreCurrentTab && state.sortPreference.option != SortOption.NEWEST_TO_OLDEST))) {
                item(key = "ch_sort_status") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.crimsonSoft,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                if (state.isAutoFetchingForSort) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = if (state.isAutoFetchingForSort) {
                                        "Loading older videos…"
                                    } else {
                                        "Sorted ${state.videos.size} loaded videos (${state.sortPreference.option.label})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            if (!state.isAutoFetchingForSort && state.hasMoreCurrentTab) {
                                TextButton(onClick = onLoadMoreTab) {
                                    Text("Load more", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            if (state.isLoading || state.isLoadingTab) {
                item(key = "ch_loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                when (state.activeTab) {
                    ChannelTabKind.VIDEOS -> {
                        if (state.videos.isEmpty()) {
                            item(key = "ch_vid_empty") {
                                EmptyStateView(
                                    icon = Icons.Outlined.VideoLibrary,
                                    title = "No videos found",
                                    subtitle = state.error ?: "This channel hasn't posted any matching videos.",
                                )
                            }
                        } else if (viewMode == CollectionViewMode.GRID) {
                            items(state.videos.chunked(2), key = { r -> "chvg_${r.joinToString("_") { it.id }}" }) { pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = AppConfig.GRID_HORIZONTAL_PADDING_DP.dp),
                                    horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
                                ) {
                                    pair.forEach { video ->
                                        var menuExpanded by remember { mutableStateOf(false) }
                                        LumenVideoGridItem(
                                            video = video,
                                            onClick = { onVideoClick(video) },
                                            trailingMenu = {
                                                Box {
                                                    IconButton(onClick = { menuExpanded = true }) {
                                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options", modifier = Modifier.size(18.dp))
                                                    }
                                                    UnifiedVideoOverflowMenu(
                                                        expanded = menuExpanded,
                                                        video = video,
                                                        isLiked = video.id in likedIds,
                                                        isWatchLater = video.id in watchLaterIds,
                                                        onDismiss = { menuExpanded = false },
                                                        onPlayNext = { onPlayNext(video) },
                                                        onAddToQueue = { onAddToQueue(video) },
                                                        onSaveToPlaylist = { onSaveToPlaylist(video) },
                                                        onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                                        onToggleLike = { onToggleLike(video) },
                                                        onDownload = { onRequestDownload(video) },
                                                    )
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            itemsIndexed(state.videos, key = { idx, v -> "chv_${idx}_${v.id}" }) { _, video ->
                                var menuExpanded by remember { mutableStateOf(false) }
                                LumenVideoCard(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    trailingMenu = {
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(Icons.Rounded.MoreVert, contentDescription = "More options", modifier = Modifier.size(20.dp))
                                            }
                                            UnifiedVideoOverflowMenu(
                                                expanded = menuExpanded,
                                                video = video,
                                                isLiked = video.id in likedIds,
                                                isWatchLater = video.id in watchLaterIds,
                                                onDismiss = { menuExpanded = false },
                                                onPlayNext = { onPlayNext(video) },
                                                onAddToQueue = { onAddToQueue(video) },
                                                onSaveToPlaylist = { onSaveToPlaylist(video) },
                                                onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                                onToggleLike = { onToggleLike(video) },
                                                onDownload = { onRequestDownload(video) },
                                            )
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp),
                                )
                            }
                        }
                    }
                    ChannelTabKind.PLAYLISTS -> {
                        if (state.playlists.isEmpty()) {
                            item(key = "ch_pl_empty") {
                                EmptyStateView(
                                    icon = Icons.Outlined.PlaylistPlay,
                                    title = "No playlists",
                                    subtitle = "This channel has no public playlists.",
                                )
                            }
                        } else if (viewMode == CollectionViewMode.GRID) {
                            items(state.playlists.chunked(2), key = { row -> "chpl_${row.joinToString("_") { it.id }}" }) { pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = AppConfig.GRID_HORIZONTAL_PADDING_DP.dp),
                                    horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
                                ) {
                                    pair.forEach { pl ->
                                        LumenPlaylistCard(
                                            playlist = pl,
                                            isGrid = true,
                                            onClick = { onPlaylistClick(pl) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        } else {
                            items(state.playlists, key = { "chpl_row_${it.id}" }) { pl ->
                                LumenPlaylistCard(
                                    playlist = pl,
                                    isGrid = false,
                                    onClick = { onPlaylistClick(pl) },
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }
                    ChannelTabKind.LIVE -> {
                        if (state.liveStreams.isEmpty()) {
                            item(key = "ch_live_empty") {
                                EmptyStateView(
                                    icon = Icons.Outlined.VideoLibrary,
                                    title = "No live streams",
                                    subtitle = "No live or archived streams available.",
                                )
                            }
                        } else if (viewMode == CollectionViewMode.GRID) {
                            items(state.liveStreams.chunked(2), key = { r -> "chlg_${r.joinToString("_") { it.id }}" }) { pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = AppConfig.GRID_HORIZONTAL_PADDING_DP.dp),
                                    horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
                                ) {
                                    pair.forEach { video ->
                                        LumenVideoGridItem(
                                            video = video,
                                            onClick = { onVideoClick(video) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            itemsIndexed(state.liveStreams, key = { idx, v -> "chl_${idx}_${v.id}" }) { _, video ->
                                LumenVideoCard(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    modifier = Modifier.padding(horizontal = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp),
                                )
                            }
                        }
                    }
                    ChannelTabKind.SHORTS -> {
                        if (state.shorts.isEmpty()) {
                            item(key = "ch_shorts_empty") {
                                EmptyStateView(
                                    icon = Icons.Outlined.VideoLibrary,
                                    title = "No Shorts",
                                    subtitle = "This channel has no Shorts available.",
                                )
                            }
                        } else {
                            items(state.shorts.chunked(2), key = { r -> "chsh_${r.joinToString("_") { it.id }}" }) { pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = AppConfig.GRID_HORIZONTAL_PADDING_DP.dp),
                                    horizontalArrangement = Arrangement.spacedBy(AppConfig.SHORTS_GRID_GAP_DP.dp),
                                ) {
                                    pair.forEach { video ->
                                        LumenShortCard(
                                            video = video,
                                            onClick = { onVideoClick(video) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    ChannelTabKind.ABOUT -> {
                        item(key = "ch_about") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, extras.glassHairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("About", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = channel?.description?.ifBlank { "No channel description available." }
                                            ?: "No channel description available.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.isLoadingMore) {
                    item(key = "ch_loading_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        OrganizeBottomSheet(
            title = "Sort Channel Videos",
            sortOptions = listOf(
                SortOption.NEWEST_TO_OLDEST,
                SortOption.OLDEST_TO_NEWEST,
                SortOption.MOST_POPULAR,
                SortOption.DURATION,
                SortOption.TITLE_AZ,
            ),
            currentSort = state.sortPreference,
            onSelectSort = onSortChange,
            onDismiss = { showSortSheet = false },
        )
    }
}

@Composable
fun PlaylistDetailScreen(
    state: PlaylistPageState,
    viewMode: CollectionViewMode = CollectionViewMode.LIST,
    playlists: List<PlaylistItem> = emptyList(),
    playlistMembershipByVideo: Map<String, Set<String>> = emptyMap(),
    likedIds: Set<String> = emptySet(),
    watchLaterIds: Set<String> = emptySet(),
    isPlayerCoveringScreen: Boolean = false,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onToggleViewMode: () -> Unit = {},
    onOpenChannel: (String) -> Unit = {},
    onPlayAll: (List<VideoItem>, Int, Boolean) -> Unit,
    onPlayNext: (VideoItem) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onSaveToLibrary: (PlaylistItem, List<VideoItem>) -> Unit,
    onDownloadAll: (PlaylistItem, List<VideoItem>) -> Unit,
    onRequestDownloadSingle: (VideoItem) -> Unit = {},
    onRemoveDownloads: (String) -> Unit,
    onSortChange: (SortPreference) -> Unit,
    onLoadMore: () -> Unit,
    onReorderItem: (Int, Int) -> Unit,
    onMoveItemToTop: (String, String) -> Unit = { _, _ -> },
    onMoveItemToBottom: (String, String) -> Unit = { _, _ -> },
    onBatchMoveToTop: (String, Set<String>) -> Unit = { _, _ -> },
    onBatchMoveToBottom: (String, Set<String>) -> Unit = { _, _ -> },
    onTogglePinPlaylist: (String, Boolean) -> Unit,
    onUpdatePlaylistDetails: (String, String, String) -> Unit = { _, _, _ -> },
    onUpdatePlaylistCover: (String, String) -> Unit = { _, _ -> },
    onDuplicatePlaylist: (String, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (String) -> Unit = {},
    onToggleVideoInPlaylist: (String, String, VideoItem, Boolean) -> Unit = { _, _, _, _ -> },
    onCreatePlaylistWithVideos: (String, String, List<VideoItem>) -> Unit = { _, _, _ -> },
    onToggleWatchLater: (VideoItem, Boolean) -> Unit = { _, _ -> },
    onToggleLike: (VideoItem) -> Unit = {},
    onRemoveItemWithUndo: (String, String) -> Unit = { _, _ -> },
    onBatchAddToPlaylist: (String, String, List<VideoItem>) -> Unit = { _, _, _ -> },
    onBatchAddToWatchLater: (List<VideoItem>) -> Unit,
    onBatchRemoveFromPlaylist: (String, Set<String>) -> Unit,
    isDownloadedPlaylistPinned: Boolean = false,
    onToggleDownloadedPlaylistPinned: (String, Boolean) -> Unit = { _, _ -> },
    onStartOrganizerDryRun: () -> Unit = {},
    onMoveDownloadsToPlaylist: (Set<String>, String?, String?) -> Unit = { _, _, _ -> },
    onVerifySelectedDownloads: (Set<String>) -> Unit = {},
    onBatchDeleteDownloads: (Set<String>) -> Unit = {},
    initialMultiSelect: Boolean = false,
    onConsumedInitialMultiSelect: () -> Unit = {},
    onCopyVideosToPlaylists: (Set<String>, List<VideoItem>, List<String>) -> Unit = { _, _, _ -> },
    onMoveVideosBetweenPlaylists: (String, Set<String>, List<VideoItem>, List<String>) -> Unit = { _, _, _, _ -> },
    onCreatePlaylistInline: (String, (String) -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val pl = state.playlist
    val extras = LocalLumenExtras.current
    var showOrganizeSheet by remember { mutableStateOf(false) }
    var showMoveDownloadsDialog by remember { mutableStateOf(false) }
    var showHeaderOverflow by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var isReorderMode by remember { mutableStateOf(false) }
    var isMultiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    var showEditDetailsDialog by remember { mutableStateOf(false) }
    var showCoverPicker by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var playlistPickerTargets by remember { mutableStateOf<List<VideoItem>?>(null) }

    val listState = rememberLazyListState()

    LaunchedEffect(initialMultiSelect) {
        if (initialMultiSelect) {
            isReorderMode = false
            isMultiSelectMode = true
            selectedIds = emptySet()
            onConsumedInitialMultiSelect()
        }
    }

    BackHandler(enabled = (isMultiSelectMode || isReorderMode) && !isPlayerCoveringScreen) {
        isMultiSelectMode = false
        isReorderMode = false
        selectedIds = emptySet()
    }

    val qLower = filterQuery.trim().lowercase()
    val visibleVideos = remember(state.videos, qLower) {
        if (qLower.isEmpty()) state.videos
        else state.videos.filter {
            it.title.lowercase().contains(qLower) || it.channelName.lowercase().contains(qLower)
        }
    }
    val visibleSelectedIds = remember(visibleVideos, selectedIds) {
        visibleVideos.mapNotNull { if (it.id in selectedIds) it.id else null }.toSet()
    }
    val allVisibleSelected = visibleVideos.isNotEmpty() && visibleSelectedIds.size == visibleVideos.size

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoadingMore && pl?.isLocal == false) {
            onLoadMore()
        }
    }

    val horizontalPad = if (viewMode == CollectionViewMode.GRID && !isReorderMode) {
        AppConfig.GRID_HORIZONTAL_PADDING_DP.dp
    } else 12.dp

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
            if (isMultiSelectMode) {
                MultiSelectTopBar(
                    selectedCount = visibleSelectedIds.size,
                    allSelected = allVisibleSelected,
                    onToggleSelectAll = {
                        val visibleIds = visibleVideos.map { it.id }.toSet()
                        selectedIds = if (allVisibleSelected) selectedIds - visibleIds
                        else selectedIds + visibleIds
                    },
                    onDone = {
                        isMultiSelectMode = false
                        selectedIds = emptySet()
                    },
                )
            } else {
                LumenNestedHeader(
                    title = if (pl?.isDownloaded == true) "Offline Playlist" else (pl?.name ?: "Playlist"),
                    subtitle = pl?.let { "${visibleVideos.size} videos" },
                    onBack = onBack,
                ) {
                    if (isReorderMode) {
                        TextButton(onClick = { isReorderMode = false }) {
                            Text("Done", color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        IconButton(onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) filterQuery = ""
                        }) {
                            Icon(
                                Icons.Outlined.Search,
                                contentDescription = "Filter playlist",
                                tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        OrganizeButton(
                            onClick = { showOrganizeSheet = true },
                            isActive = state.sortPreference.option != SortOption.CUSTOM_ORDER,
                            contentDescription = "Organize playlist",
                        )
                        CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
                        if (pl != null && pl.isLocal && !pl.isDownloaded) {
                            Box {
                                IconButton(onClick = { showHeaderOverflow = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
                                }
                                DropdownMenu(
                                    expanded = showHeaderOverflow,
                                    onDismissRequest = { showHeaderOverflow = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Select & Organize Videos") },
                                        leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, contentDescription = null) },
                                        onClick = {
                                            showHeaderOverflow = false
                                            isReorderMode = false
                                            isMultiSelectMode = true
                                            selectedIds = emptySet()
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Rename / Edit Description") },
                                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                        onClick = { showHeaderOverflow = false; showEditDetailsDialog = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Change Cover") },
                                        leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                                        onClick = { showHeaderOverflow = false; showCoverPicker = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Duplicate Playlist") },
                                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                        onClick = { showHeaderOverflow = false; showDuplicateDialog = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (pl.isPinned) "Unpin Playlist" else "Pin Playlist") },
                                        leadingIcon = {
                                            Icon(
                                                if (pl.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                contentDescription = null,
                                            )
                                        },
                                        onClick = {
                                            showHeaderOverflow = false
                                            onTogglePinPlaylist(pl.id, !pl.isPinned)
                                        },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Delete Playlist", color = MaterialTheme.colorScheme.primary) },
                                        leadingIcon = {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        },
                                        onClick = { showHeaderOverflow = false; showDeleteConfirm = true },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showSearchBar,
                enter = expandVertically(
                    animationSpec = com.example.ui.theme.MotionTokens.enterTween(com.example.ui.theme.MotionTokens.CONTENT_MS),
                ) + fadeIn(
                    animationSpec = com.example.ui.theme.MotionTokens.enterTween(com.example.ui.theme.MotionTokens.CONTENT_MS),
                ),
                exit = shrinkVertically(
                    animationSpec = com.example.ui.theme.MotionTokens.exitTween(com.example.ui.theme.MotionTokens.CONTENT_EXIT_MS),
                ) + fadeOut(
                    animationSpec = com.example.ui.theme.MotionTokens.exitTween(com.example.ui.theme.MotionTokens.CONTENT_EXIT_MS),
                ),
            ) {
                CollectionSearchBar(
                    query = filterQuery,
                    placeholder = "Filter playlist videos",
                    onQueryChange = { filterQuery = it },
                    onClose = { filterQuery = ""; showSearchBar = false },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = 6.dp,
                    bottom = bottomContentPadding + if (isMultiSelectMode) 128.dp else 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(if (viewMode == CollectionViewMode.GRID && !isReorderMode) AppConfig.GRID_GUTTER_DP.dp else 8.dp),
            ) {
                if (pl != null) {
                    item(key = "pl_hero") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LumenArtworkImage(
                                url = pl.thumbnailUrl,
                                contentDescription = pl.name,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            if (pl.description.isNotBlank()) {
                                Text(
                                    text = pl.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val meta = buildList {
                                if (pl.uploaderName.isNotBlank()) add(pl.uploaderName)
                                add("${state.videos.size.takeIf { it > 0 } ?: pl.videoCount} videos")
                                if (pl.isDownloaded && pl.totalSizeBytes > 0L) add(FormatUtils.formatBytes(pl.totalSizeBytes))
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { if (visibleVideos.isNotEmpty()) onPlayAll(visibleVideos, 0, false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play", color = Color.White)
                                }
                                Surface(
                                    onClick = { if (visibleVideos.isNotEmpty()) onPlayAll(visibleVideos, 0, true) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(0.5.dp, extras.glassHairline),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Shuffle", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!pl.isLocal) {
                                    PrimaryActionPillButton(
                                        icon = Icons.Outlined.PlaylistAdd,
                                        label = "Save",
                                        onClick = { onSaveToLibrary(pl, state.videos) },
                                    )
                                }
                                if (pl.isDownloaded) {
                                    PrimaryActionPillButton(
                                        icon = Icons.Outlined.DeleteOutline,
                                        label = "Remove Downloads",
                                        onClick = { onRemoveDownloads(pl.id) },
                                    )
                                } else if (state.videos.isNotEmpty()) {
                                    PrimaryActionPillButton(
                                        icon = Icons.Outlined.Download,
                                        label = "Download All",
                                        onClick = { onDownloadAll(pl, state.videos) },
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.isLoading) {
                    item(key = "pl_loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else if (visibleVideos.isEmpty()) {
                    item(key = "pl_empty") {
                        EmptyStateView(
                            icon = Icons.Outlined.PlaylistPlay,
                            title = if (qLower.isNotEmpty()) "No matching videos" else "Playlist is empty",
                            subtitle = if (qLower.isNotEmpty()) "Try another filter." else "Add videos using the ⋮ menu on any card.",
                        )
                    }
                } else if (viewMode == CollectionViewMode.GRID && !isReorderMode) {
                    items(visibleVideos.chunked(2), key = { r -> "plvg_${r.joinToString("_") { it.id }}" }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
                        ) {
                            pair.forEach { video ->
                                val isSelected = video.id in selectedIds
                                var menuExpanded by remember { mutableStateOf(false) }
                                LumenVideoGridItem(
                                    video = video,
                                    isSelected = isSelected,
                                    isMultiSelectMode = isMultiSelectMode,
                                    alphaBadge = video.resolvedQualityBadge,
                                    onClick = {
                                        if (isMultiSelectMode) {
                                            selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                        } else {
                                            onPlayAll(visibleVideos, visibleVideos.indexOf(video).coerceAtLeast(0), false)
                                        }
                                    },
                                    onLongClick = {
                                        isMultiSelectMode = true
                                        selectedIds = selectedIds + video.id
                                    },
                                    onChannelClick = if (video.channelUrl.isNotBlank()) { { onOpenChannel(video.channelUrl) } } else null,
                                    trailingMenu = {
                                        Box {
                                            IconButton(onClick = { menuExpanded = true }) {
                                                Icon(Icons.Rounded.MoreVert, contentDescription = "More options", modifier = Modifier.size(18.dp))
                                            }
                                            UnifiedVideoOverflowMenu(
                                                expanded = menuExpanded,
                                                video = video,
                                                isLiked = video.id in likedIds,
                                                isWatchLater = video.id in watchLaterIds,
                                                removeLabel = if (pl?.isLocal == true && !pl.isDownloaded) "Remove from Playlist" else null,
                                                onDismiss = { menuExpanded = false },
                                                onPlayNext = { onPlayNext(video) },
                                                onAddToQueue = { onAddToQueue(video) },
                                                onSaveToPlaylist = { playlistPickerTargets = listOf(video) },
                                                onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                                onToggleLike = { onToggleLike(video) },
                                                onDownload = { onRequestDownloadSingle(video) },
                                                onGoToChannel = if (video.channelUrl.isNotBlank()) { { onOpenChannel(video.channelUrl) } } else null,
                                                onMoveToTop = if (pl?.isLocal == true && !pl.isDownloaded) {
                                                    { onMoveItemToTop(pl.id, video.id) }
                                                } else null,
                                                onMoveToBottom = if (pl?.isLocal == true && !pl.isDownloaded) {
                                                    { onMoveItemToBottom(pl.id, video.id) }
                                                } else null,
                                                onRemoveFromCollection = if (pl?.isLocal == true && !pl.isDownloaded) {
                                                    { onRemoveItemWithUndo(pl.id, video.id) }
                                                } else null,
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    itemsIndexed(visibleVideos, key = { idx, v -> "plv_${v.id}_$idx" }) { idx, video ->
                        val isSelected = video.id in selectedIds
                        var menuExpanded by remember { mutableStateOf(false) }
                        val canEditLocal = pl != null && pl.isLocal && !pl.isDownloaded
                        SwipeToDismissVideoRow(
                            enabled = canEditLocal && !isMultiSelectMode && !isReorderMode,
                            onRemove = { if (pl != null) onRemoveItemWithUndo(pl.id, video.id) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) extras.crimsonSoft else MaterialTheme.colorScheme.background,
                                        RoundedCornerShape(10.dp),
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isMultiSelectMode) {
                                    IconButton(
                                        onClick = {
                                            selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                            contentDescription = if (isSelected) "Deselect" else "Select",
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    LumenCompactVideoRow(
                                        video = video,
                                        alphaBadge = video.resolvedQualityBadge,
                                        onClick = {
                                            if (isMultiSelectMode) {
                                                selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                            } else if (!isReorderMode) {
                                                onPlayAll(visibleVideos, idx, false)
                                            }
                                        },
                                        onLongClick = {
                                            if (!isReorderMode) {
                                                isMultiSelectMode = true
                                                selectedIds = selectedIds + video.id
                                            }
                                        },
                                        onChannelClick = if (video.channelUrl.isNotBlank() && !isMultiSelectMode) {
                                            { onOpenChannel(video.channelUrl) }
                                        } else null,
                                        trailing = if (isReorderMode) {
                                            {
                                                Row {
                                                    IconButton(enabled = idx > 0, onClick = { onReorderItem(idx, idx - 1) }) {
                                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                                    }
                                                    IconButton(enabled = idx < visibleVideos.lastIndex, onClick = { onReorderItem(idx, idx + 1) }) {
                                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        } else if (!isMultiSelectMode) {
                                            {
                                                Box {
                                                    IconButton(onClick = { menuExpanded = true }) {
                                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options", modifier = Modifier.size(18.dp))
                                                    }
                                                    UnifiedVideoOverflowMenu(
                                                        expanded = menuExpanded,
                                                        video = video,
                                                        isLiked = video.id in likedIds,
                                                        isWatchLater = video.id in watchLaterIds,
                                                        removeLabel = if (canEditLocal) "Remove from Playlist" else null,
                                                        onDismiss = { menuExpanded = false },
                                                        onPlayNext = { onPlayNext(video) },
                                                        onAddToQueue = { onAddToQueue(video) },
                                                        onSaveToPlaylist = { playlistPickerTargets = listOf(video) },
                                                        onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                                        onToggleLike = { onToggleLike(video) },
                                                        onDownload = { onRequestDownloadSingle(video) },
                                                        onGoToChannel = if (video.channelUrl.isNotBlank()) { { onOpenChannel(video.channelUrl) } } else null,
                                                        onMoveToTop = if (canEditLocal) { { onMoveItemToTop(pl!!.id, video.id) } } else null,
                                                        onMoveToBottom = if (canEditLocal) { { onMoveItemToBottom(pl!!.id, video.id) } } else null,
                                                        onRemoveFromCollection = if (canEditLocal) { { onRemoveItemWithUndo(pl!!.id, video.id) } } else null,
                                                    )
                                                }
                                            }
                                        } else null,
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.isLoadingMore) {
                    item(key = "pl_loading_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
        }

        if (isMultiSelectMode) {
            val selectedVideos = visibleVideos.filter { it.id in visibleSelectedIds }
            val isLocalEditablePlaylist = pl != null && pl.isLocal && !pl.isDownloaded
            BatchActionBar(
                selectedCount = visibleSelectedIds.size,
                allSelected = allVisibleSelected,
                onToggleSelectAll = {
                    val visibleIds = visibleVideos.map { it.id }.toSet()
                    selectedIds = if (allVisibleSelected) selectedIds - visibleIds
                    else selectedIds + visibleIds
                },
                actions = if (pl != null && pl.isDownloaded) {
                    listOf(
                        BatchAction("Add to Playlist", Icons.Outlined.PlaylistAdd) {
                            playlistPickerTargets = selectedVideos
                        },
                        BatchAction("Folder", Icons.Outlined.DriveFileMove) {
                            showMoveDownloadsDialog = true
                        },
                        BatchAction("Queue", Icons.Outlined.PlaylistPlay) {
                            selectedVideos.forEachIndexed { idx, video ->
                                if (idx == 0) onPlayNext(video) else onAddToQueue(video)
                            }
                            isMultiSelectMode = false
                            selectedIds = emptySet()
                        },
                        BatchAction("Verify", Icons.Outlined.Verified) {
                            onVerifySelectedDownloads(visibleSelectedIds)
                            isMultiSelectMode = false
                            selectedIds = emptySet()
                        },
                        BatchAction("Delete", Icons.Outlined.DeleteOutline, isDestructive = true) {
                            onBatchDeleteDownloads(visibleSelectedIds)
                            isMultiSelectMode = false
                            selectedIds = emptySet()
                        },
                    )
                } else {
                    buildList {
                        add(
                            BatchAction(
                                label = if (isLocalEditablePlaylist) "Add / Move" else "Add to Playlist",
                                icon = Icons.Outlined.PlaylistAdd,
                            ) {
                                playlistPickerTargets = selectedVideos
                            },
                        )
                        add(
                            BatchAction("Watch Later", Icons.Outlined.WatchLater) {
                                onBatchAddToWatchLater(selectedVideos)
                                isMultiSelectMode = false
                                selectedIds = emptySet()
                            },
                        )
                        if (isLocalEditablePlaylist) {
                            add(
                                BatchAction("Top", Icons.Rounded.VerticalAlignTop) {
                                    onBatchMoveToTop(pl.id, visibleSelectedIds)
                                    isMultiSelectMode = false
                                    selectedIds = emptySet()
                                },
                            )
                            add(
                                BatchAction("Bottom", Icons.Rounded.VerticalAlignBottom) {
                                    onBatchMoveToBottom(pl.id, visibleSelectedIds)
                                    isMultiSelectMode = false
                                    selectedIds = emptySet()
                                },
                            )
                            add(
                                BatchAction("Remove", Icons.Outlined.DeleteOutline, isDestructive = true) {
                                    onBatchRemoveFromPlaylist(pl.id, visibleSelectedIds)
                                    isMultiSelectMode = false
                                    selectedIds = emptySet()
                                },
                            )
                        } else if (pl != null && !pl.isDownloaded) {
                            add(
                                BatchAction("Download", Icons.Outlined.Download) {
                                    onDownloadAll(pl, selectedVideos)
                                    isMultiSelectMode = false
                                    selectedIds = emptySet()
                                },
                            )
                        }
                    }
                },
                onCancel = {
                    isMultiSelectMode = false
                    selectedIds = emptySet()
                },
                bottomClearance = (bottomContentPadding - 24.dp).coerceAtLeast(0.dp),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (showOrganizeSheet && pl != null && pl.isDownloaded) {
        DownloadsOrganizeSheet(
            currentSort = state.sortPreference,
            viewMode = viewMode,
            isPinSupported = true,
            isPinned = isDownloadedPlaylistPinned,
            onSelectSort = onSortChange,
            onToggleViewMode = onToggleViewMode,
            onTogglePin = { onToggleDownloadedPlaylistPinned(pl.id, !isDownloadedPlaylistPinned) },
            onEnterMultiSelect = {
                isReorderMode = false
                isMultiSelectMode = true
                selectedIds = emptySet()
            },
            onOpenOrganizerMigration = onStartOrganizerDryRun,
            onDismiss = { showOrganizeSheet = false },
        )
    } else if (showOrganizeSheet && pl != null) {
        OrganizeBottomSheet(
            title = "Organize Playlist",
            sortOptions = listOf(
                SortOption.CUSTOM_ORDER,
                SortOption.RECENTLY_ADDED,
                SortOption.NEWEST_TO_OLDEST,
                SortOption.OLDEST_TO_NEWEST,
                SortOption.MOST_POPULAR,
                SortOption.TITLE_AZ,
                SortOption.CHANNEL_AZ,
                SortOption.DURATION,
            ),
            currentSort = state.sortPreference,
            onSelectSort = onSortChange,
            onDismiss = { showOrganizeSheet = false },
            isPinned = if (pl.isLocal && !pl.isDownloaded) pl.isPinned else null,
            pinLabel = if (pl.isPinned) "Unpin Playlist" else "Pin Playlist to Top",
            onTogglePin = if (pl.isLocal && !pl.isDownloaded) {
                { onTogglePinPlaylist(pl.id, !pl.isPinned) }
            } else null,
            showReorderToggle = state.videos.size > 1 && !pl.isDownloaded,
            isReorderMode = isReorderMode,
            onToggleReorderMode = { isReorderMode = !isReorderMode },
            showMultiSelectToggle = state.videos.isNotEmpty(),
            multiSelectLabel = "Select & Organize Videos",
            onEnterMultiSelect = {
                isReorderMode = false
                isMultiSelectMode = true
                selectedIds = emptySet()
            },
        )
    }

    if (showMoveDownloadsDialog && pl != null) {
        MoveToPlaylistSubfolderDialog(
            playlists = playlists,
            onSelectRoot = {
                onMoveDownloadsToPlaylist(visibleSelectedIds, null, null)
                isMultiSelectMode = false
                selectedIds = emptySet()
            },
            onSelectPlaylist = { target ->
                onMoveDownloadsToPlaylist(visibleSelectedIds, target.id, target.name)
                isMultiSelectMode = false
                selectedIds = emptySet()
            },
            onDismiss = { showMoveDownloadsDialog = false },
        )
    }

    playlistPickerTargets?.let { targets ->
        val isLocalEditableSource = pl != null && pl.isLocal && !pl.isDownloaded
        PlaylistOrganizerSheet(
            videos = targets,
            playlists = playlists,
            playlistMembershipByVideo = playlistMembershipByVideo,
            sourcePlaylistId = if (pl != null && !pl.isDownloaded) pl.id else null,
            sourcePlaylistName = pl?.name,
            isSourceLocalEditable = isLocalEditableSource,
            onConfirmCopy = { targetIds, targetNames ->
                onCopyVideosToPlaylists(targetIds, targets, targetNames)
                playlistPickerTargets = null
                isMultiSelectMode = false
                selectedIds = emptySet()
            },
            onConfirmMove = { sourceId, targetIds, targetNames ->
                onMoveVideosBetweenPlaylists(sourceId, targetIds, targets, targetNames)
                playlistPickerTargets = null
                isMultiSelectMode = false
                selectedIds = emptySet()
            },
            onCreatePlaylist = onCreatePlaylistInline,
            onDismiss = { playlistPickerTargets = null },
        )
    }

    if (showEditDetailsDialog && pl != null) {
        PlaylistEditDialog(
            dialogTitle = "Edit Playlist",
            confirmLabel = "Save",
            initialName = pl.name,
            initialDescription = pl.description,
            onConfirm = { name, desc -> onUpdatePlaylistDetails(pl.id, name, desc) },
            onDismiss = { showEditDetailsDialog = false },
        )
    }

    if (showCoverPicker && pl != null) {
        PlaylistCoverPickerDialog(
            videos = state.videos,
            currentCoverUrl = pl.thumbnailUrl,
            onSelectCover = { url -> onUpdatePlaylistCover(pl.id, url) },
            onDismiss = { showCoverPicker = false },
        )
    }

    if (showDuplicateDialog && pl != null) {
        PlaylistEditDialog(
            dialogTitle = "Duplicate Playlist",
            confirmLabel = "Duplicate",
            initialName = "${pl.name} (Copy)",
            initialDescription = pl.description,
            onConfirm = { name, _ -> onDuplicatePlaylist(pl.id, name) },
            onDismiss = { showDuplicateDialog = false },
        )
    }

    if (showDeleteConfirm && pl != null) {
        DeleteConfirmDialog(
            title = "Delete \"${pl.name}\"?",
            message = "This permanently removes the local playlist from your Library. Downloaded files and videos on YouTube are untouched.",
            confirmLabel = "Delete",
            onConfirm = {
                onDeletePlaylist(pl.id)
                onBack()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
