package com.example.ui.navigation

import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.example.ui.theme.MotionTokens
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.config.AppConfig
import com.example.model.AppTab
import com.example.model.ChannelItem
import com.example.model.PlayerSheetState
import com.example.model.PlaylistItem
import com.example.model.VideoItem
import com.example.ui.components.AssignToGroupsSheet
import com.example.ui.components.MultiPlaylistPickerSheet
import com.example.ui.components.OrganizeDryRunDialog
import com.example.ui.components.OrganizeProgressDialog
import com.example.ui.components.OrganizeSummaryDialog
import com.example.ui.player.DownloadQualityDialog
import com.example.ui.player.MiniPlayerBar
import com.example.ui.player.WatchPlayerOverlay
import com.example.ui.screens.ChannelDetailScreen
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LibrarySubView
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.LocalShowThumbnailResumeBars
import com.example.ui.viewmodel.LumenViewModel
import com.example.ui.viewmodel.SharedNavigationEvent
import kotlinx.coroutines.launch

private sealed interface DetailRoute {
    data object None : DetailRoute
    data object Channel : DetailRoute
    data object Playlist : DetailRoute
    data object Settings : DetailRoute
    data object Search : DetailRoute
}

@Composable
fun LumenAppShell(
    viewModel: LumenViewModel,
    isInPipMode: Boolean,
    isTransitioningToPip: Boolean,
    onRequestPip: () -> Unit,
    onUpdatePipSourceRect: (Rect) -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val subs by viewModel.subscriptions.collectAsStateWithLifecycle()
    val groups by viewModel.channelGroups.collectAsStateWithLifecycle()
    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val subFeed by viewModel.subscriptionFeedVideos.collectAsStateWithLifecycle()
    val isRefreshingSubs by viewModel.isRefreshingSubs.collectAsStateWithLifecycle()
    val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val history by viewModel.watchHistory.collectAsStateWithLifecycle()
    val watchLater by viewModel.watchLater.collectAsStateWithLifecycle()
    val liked by viewModel.likedVideos.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistMembership by viewModel.playlistMembershipByVideo.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val activeTransfers by viewModel.downloadManager.activeVideoTransfers.collectAsStateWithLifecycle()
    val channelPage by viewModel.channelPage.collectAsStateWithLifecycle()
    val playlistPage by viewModel.playlistPage.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackController.uiState.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val lastCrashReport by viewModel.lastCrashReport.collectAsStateWithLifecycle()
    val organizerState by viewModel.organizerState.collectAsStateWithLifecycle()
    val storageUsage by viewModel.storageUsage.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()
    val undoEvent by viewModel.undoEvent.collectAsStateWithLifecycle()
    val vmSubscribeBanner by viewModel.subscribeBannerEvent.collectAsStateWithLifecycle()
    val playerSubscribeBanner by viewModel.playbackController.subscribeBannerEvent.collectAsStateWithLifecycle()
    val playerNoticeEvent by viewModel.playbackController.playerNoticeEvent.collectAsStateWithLifecycle()
    val sharedNavigationEvent by viewModel.sharedNavigationEvent.collectAsStateWithLifecycle()

    val likedIds = remember(liked) { liked.map { it.id }.toSet() }
    val watchLaterIds = remember(watchLater) { watchLater.map { it.id }.toSet() }

    val homeListState = rememberLazyListState()
    val homeChipListStates = remember { mutableMapOf<String, LazyListState>() }
    val homeChipGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val subsListState = rememberLazyListState()
    val groupsListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()

    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var searchOriginTab by remember { mutableStateOf(AppTab.HOME) }
    var activeGroupFeedId by remember { mutableStateOf<Long?>(null) }
    var detailRoute by remember { mutableStateOf<DetailRoute>(DetailRoute.None) }
    var librarySubView by remember { mutableStateOf(LibrarySubView.ROOT) }

    // Monotonic reselect ticks paired with external consumed trackers so tab switching never replays stale resets
    var homeReselectTick by remember { mutableIntStateOf(0) }
    var lastHandledHomeTick by remember { mutableIntStateOf(0) }
    var searchReselectTick by remember { mutableIntStateOf(0) }
    var lastHandledSearchTick by remember { mutableIntStateOf(0) }

    var globalPlaylistPickerVideo by remember { mutableStateOf<VideoItem?>(null) }
    var globalDownloadPickerVideo by remember { mutableStateOf<VideoItem?>(null) }
    var globalPlaylistDownloadBatch by remember { mutableStateOf<Pair<PlaylistItem, List<VideoItem>>?>(null) }
    var assignGroupsTargetChannel by remember { mutableStateOf<ChannelItem?>(null) }
    var assignGroupsAllowCreate by remember { mutableStateOf(true) }
    var startPlaylistMultiSelect by remember { mutableStateOf(false) }

    LaunchedEffect(vmSubscribeBanner) {
        vmSubscribeBanner?.let { channel ->
            val fromSubscriptions = activeTab == AppTab.SUBSCRIPTIONS && detailRoute == DetailRoute.None
            val result = snackbarHostState.showSnackbar(
                message = "Subscribed to ${channel.name}",
                actionLabel = "Add to Group",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                assignGroupsAllowCreate = !fromSubscriptions
                assignGroupsTargetChannel = channel
            }
            viewModel.clearSubscribeBannerEvent()
        }
    }
    LaunchedEffect(playerSubscribeBanner) {
        playerSubscribeBanner?.let { channel ->
            val fromSubscriptions = activeTab == AppTab.SUBSCRIPTIONS && detailRoute == DetailRoute.None
            val result = snackbarHostState.showSnackbar(
                message = "Subscribed to ${channel.name}",
                actionLabel = "Add to Group",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                assignGroupsAllowCreate = !fromSubscriptions
                assignGroupsTargetChannel = channel
            }
            viewModel.playbackController.clearSubscribeBannerEvent()
        }
    }
    LaunchedEffect(playerNoticeEvent) {
        playerNoticeEvent?.let { msg ->
            viewModel.showToast(msg)
            viewModel.playbackController.clearPlayerNoticeEvent()
        }
    }

    LaunchedEffect(toastMsg) {
        toastMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearToast()
        }
    }
    LaunchedEffect(undoEvent) {
        undoEvent?.let { evt ->
            val result = snackbarHostState.showSnackbar(
                message = evt.message,
                actionLabel = evt.actionLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                evt.onUndo()
            }
            viewModel.clearUndoEvent()
        }
    }
    LaunchedEffect(sharedNavigationEvent) {
        val evt = sharedNavigationEvent ?: return@LaunchedEffect
        val playerState = viewModel.playbackController.uiState.value
        if (playerState.activeVideo != null &&
            (playerState.sheetState == PlayerSheetState.EXPANDED ||
                playerState.sheetState == PlayerSheetState.FULLSCREEN)
        ) {
            viewModel.playbackController.minimizePlayer()
        }
        when (evt) {
            is SharedNavigationEvent.OpenPlaylist -> {
                viewModel.openRemotePlaylist(
                    PlaylistItem(
                        id = evt.playlistId,
                        url = evt.url,
                        name = "Loading playlist…",
                        isLocal = false,
                    ),
                )
                detailRoute = DetailRoute.Playlist
            }
            is SharedNavigationEvent.OpenChannel -> {
                viewModel.openChannelPage(evt.url)
                detailRoute = DetailRoute.Channel
            }
        }
        viewModel.clearSharedNavigationEvent()
    }

    val isPlayerCoveringScreen = playbackState.activeVideo != null &&
        (playbackState.sheetState == PlayerSheetState.EXPANDED ||
            playbackState.sheetState == PlayerSheetState.FULLSCREEN)

    val expandProgress = remember { Animatable(if (isPlayerCoveringScreen) 1f else 0f) }
    LaunchedEffect(playbackState.activeVideo?.id, playbackState.sheetState) {
        if (playbackState.activeVideo == null) {
            expandProgress.snapTo(0f)
        } else if (playbackState.sheetState == PlayerSheetState.MINI) {
            expandProgress.animateTo(
                targetValue = 0f,
                animationSpec = MotionTokens.exitTween(MotionTokens.CONTENT_MS),
            )
        } else {
            expandProgress.animateTo(
                targetValue = 1f,
                animationSpec = MotionTokens.SmoothLayoutSpring,
            )
        }
    }

    // Level 5 & 6 base back handling (nested screens -> group feed -> library subview -> non-Home root tab -> system exit)
    BackHandler(
        enabled = !isPlayerCoveringScreen &&
            (detailRoute != DetailRoute.None ||
                (activeTab == AppTab.GROUPS && activeGroupFeedId != null) ||
                (activeTab == AppTab.LIBRARY && librarySubView != LibrarySubView.ROOT) ||
                activeTab != AppTab.HOME),
    ) {
        when {
            detailRoute == DetailRoute.Search -> {
                focusManager.clearFocus()
                detailRoute = DetailRoute.None
                activeTab = searchOriginTab
            }
            detailRoute != DetailRoute.None -> detailRoute = DetailRoute.None
            activeTab == AppTab.GROUPS && activeGroupFeedId != null -> activeGroupFeedId = null
            activeTab == AppTab.LIBRARY && librarySubView != LibrarySubView.ROOT ->
                librarySubView = LibrarySubView.ROOT
            activeTab != AppTab.HOME -> activeTab = AppTab.HOME
        }
    }

    if (isInPipMode && playbackState.activeVideo != null) {
        WatchPlayerOverlay(
            state = playbackState,
            controller = viewModel.playbackController,
            playlists = playlists,
            playlistMembershipByVideo = playlistMembership,
            isInPipMode = true,
            isTransitioningToPip = isTransitioningToPip,
            onRequestPip = onRequestPip,
            onUpdatePipSourceRect = onUpdatePipSourceRect,
            onOpenChannel = {},
            onRequestDownload = { _, _ -> },
            onToggleVideoInPlaylist = { _, _, _, _ -> },
            onCreatePlaylistWithVideo = { _, _, _ -> },
            onSaveQueueAsPlaylist = { _, _ -> },
            onToggleSkipSilence = {},
            onToggleLoudnessNorm = {},
            onShowToast = { viewModel.showToast(it) },
        )
        return
    }

    val density = LocalDensity.current
    val navBarInsetDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val imeInsetDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val isMiniVisible = playbackState.activeVideo != null && playbackState.sheetState == PlayerSheetState.MINI
    val navChromeHeight = if (isMiniVisible) 156.dp else 84.dp
    val bottomClearance = navChromeHeight + maxOf(navBarInsetDp, imeInsetDp) + 28.dp
    // Excludes imeInsetDp so SearchScreen (which already applies .imePadding()) never double-counts keyboard height
    val scrollToTopBottomClearance = navChromeHeight + navBarInsetDp + 14.dp
    val snackbarBottomPadding = (if (isMiniVisible) 144.dp else 76.dp) + navBarInsetDp

    val openChannel: (String) -> Unit = { url ->
        viewModel.openChannelPage(url)
        viewModel.playbackController.minimizePlayer()
        detailRoute = DetailRoute.Channel
    }

    val openSearch: () -> Unit = {
        if (detailRoute == DetailRoute.Search) {
            searchReselectTick++
        } else {
            searchOriginTab = activeTab
            detailRoute = DetailRoute.Search
        }
    }

    CompositionLocalProvider(LocalShowThumbnailResumeBars provides prefs.rememberVideoPosition) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = snackbarBottomPadding),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
        ) {
            AnimatedContent(
                targetState = detailRoute,
                transitionSpec = {
                    val pushing = targetState != DetailRoute.None
                    if (pushing) {
                        (slideInHorizontally(MotionTokens.enterTween(MotionTokens.SCREEN_MS)) { (it * 0.14f).toInt() } +
                            fadeIn(MotionTokens.enterTween(MotionTokens.SCREEN_MS)))
                            .togetherWith(
                                slideOutHorizontally(MotionTokens.exitTween(MotionTokens.SCREEN_EXIT_MS)) { -(it * 0.05f).toInt() } +
                                    fadeOut(MotionTokens.exitTween(MotionTokens.SCREEN_EXIT_MS)),
                            )
                    } else {
                        (slideInHorizontally(MotionTokens.enterTween(MotionTokens.SCREEN_MS)) { -(it * 0.05f).toInt() } +
                            fadeIn(MotionTokens.enterTween(MotionTokens.SCREEN_MS)))
                            .togetherWith(
                                slideOutHorizontally(MotionTokens.exitTween(MotionTokens.SCREEN_EXIT_MS)) { (it * 0.14f).toInt() } +
                                    fadeOut(MotionTokens.exitTween(MotionTokens.SCREEN_EXIT_MS)),
                            )
                    }
                },
                label = "detail_route_transition",
                modifier = Modifier.fillMaxSize(),
            ) { renderedDetail ->
            val isDetailExiting = renderedDetail != detailRoute
            Box(modifier = Modifier.fillMaxSize()) {
            when (renderedDetail) {
                DetailRoute.Channel -> {
                    val matchedSub = subs.firstOrNull { it.id == channelPage.channel?.id }
                    val isSub = matchedSub != null
                    ChannelDetailScreen(
                        state = channelPage,
                        isSubscribed = isSub,
                        viewMode = prefs.collectionViewMode,
                        bottomContentPadding = bottomClearance,
                        likedIds = likedIds,
                        watchLaterIds = watchLaterIds,
                        onBack = { detailRoute = DetailRoute.None },
                        onToggleSubscribe = { viewModel.toggleSubscription(it) },
                        onSelectTab = { viewModel.selectChannelTab(it) },
                        onLoadMoreTab = { viewModel.loadMoreChannelTab() },
                        onSortChange = { viewModel.setChannelSortPreference(it) },
                        onToggleViewMode = { viewModel.toggleCollectionViewMode() },
                        onVideoClick = { viewModel.playbackController.playSingleVideo(it) },
                        onPlaylistClick = { pl ->
                            viewModel.openRemotePlaylist(pl)
                            detailRoute = DetailRoute.Playlist
                        },
                        onPlayNext = {
                            viewModel.playbackController.playNext(it)
                            viewModel.showToast("Will play next")
                        },
                        onAddToQueue = {
                            viewModel.playbackController.addToQueue(it)
                            viewModel.showToast("Added to queue")
                        },
                        onSaveToPlaylist = { globalPlaylistPickerVideo = it },
                        onToggleWatchLater = { v, save -> viewModel.toggleWatchLaterWithUndo(v, save) },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onRequestDownload = { globalDownloadPickerVideo = it },
                        groups = groups,
                        channelGroupIds = matchedSub?.groupIds.orEmpty(),
                        onOpenAssignGroups = { ch ->
                            assignGroupsAllowCreate = true
                            assignGroupsTargetChannel = matchedSub ?: ch
                        },
                    )
                }
                DetailRoute.Playlist -> {
                    PlaylistDetailScreen(
                        state = playlistPage,
                        viewMode = prefs.collectionViewMode,
                        playlists = playlists,
                        playlistMembershipByVideo = playlistMembership,
                        likedIds = likedIds,
                        watchLaterIds = watchLaterIds,
                        isPlayerCoveringScreen = isPlayerCoveringScreen,
                        bottomContentPadding = bottomClearance,
                        onBack = { detailRoute = DetailRoute.None },
                        onToggleViewMode = { viewModel.toggleCollectionViewMode() },
                        onOpenChannel = openChannel,
                        onPlayAll = { videos, idx, shuffle ->
                            viewModel.playbackController.playPlaylist(
                                videos = videos,
                                startIndex = idx,
                                playlistTitle = playlistPage.playlist?.name,
                                shuffle = shuffle,
                            )
                        },
                        onPlayNext = {
                            viewModel.playbackController.playNext(it)
                            viewModel.showToast("Will play next")
                        },
                        onAddToQueue = {
                            viewModel.playbackController.addToQueue(it)
                            viewModel.showToast("Added to queue")
                        },
                        onSaveToLibrary = { pl, videos -> viewModel.saveRemotePlaylistToLibrary(pl, videos) },
                        onDownloadAll = { pl, videos ->
                            if (prefs.downloadQualityLabel == "Ask every time") {
                                globalPlaylistDownloadBatch = pl to videos
                            } else {
                                viewModel.downloadManager.enqueuePlaylist(
                                    videos = videos,
                                    playlistId = pl.id,
                                    playlistName = pl.name,
                                    qualityLabel = prefs.downloadQualityLabel,
                                )
                                viewModel.showToast("Queued ${videos.size} items in \"${pl.name}\"")
                            }
                        },
                        onRequestDownloadSingle = { globalDownloadPickerVideo = it },
                        onRemoveDownloads = { plId ->
                            viewModel.deletePlaylistDownloads(plId)
                            detailRoute = DetailRoute.None
                        },
                        onSortChange = { viewModel.setPlaylistSortPreference(it) },
                        onLoadMore = { viewModel.loadMorePlaylistItems() },
                        onReorderItem = { from, to -> viewModel.reorderActivePlaylistItem(from, to) },
                        onMoveItemToTop = { plId, vId -> viewModel.movePlaylistItemToTop(plId, vId) },
                        onMoveItemToBottom = { plId, vId -> viewModel.movePlaylistItemToBottom(plId, vId) },
                        onBatchMoveToTop = { plId, ids -> viewModel.batchMovePlaylistItemsToTop(plId, ids) },
                        onBatchMoveToBottom = { plId, ids -> viewModel.batchMovePlaylistItemsToBottom(plId, ids) },
                        onTogglePinPlaylist = { plId, pinned -> viewModel.setPlaylistPinned(plId, pinned) },
                        onUpdatePlaylistDetails = { plId, name, desc -> viewModel.updatePlaylistDetails(plId, name, desc) },
                        onUpdatePlaylistCover = { plId, url -> viewModel.updatePlaylistCover(plId, url) },
                        onDuplicatePlaylist = { plId, newName -> viewModel.duplicatePlaylist(plId, newName) },
                        onDeletePlaylist = { plId -> viewModel.deletePlaylist(plId) },
                        onToggleVideoInPlaylist = { plId, plName, v, add ->
                            viewModel.toggleVideoInPlaylist(plId, plName, v, add)
                        },
                        onCreatePlaylistWithVideos = { name, desc, vids ->
                            viewModel.createPlaylistWithDetails(name, desc, vids)
                        },
                        onToggleWatchLater = { v, save -> viewModel.toggleWatchLaterWithUndo(v, save) },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onRemoveItemWithUndo = { plId, vId -> viewModel.removeVideoFromPlaylistWithUndo(plId, vId) },
                        onBatchAddToPlaylist = { plId, plName, vids -> viewModel.batchAddToPlaylist(plId, plName, vids) },
                        onBatchAddToWatchLater = { viewModel.batchAddToWatchLater(it) },
                        onBatchRemoveFromPlaylist = { plId, ids -> viewModel.batchRemoveFromPlaylist(plId, ids) },
                        isDownloadedPlaylistPinned = playlistPage.playlist?.id?.let { it in prefs.pinnedDownloadedPlaylistIds } == true,
                        onToggleDownloadedPlaylistPinned = { plId, pinned -> viewModel.setDownloadedPlaylistPinned(plId, pinned) },
                        onStartOrganizerDryRun = { viewModel.startOrganizerDryRun() },
                        onMoveDownloadsToPlaylist = { ids, targetId, targetName ->
                            viewModel.moveDownloadsToPlaylistSubfolder(ids, targetId, targetName)
                        },
                        onVerifySelectedDownloads = { ids -> viewModel.verifySelectedDownloads(ids) },
                        onBatchDeleteDownloads = { ids -> viewModel.batchDeleteDownloads(ids) },
                        initialMultiSelect = startPlaylistMultiSelect,
                        onConsumedInitialMultiSelect = { startPlaylistMultiSelect = false },
                        onCopyVideosToPlaylists = { targetIds, vids, names ->
                            viewModel.copyVideosToPlaylists(targetIds, vids, names)
                        },
                        onMoveVideosBetweenPlaylists = { sourceId, targetIds, vids, names ->
                            viewModel.moveVideosBetweenPlaylists(sourceId, targetIds, vids, names)
                        },
                        onCreatePlaylistInline = { name, onCreated ->
                            viewModel.createPlaylistInline(name, onCreated)
                        },
                    )
                }
                DetailRoute.Settings -> {
                    LaunchedEffect(Unit) {
                        viewModel.refreshStorageUsage()
                    }
                    SettingsScreen(
                        prefs = prefs,
                        lastCrashReport = lastCrashReport.orEmpty(),
                        bottomContentPadding = bottomClearance,
                        onBack = { detailRoute = DetailRoute.None },
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        onWifiQualityChange = { viewModel.setWifiQuality(it) },
                        onMobileQualityChange = { viewModel.setMobileQuality(it) },
                        onDownloadQualityChange = { viewModel.setDownloadQuality(it) },
                        onAudioDownloadQualityChange = { viewModel.setDefaultAudioDownloadQuality(it) },
                        onPrefer60fpsWifiChange = { viewModel.setPrefer60fpsWifi(it) },
                        onPrefer60fpsMobileChange = { viewModel.setPrefer60fpsMobile(it) },
                        onPreferredCodecChange = { viewModel.setPreferredCodec(it) },
                        onWifiOnlyDownloadsChange = { viewModel.setWifiOnlyDownloads(it) },
                        onHideShortsChange = { viewModel.setHideShorts(it) },
                        onSponsorBlockEnabledChange = { viewModel.setSponsorBlockEnabled(it) },
                        onToggleSponsorBlockCategory = { viewModel.toggleSponsorBlockCategory(it) },
                        onCountryChange = { viewModel.setCountryCode(it) },
                        onDownloadFolderSelected = { uri, label -> viewModel.setDownloadFolder(uri, label) },
                        onImportSubscriptionsUri = { uri -> viewModel.parseImportFile(context, uri) },
                        onLoadBackupSnapshot = { viewModel.loadBackupSnapshot() },
                        onExportBackup = { uri, selection, format ->
                            viewModel.exportBackupToUri(context, uri, selection, format)
                        },
                        onRestoreBackupUri = { uri -> viewModel.restoreBackupFromUri(context, uri) },
                        onClearCrashReport = { viewModel.clearCrashReport() },
                        onShowToast = { viewModel.showToast(it) },
                        onClearHistory = { viewModel.clearHistorySelectively() },
                        onStartOrganizerDryRun = { viewModel.startOrganizerDryRun() },
                        onDefaultAudioModeChange = { viewModel.setDefaultAudioMode(it) },
                        onRememberVideoPositionChange = { viewModel.setRememberVideoPosition(it) },
                        onClearSavedPositions = { viewModel.clearSavedPositions() },
                        onDefaultPlaybackSpeedChange = { viewModel.setDefaultPlaybackSpeed(it) },
                        onLongPressBoostSpeedChange = { viewModel.setLongPressBoostSpeed(it) },
                        onDefaultCaptionsModeChange = { viewModel.setDefaultCaptionsMode(it) },
                        onCaptionTextSizeChange = { viewModel.setCaptionTextSize(it) },
                        onDoubleTapSeekSecondsChange = { viewModel.setDoubleTapSeekSeconds(it) },
                        onDefaultFullscreenResizeModeChange = { viewModel.setDefaultFullscreenResizeMode(it) },
                        onAutoplayNextVideoChange = { viewModel.setAutoplayNextVideo(it) },
                        onBackgroundAudioModeChange = { viewModel.setBackgroundAudioMode(it) },
                        onPipEnabledChange = { viewModel.setPipEnabled(it) },
                        onResetPlaybackDefaults = { viewModel.resetPlaybackDefaults() },
                        storageUsage = storageUsage,
                        onClearStreamCache = { viewModel.clearStreamCache() },
                        onClearImageCache = { viewModel.clearImageCache() },
                    )
                }
                DetailRoute.Search -> {
                    SearchScreen(
                        state = searchState,
                        hideShorts = prefs.hideShorts,
                        searchHistory = searchHistory,
                        bottomContentPadding = bottomClearance,
                        scrollToTopBottomPadding = scrollToTopBottomClearance,
                        likedIds = likedIds,
                        watchLaterIds = watchLaterIds,
                        listState = searchListState,
                        reselectTick = searchReselectTick,
                        lastHandledReselectTick = lastHandledSearchTick,
                        onReselectTickHandled = { lastHandledSearchTick = it },
                        onQueryChange = { viewModel.onSearchQueryChange(it) },
                        onSubmit = { viewModel.submitSearch(it) },
                        onFilterChange = { viewModel.setSearchFilter(it) },
                        onClear = { viewModel.clearSearchAndReset() },
                        onDeleteHistory = { viewModel.deleteSearchHistoryQuery(it) },
                        onClearAllHistory = { viewModel.clearSearchHistory() },
                        onLoadMore = { viewModel.loadMoreSearchResults() },
                        onVideoClick = { viewModel.playbackController.playSingleVideo(it) },
                        onChannelClick = { ch ->
                            viewModel.openChannelPage(ch.url, ch)
                            detailRoute = DetailRoute.Channel
                        },
                        onPlaylistClick = { pl ->
                            viewModel.openRemotePlaylist(pl)
                            detailRoute = DetailRoute.Playlist
                        },
                        onPlayNext = {
                            viewModel.playbackController.playNext(it)
                            viewModel.showToast("Will play next")
                        },
                        onAddToQueue = {
                            viewModel.playbackController.addToQueue(it)
                            viewModel.showToast("Added to queue")
                        },
                        onSaveToPlaylist = { globalPlaylistPickerVideo = it },
                        onToggleWatchLater = { v, save -> viewModel.toggleWatchLaterWithUndo(v, save) },
                        onToggleLike = { viewModel.toggleLike(it) },
                        onRequestDownload = { globalDownloadPickerVideo = it },
                        onBack = {
                            focusManager.clearFocus()
                            detailRoute = DetailRoute.None
                            activeTab = searchOriginTab
                        },
                    )
                }
                DetailRoute.None -> {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            (fadeIn(MotionTokens.enterTween(MotionTokens.CONTENT_MS)) +
                                scaleIn(initialScale = 0.985f, animationSpec = MotionTokens.enterTween(MotionTokens.CONTENT_MS)))
                                .togetherWith(fadeOut(MotionTokens.exitTween(MotionTokens.CONTENT_EXIT_MS)))
                        },
                        label = "root_tab_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { renderedTab ->
                    val isTabExiting = renderedTab != activeTab
                    Box(modifier = Modifier.fillMaxSize()) {
                    when (renderedTab) {
                        AppTab.HOME -> HomeScreen(
                            state = homeState,
                            isOnline = networkStatus.isOnline,
                            bottomContentPadding = bottomClearance,
                            scrollToTopBottomPadding = scrollToTopBottomClearance,
                            likedIds = likedIds,
                            watchLaterIds = watchLaterIds,
                            listState = homeListState,
                            chipListStates = homeChipListStates,
                            chipGridStates = homeChipGridStates,
                            reselectTick = homeReselectTick,
                            lastHandledReselectTick = lastHandledHomeTick,
                            onReselectTickHandled = { lastHandledHomeTick = it },
                            onRefresh = { viewModel.refreshHome(isPullRefresh = true) },
                            onSelectChip = { viewModel.selectHomeChip(it) },
                            onLoadMore = { viewModel.loadMoreHome() },
                            onVideoClick = { viewModel.playbackController.playSingleVideo(it) },
                            onChannelClick = openChannel,
                            onPlayNext = {
                                viewModel.playbackController.playNext(it)
                                viewModel.showToast("Will play next")
                            },
                            onAddToQueue = {
                                viewModel.playbackController.addToQueue(it)
                                viewModel.showToast("Added to queue")
                            },
                            onSaveToPlaylist = { globalPlaylistPickerVideo = it },
                            onToggleWatchLater = { v, save -> viewModel.toggleWatchLaterWithUndo(v, save) },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onRequestDownload = { globalDownloadPickerVideo = it },
                            onOpenDownloads = {
                                activeTab = AppTab.LIBRARY
                                librarySubView = LibrarySubView.DOWNLOADS
                            },
                            onOpenSearch = openSearch,
                        )
                        AppTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                            prefs = prefs,
                            subscriptions = subs,
                            groups = groups,
                            selectedGroupId = selectedGroupId,
                            feedVideos = subFeed,
                            isRefreshing = isRefreshingSubs,
                            viewMode = prefs.collectionViewMode,
                            importPreview = importPreview,
                            bottomContentPadding = bottomClearance,
                            likedIds = likedIds,
                            watchLaterIds = watchLaterIds,
                            listState = subsListState,
                            onSelectGroup = { viewModel.selectChannelGroup(it) },
                            onCreateGroup = { viewModel.createChannelGroup(it) },
                            onDeleteGroup = { viewModel.deleteChannelGroup(it) },
                            onTogglePinGroup = { gId, pinned -> viewModel.setChannelGroupPinned(gId, pinned) },
                            onReorderGroups = { ids -> viewModel.reorderChannelGroups(ids) },
                            onSetChannelGroups = { chId, gIds -> viewModel.setChannelGroups(chId, gIds) },
                            onCreateGroupAndAssign = { name, chId, cb ->
                                viewModel.createGroupAndAssignChannel(name, chId, onCreated = cb)
                            },
                            onAddChannelsToGroup = { chIds, gId -> viewModel.addChannelsToGroup(chIds, gId) },
                            onDeleteSubscriptions = { chIds -> viewModel.deleteSubscriptions(chIds) },
                            onSortChange = { key, pref -> viewModel.setSortPreference(key, pref) },
                            onToggleViewMode = { viewModel.toggleCollectionViewMode() },
                            onRefresh = { viewModel.refreshSubscriptions(force = true) },
                            onVideoClick = { viewModel.playbackController.playSingleVideo(it) },
                            onChannelClick = { ch ->
                                viewModel.openChannelPage(ch.url, ch)
                                detailRoute = DetailRoute.Channel
                            },
                            onPlayNext = {
                                viewModel.playbackController.playNext(it)
                                viewModel.showToast("Will play next")
                            },
                            onAddToQueue = {
                                viewModel.playbackController.addToQueue(it)
                                viewModel.showToast("Added to queue")
                            },
                            onSaveToPlaylist = { globalPlaylistPickerVideo = it },
                            onToggleWatchLater = { v, save -> viewModel.toggleWatchLaterWithUndo(v, save) },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onRequestDownload = { globalDownloadPickerVideo = it },
                            onImportFileSelected = { uri -> viewModel.parseImportFile(context, uri) },
                            onSetImportTargetGroup = { viewModel.setImportTargetGroup(it) },
                            onConfirmImport = { viewModel.confirmImportSubscriptions() },
                            onDismissImport = { viewModel.dismissImportPreview() },
                            onLoadBackupSnapshot = { viewModel.loadBackupSnapshot() },
                            onExportBackup = { uri, selection, format ->
                                viewModel.exportBackupToUri(context, uri, selection, format)
                            },
                            onOpenSearch = openSearch,
                        )
                        AppTab.GROUPS -> GroupsScreen(
                            groups = groups,
                            groupIcons = prefs.groupIcons,
                            subscriptions = subs,
                            feedVideos = subFeed,
                            activeGroupId = activeGroupFeedId,
                            viewMode = prefs.collectionViewMode,
                            isRefreshing = isRefreshingSubs,
                            likedIds = likedIds,
                            watchLaterIds = watchLaterIds,
                            bottomContentPadding = bottomClearance,
                            listState = groupsListState,
                            onOpenGroupFeed = { gId ->
                                activeGroupFeedId = gId
                                if (gId != null && gId > 0L) {
                                    viewModel.selectChannelGroup(gId)
                                }
                            },
                            onCreateGroup = { viewModel.createChannelGroup(it) },
                            onRenameGroup = { gId, name -> viewModel.renameChannelGroup(gId, name) },
                            onDeleteGroup = { viewModel.deleteChannelGroup(it) },
                            onTogglePinGroup = { gId, pinned -> viewModel.setChannelGroupPinned(gId, pinned) },
                            onReorderGroups = { ids -> viewModel.reorderChannelGroups(ids) },
                            onReplaceGroupMembers = { gId, chIds -> viewModel.replaceGroupMembers(gId, chIds) },
                            onSaveGroupWithMembers = { gId, name, icon, chIds, cb ->
                                viewModel.saveGroupWithMembers(gId, name, icon, chIds, cb)
                            },
                            onToggleViewMode = { viewModel.toggleCollectionViewMode() },
                            onOpenSearch = openSearch,
                            onRefreshFeed = { viewModel.refreshSubscriptions(force = true) },
                            onVideoClick = { viewModel.playbackController.playSingleVideo(it) },
                            onChannelClick = openChannel,
                            onPlayNext = {
                                viewModel.playbackController.playNext(it)
                                viewModel.showToast("Will play next")
                            },
                            onAddToQueue = {
                                viewModel.playbackController.addToQueue(it)
                                viewModel.showToast("Added to queue")
                            },
                            onSaveToPlaylist = { globalPlaylistPickerVideo = it },
                            onToggleWatchLater = { v, save -> viewModel.toggleWatchLaterWithUndo(v, save) },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onRequestDownload = { globalDownloadPickerVideo = it },
                        )
                        AppTab.LIBRARY -> LibraryScreen(
                            subView = librarySubView,
                            prefs = prefs,
                            history = history,
                            watchLater = watchLater,
                            likedVideos = liked,
                            playlists = playlists,
                            playlistMembershipByVideo = playlistMembership,
                            downloads = downloads,
                            activeTransfers = activeTransfers,
                            viewMode = prefs.collectionViewMode,
                            bottomContentPadding = bottomClearance,
                            isPlayerCoveringScreen = isPlayerCoveringScreen,
                            listState = libraryListState,
                            onSubViewChange = { librarySubView = it },
                            onToggleViewMode = { viewModel.toggleCollectionViewMode() },
                            onOpenSettings = { detailRoute = DetailRoute.Settings },
                            onOpenChannel = openChannel,
                            onPlayVideo = { viewModel.playbackController.playSingleVideo(it) },
                            onPlayNext = {
                                viewModel.playbackController.playNext(it)
                                viewModel.showToast("Will play next")
                            },
                            onAddToQueue = {
                                viewModel.playbackController.addToQueue(it)
                                viewModel.showToast("Added to queue")
                            },
                            onPlayPlaylist = { vids, idx, title ->
                                viewModel.playbackController.playPlaylist(vids, idx, title)
                            },
                            onOpenPlaylist = { pl ->
                                startPlaylistMultiSelect = false
                                if (pl.isLocal) viewModel.openLocalPlaylist(pl)
                                else viewModel.openRemotePlaylist(pl)
                                detailRoute = DetailRoute.Playlist
                            },
                            onOpenDownloadedPlaylist = { plId, name, cover ->
                                startPlaylistMultiSelect = false
                                viewModel.openOfflineDownloadedPlaylist(plId, name, cover)
                                detailRoute = DetailRoute.Playlist
                            },
                            onCreatePlaylist = { name, desc, vids ->
                                viewModel.createPlaylistWithDetails(name, desc, vids)
                            },
                            onTogglePinPlaylist = { plId, pinned -> viewModel.setPlaylistPinned(plId, pinned) },
                            onToggleVideoInPlaylist = { plId, plName, v, add ->
                                viewModel.toggleVideoInPlaylist(plId, plName, v, add)
                            },
                            onToggleWatchLater = { v, save -> viewModel.toggleWatchLaterWithUndo(v, save) },
                            onToggleLike = { viewModel.toggleLike(it) },
                            onRemoveLikedWithUndo = { viewModel.removeLikedWithUndo(it) },
                            onRequestDownload = { globalDownloadPickerVideo = it },
                            onReorderWatchLater = { from, to -> viewModel.reorderWatchLaterItem(from, to) },
                            onSortChange = { key, pref -> viewModel.setSortPreference(key, pref) },
                            onBatchAddToPlaylist = { plId, name, vids -> viewModel.batchAddToPlaylist(plId, name, vids) },
                            onBatchRemoveWatchLater = { ids -> viewModel.batchRemoveWatchLater(ids) },
                            onBatchRemoveLiked = { ids -> viewModel.batchRemoveLiked(ids) },
                            onLoadBackupSnapshot = { viewModel.loadBackupSnapshot() },
                            onExportBackup = { uri, selection, format ->
                                viewModel.exportBackupToUri(context, uri, selection, format)
                            },
                            onDeleteHistoryItem = { viewModel.deleteHistoryItemWithUndo(it) },
                            onRemoveHistoryForChannel = { chId, chName -> viewModel.deleteHistoryForChannel(chId, chName) },
                            onTogglePauseHistory = { viewModel.setPauseWatchHistory(it) },
                            onClearHistoryScoped = { sc, clearAff -> viewModel.clearHistoryScoped(sc, clearAff) },
                            onDeleteDownload = { vid -> viewModel.deleteDownloadItem(vid) },
                            onCancelDownload = { vid -> viewModel.downloadManager.cancelDownload(vid) },
                            onOpenSearch = openSearch,
                            onStartOrganizerDryRun = { viewModel.startOrganizerDryRun() },
                            onMoveDownloadsToPlaylist = { ids, targetId, targetName ->
                                viewModel.moveDownloadsToPlaylistSubfolder(ids, targetId, targetName)
                            },
                            onVerifySelectedDownloads = { ids -> viewModel.verifySelectedDownloads(ids) },
                            onBatchDeleteDownloads = { ids -> viewModel.batchDeleteDownloads(ids) },
                            onToggleDownloadedPlaylistPinned = { plId, pinned -> viewModel.setDownloadedPlaylistPinned(plId, pinned) },
                            onOpenPlaylistMultiSelect = { pl ->
                                startPlaylistMultiSelect = true
                                if (pl.isLocal) viewModel.openLocalPlaylist(pl)
                                else viewModel.openRemotePlaylist(pl)
                                detailRoute = DetailRoute.Playlist
                            },
                            onDuplicatePlaylist = { plId, newName -> viewModel.duplicatePlaylist(plId, newName) },
                            onMergePlaylists = { srcIds, targetId, targetName ->
                                viewModel.mergePlaylists(srcIds, targetId, targetName, deleteSources = false)
                            },
                            onCopyVideosToPlaylists = { targetIds, vids, names ->
                                viewModel.copyVideosToPlaylists(targetIds, vids, names)
                            },
                            onCreatePlaylistInline = { name, onCreated ->
                                viewModel.createPlaylistInline(name, onCreated)
                            },
                        )
                    }
                    if (isTabExiting) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                        }
                                    }
                                },
                        )
                    }
                    }
                    }
                }
            }
            if (isDetailExiting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        },
                )
            }
            }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val showMiniSlot = playbackState.activeVideo != null &&
                    !isTransitioningToPip &&
                    (isMiniVisible || expandProgress.value < 0.99f)
                if (showMiniSlot) {
                    playbackState.activeVideo?.let { active ->
                        MiniPlayerBar(
                            video = active,
                            isPlaying = playbackState.isPlaying,
                            progressFlow = viewModel.playbackController.progress,
                            onExpand = { viewModel.playbackController.expandPlayer() },
                            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                            onSkipNext = { viewModel.playbackController.skipToNext() },
                            onSkipPrevious = { viewModel.playbackController.skipToPrevious() },
                            onClose = { viewModel.playbackController.closePlayer() },
                            modifier = Modifier.graphicsLayer {
                                val m = (1f - expandProgress.value).coerceIn(0f, 1f)
                                alpha = m
                                translationY = (1f - m) * size.height * 0.65f
                            },
                        )
                    }
                }

                LumenBottomNavigationBar(
                    activeTab = activeTab,
                    onSelectTab = { tab ->
                        if (tab == activeTab) {
                            val wasNested = detailRoute != DetailRoute.None
                            detailRoute = DetailRoute.None
                            if (playbackState.sheetState == PlayerSheetState.EXPANDED) {
                                viewModel.playbackController.minimizePlayer()
                            }
                            when (tab) {
                                AppTab.HOME -> {
                                    // Pop nested screen under Home first; only scroll active chip on root re-tap
                                    if (!wasNested) homeReselectTick++
                                }
                                AppTab.SUBSCRIPTIONS -> scope.launch { subsListState.animateScrollToItem(0) }
                                AppTab.GROUPS -> {
                                    if (activeGroupFeedId != null) {
                                        activeGroupFeedId = null
                                    } else {
                                        scope.launch { groupsListState.animateScrollToItem(0) }
                                    }
                                }
                                AppTab.LIBRARY -> {
                                    librarySubView = LibrarySubView.ROOT
                                    scope.launch { libraryListState.animateScrollToItem(0) }
                                }
                            }
                        } else {
                            detailRoute = DetailRoute.None
                            activeTab = tab
                        }
                    },
                )
            }

            // Levels 3 & 4: Fullscreen Landscape -> Collapse Watch Sheet to Mini-Player
            // Placed after screen content so LIFO gives Watch Sheet top priority over sub-screen edit modes
            BackHandler(enabled = isPlayerCoveringScreen) {
                if (playbackState.sheetState == PlayerSheetState.FULLSCREEN) {
                    viewModel.playbackController.setSheetState(PlayerSheetState.EXPANDED)
                } else {
                    viewModel.playbackController.minimizePlayer()
                }
            }

            if (playbackState.activeVideo != null) {
                WatchPlayerOverlay(
                    state = playbackState,
                    controller = viewModel.playbackController,
                    playlists = playlists,
                    playlistMembershipByVideo = playlistMembership,
                    isInPipMode = false,
                    isTransitioningToPip = isTransitioningToPip,
                    expandProgress = expandProgress,
                    onRequestPip = onRequestPip,
                    onUpdatePipSourceRect = onUpdatePipSourceRect,
                    onOpenChannel = openChannel,
                    onRequestDownload = { video, quality ->
                        viewModel.downloadManager.enqueueSingle(video, quality)
                        viewModel.showToast("Downloading \"${video.title}\" ($quality)")
                    },
                    onToggleVideoInPlaylist = { plId, plName, video, add ->
                        viewModel.toggleVideoInPlaylist(plId, plName, video, add)
                    },
                    onCreatePlaylistWithVideo = { name, desc, video ->
                        viewModel.createPlaylistWithDetails(name, desc, listOf(video))
                    },
                    onSaveQueueAsPlaylist = { name, desc ->
                        viewModel.saveQueueAsPlaylist(name, desc)
                    },
                    onToggleSkipSilence = { viewModel.setSkipSilence(it) },
                    onToggleLoudnessNorm = { viewModel.setLoudnessNorm(it) },
                    onShowToast = { viewModel.showToast(it) },
                    modifier = Modifier.zIndex(if (expandProgress.value > 0.002f) 2f else 0f),
                )
            }
        }
    }
    }

    globalPlaylistPickerVideo?.let { video ->
        MultiPlaylistPickerSheet(
            title = "Save to Playlist",
            playlists = playlists,
            containingPlaylistIds = playlistMembership[video.id].orEmpty(),
            onToggleMembership = { pl, add ->
                viewModel.toggleVideoInPlaylist(pl.id, pl.name, video, add)
            },
            onCreateAndAdd = { name ->
                viewModel.createPlaylistWithDetails(name, "", listOf(video))
            },
            onDismiss = { globalPlaylistPickerVideo = null },
        )
    }

    globalDownloadPickerVideo?.let { video ->
        DownloadQualityDialog(
            activeVideo = video,
            onRequestDownload = { v, quality ->
                viewModel.downloadManager.enqueueSingle(v, quality)
                viewModel.showToast("Downloading \"${v.title}\" ($quality)")
            },
            onDismiss = { globalDownloadPickerVideo = null },
        )
    }

    globalPlaylistDownloadBatch?.let { (pl, videos) ->
        val firstVideo = videos.firstOrNull()
        if (firstVideo != null) {
            DownloadQualityDialog(
                activeVideo = firstVideo,
                title = "Download Playlist",
                subtitle = "Choose quality once for all ${videos.size} items in \"${pl.name}\".",
                onRequestDownload = { _, quality ->
                    viewModel.downloadManager.enqueuePlaylist(
                        videos = videos,
                        playlistId = pl.id,
                        playlistName = pl.name,
                        qualityLabel = quality,
                    )
                    viewModel.showToast("Queued ${videos.size} items in \"${pl.name}\" ($quality)")
                },
                onDismiss = { globalPlaylistDownloadBatch = null },
            )
        } else {
            globalPlaylistDownloadBatch = null
        }
    }

    assignGroupsTargetChannel?.let { target ->
        val liveMemberIds = subs.firstOrNull { it.id == target.id }?.groupIds ?: target.groupIds
        AssignToGroupsSheet(
            channelName = target.name,
            channelId = target.id,
            groups = groups,
            groupIcons = prefs.groupIcons,
            initialGroupIds = liveMemberIds,
            allowCreateGroup = assignGroupsAllowCreate,
            onCreateGroupAndAssign = { newName, onCreated ->
                viewModel.createGroupAndAssignChannel(newName, target.id, onCreated = onCreated)
            },
            onSaveGroups = { selectedIds ->
                viewModel.setChannelGroups(target.id, selectedIds)
                assignGroupsTargetChannel = null
            },
            onDismiss = { assignGroupsTargetChannel = null },
        )
    }

    if (organizerState.isScanning || organizerState.dryRunReport != null) {
        OrganizeDryRunDialog(
            report = organizerState.dryRunReport ?: com.example.downloads.OrganizerDryRunReport(
                actions = emptyList(),
                playlistToMoveCount = 0,
                standaloneAlreadyCleanCount = 0,
                extensionFixCount = 0,
                brokenEntriesCount = 0,
                skippedPlayingCount = 0,
            ),
            isScanning = organizerState.isScanning,
            onConfirm = { removeBroken -> viewModel.runOrganizerMigration(removeBroken) },
            onDismiss = { viewModel.dismissOrganizerDryRun() },
        )
    }

    if (organizerState.isRunning) {
        organizerState.progress?.let { progress ->
            OrganizeProgressDialog(
                progress = progress,
                onCancel = { viewModel.cancelOrganizerMigration() },
            )
        }
    }

    organizerState.summary?.let { summary ->
        OrganizeSummaryDialog(
            summary = summary,
            onDismiss = { viewModel.dismissOrganizerSummary() },
        )
    }
}

private data class BottomTabSpec(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

@Composable
private fun LumenBottomNavigationBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
) {
    val extras = LocalLumenExtras.current
    val tabs = remember {
        listOf(
            BottomTabSpec(AppTab.HOME, AppConfig.BOTTOM_TAB_HOME_LABEL, Icons.Rounded.Home, Icons.Outlined.Home),
            BottomTabSpec(AppTab.SUBSCRIPTIONS, AppConfig.BOTTOM_TAB_SUBS_LABEL, Icons.Rounded.Subscriptions, Icons.Outlined.Subscriptions),
            BottomTabSpec(AppTab.GROUPS, AppConfig.BOTTOM_TAB_GROUPS_LABEL, Icons.Rounded.FolderCopy, Icons.Outlined.FolderCopy),
            BottomTabSpec(AppTab.LIBRARY, AppConfig.BOTTOM_TAB_LIBRARY_LABEL, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
        )
    }
    val activeIndex = tabs.indexOfFirst { it.tab == activeTab }.coerceAtLeast(0)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(0.5.dp, extras.glassHairline),
        shadowElevation = 12.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            extras.glassScrim.copy(alpha = 0.90f),
                            extras.glassScrim.copy(alpha = 0.96f),
                        ),
                    ),
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            val tabWidth = maxWidth / tabs.size.toFloat()
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * activeIndex,
                animationSpec = spring(
                    dampingRatio = 0.8f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "bottom_nav_pill_offset",
            )

            // Smooth sliding highlight pill enclosing both icon and label
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .padding(horizontal = 4.dp)
                    .height(50.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(16.dp),
                    ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { spec ->
                    BottomTabItem(
                        tab = spec.tab,
                        label = spec.label,
                        selectedIcon = spec.selectedIcon,
                        unselectedIcon = spec.unselectedIcon,
                        selected = activeTab == spec.tab,
                        onClick = { onSelectTab(spec.tab) },
                        modifier = Modifier.width(tabWidth),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    tab: AppTab,
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val tint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 180),
        label = "bottom_nav_tint_${tab.route}",
    )
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.94f
            selected -> 1.06f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "bottom_nav_scale_${tab.route}",
    )

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(50.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag("tab_${tab.route}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Crossfade(
            targetState = selected,
            animationSpec = tween(durationMillis = 180),
            label = "bottom_nav_icon_${tab.route}",
        ) { isSelected ->
            Icon(
                imageVector = if (isSelected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
        )
    }
}
