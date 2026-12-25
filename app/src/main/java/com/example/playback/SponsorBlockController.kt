package com.example.playback

import android.os.SystemClock
import com.example.config.AppConfig
import com.example.model.SponsorSegment

/**
 * Coordinates SponsorBlock auto-skipping with a strict per-videoId skipped-set and
 * 1500ms post-skip cooldown so rapid re-skip loops can never freeze or crash ExoPlayer.
 */
class SponsorBlockController(
    private val elapsedMsProvider: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private var activeVideoId: String = ""
    private val skippedUuids = HashSet<String>()
    private var lastSkipElapsedMs: Long = 0L

    fun resetForVideo(videoId: String) {
        activeVideoId = videoId
        skippedUuids.clear()
        lastSkipElapsedMs = 0L
    }

    fun markSkipped(uuid: String) {
        skippedUuids.add(uuid)
        lastSkipElapsedMs = elapsedMsProvider()
    }

    fun findSkipCandidate(
        videoId: String,
        positionMs: Long,
        segments: List<SponsorSegment>,
        isPlaying: Boolean,
        enabled: Boolean,
    ): SponsorSegment? {
        if (!enabled || !isPlaying || segments.isEmpty()) return null
        if (videoId != activeVideoId) {
            resetForVideo(videoId)
        }
        val now = elapsedMsProvider()
        if (lastSkipElapsedMs > 0L && now - lastSkipElapsedMs < AppConfig.SPONSORBLOCK_SKIP_COOLDOWN_MS) {
            return null
        }
        val hit = segments.firstOrNull { seg ->
            isAutoSkippable(seg, positionMs) && seg.uuid !in skippedUuids
        } ?: return null
        markSkipped(hit.uuid)
        return hit
    }

    companion object {
        const val CATEGORY_HIGHLIGHT = "poi_highlight"

        fun isAutoSkippable(segment: SponsorSegment, positionMs: Long): Boolean {
            if (segment.category == CATEGORY_HIGHLIGHT) return false
            return positionMs in segment.startMs until (segment.endMs - 300L)
        }
    }
}
