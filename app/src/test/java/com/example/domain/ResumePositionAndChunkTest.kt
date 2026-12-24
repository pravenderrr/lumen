package com.example.domain

import com.example.downloads.DownloadSpeedFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumePositionAndChunkTest {

    @Test
    fun resumePolicy_rejectsPositionsUnderFiveSeconds() {
        assertEquals(0L, ResumePositionPolicy.eligibleResumeMs(0L, 120_000L))
        assertEquals(0L, ResumePositionPolicy.eligibleResumeMs(4_999L, 120_000L))
    }

    @Test
    fun resumePolicy_acceptsValidMidVideoPosition() {
        assertEquals(5_000L, ResumePositionPolicy.eligibleResumeMs(5_000L, 120_000L))
        assertEquals(60_000L, ResumePositionPolicy.eligibleResumeMs(60_000L, 120_000L))
        assertEquals(42_000L, ResumePositionPolicy.eligibleResumeMs(42_000L, 0L))
    }

    @Test
    fun resumePolicy_rejectsNearEndAndOverNinetyFivePercent() {
        // Within 10s of end on a 60s video (50s+)
        assertEquals(0L, ResumePositionPolicy.eligibleResumeMs(50_000L, 60_000L))
        assertEquals(0L, ResumePositionPolicy.eligibleResumeMs(55_000L, 60_000L))
        // >= 95% on a long 1000s video (950s is 50s before end, so only ratio rejects it)
        assertEquals(0L, ResumePositionPolicy.eligibleResumeMs(950_000L, 1_000_000L))
        assertEquals(949_000L, ResumePositionPolicy.eligibleResumeMs(949_000L, 1_000_000L))
    }

    @Test
    fun chunkPlanner_splitsExactNonOverlappingRanges() {
        val total = 9L * 1024L * 1024L + 123L
        val chunkSize = 2L * 1024L * 1024L
        val chunks = DownloadChunkPlanner.planChunks(total, chunkSize)

        assertEquals(5, chunks.size)
        assertEquals(0L, chunks.first().start)
        assertEquals(total - 1L, chunks.last().end)
        assertEquals(total, chunks.sumOf { it.length })

        for (i in 1 until chunks.size) {
            assertEquals(chunks[i - 1].end + 1L, chunks[i].start)
            assertEquals(i, chunks[i].index)
        }
    }

    @Test
    fun chunkPlanner_returnsEmptyForInvalidSizes() {
        assertTrue(DownloadChunkPlanner.planChunks(0L, 2_097_152L).isEmpty())
        assertTrue(DownloadChunkPlanner.planChunks(-5L, 2_097_152L).isEmpty())
        assertTrue(DownloadChunkPlanner.planChunks(1_000L, 0L).isEmpty())
    }

    @Test
    fun contentRangeValidation_requiresMatchingStartAndValidBounds() {
        assertEquals(
            2_097_152L,
            DownloadChunkPlanner.parseAndValidateContentRangeStart("bytes 2097152-4194303/10485760", 2_097_152L),
        )
        assertNotNull(
            DownloadChunkPlanner.parseAndValidateContentRangeStart("bytes 0-100/*", 0L),
        )
        // Mismatched start byte MUST be rejected
        assertNull(
            DownloadChunkPlanner.parseAndValidateContentRangeStart("bytes 0-2097151/10485760", 2_097_152L),
        )
        // Inverted range or malformed header MUST be rejected
        assertNull(
            DownloadChunkPlanner.parseAndValidateContentRangeStart("bytes 500-100/1000", 500L),
        )
        assertNull(DownloadChunkPlanner.parseAndValidateContentRangeStart(null, 0L))
        assertNull(DownloadChunkPlanner.parseAndValidateContentRangeStart("invalid", 0L))
    }

    @Test
    fun speedFormatter_formatsSpeedMbAndEtaCleanly() {
        assertEquals("0 KB/s", DownloadSpeedFormatter.formatSpeed(0L))
        assertEquals("512 KB/s", DownloadSpeedFormatter.formatSpeed(512L * 1024L))
        assertEquals("2.5 MB/s", DownloadSpeedFormatter.formatSpeed((2.5 * 1024 * 1024).toLong()))
        assertEquals("10.0 MB", DownloadSpeedFormatter.formatMb(10L * 1024L * 1024L))
        assertEquals("45s", DownloadSpeedFormatter.formatEta(45L))
        assertEquals("2m 5s", DownloadSpeedFormatter.formatEta(125L))
        assertEquals("1h 1m", DownloadSpeedFormatter.formatEta(3660L))
    }
}
