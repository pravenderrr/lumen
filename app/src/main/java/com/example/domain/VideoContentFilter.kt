package com.example.domain

import com.example.config.AppConfig
import com.example.model.VideoItem

object VideoContentFilter {

    fun isShortEntry(
        url: String,
        title: String = "",
        durationSeconds: Long = 0L,
        flaggedShort: Boolean = false,
    ): Boolean {
        if (flaggedShort) return true
        val lowerUrl = url.lowercase()
        if (lowerUrl.contains("/shorts/")) return true
        if (title.contains("#shorts", ignoreCase = true)) return true
        if (durationSeconds in 1L..AppConfig.SHORTS_DURATION_CUTOFF_SECONDS &&
            (lowerUrl.contains("short") || title.contains("#short", ignoreCase = true))
        ) {
            return true
        }
        return false
    }

    fun isLiveOrUnfinished(
        isLive: Boolean,
        durationSeconds: Long,
        url: String = "",
        uploadDateText: String = "",
    ): Boolean {
        if (isLive) return true
        val lowerUrl = url.lowercase()
        if (lowerUrl.contains("/live/")) return true
        val lowerDate = uploadDateText.lowercase()
        if (lowerDate.contains("streaming now") ||
            lowerDate.contains("watching") ||
            lowerDate.contains("premieres") ||
            lowerDate.contains("scheduled") ||
            lowerDate.contains("upcoming")
        ) {
            return true
        }
        // Online non-live VODs always have durationSeconds > 0
        if (durationSeconds <= 0L) return true
        return false
    }

    fun filterVideos(
        items: List<VideoItem>,
        hideShorts: Boolean,
        dislikedIds: Set<String> = emptySet(),
        recentCooldownIds: Set<String> = emptySet(),
        excludeIds: Set<String> = emptySet(),
        excludeLive: Boolean = false,
    ): List<VideoItem> {
        val seen = HashSet<String>(items.size)
        return items.filter { video ->
            if (video.id.isBlank() || !seen.add(video.id)) return@filter false
            if (video.id in excludeIds) return@filter false
            if (video.id in dislikedIds) return@filter false
            if (video.id in recentCooldownIds) return@filter false
            if (excludeLive && !video.isOfflineAvailable &&
                isLiveOrUnfinished(video.isLive, video.durationSeconds, video.url, video.uploadDateText)
            ) {
                return@filter false
            }
            if (hideShorts && isShortEntry(video.url, video.title, video.durationSeconds, video.isShort)) {
                return@filter false
            }
            true
        }
    }
}
