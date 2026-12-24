package com.example.ui.player

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * Isolated zero-lag Canvas scrubber keyed strictly by videoId.
 * Consumes StateFlow<PlaybackProgress> locally so 120ms progress ticks NEVER recompose
 * the video surface, controls, comments, or Up Next queue.
 */
@Composable
fun PlaybackScrubber(
    videoId: String,
    progressFlow: StateFlow<PlaybackProgress>,
    chapters: List<ChapterItem>,
    sponsorSegments: List<SponsorSegment>,
    playbackSpeed: Float,
    showTimestamps: Boolean = true,
    onSeekFinished: (Long) -> Unit,
    onOpenChapters: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    key(videoId) {
        val progress by progressFlow.collectAsStateWithLifecycle()
        val lifecycleOwner = LocalLifecycleOwner.current

        val matchesActive = progress.videoId == videoId
        val durationMs = if (matchesActive) progress.durationMs.coerceAtLeast(0L) else 0L
        val bufferedMs = if (matchesActive) progress.bufferedPositionMs.coerceAtLeast(0L) else 0L
        val basePositionMs = if (matchesActive) progress.positionMs.coerceAtLeast(0L) else 0L

        var isDragging by remember { mutableStateOf(false) }
        var dragFraction by remember { mutableFloatStateOf(0f) }
        var displayFraction by remember { mutableFloatStateOf(0f) }

        // Snap immediately to 0f when switching videos
        LaunchedEffect(videoId) {
            displayFraction = 0f
            dragFraction = 0f
            isDragging = false
        }

        // Smooth draw-phase frame interpolation gated strictly on RESUMED + playing + !buffering + !dragging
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
                displayFraction = (basePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                return@LaunchedEffect
            }
            while (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                withFrameNanos {
                    val elapsed = (SystemClock.elapsedRealtime() - progress.positionTimestampMs).coerceAtLeast(0L)
                    val interpolated = (basePositionMs + (elapsed * playbackSpeed).toLong()).coerceIn(0L, durationMs)
                    displayFraction = (interpolated.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                }
            }
        }

        val activeFraction = if (isDragging) dragFraction else displayFraction
        val activePositionMs = if (durationMs > 0L) (activeFraction * durationMs).toLong() else basePositionMs
        val bufferedFraction = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

        val activeChapter = remember(chapters, activePositionMs) {
            chapters.lastOrNull { it.startMs <= activePositionMs }?.title.orEmpty()
        }

        val primaryColor = MaterialTheme.colorScheme.primary
        val trackBg = Color.White.copy(alpha = 0.24f)
        val bufferColor = Color.White.copy(alpha = 0.42f)

        Column(modifier = modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .testTag("playback_scrubber")
                    .pointerInput(videoId, durationMs) {
                        detectTapGestures { offset ->
                            if (durationMs <= 0L || size.width <= 0) return@detectTapGestures
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            displayFraction = frac
                            onSeekFinished((frac * durationMs).toLong())
                        }
                    }
                    .pointerInput(videoId, durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (durationMs <= 0L || size.width <= 0) return@detectHorizontalDragGestures
                                isDragging = true
                                dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            },
                            onHorizontalDrag = { change, _ ->
                                if (durationMs <= 0L || size.width <= 0) return@detectHorizontalDragGestures
                                change.consume()
                                dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                if (isDragging && durationMs > 0L) {
                                    displayFraction = dragFraction
                                    onSeekFinished((dragFraction * durationMs).toLong())
                                }
                                isDragging = false
                            },
                            onDragCancel = { isDragging = false },
                        )
                    },
            ) {
                val trackHeight = if (isDragging) 5.dp.toPx() else 3.5.dp.toPx()
                val centerY = size.height / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                // Base track
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner,
                )

                // Buffer bar
                if (bufferedFraction > 0f) {
                    drawRoundRect(
                        color = bufferColor,
                        topLeft = Offset(0f, centerY - trackHeight / 2f),
                        size = Size(size.width * bufferedFraction, trackHeight),
                        cornerRadius = corner,
                    )
                }

                // SponsorBlock markers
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

                // Played crimson fill
                val playedWidth = (size.width * activeFraction).coerceIn(0f, size.width)
                drawRoundRect(
                    color = primaryColor,
                    topLeft = Offset(0f, centerY - trackHeight / 2f),
                    size = Size(playedWidth, trackHeight),
                    cornerRadius = corner,
                )

                // Chapter divider ticks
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

                // Scrubber thumb
                drawCircle(
                    color = primaryColor,
                    radius = if (isDragging) 8.dp.toPx() else 5.5.dp.toPx(),
                    center = Offset(playedWidth, centerY),
                )
            }

            if (showTimestamps) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "${FormatUtils.formatDurationMs(activePositionMs)} / ${FormatUtils.formatDurationMs(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                        )
                        if (activeChapter.isNotBlank()) {
                            Text(
                                text = "· $activeChapter",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onOpenChapters != null && chapters.isNotEmpty()) {
                        Text(
                            text = "Chapters",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .pointerInput(Unit) { detectTapGestures { onOpenChapters() } }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
