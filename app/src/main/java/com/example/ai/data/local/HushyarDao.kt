package com.example.ai.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface HushyarDao {

  // --- Characters ---

  @Query("SELECT * FROM ai_characters ORDER BY COALESCE(lastOpenedAt, 0) DESC, totalChatCnt DESC")
  fun observeAllCharacters(): Flow<List<AiCharacterEntity>>

  @Query("SELECT * FROM ai_characters WHERE isFavorite = 1 ORDER BY COALESCE(lastOpenedAt, 0) DESC, totalChatCnt DESC")
  fun observeFavoriteCharacters(): Flow<List<AiCharacterEntity>>

  @Query("SELECT * FROM ai_characters ORDER BY COALESCE(lastOpenedAt, 0) DESC, totalChatCnt DESC")
  suspend fun getAllCharacters(): List<AiCharacterEntity>

  @Query("SELECT * FROM ai_characters WHERE secretSceneId = :id LIMIT 1")
  suspend fun getCharacterById(id: String): AiCharacterEntity?

  @Query("SELECT * FROM ai_characters WHERE secretSceneId = :id LIMIT 1")
  fun observeCharacterById(id: String): Flow<AiCharacterEntity?>

  @Query("SELECT * FROM ai_characters WHERE secretSceneId IN (:ids)")
  suspend fun getCharactersByIds(ids: List<String>): List<AiCharacterEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCharactersInternal(characters: List<AiCharacterEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCharacterInternal(character: AiCharacterEntity)

  @Query("UPDATE ai_characters SET isFavorite = :favorite WHERE secretSceneId = :id")
  suspend fun setFavorite(id: String, favorite: Boolean)

  @Query("UPDATE ai_characters SET lastOpenedAt = :timestamp WHERE secretSceneId = :id")
  suspend fun setLastOpenedAt(id: String, timestamp: Long)

  @Query("UPDATE ai_characters SET briefFa = :briefFa WHERE secretSceneId = :id")
  suspend fun updateBriefFa(id: String, briefFa: String)

  @Query("UPDATE ai_characters SET speechTextFa = :speechTextFa WHERE secretSceneId = :id")
  suspend fun updateSpeechTextFa(id: String, speechTextFa: String)

  @Transaction
  suspend fun mergeAndUpsertCharacter(incoming: AiCharacterEntity): AiCharacterEntity {
    val existing = getCharacterById(incoming.secretSceneId)
    val merged =
      if (existing == null) {
        incoming
      } else {
        existing.copy(
          sceneName = incoming.sceneName.ifBlank { existing.sceneName },
          oriSceneName = incoming.oriSceneName?.takeIf { it.isNotBlank() } ?: existing.oriSceneName,
          brief = incoming.brief?.takeIf { it.isNotBlank() } ?: existing.brief,
          briefFa =
            if (!incoming.briefFa.isNullOrBlank()) incoming.briefFa
            else if (incoming.brief.isNullOrBlank() || incoming.brief == existing.brief) existing.briefFa
            else null,
          avatarUrl = incoming.avatarUrl?.takeIf { it.isNotBlank() } ?: existing.avatarUrl,
          coverUrl = incoming.coverUrl?.takeIf { it.isNotBlank() } ?: existing.coverUrl,
          chatBgUrl = incoming.chatBgUrl?.takeIf { it.isNotBlank() } ?: existing.chatBgUrl,
          speechText = incoming.speechText?.takeIf { it.isNotBlank() } ?: existing.speechText,
          speechTextFa =
            if (!incoming.speechTextFa.isNullOrBlank()) incoming.speechTextFa
            else if (incoming.speechText.isNullOrBlank() || incoming.speechText == existing.speechText) existing.speechTextFa
            else null,
          tagsJson = if (incoming.tagsJson.isNotBlank() && incoming.tagsJson != "[]") incoming.tagsJson else existing.tagsJson,
          totalChatCnt = maxOf(incoming.totalChatCnt, existing.totalChatCnt),
          followedCnt = maxOf(incoming.followedCnt, existing.followedCnt),
          currentChatStyleId = if (incoming.currentChatStyleId > 0) incoming.currentChatStyleId else existing.currentChatStyleId,
          isFavorite = existing.isFavorite || incoming.isFavorite,
          lastOpenedAt = incoming.lastOpenedAt ?: existing.lastOpenedAt,
        )
      }
    upsertCharacterInternal(merged)
    return merged
  }

  @Transaction
  suspend fun mergeAndUpsertCharacters(incomingList: List<AiCharacterEntity>) {
    if (incomingList.isEmpty()) return
    val existingMap = getCharactersByIds(incomingList.map { it.secretSceneId }).associateBy { it.secretSceneId }
    val mergedList =
      incomingList.map { incoming ->
        val existing = existingMap[incoming.secretSceneId] ?: return@map incoming
        existing.copy(
          sceneName = incoming.sceneName.ifBlank { existing.sceneName },
          oriSceneName = incoming.oriSceneName?.takeIf { it.isNotBlank() } ?: existing.oriSceneName,
          brief = incoming.brief?.takeIf { it.isNotBlank() } ?: existing.brief,
          briefFa =
            if (!incoming.briefFa.isNullOrBlank()) incoming.briefFa
            else if (incoming.brief.isNullOrBlank() || incoming.brief == existing.brief) existing.briefFa
            else null,
          avatarUrl = incoming.avatarUrl?.takeIf { it.isNotBlank() } ?: existing.avatarUrl,
          coverUrl = incoming.coverUrl?.takeIf { it.isNotBlank() } ?: existing.coverUrl,
          chatBgUrl = incoming.chatBgUrl?.takeIf { it.isNotBlank() } ?: existing.chatBgUrl,
          speechText = incoming.speechText?.takeIf { it.isNotBlank() } ?: existing.speechText,
          speechTextFa =
            if (!incoming.speechTextFa.isNullOrBlank()) incoming.speechTextFa
            else if (incoming.speechText.isNullOrBlank() || incoming.speechText == existing.speechText) existing.speechTextFa
            else null,
          tagsJson = if (incoming.tagsJson.isNotBlank() && incoming.tagsJson != "[]") incoming.tagsJson else existing.tagsJson,
          totalChatCnt = maxOf(incoming.totalChatCnt, existing.totalChatCnt),
          followedCnt = maxOf(incoming.followedCnt, existing.followedCnt),
          currentChatStyleId = if (incoming.currentChatStyleId > 0) incoming.currentChatStyleId else existing.currentChatStyleId,
          isFavorite = existing.isFavorite || incoming.isFavorite,
          lastOpenedAt = incoming.lastOpenedAt ?: existing.lastOpenedAt,
        )
      }
    upsertCharactersInternal(mergedList)
  }

  // --- Chats ---

  @Query("SELECT * FROM ai_chats ORDER BY updatedAt DESC")
  fun observeChats(): Flow<List<AiChatEntity>>

  @Query("SELECT * FROM ai_chats ORDER BY updatedAt DESC")
  suspend fun getAllChats(): List<AiChatEntity>

  @Query("SELECT COUNT(*) FROM ai_chats")
  fun observeChatsCount(): Flow<Int>

  @Query("SELECT * FROM ai_chats WHERE id = :chatId LIMIT 1")
  suspend fun getChatById(chatId: String): AiChatEntity?

  @Query("SELECT * FROM ai_chats WHERE id = :chatId LIMIT 1")
  fun observeChatById(chatId: String): Flow<AiChatEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChat(chat: AiChatEntity)

  @Query("UPDATE ai_chats SET conversationLang = :lang WHERE id = :chatId")
  suspend fun updateConversationLang(chatId: String, lang: String)

  @Query("UPDATE ai_chats SET lastMessagePreview = :preview, updatedAt = :updatedAt WHERE id = :chatId")
  suspend fun updateChatPreview(chatId: String, preview: String?, updatedAt: Long)

  @Query("DELETE FROM ai_chats WHERE id = :chatId")
  suspend fun deleteChatRow(chatId: String)

  @Query("DELETE FROM ai_chats")
  suspend fun deleteAllChatsRows()

  // --- Messages ---

  @Query("SELECT * FROM ai_messages WHERE chatId = :chatId AND isDeleted = 0 ORDER BY createdAt ASC, id ASC")
  fun observeMessages(chatId: String): Flow<List<AiMessageEntity>>

  @Query("SELECT * FROM ai_messages WHERE chatId = :chatId AND isDeleted = 0 ORDER BY createdAt ASC, id ASC")
  suspend fun getActiveMessages(chatId: String): List<AiMessageEntity>

  @Query("SELECT * FROM ai_messages WHERE id = :messageId LIMIT 1")
  suspend fun getMessageById(messageId: Long): AiMessageEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMessage(message: AiMessageEntity): Long

  @Query(
    """
    UPDATE ai_messages
    SET textShown = :textShown,
        textRaw = :textRaw,
        langRaw = :langRaw,
        isIncomplete = :isIncomplete,
        translationFailed = :translationFailed
    WHERE id = :messageId
    """,
  )
  suspend fun updateMessageContent(
    messageId: Long,
    textShown: String,
    textRaw: String?,
    langRaw: String?,
    isIncomplete: Boolean,
    translationFailed: Boolean,
  )

  @Query("UPDATE ai_messages SET isDeleted = 1 WHERE id IN (:ids)")
  suspend fun softDeleteMessagesByIds(ids: List<Long>)

  @Query("DELETE FROM ai_messages WHERE chatId = :chatId")
  suspend fun deleteMessagesForChat(chatId: String)

  @Query("DELETE FROM ai_messages")
  suspend fun deleteAllMessages()

  @Transaction
  suspend fun deleteChatPreservingCharacter(chatId: String) {
    deleteMessagesForChat(chatId)
    deleteChatRow(chatId)
  }

  @Transaction
  suspend fun deleteAllChatsPreservingCharacters() {
    deleteAllMessages()
    deleteAllChatsRows()
  }

  /**
   * Paired soft deletion rule:
   * - Deleting a `user` message also deletes the immediately following `bot` message.
   * - Deleting a `bot` message deletes only itself.
   */
  @Transaction
  suspend fun softDeleteMessagePaired(chatId: String, messageId: Long): Int {
    val messages = getActiveMessages(chatId)
    val index = messages.indexOfFirst { it.id == messageId }
    if (index < 0) return 0
    val target = messages[index]
    val idsToDelete = mutableListOf(target.id)
    if (target.role == "user" && index + 1 < messages.size) {
      val next = messages[index + 1]
      if (next.role == "bot") {
        idsToDelete.add(next.id)
      }
    }
    softDeleteMessagesByIds(idsToDelete)
    val remaining = getActiveMessages(chatId)
    val lastPreview = remaining.lastOrNull()?.textShown?.take(60)
    updateChatPreview(chatId, lastPreview, System.currentTimeMillis())
    return idsToDelete.size
  }

  // --- Translation Cache ---

  @Query("SELECT * FROM ai_translation_cache WHERE cacheKey = :cacheKey LIMIT 1")
  suspend fun getTranslationCache(cacheKey: String): AiTranslationCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun putTranslationCache(entry: AiTranslationCacheEntity)

  // --- Search Cache ---

  @Query("SELECT * FROM ai_search_cache WHERE queryKey = :queryKey LIMIT 1")
  suspend fun getSearchCache(queryKey: String): AiSearchCacheEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun putSearchCache(entry: AiSearchCacheEntity)

  @Query("DELETE FROM ai_search_cache WHERE cachedAt < :cutoffMs")
  suspend fun pruneExpiredSearchCache(cutoffMs: Long)
}
