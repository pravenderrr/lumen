package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LumenDao {
    // --- Subscriptions ---
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE ASC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllSubscriptions(): List<SubscriptionEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelId = :channelId)")
    fun observeIsSubscribed(channelId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelId = :channelId)")
    suspend fun isSubscribed(channelId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscription(entity: SubscriptionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubscriptionsIgnore(entities: List<SubscriptionEntity>)

    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun deleteSubscription(channelId: String)

    @Query("UPDATE subscriptions SET avatarUrl = :avatarUrl, subscriberCount = :subCount, lastRefreshedAt = :refreshedAt WHERE channelId = :channelId")
    suspend fun updateSubscriptionMeta(channelId: String, avatarUrl: String, subCount: Long, refreshedAt: Long)

    @Query("UPDATE subscriptions SET lastRefreshedAt = :refreshedAt WHERE channelId = :channelId")
    suspend fun markSubscriptionRefreshed(channelId: String, refreshedAt: Long)

    @Query("UPDATE subscriptions SET lastRefreshedAt = 0 WHERE channelId = :channelId")
    suspend fun markSubscriptionStale(channelId: String)

    // --- Channel Groups ---
    @Query("SELECT * FROM channel_groups ORDER BY isPinned DESC, sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeChannelGroups(): Flow<List<ChannelGroupEntity>>

    @Query("SELECT * FROM channel_groups ORDER BY isPinned DESC, sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllChannelGroups(): List<ChannelGroupEntity>

    @Query("SELECT * FROM channel_group_cross_ref")
    fun observeGroupCrossRefs(): Flow<List<ChannelGroupCrossRef>>

    @Query("SELECT * FROM channel_group_cross_ref")
    suspend fun getAllGroupCrossRefs(): List<ChannelGroupCrossRef>

    @Query("SELECT groupId FROM channel_group_cross_ref WHERE channelId = :channelId")
    suspend fun getGroupIdsForChannel(channelId: String): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChannelGroup(group: ChannelGroupEntity): Long

    @Query("UPDATE channel_groups SET name = :name WHERE groupId = :groupId")
    suspend fun renameChannelGroup(groupId: Long, name: String)

    @Query("DELETE FROM channel_groups WHERE groupId = :groupId")
    suspend fun deleteChannelGroup(groupId: Long)

    @Query("UPDATE channel_groups SET isPinned = :pinned WHERE groupId = :groupId")
    suspend fun setChannelGroupPinned(groupId: Long, pinned: Boolean)

    @Query("UPDATE channel_groups SET sortOrder = :sortOrder WHERE groupId = :groupId")
    suspend fun updateChannelGroupOrder(groupId: Long, sortOrder: Int)

    @Transaction
    suspend fun reorderChannelGroups(orderedGroupIds: List<Long>) {
        orderedGroupIds.forEachIndexed { idx, id ->
            updateChannelGroupOrder(id, idx)
        }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGroupCrossRef(ref: ChannelGroupCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGroupCrossRefs(refs: List<ChannelGroupCrossRef>)

    @Query("DELETE FROM channel_group_cross_ref WHERE channelId = :channelId")
    suspend fun clearGroupsForChannel(channelId: String)

    @Query("DELETE FROM channel_group_cross_ref WHERE groupId = :groupId")
    suspend fun clearMembersForGroup(groupId: Long)

    @Transaction
    suspend fun replaceGroupMembers(groupId: Long, channelIds: Set<String>) {
        clearMembersForGroup(groupId)
        if (channelIds.isNotEmpty()) {
            insertGroupCrossRefs(channelIds.map { ChannelGroupCrossRef(it, groupId) })
        }
    }

    @Transaction
    suspend fun replaceChannelGroups(channelId: String, groupIds: Set<Long>) {
        clearGroupsForChannel(channelId)
        if (groupIds.isNotEmpty()) {
            insertGroupCrossRefs(groupIds.map { ChannelGroupCrossRef(channelId, it) })
        }
    }

    /**
     * Safely creates a new group or edits an existing group's name and membership inside a single
     * Room @Transaction. NEVER uses OnConflictStrategy.REPLACE on edits so SQLite never deletes
     * and reinserts the parent row (which would trigger ON DELETE CASCADE or reset sortOrder/isPinned).
     */
    @Transaction
    suspend fun saveGroupWithMembers(
        groupId: Long?,
        name: String,
        channelIds: Set<String>,
    ): Long {
        val targetId = if (groupId != null) {
            renameChannelGroup(groupId, name)
            groupId
        } else {
            val inserted = insertChannelGroup(ChannelGroupEntity(name = name))
            if (inserted <= 0L) return -1L
            inserted
        }
        clearMembersForGroup(targetId)
        if (channelIds.isNotEmpty()) {
            insertGroupCrossRefs(channelIds.map { ChannelGroupCrossRef(it, targetId) })
        }
        return targetId
    }

    @Transaction
    suspend fun importSubscriptionsWithGroup(
        channels: List<SubscriptionEntity>,
        targetGroupId: Long?,
    ) {
        insertSubscriptionsIgnore(channels)
        if (targetGroupId != null && channels.isNotEmpty()) {
            insertGroupCrossRefs(channels.map { ChannelGroupCrossRef(it.channelId, targetGroupId) })
        }
    }

    // --- Subscription Feed Cache ---
    @Query("SELECT * FROM subscription_feed_cache ORDER BY publishedSortKey DESC, fetchedAt DESC LIMIT 200")
    fun observeSubscriptionFeed(): Flow<List<CachedFeedItemEntity>>

    @Query("SELECT * FROM subscription_feed_cache")
    suspend fun getAllSubscriptionFeedItems(): List<CachedFeedItemEntity>

    @Query("UPDATE subscription_feed_cache SET publishedSortKey = :sortKey WHERE videoId = :videoId")
    suspend fun updateFeedPublishedSortKey(videoId: String, sortKey: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeedItems(items: List<CachedFeedItemEntity>)

    @Query("DELETE FROM subscription_feed_cache WHERE channelId = :channelId")
    suspend fun deleteFeedItemsForChannel(channelId: String)

    @Query(
        "DELETE FROM subscription_feed_cache WHERE videoId NOT IN (" +
            "SELECT videoId FROM subscription_feed_cache " +
            "ORDER BY publishedSortKey DESC, fetchedAt DESC LIMIT :maxRows" +
            ") OR fetchedAt < :minFetchedAtMs",
    )
    suspend fun pruneSubscriptionFeedCache(maxRows: Int = 500, minFetchedAtMs: Long = 0L)

    // --- Watch History (deduplicated 1 row per videoId) ---
    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC LIMIT 200")
    fun observeWatchHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY watchedAt DESC")
    suspend fun getAllWatchHistory(): List<WatchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertHistoryIgnore(items: List<WatchHistoryEntity>)

    @Query("SELECT * FROM watch_history WHERE videoId = :videoId LIMIT 1")
    suspend fun getHistoryItem(videoId: String): WatchHistoryEntity?

    @Query("DELETE FROM watch_history WHERE videoId = :videoId")
    suspend fun deleteHistoryItem(videoId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryItem(entity: WatchHistoryEntity)

    @Transaction
    suspend fun upsertLatestHistory(entity: WatchHistoryEntity) {
        val existing = getHistoryItem(entity.videoId)
        val mergedPosition = if (entity.lastPositionMs > 0L) entity.lastPositionMs else (existing?.lastPositionMs ?: 0L)
        insertHistoryItem(entity.copy(lastPositionMs = mergedPosition))
    }

    @Query("DELETE FROM watch_history WHERE channelId = :channelId")
    suspend fun deleteHistoryForChannel(channelId: String)

    @Query("DELETE FROM watch_history WHERE watchedAt >= :minEpochMs")
    suspend fun deleteHistorySince(minEpochMs: Long)

    @Query("UPDATE watch_history SET lastPositionMs = :positionMs, watchedAt = :watchedAt WHERE videoId = :videoId")
    suspend fun updateHistoryPosition(videoId: String, positionMs: Long, watchedAt: Long)

    @Query("UPDATE watch_history SET lastPositionMs = 0")
    suspend fun clearAllHistoryPositions()

    // --- Liked Videos ---
    @Query("SELECT * FROM liked_videos ORDER BY likedAt DESC")
    fun observeLikedVideos(): Flow<List<LikedVideoEntity>>

    @Query("SELECT * FROM liked_videos ORDER BY likedAt DESC")
    suspend fun getAllLikedVideos(): List<LikedVideoEntity>

    @Query("SELECT DISTINCT channelId FROM liked_videos WHERE channelId != ''")
    suspend fun getLikedChannelIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLikedIgnore(items: List<LikedVideoEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM liked_videos WHERE videoId = :videoId)")
    fun observeIsLiked(videoId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_videos WHERE videoId = :videoId)")
    suspend fun isLiked(videoId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLikedVideo(entity: LikedVideoEntity)

    @Query("DELETE FROM liked_videos WHERE videoId = :videoId")
    suspend fun deleteLikedVideo(videoId: String)

    // --- Watch Later ---
    @Query("SELECT * FROM watch_later ORDER BY CASE WHEN position < 0 THEN 0 ELSE 1 END ASC, position ASC, addedAt DESC")
    fun observeWatchLater(): Flow<List<WatchLaterEntity>>

    @Query("SELECT * FROM watch_later ORDER BY CASE WHEN position < 0 THEN 0 ELSE 1 END ASC, position ASC, addedAt DESC")
    suspend fun getAllWatchLater(): List<WatchLaterEntity>

    @Query("SELECT * FROM watch_later WHERE videoId = :videoId LIMIT 1")
    suspend fun getWatchLaterItem(videoId: String): WatchLaterEntity?

    @Query("UPDATE watch_later SET position = :position WHERE videoId = :videoId")
    suspend fun updateWatchLaterPosition(videoId: String, position: Int)

    @Transaction
    suspend fun reorderWatchLater(orderedVideoIds: List<String>) {
        orderedVideoIds.forEachIndexed { idx, vid ->
            updateWatchLaterPosition(vid, idx)
        }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWatchLaterIgnore(items: List<WatchLaterEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM watch_later WHERE videoId = :videoId)")
    fun observeIsWatchLater(videoId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchLater(entity: WatchLaterEntity)

    @Query("DELETE FROM watch_later WHERE videoId = :videoId")
    suspend fun deleteWatchLater(videoId: String)

    @Query("SELECT * FROM liked_videos WHERE videoId = :videoId LIMIT 1")
    suspend fun getLikedVideo(videoId: String): LikedVideoEntity?

    // --- Dislikes ---
    @Query("SELECT videoId FROM disliked_videos")
    suspend fun getDislikedVideoIds(): List<String>

    @Query("SELECT videoId FROM disliked_videos")
    fun observeDislikedVideoIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM disliked_videos WHERE videoId = :videoId)")
    fun observeIsDisliked(videoId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM disliked_videos WHERE videoId = :videoId)")
    suspend fun isDisliked(videoId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDislike(entity: DislikedVideoEntity)

    @Query("DELETE FROM disliked_videos WHERE videoId = :videoId")
    suspend fun deleteDislike(videoId: String)

    // --- Playlists ---
    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_items ORDER BY playlistId ASC, position ASC")
    suspend fun getAllPlaylistItems(): List<PlaylistItemEntity>

    @Query("UPDATE playlists SET isPinned = :pinned WHERE playlistId = :playlistId")
    suspend fun setPlaylistPinned(playlistId: String, pinned: Boolean)

    @Query("UPDATE playlist_items SET position = :position WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun updatePlaylistItemPosition(playlistId: String, videoId: String, position: Int)

    @Transaction
    suspend fun reorderPlaylistItems(playlistId: String, orderedVideoIds: List<String>) {
        orderedVideoIds.forEachIndexed { idx, vid ->
            updatePlaylistItemPosition(playlistId, vid, idx)
        }
    }

    @Query("SELECT * FROM playlists WHERE playlistId = :playlistId LIMIT 1")
    fun observePlaylist(playlistId: String): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observePlaylistItems(playlistId: String): Flow<List<PlaylistItemEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistItems(playlistId: String): List<PlaylistItemEntity>

    @Query("SELECT COUNT(*) FROM playlist_items WHERE playlistId = :playlistId")
    fun observePlaylistItemCount(playlistId: String): Flow<Int>

    @Query("SELECT * FROM playlist_items")
    fun observeAllPlaylistItems(): Flow<List<PlaylistItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistItems(items: List<PlaylistItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun deletePlaylistItem(playlistId: String, videoId: String)

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistPosition(playlistId: String): Int

    @Transaction
    suspend fun addItemToPlaylist(playlistId: String, item: PlaylistItemEntity, thumbnailUrl: String) {
        val nextPos = getMaxPlaylistPosition(playlistId) + 1
        upsertPlaylistItem(item.copy(playlistId = playlistId, position = nextPos))
        updatePlaylistCoverIfEmpty(playlistId, thumbnailUrl, System.currentTimeMillis())
    }

    @Query("UPDATE playlists SET coverThumbnailUrl = CASE WHEN coverThumbnailUrl = '' THEN :thumb ELSE coverThumbnailUrl END, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updatePlaylistCoverIfEmpty(playlistId: String, thumb: String, updatedAt: Long)

    @Query("UPDATE playlists SET name = :name, description = :description, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updatePlaylistDetails(playlistId: String, name: String, description: String, updatedAt: Long)

    @Query("UPDATE playlists SET coverThumbnailUrl = :coverUrl, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updatePlaylistCover(playlistId: String, coverUrl: String, updatedAt: Long)

    @Query("SELECT * FROM playlists WHERE playlistId = :playlistId LIMIT 1")
    suspend fun getPlaylist(playlistId: String): PlaylistEntity?

    @Query("SELECT playlistId FROM playlist_items WHERE videoId = :videoId")
    fun observePlaylistIdsContainingVideo(videoId: String): Flow<List<String>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId AND videoId = :videoId LIMIT 1")
    suspend fun getPlaylistItem(playlistId: String, videoId: String): PlaylistItemEntity?

    @Transaction
    suspend fun duplicatePlaylist(sourcePlaylistId: String, newPlaylistId: String, newName: String) {
        val source = getPlaylist(sourcePlaylistId) ?: return
        val now = System.currentTimeMillis()
        upsertPlaylist(
            source.copy(
                playlistId = newPlaylistId,
                name = newName,
                url = "",
                isLocal = true,
                isPinned = false,
                createdAt = now,
                updatedAt = now,
            ),
        )
        val items = getPlaylistItems(sourcePlaylistId)
        if (items.isNotEmpty()) {
            upsertPlaylistItems(
                items.mapIndexed { idx, item ->
                    item.copy(playlistId = newPlaylistId, position = idx, addedAt = now)
                },
            )
        }
    }

    @Transaction
    suspend fun restorePlaylistItemAt(item: PlaylistItemEntity) {
        val current = getPlaylistItems(item.playlistId)
            .filterNot { it.videoId == item.videoId }
            .toMutableList()
        val insertIdx = item.position.coerceIn(0, current.size)
        current.add(insertIdx, item)
        upsertPlaylistItems(current.mapIndexed { idx, entry -> entry.copy(position = idx) })
    }

    @Transaction
    suspend fun movePlaylistItemToTop(playlistId: String, videoId: String) {
        val items = getPlaylistItems(playlistId).toMutableList()
        val idx = items.indexOfFirst { it.videoId == videoId }
        if (idx <= 0) return
        val item = items.removeAt(idx)
        items.add(0, item)
        items.forEachIndexed { i, it -> updatePlaylistItemPosition(playlistId, it.videoId, i) }
    }

    @Transaction
    suspend fun movePlaylistItemToBottom(playlistId: String, videoId: String) {
        val items = getPlaylistItems(playlistId).toMutableList()
        val idx = items.indexOfFirst { it.videoId == videoId }
        if (idx < 0 || idx >= items.lastIndex) return
        val item = items.removeAt(idx)
        items.add(item)
        items.forEachIndexed { i, it -> updatePlaylistItemPosition(playlistId, it.videoId, i) }
    }

    @Transaction
    suspend fun movePlaylistItemsToTop(playlistId: String, videoIds: Set<String>) {
        val items = getPlaylistItems(playlistId)
        val moved = items.filter { it.videoId in videoIds }
        val rest = items.filterNot { it.videoId in videoIds }
        (moved + rest).forEachIndexed { i, it -> updatePlaylistItemPosition(playlistId, it.videoId, i) }
    }

    @Transaction
    suspend fun movePlaylistItemsToBottom(playlistId: String, videoIds: Set<String>) {
        val items = getPlaylistItems(playlistId)
        val rest = items.filterNot { it.videoId in videoIds }
        val moved = items.filter { it.videoId in videoIds }
        (rest + moved).forEachIndexed { i, it -> updatePlaylistItemPosition(playlistId, it.videoId, i) }
    }

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearPlaylistItems(playlistId: String)

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun touchPlaylistUpdatedAt(playlistId: String, updatedAt: Long)

    @Transaction
    suspend fun addItemsToPlaylists(
        targetPlaylistIds: Set<String>,
        items: List<PlaylistItemEntity>,
    ): PlaylistBatchAddResult {
        if (targetPlaylistIds.isEmpty() || items.isEmpty()) {
            return PlaylistBatchAddResult(addedTotal = 0, skippedDuplicates = 0, targetPlaylistCount = 0)
        }
        val uniqueItems = items.distinctBy { it.videoId }
        val now = System.currentTimeMillis()
        var addedTotal = 0
        var skipped = 0
        for (targetId in targetPlaylistIds) {
            val existingIds = getPlaylistItems(targetId).map { it.videoId }.toSet()
            val toInsert = uniqueItems.filterNot { it.videoId in existingIds }
            skipped += uniqueItems.size - toInsert.size
            if (toInsert.isNotEmpty()) {
                val nextPos = getMaxPlaylistPosition(targetId) + 1
                upsertPlaylistItems(
                    toInsert.mapIndexed { idx, item ->
                        item.copy(playlistId = targetId, position = nextPos + idx, addedAt = now)
                    },
                )
                val firstThumb = toInsert.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty()
                updatePlaylistCoverIfEmpty(targetId, firstThumb, now)
                addedTotal += toInsert.size
            }
        }
        return PlaylistBatchAddResult(
            addedTotal = addedTotal,
            skippedDuplicates = skipped,
            targetPlaylistCount = targetPlaylistIds.size,
        )
    }

    @Transaction
    suspend fun moveItemsBetweenPlaylists(
        sourcePlaylistId: String,
        targetPlaylistIds: Set<String>,
        items: List<PlaylistItemEntity>,
    ): PlaylistMoveSnapshot {
        if (targetPlaylistIds.isEmpty() || items.isEmpty()) {
            return PlaylistMoveSnapshot(
                sourcePlaylistId = sourcePlaylistId,
                removedSourceItems = emptyList(),
                insertedTargetRefs = emptyList(),
                copiedCount = 0,
                targetPlaylistCount = 0,
            )
        }
        val uniqueItems = items.distinctBy { it.videoId }
        val movedVideoIds = uniqueItems.map { it.videoId }.toSet()
        val keepInSource = sourcePlaylistId in targetPlaylistIds
        val sourceItems = getPlaylistItems(sourcePlaylistId)
        val removedSourceItems = if (keepInSource) emptyList() else sourceItems.filter { it.videoId in movedVideoIds }
        val now = System.currentTimeMillis()
        val insertedRefs = mutableListOf<InsertedPlaylistItemRef>()

        for (targetId in targetPlaylistIds) {
            if (targetId == sourcePlaylistId) continue
            val existingIds = getPlaylistItems(targetId).map { it.videoId }.toSet()
            val toInsert = uniqueItems.filterNot { it.videoId in existingIds }
            if (toInsert.isNotEmpty()) {
                val nextPos = getMaxPlaylistPosition(targetId) + 1
                upsertPlaylistItems(
                    toInsert.mapIndexed { idx, item ->
                        item.copy(playlistId = targetId, position = nextPos + idx, addedAt = now)
                    },
                )
                val firstThumb = toInsert.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty()
                updatePlaylistCoverIfEmpty(targetId, firstThumb, now)
                toInsert.forEach { insertedRefs += InsertedPlaylistItemRef(targetId, it.videoId) }
            }
        }

        if (!keepInSource && removedSourceItems.isNotEmpty()) {
            removedSourceItems.forEach { deletePlaylistItem(sourcePlaylistId, it.videoId) }
            val remaining = getPlaylistItems(sourcePlaylistId)
            remaining.forEachIndexed { idx, entry ->
                if (entry.position != idx) {
                    updatePlaylistItemPosition(sourcePlaylistId, entry.videoId, idx)
                }
            }
            touchPlaylistUpdatedAt(sourcePlaylistId, now)
        }

        return PlaylistMoveSnapshot(
            sourcePlaylistId = sourcePlaylistId,
            removedSourceItems = removedSourceItems,
            insertedTargetRefs = insertedRefs,
            copiedCount = insertedRefs.size,
            targetPlaylistCount = targetPlaylistIds.size,
        )
    }

    @Transaction
    suspend fun restoreMoveSnapshot(snapshot: PlaylistMoveSnapshot) {
        val now = System.currentTimeMillis()
        val affectedTargets = snapshot.insertedTargetRefs.map { it.playlistId }.toSet()
        snapshot.insertedTargetRefs.forEach { ref ->
            deletePlaylistItem(ref.playlistId, ref.videoId)
        }
        affectedTargets.forEach { targetId ->
            val remaining = getPlaylistItems(targetId)
            remaining.forEachIndexed { idx, entry ->
                if (entry.position != idx) {
                    updatePlaylistItemPosition(targetId, entry.videoId, idx)
                }
            }
            touchPlaylistUpdatedAt(targetId, now)
        }
        if (snapshot.removedSourceItems.isNotEmpty()) {
            val restoredIds = snapshot.removedSourceItems.map { it.videoId }.toSet()
            val current = getPlaylistItems(snapshot.sourcePlaylistId)
                .filterNot { it.videoId in restoredIds }
                .toMutableList()
            snapshot.removedSourceItems
                .sortedBy { it.position }
                .forEach { item ->
                    val insertIdx = item.position.coerceIn(0, current.size)
                    current.add(insertIdx, item)
                }
            upsertPlaylistItems(current.mapIndexed { idx, entry -> entry.copy(position = idx) })
            touchPlaylistUpdatedAt(snapshot.sourcePlaylistId, now)
        }
    }

    @Transaction
    suspend fun removeDuplicateItemsFromPlaylist(playlistId: String): Int {
        val items = getPlaylistItems(playlistId)
        val unique = items.distinctBy { it.videoId }
        val removedCount = items.size - unique.size
        val needsCompact = unique.indices.any { unique[it].position != it }
        if (removedCount > 0) {
            clearPlaylistItems(playlistId)
            upsertPlaylistItems(unique.mapIndexed { idx, entry -> entry.copy(position = idx) })
            touchPlaylistUpdatedAt(playlistId, System.currentTimeMillis())
        } else if (needsCompact) {
            unique.forEachIndexed { idx, entry ->
                if (entry.position != idx) {
                    updatePlaylistItemPosition(playlistId, entry.videoId, idx)
                }
            }
            touchPlaylistUpdatedAt(playlistId, System.currentTimeMillis())
        }
        return removedCount
    }

    @Transaction
    suspend fun mergePlaylists(
        sourcePlaylistIds: Set<String>,
        targetPlaylistId: String,
        deleteSources: Boolean = false,
    ): Int {
        val distinctSources = sourcePlaylistIds.filterNot { it == targetPlaylistId }
        if (distinctSources.isEmpty()) return 0
        val collected = mutableListOf<PlaylistItemEntity>()
        distinctSources.forEach { srcId ->
            collected += getPlaylistItems(srcId)
        }
        val result = addItemsToPlaylists(setOf(targetPlaylistId), collected)
        if (deleteSources) {
            distinctSources.forEach { deletePlaylist(it) }
        }
        return result.addedTotal
    }

    // --- Downloads ---
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY completedAt DESC")
    fun observeCompletedDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE videoId = :videoId LIMIT 1")
    fun observeDownload(videoId: String): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE videoId = :videoId LIMIT 1")
    suspend fun getDownload(videoId: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE playlistId = :playlistId ORDER BY createdAt ASC")
    suspend fun getDownloadsForPlaylist(playlistId: String): List<DownloadEntity>

    @Query("SELECT COUNT(*) FROM downloads WHERE treeUri = :treeUri")
    suspend fun countDownloadsUsingTreeUri(treeUri: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(entity: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, progress = :progress, downloadedBytes = :downloaded, totalBytes = :total, qualityLabel = :quality, errorMessage = :error WHERE videoId = :videoId")
    suspend fun updateDownloadProgress(
        videoId: String,
        status: String,
        progress: Float,
        downloaded: Long,
        total: Long,
        quality: String,
        error: String? = null,
    )

    @Query("UPDATE downloads SET status = 'FAILED', errorMessage = :error WHERE status IN ('QUEUED', 'DOWNLOADING', 'MUXING')")
    suspend fun markActiveDownloadsInterrupted(error: String)

    @Query("DELETE FROM downloads WHERE videoId = :videoId")
    suspend fun deleteDownload(videoId: String)

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    suspend fun getAllDownloads(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED' ORDER BY completedAt DESC")
    suspend fun getCompletedDownloads(): List<DownloadEntity>

    @Query(
        "UPDATE downloads SET fileUri = :fileUri, treeUri = :treeUri, subfolderName = :subfolderName, " +
            "playlistId = :playlistId, playlistName = :playlistName, fileName = :fileName " +
            "WHERE videoId = :videoId",
    )
    suspend fun updateDownloadLocationRaw(
        videoId: String,
        fileUri: String,
        treeUri: String?,
        subfolderName: String?,
        playlistId: String?,
        playlistName: String?,
        fileName: String,
    )

    @Transaction
    suspend fun commitDownloadLocationUpdate(
        videoId: String,
        fileUri: String,
        treeUri: String?,
        subfolderName: String?,
        playlistId: String?,
        playlistName: String?,
        fileName: String,
    ) {
        updateDownloadLocationRaw(
            videoId = videoId,
            fileUri = fileUri,
            treeUri = treeUri,
            subfolderName = subfolderName,
            playlistId = playlistId,
            playlistName = playlistName,
            fileName = fileName,
        )
    }

    @Query("DELETE FROM downloads WHERE videoId IN (:videoIds)")
    suspend fun deleteDownloadsByIds(videoIds: List<String>)

    @Query("DELETE FROM downloads WHERE playlistId = :playlistId")
    suspend fun deleteDownloadsForPlaylist(playlistId: String)

    // --- Search History ---
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 20")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC")
    suspend fun getAllSearchHistory(): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSearchHistoryIgnore(items: List<SearchHistoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQuery(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    // --- Channel Affinity ---
    @Query("SELECT * FROM channel_affinity ORDER BY score DESC LIMIT 50")
    suspend fun getTopAffinities(): List<ChannelAffinityEntity>

    @Query("SELECT * FROM channel_affinity WHERE channelId = :channelId LIMIT 1")
    suspend fun getAffinity(channelId: String): ChannelAffinityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAffinity(entity: ChannelAffinityEntity)

    @Transaction
    suspend fun bumpAffinity(channelId: String, channelName: String, delta: Float) {
        if (channelId.isBlank()) return
        val existing = getAffinity(channelId)
        val newScore = ((existing?.score ?: 0f) + delta).coerceIn(0f, 100f)
        upsertAffinity(ChannelAffinityEntity(channelId, channelName, newScore, System.currentTimeMillis()))
    }

    // --- Selective Clear History (strictly preserves Subscriptions, Groups, Playlists, Watch Later, Likes, Downloads) ---
    @Query("DELETE FROM watch_history")
    suspend fun clearWatchHistory()

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query("DELETE FROM channel_affinity")
    suspend fun clearChannelAffinity()

    @Transaction
    suspend fun clearHistorySelectively(minEpochMs: Long? = null, clearAffinity: Boolean = true) {
        if (minEpochMs == null || minEpochMs <= 0L) {
            clearWatchHistory()
            clearSearchHistory()
        } else {
            deleteHistorySince(minEpochMs)
        }
        if (clearAffinity) {
            clearChannelAffinity()
        }
    }
}

data class InsertedPlaylistItemRef(
    val playlistId: String,
    val videoId: String,
)

data class PlaylistMoveSnapshot(
    val sourcePlaylistId: String,
    val removedSourceItems: List<PlaylistItemEntity>,
    val insertedTargetRefs: List<InsertedPlaylistItemRef>,
    val copiedCount: Int,
    val targetPlaylistCount: Int,
)

data class PlaylistBatchAddResult(
    val addedTotal: Int,
    val skippedDuplicates: Int,
    val targetPlaylistCount: Int,
)

