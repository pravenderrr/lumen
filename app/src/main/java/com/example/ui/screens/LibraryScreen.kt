package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.config.AppConfig
import com.example.data.local.DownloadEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.LumenBackupSnapshot
import com.example.domain.ExportFormat
import com.example.domain.ExportSelection
import com.example.domain.VideoSorter
import com.example.downloads.DownloadSpeedFormatter
import com.example.downloads.DownloadTransferStats
import com.example.model.ClearHistoryScope
import com.example.model.CollectionViewMode
import com.example.model.DownloadStatus
import com.example.model.FormatUtils
import com.example.model.PlaylistItem
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.VideoItem
import com.example.ui.components.BatchAction
import com.example.ui.components.BatchActionBar
import com.example.ui.components.CollectionSearchBar
import com.example.ui.components.CollectionViewToggleButton
import com.example.ui.components.DownloadsOrganizeSheet
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ExportBackupDialog
import com.example.ui.components.HeaderSearchButton
import com.example.ui.components.LumenCompactVideoRow
import com.example.ui.components.LumenNestedHeader
import com.example.ui.components.LumenPlaylistCard
import com.example.ui.components.LumenVideoGridItem
import com.example.ui.components.MergePlaylistSheet
import com.example.ui.components.MoveToPlaylistSubfolderDialog
import com.example.ui.components.MultiSelectTopBar
import com.example.ui.components.OrganizeBottomSheet
import com.example.ui.components.OrganizeButton
import com.example.ui.components.PlaylistEditDialog
import com.example.ui.components.PlaylistOrganizerSheet
import com.example.ui.components.ScopedClearHistoryDialog
import com.example.ui.components.SwipeToDismissVideoRow
import com.example.ui.components.UnifiedVideoOverflowMenu
import com.example.ui.theme.LocalLumenExtras

enum class LibrarySubView {
    ROOT,
    HISTORY,
    WATCH_LATER,
    LIKED,
    DOWNLOADS,
}

@Composable
fun LibraryScreen(
    subView: LibrarySubView,
    prefs: AppPreferences,
    history: List<VideoItem>,
    watchLater: List<VideoItem>,
    likedVideos: List<VideoItem>,
    playlists: List<PlaylistItem>,
    playlistMembershipByVideo: Map<String, Set<String>>,
    downloads: List<DownloadEntity>,
    activeTransfers: Map<String, DownloadTransferStats> = emptyMap(),
    viewMode: CollectionViewMode,
    bottomContentPadding: Dp,
    isPlayerCoveringScreen: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    onSubViewChange: (LibrarySubView) -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onPlayPlaylist: (List<VideoItem>, Int, String) -> Unit,
    onOpenPlaylist: (PlaylistItem) -> Unit,
    onOpenDownloadedPlaylist: (String, String, String) -> Unit,
    onCreatePlaylist: (String, String, List<VideoItem>) -> Unit,
    onTogglePinPlaylist: (String, Boolean) -> Unit,
    onToggleVideoInPlaylist: (String, String, VideoItem, Boolean) -> Unit,
    onToggleWatchLater: (VideoItem, Boolean) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onRemoveLikedWithUndo: (VideoItem) -> Unit,
    onRequestDownload: (VideoItem) -> Unit,
    onReorderWatchLater: (Int, Int) -> Unit,
    onSortChange: (String, SortPreference) -> Unit,
    onBatchAddToPlaylist: (String, String, List<VideoItem>) -> Unit,
    onBatchRemoveWatchLater: (Set<String>) -> Unit,
    onBatchRemoveLiked: (Set<String>) -> Unit,
    onLoadBackupSnapshot: suspend () -> LumenBackupSnapshot,
    onExportBackup: (android.net.Uri, ExportSelection, ExportFormat) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onRemoveHistoryForChannel: (String, String) -> Unit,
    onTogglePauseHistory: (Boolean) -> Unit,
    onClearHistoryScoped: (ClearHistoryScope, Boolean) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onOpenSearch: () -> Unit = {},
    onStartOrganizerDryRun: () -> Unit = {},
    onMoveDownloadsToPlaylist: (Set<String>, String?, String?) -> Unit = { _, _, _ -> },
    onVerifySelectedDownloads: (Set<String>) -> Unit = {},
    onBatchDeleteDownloads: (Set<String>) -> Unit = {},
    onToggleDownloadedPlaylistPinned: (String, Boolean) -> Unit = { _, _ -> },
    onOpenPlaylistMultiSelect: (PlaylistItem) -> Unit = {},
    onDuplicatePlaylist: (String, String) -> Unit = { _, _ -> },
    onMergePlaylists: (Set<String>, String, String) -> Unit = { _, _, _ -> },
    onCopyVideosToPlaylists: (Set<String>, List<VideoItem>, List<String>) -> Unit = { _, _, _ -> },
    onCreatePlaylistInline: (String, (String) -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showOrganizeSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showMoveDownloadsDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember(subView) { mutableStateOf(false) }
    var filterQuery by remember(subView) { mutableStateOf("") }
    var showHeaderOverflow by remember { mutableStateOf(false) }

    var isMultiSelectMode by remember(subView) { mutableStateOf(false) }
    var isReorderMode by remember(subView) { mutableStateOf(false) }
    var selectedIds by remember(subView) { mutableStateOf(setOf<String>()) }

    var playlistPickerTargets by remember { mutableStateOf<List<VideoItem>?>(null) }
    var duplicateTargetPlaylist by remember { mutableStateOf<PlaylistItem?>(null) }
    var mergeSourcePlaylist by remember { mutableStateOf<PlaylistItem?>(null) }

    BackHandler(enabled = (isMultiSelectMode || isReorderMode) && !isPlayerCoveringScreen) {
        isMultiSelectMode = false
        isReorderMode = false
        selectedIds = emptySet()
    }

    val likedIds = remember(likedVideos) { likedVideos.map { it.id }.toSet() }
    val watchLaterIds = remember(watchLater) { watchLater.map { it.id }.toSet() }

    val playlistSort = prefs.sortFor("library_playlists", SortPreference(SortOption.RECENTLY_ADDED, false))
    val historySort = prefs.sortFor("library_history", SortPreference(SortOption.LAST_WATCHED, false))
    val watchLaterSort = prefs.sortFor("library_watch_later", SortPreference(SortOption.CUSTOM_ORDER, true))
    val likedSort = prefs.sortFor("library_liked", SortPreference(SortOption.RECENTLY_ADDED, false))
    val downloadsSort = prefs.sortFor("library_downloads", SortPreference(SortOption.RECENTLY_ADDED, false))

    val sortedPlaylists = remember(playlists, playlistSort) {
        val pinned = playlists.filter { it.isPinned }
        val unpinned = playlists.filterNot { it.isPinned }
        fun sortSlice(list: List<PlaylistItem>): List<PlaylistItem> = when (playlistSort.option) {
            SortOption.TITLE_AZ -> {
                val s = list.sortedBy { it.name.lowercase() }
                if (playlistSort.ascending) s else s.reversed()
            }
            SortOption.RECENTLY_ADDED, SortOption.NEWEST_TO_OLDEST -> {
                val s = list.sortedByDescending { it.updatedAtMs }
                if (playlistSort.ascending) s.reversed() else s
            }
            else -> list
        }
        sortSlice(pinned) + sortSlice(unpinned)
    }

    val qLower = filterQuery.trim().lowercase()
    val filteredHistory = remember(history, historySort, qLower) {
        VideoSorter.sortVideos(history, historySort).filter {
            qLower.isEmpty() || it.title.lowercase().contains(qLower) || it.channelName.lowercase().contains(qLower)
        }
    }
    val filteredWatchLater = remember(watchLater, watchLaterSort, qLower) {
        VideoSorter.sortVideos(watchLater, watchLaterSort).filter {
            qLower.isEmpty() || it.title.lowercase().contains(qLower) || it.channelName.lowercase().contains(qLower)
        }
    }
    val filteredLiked = remember(likedVideos, likedSort, qLower) {
        VideoSorter.sortVideos(likedVideos, likedSort).filter {
            qLower.isEmpty() || it.title.lowercase().contains(qLower) || it.channelName.lowercase().contains(qLower)
        }
    }

    val completedSingles = remember(downloads, downloadsSort, qLower) {
        val base = downloads
            .filter { it.playlistId == null && it.status == DownloadStatus.COMPLETED.name }
            .filter { qLower.isEmpty() || it.title.lowercase().contains(qLower) || it.channelName.lowercase().contains(qLower) }
        val sorted = when (downloadsSort.option) {
            SortOption.TITLE_AZ -> base.sortedBy { it.title.lowercase() }
            SortOption.CHANNEL_AZ -> base.sortedBy { it.channelName.lowercase() }
            SortOption.MOST_POPULAR -> base.sortedByDescending { it.totalBytes }
            SortOption.DURATION -> base.sortedByDescending { it.durationSeconds }
            SortOption.RECENTLY_ADDED, SortOption.CUSTOM_ORDER -> base.sortedByDescending { it.completedAt }
            else -> base.sortedByDescending { it.completedAt }
        }
        when (downloadsSort.option) {
            SortOption.TITLE_AZ, SortOption.CHANNEL_AZ -> if (downloadsSort.ascending) sorted else sorted.reversed()
            else -> if (downloadsSort.ascending) sorted.reversed() else sorted
        }
    }
    val activeDownloads = remember(downloads) {
        downloads.filter {
            it.status == DownloadStatus.QUEUED.name ||
                it.status == DownloadStatus.DOWNLOADING.name ||
                it.status == DownloadStatus.MUXING.name
        }
    }
    val downloadedPlaylists = remember(downloads, downloadsSort, prefs.pinnedDownloadedPlaylistIds, qLower) {
        val mapped = downloads
            .filter { !it.playlistId.isNullOrBlank() && it.status == DownloadStatus.COMPLETED.name }
            .groupBy { it.playlistId!! }
            .map { (plId, entries) ->
                val first = entries.first()
                val latestAt = entries.maxOfOrNull { it.completedAt ?: 0L } ?: 0L
                PlaylistItem(
                    id = plId,
                    url = "",
                    name = first.playlistName ?: "Offline Playlist",
                    uploaderName = "Offline Collection",
                    thumbnailUrl = first.localThumbnailPath ?: first.thumbnailUrl,
                    videoCount = entries.size,
                    isLocal = true,
                    isDownloaded = true,
                    isPinned = plId in prefs.pinnedDownloadedPlaylistIds,
                    updatedAtMs = latestAt,
                    totalSizeBytes = entries.sumOf { it.totalBytes },
                    subfolderName = first.subfolderName,
                )
            }
            .filter { qLower.isEmpty() || it.name.lowercase().contains(qLower) }
        fun sortSlice(list: List<PlaylistItem>): List<PlaylistItem> = when (downloadsSort.option) {
            SortOption.TITLE_AZ -> {
                val s = list.sortedBy { it.name.lowercase() }
                if (downloadsSort.ascending) s else s.reversed()
            }
            SortOption.MOST_POPULAR -> {
                val s = list.sortedByDescending { it.totalSizeBytes }
                if (downloadsSort.ascending) s.reversed() else s
            }
            else -> {
                val s = list.sortedByDescending { it.updatedAtMs }
                if (downloadsSort.ascending) s.reversed() else s
            }
        }
        sortSlice(mapped.filter { it.isPinned }) + sortSlice(mapped.filterNot { it.isPinned })
    }
    val singleDownloadVideos = remember(completedSingles) {
        completedSingles.map { dl ->
            VideoItem(
                id = dl.videoId,
                url = dl.url,
                title = dl.title,
                channelName = "${dl.channelName} · ${FormatUtils.formatBytes(dl.totalBytes)}",
                channelId = dl.channelId,
                thumbnailUrl = dl.thumbnailUrl,
                localThumbnailPath = dl.localThumbnailPath,
                localFileUri = dl.fileUri,
                durationSeconds = dl.durationSeconds,
                resolvedQualityBadge = dl.qualityLabel,
            )
        }
    }

    val activeCollectionVideos = when (subView) {
        LibrarySubView.HISTORY -> filteredHistory
        LibrarySubView.WATCH_LATER -> filteredWatchLater
        LibrarySubView.LIKED -> filteredLiked
        LibrarySubView.DOWNLOADS -> singleDownloadVideos
        LibrarySubView.ROOT -> emptyList()
    }
    val visibleSelectedIds = remember(activeCollectionVideos, selectedIds) {
        activeCollectionVideos.mapNotNull { if (it.id in selectedIds) it.id else null }.toSet()
    }
    val allActiveSelected = activeCollectionVideos.isNotEmpty() && visibleSelectedIds.size == activeCollectionVideos.size

    val currentSortKeyAndPref = when (subView) {
        LibrarySubView.ROOT -> "library_playlists" to playlistSort
        LibrarySubView.HISTORY -> "library_history" to historySort
        LibrarySubView.WATCH_LATER -> "library_watch_later" to watchLaterSort
        LibrarySubView.LIKED -> "library_liked" to likedSort
        LibrarySubView.DOWNLOADS -> "library_downloads" to downloadsSort
    }

    val horizontalPad = if (viewMode == CollectionViewMode.GRID && subView != LibrarySubView.ROOT) {
        AppConfig.GRID_HORIZONTAL_PADDING_DP.dp
    } else {
        12.dp
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            if (isMultiSelectMode) {
                MultiSelectTopBar(
                    selectedCount = visibleSelectedIds.size,
                    allSelected = allActiveSelected,
                    onToggleSelectAll = {
                        val visibleIds = activeCollectionVideos.map { it.id }.toSet()
                        selectedIds = if (allActiveSelected) selectedIds - visibleIds
                        else selectedIds + visibleIds
                    },
                    onDone = {
                        isMultiSelectMode = false
                        selectedIds = emptySet()
                    },
                )
            } else if (subView == LibrarySubView.ROOT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    OrganizeButton(
                        onClick = { showOrganizeSheet = true },
                        isActive = playlistSort.option != SortOption.RECENTLY_ADDED,
                        contentDescription = "Organize library",
                    )
                    CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
                    HeaderSearchButton(onClick = onOpenSearch)
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            } else {
                val (hdrTitle, hdrCount) = when (subView) {
                    LibrarySubView.HISTORY -> "Watch History" to "${history.size} videos"
                    LibrarySubView.WATCH_LATER -> "Watch Later" to "${watchLater.size} videos"
                    LibrarySubView.LIKED -> "Liked Videos" to "${likedVideos.size} videos"
                    LibrarySubView.DOWNLOADS -> "Downloads" to "${completedSingles.size + downloadedPlaylists.sumOf { it.videoCount }} items"
                    LibrarySubView.ROOT -> "Library" to null
                }
                LumenNestedHeader(
                    title = hdrTitle,
                    subtitle = hdrCount,
                    onBack = { onSubViewChange(LibrarySubView.ROOT) },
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
                                contentDescription = "Filter collection",
                                tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        OrganizeButton(
                            onClick = { showOrganizeSheet = true },
                            isActive = (subView == LibrarySubView.WATCH_LATER && watchLaterSort.option != SortOption.CUSTOM_ORDER) ||
                                (subView == LibrarySubView.LIKED && likedSort.option != SortOption.RECENTLY_ADDED) ||
                                (subView == LibrarySubView.HISTORY && historySort.option != SortOption.LAST_WATCHED) ||
                                (subView == LibrarySubView.DOWNLOADS && downloadsSort.option != SortOption.RECENTLY_ADDED),
                            contentDescription = "Organize collection",
                        )
                        CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
                        if (subView == LibrarySubView.HISTORY || subView == LibrarySubView.WATCH_LATER || subView == LibrarySubView.LIKED) {
                            Box {
                                IconButton(onClick = { showHeaderOverflow = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                                }
                                DropdownMenu(
                                    expanded = showHeaderOverflow,
                                    onDismissRequest = { showHeaderOverflow = false },
                                ) {
                                    if (subView == LibrarySubView.HISTORY) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(if (prefs.pauseWatchHistory) "Resume Watch History" else "Pause Watch History")
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    if (prefs.pauseWatchHistory) Icons.Outlined.PlayCircleOutline else Icons.Outlined.PauseCircleOutline,
                                                    contentDescription = null,
                                                )
                                            },
                                            onClick = {
                                                showHeaderOverflow = false
                                                onTogglePauseHistory(!prefs.pauseWatchHistory)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Clear Watch History…", color = MaterialTheme.colorScheme.primary) },
                                            leadingIcon = {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            },
                                            onClick = {
                                                showHeaderOverflow = false
                                                showClearHistoryDialog = true
                                            },
                                        )
                                    }
                                    if (activeCollectionVideos.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Select Multiple") },
                                            leadingIcon = { Icon(Icons.Rounded.CheckBox, contentDescription = null) },
                                            onClick = {
                                                showHeaderOverflow = false
                                                isMultiSelectMode = true
                                                selectedIds = emptySet()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showSearchBar && subView != LibrarySubView.ROOT,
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
                    placeholder = "Filter by title or channel",
                    onQueryChange = { filterQuery = it },
                    onClose = {
                        filterQuery = ""
                        showSearchBar = false
                    },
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
                verticalArrangement = Arrangement.spacedBy(if (viewMode == CollectionViewMode.GRID) AppConfig.GRID_GUTTER_DP.dp else 8.dp),
            ) {
                when (subView) {
                    LibrarySubView.ROOT -> {
                        item(key = "lib_shortcuts") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LibraryShortcutCard(
                                        icon = Icons.Outlined.History,
                                        label = "History",
                                        count = history.size,
                                        badge = if (prefs.pauseWatchHistory) "Paused" else null,
                                        onClick = { onSubViewChange(LibrarySubView.HISTORY) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    LibraryShortcutCard(
                                        icon = Icons.Outlined.WatchLater,
                                        label = "Watch Later",
                                        count = watchLater.size,
                                        onClick = { onSubViewChange(LibrarySubView.WATCH_LATER) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LibraryShortcutCard(
                                        icon = Icons.Outlined.FavoriteBorder,
                                        label = "Liked",
                                        count = likedVideos.size,
                                        onClick = { onSubViewChange(LibrarySubView.LIKED) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    LibraryShortcutCard(
                                        icon = Icons.Outlined.DownloadDone,
                                        label = "Downloads",
                                        count = completedSingles.size + downloadedPlaylists.sumOf { it.videoCount },
                                        onClick = { onSubViewChange(LibrarySubView.DOWNLOADS) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        if (history.isNotEmpty()) {
                            item(key = "lib_recent_header") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Recently Watched",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    TextButton(onClick = { onSubViewChange(LibrarySubView.HISTORY) }) {
                                        Text("See All")
                                    }
                                }
                            }
                            item(key = "lib_recent_strip") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(AppConfig.CAROUSEL_ITEM_GAP_DP.dp)) {
                                    items(history.take(12), key = { "rh_${it.id}" }) { video ->
                                        LumenVideoGridItem(
                                            video = video,
                                            onClick = { onPlayVideo(video) },
                                            onChannelClick = if (video.channelUrl.isNotBlank()) {
                                                { onOpenChannel(video.channelUrl) }
                                            } else null,
                                            modifier = Modifier.width(220.dp),
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "lib_playlists_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Playlists (${sortedPlaylists.size})",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                TextButton(onClick = { showNewPlaylistDialog = true }) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New")
                                }
                            }
                        }

                        if (sortedPlaylists.isEmpty()) {
                            item(key = "lib_playlists_empty") {
                                EmptyStateView(
                                    icon = Icons.Outlined.PlaylistPlay,
                                    title = "No playlists yet",
                                    subtitle = "Create local playlists or save YouTube playlists for strict scoped playback.",
                                    actionLabel = "Create Playlist",
                                    onAction = { showNewPlaylistDialog = true },
                                )
                            }
                        } else if (viewMode == CollectionViewMode.GRID) {
                            items(sortedPlaylists.chunked(2), key = { r -> "plg_${r.joinToString("_") { it.id }}" }) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
                                ) {
                                    pair.forEach { pl ->
                                        var cardMenuExpanded by remember { mutableStateOf(false) }
                                        LumenPlaylistCard(
                                            playlist = pl,
                                            isGrid = true,
                                            onClick = { onOpenPlaylist(pl) },
                                            trailing = {
                                                Box {
                                                    IconButton(
                                                        onClick = { cardMenuExpanded = true },
                                                        modifier = Modifier.testTag("playlist_organize_menu_${pl.id}"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.MoreVert,
                                                            contentDescription = "Organize playlist",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                    DropdownMenu(
                                                        expanded = cardMenuExpanded,
                                                        onDismissRequest = { cardMenuExpanded = false },
                                                    ) {
                                                        DropdownMenuItem(
                                                            text = { Text(if (pl.isPinned) "Unpin Playlist" else "Pin Playlist") },
                                                            leadingIcon = {
                                                                Icon(
                                                                    if (pl.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                                    contentDescription = null,
                                                                )
                                                            },
                                                            onClick = {
                                                                cardMenuExpanded = false
                                                                onTogglePinPlaylist(pl.id, !pl.isPinned)
                                                            },
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("Open & Select Videos") },
                                                            leadingIcon = { Icon(Icons.Outlined.CheckBox, contentDescription = null) },
                                                            onClick = {
                                                                cardMenuExpanded = false
                                                                onOpenPlaylistMultiSelect(pl)
                                                            },
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("Duplicate Playlist") },
                                                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                                            onClick = {
                                                                cardMenuExpanded = false
                                                                duplicateTargetPlaylist = pl
                                                            },
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("Merge Into Playlist...") },
                                                            leadingIcon = { Icon(Icons.Outlined.MergeType, contentDescription = null) },
                                                            onClick = {
                                                                cardMenuExpanded = false
                                                                mergeSourcePlaylist = pl
                                                            },
                                                        )
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        } else {
                            items(sortedPlaylists, key = { "pl_${it.id}" }) { pl ->
                                var cardMenuExpanded by remember { mutableStateOf(false) }
                                LumenPlaylistCard(
                                    playlist = pl,
                                    isGrid = false,
                                    onClick = { onOpenPlaylist(pl) },
                                    trailing = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { onTogglePinPlaylist(pl.id, !pl.isPinned) }) {
                                                Icon(
                                                    imageVector = if (pl.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                    contentDescription = if (pl.isPinned) "Unpin playlist" else "Pin playlist",
                                                    tint = if (pl.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                            Box {
                                                IconButton(
                                                    onClick = { cardMenuExpanded = true },
                                                    modifier = Modifier.testTag("playlist_organize_menu_${pl.id}"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MoreVert,
                                                        contentDescription = "Organize playlist",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = cardMenuExpanded,
                                                    onDismissRequest = { cardMenuExpanded = false },
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("Open & Select Videos") },
                                                        leadingIcon = { Icon(Icons.Outlined.CheckBox, contentDescription = null) },
                                                        onClick = {
                                                            cardMenuExpanded = false
                                                            onOpenPlaylistMultiSelect(pl)
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Duplicate Playlist") },
                                                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                                        onClick = {
                                                            cardMenuExpanded = false
                                                            duplicateTargetPlaylist = pl
                                                        },
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Merge Into Playlist...") },
                                                        leadingIcon = { Icon(Icons.Outlined.MergeType, contentDescription = null) },
                                                        onClick = {
                                                            cardMenuExpanded = false
                                                            mergeSourcePlaylist = pl
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }

                    LibrarySubView.HISTORY -> {
                        if (prefs.pauseWatchHistory) {
                            item(key = "hist_paused_banner") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = extras.crimsonSoft,
                                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Outlined.PauseCircleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Watch history is paused",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(onClick = { onTogglePauseHistory(false) }) {
                                            Text("Resume", color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                        if (filteredHistory.isEmpty()) {
                            item(key = "hist_empty") {
                                EmptyStateView(Icons.Outlined.History, "No watch history", if (qLower.isNotEmpty()) "No matches for \"$filterQuery\"." else "Videos you watch will appear here with resume progress.")
                            }
                        } else if (viewMode == CollectionViewMode.GRID) {
                            items(filteredHistory.chunked(2), key = { r -> "hg_${r.joinToString("_") { it.id }}" }) { pair ->
                                LibraryVideoGridRow(
                                    pair = pair,
                                    selectedIds = selectedIds,
                                    isMultiSelectMode = isMultiSelectMode,
                                    likedIds = likedIds,
                                    watchLaterIds = watchLaterIds,
                                    removeLabel = "Remove from History",
                                    onVideoClick = { v ->
                                        if (isMultiSelectMode) selectedIds = if (v.id in selectedIds) selectedIds - v.id else selectedIds + v.id
                                        else onPlayVideo(v)
                                    },
                                    onLongClick = { v ->
                                        isMultiSelectMode = true
                                        selectedIds = selectedIds + v.id
                                    },
                                    onChannelClick = onOpenChannel,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onSaveToPlaylist = { playlistPickerTargets = listOf(it) },
                                    onToggleWatchLater = { onToggleWatchLater(it, it.id !in watchLaterIds) },
                                    onToggleLike = onToggleLike,
                                    onDownload = onRequestDownload,
                                    onRemove = { onDeleteHistoryItem(it.id) },
                                    onRemoveAllFromChannel = { onRemoveHistoryForChannel(it.channelId, it.channelName) },
                                )
                            }
                        } else {
                            items(filteredHistory, key = { "hist_${it.id}" }) { video ->
                                LibraryVideoListRow(
                                    video = video,
                                    isSelected = video.id in selectedIds,
                                    isMultiSelectMode = isMultiSelectMode,
                                    isReorderMode = false,
                                    index = 0,
                                    totalCount = 0,
                                    swipeEnabled = !isMultiSelectMode,
                                    isLiked = video.id in likedIds,
                                    isWatchLater = video.id in watchLaterIds,
                                    removeLabel = "Remove from History",
                                    onClick = {
                                        if (isMultiSelectMode) selectedIds = if (video.id in selectedIds) selectedIds - video.id else selectedIds + video.id
                                        else onPlayVideo(video)
                                    },
                                    onLongClick = {
                                        isMultiSelectMode = true
                                        selectedIds = selectedIds + video.id
                                    },
                                    onChannelClick = onOpenChannel,
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onSaveToPlaylist = { playlistPickerTargets = listOf(video) },
                                    onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                    onToggleLike = { onToggleLike(video) },
                                    onDownload = { onRequestDownload(video) },
                                    onRemove = { onDeleteHistoryItem(video.id) },
                                    onRemoveAllFromChannel = { onRemoveHistoryForChannel(video.channelId, video.channelName) },
                                    onMoveUp = {},
                                    onMoveDown = {},
                                )
                            }
                        }
                    }

                    LibrarySubView.WATCH_LATER -> {
                        if (filteredWatchLater.isEmpty()) {
                            item(key = "wl_empty") {
                                EmptyStateView(Icons.Outlined.WatchLater, "Watch Later is empty", if (qLower.isNotEmpty()) "No matches for \"$filterQuery\"." else "Tap Watch Later on any video to queue it up.")
                            }
                        } else {
                            if (!isMultiSelectMode) {
                                item(key = "wl_play_all") {
                                    Button(
                                        onClick = { onPlayPlaylist(filteredWatchLater, 0, "Watch Later") },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        shape = RoundedCornerShape(999.dp),
                                    ) { Text("Play All", color = Color.White) }
                                }
                            }
                            if (viewMode == CollectionViewMode.GRID && !isReorderMode) {
                                items(filteredWatchLater.chunked(2), key = { r -> "wlg_${r.joinToString("_") { it.id }}" }) { pair ->
                                    LibraryVideoGridRow(
                                        pair = pair,
                                        selectedIds = selectedIds,
                                        isMultiSelectMode = isMultiSelectMode,
                                        likedIds = likedIds,
                                        watchLaterIds = watchLaterIds,
                                        removeLabel = "Remove from Watch Later",
                                        onVideoClick = { v ->
                                            if (isMultiSelectMode) selectedIds = if (v.id in selectedIds) selectedIds - v.id else selectedIds + v.id
                                            else onPlayPlaylist(filteredWatchLater, filteredWatchLater.indexOf(v).coerceAtLeast(0), "Watch Later")
                                        },
                                        onLongClick = { v ->
                                            isMultiSelectMode = true
                                            selectedIds = selectedIds + v.id
                                        },
                                        onChannelClick = onOpenChannel,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSaveToPlaylist = { playlistPickerTargets = listOf(it) },
                                        onToggleWatchLater = { onToggleWatchLater(it, false) },
                                        onToggleLike = onToggleLike,
                                        onDownload = onRequestDownload,
                                        onRemove = { onToggleWatchLater(it, false) },
                                    )
                                }
                            } else {
                                itemsIndexed(filteredWatchLater, key = { _, v -> "wl_${v.id}" }) { idx, video ->
                                    LibraryVideoListRow(
                                        video = video,
                                        isSelected = video.id in selectedIds,
                                        isMultiSelectMode = isMultiSelectMode,
                                        isReorderMode = isReorderMode,
                                        index = idx,
                                        totalCount = filteredWatchLater.size,
                                        swipeEnabled = !isMultiSelectMode && !isReorderMode,
                                        isLiked = video.id in likedIds,
                                        isWatchLater = true,
                                        removeLabel = "Remove from Watch Later",
                                        onClick = {
                                            if (isMultiSelectMode) selectedIds = if (video.id in selectedIds) selectedIds - video.id else selectedIds + video.id
                                            else if (!isReorderMode) onPlayPlaylist(filteredWatchLater, idx, "Watch Later")
                                        },
                                        onLongClick = {
                                            if (!isReorderMode) {
                                                isMultiSelectMode = true
                                                selectedIds = selectedIds + video.id
                                            }
                                        },
                                        onChannelClick = onOpenChannel,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSaveToPlaylist = { playlistPickerTargets = listOf(video) },
                                        onToggleWatchLater = { onToggleWatchLater(video, false) },
                                        onToggleLike = { onToggleLike(video) },
                                        onDownload = { onRequestDownload(video) },
                                        onRemove = { onToggleWatchLater(video, false) },
                                        onMoveUp = { onReorderWatchLater(idx, idx - 1) },
                                        onMoveDown = { onReorderWatchLater(idx, idx + 1) },
                                    )
                                }
                            }
                        }
                    }

                    LibrarySubView.LIKED -> {
                        if (filteredLiked.isEmpty()) {
                            item(key = "lk_empty") {
                                EmptyStateView(Icons.Outlined.FavoriteBorder, "No liked videos", if (qLower.isNotEmpty()) "No matches for \"$filterQuery\"." else "Favorite videos in the player or notification shade.")
                            }
                        } else {
                            if (!isMultiSelectMode) {
                                item(key = "lk_play_all") {
                                    Button(
                                        onClick = { onPlayPlaylist(filteredLiked, 0, "Liked Videos") },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                        shape = RoundedCornerShape(999.dp),
                                    ) { Text("Play All", color = Color.White) }
                                }
                            }
                            if (viewMode == CollectionViewMode.GRID) {
                                items(filteredLiked.chunked(2), key = { r -> "lkg_${r.joinToString("_") { it.id }}" }) { pair ->
                                    LibraryVideoGridRow(
                                        pair = pair,
                                        selectedIds = selectedIds,
                                        isMultiSelectMode = isMultiSelectMode,
                                        likedIds = likedIds,
                                        watchLaterIds = watchLaterIds,
                                        removeLabel = "Remove from Liked",
                                        onVideoClick = { v ->
                                            if (isMultiSelectMode) selectedIds = if (v.id in selectedIds) selectedIds - v.id else selectedIds + v.id
                                            else onPlayPlaylist(filteredLiked, filteredLiked.indexOf(v).coerceAtLeast(0), "Liked Videos")
                                        },
                                        onLongClick = { v ->
                                            isMultiSelectMode = true
                                            selectedIds = selectedIds + v.id
                                        },
                                        onChannelClick = onOpenChannel,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSaveToPlaylist = { playlistPickerTargets = listOf(it) },
                                        onToggleWatchLater = { onToggleWatchLater(it, it.id !in watchLaterIds) },
                                        onToggleLike = { onRemoveLikedWithUndo(it) },
                                        onDownload = onRequestDownload,
                                        onRemove = { onRemoveLikedWithUndo(it) },
                                    )
                                }
                            } else {
                                itemsIndexed(filteredLiked, key = { _, v -> "lk_${v.id}" }) { idx, video ->
                                    LibraryVideoListRow(
                                        video = video,
                                        isSelected = video.id in selectedIds,
                                        isMultiSelectMode = isMultiSelectMode,
                                        isReorderMode = false,
                                        index = idx,
                                        totalCount = filteredLiked.size,
                                        swipeEnabled = !isMultiSelectMode,
                                        isLiked = true,
                                        isWatchLater = video.id in watchLaterIds,
                                        removeLabel = "Remove from Liked",
                                        onClick = {
                                            if (isMultiSelectMode) selectedIds = if (video.id in selectedIds) selectedIds - video.id else selectedIds + video.id
                                            else onPlayPlaylist(filteredLiked, idx, "Liked Videos")
                                        },
                                        onLongClick = {
                                            isMultiSelectMode = true
                                            selectedIds = selectedIds + video.id
                                        },
                                        onChannelClick = onOpenChannel,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSaveToPlaylist = { playlistPickerTargets = listOf(video) },
                                        onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                        onToggleLike = { onRemoveLikedWithUndo(video) },
                                        onDownload = { onRequestDownload(video) },
                                        onRemove = { onRemoveLikedWithUndo(video) },
                                        onMoveUp = {},
                                        onMoveDown = {},
                                    )
                                }
                            }
                        }
                    }

                    LibrarySubView.DOWNLOADS -> {
                        if (activeDownloads.isNotEmpty()) {
                            item(key = "dl_active_hdr") {
                                Text("Active", style = MaterialTheme.typography.titleLarge)
                            }
                            items(activeDownloads, key = { "dla_${it.videoId}" }) { dl ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.5.dp, extras.glassHairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(dl.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                                val stats = activeTransfers[dl.videoId]
                                                val subtitle = when {
                                                    dl.status == DownloadStatus.MUXING.name || stats?.mode == "muxing" ->
                                                        "Muxing MP4…"
                                                    stats != null -> buildList {
                                                        add("${(dl.progress * 100).toInt()}%")
                                                        if (stats.bytesPerSec > 0L) add(DownloadSpeedFormatter.formatSpeed(stats.bytesPerSec))
                                                        if (stats.totalBytes > 0L) {
                                                            add("${DownloadSpeedFormatter.formatMb(stats.downloadedBytes)} / ${DownloadSpeedFormatter.formatMb(stats.totalBytes)}")
                                                        } else if (stats.downloadedBytes > 0L) {
                                                            add(DownloadSpeedFormatter.formatMb(stats.downloadedBytes))
                                                        }
                                                        stats.etaSeconds?.let { add("ETA ${DownloadSpeedFormatter.formatEta(it)}") }
                                                    }.joinToString(" · ")
                                                    dl.status == DownloadStatus.QUEUED.name ->
                                                        "Queued · ${dl.qualityLabel}"
                                                    else ->
                                                        "${(dl.progress * 100).toInt()}% · ${dl.qualityLabel}"
                                                }
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(onClick = { onCancelDownload(dl.videoId) }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Cancel download")
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { dl.progress.coerceIn(0f, 1f) },
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }

                        if (downloadedPlaylists.isNotEmpty()) {
                            item(key = "dl_pl_hdr") {
                                Text("Downloaded Playlists", style = MaterialTheme.typography.titleLarge)
                            }
                            if (viewMode == CollectionViewMode.GRID) {
                                items(downloadedPlaylists.chunked(2), key = { r -> "dlp_${r.joinToString("_") { it.id }}" }) { pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp), modifier = Modifier.fillMaxWidth()) {
                                        pair.forEach { pl ->
                                            LumenPlaylistCard(
                                                playlist = pl,
                                                isGrid = true,
                                                onClick = { onOpenDownloadedPlaylist(pl.id, pl.name, pl.thumbnailUrl) },
                                                trailing = {
                                                    IconButton(onClick = { onToggleDownloadedPlaylistPinned(pl.id, !pl.isPinned) }) {
                                                        Icon(
                                                            imageVector = if (pl.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                            contentDescription = if (pl.isPinned) "Unpin downloaded playlist" else "Pin downloaded playlist",
                                                            tint = if (pl.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp),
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
                                items(downloadedPlaylists, key = { "dlpl_${it.id}" }) { pl ->
                                    LumenPlaylistCard(
                                        playlist = pl,
                                        isGrid = false,
                                        onClick = { onOpenDownloadedPlaylist(pl.id, pl.name, pl.thumbnailUrl) },
                                        trailing = {
                                            IconButton(onClick = { onToggleDownloadedPlaylistPinned(pl.id, !pl.isPinned) }) {
                                                Icon(
                                                    imageVector = if (pl.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                                    contentDescription = if (pl.isPinned) "Unpin downloaded playlist" else "Pin downloaded playlist",
                                                    tint = if (pl.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        if (singleDownloadVideos.isNotEmpty()) {
                            item(key = "dl_singles_hdr") {
                                Text("Videos & Audio", style = MaterialTheme.typography.titleLarge)
                            }
                            if (viewMode == CollectionViewMode.GRID) {
                                items(singleDownloadVideos.chunked(2), key = { r -> "dlg_${r.joinToString("_") { it.id }}" }) { pair ->
                                    LibraryVideoGridRow(
                                        pair = pair,
                                        selectedIds = selectedIds,
                                        isMultiSelectMode = isMultiSelectMode,
                                        likedIds = likedIds,
                                        watchLaterIds = watchLaterIds,
                                        removeLabel = "Delete Download",
                                        onVideoClick = { v ->
                                            if (isMultiSelectMode) selectedIds = if (v.id in selectedIds) selectedIds - v.id else selectedIds + v.id
                                            else onPlayVideo(v)
                                        },
                                        onLongClick = { v ->
                                            isMultiSelectMode = true
                                            selectedIds = selectedIds + v.id
                                        },
                                        onChannelClick = onOpenChannel,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSaveToPlaylist = { playlistPickerTargets = listOf(it) },
                                        onToggleWatchLater = { onToggleWatchLater(it, it.id !in watchLaterIds) },
                                        onToggleLike = onToggleLike,
                                        onDownload = null,
                                        onRemove = { onDeleteDownload(it.id) },
                                    )
                                }
                            } else {
                                items(singleDownloadVideos, key = { "dls_${it.id}" }) { video ->
                                    LibraryVideoListRow(
                                        video = video,
                                        isSelected = video.id in selectedIds,
                                        isMultiSelectMode = isMultiSelectMode,
                                        isReorderMode = false,
                                        index = 0,
                                        totalCount = 0,
                                        swipeEnabled = !isMultiSelectMode,
                                        isLiked = video.id in likedIds,
                                        isWatchLater = video.id in watchLaterIds,
                                        removeLabel = "Delete Download",
                                        onClick = {
                                            if (isMultiSelectMode) selectedIds = if (video.id in selectedIds) selectedIds - video.id else selectedIds + video.id
                                            else onPlayVideo(video)
                                        },
                                        onLongClick = {
                                            isMultiSelectMode = true
                                            selectedIds = selectedIds + video.id
                                        },
                                        onChannelClick = onOpenChannel,
                                        onPlayNext = onPlayNext,
                                        onAddToQueue = onAddToQueue,
                                        onSaveToPlaylist = { playlistPickerTargets = listOf(video) },
                                        onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                        onToggleLike = { onToggleLike(video) },
                                        onDownload = null,
                                        onRemove = { onDeleteDownload(video.id) },
                                        onMoveUp = {},
                                        onMoveDown = {},
                                    )
                                }
                            }
                        }

                        if (activeDownloads.isEmpty() && downloadedPlaylists.isEmpty() && completedSingles.isEmpty()) {
                            item(key = "dl_empty") {
                                EmptyStateView(
                                    icon = Icons.Outlined.DownloadDone,
                                    title = "No downloads yet",
                                    subtitle = "Save real MP4 videos or M4A audio files for offline playback anytime.",
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isMultiSelectMode && subView != LibrarySubView.ROOT) {
            val pickedVideos = activeCollectionVideos.filter { it.id in visibleSelectedIds }
            BatchActionBar(
                selectedCount = visibleSelectedIds.size,
                allSelected = allActiveSelected,
                onToggleSelectAll = {
                    val visibleIds = activeCollectionVideos.map { it.id }.toSet()
                    selectedIds = if (allActiveSelected) selectedIds - visibleIds
                    else selectedIds + visibleIds
                },
                actions = if (subView == LibrarySubView.DOWNLOADS) {
                    listOf(
                        BatchAction("Add to Playlist", Icons.Outlined.PlaylistAdd) {
                            playlistPickerTargets = pickedVideos
                        },
                        BatchAction("Folder", Icons.Outlined.DriveFileMove) {
                            showMoveDownloadsDialog = true
                        },
                        BatchAction("Queue", Icons.Outlined.PlaylistPlay) {
                            pickedVideos.forEachIndexed { idx, video ->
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
                            BatchAction("Add to Playlist", Icons.Outlined.PlaylistAdd) {
                                playlistPickerTargets = pickedVideos
                            },
                        )
                        if (subView != LibrarySubView.WATCH_LATER) {
                            add(
                                BatchAction("Watch Later", Icons.Outlined.WatchLater) {
                                    pickedVideos.forEach { onToggleWatchLater(it, true) }
                                    isMultiSelectMode = false
                                    selectedIds = emptySet()
                                },
                            )
                        }
                        if (pickedVideos.size == 1) {
                            add(
                                BatchAction("Download", Icons.Outlined.Download) {
                                    onRequestDownload(pickedVideos.first())
                                    isMultiSelectMode = false
                                    selectedIds = emptySet()
                                },
                            )
                        }
                        add(
                            BatchAction("Remove", Icons.Outlined.DeleteOutline, isDestructive = true) {
                                when (subView) {
                                    LibrarySubView.WATCH_LATER -> onBatchRemoveWatchLater(visibleSelectedIds)
                                    LibrarySubView.LIKED -> onBatchRemoveLiked(visibleSelectedIds)
                                    LibrarySubView.HISTORY -> visibleSelectedIds.forEach(onDeleteHistoryItem)
                                    LibrarySubView.DOWNLOADS, LibrarySubView.ROOT -> Unit
                                }
                                isMultiSelectMode = false
                                selectedIds = emptySet()
                            },
                        )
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

    if (showOrganizeSheet && subView == LibrarySubView.DOWNLOADS) {
        DownloadsOrganizeSheet(
            currentSort = downloadsSort,
            viewMode = viewMode,
            onSelectSort = { pref -> onSortChange("library_downloads", pref) },
            onToggleViewMode = onToggleViewMode,
            onEnterMultiSelect = {
                isReorderMode = false
                isMultiSelectMode = true
                selectedIds = emptySet()
            },
            onOpenOrganizerMigration = onStartOrganizerDryRun,
            onDismiss = { showOrganizeSheet = false },
        )
    } else if (showOrganizeSheet) {
        val (sortKey, currentSort) = currentSortKeyAndPref
        val sortOptions = when (subView) {
            LibrarySubView.ROOT -> listOf(SortOption.RECENTLY_ADDED, SortOption.TITLE_AZ)
            LibrarySubView.HISTORY -> listOf(SortOption.LAST_WATCHED, SortOption.TITLE_AZ, SortOption.CHANNEL_AZ, SortOption.DURATION)
            LibrarySubView.WATCH_LATER -> listOf(
                SortOption.CUSTOM_ORDER,
                SortOption.RECENTLY_ADDED,
                SortOption.MOST_POPULAR,
                SortOption.TITLE_AZ,
                SortOption.CHANNEL_AZ,
                SortOption.DURATION,
            )
            LibrarySubView.LIKED -> listOf(
                SortOption.RECENTLY_ADDED,
                SortOption.MOST_POPULAR,
                SortOption.TITLE_AZ,
                SortOption.CHANNEL_AZ,
                SortOption.DURATION,
            )
            LibrarySubView.DOWNLOADS -> emptyList()
        }
        OrganizeBottomSheet(
            title = when (subView) {
                LibrarySubView.ROOT -> "Organize Library"
                LibrarySubView.HISTORY -> "Sort History"
                LibrarySubView.WATCH_LATER -> "Organize Watch Later"
                LibrarySubView.LIKED -> "Organize Liked"
                LibrarySubView.DOWNLOADS -> "Downloads"
            },
            sortOptions = sortOptions,
            currentSort = currentSort,
            onSelectSort = { pref -> onSortChange(sortKey, pref) },
            onDismiss = { showOrganizeSheet = false },
            showReorderToggle = subView == LibrarySubView.WATCH_LATER && watchLater.size > 1,
            isReorderMode = isReorderMode,
            onToggleReorderMode = {
                isMultiSelectMode = false
                isReorderMode = !isReorderMode
            },
            showMultiSelectToggle = subView != LibrarySubView.ROOT && activeCollectionVideos.isNotEmpty(),
            onEnterMultiSelect = {
                isReorderMode = false
                isMultiSelectMode = true
                selectedIds = emptySet()
            },
            extraActionLabel = "Export Backup (.json)",
            extraActionIcon = Icons.Outlined.FileDownload,
            onExtraAction = { showExportDialog = true },
        )
    }

    if (showMoveDownloadsDialog) {
        MoveToPlaylistSubfolderDialog(
            playlists = playlists,
            onSelectRoot = {
                onMoveDownloadsToPlaylist(visibleSelectedIds, null, null)
                isMultiSelectMode = false
                selectedIds = emptySet()
            },
            onSelectPlaylist = { pl ->
                onMoveDownloadsToPlaylist(visibleSelectedIds, pl.id, pl.name)
                isMultiSelectMode = false
                selectedIds = emptySet()
            },
            onDismiss = { showMoveDownloadsDialog = false },
        )
    }

    if (showExportDialog) {
        ExportBackupDialog(
            onLoadSnapshot = onLoadBackupSnapshot,
            onExport = onExportBackup,
            onDismiss = { showExportDialog = false },
        )
    }

    playlistPickerTargets?.let { targets ->
        val sourceLabel = when (subView) {
            LibrarySubView.WATCH_LATER -> "Watch Later"
            LibrarySubView.LIKED -> "Liked Videos"
            LibrarySubView.HISTORY -> "Watch History"
            LibrarySubView.DOWNLOADS -> "Downloads"
            LibrarySubView.ROOT -> null
        }
        PlaylistOrganizerSheet(
            videos = targets,
            playlists = playlists,
            playlistMembershipByVideo = playlistMembershipByVideo,
            sourcePlaylistId = null,
            sourcePlaylistName = sourceLabel,
            isSourceLocalEditable = false,
            onConfirmCopy = { targetIds, targetNames ->
                onCopyVideosToPlaylists(targetIds, targets, targetNames)
                playlistPickerTargets = null
                isMultiSelectMode = false
                selectedIds = emptySet()
            },
            onConfirmMove = { _, _, _ -> },
            onCreatePlaylist = onCreatePlaylistInline,
            onDismiss = { playlistPickerTargets = null },
        )
    }

    duplicateTargetPlaylist?.let { src ->
        PlaylistEditDialog(
            dialogTitle = "Duplicate Playlist",
            confirmLabel = "Duplicate",
            initialName = "${src.name} (Copy)",
            initialDescription = src.description,
            onConfirm = { name, _ -> onDuplicatePlaylist(src.id, name) },
            onDismiss = { duplicateTargetPlaylist = null },
        )
    }

    mergeSourcePlaylist?.let { src ->
        MergePlaylistSheet(
            sourcePlaylist = src,
            playlists = playlists,
            onConfirmMerge = { target ->
                onMergePlaylists(setOf(src.id), target.id, target.name)
            },
            onDismiss = { mergeSourcePlaylist = null },
        )
    }

    if (showNewPlaylistDialog) {
        PlaylistEditDialog(
            dialogTitle = "Create Playlist",
            confirmLabel = "Create",
            onConfirm = { name, desc -> onCreatePlaylist(name, desc, emptyList()) },
            onDismiss = { showNewPlaylistDialog = false },
        )
    }

    if (showClearHistoryDialog) {
        ScopedClearHistoryDialog(
            onConfirm = onClearHistoryScoped,
            onDismiss = { showClearHistoryDialog = false },
        )
    }
}

@Composable
private fun LibraryVideoGridRow(
    pair: List<VideoItem>,
    selectedIds: Set<String>,
    isMultiSelectMode: Boolean,
    likedIds: Set<String>,
    watchLaterIds: Set<String>,
    removeLabel: String,
    onVideoClick: (VideoItem) -> Unit,
    onLongClick: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onSaveToPlaylist: (VideoItem) -> Unit,
    onToggleWatchLater: (VideoItem) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onDownload: ((VideoItem) -> Unit)?,
    onRemove: (VideoItem) -> Unit,
    onRemoveAllFromChannel: ((VideoItem) -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
    ) {
        pair.forEach { video ->
            var menuExpanded by remember { mutableStateOf(false) }
            LumenVideoGridItem(
                video = video,
                isSelected = video.id in selectedIds,
                isMultiSelectMode = isMultiSelectMode,
                alphaBadge = video.resolvedQualityBadge,
                onClick = { onVideoClick(video) },
                onLongClick = { onLongClick(video) },
                onChannelClick = if (video.channelUrl.isNotBlank()) { { onChannelClick(video.channelUrl) } } else null,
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
                            removeLabel = removeLabel,
                            onDismiss = { menuExpanded = false },
                            onPlayNext = { onPlayNext(video) },
                            onAddToQueue = { onAddToQueue(video) },
                            onSaveToPlaylist = { onSaveToPlaylist(video) },
                            onToggleWatchLater = { onToggleWatchLater(video) },
                            onToggleLike = { onToggleLike(video) },
                            onDownload = onDownload?.let { cb -> { cb(video) } },
                            onGoToChannel = if (video.channelUrl.isNotBlank()) { { onChannelClick(video.channelUrl) } } else null,
                            onRemoveFromCollection = { onRemove(video) },
                            onRemoveAllFromChannel = onRemoveAllFromChannel?.let { cb -> { cb(video) } },
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun LibraryVideoListRow(
    video: VideoItem,
    isSelected: Boolean,
    isMultiSelectMode: Boolean,
    isReorderMode: Boolean,
    index: Int,
    totalCount: Int,
    swipeEnabled: Boolean,
    isLiked: Boolean,
    isWatchLater: Boolean,
    removeLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onChannelClick: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onSaveToPlaylist: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: (() -> Unit)?,
    onRemove: () -> Unit,
    onRemoveAllFromChannel: (() -> Unit)? = null,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val extras = LocalLumenExtras.current
    var menuExpanded by remember { mutableStateOf(false) }

    SwipeToDismissVideoRow(
        enabled = swipeEnabled,
        onRemove = onRemove,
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
                IconButton(onClick = onClick) {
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
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onChannelClick = if (video.channelUrl.isNotBlank() && !isMultiSelectMode) {
                        { onChannelClick(video.channelUrl) }
                    } else null,
                    trailing = if (isReorderMode) {
                        {
                            Row {
                                IconButton(enabled = index > 0, onClick = onMoveUp) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(enabled = index < totalCount - 1, onClick = onMoveDown) {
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
                                    isLiked = isLiked,
                                    isWatchLater = isWatchLater,
                                    removeLabel = removeLabel,
                                    onDismiss = { menuExpanded = false },
                                    onPlayNext = { onPlayNext(video) },
                                    onAddToQueue = { onAddToQueue(video) },
                                    onSaveToPlaylist = onSaveToPlaylist,
                                    onToggleWatchLater = onToggleWatchLater,
                                    onToggleLike = onToggleLike,
                                    onDownload = onDownload,
                                    onGoToChannel = if (video.channelUrl.isNotBlank()) { { onChannelClick(video.channelUrl) } } else null,
                                    onRemoveFromCollection = onRemove,
                                    onRemoveAllFromChannel = onRemoveAllFromChannel,
                                )
                            }
                        }
                    } else null,
                )
            }
        }
    }
}

@Composable
private fun LibraryShortcutCard(
    icon: ImageVector,
    label: String,
    count: Int,
    badge: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, extras.glassHairline),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
                if (badge != null) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$count items",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
