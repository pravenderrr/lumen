package com.example

import com.example.util.DescriptionParser
import com.example.util.DescriptionSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DescriptionParserTest {

    @Test
    fun `decodes HTML entities and normalizes excessive br runs`() {
        val raw = "Rock &amp; Roll&#39;s &quot;Best&quot;<br><br><br><br>Line 2 &lt;3&gt;"
        val parsed = DescriptionParser.parse(raw, DescriptionParser.TYPE_HTML)

        assertEquals("Rock & Roll's \"Best\"\n\nLine 2 <3>", parsed.text)
        assertFalse(parsed.text.contains("<br"))
        assertFalse(parsed.text.contains("&amp;"))
        assertFalse(parsed.text.contains("&#39;"))
    }

    @Test
    fun `extracts clickable anchor URLs and unwraps YouTube redirects`() {
        val raw = """Visit <a href="https://www.youtube.com/redirect?event=video_description&amp;q=https%3A%2F%2Fexample.com%2Fdocs">our docs</a> or https://kotlinlang.org."""
        val parsed = DescriptionParser.parse(raw, DescriptionParser.TYPE_HTML)

        val urls = parsed.spans.filterIsInstance<DescriptionSpan.Url>()
        assertEquals(2, urls.size)
        assertEquals("https://example.com/docs", urls[0].url)
        assertEquals("our docs", parsed.text.substring(urls[0].start, urls[0].end))
        assertEquals("https://kotlinlang.org", urls[1].url)
        assertEquals("https://kotlinlang.org", parsed.text.substring(urls[1].start, urls[1].end))
    }

    @Test
    fun `parses standalone mm-ss and hh-mm-ss timestamps accurately without matching URLs or dates`() {
        val raw = """
            0:00 Intro
            02:15 Main Topic (https://example.com/12:34)
            1:05:30 Q&A
            Released 23/12/2026
        """.trimIndent()
        val parsed = DescriptionParser.parse(raw, DescriptionParser.TYPE_PLAIN_TEXT)

        val timestamps = parsed.spans.filterIsInstance<DescriptionSpan.Timestamp>()
        assertEquals(3, timestamps.size)
        assertEquals(0L, timestamps[0].millis)
        assertEquals(135_000L, timestamps[1].millis)
        assertEquals(3_930_000L, timestamps[2].millis)
        assertTrue(parsed.spans.filterIsInstance<DescriptionSpan.Url>().any { it.url == "https://example.com/12:34" })
    }

    @Test
    fun `parseTimestampToMs validates bounds safely`() {
        assertEquals(65_000L, DescriptionParser.parseTimestampToMs("1:05"))
        assertEquals(3_723_000L, DescriptionParser.parseTimestampToMs("1:02:03"))
        assertEquals(null, DescriptionParser.parseTimestampToMs("1:99"))
        assertEquals(null, DescriptionParser.parseTimestampToMs("not-a-time"))
    }
}
