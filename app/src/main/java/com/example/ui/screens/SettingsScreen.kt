package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.config.AppConfig
import com.example.data.preferences.AppPreferences
import com.example.data.repository.LumenBackupSnapshot
import com.example.domain.ExportFormat
import com.example.domain.ExportSelection
import com.example.model.CaptionTextSize
import com.example.model.DefaultAudioMode
import com.example.model.DefaultCaptionsMode
import com.example.model.FormatUtils
import com.example.model.FullscreenResizeMode
import com.example.model.ThemeMode
import com.example.ui.components.ExportBackupDialog
import com.example.ui.theme.IntroColor
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.SponsorColor
import com.example.ui.viewmodel.StorageUsageSummary

private val TRENDING_REGION_CODES = listOf("US", "GB", "CA", "AU", "IN", "DE", "JP")

@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    lastCrashReport: String,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onWifiQualityChange: (String) -> Unit,
    onMobileQualityChange: (String) -> Unit,
    onDownloadQualityChange: (String) -> Unit,
    onAudioDownloadQualityChange: (String) -> Unit = {},
    onPrefer60fpsWifiChange: (Boolean) -> Unit,
    onPrefer60fpsMobileChange: (Boolean) -> Unit,
    onPreferredCodecChange: (String) -> Unit,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    onHideShortsChange: (Boolean) -> Unit,
    onSponsorBlockEnabledChange: (Boolean) -> Unit,
    onToggleSponsorBlockCategory: (String) -> Unit,
    onCountryChange: (String) -> Unit,
    onDownloadFolderSelected: (android.net.Uri?, String) -> Unit,
    onImportSubscriptionsUri: (android.net.Uri) -> Unit,
    onLoadBackupSnapshot: suspend () -> LumenBackupSnapshot,
    onExportBackup: (android.net.Uri, ExportSelection, ExportFormat) -> Unit,
    onRestoreBackupUri: (android.net.Uri) -> Unit,
    onClearCrashReport: () -> Unit,
    onShowToast: (String) -> Unit,
    onClearHistory: () -> Unit,
    onStartOrganizerDryRun: () -> Unit = {},
    onDefaultAudioModeChange: (DefaultAudioMode) -> Unit = {},
    onRememberVideoPositionChange: (Boolean) -> Unit = {},
    onClearSavedPositions: () -> Unit = {},
    onDefaultPlaybackSpeedChange: (Float) -> Unit = {},
    onLongPressBoostSpeedChange: (Float) -> Unit = {},
    onDefaultCaptionsModeChange: (DefaultCaptionsMode) -> Unit = {},
    onCaptionTextSizeChange: (CaptionTextSize) -> Unit = {},
    onDoubleTapSeekSecondsChange: (Int) -> Unit = {},
    onDefaultFullscreenResizeModeChange: (FullscreenResizeMode) -> Unit = {},
    onAutoplayNextVideoChange: (Boolean) -> Unit = {},
    onBackgroundAudioModeChange: (Boolean) -> Unit = {},
    onPipEnabledChange: (Boolean) -> Unit = {},
    onResetPlaybackDefaults: () -> Unit = {},
    storageUsage: StorageUsageSummary = StorageUsageSummary(),
    onClearStreamCache: () -> Unit = {},
    onClearImageCache: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showClearConfirm by remember { mutableStateOf(false) }
    var showClearPositionsConfirm by remember { mutableStateOf(false) }
    var showResetPlaybackConfirm by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val label = uri.lastPathSegment?.substringAfterLast(':').orEmpty().ifBlank { "Custom Folder" }
            onDownloadFolderSelected(uri, label)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportSubscriptionsUri(uri)
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onRestoreBackupUri(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal),
            )
            .testTag("settings_screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {

            item(key = "set_appearance") {
                SettingsSectionCard(title = "Appearance & Discovery") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("OLED Dark Mode", style = MaterialTheme.typography.titleSmall)
                            Text("True black canvas with Apple Crimson accents", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.themeMode == ThemeMode.DARK,
                            onCheckedChange = { onThemeModeChange(if (it) ThemeMode.DARK else ThemeMode.LIGHT) },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hide YouTube Shorts", style = MaterialTheme.typography.titleSmall)
                            Text("Filter Shorts across Home, Subs, Search & Up Next", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.hideShorts,
                            onCheckedChange = onHideShortsChange,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Trending Region", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TRENDING_REGION_CODES, key = { it }) { code ->
                            FilterChip(
                                selected = prefs.countryCode == code,
                                onClick = { onCountryChange(code) },
                                label = { Text(code) },
                            )
                        }
                    }
                }
            }

            item(key = "set_quality") {
                SettingsSectionCard(title = "Streaming Quality & Codec") {
                    Text("Wi-Fi Default", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.STREAMING_QUALITY_OPTIONS, key = { it }) { q ->
                            FilterChip(
                                selected = prefs.wifiQualityLabel == q,
                                onClick = { onWifiQualityChange(q) },
                                label = { Text(q) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Mobile Data Default", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.MOBILE_QUALITY_OPTIONS, key = { it }) { q ->
                            FilterChip(
                                selected = prefs.mobileQualityLabel == q,
                                onClick = { onMobileQualityChange(q) },
                                label = { Text(q) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prefer 60fps on Wi-Fi", style = MaterialTheme.typography.titleSmall)
                            Text("Choose high-frame-rate streams when available", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.prefer60fpsWifi, onCheckedChange = onPrefer60fpsWifiChange)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prefer 60fps on Mobile Data", style = MaterialTheme.typography.titleSmall)
                            Text("Uses more data when available", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.prefer60fpsMobile, onCheckedChange = onPrefer60fpsMobileChange)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Preferred Video Codec", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.PREFERRED_CODEC_OPTIONS, key = { it }) { codec ->
                            FilterChip(
                                selected = prefs.preferredCodec == codec,
                                onClick = { onPreferredCodecChange(codec) },
                                label = { Text(codec) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LocalLumenExtras.current.crimsonSoft,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                }
            }

            item(key = "set_playback_audio") {
                SettingsSectionCard(title = "Playback") {
                    Text("Default Audio Track", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = prefs.defaultAudioMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DefaultAudioMode.entries, key = { it.name }) { mode ->
                            FilterChip(
                                selected = prefs.defaultAudioMode == mode,
                                onClick = { onDefaultAudioModeChange(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("default_audio_mode_${mode.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LocalLumenExtras.current.crimsonSoft,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Default Playback Speed", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.PLAYBACK_SPEED_OPTIONS, key = { it }) { speed ->
                            FilterChip(
                                selected = prefs.defaultPlaybackSpeed == speed,
                                onClick = { onDefaultPlaybackSpeedChange(speed) },
                                label = { Text("${speed}×") },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Long-Press Boost Speed", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.LONG_PRESS_BOOST_SPEED_OPTIONS, key = { it }) { speed ->
                            FilterChip(
                                selected = prefs.longPressBoostSpeed == speed,
                                onClick = { onLongPressBoostSpeedChange(speed) },
                                label = { Text("${speed}×") },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Default Captions", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DefaultCaptionsMode.entries, key = { it.name }) { mode ->
                            FilterChip(
                                selected = prefs.defaultCaptionsMode == mode,
                                onClick = { onDefaultCaptionsModeChange(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Caption Text Size", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CaptionTextSize.entries, key = { it.name }) { size ->
                            FilterChip(
                                selected = prefs.captionTextSize == size,
                                onClick = { onCaptionTextSizeChange(size) },
                                label = { Text(size.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Double-Tap Seek Duration", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.DOUBLE_TAP_SEEK_OPTIONS, key = { it }) { sec ->
                            FilterChip(
                                selected = prefs.doubleTapSeekSeconds == sec,
                                onClick = { onDoubleTapSeekSecondsChange(sec) },
                                label = { Text("${sec}s") },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Default Fullscreen Resize Mode", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FullscreenResizeMode.entries, key = { it.name }) { mode ->
                            FilterChip(
                                selected = prefs.defaultFullscreenResizeMode == mode,
                                onClick = { onDefaultFullscreenResizeModeChange(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Autoplay next video", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Automatically play the next video in Up Next when finished",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.autoplayNextVideo,
                            onCheckedChange = onAutoplayNextVideoChange,
                            modifier = Modifier.testTag("autoplay_next_video_switch"),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Continue playing in background", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Keep audio playing when Lumen moves to the background",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.backgroundAudioMode,
                            onCheckedChange = onBackgroundAudioModeChange,
                            modifier = Modifier.testTag("background_audio_mode_switch"),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Picture-in-Picture (PiP)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Continue watching in a floating window when leaving the app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.pipEnabled,
                            onCheckedChange = onPipEnabledChange,
                            modifier = Modifier.testTag("pip_enabled_switch"),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Remember video position", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Resume videos from where you left off",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.rememberVideoPosition,
                            onCheckedChange = onRememberVideoPositionChange,
                            modifier = Modifier.testTag("remember_video_position_switch"),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showClearPositionsConfirm = true },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("clear_saved_positions_button"),
                    ) {
                        Text("Clear Saved Positions")
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { showResetPlaybackConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("reset_playback_defaults_button"),
                    ) {
                        Text("Reset playback defaults", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            item(key = "set_sponsorblock") {
                SettingsSectionCard(title = "SponsorBlock") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable SponsorBlock", style = MaterialTheme.typography.titleSmall)
                            Text("Auto-skip sponsor segments with one-tap Undo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.sponsorBlockEnabled, onCheckedChange = onSponsorBlockEnabledChange)
                    }
                    if (prefs.sponsorBlockEnabled) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AppConfig.ALL_SPONSORBLOCK_CATEGORIES, key = { it }) { cat ->
                                val selected = cat in prefs.sponsorBlockCategories
                                FilterChip(
                                    selected = selected,
                                    onClick = { onToggleSponsorBlockCategory(cat) },
                                    label = { Text(cat.replace("_", " ").replaceFirstChar { it.uppercase() }) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LocalLumenExtras.current.crimsonSoft,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "set_downloads") {
                SettingsSectionCard(title = "Offline Downloads") {
                    Text("Default Download Quality", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Ask every time prompts once per video or once for a whole playlist",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.DOWNLOAD_QUALITY_OPTIONS, key = { it }) { q ->
                            FilterChip(
                                selected = prefs.downloadQualityLabel == q,
                                onClick = { onDownloadQualityChange(q) },
                                label = { Text(q) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Default Audio Download Quality", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AppConfig.AUDIO_DOWNLOAD_QUALITY_OPTIONS, key = { it }) { q ->
                            FilterChip(
                                selected = prefs.defaultAudioDownloadQuality == q,
                                onClick = { onAudioDownloadQualityChange(q) },
                                label = { Text(q) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi Only Downloads", style = MaterialTheme.typography.titleSmall)
                            Text("Off by default — downloads work on mobile & Wi-Fi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.wifiOnlyDownloads, onCheckedChange = onWifiOnlyDownloadsChange)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Download Location", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = prefs.downloadFolderLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { folderLauncher.launch(null) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        ) { Text("Choose Folder", color = Color.White) }
                        TextButton(onClick = { onDownloadFolderSelected(null, "App Storage (Default)") }) {
                            Text("Reset to Default")
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onStartOrganizerDryRun,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_organize_downloads_button"),
                    ) {
                        Icon(Icons.Outlined.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Organize Existing Downloads")
                    }
                }
            }

            item(key = "set_storage_cache") {
                StorageCacheDashboardCard(
                    usage = storageUsage,
                    onClearStreamCache = onClearStreamCache,
                    onClearImageCache = onClearImageCache,
                )
            }

            item(key = "set_backup") {
                SettingsSectionCard(title = "Data & Backup") {
                    Text(
                        text = "Export a selective JSON backup of your subscriptions, groups, playlists, Watch Later, Likes, and history—or restore anytime without an account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { showExportDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_export_backup_button"),
                        ) {
                            Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_restore_backup_button"),
                        ) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("text/*", "application/json", "*/*")) },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Import Takeout CSV / NewPipe JSON") }
                    TextButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Clear Watch & Search History", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (lastCrashReport.isNotBlank()) {
                item(key = "set_crash_report") {
                    SettingsSectionCard(title = "Last Crash Report") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BugReport,
                                contentDescription = "Crash report",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Captured locally from a previous unexpected exit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = lastCrashReport.take(900),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 10,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    clipboard.setText(AnnotatedString(lastCrashReport))
                                    onShowToast("Copied crash report")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Stack Trace", color = Color.White)
                            }
                            TextButton(onClick = onClearCrashReport) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }
            item(key = "set_footer_spacer") {
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showExportDialog) {
        ExportBackupDialog(
            onLoadSnapshot = onLoadBackupSnapshot,
            onExport = onExportBackup,
            onDismiss = { showExportDialog = false },
        )
    }

    if (showClearConfirm) {
        LandscapeSafeConfirmDialog(
            title = "Selective Clear History",
            body = "Clears Watch History, Search History, and Recommendation affinity while strictly preserving Subscriptions, Channel Groups, Playlists, Watch Later, Likes, and Downloads.",
            confirmLabel = "Clear",
            onConfirm = {
                onClearHistory()
                showClearConfirm = false
            },
            onDismiss = { showClearConfirm = false },
        )
    }

    if (showClearPositionsConfirm) {
        LandscapeSafeConfirmDialog(
            title = "Clear Saved Positions",
            body = "Resets all saved video timestamps to 0:00 while keeping your Watch History, Liked Videos, Watch Later, and Playlists intact.",
            confirmLabel = "Clear Positions",
            onConfirm = {
                onClearSavedPositions()
                showClearPositionsConfirm = false
            },
            onDismiss = { showClearPositionsConfirm = false },
        )
    }

    if (showResetPlaybackConfirm) {
        LandscapeSafeConfirmDialog(
            title = "Reset Playback Defaults",
            body = "Restores streaming quality, speed, caption, gesture, fullscreen resize, autoplay, background audio, and audio defaults back to Lumen's recommended values. Your Subscriptions, Groups, Playlists, Watch Later, Likes, History, and Downloads will not be touched.",
            confirmLabel = "Reset Defaults",
            onConfirm = {
                onResetPlaybackDefaults()
                showResetPlaybackConfirm = false
            },
            onDismiss = { showResetPlaybackConfirm = false },
        )
    }
}

@Composable
private fun LandscapeSafeConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(confirmLabel, color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, LocalLumenExtras.current.glassHairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            content()
        }
    }
}

@Composable
private fun StorageCacheDashboardCard(
    usage: StorageUsageSummary,
    onClearStreamCache: () -> Unit,
    onClearImageCache: () -> Unit,
) {
    val streamColor = MaterialTheme.colorScheme.primary
    val imageColor = IntroColor
    val downloadsColor = SponsorColor
    val total = usage.totalBytes.coerceAtLeast(1L)
    val hasAny = usage.totalBytes > 0L

    SettingsSectionCard(title = "Storage & Cache") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (usage.isLoading) "Calculating storage…" else "Total managed storage",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = FormatUtils.formatBytes(usage.totalBytes),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        // Compact segmented visual breakdown bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (hasAny) {
                val streamFraction = (usage.streamCacheBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val imageFraction = (usage.imageCacheBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                val dlFraction = (usage.downloadsBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                if (streamFraction > 0.005f) {
                    Box(
                        modifier = Modifier
                            .weight(streamFraction)
                            .height(10.dp)
                            .background(streamColor),
                    )
                }
                if (imageFraction > 0.005f) {
                    Box(
                        modifier = Modifier
                            .weight(imageFraction)
                            .height(10.dp)
                            .background(imageColor),
                    )
                }
                if (dlFraction > 0.005f) {
                    Box(
                        modifier = Modifier
                            .weight(dlFraction)
                            .height(10.dp)
                            .background(downloadsColor),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        StorageBreakdownRow(
            color = streamColor,
            label = "Stream Cache",
            value = "${FormatUtils.formatBytes(usage.streamCacheBytes)} / ${FormatUtils.formatBytes(AppConfig.STREAMING_CACHE_MAX_BYTES)}",
        )
        StorageBreakdownRow(
            color = imageColor,
            label = "Image Cache",
            value = "${FormatUtils.formatBytes(usage.imageCacheBytes)} / ${FormatUtils.formatBytes(AppConfig.IMAGE_CACHE_MAX_BYTES)}",
        )
        StorageBreakdownRow(
            color = downloadsColor,
            label = "Offline Downloads",
            value = FormatUtils.formatBytes(usage.downloadsBytes),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onClearStreamCache,
                enabled = !usage.isClearingStreamCache && usage.streamCacheBytes > 0L,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("clear_stream_cache_button"),
            ) {
                Text(
                    text = if (usage.isClearingStreamCache) "Clearing…" else "Clear Stream Cache",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onClearImageCache,
                enabled = !usage.isClearingImageCache && usage.imageCacheBytes > 0L,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("clear_image_cache_button"),
            ) {
                Text(
                    text = if (usage.isClearingImageCache) "Clearing…" else "Clear Image Cache",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = "Clearing cache never removes offline downloads, playlists, or watch history.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun StorageBreakdownRow(
    color: Color,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
