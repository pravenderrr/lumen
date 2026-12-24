package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.config.AppConfig
import com.example.model.ChannelItem
import com.example.model.PlaylistItem
import com.example.model.SearchFilter
import com.example.model.VideoItem
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FloatingScrollToTopButton
import com.example.ui.components.LumenChannelCard
import com.example.ui.components.LumenPlaylistCard
import com.example.ui.components.LumenVideoCard
import com.example.ui.components.ShimmerVideoCard
import com.example.ui.components.UnifiedVideoOverflowMenu
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.viewmodel.SearchUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    state: SearchUiState,
    hideShorts: Boolean,
    searchHistory: List<String>,
    bottomContentPadding: Dp,
    scrollToTopBottomPadding: Dp = bottomContentPadding,
    likedIds: Set<String> = emptySet(),
    watchLaterIds: Set<String> = emptySet(),
    listState: LazyListState = rememberLazyListState(),
    reselectTick: Int = 0,
    lastHandledReselectTick: Int = 0,
    onReselectTickHandled: (Int) -> Unit = {},
    onQueryChange: (String) -> Unit,
    onSubmit: (String?) -> Unit,
    onFilterChange: (SearchFilter) -> Unit,
    onClear: () -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearAllHistory: () -> Unit = {},
    onLoadMore: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (ChannelItem) -> Unit,
    onPlaylistClick: (PlaylistItem) -> Unit,
    onPlayNext: (VideoItem) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onSaveToPlaylist: (VideoItem) -> Unit = {},
    onToggleWatchLater: (VideoItem, Boolean) -> Unit = { _, _ -> },
    onToggleLike: (VideoItem) -> Unit = {},
    onRequestDownload: (VideoItem) -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val scrollSearchToTop: suspend () -> Unit = {
        if (listState.firstVisibleItemIndex > 20) {
            listState.scrollToItem(15)
        }
        listState.animateScrollToItem(0)
    }

    val submitAndResetScroll: (String?) -> Unit = { overrideQuery ->
        onSubmit(overrideQuery)
        scope.launch { listState.scrollToItem(0) }
    }

    LaunchedEffect(reselectTick) {
        if (reselectTick > 0 && reselectTick != lastHandledReselectTick) {
            onReselectTickHandled(reselectTick)
            scrollSearchToTop()
        }
    }

    val hasVisibleContent = remember(state.hasSubmitted, state.videos.size, state.channels.size, state.playlists.size, state.suggestions.size, searchHistory.size) {
        if (state.hasSubmitted) {
            state.videos.isNotEmpty() || state.channels.isNotEmpty() || state.playlists.isNotEmpty()
        } else {
            state.suggestions.isNotEmpty() || searchHistory.isNotEmpty()
        }
    }
    val showScrollToTop by remember(listState, state.isSearching, hasVisibleContent) {
        derivedStateOf {
            !state.isSearching && hasVisibleContent &&
                (listState.firstVisibleItemIndex >= 1 || listState.firstVisibleItemScrollOffset > 500)
        }
    }

    LaunchedEffect(Unit) {
        if (!state.hasSubmitted) {
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    val availableFilters = if (hideShorts) {
        SearchFilter.entries.filter { it != SearchFilter.SHORTS }
    } else {
        SearchFilter.entries
    }

    // Automatic infinite nextPage pagination via snapshotFlow
    LaunchedEffect(listState, state.hasMore, state.isLoadingMore, state.isSearching) {
        snapshotFlow {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 3
        }
            .distinctUntilChanged()
            .filter { it && state.hasMore && !state.isLoadingMore && !state.isSearching && state.hasSubmitted }
            .collect { onLoadMore() }
    }

    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(
                start = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                end = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                top = 6.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
        ) {
            item(key = "search_field") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 4.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onBack()
                        },
                        modifier = Modifier.testTag("search_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("Videos, channels, playlists") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    trailingIcon = if (state.query.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = {
                                    onClear()
                                    runCatching {
                                        focusRequester.requestFocus()
                                        keyboardController?.show()
                                    }
                                },
                                modifier = Modifier.testTag("search_clear_input_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                submitAndResetScroll(null)
                            },
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = LocalLumenExtras.current.glassHairline,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("search_input"),
                    )
                }
            }

            item(key = "search_filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableFilters, key = { "sf_${it.name}" }) { filter ->
                        FilterChip(
                            selected = state.filter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LocalLumenExtras.current.crimsonSoft,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }

            // Live debounced suggestions before submit
            if (!state.hasSubmitted && state.suggestions.isNotEmpty()) {
                items(state.suggestions, key = { "sug_$it" }) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                focusManager.clearFocus()
                                submitAndResetScroll(suggestion)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.NorthWest,
                            contentDescription = "Use suggestion",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else if (!state.hasSubmitted && state.query.isBlank()) {
                if (searchHistory.isEmpty()) {
                    item(key = "search_idle") {
                        EmptyStateView(
                            icon = Icons.Outlined.Search,
                            title = "Search YouTube privately",
                            subtitle = "Results stream ad-free with zero Google account tracking.",
                        )
                    }
                } else {
                    item(key = "search_recent_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Recent searches",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = { showClearHistoryDialog = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("search_clear_all_history_button"),
                            ) {
                                Text(
                                    text = "Clear all",
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    items(searchHistory, key = { "sh_$it" }) { past ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    focusManager.clearFocus()
                                    submitAndResetScroll(past)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = past,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onDeleteHistory(past) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove $past",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            } else if (state.isSearching) {
                items(3, key = { "sr_shim_$it" }) { ShimmerVideoCard() }
            } else if (state.error != null) {
                item(key = "search_err") {
                    EmptyStateView(
                        icon = Icons.Outlined.Search,
                        title = "Search failed",
                        subtitle = state.error,
                        actionLabel = "Retry",
                        onAction = { submitAndResetScroll(null) },
                    )
                }
            } else {
                if (state.channels.isNotEmpty()) {
                    itemsIndexed(state.channels, key = { idx, ch -> "sc_${idx}_${ch.id}" }, contentType = { _, _ -> "channel" }) { _, ch ->
                        LumenChannelCard(
                            channel = ch,
                            isGrid = false,
                            onClick = { onChannelClick(ch) },
                        )
                    }
                }
                if (state.playlists.isNotEmpty()) {
                    itemsIndexed(state.playlists, key = { idx, pl -> "sp_${idx}_${pl.id}" }, contentType = { _, _ -> "playlist" }) { _, pl ->
                        LumenPlaylistCard(
                            playlist = pl,
                            isGrid = false,
                            onClick = { onPlaylistClick(pl) },
                        )
                    }
                }
                itemsIndexed(state.videos, key = { idx, v -> "sv_${idx}_${v.id}" }, contentType = { _, _ -> "video_card" }) { _, video ->
                    var menuExpanded by remember { mutableStateOf(false) }
                    val chItem = if (video.channelUrl.isNotBlank()) {
                        ChannelItem(
                            id = video.channelId,
                            url = video.channelUrl,
                            name = video.channelName,
                            avatarUrl = video.channelAvatarUrl,
                        )
                    } else null
                    LumenVideoCard(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onChannelClick = chItem?.let { { onChannelClick(it) } },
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
                                    onGoToChannel = chItem?.let { { onChannelClick(it) } },
                                )
                            }
                        },
                    )
                }
                if (state.isLoadingMore) {
                    item(key = "search_more_spinner") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                } else if (state.videos.isEmpty() && state.channels.isEmpty() && state.playlists.isEmpty()) {
                    item(key = "search_no_results") {
                        EmptyStateView(
                            icon = Icons.Outlined.Search,
                            title = "No results found",
                            subtitle = "Try a different keyword or filter.",
                        )
                    }
                }
            }
        }

        // Read WindowInsets.ime inside layout-phase offset lambda (zero recomposition, zero double-padding)
        FloatingScrollToTopButton(
            visible = showScrollToTop,
            onClick = { scope.launch { scrollSearchToTop() } },
            testTag = "search_scroll_to_top_button",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal),
                )
                .offset { IntOffset(0, -imeInsets.getBottom(density)) }
                .padding(end = 16.dp, bottom = scrollToTopBottomPadding.coerceAtLeast(0.dp)),
        )
    }

    if (showClearHistoryDialog) {
        val count = searchHistory.size
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text("Clear search history?") },
            text = {
                Text("Removes all $count saved ${if (count == 1) "search" else "searches"}.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearAllHistory()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) { Text("Clear all", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) { Text("Cancel") }
            },
        )
    }
}
