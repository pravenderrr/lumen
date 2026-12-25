package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PlaylistItem
import com.example.model.VideoItem
import com.example.ui.theme.LocalLumenExtras

enum class PlaylistOrganizeMode {
    COPY,
    MOVE,
}

/**
 * Dedicated reusable multi-destination organizer sheet for copying or moving
 * 1 or many videos into one or more local playlists (with inline creation,
 * search when >5 playlists, and live overlap badges from membership map).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistOrganizerSheet(
    videos: List<VideoItem>,
    playlists: List<PlaylistItem>,
    playlistMembershipByVideo: Map<String, Set<String>>,
    sourcePlaylistId: String? = null,
    sourcePlaylistName: String? = null,
    isSourceLocalEditable: Boolean = false,
    onConfirmCopy: (targetPlaylistIds: Set<String>, targetNames: List<String>) -> Unit,
    onConfirmMove: (sourcePlaylistId: String, targetPlaylistIds: Set<String>, targetNames: List<String>) -> Unit,
    onCreatePlaylist: (name: String, onCreated: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalLumenExtras.current
    val haptic = LocalHapticFeedback.current

    val canMove = sourcePlaylistId != null && isSourceLocalEditable
    var mode by remember { mutableStateOf(PlaylistOrganizeMode.COPY) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTargetIds by remember { mutableStateOf(setOf<String>()) }
    var createdNamesById by remember { mutableStateOf(mapOf<String, String>()) }
    var showNewPlaylistInput by remember { mutableStateOf(playlists.none { it.isLocal && !it.isDownloaded }) }
    var newPlaylistName by remember { mutableStateOf("") }

    val eligiblePlaylists = remember(playlists) {
        playlists.filter { it.isLocal && !it.isDownloaded }
    }
    val showSearch = eligiblePlaylists.size > 5

    val filteredPlaylists = remember(eligiblePlaylists, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) eligiblePlaylists
        else eligiblePlaylists.filter {
            it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }

    val overlapByPlaylist = remember(videos, playlistMembershipByVideo, eligiblePlaylists) {
        eligiblePlaylists.associate { pl ->
            val count = videos.count { v -> pl.id in playlistMembershipByVideo[v.id].orEmpty() }
            pl.id to count
        }
    }

    val effectiveTargetIds = remember(selectedTargetIds, mode, sourcePlaylistId) {
        if (mode == PlaylistOrganizeMode.MOVE && sourcePlaylistId != null) {
            selectedTargetIds - sourcePlaylistId
        } else {
            selectedTargetIds
        }
    }

    val videoCountLabel = if (videos.size == 1) "1 video" else "${videos.size} videos"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        modifier = Modifier.testTag("playlist_organizer_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Organize $videoCountLabel",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (!sourcePlaylistName.isNullOrBlank()) {
                            "From \"$sourcePlaylistName\""
                        } else {
                            "Choose one or more playlists"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("organizer_close_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close organizer")
                }
            }

            // Copy vs Move segmented toggle (shown only for local editable source playlists)
            if (canMove) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, extras.glassHairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ModeSegmentChip(
                            label = "Copy to playlists",
                            icon = Icons.Outlined.ContentCopy,
                            selected = mode == PlaylistOrganizeMode.COPY,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                mode = PlaylistOrganizeMode.COPY
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("organizer_mode_copy"),
                        )
                        ModeSegmentChip(
                            label = "Move",
                            icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                            selected = mode == PlaylistOrganizeMode.MOVE,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                mode = PlaylistOrganizeMode.MOVE
                                selectedTargetIds = selectedTargetIds - sourcePlaylistId
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("organizer_mode_move"),
                        )
                    }
                }
            }

            // Search filter when user has > 5 playlists
            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search playlists") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("organizer_search_input"),
                )
            }

            // Inline "+ New Playlist" creator
            AnimatedVisibility(visible = showNewPlaylistInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("New playlist name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("organizer_new_playlist_input"),
                    )
                    Button(
                        enabled = newPlaylistName.isNotBlank(),
                        onClick = {
                            val name = newPlaylistName.trim()
                            onCreatePlaylist(name) { createdId ->
                                createdNamesById = createdNamesById + (createdId to name)
                                selectedTargetIds = selectedTargetIds + createdId
                            }
                            newPlaylistName = ""
                            showNewPlaylistInput = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("organizer_create_playlist_confirm"),
                    ) {
                        Text("Create", color = Color.White)
                    }
                }
            }
            if (!showNewPlaylistInput) {
                Surface(
                    onClick = { showNewPlaylistInput = true },
                    shape = RoundedCornerShape(12.dp),
                    color = extras.crimsonSoft,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("organizer_new_playlist_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "New Playlist",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            HorizontalDivider(color = extras.glassHairline, thickness = 0.5.dp)

            // Scrollable playlist destination list
            if (filteredPlaylists.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = if (searchQuery.isNotBlank()) "No playlists match \"$searchQuery\"" else "No playlists yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (searchQuery.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val name = searchQuery.trim()
                                onCreatePlaylist(name) { createdId ->
                                    createdNamesById = createdNamesById + (createdId to name)
                                    selectedTargetIds = selectedTargetIds + createdId
                                }
                                searchQuery = ""
                            },
                        ) {
                            Text("Create \"$searchQuery\"", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filteredPlaylists, key = { it.id }) { pl ->
                        val isCurrentSource = pl.id == sourcePlaylistId
                        val isDisabled = mode == PlaylistOrganizeMode.MOVE && isCurrentSource
                        val isChecked = pl.id in effectiveTargetIds
                        val overlap = overlapByPlaylist[pl.id] ?: 0
                        val overlapLabel = when {
                            overlap <= 0 -> null
                            videos.size == 1 -> "Already in playlist"
                            overlap == videos.size -> "All ${videos.size} already in playlist"
                            else -> "$overlap/${videos.size} already in playlist"
                        }

                        Surface(
                            onClick = {
                                if (!isDisabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTargetIds = if (isChecked) {
                                        selectedTargetIds - pl.id
                                    } else {
                                        selectedTargetIds + pl.id
                                    }
                                }
                            },
                            enabled = !isDisabled,
                            shape = RoundedCornerShape(12.dp),
                            color = if (isChecked) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                width = if (isChecked) 1.dp else 0.5.dp,
                                color = if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else extras.glassHairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .alpha(if (isDisabled) 0.5f else 1f)
                                .testTag("organizer_playlist_row_${pl.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 56.dp, height = 36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    if (pl.thumbnailUrl.isNotBlank()) {
                                        LumenArtworkImage(
                                            url = pl.thumbnailUrl,
                                            contentDescription = pl.name,
                                            modifier = Modifier.matchParentSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .align(Alignment.Center),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isCurrentSource) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                            ) {
                                                Text(
                                                    text = "Current",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "${pl.videoCount} videos",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (overlapLabel != null && !isCurrentSource) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            ) {
                                                Text(
                                                    text = overlapLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = null,
                                    enabled = !isDisabled,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary,
                                        checkmarkColor = Color.White,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Pinned bottom CTA
            val resolvedTargetNames = effectiveTargetIds.mapNotNull { id ->
                eligiblePlaylists.firstOrNull { it.id == id }?.name ?: createdNamesById[id]
            }
            val actionVerb = if (mode == PlaylistOrganizeMode.MOVE && canMove) "Move" else "Copy"
            val ctaLabel = when (effectiveTargetIds.size) {
                0 -> "Select a playlist"
                1 -> "$actionVerb to ${resolvedTargetNames.firstOrNull() ?: "1 Playlist"}"
                else -> "$actionVerb to ${effectiveTargetIds.size} Playlists"
            }

            Button(
                enabled = effectiveTargetIds.isNotEmpty(),
                onClick = {
                    if (mode == PlaylistOrganizeMode.MOVE && sourcePlaylistId != null && isSourceLocalEditable) {
                        onConfirmMove(sourcePlaylistId, effectiveTargetIds, resolvedTargetNames)
                    } else {
                        onConfirmCopy(effectiveTargetIds, resolvedTargetNames)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("organizer_confirm_button"),
            ) {
                Text(
                    text = ctaLabel,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ModeSegmentChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Safe-copy Merge sheet used from Library Playlists tab: copies all unique videos from
 * [sourcePlaylist] into a selected destination playlist while keeping the source intact.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergePlaylistSheet(
    sourcePlaylist: PlaylistItem,
    playlists: List<PlaylistItem>,
    onConfirmMerge: (targetPlaylist: PlaylistItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalLumenExtras.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTargetId by remember { mutableStateOf<String?>(null) }

    val candidates = remember(playlists, sourcePlaylist.id) {
        playlists.filter { it.isLocal && !it.isDownloaded && it.id != sourcePlaylist.id }
    }
    val filtered = remember(candidates, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) candidates else candidates.filter { it.name.lowercase().contains(q) }
    }
    val selectedTarget = candidates.firstOrNull { it.id == selectedTargetId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        modifier = Modifier.testTag("merge_playlist_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Merge \"${sourcePlaylist.name}\"",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Source playlist stays intact (safe copy). Duplicates are skipped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close merge sheet")
                }
            }

            if (candidates.size > 5) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search destination playlists") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MergeType,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = if (candidates.isEmpty()) "Create another playlist first to merge into." else "No matching playlists.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }) { pl ->
                        val isSelected = pl.id == selectedTargetId
                        Surface(
                            onClick = { selectedTargetId = pl.id },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                width = if (isSelected) 1.dp else 0.5.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else extras.glassHairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (isSelected) "Selected" else "Not selected",
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${pl.videoCount} videos",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                enabled = selectedTarget != null,
                onClick = {
                    selectedTarget?.let(onConfirmMerge)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("merge_playlist_confirm_button"),
            ) {
                Text(
                    text = if (selectedTarget != null) "Merge into ${selectedTarget.name}" else "Select destination",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
