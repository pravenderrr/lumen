package com.example

import com.example.downloads.Mp4MuxerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp4MuxerHelperTest {

    @Test
    fun computeSafeStartOffsetUs_nearZeroSamplesReturnZero() {
        // Out-of-order H.264 B-frames starting near 0 µs (e.g., 33ms, 0ms, 66ms) must not shift
        val videoPts = listOf(66_667L, 0L, 33_333L, 133_333L, 100_000L)
        val audioPts = listOf(0L, 21_333L, 42_667L)
        assertEquals(0L, Mp4MuxerHelper.computeSafeStartOffsetUs(videoPts, audioPts))
    }

    @Test
    fun computeSafeStartOffsetUs_shiftsSharedOffsetSoBFramesStayNonNegative() {
        // First decoded I-frame has higher PTS than following B-frame; shared min must be picked
        val videoPts = listOf(1_066_667L, 1_000_000L, 1_033_333L)
        val audioPts = listOf(1_020_000L, 1_041_333L)
        val offset = Mp4MuxerHelper.computeSafeStartOffsetUs(videoPts, audioPts)
        assertEquals(1_000_000L, offset)
        // Subtracting offset keeps every video and audio sample >= 0 µs
        assertTrue((videoPts + audioPts).all { it - offset >= 0L })
    }

    @Test
    fun computeSafeStartOffsetUs_ignoresNegativeAndHandlesEmpty() {
        assertEquals(0L, Mp4MuxerHelper.computeSafeStartOffsetUs(emptyList(), emptyList()))
        assertEquals(0L, Mp4MuxerHelper.computeSafeStartOffsetUs(listOf(-50L, -10L), emptyList()))
        assertEquals(500_000L, Mp4MuxerHelper.computeSafeStartOffsetUs(listOf(-1L, 500_000L), listOf(520_000L)))
    }

    @Test
    fun analyzePtsDeltasUs_normal30fpsBFrameReorderNotFlaggedAsBunched() {
        // Typical IBBP 30fps presentation timestamps emitted in decode order
        val reordered30fps = listOf(
            0L, 100_000L, 33_333L, 66_667L, 200_000L, 133_333L, 166_667L, 300_000L, 233_333L, 266_667L,
        )
        val (minDelta, maxDelta, bunched) = Mp4MuxerHelper.analyzePtsDeltasUs(reordered30fps)
        assertFalse(bunched)
        assertTrue(minDelta >= 33_000L)
        assertTrue(maxDelta <= 34_000L)
    }

    @Test
    fun analyzePtsDeltasUs_normal60fpsBFrameReorderNotFlaggedAsBunched() {
        val reordered60fps = listOf(
            0L, 50_000L, 16_667L, 33_333L, 100_000L, 66_667L, 83_333L,
        )
        val (minDelta, maxDelta, bunched) = Mp4MuxerHelper.analyzePtsDeltasUs(reordered60fps)
        assertFalse(bunched)
        assertTrue(minDelta >= 16_000L)
        assertTrue(maxDelta <= 17_000L)
    }

    @Test
    fun analyzePtsDeltasUs_collapsedPlusOneMicrosecondPtsFlaggedAsBunched() {
        // Regression test: old buggy muxer clamped out-of-order B-frames to lastVideoPts + 1L
        val clampedPts = listOf(0L, 100_000L, 100_001L, 100_002L, 100_003L, 100_004L)
        val (minDelta, _, bunched) = Mp4MuxerHelper.analyzePtsDeltasUs(clampedPts)
        assertTrue(bunched)
        assertEquals(1L, minDelta)
    }
}
