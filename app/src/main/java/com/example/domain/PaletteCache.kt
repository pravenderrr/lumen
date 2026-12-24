package com.example.domain

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import com.example.config.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bounded LRU ambient Palette cache (default max 40 entries).
 * Strictly downscales source bitmaps to <= 128x128 on Dispatchers.Default before Palette analysis.
 */
class PaletteCache(maxSize: Int = AppConfig.PALETTE_CACHE_MAX_SIZE) {
    private val cache = LruCache<String, Color>(maxSize)

    fun get(key: String): Color? = cache.get(key)

    fun put(key: String, color: Color) {
        if (key.isNotBlank()) cache.put(key, color)
    }

    fun clear() {
        cache.evictAll()
    }

    suspend fun extractAmbientColor(key: String, bitmap: Bitmap): Color {
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.Default) {
            runCatching {
                val maxDim = AppConfig.PALETTE_MAX_DIMENSION
                val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
                    val scale = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
                    val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
                    val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                } else {
                    bitmap
                }
                val palette = Palette.from(scaled)
                    .clearFilters()
                    .maximumColorCount(12)
                    .generate()
                if (scaled !== bitmap) {
                    scaled.recycle()
                }
                val argb = palette.getVibrantColor(
                    palette.getMutedColor(
                        palette.getDominantColor(0xFF2D1520.toInt()),
                    ),
                )
                Color(argb).also { cache.put(key, it) }
            }.getOrDefault(Color(0xFF2D1520))
        }
    }
}
