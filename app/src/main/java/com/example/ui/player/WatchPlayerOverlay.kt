package com.example.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.config.AppConfig
import com.example.model.FormatUtils
import com.example.model.PlayerSheetState
import com.example.model.PlaylistItem
import com.example.model.QueueEntry
import com.example.model.VideoItem
import com.example.playback.PlaybackController
import com.example.playback.PlaybackUiState
import com.example.ui.components.MultiPlaylistPickerSheet
import com.example.ui.components.PlaylistEditDialog
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.ambientGlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val QUEUE_HEADER_ITEM_COUNT = 5

@Composable
fun WatchPlayerOverlay(
    state: PlaybackUiState,
    controller: PlaybackController,
    playlists: List<PlaylistItem>,
    playlistMembershipByVideo: Map<String, Set<String>> = emptyMap(),
    isInPipMode: Boolean,
    isTransitioningToPip: Boolean,
    expandProgress: Animatable<Float, *> = remember { Animatable(1f) },
    onRequestPip: () -> Unit,
    onUpdatePipSourceRect: (android.graphics.Rect) -> Unit,
    onOpenChannel: (String) -> Unit,
    onRequestDownload: (VideoItem, String) -> Unit,
    onToggleVideoInPlaylist: (playlistId: String, playlistName: String, video: VideoItem, add: Boolean) -> Unit,
    onCreatePlaylistWithVideo: (name: String, description: String, video: VideoItem) -> Unit,
    onSaveQueueAsPlaylist: (name: String, description: String) -> Unit = { _, _ -> },
    onToggleSkipSilence: (Boolean) -> Unit,
    onToggleLoudnessNorm: (Boolean) -> Unit,
    onShowToast: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val activeVideo = state.activeVideo ?: return
    val isFullscreen = state.sheetState == PlayerSheetState.FULLSCREEN
    val isMinimized = state.sheetState == PlayerSheetState.MINI
    val hideAllChromeForPip = isInPipMode || isTransitioningToPip

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val extras = LocalLumenExtras.current
    val scope = rememberCoroutineScope()

    val isVerticalVideo = (state.videoWidth > 0 && state.videoHeight > 0 && state.videoHeight > state.videoWidth) ||
        activeVideo.isShort ||
        activeVideo.url.contains("/shorts/", ignoreCase = true)
    val screenWidthDp = configuration.screenWidthDp.dp
    val maxPortraitPlayerHeight = (configuration.screenHeightDp * 0.56f).dp
    val targetPortraitHeight = if (isVerticalVideo) {
        val videoRatio = if (state.videoWidth > 0 && state.videoHeight > 0) {
            (state.videoWidth.toFloat() / state.videoHeight.toFloat()).coerceIn(0.68f, 1.0f)
        } else {
            0.72f
        }
        (screenWidthDp / videoRatio).coerceAtMost(maxPortraitPlayerHeight)
    } else {
        screenWidthDp / (16f / 9f)
    }
    val animatedPortraitHeight by animateDpAsState(
        targetValue = targetPortraitHeight,
        animationSpec = spring<Dp>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "portraitPlayerHeight",
    )

    var showControls by remember { mutableStateOf(true) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showDownloadPicker by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showSaveQueueDialog by remember { mutableStateOf(false) }
    var showDescription by remember { mutableStateOf(false) }

    var seekFeedbackText by remember { mutableStateOf<String?>(null) }

    val dragSpanPx = with(density) { 420.dp.toPx() }
    val flingVelocityPx = with(density) { AppConfig.PLAYER_MINIMIZE_FLING_VELOCITY_DP_S.dp.toPx() }

    val resetDragImmediate: () -> Unit = {
        scope.launch {
            val target = if (state.sheetState == PlayerSheetState.MINI) 0f else 1f
            expandProgress.snapTo(target)
        }
    }

    val queueListState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val dragController = rememberQueueDragController(
        listState = queueListState,
        fallbackHeaderCount = QUEUE_HEADER_ITEM_COUNT,
    )
    val isDraggingQueueItem = dragController.isActive

    val authoritativeEntries = remember(state.queueEntries, state.queue) {
        if (state.queueEntries.size == state.queue.size && state.queueEntries.isNotEmpty()) {
            state.queueEntries
        } else {
            state.queue.mapIndexed { idx, v -> QueueEntry(queueEntryId = "qe_fb_${idx}_${v.id}", video = v) }
        }
    }
    val authoritativeEntryIds = remember(authoritativeEntries) {
        authoritativeEntries.map { it.queueEntryId }
    }
    LaunchedEffect(authoritativeEntryIds) {
        dragController.onAuthoritativeQueueChanged(authoritativeEntryIds)
    }

    val displayEntries = dragController.effectiveEntries(authoritativeEntries)
    val displayPlayingIndex = dragController.effectivePlayingIndex(state.currentIndex)

    val latestAuthoritativeEntries by rememberUpdatedState(authoritativeEntries)
    val latestAuthoritativeEntryIds by rememberUpdatedState(authoritativeEntryIds)
    val latestAuthoritativePlayingIndex by rememberUpdatedState(state.currentIndex)
    val edgeScrollThresholdPx = with(density) { 64.dp.toPx() }
    val edgeArmThresholdPx = with(density) { 8.dp.toPx() }
    val maxEdgeScrollSpeedPxPerSec = with(density) { 780.dp.toPx() }
    val queueItemHorizontalPaddingPx = with(density) { 12.dp.toPx() }
    var measuredTrailingExcludeWidthPx by remember(density) {
        mutableFloatStateOf(with(density) { QUEUE_REMOVE_EXCLUSION_FALLBACK_DP.toPx() })
    }
    val latestExcludeTrailingWidthPx by rememberUpdatedState(
        measuredTrailingExcludeWidthPx + queueItemHorizontalPaddingPx,
    )

    DisposableEffect(Unit) {
        onDispose { dragController.cancelImmediately() }
    }

    LaunchedEffect(showControls, state.isPlaying, isFullscreen) {
        if (showControls && state.isPlaying && !hideAllChromeForPip) {
            delay(AppConfig.CONTROLS_AUTO_HIDE_MS)
            showControls = false
        }
    }
    LaunchedEffect(seekFeedbackText) {
        if (seekFeedbackText != null) {
            delay(750L)
            seekFeedbackText = null
        }
    }
    // Track duplicate-safe active queue entry identity so structural edits, initial mounts,
    // or transitions occurring while busy/minimized never trigger delayed scroll jumps.
    val activeQueueEntryId = authoritativeEntries.getOrNull(state.currentIndex)?.queueEntryId ?: activeVideo.id
    var lastSeenActiveQueueEntryId by remember { mutableStateOf(activeQueueEntryId) }
    LaunchedEffect(activeQueueEntryId) {
        if (activeQueueEntryId != lastSeenActiveQueueEntryId) {
            lastSeenActiveQueueEntryId = activeQueueEntryId
            val currentIdx = state.currentIndex
            if (currentIdx >= 0 && !queueListState.isScrollInProgress && !isMinimized && !dragController.isActive) {
                val targetIdx = (currentIdx + 3).coerceAtMost((state.queue.size + 4).coerceAtLeast(0))
                runCatching { queueListState.animateScrollToItem(targetIdx) }
            }
        }
    }

    val view = LocalView.current
    DisposableEffect(state.isPlaying, state.isAudioOnly, isMinimized) {
        view.keepScreenOn = state.isPlaying && !state.isAudioOnly && !isMinimized
        onDispose { view.keepScreenOn = false }
    }

    // Strict PiP mode: zero UI chrome
    if (isInPipMode) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            VideoSurfaceHost(
                player = controller.getPlayerOrNull(),
                isAudioOnly = state.isAudioOnly,
                thumbnailOverlayAlpha = { 0f },
                thumbnailUrl = activeVideo.thumbnailUrl,
                videoId = activeVideo.id,
                localThumbnailPath = activeVideo.localThumbnailPath,
                isFullscreen = true,
                isZoomToFill = false,
                subtitlesEnabled = state.subtitlesEnabled,
                showControls = false,
                isMinimized = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = expandProgress.value.coerceIn(0f, 1f)
                if (p <= 0.002f) {
                    // Translate completely offscreen so collapsed overlay never intercepts touches
                    translationY = size.height * 1.25f
                    alpha = 0f
                } else {
                    translationY = (1f - p) * size.height * 0.42f
                    val s = AppConfig.PLAYER_MINIMIZE_MIN_SCALE + (1f - AppConfig.PLAYER_MINIMIZE_MIN_SCALE) * p
                    scaleX = s
                    scaleY = s
                    alpha = (0.35f + 0.65f * p).coerceIn(0f, 1f)
                }
            }
            .background(MaterialTheme.colorScheme.background)
            .then(if (extras.isDark && !isFullscreen) Modifier.ambientGlow(state.ambientColor, 0.30f) else Modifier)
            .testTag("watch_player_overlay"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isFullscreen) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .windowInsetsTopHeight(WindowInsets.statusBars),
                )
            }
            PlayerSurfaceWithGestures(
                videoId = activeVideo.id,
                isLocked = isMinimized || isDraggingQueueItem,
                isFullscreen = isFullscreen,
                isZoomToFill = state.isZoomToFill,
                doubleTapSeekSeconds = state.doubleTapSeekSeconds,
                onToggleControls = {
                    if (state.isTempSpeedBoostActive) {
                        controller.setTempSpeedBoost(false)
                    }
                    showControls = !showControls
                },
                onDoubleTapSeek = { delta, label ->
                    controller.seekBy(delta)
                    seekFeedbackText = label
                },
                onSetTempSpeedBoost = { controller.setTempSpeedBoost(it) },
                onResetTempSpeedBoost = { controller.setTempSpeedBoost(false) },
                onToggleZoomToFill = { controller.toggleZoomToFill() },
                onMinimizeDragStart = {
                    if (!isDraggingQueueItem) {
                        controller.setTempSpeedBoost(false)
                    }
                },
                onMinimizeDragDelta = { dy ->
                    if (!isFullscreen && !isDraggingQueueItem) {
                        val nextProgress = (1f - (dy / dragSpanPx)).coerceIn(0f, 1f)
                        scope.launch { expandProgress.snapTo(nextProgress) }
                    }
                },
                onMinimizeDragEnd = { totalDy, vy ->
                    if (isDraggingQueueItem) return@PlayerSurfaceWithGestures
                    scope.launch {
                        try {
                            if (isFullscreen) {
                                val exitFs = totalDy >= with(density) { AppConfig.PLAYER_MINIMIZE_DRAG_THRESHOLD_DP.dp.toPx() } ||
                                    vy >= flingVelocityPx
                                if (exitFs) {
                                    controller.setSheetState(PlayerSheetState.EXPANDED)
                                }
                                expandProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = MotionTokens.SmoothLayoutSpring,
                                )
                            } else {
                                val shouldMinimize = expandProgress.value < AppConfig.PLAYER_MINIMIZE_SETTLE_FLOOR ||
                                    vy >= flingVelocityPx
                                if (shouldMinimize) {
                                    expandProgress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = MotionTokens.exitTween(MotionTokens.CONTENT_MS),
                                    )
                                    controller.minimizePlayer()
                                } else {
                                    expandProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = MotionTokens.SmoothLayoutSpring,
                                    )
                                }
                            }
                        } finally {
                            // Keep value strictly bounded after settle or cancellation
                            val target = if (controller.uiState.value.sheetState == PlayerSheetState.MINI) 0f else 1f
                            if (expandProgress.value !in 0f..1f) expandProgress.snapTo(target)
                        }
                    }
                },
                onResetDragState = resetDragImmediate,
                modifier = Modifier
                    .then(
                        if (isFullscreen) {
                            Modifier.fillMaxSize()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .height(animatedPortraitHeight)
                                .clipToBounds()
                        },
                    )
                    .onGloballyPositioned { coords ->
                        if (!isMinimized) {
                            val b = coords.boundsInWindow()
                            onUpdatePipSourceRect(
                                android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()),
                            )
                        }
                    },
            ) {
                VideoSurfaceHost(
                    player = controller.getPlayerOrNull(),
                    isAudioOnly = state.isAudioOnly,
                    thumbnailOverlayAlpha = {
                        val p = expandProgress.value.coerceIn(0f, 1f)
                        (1f - p).coerceIn(0f, 0.92f)
                    },
                    thumbnailUrl = activeVideo.thumbnailUrl,
                    videoId = activeVideo.id,
                    localThumbnailPath = activeVideo.localThumbnailPath,
                    isFullscreen = isFullscreen,
                    isZoomToFill = state.isZoomToFill,
                    subtitlesEnabled = state.subtitlesEnabled,
                    showControls = showControls,
                    isMinimized = isMinimized,
                    modifier = Modifier.fillMaxSize(),
                )
                SubtitleOverlay(
                    player = controller.getPlayerOrNull(),
                    cues = state.activeCues,
                    subtitlesEnabled = state.subtitlesEnabled,
                    captionTextSize = state.captionTextSize,
                    showControls = showControls,
                    isFullscreen = isFullscreen,
                    isMinimized = isMinimized,
                    hideForPip = hideAllChromeForPip,
                    progressRevision = state.subtitleRevision,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = expandProgress.value.coerceIn(0f, 1f)
                            alpha = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        },
                ) {
                    PlayerControlsOverlay(
                        state = state,
                        progressFlow = controller.progress,
                        showControls = showControls && !isMinimized,
                        hideAllChromeForPip = hideAllChromeForPip,
                        isFullscreen = isFullscreen,
                        seekFeedbackText = seekFeedbackText,
                        controller = controller,
                        onRequestPip = onRequestPip,
                        onOpenQualitySheet = {
                            controller.setTempSpeedBoost(false)
                            showQualitySheet = true
                        },
                        onOpenChaptersSheet = { showChaptersSheet = true },
                        onCopyErrorDetails = { err ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Lumen Error", err.toCopyableText(activeVideo.title, activeVideo.id)))
                            onShowToast("Copied error details")
                        },
                    )
                }

                // Brief "Resumed at MM:SS" pill with one-tap Start Over
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.resumeBannerPositionMs != null && !hideAllChromeForPip && !isMinimized,
                    enter = fadeIn(MotionTokens.enterTween(MotionTokens.CONTENT_MS)),
                    exit = fadeOut(MotionTokens.exitTween(MotionTokens.CONTENT_EXIT_MS)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, bottom = if (showControls) 56.dp else 12.dp),
                ) {
                    state.resumeBannerPositionMs?.let { resumedMs ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.84f),
                            border = BorderStroke(0.5.dp, extras.glassHairline),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            ) {
                                Text(
                                    text = "Resumed at ${FormatUtils.formatDurationMs(resumedMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                                TextButton(
                                    onClick = { controller.startOverActiveVideo() },
                                    modifier = Modifier.testTag("resume_start_over_button"),
                                ) {
                                    Text("Start Over", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            if (!isFullscreen) {
                LazyColumn(
                    state = queueListState,
                    userScrollEnabled = !dragController.isActive,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .pointerInput(Unit) {
                            val touchSlop = viewConfiguration.touchSlop
                            val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                val trackedPointerId = down.id
                                val startPos = down.position
                                var lastPos = startPos

                                // Wait up to longPressTimeoutMillis on Initial pass.
                                // Abort immediately if drift exceeds touchSlop (H or V) or pointer lifts,
                                // keeping normal/slow scrolling and quick taps 100% unconsumed.
                                val abortedEarly = withTimeoutOrNull(longPressTimeoutMs) {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == trackedPointerId }
                                        if (change == null || !change.pressed) {
                                            return@withTimeoutOrNull true
                                        }
                                        val dx = kotlin.math.abs(change.position.x - startPos.x)
                                        val dy = kotlin.math.abs(change.position.y - startPos.y)
                                        if (dx > touchSlop || dy > touchSlop) {
                                            return@withTimeoutOrNull true
                                        }
                                        lastPos = change.position
                                    }
                                    @Suppress("UNREACHABLE_CODE")
                                    true
                                }

                                if (abortedEarly != null) return@awaitEachGesture

                                val dragStarted = dragController.startDrag(
                                    scope = scope,
                                    authoritativeEntries = latestAuthoritativeEntries,
                                    authoritativePlayingIndex = latestAuthoritativePlayingIndex,
                                    pointerX = startPos.x,
                                    pointerY = startPos.y,
                                    containerWidthPx = size.width.toFloat(),
                                    excludeTrailingWidthPx = latestExcludeTrailingWidthPx,
                                    edgeScrollThresholdPx = edgeScrollThresholdPx,
                                    maxEdgeScrollSpeedPxPerSec = maxEdgeScrollSpeedPxPerSec,
                                    haptic = haptic,
                                )
                                if (!dragStarted) return@awaitEachGesture

                                var liftedCleanly = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == trackedPointerId }
                                            ?: break
                                        val currentPos = change.position
                                        val deltaY = currentPos.y - lastPos.y
                                        lastPos = currentPos
                                        // Consume on Initial pass so LazyColumn scrolling and row
                                        // Surface click handlers never hijack drag or fire cancel.
                                        change.consume()

                                        if (!change.pressed) {
                                            liftedCleanly = true
                                            break
                                        }
                                        if (dragController.isDragging && deltaY != 0f) {
                                            dragController.onDrag(
                                                pointerY = currentPos.y,
                                                deltaY = deltaY,
                                                edgeArmThresholdPx = edgeArmThresholdPx,
                                                haptic = haptic,
                                            )
                                        }
                                    }
                                } finally {
                                    if (liftedCleanly) {
                                        dragController.finishDrag(
                                            scope = scope,
                                            latestAuthoritativeIdsProvider = { latestAuthoritativeEntryIds },
                                        ) { from, to ->
                                            controller.moveQueueItem(from, to)
                                        }
                                    } else if (dragController.isDragging) {
                                        dragController.cancelDrag(scope, reason = "pointer_interrupted")
                                    }
                                }
                            }
                        },
                    contentPadding = PaddingValues(
                        start = 0.dp,
                        end = 0.dp,
                        top = 10.dp,
                        bottom = 36.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "watch_meta", contentType = "meta") {
                        VideoMetaTitleBlock(
                            activeVideo = activeVideo,
                            state = state,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    item(key = "watch_channel", contentType = "channel") {
                        VideoChannelBar(
                            activeVideo = activeVideo,
                            subscriberCount = state.subscriberCount,
                            isSubscribed = state.isActiveChannelSubscribed,
                            onOpenChannel = onOpenChannel,
                            onToggleSubscribe = { controller.toggleSubscribeActiveChannel() },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    item(key = "watch_actions", contentType = "actions") {
                        VideoActionPillsRow(
                            context = context,
                            activeVideo = activeVideo,
                            state = state,
                            controller = controller,
                            onOpenDownloadPicker = { showDownloadPicker = true },
                            onOpenPlaylistPicker = { showPlaylistPicker = true },
                            onOpenQualitySheet = { showQualitySheet = true },
                        )
                    }
                    item(key = "watch_expanders", contentType = "expanders") {
                        VideoExpandersBlock(
                            state = state,
                            showDescription = showDescription,
                            onToggleDescription = { showDescription = !showDescription },
                            onOpenComments = {
                                controller.loadCommentsIfNeeded()
                                showCommentsSheet = true
                            },
                            onOpenChapters = { showChaptersSheet = true },
                            onSeekToMs = { ms -> controller.seekTo(ms) },
                            onCopyDescription = { onShowToast("Copied description") },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    item(key = "watch_queue_header", contentType = "queue_header") {
                        QueueHeaderRow(
                            scope = state.scope,
                            isShuffleEnabled = state.isShuffleEnabled,
                            repeatMode = state.repeatMode,
                            canSaveAsPlaylist = state.queue.isNotEmpty(),
                            onSaveQueueAsPlaylist = { showSaveQueueDialog = true },
                            onToggleShuffle = { controller.toggleShuffle() },
                            onCycleRepeat = { controller.cycleRepeatMode() },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    itemsIndexed(
                        items = displayEntries,
                        key = { _, entry -> entry.queueEntryId },
                        contentType = { _, _ -> "queue_row" },
                    ) { index, entry ->
                        val item = entry.video
                        val isRowElevated = dragController.isRowElevated(entry.queueEntryId)
                        QueueVideoRow(
                            item = item,
                            isCurrent = index == displayPlayingIndex,
                            isPast = index < displayPlayingIndex,
                            isPlaying = state.isPlaying,
                            isElevated = isRowElevated,
                            useOpaqueRestingBacking = dragController.isActive,
                            dragOffsetYProvider = { dragController.dragOffsetFor(entry.queueEntryId) },
                            liftProgressProvider = { dragController.liftProgressFor(entry.queueEntryId) },
                            onTrailingExcludeWidthMeasured = { measured ->
                                if (measured > 0f) measuredTrailingExcludeWidthPx = measured
                            },
                            onSelect = {
                                if (!dragController.isActive) {
                                    controller.playQueueIndex(index)
                                }
                            },
                            onChannelClick = if (item.channelUrl.isNotBlank()) {
                                {
                                    if (!dragController.isActive) onOpenChannel(item.channelUrl)
                                }
                            } else null,
                            onRemove = {
                                if (!dragController.isActive) {
                                    val anchorIdx = queueListState.firstVisibleItemIndex
                                    val anchorOff = queueListState.firstVisibleItemScrollOffset
                                    val visibleSlots = queueListState.layoutInfo.visibleItemsInfo.map {
                                        QueueVisibleSlot(it.index, it.key, it.contentType)
                                    }
                                    val headerCount = QueueDragMath.resolveDynamicHeaderCount(
                                        visibleSlots = visibleSlots,
                                        queueEntryIds = authoritativeEntryIds,
                                        fallbackHeaderCount = QUEUE_HEADER_ITEM_COUNT,
                                    )
                                    val removedListIdx = headerCount + index
                                    val newTotalItems = (headerCount + authoritativeEntries.size - 1).coerceAtLeast(0)
                                    val (safeIdx, safeOff) = QueueDragMath.computeRemovalAnchor(
                                        removedListIndex = removedListIdx,
                                        anchorIndex = anchorIdx,
                                        anchorOffset = anchorOff,
                                        newTotalItems = newTotalItems,
                                    )
                                    if (BuildConfig.DEBUG) {
                                        android.util.Log.d(
                                            "QueueReorder",
                                            "remove idx=$index headerCount=$headerCount anchorBefore=$anchorIdx:$anchorOff " +
                                                "anchorAfter=$safeIdx:$safeOff newTotal=$newTotalItems",
                                        )
                                    }
                                    controller.removeQueueItem(index)
                                    queueListState.requestScrollToItem(safeIdx, safeOff)
                                }
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .animateItem(
                                    fadeInSpec = null,
                                    fadeOutSpec = null,
                                    placementSpec = if (isRowElevated || dragController.isAwaitingHandoff) {
                                        null
                                    } else {
                                        MotionTokens.SmoothIntOffsetSpring
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }

    if (showQualitySheet) {
        QualitySettingsSheet(
            state = state,
            controller = controller,
            onToggleSkipSilence = onToggleSkipSilence,
            onToggleLoudnessNorm = onToggleLoudnessNorm,
            onDismiss = { showQualitySheet = false },
        )
    }
    if (showChaptersSheet) {
        ChaptersSheet(state = state, controller = controller, onDismiss = { showChaptersSheet = false })
    }
    if (showCommentsSheet) {
        CommentsSheet(state = state, controller = controller, onDismiss = { showCommentsSheet = false })
    }
    if (showDownloadPicker) {
        DownloadQualityDialog(
            activeVideo = activeVideo,
            onRequestDownload = onRequestDownload,
            onDismiss = { showDownloadPicker = false },
        )
    }
    if (showPlaylistPicker) {
        val memberIds = playlistMembershipByVideo[activeVideo.id].orEmpty()
        MultiPlaylistPickerSheet(
            title = "Save to Playlist",
            playlists = playlists,
            containingPlaylistIds = memberIds,
            onToggleMembership = { pl, add ->
                onToggleVideoInPlaylist(pl.id, pl.name, activeVideo, add)
            },
            onCreateAndAdd = { name ->
                onCreatePlaylistWithVideo(name, "", activeVideo)
            },
            onDismiss = { showPlaylistPicker = false },
        )
    }
    if (showSaveQueueDialog) {
        PlaylistEditDialog(
            dialogTitle = "Save Up Next as Playlist",
            confirmLabel = "Save",
            initialName = "${activeVideo.title.take(28)} Queue",
            onConfirm = { name, desc ->
                onSaveQueueAsPlaylist(name, desc)
            },
            onDismiss = { showSaveQueueDialog = false },
        )
    }
}
