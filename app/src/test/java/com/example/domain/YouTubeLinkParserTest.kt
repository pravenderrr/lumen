package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeLinkParserTest {

    @Test
    fun `parses standard watch URL and strips tracking params`() {
        val result = YouTubeLinkParser.parseFromSharedText(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=abc123&feature=shared",
        )
        assertTrue(result is ParsedYouTubeLink.Video)
        val video = result as ParsedYouTubeLink.Video
        assertEquals("dQw4w9WgXcQ", video.videoId)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", video.canonicalUrl)
        assertFalse(video.isShort)
        assertNull(video.startPositionMs)
    }

    @Test
    fun `parses youtu_be link embedded in messaging text with trailing punctuation`() {
        val result = YouTubeLinkParser.parseFromSharedText(
            "Check this out (https://youtu.be/dQw4w9WgXcQ?si=xyz987&t=90s).",
        )
        val video = result as ParsedYouTubeLink.Video
        assertEquals("dQw4w9WgXcQ", video.videoId)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", video.canonicalUrl)
        assertEquals(90_000L, video.startPositionMs)
    }

    @Test
    fun `skips non-YouTube URL earlier in shared text to find YouTube link`() {
        val result = YouTubeLinkParser.parseFromSharedText(
            "Read notes at https://example.com/article then watch youtube.com/watch?v=M7lc1UVf-VE&t=1m30s!",
        )
        val video = result as ParsedYouTubeLink.Video
        assertEquals("M7lc1UVf-VE", video.videoId)
        assertEquals(90_000L, video.startPositionMs)
    }

    @Test
    fun `parses YouTube Shorts URL with isShort flag`() {
        val result = YouTubeLinkParser.parseFromSharedText(
            "Awesome short!\nhttps://youtube.com/shorts/aqz-KE-bpKQ?feature=share",
        )
        val video = result as ParsedYouTubeLink.Video
        assertEquals("aqz-KE-bpKQ", video.videoId)
        assertEquals("https://www.youtube.com/shorts/aqz-KE-bpKQ", video.canonicalUrl)
        assertTrue(video.isShort)
    }

    @Test
    fun `parses mobile music live embed and v video links`() {
        val music = YouTubeLinkParser.parseUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ") as ParsedYouTubeLink.Video
        val live = YouTubeLinkParser.parseUrl("https://m.youtube.com/live/dQw4w9WgXcQ") as ParsedYouTubeLink.Video
        val embed = YouTubeLinkParser.parseUrl("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?start=45") as ParsedYouTubeLink.Video
        val legacy = YouTubeLinkParser.parseUrl("http://youtube.com/v/dQw4w9WgXcQ") as ParsedYouTubeLink.Video

        assertEquals("dQw4w9WgXcQ", music.videoId)
        assertEquals("dQw4w9WgXcQ", live.videoId)
        assertEquals("dQw4w9WgXcQ", embed.videoId)
        assertEquals(45_000L, embed.startPositionMs)
        assertEquals("dQw4w9WgXcQ", legacy.videoId)
    }

    @Test
    fun `prefers video over playlist when watch URL has both v and list params`() {
        val result = YouTubeLinkParser.parseUrl(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI&t=2m",
        )
        val video = result as ParsedYouTubeLink.Video
        assertEquals("dQw4w9WgXcQ", video.videoId)
        assertEquals(120_000L, video.startPositionMs)
    }

    @Test
    fun `parses playlist URL`() {
        val result = YouTubeLinkParser.parseFromSharedText(
            "Great playlist: https://www.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI&si=test",
        )
        val playlist = result as ParsedYouTubeLink.Playlist
        assertEquals("PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI", playlist.playlistId)
        assertEquals(
            "https://www.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI",
            playlist.canonicalUrl,
        )
    }

    @Test
    fun `parses channel handle id custom and user URLs`() {
        val handle = YouTubeLinkParser.parseUrl("https://www.youtube.com/@mkbhd?si=abc") as ParsedYouTubeLink.Channel
        val byId = YouTubeLinkParser.parseUrl("https://youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ") as ParsedYouTubeLink.Channel
        val custom = YouTubeLinkParser.parseUrl("https://www.youtube.com/c/GoogleDevelopers") as ParsedYouTubeLink.Channel
        val user = YouTubeLinkParser.parseUrl("https://www.youtube.com/user/Google") as ParsedYouTubeLink.Channel

        assertEquals("https://www.youtube.com/@mkbhd", handle.canonicalUrl)
        assertEquals("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ", byId.canonicalUrl)
        assertEquals("https://www.youtube.com/c/GoogleDevelopers", custom.canonicalUrl)
        assertEquals("https://www.youtube.com/user/Google", user.canonicalUrl)
    }

    @Test
    fun `parses timestamp formats including query and fragment`() {
        assertEquals(42_000L, YouTubeLinkParser.parseTimestampToMs("42"))
        assertEquals(90_000L, YouTubeLinkParser.parseTimestampToMs("90s"))
        assertEquals(90_000L, YouTubeLinkParser.parseTimestampToMs("1m30s"))
        assertEquals(3_723_000L, YouTubeLinkParser.parseTimestampToMs("1h2m3s"))
        assertEquals(150_000L, YouTubeLinkParser.parseTimestampToMs("02:30"))
        assertEquals(3_723_000L, YouTubeLinkParser.parseTimestampToMs("1:02:03"))
        assertNull(YouTubeLinkParser.parseTimestampToMs("0"))
        assertNull(YouTubeLinkParser.parseTimestampToMs("0s"))
        assertNull(YouTubeLinkParser.parseTimestampToMs("invalid"))

        val frag = YouTubeLinkParser.parseUrl("https://youtu.be/dQw4w9WgXcQ#t=1m15s") as ParsedYouTubeLink.Video
        assertEquals(75_000L, frag.startPositionMs)
    }

    @Test
    fun `returns null for unsupported domains invalid ids and plain text`() {
        assertNull(YouTubeLinkParser.parseFromSharedText(null))
        assertNull(YouTubeLinkParser.parseFromSharedText("   "))
        assertNull(YouTubeLinkParser.parseFromSharedText("Just a normal message with no link"))
        assertNull(YouTubeLinkParser.parseFromSharedText("https://vimeo.com/123456789"))
        assertNull(YouTubeLinkParser.parseFromSharedText("https://notyoutube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YouTubeLinkParser.parseFromSharedText("https://www.youtube.com/watch?v=too_short"))
        assertNull(YouTubeLinkParser.parseFromSharedText("https://www.youtube.com/results?search_query=cats"))
    }
}
