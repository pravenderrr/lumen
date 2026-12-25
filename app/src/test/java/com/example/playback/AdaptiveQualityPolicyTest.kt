package com.example.playback

import com.example.model.StreamOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdaptiveQualityPolicyTest {

    private val policy = AdaptiveQualityPolicy()

    private val stream360 = StreamOption(
        label = "360p",
        height = 360,
        fps = 30,
        codec = "avc1",
        bitrateKbps = 500,
        url = "https://example.com/360",
        mimeType = "video/mp4",
        itag = 134,
        isVideoOnly = true,
    )
    private val stream480 = StreamOption(
        label = "480p",
        height = 480,
        fps = 30,
        codec = "avc1",
        bitrateKbps = 1_000,
        url = "https://example.com/480",
        mimeType = "video/mp4",
        itag = 135,
        isVideoOnly = true,
    )
    private val stream720 = StreamOption(
        label = "720p",
        height = 720,
        fps = 30,
        codec = "avc1",
        bitrateKbps = 2_000,
        url = "https://example.com/720",
        mimeType = "video/mp4",
        itag = 136,
        isVideoOnly = true,
    )
    private val stream1080 = StreamOption(
        label = "1080p",
        height = 1080,
        fps = 30,
        codec = "avc1",
        bitrateKbps = 4_000,
        url = "https://example.com/1080",
        mimeType = "video/mp4",
        itag = 137,
        isVideoOnly = true,
    )
    private val allStreams = listOf(stream360, stream480, stream720, stream1080)

    @Test
    fun emaSmoothsSingleSpikeAndSeedsInitialEstimate() {
        assertEquals(2_000_000L, policy.updateEma(0L, 2_000_000L))
        // 0.30 * 10_000_000 + 0.70 * 2_000_000 = 4_400_000
        assertEquals(4_400_000L, policy.updateEma(2_000_000L, 10_000_000L))
        // Non-positive sample is ignored
        assertEquals(4_400_000L, policy.updateEma(4_400_000L, 0L))
    }

    @Test
    fun neverOverridesManualQualitySelection() {
        val result = policy.selectTargetOption(
            isAutoMode = false,
            options = allStreams,
            currentOption = stream480,
            estimatedBps = 20_000_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 60_000L,
            sampleCount = 10,
            recentRebufferCount = 3,
        )
        assertNull(result)
    }

    @Test
    fun upgradesOnlyWith130PercentHeadroomAndSustainedSamples() {
        // 2_500_000 bps is < 1.30 * 2_000_000 (2_600_000) -> stay at 480p
        val tooTight = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream480,
            estimatedBps = 2_500_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 15_000L,
            sampleCount = 4,
            recentRebufferCount = 0,
        )
        assertNull(tooTight)

        // Single sample -> wait for stability
        val singleSample = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream480,
            estimatedBps = 6_000_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 15_000L,
            sampleCount = 1,
            recentRebufferCount = 0,
        )
        assertNull(singleSample)

        // 2_600_000 bps meets 1.30x headroom for 720p (2_000 kbps)
        val upgrade720 = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream480,
            estimatedBps = 2_600_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 12_000L,
            sampleCount = 2,
            recentRebufferCount = 0,
        )
        assertEquals(720, upgrade720?.effectiveTierHeight)
    }

    @Test
    fun respectsHysteresisCooldownAndMaxNetworkCap() {
        // Blocked by 12s cooldown
        val cooledDown = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream480,
            estimatedBps = 10_000_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 8_000L,
            sampleCount = 5,
            recentRebufferCount = 0,
        )
        assertNull(cooledDown)

        // Capped at 720p even with huge bandwidth
        val capped = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream480,
            estimatedBps = 15_000_000L,
            maxCapHeight = 720,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 15_000L,
            sampleCount = 5,
            recentRebufferCount = 0,
        )
        assertEquals(720, capped?.effectiveTierHeight)
    }

    @Test
    fun downgradesOnLowBandwidthAndRepeatedRebuffering() {
        // 1_500_000 bps < 0.90 * 2_000_000 -> drop from 720p to 480p (1_000 kbps)
        val dropLowBw = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream720,
            estimatedBps = 1_500_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 12_000L,
            sampleCount = 3,
            recentRebufferCount = 0,
        )
        assertEquals(480, dropLowBw?.effectiveTierHeight)

        // Severe starvation (< 0.60x) bypasses 12s routine cooldown using 3s cooldown
        val severeDrop = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream1080,
            estimatedBps = 1_100_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 4_000L,
            sampleCount = 3,
            recentRebufferCount = 0,
        )
        assertEquals(480, severeDrop?.effectiveTierHeight)

        // Repeated rebuffering triggers fast downgrade even when estimate looks fine
        val rebufferDrop = policy.selectTargetOption(
            isAutoMode = true,
            options = allStreams,
            currentOption = stream1080,
            estimatedBps = 8_000_000L,
            maxCapHeight = 1080,
            prefer60fps = false,
            preferredCodec = "Auto",
            elapsedSinceLastSwitchMs = 3_500L,
            sampleCount = 5,
            recentRebufferCount = 2,
        )
        assertEquals(720, rebufferDrop?.effectiveTierHeight)
    }
}
