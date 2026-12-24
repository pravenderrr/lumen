package com.example

import com.example.domain.VideoSorter
import com.example.model.SortOption
import com.example.model.SortPreference
import com.example.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset

class VideoSorterTest {

    private val anchor = OffsetDateTime.of(2026, 12, 24, 12, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
    private val hour = 3_600_000L
    private val day = 86_400_000L

    private fun video(
        id: String,
        title: String = "Title $id",
        channelName: String = "Channel $id",
        durationSeconds: Long = 300L,
        viewCount: Long = 1000L,
        uploadDateText: String = "",
        publishedAtMs: Long = 0L,
        addedAtMs: Long = 0L,
        fetchedAtMs: Long = anchor,
    ) = VideoItem(
        id = id,
        url = "https://youtube.com/watch?v=$id",
        title = title,
        channelName = channelName,
        channelId = "ch_$channelName",
        durationSeconds = durationSeconds,
        viewCount = viewCount,
        uploadDateText = uploadDateText,
        publishedAtMs = publishedAtMs,
        addedAtMs = addedAtMs,
        fetchedAtMs = fetchedAtMs,
    )

    @Test
    fun `newest and oldest sorts pin unknown dates to bottom and merge across channels`() {
        val newest = video("newest", channelName = "Alpha", uploadDateText = "2 hours ago", fetchedAtMs = anchor)
        val middle = video("middle", channelName = "Beta", uploadDateText = "yesterday", fetchedAtMs = anchor)
        val oldest = video("oldest", channelName = "Gamma", publishedAtMs = anchor - 10L * day, fetchedAtMs = anchor)
        val unknown = video("unknown", channelName = "Delta", uploadDateText = "", publishedAtMs = 0L, addedAtMs = anchor)

        val input = listOf(unknown, oldest, newest, middle)

        val byNewest = VideoSorter.sortVideos(input, SortPreference(SortOption.NEWEST_TO_OLDEST, false))
        assertEquals(listOf("newest", "middle", "oldest", "unknown"), byNewest.map { it.id })

        val byOldest = VideoSorter.sortVideos(input, SortPreference(SortOption.OLDEST_TO_NEWEST, true))
        assertEquals(listOf("oldest", "middle", "newest", "unknown"), byOldest.map { it.id })

        // Even if caller passes ascending = false, OLDEST_TO_NEWEST remains oldest first with unknown pinned bottom
        val byOldestForced = VideoSorter.sortVideos(input, SortPreference(SortOption.OLDEST_TO_NEWEST, false))
        assertEquals(listOf("oldest", "middle", "newest", "unknown"), byOldestForced.map { it.id })
    }

    @Test
    fun `addedAtMs never overrides uploadDateText when resolving published date`() {
        val newerUpload = video("v_new", uploadDateText = "1 hour ago", addedAtMs = anchor - 5L * day, fetchedAtMs = anchor)
        val olderUpload = video("v_old", uploadDateText = "5 days ago", addedAtMs = anchor, fetchedAtMs = anchor)

        val sorted = VideoSorter.sortVideos(listOf(olderUpload, newerUpload), SortPreference(SortOption.NEWEST_TO_OLDEST, false))
        assertEquals(listOf("v_new", "v_old"), sorted.map { it.id })
    }

    @Test
    fun `duration shortest pins unknown and non-positive durations to bottom`() {
        val short = video("short", durationSeconds = 90L)
        val medium = video("med", durationSeconds = 600L)
        val long = video("long", durationSeconds = 3600L)
        val zero = video("zero", durationSeconds = 0L)
        val neg = video("neg", durationSeconds = -5L)

        val shortest = VideoSorter.sortVideos(
            listOf(zero, long, neg, short, medium),
            SortPreference(SortOption.DURATION_SHORTEST, true),
        )
        assertEquals(listOf("short", "med", "long"), shortest.take(3).map { it.id })
        assertEquals(setOf("zero", "neg"), shortest.drop(3).map { it.id }.toSet())

        val longest = VideoSorter.sortVideos(
            listOf(zero, short, long, medium),
            SortPreference(SortOption.DURATION, false),
        )
        assertEquals(listOf("long", "med", "short", "zero"), longest.map { it.id })
    }

    @Test
    fun `title, channel, popularity, and deterministic tie-breaker behave accurately`() {
        val v1 = video("a", title = "Bravo", channelName = "Zed", viewCount = 100L, publishedAtMs = anchor - hour, fetchedAtMs = anchor - 10L)
        val v2 = video("b", title = "Alpha", channelName = "Abe", viewCount = 5000L, publishedAtMs = anchor - hour, fetchedAtMs = anchor)
        val v3 = video("c", title = "Charlie", channelName = "Mid", viewCount = 0L, publishedAtMs = anchor - hour, fetchedAtMs = anchor)

        // Same publishedAtMs -> higher fetchedAtMs first, then id ascending
        val tied = VideoSorter.sortVideos(listOf(v1, v3, v2), SortPreference(SortOption.NEWEST_TO_OLDEST, false))
        assertEquals(listOf("b", "c", "a"), tied.map { it.id })

        assertEquals(
            listOf("b", "a", "c"),
            VideoSorter.sortVideos(listOf(v1, v2, v3), SortPreference(SortOption.TITLE_AZ, true)).map { it.id },
        )
        assertEquals(
            listOf("c", "a", "b"),
            VideoSorter.sortVideos(listOf(v1, v2, v3), SortPreference(SortOption.TITLE_ZA, false)).map { it.id },
        )
        assertEquals(
            listOf("b", "c", "a"),
            VideoSorter.sortVideos(listOf(v1, v2, v3), SortPreference(SortOption.CHANNEL_AZ, true)).map { it.id },
        )
        assertEquals(
            listOf("b", "a", "c"),
            VideoSorter.sortVideos(listOf(v1, v2, v3), SortPreference(SortOption.MOST_POPULAR, false)).map { it.id },
        )
    }

    @Test
    fun `subscription feed exposes exact 8 sort options`() {
        assertEquals(
            listOf(
                SortOption.NEWEST_TO_OLDEST,
                SortOption.OLDEST_TO_NEWEST,
                SortOption.DURATION,
                SortOption.DURATION_SHORTEST,
                SortOption.MOST_POPULAR,
                SortOption.TITLE_AZ,
                SortOption.TITLE_ZA,
                SortOption.CHANNEL_AZ,
            ),
            VideoSorter.SUBSCRIPTION_FEED_SORT_OPTIONS,
        )
    }
}
