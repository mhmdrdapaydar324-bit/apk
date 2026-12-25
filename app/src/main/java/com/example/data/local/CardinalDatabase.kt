package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    CachedChatEntity::class,
    CachedMessageEntity::class,
    CachedFolderEntity::class,
    DraftEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
abstract class CardinalDatabase : RoomDatabase() {
  abstract fun chatCacheDao(): ChatCacheDao

  abstract fun messageCacheDao(): MessageCacheDao

  abstract fun folderCacheDao(): FolderCacheDao

  abstract fun draftDao(): DraftDao

  companion object {
    @Volatile private var instance: CardinalDatabase? = null

    fun getInstance(context: Context): CardinalDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                CardinalDatabase::class.java,
                "cardinal_cache.db",
              )
              .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { instance = it }
        }
  }
}
