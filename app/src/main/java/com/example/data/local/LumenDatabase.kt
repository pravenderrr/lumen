package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SubscriptionEntity::class,
        ChannelGroupEntity::class,
        ChannelGroupCrossRef::class,
        WatchHistoryEntity::class,
        LikedVideoEntity::class,
        WatchLaterEntity::class,
        DislikedVideoEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        DownloadEntity::class,
        SearchHistoryEntity::class,
        ChannelAffinityEntity::class,
        CachedFeedItemEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class LumenDatabase : RoomDatabase() {
    abstract fun dao(): LumenDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE channel_groups ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE playlists ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlists ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE watch_later ADD COLUMN position INTEGER NOT NULL DEFAULT -1")
            }
        }

        @Volatile
        private var instance: LumenDatabase? = null

        fun getInstance(context: Context): LumenDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LumenDatabase::class.java,
                    "lumen_local.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
