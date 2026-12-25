package com.example.playback

import com.example.config.AppConfig
import com.example.data.preferences.AppPreferences
import com.example.model.SponsorSegment
import com.example.ui.navigation.PipController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PipSponsorCooldownTest {

    @Test
    fun pipDefaultsToDisabled() {
        assertFalse(AppConfig.DEFAULT_PIP_ENABLED)
        assertFalse(AppPreferences().pipEnabled)
    }

    @Test
    fun pipAspectRatioClampsAndDefaultsProperly() {
        // Unknown dimensions fallback to 16:9
        assertEquals(16 to 9, PipController.computeClampedAspectRatioPair(0, 0))
        assertEquals(16 to 9, PipController.computeClampedAspectRatioPair(-10, 1080))

        // Standard landscape 16:9
        val (w16, h16) = PipController.computeClampedAspectRatioPair(1920, 1080)
        assertEquals(1.777f, w16.toFloat() / h16.toFloat(), 0.01f)

        // Vertical Short 9:16
        val (w9, h9) = PipController.computeClampedAspectRatioPair(1080, 1920)
        assertEquals(0.562f, w9.toFloat() / h9.toFloat(), 0.01f)

        // Ultra-wide 21:9
        val (w21, h21) = PipController.computeClampedAspectRatioPair(2560, 1080)
        assertEquals(2.370f, w21.toFloat() / h21.toFloat(), 0.01f)

        // Extreme wide clamped to 2.39
        assertEquals(239 to 100, PipController.computeClampedAspectRatioPair(4000, 500))

        // Extreme vertical clamped to 0.419
        assertEquals(419 to 1000, PipController.computeClampedAspectRatioPair(300, 2000))
    }

    @Test
    fun sponsorBlockNeverAutoSkipsHighlightSegments() {
        val highlight = SponsorSegment(
            uuid = "hl-1",
            category = "poi_highlight",
            startMs = 45_000L,
            endMs = 45_000L,
        )
        val sponsor = SponsorSegment(
            uuid = "sp-1",
            category = "sponsor",
            startMs = 10_000L,
            endMs = 30_000L,
        )

        assertFalse(SponsorBlockController.isAutoSkippable(highlight, 45_000L))
        assertTrue(SponsorBlockController.isAutoSkippable(sponsor, 12_000L))
        assertTrue("poi_highlight" in AppConfig.ALL_SPONSORBLOCK_CATEGORIES)

        var clockMs = 5_000L
        val controller = SponsorBlockController(elapsedMsProvider = { clockMs })
        val segments = listOf(highlight, sponsor)

        assertNull(
            controller.findSkipCandidate(
                videoId = "abc12345678",
                positionMs = 45_000L,
                segments = segments,
                isPlaying = true,
                enabled = true,
            ),
        )

        val skipped = controller.findSkipCandidate(
            videoId = "abc12345678",
            positionMs = 12_000L,
            segments = segments,
            isPlaying = true,
            enabled = true,
        )
        assertNotNull(skipped)
        assertEquals("sp-1", skipped?.uuid)

        // Re-evaluating same sponsor segment should not skip again
        clockMs += 5_000L
        assertNull(
            controller.findSkipCandidate(
                videoId = "abc12345678",
                positionMs = 13_000L,
                segments = segments,
                isPlaying = true,
                enabled = true,
            ),
        )
    }

    @Test
    fun cooldownPruningRemovesExpiredEntriesInPlace() {
        val now = 10_000_000L
        val window = AppConfig.COOLDOWN_WINDOW_MS
        val map = mutableMapOf(
            "expired_exact" to (now - window),
            "expired_old" to (now - window - 60_000L),
            "active_recent" to (now - 1_000L),
            "active_edge" to (now - window + 1L),
        )

        val active = QueueRadioCoordinator.pruneExpiredAndCollectCooldownIds(
            timestamps = map,
            nowMs = now,
            windowMs = window,
        )

        assertEquals(setOf("active_recent", "active_edge"), active)
        assertEquals(setOf("active_recent", "active_edge"), map.keys)
    }
}
