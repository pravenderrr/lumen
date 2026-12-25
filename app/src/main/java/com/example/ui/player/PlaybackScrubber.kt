package com.example.ui.player

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ChapterItem
import com.example.model.FormatUtils
import com.example.model.PlaybackProgress
import com.example.model.SponsorSegment
import com.example.ui.theme.sponsorSegmentColor
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * YouTube-style stacked full-width Canvas scrubber isolated per videoId.
 *
 * Frame interpolation (`withFrameNanos`) updates a FloatState read ONLY inside `Canvas.onDraw`
 * and layout-phase offsets so 60–120 fps motion never recomposes timestamp text or parent overlays.
 * Formatted timestamp `Text` strictly updates at 1-second granularity (`positionMs / 1000L`).
 */
@Composable
fun PlaybackScrubber(
    videoId: String,
    progressFlow: StateFlow<PlaybackProgress>,
    chapters: List<ChapterItem>,
    sponsorSegments: List<SponsorSegment>,
    playbackSpeed: Float,
    showTimestamps: Boolean = true,
    horizontalSeekPadding: Dp = 16.dp,
    onSeekFinished: (Long) -> Unit,
    onOpenChapters: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    key(videoId) {
        val progress by progressFlow.collectAsStateWithLifecycle()
        val lifecycleOwner = LocalLifecycleOwner.current

        val matchesActive = progress.videoId == videoId
        val durationMs = if (matchesActive) progress.durationMs.coerceAtLeast(0L) else 0L
        val bufferedMs = if (matchesActive) progress.bufferedPositionMs.coerceAtLeast(0L) else 0L
        val basePositionMs = if (matchesActive) progress.positionMs.coerceAtLeast(0L) else 0L

        // Read strictly inside Canvas.onDraw (and drag bubble offset lambda) — zero parent recomposition per frame.
        val displayFractionState = remember { mutableFloatStateOf(0f) }
        val dragFractionState = remember { mutableFloatStateOf(0f) }

        var isDragging by remember { mutableStateOf(false) }
        // Integer-second state so timestamp & chapter Text only recompose once per second.
        var displaySecond by remember { mutableLongStateOf(0L) }
        var dragPreviewSecond by remember { mutableLongStateOf(0L) }

        // Snap cleanly to 0 when switching videos.
        LaunchedEffect(videoId) {
            displayFractionState.floatValue = 0f
            dragFractionState.floatValue = 0f
            displaySecond = 0L
            dragPreviewSecond = 0L
            isDragging = false
        }

        // Smooth draw-phase interpolation gated strictly on RESUMED + playing + !buffering + !dragging.
        LaunchedEffect(
            videoId,
            basePositionMs,
            durationMs,
            progress.isPlaying,
            progress.isBuffering,
            isDragging,
            playbackSpeed,
        ) {
            if (isDragging || durationMs <= 0L) return@LaunchedEffect
            if (!progress.isPlaying || progress.isBuffering) {
                displayFractionState.floatValue = (basePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val sec = basePositionMs / 1000L
                if (sec != displaySecond) displaySecond = sec
                return@LaunchedEffect
            }
            while (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                withFrameNanos {
                    val elapsed = (SystemClock.elapsedRealtime() - progress.positionTimestampMs).coerceAtLeast(0L)
                    val interpolated = (basePositionMs + (elapsed * playbackSpeed).toLong()).coerceIn(0L, durationMs)
                    displayFractionState.floatValue = (interpolated.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    val sec = interpolated / 1000L
                    if (sec != displaySecond) displaySecond = sec
                }
            }
        }

        val shownSecond = if (isDragging) dragPreviewSecond else displaySecond
        val shownPositionMs = (shownSecond * 1000L).coerceIn(0L, durationMs.coerceAtLeast(0L))
        val bufferedFraction = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

        val activeChapter = remember(chapters, shownSecond) {
            chapters.lastOrNull { it.startMs <= shownPositionMs }?.title.orEmpty()
        }

        val primaryColor = MaterialTheme.colorScheme.primary
        val trackBg = Color.White.copy(alpha = 0.25f)
        val bufferColor = Color.White.copy(alpha = 0.45f)
        val density = LocalDensity.current

        Column(modifier = modifier.fillMaxWidth()) {
            // Floating seek preview bubble shown strictly while dragging
            if (isDragging && durationMs > 0L) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalSeekPadding)
                        .padding(bottom = 4.dp),
                ) {
                    val maxWidthPx = with(density) { maxWidth.toPx() }
                    var bubbleWidthPx by remember { mutableIntStateOf(0) }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.86f),
                        border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .onSizeChanged { bubbleWidthPx = it.width }
                            .offset {
                                val targetCenter = maxWidthPx * dragFractionState.floatValue
                                val clampedX = (targetCenter - bubbleWidthPx / 2f)
                                    .coerceIn(0f, (maxWidthPx - bubbleWidthPx).coerceAtLeast(0f))
                                IntOffset(clampedX.roundToInt(), 0)
                            }
                            .testTag("seek_preview_bubble"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = FormatUtils.formatDurationMs(shownPositionMs),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                            )
                            if (activeChapter.isNotBlank()) {
                                Text(
                                    text = activeChapter,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Top row: tabular timestamps + optional clickable chapter chip on left, Fullscreen toggle on right
            if (showTimestamps || trailingAction != null) {
                val trailingPad = if (trailingAction != null) {
                    (horizontalSeekPadding - 12.dp).coerceAtLeast(0.dp)
                } else {
                    horizontalSeekPadding
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = horizontalSeekPadding, end = trailingPad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (showTimestamps) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = FormatUtils.formatDurationMs(shownPositionMs),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    modifier = Modifier.testTag("player_current_time"),
                                )
                                Text(
                                    text = " / ${FormatUtils.formatDurationMs(durationMs)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = Color.White.copy(alpha = 0.70f),
                                    maxLines = 1,
                                    modifier = Modifier.testTag("player_duration_time"),
                                )
                            }
                            if (activeChapter.isNotBlank()) {
                                val chapterClickable = onOpenChapters != null && chapters.isNotEmpty()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .then(
                                            if (chapterClickable) {
                                                Modifier
                                                    .clickable(onClick = onOpenChapters!!)
                                                    .heightIn(min = 32.dp)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 4.dp)
                                        .weight(1f, fill = false),
                                ) {
                                    Text(
                                        text = "• $activeChapter",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (chapterClickable) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = "Open chapters",
                                            tint = Color.White.copy(alpha = 0.78f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f))
                    }
                    trailingAction?.invoke()
                }
            }

            // Bottom row: full-width seek bar with subtle horizontal inset so thumb never clips
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalSeekPadding)
                    .height(28.dp)
                    .testTag("playback_scrubber")
                    .pointerInput(videoId, durationMs) {
                        detectTapGestures { offset ->
                            if (durationMs <= 0L || size.width <= 0) return@detectTapGestures
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val targetMs = (frac * durationMs).toLong()
                            displayFractionState.floatValue = frac
                            displaySecond = targetMs / 1000L
                            onSeekFinished(targetMs)
                        }
                    }
                    .pointerInput(videoId, durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (durationMs <= 0L || size.width <= 0) return@detectHorizontalDragGestures
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                isDragging = true
                                dragFractionState.floatValue = frac
                                dragPreviewSecond = ((frac * durationMs).toLong()) / 1000L
                            },
                            onHorizontalDrag = { change, _ ->
                                if (durationMs <= 0L || size.width <= 0) return@detectHorizontalDragGestures
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                dragFractionState.floatValue = frac
                                val sec = ((frac * durationMs).toLong()) / 1000L
                                if (sec != dragPreviewSecond) dragPreviewSecond = sec
                            },
                            onDragEnd = {
                                if (isDragging && durationMs > 0L) {
                                    val finalFrac = dragFractionState.floatValue
                                    val targetMs = (finalFrac * durationMs).toLong()
                                    displayFractionState.floatValue = finalFrac
                                    displaySecond = targetMs / 1000L
                                    onSeekFinished(targetMs)
                                }
                                isDragging = false
                            },
                            onDragCancel = { isDragging = false },
                        )
                    },
            ) {
                val trackHeight = if (isDragging) 5.dp.toPx() else 2.8.dp.toPx()
                val centerY = size.height / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                // Base faint white track
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner,
                )

                // Buffered track
                if (bufferedFraction > 0f) {
                    drawRoundRect(
                        color = bufferColor,
                        topLeft = Offset(0f, centerY - trackHeight / 2f),
                        size = Size(size.width * bufferedFraction, trackHeight),
                        cornerRadius = corner,
                    )
                }

                // SponsorBlock segment markers
                if (durationMs > 0L) {
                    for (seg in sponsorSegments) {
                        val sFrac = (seg.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        val eFrac = (seg.endMs.toFloat() / durationMs.toFloat()).coerceIn(sFrac, 1f)
                        val x = size.width * sFrac
                        val w = (size.width * (eFrac - sFrac)).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            color = sponsorSegmentColor(seg.category).copy(alpha = 0.9f),
                            topLeft = Offset(x, centerY - trackHeight / 2f),
                            size = Size(w, trackHeight),
                            cornerRadius = corner,
                        )
                    }
                }

                // Played crimson fill (reads FloatState strictly in draw phase)
                val activeFrac = if (isDragging) dragFractionState.floatValue else displayFractionState.floatValue
                val playedWidth = (size.width * activeFrac).coerceIn(0f, size.width)
                drawRoundRect(
                    color = primaryColor,
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(playedWidth, trackHeight),
                    cornerRadius = corner,
                )

                // Chapter gap dividers
                if (durationMs > 0L && chapters.size > 1) {
                    for (chapter in chapters.drop(1)) {
                        val frac = (chapter.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        val x = size.width * frac
                        drawRect(
                            color = Color.Black.copy(alpha = 0.85f),
                            topLeft = Offset(x - 1.dp.toPx(), centerY - trackHeight * 0.7f),
                            size = Size(2.dp.toPx(), trackHeight * 1.4f),
                        )
                    }
                }

                // Crisp circular thumb dot (12.dp resting, 16.dp while dragging)
                drawCircle(
                    color = primaryColor,
                    radius = if (isDragging) 8.dp.toPx() else 6.dp.toPx(),
                    center = Offset(playedWidth, centerY),
                )
            }
        }
    }
}
