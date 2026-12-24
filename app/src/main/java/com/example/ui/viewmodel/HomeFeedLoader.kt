package com.example.ui.viewmodel

import com.example.config.AppConfig
import com.example.data.network.YouTubeExtractorService
import com.example.data.repository.LumenRepository
import com.example.domain.RecommendationEngine
import com.example.domain.VideoContentFilter
import com.example.model.HomeFilterChip
import com.example.model.SearchFilter
import com.example.model.VideoItem
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler

data class HomeAlgorithmResult(
    val videos: List<VideoItem>,
    val chips: List<HomeFilterChip>,
    val nextPage: Page? = null,
    val queryHandler: SearchQueryHandler? = null,
    val isExhausted: Boolean = false,
)

/**
 * Builds the YouTube-style local algorithmic Home feed completely on-device:
 * - Serves the 10 ordered category chips ("For You" default, "Trending", Music, Gaming, News,
 *   Tech, Education, Movies, Sports, Podcasts)
 * - Strictly excludes live, post-live, upcoming premiere, and duration<=0 streams across ALL chips
 * - Uses NewPipeExtractor v0.27.1 category kiosks where available, falling back cleanly to
 *   video-filtered SearchExtractor queries with continuation pagination tokens
 * - Auto-fetches up to 2 follow-up pages if filtering leaves fewer than 5 items
 */
class HomeFeedLoader(
    private val repo: LumenRepository,
    private val extractor: YouTubeExtractorService,
) {
    private val categoryKioskCandidates: Map<String, List<String>> = mapOf(
        "music" to listOf("trending_music"),
        "gaming" to listOf("trending_gaming"),
        "movies" to listOf("trending_movies_and_shows"),
        "podcasts" to listOf("trending_podcasts_episodes"),
    )

    suspend fun loadFeed(
        countryCode: String,
        rawActiveChip: HomeFilterChip,
        hideShorts: Boolean,
    ): Result<HomeAlgorithmResult> {
        val activeChip = RecommendationEngine.migrateHomeChip(rawActiveChip)
        val chips = RecommendationEngine.defaultHomeChips()
        val affinities = repo.getTopAffinityScores()
        val subs = repo.getAllSubscriptions()
        val subIds = subs.map { it.channelId }.toSet()
        val liked = repo.likedVideos.first()
        val likedChannelIds = liked.map { it.channelId }.toSet()
        val history = repo.watchHistory.first()
        val searchHistory = repo.searchHistory.first()
        val disliked = repo.getDislikedIds()
        val keywords = RecommendationEngine.inferTopicKeywords(history, liked, searchHistory, maxCount = 4)

        var nextPage: Page? = null
        var queryHandler: SearchQueryHandler? = null
        var isExhausted = false

        val rawCandidates: List<VideoItem> = when (activeChip.kind) {
            HomeFilterChip.Kind.TRENDING -> {
                extractor.fetchTrending(countryCode, includeLive = false)
                    .getOrElse { return Result.failure(it) }
            }
            HomeFilterChip.Kind.CATEGORY -> {
                val kioskIds = categoryKioskCandidates[activeChip.id].orEmpty()
                val fromKiosk = if (kioskIds.isNotEmpty()) {
                    extractor.fetchCategoryKioskVideos(countryCode, kioskIds).getOrNull()
                } else {
                    null
                }
                if (!fromKiosk.isNullOrEmpty()) {
                    fromKiosk
                } else {
                    val query = activeChip.keyword.ifBlank { activeChip.label }
                    val firstPage = extractor.search(query, SearchFilter.VIDEOS, vodOnly = true)
                        .getOrElse { return Result.failure(it) }
                    nextPage = firstPage.nextPage
                    queryHandler = firstPage.queryHandler
                    isExhausted = firstPage.nextPage == null || firstPage.queryHandler == null
                    firstPage.videos
                }
            }
            HomeFilterChip.Kind.ALL,
            HomeFilterChip.Kind.FOR_YOU,
            HomeFilterChip.Kind.SUBSCRIPTIONS,
            HomeFilterChip.Kind.RECENTLY_UPLOADED,
            HomeFilterChip.Kind.KEYWORD,
            HomeFilterChip.Kind.LIVE, -> {
                val blended = mutableListOf<VideoItem>()
                coroutineScope {
                    val trendingJob = async {
                        extractor.fetchTrending(countryCode, includeLive = false).getOrDefault(emptyList())
                    }
                    val seedUrls = (liked.take(2) + history.take(2)).distinctBy { it.id }
                        .take(AppConfig.HOME_ALGO_RELATED_SEEDS)
                        .map { it.url }
                    val relatedJobs = seedUrls.map { url ->
                        async { extractor.fetchRelatedVideos(url).getOrDefault(emptyList()).take(10) }
                    }
                    val keywordJob = keywords.firstOrNull()?.let { kw ->
                        async {
                            extractor.search(kw, SearchFilter.VIDEOS, vodOnly = true)
                                .getOrNull()?.videos.orEmpty().take(12)
                        }
                    }
                    val cachedSubVideos = repo.subscriptionFeed.first()
                        .sortedByDescending { affinities[it.channelId] ?: 0f }
                        .take(14)
                        .map {
                            VideoItem(
                                id = it.videoId,
                                url = it.url,
                                title = it.title,
                                channelName = it.channelName,
                                channelId = it.channelId,
                                channelUrl = it.channelUrl,
                                channelAvatarUrl = it.channelAvatarUrl,
                                thumbnailUrl = it.thumbnailUrl,
                                durationSeconds = it.durationSeconds,
                                viewCount = it.viewCount,
                                uploadDateText = it.uploadDateText,
                                isShort = it.isShort,
                                publishedAtMs = it.publishedSortKey,
                                fetchedAtMs = it.fetchedAt,
                            )
                        }
                    blended.addAll(relatedJobs.awaitAll().flatten())
                    keywordJob?.await()?.let { blended.addAll(it) }
                    blended.addAll(cachedSubVideos)
                    blended.addAll(trendingJob.await())
                }
                blended
            }
        }

        val cleaned = VideoContentFilter.filterVideos(
            items = rawCandidates,
            hideShorts = hideShorts,
            dislikedIds = disliked,
            excludeLive = true,
        ).toMutableList()
        val seenIds = cleaned.map { it.id }.toHashSet()

        // Stall-free pagination: if filtering shrank the page below threshold, fetch up to 2 extra pages
        var extraFetches = 0
        while (cleaned.size < AppConfig.HOME_SPARSE_PAGE_MIN_ITEMS &&
            extraFetches < AppConfig.HOME_SPARSE_PAGE_MAX_EXTRA_FETCHES &&
            nextPage != null &&
            queryHandler != null
        ) {
            extraFetches++
            val more = extractor.searchNextPage(queryHandler!!, nextPage!!, SearchFilter.VIDEOS, vodOnly = true)
                .getOrNull() ?: break
            nextPage = more.nextPage
            if (nextPage == null) isExhausted = true
            val filteredMore = VideoContentFilter.filterVideos(
                items = more.videos,
                hideShorts = hideShorts,
                dislikedIds = disliked,
                excludeLive = true,
            )
            filteredMore.forEach { v ->
                if (seenIds.add(v.id)) cleaned.add(v)
            }
        }

        if (cleaned.isEmpty()) {
            return Result.failure(IllegalStateException("Unable to load non-live videos right now"))
        }

        val ranked = when (activeChip.kind) {
            HomeFilterChip.Kind.TRENDING -> cleaned
            HomeFilterChip.Kind.CATEGORY -> cleaned
            else -> RecommendationEngine.rankFeed(
                candidates = cleaned,
                channelAffinities = affinities,
                subscribedChannelIds = subIds,
                likedChannelIds = likedChannelIds,
            )
        }
        return Result.success(
            HomeAlgorithmResult(
                videos = ranked,
                chips = chips,
                nextPage = nextPage,
                queryHandler = queryHandler,
                isExhausted = isExhausted,
            ),
        )
    }

    suspend fun loadMoreForChip(
        chip: HomeFilterChip,
        existingIds: Set<String>,
        currentPage: Page?,
        currentHandler: SearchQueryHandler?,
        fallbackPageIndex: Int,
        hideShorts: Boolean,
    ): Result<HomeAlgorithmResult> {
        val disliked = repo.getDislikedIds()
        var nextPage = currentPage
        var handler = currentHandler
        val seen = existingIds.toHashSet()
        val added = mutableListOf<VideoItem>()

        if (nextPage != null && handler != null) {
            var attempts = 0
            while (added.size < AppConfig.HOME_SPARSE_PAGE_MIN_ITEMS &&
                attempts <= AppConfig.HOME_SPARSE_PAGE_MAX_EXTRA_FETCHES &&
                nextPage != null &&
                handler != null
            ) {
                attempts++
                val page = extractor.searchNextPage(handler, nextPage, SearchFilter.VIDEOS, vodOnly = true)
                    .getOrElse { return Result.failure(it) }
                nextPage = page.nextPage
                val filtered = VideoContentFilter.filterVideos(
                    items = page.videos,
                    hideShorts = hideShorts,
                    dislikedIds = disliked,
                    excludeLive = true,
                )
                filtered.forEach { v ->
                    if (seen.add(v.id)) added.add(v)
                }
            }
            return Result.success(
                HomeAlgorithmResult(
                    videos = added,
                    chips = RecommendationEngine.defaultHomeChips(),
                    nextPage = nextPage,
                    queryHandler = handler,
                    isExhausted = nextPage == null,
                ),
            )
        }

        val fallbackQuery = when (chip.kind) {
            HomeFilterChip.Kind.CATEGORY -> "${chip.keyword.ifBlank { chip.label }} ${listOf("latest", "popular", "explained")[fallbackPageIndex % 3]}"
            HomeFilterChip.Kind.TRENDING -> listOf("popular documentary explained", "trending science tech", "popular music cinema")[fallbackPageIndex % 3]
            else -> listOf("science engineering documentary", "technology music design explained", "history cinema storytelling")[fallbackPageIndex % 3]
        }
        val first = extractor.search(fallbackQuery, SearchFilter.VIDEOS, vodOnly = true)
            .getOrElse { return Result.failure(it) }
        nextPage = first.nextPage
        handler = first.queryHandler
        val firstFiltered = VideoContentFilter.filterVideos(
            items = first.videos,
            hideShorts = hideShorts,
            dislikedIds = disliked,
            excludeLive = true,
        )
        firstFiltered.forEach { v -> if (seen.add(v.id)) added.add(v) }

        var extraFetches = 0
        while (added.size < AppConfig.HOME_SPARSE_PAGE_MIN_ITEMS &&
            extraFetches < AppConfig.HOME_SPARSE_PAGE_MAX_EXTRA_FETCHES &&
            nextPage != null &&
            handler != null
        ) {
            extraFetches++
            val more = extractor.searchNextPage(handler, nextPage, SearchFilter.VIDEOS, vodOnly = true)
                .getOrNull() ?: break
            nextPage = more.nextPage
            val filtered = VideoContentFilter.filterVideos(
                items = more.videos,
                hideShorts = hideShorts,
                dislikedIds = disliked,
                excludeLive = true,
            )
            filtered.forEach { v -> if (seen.add(v.id)) added.add(v) }
        }

        return Result.success(
            HomeAlgorithmResult(
                videos = added,
                chips = RecommendationEngine.defaultHomeChips(),
                nextPage = nextPage,
                queryHandler = handler,
                isExhausted = nextPage == null && chip.kind == HomeFilterChip.Kind.CATEGORY,
            ),
        )
    }
}
