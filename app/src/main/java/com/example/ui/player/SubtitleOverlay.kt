package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.example.model.CaptionTextSize
import com.example.model.TimedCue
import com.example.playback.SidecarSubtitleParser
import com.example.ui.theme.MotionTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Zero-reload sidecar subtitle renderer placed directly above VideoSurfaceHost (TextureView)
 * and strictly below PlayerControlsOverlay/scrims.
 *
 * Isolates the ~120ms player.currentPosition ticker inside this composable so ticking captions
 * NEVER triggers recomposition of the Watch Sheet, controls, comments, or Up Next queue.
 */
@Composable
fun SubtitleOverlay(
    player: Player?,
    cues: List<TimedCue>,
    subtitlesEnabled: Boolean,
    captionTextSize: CaptionTextSize,
    showControls: Boolean,
    isFullscreen: Boolean,
    isMinimized: Boolean,
    hideForPip: Boolean,
    progressRevision: Long = 0L,
    modifier: Modifier = Modifier,
) {
    val maxEndPrefix = remember(cues) { SidecarSubtitleParser.buildMaxEndPrefix(cues) }
    var activeText by remember(cues, subtitlesEnabled) { mutableStateOf("") }

    LaunchedEffect(player, cues, maxEndPrefix, subtitlesEnabled, isMinimized, hideForPip, progressRevision) {
        if (!subtitlesEnabled || cues.isEmpty() || isMinimized || hideForPip || player == null) {
            activeText = ""
            return@LaunchedEffect
        }
        while (isActive) {
            val posMs = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            val matched = SidecarSubtitleParser.findActiveCues(cues, posMs, maxEndPrefix)
            val nextText = SidecarSubtitleParser.formatActiveCueText(matched)
            if (nextText != activeText) {
                activeText = nextText
            }
            val playing = runCatching { player.isPlaying }.getOrDefault(false)
            delay(if (playing) 120L else 220L)
        }
    }

    val targetBottomPadding = when {
        isFullscreen && showControls -> 84.dp
        isFullscreen -> 28.dp
        showControls -> 54.dp
        else -> 14.dp
    }
    val bottomPadding by animateDpAsState(
        targetValue = targetBottomPadding,
        animationSpec = MotionTokens.enterTween(MotionTokens.CONTENT_MS),
        label = "subtitle_bottom_pad",
    )

    val visible = subtitlesEnabled && !isMinimized && !hideForPip && activeText.isNotBlank()

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 18.dp, end = 18.dp, bottom = bottomPadding.coerceAtLeast(0.dp)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(MotionTokens.enterTween(MotionTokens.MICRO_MS)),
            exit = fadeOut(MotionTokens.exitTween(MotionTokens.MICRO_EXIT_MS)),
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .testTag("sidecar_subtitle_overlay"),
            ) {
                Text(
                    text = activeText,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = (if (isFullscreen) captionTextSize.fontSizeSp + 2f else captionTextSize.fontSizeSp).sp,
                        lineHeight = (if (isFullscreen) captionTextSize.fontSizeSp + 7f else captionTextSize.fontSizeSp + 5f).sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.85f),
                            offset = Offset(1f, 1.5f),
                            blurRadius = 3f,
                        ),
                    ),
                )
            }
        }
    }
}
