package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.theme.FixedIconSwap
import com.example.ui.theme.MotionTokens
import com.example.ui.theme.sponsorSegmentColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.FormatUtils
import com.example.model.PlaybackProgress
import com.example.model.PlayerSheetState
import com.example.model.SponsorSegment
import com.example.model.StreamErrorInfo
import com.example.playback.PlaybackController
import com.example.playback.PlaybackUiState
import com.example.playback.SponsorBlockController
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun BoxScope.PlayerControlsOverlay(
    state: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    showControls: Boolean,
    hideAllChromeForPip: Boolean,
    isFullscreen: Boolean,
    seekFeedbackText: String?,
    controller: PlaybackController,
    onRequestPip: () -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenChaptersSheet: () -> Unit,
    onCopyErrorDetails: (StreamErrorInfo) -> Unit,
) {
    val activeVideo = state.activeVideo ?: return

    if ((state.isBuffering || state.isLoadingStream || state.isRetryingStream) && state.streamError == null) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(38.dp),
            )
            state.retryStatusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    // 2× Speed Boost Pill
    AnimatedVisibility(
        visible = state.isTempSpeedBoostActive && !hideAllChromeForPip,
        enter = fadeIn(MotionTokens.enterTween(MotionTokens.MICRO_MS)),
        exit = fadeOut(MotionTokens.exitTween(MotionTokens.MICRO_EXIT_MS)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.78f),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        ) {
            Text(
                text = "2× Speed",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }

    // Double-tap seek feedback
    AnimatedVisibility(
        visible = seekFeedbackText != null && !hideAllChromeForPip,
        enter = fadeIn(MotionTokens.enterTween(MotionTokens.MICRO_MS)),
        exit = fadeOut(MotionTokens.exitTween(MotionTokens.MICRO_EXIT_MS)),
        modifier = Modifier.align(Alignment.Center),
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.72f),
        ) {
            Text(
                text = seekFeedbackText.orEmpty(),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
            )
        }
    }

    // SponsorBlock "Jump to Highlight" pill (isolated composable so 1s ticks only recompose the pill)
    val upcomingHighlights = remember(state.sponsorSegments, state.dismissedHighlightUuids) {
        state.sponsorSegments
            .filter {
                it.category == SponsorBlockController.CATEGORY_HIGHLIGHT &&
                    it.uuid !in state.dismissedHighlightUuids
            }
            .sortedBy { it.startMs }
    }
    if (upcomingHighlights.isNotEmpty() && !hideAllChromeForPip && state.skipUndo == null) {
        SponsorBlockHighlightPill(
            videoId = activeVideo.id,
            highlights = upcomingHighlights,
            progressFlow = progressFlow,
            onJump = { controller.jumpToHighlight(it) },
            onDismiss = { controller.dismissHighlight(it.uuid) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 86.dp),
        )
    }

    // SponsorBlock auto-skip toast + color dot + Undo + Dismiss
    state.skipUndo?.let { undo ->
        if (!hideAllChromeForPip) {
            val segColor = sponsorSegmentColor(undo.segment.category)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.86f),
                border = BorderStroke(0.5.dp, segColor.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 86.dp)
                    .testTag("sponsorblock_skip_undo_pill"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(segColor),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Skipped ${undo.segment.displayName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                    TextButton(
                        onClick = { controller.undoLastSponsorSkip() },
                        modifier = Modifier.testTag("sponsorblock_undo_button"),
                    ) {
                        Text(
                            text = "Undo",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(
                        onClick = { controller.dismissSkipUndo() },
                        modifier = Modifier.testTag("sponsorblock_undo_dismiss_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss skip notification",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }

    // Actionable In-Player Error Overlay
    state.streamError?.let { errorInfo ->
        if (!hideAllChromeForPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.86f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = errorInfo.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val diagParts = buildList {
                        if (errorInfo.errorCodeName.isNotBlank()) add(errorInfo.errorCodeName)
                        if (errorInfo.httpStatus != null) add("HTTP ${errorInfo.httpStatus}")
                        if (errorInfo.codecInfo.isNotBlank()) add(errorInfo.codecInfo)
                    }.joinToString(" · ")
                    if (diagParts.isNotBlank()) {
                        Text(
                            text = diagParts,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { controller.retryActiveVideo(forceFreshExtract = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        }
                        if (!errorInfo.isPlayabilityRestriction) {
                            OutlinedButton(
                                onClick = { controller.retryActiveVideo(forceFreshExtract = true, forceH264 = true) },
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.4f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("H.264", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { controller.retryActiveVideo(forceFreshExtract = true, forceAudioOnly = true) }) {
                                Icon(Icons.Outlined.Headphones, contentDescription = "Audio Only", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        IconButton(onClick = { onCopyErrorDetails(errorInfo) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy error details", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            return
        }
    }

    // Standard Controls Chrome (auto-hidden before PiP shrink via hideAllChromeForPip)
    AnimatedVisibility(
        visible = showControls && !hideAllChromeForPip,
        enter = fadeIn(MotionTokens.enterTween(MotionTokens.CONTENT_MS)),
        exit = fadeOut(MotionTokens.exitTween(MotionTokens.CONTENT_EXIT_MS)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.62f),
                            Color.Black.copy(alpha = 0.18f),
                            Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .then(if (isFullscreen) Modifier.statusBarsPadding() else Modifier)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (isFullscreen) controller.setSheetState(PlayerSheetState.EXPANDED)
                        else controller.minimizePlayer()
                    },
                    modifier = Modifier.testTag("player_minimize_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = "Minimize",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (state.availableSubtitles.isNotEmpty()) {
                    IconButton(onClick = { controller.toggleSubtitles() }) {
                        FixedIconSwap(
                            targetState = state.subtitlesEnabled,
                            boxSize = 24.dp,
                            label = "captions_toggle_icon",
                        ) { enabled ->
                            Icon(
                                imageVector = Icons.Outlined.ClosedCaption,
                                contentDescription = "Toggle captions",
                                tint = if (enabled) MaterialTheme.colorScheme.primary else Color.White,
                            )
                        }
                    }
                }
                if (state.isPipEnabled) {
                    IconButton(
                        onClick = onRequestPip,
                        modifier = Modifier.testTag("player_pip_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureInPictureAlt,
                            contentDescription = "Picture in Picture",
                            tint = Color.White,
                        )
                    }
                }
                IconButton(onClick = onOpenQualitySheet) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = "Quality and playback settings",
                        tint = Color.White,
                    )
                }
            }

            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { controller.skipToPrevious() }) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Surface(
                    onClick = { controller.togglePlayPause() },
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .size(58.dp)
                        .testTag("player_play_pause_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FixedIconSwap(
                            targetState = state.isPlaying,
                            boxSize = 36.dp,
                            label = "player_play_pause_icon",
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                }
                IconButton(onClick = { controller.skipToNext() }) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

            PlaybackScrubber(
                videoId = activeVideo.id,
                progressFlow = progressFlow,
                chapters = state.chapters,
                sponsorSegments = state.sponsorSegments,
                playbackSpeed = state.activePlaybackSpeed,
                horizontalSeekPadding = if (isFullscreen) 24.dp else 16.dp,
                onSeekFinished = { controller.seekTo(it) },
                onOpenChapters = if (state.chapters.isNotEmpty()) onOpenChaptersSheet else null,
                trailingAction = {
                    IconButton(
                        onClick = {
                            controller.setSheetState(
                                if (isFullscreen) PlayerSheetState.EXPANDED else PlayerSheetState.FULLSCREEN,
                            )
                        },
                        modifier = Modifier.testTag("player_fullscreen_toggle"),
                    ) {
                        FixedIconSwap(
                            targetState = isFullscreen,
                            boxSize = 24.dp,
                            label = "player_fullscreen_icon",
                        ) { full ->
                            Icon(
                                imageVector = if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (full) "Exit fullscreen" else "Fullscreen",
                                tint = Color.White,
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                    .padding(bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun SponsorBlockHighlightPill(
    videoId: String,
    highlights: List<SponsorSegment>,
    progressFlow: StateFlow<PlaybackProgress>,
    onJump: (SponsorSegment) -> Unit,
    onDismiss: (SponsorSegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val positionSec by remember(progressFlow, videoId) {
        progressFlow
            .map { if (it.videoId == videoId) it.positionMs / 1000L else 0L }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = 0L)
    val activeHighlight = remember(highlights, positionSec) {
        highlights.firstOrNull { (positionSec * 1000L) < it.startMs }
    } ?: return

    val highlightColor = sponsorSegmentColor(activeHighlight.category)
    val timeLabel = FormatUtils.formatDuration((activeHighlight.startMs / 1000L).coerceAtLeast(0L))
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.84f),
        border = BorderStroke(0.5.dp, highlightColor.copy(alpha = 0.65f)),
        modifier = modifier.testTag("sponsorblock_highlight_pill"),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = highlightColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Highlight · $timeLabel",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = Color.White,
            )
            TextButton(
                onClick = { onJump(activeHighlight) },
                modifier = Modifier.testTag("sponsorblock_jump_highlight_button"),
            ) {
                Text(
                    text = "Jump",
                    color = highlightColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            IconButton(
                onClick = { onDismiss(activeHighlight) },
                modifier = Modifier.testTag("sponsorblock_dismiss_highlight_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss highlight",
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
