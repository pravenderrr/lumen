package com.example.config

/**
 * Centralized configuration constants for Lumen.
 * Keep all tunable defaults isolated here so behavior changes stay single-source-of-truth.
 */
object AppConfig {
    // Video & Audio Quality Defaults
    const val DEFAULT_WIFI_QUALITY_LABEL = "1080p"
    const val DEFAULT_MOBILE_QUALITY_LABEL = "720p"
    const val DEFAULT_DOWNLOAD_QUALITY_LABEL = "Ask every time"
    const val DEFAULT_AUDIO_DOWNLOAD_QUALITY = "Best M4A"
    const val DEFAULT_PREFER_60FPS_WIFI = true
    const val DEFAULT_PREFER_60FPS_MOBILE = false
    const val DEFAULT_PREFERRED_CODEC = "Auto"
    const val DEFAULT_PLAYBACK_SPEED = 1.0f
    const val DEFAULT_LONG_PRESS_BOOST_SPEED = 2.0f
    const val DEFAULT_DOUBLE_TAP_SEEK_SECONDS = 10
    const val DEFAULT_AUTOPLAY_NEXT_VIDEO = true
    const val DEFAULT_BACKGROUND_AUDIO_MODE = false
    const val DEFAULT_PIP_ENABLED = false

    val STREAMING_QUALITY_OPTIONS: List<String> = listOf(
        "Auto", "2160p", "1440p", "1080p", "720p", "480p", "360p", "240p", "144p", "Audio Only",
    )

    val MOBILE_QUALITY_OPTIONS: List<String> = listOf(
        "Same as Wi-Fi", "Auto", "1080p", "720p", "480p", "360p", "240p",
    )

    val DOWNLOAD_QUALITY_OPTIONS: List<String> = listOf(
        "Ask every time", "2160p", "1440p", "1080p", "720p", "480p", "360p", "240p", "144p", "Audio Only",
    )

    val AUDIO_DOWNLOAD_QUALITY_OPTIONS: List<String> = listOf(
        "Best M4A", "128 kbps", "64 kbps",
    )

    val PREFERRED_CODEC_OPTIONS: List<String> = listOf(
        "Auto", "H.264 (AVC)", "VP9", "AV1",
    )

    val PLAYBACK_SPEED_OPTIONS: List<Float> = listOf(
        0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f,
    )

    val LONG_PRESS_BOOST_SPEED_OPTIONS: List<Float> = listOf(
        1.5f, 2.0f, 2.5f, 3.0f,
    )

    val DOUBLE_TAP_SEEK_OPTIONS: List<Int> = listOf(
        5, 10, 15, 20, 30,
    )

    // Preload & Caching
    const val UPCOMING_PRELOAD_COUNT = 3
    const val STREAMING_CACHE_MAX_BYTES: Long = 400L * 1024L * 1024L // 400 MB
    const val IMAGE_CACHE_MAX_BYTES: Long = 120L * 1024L * 1024L // 120 MB
    const val NOTIFICATION_ARTWORK_MAX_BYTES = 256 * 1024 // 256 KB Binder-safe limit
    const val NOTIFICATION_ARTWORK_MAX_DIMENSION = 512

    // Artwork Target Resolutions & Layout Sizing
    const val THUMBNAIL_TARGET_WIDTH = 1280
    const val THUMBNAIL_TARGET_HEIGHT = 720
    const val AVATAR_TARGET_SIZE = 1080
    const val BANNER_TARGET_WIDTH = 1440

    // Tight Spacing & Larger Thumbnail Tokens (dp / dp-per-sec)
    const val FEED_HORIZONTAL_PADDING_DP = 6
    const val FEED_CARD_CORNER_DP = 8
    const val FEED_CARD_GAP_DP = 10
    const val FEED_THUMB_TO_TITLE_GAP_DP = 6
    const val FEED_TITLE_TO_META_GAP_DP = 2
    const val FEED_TEXT_HORIZONTAL_PADDING_DP = 10

    const val UP_NEXT_THUMBNAIL_WIDTH_DP = 156
    const val UP_NEXT_ROW_MIN_HEIGHT_DP = 92
    const val UP_NEXT_ROW_GAP_DP = 6
    const val UP_NEXT_OUTER_PADDING_DP = 10
    const val UP_NEXT_INNER_GAP_DP = 10

    const val GRID_GUTTER_DP = 8
    const val GRID_HORIZONTAL_PADDING_DP = 8
    const val CAROUSEL_VIDEO_WIDTH_DP = 260
    const val CAROUSEL_PLAYLIST_WIDTH_DP = 176
    const val CAROUSEL_ITEM_GAP_DP = 8
    const val SHORTS_ROW_CARD_WIDTH_DP = 164
    const val SHORTS_GRID_GAP_DP = 6

    // Player Surface & Slide-Down-to-Minimize Thresholds
    const val USE_TEXTURE_VIEW_PLAYER = true
    const val PLAYER_MINIMIZE_DRAG_THRESHOLD_DP = 110f
    const val PLAYER_MINIMIZE_FLING_VELOCITY_DP_S = 900f
    const val PLAYER_MINIMIZE_SETTLE_FLOOR = 0.72f
    const val PLAYER_MINIMIZE_MIN_SCALE = 0.88f

    // Shared Collection View Mode Sync
    const val SYNC_COLLECTION_VIEW_MODE_GLOBAL = true

    // Content Filtering, Discovery & Resume Thresholds
    const val DEFAULT_HIDE_SHORTS = true
    const val DEFAULT_REMEMBER_VIDEO_POSITION = true
    const val SHORTS_DURATION_CUTOFF_SECONDS = 62L
    const val HISTORY_RESUME_MIN_SECONDS = 5L
    const val RESUME_MIN_POSITION_MS = 5_000L
    const val RESUME_END_MARGIN_MS = 10_000L
    const val HISTORY_RESUME_COMPLETION_RATIO = 0.95f
    const val RELATED_QUEUE_TARGET_MIN = 12
    const val RELATED_QUEUE_TARGET_MAX = 15
    const val COOLDOWN_WINDOW_MS: Long = 3L * 60L * 60L * 1000L // 3 hours
    const val HOME_ALGO_RELATED_SEEDS = 3
    const val HOME_ALGO_SUB_CHANNELS = 5
    const val MAX_SORT_AUTO_FETCH_PAGES = 6

    // SponsorBlock
    const val DEFAULT_SPONSORBLOCK_ENABLED = true
    const val SPONSORBLOCK_API_BASE = "https://sponsor.ajay.app/api/skipSegments"
    const val SPONSORBLOCK_TIMEOUT_MS = 4_000L
    const val SPONSORBLOCK_SKIP_COOLDOWN_MS = 1_500L
    val DEFAULT_SPONSORBLOCK_CATEGORIES: Set<String> = setOf(
        "sponsor",
        "intro",
        "outro",
        "selfpromo",
    )
    val ALL_SPONSORBLOCK_CATEGORIES: List<String> = listOf(
        "sponsor",
        "intro",
        "outro",
        "selfpromo",
        "interaction",
        "music_offtopic",
        "preview",
        "filler",
        "poi_highlight",
    )

    // Network & Rate Limiting
    const val SEARCH_DEBOUNCE_MS = 300L
    const val SUBSCRIPTION_REFRESH_CONCURRENCY = 3
    const val SUBSCRIPTION_IMPORT_HYDRATE_CONCURRENCY = 3
    const val CHANNEL_REFRESH_COOLDOWN_MS: Long = 10L * 60L * 1000L // 10 minutes
    const val HTTP_CONNECT_TIMEOUT_SEC = 15L
    const val HTTP_READ_TIMEOUT_SEC = 20L
    const val PROGRESS_TICK_MS = 120L
    const val HISTORY_SAVE_INTERVAL_MS = 12_000L // Throttle Room writes to ~12s
    const val CONTROLS_AUTO_HIDE_MS = 3_000L
    const val SKIP_TOAST_DURATION_MS = 4_500L

    // Downloads & Muxer
    const val DEFAULT_WIFI_ONLY_DOWNLOADS = false
    const val MAX_CONCURRENT_DOWNLOADS = 2
    const val DOWNLOAD_CHUNK_BYTES = 2 * 1024 * 1024 // 2 MB byte-range chunks
    const val DOWNLOAD_CHUNKS_PER_STREAM = 4
    const val DOWNLOAD_MIN_CHUNKED_SIZE_BYTES = 2L * 1024L * 1024L // 2 MB threshold
    const val DOWNLOAD_BUFFER_BYTES = 128 * 1024 // 128 KB per worker
    const val DOWNLOAD_STALL_MIN_BYTES_PER_SEC = 32 * 1024L // 32 KB/s stall threshold
    const val DOWNLOAD_CHUNK_MAX_RETRIES = 3
    const val DOWNLOAD_UI_THROTTLE_MS = 300L
    const val DOWNLOAD_DB_THROTTLE_MS = 1_500L
    const val DOWNLOAD_HTTP_READ_TIMEOUT_SEC = 30L
    const val DOWNLOAD_POOL_MAX_IDLE = 8
    const val DOWNLOAD_POOL_KEEP_ALIVE_MIN = 2L
    const val DOWNLOAD_MAX_REQUESTS_PER_HOST = 8
    const val SAF_COPY_BUFFER_BYTES = 256 * 1024 // 256 KB sequential SAF copy
    const val OFFLINE_THUMBNAILS_DIR = "offline_thumbnails"
    const val DEFAULT_DOWNLOADS_DIR = "LumenDownloads"
    const val DEFAULT_MUXER_BUFFER_BYTES = 2 * 1024 * 1024 // 2 MB minimum safe buffer
    const val MUXER_OFFSET_SCAN_FRAMES = 30
    const val ORGANIZER_COPY_BUFFER_BYTES = 64 * 1024 // 64 KB buffered SAF copy

    // Groups, Home Header & Bottom Navigation Labels
    const val HOME_HEADER_TITLE = "Lumen"
    const val BOTTOM_TAB_HOME_LABEL = "Home"
    const val BOTTOM_TAB_SUBS_LABEL = "Subs"
    const val BOTTOM_TAB_GROUPS_LABEL = "Groups"
    const val BOTTOM_TAB_LIBRARY_LABEL = "Library"
    const val GROUP_CARD_MAX_AVATAR_PREVIEWS = 4

    // Home Category Chips (exact order; "For You" is default on launch)
    const val HOME_DEFAULT_CHIP_ID = "for_you"
    const val HOME_SPARSE_PAGE_MIN_ITEMS = 5
    const val HOME_SPARSE_PAGE_MAX_EXTRA_FETCHES = 2
    val HOME_CATEGORY_CHIPS: List<Triple<String, String, String>> = listOf(
        Triple("for_you", "For You", ""),
        Triple("trending", "Trending", ""),
        Triple("music", "Music", "official music video"),
        Triple("gaming", "Gaming", "gaming gameplay review"),
        Triple("news", "News", "world news report"),
        Triple("tech", "Tech", "technology review explained"),
        Triple("education", "Education", "science history documentary explained"),
        Triple("movies", "Movies", "movie trailer cinema review"),
        Triple("sports", "Sports", "sports highlights analysis"),
        Triple("podcasts", "Podcasts", "full podcast episode interview"),
    )

    // Default UI Settings
    const val DEFAULT_DARK_MODE = true
    const val DEFAULT_GRID_VIEW = true
    const val DEFAULT_SKIP_SILENCE = false
    const val DEFAULT_LOUDNESS_NORM = false
    const val DEFAULT_COUNTRY_CODE = "US"
    const val PALETTE_CACHE_MAX_SIZE = 40
    const val PALETTE_MAX_DIMENSION = 128

    // Diagnostics & Backup
    const val CRASH_LOG_FILE_NAME = "last_crash.txt"
    const val DIAGNOSTICS_MAX_NON_FATAL = 25
    const val BACKUP_SCHEMA_VERSION = 1

    // Notification IDs & Channels
    const val CHANNEL_ID_PLAYBACK = "lumen_playback"
    const val CHANNEL_ID_DOWNLOADS = "lumen_downloads"
    const val NOTIFICATION_ID_DOWNLOAD = 2042
}
