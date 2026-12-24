package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.repository.LumenBackupSnapshot
import com.example.domain.ExportFormat
import com.example.domain.ExportSelection
import com.example.domain.LumenExporter
import com.example.ui.theme.LocalLumenExtras

/**
 * Selective Export Backup dialog displaying live Room item counts, format picker
 * (Lumen Full Backup JSON vs NewPipe Subscriptions JSON), and CreateDocument launcher.
 * Search History defaults to UNCHECKED for privacy.
 */
@Composable
fun ExportBackupDialog(
    onLoadSnapshot: suspend () -> LumenBackupSnapshot,
    onExport: (android.net.Uri, ExportSelection, ExportFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    var snapshot by remember { mutableStateOf<LumenBackupSnapshot?>(null) }
    var selection by remember { mutableStateOf(ExportSelection(searchHistory = false)) }
    var format by remember { mutableStateOf(ExportFormat.LUMEN_FULL_BACKUP) }

    LaunchedEffect(Unit) {
        snapshot = onLoadSnapshot()
    }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            onExport(uri, selection, format)
            onDismiss()
        }
    }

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
                    text = "Export Backup",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val snap = snapshot
                if (snap == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Format",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportFormat.entries.forEach { option ->
                                FilterChip(
                                    selected = format == option,
                                    onClick = { format = option },
                                    label = { Text(option.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LocalLumenExtras.current.crimsonSoft,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        if (format == ExportFormat.NEWPIPE_SUBSCRIPTIONS) {
                            Text(
                                text = "Exports ${snap.subscriptions.size} subscribed channels in NewPipe-compatible JSON format.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Spacer(Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Include Data",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row {
                                    TextButton(
                                        onClick = {
                                            selection = ExportSelection(
                                                subscriptions = true,
                                                channelGroups = true,
                                                playlists = true,
                                                watchHistory = true,
                                                watchLater = true,
                                                likedVideos = true,
                                                searchHistory = true,
                                            )
                                        },
                                    ) { Text("Select All") }
                                    TextButton(
                                        onClick = {
                                            selection = ExportSelection(
                                                subscriptions = false,
                                                channelGroups = false,
                                                playlists = false,
                                                watchHistory = false,
                                                watchLater = false,
                                                likedVideos = false,
                                                searchHistory = false,
                                            )
                                        },
                                    ) { Text("Clear") }
                                }
                            }

                            ExportCategoryRow("Subscriptions", snap.subscriptions.size, selection.subscriptions) {
                                selection = selection.copy(subscriptions = it)
                            }
                            ExportCategoryRow("Channel Groups", snap.channelGroups.size, selection.channelGroups) {
                                selection = selection.copy(channelGroups = it)
                            }
                            ExportCategoryRow("Playlists", snap.playlists.size, selection.playlists) {
                                selection = selection.copy(playlists = it)
                            }
                            ExportCategoryRow("Watch History", snap.watchHistory.size, selection.watchHistory) {
                                selection = selection.copy(watchHistory = it)
                            }
                            ExportCategoryRow("Watch Later", snap.watchLater.size, selection.watchLater) {
                                selection = selection.copy(watchLater = it)
                            }
                            ExportCategoryRow("Liked Videos", snap.likedVideos.size, selection.likedVideos) {
                                selection = selection.copy(likedVideos = it)
                            }
                            ExportCategoryRow("Search History (private)", snap.searchHistory.size, selection.searchHistory) {
                                selection = selection.copy(searchHistory = it)
                            }
                        }
                    }
                }
                val canExport = snapshot != null && (
                    format == ExportFormat.NEWPIPE_SUBSCRIPTIONS || selection.hasAnySelected
                    )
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
                        enabled = canExport,
                        onClick = {
                            val fileName = LumenExporter.defaultBackupFileName(format = format)
                            createDocLauncher.launch(fileName)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("confirm_export_backup_button"),
                    ) {
                        Text("Save JSON", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportCategoryRow(
    label: String,
    count: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(0.5.dp, LocalLumenExtras.current.glassHairline),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}
