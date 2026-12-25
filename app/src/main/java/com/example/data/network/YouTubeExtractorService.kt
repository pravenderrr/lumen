package com.example.data.network

import com.example.domain.ArtworkUrlResolver
import com.example.domain.VideoContentFilter
import com.example.model.AudioTrackOption
import com.example.model.ChannelItem
import com.example.model.ChannelTabKind
import com.example.model.ChapterItem
import com.example.model.CommentItem
import com.example.model.FormatUtils
import com.example.model.PlaylistItem
import com.example.model.ResolvedStreamBundle
import com.example.model.SearchFilter
import com.example.model.StreamOption
import com.example.model.SubtitleOption
import com.example.model.VideoItem
import com.example.util.DateTimeFormatters
import com.example.util.DescriptionParser
import org.schabi.newpipe.extractor.stream.Description
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.Locale

class PlayabilityException(
    override val message: String,
    val isRestriction: Boolean = true,
) : Exception(message)

data class SearchPageResult(
    val videos: List<VideoItem>,
    val channels: List<ChannelItem>,
    val playlists: List<PlaylistItem>,
    val nextPage: Page?,
    val queryHandler: SearchQueryHandler?,
)

data class CommentsPageResult(
    val comments: List<CommentItem>,
    val totalCount: Int,
    val nextPage: Page?,
    val commentsUrl: String,
)

data class ChannelTabPageResult(
    val videos: List<VideoItem>,
    val playlists: List<PlaylistItem>,
    val nextPage: Page?,
    val handler: ListLinkHandler,
)

data class ChannelDetailResult(
    val channel: ChannelItem,
    val availableTabs: Map<ChannelTabKind, ListLinkHandler>,
    val videos: List<VideoItem>,
    val nextPage: Page?,
)

data class PlaylistDetailResult(
    val playlist: PlaylistItem,
    val videos: List<VideoItem>,
    val nextPage: Page?,
)

class YouTubeExtractorService {

    private val ytService get() = ServiceList.YouTube
    private val kioskLock = Any()

    private suspend inline fun <T> safeExtract(crossinline block: () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(block())
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Fetches non-live regional trending videos.
     * YouTube's defaultKioskExtractor can resolve to "Live" in NewPipe v0.27.1; explicitly prefer
     * non-live kiosks and filter out live/upcoming/duration<=0 entries when includeLive == false.
     */
    suspend fun fetchTrending(
        countryCode: String,
        includeLive: Boolean = false,
    ): Result<List<VideoItem>> = safeExtract {
        val cc = ContentCountry(countryCode.uppercase(Locale.US).ifBlank { "US" })
        val preferredIds = if (includeLive) {
            listOf("live", "trending", "trending_music", "trending_gaming")
        } else {
            listOf("trending", "trending_music", "trending_gaming", "trending_movies_and_shows")
        }
        val extractors = synchronized(kioskLock) {
            val kioskList = ytService.kioskList
            kioskList.forceContentCountry(cc)
            kioskList.forceLocalization(Localization.DEFAULT)
            val availableIds = kioskList.availableKiosks.orEmpty()
            preferredIds.mapNotNull { candidateId ->
                val match = availableIds.firstOrNull { it.equals(candidateId, ignoreCase = true) }
                    ?: if (includeLive && candidateId == "live") availableIds.firstOrNull { it.contains("live", true) } else null
                match?.let { id -> runCatching { kioskList.getExtractorById(id, null) }.getOrNull() }
            }
        }
        val collected = mutableListOf<VideoItem>()

        for (extractor in extractors) {
            runCatching {
                extractor.fetchPage()
                val info = KioskInfo.getInfo(extractor)
                val mapped = info.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .filter { includeLive || it.isStandardVod() }
                    .mapNotNull { it.toVideoItemOrNull() }
                val filtered = if (includeLive) {
                    mapped.filter { it.isLive || it.url.contains("/live/", true) }
                } else {
                    VideoContentFilter.filterVideos(mapped, hideShorts = false, excludeLive = true)
                }
                collected.addAll(filtered)
            }
            if (collected.size >= 16) break
        }

        // If YouTube removed/changed the regional trending kiosk, use varied non-live discovery searches
        if (collected.isEmpty() && !includeLive) {
            val fallbackQueries = listOf(
                "documentary science technology",
                "music video official release",
                "explained history engineering",
            )
            for (q in fallbackQueries) {
                runCatching {
                    val handler = ytService.searchQHFactory.fromQuery(
                        q,
                        listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                        "",
                    )
                    val info = SearchInfo.getInfo(ytService, handler)
                    val items = info.relatedItems
                        .filterIsInstance<StreamInfoItem>()
                        .filter { it.isStandardVod() }
                        .mapNotNull { it.toVideoItemOrNull() }
                    collected.addAll(VideoContentFilter.filterVideos(items, hideShorts = false, excludeLive = true))
                }
            }
        }
        collected.distinctBy { it.id }
    }

    /**
     * Fetches strictly standard VOD videos from a matching YouTube category kiosk (when exposed
     * by NewPipeExtractor v0.27.1 for the selected region), returning null if no kiosk matches
     * so callers can fall back cleanly to video-filtered SearchExtractor queries.
     */
    suspend fun fetchCategoryKioskVideos(
        countryCode: String,
        kioskCandidates: List<String>,
    ): Result<List<VideoItem>?> = safeExtract {
        val cc = ContentCountry(countryCode.uppercase(Locale.US).ifBlank { "US" })
        val extractor = synchronized(kioskLock) {
            val kioskList = ytService.kioskList
            kioskList.forceContentCountry(cc)
            kioskList.forceLocalization(Localization.DEFAULT)
            val availableIds = kioskList.availableKiosks.orEmpty()
            val matched = kioskCandidates.firstNotNullOfOrNull { target ->
                availableIds.firstOrNull { it.equals(target, ignoreCase = true) }
            } ?: return@synchronized null
            kioskList.getExtractorById(matched, null)
        } ?: return@safeExtract null
        extractor.fetchPage()
        val info = KioskInfo.getInfo(extractor)
        val mapped = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .filter { it.isStandardVod() }
            .mapNotNull { it.toVideoItemOrNull() }
        VideoContentFilter.filterVideos(mapped, hideShorts = false, excludeLive = true)
    }

    suspend fun fetchLiveStreams(countryCode: String): Result<List<VideoItem>> = safeExtract {
        val fromKiosk = runCatching {
            val cc = ContentCountry(countryCode.uppercase(Locale.US).ifBlank { "US" })
            val extractor = synchronized(kioskLock) {
                val kioskList = ytService.kioskList
                kioskList.forceContentCountry(cc)
                kioskList.forceLocalization(Localization.DEFAULT)
                val liveId = kioskList.availableKiosks.orEmpty().firstOrNull { it.contains("live", true) }
                    ?: kioskList.defaultKioskId
                kioskList.getExtractorById(liveId, null)
            }
            extractor.fetchPage()
            KioskInfo.getInfo(extractor).relatedItems
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { it.toVideoItemOrNull() }
                .filter { it.isLive || it.url.contains("/live/", true) }
        }.getOrDefault(emptyList())

        if (fromKiosk.isNotEmpty()) return@safeExtract fromKiosk

        val handler = ytService.searchQHFactory.fromQuery(
            "live stream now",
            listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
            "",
        )
        SearchInfo.getInfo(ytService, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toVideoItemOrNull() }
            .filter { it.isLive }
    }

    suspend fun fetchRelatedVideos(videoUrl: String): Result<List<VideoItem>> = safeExtract {
        val info = StreamInfo.getInfo(ytService, videoUrl)
        info.relatedItems.orEmpty()
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toVideoItemOrNull() }
    }

    suspend fun fetchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            ytService.suggestionExtractor.suggestionList(query)
        }.getOrDefault(emptyList())
    }

    suspend fun search(
        query: String,
        filter: SearchFilter,
        vodOnly: Boolean = false,
    ): Result<SearchPageResult> = safeExtract {
        val contentFilters = when (filter) {
            SearchFilter.ALL -> if (vodOnly) listOf(YoutubeSearchQueryHandlerFactory.VIDEOS) else emptyList()
            SearchFilter.VIDEOS -> listOf(YoutubeSearchQueryHandlerFactory.VIDEOS)
            SearchFilter.CHANNELS -> listOf(YoutubeSearchQueryHandlerFactory.CHANNELS)
            SearchFilter.PLAYLISTS -> listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS)
            SearchFilter.SHORTS -> listOf(YoutubeSearchQueryHandlerFactory.VIDEOS)
        }
        val effectiveQuery = if (filter == SearchFilter.SHORTS && !query.contains("#shorts", true)) {
            "$query #shorts"
        } else query
        val handler = ytService.searchQHFactory.fromQuery(effectiveQuery, contentFilters, "")
        val info = SearchInfo.getInfo(ytService, handler)
        mapSearchItems(
            items = info.relatedItems,
            nextPage = info.nextPage,
            handler = handler,
            onlyShorts = filter == SearchFilter.SHORTS,
            vodOnly = vodOnly,
        )
    }

    suspend fun searchNextPage(
        handler: SearchQueryHandler,
        nextPage: Page,
        filter: SearchFilter,
        vodOnly: Boolean = false,
    ): Result<SearchPageResult> = safeExtract {
        val more = SearchInfo.getMoreItems(ytService, handler, nextPage)
        mapSearchItems(
            items = more.items,
            nextPage = more.nextPage,
            handler = handler,
            onlyShorts = filter == SearchFilter.SHORTS,
            vodOnly = vodOnly,
        )
    }

    suspend fun fetchStreamBundle(videoUrl: String): Result<ResolvedStreamBundle> = safeExtract {
        val info = try {
            StreamInfo.getInfo(ytService, videoUrl)
        } catch (e: AgeRestrictedContentException) {
            throw PlayabilityException("Age-restricted video — requires YouTube sign-in")
        } catch (e: PaidContentException) {
            throw PlayabilityException("Members-only or paid video — not playable without account")
        } catch (e: PrivateContentException) {
            throw PlayabilityException("Private video — unavailable")
        } catch (e: GeographicRestrictionException) {
            throw PlayabilityException("Region-blocked video — unavailable in your country")
        } catch (e: YoutubeMusicPremiumContentException) {
            throw PlayabilityException("YouTube Music Premium content — not playable")
        } catch (e: ContentNotAvailableException) {
            val msg = e.message.orEmpty()
            val friendly = when {
                msg.contains("premiere", true) || msg.contains("upcoming", true) || msg.contains("live event will begin", true) ->
                    "Upcoming premiere — not available yet"
                msg.contains("member", true) -> "Members-only video — not available"
                msg.contains("age", true) -> "Age-restricted video — cannot play without login"
                else -> msg.ifBlank { "Video unavailable on YouTube" }
            }
            throw PlayabilityException(friendly)
        }

        // Reject upcoming premieres & unsupported DRM / live-only streams with specific messages
        val uploadLower = info.textualUploadDate.orEmpty().lowercase(Locale.US)
        if (info.streamType == StreamType.NONE) {
            throw PlayabilityException("Stream is not currently playable")
        }
        if (info.duration <= 0L && info.streamType != StreamType.LIVE_STREAM && info.streamType != StreamType.AUDIO_LIVE_STREAM) {
            if (uploadLower.contains("premiere") || uploadLower.contains("scheduled") || uploadLower.contains("upcoming")) {
                throw PlayabilityException("Upcoming premiere — not available yet")
            }
        }

        val videoId = info.id.ifBlank { FormatUtils.extractVideoId(videoUrl) }

        val videoOnly = info.videoOnlyStreams.orEmpty().mapNotNull { s ->
            val content = s.content?.takeIf { isValidHttpStreamUrl(it) } ?: return@mapNotNull null
            val fmtMime = s.format?.mimeType.orEmpty()
            // Skip manifest/segment formats that ProgressiveMediaSource cannot read
            if (fmtMime.contains("mpegurl", true) || fmtMime.contains("dash", true)) return@mapNotNull null
            val rawLabel = s.resolution?.takeIf { it.isNotBlank() } ?: "${s.height}p"
            StreamOption(
                label = rawLabel,
                height = s.height,
                fps = s.fps,
                codec = s.codec ?: s.format?.name ?: "",
                bitrateKbps = s.bitrate / 1000,
                url = content,
                mimeType = fmtMime.ifBlank { "video/mp4" },
                itag = s.itag,
                isVideoOnly = true,
                fileSizeBytes = s.itagItem?.contentLength ?: -1L,
                width = s.width,
            )
        }.sortedWith(compareByDescending<StreamOption> { it.effectiveTierHeight }.thenByDescending { it.fps }.thenByDescending { it.bitrateKbps })

        val progressive = info.videoStreams.orEmpty().mapNotNull { s ->
            val content = s.content?.takeIf { isValidHttpStreamUrl(it) } ?: return@mapNotNull null
            val fmtMime = s.format?.mimeType.orEmpty()
            if (fmtMime.contains("mpegurl", true) || fmtMime.contains("dash", true)) return@mapNotNull null
            val rawLabel = s.resolution?.takeIf { it.isNotBlank() } ?: "${s.height}p"
            StreamOption(
                label = rawLabel,
                height = s.height,
                fps = s.fps,
                codec = s.codec ?: s.format?.name ?: "",
                bitrateKbps = s.bitrate / 1000,
                url = content,
                mimeType = fmtMime.ifBlank { "video/mp4" },
                itag = s.itag,
                isVideoOnly = false,
                fileSizeBytes = s.itagItem?.contentLength ?: -1L,
                width = s.width,
            )
        }.sortedWith(compareByDescending<StreamOption> { it.effectiveTierHeight }.thenByDescending { it.fps }.thenByDescending { it.bitrateKbps })

        val audioTracks = info.audioStreams.orEmpty().mapNotNull { a ->
            val content = a.content?.takeIf { isValidHttpStreamUrl(it) } ?: return@mapNotNull null
            val loc = a.audioLocale
            val localeTag = loc?.toLanguageTag().orEmpty()
            val rawTrackName = a.audioTrackName?.trim().orEmpty()
            val rawTrackId = a.audioTrackId?.trim().orEmpty()
            val trackKind = com.example.domain.AudioTrackSelector.mapTrackKind(
                rawType = a.audioTrackType,
                trackName = rawTrackName,
                trackId = rawTrackId,
            )
            val displayName = rawTrackName.ifBlank {
                loc?.getDisplayLanguage(Locale.getDefault())?.takeIf { it.isNotBlank() }
                    ?: if (trackKind == com.example.model.AudioTrackKind.ORIGINAL) "Original" else "Default"
            }
            val disc = com.example.domain.AudioTrackSelector.sanitizeCacheDiscriminator(
                trackId = rawTrackId,
                localeCode = localeTag,
                trackKind = trackKind,
            )
            AudioTrackOption(
                id = "${a.itag}_$disc",
                label = displayName,
                localeCode = localeTag,
                codec = a.codec ?: a.format?.name ?: "opus",
                bitrateKbps = a.averageBitrate.takeIf { it > 0 } ?: (a.bitrate / 1000),
                url = content,
                mimeType = a.format?.mimeType ?: "audio/webm",
                itag = a.itag,
                trackKind = trackKind,
                trackId = rawTrackId,
                trackName = rawTrackName,
            )
        }.sortedByDescending { it.bitrateKbps }

        if (videoOnly.isEmpty() && progressive.isEmpty() && audioTracks.isEmpty()) {
            val hls = info.hlsUrl?.takeIf { isValidHttpStreamUrl(it) }
            if (hls != null) {
                throw PlayabilityException("Live HLS stream is currently unsupported in adaptive mode")
            }
            throw PlayabilityException("No playable streams returned (video may be DRM-protected or upcoming)")
        }

        val subtitles = info.subtitles.orEmpty().mapNotNull { sub ->
            val rawContent = sub.content?.takeIf { isValidHttpStreamUrl(it) } ?: return@mapNotNull null
            val formatName = sub.format?.name.orEmpty().uppercase(Locale.US)
            val rawMime = sub.format?.mimeType.orEmpty().lowercase(Locale.US)
            val isTimedText = rawContent.contains("timedtext", ignoreCase = true)
            val normalizedUrl = if (isTimedText) {
                normalizeTimedTextToVtt(rawContent)
            } else {
                rawContent
            }
            val normalizedMime = when {
                isTimedText -> "text/vtt"
                formatName.contains("VTT") || rawMime.contains("vtt") -> "text/vtt"
                formatName.contains("TTML") || rawMime.contains("ttml") || rawMime.contains("xml") -> "application/ttml+xml"
                formatName.contains("SRT") || rawMime.contains("subrip") || rawMime.contains("srt") -> "application/x-subrip"
                else -> "text/vtt"
            }
            val label = sub.displayLanguageName ?: sub.languageTag ?: "Subtitles"
            SubtitleOption(
                id = "${sub.languageTag}_${sub.isAutoGenerated}_${label.trim().lowercase(Locale.US)}",
                label = label,
                languageCode = sub.languageTag ?: "en",
                url = normalizedUrl,
                mimeType = normalizedMime,
                isAutoGenerated = sub.isAutoGenerated,
            )
        }.distinctBy { it.id }

        val chapters = info.streamSegments.orEmpty().map { seg ->
            ChapterItem(
                title = seg.title.orEmpty(),
                startSeconds = seg.startTimeSeconds.toLong().coerceAtLeast(0L),
                previewThumbnailUrl = ArtworkUrlResolver.upgradeUrl(seg.previewUrl.orEmpty()),
            )
        }.sortedBy { it.startSeconds }

        val related = info.relatedItems.orEmpty()
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toVideoItemOrNull() }

        val parsedUploadDate = DateTimeFormatters.parseUploadDateDisplay(
            offsetDateTime = runCatching { info.uploadDate?.offsetDateTime() }.getOrNull(),
            textualUploadDate = info.textualUploadDate,
            referenceEpochMs = System.currentTimeMillis(),
            isApproximation = runCatching { info.uploadDate?.isApproximation }.getOrNull() == true,
        )
        val descType = when (info.description?.type) {
            Description.Type.HTML -> DescriptionParser.TYPE_HTML
            Description.Type.MARKDOWN -> DescriptionParser.TYPE_MARKDOWN
            else -> DescriptionParser.TYPE_PLAIN_TEXT
        }
        val thumb = ArtworkUrlResolver.pickHighest(info.thumbnails)
        val avatar = ArtworkUrlResolver.pickHighest(info.uploaderAvatars)
        val videoItem = VideoItem(
            id = videoId,
            url = info.url.ifBlank { videoUrl },
            title = info.name.orEmpty(),
            channelName = info.uploaderName.orEmpty(),
            channelId = extractChannelIdFromUrl(info.uploaderUrl.orEmpty()),
            channelUrl = info.uploaderUrl.orEmpty(),
            channelAvatarUrl = avatar,
            thumbnailUrl = thumb,
            durationSeconds = info.duration.coerceAtLeast(0L),
            viewCount = info.viewCount,
            uploadDateText = parsedUploadDate.shortDisplay,
            uploadDateDetailText = parsedUploadDate.detailDisplay,
            publishedAtMs = parsedUploadDate.epochMs,
            isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM,
        )

        ResolvedStreamBundle(
            video = videoItem,
            description = info.description?.content.orEmpty(),
            descriptionType = descType,
            likeCount = info.likeCount,
            viewCount = info.viewCount,
            subscriberCount = info.uploaderSubscriberCount,
            uploadDateText = parsedUploadDate.shortDisplay,
            uploadDateDetailText = parsedUploadDate.detailDisplay,
            hlsUrl = info.hlsUrl?.takeIf { isValidHttpStreamUrl(it) },
            videoOptions = videoOnly,
            progressiveOptions = progressive,
            audioTracks = audioTracks,
            subtitles = subtitles,
            chapters = chapters,
            relatedVideos = related,
        )
    }

    suspend fun fetchChannel(channelUrl: String): Result<ChannelDetailResult> = safeExtract {
        val info = ChannelInfo.getInfo(ytService, channelUrl)
        val channel = ChannelItem(
            id = info.id.ifBlank { extractChannelIdFromUrl(channelUrl) },
            url = info.url.ifBlank { channelUrl },
            name = info.name.orEmpty(),
            avatarUrl = ArtworkUrlResolver.pickHighest(info.avatars),
            bannerUrl = ArtworkUrlResolver.pickBestBanner(info.banners),
            description = info.description.orEmpty(),
            subscriberCount = info.subscriberCount,
            isVerified = info.isVerified,
        )

        val tabMap = linkedMapOf<ChannelTabKind, ListLinkHandler>()
        info.tabs.orEmpty().forEach { tab ->
            val filters = tab.contentFilters.orEmpty()
            when {
                filters.contains(ChannelTabs.VIDEOS) -> tabMap[ChannelTabKind.VIDEOS] = tab
                filters.contains(ChannelTabs.PLAYLISTS) -> tabMap[ChannelTabKind.PLAYLISTS] = tab
                filters.contains(ChannelTabs.LIVESTREAMS) -> tabMap[ChannelTabKind.LIVE] = tab
                filters.contains(ChannelTabs.SHORTS) -> tabMap[ChannelTabKind.SHORTS] = tab
            }
        }

        val videosTab = tabMap[ChannelTabKind.VIDEOS] ?: info.tabs.firstOrNull()
        var videos = emptyList<VideoItem>()
        var nextPage: Page? = null
        if (videosTab != null) {
            val tabInfo = ChannelTabInfo.getInfo(ytService, videosTab)
            videos = tabInfo.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .mapNotNull { it.toVideoItemOrNull(channel.id, channel.url, channel.avatarUrl) }
            nextPage = tabInfo.nextPage
        }
        ChannelDetailResult(
            channel = channel,
            availableTabs = tabMap,
            videos = videos,
            nextPage = nextPage,
        )
    }

    suspend fun fetchChannelTab(
        channel: ChannelItem,
        handler: ListLinkHandler,
    ): Result<ChannelTabPageResult> = safeExtract {
        val tabInfo = ChannelTabInfo.getInfo(ytService, handler)
        mapChannelTabItems(channel, tabInfo.relatedItems, tabInfo.nextPage, handler)
    }

    suspend fun fetchMoreChannelTab(
        channel: ChannelItem,
        handler: ListLinkHandler,
        nextPage: Page,
    ): Result<ChannelTabPageResult> = safeExtract {
        val more = ChannelTabInfo.getMoreItems(ytService, handler, nextPage)
        mapChannelTabItems(channel, more.items, more.nextPage, handler)
    }

    private fun mapChannelTabItems(
        channel: ChannelItem,
        items: List<InfoItem>,
        nextPage: Page?,
        handler: ListLinkHandler,
    ): ChannelTabPageResult {
        val videos = mutableListOf<VideoItem>()
        val playlists = mutableListOf<PlaylistItem>()
        for (item in items) {
            when (item) {
                is StreamInfoItem -> {
                    item.toVideoItemOrNull(channel.id, channel.url, channel.avatarUrl)?.let { videos.add(it) }
                }
                is PlaylistInfoItem -> {
                    val plId = item.url.substringAfter("list=").substringBefore("&")
                        .ifBlank { item.url.hashCode().toUInt().toString(16) }
                    playlists.add(
                        PlaylistItem(
                            id = plId,
                            url = item.url.orEmpty(),
                            name = item.name.orEmpty(),
                            uploaderName = item.uploaderName.orEmpty().ifBlank { channel.name },
                            thumbnailUrl = ArtworkUrlResolver.pickHighest(item.thumbnails),
                            videoCount = item.streamCount.toInt().coerceAtLeast(0),
                            isLocal = false,
                        ),
                    )
                }
            }
        }
        return ChannelTabPageResult(
            videos = videos,
            playlists = playlists,
            nextPage = nextPage,
            handler = handler,
        )
    }

    suspend fun fetchChannelLatestUploads(channelUrl: String): Result<Pair<ChannelItem, List<VideoItem>>> =
        fetchChannel(channelUrl).map { it.channel to it.videos.take(15) }

    suspend fun fetchPlaylist(playlistUrl: String): Result<PlaylistDetailResult> = safeExtract {
        val info = PlaylistInfo.getInfo(ytService, playlistUrl)
        val videos = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toVideoItemOrNull() }
        val cover = ArtworkUrlResolver.pickHighest(info.thumbnails)
            .ifBlank { videos.firstOrNull()?.thumbnailUrl.orEmpty() }
        val playlist = PlaylistItem(
            id = info.id.ifBlank { playlistUrl.hashCode().toUInt().toString(16) },
            url = info.url.ifBlank { playlistUrl },
            name = info.name.orEmpty(),
            uploaderName = info.uploaderName.orEmpty(),
            thumbnailUrl = cover,
            videoCount = if (info.streamCount > 0) info.streamCount.toInt() else videos.size,
            isLocal = false,
        )
        PlaylistDetailResult(playlist = playlist, videos = videos, nextPage = info.nextPage)
    }

    suspend fun fetchMorePlaylistItems(
        playlistUrl: String,
        nextPage: Page,
    ): Result<Pair<List<VideoItem>, Page?>> = safeExtract {
        val more = PlaylistInfo.getMoreItems(ytService, playlistUrl, nextPage)
        val videos = more.items
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toVideoItemOrNull() }
        videos to more.nextPage
    }

    suspend fun fetchComments(videoUrl: String): Result<CommentsPageResult> = safeExtract {
        val info = CommentsInfo.getInfo(ytService, videoUrl)
        val items = info.relatedItems.orEmpty().map { it.toCommentItem() }
        CommentsPageResult(
            comments = items,
            totalCount = info.commentsCount,
            nextPage = info.nextPage,
            commentsUrl = info.url.ifBlank { videoUrl },
        )
    }

    suspend fun fetchMoreComments(commentsUrl: String, nextPage: Page): Result<CommentsPageResult> = safeExtract {
        val page = CommentsInfo.getMoreItems(ytService, commentsUrl, nextPage)
        val items = page.items.orEmpty().map { it.toCommentItem() }
        CommentsPageResult(
            comments = items,
            totalCount = -1,
            nextPage = page.nextPage,
            commentsUrl = commentsUrl,
        )
    }

    private fun mapSearchItems(
        items: List<InfoItem>,
        nextPage: Page?,
        handler: SearchQueryHandler?,
        onlyShorts: Boolean,
        vodOnly: Boolean = false,
    ): SearchPageResult {
        val videos = mutableListOf<VideoItem>()
        val channels = mutableListOf<ChannelItem>()
        val playlists = mutableListOf<PlaylistItem>()
        for (item in items) {
            when (item) {
                is StreamInfoItem -> {
                    if (vodOnly && !item.isStandardVod()) continue
                    item.toVideoItemOrNull()?.let { v ->
                        if (!onlyShorts || v.isShort || VideoContentFilter.isShortEntry(v.url, v.title, v.durationSeconds, v.isShort)) {
                            videos.add(v)
                        }
                    }
                }
                is ChannelInfoItem -> {
                    val chId = extractChannelIdFromUrl(item.url.orEmpty())
                    channels.add(
                        ChannelItem(
                            id = chId,
                            url = item.url.orEmpty(),
                            name = item.name.orEmpty(),
                            avatarUrl = ArtworkUrlResolver.pickHighest(item.thumbnails),
                            description = item.description.orEmpty(),
                            subscriberCount = item.subscriberCount,
                            isVerified = item.isVerified,
                        ),
                    )
                }
                is PlaylistInfoItem -> {
                    playlists.add(
                        PlaylistItem(
                            id = item.url.substringAfter("list=").substringBefore("&")
                                .ifBlank { item.url.hashCode().toUInt().toString(16) },
                            url = item.url.orEmpty(),
                            name = item.name.orEmpty(),
                            uploaderName = item.uploaderName.orEmpty(),
                            thumbnailUrl = ArtworkUrlResolver.pickHighest(item.thumbnails),
                            videoCount = item.streamCount.toInt().coerceAtLeast(0),
                            isLocal = false,
                        ),
                    )
                }
            }
        }
        return SearchPageResult(
            videos = videos,
            channels = channels,
            playlists = playlists,
            nextPage = nextPage,
            queryHandler = handler,
        )
    }

    private fun StreamInfoItem.isStandardVod(): Boolean {
        if (streamType != StreamType.VIDEO_STREAM) return false
        val itemUrl = url.orEmpty()
        if (itemUrl.contains("/live/", ignoreCase = true)) return false
        val lowerDate = textualUploadDate.orEmpty().lowercase(Locale.ENGLISH)
        if (lowerDate.contains("streaming now") ||
            lowerDate.contains("watching") ||
            lowerDate.contains("premieres") ||
            lowerDate.contains("scheduled") ||
            lowerDate.contains("upcoming")
        ) {
            return false
        }
        return duration > 0L
    }

    private fun StreamInfoItem.toVideoItemOrNull(
        fallbackChannelId: String = "",
        fallbackChannelUrl: String = "",
        fallbackAvatarUrl: String = "",
    ): VideoItem? {
        val itemUrl = url ?: return null
        val vid = FormatUtils.extractVideoId(itemUrl)
        val thumb = ArtworkUrlResolver.pickHighest(thumbnails)
        val avatar = ArtworkUrlResolver.pickHighest(uploaderAvatars).ifBlank { fallbackAvatarUrl }
        val chUrl = uploaderUrl?.takeIf { it.isNotBlank() } ?: fallbackChannelUrl
        val chId = extractChannelIdFromUrl(chUrl).ifBlank { fallbackChannelId }
        val flaggedShort = runCatching { isShortFormContent }.getOrDefault(false)
        val extractedAtMs = System.currentTimeMillis()
        val isApprox = runCatching { uploadDate?.isApproximation }.getOrNull() == true
        val rawOdt = runCatching { uploadDate?.offsetDateTime() }.getOrNull()
        val parsedUpload = DateTimeFormatters.parseUploadDateDisplay(
            offsetDateTime = rawOdt,
            textualUploadDate = textualUploadDate,
            referenceEpochMs = extractedAtMs,
            isApproximation = isApprox,
        )
        val isLiveItem = streamType == StreamType.LIVE_STREAM ||
            streamType == StreamType.AUDIO_LIVE_STREAM ||
            streamType == StreamType.POST_LIVE_STREAM ||
            streamType == StreamType.POST_LIVE_AUDIO_STREAM ||
            itemUrl.contains("/live/", ignoreCase = true)
        return VideoItem(
            id = vid,
            url = itemUrl,
            title = name.orEmpty(),
            channelName = uploaderName.orEmpty(),
            channelId = chId,
            channelUrl = chUrl,
            channelAvatarUrl = avatar,
            thumbnailUrl = thumb,
            durationSeconds = duration.coerceAtLeast(0L),
            viewCount = viewCount,
            uploadDateText = parsedUpload.shortDisplay,
            uploadDateDetailText = parsedUpload.detailDisplay,
            isLive = isLiveItem,
            isShort = VideoContentFilter.isShortEntry(itemUrl, name.orEmpty(), duration.coerceAtLeast(0L), flaggedShort),
            publishedAtMs = parsedUpload.epochMs,
            fetchedAtMs = extractedAtMs,
        )
    }

    private fun CommentsInfoItem.toCommentItem(): CommentItem {
        val parsedDate = DateTimeFormatters.parseUploadDateDisplay(
            offsetDateTime = runCatching { uploadDate?.offsetDateTime() }.getOrNull(),
            textualUploadDate = textualUploadDate,
        )
        return CommentItem(
            id = commentId.orEmpty().ifBlank { "${uploaderName}_${System.nanoTime()}" },
            author = uploaderName.orEmpty(),
            authorAvatarUrl = ArtworkUrlResolver.pickHighest(uploaderAvatars),
            text = commentText?.content.orEmpty(),
            publishedTime = parsedDate.shortDisplay,
            likeCount = likeCount.coerceAtLeast(0),
            isPinned = isPinned,
            isUploader = isChannelOwner,
            replyCount = replyCount.coerceAtLeast(0),
        )
    }

    companion object {
        private val TIMEDTEXT_FMT_REGEX = Regex("([?&])fmt=[^&]*", RegexOption.IGNORE_CASE)
        private val CHANNEL_UC_REGEX = Regex("/channel/(UC[A-Za-z0-9_-]{18,26})")
        private val CHANNEL_HANDLE_REGEX = Regex("/(@[A-Za-z0-9._-]+)")

        fun isValidHttpStreamUrl(url: String): Boolean {
            return url.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://"))
        }

        fun normalizeTimedTextToVtt(url: String): String {
            return runCatching {
                when {
                    TIMEDTEXT_FMT_REGEX.containsMatchIn(url) -> url.replace(TIMEDTEXT_FMT_REGEX, "$1fmt=vtt")
                    url.contains("?") -> "$url&fmt=vtt"
                    else -> "$url?fmt=vtt"
                }
            }.getOrDefault(url)
        }

        fun extractChannelIdFromUrl(url: String): String {
            if (url.isBlank()) return ""
            val ucMatch = CHANNEL_UC_REGEX.find(url)
            if (ucMatch != null) return ucMatch.groupValues[1]
            val handleMatch = CHANNEL_HANDLE_REGEX.find(url)
            if (handleMatch != null) return handleMatch.groupValues[1]
            return url.substringAfterLast("/").substringBefore("?")
        }
    }
}
