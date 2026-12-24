package com.example

import com.example.model.TimedCue
import com.example.playback.SidecarSubtitleCache
import com.example.playback.SidecarSubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SidecarSubtitleParserTest {

    @Test
    fun `parse WebVTT cleans rolling timestamps, decodes entities, and deduplicates lines`() {
        val vtt = """
            WEBVTT
            Kind: captions
            Language: en

            00:00:01.000 --> 00:00:03.500 align:start position:0%
            Hello <00:00:01.200><c>world</c> &amp; welcome!

            00:00:03.500 --> 00:00:06.000
            Hello world &amp; welcome!
            Next line &quot;here&quot;
        """.trimIndent()

        val result = SidecarSubtitleParser.parse(vtt, contentTypeHeader = "text/vtt")
        assertEquals("vtt", result.detectedFormat)
        assertEquals(2, result.cues.size)
        assertEquals("Hello world & welcome!", result.cues[0].text)
        assertEquals(1000L, result.cues[0].startMs)
        assertEquals(3500L, result.cues[0].endMs)
        assertEquals("Next line \"here\"", result.cues[1].text)
    }

    @Test
    fun `parse SRT handles comma milliseconds and HTML tags`() {
        val srt = """
            1
            00:01:02,250 --> 00:01:05,750
            <i>First line</i>
            Second line
        """.trimIndent()

        val result = SidecarSubtitleParser.parse(srt, contentTypeHeader = "application/x-subrip")
        assertEquals("srt", result.detectedFormat)
        assertEquals(1, result.cues.size)
        assertEquals(62_250L, result.cues[0].startMs)
        assertEquals(65_750L, result.cues[0].endMs)
        assertEquals("First line\nSecond line", result.cues[0].text)
    }

    @Test
    fun `parse TTML and SRV3 XML handles nested inline tags and all time units`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body>
                <div>
                  <p begin="00:00:01.500" end="00:00:04.000"><span>Hello <i>world</i></span><br/>Line two</p>
                  <p begin="5s" dur="2.5s">Seconds &amp; dur</p>
                  <p begin="8000ms" end="10500ms">Millis units</p>
                  <p t="12000" d="3000"><s t="0">Rolling</s> <s t="200">srv3</s></p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val result = SidecarSubtitleParser.parse(xml, contentTypeHeader = "application/xml")
        assertTrue(result.cues.size == 4)
        assertEquals("Hello world\nLine two", result.cues[0].text)
        assertEquals(1500L, result.cues[0].startMs)
        assertEquals(4000L, result.cues[0].endMs)

        assertEquals("Seconds & dur", result.cues[1].text)
        assertEquals(5000L, result.cues[1].startMs)
        assertEquals(7500L, result.cues[1].endMs)

        assertEquals("Millis units", result.cues[2].text)
        assertEquals(8000L, result.cues[2].startMs)
        assertEquals(10500L, result.cues[2].endMs)

        assertEquals("Rolling srv3", result.cues[3].text)
        assertEquals(12000L, result.cues[3].startMs)
        assertEquals(15000L, result.cues[3].endMs)
    }

    @Test
    fun `findActiveCues returns ALL overlapping cues at positionMs`() {
        val cues = listOf(
            TimedCue(0L, 10_000L, "Long background cue"),
            TimedCue(2_000L, 5_000L, "Short overlapping cue"),
            TimedCue(4_000L, 6_000L, "Second overlapping cue"),
            TimedCue(12_000L, 14_000L, "Later cue"),
        )
        val maxEnd = SidecarSubtitleParser.buildMaxEndPrefix(cues)

        val activeAt4500 = SidecarSubtitleParser.findActiveCues(cues, 4_500L, maxEnd)
        assertEquals(
            listOf("Long background cue", "Short overlapping cue", "Second overlapping cue"),
            activeAt4500.map { it.text },
        )
        assertEquals(
            "Long background cue\nShort overlapping cue\nSecond overlapping cue",
            SidecarSubtitleParser.formatActiveCueText(activeAt4500),
        )

        assertTrue(SidecarSubtitleParser.findActiveCues(cues, 11_000L, maxEnd).isEmpty())
    }

    @Test
    fun `SidecarSubtitleCache evicts oldest entry beyond 20-track LRU cap`() {
        val cache = SidecarSubtitleCache(maxEntries = 20)
        for (i in 1..20) {
            val key = SidecarSubtitleCache.cacheKey("v_$i", "en", false)
            cache.put(key, com.example.playback.ParsedSubtitleResult(listOf(TimedCue(0L, 1000L, "cue $i")), "vtt"))
        }
        // Touch v_1 so v_2 becomes the least-recently used
        assertNotNull(cache.get(SidecarSubtitleCache.cacheKey("v_1", "en", false)))

        cache.put(
            SidecarSubtitleCache.cacheKey("v_21", "en", false),
            com.example.playback.ParsedSubtitleResult(listOf(TimedCue(0L, 1000L, "cue 21")), "vtt"),
        )
        assertNotNull(cache.get(SidecarSubtitleCache.cacheKey("v_1", "en", false)))
        assertNull(cache.get(SidecarSubtitleCache.cacheKey("v_2", "en", false)))
        assertNotNull(cache.get(SidecarSubtitleCache.cacheKey("v_21", "en", false)))
    }
}
