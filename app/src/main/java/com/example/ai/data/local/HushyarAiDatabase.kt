package com.example.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    AiCharacterEntity::class,
    AiChatEntity::class,
    AiMessageEntity::class,
    AiTranslationCacheEntity::class,
    AiSearchCacheEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class HushyarAiDatabase : RoomDatabase() {
  abstract fun dao(): HushyarDao

  companion object {
    const val DB_NAME = "hushyar_ai.db"

    @Volatile private var instance: HushyarAiDatabase? = null

    fun getInstance(context: Context): HushyarAiDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          HushyarAiDatabase::class.java,
          DB_NAME,
        )
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { instance = it }
      }
    }
  }
}
