package com.example

import com.example.domain.ArtworkUrlResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkUrlResolverTest {

    @Test
    fun upgradeUrl_upgradesGoogleAvatarResolution() {
        val raw = "https://yt3.ggpht.com/sample=s88-c-k-c0x00ffffff-no-rj"
        val upgraded = ArtworkUrlResolver.upgradeUrl(raw)
        assertEquals("https://yt3.ggpht.com/sample=s1080-c-k-c0x00ffffff-no-rj", upgraded)
    }

    @Test
    fun upgradeBannerUrl_preservesFcrop64AndUpdatesOnlyWidth() {
        val raw = "//yt3.googleusercontent.com/banner=w1060-fcrop64=1,00005a57ffffa5a8-k-c0xffffffff-no-nd-rj"
        val upgraded = ArtworkUrlResolver.upgradeBannerUrl(raw)
        assertTrue(upgraded.startsWith("https://"))
        assertTrue(upgraded.contains("=w1440-fcrop64=1,00005a57ffffa5a8"))
    }

    @Test
    fun thumbnailFallbackLadder_returnsOrderedUniqueCandidates() {
        val ladder = ArtworkUrlResolver.thumbnailFallbackLadder(
            videoId = "dQw4w9WgXcQ",
            originalUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        )
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/sddefault.jpg",
                "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            ),
            ladder,
        )
    }
}
