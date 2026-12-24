package com.example

import com.example.domain.SubscriptionImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubscriptionImporterTest {

    @Test
    fun parseTakeoutCsv_handlesBomQuotedCommasAndDuplicates() {
        val csv = "\uFEFFChannel Id,Channel Url,Channel Title\r\n" +
            "UCaaaaaaaaaaaaaaaaaaaaaa,http://www.youtube.com/channel/UCaaaaaaaaaaaaaaaaaaaaaa,\"Tech, Science & Design\"\r\n" +
            "UCbbbbbbbbbbbbbbbbbbbbbb,https://www.youtube.com/channel/UCbbbbbbbbbbbbbbbbbbbbbb,Already Subbed\r\n" +
            "UCaaaaaaaaaaaaaaaaaaaaaa,https://www.youtube.com/channel/UCaaaaaaaaaaaaaaaaaaaaaa,Duplicate Row\r\n"

        val result = SubscriptionImporter.parse(csv, existingChannelIds = setOf("UCbbbbbbbbbbbbbbbbbbbbbb"))

        assertEquals(2, result.size)
        assertEquals("UCaaaaaaaaaaaaaaaaaaaaaa", result[0].channelId)
        assertEquals("Tech, Science & Design", result[0].name)
        assertTrue(result[0].url.startsWith("https://"))
        assertFalse(result[0].isDuplicate)

        assertEquals("UCbbbbbbbbbbbbbbbbbbbbbb", result[1].channelId)
        assertTrue(result[1].isDuplicate)
    }

    @Test
    fun parseNewPipeJson_filtersNonYouTubeServicesAndUpgradesAvatar() {
        val json = """
            {
              "subscriptions": [
                {
                  "service_id": 0,
                  "url": "https://www.youtube.com/channel/UCcccccccccccccccccccccc",
                  "name": "Lumen Test",
                  "avatar_url": "https://yt3.googleusercontent.com/abc=s88-c-k-c0x00ffffff-no-rj"
                },
                {
                  "service_id": 1,
                  "url": "https://soundcloud.com/someone",
                  "name": "Non YouTube"
                }
              ]
            }
        """.trimIndent()

        val result = SubscriptionImporter.parse(json, existingChannelIds = emptySet())

        assertEquals(1, result.size)
        assertEquals("UCcccccccccccccccccccccc", result[0].channelId)
        assertTrue(result[0].avatarUrl.contains("=s1080-"))
    }
}
