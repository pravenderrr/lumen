package com.example

import com.example.data.local.ChannelGroupCrossRef
import com.example.data.local.ChannelGroupEntity
import com.example.data.local.LikedVideoEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.WatchLaterEntity
import com.example.data.repository.LumenBackupSnapshot
import com.example.domain.ExportFormat
import com.example.domain.ExportSelection
import com.example.domain.LumenExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LumenExporterTest {

    private val sampleSnapshot = LumenBackupSnapshot(
        subscriptions = listOf(
            SubscriptionEntity("UCaaaaaaaaaaaaaaaaaaaaaa", "https://www.youtube.com/channel/UCaaaaaaaaaaaaaaaaaaaaaa", "Tech Channel"),
        ),
        channelGroups = listOf(
            ChannelGroupEntity(groupId = 1L, name = "Tech", sortOrder = 0, isPinned = true),
        ),
        groupCrossRefs = listOf(ChannelGroupCrossRef("UCaaaaaaaaaaaaaaaaaaaaaa", 1L)),
        playlists = listOf(
            PlaylistEntity(playlistId = "pl_1", name = "Favorites", isPinned = true),
        ),
        playlistItems = listOf(
            PlaylistItemEntity("pl_1", "vid_1", 0, "https://youtu.be/vid_1", "Video One", "Tech Channel", "UC1", "https://youtube.com/channel/UC1", "", "", 300L),
        ),
        watchHistory = listOf(
            WatchHistoryEntity("vid_h", "https://youtu.be/vid_h", "History Vid", "Chan", "UC2", "https://youtube.com/channel/UC2", "", "", 420L, 12000L, 1700000000000L),
        ),
        watchLater = listOf(
            WatchLaterEntity("vid_w", "https://youtu.be/vid_w", "Later Vid", "Chan", "UC3", "https://youtube.com/channel/UC3", "", "", 600L),
        ),
        likedVideos = listOf(
            LikedVideoEntity("vid_l", "https://youtu.be/vid_l", "Liked Vid", "Chan", "UC4", "https://youtube.com/channel/UC4", "", "", 180L),
        ),
        searchHistory = listOf(
            SearchHistoryEntity("secret query"),
        ),
    )

    @Test
    fun exportLumenFullBackup_respectsSelectiveFlagsAndRoundTrips() {
        val json = LumenExporter.exportToJson(
            snapshot = sampleSnapshot,
            selection = ExportSelection(searchHistory = false),
            format = ExportFormat.LUMEN_FULL_BACKUP,
            now = Date(1700000000000L),
        )

        assertFalse("Search history must be omitted when unchecked", json.contains("secret query"))
        val rootObj = org.json.JSONObject(json)
        assertEquals(1, rootObj.getInt("schemaVersion"))
        assertTrue(Regex("""^\d{2}/\d{2}/\d{4} \d{2}:\d{2}:\d{2}$""").matches(rootObj.getString("exportedAt")))

        val parsed = LumenExporter.parseBackupJson(json).getOrThrow()
        assertEquals(1, parsed.subscriptions.size)
        assertEquals(1, parsed.channelGroups.size)
        assertTrue(parsed.channelGroups[0].isPinned)
        assertEquals(1, parsed.playlists.size)
        assertTrue(parsed.playlists[0].isPinned)
        assertEquals(1, parsed.playlistItems.size)
        assertEquals(1, parsed.watchHistory.size)
        assertEquals(1, parsed.watchLater.size)
        assertEquals(1, parsed.likedVideos.size)
        assertEquals(0, parsed.searchHistory.size)
    }

    @Test
    fun exportNewPipeSubscriptions_containsValidArray() {
        val json = LumenExporter.exportToJson(
            snapshot = sampleSnapshot,
            selection = ExportSelection(),
            format = ExportFormat.NEWPIPE_SUBSCRIPTIONS,
        )
        assertTrue(json.contains("\"subscriptions\""))
        assertTrue(json.contains("\"service_id\": 0"))
        assertTrue(json.contains("UCaaaaaaaaaaaaaaaaaaaaaa"))
    }
}
