package com.example.data.network

import com.example.config.AppConfig
import com.example.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class SponsorBlockClient(baseClient: OkHttpClient) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(AppConfig.SPONSORBLOCK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(AppConfig.SPONSORBLOCK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(AppConfig.SPONSORBLOCK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    suspend fun fetchSegments(
        videoId: String,
        categories: Set<String>,
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || categories.isEmpty()) return@withContext emptyList()
        runCatching {
            val categoriesJson = JSONArray(categories.toList()).toString()
            val encodedCats = URLEncoder.encode(categoriesJson, "UTF-8")
            val encodedId = URLEncoder.encode(videoId, "UTF-8")
            val url = "${AppConfig.SPONSORBLOCK_API_BASE}?videoID=$encodedId&categories=$encodedCats"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching emptyList()
                val array = JSONArray(body)
                buildList(array.length()) {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val seg = obj.optJSONArray("segment") ?: continue
                        if (seg.length() < 2) continue
                        val category = obj.optString("category", "sponsor")
                        val startMs = (seg.optDouble(0, 0.0) * 1000.0).toLong().coerceAtLeast(0L)
                        val endMs = (seg.optDouble(1, 0.0) * 1000.0).toLong().coerceAtLeast(startMs)
                        if (category != "poi_highlight" && endMs <= startMs) continue
                        add(
                            SponsorSegment(
                                uuid = obj.optString("UUID", "${i}_$startMs"),
                                category = category,
                                startMs = startMs,
                                endMs = endMs,
                            ),
                        )
                    }
                }.sortedBy { it.startMs }
            }
        }.getOrDefault(emptyList())
    }
}
