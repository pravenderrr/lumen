package com.example.domain

import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.VideoItem
import com.example.util.DateTimeFormatters
import java.util.Locale

object VideoSorter {

    /** Exact ordered list of sort options exposed for the Subscriptions Feed. */
    val SUBSCRIPTION_FEED_SORT_OPTIONS: List<SortOption> = listOf(
        SortOption.NEWEST_TO_OLDEST,
        SortOption.OLDEST_TO_NEWEST,
        SortOption.DURATION,
        SortOption.DURATION_SHORTEST,
        SortOption.MOST_POPULAR,
        SortOption.TITLE_AZ,
        SortOption.TITLE_ZA,
        SortOption.CHANNEL_AZ,
    )

    /**
     * Stated canonical direction for each Subscriptions Feed sort option:
     * - DESC (`false`): Newest First, Longest First, Most Views, Title (Z–A)
     * - ASC (`true`): Oldest First, Shortest First, Title (A–Z), Channel (A–Z)
     */
    fun canonicalAscendingFor(option: SortOption): Boolean = when (option) {
        SortOption.OLDEST_TO_NEWEST,
        SortOption.DURATION_SHORTEST,
        SortOption.TITLE_AZ,
        SortOption.CHANNEL_AZ,
        SortOption.CUSTOM_ORDER -> true
        else -> false
    }

    /** Returns [preference] normalized to its stated canonical direction for Subscriptions Feed. */
    fun canonicalSubscriptionSort(preference: SortPreference): SortPreference =
        preference.copy(ascending = canonicalAscendingFor(preference.option))

    private val tieBreaker: Comparator<VideoItem> =
        compareByDescending<VideoItem> { it.fetchedAtMs }
            .thenBy { it.id }

    fun sortVideos(
        videos: List<VideoItem>,
        preference: SortPreference,
    ): List<VideoItem> {
        if (videos.size <= 1) return videos
        val comparator: Comparator<VideoItem> = when (preference.option) {
            SortOption.CUSTOM_ORDER ->
                compareBy<VideoItem> { it.positionOrder }.then(tieBreaker)

            SortOption.RECENTLY_ADDED,
            SortOption.LAST_WATCHED, ->
                if (preference.ascending) {
                    compareBy<VideoItem> { it.addedAtMs }.then(tieBreaker)
                } else {
                    compareByDescending<VideoItem> { it.addedAtMs }.then(tieBreaker)
                }

            SortOption.NEWEST_TO_OLDEST ->
                if (preference.ascending) oldestFirstComparator else newestFirstComparator

            SortOption.OLDEST_TO_NEWEST -> oldestFirstComparator

            SortOption.DURATION ->
                if (preference.ascending) shortestDurationFirstComparator else longestDurationFirstComparator

            SortOption.DURATION_SHORTEST -> shortestDurationFirstComparator

            SortOption.MOST_POPULAR ->
                if (preference.ascending) {
                    compareBy<VideoItem> { if (it.viewCount > 0L) 0 else 1 }
                        .thenBy { it.viewCount.coerceAtLeast(0L) }
                        .then(tieBreaker)
                } else {
                    compareBy<VideoItem> { if (it.viewCount > 0L) 0 else 1 }
                        .thenByDescending { it.viewCount }
                        .then(tieBreaker)
                }

            SortOption.TITLE_AZ ->
                if (preference.ascending) {
                    compareBy<VideoItem> { it.title.lowercase(Locale.ENGLISH) }.then(tieBreaker)
                } else {
                    compareByDescending<VideoItem> { it.title.lowercase(Locale.ENGLISH) }.then(tieBreaker)
                }

            SortOption.TITLE_ZA ->
                compareByDescending<VideoItem> { it.title.lowercase(Locale.ENGLISH) }.then(tieBreaker)

            SortOption.CHANNEL_AZ ->
                if (preference.ascending) {
                    compareBy<VideoItem> { it.channelName.lowercase(Locale.ENGLISH) }.then(tieBreaker)
                } else {
                    compareByDescending<VideoItem> { it.channelName.lowercase(Locale.ENGLISH) }.then(tieBreaker)
                }
        }
        return videos.sortedWith(comparator)
    }

    private val newestFirstComparator: Comparator<VideoItem> =
        compareBy<VideoItem> { if (effectivePublishedEpochMs(it) > 0L) 0 else 1 }
            .thenByDescending { effectivePublishedEpochMs(it) }
            .then(tieBreaker)

    private val oldestFirstComparator: Comparator<VideoItem> =
        compareBy<VideoItem> { if (effectivePublishedEpochMs(it) > 0L) 0 else 1 }
            .thenBy { effectivePublishedEpochMs(it) }
            .then(tieBreaker)

    private val longestDurationFirstComparator: Comparator<VideoItem> =
        compareBy<VideoItem> { if (it.durationSeconds > 0L) 0 else 1 }
            .thenByDescending { it.durationSeconds }
            .then(tieBreaker)

    private val shortestDurationFirstComparator: Comparator<VideoItem> =
        compareBy<VideoItem> { if (it.durationSeconds > 0L) 0 else 1 }
            .thenBy { it.durationSeconds }
            .then(tieBreaker)

    /**
     * Resolves true numeric upload epoch milliseconds without ever falling back to addedAtMs
     * (ingestion time) ahead of uploadDateText. Unknown/missing dates return 0L so comparators
     * pin them strictly to the bottom for both Newest and Oldest sorts.
     */
    fun effectivePublishedEpochMs(
        video: VideoItem,
        fallbackReferenceMs: Long = video.fetchedAtMs,
    ): Long {
        if (video.publishedAtMs > 0L) return video.publishedAtMs
        if (video.uploadDateText.isNotBlank()) {
            val ref = fallbackReferenceMs.takeIf { it > 0L } ?: 0L
            val parsed = DateTimeFormatters.parseUploadDateDisplay(
                offsetDateTime = null,
                textualUploadDate = video.uploadDateText,
                referenceEpochMs = ref,
            )
            if (parsed.epochMs > 0L) return parsed.epochMs
        }
        return 0L
    }

    /**
     * Converts textual relative dates like "3 hours ago", "yesterday", "a week ago",
     * "Streamed 4 hours ago" into a comparable epoch timestamp anchored strictly to [referenceEpochMs].
     */
    fun parseRelativeUploadAgeMs(
        text: String,
        referenceEpochMs: Long = System.currentTimeMillis(),
    ): Long = DateTimeFormatters.parseRelativeUploadEpochMs(text, referenceEpochMs)
}
