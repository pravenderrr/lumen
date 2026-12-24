package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.config.AppConfig
import com.example.data.local.ChannelGroupEntity
import com.example.domain.ArtworkUrlResolver
import com.example.domain.VideoSorter
import com.example.model.ChannelItem
import com.example.model.CollectionViewMode
import com.example.model.GroupIconKey
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.VideoItem
import com.example.ui.components.CollectionViewToggleButton
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GroupEditorSheet
import com.example.ui.components.GroupIconBadge
import com.example.ui.components.GroupIconMapper
import com.example.ui.components.HeaderSearchButton
import com.example.ui.components.LumenArtworkImage
import com.example.ui.components.LumenVideoCard
import com.example.ui.components.OrganizeButton
import com.example.ui.components.UnifiedVideoOverflowMenu
import com.example.ui.theme.GroupAccentTokens
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.applePressScale
import com.example.ui.theme.groupAccentFor

private const val ALL_SUBSCRIPTIONS_GROUP_ID = -100L

enum class GroupSortMode(val label: String) {
    CUSTOM("Custom Order"),
    NAME_AZ("Name (A–Z)"),
    MOST_CHANNELS("Most Channels"),
    RECENTLY_CREATED("Recently Created"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
    groups: List<ChannelGroupEntity>,
    groupIcons: Map<Long, GroupIconKey> = emptyMap(),
    subscriptions: List<ChannelItem>,
    feedVideos: List<VideoItem>,
    activeGroupId: Long?,
    viewMode: CollectionViewMode,
    isRefreshing: Boolean,
    likedIds: Set<String> = emptySet(),
    watchLaterIds: Set<String> = emptySet(),
    bottomContentPadding: Dp,
    listState: LazyListState = rememberLazyListState(),
    onOpenGroupFeed: (Long?) -> Unit,
    onCreateGroup: (String) -> Unit,
    onRenameGroup: (Long, String) -> Unit,
    onDeleteGroup: (Long) -> Unit,
    onTogglePinGroup: (Long, Boolean) -> Unit,
    onReorderGroups: (List<Long>) -> Unit,
    onReplaceGroupMembers: (Long, Set<String>) -> Unit,
    onSaveGroupWithMembers: (Long?, String, GroupIconKey, Set<String>, (Boolean, String?) -> Unit) -> Unit = { gId, name, _, members, cb ->
        if (gId == null) onCreateGroup(name) else {
            onRenameGroup(gId, name)
            onReplaceGroupMembers(gId, members)
        }
        cb(true, null)
    },
    onToggleViewMode: () -> Unit,
    onOpenSearch: () -> Unit,
    onRefreshFeed: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onSaveToPlaylist: (VideoItem) -> Unit = {},
    onToggleWatchLater: (VideoItem, Boolean) -> Unit = { _, _ -> },
    onToggleLike: (VideoItem) -> Unit = {},
    onRequestDownload: (VideoItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isAllSubsSelected = activeGroupId == ALL_SUBSCRIPTIONS_GROUP_ID
    val activeGroup = remember(groups, activeGroupId) {
        if (activeGroupId == null || activeGroupId == ALL_SUBSCRIPTIONS_GROUP_ID) null
        else groups.firstOrNull { it.groupId == activeGroupId }
    }

    var sortMode by remember { mutableStateOf(GroupSortMode.CUSTOM) }
    var isReorderMode by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<ChannelGroupEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<ChannelGroupEntity?>(null) }
    var showOrganizeSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = isReorderMode) {
        isReorderMode = false
    }

    val membersByGroup = remember(groups, subscriptions) {
        groups.associate { g ->
            g.groupId to subscriptions.filter { g.groupId in it.groupIds }
        }
    }

    val sortedGroups = remember(groups, membersByGroup, sortMode) {
        fun sortSlice(list: List<ChannelGroupEntity>): List<ChannelGroupEntity> = when (sortMode) {
            GroupSortMode.CUSTOM -> list.sortedBy { it.sortOrder }
            GroupSortMode.NAME_AZ -> list.sortedBy { it.name.lowercase() }
            GroupSortMode.MOST_CHANNELS -> list.sortedByDescending { membersByGroup[it.groupId]?.size ?: 0 }
            GroupSortMode.RECENTLY_CREATED -> list.sortedByDescending { it.createdAt }
        }
        val pinned = groups.filter { it.isPinned }
        val unpinned = groups.filterNot { it.isPinned }
        sortSlice(pinned) + sortSlice(unpinned)
    }

    val groupNamesById = remember(groups) { groups.associate { it.groupId to it.name } }

    if (isAllSubsSelected) {
        val allVideos = remember(feedVideos) {
            VideoSorter.sortVideos(feedVideos, SortPreference(SortOption.NEWEST_TO_OLDEST, false))
        }
        GroupFeedView(
            groupName = "All Subscriptions",
            memberCount = subscriptions.size,
            videos = allVideos,
            isRefreshing = isRefreshing,
            likedIds = likedIds,
            watchLaterIds = watchLaterIds,
            bottomContentPadding = bottomContentPadding,
            showManageButton = false,
            onBack = { onOpenGroupFeed(null) },
            onManageChannels = {},
            onOpenSearch = onOpenSearch,
            onRefresh = onRefreshFeed,
            onVideoClick = onVideoClick,
            onChannelClick = onChannelClick,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onSaveToPlaylist = onSaveToPlaylist,
            onToggleWatchLater = onToggleWatchLater,
            onToggleLike = onToggleLike,
            onRequestDownload = onRequestDownload,
            modifier = modifier,
        )
    } else if (activeGroup != null) {
        val groupMembers = membersByGroup[activeGroup.groupId].orEmpty()
        val memberIds = remember(groupMembers) { groupMembers.map { it.id }.toSet() }
        val groupVideos = remember(feedVideos, memberIds) {
            VideoSorter.sortVideos(
                feedVideos.filter { it.channelId in memberIds },
                SortPreference(SortOption.NEWEST_TO_OLDEST, false),
            )
        }

        GroupFeedView(
            groupName = activeGroup.name,
            memberCount = groupMembers.size,
            videos = groupVideos,
            isRefreshing = isRefreshing,
            likedIds = likedIds,
            watchLaterIds = watchLaterIds,
            bottomContentPadding = bottomContentPadding,
            showManageButton = true,
            onBack = { onOpenGroupFeed(null) },
            onManageChannels = { editTarget = activeGroup },
            onOpenSearch = onOpenSearch,
            onRefresh = onRefreshFeed,
            onVideoClick = onVideoClick,
            onChannelClick = onChannelClick,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onSaveToPlaylist = onSaveToPlaylist,
            onToggleWatchLater = onToggleWatchLater,
            onToggleLike = onToggleLike,
            onRequestDownload = onRequestDownload,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("groups_screen"),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(
                    start = AppConfig.GRID_HORIZONTAL_PADDING_DP.dp + 4.dp,
                    end = AppConfig.GRID_HORIZONTAL_PADDING_DP.dp + 4.dp,
                    top = 6.dp,
                    bottom = bottomContentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "groups_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 4.dp, top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Groups",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isReorderMode) {
                            TextButton(onClick = { isReorderMode = false }) {
                                Text("Done", color = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            IconButton(
                                onClick = { showCreateSheet = true },
                                modifier = Modifier.testTag("groups_add_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "New group",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            OrganizeButton(
                                onClick = { showOrganizeSheet = true },
                                isActive = sortMode != GroupSortMode.CUSTOM,
                                contentDescription = "Organize groups",
                            )
                            CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
                            HeaderSearchButton(onClick = onOpenSearch)
                        }
                    }
                }

                // Pinned All Subscriptions tile at top of Groups tab
                item(key = "groups_all_subscriptions") {
                    AllSubscriptionsTile(
                        channelCount = subscriptions.size,
                        previewAvatars = subscriptions
                            .filter { it.avatarUrl.isNotBlank() }
                            .take(AppConfig.GROUP_CARD_MAX_AVATAR_PREVIEWS)
                            .map { it.avatarUrl to it.name },
                        onClick = { onOpenGroupFeed(ALL_SUBSCRIPTIONS_GROUP_ID) },
                    )
                }

                if (sortedGroups.isEmpty()) {
                    item(key = "groups_empty") {
                        EmptyStateView(
                            icon = Icons.Outlined.FolderCopy,
                            title = "No channel groups yet",
                            subtitle = "Organize your subscribed channels into focused feeds like Tech, Music, or Essays.",
                            actionLabel = "New Group",
                            onAction = { showCreateSheet = true },
                        )
                    }
                } else if (viewMode == CollectionViewMode.GRID && !isReorderMode) {
                    val rows = sortedGroups.chunked(2)
                    items(rows, key = { row -> "grow_${row.joinToString("_") { it.groupId.toString() }}" }) { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(AppConfig.GRID_GUTTER_DP.dp),
                        ) {
                            pair.forEach { group ->
                                GroupCard(
                                    group = group,
                                    iconKey = groupIcons[group.groupId],
                                    members = membersByGroup[group.groupId].orEmpty(),
                                    isGrid = true,
                                    isReorderMode = false,
                                    canMoveUp = false,
                                    canMoveDown = false,
                                    onMoveUp = {},
                                    onMoveDown = {},
                                    onOpenFeed = { onOpenGroupFeed(group.groupId) },
                                    onEditGroup = { editTarget = group },
                                    onTogglePin = { onTogglePinGroup(group.groupId, !group.isPinned) },
                                    onDelete = { deleteTarget = group },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    itemsIndexed(sortedGroups, key = { _, g -> "group_${g.groupId}" }) { idx, group ->
                        GroupCard(
                            group = group,
                            iconKey = groupIcons[group.groupId],
                            members = membersByGroup[group.groupId].orEmpty(),
                            isGrid = false,
                            isReorderMode = isReorderMode,
                            canMoveUp = idx > 0,
                            canMoveDown = idx < sortedGroups.lastIndex,
                            onMoveUp = {
                                val ids = sortedGroups.map { it.groupId }.toMutableList()
                                val item = ids.removeAt(idx)
                                ids.add(idx - 1, item)
                                sortMode = GroupSortMode.CUSTOM
                                onReorderGroups(ids)
                            },
                            onMoveDown = {
                                val ids = sortedGroups.map { it.groupId }.toMutableList()
                                val item = ids.removeAt(idx)
                                ids.add(idx + 1, item)
                                sortMode = GroupSortMode.CUSTOM
                                onReorderGroups(ids)
                            },
                            onOpenFeed = { onOpenGroupFeed(group.groupId) },
                            onEditGroup = { editTarget = group },
                            onTogglePin = { onTogglePinGroup(group.groupId, !group.isPinned) },
                            onDelete = { deleteTarget = group },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        GroupEditorSheet(
            title = "New Group",
            initialName = "",
            initialIcon = GroupIconKey.FOLDER,
            initialMemberIds = emptySet(),
            existingNamesLowercase = groups.map { it.name.lowercase() }.toSet(),
            allChannels = subscriptions,
            confirmLabel = "Create",
            editingGroupId = null,
            groupNamesById = groupNamesById,
            onSave = { name, icon, selectedIds ->
                onSaveGroupWithMembers(null, name, icon, selectedIds) { ok, _ ->
                    if (ok) showCreateSheet = false
                }
            },
            onDismiss = { showCreateSheet = false },
        )
    }

    editTarget?.let { target ->
        GroupEditorSheet(
            title = "Edit Group",
            initialName = target.name,
            initialIcon = groupIcons[target.groupId] ?: GroupIconKey.FOLDER,
            initialMemberIds = subscriptions.filter { target.groupId in it.groupIds }.map { it.id }.toSet(),
            existingNamesLowercase = groups
                .filterNot { it.groupId == target.groupId }
                .map { it.name.lowercase() }
                .toSet(),
            allChannels = subscriptions,
            confirmLabel = "Save",
            editingGroupId = target.groupId,
            groupNamesById = groupNamesById,
            onSave = { name, icon, selectedIds ->
                onSaveGroupWithMembers(target.groupId, name, icon, selectedIds) { ok, _ ->
                    if (ok) editTarget = null
                }
            },
            onDismiss = { editTarget = null },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text("This removes the group only. All subscribed channels inside it will be kept safely.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteGroup(target.groupId)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) { Text("Delete", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (showOrganizeSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showOrganizeSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Organize Groups", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
                }
                Text("Sort By", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GroupSortMode.entries.forEach { mode ->
                        val selected = sortMode == mode
                        Surface(
                            onClick = {
                                sortMode = mode
                                showOrganizeSheet = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) LocalLumenExtras.current.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                if (groups.size >= 2) {
                    Button(
                        onClick = {
                            sortMode = GroupSortMode.CUSTOM
                            isReorderMode = true
                            showOrganizeSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Reorder Groups", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun AllSubscriptionsTile(
    channelCount: Int,
    previewAvatars: List<Pair<String, String>>,
    onClick: () -> Unit,
) {
    val extras = LocalLumenExtras.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .applePressScale(shape = RoundedCornerShape(14.dp), onClick = onClick)
            .testTag("groups_all_subscriptions_tile"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = extras.crimsonSoft,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.PeopleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "All Subscriptions",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$channelCount ${if (channelCount == 1) "channel" else "channels"} · Unified feed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (previewAvatars.isNotEmpty()) {
                AvatarPreviewStrip(avatars = previewAvatars, sizeDp = 22)
            }
        }
    }
}

@Composable
private fun GroupCard(
    group: ChannelGroupEntity,
    iconKey: GroupIconKey?,
    members: List<ChannelItem>,
    isGrid: Boolean,
    isReorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenFeed: () -> Unit,
    onEditGroup: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    var showMenu by remember { mutableStateOf(false) }
    val accent = remember(group.groupId, extras.isDark) {
        groupAccentFor(group.groupId, extras.isDark)
    }

    val previewAvatars = remember(members) {
        members.filter { it.avatarUrl.isNotBlank() }.take(AppConfig.GROUP_CARD_MAX_AVATAR_PREVIEWS)
    }

    if (isGrid) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .applePressScale(shape = RoundedCornerShape(20.dp), onClick = onOpenFeed)
                .testTag("group_card_${group.groupId}"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (group.isPinned) 1.dp else 0.75.dp,
                color = if (group.isPinned) accent.pinnedBorder else accent.border,
            ),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Tinted visual zone: corner icon (hidden when 0 channels), corner pin, adaptive mosaic
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(accent.washTop, Color.Transparent),
                            ),
                        )
                        .padding(10.dp),
                ) {
                    if (members.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = accent.badgeBg,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .size(28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = GroupIconMapper.iconFor(iconKey),
                                    contentDescription = (iconKey ?: GroupIconKey.FOLDER).label,
                                    tint = accent.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    if (group.isPinned) {
                        Surface(
                            shape = CircleShape,
                            color = accent.badgeBg,
                            border = BorderStroke(0.5.dp, accent.pinnedBorder.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(26.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = "Pinned",
                                    tint = accent.accent,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }

                    GroupAvatarMosaic(
                        members = members,
                        iconKey = iconKey,
                        accent = accent,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = accent.border.copy(alpha = 0.45f),
                )

                // Even-height bottom footer with title (max 2 lines) + count + single 48dp overflow menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .heightIn(min = 66.dp)
                        .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${members.size} ${if (members.size == 1) "channel" else "channels"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("group_menu_${group.groupId}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Group options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        GroupOverflowMenu(
                            expanded = showMenu,
                            isPinned = group.isPinned,
                            onDismiss = { showMenu = false },
                            onOpenFeed = onOpenFeed,
                            onEditGroup = onEditGroup,
                            onTogglePin = onTogglePin,
                            onDelete = onDelete,
                        )
                    }
                }
            }
        }
    } else {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clickable(enabled = !isReorderMode, onClick = onOpenFeed)
                .testTag("group_row_${group.groupId}"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, if (group.isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else extras.glassHairline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GroupIconBadge(iconKey = iconKey, size = 40.dp, iconSize = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (group.isPinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${members.size} ${if (members.size == 1) "channel" else "channels"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (previewAvatars.isNotEmpty()) {
                            AvatarPreviewStrip(avatars = previewAvatars.map { it.avatarUrl to it.name }, sizeDp = 20)
                        }
                    }
                }
                if (isReorderMode) {
                    IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                    }
                } else {
                    IconButton(
                        onClick = onEditGroup,
                        modifier = Modifier.testTag("group_edit_${group.groupId}"),
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit group and channels",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Group options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        GroupOverflowMenu(
                            expanded = showMenu,
                            isPinned = group.isPinned,
                            onDismiss = { showMenu = false },
                            onOpenFeed = onOpenFeed,
                            onEditGroup = onEditGroup,
                            onTogglePin = onTogglePin,
                            onDelete = onDelete,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupAvatarMosaic(
    members: List<ChannelItem>,
    iconKey: GroupIconKey?,
    accent: GroupAccentTokens,
    modifier: Modifier = Modifier,
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    when (members.size) {
        0 -> {
            Surface(
                shape = CircleShape,
                color = accent.badgeBg,
                border = BorderStroke(1.dp, accent.border),
                modifier = modifier.size(60.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = GroupIconMapper.iconFor(iconKey),
                        contentDescription = (iconKey ?: GroupIconKey.FOLDER).label,
                        tint = accent.accent,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
        1 -> {
            val ch = members[0]
            MosaicAvatarTile(
                url = ch.avatarUrl,
                name = ch.name,
                size = 62.dp,
                accent = accent,
                ringColor = accent.accent.copy(alpha = 0.72f),
                ringWidth = 2.dp,
                modifier = modifier,
            )
        }
        2 -> {
            Box(
                modifier = modifier
                    .width(84.dp)
                    .height(50.dp),
                contentAlignment = Alignment.Center,
            ) {
                MosaicAvatarTile(
                    url = members[0].avatarUrl,
                    name = members[0].name,
                    size = 48.dp,
                    accent = accent,
                    ringColor = surfaceColor,
                    ringWidth = 2.dp,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                MosaicAvatarTile(
                    url = members[1].avatarUrl,
                    name = members[1].name,
                    size = 48.dp,
                    accent = accent,
                    ringColor = surfaceColor,
                    ringWidth = 2.dp,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
        3 -> {
            Box(
                modifier = modifier
                    .width(78.dp)
                    .height(74.dp),
            ) {
                MosaicAvatarTile(
                    url = members[0].avatarUrl,
                    name = members[0].name,
                    size = 42.dp,
                    accent = accent,
                    ringColor = surfaceColor,
                    ringWidth = 2.dp,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                MosaicAvatarTile(
                    url = members[1].avatarUrl,
                    name = members[1].name,
                    size = 38.dp,
                    accent = accent,
                    ringColor = surfaceColor,
                    ringWidth = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 2.dp),
                )
                MosaicAvatarTile(
                    url = members[2].avatarUrl,
                    name = members[2].name,
                    size = 38.dp,
                    accent = accent,
                    ringColor = surfaceColor,
                    ringWidth = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 2.dp),
                )
            }
        }
        else -> {
            val overflowCount = members.size - 4
            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MosaicAvatarTile(
                        url = members[0].avatarUrl,
                        name = members[0].name,
                        size = 37.dp,
                        accent = accent,
                        ringColor = surfaceColor,
                        ringWidth = 1.5.dp,
                        cornerShape = RoundedCornerShape(10.dp),
                    )
                    MosaicAvatarTile(
                        url = members[1].avatarUrl,
                        name = members[1].name,
                        size = 37.dp,
                        accent = accent,
                        ringColor = surfaceColor,
                        ringWidth = 1.5.dp,
                        cornerShape = RoundedCornerShape(10.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MosaicAvatarTile(
                        url = members[2].avatarUrl,
                        name = members[2].name,
                        size = 37.dp,
                        accent = accent,
                        ringColor = surfaceColor,
                        ringWidth = 1.5.dp,
                        cornerShape = RoundedCornerShape(10.dp),
                    )
                    Box(modifier = Modifier.size(37.dp)) {
                        MosaicAvatarTile(
                            url = members[3].avatarUrl,
                            name = members[3].name,
                            size = 37.dp,
                            accent = accent,
                            ringColor = surfaceColor,
                            ringWidth = 1.5.dp,
                            cornerShape = RoundedCornerShape(10.dp),
                        )
                        if (overflowCount > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .border(1.5.dp, surfaceColor, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "+$overflowCount",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MosaicAvatarTile(
    url: String,
    name: String,
    size: Dp,
    accent: GroupAccentTokens,
    ringColor: Color,
    ringWidth: Dp,
    cornerShape: androidx.compose.ui.graphics.Shape = CircleShape,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolvedUrl = remember(url) {
        if (url.isBlank()) "" else ArtworkUrlResolver.upgradeUrl(url)
    }
    var loadFailed by remember(resolvedUrl) { mutableStateOf(false) }
    val initial = remember(name) {
        name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(cornerShape)
            .background(accent.monogramBg)
            .border(ringWidth, ringColor, cornerShape),
        contentAlignment = Alignment.Center,
    ) {
        if (resolvedUrl.isBlank() || loadFailed) {
            if (initial.isNotEmpty()) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent.monogramFg,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = name.ifBlank { "Channel" },
                    tint = accent.monogramFg,
                    modifier = Modifier.size(size * 0.5f),
                )
            }
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(resolvedUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = name.ifBlank { "Channel avatar" },
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun AvatarPreviewStrip(
    avatars: List<Pair<String, String>>,
    sizeDp: Int = 26,
) {
    if (avatars.isEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(
                imageVector = Icons.Outlined.PeopleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Tap to add channels",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
        return
    }
    Box(modifier = Modifier.height(sizeDp.dp)) {
        avatars.forEachIndexed { idx, (url, name) ->
            LumenArtworkImage(
                url = url,
                contentDescription = name,
                modifier = Modifier
                    .offset(x = (idx * (sizeDp - 8)).dp)
                    .size(sizeDp.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
            )
        }
    }
}

@Composable
private fun GroupOverflowMenu(
    expanded: Boolean,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onOpenFeed: () -> Unit,
    onEditGroup: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Open Feed") },
            leadingIcon = { Icon(Icons.Rounded.FolderCopy, contentDescription = null) },
            onClick = { onDismiss(); onOpenFeed() },
        )
        DropdownMenuItem(
            text = { Text("Edit & Channels") },
            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            onClick = { onDismiss(); onEditGroup() },
        )
        DropdownMenuItem(
            text = { Text(if (isPinned) "Unpin" else "Pin to Top") },
            leadingIcon = { Icon(if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = null) },
            onClick = { onDismiss(); onTogglePin() },
        )
        DropdownMenuItem(
            text = { Text("Delete Group", color = MaterialTheme.colorScheme.primary) },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            onClick = { onDismiss(); onDelete() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupFeedView(
    groupName: String,
    memberCount: Int,
    videos: List<VideoItem>,
    isRefreshing: Boolean,
    likedIds: Set<String>,
    watchLaterIds: Set<String>,
    bottomContentPadding: Dp,
    showManageButton: Boolean = true,
    onBack: () -> Unit,
    onManageChannels: () -> Unit,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit,
    onAddToQueue: (VideoItem) -> Unit,
    onSaveToPlaylist: (VideoItem) -> Unit,
    onToggleWatchLater: (VideoItem, Boolean) -> Unit,
    onToggleLike: (VideoItem) -> Unit,
    onRequestDownload: (VideoItem) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            .testTag("group_feed_screen"),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                    end = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                    top = 6.dp,
                    bottom = bottomContentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
            ) {
                item(key = "gfeed_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("group_feed_back")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Groups")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = groupName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$memberCount ${if (memberCount == 1) "channel" else "channels"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (showManageButton) {
                            IconButton(onClick = onManageChannels, modifier = Modifier.testTag("group_feed_manage_channels")) {
                                Icon(Icons.Outlined.GroupAdd, contentDescription = "Select channels in group")
                            }
                        }
                        HeaderSearchButton(onClick = onOpenSearch)
                    }
                }

                if (memberCount == 0 && showManageButton) {
                    item(key = "gfeed_no_channels") {
                        EmptyStateView(
                            icon = Icons.Outlined.GroupAdd,
                            title = "This group is empty",
                            subtitle = "Add subscribed channels to see their latest videos here.",
                            actionLabel = "Select Channels",
                            onAction = onManageChannels,
                        )
                    }
                } else if (videos.isEmpty()) {
                    item(key = "gfeed_no_videos") {
                        EmptyStateView(
                            icon = Icons.Outlined.FolderCopy,
                            title = "No videos synced yet",
                            subtitle = "Pull down to refresh feeds for channels in $groupName.",
                            actionLabel = "Refresh",
                            onAction = onRefresh,
                        )
                    }
                } else {
                    items(videos, key = { "gv_${it.id}" }) { video ->
                        var showMenu by remember { mutableStateOf(false) }
                        LumenVideoCard(
                            video = video,
                            onClick = { onVideoClick(video) },
                            onChannelClick = { if (video.channelUrl.isNotBlank()) onChannelClick(video.channelUrl) },
                            trailingMenu = {
                                Box {
                                    IconButton(onClick = { showMenu = true }) {
                                        Icon(
                                            Icons.Rounded.MoreVert,
                                            contentDescription = "More options",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    UnifiedVideoOverflowMenu(
                                        expanded = showMenu,
                                        video = video,
                                        isLiked = video.id in likedIds,
                                        isWatchLater = video.id in watchLaterIds,
                                        onDismiss = { showMenu = false },
                                        onPlayNext = { onPlayNext(video) },
                                        onAddToQueue = { onAddToQueue(video) },
                                        onSaveToPlaylist = { onSaveToPlaylist(video) },
                                        onToggleWatchLater = { onToggleWatchLater(video, video.id !in watchLaterIds) },
                                        onToggleLike = { onToggleLike(video) },
                                        onDownload = { onRequestDownload(video) },
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupNameDialog(
    title: String,
    initialName: String,
    existingNames: Set<String>,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val trimmed = name.trim()
    val isDuplicate = trimmed.isNotEmpty() && trimmed.lowercase() in existingNames
    val isValid = trimmed.isNotEmpty() && !isDuplicate

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true,
                    isError = isDuplicate,
                    supportingText = if (isDuplicate) {
                        { Text("A group with this name already exists") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trimmed) },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) { Text(confirmLabel, color = Color.White) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageGroupChannelsSheet(
    group: ChannelGroupEntity,
    allChannels: List<ChannelItem>,
    initialMemberIds: Set<String>,
    groupNamesById: Map<Long, String> = emptyMap(),
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalLumenExtras.current
    var filterQuery by remember { mutableStateOf("") }
    var excludeAlreadyGrouped by remember { mutableStateOf(false) }
    var selectedIds by remember(group.groupId, initialMemberIds) { mutableStateOf(initialMemberIds) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val pool = remember(allChannels, excludeAlreadyGrouped, group.groupId, initialMemberIds) {
        if (!excludeAlreadyGrouped) {
            allChannels
        } else {
            // Safe edit-mode rule: keep this group's own channels visible even if also in other groups
            allChannels.filter { ch ->
                ch.id in initialMemberIds || ch.groupIds.none { it != group.groupId }
            }
        }
    }

    val filtered = remember(pool, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) pool
        else pool.filter { it.name.lowercase().contains(q) }
    }
    val visibleIds = remember(filtered) { filtered.map { it.id }.toSet() }
    val hiddenSelectedCount = remember(selectedIds, visibleIds) { selectedIds.count { it !in visibleIds } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Manage Channels", style = MaterialTheme.typography.titleLarge)
                    val subtitle = buildString {
                        append("${group.name} · ${selectedIds.size} selected")
                        if (hiddenSelectedCount > 0) append(" ($hiddenSelectedCount hidden)")
                        append(" · ${filtered.size} shown")
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = { selectedIds = selectedIds + visibleIds },
                    enabled = filtered.isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Select All") }
                TextButton(
                    onClick = {
                        if (hiddenSelectedCount > 0) showClearConfirmDialog = true
                        else selectedIds = selectedIds - visibleIds
                    },
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Clear") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("Filter channels") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (filterQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear filter")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = excludeAlreadyGrouped,
                    onClick = { excludeAlreadyGrouped = !excludeAlreadyGrouped },
                    label = { Text("Ungrouped", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = extras.crimsonSoft,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = when {
                                    allChannels.isEmpty() -> "Subscribe to channels first to add them to groups."
                                    excludeAlreadyGrouped && filterQuery.isBlank() -> "All subscribed channels are already in a group."
                                    else -> "No matching channels"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (excludeAlreadyGrouped && allChannels.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        excludeAlreadyGrouped = false
                                        filterQuery = ""
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text("Show all channels", color = MaterialTheme.colorScheme.primary) }
                            }
                        }
                    }
                } else {
                    items(filtered, key = { "mgc_${it.id}" }) { ch ->
                        val checked = ch.id in selectedIds
                        val otherGroups = remember(ch.groupIds, group.groupId) {
                            ch.groupIds.filter { it != group.groupId }
                        }
                        val badge = remember(otherGroups, groupNamesById) {
                            when {
                                otherGroups.isEmpty() -> null
                                otherGroups.size == 1 -> {
                                    val gName = groupNamesById[otherGroups.first()]
                                    if (!gName.isNullOrBlank()) "In: $gName" else "In 1 group"
                                }
                                else -> "In ${otherGroups.size} groups"
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedIds = if (checked) selectedIds - ch.id else selectedIds + ch.id
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selectedIds = if (on) selectedIds + ch.id else selectedIds - ch.id
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                            LumenArtworkImage(
                                url = ch.avatarUrl,
                                contentDescription = ch.name,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!excludeAlreadyGrouped && badge != null) {
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = { onSave(selectedIds) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Save", color = Color.White) }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear selected channels?") },
            text = {
                Text(
                    "$hiddenSelectedCount selected ${if (hiddenSelectedCount == 1) "channel is" else "channels are"} hidden by filters. " +
                        "Clear only visible channels or clear all ${selectedIds.size}?",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedIds = emptySet()
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) { Text("Clear all", color = Color.White) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showClearConfirmDialog = false }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            selectedIds = selectedIds - visibleIds
                            showClearConfirmDialog = false
                        },
                    ) { Text("Clear visible") }
                }
            },
        )
    }
}
