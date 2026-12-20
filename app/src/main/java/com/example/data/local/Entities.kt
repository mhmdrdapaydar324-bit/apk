package com.example.data.local

import androidx.room.Entity
import androidx.room.Index

@Entity(
  tableName = "cached_chats",
  primaryKeys = ["ownerUserId", "chatId"],
  indices = [Index(value = ["ownerUserId", "sortTimestamp"])],
)
data class CachedChatEntity(
  val ownerUserId: Long,
  val chatId: Long,
  val chatJson: String,
  val sortTimestamp: String,
  val lastSyncTime: String? = null,
)

@Entity(
  tableName = "cached_messages",
  primaryKeys = ["ownerUserId", "messageId"],
  indices = [Index(value = ["ownerUserId", "chatId", "messageId"])],
)
data class CachedMessageEntity(
  val ownerUserId: Long,
  val chatId: Long,
  val messageId: Long,
  val messageJson: String,
)

@Entity(
  tableName = "cached_folders",
  primaryKeys = ["ownerUserId", "folderId"],
  indices = [Index(value = ["ownerUserId", "sortOrder"])],
)
data class CachedFolderEntity(
  val ownerUserId: Long,
  val folderId: Long,
  val sortOrder: Int = 0,
  val folderJson: String,
)

@Entity(
  tableName = "chat_drafts",
  primaryKeys = ["ownerUserId", "chatId"],
)
data class DraftEntity(
  val ownerUserId: Long,
  val chatId: Long,
  val text: String,
  val updatedAt: Long = System.currentTimeMillis(),
)

