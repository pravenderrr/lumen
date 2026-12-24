package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "subscriptions",
    indices = [
        Index(value = ["name"]),
        Index(value = ["subscribedAt"]),
        Index(value = ["lastRefreshedAt"]),
    ],
)
data class SubscriptionEntity(
    @PrimaryKey val channelId: String,
    val url: String,
    val name: String,
    val avatarUrl: String = "",
    val subscriberCount: Long = -1L,
    val subscribedAt: Long = System.currentTimeMillis(),
    val lastRefreshedAt: Long = 0L,
)

@Entity(
    tableName = "channel_groups",
    indices = [Index(value = ["name"], unique = true)],
)
data class ChannelGroupEntity(
    @PrimaryKey(autoGenerate = true) val groupId: Long = 0L,
    val name: String,
    val sortOrder: Int = 0,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "channel_group_cross_ref",
    primaryKeys = ["channelId", "groupId"],
    foreignKeys = [
        ForeignKey(
            entity = SubscriptionEntity::class,
            parentColumns = ["channelId"],
            childColumns = ["channelId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ChannelGroupEntity::class,
            parentColumns = ["groupId"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["channelId"]),
    ],
)
data class ChannelGroupCrossRef(
    val channelId: String,
    val groupId: Long,
)

@Entity(
    tableName = "watch_history",
    indices = [
        Index(value = ["watchedAt"]),
        Index(value = ["channelId"]),
    ],
)
data class WatchHistoryEntity(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val lastPositionMs: Long,
    val watchedAt: Long,
    val viewCount: Long = -1L,
    val uploadDateText: String = "",
)

@Entity(
    tableName = "liked_videos",
    indices = [Index(value = ["likedAt"])],
)
data class LikedVideoEntity(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val likedAt: Long = System.currentTimeMillis(),
    val viewCount: Long = -1L,
    val uploadDateText: String = "",
)

@Entity(
    tableName = "watch_later",
    indices = [Index(value = ["addedAt"])],
)
data class WatchLaterEntity(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val addedAt: Long = System.currentTimeMillis(),
    val viewCount: Long = -1L,
    val uploadDateText: String = "",
    val position: Int = -1,
)

@Entity(
    tableName = "disliked_videos",
    indices = [Index(value = ["createdAt"])],
)
data class DislikedVideoEntity(
    @PrimaryKey val videoId: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlists",
    indices = [Index(value = ["updatedAt"])],
)
data class PlaylistEntity(
    @PrimaryKey val playlistId: String,
    val name: String,
    val url: String = "",
    val uploaderName: String = "",
    val description: String = "",
    val coverThumbnailUrl: String = "",
    val isLocal: Boolean = true,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "videoId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["playlistId"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlistId", "position"]),
        Index(value = ["videoId"]),
    ],
)
data class PlaylistItemEntity(
    val playlistId: String,
    val videoId: String,
    val position: Int,
    val url: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["status"]),
        Index(value = ["playlistId"]),
        Index(value = ["createdAt"]),
    ],
)
data class DownloadEntity(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val durationSeconds: Long,
    val thumbnailUrl: String,
    val localThumbnailPath: String? = null,
    val fileUri: String? = null,
    val treeUri: String? = null,
    val subfolderName: String? = null,
    val playlistId: String? = null,
    val playlistName: String? = null,
    val fileName: String = "",
    val qualityLabel: String = "",
    val isAudioOnly: Boolean = false,
    val status: String = "QUEUED",
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["searchedAt"])],
)
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "channel_affinity",
    indices = [Index(value = ["score"])],
)
data class ChannelAffinityEntity(
    @PrimaryKey val channelId: String,
    val channelName: String,
    val score: Float = 0f,
    val lastInteractedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "subscription_feed_cache",
    indices = [
        Index(value = ["channelId"]),
        Index(value = ["fetchedAt"]),
    ],
)
data class CachedFeedItemEntity(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelId: String,
    val channelUrl: String,
    val channelAvatarUrl: String,
    val thumbnailUrl: String,
    val durationSeconds: Long,
    val viewCount: Long,
    val uploadDateText: String,
    val publishedSortKey: Long,
    val isShort: Boolean,
    val fetchedAt: Long = System.currentTimeMillis(),
)
