package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.config.AppConfig
import com.example.data.local.ChannelGroupEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.LumenBackupSnapshot
import com.example.domain.ExportFormat
import com.example.domain.ExportSelection
import com.example.domain.VideoSorter
import com.example.model.ChannelItem
import com.example.model.CollectionViewMode
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.VideoItem
import com.example.ui.components.BatchAction
import com.example.ui.components.BatchActionBar
import com.example.ui.components.CollectionViewToggleButton
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ExportBackupDialog
import com.example.ui.components.HeaderSearchButton
import com.example.ui.components.LumenChannelCard
import com.example.ui.components.LumenVideoCard
import com.example.ui.components.OrganizeBottomSheet
import com.example.ui.components.OrganizeButton
import com.example.ui.components.UnifiedVideoOverflowMenu
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.viewmodel.ImportPreviewState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    prefs: AppPreferences,
    subscriptions: List<ChannelItem>,
    groups: List<ChannelGroupEntity>,
    selectedGroupId: Long?,
    feedVideos: List<VideoItem>,
    isRefreshing: Boolean,
    viewMode: CollectionViewMode,
    importPreview: ImportPreviewState,
    bottomContentPadding: Dp,
    likedIds: Set<String> = emptySet(),
    watchLaterIds: Set<String> = emptySet(),
    listState: LazyListState = rememberLazyListState(),
    onSelectGroup: (Long?) -> Unit,
    onCreateGroup: (String) -> Unit,
    onDeleteGroup: (Long) -> Unit,
    onTogglePinGroup: (Long, Boolean) -> Unit,
    onReorderGroups: (List<Long>) -> Unit,
    onSetChannelGroups: (String, Set<Long>) -> Unit,
    onCreateGroupAndAssign: (String, String, (Long?) -> Unit) -> Unit = { _, _, cb -> cb(null) },
    onAddChannelsToGroup: (Set<String>, Long) -> Unit,
    onDeleteSubscriptions: (Set<String>) -> Unit,
    onSortChange: (String, SortPreference) -> Unit,
    onToggleViewMode: () -> Unit,
    onRefresh: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (ChannelItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onSaveToPlaylist: (VideoItem) -> Unit = {},
    onToggleWatchLater: (VideoItem, Boolean) -> Unit = { _, _ -> },
    onToggleLike: (VideoItem) -> Unit = {},
    onRequestDownload: (VideoItem) -> Unit = {},
    onImportFileSelected: (android.net.Uri) -> Unit,
    onSetImportTargetGroup: (Long?) -> Unit,
    onConfirmImport: () -> Unit,
    onDismissImport: () -> Unit,
    onLoadBackupSnapshot: suspend () -> LumenBackupSnapshot,
    onExportBackup: (android.net.Uri, ExportSelection, ExportFormat) -> Unit,
    onOpenSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    var subTab by remember { mutableIntStateOf(0) } // 0 = Feed, 1 = Channels
    var groupEditChannel by remember { mutableStateOf<ChannelItem?>(null) }
    var showOrganizeSheet by remember { mutableStateOf(false) }
    var showManageGroupsDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isMultiSelectMode by remember(subTab) { mutableStateOf(false) }
    var selectedChannelIds by remember(subTab) { mutableStateOf(setOf<String>()) }
    var showBatchGroupPicker by remember { mutableStateOf(false) }
    var showInlineSortMenu by remember { mutableStateOf(false) }

    val channelSort = prefs.sortFor("subs_channels", SortPreference(SortOption.TITLE_AZ, true))
    val rawFeedSort = prefs.sortFor("subs_feed", SortPreference(SortOption.NEWEST_TO_OLDEST, false))
    val feedSort = remember(rawFeedSort) { VideoSorter.canonicalSubscriptionSort(rawFeedSort) }

    LaunchedEffect(groups, selectedGroupId) {
        if (selectedGroupId != null && groups.none { it.groupId == selectedGroupId }) {
            onSelectGroup(null)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportFileSelected(uri)
    }

    val filteredChannels = remember(subscriptions, selectedGroupId, channelSort) {
        val base = if (selectedGroupId == null) subscriptions
        else subscriptions.filter { selectedGroupId in it.groupIds }
        when (channelSort.option) {
            SortOption.TITLE_AZ, SortOption.CHANNEL_AZ -> {
                val s = base.sortedBy { it.name.lowercase() }
                if (channelSort.ascending) s else s.reversed()
            }
            SortOption.RECENTLY_ADDED -> {
                val s = base.sortedByDescending { it.subscribedAt }
                if (channelSort.ascending) s.reversed() else s
            }
            else -> base
        }
    }
    val filteredVideos = remember(feedVideos, filteredChannels, selectedGroupId, feedSort) {
        val base = if (selectedGroupId == null) feedVideos
        else {
            val allowedIds = filteredChannels.map { it.id }.toSet()
            feedVideos.filter { it.channelId in allowedIds }
        }
        VideoSorter.sortVideos(base.distinctBy { it.id }, feedSort)
    }

    val refreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = refreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = refreshState,
                isRefreshing = isRefreshing,
                color = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
            )
        },
        modifier = modifier
            .fillMaxSize()
            .testTag("subscriptions_screen"),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(
                    start = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                    end = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                    top = 6.dp,
                    bottom = bottomContentPadding + if (isMultiSelectMode) 128.dp else 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
            ) {
                item(key = "subs_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 10.dp, end = 2.dp, top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Subscriptions",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { importLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                            modifier = Modifier.testTag("import_subscriptions_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileUpload,
                                contentDescription = "Import subscriptions CSV or JSON",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        OrganizeButton(
                            onClick = { showOrganizeSheet = true },
                            isActive = if (subTab == 0) {
                                feedSort.option != SortOption.NEWEST_TO_OLDEST
                            } else {
                                channelSort.option != SortOption.TITLE_AZ
                            },
                            contentDescription = "Organize subscriptions and groups",
                        )
                        if (subTab == 1) {
                            CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
                        }
                        HeaderSearchButton(onClick = onOpenSearch)
                    }
                }

                // Channel Groups horizontal chip bar
                item(key = "subs_groups_bar") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item(key = "group_all") {
                            FilterChip(
                                selected = selectedGroupId == null,
                                onClick = { onSelectGroup(null) },
                                label = {
                                    Text(
                                        text = "All",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extras.crimsonSoft,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                        items(groups, key = { "group_${it.groupId}" }) { group ->
                            FilterChip(
                                selected = selectedGroupId == group.groupId,
                                onClick = { onSelectGroup(group.groupId) },
                                leadingIcon = if (group.isPinned) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.PushPin,
                                            contentDescription = "Pinned",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else null,
                                label = {
                                    Text(
                                        text = group.name,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extras.crimsonSoft,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                }

                if (subscriptions.isNotEmpty()) {
                    item(key = "subs_mode_toggle") {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = subTab == 0,
                                onClick = { subTab = 0 },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                label = { Text("Feed") },
                            )
                            SegmentedButton(
                                selected = subTab == 1,
                                onClick = { subTab = 1 },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                label = { Text("Channels (${filteredChannels.size})") },
                            )
                        }
                    }
                }

                when {
                    subscriptions.isEmpty() -> {
                        item(key = "subs_empty") {
                            EmptyStateView(
                                icon = Icons.Outlined.PeopleOutline,
                                title = "No subscriptions yet",
                                subtitle = "Subscribe locally to any channel or import your YouTube Takeout CSV or NewPipe JSON export.",
                                actionLabel = "Import Subscriptions",
                                onAction = { importLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                            )
                        }
                    }
                    subTab == 0 && filteredVideos.isEmpty() -> {
                        item(key = "subs_feed_empty") {
                            EmptyStateView(
                                icon = Icons.Outlined.FolderOpen,
                                title = "No videos yet",
                                subtitle = "Pull down to fetch the latest uploads for this group.",
                                actionLabel = "Refresh Feed",
                                onAction = onRefresh,
                            )
                        }
                    }
                    subTab == 0 -> {
                        item(key = "subs_feed_sort_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${filteredVideos.size} ${if (filteredVideos.size == 1) "video" else "videos"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Box {
                                    FilterChip(
                                        selected = feedSort.option != SortOption.NEWEST_TO_OLDEST,
                                        onClick = { showInlineSortMenu = true },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapVert,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = feedSort.option.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = extras.crimsonSoft,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                        ),
                                        modifier = Modifier.testTag("subs_feed_sort_chip"),
                                    )
                                    DropdownMenu(
                                        expanded = showInlineSortMenu,
                                        onDismissRequest = { showInlineSortMenu = false },
                                    ) {
                                        VideoSorter.SUBSCRIPTION_FEED_SORT_OPTIONS.forEach { option ->
                                            val selected = feedSort.option == option
                                            val asc = VideoSorter.canonicalAscendingFor(option)
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    )
                                                },
                                                trailingIcon = if (selected) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "Selected",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                    }
                                                } else null,
                                                onClick = {
                                                    showInlineSortMenu = false
                                                    onSortChange("subs_feed", SortPreference(option, asc))
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        itemsIndexed(filteredVideos, key = { _, v -> "sub_v_${v.id}" }, contentType = { _, _ -> "video_card" }) { _, video ->
                            var menuExpanded by remember { mutableStateOf(false) }
                            val ch = subscriptions.firstOrNull { it.id == video.channelId }
                            LumenVideoCard(
                                video = video,
                                onClick = { onVideoClick(video) },
                                onChannelClick = ch?.let { { onChannelClick(it) } },
                                useRelativeUploadDates = true,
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
                                            onGoToChannel = ch?.let { { onChannelClick(it) } },
                                        )
                                    }
                                },
                            )
                        }
                    }
                    subTab == 1 && viewMode == CollectionViewMode.GRID && !isMultiSelectMode -> {
                        val rows = filteredChannels.chunked(2)
                        itemsIndexed(rows, key = { idx, row -> "sub_r_${idx}_${row.joinToString("_") { it.id }}" }) { _, pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
                            ) {
                                pair.forEach { channel ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        LumenChannelCard(
                                            channel = channel,
                                            isGrid = true,
                                            onClick = { onChannelClick(channel) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        IconButton(
                                            onClick = { groupEditChannel = channel },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .testTag("sub_grid_group_tag_${channel.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FolderOpen,
                                                contentDescription = "Assign ${channel.name} to groups",
                                                tint = if (channel.groupIds.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    else -> {
                        itemsIndexed(filteredChannels, key = { idx, ch -> "sub_ch_${idx}_${ch.id}" }) { _, channel ->
                            val isSelected = channel.id in selectedChannelIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isSelected) Modifier.background(extras.crimsonSoft, RoundedCornerShape(12.dp))
                                        else Modifier,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isMultiSelectMode) {
                                    IconButton(
                                        onClick = {
                                            selectedChannelIds = if (isSelected) selectedChannelIds - channel.id else selectedChannelIds + channel.id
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
                                    LumenChannelCard(
                                        channel = channel,
                                        isGrid = false,
                                        onClick = {
                                            if (isMultiSelectMode) {
                                                selectedChannelIds = if (isSelected) selectedChannelIds - channel.id else selectedChannelIds + channel.id
                                            } else {
                                                onChannelClick(channel)
                                            }
                                        },
                                        trailing = if (!isMultiSelectMode) {
                                            {
                                                IconButton(
                                                    onClick = { groupEditChannel = channel },
                                                    modifier = Modifier.testTag("sub_row_group_tag_${channel.id}"),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.FolderOpen,
                                                        contentDescription = "Assign ${channel.name} to groups",
                                                        tint = if (channel.groupIds.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp),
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
            }

            if (isMultiSelectMode && subTab == 1) {
                BatchActionBar(
                    selectedCount = selectedChannelIds.size,
                    actions = listOf(
                        BatchAction("Move to Group", Icons.Outlined.FolderOpen) {
                            showBatchGroupPicker = true
                        },
                        BatchAction("Unsubscribe", Icons.Outlined.DeleteOutline, isDestructive = true) {
                            onDeleteSubscriptions(selectedChannelIds)
                            isMultiSelectMode = false
                            selectedChannelIds = emptySet()
                        },
                    ),
                    onCancel = {
                        isMultiSelectMode = false
                        selectedChannelIds = emptySet()
                    },
                    bottomClearance = (bottomContentPadding - 24.dp).coerceAtLeast(0.dp),
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    if (showOrganizeSheet) {
        OrganizeBottomSheet(
            title = if (subTab == 0) "Sort Subscription Feed" else "Organize Subscriptions",
            sortOptions = if (subTab == 0) {
                VideoSorter.SUBSCRIPTION_FEED_SORT_OPTIONS
            } else {
                listOf(SortOption.TITLE_AZ, SortOption.RECENTLY_ADDED)
            },
            currentSort = if (subTab == 0) feedSort else channelSort,
            onSelectSort = { pref ->
                if (subTab == 0) onSortChange("subs_feed", VideoSorter.canonicalSubscriptionSort(pref))
                else onSortChange("subs_channels", pref)
            },
            onDismiss = { showOrganizeSheet = false },
            showDirectionToggle = subTab != 0,
            showReorderToggle = groups.size > 1,
            onToggleReorderMode = { showManageGroupsDialog = true },
            showMultiSelectToggle = subTab == 1 && filteredChannels.isNotEmpty(),
            onEnterMultiSelect = {
                isMultiSelectMode = true
                selectedChannelIds = emptySet()
            },
            extraActionLabel = if (groups.isNotEmpty()) "Manage & Pin Groups" else "Export Backup (.json)",
            extraActionIcon = if (groups.isNotEmpty()) Icons.Outlined.PushPin else Icons.Outlined.FileDownload,
            onExtraAction = {
                if (groups.isNotEmpty()) showManageGroupsDialog = true
                else showExportDialog = true
            },
        )
    }

    if (showManageGroupsDialog) {
        AlertDialog(
            onDismissRequest = { showManageGroupsDialog = false },
            title = { Text("Manage Channel Groups") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (groups.isEmpty()) {
                        Text("No groups yet.")
                    } else {
                        groups.forEachIndexed { idx, group ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = group.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { onTogglePinGroup(group.groupId, !group.isPinned) }) {
                                        Icon(
                                            imageVector = if (group.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = if (group.isPinned) "Unpin" else "Pin",
                                            tint = if (group.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = {
                                            val ids = groups.map { it.groupId }.toMutableList()
                                            val moved = ids.removeAt(idx)
                                            ids.add(idx - 1, moved)
                                            onReorderGroups(ids)
                                        },
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        enabled = idx < groups.lastIndex,
                                        onClick = {
                                            val ids = groups.map { it.groupId }.toMutableList()
                                            val moved = ids.removeAt(idx)
                                            ids.add(idx + 1, moved)
                                            onReorderGroups(ids)
                                        },
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManageGroupsDialog = false }) { Text("Done") }
            },
        )
    }

    if (showBatchGroupPicker) {
        AlertDialog(
            onDismissRequest = { showBatchGroupPicker = false },
            title = { Text("Move ${selectedChannelIds.size} channels to Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (groups.isEmpty()) {
                        Text("No groups yet. Create groups inside the Groups tab.")
                    } else {
                        groups.forEach { group ->
                            Surface(
                                onClick = {
                                    onAddChannelsToGroup(selectedChannelIds, group.groupId)
                                    showBatchGroupPicker = false
                                    isMultiSelectMode = false
                                    selectedChannelIds = emptySet()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(group.name, modifier = Modifier.padding(14.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchGroupPicker = false }) { Text("Close") }
            },
        )
    }

    if (showExportDialog) {
        ExportBackupDialog(
            onLoadSnapshot = onLoadBackupSnapshot,
            onExport = onExportBackup,
            onDismiss = { showExportDialog = false },
        )
    }

    groupEditChannel?.let { channel ->
        com.example.ui.components.AssignToGroupsSheet(
            channelName = channel.name,
            channelId = channel.id,
            groups = groups,
            groupIcons = prefs.groupIcons,
            initialGroupIds = channel.groupIds,
            allowCreateGroup = false,
            onSaveGroups = { selectedIds ->
                onSetChannelGroups(channel.id, selectedIds)
                groupEditChannel = null
            },
            onDismiss = { groupEditChannel = null },
        )
    }

    if (importPreview.isVisible) {
        val freshCount = importPreview.items.count { !it.isDuplicate }
        val dupCount = importPreview.items.count { it.isDuplicate }
        AlertDialog(
            onDismissRequest = onDismissImport,
            title = { Text("Import Subscriptions") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Found $freshCount new channels" + (if (dupCount > 0) " ($dupCount already subscribed)." else "."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (groups.isNotEmpty()) {
                        Text("Assign imported channels to:", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = importPreview.targetGroupId == null,
                                    onClick = { onSetImportTargetGroup(null) },
                                    label = { Text("None") },
                                )
                            }
                            items(groups, key = { "imp_g_${it.groupId}" }) { g ->
                                FilterChip(
                                    selected = importPreview.targetGroupId == g.groupId,
                                    onClick = { onSetImportTargetGroup(g.groupId) },
                                    label = { Text(g.name) },
                                )
                            }
                        }
                    }
                    Text(
                        text = "Channels are saved instantly and avatars/uploads sync gently in the background to prevent rate limits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !importPreview.isImporting,
                    onClick = onConfirmImport,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Text(if (importPreview.isImporting) "Importing…" else "Import $freshCount", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissImport) { Text("Cancel") }
            },
        )
    }
}
