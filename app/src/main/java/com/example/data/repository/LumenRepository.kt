package com.example.data.repository

import com.example.config.AppConfig
import com.example.data.local.CachedFeedItemEntity
import com.example.data.local.ChannelGroupCrossRef
import com.example.data.local.ChannelGroupEntity
import com.example.data.local.DislikedVideoEntity
import com.example.data.local.DownloadEntity
import com.example.data.local.LikedVideoEntity
import com.example.data.local.LumenDao
import com.example.data.local.PlaylistBatchAddResult
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistItemEntity
import com.example.data.local.PlaylistMoveSnapshot
import com.example.data.local.SearchHistoryEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WatchHistoryEntity
import com.example.data.local.WatchLaterEntity
import com.example.model.ChannelItem
import com.example.model.PlaylistItem
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class LumenBackupSnapshot(
    val subscriptions: List<SubscriptionEntity> = emptyList(),
    val channelGroups: List<ChannelGroupEntity> = emptyList(),
    val groupCrossRefs: List<ChannelGroupCrossRef> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistItems: List<PlaylistItemEntity> = emptyList(),
    val watchHistory: List<WatchHistoryEntity> = emptyList(),
    val watchLater: List<WatchLaterEntity> = emptyList(),
    val likedVideos: List<LikedVideoEntity> = emptyList(),
    val searchHistory: List<SearchHistoryEntity> = emptyList(),
)

data class BackupRestoreResult(
    val subscriptionsAdded: Int = 0,
    val groupsAdded: Int = 0,
    val playlistsAdded: Int = 0,
    val historyAdded: Int = 0,
    val watchLaterAdded: Int = 0,
    val likedAdded: Int = 0,
    val searchHistoryAdded: Int = 0,
) {
    val totalAdded: Int
        get() = subscriptionsAdded + groupsAdded + playlistsAdded + historyAdded + watchLaterAdded + likedAdded + searchHistoryAdded
}

class LumenRepository(private val dao: LumenDao) {

    val subscriptions: Flow<List<ChannelItem>> = combine(
        dao.observeSubscriptions(),
        dao.observeGroupCrossRefs(),
    ) { subs, refs ->
        val byChannel = refs.groupBy({ it.channelId }, { it.groupId })
        subs.map {
            ChannelItem(
                id = it.channelId,
                url = it.url,
                name = it.name,
                avatarUrl = it.avatarUrl,
                subscriberCount = it.subscriberCount,
                groupIds = byChannel[it.channelId]?.toSet().orEmpty(),
                lastRefreshedAt = it.lastRefreshedAt,
                subscribedAt = it.subscribedAt,
            )
        }
    }

    val channelGroups: Flow<List<ChannelGroupEntity>> = dao.observeChannelGroups()

    val subscriptionFeed: Flow<List<CachedFeedItemEntity>> = dao.observeSubscriptionFeed()

    val watchHistory: Flow<List<VideoItem>> = dao.observeWatchHistory().map { list ->
        list.map {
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
                resumePositionMs = it.lastPositionMs,
                addedAtMs = it.watchedAt,
            )
        }
    }

    val likedVideos: Flow<List<VideoItem>> = dao.observeLikedVideos().map { list ->
        list.map {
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
                addedAtMs = it.likedAt,
            )
        }
    }

    suspend fun getLikedChannelIds(): List<String> = dao.getLikedChannelIds()

    val watchLater: Flow<List<VideoItem>> = dao.observeWatchLater().map { list ->
        list.map {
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
                addedAtMs = it.addedAt,
                positionOrder = it.position,
            )
        }
    }

    val playlistMembershipByVideo: Flow<Map<String, Set<String>>> = dao.observeAllPlaylistItems().map { all ->
        all.groupBy({ it.videoId }, { it.playlistId }).mapValues { it.value.toSet() }
    }.flowOn(Dispatchers.Default)

    val playlists: Flow<List<PlaylistItem>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistItems(),
    ) { entities, allItems ->
        val grouped = allItems.groupBy { it.playlistId }
        entities.map { entity ->
            val items = grouped[entity.playlistId].orEmpty().sortedBy { it.position }
            val cover = entity.coverThumbnailUrl.ifBlank { items.firstOrNull()?.thumbnailUrl.orEmpty() }
            PlaylistItem(
                id = entity.playlistId,
                url = entity.url,
                name = entity.name,
                description = entity.description,
                uploaderName = entity.uploaderName.ifBlank { "Local Playlist" },
                thumbnailUrl = cover,
                videoCount = items.size,
                isLocal = entity.isLocal,
                isPinned = entity.isPinned,
                updatedAtMs = entity.updatedAt,
            )
        }
    }.flowOn(Dispatchers.Default)

    val downloads: Flow<List<DownloadEntity>> = dao.observeDownloads()
    val completedDownloads: Flow<List<DownloadEntity>> = dao.observeCompletedDownloads()
    val searchHistory: Flow<List<String>> = dao.observeSearchHistory().map { list -> list.map { it.query } }

    fun observeIsSubscribed(channelId: String): Flow<Boolean> = dao.observeIsSubscribed(channelId)
    fun observeIsLiked(videoId: String): Flow<Boolean> = dao.observeIsLiked(videoId)
    fun observeIsDisliked(videoId: String): Flow<Boolean> = dao.observeIsDisliked(videoId)
    val dislikedVideoIds: Flow<Set<String>> = dao.observeDislikedVideoIds().map { it.toSet() }
    fun observeIsWatchLater(videoId: String): Flow<Boolean> = dao.observeIsWatchLater(videoId)
    fun observeDownload(videoId: String): Flow<DownloadEntity?> = dao.observeDownload(videoId)
    fun observePlaylistIdsContainingVideo(videoId: String): Flow<List<String>> = dao.observePlaylistIdsContainingVideo(videoId)

    fun observePlaylistItems(playlistId: String): Flow<List<VideoItem>> =
        dao.observePlaylistItems(playlistId).map { list ->
            list.map {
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
                    playlistId = it.playlistId,
                    addedAtMs = it.addedAt,
                    positionOrder = it.position,
                )
            }
        }

    suspend fun toggleSubscription(channel: ChannelItem): Boolean = withContext(Dispatchers.IO) {
        val current = dao.isSubscribed(channel.id)
        if (current) {
            dao.deleteSubscription(channel.id)
            dao.deleteFeedItemsForChannel(channel.id)
            false
        } else {
            dao.upsertSubscription(
                SubscriptionEntity(
                    channelId = channel.id,
                    url = channel.url,
                    name = channel.name,
                    avatarUrl = channel.avatarUrl,
                    subscriberCount = channel.subscriberCount,
                ),
            )
            dao.bumpAffinity(channel.id, channel.name, 5f)
            true
        }
    }

    suspend fun getAllSubscriptions(): List<SubscriptionEntity> = withContext(Dispatchers.IO) {
        dao.getAllSubscriptions()
    }

    suspend fun importSubscriptions(
        channels: List<SubscriptionEntity>,
        targetGroupId: Long?,
    ) = withContext(Dispatchers.IO) {
        dao.importSubscriptionsWithGroup(channels, targetGroupId)
    }

    suspend fun updateSubscriptionMeta(
        channelId: String,
        avatarUrl: String,
        subscriberCount: Long,
    ) = withContext(Dispatchers.IO) {
        dao.updateSubscriptionMeta(channelId, avatarUrl, subscriberCount, System.currentTimeMillis())
    }

    suspend fun markSubscriptionRefreshed(channelId: String) = withContext(Dispatchers.IO) {
        dao.markSubscriptionRefreshed(channelId, System.currentTimeMillis())
    }

    suspend fun saveChannelFeed(items: List<CachedFeedItemEntity>) = withContext(Dispatchers.IO) {
        if (items.isNotEmpty()) {
            dao.upsertFeedItems(items)
            pruneSubscriptionFeedCache()
        }
    }

    suspend fun pruneSubscriptionFeedCache(
        maxRows: Int = 500,
        retentionMs: Long = 30L * 24L * 60L * 60L * 1000L,
    ) = withContext(Dispatchers.IO) {
        val minFetchedAtMs = (System.currentTimeMillis() - retentionMs).coerceAtLeast(0L)
        dao.pruneSubscriptionFeedCache(maxRows = maxRows, minFetchedAtMs = minFetchedAtMs)
    }

    /**
     * One-time backfill for cached subscription feed rows written by older app versions that
     * stored 0L or synthetic index-based timestamps (now - idx * 60_000L). Re-parses stored
     * uploadDateText strictly anchored to each row's fetchedAt timestamp; unparseable legacy
     * rows have publishedSortKey cleared to 0L and their channel marked stale so the next
     * Subscriptions refresh pulls accurate dates without wiping the cache.
     */
    suspend fun backfillLegacyFeedTimestamps(): Int = withContext(Dispatchers.IO) {
        val rows = dao.getAllSubscriptionFeedItems()
        val staleChannelIds = mutableSetOf<String>()
        var updatedCount = 0

        for (row in rows) {
            val looksSynthetic = row.fetchedAt > 0L &&
                row.publishedSortKey > 0L &&
                row.publishedSortKey <= row.fetchedAt &&
                (row.fetchedAt - row.publishedSortKey) in 0L..(60L * 60_000L) &&
                (row.fetchedAt - row.publishedSortKey) % 60_000L == 0L

            val needsBackfill = row.publishedSortKey <= 0L || looksSynthetic
            if (!needsBackfill) continue

            val parsedEpoch = if (row.uploadDateText.isNotBlank()) {
                com.example.util.DateTimeFormatters.parseUploadDateDisplay(
                    offsetDateTime = null,
                    textualUploadDate = row.uploadDateText,
                    referenceEpochMs = row.fetchedAt.takeIf { it > 0L } ?: 0L,
                ).epochMs
            } else {
                0L
            }

            if (parsedEpoch > 0L) {
                if (parsedEpoch != row.publishedSortKey) {
                    dao.updateFeedPublishedSortKey(row.videoId, parsedEpoch)
                    updatedCount++
                }
            } else {
                if (row.publishedSortKey != 0L) {
                    dao.updateFeedPublishedSortKey(row.videoId, 0L)
                    updatedCount++
                }
                if (row.channelId.isNotBlank()) {
                    staleChannelIds.add(row.channelId)
                }
            }
        }
        staleChannelIds.forEach { dao.markSubscriptionStale(it) }
        updatedCount
    }

    suspend fun createChannelGroup(name: String): Long = withContext(Dispatchers.IO) {
        dao.insertChannelGroup(ChannelGroupEntity(name = name.trim()))
    }

    suspend fun renameChannelGroup(groupId: Long, newName: String) = withContext(Dispatchers.IO) {
        dao.renameChannelGroup(groupId, newName.trim())
    }

    suspend fun deleteChannelGroup(groupId: Long) = withContext(Dispatchers.IO) {
        dao.deleteChannelGroup(groupId)
    }

    suspend fun saveGroupWithMembers(
        groupId: Long?,
        name: String,
        channelIds: Set<String>,
    ): Long = withContext(Dispatchers.IO) {
        dao.saveGroupWithMembers(groupId, name.trim(), channelIds)
    }

    suspend fun setChannelGroupPinned(groupId: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        dao.setChannelGroupPinned(groupId, pinned)
    }

    suspend fun reorderChannelGroups(orderedIds: List<Long>) = withContext(Dispatchers.IO) {
        dao.reorderChannelGroups(orderedIds)
    }

    suspend fun setChannelGroups(channelId: String, groupIds: Set<Long>) = withContext(Dispatchers.IO) {
        dao.replaceChannelGroups(channelId, groupIds)
    }

    suspend fun addChannelsToGroup(channelIds: Set<String>, groupId: Long) = withContext(Dispatchers.IO) {
        dao.insertGroupCrossRefs(channelIds.map { ChannelGroupCrossRef(it, groupId) })
    }

    suspend fun replaceGroupMembers(groupId: Long, channelIds: Set<String>) = withContext(Dispatchers.IO) {
        dao.replaceGroupMembers(groupId, channelIds)
    }

    suspend fun deleteSubscriptions(channelIds: Set<String>) = withContext(Dispatchers.IO) {
        channelIds.forEach { chId ->
            dao.deleteSubscription(chId)
            dao.deleteFeedItemsForChannel(chId)
        }
    }

    suspend fun toggleChannelInGroup(channelId: String, groupId: Long) = withContext(Dispatchers.IO) {
        val current = dao.getGroupIdsForChannel(channelId).toMutableSet()
        if (!current.add(groupId)) current.remove(groupId)
        dao.replaceChannelGroups(channelId, current)
    }

    suspend fun recordHistory(video: VideoItem, positionMs: Long = video.resumePositionMs) =
        withContext(Dispatchers.IO) {
            dao.upsertLatestHistory(
                WatchHistoryEntity(
                    videoId = video.id,
                    url = video.url,
                    title = video.title,
                    channelName = video.channelName,
                    channelId = video.channelId,
                    channelUrl = video.channelUrl,
                    channelAvatarUrl = video.channelAvatarUrl,
                    thumbnailUrl = video.thumbnailUrl,
                    durationSeconds = video.durationSeconds,
                    lastPositionMs = positionMs.coerceAtLeast(0L),
                    watchedAt = System.currentTimeMillis(),
                    viewCount = video.viewCount,
                    uploadDateText = video.uploadDateText,
                ),
            )
            dao.bumpAffinity(video.channelId, video.channelName, 1.5f)
        }

    suspend fun updateHistoryPosition(videoId: String, positionMs: Long, durationMs: Long) =
        withContext(Dispatchers.IO) {
            val isNearEnd = durationMs > 0L && (
                positionMs >= durationMs - AppConfig.RESUME_END_MARGIN_MS ||
                    positionMs.toFloat() / durationMs >= AppConfig.HISTORY_RESUME_COMPLETION_RATIO
                )
            val savedPos = if (isNearEnd) 0L else positionMs.coerceAtLeast(0L)
            dao.updateHistoryPosition(videoId, savedPos, System.currentTimeMillis())
        }

    suspend fun clearAllHistoryPositions() = withContext(Dispatchers.IO) {
        dao.clearAllHistoryPositions()
    }

    suspend fun getResumePosition(videoId: String): Long = withContext(Dispatchers.IO) {
        val entry = dao.getHistoryItem(videoId) ?: return@withContext 0L
        com.example.domain.ResumePositionPolicy.eligibleResumeMs(
            lastPositionMs = entry.lastPositionMs,
            durationMs = entry.durationSeconds * 1000L,
        )
    }

    suspend fun deleteHistoryItem(videoId: String): WatchHistoryEntity? = withContext(Dispatchers.IO) {
        val snapshot = dao.getHistoryItem(videoId)
        dao.deleteHistoryItem(videoId)
        snapshot
    }

    suspend fun restoreHistoryItem(entity: WatchHistoryEntity) = withContext(Dispatchers.IO) {
        dao.insertHistoryItem(entity)
    }

    suspend fun deleteHistoryForChannel(channelId: String) = withContext(Dispatchers.IO) {
        if (channelId.isNotBlank()) dao.deleteHistoryForChannel(channelId)
    }

    suspend fun isLiked(videoId: String): Boolean = withContext(Dispatchers.IO) {
        dao.isLiked(videoId)
    }

    suspend fun toggleLike(video: VideoItem): Boolean = withContext(Dispatchers.IO) {
        if (dao.isLiked(video.id)) {
            dao.deleteLikedVideo(video.id)
            false
        } else {
            dao.deleteDislike(video.id)
            dao.upsertLikedVideo(
                LikedVideoEntity(
                    videoId = video.id,
                    url = video.url,
                    title = video.title,
                    channelName = video.channelName,
                    channelId = video.channelId,
                    channelUrl = video.channelUrl,
                    channelAvatarUrl = video.channelAvatarUrl,
                    thumbnailUrl = video.thumbnailUrl,
                    durationSeconds = video.durationSeconds,
                    viewCount = video.viewCount,
                    uploadDateText = video.uploadDateText,
                ),
            )
            dao.bumpAffinity(video.channelId, video.channelName, 3.0f)
            true
        }
    }

    suspend fun toggleDislike(videoId: String): Boolean = withContext(Dispatchers.IO) {
        if (dao.isDisliked(videoId)) {
            dao.deleteDislike(videoId)
            false
        } else {
            dao.deleteLikedVideo(videoId)
            dao.insertDislike(DislikedVideoEntity(videoId = videoId))
            true
        }
    }

    suspend fun setWatchLater(video: VideoItem, save: Boolean): WatchLaterEntity? = withContext(Dispatchers.IO) {
        if (save) {
            val entity = WatchLaterEntity(
                videoId = video.id,
                url = video.url,
                title = video.title,
                channelName = video.channelName,
                channelId = video.channelId,
                channelUrl = video.channelUrl,
                channelAvatarUrl = video.channelAvatarUrl,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
                viewCount = video.viewCount,
                uploadDateText = video.uploadDateText,
                position = -1,
            )
            dao.upsertWatchLater(entity)
            null
        } else {
            val prev = dao.getWatchLaterItem(video.id)
            dao.deleteWatchLater(video.id)
            prev
        }
    }

    suspend fun restoreWatchLaterItem(entity: WatchLaterEntity) = withContext(Dispatchers.IO) {
        dao.upsertWatchLater(entity)
    }

    suspend fun removeLikedVideoWithSnapshot(videoId: String): LikedVideoEntity? = withContext(Dispatchers.IO) {
        val prev = dao.getLikedVideo(videoId)
        dao.deleteLikedVideo(videoId)
        prev
    }

    suspend fun restoreLikedVideo(entity: LikedVideoEntity) = withContext(Dispatchers.IO) {
        dao.upsertLikedVideo(entity)
    }

    suspend fun reorderWatchLater(orderedVideoIds: List<String>) = withContext(Dispatchers.IO) {
        dao.reorderWatchLater(orderedVideoIds)
    }

    suspend fun batchAddToWatchLater(videos: List<VideoItem>) = withContext(Dispatchers.IO) {
        videos.forEach { setWatchLater(it, true) }
    }

    suspend fun batchAddToPlaylist(playlistId: String, videos: List<VideoItem>) = withContext(Dispatchers.IO) {
        dao.addItemsToPlaylists(setOf(playlistId), videos.map { it.toPlaylistItemEntity(playlistId) })
    }

    suspend fun addVideosToPlaylists(
        targetPlaylistIds: Set<String>,
        videos: List<VideoItem>,
    ): PlaylistBatchAddResult = withContext(Dispatchers.IO) {
        dao.addItemsToPlaylists(targetPlaylistIds, videos.map { it.toPlaylistItemEntity() })
    }

    suspend fun moveVideosBetweenPlaylists(
        sourcePlaylistId: String,
        targetPlaylistIds: Set<String>,
        videos: List<VideoItem>,
    ): PlaylistMoveSnapshot = withContext(Dispatchers.IO) {
        dao.moveItemsBetweenPlaylists(
            sourcePlaylistId = sourcePlaylistId,
            targetPlaylistIds = targetPlaylistIds,
            items = videos.map { it.toPlaylistItemEntity(sourcePlaylistId) },
        )
    }

    suspend fun restoreMoveSnapshot(snapshot: PlaylistMoveSnapshot) = withContext(Dispatchers.IO) {
        dao.restoreMoveSnapshot(snapshot)
    }

    suspend fun removeDuplicateItemsFromPlaylist(playlistId: String): Int = withContext(Dispatchers.IO) {
        dao.removeDuplicateItemsFromPlaylist(playlistId)
    }

    suspend fun mergePlaylists(
        sourcePlaylistIds: Set<String>,
        targetPlaylistId: String,
        deleteSources: Boolean = false,
    ): Int = withContext(Dispatchers.IO) {
        dao.mergePlaylists(sourcePlaylistIds, targetPlaylistId, deleteSources)
    }

    private fun VideoItem.toPlaylistItemEntity(playlistId: String = ""): PlaylistItemEntity = PlaylistItemEntity(
        playlistId = playlistId,
        videoId = id,
        position = 0,
        url = url,
        title = title,
        channelName = channelName,
        channelId = channelId,
        channelUrl = channelUrl,
        channelAvatarUrl = channelAvatarUrl,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = durationSeconds,
    )

    suspend fun batchRemoveLiked(videoIds: Set<String>) = withContext(Dispatchers.IO) {
        videoIds.forEach { dao.deleteLikedVideo(it) }
    }

    suspend fun batchRemoveWatchLater(videoIds: Set<String>) = withContext(Dispatchers.IO) {
        videoIds.forEach { dao.deleteWatchLater(it) }
    }

    suspend fun batchRemoveFromPlaylist(playlistId: String, videoIds: Set<String>) = withContext(Dispatchers.IO) {
        videoIds.forEach { dao.deletePlaylistItem(playlistId, it) }
    }

    suspend fun dislikeVideo(videoId: String) = withContext(Dispatchers.IO) {
        dao.insertDislike(DislikedVideoEntity(videoId))
    }

    suspend fun getDislikedIds(): Set<String> = withContext(Dispatchers.IO) {
        dao.getDislikedVideoIds().toSet()
    }

    suspend fun createPlaylist(name: String, description: String = "", coverUrl: String = ""): String = withContext(Dispatchers.IO) {
        val id = "local_${System.currentTimeMillis()}"
        dao.upsertPlaylist(
            PlaylistEntity(
                playlistId = id,
                name = name.trim(),
                description = description.trim(),
                coverThumbnailUrl = coverUrl,
                isLocal = true,
            ),
        )
        id
    }

    suspend fun updatePlaylistDetails(playlistId: String, name: String, description: String) = withContext(Dispatchers.IO) {
        dao.updatePlaylistDetails(playlistId, name.trim(), description.trim(), System.currentTimeMillis())
    }

    suspend fun updatePlaylistCover(playlistId: String, coverUrl: String) = withContext(Dispatchers.IO) {
        dao.updatePlaylistCover(playlistId, coverUrl, System.currentTimeMillis())
    }

    suspend fun duplicatePlaylist(sourcePlaylistId: String, newName: String): String = withContext(Dispatchers.IO) {
        val newId = "local_${System.currentTimeMillis()}"
        dao.duplicatePlaylist(sourcePlaylistId, newId, newName.trim())
        newId
    }

    suspend fun setPlaylistPinned(playlistId: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        dao.setPlaylistPinned(playlistId, pinned)
    }

    suspend fun reorderPlaylistItems(playlistId: String, orderedVideoIds: List<String>) = withContext(Dispatchers.IO) {
        dao.reorderPlaylistItems(playlistId, orderedVideoIds)
    }

    suspend fun movePlaylistItemToTop(playlistId: String, videoId: String) = withContext(Dispatchers.IO) {
        dao.movePlaylistItemToTop(playlistId, videoId)
    }

    suspend fun movePlaylistItemToBottom(playlistId: String, videoId: String) = withContext(Dispatchers.IO) {
        dao.movePlaylistItemToBottom(playlistId, videoId)
    }

    suspend fun movePlaylistItemsToTop(playlistId: String, videoIds: Set<String>) = withContext(Dispatchers.IO) {
        dao.movePlaylistItemsToTop(playlistId, videoIds)
    }

    suspend fun movePlaylistItemsToBottom(playlistId: String, videoIds: Set<String>) = withContext(Dispatchers.IO) {
        dao.movePlaylistItemsToBottom(playlistId, videoIds)
    }

    suspend fun saveRemotePlaylist(playlist: PlaylistItem, videos: List<VideoItem>) =
        withContext(Dispatchers.IO) {
            val cover = playlist.thumbnailUrl.ifBlank { videos.firstOrNull()?.thumbnailUrl.orEmpty() }
            dao.upsertPlaylist(
                PlaylistEntity(
                    playlistId = playlist.id,
                    name = playlist.name,
                    url = playlist.url,
                    uploaderName = playlist.uploaderName,
                    coverThumbnailUrl = cover,
                    isLocal = false,
                ),
            )
            dao.upsertPlaylistItems(
                videos.mapIndexed { idx, v ->
                    PlaylistItemEntity(
                        playlistId = playlist.id,
                        videoId = v.id,
                        position = idx,
                        url = v.url,
                        title = v.title,
                        channelName = v.channelName,
                        channelId = v.channelId,
                        channelUrl = v.channelUrl,
                        channelAvatarUrl = v.channelAvatarUrl,
                        thumbnailUrl = v.thumbnailUrl,
                        durationSeconds = v.durationSeconds,
                    )
                },
            )
        }

    suspend fun addVideoToPlaylist(playlistId: String, video: VideoItem) = withContext(Dispatchers.IO) {
        dao.addItemToPlaylist(
            playlistId = playlistId,
            item = PlaylistItemEntity(
                playlistId = playlistId,
                videoId = video.id,
                position = 0,
                url = video.url,
                title = video.title,
                channelName = video.channelName,
                channelId = video.channelId,
                channelUrl = video.channelUrl,
                channelAvatarUrl = video.channelAvatarUrl,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
            ),
            thumbnailUrl = video.thumbnailUrl,
        )
    }

    suspend fun removeVideoFromPlaylist(playlistId: String, videoId: String): PlaylistItemEntity? = withContext(Dispatchers.IO) {
        val prev = dao.getPlaylistItem(playlistId, videoId)
        dao.deletePlaylistItem(playlistId, videoId)
        prev
    }

    suspend fun restorePlaylistItemAt(item: PlaylistItemEntity) = withContext(Dispatchers.IO) {
        dao.restorePlaylistItemAt(item)
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun getPlaylistItems(playlistId: String): List<PlaylistItemEntity> = withContext(Dispatchers.IO) {
        dao.getPlaylistItems(playlistId)
    }

    suspend fun saveSearchQuery(query: String) = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) dao.upsertSearchQuery(SearchHistoryEntity(trimmed))
    }

    suspend fun deleteSearchQuery(query: String) = withContext(Dispatchers.IO) {
        dao.deleteSearchQuery(query)
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        dao.clearSearchHistory()
    }

    suspend fun getTopAffinityScores(): Map<String, Float> = withContext(Dispatchers.IO) {
        dao.getTopAffinities().associate { it.channelId to it.score }
    }

    suspend fun clearHistorySelectively(minEpochMs: Long? = null, clearAffinity: Boolean = true) = withContext(Dispatchers.IO) {
        dao.clearHistorySelectively(minEpochMs, clearAffinity)
    }

    // --- Backup & Restore Snapshots ---
    suspend fun loadBackupSnapshot(): LumenBackupSnapshot = withContext(Dispatchers.IO) {
        LumenBackupSnapshot(
            subscriptions = dao.getAllSubscriptions(),
            channelGroups = dao.getAllChannelGroups(),
            groupCrossRefs = dao.getAllGroupCrossRefs(),
            playlists = dao.getAllPlaylists(),
            playlistItems = dao.getAllPlaylistItems(),
            watchHistory = dao.getAllWatchHistory(),
            watchLater = dao.getAllWatchLater(),
            likedVideos = dao.getAllLikedVideos(),
            searchHistory = dao.getAllSearchHistory(),
        )
    }

    suspend fun restoreBackupSnapshot(snapshot: LumenBackupSnapshot): BackupRestoreResult = withContext(Dispatchers.IO) {
        val existingSubIds = dao.getAllSubscriptions().map { it.channelId }.toSet()
        val newSubs = snapshot.subscriptions.filter { it.channelId !in existingSubIds }
        if (newSubs.isNotEmpty()) dao.insertSubscriptionsIgnore(newSubs)

        val existingGroups = dao.getAllChannelGroups().associateBy { it.name.lowercase() }
        val groupIdRemap = mutableMapOf<Long, Long>()
        var groupsAdded = 0
        for (g in snapshot.channelGroups) {
            val existing = existingGroups[g.name.lowercase()]
            if (existing != null) {
                groupIdRemap[g.groupId] = existing.groupId
            } else {
                val insertedId = dao.insertChannelGroup(g.copy(groupId = 0L))
                if (insertedId > 0L) {
                    groupIdRemap[g.groupId] = insertedId
                    groupsAdded++
                }
            }
        }

        val validCrossRefs = snapshot.groupCrossRefs.mapNotNull { ref ->
            val mappedGid = groupIdRemap[ref.groupId] ?: return@mapNotNull null
            ChannelGroupCrossRef(ref.channelId, mappedGid)
        }
        if (validCrossRefs.isNotEmpty()) dao.insertGroupCrossRefs(validCrossRefs)

        val existingPlaylistIds = dao.getAllPlaylists().map { it.playlistId }.toSet()
        var playlistsAdded = 0
        snapshot.playlists.forEach { pl ->
            if (pl.playlistId !in existingPlaylistIds) {
                dao.upsertPlaylist(pl)
                playlistsAdded++
            }
        }
        if (snapshot.playlistItems.isNotEmpty()) {
            dao.upsertPlaylistItems(snapshot.playlistItems)
        }

        val existingHistoryIds = dao.getAllWatchHistory().map { it.videoId }.toSet()
        val newHistory = snapshot.watchHistory.filter { it.videoId !in existingHistoryIds }
        if (newHistory.isNotEmpty()) dao.insertHistoryIgnore(newHistory)

        val existingWlIds = dao.getAllWatchLater().map { it.videoId }.toSet()
        val newWl = snapshot.watchLater.filter { it.videoId !in existingWlIds }
        if (newWl.isNotEmpty()) dao.insertWatchLaterIgnore(newWl)

        val existingLikedIds = dao.getAllLikedVideos().map { it.videoId }.toSet()
        val newLiked = snapshot.likedVideos.filter { it.videoId !in existingLikedIds }
        if (newLiked.isNotEmpty()) dao.insertLikedIgnore(newLiked)

        val existingSearch = dao.getAllSearchHistory().map { it.query }.toSet()
        val newSearch = snapshot.searchHistory.filter { it.query !in existingSearch }
        if (newSearch.isNotEmpty()) dao.insertSearchHistoryIgnore(newSearch)

        BackupRestoreResult(
            subscriptionsAdded = newSubs.size,
            groupsAdded = groupsAdded,
            playlistsAdded = playlistsAdded,
            historyAdded = newHistory.size,
            watchLaterAdded = newWl.size,
            likedAdded = newLiked.size,
            searchHistoryAdded = newSearch.size,
        )
    }

    // Download helpers
    suspend fun upsertDownload(entity: DownloadEntity) = withContext(Dispatchers.IO) {
        dao.upsertDownload(entity)
    }

    suspend fun updateDownloadProgress(
        videoId: String,
        status: String,
        progress: Float,
        downloaded: Long,
        total: Long,
        quality: String,
        error: String? = null,
    ) = withContext(Dispatchers.IO) {
        dao.updateDownloadProgress(videoId, status, progress, downloaded, total, quality, error)
    }

    suspend fun getDownload(videoId: String): DownloadEntity? = withContext(Dispatchers.IO) {
        dao.getDownload(videoId)
    }

    suspend fun getDownloadsForPlaylist(playlistId: String): List<DownloadEntity> = withContext(Dispatchers.IO) {
        dao.getDownloadsForPlaylist(playlistId)
    }

    suspend fun countDownloadsUsingTreeUri(treeUri: String): Int = withContext(Dispatchers.IO) {
        dao.countDownloadsUsingTreeUri(treeUri)
    }

    suspend fun deleteDownload(videoId: String) = withContext(Dispatchers.IO) {
        dao.deleteDownload(videoId)
    }

    suspend fun getAllDownloads(): List<DownloadEntity> = withContext(Dispatchers.IO) {
        dao.getAllDownloads()
    }

    suspend fun getCompletedDownloads(): List<DownloadEntity> = withContext(Dispatchers.IO) {
        dao.getCompletedDownloads()
    }

    suspend fun commitDownloadLocationUpdate(
        videoId: String,
        fileUri: String,
        treeUri: String?,
        subfolderName: String?,
        playlistId: String?,
        playlistName: String?,
        fileName: String,
    ) = withContext(Dispatchers.IO) {
        dao.commitDownloadLocationUpdate(
            videoId = videoId,
            fileUri = fileUri,
            treeUri = treeUri,
            subfolderName = subfolderName,
            playlistId = playlistId,
            playlistName = playlistName,
            fileName = fileName,
        )
    }

    suspend fun deleteDownloadsByIds(videoIds: List<String>) = withContext(Dispatchers.IO) {
        if (videoIds.isNotEmpty()) dao.deleteDownloadsByIds(videoIds)
    }

    suspend fun deleteDownloadsForPlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        dao.deleteDownloadsForPlaylist(playlistId)
    }

    suspend fun markActiveDownloadsInterrupted(message: String) = withContext(Dispatchers.IO) {
        dao.markActiveDownloadsInterrupted(message)
    }
}
