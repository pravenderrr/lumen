package com.example

import com.example.model.ResolutionTierResolver
import com.example.model.StreamOption
import org.junit.Assert.assertEquals
import org.junit.Test

class ResolutionTierTest {

    @Test
    fun `label-first resolution prevents ultrawide 1920x804 from downgrading to 720p`() {
        assertEquals(1080, ResolutionTierResolver.resolveTierHeight(label = "1080p", width = 1920, height = 804))
        assertEquals(1080, ResolutionTierResolver.resolveTierHeight(label = "1080p60", width = 1920, height = 804))
        assertEquals(2160, ResolutionTierResolver.resolveTierHeight(label = "2160p60 HDR", width = 3840, height = 1608))
    }

    @Test
    fun `unlabeled vertical and landscape streams fall back to min dimension`() {
        assertEquals(1080, ResolutionTierResolver.resolveTierHeight(label = "", width = 1080, height = 1920))
        assertEquals(720, ResolutionTierResolver.resolveTierHeight(label = "Unknown", width = 1280, height = 720))
        assertEquals(480, ResolutionTierResolver.resolveTierHeight(label = "", width = 0, height = 480))
    }

    @Test
    fun `StreamOption effectiveTierHeight uses ResolutionTierResolver`() {
        val ultrawide = StreamOption(
            label = "1080p",
            height = 804,
            fps = 24,
            codec = "avc1",
            bitrateKbps = 4000,
            url = "https://example.com/u1",
            mimeType = "video/mp4",
            itag = 137,
            isVideoOnly = true,
            width = 1920,
        )
        assertEquals(1080, ultrawide.effectiveTierHeight)
    }
}
