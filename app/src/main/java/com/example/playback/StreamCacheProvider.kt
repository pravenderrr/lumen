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

    const val STREAM_CACHE_DIR_NAME = "lumen_stream_cache"

    fun get(context: Context): SimpleCache {
        return instance ?: synchronized(lock) {
            instance ?: run {
                val appContext = context.applicationContext
                val cacheDir = File(appContext.cacheDir, STREAM_CACHE_DIR_NAME)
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
     * Returns current disk bytes consumed by the streaming cache without initializing a new SimpleCache.
     */
    fun getCacheSpaceBytes(context: Context): Long {
        synchronized(lock) {
            instance?.let { cache ->
                return runCatching { cache.cacheSpace.coerceAtLeast(0L) }.getOrDefault(0L)
            }
        }
        val cacheDir = File(context.applicationContext.cacheDir, STREAM_CACHE_DIR_NAME)
        return directorySizeBytes(cacheDir)
    }

    /**
     * Clears all cached streaming byte spans safely without affecting downloads or user data.
     */
    fun clearAll(context: Context) {
        synchronized(lock) {
            val cache = instance
            if (cache != null) {
                runCatching {
                    val allKeys = cache.keys.toList()
                    allKeys.forEach { key ->
                        runCatching { cache.removeResource(key) }
                    }
                }
                return
            }
            val cacheDir = File(context.applicationContext.cacheDir, STREAM_CACHE_DIR_NAME)
            runCatching {
                if (cacheDir.exists()) {
                    cacheDir.listFiles()?.forEach { child ->
                        runCatching { child.deleteRecursively() }
                    }
                }
            }
        }
    }

    private fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) {
                total += runCatching { file.length() }.getOrDefault(0L)
            }
        }
        return total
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
