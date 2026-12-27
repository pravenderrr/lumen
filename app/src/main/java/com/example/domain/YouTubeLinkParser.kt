package com.example.domain

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

sealed interface ParsedYouTubeLink {
    data class Video(
        val videoId: String,
        val canonicalUrl: String,
        val isShort: Boolean = false,
        val startPositionMs: Long? = null,
    ) : ParsedYouTubeLink

    data class Playlist(
        val playlistId: String,
        val canonicalUrl: String,
    ) : ParsedYouTubeLink

    data class Channel(
        val canonicalUrl: String,
    ) : ParsedYouTubeLink
}

/**
 * Pure-Kotlin YouTube URL extractor and parser for Share-sheet text (`ACTION_SEND`)
 * and direct deep links (`ACTION_VIEW`).
 */
object YouTubeLinkParser {

    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val PLAYLIST_ID_REGEX = Regex("^[A-Za-z0-9_-]{2,}$")
    private val CHANNEL_ID_REGEX = Regex("^UC[A-Za-z0-9_-]{20,}$")
    private val HANDLE_REGEX = Regex("^@[A-Za-z0-9._-]{2,64}$")
    private val SIMPLE_SLUG_REGEX = Regex("^[A-Za-z0-9._-]{2,128}$")

    // Matches http(s)://... or bare YouTube domain URLs embedded inside shared text/messages.
    private val CANDIDATE_URL_REGEX = Regex(
        pattern = """(?i)(?:https?://[^\s<>"']+|(?:(?:www|m|music)\.)?(?:youtube\.com|youtu\.be|youtube-nocookie\.com)/[^\s<>"']+)""",
    )

    private val SECONDS_ONLY_REGEX = Regex("^\\d+$")
    private val COMPOUND_DURATION_REGEX = Regex(
        pattern = "^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s?)?$",
        option = RegexOption.IGNORE_CASE,
    )
    private val COLON_DURATION_REGEX = Regex("^(?:(\\d+):)?([0-5]?\\d):([0-5]?\\d)$")

    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '"', '\'')

    /**
     * Scans arbitrary shared text (for example from YouTube, Chrome, WhatsApp, or Telegram)
     * and returns the first supported YouTube destination found, or `null` if none match.
     */
    fun parseFromSharedText(rawText: String?): ParsedYouTubeLink? {
        if (rawText.isNullOrBlank()) return null

        // First try the whole trimmed string in case it is already a clean URL.
        val trimmed = rawText.trim()
        if (!trimmed.contains('\n') && !trimmed.contains(' ')) {
            parseUrl(trimmed)?.let { return it }
        }

        for (match in CANDIDATE_URL_REGEX.findAll(rawText)) {
            val cleaned = cleanCandidateUrl(match.value)
            if (cleaned.isNotEmpty()) {
                parseUrl(cleaned)?.let { return it }
            }
        }
        return null
    }

    /**
     * Parses a single URL string into a [ParsedYouTubeLink], stripping tracking parameters
     * and normalizing supported hosts to canonical `https://www.youtube.com/...` URLs.
     */
    fun parseUrl(rawUrl: String?): ParsedYouTubeLink? {
        if (rawUrl.isNullOrBlank()) return null
        val cleaned = cleanCandidateUrl(rawUrl)
        if (cleaned.isEmpty()) return null

        val withScheme = if (cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
        ) {
            cleaned
        } else {
            "https://$cleaned"
        }

        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
        if (!isSupportedYouTubeHost(host)) return null

        val path = uri.rawPath.orEmpty()
        val segments = path.split('/').filter { it.isNotEmpty() }
        val queryParams = parseQueryParams(uri.rawQuery)
        val fragmentParams = parseFragmentTimestampParams(uri.rawFragment)

        // 1. youtu.be/<videoId>
        if (host == "youtu.be") {
            val vid = segments.firstOrNull().orEmpty()
            if (VIDEO_ID_REGEX.matches(vid)) {
                val startMs = extractStartPositionMs(queryParams, fragmentParams)
                return ParsedYouTubeLink.Video(
                    videoId = vid,
                    canonicalUrl = "https://www.youtube.com/watch?v=$vid",
                    isShort = false,
                    startPositionMs = startMs,
                )
            }
            return null
        }

        // 2. /watch?v=<videoId> (takes precedence even when &list= is also present)
        val firstSeg = segments.firstOrNull()?.lowercase(Locale.US).orEmpty()
        val secondSeg = segments.getOrNull(1).orEmpty()

        if (firstSeg == "watch") {
            val vid = queryParams["v"]?.firstOrNull().orEmpty()
            if (VIDEO_ID_REGEX.matches(vid)) {
                val startMs = extractStartPositionMs(queryParams, fragmentParams)
                return ParsedYouTubeLink.Video(
                    videoId = vid,
                    canonicalUrl = "https://www.youtube.com/watch?v=$vid",
                    isShort = false,
                    startPositionMs = startMs,
                )
            }
            return null
        }

        // 3. /shorts/<id>, /live/<id>, /embed/<id>, /v/<id>
        if (firstSeg in setOf("shorts", "live", "embed", "v") && VIDEO_ID_REGEX.matches(secondSeg)) {
            val isShort = firstSeg == "shorts"
            val startMs = extractStartPositionMs(queryParams, fragmentParams)
            val canonicalUrl = if (isShort) {
                "https://www.youtube.com/shorts/$secondSeg"
            } else {
                "https://www.youtube.com/watch?v=$secondSeg"
            }
            return ParsedYouTubeLink.Video(
                videoId = secondSeg,
                canonicalUrl = canonicalUrl,
                isShort = isShort,
                startPositionMs = startMs,
            )
        }

        // 4. /playlist?list=<playlistId>
        if (firstSeg == "playlist") {
            val listId = queryParams["list"]?.firstOrNull().orEmpty()
            if (PLAYLIST_ID_REGEX.matches(listId)) {
                return ParsedYouTubeLink.Playlist(
                    playlistId = listId,
                    canonicalUrl = "https://www.youtube.com/playlist?list=$listId",
                )
            }
            return null
        }

        // 5. Channel URLs: /@handle, /channel/UC..., /c/<slug>, /user/<slug>
        if (firstSeg.startsWith("@") && HANDLE_REGEX.matches(segments.first())) {
            val handle = segments.first()
            return ParsedYouTubeLink.Channel(
                canonicalUrl = "https://www.youtube.com/$handle",
            )
        }
        if (firstSeg == "channel" && CHANNEL_ID_REGEX.matches(secondSeg)) {
            return ParsedYouTubeLink.Channel(
                canonicalUrl = "https://www.youtube.com/channel/$secondSeg",
            )
        }
        if ((firstSeg == "c" || firstSeg == "user") && SIMPLE_SLUG_REGEX.matches(secondSeg)) {
            return ParsedYouTubeLink.Channel(
                canonicalUrl = "https://www.youtube.com/$firstSeg/$secondSeg",
            )
        }

        return null
    }

    /**
     * Parses YouTube timestamp strings such as `90`, `90s`, `1m30s`, `1h2m3s`,
     * `2m`, `01:30`, or `1:02:03` into milliseconds. Returns `null` when invalid or `<= 0`.
     */
    fun parseTimestampToMs(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val value = raw.trim().lowercase(Locale.US)

        if (SECONDS_ONLY_REGEX.matches(value)) {
            val secs = value.toLongOrNull() ?: return null
            return if (secs > 0L) secs * 1_000L else null
        }

        COLON_DURATION_REGEX.matchEntire(value)?.let { m ->
            val hours = m.groupValues[1].toLongOrNull() ?: 0L
            val minutes = m.groupValues[2].toLongOrNull() ?: return null
            val seconds = m.groupValues[3].toLongOrNull() ?: return null
            val totalSeconds = hours * 3_600L + minutes * 60L + seconds
            return if (totalSeconds > 0L) totalSeconds * 1_000L else null
        }

        COMPOUND_DURATION_REGEX.matchEntire(value)?.let { m ->
            val hStr = m.groupValues[1]
            val mStr = m.groupValues[2]
            val sStr = m.groupValues[3]
            if (hStr.isEmpty() && mStr.isEmpty() && sStr.isEmpty()) return null
            val hours = hStr.toLongOrNull() ?: 0L
            val minutes = mStr.toLongOrNull() ?: 0L
            val seconds = sStr.toLongOrNull() ?: 0L
            val totalSeconds = hours * 3_600L + minutes * 60L + seconds
            return if (totalSeconds > 0L) totalSeconds * 1_000L else null
        }

        return null
    }

    private fun isSupportedYouTubeHost(host: String): Boolean =
        host == "youtu.be" ||
            host == "youtube.com" ||
            host == "youtube-nocookie.com" ||
            host.endsWith(".youtube.com") ||
            host.endsWith(".youtube-nocookie.com")

    private fun cleanCandidateUrl(raw: String): String {
        var s = raw.trim()
        while (s.isNotEmpty() && s.first() in charArrayOf('(', '[', '{', '<', '"', '\'')) {
            s = s.drop(1)
        }
        while (s.isNotEmpty() && s.last() in TRAILING_PUNCTUATION) {
            s = s.dropLast(1)
        }
        return s
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, List<String>> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<String, MutableList<String>>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = decodePart(if (eq >= 0) pair.substring(0, eq) else pair).lowercase(Locale.US)
            val value = if (eq >= 0) decodePart(pair.substring(eq + 1)) else ""
            if (key.isNotEmpty()) {
                result.getOrPut(key) { mutableListOf() }.add(value)
            }
        }
        return result
    }

    private fun parseFragmentTimestampParams(rawFragment: String?): Map<String, List<String>> {
        if (rawFragment.isNullOrBlank()) return emptyMap()
        // Supports #t=90, #t=1m30s, or #start=45
        return if (rawFragment.contains('=')) parseQueryParams(rawFragment) else emptyMap()
    }

    private fun extractStartPositionMs(
        queryParams: Map<String, List<String>>,
        fragmentParams: Map<String, List<String>>,
    ): Long? {
        val candidates = listOf(
            queryParams["t"]?.firstOrNull(),
            queryParams["time_continue"]?.firstOrNull(),
            queryParams["start"]?.firstOrNull(),
            fragmentParams["t"]?.firstOrNull(),
            fragmentParams["start"]?.firstOrNull(),
        )
        for (candidate in candidates) {
            parseTimestampToMs(candidate)?.let { return it }
        }
        return null
    }

    private fun decodePart(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)
}
