package com.example.data.repository

import android.content.Context
import android.util.LruCache
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.data.model.*
import com.example.data.remote.*
import com.example.util.AdTargetParser
import com.example.util.Formatters
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Response

sealed interface AuthSessionState {
  data object Loading : AuthSessionState
  data object Unauthenticated : AuthSessionState
  data class Authenticated(val token: String) : AuthSessionState
}

class CardinalRepository(context: Context) {
  val appContext: Context = context.applicationContext
  private val db = CardinalDatabase.getInstance(appContext)
  private val chatDao = db.chatCacheDao()
  private val messageDao = db.messageCacheDao()
  private val folderDao = db.folderCacheDao()
  private val draftDao = db.draftDao()
  val prefs = SessionPreferences(appContext)
  private val tokenProvider = TokenProvider()
  private val api: CardinalApiService = NetworkModule.createApiService(tokenProvider)

  private val chatAdapter = NetworkModule.moshi.adapter(ChatDto::class.java)
  private val messageAdapter = NetworkModule.moshi.adapter(MessageDto::class.java)
  private val folderAdapter = NetworkModule.moshi.adapter(ChatFolderDto::class.java)

  private val _unauthorizedEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
  val unauthorizedEvents: SharedFlow<String> = _unauthorizedEvents.asSharedFlow()

  private val viewedAdIdsThisSession: MutableSet<Long> =
    Collections.synchronizedSet(mutableSetOf())

  private data class JsonSig(val len: Int, val h1: Int, val h2: Int)

  private fun computeJsonSig(json: String): JsonSig {
    val len = json.length
    val h1 = json.hashCode()
    // Secondary lightweight rolling hash sampling corners/middle to avoid theoretical hash collisions
    var h2 = len * 31
    if (len > 0) {
      h2 = h2 * 31 + json[0].code
      h2 = h2 * 31 + json[len - 1].code
      h2 = h2 * 31 + json[len / 2].code
      if (len > 16) {
        h2 = h2 * 31 + json[len / 4].code
        h2 = h2 * 31 + json[(len * 3) / 4].code
      }
    }
    return JsonSig(len, h1, h2)
  }

  private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val memoryMessagesCap: Int =
    when {
      com.example.CardinalApplication.effectiveUltraLowEnd -> 20
      com.example.CardinalApplication.effectiveLowRam -> 35
      else -> 60
    }
  private val memoryMessagesCache =
    LruCache<Long, List<MessageDto>>(
      when {
        com.example.CardinalApplication.effectiveUltraLowEnd -> 8
        com.example.CardinalApplication.effectiveLowRam -> 14
        else -> 24
      }
    )
  private val parsedChatCache =
    LruCache<Long, Pair<JsonSig, ChatDto>>(
      when {
        com.example.CardinalApplication.effectiveUltraLowEnd -> 48
        com.example.CardinalApplication.effectiveLowRam -> 64
        else -> 96
      }
    )
  private val parsedMessageCache =
    LruCache<Long, Pair<JsonSig, MessageDto>>(
      when {
        com.example.CardinalApplication.effectiveUltraLowEnd -> 280
        com.example.CardinalApplication.effectiveLowRam -> 650
        else -> 1600
      }
    )
  // Chats whose older pages were loaded by an open screen (chatId -> number of screens).
  // While held, the chat cache is not trimmed, so loaded history stays on screen.
  private val historyHolds = ConcurrentHashMap<Long, Int>()
  private val lastSyncedAutoDelete = ConcurrentHashMap<Long, Int>()
  private val lastSyncedThemes = ConcurrentHashMap<Long, String>()
  private val lastSyncedReactionSignatures = ConcurrentHashMap<Long, String>()

  fun trimMemoryCaches(aggressive: Boolean) {
    if (aggressive) {
      memoryMessagesCache.evictAll()
      parsedChatCache.evictAll()
      parsedMessageCache.evictAll()
    } else {
      memoryMessagesCache.trimToSize(6)
      parsedChatCache.trimToSize(32)
      parsedMessageCache.trimToSize(120)
    }
  }

  val tokenFlow: Flow<String?> = prefs.tokenFlow
  val authSessionState: StateFlow<AuthSessionState> =
    prefs.tokenFlow
      .map { tok ->
        tokenProvider.token = tok
        if (tok.isNullOrBlank()) AuthSessionState.Unauthenticated
        else AuthSessionState.Authenticated(tok)
      }
      .stateIn(repoScope, SharingStarted.Eagerly, AuthSessionState.Loading)

  val currentUserFlow: Flow<UserDto?> = prefs.currentUserFlow
  val themeModeFlow: Flow<ThemeMode> = prefs.themeModeFlow
  val wallpaperFlow: Flow<String> = prefs.wallpaperFlow
  val messageFontSizeFlow: Flow<Float> = prefs.messageFontSizeFlow

  suspend fun hydrateTokenFromStorage() {
    tokenProvider.token = prefs.getToken()
  }

  fun getMemoryCachedMessages(chatId: Long): List<MessageDto> =
    if (chatId <= 0L) emptyList() else memoryMessagesCache.get(chatId).orEmpty()

  private fun putMemoryCachedMessages(chatId: Long, messages: List<MessageDto>) {
    if (chatId <= 0L) return
    val cap =
      when {
        com.example.CardinalApplication.effectiveUltraLowEnd -> 20
        com.example.CardinalApplication.effectiveLowRam -> 35
        else -> memoryMessagesCap
      }
    memoryMessagesCache.put(chatId, messages.take(cap))
  }

  private fun decodeChatCached(chatId: Long, json: String): ChatDto? {
    val sig = computeJsonSig(json)
    val hit = parsedChatCache.get(chatId)
    if (hit != null && hit.first == sig) return hit.second
    val parsed = runCatching { chatAdapter.fromJson(json) }.getOrNull() ?: return null
    parsedChatCache.put(chatId, sig to parsed)
    return parsed
  }

  private fun decodeMessageCached(messageId: Long, json: String): MessageDto? {
    val sig = computeJsonSig(json)
    val hit = parsedMessageCache.get(messageId)
    if (hit != null && hit.first == sig) return hit.second
    val parsed = runCatching { messageAdapter.fromJson(json) }.getOrNull() ?: return null
    parsedMessageCache.put(messageId, sig to parsed)
    return parsed
  }

  suspend fun getLatestCachedMessages(chatId: Long, limit: Int = 25): List<MessageDto> {
    val mem = getMemoryCachedMessages(chatId)
    if (mem.isNotEmpty()) return mem.take(limit)
    val uid = prefs.getUserId() ?: return emptyList()
    return withContext(Dispatchers.IO) {
      val msgs =
        messageDao
          .getLatestMessages(uid, chatId, limit)
          .mapNotNull { decodeMessageCached(it.messageId, it.messageJson) }
      if (msgs.isNotEmpty()) putMemoryCachedMessages(chatId, msgs)
      msgs
    }
  }

  suspend fun prewarmTopChats(ownerUserId: Long, chatIds: List<Long>) {
    if (ownerUserId <= 0L || chatIds.isEmpty()) return
    val maxChats =
      when {
        com.example.CardinalApplication.effectiveUltraLowEnd -> 4
        com.example.CardinalApplication.effectiveLowRam -> 8
        else -> 16
      }
    val msgLimit =
      when {
        com.example.CardinalApplication.effectiveUltraLowEnd -> 14
        com.example.CardinalApplication.effectiveLowRam -> 18
        else -> 25
      }
    withContext(Dispatchers.IO) {
      for (chatId in chatIds.take(maxChats)) {
        if (chatId <= 0L) continue
        if (memoryMessagesCache.get(chatId)?.isNotEmpty() == true) continue
        val msgs =
          messageDao
            .getLatestMessages(ownerUserId, chatId, msgLimit)
            .mapNotNull { decodeMessageCached(it.messageId, it.messageJson) }
        if (msgs.isNotEmpty()) {
          putMemoryCachedMessages(chatId, msgs)
        }
      }
    }
  }

  fun observeCachedChats(ownerUserId: Long): Flow<List<ChatDto>> =
    chatDao
      .observeChats(ownerUserId)
      .distinctUntilChanged { old, new ->
        if (old.size != new.size) return@distinctUntilChanged false
        for (i in old.indices) {
          val a = old[i]
          val b = new[i]
          if (a.chatId != b.chatId || a.sortTimestamp != b.sortTimestamp || a.chatJson != b.chatJson) {
            return@distinctUntilChanged false
          }
        }
        true
      }
      .map { entities ->
        entities
          .mapNotNull { decodeChatCached(it.chatId, it.chatJson) }
          .filterNot { it.type == "private" && it.lastMessage == null }
          .distinctBy { it.id }
          .map { chat ->
            val pinnedMs = if (chat.isPinned) Formatters.parseIsoMillis(chat.pinnedAt) ?: 0L else 0L
            val lastMs = Formatters.parseIsoMillis(chat.lastMessageAt ?: chat.createdAt) ?: 0L
            Triple(chat, pinnedMs, lastMs)
          }
          .sortedWith(
            compareByDescending<Triple<ChatDto, Long, Long>> { it.first.isPinned }
              .thenByDescending { it.second }
              .thenByDescending { it.third }
          )
          .map { it.first }
      }
      .distinctUntilChanged()
      .flowOn(Dispatchers.Default)

  fun observeCachedMessages(ownerUserId: Long, chatId: Long): Flow<List<MessageDto>> =
    messageDao
      .observeMessages(ownerUserId, chatId)
      .distinctUntilChanged()
      .map { entities ->
        entities
          .mapNotNull { decodeMessageCached(it.messageId, it.messageJson) }
          .also { putMemoryCachedMessages(chatId, it) }
      }
      .distinctUntilChanged()
      .flowOn(Dispatchers.Default)

  private suspend fun <T> safeCall(
    checkAuthFailure: Boolean = true,
    call: suspend () -> Response<ApiEnvelope<T>>,
  ): ApiResult<T> =
    withContext(Dispatchers.IO) {
      try {
        if (tokenProvider.token.isNullOrBlank()) {
          tokenProvider.token = prefs.getToken()
        }
        val response = call()
        val result = NetworkModule.parseResponse(response)
        if (
          checkAuthFailure &&
            result is ApiResult.Error &&
            result.httpCode == 401 &&
            result.errorCode in setOf("UNAUTHORIZED", "INVALID_TOKEN", "TOKEN_EXPIRED")
        ) {
          clearLocalUserState()
          _unauthorizedEvents.tryEmit(result.message)
        }
        result
      } catch (e: CancellationException) {
        throw e
      } catch (_: IOException) {
        ApiResult.Error(
          httpCode = 0,
          errorCode = "NETWORK_ERROR",
          message = "خطا در اتصال به سرور. لطفاً اینترنت خود را بررسی کنید.",
        )
      } catch (e: Exception) {
        ApiResult.Error(
          httpCode = 0,
          errorCode = "CLIENT_ERROR",
          message = e.localizedMessage ?: "خطای غیرمنتظره رخ داد.",
        )
      }
    }

  fun observeCachedFolders(ownerUserId: Long): Flow<List<ChatFolderDto>> =
    folderDao
      .observeFolders(ownerUserId)
      .distinctUntilChanged()
      .map { entities ->
        entities.mapNotNull { runCatching { folderAdapter.fromJson(it.folderJson) }.getOrNull() }
      }
      .distinctUntilChanged()
      .flowOn(Dispatchers.Default)

  fun observeDrafts(ownerUserId: Long): Flow<Map<Long, String>> =
    draftDao
      .observeDrafts(ownerUserId)
      .map { list -> list.filter { it.text.isNotBlank() }.associate { it.chatId to it.text } }
      .distinctUntilChanged()
      .flowOn(Dispatchers.Default)

  suspend fun getDraftText(chatId: Long): String {
    val uid = prefs.getUserId() ?: return ""
    return withContext(Dispatchers.IO) { draftDao.getDraftText(uid, chatId).orEmpty() }
  }

  suspend fun saveDraft(chatId: Long, text: String) {
    val uid = prefs.getUserId() ?: return
    withContext(Dispatchers.IO) {
      if (text.isBlank()) {
        draftDao.deleteDraft(uid, chatId)
      } else {
        draftDao.upsertDraft(DraftEntity(uid, chatId, text, System.currentTimeMillis()))
      }
    }
  }

  suspend fun clearDraft(chatId: Long) {
    val uid = prefs.getUserId() ?: return
    withContext(Dispatchers.IO) { draftDao.deleteDraft(uid, chatId) }
  }

  suspend fun patchCachedChat(chatId: Long, transform: (ChatDto) -> ChatDto) {
    val uid = prefs.getUserId() ?: return
    patchCachedChat(uid, chatId, transform)
  }

  private suspend fun patchCachedChat(
    ownerUserId: Long,
    chatId: Long,
    transform: (ChatDto) -> ChatDto,
  ) {
    withContext(Dispatchers.IO) {
      val entity = chatDao.getChat(ownerUserId, chatId) ?: return@withContext
      val current = runCatching { chatAdapter.fromJson(entity.chatJson) }.getOrNull() ?: return@withContext
      val updated = transform(current)
      val json = chatAdapter.toJson(updated)
      if (json != entity.chatJson) {
        chatDao.upsertChats(
          listOf(
            entity.copy(chatJson = json)
          )
        )
      }
    }
  }

  private suspend fun clearPinnedMessageIfMatches(
    ownerUserId: Long,
    chatId: Long,
    deletedIds: Collection<Long>,
  ) {
    if (deletedIds.isEmpty()) return
    val idSet = if (deletedIds is Set<Long>) deletedIds else deletedIds.toHashSet()
    patchCachedChat(ownerUserId, chatId) { chat ->
      val pinned = chat.pinnedMessage
      if (pinned != null && pinned.id in idSet) chat.copy(pinnedMessage = null) else chat
    }
  }

  private suspend fun clearPinnedMessageAcrossChats(
    ownerUserId: Long,
    deletedIds: Set<Long>,
  ) {
    if (deletedIds.isEmpty()) return
    withContext(Dispatchers.IO) {
      val entities = chatDao.getAllChatsForUser(ownerUserId)
      val changed = mutableListOf<CachedChatEntity>()
      for (entity in entities) {
        val chat = runCatching { chatAdapter.fromJson(entity.chatJson) }.getOrNull() ?: continue
        val pinned = chat.pinnedMessage
        if (pinned != null && pinned.id in deletedIds) {
          changed.add(entity.copy(chatJson = chatAdapter.toJson(chat.copy(pinnedMessage = null))))
        }
      }
      if (changed.isNotEmpty()) {
        chatDao.upsertChats(changed)
      }
    }
  }

  private suspend fun clearLocalUserState() {
    withContext(Dispatchers.IO) {
      val uid = prefs.getUserId()
      if (uid != null) {
        chatDao.deleteAllChatsForUser(uid)
        messageDao.deleteAllMessagesForUser(uid)
        folderDao.deleteAllFoldersForUser(uid)
        draftDao.deleteAllDraftsForUser(uid)
      }
      runCatching { db.clearAllTables() }
    }
    viewedAdIdsThisSession.clear()
    memoryMessagesCache.evictAll()
    parsedChatCache.evictAll()
    parsedMessageCache.evictAll()
    lastSyncedAutoDelete.clear()
    lastSyncedThemes.clear()
    lastSyncedReactionSignatures.clear()
    historyHolds.clear()
    tokenProvider.token = null
    prefs.clearSession()
  }

  // 5.1 Health
  suspend fun getHealth(): ApiResult<HealthDto> = safeCall(checkAuthFailure = false) { api.getHealth() }

  // 5.2 Auth & Sessions
  suspend fun getRegistrationStatus(): ApiResult<RegistrationStatusDto> =
    safeCall(checkAuthFailure = false) { api.getRegistrationStatus() }

  suspend fun register(
    phone: String,
    fullName: String,
    password: String,
    username: String?,
  ): ApiResult<AuthResponseDto> {
    val res =
      safeCall(checkAuthFailure = false) {
        api.register(
          RegisterRequest(
            phone = Formatters.normalizePhoneInput(phone),
            fullName = fullName.trim(),
            password = password,
            username = username?.trim()?.ifBlank { null },
          )
        )
      }
    if (res is ApiResult.Success) {
      tokenProvider.token = res.data.token
      prefs.saveSession(res.data.token, res.data.user)
    }
    return res
  }

  suspend fun login(phone: String, password: String): ApiResult<AuthResponseDto> {
    val res =
      safeCall(checkAuthFailure = false) {
        api.login(LoginRequest(phone = Formatters.normalizePhoneInput(phone), password = password))
      }
    if (res is ApiResult.Success) {
      tokenProvider.token = res.data.token
      prefs.saveSession(res.data.token, res.data.user)
    }
    return res
  }

  suspend fun logout(): ApiResult<LogoutResponseDto> {
    val res = safeCall(checkAuthFailure = false) { api.logout() }
    clearLocalUserState()
    return res
  }

  suspend fun getSessions(): ApiResult<SessionsWrapperDto> = safeCall { api.getSessions() }

  suspend fun revokeSession(target: String): ApiResult<GenericActionResponseDto> = safeCall {
    api.revokeSession(target)
  }

  // 5.3 Users & Profile
  suspend fun refreshMe(): ApiResult<MeResponseDto> {
    val res = safeCall { api.getMe() }
    if (res is ApiResult.Success) {
      prefs.updateUser(res.data.user)
    }
    return res
  }

  suspend fun updateMe(request: UpdateProfileRequest): ApiResult<UserWrapperDto> {
    val res = safeCall { api.updateMe(request) }
    if (res is ApiResult.Success) {
      prefs.updateUser(res.data.user)
    }
    return res
  }

  suspend fun updateEmojiStatus(
    emoji: String?,
    durationMinutes: Int? = null,
  ): ApiResult<EmojiStatusResponseDto> {
    val res = safeCall { api.updateEmojiStatus(EmojiStatusRequest(emoji, durationMinutes)) }
    if (res is ApiResult.Success) {
      val current = currentUserFlow.firstOrNull()
      if (current != null) {
        prefs.updateUser(current.copy(statusEmoji = res.data.statusEmoji))
      }
    }
    return res
  }

  suspend fun deleteAccount(password: String): ApiResult<DeletedResponseDto> {
    val res = safeCall { api.deleteAccount(DeleteAccountRequest(password)) }
    if (res is ApiResult.Success) {
      clearLocalUserState()
    }
    return res
  }

  suspend fun changePassword(request: ChangePasswordRequest): ApiResult<PasswordChangedDto> = safeCall {
    api.changePassword(request)
  }

  suspend fun changePhone(request: ChangePhoneRequest): ApiResult<UserWrapperDto> {
    val normalizedReq = request.copy(newPhone = Formatters.normalizePhoneInput(request.newPhone))
    val res = safeCall { api.changePhone(normalizedReq) }
    if (res is ApiResult.Success) {
      prefs.updateUser(res.data.user)
    }
    return res
  }

  suspend fun getContacts(query: String? = null): ApiResult<ContactsWrapperDto> = safeCall {
    api.getContacts(query = query?.trim()?.ifBlank { null })
  }

  suspend fun addContact(request: AddContactRequest): ApiResult<ContactWrapperDto> = safeCall {
    val normalizedReq =
      if (request.phone != null) request.copy(phone = Formatters.normalizePhoneInput(request.phone))
      else request
    api.addContact(normalizedReq)
  }

  suspend fun deleteContact(id: Long): ApiResult<GenericActionResponseDto> = safeCall {
    api.deleteContact(id)
  }

  suspend fun searchUsers(query: String? = null): ApiResult<UsersWrapperDto> = safeCall {
    api.searchUsers(query = query?.trim()?.ifBlank { null })
  }

  suspend fun getBlockedUsers(): ApiResult<BlockedUsersWrapperDto> = safeCall {
    api.getBlockedUsers()
  }

  suspend fun sendHeartbeat(): ApiResult<OnlineUserStatusDto> = safeCall { api.heartbeat() }

  suspend fun blockUser(id: Long): ApiResult<GenericActionResponseDto> = safeCall {
    api.blockUser(id)
  }

  suspend fun unblockUser(id: Long): ApiResult<GenericActionResponseDto> = safeCall {
    api.unblockUser(id)
  }

  suspend fun getUser(id: Long): ApiResult<UserWrapperDto> = safeCall { api.getUser(id) }

  // 5.4 Chats
  suspend fun refreshChats(): ApiResult<ChatsWrapperDto> {
    val res = safeCall { api.getChats() }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      cacheChats(uid, res.data.chats)
    }
    return res
  }

  private suspend fun cacheChats(ownerUserId: Long, chats: List<ChatDto>) {
    withContext(Dispatchers.IO) {
      db.withTransaction {
        val existingById = chatDao.getAllChatsForUser(ownerUserId).associateBy { it.chatId }
        val changedEntities = ArrayList<CachedChatEntity>(chats.size)
        val currentIds = HashSet<Long>(chats.size)
        for (chat in chats) {
          currentIds.add(chat.id)
          val existing = existingById[chat.id]
          val existingDto = existing?.let { decodeChatCached(chat.id, it.chatJson) }
          val mergedChat =
            if (existingDto != null && !chat.isMarkedUnread) {
              val mergedReadId =
                maxOf(existingDto.lastReadMessageId ?: 0L, chat.lastReadMessageId ?: 0L)
                  .takeIf { it > 0L }
              if (mergedReadId != chat.lastReadMessageId) chat.copy(lastReadMessageId = mergedReadId)
              else chat
            } else chat
          val sortTs = mergedChat.lastMessageAt ?: mergedChat.createdAt ?: ""
          val json = chatAdapter.toJson(mergedChat)
          if (existing == null || existing.chatJson != json || existing.sortTimestamp != sortTs) {
            changedEntities.add(
              CachedChatEntity(
                ownerUserId = ownerUserId,
                chatId = mergedChat.id,
                chatJson = json,
                sortTimestamp = sortTs,
                lastSyncTime = existing?.lastSyncTime,
              )
            )
          }
        }
        if (changedEntities.isNotEmpty()) {
          chatDao.upsertChats(changedEntities)
        }
        val staleIds = existingById.keys.filter { it !in currentIds }
        if (staleIds.isNotEmpty()) {
          staleIds.chunked(500).forEach { chunk ->
            chatDao.deleteChatsByIds(ownerUserId, chunk)
          }
        }
      }
    }
  }

  suspend fun getCachedChat(ownerUserId: Long, chatId: Long): ChatDto? =
    withContext(Dispatchers.IO) {
      val entity = chatDao.getChat(ownerUserId, chatId) ?: return@withContext null
      decodeChatCached(chatId, entity.chatJson)
    }

  suspend fun cacheSingleChat(chat: ChatDto) {
    val uid = prefs.getUserId() ?: return
    withContext(Dispatchers.IO) {
      db.withTransaction {
        val existing = chatDao.getChat(uid, chat.id)
        val existingDto = existing?.let { decodeChatCached(chat.id, it.chatJson) }
        val mergedChat =
          if (existingDto != null && !chat.isMarkedUnread) {
            val mergedReadId =
              maxOf(existingDto.lastReadMessageId ?: 0L, chat.lastReadMessageId ?: 0L)
                .takeIf { it > 0L }
            if (mergedReadId != chat.lastReadMessageId) chat.copy(lastReadMessageId = mergedReadId)
            else chat
          } else chat
        val sortTs = mergedChat.lastMessageAt ?: mergedChat.createdAt ?: ""
        val json = chatAdapter.toJson(mergedChat)
        if (existing == null || existing.chatJson != json || existing.sortTimestamp != sortTs) {
          chatDao.upsertChats(
            listOf(
              CachedChatEntity(
                ownerUserId = uid,
                chatId = mergedChat.id,
                chatJson = json,
                sortTimestamp = sortTs,
                lastSyncTime = existing?.lastSyncTime,
              )
            )
          )
        }
      }
    }
  }

  suspend fun startPrivateChat(request: StartPrivateChatRequest): ApiResult<ChatWrapperDto> {
    val normalizedReq =
      if (request.phone != null) request.copy(phone = Formatters.normalizePhoneInput(request.phone))
      else request
    val res = safeCall { api.startPrivateChat(normalizedReq) }
    if (res is ApiResult.Success) cacheSingleChat(res.data.chat)
    return res
  }

  suspend fun createGroup(request: CreateGroupRequest): ApiResult<ChatWrapperDto> {
    val res = safeCall { api.createGroup(request) }
    if (res is ApiResult.Success) cacheSingleChat(res.data.chat)
    return res
  }

  suspend fun createChannel(request: CreateChannelRequest): ApiResult<ChatWrapperDto> {
    val res = safeCall { api.createChannel(request) }
    if (res is ApiResult.Success) cacheSingleChat(res.data.chat)
    return res
  }

  suspend fun discoverChannels(
    query: String? = null,
    type: String = "all",
  ): ApiResult<DiscoverChannelsWrapperDto> = safeCall {
    api.discoverChannels(query = query?.trim()?.ifBlank { null }, type = type)
  }

  suspend fun searchGlobal(
    query: String,
    limit: Int = 15,
  ): ApiResult<GlobalSearchResponseDto> = safeCall {
    api.searchGlobal(query = query.trim(), limit = limit)
  }

  suspend fun previewPublicChat(
    id: Long,
    limit: Int = 25,
    aroundId: Long? = null,
  ): ApiResult<PublicChatPreviewResponseDto> = safeCall {
    api.previewPublicChat(id, limit, aroundId)
  }

  suspend fun previewByInvite(
    code: String,
    aroundId: Long? = null,
  ): ApiResult<PublicChatPreviewResponseDto> {
    val cleanCode = AdTargetParser.extractInviteCode(code)
    if (cleanCode.isBlank()) {
      return ApiResult.Error(400, "INVALID_INVITE", "کد دعوت نامعتبر است.")
    }
    val safeAroundId = aroundId?.takeIf { it > 0L }
    var res = safeCall { api.previewByInvite(cleanCode, safeAroundId) }
    if (res is ApiResult.Error) {
      val isBanned =
        res.httpCode == 403 || res.errorCode.equals("BANNED_FROM_CHAT", ignoreCase = true)
      if (!isBanned && res.isRouteMissing) {
        res = safeCall { api.previewByInviteQuery(cleanCode, safeAroundId) }
      }
    }
    return res
  }

  suspend fun joinChat(id: Long, inviteCode: String? = null): ApiResult<ChatWrapperDto> {
    val body =
      inviteCode?.let { AdTargetParser.extractInviteCode(it) }?.takeIf { it.isNotBlank() }
        ?.let { mapOf("invite_code" to it, "code" to it) }
        ?: emptyMap()
    var res = safeCall { api.joinChat(id, body) }
    if (res is ApiResult.Error && (res.httpCode == 503 || res.errorCode.equals("SERVICE_BUSY", ignoreCase = true))) {
      delay(500L)
      res = safeCall { api.joinChat(id, body) }
    }
    if (res is ApiResult.Success) cacheSingleChat(res.data.chat)
    return res
  }

  suspend fun upsertChat(chat: ChatDto) {
    cacheSingleChat(chat)
  }

  suspend fun leaveChat(id: Long): ApiResult<GenericActionResponseDto> {
    val res = safeCall { api.leaveChat(id) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      memoryMessagesCache.remove(id)
      withContext(Dispatchers.IO) {
        db.withTransaction {
          chatDao.deleteChat(uid, id)
          messageDao.deleteMessagesForChat(uid, id)
        }
      }
    }
    return res
  }

  suspend fun getChatDetail(
    id: Long,
    membersLimit: Int? = null,
  ): ApiResult<ChatWrapperDto> {
    val res = safeCall { api.getChatDetail(id, membersLimit) }
    if (res is ApiResult.Success) cacheSingleChat(res.data.chat)
    return res
  }

  suspend fun getChatMembers(
    id: Long,
    limit: Int = 20,
    offset: Int = 0,
    query: String? = null,
  ): ApiResult<MembersPageResponseDto> = safeCall {
    api.getChatMembers(id, limit, offset, query?.trim()?.ifBlank { null })
  }

  suspend fun updateChat(id: Long, request: UpdateChatRequest): ApiResult<ChatWrapperDto> {
    val res = safeCall { api.updateChat(id, request) }
    if (res is ApiResult.Success) cacheSingleChat(res.data.chat)
    return res
  }

  suspend fun deleteChat(id: Long): ApiResult<GenericActionResponseDto> {
    val res = safeCall { api.deleteChat(id) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      memoryMessagesCache.remove(id)
      withContext(Dispatchers.IO) {
        db.withTransaction {
          chatDao.deleteChat(uid, id)
          messageDao.deleteMessagesForChat(uid, id)
        }
      }
    }
    return res
  }

  suspend fun addMembers(id: Long, request: AddMembersRequest): ApiResult<AddMembersResponseDto> =
    safeCall {
      api.addMembers(id, request)
    }

  suspend fun removeMember(id: Long, uid: Long): ApiResult<GenericActionResponseDto> = safeCall {
    api.removeMember(id, uid)
  }

  suspend fun setAdmin(id: Long, request: AdminPromoteRequest): ApiResult<GenericActionResponseDto> =
    safeCall {
      api.setAdmin(id, request)
    }

  suspend fun transferOwner(id: Long, targetUserId: Long): ApiResult<GenericActionResponseDto> =
    safeCall {
      api.transferOwner(id, TransferOwnerRequest(targetUserId))
    }

  suspend fun regenerateInviteLink(id: Long): ApiResult<InviteLinkResponseDto> = safeCall {
    api.regenerateInviteLink(id)
  }

  suspend fun joinByInvite(code: String): ApiResult<ChatWrapperDto> {
    val cleanCode = AdTargetParser.extractInviteCode(code)
    if (cleanCode.isBlank()) {
      return ApiResult.Error(400, "INVALID_INVITE", "کد دعوت نامعتبر است.")
    }
    val payload = mapOf("code" to cleanCode)
    var res = safeCall { api.joinByInvite(cleanCode, payload) }
    if (res is ApiResult.Error && (res.httpCode == 503 || res.errorCode.equals("SERVICE_BUSY", ignoreCase = true))) {
      delay(500L)
      res = safeCall { api.joinByInvite(cleanCode, payload) }
    }
    if (res is ApiResult.Success) cacheSingleChat(res.data.chat)
    return res
  }

  suspend fun deleteOrLeaveChatsBatch(chats: List<ChatDto>) {
    val uid = prefs.getUserId()
    withContext(Dispatchers.IO) {
      for (chat in chats) {
        if (chat.type == "saved" || chat.isSupportBot || chat.isMandatory) continue
        val res =
          if (chat.type == "private") safeCall { api.deleteChat(chat.id) }
          else safeCall { api.leaveChat(chat.id) }
        if (res is ApiResult.Success && uid != null) {
          chatDao.deleteChat(uid, chat.id)
          messageDao.deleteMessagesForChat(uid, chat.id)
        }
      }
    }
    refreshChats()
  }

  suspend fun getChatBans(id: Long): ApiResult<ChatBansWrapperDto> = safeCall {
    api.getChatBans(id)
  }

  suspend fun banMember(id: Long, userId: Long, reason: String?): ApiResult<GenericActionResponseDto> =
    safeCall {
      api.banMember(id, BanMemberRequest(userId, reason?.trim()?.ifBlank { null }))
    }

  suspend fun unbanMember(id: Long, uid: Long): ApiResult<GenericActionResponseDto> = safeCall {
    api.unbanMember(id, uid)
  }

  suspend fun markRead(id: Long, lastReadMessageId: Long? = null): ApiResult<ReadResponseDto> {
    val uid = prefs.getUserId()
    val res = safeCall { api.markRead(id, MarkReadRequest(lastReadMessageId)) }
    if (res is ApiResult.Success && uid != null) {
      val serverReadId = res.data.lastReadMessageId ?: lastReadMessageId
      val serverUnread = res.data.unreadCount.coerceAtLeast(0)
      patchCachedChat(uid, id) { chat ->
        val mergedReadId =
          maxOf(chat.lastReadMessageId ?: 0L, serverReadId ?: 0L).takeIf { it > 0L }
        chat.copy(
          unreadCount = serverUnread,
          isMarkedUnread = false,
          lastReadMessageId = mergedReadId,
        )
      }
    }
    return res
  }

  suspend fun sendTyping(id: Long, isTyping: Boolean = true): ApiResult<GenericActionResponseDto> =
    safeCall {
      api.sendTyping(id, TypingRequest(isTyping))
    }

  suspend fun toggleMute(id: Long, isMuted: Boolean? = null): ApiResult<MuteResponseDto> {
    val res = safeCall { api.toggleMute(id, MuteRequest(isMuted)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat -> chat.copy(isMuted = res.data.isMuted) }
    }
    return res
  }

  suspend fun togglePinChat(
    id: Long,
    isPinned: Boolean? = null,
  ): ApiResult<PinChatResponseDto> {
    val res = safeCall { api.togglePinChat(id, PinChatRequest(isPinned)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat ->
        chat.copy(
          isPinned = res.data.isPinned,
          pinnedAt = res.data.pinnedAt,
          isArchived = res.data.isArchived ?: if (res.data.isPinned) false else chat.isArchived,
        )
      }
    }
    return res
  }

  suspend fun archiveChat(id: Long, archived: Boolean): ApiResult<ArchiveChatResponseDto> {
    val res = safeCall { api.archiveChat(id, ArchiveChatRequest(archived)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat ->
        chat.copy(
          isArchived = res.data.isArchived,
          isPinned = res.data.isPinned ?: if (res.data.isArchived) false else chat.isPinned,
        )
      }
    }
    return res
  }

  suspend fun markChatUnread(id: Long, unread: Boolean): ApiResult<MarkUnreadResponseDto> {
    val res = safeCall { api.markChatUnread(id, MarkUnreadRequest(unread)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat -> chat.copy(isMarkedUnread = res.data.isMarkedUnread) }
    }
    return res
  }

  suspend fun patchLocalChatMentions(chatId: Long, remainingIds: List<Long>) {
    val uid = prefs.getUserId() ?: return
    patchCachedChat(uid, chatId) { chat ->
      chat.copy(
        unreadMentionsCount = remainingIds.size,
        unreadMentionMessageIds = remainingIds,
      )
    }
  }

  suspend fun markMentionRead(
    chatId: Long,
    messageId: Long,
  ): ApiResult<MarkMentionReadResponseDto> {
    val res = safeCall { api.markMentionRead(chatId, MarkMentionReadRequest(messageId)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, chatId) { chat ->
        chat.copy(
          unreadMentionsCount = res.data.unreadMentionsCount,
          unreadMentionMessageIds = res.data.unreadMentionMessageIds,
        )
      }
    }
    return res
  }

  suspend fun patchLocalChatReactions(chatId: Long, remainingIds: List<Long>) {
    val uid = prefs.getUserId() ?: return
    patchCachedChat(uid, chatId) { chat ->
      chat.copy(
        unreadReactionsCount = remainingIds.size,
        unreadReactionMessageIds = remainingIds,
      )
    }
  }

  suspend fun markReactionsRead(
    chatId: Long,
    messageId: Long? = null,
    messageIds: List<Long>? = null,
    markAll: Boolean = false,
  ): ApiResult<MarkReactionReadResponseDto> {
    val req =
      MarkReactionReadRequest(
        messageId = messageId,
        messageIds = messageIds?.takeIf { it.isNotEmpty() },
        markAll = if (markAll) true else null,
      )
    val res = safeCall { api.markReactionsRead(chatId, req) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, chatId) { chat ->
        chat.copy(
          unreadReactionsCount = res.data.unreadReactionsCount,
          unreadReactionMessageIds = res.data.unreadReactionMessageIds,
        )
      }
    }
    return res
  }

  suspend fun setChatAutoDelete(id: Long, seconds: Int): ApiResult<AutoDeleteResponseDto> {
    val res = safeCall { api.setChatAutoDelete(id, AutoDeleteRequest(seconds)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat -> chat.copy(autoDeleteSeconds = res.data.autoDeleteSeconds) }
    }
    return res
  }

  suspend fun setChatTheme(id: Long, themeColor: String): ApiResult<ChatThemeResponseDto> {
    val res = safeCall { api.setChatTheme(id, ChatThemeRequest(themeColor)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat -> chat.copy(themeColor = res.data.themeColor) }
    }
    return res
  }

  suspend fun pinMessage(
    id: Long,
    messageId: Long,
    pinForBoth: Boolean = false,
  ): ApiResult<PinnedWrapperDto> {
    val res = safeCall { api.pinMessage(id, PinMessageRequest(messageId = messageId, pinForBoth = pinForBoth)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat -> chat.copy(pinnedMessage = res.data.pinnedMessage) }
    }
    return res
  }

  suspend fun unpinMessage(
    id: Long,
    unpinForBoth: Boolean = false,
  ): ApiResult<PinnedWrapperDto> {
    val res = safeCall { api.unpinMessage(id, UnpinMessageRequest(unpinForBoth = unpinForBoth)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      patchCachedChat(uid, id) { chat -> chat.copy(pinnedMessage = res.data.pinnedMessage) }
    }
    return res
  }

  suspend fun getChatMedia(
    id: Long,
    type: String = "all",
    limit: Int = 20,
    beforeId: Long? = null,
  ): ApiResult<MediaGalleryWrapperDto> = safeCall { api.getChatMedia(id, type, limit, beforeId) }

  suspend fun clearHistory(id: Long, forBoth: Boolean = false): ApiResult<ClearHistoryResponseDto> {
    val res = safeCall { api.clearHistory(id, ClearHistoryRequest(forBoth)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      memoryMessagesCache.remove(id)
      withContext(Dispatchers.IO) {
        messageDao.deleteClearedMessages(uid, id, res.data.clearedBeforeMessageId)
      }
      patchCachedChat(uid, id) { chat ->
        chat.copy(
          pinnedMessage = null,
          lastMessage = null,
          unreadCount = 0,
          isMarkedUnread = false,
        )
      }
    }
    return res
  }

  // Scheduled Messages (v3.4.1)
  suspend fun getScheduledMessages(chatId: Long): ApiResult<ScheduledWrapperDto> = safeCall {
    api.getScheduledMessages(chatId)
  }

  suspend fun sendScheduledNow(scheduledId: Long): ApiResult<MessageWrapperDto> {
    val res = safeCall { api.sendScheduledNow(scheduledId) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      cacheMessages(uid, res.data.message.chatId, listOf(res.data.message))
    }
    return res
  }

  suspend fun deleteScheduledMessage(scheduledId: Long): ApiResult<GenericActionResponseDto> =
    safeCall { api.deleteScheduledMessage(scheduledId) }

  // Custom Chat Folders (v3.4.1)
  suspend fun refreshFolders(): ApiResult<FoldersWrapperDto> {
    val res = safeCall { api.getFolders() }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      withContext(Dispatchers.IO) {
        db.withTransaction {
          folderDao.deleteAllFoldersForUser(uid)
          val entities =
            res.data.folders.mapIndexed { idx, folder ->
              CachedFolderEntity(
                ownerUserId = uid,
                folderId = folder.id,
                sortOrder = if (folder.sortOrder != 0) folder.sortOrder else idx,
                folderJson = folderAdapter.toJson(folder),
              )
            }
          if (entities.isNotEmpty()) folderDao.upsertFolders(entities)
        }
      }
    }
    return res
  }

  suspend fun saveFolder(request: SaveFolderRequest): ApiResult<FolderWrapperDto> {
    val res = safeCall { api.saveFolder(request) }
    if (res is ApiResult.Success) {
      val uid = prefs.getUserId()
      if (uid != null) {
        withContext(Dispatchers.IO) {
          val f = res.data.folder
          folderDao.upsertFolders(
            listOf(
              CachedFolderEntity(
                ownerUserId = uid,
                folderId = f.id,
                sortOrder = f.sortOrder,
                folderJson = folderAdapter.toJson(f),
              )
            )
          )
        }
      }
    }
    return res
  }

  suspend fun deleteFolder(folderId: Long): ApiResult<GenericActionResponseDto> {
    val res = safeCall { api.deleteFolder(folderId) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      withContext(Dispatchers.IO) { folderDao.deleteFolder(uid, folderId) }
    }
    return res
  }

  // 5.5 Messages & Delta Sync (Section 6.1 Local-First pattern)
  suspend fun syncChatMessagesDelta(chatId: Long): ApiResult<MessagesResponseDto> {
    val uid = prefs.getUserId() ?: return ApiResult.Error(401, "UNAUTHORIZED", "نیاز به ورود")
    val maxCachedId = messageDao.getMaxMessageId(uid, chatId)
    val lastChatSync = chatDao.getChat(uid, chatId)?.lastSyncTime

    if (maxCachedId > 0L) {
      val deltaRes = safeCall {
        api.getMessages(
          id = chatId,
          limit = 60,
          afterId = maxCachedId,
          sinceEditedAt = lastChatSync,
        )
      }
      if (deltaRes is ApiResult.Success) {
        val data = deltaRes.data
        if (data.clearedBeforeMessageId > 0L) {
          messageDao.deleteClearedMessages(uid, chatId, data.clearedBeforeMessageId)
        }
        if (data.deletedMessageIds.isNotEmpty()) {
          data.deletedMessageIds.chunked(500).forEach { chunk ->
            messageDao.deleteMessagesInChatByIds(uid, chatId, chunk)
          }
          val delSet = data.deletedMessageIds.toHashSet()
          memoryMessagesCache.get(chatId)?.let { cached ->
            memoryMessagesCache.put(chatId, cached.filterNot { it.id in delSet })
          }
        }
        if (data.hasMore) {
          // Gap > 60 messages: replace fresh window of 40 messages atomically
          val freshRes = safeCall { api.getMessages(id = chatId, limit = 40) }
          if (freshRes is ApiResult.Success) {
            withContext(Dispatchers.IO) {
              db.withTransaction {
                messageDao.deleteMessagesForChat(uid, chatId)
                val entities =
                  freshRes.data.messages.map { msg ->
                    CachedMessageEntity(uid, chatId, msg.id, messageAdapter.toJson(msg))
                  }
                if (entities.isNotEmpty()) {
                  messageDao.upsertMessages(entities)
                }
                if (freshRes.data.activeChatReactions.isNotEmpty()) {
                  patchCachedChatReactionsMapInTx(uid, chatId, freshRes.data.activeChatReactions)
                }
                chatDao.updateChatSyncTime(uid, chatId, freshRes.data.syncTime)
              }
            }
            putMemoryCachedMessages(chatId, freshRes.data.messages.sortedByDescending { it.id })
          }
          return freshRes
        } else {
          val toUpsert =
            when {
              data.updatedMessages.isEmpty() -> data.messages
              data.messages.isEmpty() -> data.updatedMessages
              else -> data.updatedMessages + data.messages
            }
          if (toUpsert.isNotEmpty()) {
            cacheMessages(uid, chatId, toUpsert)
          }
          if (data.activeChatReactions.isNotEmpty()) {
            patchCachedChatReactionsMap(uid, chatId, data.activeChatReactions)
          }
          chatDao.updateChatSyncTime(uid, chatId, data.syncTime)
          return deltaRes
        }
      }
      return deltaRes
    } else {
      val initialRes = safeCall { api.getMessages(id = chatId, limit = 40) }
      if (initialRes is ApiResult.Success) {
        cacheMessages(uid, chatId, initialRes.data.messages)
        if (initialRes.data.activeChatReactions.isNotEmpty()) {
          patchCachedChatReactionsMap(uid, chatId, initialRes.data.activeChatReactions)
        }
        chatDao.updateChatSyncTime(uid, chatId, initialRes.data.syncTime)
      }
      return initialRes
    }
  }

  /**
   * Silent Ghost Peek: fetches the latest window with `peek=1` so the server does NOT
   * advance last_read_message_id, last_delivered_message_id, or message_views.
   * Intentionally does NOT write to Room or mark read.
   */
  suspend fun peekChatMessages(
    chatId: Long,
    limit: Int = 25,
  ): ApiResult<MessagesResponseDto> = safeCall {
    api.getMessages(id = chatId, limit = limit, peek = 1)
  }

  /**
   * Fetches the latest channel window without `after_id`/`since_edited_at` so the server
   * registers this user's unique view in `message_views` and returns updated `views_count`
   * values (which do not bump `edited_at`).
   *
   * If the only difference vs. cached rows is `viewsCount`, notifies [onViewsOnlyDelta]
   * silently without rewriting Room to eliminate re-open list flicker.
   */
  suspend fun refreshChannelLatestWindow(
    chatId: Long,
    limit: Int = 40,
    onViewsOnlyDelta: ((Map<Long, Int>) -> Unit)? = null,
  ): ApiResult<MessagesResponseDto> {
    val uid = prefs.getUserId() ?: return ApiResult.Error(401, "UNAUTHORIZED", "نیاز به ورود")
    val res = safeCall { api.getMessages(id = chatId, limit = limit) }
    if (res is ApiResult.Success) {
      if (res.data.deletedMessageIds.isNotEmpty()) {
        val delIds = res.data.deletedMessageIds.distinct()
        val delSet = delIds.toHashSet()
        withContext(Dispatchers.IO) {
          db.withTransaction {
            delIds.chunked(500).forEach { chunk ->
              messageDao.deleteMessagesInChatByIds(uid, chatId, chunk)
            }
          }
          memoryMessagesCache.get(chatId)?.let { cached ->
            memoryMessagesCache.put(chatId, cached.filterNot { it.id in delSet })
          }
        }
      }
      val incoming = res.data.messages
      if (onViewsOnlyDelta != null && incoming.isNotEmpty()) {
        val ids = incoming.map { it.id }.distinct()
        val existingMap =
          withContext(Dispatchers.IO) {
            if (ids.size <= 500) {
              messageDao.getMessagesByIds(uid, chatId, ids).associate { it.messageId to it.messageJson }
            } else {
              emptyMap()
            }
          }
        val toPersist = mutableListOf<MessageDto>()
        val viewsOnly = LinkedHashMap<Long, Int>()
        for (msg in incoming) {
          val existingJson = existingMap[msg.id]
          if (existingJson == null) {
            toPersist.add(msg)
          } else {
            val existingDto = decodeMessageCached(msg.id, existingJson)
            if (existingDto == null) {
              toPersist.add(msg)
            } else if (existingDto != msg) {
              if (existingDto.copy(viewsCount = msg.viewsCount) == msg) {
                viewsOnly[msg.id] = msg.viewsCount
              } else {
                toPersist.add(msg)
              }
            }
          }
        }
        if (viewsOnly.isNotEmpty()) {
          onViewsOnlyDelta(viewsOnly)
        }
        if (toPersist.isNotEmpty()) {
          cacheMessages(uid, chatId, toPersist)
        }
      } else {
        cacheMessages(uid, chatId, incoming)
      }
      if (res.data.activeChatReactions.isNotEmpty()) {
        patchCachedChatReactionsMap(uid, chatId, res.data.activeChatReactions)
      }
      chatDao.updateChatSyncTime(uid, chatId, res.data.syncTime)
    }
    return res
  }

  suspend fun getCachedMessageCount(chatId: Long): Int {
    val uid = prefs.getUserId() ?: return 0
    return withContext(Dispatchers.IO) { messageDao.getMessageCount(uid, chatId) }
  }

  suspend fun loadOlderMessages(chatId: Long, beforeId: Long): ApiResult<MessagesResponseDto> {
    val uid = prefs.getUserId()
    val res = safeCall { api.getMessages(id = chatId, limit = 40, beforeId = beforeId) }
    if (res is ApiResult.Success && uid != null) {
      cacheMessages(uid, chatId, res.data.messages, trimToLimit = false)
    }
    return res
  }

  suspend fun loadMessagesAround(
    chatId: Long,
    aroundId: Long,
    limit: Int = 40,
  ): ApiResult<MessagesResponseDto> = safeCall {
    api.getMessages(id = chatId, limit = limit, aroundId = aroundId)
  }

  suspend fun loadNewerMessages(
    chatId: Long,
    afterId: Long,
    limit: Int = 40,
  ): ApiResult<MessagesResponseDto> = safeCall {
    api.getMessages(id = chatId, limit = limit, afterId = afterId)
  }

  /**
   * Read-only older message pagination for public channel/group preview mode.
   * Intentionally does NOT write to Room cache or update chat sync time.
   */
  suspend fun loadPreviewOlderMessages(
    chatId: Long,
    beforeId: Long,
    limit: Int = 30,
  ): ApiResult<MessagesResponseDto> = safeCall {
    api.getMessages(id = chatId, limit = limit, beforeId = beforeId)
  }

  /** Call before loading older pages; pair with [releaseHistory] when the screen closes. */
  fun holdHistory(chatId: Long) {
    historyHolds.merge(chatId, 1) { a, b -> a + b }
  }

  fun releaseHistory(chatId: Long) {
    val remaining = historyHolds.computeIfPresent(chatId) { _, n -> if (n > 1) n - 1 else null }
    if (remaining == null) {
      repoScope.launch {
        val uid = prefs.getUserId() ?: return@launch
        db.withTransaction { trimChatCache(uid, chatId) }
      }
    }
  }

  private suspend fun trimChatCache(ownerUserId: Long, chatId: Long) {
    if (historyHolds.containsKey(chatId)) return
    if (messageDao.getMessageCount(ownerUserId, chatId) > CardinalConstants.MAX_CACHE_MESSAGES_PER_CHAT) {
      messageDao.trimMessagesToLimit(ownerUserId, chatId, CardinalConstants.MAX_CACHE_MESSAGES_PER_CHAT)
    }
  }

  private suspend fun cacheMessages(
    ownerUserId: Long,
    chatId: Long,
    messages: List<MessageDto>,
    trimToLimit: Boolean = true,
  ) {
    if (messages.isEmpty()) return
    withContext(Dispatchers.IO) {
      val ids = messages.map { it.id }.distinct()
      val existingMap =
        if (ids.size <= 500) {
          messageDao.getMessagesByIds(ownerUserId, chatId, ids).associate { it.messageId to it.messageJson }
        } else {
          emptyMap()
        }
      val entities =
        messages.mapNotNull { msg ->
          val json = messageAdapter.toJson(msg)
          if (existingMap[msg.id] == json) {
            null
          } else {
            CachedMessageEntity(
              ownerUserId = ownerUserId,
              chatId = chatId,
              messageId = msg.id,
              messageJson = json,
            )
          }
        }
      if (entities.isEmpty()) return@withContext
      db.withTransaction {
        messageDao.upsertMessages(entities)
        if (trimToLimit) trimChatCache(ownerUserId, chatId)
      }
    }
  }

  suspend fun sendMessage(
    chatId: Long,
    request: SendMessageRequest,
  ): ApiResult<MessageWrapperDto> {
    val res = safeCall { api.sendMessage(chatId, request) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      cacheMessages(uid, chatId, listOf(res.data.message))
    }
    return res
  }

  suspend fun searchChatMessages(
    chatId: Long,
    query: String,
  ): ApiResult<SearchMessagesWrapperDto> = safeCall {
    api.searchChatMessages(chatId, query.trim())
  }

  suspend fun forwardMessage(
    targetChatId: Long,
    sourceMessageId: Long,
  ): ApiResult<MessageWrapperDto> {
    val res = safeCall { api.forwardMessage(targetChatId, ForwardMessageRequest(sourceMessageId)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      cacheMessages(uid, targetChatId, listOf(res.data.message))
    }
    return res
  }

  suspend fun toggleReaction(
    messageId: Long,
    emoji: String,
  ): ApiResult<ReactionToggleResponseDto> = safeCall {
    api.toggleReaction(messageId, ReactionToggleRequest(emoji))
  }

  suspend fun patchCachedMessageReactions(
    chatId: Long,
    messageId: Long,
    reactions: List<ReactionDto>,
  ) {
    val uid = prefs.getUserId() ?: return
    if (chatId <= 0L || messageId <= 0L) return
    withContext(Dispatchers.IO) {
      db.withTransaction {
        val existing = messageDao.getMessagesByIds(uid, chatId, listOf(messageId)).firstOrNull()
          ?: return@withTransaction
        val msg = runCatching { messageAdapter.fromJson(existing.messageJson) }.getOrNull()
          ?: return@withTransaction
        val updated = msg.copy(reactions = reactions)
        val json = messageAdapter.toJson(updated)
        if (json != existing.messageJson) {
          messageDao.upsertMessages(listOf(existing.copy(messageJson = json)))
        }
      }
    }
  }

  suspend fun updateCachedMessagePoll(
    chatId: Long,
    messageId: Long,
    poll: PollDto,
  ) {
    val uid = prefs.getUserId() ?: return
    if (chatId <= 0L || messageId <= 0L) return
    withContext(Dispatchers.IO) {
      db.withTransaction {
        val existing = messageDao.getMessagesByIds(uid, chatId, listOf(messageId)).firstOrNull()
          ?: return@withTransaction
        val msg = runCatching { messageAdapter.fromJson(existing.messageJson) }.getOrNull()
          ?: return@withTransaction
        val updated = msg.copy(poll = poll)
        val json = messageAdapter.toJson(updated)
        if (json != existing.messageJson) {
          parsedMessageCache.put(messageId, computeJsonSig(json) to updated)
          messageDao.upsertMessages(listOf(existing.copy(messageJson = json)))
        }
      }
      memoryMessagesCache.get(chatId)?.let { list ->
        val next = list.map { if (it.id == messageId) it.copy(poll = poll) else it }
        memoryMessagesCache.put(chatId, next)
      }
    }
  }

  private suspend fun patchCachedChatReactionsMap(
    ownerUserId: Long,
    chatId: Long,
    rawMap: Map<String, List<ReactionDto>>,
  ) {
    if (rawMap.isEmpty() || chatId <= 0L) return
    withContext(Dispatchers.IO) {
      db.withTransaction {
        patchCachedChatReactionsMapInTx(ownerUserId, chatId, rawMap)
      }
    }
  }

  private suspend fun patchCachedChatReactionsMapInTx(
    ownerUserId: Long,
    chatId: Long,
    rawMap: Map<String, List<ReactionDto>>,
  ) {
    if (rawMap.isEmpty() || chatId <= 0L) return
    val parsed = HashMap<Long, List<ReactionDto>>(rawMap.size)
    rawMap.forEach { (k, v) ->
      k.toLongOrNull()?.let { parsed[it] = v }
    }
    if (parsed.isEmpty()) return
    val allIds = parsed.keys.toList()
    val changed = ArrayList<CachedMessageEntity>()
    for (chunk in allIds.chunked(400)) {
      val entities = messageDao.getMessagesByIds(ownerUserId, chatId, chunk)
      for (entity in entities) {
        val nextReactions = parsed[entity.messageId] ?: continue
        val msg = runCatching { messageAdapter.fromJson(entity.messageJson) }.getOrNull() ?: continue
        val updated = msg.copy(reactions = nextReactions)
        val json = messageAdapter.toJson(updated)
        if (json != entity.messageJson) {
          changed.add(entity.copy(messageJson = json))
        }
      }
    }
    if (changed.isNotEmpty()) {
      messageDao.upsertMessages(changed)
    }
  }

  suspend fun getStarredMessages(): ApiResult<StarredMessagesWrapperDto> = safeCall {
    api.getStarredMessages()
  }

  suspend fun toggleStarMessage(
    messageId: Long,
    starred: Boolean,
  ): ApiResult<StarMessageResponseDto> = safeCall {
    api.toggleStarMessage(messageId, StarMessageRequest(starred))
  }

  suspend fun getMessageReaders(messageId: Long): ApiResult<ReadersWrapperDto> = safeCall {
    api.getMessageReaders(messageId)
  }

  suspend fun createPoll(
    chatId: Long,
    request: CreatePollRequest,
  ): ApiResult<MessageWrapperDto> {
    val res = safeCall { api.createPoll(chatId, request) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      cacheMessages(uid, chatId, listOf(res.data.message))
    }
    return res
  }

  suspend fun votePoll(
    messageId: Long,
    optionIndexes: List<Int>,
  ): ApiResult<PollWrapperDto> = safeCall {
    api.votePoll(messageId, PollVoteRequest(optionIndexes))
  }

  suspend fun getPollVoters(messageId: Long): ApiResult<PollVotersWrapperDto> = safeCall {
    api.getPollVoters(messageId)
  }

  suspend fun closePoll(messageId: Long): ApiResult<PollWrapperDto> = safeCall {
    api.closePoll(messageId)
  }

  suspend fun editMessage(messageId: Long, body: String): ApiResult<MessageWrapperDto> {
    val res = safeCall { api.editMessage(messageId, EditMessageRequest(body)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      cacheMessages(uid, res.data.message.chatId, listOf(res.data.message))
    }
    return res
  }

  suspend fun deleteMessage(messageId: Long, chatId: Long? = null): ApiResult<GenericActionResponseDto> {
    val res = safeCall { api.deleteMessage(messageId) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      if (chatId != null) {
        memoryMessagesCache.get(chatId)?.let { cached ->
          memoryMessagesCache.put(chatId, cached.filterNot { it.id == messageId })
        }
      } else {
        memoryMessagesCache.snapshot().forEach { (cid, list) ->
          if (list.any { it.id == messageId }) {
            memoryMessagesCache.put(cid, list.filterNot { it.id == messageId })
          }
        }
      }
      withContext(Dispatchers.IO) {
        messageDao.deleteMessageById(uid, messageId)
      }
      if (chatId != null) {
        clearPinnedMessageIfMatches(uid, chatId, listOf(messageId))
      } else {
        clearPinnedMessageAcrossChats(uid, setOf(messageId))
      }
    }
    return res
  }

  suspend fun bulkDeleteMessages(
    chatId: Long,
    messageIds: List<Long>,
  ): ApiResult<BulkDeleteResponseDto> {
    val res = safeCall { api.bulkDeleteMessages(chatId, BulkDeleteMessagesRequest(messageIds)) }
    val uid = prefs.getUserId()
    if (res is ApiResult.Success && uid != null) {
      val deletedIds = res.data.deletedMessageIds
      if (deletedIds.isNotEmpty()) {
        val delSet = deletedIds.toHashSet()
        memoryMessagesCache.get(chatId)?.let { cached ->
          memoryMessagesCache.put(chatId, cached.filterNot { it.id in delSet })
        }
        withContext(Dispatchers.IO) {
          deletedIds.chunked(500).forEach { chunk ->
            messageDao.deleteMessagesInChatByIds(uid, chatId, chunk)
          }
        }
        clearPinnedMessageIfMatches(uid, chatId, deletedIds)
      }
    }
    return res
  }

  // 5.8 Delta Sync
  suspend fun syncTick(activeChatId: Long?): ApiResult<SyncResponseDto> {
    val uid = prefs.getUserId() ?: return ApiResult.Error(401, "UNAUTHORIZED", "نیاز به ورود")
    val sinceId = prefs.getSinceMessageId()
    val sinceEditedAt = prefs.getSinceEditedAt()
    val res = safeCall {
      api.sync(
        sinceMessageId = sinceId,
        activeChatId = activeChatId,
        sinceEditedAt = sinceEditedAt,
      )
    }
    if (res is ApiResult.Success) {
      val sync = res.data
      prefs.updateSyncCursor(sync.latestMessageId, sync.syncTime)
      val allMsgs = sync.newMessages + sync.updatedMessages
      val changedAutoDelete =
        sync.chatAutoDelete.mapNotNull { (k, secs) ->
          val cid = k.toLongOrNull() ?: return@mapNotNull null
          if (lastSyncedAutoDelete[cid] == secs) null else cid to secs
        }
      val changedThemes =
        sync.chatThemes.mapNotNull { (k, theme) ->
          val cid = k.toLongOrNull() ?: return@mapNotNull null
          if (lastSyncedThemes[cid] == theme) null else cid to theme
        }
      val changedReactionSigs = HashMap<Long, String>()
      val changedReactions =
        if (activeChatId != null && activeChatId > 0L && sync.activeChatReactions.isNotEmpty()) {
          sync.activeChatReactions.filter { (k, list) ->
            val mid = k.toLongOrNull() ?: return@filter false
            val sig =
              list.joinToString(",") { "${it.emoji}:${it.count}:${if (it.reactedByMe) 1 else 0}" }
            if (lastSyncedReactionSignatures[mid] == sig) {
              false
            } else {
              changedReactionSigs[mid] = sig
              true
            }
          }
        } else {
          emptyMap()
        }
      val hasDbChanges =
        allMsgs.isNotEmpty() ||
          sync.deletedMessages.isNotEmpty() ||
          sync.deletedMessageIds.isNotEmpty() ||
          changedAutoDelete.isNotEmpty() ||
          changedThemes.isNotEmpty() ||
          changedReactions.isNotEmpty()

      if (hasDbChanges) {
        withContext(Dispatchers.IO) {
          db.withTransaction {
            if (allMsgs.isNotEmpty()) {
              allMsgs
                .groupBy { it.chatId }
                .forEach { (cId, list) ->
                  val ids = list.map { it.id }.distinct()
                  val existing =
                    if (ids.size <= 500) {
                      messageDao.getMessagesByIds(uid, cId, ids).associate { it.messageId to it.messageJson }
                    } else emptyMap()
                  val changed = list.mapNotNull { msg ->
                    val json = messageAdapter.toJson(msg)
                    if (existing[msg.id] == json) null
                    else CachedMessageEntity(uid, cId, msg.id, json)
                  }
                  if (changed.isNotEmpty()) {
                    messageDao.upsertMessages(changed)
                    trimChatCache(uid, cId)
                  }
                }
            }
            if (sync.deletedMessages.isNotEmpty() || sync.deletedMessageIds.isNotEmpty()) {
              val handledIds = HashSet<Long>()
              sync.deletedMessages
                .groupBy { it.chatId }
                .forEach { (cId, refs) ->
                  val ids = refs.map { it.id }
                  handledIds.addAll(ids)
                  val idSet = ids.toHashSet()
                  memoryMessagesCache.get(cId)?.let { cached ->
                    memoryMessagesCache.put(cId, cached.filterNot { it.id in idSet })
                  }
                  ids.chunked(500).forEach { chunk ->
                    messageDao.deleteMessagesInChatByIds(uid, cId, chunk)
                  }
                  clearPinnedMessageIfMatches(uid, cId, ids)
                }
              val remainingIds = sync.deletedMessageIds.filter { it !in handledIds }
              if (remainingIds.isNotEmpty()) {
                val remSet = remainingIds.toHashSet()
                memoryMessagesCache.snapshot().forEach { (cid, list) ->
                  if (list.any { it.id in remSet }) {
                    memoryMessagesCache.put(cid, list.filterNot { it.id in remSet })
                  }
                }
                remainingIds.chunked(500).forEach { chunk ->
                  messageDao.deleteMessagesByIds(uid, chunk)
                }
                clearPinnedMessageAcrossChats(uid, remSet)
              }
            }
            changedAutoDelete.forEach { (cId, secs) ->
              patchCachedChat(uid, cId) { it.copy(autoDeleteSeconds = secs) }
            }
            changedThemes.forEach { (cId, theme) ->
              patchCachedChat(uid, cId) { it.copy(themeColor = theme) }
            }
            if (activeChatId != null && activeChatId > 0L && changedReactions.isNotEmpty()) {
              patchCachedChatReactionsMapInTx(uid, activeChatId, changedReactions)
            }
          }
        }
        changedAutoDelete.forEach { (cId, secs) -> lastSyncedAutoDelete[cId] = secs }
        changedThemes.forEach { (cId, theme) -> lastSyncedThemes[cId] = theme }
        if (changedReactionSigs.isNotEmpty()) {
          if (lastSyncedReactionSignatures.size > 2000) {
            lastSyncedReactionSignatures.clear()
          }
          changedReactionSigs.forEach { (mId, sig) -> lastSyncedReactionSignatures[mId] = sig }
        }
      }
    }
    return res
  }

  // 5.9 Reports
  suspend fun submitReport(request: ReportRequest): ApiResult<ReportResponseDto> = safeCall {
    api.submitReport(request)
  }

  // 5.10 Ads
  suspend fun getActiveAds(): ApiResult<AdsWrapperDto> = safeCall { api.getActiveAds() }

  suspend fun trackAdViewOnce(adId: Long) {
    if (viewedAdIdsThisSession.add(adId)) {
      safeCall { api.trackAdView(adId) }
    }
  }

  fun pruneTrackedAdViews(activeIds: Set<Long>) {
    synchronized(viewedAdIdsThisSession) {
      viewedAdIdsThisSession.retainAll(activeIds)
    }
  }

  suspend fun trackAdClick(adId: Long): ApiResult<GenericActionResponseDto> = safeCall {
    api.trackAdClick(adId)
  }

  // [78] Global Resolve (supports 2..32 char @handles via query param with path fallback)
  suspend fun resolveUsername(username: String): ApiResult<ResolveResponseDto> {
    val clean = username.trim().removePrefix("@")
    val queryRes = safeCall { api.resolveUsernameQuery(clean) }
    if (queryRes is ApiResult.Success || (queryRes is ApiResult.Error && queryRes.httpCode != 404)) {
      return queryRes
    }
    return safeCall { api.resolveUsername(clean) }
  }

  // Saved GIFs Sync (Zero-Reupload)
  suspend fun listSavedGifs(): ApiResult<SavedGifsResponse> = safeCall { api.listSavedGifs() }

  suspend fun saveGifToServer(req: SaveGifRequest): ApiResult<SaveGifResponse> = safeCall {
    api.saveGif(req)
  }

  suspend fun deleteSavedGifFromServer(
    id: Long? = null,
    mediaUrl: String? = null,
  ): ApiResult<GenericActionResponseDto> = safeCall {
    api.deleteSavedGif(DeleteGifRequest(id = id, url = mediaUrl, mediaUrl = mediaUrl))
  }

  // Pure P2P WebRTC Calls
  suspend fun startCall(chatId: Long, callType: String): ApiResult<CallActionResponseDto> = safeCall {
    api.startCall(chatId, StartCallRequest(callType = callType))
  }

  suspend fun getActiveCalls(): ApiResult<ActiveCallsResponseDto> = safeCall {
    api.getActiveCalls()
  }

  suspend fun getChatActiveCall(chatId: Long): ApiResult<ActiveCallsResponseDto> = safeCall {
    api.getChatActiveCall(chatId)
  }

  suspend fun joinCall(
    callId: Long,
    isVideoOn: Boolean = false,
    isMuted: Boolean = false,
  ): ApiResult<CallActionResponseDto> = safeCall {
    api.joinCall(callId, JoinCallRequest(isVideoOn = isVideoOn, isMuted = isMuted))
  }

  suspend fun declineCall(callId: Long): ApiResult<GenericActionResponseDto> = safeCall {
    api.declineCall(callId)
  }

  suspend fun leaveCall(
    callId: Long,
    endForAll: Boolean = false,
  ): ApiResult<GenericActionResponseDto> = safeCall {
    api.leaveCall(callId, LeaveCallRequest(endForAll = endForAll))
  }

  suspend fun sendCallSignal(
    callId: Long,
    toUserId: Long,
    type: String,
    payload: String,
  ): ApiResult<GenericActionResponseDto> = safeCall {
    api.sendCallSignal(
      callId,
      SendCallSignalRequest(toUserId = toUserId, type = type, signalType = type, payload = payload),
    )
  }

  suspend fun pollCall(
    callId: Long,
    sinceSignalId: Long,
  ): ApiResult<CallPollResponseDto> = safeCall {
    api.pollCall(callId, sinceSignalId = sinceSignalId)
  }

  suspend fun updateCallState(
    callId: Long,
    request: UpdateCallStateRequest,
  ): ApiResult<CallActionResponseDto> = safeCall {
    api.updateCallState(callId, request)
  }

  suspend fun kickCallParticipant(
    callId: Long,
    targetUserId: Long,
  ): ApiResult<CallActionResponseDto> = safeCall {
    api.kickCallParticipant(callId, KickCallParticipantRequest(targetUserId = targetUserId))
  }

  // ==================== v4.5.0 «خانه» Anime Hub (Lightweight Server Endpoints Only) ====================

  suspend fun getAnimeAccess(): ApiResult<AnimeAccessDto> = safeCall {
    api.getAnimeAccess()
  }

  suspend fun getAnimeSites(): ApiResult<AnimeSitesResponseDto> = safeCall {
    api.getAnimeSites()
  }

  suspend fun getAnimeBookmarks(): ApiResult<AnimeBookmarksResponseDto> = safeCall {
    api.getAnimeBookmarks()
  }

  suspend fun toggleAnimeBookmark(
    request: AnimeBookmarkToggleRequest,
  ): ApiResult<AnimeBookmarkToggleResponseDto> = safeCall {
    api.toggleAnimeBookmark(request)
  }

  suspend fun deleteAnimeBookmark(
    bookmarkId: Long,
  ): ApiResult<GenericActionResponseDto> = safeCall {
    api.deleteAnimeBookmark(bookmarkId)
  }

  // ==================== v4.8.5 / v4.8.6 Lightweight Micro-Thumbnail Fetcher ====================

  suspend fun fetchMediaMicroThumb(msgId: Long): ApiResult<MediaThumbResponseDto> =
    safeCall { api.getMediaThumb(msgId = msgId, format = "json") }

  suspend fun saveMediaMicroThumb(
    msgId: Long,
    thumb: String?,
    width: Int?,
    height: Int?,
  ): ApiResult<MediaThumbResponseDto> =
    safeCall {
      api.saveMediaThumb(
        SaveMediaThumbRequest(msgId = msgId, thumb = thumb, width = width, height = height)
      )
    }
}
