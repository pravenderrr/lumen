package com.example

import com.example.domain.VideoContentFilter
import com.example.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoContentFilterTest {

    @Test
    fun filterVideos_excludesShortsLiveDislikedCooldownAndDuplicates() {
        val items = listOf(
            VideoItem(id = "vod1", url = "https://youtu.be/vod1", title = "Great Documentary", channelName = "Sci", durationSeconds = 900),
            VideoItem(id = "vod1", url = "https://youtu.be/vod1", title = "Duplicate", channelName = "Sci", durationSeconds = 900),
            VideoItem(id = "short1", url = "https://youtube.com/shorts/short1", title = "Quick clip", channelName = "Clip", durationSeconds = 40),
            VideoItem(id = "short2", url = "https://youtu.be/short2", title = "Cool trick #Shorts", channelName = "Clip", durationSeconds = 55),
            VideoItem(id = "live1", url = "https://youtu.be/live1", title = "24/7 LoFi", channelName = "Radio", durationSeconds = 0, isLive = true),
            VideoItem(id = "prem1", url = "https://youtu.be/prem1", title = "Upcoming", channelName = "News", durationSeconds = 0, uploadDateText = "Premieres in 2 hours"),
            VideoItem(id = "bad1", url = "https://youtu.be/bad1", title = "Disliked", channelName = "Meh", durationSeconds = 500),
            VideoItem(id = "cool1", url = "https://youtu.be/cool1", title = "Cooldown", channelName = "Seen", durationSeconds = 500),
        )

        val filtered = VideoContentFilter.filterVideos(
            items = items,
            hideShorts = true,
            dislikedIds = setOf("bad1"),
            recentCooldownIds = setOf("cool1"),
            excludeLive = true,
        )

        assertEquals(listOf("vod1"), filtered.map { it.id })
    }

    @Test
    fun isLiveOrUnfinished_detectsZeroDurationAndLiveUrl() {
        assertTrue(VideoContentFilter.isLiveOrUnfinished(isLive = false, durationSeconds = 0L, url = "https://youtu.be/abc"))
        assertTrue(VideoContentFilter.isLiveOrUnfinished(isLive = false, durationSeconds = 120L, url = "https://youtube.com/live/abc"))
        assertFalse(VideoContentFilter.isLiveOrUnfinished(isLive = false, durationSeconds = 120L, url = "https://youtu.be/abc", uploadDateText = "2 days ago"))
    }
}
