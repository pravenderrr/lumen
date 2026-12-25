package com.example.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.config.AppConfig
import com.example.model.HomeFilterChip
import com.example.model.VideoItem
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FloatingScrollToTopButton
import com.example.ui.components.HeaderSearchButton
import com.example.ui.components.LumenVideoCard
import com.example.ui.components.OfflineStatusPill
import com.example.ui.components.ShimmerVideoCard
import com.example.ui.components.UnifiedVideoOverflowMenu
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.MotionTokens
import com.example.ui.viewmodel.HomeUiState
import kotlinx.coroutines.launch

private enum class HomeFeedPhase {
    SHIMMER,
    ERROR,
    EMPTY,
    CONTENT,
}

private data class HomeFeedTransitionKey(
    val chipId: String,
    val phase: HomeFeedPhase,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    isOnline: Boolean,
    bottomContentPadding: Dp,
    scrollToTopBottomPadding: Dp = bottomContentPadding,
    likedIds: Set<String> = emptySet(),
    watchLaterIds: Set<String> = emptySet(),
    listState: LazyListState = rememberLazyListState(),
    chipListStates: MutableMap<String, LazyListState> = remember { mutableMapOf() },
    chipGridStates: MutableMap<String, LazyGridState> = remember { mutableMapOf() },
    isGridMode: Boolean = false,
    reselectTick: Int = 0,
    lastHandledReselectTick: Int = 0,
    onReselectTickHandled: (Int) -> Unit = {},
    onRefresh: () -> Unit,
    onSelectChip: (HomeFilterChip) -> Unit,
    onLoadMore: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
    onPlayNext: (VideoItem) -> Unit = {},
    onAddToQueue: (VideoItem) -> Unit = {},
    onSaveToPlaylist: (VideoItem) -> Unit = {},
    onToggleWatchLater: (VideoItem, Boolean) -> Unit = { _, _ -> },
    onToggleLike: (VideoItem) -> Unit = {},
    onRequestDownload: (VideoItem) -> Unit = {},
    onOpenDownloads: () -> Unit,
    onOpenSearch: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val refreshState = rememberPullToRefreshState()
    val extras = LocalLumenExtras.current
    val scope = rememberCoroutineScope()
    val activeListState = chipListStates.getOrPut(state.activeChip.id) {
        if (state.activeChip.id == AppConfig.HOME_DEFAULT_CHIP_ID) listState else LazyListState()
    }
    val activeGridState = chipGridStates.getOrPut(state.activeChip.id) { LazyGridState() }
    val displayVideos = remember(state.videos) { state.videos.distinctBy { it.id } }

    val scrollActiveToTop: suspend () -> Unit = {
        if (isGridMode && activeGridState.layoutInfo.totalItemsCount > 0) {
            if (activeGridState.firstVisibleItemIndex > 20) {
                activeGridState.scrollToItem(15)
            }
            activeGridState.animateScrollToItem(0)
        } else {
            if (activeListState.firstVisibleItemIndex > 20) {
                activeListState.scrollToItem(15)
            }
            activeListState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(reselectTick) {
        if (reselectTick > 0 && reselectTick != lastHandledReselectTick) {
            onReselectTickHandled(reselectTick)
            scrollActiveToTop()
        }
    }

    val showScrollToTop by remember(activeListState, activeGridState, isGridMode, displayVideos.size, state.isLoading) {
        derivedStateOf {
            if (state.isLoading || displayVideos.isEmpty()) return@derivedStateOf false
            if (isGridMode && activeGridState.layoutInfo.totalItemsCount > 0) {
                activeGridState.firstVisibleItemIndex >= 1 || activeGridState.firstVisibleItemScrollOffset > 500
            } else {
                activeListState.firstVisibleItemIndex >= 1 || activeListState.firstVisibleItemScrollOffset > 500
            }
        }
    }

    val shouldLoadMore by remember(activeListState) {
        derivedStateOf {
            val total = activeListState.layoutInfo.totalItemsCount
            val lastVisible = activeListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldLoadMore, state.isLoading, state.isRefreshing, state.isLoadingMore, state.activeChip.id, displayVideos.size) {
        if (shouldLoadMore && !state.isLoading && !state.isRefreshing && !state.isLoadingMore && displayVideos.isNotEmpty()) {
            onLoadMore()
        }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        state = refreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = refreshState,
                isRefreshing = state.isRefreshing,
                color = MaterialTheme.colorScheme.primary,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
            )
        },
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
    ) {
        val feedPhase = when {
            state.isLoading && displayVideos.isEmpty() -> HomeFeedPhase.SHIMMER
            state.error != null && displayVideos.isEmpty() -> HomeFeedPhase.ERROR
            displayVideos.isEmpty() -> HomeFeedPhase.EMPTY
            else -> HomeFeedPhase.CONTENT
        }
        val feedTransitionKey = HomeFeedTransitionKey(
            chipId = state.activeChip.id,
            phase = feedPhase,
        )

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Crossfade(
                targetState = feedTransitionKey,
                animationSpec = MotionTokens.enterTween(MotionTokens.CONTENT_MS),
                label = "home_feed_crossfade",
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
            ) { targetKey ->
                val targetListState = chipListStates.getOrPut(targetKey.chipId) {
                    if (targetKey.chipId == AppConfig.HOME_DEFAULT_CHIP_ID) listState else LazyListState()
                }
                val renderHeaderAndChips: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .graphicsLayer { },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("home_header_wordmark"),
                        ) {
                            LumenBrandMark(
                                containerColor = MaterialTheme.colorScheme.primary,
                                glyphColor = Color.White,
                            )
                            Text(
                                text = AppConfig.HOME_HEADER_TITLE,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = DisplayFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 21.sp,
                                    letterSpacing = (-0.4).sp,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!isOnline) {
                            OfflineStatusPill()
                        }
                        HeaderSearchButton(onClick = onOpenSearch)
                    }
                    if (state.chips.size > 1) {
                        Spacer(modifier = Modifier.height(AppConfig.FEED_CARD_GAP_DP.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier.testTag("home_filter_chips"),
                        ) {
                            items(state.chips, key = { "chip_${it.id}" }) { chip ->
                                val selected = state.activeChip.id == chip.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectChip(chip) },
                                    label = { Text(chip.label, maxLines = 1) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = extras.crimsonSoft,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("home_chip_${chip.id}"),
                                )
                            }
                        }
                    }
                }

                when (targetKey.phase) {
                    HomeFeedPhase.SHIMMER -> {
                        // Use a dedicated Column so Crossfade never binds targetListState twice
                        // when transitioning from initial empty shimmer to loaded content.
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                    end = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                    top = 6.dp,
                                    bottom = bottomContentPadding.coerceAtLeast(0.dp),
                                ),
                            verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
                        ) {
                            renderHeaderAndChips()
                            repeat(4) {
                                ShimmerVideoCard()
                            }
                        }
                    }
                    HomeFeedPhase.ERROR -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                end = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                top = 6.dp,
                                bottom = bottomContentPadding.coerceAtLeast(0.dp),
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
                        ) {
                            item(key = "home_header", contentType = "header") {
                                Column { renderHeaderAndChips() }
                            }
                            item(key = "home_error", contentType = "empty") {
                                EmptyStateView(
                                    icon = if (!isOnline) Icons.Outlined.CloudOff else Icons.Outlined.VideoLibrary,
                                    title = if (!isOnline) "You're offline" else "Couldn't load feed",
                                    subtitle = if (!isOnline) {
                                        "Your saved MP4 downloads remain ready in Library."
                                    } else {
                                        state.error ?: "Please try again."
                                    },
                                    actionLabel = if (!isOnline) "Open Downloads" else "Try Again",
                                    onAction = if (!isOnline) onOpenDownloads else onRefresh,
                                )
                            }
                        }
                    }
                    HomeFeedPhase.EMPTY -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                end = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                top = 6.dp,
                                bottom = bottomContentPadding.coerceAtLeast(0.dp),
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
                        ) {
                            item(key = "home_header", contentType = "header") {
                                Column { renderHeaderAndChips() }
                            }
                            item(key = "home_empty", contentType = "empty") {
                                EmptyStateView(
                                    icon = Icons.Outlined.VideoLibrary,
                                    title = "Nothing here yet",
                                    subtitle = "Try switching category chips or pulling down to refresh.",
                                    actionLabel = "Refresh",
                                    onAction = onRefresh,
                                )
                            }
                        }
                    }
                    HomeFeedPhase.CONTENT -> {
                        LazyColumn(
                            state = targetListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                end = AppConfig.FEED_HORIZONTAL_PADDING_DP.dp,
                                top = 6.dp,
                                bottom = bottomContentPadding.coerceAtLeast(0.dp),
                            ),
                            verticalArrangement = Arrangement.spacedBy(AppConfig.FEED_CARD_GAP_DP.dp),
                        ) {
                            item(key = "home_header", contentType = "header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                        .graphicsLayer { },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = AppConfig.HOME_HEADER_TITLE,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = androidx.compose.ui.text.font.FontFamily(
                                                android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD),
                                            ),
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                                            fontSize = 23.sp,
                                            letterSpacing = (-0.8).sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("home_header_wordmark"),
                                    )
                                    if (!isOnline) {
                                        OfflineStatusPill()
                                    }
                                    HeaderSearchButton(onClick = onOpenSearch)
                                }
                            }

                            if (state.chips.size > 1) {
                                item(key = "home_chips", contentType = "chips") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp),
                                        modifier = Modifier.testTag("home_filter_chips"),
                                    ) {
                                        items(state.chips, key = { "chip_${it.id}" }) { chip ->
                                            val selected = state.activeChip.id == chip.id
                                            FilterChip(
                                                selected = selected,
                                                onClick = { onSelectChip(chip) },
                                                label = { Text(chip.label, maxLines = 1) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = extras.crimsonSoft,
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                ),
                                                modifier = Modifier.testTag("home_chip_${chip.id}"),
                                            )
                                        }
                                    }
                                }
                            }

                            itemsIndexed(
                                items = displayVideos,
                                key = { _, v -> "home_${targetKey.chipId}_${v.id}" },
                                contentType = { _, _ -> "video_card" },
                            ) { _, video ->
                                var menuExpanded by remember { mutableStateOf(false) }
                                LumenVideoCard(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    onChannelClick = if (video.channelUrl.isNotBlank()) {
                                        { onChannelClick(video.channelUrl) }
                                    } else null,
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
                                                onGoToChannel = if (video.channelUrl.isNotBlank()) {
                                                    { onChannelClick(video.channelUrl) }
                                                } else null,
                                            )
                                        }
                                    },
                                )
                            }
                            if (state.isLoadingMore) {
                                item(key = "home_loading_more", contentType = "loader") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                }
                            }

                            item(key = "home_spacer") {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }

            FloatingScrollToTopButton(
                visible = showScrollToTop,
                onClick = { scope.launch { scrollActiveToTop() } },
                testTag = "home_scroll_to_top_button",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(
                        WindowInsets.systemBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal),
                    )
                    .padding(end = 16.dp, bottom = scrollToTopBottomPadding),
            )
        }
    }
}

@Composable
private fun LumenBrandMark(
    containerColor: Color,
    glyphColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(26.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height

            // Minimal rounded-proportion play triangle shifted slightly left to balance the spark
            val playPath = Path().apply {
                moveTo(w * 0.16f, h * 0.18f)
                lineTo(w * 0.72f, h * 0.50f)
                lineTo(w * 0.16f, h * 0.82f)
                close()
            }
            drawPath(path = playPath, color = glyphColor)

            // Crisp 4-point light spark accent in upper-right
            val cx = w * 0.80f
            val cy = h * 0.22f
            val outer = w * 0.19f
            val inner = outer * 0.34f
            val sparkPath = Path().apply {
                moveTo(cx, cy - outer)
                lineTo(cx + inner, cy - inner)
                lineTo(cx + outer, cy)
                lineTo(cx + inner, cy + inner)
                lineTo(cx, cy + outer)
                lineTo(cx - inner, cy + inner)
                lineTo(cx - outer, cy)
                lineTo(cx - inner, cy - inner)
                close()
            }
            drawPath(path = sparkPath, color = glyphColor)
        }
    }
}
