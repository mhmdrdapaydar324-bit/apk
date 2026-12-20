package com.example.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import com.example.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class ChatUiState(
  val chat: ChatDto? = null,
  val messages: List<MessageDto> = emptyList(),
  val isLoadingInitial: Boolean = false,
  val isLoadingOlder: Boolean = false,
  val hasMoreOlder: Boolean = true,
  val loadOlderError: String? = null,
  val draftText: String = "",
  val replyTo: MessageDto? = null,
  val editingMessage: MessageDto? = null,
  val isSilentSend: Boolean = false,
  val slowModeWaitSeconds: Int = 0,
  val errorMessage: String? = null,
  val infoMessage: String? = null,
  val searchResults: List<MessageDto>? = null,
  val isSearching: Boolean = false,
  val contacts: List<UserDto> = emptyList(),
  val senderBadges: Map<Long, BadgeStatusDto> = emptyMap(),
  val scheduledMessages: List<ScheduledMessageDto> = emptyList(),
  val isLoadingScheduled: Boolean = false,
  val readers: List<MessageReaderDto> = emptyList(),
  val isLoadingReaders: Boolean = false,
  val pollVoters: PollVotersWrapperDto? = null,
  val isLoadingPollVoters: Boolean = false,
  val highlightedMessageId: Long? = null,
  val isPreview: Boolean = false,
  val isJoiningPreview: Boolean = false,
)

class ChatViewModel(
  private val chatId: Long,
  private val repo: CardinalRepository,
  initialIsPreview: Boolean = false,
) : ViewModel() {
  private val _uiState = MutableStateFlow(ChatUiState(isPreview = initialIsPreview))
  val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

  private var slowModeJob: Job? = null
  private var channelViewRefreshJob: Job? = null
  private var cacheObserverStarted = false
  private var lastTypingSentAt = 0L
  private var lastMarkedReadId = 0L
  private val pendingIdCounter = AtomicLong(-1L)
  private val pendingMessagesFlow = MutableStateFlow<List<MessageDto>>(emptyList())
  private val sendMutex = Mutex()
  private val failedRequests = java.util.concurrent.ConcurrentHashMap<Long, SendMessageRequest>()

  init {
    if (initialIsPreview) {
      loadPreview()
    } else {
      observeCacheAndSync()
    }
  }

  private fun loadPreview() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingInitial = true, errorMessage = null) }
      when (val res = repo.previewPublicChat(chatId, limit = 25)) {
        is ApiResult.Success -> {
          val data = res.data
          if (data.isMember) {
            _uiState.update {
              it.copy(
                isPreview = false,
                chat = data.chat ?: it.chat,
                isLoadingInitial = false,
              )
            }
            observeCacheAndSync()
          } else {
            val sorted = data.messages.distinctBy { it.id }.sortedByDescending { it.id }
            _uiState.update {
              it.copy(
                isPreview = true,
                chat = data.chat ?: it.chat,
                messages = sorted,
                hasMoreOlder = data.hasMore && sorted.isNotEmpty(),
                isLoadingInitial = false,
              )
            }
          }
        }
        is ApiResult.Error -> {
          _uiState.update {
            it.copy(
              isLoadingInitial = false,
              errorMessage = res.message.ifBlank { "خطا در بارگذاری پیش‌نمایش" },
            )
          }
        }
      }
    }
  }

  fun joinFromPreview(onJoined: (ChatDto) -> Unit = {}) {
    if (_uiState.value.isJoiningPreview) return
    viewModelScope.launch {
      _uiState.update { it.copy(isJoiningPreview = true, errorMessage = null) }
      when (val res = repo.joinChat(chatId)) {
        is ApiResult.Success -> {
          val joinedChat = res.data.chat
          _uiState.update {
            it.copy(
              isJoiningPreview = false,
              isPreview = false,
              chat = joinedChat,
              infoMessage = if (joinedChat.type == "channel") "با موفقیت عضو کانال شدید." else "با موفقیت عضو گروه شدید.",
            )
          }
          observeCacheAndSync()
          onJoined(joinedChat)
        }
        is ApiResult.Error -> {
          _uiState.update {
            it.copy(
              isJoiningPreview = false,
              errorMessage = res.message.ifBlank { "امکان عضویت در این گفت‌وگو وجود ندارد." },
            )
          }
        }
      }
    }
  }

  private fun observeCacheAndSync() {
    if (cacheObserverStarted) return
    cacheObserverStarted = true
    viewModelScope.launch {
      val uid = repo.prefs.getUserId() ?: return@launch
      val savedDraft = repo.getDraftText(chatId)
      if (savedDraft.isNotBlank()) {
        _uiState.update { if (it.draftText.isEmpty()) it.copy(draftText = savedDraft) else it }
      }
      launch {
        combine(repo.observeCachedMessages(uid, chatId), pendingMessagesFlow) { cached, pending ->
          if (pending.isEmpty()) cached else pending + cached
        }.collect { msgs ->
          if (_uiState.value.isPreview) return@collect
          _uiState.update { st ->
            val currentPin = st.chat?.pinnedMessage
            val updatedChat = if (currentPin != null && msgs.isNotEmpty() && msgs.none { it.id == currentPin.id } && !st.hasMoreOlder) {
              st.chat.copy(pinnedMessage = null)
            } else st.chat
            st.copy(messages = msgs, chat = updatedChat)
          }
          val latestId = msgs.firstOrNull { it.id > 0L }?.id
          if (latestId != null && latestId > lastMarkedReadId) {
            lastMarkedReadId = latestId
            repo.markRead(chatId, latestId)
          }
        }
      }
      _uiState.update { it.copy(isLoadingInitial = true) }
      val detailRes = repo.getChatDetail(chatId)
      val loadedChat = if (detailRes is ApiResult.Success) detailRes.data.chat else null
      if (loadedChat != null) {
        _uiState.update { it.copy(chat = loadedChat) }
      }
      val msgRes =
        if (loadedChat?.type == "channel") {
          repo.refreshChannelLatestWindow(chatId)
        } else {
          repo.syncChatMessagesDelta(chatId)
        }
      if (msgRes is ApiResult.Success) {
        mergeSenderBadges(msgRes.data.senderBadges)
        if (!msgRes.data.isDelta) {
          _uiState.update { it.copy(hasMoreOlder = msgRes.data.hasMore) }
        }
      } else if (msgRes is ApiResult.Error) {
        _uiState.update { it.copy(errorMessage = msgRes.message) }
      }
      if (loadedChat?.type == "channel") {
        startChannelViewsRefreshLoop()
      }
      _uiState.update { it.copy(isLoadingInitial = false) }
    }
  }

  private fun mergeSenderBadges(rawBadges: Map<String, BadgeStatusDto>) {
    if (rawBadges.isEmpty()) return
    val mapped = rawBadges.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
    if (mapped.isNotEmpty()) {
      _uiState.update { it.copy(senderBadges = it.senderBadges + mapped) }
    }
  }

  private fun nextClientMsgId(): String =
    "c_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"

  private fun startChannelViewsRefreshLoop() {
    if (channelViewRefreshJob?.isActive == true) return
    channelViewRefreshJob =
      viewModelScope.launch {
        while (true) {
          delay(10000L)
          if (_uiState.value.chat?.type == "channel") {
            val res = repo.refreshChannelLatestWindow(chatId)
            if (res is ApiResult.Success) {
              mergeSenderBadges(res.data.senderBadges)
            }
          }
        }
      }
  }

  fun refreshDetail() {
    if (_uiState.value.isPreview) {
      loadPreview()
      return
    }
    viewModelScope.launch {
      val res = repo.getChatDetail(chatId)
      if (res is ApiResult.Success) {
        _uiState.update { it.copy(chat = res.data.chat) }
        if (res.data.chat.type == "channel") {
          startChannelViewsRefreshLoop()
        }
      }
    }
  }

  fun loadOlderMessages() {
    val state = _uiState.value
    if (state.isLoadingOlder || !state.hasMoreOlder) return
    val oldestId = state.messages.filter { it.id > 0L }.minOfOrNull { it.id } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingOlder = true, loadOlderError = null) }
      val res =
        if (state.isPreview) {
          repo.loadPreviewOlderMessages(chatId, oldestId, limit = 30)
        } else {
          repo.loadOlderMessages(chatId, oldestId)
        }
      when (res) {
        is ApiResult.Success -> {
          mergeSenderBadges(res.data.senderBadges)
          _uiState.update { st ->
            val mergedMessages =
              if (st.isPreview) {
                (st.messages + res.data.messages).distinctBy { it.id }.sortedByDescending { it.id }
              } else {
                st.messages
              }
            st.copy(
              messages = mergedMessages,
              isLoadingOlder = false,
              loadOlderError = null,
              hasMoreOlder = res.data.hasMore && res.data.messages.isNotEmpty(),
            )
          }
        }
        is ApiResult.Error -> {
          _uiState.update {
            it.copy(
              isLoadingOlder = false,
              loadOlderError = res.message.ifBlank { "خطا در بارگذاری پیام‌های قدیمی‌تر" },
            )
          }
        }
      }
    }
  }

  /**
   * Auto-pages backwards up to 6 pages (240 msgs) until [targetMsgId] is loaded, then highlights it.
   */
  fun jumpToMessage(targetMsgId: Long, onFound: (Long) -> Unit) {
    if (targetMsgId <= 0L) return
    if (_uiState.value.messages.any { it.id == targetMsgId }) {
      triggerHighlight(targetMsgId)
      onFound(targetMsgId)
      return
    }
    viewModelScope.launch {
      var pagesFetched = 0
      while (pagesFetched < 6 && _uiState.value.hasMoreOlder) {
        val oldestId = _uiState.value.messages.filter { it.id > 0L }.minOfOrNull { it.id } ?: break
        _uiState.update { it.copy(isLoadingOlder = true, loadOlderError = null) }
        val res = repo.loadOlderMessages(chatId, oldestId)
        if (res is ApiResult.Success) {
          mergeSenderBadges(res.data.senderBadges)
          _uiState.update {
            it.copy(
              isLoadingOlder = false,
              hasMoreOlder = res.data.hasMore && res.data.messages.isNotEmpty(),
            )
          }
          pagesFetched++
          if (res.data.messages.any { it.id == targetMsgId } || _uiState.value.messages.any { it.id == targetMsgId }) {
            delay(80L)
            triggerHighlight(targetMsgId)
            onFound(targetMsgId)
            return@launch
          }
        } else {
          _uiState.update { it.copy(isLoadingOlder = false) }
          break
        }
      }
      _uiState.update { it.copy(errorMessage = "پیام موردنظر یافت نشد.") }
    }
  }

  private fun triggerHighlight(messageId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(highlightedMessageId = messageId) }
      delay(2100L)
      _uiState.update { if (it.highlightedMessageId == messageId) it.copy(highlightedMessageId = null) else it }
    }
  }

  fun onDraftChanged(text: String) {
    if (_uiState.value.isPreview) return
    _uiState.update { it.copy(draftText = text) }
    val isEditing = _uiState.value.editingMessage != null
    if (!isEditing) {
      viewModelScope.launch { repo.saveDraft(chatId, text) }
    }
    val now = System.currentTimeMillis()
    if (text.isNotBlank() && now - lastTypingSentAt > 4000L) {
      lastTypingSentAt = now
      viewModelScope.launch { repo.sendTyping(chatId, true) }
    }
  }

  fun toggleSilentSend() {
    _uiState.update { it.copy(isSilentSend = !it.isSilentSend) }
  }

  fun setReplyTo(message: MessageDto?) {
    _uiState.update { it.copy(replyTo = message, editingMessage = null) }
  }

  fun startEditing(message: MessageDto) {
    _uiState.update {
      it.copy(editingMessage = message, replyTo = null, draftText = message.body.orEmpty())
    }
  }

  fun cancelEditingOrReply() {
    _uiState.update {
      val clearedDraft = if (it.editingMessage != null) "" else it.draftText
      it.copy(editingMessage = null, replyTo = null, draftText = clearedDraft)
    }
  }

  fun sendTextOrEdit(scheduledAtIso: String? = null) {
    val state = _uiState.value
    val rawBody = state.draftText.trim()
    if (rawBody.isEmpty()) return
    val body = if (state.editingMessage == null) Formatters.processSlashCommand(rawBody) else rawBody

    val editing = state.editingMessage
    if (editing != null) {
      val previousDraft = state.draftText
      _uiState.update { it.copy(editingMessage = null, draftText = "") }
      viewModelScope.launch {
        when (val res = repo.editMessage(editing.id, body)) {
          is ApiResult.Success -> Unit
          is ApiResult.Error ->
            _uiState.update {
              it.copy(
                editingMessage = if (it.editingMessage == null) editing else it.editingMessage,
                draftText = it.draftText.ifEmpty { previousDraft },
                errorMessage = res.message,
              )
            }
        }
      }
      return
    }

    if (state.slowModeWaitSeconds > 0 && scheduledAtIso.isNullOrBlank()) return

    val replyTarget = state.replyTo?.takeIf { it.id > 0L }
    val previousDraft = state.draftText
    val isSilent = state.isSilentSend

    if (!scheduledAtIso.isNullOrBlank()) {
      _uiState.update { it.copy(draftText = "", replyTo = null, isSilentSend = false) }
      viewModelScope.launch {
        repo.clearDraft(chatId)
        val req = SendMessageRequest(
          messageType = "text",
          body = body,
          replyToId = replyTarget?.id,
          isSilent = isSilent,
          scheduledAt = scheduledAtIso,
          clientMsgId = nextClientMsgId(),
        )
        when (val res = repo.sendMessage(chatId, req)) {
          is ApiResult.Success -> {
            _uiState.update { it.copy(infoMessage = "پیام زمان‌بندی شد.") }
            refreshDetail()
            loadScheduledMessages()
          }
          is ApiResult.Error -> {
            _uiState.update { it.copy(draftText = it.draftText.ifEmpty { previousDraft }, errorMessage = res.message) }
          }
        }
      }
      return
    }

    val tempId = pendingIdCounter.getAndDecrement()
    val pendingMsg =
      MessageDto(
        id = tempId,
        chatId = chatId,
        messageType = "text",
        body = body,
        replyToId = replyTarget?.id,
        replyTo =
          replyTarget?.let {
            ReplyPreviewDto(
              id = it.id,
              senderId = it.senderId,
              senderName = it.sender?.fullName,
              messageType = it.messageType,
              body = it.body,
            )
          },
        isMine = true,
        isSilent = isSilent,
        deliveryStatus = "sending",
        createdAt = nowUtcIso(),
      )

    _uiState.update { it.copy(draftText = "", replyTo = null, isSilentSend = false) }
    pendingMessagesFlow.update { listOf(pendingMsg) + it }
    viewModelScope.launch {
      repo.clearDraft(chatId)
      repo.sendTyping(chatId, false)
    }

    val clientMsgId = nextClientMsgId()
    val req =
      SendMessageRequest(
        messageType = "text",
        body = body,
        replyToId = replyTarget?.id,
        isSilent = isSilent,
        clientMsgId = clientMsgId,
      )
    failedRequests[tempId] = req

    viewModelScope.launch {
      sendMutex.withLock {
        when (val res = repo.sendMessage(chatId, req)) {
          is ApiResult.Success -> {
            failedRequests.remove(tempId)
            pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
          }
          is ApiResult.Error -> {
            pendingMessagesFlow.update { list ->
              list.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
            }
            if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
              startSlowModeCountdown(res.waitSeconds)
            }
            _uiState.update { it.copy(errorMessage = res.message) }
          }
        }
      }
    }
  }

  fun sendQuickMessage(rawBody: String) {
    val body = rawBody.trim()
    val state = _uiState.value
    if (body.isEmpty() || state.slowModeWaitSeconds > 0) return
    val replyTarget = state.replyTo?.takeIf { it.id > 0L }
    val tempId = pendingIdCounter.getAndDecrement()
    val pendingMsg =
      MessageDto(
        id = tempId,
        chatId = chatId,
        messageType = "text",
        body = body,
        replyToId = replyTarget?.id,
        isMine = true,
        deliveryStatus = "sending",
        createdAt = nowUtcIso(),
      )
    val req =
      SendMessageRequest(
        messageType = "text",
        body = body,
        replyToId = replyTarget?.id,
        clientMsgId = nextClientMsgId(),
      )
    failedRequests[tempId] = req
    _uiState.update { it.copy(replyTo = null) }
    pendingMessagesFlow.update { listOf(pendingMsg) + it }
    viewModelScope.launch {
      sendMutex.withLock {
        when (val res = repo.sendMessage(chatId, req)) {
          is ApiResult.Success -> {
            failedRequests.remove(tempId)
            pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
          }
          is ApiResult.Error -> {
            pendingMessagesFlow.update { list ->
              list.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
            }
            if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
              startSlowModeCountdown(res.waitSeconds)
            }
            _uiState.update { it.copy(errorMessage = res.message) }
          }
        }
      }
    }
  }

  fun retryFailedMessage(tempId: Long) {
    val req = failedRequests[tempId] ?: return
    pendingMessagesFlow.update { list ->
      list.map { if (it.id == tempId) it.copy(deliveryStatus = "sending") else it }
    }
    viewModelScope.launch {
      sendMutex.withLock {
        when (val res = repo.sendMessage(chatId, req)) {
          is ApiResult.Success -> {
            failedRequests.remove(tempId)
            pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
          }
          is ApiResult.Error -> {
            pendingMessagesFlow.update { list ->
              list.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
            }
            if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
              startSlowModeCountdown(res.waitSeconds)
            }
            _uiState.update { it.copy(errorMessage = res.message) }
          }
        }
      }
    }
  }

  fun deleteFailedMessage(tempId: Long) {
    failedRequests.remove(tempId)
    pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
  }

  private fun nowUtcIso(): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
      .apply { timeZone = TimeZone.getTimeZone("UTC") }
      .format(Date())

  fun sendMediaLink(mediaUrl: String, messageType: String, caption: String?) {
    if (mediaUrl.isBlank()) return
    viewModelScope.launch {
      val req =
        SendMessageRequest(
          messageType = messageType,
          mediaUrl = mediaUrl.trim(),
          body = caption?.trim()?.ifBlank { null },
          replyToId = _uiState.value.replyTo?.id,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.sendMessage(chatId, req)) {
        is ApiResult.Success -> _uiState.update { it.copy(replyTo = null) }
        is ApiResult.Error -> {
          if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
            startSlowModeCountdown(res.waitSeconds)
          }
          _uiState.update { it.copy(errorMessage = res.message) }
        }
      }
    }
  }

  fun loadContactsForShare() {
    viewModelScope.launch {
      val res = repo.getContacts()
      if (res is ApiResult.Success) {
        _uiState.update { it.copy(contacts = res.data.contacts) }
      }
    }
  }

  fun sendContactMessage(contactUserId: Long) {
    viewModelScope.launch {
      val req =
        SendMessageRequest(
          messageType = "contact",
          contactUserId = contactUserId,
          replyToId = _uiState.value.replyTo?.id,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.sendMessage(chatId, req)) {
        is ApiResult.Success -> _uiState.update { it.copy(replyTo = null) }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  private fun startSlowModeCountdown(seconds: Int) {
    slowModeJob?.cancel()
    slowModeJob =
      viewModelScope.launch {
        var remaining = seconds
        while (remaining > 0) {
          _uiState.update { it.copy(slowModeWaitSeconds = remaining) }
          delay(1000L)
          remaining--
        }
        _uiState.update { it.copy(slowModeWaitSeconds = 0) }
      }
  }

  fun toggleReaction(messageId: Long, emoji: String) {
    viewModelScope.launch {
      when (val res = repo.toggleReaction(messageId, emoji)) {
        is ApiResult.Success -> repo.syncChatMessagesDelta(chatId)
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun deleteMessage(messageId: Long) {
    viewModelScope.launch {
      // Optimistically clear pinned bar immediately if this is the pinned message
      _uiState.update { st ->
        val pinned = st.chat?.pinnedMessage
        if (pinned != null && pinned.id == messageId) {
          st.copy(chat = st.chat.copy(pinnedMessage = null))
        } else st
      }
      when (val res = repo.deleteMessage(messageId, chatId)) {
        is ApiResult.Success -> {
          repo.syncChatMessagesDelta(chatId)
          refreshDetail()
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun toggleStarMessage(message: MessageDto, hasVipAccess: Boolean) {
    val targetStar = !message.isStarred
    if (targetStar && !hasVipAccess) {
      _uiState.update {
        it.copy(errorMessage = "★ امکان نشان‌کردن پیام‌ها فقط برای دارندگان تیک طلایی ویژه (VIP) یا تیک آبی رسمی فعال است.")
      }
      return
    }
    viewModelScope.launch {
      when (val res = repo.toggleStarMessage(message.id, targetStar)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(
              messages = st.messages.map {
                if (it.id == message.id) it.copy(isStarred = res.data.isStarred) else it
              },
              infoMessage = if (res.data.isStarred) "پیام نشان‌دار شد ★" else "نشان ستاره برداشته شد.",
            )
          }
          repo.syncChatMessagesDelta(chatId)
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun loadReaders(messageId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingReaders = true, readers = emptyList()) }
      when (val res = repo.getMessageReaders(messageId)) {
        is ApiResult.Success -> _uiState.update { it.copy(isLoadingReaders = false, readers = res.data.readers) }
        is ApiResult.Error -> _uiState.update { it.copy(isLoadingReaders = false, errorMessage = res.message) }
      }
    }
  }

  fun loadScheduledMessages() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingScheduled = true) }
      when (val res = repo.getScheduledMessages(chatId)) {
        is ApiResult.Success -> _uiState.update { it.copy(isLoadingScheduled = false, scheduledMessages = res.data.scheduledMessages) }
        is ApiResult.Error -> _uiState.update { it.copy(isLoadingScheduled = false, errorMessage = res.message) }
      }
    }
  }

  fun sendScheduledNow(scheduledId: Long) {
    viewModelScope.launch {
      when (val res = repo.sendScheduledNow(scheduledId)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(
              scheduledMessages = st.scheduledMessages.filterNot { it.id == scheduledId },
              infoMessage = "پیام زمان‌بندی‌شده ارسال شد.",
            )
          }
          refreshDetail()
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun deleteScheduledMessage(scheduledId: Long) {
    viewModelScope.launch {
      when (val res = repo.deleteScheduledMessage(scheduledId)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(scheduledMessages = st.scheduledMessages.filterNot { it.id == scheduledId })
          }
          refreshDetail()
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun createPoll(request: CreatePollRequest) {
    viewModelScope.launch {
      val req = request.copy(
        isSilent = _uiState.value.isSilentSend,
        replyToId = _uiState.value.replyTo?.id,
        clientMsgId = nextClientMsgId(),
      )
      when (val res = repo.createPoll(chatId, req)) {
        is ApiResult.Success -> _uiState.update { it.copy(replyTo = null, isSilentSend = false) }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun votePoll(messageId: Long, optionIndexes: List<Int>) {
    viewModelScope.launch {
      when (val res = repo.votePoll(messageId, optionIndexes)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(messages = st.messages.map { if (it.id == messageId) it.copy(poll = res.data.poll) else it })
          }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun loadPollVoters(messageId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingPollVoters = true, pollVoters = null) }
      when (val res = repo.getPollVoters(messageId)) {
        is ApiResult.Success -> _uiState.update { it.copy(isLoadingPollVoters = false, pollVoters = res.data) }
        is ApiResult.Error -> _uiState.update { it.copy(isLoadingPollVoters = false, errorMessage = res.message) }
      }
    }
  }

  fun closePoll(messageId: Long) {
    viewModelScope.launch {
      when (val res = repo.closePoll(messageId)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(messages = st.messages.map { if (it.id == messageId) it.copy(poll = res.data.poll) else it })
          }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun setAutoDelete(seconds: Int) {
    viewModelScope.launch {
      when (val res = repo.setChatAutoDelete(chatId, seconds)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(
              chat = st.chat?.copy(autoDeleteSeconds = res.data.autoDeleteSeconds),
              infoMessage = "تایمر حذف خودکار: ${Formatters.formatAutoDelete(res.data.autoDeleteSeconds)}",
            )
          }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun setChatTheme(themeColor: String) {
    viewModelScope.launch {
      when (val res = repo.setChatTheme(chatId, themeColor)) {
        is ApiResult.Success -> {
          _uiState.update { st -> st.copy(chat = st.chat?.copy(themeColor = res.data.themeColor)) }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun pinMessage(messageId: Long, pinForBoth: Boolean = false) {
    viewModelScope.launch {
      when (val res = repo.pinMessage(chatId, messageId, pinForBoth)) {
        is ApiResult.Success -> {
          refreshDetail()
          _uiState.update {
            it.copy(
              infoMessage = if (pinForBoth) "پیام برای هر دو طرف سنجاق شد." else "پیام سنجاق شد."
            )
          }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun unpinMessage(unpinForBoth: Boolean = false) {
    viewModelScope.launch {
      when (val res = repo.unpinMessage(chatId, unpinForBoth)) {
        is ApiResult.Success -> refreshDetail()
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun bulkDeleteMessages(
    messageIds: List<Long>,
    onCompleted: (deletedCount: Int, skippedCount: Int) -> Unit,
  ) {
    val cleanIds = messageIds.filter { it > 0L }.distinct()
    if (cleanIds.isEmpty()) {
      onCompleted(0, 0)
      return
    }
    viewModelScope.launch {
      _uiState.update { st ->
        val pinned = st.chat?.pinnedMessage
        if (pinned != null && pinned.id in cleanIds) {
          st.copy(chat = st.chat.copy(pinnedMessage = null))
        } else st
      }
      when (val res = repo.bulkDeleteMessages(chatId, cleanIds)) {
        is ApiResult.Success -> {
          refreshDetail()
          onCompleted(res.data.deletedMessageIds.size, res.data.skippedMessageIds.size)
        }
        is ApiResult.Error -> {
          _uiState.update { it.copy(errorMessage = res.message) }
        }
      }
    }
  }

  fun forwardMessage(sourceMessageId: Long, targetChatId: Long) {
    viewModelScope.launch {
      when (val res = repo.forwardMessage(targetChatId, sourceMessageId)) {
        is ApiResult.Success -> _uiState.update { it.copy(infoMessage = "پیام هدایت شد.") }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun forwardMessages(sourceMessageIds: List<Long>, targetChatId: Long) {
    val cleanIds = sourceMessageIds.filter { it > 0L }.distinct().sorted()
    if (cleanIds.isEmpty()) return
    if (cleanIds.size == 1) {
      forwardMessage(cleanIds.first(), targetChatId)
      return
    }
    viewModelScope.launch {
      var successCount = 0
      var lastError: String? = null
      for (msgId in cleanIds) {
        when (val res = repo.forwardMessage(targetChatId, msgId)) {
          is ApiResult.Success -> successCount++
          is ApiResult.Error -> lastError = res.message
        }
      }
      if (successCount > 0 && lastError == null) {
        _uiState.update { it.copy(infoMessage = "$successCount پیام هدایت شد.") }
      } else if (successCount > 0) {
        _uiState.update { it.copy(infoMessage = "$successCount پیام هدایت شد؛ برخی ارسال نشدند.") }
      } else if (lastError != null) {
        _uiState.update { it.copy(errorMessage = lastError) }
      }
    }
  }

  fun searchMessages(query: String) {
    if (query.isBlank()) {
      _uiState.update { it.copy(searchResults = null, isSearching = false) }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isSearching = true) }
      when (val res = repo.searchChatMessages(chatId, query)) {
        is ApiResult.Success ->
          _uiState.update { it.copy(searchResults = res.data.messages, isSearching = false) }
        is ApiResult.Error ->
          _uiState.update { it.copy(isSearching = false, errorMessage = res.message) }
      }
    }
  }

  fun clearSearch() {
    _uiState.update { it.copy(searchResults = null, isSearching = false) }
  }

  fun toggleMute() {
    viewModelScope.launch {
      when (val res = repo.toggleMute(chatId)) {
        is ApiResult.Success -> refreshDetail()
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun clearHistory(forBoth: Boolean) {
    viewModelScope.launch {
      _uiState.update { st -> st.copy(chat = st.chat?.copy(pinnedMessage = null)) }
      when (val res = repo.clearHistory(chatId, forBoth)) {
        is ApiResult.Success -> {
          refreshDetail()
          _uiState.update { it.copy(infoMessage = "تاریخچه پیام‌ها پاک شد.") }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun blockOrUnblockPeer(peerId: Long, currentlyBlocked: Boolean) {
    viewModelScope.launch {
      val res = if (currentlyBlocked) repo.unblockUser(peerId) else repo.blockUser(peerId)
      when (res) {
        is ApiResult.Success -> refreshDetail()
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun submitReport(targetType: String, targetId: Long, reason: String, details: String?) {
    viewModelScope.launch {
      val req =
        ReportRequest(
          targetType = targetType,
          targetId = targetId,
          chatId = chatId,
          reason = reason.trim(),
          details = details?.trim()?.ifBlank { null },
        )
      when (val res = repo.submitReport(req)) {
        is ApiResult.Success ->
          _uiState.update { it.copy(infoMessage = "گزارش تخلف شما ثبت و به مدیریت ارسال شد.") }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun clearFeedback() {
    _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
  }

  class Factory(
    private val chatId: Long,
    private val repo: CardinalRepository,
    private val isPreview: Boolean = false,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      ChatViewModel(chatId, repo, isPreview) as T
  }
}
