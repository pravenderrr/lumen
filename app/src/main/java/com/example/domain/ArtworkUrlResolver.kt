package com.example.domain

import com.example.config.AppConfig
import org.schabi.newpipe.extractor.Image

object ArtworkUrlResolver {

    fun pickHighest(images: List<Image>?): String {
        if (images.isNullOrEmpty()) return ""
        val best = images.maxByOrNull { (it.width.coerceAtLeast(1)).toLong() * (it.height.coerceAtLeast(1)).toLong() }
            ?: images.first()
        return upgradeUrl(best.url)
    }

    fun pickBestBanner(images: List<Image>?): String {
        if (images.isNullOrEmpty()) return ""
        val best = images.maxByOrNull { (it.width.coerceAtLeast(1)).toLong() * (it.height.coerceAtLeast(1)).toLong() }
            ?: images.first()
        return upgradeBannerUrl(best.url)
    }

    fun upgradeUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        if (rawUrl.contains("fcrop64=")) return upgradeBannerUrl(rawUrl)
        var url = rawUrl
        if (url.startsWith("//")) url = "https:$url"

        if (url.contains("googleusercontent.com") || url.contains("ggpht.com")) {
            val sizeW = Regex("=w\\d+-h\\d+[^/?#]*")
            val sizeS = Regex("=s\\d+[^/?#]*")
            url = when {
                sizeW.containsMatchIn(url) -> url.replace(
                    sizeW,
                    "=w${AppConfig.AVATAR_TARGET_SIZE}-h${AppConfig.AVATAR_TARGET_SIZE}-l90-rj",
                )
                sizeS.containsMatchIn(url) -> url.replace(
                    sizeS,
                    "=s${AppConfig.AVATAR_TARGET_SIZE}-c-k-c0x00ffffff-no-rj",
                )
                else -> url
            }
        }
        return url
    }

    /**
     * For YouTube banners containing fcrop64=, upgrade ONLY the width token (=wNNN -> =w1440)
     * so aspect framing params stay intact and never 404.
     */
    fun upgradeBannerUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        var url = if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
        if (url.contains("=w")) {
            url = url.replaceFirst(Regex("=w\\d+"), "=w${AppConfig.BANNER_TARGET_WIDTH}")
        }
        return url
    }

    /**
     * Builds an ordered fallback ladder for YouTube video thumbnails:
     * hq720.jpg -> sddefault.jpg -> hqdefault.jpg -> original
     */
    fun thumbnailFallbackLadder(videoId: String, originalUrl: String): List<String> {
        val cleanOriginal = upgradeUrl(originalUrl)
        if (!videoId.matches(Regex("^[A-Za-z0-9_-]{11}$"))) {
            return listOfNotNull(cleanOriginal.takeIf { it.isNotBlank() })
        }
        val candidates = listOf(
            "https://i.ytimg.com/vi/$videoId/hq720.jpg",
            "https://i.ytimg.com/vi/$videoId/sddefault.jpg",
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            cleanOriginal,
        )
        return candidates.filter { it.isNotBlank() }.distinct()
    }
}
