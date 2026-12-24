package com.example.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.PlaybackProgress
import com.example.model.VideoItem
import com.example.ui.components.LumenArtworkImage
import com.example.ui.theme.FixedIconSwap
import com.example.ui.theme.LocalLumenExtras
import com.example.ui.theme.MotionTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating frosted-glass Mini-Player (ZERO foreground blur—layered translucent scrim + 0.5dp hairline).
 * Gestures:
 * - Tap thumbnail/text -> expand Watch Sheet
 * - Swipe left/right -> skip Next / Previous with smooth draw-phase horizontal feedback
 * - Swipe down (or tap ×) -> dismiss playback cleanly
 * Strictly renders a crisp cached thumbnail inside the rounded 16:9 box so SurfaceView never bleeds.
 */
@Composable
fun MiniPlayerBar(
    video: VideoItem,
    isPlaying: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalLumenExtras.current
    val progress by progressFlow.collectAsStateWithLifecycle()
    val rawFraction = if (progress.videoId == video.id && progress.durationMs > 0L) {
        (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animFrac by animateFloatAsState(targetValue = rawFraction, label = "mini_progress")

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val settleX = remember { Animatable(0f) }
    val settleY = remember { Animatable(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val swipeThresholdPx = with(density) { 80.dp.toPx() }
    val dismissThresholdPx = with(density) { 54.dp.toPx() }

    val latestNext by rememberUpdatedState(onSkipNext)
    val latestPrev by rememberUpdatedState(onSkipPrevious)
    val latestClose by rememberUpdatedState(onClose)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .graphicsLayer {
                val tx = if (isDragging) dragX else settleX.value
                val ty = if (isDragging) dragY else settleY.value
                translationX = tx
                translationY = ty
                alpha = (1f - (ty / (dismissThresholdPx * 2f)).coerceIn(0f, 0.7f))
            }
            .pointerInput(video.id) {
                val slopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    val startPos = down.position
                    var axis = 0 // 0=undecided, 1=horizontal, 2=vertical-down

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                val dx = dragX
                                val dy = dragY
                                isDragging = false
                                settleJob?.cancel()
                                when (axis) {
                                    1 -> {
                                        if (dx <= -swipeThresholdPx) latestNext()
                                        else if (dx >= swipeThresholdPx) latestPrev()
                                        dragX = 0f
                                        dragY = 0f
                                        settleJob = scope.launch {
                                            settleX.snapTo(dx)
                                            settleX.animateTo(
                                                0f,
                                                MotionTokens.SettleSpring,
                                            )
                                        }
                                    }
                                    2 -> {
                                        if (dy >= dismissThresholdPx) {
                                            dragX = 0f
                                            dragY = 0f
                                            latestClose()
                                        } else {
                                            dragX = 0f
                                            dragY = 0f
                                            settleJob = scope.launch {
                                                settleY.snapTo(dy)
                                                settleY.animateTo(
                                                    0f,
                                                    MotionTokens.SettleSpring,
                                                )
                                            }
                                        }
                                    }
                                }
                                break
                            }
                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            if (axis == 0) {
                                if (abs(dx) > slopPx && abs(dx) > abs(dy)) {
                                    axis = 1
                                    settleJob?.cancel()
                                    isDragging = true
                                    dragX = dx * 0.85f
                                    dragY = 0f
                                    change.consume()
                                } else if (dy > slopPx && dy > abs(dx)) {
                                    axis = 2
                                    settleJob?.cancel()
                                    isDragging = true
                                    dragX = 0f
                                    dragY = dy.coerceAtLeast(0f)
                                    change.consume()
                                }
                            } else if (axis == 1) {
                                change.consume()
                                dragX = dx * 0.85f
                            } else if (axis == 2) {
                                change.consume()
                                dragY = dy.coerceAtLeast(0f)
                            }
                        }
                    } finally {
                        if (isDragging) {
                            val releaseX = dragX
                            val releaseY = dragY
                            isDragging = false
                            dragX = 0f
                            dragY = 0f
                            settleJob?.cancel()
                            settleJob = scope.launch {
                                settleX.snapTo(releaseX)
                                settleY.snapTo(releaseY)
                                launch {
                                    settleX.animateTo(0f, MotionTokens.SettleSpring)
                                }
                                launch {
                                    settleY.animateTo(0f, MotionTokens.SettleSpring)
                                }
                            }
                        }
                    }
                }
            }
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar"),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(0.5.dp, extras.glassHairline),
        shadowElevation = 10.dp,
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        extras.glassScrim.copy(alpha = 0.94f),
                        extras.glassScrim.copy(alpha = 0.98f),
                    ),
                ),
            ),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(92.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp)),
                    ) {
                        LumenArtworkImage(
                            url = video.thumbnailUrl,
                            videoId = video.id,
                            localPath = video.localThumbnailPath,
                            contentDescription = video.title,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = video.channelName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag("mini_player_play_pause"),
                    ) {
                        FixedIconSwap(
                            targetState = isPlaying,
                            boxSize = 28.dp,
                            label = "mini_play_pause_icon",
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("mini_player_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close player",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                // Crisp thin crimson progress edge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animFrac)
                            .height(2.5.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}
