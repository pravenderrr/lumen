package com.example.domain

import com.example.model.HomeFilterChip
import com.example.model.VideoItem

object RecommendationEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "have", "what",
        "how", "why", "who", "when", "where", "are", "was", "were", "will", "into",
        "about", "more", "out", "new", "official", "video", "full", "episode", "part",
        "ft", "feat", "live", "best", "top", "just", "all", "can", "you", "not", "but",
        "our", "their", "one", "two", "day", "year", "time", "make", "made", "most",
        "over", "first", "last", "only", "real", "big", "every", "very", "here", "there",
    )

    fun rankFeed(
        candidates: List<VideoItem>,
        channelAffinities: Map<String, Float>,
        subscribedChannelIds: Set<String>,
        likedChannelIds: Set<String>,
        seedChannelId: String? = null,
    ): List<VideoItem> {
        if (candidates.isEmpty()) return emptyList()
        val scored = candidates
            .mapIndexed { originalIndex, video ->
                var score = 0f
                score += (candidates.size - originalIndex).coerceAtLeast(0) * 0.25f
                score += (channelAffinities[video.channelId] ?: 0f) * 0.6f
                if (video.channelId in subscribedChannelIds) score += 6f
                if (video.channelId in likedChannelIds) score += 3.5f
                if (!seedChannelId.isNullOrBlank() && video.channelId == seedChannelId) {
                    score -= 1.25f
                }
                if (video.durationSeconds >= 120L) score += 1.0f
                if (video.viewCount > 50_000L) score += 0.5f
                video to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
        return diversifyConsecutiveChannels(scored)
    }

    /**
     * Prevents monotonous runs of the same creator back-to-back in Home / Up Next feeds.
     */
    fun diversifyConsecutiveChannels(items: List<VideoItem>): List<VideoItem> {
        if (items.size <= 2) return items
        val remaining = items.toMutableList()
        val result = ArrayList<VideoItem>(items.size)
        while (remaining.isNotEmpty()) {
            val prevChannel = result.lastOrNull()?.channelId.orEmpty()
            val pickIdx = if (prevChannel.isBlank()) {
                0
            } else {
                remaining.indexOfFirst { it.channelId != prevChannel }.takeIf { it >= 0 } ?: 0
            }
            result.add(remaining.removeAt(pickIdx))
        }
        return result
    }

    fun inferTopicKeywords(
        history: List<VideoItem>,
        liked: List<VideoItem>,
        searchHistory: List<String>,
        maxCount: Int = 4,
    ): List<String> {
        val counts = mutableMapOf<String, Int>()
        searchHistory.take(6).forEach { q ->
            val cleaned = q.trim()
            if (cleaned.length in 3..24) {
                counts[cleaned] = (counts[cleaned] ?: 0) + 4
            }
        }
        val titles = (liked.take(15) + history.take(20)).map { it.title }
        for (title in titles) {
            val words = title
                .replace(Regex("[^A-Za-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 4 && it.lowercase() !in STOP_WORDS && !it.all { c -> c.isDigit() } }
            for (w in words) {
                val display = w.lowercase().replaceFirstChar { it.uppercase() }
                counts[display] = (counts[display] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .distinctBy { it.lowercase() }
            .take(maxCount)
    }

    fun defaultHomeChips(): List<HomeFilterChip> = com.example.config.AppConfig.HOME_CATEGORY_CHIPS.map { (id, label, query) ->
        val kind = when (id) {
            "for_you" -> HomeFilterChip.Kind.FOR_YOU
            "trending" -> HomeFilterChip.Kind.TRENDING
            else -> HomeFilterChip.Kind.CATEGORY
        }
        HomeFilterChip(id = id, label = label, kind = kind, keyword = query)
    }

    fun migrateHomeChip(chip: HomeFilterChip?): HomeFilterChip {
        val defaults = defaultHomeChips()
        if (chip == null || chip.id.equals("all", ignoreCase = true) || chip.kind == HomeFilterChip.Kind.ALL) {
            return defaults.first()
        }
        return defaults.firstOrNull { it.id == chip.id } ?: defaults.first()
    }

    fun buildHomeChips(
        inferredKeywords: List<String> = emptyList(),
        hasSubscriptions: Boolean = false,
    ): List<HomeFilterChip> = defaultHomeChips()

    fun buildUpNextQueue(
        relatedCandidates: List<VideoItem>,
        seedVideo: VideoItem,
        hideShorts: Boolean,
        dislikedIds: Set<String>,
        recentCooldownIds: Set<String>,
        channelAffinities: Map<String, Float>,
        subscribedChannelIds: Set<String>,
        likedChannelIds: Set<String>,
        maxCount: Int,
    ): List<VideoItem> {
        val filtered = VideoContentFilter.filterVideos(
            items = relatedCandidates,
            hideShorts = hideShorts,
            dislikedIds = dislikedIds,
            recentCooldownIds = recentCooldownIds,
            excludeIds = setOf(seedVideo.id),
            excludeLive = true,
        )
        return rankFeed(
            candidates = filtered,
            channelAffinities = channelAffinities,
            subscribedChannelIds = subscribedChannelIds,
            likedChannelIds = likedChannelIds,
            seedChannelId = seedVideo.channelId,
        ).take(maxCount)
    }
}
