package com.example.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.example.config.AppConfig
import java.io.File

/**
 * Single process-wide SimpleCache instance (400 MB LRU) to guarantee Media3 never throws
 * IllegalStateException from multiple SimpleCache instances targeting the same directory.
 */
@OptIn(UnstableApi::class)
object StreamCacheProvider {
    @Volatile
    private var instance: SimpleCache? = null

    private val lock = Any()

    fun get(context: Context): SimpleCache {
        return instance ?: synchronized(lock) {
            instance ?: run {
                val appContext = context.applicationContext
                val cacheDir = File(appContext.cacheDir, "lumen_stream_cache")
                if (!cacheDir.exists()) cacheDir.mkdirs()
                SimpleCache(
                    cacheDir,
                    LeastRecentlyUsedCacheEvictor(AppConfig.STREAMING_CACHE_MAX_BYTES),
                    StandaloneDatabaseProvider(appContext),
                ).also { instance = it }
            }
        }
    }

    /**
     * Evicts all cached byte spans for a given customCacheKey or videoId prefix (e.g. "${videoId}_v_").
     */
    fun evictForVideo(context: Context, videoId: String) {
        if (videoId.isBlank()) return
        synchronized(lock) {
            val cache = instance ?: return
            runCatching {
                val vPrefix = "${videoId}_v_"
                val aPrefix = "${videoId}_a_"
                val matchingKeys = cache.keys.filter { key ->
                    key.startsWith(vPrefix) || key.startsWith(aPrefix) || key == videoId
                }
                matchingKeys.forEach { key ->
                    runCatching { cache.removeResource(key) }
                }
            }
        }
    }

    fun evictKey(cacheKey: String) {
        if (cacheKey.isBlank()) return
        synchronized(lock) {
            val cache = instance ?: return
            runCatching { cache.removeResource(cacheKey) }
        }
    }

    fun releaseIfIdle() {
        synchronized(lock) {
            runCatching { instance?.release() }
            instance = null
        }
    }
}
