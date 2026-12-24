package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.ChannelGroupEntity
import com.example.model.ChannelItem
import com.example.model.GroupIconKey
import com.example.ui.theme.LocalLumenExtras

object GroupIconMapper {
    fun iconFor(key: GroupIconKey?): ImageVector = when (key ?: GroupIconKey.FOLDER) {
        GroupIconKey.FOLDER -> Icons.Outlined.Folder
        GroupIconKey.TECH -> Icons.Outlined.Code
        GroupIconKey.MUSIC -> Icons.Outlined.MusicNote
        GroupIconKey.GAMING -> Icons.Outlined.SportsEsports
        GroupIconKey.EDUCATION -> Icons.Outlined.School
        GroupIconKey.NEWS -> Icons.Outlined.Newspaper
        GroupIconKey.SCIENCE -> Icons.Outlined.Science
        GroupIconKey.ENTERTAINMENT -> Icons.Outlined.Movie
        GroupIconKey.PODCASTS -> Icons.Outlined.Podcasts
        GroupIconKey.SPORTS -> Icons.Outlined.SportsSoccer
        GroupIconKey.STAR -> Icons.Outlined.StarOutline
        GroupIconKey.BOOKMARK -> Icons.Outlined.BookmarkBorder
    }
}

@Composable
fun GroupIconBadge(
    iconKey: GroupIconKey?,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primary else extras.crimsonSoft,
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = GroupIconMapper.iconFor(iconKey),
                contentDescription = (iconKey ?: GroupIconKey.FOLDER).label,
                tint = if (highlighted) Color.White else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Single-step NewPipe-style Create / Edit Group sheet combining:
 * - Name field with non-blank + case-insensitive uniqueness validation
 * - Compact row of 12 preset topic icons
 * - Embedded searchable checklist of all subscribed channels (Select All / Clear)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupEditorSheet(
    title: String,
    initialName: String,
    initialIcon: GroupIconKey,
    initialMemberIds: Set<String>,
    existingNamesLowercase: Set<String>,
    allChannels: List<ChannelItem>,
    confirmLabel: String,
    editingGroupId: Long? = null,
    groupNamesById: Map<Long, String> = emptyMap(),
    onSave: (name: String, icon: GroupIconKey, selectedChannelIds: Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalLumenExtras.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedIcon by remember(initialIcon) { mutableStateOf(initialIcon) }
    var filterQuery by remember { mutableStateOf("") }
    var excludeAlreadyGrouped by remember { mutableStateOf(false) }
    var selectedIds by remember(initialMemberIds) { mutableStateOf(initialMemberIds) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    val trimmed = name.trim()
    val isDuplicate = trimmed.isNotEmpty() && trimmed.lowercase() in existingNamesLowercase
    val isValid = trimmed.isNotEmpty() && !isDuplicate

    val ungroupedPool = remember(allChannels, excludeAlreadyGrouped, editingGroupId, initialMemberIds) {
        if (!excludeAlreadyGrouped) {
            allChannels
        } else if (editingGroupId == null) {
            allChannels.filter { it.groupIds.isEmpty() }
        } else {
            // Safe edit-mode rule: keep current group's own members visible even if they also belong to other groups
            allChannels.filter { ch ->
                ch.id in initialMemberIds || ch.groupIds.none { it != editingGroupId }
            }
        }
    }

    val filteredChannels = remember(ungroupedPool, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isEmpty()) ungroupedPool
        else ungroupedPool.filter { it.name.lowercase().contains(q) }
    }

    val visibleIds = remember(filteredChannels) { filteredChannels.map { it.id }.toSet() }
    val hiddenSelectedCount = remember(selectedIds, visibleIds) { selectedIds.count { it !in visibleIds } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Group name") },
                singleLine = true,
                isError = isDuplicate,
                supportingText = if (isDuplicate) {
                    { Text("A group named \"$trimmed\" already exists") }
                } else null,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_editor_name_input"),
            )

            Text(
                text = "Icon",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(GroupIconKey.entries, key = { "gicon_${it.name}" }) { key ->
                    val isChosen = selectedIcon == key
                    Surface(
                        onClick = { selectedIcon = key },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isChosen) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(
                            width = if (isChosen) 1.5.dp else 0.5.dp,
                            color = if (isChosen) MaterialTheme.colorScheme.primary else extras.glassHairline,
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("group_icon_option_${key.name.lowercase()}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = GroupIconMapper.iconFor(key),
                                contentDescription = key.label,
                                tint = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val counterText = buildString {
                    append("${selectedIds.size} selected")
                    if (hiddenSelectedCount > 0) append(" ($hiddenSelectedCount hidden)")
                    append(" · ${filteredChannels.size} shown")
                }
                Text(
                    text = counterText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
                TextButton(
                    onClick = { selectedIds = selectedIds + visibleIds },
                    enabled = filteredChannels.isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Select All") }
                TextButton(
                    onClick = {
                        if (hiddenSelectedCount > 0) {
                            showClearConfirmDialog = true
                        } else {
                            selectedIds = selectedIds - visibleIds
                        }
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
                    placeholder = { Text("Search channels") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (filterQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("group_editor_channel_search"),
                )
                FilterChip(
                    selected = excludeAlreadyGrouped,
                    onClick = { excludeAlreadyGrouped = !excludeAlreadyGrouped },
                    label = {
                        Text(
                            text = "Ungrouped",
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = extras.crimsonSoft,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("group_editor_exclude_grouped_chip"),
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (filteredChannels.isEmpty()) {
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
                                    allChannels.isEmpty() -> "Subscribe to channels first to include them here."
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
                                ) {
                                    Text("Show all channels", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredChannels, key = { "ged_ch_${it.id}" }) { ch ->
                        val checked = ch.id in selectedIds
                        val otherGroups = remember(ch.groupIds, editingGroupId) {
                            if (editingGroupId != null) ch.groupIds.filter { it != editingGroupId }
                            else ch.groupIds.toList()
                        }
                        val groupBadgeText = remember(otherGroups, groupNamesById) {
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
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedIds = if (checked) selectedIds - ch.id else selectedIds + ch.id
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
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
                                    .size(32.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!excludeAlreadyGrouped && groupBadgeText != null) {
                                    Text(
                                        text = groupBadgeText,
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
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = { onSave(trimmed, selectedIcon, selectedIds) },
                    enabled = isValid,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("group_editor_save_button"),
                ) { Text(confirmLabel, color = Color.White) }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear selected channels?") },
            text = {
                Text(
                    "$hiddenSelectedCount selected ${if (hiddenSelectedCount == 1) "channel is" else "channels are"} currently hidden by filters. " +
                        "Clear only the visible channels or clear all ${selectedIds.size}?",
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

/**
 * Shared one-tap multi-checkbox assignment sheet for assigning a channel to zero, one, or more
 * groups, complete with inline "+ New Group" creation that immediately adds & checks the channel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignToGroupsSheet(
    channelName: String,
    channelId: String,
    groups: List<ChannelGroupEntity>,
    groupIcons: Map<Long, GroupIconKey>,
    initialGroupIds: Set<Long>,
    allowCreateGroup: Boolean = true,
    onCreateGroupAndAssign: (name: String, onCreated: (Long?) -> Unit) -> Unit = { _, cb -> cb(null) },
    onSaveGroups: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalLumenExtras.current
    var selectedIds by remember(channelId, initialGroupIds) { mutableStateOf(initialGroupIds) }
    var newGroupName by remember { mutableStateOf("") }
    var isCreating by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("Add to Groups", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = channelName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (allowCreateGroup) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        placeholder = { Text("+ New group name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assign_new_group_input"),
                    )
                    Button(
                        onClick = {
                            val trimmed = newGroupName.trim()
                            if (trimmed.isNotEmpty() && !isCreating) {
                                isCreating = true
                                onCreateGroupAndAssign(trimmed) { createdId ->
                                    isCreating = false
                                    if (createdId != null) {
                                        selectedIds = selectedIds + createdId
                                        newGroupName = ""
                                    }
                                }
                            }
                        },
                        enabled = newGroupName.isNotBlank() && !isCreating,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("assign_new_group_add_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create and add", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", color = Color.White)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (groups.isEmpty()) {
                    item {
                        Text(
                            text = if (allowCreateGroup) "No groups yet — create your first group above."
                            else "No groups yet. Create groups inside the Groups tab.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 20.dp, horizontal = 6.dp),
                        )
                    }
                } else {
                    items(groups, key = { "asgn_${it.groupId}" }) { group ->
                        val checked = group.groupId in selectedIds
                        Surface(
                            onClick = {
                                selectedIds = if (checked) selectedIds - group.groupId else selectedIds + group.groupId
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = if (checked) 1.dp else 0.5.dp,
                                color = if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else extras.glassHairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                GroupIconBadge(
                                    iconKey = groupIcons[group.groupId],
                                    size = 34.dp,
                                    iconSize = 18.dp,
                                )
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        selectedIds = if (on) selectedIds + group.groupId else selectedIds - group.groupId
                                    },
                                )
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
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = { onSaveGroups(selectedIds) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("assign_groups_save_button"),
                ) { Text("Done", color = Color.White) }
            }
        }
    }
}
