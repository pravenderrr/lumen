package com.example

import com.example.data.local.DownloadEntity
import com.example.downloads.DownloadsOrganizer
import com.example.model.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsOrganizerTest {

    @Test
    fun normalizeMediaFileName_fixesMissingWrongAndDoubledExtensions() {
        assertEquals(
            "Sample Video.mp4",
            DownloadsOrganizer.normalizeMediaFileName("Sample Video", "Sample Video", "Chan", false),
        )
        assertEquals(
            "Sample Video.mp4",
            DownloadsOrganizer.normalizeMediaFileName("Sample Video.mp4.mp4", "Sample Video", "Chan", false),
        )
        assertEquals(
            "Podcast Ep 1.m4a",
            DownloadsOrganizer.normalizeMediaFileName("Podcast Ep 1.m4a.mp4", "Podcast Ep 1", "Host", true),
        )
        assertEquals(
            "Cool Track.m4a",
            DownloadsOrganizer.normalizeMediaFileName("Cool Track.webm", "Cool Track", "Artist", true),
        )
    }

    @Test
    fun deduplicateFileName_appendsCounterOnCollisionCaseInsensitive() {
        val existing = setOf("video.mp4", "video (2).mp4")
        assertEquals("unique.mp4", DownloadsOrganizer.deduplicateFileName("unique.mp4", existing))
        assertEquals("Video (3).mp4", DownloadsOrganizer.deduplicateFileName("Video.mp4", existing))
    }

    @Test
    fun isSafeChildSubfolderName_protectsRootFolderAndTraversal() {
        assertFalse(DownloadsOrganizer.isSafeChildSubfolderName(null))
        assertFalse(DownloadsOrganizer.isSafeChildSubfolderName(""))
        assertFalse(DownloadsOrganizer.isSafeChildSubfolderName("   "))
        assertFalse(DownloadsOrganizer.isSafeChildSubfolderName("."))
        assertFalse(DownloadsOrganizer.isSafeChildSubfolderName(".."))
        assertFalse(DownloadsOrganizer.isSafeChildSubfolderName("a/b"))
        assertFalse(DownloadsOrganizer.isSafeChildSubfolderName("a\\b"))
        assertTrue(DownloadsOrganizer.isSafeChildSubfolderName("Favorites"))
        assertTrue(DownloadsOrganizer.isSafeChildSubfolderName("Tech Talks 2026"))
    }

    @Test
    fun buildDryRunReport_classifiesMoveCleanExtensionFixBrokenAndSkippedPlaying() {
        val playlistMove = entity(
            id = "v1",
            title = "Playlist Video",
            playlistId = "pl1",
            playlistName = "My List",
            subfolderName = null,
            fileName = "Playlist Video.mp4",
            fileUri = "content://doc/v1",
        )
        val standaloneClean = entity(
            id = "v2",
            title = "Standalone Clean",
            playlistId = null,
            playlistName = null,
            subfolderName = null,
            fileName = "Standalone Clean.mp4",
            fileUri = "content://doc/v2",
        )
        val extFix = entity(
            id = "v3",
            title = "Double Ext",
            playlistId = null,
            playlistName = null,
            subfolderName = null,
            fileName = "Double Ext.mp4.mp4",
            fileUri = "content://doc/v3",
        )
        val broken = entity(
            id = "v4",
            title = "Deleted Externally",
            playlistId = "pl1",
            playlistName = "My List",
            subfolderName = null,
            fileName = "Deleted Externally.mp4",
            fileUri = "content://doc/v4",
        )
        val playing = entity(
            id = "v5",
            title = "Currently Playing",
            playlistId = "pl1",
            playlistName = "My List",
            subfolderName = null,
            fileName = "Currently Playing",
            fileUri = "content://doc/v5",
        )

        val report = DownloadsOrganizer.buildDryRunReport(
            completedDownloads = listOf(playlistMove, standaloneClean, extFix, broken, playing),
            activePlayingUri = "content://doc/v5",
            existsCheck = { it.videoId != "v4" },
        )

        assertEquals(1, report.playlistToMoveCount)
        assertEquals(1, report.standaloneAlreadyCleanCount)
        assertEquals(1, report.extensionFixCount)
        assertEquals(1, report.brokenEntriesCount)
        assertEquals(1, report.skippedPlayingCount)
        assertEquals(2, report.totalPendingChanges)
    }

    private fun entity(
        id: String,
        title: String,
        playlistId: String?,
        playlistName: String?,
        subfolderName: String?,
        fileName: String,
        fileUri: String,
    ) = DownloadEntity(
        videoId = id,
        url = "https://youtube.com/watch?v=$id",
        title = title,
        channelName = "Test Channel",
        channelId = "ch1",
        thumbnailUrl = "",
        durationSeconds = 120L,
        qualityLabel = "1080p",
        isAudioOnly = false,
        playlistId = playlistId,
        playlistName = playlistName,
        subfolderName = subfolderName,
        fileName = fileName,
        fileUri = fileUri,
        treeUri = null,
        status = DownloadStatus.COMPLETED.name,
        progress = 1f,
        downloadedBytes = 1000L,
        totalBytes = 1000L,
        errorMessage = null,
        createdAt = 1L,
        completedAt = 2L,
        localThumbnailPath = null,
    )
}
