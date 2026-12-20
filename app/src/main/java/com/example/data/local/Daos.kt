package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatCacheDao {
  @Query("SELECT * FROM cached_chats WHERE ownerUserId = :ownerUserId ORDER BY sortTimestamp DESC")
  fun observeChats(ownerUserId: Long): Flow<List<CachedChatEntity>>

  @Query("SELECT * FROM cached_chats WHERE ownerUserId = :ownerUserId AND chatId = :chatId LIMIT 1")
  suspend fun getChat(ownerUserId: Long, chatId: Long): CachedChatEntity?

  @Query("SELECT * FROM cached_chats WHERE ownerUserId = :ownerUserId")
  suspend fun getAllChatsForUser(ownerUserId: Long): List<CachedChatEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertChats(chats: List<CachedChatEntity>)

  @Query("UPDATE cached_chats SET lastSyncTime = :syncTime WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
  suspend fun updateChatSyncTime(ownerUserId: Long, chatId: Long, syncTime: String?)

  @Query("DELETE FROM cached_chats WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
  suspend fun deleteChat(ownerUserId: Long, chatId: Long)

  @Query("DELETE FROM cached_chats WHERE ownerUserId = :ownerUserId AND chatId IN (:chatIds)")
  suspend fun deleteChatsByIds(ownerUserId: Long, chatIds: List<Long>)

  @Query("DELETE FROM cached_chats WHERE ownerUserId = :ownerUserId")
  suspend fun deleteAllChatsForUser(ownerUserId: Long)
}

@Dao
interface MessageCacheDao {
  @Query(
    "SELECT * FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId ORDER BY messageId DESC"
  )
  fun observeMessages(ownerUserId: Long, chatId: Long): Flow<List<CachedMessageEntity>>

  @Query(
    "SELECT * FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId ORDER BY messageId DESC LIMIT :limit"
  )
  suspend fun getLatestMessages(
    ownerUserId: Long,
    chatId: Long,
    limit: Int,
  ): List<CachedMessageEntity>

  @Query(
    "SELECT COALESCE(MAX(messageId), 0) FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId"
  )
  suspend fun getMaxMessageId(ownerUserId: Long, chatId: Long): Long

  @Query(
    "SELECT COUNT(*) FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId"
  )
  suspend fun getMessageCount(ownerUserId: Long, chatId: Long): Int

  @Query(
    "SELECT * FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId AND messageId IN (:messageIds)"
  )
  suspend fun getMessagesByIds(
    ownerUserId: Long,
    chatId: Long,
    messageIds: List<Long>,
  ): List<CachedMessageEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMessages(messages: List<CachedMessageEntity>)

  @Query(
    "DELETE FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId AND messageId <= :clearedBeforeId"
  )
  suspend fun deleteClearedMessages(ownerUserId: Long, chatId: Long, clearedBeforeId: Long)

  @Query("DELETE FROM cached_messages WHERE ownerUserId = :ownerUserId AND messageId = :messageId")
  suspend fun deleteMessageById(ownerUserId: Long, messageId: Long)

  @Query("DELETE FROM cached_messages WHERE ownerUserId = :ownerUserId AND messageId IN (:messageIds)")
  suspend fun deleteMessagesByIds(ownerUserId: Long, messageIds: List<Long>)

  @Query(
    "DELETE FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId AND messageId IN (:messageIds)"
  )
  suspend fun deleteMessagesInChatByIds(ownerUserId: Long, chatId: Long, messageIds: List<Long>)

  @Query("DELETE FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
  suspend fun deleteMessagesForChat(ownerUserId: Long, chatId: Long)

  @Query(
    """
        DELETE FROM cached_messages
        WHERE ownerUserId = :ownerUserId AND chatId = :chatId
          AND messageId NOT IN (
            SELECT messageId FROM cached_messages
            WHERE ownerUserId = :ownerUserId AND chatId = :chatId
            ORDER BY messageId DESC
            LIMIT :keepLimit
          )
    """
  )
  suspend fun trimMessagesToLimit(ownerUserId: Long, chatId: Long, keepLimit: Int)

  @Query("DELETE FROM cached_messages WHERE ownerUserId = :ownerUserId")
  suspend fun deleteAllMessagesForUser(ownerUserId: Long)

  @Query(
    "SELECT COALESCE(MIN(messageId), 0) FROM cached_messages WHERE ownerUserId = :ownerUserId AND chatId = :chatId"
  )
  suspend fun getMinMessageId(ownerUserId: Long, chatId: Long): Long
}

@Dao
interface FolderCacheDao {
  @Query("SELECT * FROM cached_folders WHERE ownerUserId = :ownerUserId ORDER BY sortOrder ASC, folderId ASC")
  fun observeFolders(ownerUserId: Long): Flow<List<CachedFolderEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFolders(folders: List<CachedFolderEntity>)

  @Query("DELETE FROM cached_folders WHERE ownerUserId = :ownerUserId AND folderId = :folderId")
  suspend fun deleteFolder(ownerUserId: Long, folderId: Long)

  @Query("DELETE FROM cached_folders WHERE ownerUserId = :ownerUserId")
  suspend fun deleteAllFoldersForUser(ownerUserId: Long)
}

@Dao
interface DraftDao {
  @Query("SELECT * FROM chat_drafts WHERE ownerUserId = :ownerUserId")
  fun observeDrafts(ownerUserId: Long): Flow<List<DraftEntity>>

  @Query("SELECT text FROM chat_drafts WHERE ownerUserId = :ownerUserId AND chatId = :chatId LIMIT 1")
  suspend fun getDraftText(ownerUserId: Long, chatId: Long): String?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDraft(draft: DraftEntity)

  @Query("DELETE FROM chat_drafts WHERE ownerUserId = :ownerUserId AND chatId = :chatId")
  suspend fun deleteDraft(ownerUserId: Long, chatId: Long)

  @Query("DELETE FROM chat_drafts WHERE ownerUserId = :ownerUserId")
  suspend fun deleteAllDraftsForUser(ownerUserId: Long)
}

