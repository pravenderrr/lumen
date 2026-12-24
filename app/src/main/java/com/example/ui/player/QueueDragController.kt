package com.example.ui.player

import android.util.Log
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.BuildConfig
import com.example.model.QueueEntry
import com.example.playback.PlaybackController
import com.example.ui.theme.MotionTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Lightweight visible-item descriptor used by pure JVM-testable anchor helpers. */
data class QueueVisibleSlot(
    val listIndex: Int,
    val key: Any?,
    val contentType: Any?,
)

/**
 * Pure, JVM-testable math helpers backing Up Next queue reordering, dynamic header
 * detection, guarded anchoring, directional edge auto-scrolling, and handoff confirmation.
 */
object QueueDragMath {
    const val QUEUE_ROW_CONTENT_TYPE = "queue_row"
    const val DEFAULT_HYSTERESIS_FRACTION = 0.17f
    const val DEFAULT_MAX_HANDOFF_HOLD_MS = 250L

    /**
     * Evaluates whether the dragged row's visual center has crossed an adjacent row's midpoint
     * plus a dead-band hysteresis margin so hovering near a boundary never ping-pongs.
     */
    fun evaluateSwapTargetIndex(
        currentIndex: Int,
        dragCenter: Float,
        prevCenter: Float?,
        prevSize: Int,
        nextCenter: Float?,
        nextSize: Int,
        hysteresisFraction: Float = DEFAULT_HYSTERESIS_FRACTION,
    ): Int? {
        if (prevCenter != null && prevSize > 0) {
            val thresholdUp = prevCenter - prevSize * hysteresisFraction
            if (dragCenter < thresholdUp) {
                return currentIndex - 1
            }
        }
        if (nextCenter != null && nextSize > 0) {
            val thresholdDown = nextCenter + nextSize * hysteresisFraction
            if (dragCenter > thresholdDown) {
                return currentIndex + 1
            }
        }
        return null
    }

    /**
     * Latches directional edge auto-scroll intent from cumulative drag movement relative to
     * pickupPointerY (`-1` up armed, `0` unarmed, `+1` down armed), preventing micro-jitter
     * stutter and accidental top-edge auto-scrolling on long-press pickup.
     */
    fun resolveLatchedEdgeDirection(
        currentLatched: Int,
        cumulativeDeltaY: Float,
        armThresholdPx: Float,
    ): Int = when {
        cumulativeDeltaY <= -armThresholdPx -> -1
        cumulativeDeltaY >= armThresholdPx -> 1
        else -> currentLatched
    }

    /**
     * Returns normalized edge auto-scroll speed factor in `-1f..1f` (`< 0` up, `> 0` down, `0` idle),
     * enforcing viewport start/end bounds, latched directional intent, and scrollability.
     */
    fun shouldAutoScrollForEdge(
        pointerY: Float,
        vpStart: Float,
        vpEnd: Float,
        edgeThresholdPx: Float,
        latchedDirection: Int,
        canScrollBackward: Boolean,
        canScrollForward: Boolean,
    ): Float {
        if (edgeThresholdPx <= 0f || vpEnd <= vpStart) return 0f
        return when {
            pointerY < vpStart + edgeThresholdPx && latchedDirection < 0 && canScrollBackward -> {
                -((vpStart + edgeThresholdPx - pointerY) / edgeThresholdPx).coerceIn(0f, 1f)
            }
            pointerY > vpEnd - edgeThresholdPx && latchedDirection > 0 && canScrollForward -> {
                ((pointerY - (vpEnd - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0f, 1f)
            }
            else -> 0f
        }
    }

    /**
     * Dynamically determines the first visible 0-based queue index by inspecting rendered
     * `LazyListItemInfo` entries with `contentType == "queue_row"`, avoiding hardcoded header counts.
     */
    fun resolveFirstVisibleQueueIndex(
        visibleSlots: List<QueueVisibleSlot>,
        queueEntryIds: List<String>,
    ): Int {
        val firstQueueSlot = visibleSlots.firstOrNull { it.contentType == QUEUE_ROW_CONTENT_TYPE }
            ?: return 0
        val idx = queueEntryIds.indexOf(firstQueueSlot.key as? String)
        return if (idx >= 0) idx else 0
    }

    /**
     * Dynamically determines the count of header items preceding the queue inside the shared
     * `LazyColumn`, falling back to [fallbackHeaderCount] when no queue row is currently visible.
     */
    fun resolveDynamicHeaderCount(
        visibleSlots: List<QueueVisibleSlot>,
        queueEntryIds: List<String>,
        fallbackHeaderCount: Int,
    ): Int {
        val firstQueueSlot = visibleSlots.firstOrNull { it.contentType == QUEUE_ROW_CONTENT_TYPE }
            ?: return fallbackHeaderCount
        val qIdx = queueEntryIds.indexOf(firstQueueSlot.key as? String)
        return if (qIdx >= 0) (firstQueueSlot.listIndex - qIdx).coerceAtLeast(0) else fallbackHeaderCount
    }

    /**
     * Returns `true` strictly when a swap or commit affects the top visible queue slot (or above),
     * preventing mid-list swaps (strictly below `firstVisibleQueueIndex`) from poking scroll state.
     */
    fun shouldReanchorOnSwap(
        fromQueueIndex: Int,
        toQueueIndex: Int,
        firstVisibleQueueIndex: Int,
    ): Boolean = fromQueueIndex <= firstVisibleQueueIndex || toQueueIndex <= firstVisibleQueueIndex

    /**
     * Computes the safe post-removal viewport anchor. Decrements [anchorIndex] when removing
     * a row earlier than the anchor, and clamps to `[0, newTotalItems - 1]` (resetting offset
     * to `0` when clamped to the end).
     */
    fun computeRemovalAnchor(
        removedListIndex: Int,
        anchorIndex: Int,
        anchorOffset: Int,
        newTotalItems: Int,
    ): Pair<Int, Int> {
        if (newTotalItems <= 0) return 0 to 0
        val shifted = if (removedListIndex < anchorIndex) {
            (anchorIndex - 1).coerceAtLeast(0)
        } else {
            anchorIndex.coerceAtLeast(0)
        }
        val maxIndex = newTotalItems - 1
        return if (shifted > maxIndex) {
            maxIndex to 0
        } else {
            shifted to anchorOffset.coerceAtLeast(0)
        }
    }

    /**
     * Validates that the authoritative queue entry ID order matches the drag pickup snapshot.
     * Unrelated playback ticks (`positionMs`, `isPlaying`, buffering) never affect this list.
     */
    fun isSnapshotValid(
        snapshotEntryIds: List<String>?,
        authoritativeEntryIds: List<String>,
    ): Boolean = snapshotEntryIds != null && snapshotEntryIds == authoritativeEntryIds

    /**
     * Determines when to release the optimistic `workingEntries` hold after committing a move.
     * Holds until the authoritative StateFlow matches [pendingCommitOrder], diverges externally,
     * or hits the bounded [maxHoldMs] safety timeout so the UI never snaps back or wedges.
     */
    fun shouldReleaseHandoffHold(
        authoritativeEntryIds: List<String>,
        pendingCommitOrder: List<String>,
        snapshotEntryIds: List<String>?,
        elapsedMs: Long,
        maxHoldMs: Long = DEFAULT_MAX_HANDOFF_HOLD_MS,
    ): Boolean =
        authoritativeEntryIds == pendingCommitOrder ||
            (snapshotEntryIds != null && authoritativeEntryIds != snapshotEntryIds) ||
            elapsedMs >= maxHoldMs
}

/**
 * Isolated state holder for smooth Up Next queue drag-and-drop reordering.
 */
@Stable
class QueueDragController(
    private val listState: LazyListState,
    private val fallbackHeaderCount: Int,
) {
    var activeEntryId by mutableStateOf<String?>(null)
        private set

    var isSettling by mutableStateOf(false)
        private set

    var pendingCommitOrder by mutableStateOf<List<String>?>(null)
        private set

    val isDragging: Boolean
        get() = activeEntryId != null && !isSettling

    val isAwaitingHandoff: Boolean
        get() = pendingCommitOrder != null

    /** True while actively dragging, settling, or awaiting committed-order handoff. */
    val isActive: Boolean
        get() = activeEntryId != null || isSettling || workingEntries != null || pendingCommitOrder != null

    /** Read strictly inside `Modifier.graphicsLayer { translationY = ... }`. */
    var dragOffsetY by mutableFloatStateOf(0f)
        private set

    /** Read strictly inside draw-phase modifiers (`graphicsLayer` / `drawWithContent`). */
    var liftProgress by mutableFloatStateOf(0f)
        private set

    var workingEntries by mutableStateOf<List<QueueEntry>?>(null)
        private set

    var workingPlayingIndex by mutableStateOf<Int?>(null)
        private set

    private var dragPointerY: Float? = null
    private var pickupPointerY: Float = 0f
    private var latchedEdgeDirection: Int = 0
    private var isAutoScrollingThisFrame: Boolean = false

    private var snapshotEntryIds: List<String>? = null
    private var dragStartIndex: Int = -1
    private var dragCurrentIndex: Int = -1

    private var pendingSwapTargetListIndex: Int? = null
    private var pendingSwapFallbackFrames: Int = 0
    private var pendingRebaseVisualTop: Float? = null
    private var pendingRebaseDeltaY: Float = 0f

    private var pendingCommitStartNanos: Long = 0L

    private var edgeAutoScrollJob: Job? = null
    private var liftJob: Job? = null
    private var settleJob: Job? = null
    private var handoffTimeoutJob: Job? = null

    fun effectiveEntries(authoritative: List<QueueEntry>): List<QueueEntry> =
        workingEntries ?: authoritative

    fun effectivePlayingIndex(authoritativeIndex: Int): Int =
        workingPlayingIndex ?: authoritativeIndex

    fun dragOffsetFor(entryId: String): Float =
        if (activeEntryId == entryId) dragOffsetY else 0f

    fun liftProgressFor(entryId: String): Float =
        if (activeEntryId == entryId) liftProgress else 0f

    fun isRowElevated(entryId: String): Boolean = activeEntryId == entryId

    fun startDrag(
        scope: CoroutineScope,
        authoritativeEntries: List<QueueEntry>,
        authoritativePlayingIndex: Int,
        pointerX: Float,
        pointerY: Float,
        containerWidthPx: Float,
        excludeTrailingWidthPx: Float,
        edgeScrollThresholdPx: Float,
        maxEdgeScrollSpeedPxPerSec: Float,
        haptic: HapticFeedback,
    ): Boolean {
        if (isActive) {
            debugLog("pickup_blocked activeEntry=$activeEntryId settling=$isSettling handoff=${pendingCommitOrder != null}")
            return false
        }
        if (containerWidthPx > 0f && pointerX >= containerWidthPx - excludeTrailingWidthPx) {
            debugLog("pickup_ignored_remove_hitbox x=$pointerX width=$containerWidthPx exclude=$excludeTrailingWidthPx")
            return false
        }
        val hitInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.contentType == QueueDragMath.QUEUE_ROW_CONTENT_TYPE &&
                pointerY >= it.offset && pointerY <= it.offset + it.size
        } ?: return false
        val hitKey = hitInfo.key as? String ?: return false
        val entryIdx = authoritativeEntries.indexOfFirst { it.queueEntryId == hitKey }
        if (entryIdx < 0 || entryIdx == authoritativePlayingIndex) return false

        cancelJobs()
        pendingCommitOrder = null
        pendingCommitStartNanos = 0L
        clearPendingSwap()

        snapshotEntryIds = authoritativeEntries.map { it.queueEntryId }
        workingEntries = authoritativeEntries.toList()
        workingPlayingIndex = authoritativePlayingIndex
        dragStartIndex = entryIdx
        dragCurrentIndex = entryIdx
        dragOffsetY = 0f
        liftProgress = 0f
        dragPointerY = pointerY
        pickupPointerY = pointerY
        latchedEdgeDirection = 0
        isAutoScrollingThisFrame = false
        activeEntryId = hitKey
        isSettling = false

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        debugLog(
            "pickup entry=$hitKey qIdx=$entryIdx listIdx=${hitInfo.index} " +
                "playing=$authoritativePlayingIndex " +
                "anchor=${listState.firstVisibleItemIndex}:${listState.firstVisibleItemScrollOffset} " +
                "pointerY=$pointerY",
        )

        liftJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = MotionTokens.enterTween(110),
            ) { value, _ ->
                if (activeEntryId == hitKey && !isSettling) {
                    liftProgress = value
                }
            }
            liftJob = null
        }
        edgeAutoScrollJob = scope.launch {
            runEdgeAutoScrollLoop(
                edgeThresholdPx = edgeScrollThresholdPx,
                maxSpeedPxPerSec = maxEdgeScrollSpeedPxPerSec,
                haptic = haptic,
            )
            edgeAutoScrollJob = null
        }
        return true
    }

    fun onDrag(
        pointerY: Float,
        deltaY: Float,
        edgeArmThresholdPx: Float,
        haptic: HapticFeedback,
    ) {
        if (!isDragging) return
        dragOffsetY += deltaY
        if (pendingRebaseVisualTop != null) {
            pendingRebaseDeltaY += deltaY
        }
        dragPointerY = pointerY
        latchedEdgeDirection = QueueDragMath.resolveLatchedEdgeDirection(
            currentLatched = latchedEdgeDirection,
            cumulativeDeltaY = pointerY - pickupPointerY,
            armThresholdPx = edgeArmThresholdPx,
        )
        confirmPendingSwapIfReady()
        evaluateSwap(haptic)
    }

    fun onAuthoritativeQueueChanged(authoritativeEntryIds: List<String>) {
        val pendingOrder = pendingCommitOrder
        if (pendingOrder != null) {
            val elapsedMs = if (pendingCommitStartNanos > 0L) {
                (System.nanoTime() - pendingCommitStartNanos) / 1_000_000L
            } else 0L
            val matched = authoritativeEntryIds == pendingOrder
            debugLog("flowEmitted matched=$matched elapsedMs=$elapsedMs authIds=$authoritativeEntryIds")
            if (QueueDragMath.shouldReleaseHandoffHold(
                    authoritativeEntryIds = authoritativeEntryIds,
                    pendingCommitOrder = pendingOrder,
                    snapshotEntryIds = snapshotEntryIds,
                    elapsedMs = elapsedMs,
                )
            ) {
                debugLog("handoffMatch matched=$matched elapsedMs=$elapsedMs")
                clearHandoffHold()
            }
            return
        }

        val snapshot = snapshotEntryIds
        if ((activeEntryId != null || isSettling) &&
            !QueueDragMath.isSnapshotValid(snapshot, authoritativeEntryIds)
        ) {
            debugLog("cancelReason=external_mutation_mid_drag snapshot=$snapshot auth=$authoritativeEntryIds")
            cancelImmediately()
        }
    }

    fun finishDrag(
        scope: CoroutineScope,
        latestAuthoritativeIdsProvider: () -> List<String>,
        onCommitMove: (fromIndex: Int, toIndex: Int) -> Unit,
    ) {
        val entryId = activeEntryId ?: return
        if (isSettling) return

        // Cancel edge auto-scroll loop FIRST before starting settle spring (zero trailing scrollBy).
        edgeAutoScrollJob?.cancel()
        edgeAutoScrollJob = null

        val from = dragStartIndex
        val to = dragCurrentIndex
        val snapshot = snapshotEntryIds
        val finalOrder = workingEntries?.map { it.queueEntryId }

        dragPointerY = null
        isAutoScrollingThisFrame = false
        clearPendingSwap()
        isSettling = true

        liftJob?.cancel()
        liftJob = null
        settleJob?.cancel()
        settleJob = scope.launch {
            val startOffset = dragOffsetY
            val startLift = liftProgress.coerceIn(0f, 1f)
            debugLog("settleStart entry=$entryId from=$from to=$to startOffset=$startOffset startLift=$startLift")

            if (startOffset != 0f || startLift != 0f) {
                animate(
                    initialValue = 1f,
                    targetValue = 0f,
                    animationSpec = MotionTokens.SettleSpring,
                ) { t, _ ->
                    if (activeEntryId == entryId) {
                        dragOffsetY = startOffset * t
                        liftProgress = startLift * t
                    }
                }
            }
            dragOffsetY = 0f
            liftProgress = 0f
            debugLog("settleEnd entry=$entryId from=$from to=$to")

            // Re-verify authoritative queue snapshot strictly AFTER the settle spring finishes.
            val currentAuthIds = latestAuthoritativeIdsProvider()
            val snapshotStillValid = QueueDragMath.isSnapshotValid(snapshot, currentAuthIds)
            debugLog("preCommitCheck valid=$snapshotStillValid from=$from to=$to")
            if (!snapshotStillValid) {
                debugLog("cancelReason=post_settle_external_mutation snapshot=$snapshot auth=$currentAuthIds")
                clearAllState()
                settleJob = null
                return@launch
            }

            if (from >= 0 && to >= 0 && from != to && finalOrder != null) {
                val visibleSlots = currentVisibleSlots()
                val firstVisibleQueueIdx = QueueDragMath.resolveFirstVisibleQueueIndex(visibleSlots, snapshot.orEmpty())
                val shouldReanchor = QueueDragMath.shouldReanchorOnSwap(from, to, firstVisibleQueueIdx)
                val anchorBeforeIdx = listState.firstVisibleItemIndex
                val anchorBeforeOff = listState.firstVisibleItemScrollOffset

                pendingCommitOrder = finalOrder
                pendingCommitStartNanos = System.nanoTime()

                onCommitMove(from, to)
                if (shouldReanchor) {
                    listState.requestScrollToItem(anchorBeforeIdx, anchorBeforeOff)
                }
                debugLog(
                    "commit_done from=$from to=$to reanchor=$shouldReanchor " +
                        "firstVisQ=$firstVisibleQueueIdx anchorBefore=$anchorBeforeIdx:$anchorBeforeOff " +
                        "anchorAfter=${listState.firstVisibleItemIndex}:${listState.firstVisibleItemScrollOffset}",
                )

                // Clear elevated row chrome now that settle finished; hold workingEntries until
                // StateFlow emits finalOrder (or 250ms timeout).
                activeEntryId = null
                isSettling = false
                scheduleHandoffTimeout(scope, finalOrder, latestAuthoritativeIdsProvider)
            } else {
                debugLog("settle_noop_clear from=$from to=$to")
                clearAllState()
            }
            settleJob = null
        }
    }

    fun cancelDrag(scope: CoroutineScope, reason: String = "gesture_cancel") {
        val entryId = activeEntryId ?: return
        if (isSettling) return

        edgeAutoScrollJob?.cancel()
        edgeAutoScrollJob = null
        debugLog("cancelReason=$reason entry=$entryId")
        dragPointerY = null
        isAutoScrollingThisFrame = false
        clearPendingSwap()
        isSettling = true

        liftJob?.cancel()
        liftJob = null
        settleJob?.cancel()
        settleJob = scope.launch {
            val startOffset = dragOffsetY
            val startLift = liftProgress.coerceIn(0f, 1f)
            if (startOffset != 0f || startLift != 0f) {
                animate(
                    initialValue = 1f,
                    targetValue = 0f,
                    animationSpec = MotionTokens.SettleSpring,
                ) { t, _ ->
                    if (activeEntryId == entryId) {
                        dragOffsetY = startOffset * t
                        liftProgress = startLift * t
                    }
                }
            }
            clearAllState()
            settleJob = null
        }
    }

    fun cancelImmediately() {
        cancelJobs()
        clearAllState()
    }

    private suspend fun runEdgeAutoScrollLoop(
        edgeThresholdPx: Float,
        maxSpeedPxPerSec: Float,
        haptic: HapticFeedback,
    ) {
        var lastFrameNanos = 0L
        while (currentCoroutineContext().isActive && isDragging && !isSettling) {
            val frameNanos = withFrameNanos { it }
            // Re-check immediately after suspending so release never triggers a trailing scrollBy.
            if (!isDragging || isSettling) break
            val dtSeconds = if (lastFrameNanos == 0L) {
                0f
            } else {
                ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            lastFrameNanos = frameNanos

            val pointerY = dragPointerY
            isAutoScrollingThisFrame = false
            if (pointerY != null && dtSeconds > 0f) {
                val layoutInfo = listState.layoutInfo
                val vpStart = layoutInfo.viewportStartOffset.toFloat()
                val vpEnd = layoutInfo.viewportEndOffset.toFloat()
                val factor = QueueDragMath.shouldAutoScrollForEdge(
                    pointerY = pointerY,
                    vpStart = vpStart,
                    vpEnd = vpEnd,
                    edgeThresholdPx = edgeThresholdPx,
                    latchedDirection = latchedEdgeDirection,
                    canScrollBackward = listState.canScrollBackward,
                    canScrollForward = listState.canScrollForward,
                )
                if (factor != 0f) {
                    val requested = maxSpeedPxPerSec * factor * dtSeconds
                    val consumed = listState.scrollBy(requested)
                    if (consumed != 0f) {
                        isAutoScrollingThisFrame = true
                        dragOffsetY += consumed
                        if (pendingRebaseVisualTop != null) {
                            pendingRebaseDeltaY += consumed
                        }
                        debugLog("autoScroll factor=$factor consumed=$consumed vp=$vpStart..$vpEnd")
                    }
                }
            }

            confirmPendingSwapIfReady(decrementFallback = true)
            evaluateSwap(haptic)
        }
        isAutoScrollingThisFrame = false
    }

    private fun scheduleHandoffTimeout(
        scope: CoroutineScope,
        expectedOrder: List<String>,
        latestAuthoritativeIdsProvider: () -> List<String>,
    ) {
        handoffTimeoutJob?.cancel()
        handoffTimeoutJob = scope.launch {
            while (currentCoroutineContext().isActive && pendingCommitOrder == expectedOrder) {
                withFrameNanos { }
                val elapsedMs = if (pendingCommitStartNanos > 0L) {
                    (System.nanoTime() - pendingCommitStartNanos) / 1_000_000L
                } else Long.MAX_VALUE
                if (elapsedMs >= QueueDragMath.DEFAULT_MAX_HANDOFF_HOLD_MS) {
                    val actualIds = latestAuthoritativeIdsProvider()
                    debugLog(
                        "handoffTimeout elapsedMs=$elapsedMs matched=${actualIds == expectedOrder} " +
                            "expected=$expectedOrder actual=$actualIds",
                    )
                    clearHandoffHold()
                    break
                }
            }
            handoffTimeoutJob = null
        }
    }

    private fun confirmPendingSwapIfReady(decrementFallback: Boolean = false) {
        val targetListIndex = pendingSwapTargetListIndex ?: return
        val activeId = activeEntryId ?: run {
            clearPendingSwap()
            return
        }
        val draggedInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeId }
        if (draggedInfo != null && draggedInfo.index == targetListIndex) {
            val savedVisualTop = pendingRebaseVisualTop
            if (savedVisualTop != null) {
                val rebasedOffset = (savedVisualTop + pendingRebaseDeltaY) - draggedInfo.offset
                dragOffsetY = rebasedOffset
                debugLog(
                    "swap_confirmed_rebase targetListIdx=$targetListIndex " +
                        "postOffset=${draggedInfo.offset} rebasedDragOffset=$rebasedOffset",
                )
            }
            clearPendingSwap()
        } else if (decrementFallback) {
            pendingSwapFallbackFrames--
            if (pendingSwapFallbackFrames <= 0) {
                debugLog("swap_fallback_cleared targetListIdx=$targetListIndex")
                clearPendingSwap()
            }
        }
    }

    private fun evaluateSwap(haptic: HapticFeedback) {
        if (pendingSwapTargetListIndex != null) return
        val activeId = activeEntryId ?: return
        val entries = workingEntries ?: return
        val curIdx = dragCurrentIndex
        if (curIdx !in entries.indices) return

        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val draggedInfo = visibleItems.firstOrNull { it.key == activeId } ?: return
        val dragCenter = draggedInfo.offset + draggedInfo.size / 2f + dragOffsetY

        val prevEntry = entries.getOrNull(curIdx - 1)
        val prevInfo = prevEntry?.let { e -> visibleItems.firstOrNull { it.key == e.queueEntryId } }
        val nextEntry = entries.getOrNull(curIdx + 1)
        val nextInfo = nextEntry?.let { e -> visibleItems.firstOrNull { it.key == e.queueEntryId } }

        val targetIdx = QueueDragMath.evaluateSwapTargetIndex(
            currentIndex = curIdx,
            dragCenter = dragCenter,
            prevCenter = prevInfo?.let { it.offset + it.size / 2f },
            prevSize = prevInfo?.size ?: 0,
            nextCenter = nextInfo?.let { it.offset + it.size / 2f },
            nextSize = nextInfo?.size ?: 0,
        ) ?: return

        val targetInfo = if (targetIdx == curIdx - 1) prevInfo!! else nextInfo!!
        val oldIds = entries.map { it.queueEntryId }
        val visibleSlots = currentVisibleSlots()
        val firstVisibleQueueIdx = QueueDragMath.resolveFirstVisibleQueueIndex(visibleSlots, oldIds)
        val dynamicHeaderCount = QueueDragMath.resolveDynamicHeaderCount(visibleSlots, oldIds, fallbackHeaderCount)
        val shouldReanchor = !isAutoScrollingThisFrame &&
            QueueDragMath.shouldReanchorOnSwap(curIdx, targetIdx, firstVisibleQueueIdx)

        val anchorBeforeIdx = listState.firstVisibleItemIndex
        val anchorBeforeOff = listState.firstVisibleItemScrollOffset
        val visualTopBeforeSwap = draggedInfo.offset + dragOffsetY

        val mutable = entries.toMutableList()
        val moved = mutable.removeAt(curIdx)
        mutable.add(targetIdx, moved)

        workingEntries = mutable
        workingPlayingIndex = workingPlayingIndex?.let { playing ->
            PlaybackController.shiftPlayingIndex(playing, curIdx, targetIdx)
        }
        dragCurrentIndex = targetIdx

        dragOffsetY += (draggedInfo.offset - targetInfo.offset)

        // Only poke scroll state when a top-visible queue item is actually affected.
        if (shouldReanchor) {
            listState.requestScrollToItem(anchorBeforeIdx, anchorBeforeOff)
            pendingRebaseVisualTop = visualTopBeforeSwap
            pendingRebaseDeltaY = 0f
        } else {
            pendingRebaseVisualTop = null
            pendingRebaseDeltaY = 0f
        }

        pendingSwapTargetListIndex = dynamicHeaderCount + targetIdx
        pendingSwapFallbackFrames = SWAP_FALLBACK_FRAMES
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        debugLog(
            "swap from=$curIdx to=$targetIdx firstVisQ=$firstVisibleQueueIdx " +
                "headerCount=$dynamicHeaderCount reanchor=$shouldReanchor " +
                "autoScroll=$isAutoScrollingThisFrame " +
                "anchorBefore=$anchorBeforeIdx:$anchorBeforeOff " +
                "anchorAfter=${listState.firstVisibleItemIndex}:${listState.firstVisibleItemScrollOffset}",
        )
    }

    private fun currentVisibleSlots(): List<QueueVisibleSlot> =
        listState.layoutInfo.visibleItemsInfo.map {
            QueueVisibleSlot(listIndex = it.index, key = it.key, contentType = it.contentType)
        }

    private fun clearPendingSwap() {
        pendingSwapTargetListIndex = null
        pendingSwapFallbackFrames = 0
        pendingRebaseVisualTop = null
        pendingRebaseDeltaY = 0f
    }

    private fun clearHandoffHold() {
        handoffTimeoutJob?.cancel()
        handoffTimeoutJob = null
        pendingCommitOrder = null
        pendingCommitStartNanos = 0L
        workingEntries = null
        workingPlayingIndex = null
        snapshotEntryIds = null
    }

    private fun clearAllState() {
        activeEntryId = null
        isSettling = false
        dragOffsetY = 0f
        liftProgress = 0f
        dragPointerY = null
        pickupPointerY = 0f
        latchedEdgeDirection = 0
        isAutoScrollingThisFrame = false
        workingEntries = null
        workingPlayingIndex = null
        snapshotEntryIds = null
        pendingCommitOrder = null
        pendingCommitStartNanos = 0L
        dragStartIndex = -1
        dragCurrentIndex = -1
        clearPendingSwap()
    }

    private fun cancelJobs() {
        edgeAutoScrollJob?.cancel()
        edgeAutoScrollJob = null
        liftJob?.cancel()
        liftJob = null
        settleJob?.cancel()
        settleJob = null
        handoffTimeoutJob?.cancel()
        handoffTimeoutJob = null
    }

    private fun debugLog(message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, message)
        }
    }

    private companion object {
        const val TAG = "QueueReorder"
        const val SWAP_FALLBACK_FRAMES = 4
    }
}

@Composable
fun rememberQueueDragController(
    listState: LazyListState,
    fallbackHeaderCount: Int,
): QueueDragController = remember(listState, fallbackHeaderCount) {
    QueueDragController(listState = listState, fallbackHeaderCount = fallbackHeaderCount)
}
