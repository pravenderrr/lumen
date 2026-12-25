package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LumenDao
import com.example.data.local.LumenDatabase
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistItemEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaylistOrganizerDaoTest {

    private lateinit var db: LumenDatabase
    private lateinit var dao: LumenDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LumenDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.dao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun item(playlistId: String, videoId: String, position: Int = 0, thumb: String = "https://img/$videoId.jpg") =
        PlaylistItemEntity(
            playlistId = playlistId,
            videoId = videoId,
            position = position,
            url = "https://youtube.com/watch?v=$videoId",
            title = "Video $videoId",
            channelName = "Channel",
            channelId = "ch1",
            channelUrl = "https://youtube.com/channel/ch1",
            channelAvatarUrl = "",
            thumbnailUrl = thumb,
            durationSeconds = 120L,
        )

    private suspend fun seedPlaylist(id: String, name: String, cover: String = "") {
        dao.upsertPlaylist(PlaylistEntity(playlistId = id, name = name, coverThumbnailUrl = cover, isLocal = true))
    }

    @Test
    fun addItemsToPlaylists_skipsDuplicates_incrementsPositions_andSetsEmptyCover() = runTest {
        seedPlaylist("p1", "Workout", cover = "")
        seedPlaylist("p2", "Focus", cover = "https://existing-cover.jpg")
        dao.upsertPlaylistItem(item("p1", "v1", position = 0))
        dao.upsertPlaylistItem(item("p2", "v2", position = 0))

        val incoming = listOf(item("src", "v1"), item("src", "v2"), item("src", "v3"), item("src", "v2"))
        val result = dao.addItemsToPlaylists(setOf("p1", "p2"), incoming)

        // p1 already had v1 -> adds v2, v3 (2 new, 1 skipped)
        // p2 already had v2 -> adds v1, v3 (2 new, 1 skipped)
        assertEquals(4, result.addedTotal)
        assertEquals(2, result.skippedDuplicates)
        assertEquals(2, result.targetPlaylistCount)

        val p1Items = dao.getPlaylistItems("p1")
        assertEquals(listOf("v1", "v2", "v3"), p1Items.map { it.videoId })
        assertEquals(listOf(0, 1, 2), p1Items.map { it.position })
        assertEquals("https://img/v2.jpg", dao.getPlaylist("p1")?.coverThumbnailUrl)

        val p2Items = dao.getPlaylistItems("p2")
        assertEquals(listOf("v2", "v1", "v3"), p2Items.map { it.videoId })
        assertEquals(listOf(0, 1, 2), p2Items.map { it.position })
        assertEquals("https://existing-cover.jpg", dao.getPlaylist("p2")?.coverThumbnailUrl)
    }

    @Test
    fun moveItemsBetweenPlaylists_copiesRemovesCompacts_andUndoRestoresExactState() = runTest {
        seedPlaylist("src", "Source")
        seedPlaylist("t1", "Target 1")
        seedPlaylist("t2", "Target 2")
        dao.upsertPlaylistItems(
            listOf(
                item("src", "v1", position = 0),
                item("src", "v2", position = 1),
                item("src", "v3", position = 2),
                item("src", "v4", position = 3),
                // Pre-existing item in target 1 that overlaps with moved selection
                item("t1", "v2", position = 0),
            ),
        )

        val snapshot = dao.moveItemsBetweenPlaylists(
            sourcePlaylistId = "src",
            targetPlaylistIds = setOf("t1", "t2"),
            items = listOf(item("src", "v2"), item("src", "v3")),
        )

        // Source removed v2 and v3 and compacted positions to 0..1
        val srcAfter = dao.getPlaylistItems("src")
        assertEquals(listOf("v1", "v4"), srcAfter.map { it.videoId })
        assertEquals(listOf(0, 1), srcAfter.map { it.position })

        // Target 1 skipped duplicate v2 and appended v3
        val t1After = dao.getPlaylistItems("t1")
        assertEquals(listOf("v2", "v3"), t1After.map { it.videoId })
        assertEquals(listOf(0, 1), t1After.map { it.position })

        // Target 2 received both v2 and v3
        val t2After = dao.getPlaylistItems("t2")
        assertEquals(listOf("v2", "v3"), t2After.map { it.videoId })
        assertEquals(listOf(0, 1), t2After.map { it.position })

        // Undo restores source original order and keeps pre-existing v2 in t1 untouched!
        dao.restoreMoveSnapshot(snapshot)

        val srcRestored = dao.getPlaylistItems("src")
        assertEquals(listOf("v1", "v2", "v3", "v4"), srcRestored.map { it.videoId })
        assertEquals(listOf(0, 1, 2, 3), srcRestored.map { it.position })

        val t1Restored = dao.getPlaylistItems("t1")
        assertEquals(listOf("v2"), t1Restored.map { it.videoId })
        assertEquals(listOf(0), t1Restored.map { it.position })

        assertTrue(dao.getPlaylistItems("t2").isEmpty())
    }

    @Test
    fun moveItemsBetweenPlaylists_preservesItemsWhenSourceIncludedInTargets() = runTest {
        seedPlaylist("src", "Source")
        seedPlaylist("t1", "Target 1")
        dao.upsertPlaylistItems(
            listOf(
                item("src", "v1", position = 0),
                item("src", "v2", position = 1),
            ),
        )

        val snapshot = dao.moveItemsBetweenPlaylists(
            sourcePlaylistId = "src",
            targetPlaylistIds = setOf("src", "t1"),
            items = listOf(item("src", "v1")),
        )

        assertTrue(snapshot.removedSourceItems.isEmpty())
        assertEquals(listOf("v1", "v2"), dao.getPlaylistItems("src").map { it.videoId })
        assertEquals(listOf("v1"), dao.getPlaylistItems("t1").map { it.videoId })
    }

    @Test
    fun removeDuplicateItemsFromPlaylist_compactsGappedPositions() = runTest {
        seedPlaylist("p1", "Gapped")
        dao.upsertPlaylistItems(
            listOf(
                item("p1", "v1", position = 2),
                item("p1", "v2", position = 7),
                item("p1", "v3", position = 15),
            ),
        )

        val removed = dao.removeDuplicateItemsFromPlaylist("p1")
        assertEquals(0, removed)

        val compacted = dao.getPlaylistItems("p1")
        assertEquals(listOf("v1", "v2", "v3"), compacted.map { it.videoId })
        assertEquals(listOf(0, 1, 2), compacted.map { it.position })
    }

    @Test
    fun mergePlaylists_safeCopyKeepsSources_andDeleteOptionRemovesSources() = runTest {
        seedPlaylist("s1", "Mix 1")
        seedPlaylist("s2", "Mix 2")
        seedPlaylist("dst", "All Mix")
        dao.upsertPlaylistItems(
            listOf(
                item("s1", "v1", position = 0),
                item("s1", "v2", position = 1),
                item("s2", "v2", position = 0),
                item("s2", "v3", position = 1),
                item("dst", "v1", position = 0),
            ),
        )

        val addedSafe = dao.mergePlaylists(setOf("s1", "s2"), "dst", deleteSources = false)
        assertEquals(2, addedSafe) // v2 and v3 added; v1 already existed
        assertEquals(listOf("v1", "v2", "v3"), dao.getPlaylistItems("dst").map { it.videoId })
        assertNotNull(dao.getPlaylist("s1"))
        assertNotNull(dao.getPlaylist("s2"))

        val addedDelete = dao.mergePlaylists(setOf("s1"), "dst", deleteSources = true)
        assertEquals(0, addedDelete)
        assertNull(dao.getPlaylist("s1"))
        assertNotNull(dao.getPlaylist("s2"))
    }
}
