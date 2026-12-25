package com.example.playback

import com.example.config.AppConfig
import com.example.data.repository.LumenRepository
import com.example.domain.RecommendationEngine
import com.example.model.VideoItem
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates algorithmic Up Next population (strictly for GENERAL_FEED scope)
 * and tracks per-session cooldown timestamps so repeats are suppressed.
 */
class QueueRadioCoordinator(
    private val repository: LumenRepository,
) {
    private val sessionPlayedTimestamps = ConcurrentHashMap<String, Long>()

    fun markPlayed(videoId: String) {
        if (videoId.isNotBlank()) {
            sessionPlayedTimestamps[videoId] = System.currentTimeMillis()
        }
    }

    suspend fun buildRankedUpNext(
        seedVideo: VideoItem,
        related: List<VideoItem>,
        hideShorts: Boolean,
    ): List<VideoItem> {
        val disliked = repository.getDislikedIds()
        val affinities = repository.getTopAffinityScores()
        val subs = repository.getAllSubscriptions().map { it.channelId }.toSet()
        val likedChannelIds = repository.getLikedChannelIds().toSet()
        val cooldownIds = pruneExpiredAndCollectCooldownIds(
            timestamps = sessionPlayedTimestamps,
            nowMs = System.currentTimeMillis(),
        )

        return RecommendationEngine.buildUpNextQueue(
            relatedCandidates = related,
            seedVideo = seedVideo,
            hideShorts = hideShorts,
            dislikedIds = disliked,
            recentCooldownIds = cooldownIds,
            channelAffinities = affinities,
            subscribedChannelIds = subs,
            likedChannelIds = likedChannelIds,
            maxCount = AppConfig.RELATED_QUEUE_TARGET_MAX,
        )
    }

    companion object {
        /**
         * Removes expired cooldown timestamps in-place and returns the active cooldown video IDs.
         */
        fun pruneExpiredAndCollectCooldownIds(
            timestamps: MutableMap<String, Long>,
            nowMs: Long,
            windowMs: Long = AppConfig.COOLDOWN_WINDOW_MS,
        ): Set<String> {
            val active = HashSet<String>()
            val iterator = timestamps.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (nowMs - entry.value >= windowMs) {
                    iterator.remove()
                } else {
                    active.add(entry.key)
                }
            }
            return active
        }
    }
}
