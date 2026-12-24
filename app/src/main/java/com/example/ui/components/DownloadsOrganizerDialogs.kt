package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.downloads.OrganizerDryRunReport
import com.example.downloads.OrganizerProgress
import com.example.downloads.OrganizerSummary
import com.example.model.CollectionViewMode
import com.example.model.PlaylistItem
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.ui.theme.LocalLumenExtras

enum class DownloadSortChoice(val option: SortOption, val label: String) {
    CUSTOM(SortOption.CUSTOM_ORDER, "Custom Order"),
    RECENT(SortOption.RECENTLY_ADDED, "Recently Downloaded"),
    TITLE(SortOption.TITLE_AZ, "Title (A–Z)"),
    CHANNEL(SortOption.CHANNEL_AZ, "Channel (A–Z)"),
    LARGEST_SIZE(SortOption.MOST_POPULAR, "Largest Size"),
    DURATION(SortOption.DURATION, "Duration"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsOrganizeSheet(
    currentSort: SortPreference,
    viewMode: CollectionViewMode,
    isPinSupported: Boolean = false,
    isPinned: Boolean = false,
    onSelectSort: (SortPreference) -> Unit,
    onToggleViewMode: () -> Unit,
    onTogglePin: (() -> Unit)? = null,
    onEnterMultiSelect: () -> Unit,
    onOpenOrganizerMigration: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Organize Downloads",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                CollectionViewToggleButton(mode = viewMode, onToggle = onToggleViewMode)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sort By", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(
                    onClick = { onSelectSort(currentSort.copy(ascending = !currentSort.ascending)) },
                ) {
                    Text(if (currentSort.ascending) "Ascending ↑" else "Descending ↓")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DownloadSortChoice.entries.forEach { choice ->
                    val selected = currentSort.option == choice.option
                    Surface(
                        onClick = {
                            onSelectSort(currentSort.copy(option = choice.option))
                            onDismiss()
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
                                text = choice.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            if (isPinSupported && onTogglePin != null) {
                OutlinedButton(
                    onClick = {
                        onTogglePin()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(if (isPinned) "Unpin Playlist" else "Pin Playlist to Top")
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onEnterMultiSelect()
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text("Select Multiple Downloads")
            }

            Button(
                onClick = {
                    onDismiss()
                    onOpenOrganizerMigration()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("organize_existing_files_shortcut"),
            ) {
                Icon(Icons.Rounded.DriveFileMove, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Organize Existing Files into Folders", color = Color.White)
            }
        }
    }
}

@Composable
fun OrganizeDryRunDialog(
    report: OrganizerDryRunReport,
    isScanning: Boolean,
    onConfirm: (removeBrokenEntries: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var removeBroken by remember { mutableStateOf(false) }
    val canRun = !isScanning && (report.totalPendingChanges > 0 || (removeBroken && report.brokenEntriesCount > 0))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .widthIn(max = 560.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Organize Existing Downloads",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isScanning) {
                        Text("Scanning download folders and verifying files…")
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        OrganizerStatRow("Playlist videos to move into folders", report.playlistToMoveCount)
                        OrganizerStatRow("Standalone videos already placed cleanly", report.standaloneAlreadyCleanCount)
                        OrganizerStatRow("Missing / doubled extensions to fix", report.extensionFixCount)
                        if (report.skippedPlayingCount > 0) {
                            OrganizerStatRow("Currently playing (will be skipped)", report.skippedPlayingCount)
                        }
                        if (report.brokenEntriesCount > 0) {
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(0.5.dp, LocalLumenExtras.current.glassHairline),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { removeBroken = !removeBroken }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = removeBroken,
                                        onCheckedChange = { removeBroken = it },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Remove ${report.brokenEntriesCount} broken entries",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            text = "Only clears DB rows whose backing file was deleted externally. Never deletes real media files.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        if (report.totalPendingChanges == 0 && report.brokenEntriesCount == 0) {
                            Text(
                                text = "Everything is already cleanly organized.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Cancel") }
                    Button(
                        onClick = { onConfirm(removeBroken) },
                        enabled = canRun,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("organizer_confirm_button"),
                    ) { Text("Organize Now", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun OrganizerStatRow(label: String, count: Int) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleSmall,
            color = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun OrganizeProgressDialog(
    progress: OrganizerProgress,
    onCancel: () -> Unit,
) {
    val fraction = if (progress.total > 0) (progress.current.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f) else 0f
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Organizing ${progress.current} of ${progress.total}…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = progress.currentTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Cancelling finishes the current file safely before stopping.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        },
    )
}

@Composable
fun OrganizeSummaryDialog(
    summary: OrganizerSummary,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .widthIn(max = 560.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (summary.errorCount > 0) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Organization Complete",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = summary.toDisplayMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (summary.skippedPlayingTitles.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Skipped (currently playing):", style = MaterialTheme.typography.labelLarge)
                        summary.skippedPlayingTitles.take(4).forEach { title ->
                            Text("• $title", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (summary.errorMessages.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Errors:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        summary.errorMessages.take(3).forEach { err ->
                            Text("• $err", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Done", color = Color.White) }
                }
            }
        }
    }
}

@Composable
fun MoveToPlaylistSubfolderDialog(
    playlists: List<PlaylistItem>,
    onSelectRoot: () -> Unit,
    onSelectPlaylist: (PlaylistItem) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to Playlist Subfolder") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "move_root") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectRoot()
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Root Downloads Folder (Standalone)", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                items(playlists, key = { "mpl_${it.id}" }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectPlaylist(pl)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.FolderCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pl.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${pl.videoCount} videos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
