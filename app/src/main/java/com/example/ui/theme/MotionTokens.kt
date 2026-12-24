package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/**
 * Centralized high-refresh-rate (60/90/120 Hz) motion system for Lumen.
 * Restrained, calm Apple-like curves and non-bouncy springs shared across screens.
 */
object MotionTokens {
    // Easing curves
    val StandardEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val StandardEaseIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    // Duration bands (ms)
    const val MICRO_MS = 140
    const val MICRO_EXIT_MS = 105
    const val CONTENT_MS = 210
    const val CONTENT_EXIT_MS = 160
    const val SCREEN_MS = 280
    const val SCREEN_EXIT_MS = 210

    // Tactile springs
    val SnappySpring = spring<Float>(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessMedium,
    )
    val SmoothLayoutSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val SmoothIntOffsetSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val SettleSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    // Preserved legacy aliases (zero breaking changes for existing callers)
    val SheetSpring = SmoothLayoutSpring
    val OffsetSpring = SmoothIntOffsetSpring
    val TapSpring = SnappySpring

    fun <T> enterTween(durationMs: Int = CONTENT_MS) = tween<T>(
        durationMillis = durationMs,
        easing = StandardEaseOut,
    )

    fun <T> exitTween(durationMs: Int = CONTENT_EXIT_MS) = tween<T>(
        durationMillis = durationMs,
        easing = StandardEaseIn,
    )

    fun iconSwapTransform(): ContentTransform =
        (fadeIn(enterTween(MICRO_MS)) + scaleIn(initialScale = 0.78f, animationSpec = enterTween(MICRO_MS)))
            .togetherWith(
                fadeOut(exitTween(MICRO_EXIT_MS)) + scaleOut(targetScale = 0.78f, animationSpec = exitTween(MICRO_EXIT_MS)),
            )
}

/**
 * Checks BOTH `Lifecycle.State.RESUMED` and the live Android `ANIMATOR_DURATION_SCALE` (> 0f).
 * Repeating infinite transitions (shimmer sweeps, equalizer bars) must check this before running
 * so backgrounded, off-screen, or 0x reduced-motion states render a clean static resting frame.
 */
@Composable
fun rememberShouldAnimateInfinite(): Boolean {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val context = LocalContext.current
    val animatorScale = remember(context, lifecycleState) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
    }
    return lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && animatorScale > 0f
}

/**
 * Fixed-bounding-box `AnimatedContent` wrapper for stateful icons (`Play/Pause`, `Like`, `Pin`,
 * `Mute`, `Shuffle/Repeat`, `Captions`, `Download status`) so icon swaps never jitter or shift
 * neighboring pills or rows.
 */
@Composable
fun <S> FixedIconSwap(
    targetState: S,
    boxSize: Dp = 24.dp,
    modifier: Modifier = Modifier,
    label: String = "fixed_icon_swap",
    content: @Composable (S) -> Unit,
) {
    Box(
        modifier = modifier.size(boxSize),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = targetState,
            transitionSpec = { MotionTokens.iconSwapTransform() },
            contentAlignment = Alignment.Center,
            label = label,
        ) { state ->
            content(state)
        }
    }
}

/**
 * Reusable 120 Hz draw-phase press scale combined with clipped Material ripple feedback.
 * Shares a single [MutableInteractionSource] with the caller's click handler so components
 * never emit double ripples or lose long-press gestures.
 *
 * When [onClick] is provided, this attaches `.clickable(...)` using the shared source.
 * When [onClick] is `null`, pass the same [interactionSource] used by your own `.clickable()`
 * or `.combinedClickable()` modifier.
 */
fun Modifier.pressScale(
    enabled: Boolean = true,
    targetScale: Float = 0.965f,
    shape: Shape? = null,
    interactionSource: MutableInteractionSource? = null,
    enableRipple: Boolean = true,
    hapticFeedback: Boolean = true,
    onClick: (() -> Unit)? = null,
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) targetScale else 1f,
        animationSpec = MotionTokens.SnappySpring,
        label = "press_scale",
    )
    var mod = this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
    if (shape != null) {
        mod = mod.clip(shape)
    }
    if (onClick != null) {
        mod = mod.clickable(
            enabled = enabled,
            interactionSource = source,
            indication = if (enableRipple) ripple() else null,
            onClick = {
                if (hapticFeedback) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            },
        )
    }
    mod
}

/**
 * Preserved alias for existing callers across Lumen.
 * Now delivers both clipped Material ripple and draw-phase press scale on one shared source.
 */
fun Modifier.applePressScale(
    enabled: Boolean = true,
    targetScale: Float = 0.965f,
    shape: Shape? = null,
    interactionSource: MutableInteractionSource? = null,
    enableRipple: Boolean = true,
    onClick: () -> Unit,
): Modifier = pressScale(
    enabled = enabled,
    targetScale = targetScale,
    shape = shape,
    interactionSource = interactionSource,
    enableRipple = enableRipple,
    hapticFeedback = true,
    onClick = onClick,
)

/**
 * GPU-friendly drawWithCache ambient Palette glow behind the video player in dark mode.
 */
fun Modifier.ambientGlow(color: Color, alpha: Float = 0.28f): Modifier =
    this.drawWithCache {
        val brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.25f), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.18f),
            radius = size.maxDimension * 0.72f,
        )
        onDrawBehind {
            drawRect(brush = brush)
        }
    }
