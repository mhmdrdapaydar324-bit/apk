package com.example.ai.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "ai_characters")
data class AiCharacterEntity(
  @PrimaryKey val secretSceneId: String,
  val sceneName: String,
  val oriSceneName: String? = null,
  val brief: String? = null,
  val briefFa: String? = null,
  val avatarUrl: String? = null,
  val coverUrl: String? = null,
  val chatBgUrl: String? = null,
  val speechText: String? = null,
  val speechTextFa: String? = null,
  val tagsJson: String = "[]",
  val totalChatCnt: Int = 0,
  val followedCnt: Int = 0,
  val currentChatStyleId: Int = 1,
  val isFavorite: Boolean = false,
  val lastOpenedAt: Long? = null,
)

@Entity(tableName = "ai_chats")
data class AiChatEntity(
  @PrimaryKey val id: String,
  val characterId: String,
  val conversationLang: String = "en",
  val lastMessagePreview: String? = null,
  val updatedAt: Long,
  val createdAt: Long,
)

@Entity(
  tableName = "ai_messages",
  indices = [Index(value = ["chatId"])],
)
data class AiMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val chatId: String,
  val role: String, // "user" | "bot" | "system"
  val textShown: String,
  val textRaw: String? = null,
  val textSent: String? = null,
  val langRaw: String? = null,
  val isIncomplete: Boolean = false,
  val translationFailed: Boolean = false,
  val createdAt: Long,
  val isDeleted: Boolean = false,
)

@Entity(tableName = "ai_translation_cache")
data class AiTranslationCacheEntity(
  @PrimaryKey val cacheKey: String,
  val translatedText: String,
  val createdAt: Long,
)

@Entity(tableName = "ai_search_cache")
data class AiSearchCacheEntity(
  @PrimaryKey val queryKey: String,
  val resultIdsJson: String,
  val cachedAt: Long,
)

data class AiChatListItem(
  val chat: AiChatEntity,
  val character: AiCharacterEntity?,
)
