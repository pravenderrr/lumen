package com.example.domain

import com.example.config.AppConfig
import com.example.data.local.ChannelGroupCrossRef
import com.example.data.local.ChannelGroupEntity
import com.example.data.local.LikedVideoEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.WatchLaterEntity
import com.example.data.repository.LumenBackupSnapshot
import com.example.util.DateTimeFormatters
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

data class ExportSelection(
    val subscriptions: Boolean = true,
    val channelGroups: Boolean = true,
    val playlists: Boolean = true,
    val watchHistory: Boolean = true,
    val watchLater: Boolean = true,
    val likedVideos: Boolean = true,
    val searchHistory: Boolean = false, // Unchecked by default for privacy
) {
    val hasAnySelected: Boolean
        get() = subscriptions || channelGroups || playlists || watchHistory || watchLater || likedVideos || searchHistory
}

enum class ExportFormat(val label: String) {
    LUMEN_FULL_BACKUP("Lumen Full Backup (.json)"),
    NEWPIPE_SUBSCRIPTIONS("NewPipe Subscriptions (.json)"),
}

object LumenExporter {

    fun defaultBackupFileName(date: Date = Date(), format: ExportFormat = ExportFormat.LUMEN_FULL_BACKUP): String {
        val stamp = DateTimeFormatters.formatBackupFileDate(date.time)
        return if (format == ExportFormat.NEWPIPE_SUBSCRIPTIONS) {
            "lumen-newpipe-subs-$stamp.json"
        } else {
            "lumen-backup-$stamp.json"
        }
    }

    fun formatExportTimestamp(date: Date = Date()): String {
        return DateTimeFormatters.formatTimestamp(date.time)
    }

    fun exportToJson(
        snapshot: LumenBackupSnapshot,
        selection: ExportSelection,
        format: ExportFormat,
        now: Date = Date(),
    ): String {
        return when (format) {
            ExportFormat.NEWPIPE_SUBSCRIPTIONS -> exportNewPipeSubscriptionsJson(snapshot.subscriptions)
            ExportFormat.LUMEN_FULL_BACKUP -> exportLumenFullBackupJson(snapshot, selection, now)
        }
    }

    private fun exportNewPipeSubscriptionsJson(subs: List<SubscriptionEntity>): String {
        val root = JSONObject()
        root.put("app_version", "Lumen")
        root.put("app_version_int", 1)
        val arr = JSONArray()
        subs.forEach { s ->
            arr.put(
                JSONObject()
                    .put("service_id", 0)
                    .put("url", s.url.ifBlank { "https://www.youtube.com/channel/${s.channelId}" })
                    .put("name", s.name),
            )
        }
        root.put("subscriptions", arr)
        return root.toString(2)
    }

    private fun exportLumenFullBackupJson(
        snapshot: LumenBackupSnapshot,
        selection: ExportSelection,
        now: Date,
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", AppConfig.BACKUP_SCHEMA_VERSION)
        root.put("app", "Lumen")
        root.put("exportedAt", formatExportTimestamp(now))

        if (selection.subscriptions) {
            val arr = JSONArray()
            snapshot.subscriptions.forEach { s ->
                arr.put(
                    JSONObject()
                        .put("channelId", s.channelId)
                        .put("url", s.url)
                        .put("name", s.name)
                        .put("avatarUrl", s.avatarUrl)
                        .put("subscriberCount", s.subscriberCount)
                        .put("subscribedAt", s.subscribedAt),
                )
            }
            root.put("subscriptions", arr)
        }

        if (selection.channelGroups) {
            val gArr = JSONArray()
            snapshot.channelGroups.forEach { g ->
                gArr.put(
                    JSONObject()
                        .put("groupId", g.groupId)
                        .put("name", g.name)
                        .put("sortOrder", g.sortOrder)
                        .put("isPinned", g.isPinned)
                        .put("createdAt", g.createdAt),
                )
            }
            root.put("channelGroups", gArr)

            val rArr = JSONArray()
            snapshot.groupCrossRefs.forEach { r ->
                rArr.put(JSONObject().put("channelId", r.channelId).put("groupId", r.groupId))
            }
            root.put("channelGroupCrossRefs", rArr)
        }

        if (selection.playlists) {
            val pArr = JSONArray()
            snapshot.playlists.forEach { p ->
                pArr.put(
                    JSONObject()
                        .put("playlistId", p.playlistId)
                        .put("name", p.name)
                        .put("url", p.url)
                        .put("uploaderName", p.uploaderName)
                        .put("coverThumbnailUrl", p.coverThumbnailUrl)
                        .put("isLocal", p.isLocal)
                        .put("isPinned", p.isPinned)
                        .put("createdAt", p.createdAt)
                        .put("updatedAt", p.updatedAt),
                )
            }
            root.put("playlists", pArr)

            val piArr = JSONArray()
            snapshot.playlistItems.forEach { i ->
                piArr.put(
                    JSONObject()
                        .put("playlistId", i.playlistId)
                        .put("videoId", i.videoId)
                        .put("position", i.position)
                        .put("url", i.url)
                        .put("title", i.title)
                        .put("channelName", i.channelName)
                        .put("channelId", i.channelId)
                        .put("channelUrl", i.channelUrl)
                        .put("channelAvatarUrl", i.channelAvatarUrl)
                        .put("thumbnailUrl", i.thumbnailUrl)
                        .put("durationSeconds", i.durationSeconds)
                        .put("addedAt", i.addedAt),
                )
            }
            root.put("playlistItems", piArr)
        }

        if (selection.watchHistory) {
            val arr = JSONArray()
            snapshot.watchHistory.forEach { h ->
                arr.put(
                    JSONObject()
                        .put("videoId", h.videoId)
                        .put("url", h.url)
                        .put("title", h.title)
                        .put("channelName", h.channelName)
                        .put("channelId", h.channelId)
                        .put("channelUrl", h.channelUrl)
                        .put("channelAvatarUrl", h.channelAvatarUrl)
                        .put("thumbnailUrl", h.thumbnailUrl)
                        .put("durationSeconds", h.durationSeconds)
                        .put("lastPositionMs", h.lastPositionMs)
                        .put("watchedAt", h.watchedAt)
                        .put("viewCount", h.viewCount)
                        .put("uploadDateText", h.uploadDateText),
                )
            }
            root.put("watchHistory", arr)
        }

        if (selection.watchLater) {
            val arr = JSONArray()
            snapshot.watchLater.forEach { w ->
                arr.put(
                    JSONObject()
                        .put("videoId", w.videoId)
                        .put("url", w.url)
                        .put("title", w.title)
                        .put("channelName", w.channelName)
                        .put("channelId", w.channelId)
                        .put("channelUrl", w.channelUrl)
                        .put("channelAvatarUrl", w.channelAvatarUrl)
                        .put("thumbnailUrl", w.thumbnailUrl)
                        .put("durationSeconds", w.durationSeconds)
                        .put("addedAt", w.addedAt)
                        .put("viewCount", w.viewCount)
                        .put("uploadDateText", w.uploadDateText),
                )
            }
            root.put("watchLater", arr)
        }

        if (selection.likedVideos) {
            val arr = JSONArray()
            snapshot.likedVideos.forEach { l ->
                arr.put(
                    JSONObject()
                        .put("videoId", l.videoId)
                        .put("url", l.url)
                        .put("title", l.title)
                        .put("channelName", l.channelName)
                        .put("channelId", l.channelId)
                        .put("channelUrl", l.channelUrl)
                        .put("channelAvatarUrl", l.channelAvatarUrl)
                        .put("thumbnailUrl", l.thumbnailUrl)
                        .put("durationSeconds", l.durationSeconds)
                        .put("likedAt", l.likedAt)
                        .put("viewCount", l.viewCount)
                        .put("uploadDateText", l.uploadDateText),
                )
            }
            root.put("likedVideos", arr)
        }

        if (selection.searchHistory) {
            val arr = JSONArray()
            snapshot.searchHistory.forEach { q ->
                arr.put(JSONObject().put("query", q.query).put("searchedAt", q.searchedAt))
            }
            root.put("searchHistory", arr)
        }

        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): Result<LumenBackupSnapshot> = runCatching {
        val root = JSONObject(rawJson)
        val subs = buildList {
            val arr = root.optJSONArray("subscriptions") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url")
                val chId = o.optString("channelId").ifBlank {
                    Regex("/channel/(UC[A-Za-z0-9_-]{18,26})").find(url)?.groupValues?.getOrNull(1)
                        ?: Regex("/(@[A-Za-z0-9._-]+)").find(url)?.groupValues?.getOrNull(1)
                        ?: url.substringAfterLast("/").substringBefore("?")
                }
                if (chId.isBlank()) continue
                add(
                    SubscriptionEntity(
                        channelId = chId,
                        url = url.ifBlank { "https://www.youtube.com/channel/$chId" },
                        name = o.optString("name", chId),
                        avatarUrl = o.optString("avatarUrl"),
                        subscriberCount = o.optLong("subscriberCount", -1L),
                        subscribedAt = o.optLong("subscribedAt", System.currentTimeMillis()),
                    ),
                )
            }
        }

        val groups = buildList {
            val arr = root.optJSONArray("channelGroups") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isBlank()) continue
                add(
                    ChannelGroupEntity(
                        groupId = o.optLong("groupId", 0L),
                        name = name,
                        sortOrder = o.optInt("sortOrder", i),
                        isPinned = o.optBoolean("isPinned", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    ),
                )
            }
        }

        val refs = buildList {
            val arr = root.optJSONArray("channelGroupCrossRefs") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val chId = o.optString("channelId")
                val gid = o.optLong("groupId", -1L)
                if (chId.isNotBlank() && gid >= 0L) add(ChannelGroupCrossRef(chId, gid))
            }
        }

        val playlists = buildList {
            val arr = root.optJSONArray("playlists") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val plId = o.optString("playlistId")
                if (plId.isBlank()) continue
                add(
                    PlaylistEntity(
                        playlistId = plId,
                        name = o.optString("name", "Playlist"),
                        url = o.optString("url"),
                        uploaderName = o.optString("uploaderName"),
                        coverThumbnailUrl = o.optString("coverThumbnailUrl"),
                        isLocal = o.optBoolean("isLocal", true),
                        isPinned = o.optBoolean("isPinned", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    ),
                )
            }
        }

        val playlistItems = buildList {
            val arr = root.optJSONArray("playlistItems") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val plId = o.optString("playlistId")
                val vId = o.optString("videoId")
                if (plId.isBlank() || vId.isBlank()) continue
                add(
                    PlaylistItemEntity(
                        playlistId = plId,
                        videoId = vId,
                        position = o.optInt("position", i),
                        url = o.optString("url"),
                        title = o.optString("title"),
                        channelName = o.optString("channelName"),
                        channelId = o.optString("channelId"),
                        channelUrl = o.optString("channelUrl"),
                        channelAvatarUrl = o.optString("channelAvatarUrl"),
                        thumbnailUrl = o.optString("thumbnailUrl"),
                        durationSeconds = o.optLong("durationSeconds", 0L),
                        addedAt = o.optLong("addedAt", System.currentTimeMillis()),
                    ),
                )
            }
        }

        val history = buildList {
            val arr = root.optJSONArray("watchHistory") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vId = o.optString("videoId")
                if (vId.isBlank()) continue
                add(
                    WatchHistoryEntity(
                        videoId = vId,
                        url = o.optString("url"),
                        title = o.optString("title"),
                        channelName = o.optString("channelName"),
                        channelId = o.optString("channelId"),
                        channelUrl = o.optString("channelUrl"),
                        channelAvatarUrl = o.optString("channelAvatarUrl"),
                        thumbnailUrl = o.optString("thumbnailUrl"),
                        durationSeconds = o.optLong("durationSeconds", 0L),
                        lastPositionMs = o.optLong("lastPositionMs", 0L),
                        watchedAt = o.optLong("watchedAt", System.currentTimeMillis()),
                        viewCount = o.optLong("viewCount", -1L),
                        uploadDateText = o.optString("uploadDateText"),
                    ),
                )
            }
        }

        val watchLater = buildList {
            val arr = root.optJSONArray("watchLater") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vId = o.optString("videoId")
                if (vId.isBlank()) continue
                add(
                    WatchLaterEntity(
                        videoId = vId,
                        url = o.optString("url"),
                        title = o.optString("title"),
                        channelName = o.optString("channelName"),
                        channelId = o.optString("channelId"),
                        channelUrl = o.optString("channelUrl"),
                        channelAvatarUrl = o.optString("channelAvatarUrl"),
                        thumbnailUrl = o.optString("thumbnailUrl"),
                        durationSeconds = o.optLong("durationSeconds", 0L),
                        addedAt = o.optLong("addedAt", System.currentTimeMillis()),
                        viewCount = o.optLong("viewCount", -1L),
                        uploadDateText = o.optString("uploadDateText"),
                    ),
                )
            }
        }

        val liked = buildList {
            val arr = root.optJSONArray("likedVideos") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vId = o.optString("videoId")
                if (vId.isBlank()) continue
                add(
                    LikedVideoEntity(
                        videoId = vId,
                        url = o.optString("url"),
                        title = o.optString("title"),
                        channelName = o.optString("channelName"),
                        channelId = o.optString("channelId"),
                        channelUrl = o.optString("channelUrl"),
                        channelAvatarUrl = o.optString("channelAvatarUrl"),
                        thumbnailUrl = o.optString("thumbnailUrl"),
                        durationSeconds = o.optLong("durationSeconds", 0L),
                        likedAt = o.optLong("likedAt", System.currentTimeMillis()),
                        viewCount = o.optLong("viewCount", -1L),
                        uploadDateText = o.optString("uploadDateText"),
                    ),
                )
            }
        }

        val searchHist = buildList {
            val arr = root.optJSONArray("searchHistory") ?: return@buildList
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val q = o.optString("query").trim()
                if (q.isNotBlank()) add(SearchHistoryEntity(q, o.optLong("searchedAt", System.currentTimeMillis())))
            }
        }

        LumenBackupSnapshot(
            subscriptions = subs,
            channelGroups = groups,
            groupCrossRefs = refs,
            playlists = playlists,
            playlistItems = playlistItems,
            watchHistory = history,
            watchLater = watchLater,
            likedVideos = liked,
            searchHistory = searchHist,
        )
    }
}
