package com.example.ui.player

import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.SurfaceView
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.config.AppConfig
import com.example.ui.components.LumenArtworkImage
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Hosts a continuously mounted Media3 PlayerView (TextureView by default via lumen_player_view.xml)
 * with strict RESIZE_MODE_FIT aspect-ratio handling, Fullscreen-only zoom toggle, styled
 * SubtitleView, and guaranteed player detachment on release/dispose to prevent leaks.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurfaceHost(
    player: Player?,
    isAudioOnly: Boolean,
    thumbnailOverlayAlpha: () -> Float = { 0f },
    thumbnailUrl: String,
    videoId: String,
    localThumbnailPath: String?,
    isFullscreen: Boolean = false,
    isZoomToFill: Boolean = false,
    subtitlesEnabled: Boolean = false,
    showControls: Boolean = false,
    isMinimized: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.background(Color.Black)) {
        if (!isAudioOnly && player != null) {
            if (AppConfig.USE_TEXTURE_VIEW_PLAYER) {
                AndroidView(
                    factory = { ctx ->
                        val view = LayoutInflater.from(ctx)
                            .inflate(R.layout.lumen_player_view, null, false) as PlayerView
                        view.useController = false
                        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        configureSubtitleView(
                            playerView = view,
                            isFullscreen = isFullscreen,
                            showControls = showControls,
                            visible = subtitlesEnabled && !isMinimized,
                        )
                        view.player = player
                        view
                    },
                    update = { view ->
                        if (view.player !== player) {
                            view.player = player
                        }
                        val targetResize = if (isFullscreen && isZoomToFill) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        if (view.resizeMode != targetResize) {
                            view.resizeMode = targetResize
                        }
                        configureSubtitleView(
                            playerView = view,
                            isFullscreen = isFullscreen,
                            showControls = showControls,
                            visible = subtitlesEnabled && !isMinimized,
                        )
                    },
                    onRelease = { view ->
                        runCatching { view.player = null }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            runCatching { player.setVideoSurfaceView(this) }
                            tag = player
                        }
                    },
                    update = { surfaceView ->
                        if (surfaceView.tag !== player) {
                            runCatching { player.setVideoSurfaceView(surfaceView) }
                            surfaceView.tag = player
                        }
                    },
                    onRelease = { surfaceView ->
                        runCatching { player.clearVideoSurfaceView(surfaceView) }
                        surfaceView.tag = null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            LumenArtworkImage(
                url = thumbnailUrl,
                videoId = videoId,
                localPath = localThumbnailPath,
                contentDescription = "Video artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = thumbnailOverlayAlpha().coerceIn(0f, 1f)
                    },
            )
        } else {
            LumenArtworkImage(
                url = thumbnailUrl,
                videoId = videoId,
                localPath = localThumbnailPath,
                contentDescription = "Video artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun configureSubtitleView(
    playerView: PlayerView,
    isFullscreen: Boolean,
    showControls: Boolean,
    visible: Boolean,
) {
    // Sidecar SubtitleOverlay owns all caption rendering; keep native subtitleView strictly hidden/cleared.
    val subView = playerView.subtitleView ?: return
    subView.setCues(emptyList())
    subView.visibility = View.GONE
}

/**
 * Stationary video gesture host:
 * - Single tap toggles controls
 * - Double tap left/right seeks -10s / +10s
 * - Pinch zoom toggles zoom-to-fill strictly in Fullscreen
 * - Long-press 2× speed boost tracks exact pointerId on PointerEventPass.Final
 * - Slide down drives the shared expandProgress Animatable with VelocityTracker & try/finally settle
 */
@Composable
fun PlayerSurfaceWithGestures(
    videoId: String,
    isLocked: Boolean,
    isFullscreen: Boolean,
    isZoomToFill: Boolean,
    onToggleControls: () -> Unit,
    onDoubleTapSeek: (Long, String) -> Unit,
    onSetTempSpeedBoost: (Boolean) -> Unit,
    onResetTempSpeedBoost: () -> Unit,
    onToggleZoomToFill: () -> Unit,
    onMinimizeDragStart: () -> Unit,
    onMinimizeDragDelta: (Float) -> Unit,
    onMinimizeDragEnd: (totalDyPx: Float, velocityYPxPerSec: Float) -> Unit,
    onResetDragState: () -> Unit = {},
    doubleTapSeekSeconds: Int = 10,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val latestZoom by rememberUpdatedState(isZoomToFill)
    val latestFullscreen by rememberUpdatedState(isFullscreen)
    val latestResetBoost by rememberUpdatedState(onResetTempSpeedBoost)
    val latestSetBoost by rememberUpdatedState(onSetTempSpeedBoost)
    val latestDragStart by rememberUpdatedState(onMinimizeDragStart)
    val latestDragDelta by rememberUpdatedState(onMinimizeDragDelta)
    val latestDragEnd by rememberUpdatedState(onMinimizeDragEnd)
    val latestResetDrag by rememberUpdatedState(onResetDragState)
    val latestToggleControls by rememberUpdatedState(onToggleControls)
    val latestDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val latestToggleZoom by rememberUpdatedState(onToggleZoomToFill)
    val latestDoubleTapSeconds by rememberUpdatedState(doubleTapSeekSeconds.coerceIn(5, 30))
    val lifecycleOwner = LocalLifecycleOwner.current

    // Guaranteed cleanup on video change, dispose, and background/pause lifecycle transitions
    DisposableEffect(videoId, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                latestResetBoost()
                latestResetDrag()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            latestResetBoost()
            latestResetDrag()
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .pointerInput(videoId, isLocked, isFullscreen) {
                if (isLocked || !isFullscreen) return@pointerInput
                detectTransformGestures { _, _, zoom, _ ->
                    if (!latestFullscreen) return@detectTransformGestures
                    if (zoom > 1.15f && !latestZoom) latestToggleZoom()
                    else if (zoom < 0.85f && latestZoom) latestToggleZoom()
                }
            }
            .pointerInput(videoId, isLocked) {
                if (isLocked) return@pointerInput
                detectTapGestures(
                    onTap = { latestToggleControls() },
                    onDoubleTap = { offset ->
                        val secs = latestDoubleTapSeconds
                        val deltaMs = secs * 1000L
                        if (offset.x < size.width / 2f) {
                            latestDoubleTapSeek(-deltaMs, "−${secs}s")
                        } else {
                            latestDoubleTapSeek(deltaMs, "+${secs}s")
                        }
                    },
                )
            }
            .pointerInput(videoId, isLocked) {
                if (isLocked) return@pointerInput
                val longPressMs = viewConfiguration.longPressTimeoutMillis
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val startPos = down.position
                    var boostActivated = false
                    try {
                        val abortedEarly = withTimeoutOrNull(longPressMs) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                val tracked = event.changes.firstOrNull { it.id == pointerId }
                                if (tracked == null || !tracked.pressed) {
                                    return@withTimeoutOrNull true
                                }
                                if ((tracked.position - startPos).getDistance() > slopPx) {
                                    return@withTimeoutOrNull true
                                }
                            }
                        }
                        if (abortedEarly == null) {
                            boostActivated = true
                            latestSetBoost(true)
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                val tracked = event.changes.firstOrNull { it.id == pointerId }
                                if (tracked == null || !tracked.pressed) break
                            }
                        }
                    } finally {
                        if (boostActivated) latestSetBoost(false)
                    }
                }
            }
            .pointerInput(videoId, isLocked) {
                if (isLocked) return@pointerInput
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val startPos = down.position
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var dragging = false
                    var totalDy = 0f
                    var canceledByDirection = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            if (event.changes.count { it.pressed } > 1) {
                                if (dragging) {
                                    latestDragEnd(0f, 0f)
                                    dragging = false
                                }
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            if (!change.pressed) {
                                if (dragging) {
                                    val vy = velocityTracker.calculateVelocity().y
                                    latestDragEnd(totalDy, vy)
                                    dragging = false
                                }
                                break
                            }

                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y

                            if (!dragging) {
                                if (canceledByDirection) continue
                                if (abs(dx) > slopPx && abs(dx) > abs(dy)) {
                                    canceledByDirection = true
                                } else if (dy < -slopPx) {
                                    canceledByDirection = true
                                } else if (dy > slopPx && dy > abs(dx) * 1.1f) {
                                    dragging = true
                                    totalDy = dy
                                    latestSetBoost(false)
                                    latestDragStart()
                                    change.consume()
                                    latestDragDelta(totalDy.coerceAtLeast(0f))
                                }
                            } else {
                                val nextDy = (change.position.y - startPos.y).coerceAtLeast(0f)
                                totalDy = nextDy
                                change.consume()
                                latestDragDelta(nextDy)
                            }
                        }
                    } finally {
                        if (dragging) {
                            latestDragEnd(0f, 0f)
                        }
                    }
                }
            },
        content = content,
    )
}
