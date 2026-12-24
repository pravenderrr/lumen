package com.example.playback

import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.example.config.AppConfig
import com.example.data.network.YouTubeExtractorService
import com.example.model.ResolvedStreamBundle
import com.example.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Preloads up to [AppConfig.UPCOMING_PRELOAD_COUNT] upcoming videos' stream metadata and thumbnails.
 * Automatically cancels stale preload jobs on rapid skips to avoid wasted bandwidth and memory.
 */
class QueuePreloader(
    private val context: Context,
    private val extractor: YouTubeExtractorService,
    private val maxCachedBundles: Int = 8,
) {
    private val bundles = ConcurrentHashMap<String, ResolvedStreamBundle>()
    private val insertionOrder = ArrayDeque<String>()
    private val orderLock = Any()
    private var preloadJob: Job? = null

    fun consume(videoId: String): ResolvedStreamBundle? {
        synchronized(orderLock) {
            insertionOrder.remove(videoId)
        }
        return bundles.remove(videoId)
    }

    fun cancelAll() {
        preloadJob?.cancel()
        preloadJob = null
    }

    fun clear() {
        cancelAll()
        synchronized(orderLock) {
            insertionOrder.clear()
        }
        bundles.clear()
    }

    fun preloadUpcoming(
        scope: CoroutineScope,
        upcomingVideos: List<VideoItem>,
    ) {
        preloadJob?.cancel()
        val targets = upcomingVideos
            .filter { it.id.isNotBlank() && !it.isOfflineAvailable }
            .take(AppConfig.UPCOMING_PRELOAD_COUNT)
        if (targets.isEmpty()) return

        // Warm Coil thumbnail cache immediately for zero-pop Up Next scrolling
        val imageLoader = runCatching { SingletonImageLoader.get(context) }.getOrNull()
        targets.forEach { video ->
            if (video.thumbnailUrl.isNotBlank() && imageLoader != null) {
                runCatching {
                    imageLoader.enqueue(
                        ImageRequest.Builder(context)
                            .data(video.thumbnailUrl)
                            .build(),
                    )
                }
            }
        }

        preloadJob = scope.launch(Dispatchers.IO) {
            for (video in targets) {
                if (bundles.containsKey(video.id)) continue
                extractor.fetchStreamBundle(video.url).onSuccess { bundle ->
                    storeBundle(video.id, bundle)
                }
            }
        }
    }

    private fun storeBundle(videoId: String, bundle: ResolvedStreamBundle) {
        synchronized(orderLock) {
            bundles[videoId] = bundle
            insertionOrder.remove(videoId)
            insertionOrder.addLast(videoId)
            while (insertionOrder.size > maxCachedBundles) {
                val oldest = insertionOrder.removeFirst()
                bundles.remove(oldest)
            }
        }
    }
}
