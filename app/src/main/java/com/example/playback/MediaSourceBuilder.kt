package com.example.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.example.data.network.OkHttpDownloader
import com.example.data.network.YouTubeExtractorService
import com.example.diagnostics.DiagnosticsLogger
import com.example.model.AudioTrackOption
import com.example.model.StreamOption
import com.example.model.SubtitleOption
import com.example.model.VideoItem
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class MediaSourceBuilder(
    context: Context,
    streamingOkHttpClient: OkHttpClient,
) {
    private val appContext = context.applicationContext

    /** Fail-fast streaming client sharing connection pool and dispatcher with okHttpClient. */
    private val fastStreamingClient: OkHttpClient = streamingOkHttpClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val okHttpDataSourceFactory: OkHttpDataSource.Factory =
        OkHttpDataSource.Factory(fastStreamingClient)
            .setUserAgent(OkHttpDownloader.USER_AGENT)
            .setDefaultRequestProperties(
                mapOf(
                    "Accept" to "*/*",
                    "Accept-Language" to "en-US,en;q=0.9",
                ),
            )

    /** Wires ExoPlayer's DefaultBandwidthMeter strictly to upstream HTTP transfers (ignores disk cache hits). */
    fun setBandwidthMeter(meter: DefaultBandwidthMeter?) {
        okHttpDataSourceFactory.setTransferListener(meter)
    }

    /** Cached HTTP DataSource backed by the single process-wide SimpleCache. */
    private val cachedHttpDataSourceFactory: CacheDataSource.Factory by lazy {
        CacheDataSource.Factory()
            .setCache(StreamCacheProvider.get(appContext))
            .setUpstreamDataSourceFactory(okHttpDataSourceFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** Uncached HTTP DataSource strictly used for sideloaded WebVTT/TTML/SRT captions and fallback retries. */
    private val uncachedHttpDataSourceFactory: DataSource.Factory = okHttpDataSourceFactory

    /** Local file & SAF content:// DataSource bypassing SimpleCache entirely. */
    private val localDataSourceFactory: DefaultDataSource.Factory = DefaultDataSource.Factory(appContext)

    private val validationClient: OkHttpClient = streamingOkHttpClient

    fun isPlayableHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("https://") || url.startsWith("http://")
    }

    fun buildMediaMetadata(
        video: VideoItem,
        artworkData: ByteArray? = null,
        localArtworkPath: String? = null,
    ): MediaMetadata {
        val builder = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setAlbumTitle("Lumen")
        if (artworkData != null && artworkData.isNotEmpty()) {
            builder.setArtworkData(artworkData, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        } else if (!localArtworkPath.isNullOrBlank()) {
            val uri = if (localArtworkPath.startsWith("content://") || localArtworkPath.startsWith("file://")) {
                Uri.parse(localArtworkPath)
            } else {
                Uri.fromFile(File(localArtworkPath))
            }
            builder.setArtworkUri(uri)
        } else if (video.thumbnailUrl.isNotBlank()) {
            builder.setArtworkUri(Uri.parse(video.thumbnailUrl))
        }
        return builder.build()
    }

    fun buildLocalMediaSource(
        video: VideoItem,
        uriOrPath: String,
        artworkData: ByteArray? = null,
        localArtworkPath: String? = null,
    ): MediaSource {
        val resolvedUri = if (uriOrPath.startsWith("content://") || uriOrPath.startsWith("file://")) {
            Uri.parse(uriOrPath)
        } else {
            Uri.fromFile(File(uriOrPath))
        }
        val mediaItem = MediaItem.Builder()
            .setMediaId(video.id)
            .setUri(resolvedUri)
            .setMediaMetadata(buildMediaMetadata(video, artworkData, localArtworkPath))
            .build()
        return ProgressiveMediaSource.Factory(localDataSourceFactory)
            .createMediaSource(mediaItem)
    }

    /**
     * Builds an adaptive MergingMediaSource pairing:
     * - videoSource at index 0 carrying video.id + metadata + MediaItem customCacheKey "${videoId}_v_${itag}"
     * - audioSource carrying MediaItem customCacheKey "${videoId}_a_${itag}_${discriminator}"
     * - subtitle sources via ProgressiveMediaSource + SubtitleExtractor on uncached DataSource (Media3 1.11.2 safe)
     *
     * @param bypassCache When true (during error recovery), streams directly via OkHttpDataSource.
     */
    fun buildAdaptiveMediaSource(
        video: VideoItem,
        videoOption: StreamOption?,
        audioTrack: AudioTrackOption?,
        enabledSubtitle: SubtitleOption?,
        artworkData: ByteArray? = null,
        bypassCache: Boolean = false,
    ): MediaSource {
        val metadata = buildMediaMetadata(video, artworkData)
        val dsFactory: DataSource.Factory = if (bypassCache) {
            uncachedHttpDataSourceFactory
        } else {
            cachedHttpDataSourceFactory
        }

        // Audio-only mode
        if (videoOption == null && audioTrack != null) {
            require(isPlayableHttpUrl(audioTrack.url)) { "Audio stream URL is invalid" }
            val audioItem = MediaItem.Builder()
                .setMediaId(video.id)
                .setUri(audioTrack.url)
                .setCustomCacheKey("${video.id}_a_${audioTrack.itag}_${audioTrack.cacheDiscriminator}")
                .setMediaMetadata(metadata)
                .build()
            return ProgressiveMediaSource.Factory(dsFactory)
                .createMediaSource(audioItem)
        }

        // Progressive muxed stream (e.g. 360p/720p fallback)
        if (videoOption != null && !videoOption.isVideoOnly) {
            require(isPlayableHttpUrl(videoOption.url)) { "Progressive video URL is invalid" }
            val progItem = MediaItem.Builder()
                .setMediaId(video.id)
                .setUri(videoOption.url)
                .setCustomCacheKey("${video.id}_v_${videoOption.itag}")
                .setMediaMetadata(metadata)
                .build()
            return ProgressiveMediaSource.Factory(dsFactory)
                .createMediaSource(progItem)
        }

        // Adaptive video-only + separate audio + optional SubtitleExtractor tracks
        val vOpt = requireNotNull(videoOption) { "videoOption must not be null for adaptive merge" }
        require(isPlayableHttpUrl(vOpt.url)) { "Adaptive video URL is invalid" }
        val videoItem = MediaItem.Builder()
            .setMediaId(video.id)
            .setUri(vOpt.url)
            .setCustomCacheKey("${video.id}_v_${vOpt.itag}")
            .setMediaMetadata(metadata)
            .build()
        val videoSource = ProgressiveMediaSource.Factory(dsFactory)
            .createMediaSource(videoItem)

        val sources = mutableListOf<MediaSource>(videoSource)

        if (audioTrack != null && isPlayableHttpUrl(audioTrack.url)) {
            val audioItem = MediaItem.Builder()
                .setMediaId("${video.id}_audio")
                .setUri(audioTrack.url)
                .setCustomCacheKey("${video.id}_a_${audioTrack.itag}_${audioTrack.cacheDiscriminator}")
                .build()
            val audioSource = ProgressiveMediaSource.Factory(dsFactory)
                .createMediaSource(audioItem)
            sources.add(audioSource)
        }

        return if (sources.size == 1) {
            sources.first()
        } else {
            MergingMediaSource(*sources.toTypedArray())
        }
    }

    /**
     * Fetches a sidecar caption track strictly via non-caching OkHttp (never touching ExoPlayer's
     * MediaSource or SimpleCache), preferring `fmt=vtt` for YouTube timedtext URLs and falling back
     * to the original URL if needed. Always closes the HTTP Response via `.use`.
     */
    fun fetchAndParseSubtitles(videoId: String, subtitle: SubtitleOption): Result<ParsedSubtitleResult> {
        val candidateUrls = buildList {
            if (subtitle.url.contains("timedtext", ignoreCase = true)) {
                val vttUrl = YouTubeExtractorService.normalizeTimedTextToVtt(subtitle.url)
                add(vttUrl)
                if (vttUrl != subtitle.url) add(subtitle.url)
            } else {
                add(subtitle.url)
            }
        }.distinct()

        var lastError: Throwable? = null
        var lastReason = "no_candidate_url"

        for (url in candidateUrls) {
            if (!isPlayableHttpUrl(url)) {
                lastReason = "invalid_url"
                continue
            }
            val attempt = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept-Encoding", "identity")
                    .header("User-Agent", OkHttpDownloader.USER_AGENT)
                    .build()
                validationClient.newCall(req).execute().use { resp ->
                    val contentType = resp.header("Content-Type").orEmpty()
                    val bodyText = resp.body?.string().orEmpty()
                    val byteLen = bodyText.toByteArray(Charsets.UTF_8).size
                    if (!resp.isSuccessful || bodyText.isBlank()) {
                        lastReason = "http_${resp.code}_bytes_$byteLen"
                        DiagnosticsLogger.recordNonFatal(
                            tag = "Captions",
                            message = "fetch_empty video=$videoId lang=${subtitle.languageCode} http=${resp.code} ct=$contentType bytes=$byteLen reason=$lastReason",
                        )
                        return@use null
                    }
                    val parsed = SidecarSubtitleParser.parse(
                        rawPayload = bodyText,
                        mimeHint = subtitle.mimeType,
                        contentTypeHeader = contentType,
                    )
                    val failureReason = if (parsed.cues.isEmpty()) "parsed_zero_cues" else "ok"
                    DiagnosticsLogger.recordNonFatal(
                        tag = "Captions",
                        message = "fetch video=$videoId lang=${subtitle.languageCode} auto=${subtitle.isAutoGenerated} http=${resp.code} ct=$contentType bytes=$byteLen fmt=${parsed.detectedFormat} cues=${parsed.cues.size} status=$failureReason",
                    )
                    if (parsed.cues.isNotEmpty()) parsed else {
                        lastReason = failureReason
                        null
                    }
                }
            }.onFailure { err ->
                lastError = err
                lastReason = err.javaClass.simpleName
                DiagnosticsLogger.recordNonFatal(
                    tag = "Captions",
                    message = "fetch_error video=$videoId lang=${subtitle.languageCode} reason=$lastReason",
                    throwable = err,
                )
            }.getOrNull()

            if (attempt != null) {
                return Result.success(attempt)
            }
        }

        return Result.failure(lastError ?: IllegalStateException("Captions unavailable ($lastReason)"))
    }

    fun resolveSubtitleMime(rawMime: String): String = when {
        rawMime.contains("ttml", ignoreCase = true) || rawMime.contains("xml", ignoreCase = true) -> MimeTypes.APPLICATION_TTML
        rawMime.contains("subrip", ignoreCase = true) || rawMime.contains("srt", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
        else -> MimeTypes.TEXT_VTT
    }

    fun evictVideoCache(videoId: String) {
        StreamCacheProvider.evictForVideo(appContext, videoId)
    }

    fun release() {
        StreamCacheProvider.releaseIfIdle()
    }
}
