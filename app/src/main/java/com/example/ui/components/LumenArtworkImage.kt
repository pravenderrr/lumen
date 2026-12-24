package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.example.domain.ArtworkUrlResolver
import java.io.File

/**
 * Smart Coil 3 image loader:
 * 1. Prefers local offline thumbnail file when present.
 * 2. Automatically steps through hq720.jpg -> sddefault.jpg -> hqdefault.jpg -> original on error.
 */
@Composable
fun LumenArtworkImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    videoId: String = "",
    localPath: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    crossfade: Boolean = true,
) {
    val context = LocalContext.current
    val candidates = remember(url, videoId, localPath) {
        buildList {
            if (!localPath.isNullOrBlank() && File(localPath).exists()) {
                add(File(localPath))
            }
            if (videoId.isNotBlank()) {
                addAll(ArtworkUrlResolver.thumbnailFallbackLadder(videoId, url))
            } else if (url.isNotBlank()) {
                add(ArtworkUrlResolver.upgradeUrl(url))
            }
        }
    }

    var attemptIndex by remember(candidates) { mutableIntStateOf(0) }
    val activeModel = candidates.getOrNull(attemptIndex)

    if (activeModel == null) {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        return
    }

    val cacheKey = remember(activeModel) {
        when (activeModel) {
            is File -> "file:${activeModel.absolutePath}"
            is String -> activeModel
            else -> activeModel.toString()
        }
    }
    val request = remember(context, activeModel, cacheKey, crossfade) {
        ImageRequest.Builder(context)
            .data(activeModel)
            .memoryCacheKey(cacheKey)
            .crossfade(crossfade)
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        onError = {
            if (attemptIndex < candidates.lastIndex) {
                attemptIndex++
            }
        },
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}
