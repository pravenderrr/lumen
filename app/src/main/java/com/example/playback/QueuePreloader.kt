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
    private val ttlMs: Long = DEFAULT_BUNDLE_TTL_MS,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private data class CachedBundle(
        val bundle: ResolvedStreamBundle,
        val cachedAtMs: Long,
    )

    private val bundles = ConcurrentHashMap<String, CachedBundle>()
    private val insertionOrder = ArrayDeque<String>()
    private val orderLock = Any()
    private var preloadJob: Job? = null

    private fun isFresh(entry: CachedBundle): Boolean {
        val ageMs = clockMs() - entry.cachedAtMs
        return ageMs in 0L until ttlMs
    }

    /** Returns a fresh preloaded bundle without removing it, or removes and returns null if expired. */
    fun peek(videoId: String): ResolvedStreamBundle? {
        val entry = bundles[videoId] ?: return null
        if (!isFresh(entry)) {
            invalidate(videoId)
            return null
        }
        return entry.bundle
    }

    /** Removes and returns a fresh preloaded bundle, or returns null if missing/expired. */
    fun consume(videoId: String): ResolvedStreamBundle? {
        val entry = synchronized(orderLock) {
            insertionOrder.remove(videoId)
            bundles.remove(videoId)
        } ?: return null
        return if (isFresh(entry)) entry.bundle else null
    }

    /** Explicitly drops a cached bundle (e.g., on HTTP 403/410/416 or forced fresh extract). */
    fun invalidate(videoId: String) {
        synchronized(orderLock) {
            insertionOrder.remove(videoId)
            bundles.remove(videoId)
        }
    }

    fun cancelAll() {
        preloadJob?.cancel()
        preloadJob = null
    }

    fun clear() {
        cancelAll()
        synchronized(orderLock) {
            insertionOrder.clear()
            bundles.clear()
        }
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
                if (peek(video.id) != null) continue
                extractor.fetchStreamBundle(video.url).onSuccess { bundle ->
                    storeBundle(video.id, bundle)
                }
            }
        }
    }

    internal fun storeBundle(videoId: String, bundle: ResolvedStreamBundle) {
        synchronized(orderLock) {
            bundles[videoId] = CachedBundle(bundle = bundle, cachedAtMs = clockMs())
            insertionOrder.remove(videoId)
            insertionOrder.addLast(videoId)
            while (insertionOrder.size > maxCachedBundles) {
                val oldest = insertionOrder.removeFirst()
                bundles.remove(oldest)
            }
        }
    }

    companion object {
        const val DEFAULT_BUNDLE_TTL_MS: Long = 10 * 60_000L
    }
}
