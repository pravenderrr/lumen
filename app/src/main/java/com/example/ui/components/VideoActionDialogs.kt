package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.model.ClearHistoryScope
import com.example.model.PlaylistItem
import com.example.model.VideoItem
import com.example.ui.theme.LocalLumenExtras

/**
 * Unified Video Overflow Menu (⋮) used across feeds, collections, playlists, and search.
 */
@Composable
fun UnifiedVideoOverflowMenu(
    expanded: Boolean,
    video: VideoItem,
    isLiked: Boolean = false,
    isWatchLater: Boolean = false,
    removeLabel: String? = null,
    onDismiss: () -> Unit,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onSaveToPlaylist: (() -> Unit)? = null,
    onToggleWatchLater: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    onGoToChannel: (() -> Unit)? = null,
    onMoveToTop: (() -> Unit)? = null,
    onMoveToBottom: (() -> Unit)? = null,
    onRemoveFromCollection: (() -> Unit)? = null,
    onRemoveAllFromChannel: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        if (onPlayNext != null) {
            DropdownMenuItem(
                text = { Text("Play Next") },
                leadingIcon = { Icon(Icons.Outlined.QueuePlayNext, contentDescription = null) },
                onClick = { onDismiss(); onPlayNext() },
            )
        }
        if (onAddToQueue != null) {
            DropdownMenuItem(
                text = { Text("Add to Queue") },
                leadingIcon = { Icon(Icons.Rounded.AddToQueue, contentDescription = null) },
                onClick = { onDismiss(); onAddToQueue() },
            )
        }
        if (onSaveToPlaylist != null) {
            DropdownMenuItem(
                text = { Text("Save to Playlist") },
                leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, contentDescription = null) },
                onClick = { onDismiss(); onSaveToPlaylist() },
            )
        }
        if (onToggleWatchLater != null) {
            DropdownMenuItem(
                text = { Text(if (isWatchLater) "Remove from Watch Later" else "Watch Later") },
                leadingIcon = { Icon(Icons.Outlined.WatchLater, contentDescription = null) },
                onClick = { onDismiss(); onToggleWatchLater() },
            )
        }
        if (onToggleLike != null) {
            DropdownMenuItem(
                text = { Text(if (isLiked) "Unlike" else "Like") },
                leadingIcon = {
                    Icon(
                        if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                onClick = { onDismiss(); onToggleLike() },
            )
        }
        if (onDownload != null) {
            DropdownMenuItem(
                text = { Text("Download") },
                leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                onClick = { onDismiss(); onDownload() },
            )
        }
        if (onGoToChannel != null && video.channelUrl.isNotBlank()) {
            DropdownMenuItem(
                text = { Text("Go to Channel") },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                onClick = { onDismiss(); onGoToChannel() },
            )
        }
        if (video.url.isNotBlank()) {
            DropdownMenuItem(
                text = { Text("Share Link") },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                onClick = {
                    onDismiss()
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, video.url)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, video.title)) }
                },
            )
        }
        if (onMoveToTop != null || onMoveToBottom != null) {
            HorizontalDivider()
            if (onMoveToTop != null) {
                DropdownMenuItem(
                    text = { Text("Move to Top") },
                    leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, contentDescription = null) },
                    onClick = { onDismiss(); onMoveToTop() },
                )
            }
            if (onMoveToBottom != null) {
                DropdownMenuItem(
                    text = { Text("Move to Bottom") },
                    leadingIcon = { Icon(Icons.Rounded.VerticalAlignBottom, contentDescription = null) },
                    onClick = { onDismiss(); onMoveToBottom() },
                )
            }
        }
        if (onRemoveFromCollection != null && removeLabel != null) {
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(removeLabel, color = MaterialTheme.colorScheme.primary) },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                onClick = { onDismiss(); onRemoveFromCollection() },
            )
        }
        if (onRemoveAllFromChannel != null && video.channelId.isNotBlank()) {
            DropdownMenuItem(
                text = { Text("Remove all from ${video.channelName}", color = MaterialTheme.colorScheme.primary) },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                onClick = { onDismiss(); onRemoveAllFromChannel() },
            )
        }
    }
}

/**
 * Multi-Playlist Picker Bottom Sheet ("Save to Playlist"):
 * - Live checkmarks showing current membership
 * - Instant toggle add/remove on tap
 * - Inline "+ New Playlist" input right at the top
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiPlaylistPickerSheet(
    title: String = "Save to Playlist",
    playlists: List<PlaylistItem>,
    containingPlaylistIds: Set<String>,
    onToggleMembership: (playlist: PlaylistItem, add: Boolean) -> Unit,
    onCreateAndAdd: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalLumenExtras.current
    val localPlaylists = remember(playlists) { playlists.filter { it.isLocal && !it.isDownloaded } }
    var newName by remember { mutableStateOf("") }
    var showCreateField by remember { mutableStateOf(localPlaylists.isEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall)

            if (showCreateField) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New playlist name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            onCreateAndAdd(newName.trim())
                            newName = ""
                            showCreateField = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Create", color = Color.White)
                    }
                }
            } else {
                Surface(
                    onClick = { showCreateField = true },
                    shape = RoundedCornerShape(12.dp),
                    color = extras.crimsonSoft,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "+ New Playlist",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (localPlaylists.isNotEmpty()) {
                HorizontalDivider(color = extras.glassHairline)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(localPlaylists, key = { it.id }) { pl ->
                        val isMember = pl.id in containingPlaylistIds
                        Surface(
                            onClick = { onToggleMembership(pl, !isMember) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isMember) extras.crimsonSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.5.dp, extras.glassHairline),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (isMember) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (isMember) "In playlist" else "Not in playlist",
                                    tint = if (isMember) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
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

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text("Done", color = Color.White)
            }
        }
    }
}

/**
 * Create / Rename / Edit Description Playlist Dialog.
 */
@Composable
fun PlaylistEditDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialName: String = "",
    initialDescription: String = "",
    onConfirm: (name: String, description: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onConfirm(name.trim(), description.trim())
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(confirmLabel, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Custom Playlist Cover Picker: choose any video's thumbnail inside the playlist or reset to first video.
 */
@Composable
fun PlaylistCoverPickerDialog(
    videos: List<VideoItem>,
    currentCoverUrl: String,
    onSelectCover: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Playlist Cover") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (videos.isEmpty()) {
                    Text("Add videos to pick a custom cover image.")
                } else {
                    videos.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { v ->
                                val selected = v.thumbnailUrl == currentCoverUrl
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(
                                            width = if (selected) 2.dp else 0.5.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else LocalLumenExtras.current.glassHairline,
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .clickable {
                                            onSelectCover(v.thumbnailUrl)
                                            onDismiss()
                                        },
                                ) {
                                    LumenArtworkImage(
                                        url = v.thumbnailUrl,
                                        videoId = v.id,
                                        contentDescription = v.title,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Current cover",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp),
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSelectCover("")
                    onDismiss()
                },
            ) {
                Text("Reset to First Video")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

/**
 * Scoped Clear History Dialog: Today / Last 7 Days / All Time + optional recommendation affinity reset.
 */
@Composable
fun ScopedClearHistoryDialog(
    onConfirm: (scope: ClearHistoryScope, clearAffinity: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedScope by remember { mutableStateOf(ClearHistoryScope.ALL_TIME) }
    var resetAffinity by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear Watch History") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose how much history to clear. Subscriptions, Channel Groups, Playlists, Watch Later, Liked, and Downloads are always kept safe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ClearHistoryScope.entries.forEach { scope ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { selectedScope = scope },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedScope == scope,
                            onClick = { selectedScope = scope },
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(scope.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { resetAffinity = !resetAffinity },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = resetAffinity,
                        onCheckedChange = { resetAffinity = it },
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Also reset recommendation affinity",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedScope, resetAffinity)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text("Clear", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun DeleteConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(confirmLabel, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
