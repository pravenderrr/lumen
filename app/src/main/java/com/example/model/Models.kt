package com.example.model

import androidx.compose.runtime.Immutable
import java.util.Locale

enum class AppTab(val route: String) {
    HOME("home"),
    SUBSCRIPTIONS("subscriptions"),
    GROUPS("groups"),
    LIBRARY("library"),
}

enum class CollectionViewMode {
    GRID,
    LIST,
}

enum class ThemeMode {
    DARK,
    LIGHT,
}

enum class AudioTrackKind(val badgeLabel: String?) {
    ORIGINAL("Original"),
    DUBBED("Dubbed"),
    DUBBED_AUTO("Auto-dubbed"),
    DESCRIPTIVE("Descriptive"),
    UNKNOWN(null),
}

enum class DefaultAudioMode(val label: String, val description: String) {
    ORIGINAL_AUDIO("Original Audio", "Play the creator's original language track by default"),
    DEVICE_LANGUAGE("Device Language", "Prefer matching dubbed tracks, then original audio"),
}

enum class DefaultCaptionsMode(val label: String) {
    OFF("Off"),
    AUTO_VIDEO_LANGUAGE("Auto (Video Language)"),
    DEVICE_LANGUAGE("Device Language"),
}

enum class CaptionTextSize(val label: String, val fontSizeSp: Float) {
    SMALL("Small", 13f),
    NORMAL("Normal", 15.5f),
    LARGE("Large", 18.5f),
    EXTRA_LARGE("Extra Large", 22f),
}

enum class FullscreenResizeMode(val label: String) {
    FIT("Fit"),
    ZOOM("Zoom"),
}

enum class GroupIconKey(val label: String) {
    FOLDER("Folder"),
    TECH("Tech"),
    MUSIC("Music"),
    GAMING("Gaming"),
    EDUCATION("Education"),
    NEWS("News"),
    SCIENCE("Science"),
    ENTERTAINMENT("Entertainment"),
    PODCASTS("Podcasts"),
    SPORTS("Sports"),
    STAR("Star"),
    BOOKMARK("Bookmark"),
}

enum class PlaybackScope {
    GENERAL_FEED,
    PLAYLIST,
}

enum class PlayerSheetState {
    HIDDEN,
    MINI,
    EXPANDED,
    FULLSCREEN,
}

enum class LumenRepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class SearchFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    CHANNELS("Channels"),
    PLAYLISTS("Playlists"),
    SHORTS("Shorts"),
}

enum class ChannelTabKind(val label: String) {
    VIDEOS("Videos"),
    PLAYLISTS("Playlists"),
    LIVE("Live"),
    SHORTS("Shorts"),
    ABOUT("About"),
}

enum class SortOption(val label: String) {
    CUSTOM_ORDER("Custom Order"),
    RECENTLY_ADDED("Recently Added"),
    NEWEST_TO_OLDEST("Upload Date (Newest First)"),
    OLDEST_TO_NEWEST("Upload Date (Oldest First)"),
    MOST_POPULAR("Most Views"),
    TITLE_AZ("Title (A–Z)"),
    TITLE_ZA("Title (Z–A)"),
    CHANNEL_AZ("Channel (A–Z)"),
    DURATION("Duration (Longest First)"),
    DURATION_SHORTEST("Duration (Shortest First)"),
    LAST_WATCHED("Last Watched"),
}

@Immutable
data class SortPreference(
    val option: SortOption = SortOption.RECENTLY_ADDED,
    val ascending: Boolean = false,
)

@Immutable
data class HomeFilterChip(
    val id: String,
    val label: String,
    val kind: Kind,
    val keyword: String = "",
) {
    enum class Kind {
        ALL,
        FOR_YOU,
        TRENDING,
        CATEGORY,
        SUBSCRIPTIONS,
        RECENTLY_UPLOADED,
        KEYWORD,
        LIVE,
    }
}

@Immutable
data class StreamErrorInfo(
    val message: String,
    val errorCodeName: String = "",
    val httpStatus: Int? = null,
    val codecInfo: String = "",
    val rawDetails: String = "",
    val isPlayabilityRestriction: Boolean = false,
) {
    fun toCopyableText(videoTitle: String, videoId: String): String = buildString {
        appendLine("Lumen Playback Error")
        appendLine("Video: $videoTitle ($videoId)")
        appendLine("Message: $message")
        if (errorCodeName.isNotBlank()) appendLine("Code: $errorCodeName")
        if (httpStatus != null) appendLine("HTTP Status: $httpStatus")
        if (codecInfo.isNotBlank()) appendLine("Codec/Stream: $codecInfo")
        if (rawDetails.isNotBlank()) {
            appendLine("---")
            appendLine(rawDetails)
        }
    }
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    MUXING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

@Immutable
data class VideoItem(
    val id: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelId: String = "",
    val channelUrl: String = "",
    val channelAvatarUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Long = 0L,
    val viewCount: Long = -1L,
    val uploadDateText: String = "",
    val uploadDateDetailText: String = "",
    val isLive: Boolean = false,
    val isShort: Boolean = false,
    val resumePositionMs: Long = 0L,
    val localFileUri: String? = null,
    val localThumbnailPath: String? = null,
    val resolvedQualityBadge: String? = null,
    val playlistId: String? = null,
    val addedAtMs: Long = 0L,
    val publishedAtMs: Long = 0L,
    val fetchedAtMs: Long = 0L,
    val positionOrder: Int = 0,
) {
    val durationMs: Long get() = (durationSeconds * 1000L).coerceAtLeast(0L)
    val isOfflineAvailable: Boolean get() = !localFileUri.isNullOrBlank()
    val resumeFraction: Float
        get() = if (durationMs > 0L && resumePositionMs > 0L) {
            (resumePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

@Immutable
data class ChannelItem(
    val id: String,
    val url: String,
    val name: String,
    val avatarUrl: String = "",
    val bannerUrl: String = "",
    val description: String = "",
    val subscriberCount: Long = -1L,
    val isVerified: Boolean = false,
    val groupIds: Set<Long> = emptySet(),
    val lastRefreshedAt: Long = 0L,
    val subscribedAt: Long = 0L,
)

@Immutable
data class PlaylistItem(
    val id: String,
    val url: String,
    val name: String,
    val description: String = "",
    val uploaderName: String = "",
    val thumbnailUrl: String = "",
    val videoCount: Int = 0,
    val isLocal: Boolean = false,
    val isDownloaded: Boolean = false,
    val isPinned: Boolean = false,
    val totalSizeBytes: Long = 0L,
    val subfolderName: String? = null,
    val updatedAtMs: Long = 0L,
)

enum class ClearHistoryScope(val label: String) {
    TODAY("Today"),
    LAST_7_DAYS("Last 7 Days"),
    ALL_TIME("All Time"),
}

@Immutable
data class CommentItem(
    val id: String,
    val author: String,
    val authorAvatarUrl: String,
    val text: String,
    val publishedTime: String,
    val likeCount: Int,
    val isPinned: Boolean = false,
    val isUploader: Boolean = false,
    val replyCount: Int = 0,
)

@Immutable
data class ChapterItem(
    val title: String,
    val startSeconds: Long,
    val previewThumbnailUrl: String = "",
) {
    val startMs: Long get() = startSeconds * 1000L
}

@Immutable
data class SponsorSegment(
    val uuid: String,
    val category: String,
    val startMs: Long,
    val endMs: Long,
) {
    val displayName: String
        get() = when (category) {
            "sponsor" -> "Sponsor"
            "intro" -> "Intro"
            "outro" -> "Outro"
            "selfpromo" -> "Self-Promo"
            "interaction" -> "Interaction"
            "music_offtopic" -> "Non-Music"
            "preview" -> "Preview"
            "filler" -> "Filler"
            "poi_highlight" -> "Highlight"
            else -> category.replaceFirstChar { it.uppercase(Locale.US) }
        }
}

@Immutable
data class StreamOption(
    val label: String, // e.g., "1080p", "2160p", "Audio Only"
    val height: Int,
    val fps: Int,
    val codec: String,
    val bitrateKbps: Int,
    val url: String,
    val mimeType: String,
    val itag: Int,
    val isVideoOnly: Boolean,
    val isAudioOnly: Boolean = false,
    val fileSizeBytes: Long = -1L,
    val width: Int = 0,
) {
    /**
     * Label-first resolution tier classification:
     * 1. Prefer parsed numeric label (e.g. "1080p", "1080p60") so ultrawide cinema streams
     *    like 1920x804 are not mislabeled as 720p.
     * 2. Fall back to min(width, height) for vertical/portrait (e.g. 1080x1920 -> 1080) or unlabeled streams.
     * 3. Finally fall back to raw height.
     */
    val effectiveTierHeight: Int
        get() = ResolutionTierResolver.resolveTierHeight(label = label, width = width, height = height)

    val qualityBadge: String
        get() = QualityBadgeFormatter.format(effectiveTierHeight, fps, codec, bitrateKbps, isAudioOnly)
}

@Immutable
data class QueueEntry(
    val queueEntryId: String,
    val video: VideoItem,
)

@Immutable
data class TimedCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

object ResolutionTierResolver {
    private val LABEL_HEIGHT_REGEX = Regex("""(\d{3,4})\s*p(?:\d{2,3})?\b""", RegexOption.IGNORE_CASE)

    fun resolveTierHeight(label: String?, width: Int, height: Int): Int {
        if (!label.isNullOrBlank()) {
            val match = LABEL_HEIGHT_REGEX.find(label)
            val parsed = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (parsed != null && parsed in 144..4320) return parsed
        }
        if (width > 0 && height > 0) {
            return minOf(width, height)
        }
        return height.coerceAtLeast(0)
    }

    fun parseTargetHeight(label: String?): Int? {
        if (label.isNullOrBlank()) return null
        return LABEL_HEIGHT_REGEX.find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: label.removeSuffix("p").removeSuffix("P").trim().toIntOrNull()
    }
}

@Immutable
data class AudioTrackOption(
    val id: String,
    val label: String,
    val localeCode: String,
    val codec: String,
    val bitrateKbps: Int,
    val url: String,
    val mimeType: String,
    val itag: Int,
    val trackKind: AudioTrackKind = AudioTrackKind.UNKNOWN,
    val trackId: String = "",
    val trackName: String = "",
) {
    val badgeLabel: String?
        get() = trackKind.badgeLabel

    val cacheDiscriminator: String
        get() = com.example.domain.AudioTrackSelector.sanitizeCacheDiscriminator(
            trackId = trackId,
            localeCode = localeCode,
            trackKind = trackKind,
        )
}

@Immutable
data class SubtitleOption(
    val id: String,
    val label: String,
    val languageCode: String,
    val url: String,
    val mimeType: String,
    val isAutoGenerated: Boolean,
)

@Immutable
data class ResolvedStreamBundle(
    val video: VideoItem,
    val description: String,
    val descriptionType: String = "PLAIN_TEXT",
    val likeCount: Long,
    val viewCount: Long,
    val subscriberCount: Long,
    val uploadDateText: String,
    val uploadDateDetailText: String = "",
    val hlsUrl: String? = null,
    val videoOptions: List<StreamOption> = emptyList(),
    val progressiveOptions: List<StreamOption> = emptyList(),
    val audioTracks: List<AudioTrackOption> = emptyList(),
    val subtitles: List<SubtitleOption> = emptyList(),
    val chapters: List<ChapterItem> = emptyList(),
    val relatedVideos: List<VideoItem> = emptyList(),
)

@Immutable
data class PlaybackProgress(
    val videoId: String = "",
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val positionTimestampMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
)

@Immutable
data class ImportedChannelPreview(
    val channelId: String,
    val name: String,
    val url: String,
    val avatarUrl: String = "",
    val isDuplicate: Boolean = false,
)

object QualityBadgeFormatter {
    fun format(
        height: Int,
        fps: Int,
        codec: String,
        bitrateKbps: Int,
        isAudioOnly: Boolean,
    ): String {
        val cleanCodec = normalizeCodec(codec)
        if (isAudioOnly) {
            val kbps = if (bitrateKbps > 0) " ${bitrateKbps}K" else ""
            return "${cleanCodec.ifBlank { "OPUS" }}$kbps".uppercase(Locale.US)
        }
        val res = when {
            height >= 2160 -> "4K"
            height > 0 -> "${height}P"
            else -> "AUTO"
        }
        val fpsPart = if (fps >= 50) " ${fps}FPS" else ""
        val codecPart = if (cleanCodec.isNotBlank()) " · $cleanCodec" else ""
        return "$res$fpsPart$codecPart".uppercase(Locale.US)
    }

    fun normalizeCodec(raw: String): String {
        val lower = raw.lowercase(Locale.US)
        return when {
            lower.contains("av01") || lower.contains("av1") -> "AV1"
            lower.contains("vp9") || lower.contains("vp09") -> "VP9"
            lower.contains("avc") || lower.contains("h264") -> "AVC"
            lower.contains("opus") -> "OPUS"
            lower.contains("mp4a") || lower.contains("aac") -> "AAC"
            lower.contains("mp3") -> "MP3"
            else -> raw.substringBefore('.').uppercase(Locale.US).take(6)
        }
    }
}

object FormatUtils {
    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return "0:00"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatDurationMs(ms: Long): String = formatDuration((ms / 1000L).coerceAtLeast(0L))

    fun formatCount(count: Long, suffix: String = ""): String {
        if (count < 0L) return ""
        val body = when {
            count >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", count / 1_000_000_000.0)
            count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
            count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
            else -> count.toString()
        }.replace(".0", "")
        return if (suffix.isNotEmpty()) "$body $suffix" else body
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            else -> String.format(Locale.US, "%.0f KB", bytes / kb)
        }
    }

    fun sanitizeFileName(raw: String, maxLength: Int = 80): String {
        return raw
            .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
            .take(maxLength)
            .ifBlank { "lumen_media" }
    }

    fun extractVideoId(urlOrId: String): String {
        if (urlOrId.matches(Regex("^[A-Za-z0-9_-]{11}$"))) return urlOrId
        val patterns = listOf(
            Regex("[?&]v=([A-Za-z0-9_-]{11})"),
            Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
            Regex("/shorts/([A-Za-z0-9_-]{11})"),
            Regex("/embed/([A-Za-z0-9_-]{11})"),
            Regex("/live/([A-Za-z0-9_-]{11})"),
        )
        for (p in patterns) {
            p.find(urlOrId)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return urlOrId.hashCode().toUInt().toString(16)
    }
}
