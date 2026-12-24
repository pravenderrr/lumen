package com.example.util

import java.net.URLDecoder

sealed interface DescriptionSpan {
    val start: Int
    val end: Int

    data class Url(
        override val start: Int,
        override val end: Int,
        val url: String,
    ) : DescriptionSpan

    data class Timestamp(
        override val start: Int,
        override val end: Int,
        val millis: Long,
        val label: String,
    ) : DescriptionSpan
}

data class ParsedDescription(
    val text: String,
    val spans: List<DescriptionSpan> = emptyList(),
)

/**
 * Pure-JVM parser for YouTube video descriptions (HTML, MARKDOWN, PLAIN_TEXT).
 * - Normalizes <br>, <p>, <div>, <li> breaks and collapses excessive blank lines.
 * - Unwraps <a href="...">text</a> links (including YouTube redirect URLs) preserving clickable targets.
 * - Decodes HTML entities (&amp;, &#39;, &quot;, &lt;, &gt;, &nbsp;, numeric &#NNN; / &#xHH;).
 * - Detects standalone http(s) URLs and mm:ss / hh:mm:ss timestamps for clickable seek.
 */
object DescriptionParser {

    const val TYPE_HTML = "HTML"
    const val TYPE_MARKDOWN = "MARKDOWN"
    const val TYPE_PLAIN_TEXT = "PLAIN_TEXT"

    private val ANCHOR_REGEX = Regex(
        """<a\s+[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)\]\((https?://[^)\s]+)\)""")
    private val BLOCK_BREAK_REGEX = Regex("""<\s*(?:br\s*/?|/\s*p|/\s*div|/\s*li|/\s*h[1-6]|/\s*tr)\s*>""", RegexOption.IGNORE_CASE)
    private val LIST_ITEM_OPEN_REGEX = Regex("""<\s*li\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val STRIP_TAGS_REGEX = Regex("""<[^>]+>""")
    private val URL_REGEX = Regex("""https?://[^\s<>"'\)\]]+""", RegexOption.IGNORE_CASE)
    private val TIMESTAMP_REGEX = Regex("""(?<![\w/:.\-])(?:(\d{1,2}):)?([0-5]?\d):([0-5]\d)(?![\w/:.\-])""")

    private val NUMERIC_ENTITY_DEC = Regex("""&#(\d+);""")
    private val NUMERIC_ENTITY_HEX = Regex("""&#[xX]([0-9a-fA-F]+);""")

    private data class PlaceholderLink(val token: String, val label: String, val url: String)

    fun parse(rawContent: String, contentType: String = TYPE_PLAIN_TEXT): ParsedDescription {
        if (rawContent.isBlank()) return ParsedDescription("")

        val normalizedType = contentType.uppercase()
        val looksLikeHtml = normalizedType == TYPE_HTML ||
            rawContent.contains("<br", ignoreCase = true) ||
            rawContent.contains("<a ", ignoreCase = true) ||
            rawContent.contains("<p>", ignoreCase = true) ||
            rawContent.contains("&amp;", ignoreCase = true) ||
            rawContent.contains("&#39;", ignoreCase = true) ||
            rawContent.contains("&quot;", ignoreCase = true)

        val placeholders = mutableListOf<PlaceholderLink>()
        var working = rawContent.replace("\r\n", "\n").replace("\r", "\n")

        if (looksLikeHtml) {
            // Convert HTML anchors into safe placeholders before stripping tags
            working = ANCHOR_REGEX.replace(working) { match ->
                val rawHref = decodeEntities(match.groupValues[1].trim())
                val resolvedUrl = unwrapYouTubeRedirect(rawHref)
                val innerRaw = match.groupValues[2]
                    .replace(BLOCK_BREAK_REGEX, " ")
                    .replace(STRIP_TAGS_REGEX, "")
                val label = decodeEntities(innerRaw).trim().ifBlank { resolvedUrl }
                if (resolvedUrl.startsWith("http://", true) || resolvedUrl.startsWith("https://", true)) {
                    val token = "\uE000L${placeholders.size}\uE001"
                    placeholders.add(PlaceholderLink(token, label, resolvedUrl))
                    token
                } else {
                    label
                }
            }
            working = BLOCK_BREAK_REGEX.replace(working, "\n")
            working = LIST_ITEM_OPEN_REGEX.replace(working, "• ")
            working = STRIP_TAGS_REGEX.replace(working, "")
            working = decodeEntities(working)
        } else if (normalizedType == TYPE_MARKDOWN) {
            working = MARKDOWN_LINK_REGEX.replace(working) { match ->
                val label = match.groupValues[1].trim()
                val url = match.groupValues[2].trim()
                val token = "\uE000L${placeholders.size}\uE001"
                placeholders.add(PlaceholderLink(token, label, url))
                token
            }
        }

        // Collapse runs of horizontal whitespace around newlines & 3+ blank lines down to max 2 newlines
        working = working
            .replace('\u00A0', ' ')
            .replace(Regex("""[ \t]+\n"""), "\n")
            .replace(Regex("""\n[ \t]+"""), "\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

        val spans = mutableListOf<DescriptionSpan>()
        val finalBuilder = StringBuilder()

        if (placeholders.isNotEmpty()) {
            var cursor = 0
            for (ph in placeholders) {
                val idx = working.indexOf(ph.token, startIndex = cursor)
                if (idx >= 0) {
                    finalBuilder.append(working, cursor, idx)
                    val spanStart = finalBuilder.length
                    finalBuilder.append(ph.label)
                    val spanEnd = finalBuilder.length
                    spans.add(DescriptionSpan.Url(spanStart, spanEnd, ph.url))
                    cursor = idx + ph.token.length
                }
            }
            if (cursor < working.length) {
                finalBuilder.append(working, cursor, working.length)
            }
        } else {
            finalBuilder.append(working)
        }

        val finalText = finalBuilder.toString()

        // Detect bare http(s) URLs that don't overlap an existing anchor span
        URL_REGEX.findAll(finalText).forEach { m ->
            val trimmedUrl = trimTrailingPunctuation(m.value)
            val start = m.range.first
            val end = start + trimmedUrl.length
            if (end > start && spans.none { rangesOverlap(it.start, it.end, start, end) }) {
                spans.add(DescriptionSpan.Url(start, end, trimmedUrl))
            }
        }

        // Detect standalone mm:ss / hh:mm:ss timestamps outside URL spans
        TIMESTAMP_REGEX.findAll(finalText).forEach { m ->
            val start = m.range.first
            val end = m.range.last + 1
            if (spans.none { rangesOverlap(it.start, it.end, start, end) }) {
                val ms = parseTimestampToMs(m.value)
                if (ms != null) {
                    spans.add(DescriptionSpan.Timestamp(start, end, ms, m.value))
                }
            }
        }

        return ParsedDescription(
            text = finalText,
            spans = spans.sortedBy { it.start },
        )
    }

    fun parseTimestampToMs(token: String): Long? {
        val parts = token.trim().split(":")
        return when (parts.size) {
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toLongOrNull() ?: return null
                if (m < 0 || s !in 0..59) return null
                (m * 60L + s) * 1000L
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toLongOrNull() ?: return null
                if (h < 0 || m !in 0..59 || s !in 0..59) return null
                (h * 3600L + m * 60L + s) * 1000L
            }
            else -> null
        }
    }

    fun decodeEntities(input: String): String {
        if (!input.contains('&')) return input
        var s = input
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&#x27;", "'", ignoreCase = true)
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        s = NUMERIC_ENTITY_HEX.replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        s = NUMERIC_ENTITY_DEC.replace(s) { m ->
            val code = m.groupValues[1].toIntOrNull(10)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else m.value
        }
        // Decode &amp; last so double-encoded entities like &amp;lt; stay safe as &lt;
        s = s.replace("&amp;", "&")
        return s
    }

    private fun unwrapYouTubeRedirect(url: String): String {
        if (!url.contains("youtube.com/redirect", ignoreCase = true)) return url
        val qParam = Regex("""[?&]q=([^&]+)""").find(url)?.groupValues?.getOrNull(1) ?: return url
        return runCatching {
            val decoded = URLDecoder.decode(qParam, "UTF-8")
            if (decoded.startsWith("http://", true) || decoded.startsWith("https://", true)) decoded else url
        }.getOrDefault(url)
    }

    private fun trimTrailingPunctuation(url: String): String {
        var end = url.length
        while (end > 0 && url[end - 1] in charArrayOf('.', ',', ';', ':', '!', '?')) {
            end--
        }
        return url.substring(0, end)
    }

    private fun rangesOverlap(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int): Boolean {
        return aStart < bEnd && bStart < aEnd
    }
}
