package com.example.playback

import com.example.model.QueueEntry
import com.example.model.VideoItem
import com.example.ui.player.QueueDragMath
import com.example.ui.player.QueueVisibleSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueReorderParityTest {

    @Test
    fun movingItemDownAcrossPlayingTrackShiftsPlayingUpByOne() {
        // Queue: [A, B*, C, D] -> move A (0) to index 2 -> [B*, C, A, D]
        val finalIndex = PlaybackController.shiftPlayingIndex(currentIndex = 1, fromIndex = 0, toIndex = 2)
        // Step-by-step adjacent swaps must match atomic move
        var stepIndex = PlaybackController.shiftPlayingIndex(currentIndex = 1, fromIndex = 0, toIndex = 1)
        stepIndex = PlaybackController.shiftPlayingIndex(currentIndex = stepIndex, fromIndex = 1, toIndex = 2)
        assertEquals(0, finalIndex)
        assertEquals(finalIndex, stepIndex)
    }

    @Test
    fun movingItemUpAcrossPlayingTrackShiftsPlayingDownByOne() {
        // Queue: [A, B*, C, D] -> move D (3) to index 0 -> [D, A, B*, C]
        val finalIndex = PlaybackController.shiftPlayingIndex(currentIndex = 1, fromIndex = 3, toIndex = 0)
        var stepIndex = PlaybackController.shiftPlayingIndex(currentIndex = 1, fromIndex = 3, toIndex = 2)
        stepIndex = PlaybackController.shiftPlayingIndex(currentIndex = stepIndex, fromIndex = 2, toIndex = 1)
        stepIndex = PlaybackController.shiftPlayingIndex(currentIndex = stepIndex, fromIndex = 1, toIndex = 0)
        assertEquals(2, finalIndex)
        assertEquals(finalIndex, stepIndex)
    }

    @Test
    fun movingItemWithoutCrossingPlayingTrackLeavesPlayingIndexUnchanged() {
        assertEquals(1, PlaybackController.shiftPlayingIndex(currentIndex = 1, fromIndex = 3, toIndex = 2))
        assertEquals(3, PlaybackController.shiftPlayingIndex(currentIndex = 3, fromIndex = 0, toIndex = 2))
        assertEquals(2, PlaybackController.shiftPlayingIndex(currentIndex = 2, fromIndex = 1, toIndex = 1))
    }

    @Test
    fun movingDirectlyOntoPlayingSlotMatchesAdjacentParity() {
        // Moving item at 0 to slot 2 when playing is 2 -> [1, 2*, 0]
        assertEquals(1, PlaybackController.shiftPlayingIndex(currentIndex = 2, fromIndex = 0, toIndex = 2))
        // Moving item at 3 to slot 1 when playing is 1 -> [0, 3, 1*, 2]
        assertEquals(2, PlaybackController.shiftPlayingIndex(currentIndex = 1, fromIndex = 3, toIndex = 1))
    }

    @Test
    fun hysteresisPreventsSwapOscillationAtExactMidpoint() {
        // Adjacent rows of height 100px: prevCenter=150, nextCenter=350, 17% hysteresis = 17px
        assertNull(
            QueueDragMath.evaluateSwapTargetIndex(
                currentIndex = 1,
                dragCenter = 150f,
                prevCenter = 150f,
                prevSize = 100,
                nextCenter = 350f,
                nextSize = 100,
            ),
        )
        assertNull(
            QueueDragMath.evaluateSwapTargetIndex(
                currentIndex = 1,
                dragCenter = 135f, // inside 17px dead-band above prevCenter
                prevCenter = 150f,
                prevSize = 100,
                nextCenter = 350f,
                nextSize = 100,
            ),
        )
        assertEquals(
            0,
            QueueDragMath.evaluateSwapTargetIndex(
                currentIndex = 1,
                dragCenter = 132f, // crossed past prevCenter - 17px
                prevCenter = 150f,
                prevSize = 100,
                nextCenter = 350f,
                nextSize = 100,
            ),
        )
        assertNull(
            QueueDragMath.evaluateSwapTargetIndex(
                currentIndex = 1,
                dragCenter = 365f, // inside 17px dead-band below nextCenter
                prevCenter = 150f,
                prevSize = 100,
                nextCenter = 350f,
                nextSize = 100,
            ),
        )
        assertEquals(
            2,
            QueueDragMath.evaluateSwapTargetIndex(
                currentIndex = 1,
                dragCenter = 368f, // crossed past nextCenter + 17px
                prevCenter = 150f,
                prevSize = 100,
                nextCenter = 350f,
                nextSize = 100,
            ),
        )
    }

    @Test
    fun handoffHoldStaysActiveUntilOrderMatchesDivergesOrTimesOut() {
        val snapshot = listOf("e1", "e2", "e3")
        val committed = listOf("e1", "e3", "e2")

        // Authoritative Flow still has old order and within 250ms -> HOLD
        assertFalse(
            QueueDragMath.shouldReleaseHandoffHold(
                authoritativeEntryIds = snapshot,
                pendingCommitOrder = committed,
                snapshotEntryIds = snapshot,
                elapsedMs = 40L,
            ),
        )
        // Authoritative Flow emitted committed order -> RELEASE
        assertTrue(
            QueueDragMath.shouldReleaseHandoffHold(
                authoritativeEntryIds = committed,
                pendingCommitOrder = committed,
                snapshotEntryIds = snapshot,
                elapsedMs = 16L,
            ),
        )
        // External mutation diverged from both snapshot and committed -> RELEASE
        assertTrue(
            QueueDragMath.shouldReleaseHandoffHold(
                authoritativeEntryIds = listOf("e1", "e4", "e3", "e2"),
                pendingCommitOrder = committed,
                snapshotEntryIds = snapshot,
                elapsedMs = 20L,
            ),
        )
        // Bounded 250ms fallback timeout -> RELEASE
        assertTrue(
            QueueDragMath.shouldReleaseHandoffHold(
                authoritativeEntryIds = snapshot,
                pendingCommitOrder = committed,
                snapshotEntryIds = snapshot,
                elapsedMs = 250L,
            ),
        )
    }

    @Test
    fun externalMutationInvalidatesPickupSnapshot() {
        val snapshot = listOf("a", "b", "c")
        assertTrue(QueueDragMath.isSnapshotValid(snapshot, listOf("a", "b", "c")))
        assertFalse(QueueDragMath.isSnapshotValid(snapshot, listOf("a", "c")))
        assertFalse(QueueDragMath.isSnapshotValid(snapshot, listOf("a", "b", "c", "d")))
        assertFalse(QueueDragMath.isSnapshotValid(null, listOf("a", "b", "c")))
    }

    @Test
    fun removalAnchorDecrementsEarlierRemovalAndClampsToEnd() {
        // Removing item at index 2 when anchored at 5 (offset 48) -> shift anchor to 4 keeping offset 48
        assertEquals(
            4 to 48,
            QueueDragMath.computeRemovalAnchor(
                removedListIndex = 2,
                anchorIndex = 5,
                anchorOffset = 48,
                newTotalItems = 8,
            ),
        )
        // Removing item at/after anchor keeps anchorIndex and offset intact
        assertEquals(
            5 to 48,
            QueueDragMath.computeRemovalAnchor(
                removedListIndex = 5,
                anchorIndex = 5,
                anchorOffset = 48,
                newTotalItems = 8,
            ),
        )
        // Clamping beyond newTotalItems resets offset to 0
        assertEquals(
            4 to 0,
            QueueDragMath.computeRemovalAnchor(
                removedListIndex = 5,
                anchorIndex = 5,
                anchorOffset = 92,
                newTotalItems = 5,
            ),
        )
        // Empty list returns 0:0
        assertEquals(
            0 to 0,
            QueueDragMath.computeRemovalAnchor(
                removedListIndex = 0,
                anchorIndex = 0,
                anchorOffset = 10,
                newTotalItems = 0,
            ),
        )
    }

    @Test
    fun edgeAutoScrollRequiresLatchedDirectionalIntent() {
        // Picking up inside top edge band without upward drag intent MUST NOT scroll upward
        assertEquals(
            0,
            QueueDragMath.resolveLatchedEdgeDirection(
                currentLatched = 0,
                cumulativeDeltaY = -6f,
                armThresholdPx = 16f,
            ),
        )
        assertEquals(
            0f,
            QueueDragMath.shouldAutoScrollForEdge(
                pointerY = 12f,
                vpStart = 0f,
                vpEnd = 800f,
                edgeThresholdPx = 80f,
                latchedDirection = 0,
                canScrollBackward = true,
                canScrollForward = true,
            ),
        )
        // Once dragged past -16px cumulative, upward intent latches and scrolls up
        val latchedUp = QueueDragMath.resolveLatchedEdgeDirection(
            currentLatched = 0,
            cumulativeDeltaY = -20f,
            armThresholdPx = 16f,
        )
        assertEquals(-1, latchedUp)
        // Small jitter back toward pickup keeps direction latched (-1)
        assertEquals(
            -1,
            QueueDragMath.resolveLatchedEdgeDirection(
                currentLatched = latchedUp,
                cumulativeDeltaY = -4f,
                armThresholdPx = 16f,
            ),
        )
        val factorUp = QueueDragMath.shouldAutoScrollForEdge(
            pointerY = 40f,
            vpStart = 0f,
            vpEnd = 800f,
            edgeThresholdPx = 80f,
            latchedDirection = latchedUp,
            canScrollBackward = true,
            canScrollForward = true,
        )
        assertEquals(-0.5f, factorUp, 0.001f)
        // Respects canScrollBackward = false
        assertEquals(
            0f,
            QueueDragMath.shouldAutoScrollForEdge(
                pointerY = 20f,
                vpStart = 0f,
                vpEnd = 800f,
                edgeThresholdPx = 80f,
                latchedDirection = latchedUp,
                canScrollBackward = false,
                canScrollForward = true,
            ),
        )
        // Bottom band requires downward intent (+1)
        assertEquals(
            0f,
            QueueDragMath.shouldAutoScrollForEdge(
                pointerY = 760f,
                vpStart = 0f,
                vpEnd = 800f,
                edgeThresholdPx = 80f,
                latchedDirection = latchedUp,
                canScrollBackward = true,
                canScrollForward = true,
            ),
        )
        val latchedDown = QueueDragMath.resolveLatchedEdgeDirection(
            currentLatched = latchedUp,
            cumulativeDeltaY = 24f,
            armThresholdPx = 16f,
        )
        assertEquals(1, latchedDown)
        assertEquals(
            0.5f,
            QueueDragMath.shouldAutoScrollForEdge(
                pointerY = 760f,
                vpStart = 0f,
                vpEnd = 800f,
                edgeThresholdPx = 80f,
                latchedDirection = latchedDown,
                canScrollBackward = true,
                canScrollForward = true,
            ),
            0.001f,
        )
    }

    @Test
    fun applyQueueMovePreservesExactEntryIdsReturnsNewListAndHandlesPlayingSlot() {
        val entries = listOf("a", "b", "c", "d").mapIndexed { idx, id ->
            QueueEntry(
                queueEntryId = "qe_${idx}_$id",
                video = VideoItem(id = id, url = "https://youtu.be/$id", title = id, channelName = "ch"),
            )
        }
        // Moving non-playing row directly onto playingIndex (3 -> 1) is allowed and shifts playingIndex by +1
        val moved = PlaybackController.applyQueueMove(
            entries = entries,
            currentIndex = 1,
            fromIndex = 3,
            toIndex = 1,
        )!!
        val (newList, newCurrent) = moved
        assertNotSame(entries, newList)
        assertEquals(listOf("qe_0_a", "qe_3_d", "qe_1_b", "qe_2_c"), newList.map { it.queueEntryId })
        assertEquals(2, newCurrent)
        // Original list remains untouched
        assertEquals(listOf("qe_0_a", "qe_1_b", "qe_2_c", "qe_3_d"), entries.map { it.queueEntryId })

        // Guards OOB and no-op moves
        assertNull(PlaybackController.applyQueueMove(entries, 1, -1, 2))
        assertNull(PlaybackController.applyQueueMove(entries, 1, 1, 4))
        assertNull(PlaybackController.applyQueueMove(entries, 1, 2, 2))
    }

    @Test
    fun snapshotValidationIgnoresPlaybackTicksWithUnchangedQueueOrder() {
        val baseEntries = listOf("a", "b", "c").mapIndexed { idx, id ->
            QueueEntry(
                queueEntryId = "qe_${idx}_$id",
                video = VideoItem(id = id, url = "https://youtu.be/$id", title = id, channelName = "ch", resumePositionMs = 1000L),
            )
        }
        val snapshotIds = baseEntries.map { it.queueEntryId }
        // Simulate unrelated position/resume updates while isPlaying/buffering ticks fire
        val afterPlaybackTick = baseEntries.map {
            it.copy(video = it.video.copy(resumePositionMs = it.video.resumePositionMs + 5000L))
        }.map { it.queueEntryId }

        assertTrue(QueueDragMath.isSnapshotValid(snapshotIds, afterPlaybackTick))
    }

    @Test
    fun dynamicHeaderDetectionAndMidListReanchorGuard() {
        val queueIds = listOf("q0", "q1", "q2", "q3", "q4", "q5")
        // Simulate 6 conditional header items above the queue and scrolling so q2 is at top (listIndex = 8)
        val visibleSlots = listOf(
            QueueVisibleSlot(listIndex = 8, key = "q2", contentType = QueueDragMath.QUEUE_ROW_CONTENT_TYPE),
            QueueVisibleSlot(listIndex = 9, key = "q3", contentType = QueueDragMath.QUEUE_ROW_CONTENT_TYPE),
            QueueVisibleSlot(listIndex = 10, key = "q4", contentType = QueueDragMath.QUEUE_ROW_CONTENT_TYPE),
            QueueVisibleSlot(listIndex = 11, key = "q5", contentType = QueueDragMath.QUEUE_ROW_CONTENT_TYPE),
        )
        val firstVisQueueIdx = QueueDragMath.resolveFirstVisibleQueueIndex(visibleSlots, queueIds)
        val headerCount = QueueDragMath.resolveDynamicHeaderCount(visibleSlots, queueIds, fallbackHeaderCount = 5)
        assertEquals(2, firstVisQueueIdx)
        assertEquals(6, headerCount)

        // Mid-list swap (q4 <-> q5) strictly below q2 skips re-anchoring
        assertFalse(QueueDragMath.shouldReanchorOnSwap(fromQueueIndex = 4, toQueueIndex = 5, firstVisibleQueueIndex = firstVisQueueIdx))
        // Swap touching top-visible q2 triggers re-anchoring
        assertTrue(QueueDragMath.shouldReanchorOnSwap(fromQueueIndex = 2, toQueueIndex = 3, firstVisibleQueueIndex = firstVisQueueIdx))
        assertTrue(QueueDragMath.shouldReanchorOnSwap(fromQueueIndex = 3, toQueueIndex = 2, firstVisibleQueueIndex = firstVisQueueIdx))

        // When no queue rows are visible yet, fallback header count is used safely
        val headersOnly = listOf(QueueVisibleSlot(listIndex = 0, key = "watch_meta", contentType = "meta"))
        assertEquals(0, QueueDragMath.resolveFirstVisibleQueueIndex(headersOnly, queueIds))
        assertEquals(5, QueueDragMath.resolveDynamicHeaderCount(headersOnly, queueIds, fallbackHeaderCount = 5))
    }
}
