package com.example.ui.viewmodel

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.CardinalApplication
import com.example.data.media.BlurredThumbBitmapCache
import com.example.data.media.CardinalDownloadManager
import com.example.data.media.DownloadCategory
import com.example.data.media.GifItem
import com.example.data.media.MediaAspectRatioCache
import com.example.data.media.MediaPreviewMeta
import com.example.data.media.MediaThumbnailGenerator
import com.example.data.media.PomfUploadResult
import com.example.data.media.PomfValidationResult
import com.example.data.media.RecordedVoiceFile
import com.example.data.model.*
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.sync.CardinalSyncEngine
import com.example.util.Formatters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Immutable
data class PendingMediaUploadState(
  val tempMessageId: Long,
  val chatId: Long,
  val progress: Float = 0.02f,
  val isFailed: Boolean = false,
  val errorMessage: String? = null,
  val localUri: Uri? = null,
  val localFile: File? = null,
  val filename: String,
  val sizeBytes: Long,
  val messageType: String,
  val mimeType: String? = null,
  val extension: String = "",
  val caption: String? = null,
  val replyToId: Long? = null,
  val isSilent: Boolean = false,
  val isVoice: Boolean = false,
  val sendAsFile: Boolean = false,
  val sendAsGif: Boolean = false,
  val isGif: Boolean = false,
  val durationSec: Int? = null,
  val waveform: List<Int>? = null,
)

@Immutable
data class ChatUiState(
  val activeChatId: Long = 0L,
  val createdChatId: Long? = null,
  val pendingPeerId: Long = 0L,
  val pendingPeerUser: UserDto? = null,
  val chat: ChatDto? = null,
  val messages: List<MessageDto> = emptyList(),
  val isLoadingInitial: Boolean = false,
  val isLoadingOlder: Boolean = false,
  val isLoadingNewer: Boolean = false,
  val hasMoreOlder: Boolean = true,
  val hasMoreNewer: Boolean = false,
  val isDetachedWindow: Boolean = false,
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
  val pendingScrollToMessageId: Long? = null,
  val sessionUnreadAfterId: Long? = null,
  val sessionUnreadCount: Int = 0,
  val isPreview: Boolean = false,
  val isJoiningPreview: Boolean = false,
  val composerSyncNonce: Long = 0L,
)

class ChatViewModel(
  initialChatId: Long,
  private val repo: CardinalRepository,
  initialIsPreview: Boolean = false,
  private val initialJumpMessageId: Long? = null,
  private val pendingPeerId: Long = 0L,
  private val syncEngine: CardinalSyncEngine? = null,
  initialChat: ChatDto? = null,
) : ViewModel() {
  private var currentChatId: Long = initialChatId

  private val prehydratedMessages: List<MessageDto> =
    if (!initialIsPreview && initialChatId > 0L) {
      val initialCap =
        when {
          com.example.CardinalApplication.effectiveUltraLowEnd -> 12
          com.example.CardinalApplication.effectiveLowRam -> 18
          else -> 30
        }
      repo.getMemoryCachedMessages(initialChatId).take(initialCap)
    } else {
      emptyList()
    }

  private val _uiState =
    MutableStateFlow(
      ChatUiState(
        activeChatId = initialChatId,
        pendingPeerId = pendingPeerId,
        chat = initialChat,
        messages = prehydratedMessages,
        isPreview = initialIsPreview,
      )
    )
  val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

  private var slowModeJob: Job? = null
  private var channelViewRefreshJob: Job? = null
  private var draftSaveJob: Job? = null
  private var cacheObserverJob: Job? = null
  private var heldHistoryChatId = 0L
  private var cacheObserverStarted = false
  private var searchJob: Job? = null
  private var savedDraftBeforeEdit: String? = null
  @Volatile private var isUserAtBottom: Boolean = true
  private var lastTypingSentAt = 0L
  private var lastMarkedReadId = 0L
  private var unreadSnapshotCaptured = false
  private var initialServerSyncCompleted = false
  private val pendingIdCounter = AtomicLong(-1L)
  private val pendingMessagesFlow = MutableStateFlow<List<MessageDto>>(emptyList())
  private val _pendingMediaUploadsFlow =
    MutableStateFlow<Map<Long, PendingMediaUploadState>>(emptyMap())
  val pendingMediaUploadsFlow: StateFlow<Map<Long, PendingMediaUploadState>> =
    _pendingMediaUploadsFlow.asStateFlow()
  private val uploadJobs = ConcurrentHashMap<Long, Job>()
  private val uploadProgressEmitAt = ConcurrentHashMap<Long, Long>()
  private val uploadSemaphore = Semaphore(permits = 2)
  private val sendMutex = Mutex()
  private val failedRequests = ConcurrentHashMap<Long, SendMessageRequest>()
  private val reactionJobs = ConcurrentHashMap<Long, Job>()

  fun setViewportAtBottom(atBottom: Boolean) {
    isUserAtBottom = atBottom
  }

  init {
    when {
      initialChatId == 0L && pendingPeerId > 0L -> loadPendingPeer()
      initialIsPreview -> loadPreview(aroundId = initialJumpMessageId)
      else -> observeCacheAndSync()
    }
  }

  private fun loadPendingPeer() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingInitial = true, errorMessage = null) }
      when (val res = repo.getUser(pendingPeerId)) {
        is ApiResult.Success -> {
          val u = res.data.user
          val existingId = res.data.existingChatId
          if (existingId != null && existingId > 0L && res.data.existingChatHasMessages) {
            currentChatId = existingId
            _uiState.update {
              it.copy(
                activeChatId = existingId,
                createdChatId = existingId,
                pendingPeerUser = u,
                isLoadingInitial = false,
              )
            }
            observeCacheAndSync()
          } else {
            val syntheticChat =
              ChatDto(
                id = 0L,
                type = "private",
                title = u.fullName,
                avatarUrl = u.avatarUrl,
                avatarColor = u.avatarColor,
                avatarIsHeavy = u.avatarIsHeavy,
                isVerifiedBlue = u.isVerifiedBlue,
                isPremiumYellow = u.isPremiumYellow,
                yellowBadgeExpiresAt = u.yellowBadgeExpiresAt,
                isPremiumRed = u.isPremiumRed || u.canAccessAnimeHome,
                redBadgeExpiresAt = u.redBadgeExpiresAt,
                peer = u,
                canPost = true,
              )
            _uiState.update {
              it.copy(
                pendingPeerUser = u,
                chat = syntheticChat,
                messages = emptyList(),
                hasMoreOlder = false,
                hasMoreNewer = false,
                isLoadingInitial = false,
              )
            }
          }
        }
        is ApiResult.Error -> {
          _uiState.update {
            it.copy(
              isLoadingInitial = false,
              errorMessage = res.message.ifBlank { "خطا در بارگذاری اطلاعات کاربر" },
            )
          }
        }
      }
    }
  }

  private suspend fun ensureRealChatCreated(): Long? {
    if (currentChatId > 0L) return currentChatId
    if (pendingPeerId <= 0L) return null
    return when (val res = repo.startPrivateChat(StartPrivateChatRequest(peerUserId = pendingPeerId))) {
      is ApiResult.Success -> {
        val realId = res.data.chat.id
        currentChatId = realId
        _uiState.update {
          it.copy(
            activeChatId = realId,
            createdChatId = realId,
            chat = res.data.chat,
          )
        }
        repo.refreshChats()
        observeCacheAndSync()
        realId
      }
      is ApiResult.Error -> {
        _uiState.update { it.copy(errorMessage = res.message) }
        null
      }
    }
  }

  private fun loadPreview(aroundId: Long? = null) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingInitial = true, errorMessage = null) }
      when (val res = repo.previewPublicChat(currentChatId, limit = 30, aroundId = aroundId)) {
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
            val hasMoreBefore = data.hasMoreBefore ?: data.hasMore
            val hasMoreAfter = data.hasMoreAfter == true
            val jumpTarget = aroundId?.takeIf { id -> id > 0L && sorted.any { it.id == id } }
            _uiState.update {
              it.copy(
                isPreview = true,
                chat = data.chat ?: it.chat,
                messages = sorted,
                hasMoreOlder = hasMoreBefore && sorted.isNotEmpty(),
                hasMoreNewer = hasMoreAfter,
                isDetachedWindow = hasMoreAfter,
                pendingScrollToMessageId = jumpTarget,
                isLoadingInitial = false,
              )
            }
            if (jumpTarget != null) triggerHighlight(jumpTarget)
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

  fun joinFromPreview(inviteCode: String? = null, onJoined: (ChatDto) -> Unit = {}) {
    if (_uiState.value.isJoiningPreview) return
    viewModelScope.launch {
      _uiState.update { it.copy(isJoiningPreview = true, errorMessage = null) }
      val cleanCode =
        (inviteCode ?: _uiState.value.chat?.inviteCode)
          ?.let { com.example.util.AdTargetParser.extractInviteCode(it) }
          ?.takeIf { it.isNotEmpty() }
      val res =
        if (cleanCode != null) {
          repo.joinByInvite(cleanCode)
        } else {
          repo.joinChat(currentChatId, inviteCode = null)
        }
      when (res) {
        is ApiResult.Success -> {
          val joinedChat = res.data.chat
          repo.upsertChat(joinedChat)
          _uiState.update {
            it.copy(
              isJoiningPreview = false,
              isPreview = false,
              chat = joinedChat,
              infoMessage =
                if (joinedChat.type == "channel") "با موفقیت عضو کانال شدید."
                else "با موفقیت عضو گروه شدید.",
            )
          }
          observeCacheAndSync(skipInitialSpinnerIfHasMessages = true)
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

  private fun captureUnreadSnapshotOnce(
    chat: ChatDto?,
    loadedMessages: List<MessageDto>,
    authoritativeUnreadCount: Int? = null,
    authoritativeLastReadId: Long? = null,
    forceFinalize: Boolean = false,
  ) {
    if (unreadSnapshotCaptured) return
    if (chat == null && authoritativeUnreadCount == null && authoritativeLastReadId == null) return

    val unreadCount = authoritativeUnreadCount ?: chat?.unreadCount ?: 0
    if (unreadCount <= 0) {
      if (forceFinalize) {
        unreadSnapshotCaptured = true
        _uiState.update {
          if (it.sessionUnreadCount == 0 && it.sessionUnreadAfterId == null) it
          else it.copy(sessionUnreadCount = 0, sessionUnreadAfterId = null)
        }
      }
      return
    }
    val explicitCursor =
      (authoritativeLastReadId ?: chat?.lastReadMessageId)?.takeIf { it > 0L }
    if (
      explicitCursor != null &&
        loadedMessages.isNotEmpty() &&
        unreadCount <= 40 &&
        loadedMessages.none { it.id > explicitCursor }
    ) {
      // No message newer than lastReadMessageId in the full recent window — don't jump back!
      unreadSnapshotCaptured = true
      _uiState.update {
        it.copy(
          sessionUnreadCount = 0,
          sessionUnreadAfterId = null,
          pendingScrollToMessageId = null,
        )
      }
      return
    }
    val derivedCursor =
      if (explicitCursor != null) {
        explicitCursor
      } else {
        val incoming =
          loadedMessages.filter { !it.isMine && it.id > 0L }.sortedByDescending { it.id }
        val oldestUnread = incoming.getOrNull(unreadCount - 1) ?: incoming.lastOrNull()
        oldestUnread?.id?.minus(1L)?.takeIf { it >= 0L }
      }
    unreadSnapshotCaptured = true
    _uiState.update {
      it.copy(
        sessionUnreadCount = unreadCount,
        sessionUnreadAfterId = derivedCursor,
      )
    }
  }

  private fun applyReadResultLocally(readId: Long, unreadCount: Int) {
    val safeUnread = unreadCount.coerceAtLeast(0)
    if (readId > lastMarkedReadId) lastMarkedReadId = readId
    syncEngine?.applyLocalReadCursor(currentChatId, safeUnread)
    _uiState.update { s ->
      val updatedChat =
        s.chat?.let { c ->
          c.copy(
            unreadCount = safeUnread,
            isMarkedUnread = false,
            lastReadMessageId = maxOf(c.lastReadMessageId ?: 0L, readId).takeIf { it > 0L },
          )
        }
      s.copy(
        chat = updatedChat,
        sessionUnreadCount = if (safeUnread == 0) 0 else minOf(s.sessionUnreadCount, safeUnread),
        sessionUnreadAfterId = if (safeUnread == 0) null else s.sessionUnreadAfterId,
      )
    }
  }

  fun markVisibleUpToRead(maxVisibleMessageId: Long, reachedBottomOfChat: Boolean = false) {
    if (currentChatId <= 0L || _uiState.value.isPreview || maxVisibleMessageId <= 0L) return
    val currentUnread = _uiState.value.chat?.unreadCount ?: 0
    val hasStickyUnread = currentUnread > 0 || _uiState.value.sessionUnreadCount > 0 || (_uiState.value.chat?.isMarkedUnread == true)
    if (!reachedBottomOfChat && maxVisibleMessageId <= lastMarkedReadId) return
    if (reachedBottomOfChat && maxVisibleMessageId <= lastMarkedReadId && !hasStickyUnread) return
    lastMarkedReadId = maxOf(lastMarkedReadId, maxVisibleMessageId)
    val targetChatId = currentChatId
    viewModelScope.launch {
      val res = repo.markRead(targetChatId, maxVisibleMessageId)
      if (res is ApiResult.Success) {
        val effectiveUnread = if (reachedBottomOfChat) 0 else res.data.unreadCount
        val effectiveReadId = res.data.lastReadMessageId ?: maxVisibleMessageId
        applyReadResultLocally(effectiveReadId, effectiveUnread)
      }
    }
  }

  private fun observeCacheAndSync(skipInitialSpinnerIfHasMessages: Boolean = false) {
    if (cacheObserverStarted || currentChatId <= 0L) return
    cacheObserverStarted = true
    val targetChatId = currentChatId
    cacheObserverJob =
      viewModelScope.launch {
        val uid = repo.prefs.getUserId() ?: return@launch

        // Step 1: Hydrate only what is missing in one IO hop.
        val hasInitialChat = _uiState.value.chat != null
        val hasPrehydratedMessages = _uiState.value.messages.isNotEmpty()
        val (cachedChat, initialCachedMsgs, savedDraft) =
          withContext(Dispatchers.IO) {
            Triple(
              if (hasInitialChat) null else repo.getCachedChat(uid, targetChatId),
              if (hasPrehydratedMessages) emptyList()
              else repo.getLatestCachedMessages(
                targetChatId,
                limit =
                  when {
                    com.example.CardinalApplication.effectiveUltraLowEnd -> 16
                    com.example.CardinalApplication.effectiveLowRam -> 20
                    else -> 30
                  },
              ),
              repo.getDraftText(targetChatId),
            )
          }

        if (cachedChat != null || initialCachedMsgs.isNotEmpty() || savedDraft.isNotBlank()) {
          _uiState.update { st ->
            val nextChat = st.chat ?: cachedChat
            val nextMsgs =
              if (st.messages.isEmpty() && initialCachedMsgs.isNotEmpty()) initialCachedMsgs
              else st.messages
            val nextDraft =
              if (st.draftText.isEmpty() && savedDraft.isNotBlank()) savedDraft else st.draftText
            if (nextChat === st.chat && nextMsgs === st.messages && nextDraft == st.draftText) st
            else {
              val nextNonce =
                if (nextDraft != st.draftText) st.composerSyncNonce + 1L else st.composerSyncNonce
              st.copy(
                chat = nextChat,
                messages = nextMsgs,
                draftText = nextDraft,
                composerSyncNonce = nextNonce,
              )
            }
          }
        }

        val showSpinner =
          !skipInitialSpinnerIfHasMessages &&
            _uiState.value.messages.isEmpty()
        if (showSpinner) {
          _uiState.update { it.copy(isLoadingInitial = true) }
        }

        // Step 2: Observe Room cache unless in preview or detached around_id window.
        launch {
          combine(repo.observeCachedMessages(uid, targetChatId), pendingMessagesFlow) { cached, pending ->
            if (pending.isEmpty()) cached else pending + cached
          }.collect { msgs ->
            val currentSt = _uiState.value
            if (currentSt.isPreview || currentSt.isDetachedWindow) return@collect

            if (initialServerSyncCompleted && !unreadSnapshotCaptured && msgs.isNotEmpty() && currentSt.chat != null) {
              captureUnreadSnapshotOnce(currentSt.chat, msgs, forceFinalize = true)
            }

            _uiState.update { st ->
              val currentPin = st.chat?.pinnedMessage
              val updatedChat =
                if (currentPin != null && msgs.isNotEmpty() && msgs.none { it.id == currentPin.id } && !st.hasMoreOlder) {
                  st.chat.copy(pinnedMessage = null)
                } else {
                  st.chat
                }
              st.copy(messages = msgs, chat = updatedChat)
            }

            val latestId = msgs.firstOrNull { it.id > 0L }?.id
            if (
              initialServerSyncCompleted &&
                isUserAtBottom &&
                !currentSt.isDetachedWindow &&
                !currentSt.hasMoreNewer &&
                latestId != null &&
                latestId > lastMarkedReadId &&
                initialJumpMessageId == null
            ) {
              markVisibleUpToRead(latestId, reachedBottomOfChat = true)
            }
          }
        }

        // Step 3: Let the NavHost slide transition finish cleanly when messages are already on screen.
        if (_uiState.value.messages.isNotEmpty()) {
          delay(
            when {
              com.example.CardinalApplication.effectiveUltraLowEnd -> 40L
              com.example.CardinalApplication.effectiveLowRam -> 60L
              else -> 160L
            }
          )
        }

        // Step 4: Parallelize lean chat detail (membersLimit = 1) + message sync, applying in one update.
        val knownType = _uiState.value.chat?.type ?: cachedChat?.type
        val preUnread = _uiState.value.chat?.unreadCount ?: cachedChat?.unreadCount ?: 0
        val preCursor = _uiState.value.chat?.lastReadMessageId ?: cachedChat?.lastReadMessageId
        val needsLargeJump = initialJumpMessageId == null && preUnread > 40 && preCursor != null && preCursor > 0L

        if (initialJumpMessageId != null && initialJumpMessageId > 0L) {
          val detailRes = repo.getChatDetail(targetChatId, membersLimit = 1)
          val loadedChat = if (detailRes is ApiResult.Success) detailRes.data.chat else cachedChat
          if (loadedChat != null) {
            _uiState.update { it.copy(chat = loadedChat) }
          }
          initialServerSyncCompleted = true
          jumpToMessage(initialJumpMessageId)
          if (loadedChat?.type == "channel") startChannelViewsRefreshLoop()
          _uiState.update { it.copy(isLoadingInitial = false) }
          return@launch
        }

        if (needsLargeJump) {
          val detailRes = repo.getChatDetail(targetChatId, membersLimit = 1)
          val loadedChat = if (detailRes is ApiResult.Success) detailRes.data.chat else cachedChat
          if (loadedChat != null) {
            _uiState.update { it.copy(chat = loadedChat) }
          }
          captureUnreadSnapshotOnce(
            chat = loadedChat,
            loadedMessages = _uiState.value.messages,
            authoritativeUnreadCount = loadedChat?.unreadCount ?: preUnread,
            authoritativeLastReadId = loadedChat?.lastReadMessageId ?: preCursor,
            forceFinalize = true,
          )
          initialServerSyncCompleted = true
          jumpToMessage((loadedChat?.lastReadMessageId ?: preCursor) + 1L)
          if (loadedChat?.type == "channel") startChannelViewsRefreshLoop()
          _uiState.update { it.copy(isLoadingInitial = false) }
          return@launch
        }

        val (detailRes, msgRes) =
          coroutineScope {
            val detailDeferred = async { repo.getChatDetail(targetChatId, membersLimit = 1) }
            val msgDeferred =
              async {
                if (knownType == "channel") {
                  repo.refreshChannelLatestWindow(targetChatId) { viewsDelta ->
                    syncEngine?.patchActiveChatViews(targetChatId, viewsDelta)
                  }
                } else {
                  repo.syncChatMessagesDelta(targetChatId)
                }
              }
            detailDeferred.await() to msgDeferred.await()
          }

        val loadedChat = if (detailRes is ApiResult.Success) detailRes.data.chat else cachedChat
        // If we didn't know this was a channel before detail arrived, register channel views once.
        val effectiveMsgRes =
          if (knownType == null && loadedChat?.type == "channel") {
            repo.refreshChannelLatestWindow(targetChatId) { viewsDelta ->
              syncEngine?.patchActiveChatViews(targetChatId, viewsDelta)
            }
          } else {
            msgRes
          }

        _uiState.update { st ->
          var next = st
          if (loadedChat != null) {
            next = next.copy(chat = loadedChat)
          }
          if (effectiveMsgRes is ApiResult.Success) {
            val mappedBadges =
              effectiveMsgRes.data.senderBadges
                .mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }
                .toMap()
            if (mappedBadges.isNotEmpty()) {
              next = next.copy(senderBadges = next.senderBadges + mappedBadges)
            }
            if (!effectiveMsgRes.data.isDelta) {
              next = next.copy(hasMoreOlder = effectiveMsgRes.data.hasMore)
            }
          } else if (effectiveMsgRes is ApiResult.Error && next.messages.isEmpty()) {
            next = next.copy(errorMessage = effectiveMsgRes.message)
          }
          next.copy(isLoadingInitial = false)
        }

        if (effectiveMsgRes is ApiResult.Success) {
          val combinedMsgs =
            if (effectiveMsgRes.data.messages.isNotEmpty()) effectiveMsgRes.data.messages else _uiState.value.messages
          val authUnread = effectiveMsgRes.data.myUnreadCount ?: loadedChat?.unreadCount
          val authLastRead = effectiveMsgRes.data.myLastReadMessageId ?: loadedChat?.lastReadMessageId
          captureUnreadSnapshotOnce(
            chat = loadedChat,
            loadedMessages = combinedMsgs,
            authoritativeUnreadCount = authUnread,
            authoritativeLastReadId = authLastRead,
            forceFinalize = true,
          )
        } else {
          captureUnreadSnapshotOnce(
            chat = loadedChat,
            loadedMessages = _uiState.value.messages,
            forceFinalize = true,
          )
        }

        initialServerSyncCompleted = true
        val stNow = _uiState.value
        val latestId = stNow.messages.firstOrNull { it.id > 0L }?.id
        val finalUnread = stNow.chat?.unreadCount ?: 0
        if (
          latestId != null &&
            isUserAtBottom &&
            !stNow.isDetachedWindow &&
            !stNow.hasMoreNewer &&
            finalUnread == 0 &&
            latestId > lastMarkedReadId
        ) {
          markVisibleUpToRead(latestId, reachedBottomOfChat = true)
        }

        if (loadedChat?.type == "channel") {
          startChannelViewsRefreshLoop()
        }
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
          val st = _uiState.value
          if (currentChatId > 0L && !st.isDetachedWindow && st.chat?.type == "channel") {
            val res =
              repo.refreshChannelLatestWindow(currentChatId) { viewsDelta ->
                syncEngine?.patchActiveChatViews(currentChatId, viewsDelta)
              }
            if (res is ApiResult.Success) {
              mergeSenderBadges(res.data.senderBadges)
            }
          }
        }
      }
  }

  fun refreshDetail() {
    if (currentChatId <= 0L) return
    if (_uiState.value.isPreview) {
      loadPreview()
      return
    }
    viewModelScope.launch {
      val res = repo.getChatDetail(currentChatId)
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
    if (currentChatId <= 0L || state.isLoadingOlder || !state.hasMoreOlder) return
    val oldestId = state.messages.filter { it.id > 0L }.minOfOrNull { it.id } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingOlder = true, loadOlderError = null) }
      val res =
        if (state.isPreview || state.isDetachedWindow) {
          repo.loadPreviewOlderMessages(currentChatId, oldestId, limit = 40)
        } else {
          if (heldHistoryChatId != currentChatId) {
            repo.holdHistory(currentChatId)
            heldHistoryChatId = currentChatId
          }
          repo.loadOlderMessages(currentChatId, oldestId)
        }
      when (res) {
        is ApiResult.Success -> {
          mergeSenderBadges(res.data.senderBadges)
          _uiState.update { st ->
            val maxInMemory =
              when {
                CardinalApplication.effectiveUltraLowEnd -> 80
                CardinalApplication.effectiveLowRam -> 140
                else -> 280
              }
            val rawMerged =
              if (st.isPreview || st.isDetachedWindow) {
                (st.messages + res.data.messages).distinctBy { it.id }.sortedByDescending { it.id }
              } else {
                st.messages
              }
            val didTrimBottom = rawMerged.size > maxInMemory
            // List is sorted newest-first (index 0 = bottom), so drop leading newest items to keep newly loaded older ones.
            val mergedMessages =
              if (didTrimBottom) rawMerged.drop(rawMerged.size - maxInMemory) else rawMerged
            st.copy(
              messages = mergedMessages,
              isLoadingOlder = false,
              loadOlderError = null,
              hasMoreOlder = res.data.hasMore && res.data.messages.isNotEmpty(),
              hasMoreNewer = if (didTrimBottom) true else st.hasMoreNewer,
              isDetachedWindow = if (didTrimBottom) true else st.isDetachedWindow,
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

  fun loadNewerMessages() {
    val state = _uiState.value
    if (currentChatId <= 0L || state.isLoadingNewer || !state.hasMoreNewer) return
    val newestId = state.messages.filter { it.id > 0L }.maxOfOrNull { it.id } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingNewer = true) }
      when (val res = repo.loadNewerMessages(currentChatId, newestId, limit = 40)) {
        is ApiResult.Success -> {
          mergeSenderBadges(res.data.senderBadges)
          val hasMoreAfter = res.data.hasMoreAfter ?: (res.data.messages.size >= 40 && res.data.hasMore)
          _uiState.update { st ->
            val merged =
              (res.data.messages + st.messages).distinctBy { it.id }.sortedByDescending { it.id }
            st.copy(
              messages = merged,
              isLoadingNewer = false,
              hasMoreNewer = hasMoreAfter && res.data.messages.isNotEmpty(),
              isDetachedWindow = hasMoreAfter && res.data.messages.isNotEmpty(),
            )
          }
          if (!hasMoreAfter && !_uiState.value.isPreview) {
            repo.syncChatMessagesDelta(currentChatId)
            val newestLoadedId = _uiState.value.messages.filter { it.id > 0L }.maxOfOrNull { it.id } ?: 0L
            if (newestLoadedId > 0L) {
              markVisibleUpToRead(newestLoadedId, reachedBottomOfChat = true)
            }
          }
        }
        is ApiResult.Error -> {
          _uiState.update { it.copy(isLoadingNewer = false, errorMessage = res.message) }
        }
      }
    }
  }

  fun snapBackToLatest() {
    if (currentChatId <= 0L) return
    if (_uiState.value.isPreview) {
      loadPreview(aroundId = null)
      return
    }
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isDetachedWindow = false,
          hasMoreNewer = false,
          isLoadingNewer = false,
        )
      }
      val uid = repo.prefs.getUserId()
      if (uid != null) {
        val latestCached = withContext(Dispatchers.IO) { repo.observeCachedMessages(uid, currentChatId).first() }
        if (latestCached.isNotEmpty()) {
          _uiState.update { it.copy(messages = latestCached) }
        }
      }
      val res =
        if (_uiState.value.chat?.type == "channel") {
          repo.refreshChannelLatestWindow(currentChatId)
        } else {
          repo.syncChatMessagesDelta(currentChatId)
        }
      if (res is ApiResult.Success) {
        mergeSenderBadges(res.data.senderBadges)
      }
      val newestId = _uiState.value.messages.filter { it.id > 0L }.maxOfOrNull { it.id } ?: 0L
      if (newestId > 0L) {
        markVisibleUpToRead(newestId, reachedBottomOfChat = true)
      }
    }
  }

  /**
   * Jumps instantaneously to any [targetMsgId] using the server `around_id` window API.
   */
  fun jumpToMessage(targetMsgId: Long, onFound: (Long) -> Unit = {}) {
    if (targetMsgId <= 0L || currentChatId <= 0L) return
    if (_uiState.value.messages.any { it.id == targetMsgId }) {
      _uiState.update { it.copy(pendingScrollToMessageId = targetMsgId) }
      triggerHighlight(targetMsgId)
      onFound(targetMsgId)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingOlder = true, loadOlderError = null) }
      val res =
        if (_uiState.value.isPreview) {
          repo.previewPublicChat(currentChatId, limit = 40, aroundId = targetMsgId)
            .let { previewRes ->
              when (previewRes) {
                is ApiResult.Success -> {
                  val d = previewRes.data
                  ApiResult.Success(
                    MessagesResponseDto(
                      chatId = currentChatId,
                      messages = d.messages,
                      hasMore = d.hasMore,
                      isAround = true,
                      aroundId = d.aroundId ?: targetMsgId,
                      targetFound = d.targetFound,
                      hasMoreBefore = d.hasMoreBefore,
                      hasMoreAfter = d.hasMoreAfter,
                    )
                  )
                }
                is ApiResult.Error -> previewRes
              }
            }
        } else {
          repo.loadMessagesAround(currentChatId, targetMsgId, limit = 40)
        }

      when (res) {
        is ApiResult.Success -> {
          val data = res.data
          mergeSenderBadges(data.senderBadges)
          val sorted = data.messages.distinctBy { it.id }.sortedByDescending { it.id }
          val hasMoreAfter = data.hasMoreAfter == true
          val hasMoreBefore = data.hasMoreBefore ?: data.hasMore
          val exactFound = sorted.any { it.id == targetMsgId }
          val scrollTarget =
            when {
              exactFound -> targetMsgId
              sorted.isNotEmpty() -> sorted.minByOrNull { kotlin.math.abs(it.id - targetMsgId) }?.id
              else -> null
            }
          _uiState.update { st ->
            st.copy(
              messages = sorted,
              isLoadingOlder = false,
              isDetachedWindow = hasMoreAfter,
              hasMoreOlder = hasMoreBefore && sorted.isNotEmpty(),
              hasMoreNewer = hasMoreAfter,
              pendingScrollToMessageId = scrollTarget,
              errorMessage = if (data.targetFound == false && sorted.isEmpty()) "پیام موردنظر یافت نشد." else st.errorMessage,
            )
          }
          if (scrollTarget != null) {
            triggerHighlight(scrollTarget)
            onFound(scrollTarget)
          }
        }
        is ApiResult.Error -> {
          _uiState.update {
            it.copy(
              isLoadingOlder = false,
              errorMessage = res.message.ifBlank { "پیام موردنظر یافت نشد." },
            )
          }
        }
      }
    }
  }

  fun consumePendingScroll() {
    _uiState.update { if (it.pendingScrollToMessageId == null) it else it.copy(pendingScrollToMessageId = null) }
  }

  private fun triggerHighlight(messageId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(highlightedMessageId = messageId) }
      delay(2100L)
      _uiState.update {
        if (it.highlightedMessageId == messageId) it.copy(highlightedMessageId = null) else it
      }
    }
  }

  /**
   * Saves draft to Room on IO with a 400ms debounce without mutating ChatUiState.draftText on every keystroke.
   */
  fun saveDraftDebounced(text: String) {
    if (_uiState.value.isPreview || _uiState.value.editingMessage != null || currentChatId <= 0L) return
    draftSaveJob?.cancel()
    draftSaveJob =
      viewModelScope.launch(Dispatchers.IO) {
        delay(400L)
        repo.saveDraft(currentChatId, text)
      }
  }

  fun sendTypingThrottled() {
    if (_uiState.value.isPreview || currentChatId <= 0L) return
    val now = System.currentTimeMillis()
    if (now - lastTypingSentAt > 4000L) {
      lastTypingSentAt = now
      viewModelScope.launch { repo.sendTyping(currentChatId, true) }
    }
  }

  fun onDraftChanged(text: String) {
    if (_uiState.value.isPreview) return
    saveDraftDebounced(text)
    if (text.isNotBlank()) sendTypingThrottled()
  }

  fun toggleSilentSend() {
    _uiState.update { it.copy(isSilentSend = !it.isSilentSend) }
  }

  fun setReplyTo(message: MessageDto?) {
    _uiState.update { it.copy(replyTo = message, editingMessage = null) }
  }

  fun startEditing(message: MessageDto) {
    _uiState.update { st ->
      if (st.editingMessage == null) {
        savedDraftBeforeEdit = st.draftText
      }
      st.copy(
        editingMessage = message,
        replyTo = null,
        draftText = message.body.orEmpty(),
        composerSyncNonce = st.composerSyncNonce + 1L,
      )
    }
  }

  fun cancelEditingOrReply() {
    _uiState.update { st ->
      if (st.editingMessage != null) {
        val restored = savedDraftBeforeEdit.orEmpty()
        savedDraftBeforeEdit = null
        st.copy(
          editingMessage = null,
          replyTo = null,
          draftText = restored,
          composerSyncNonce = st.composerSyncNonce + 1L,
        )
      } else {
        st.copy(replyTo = null)
      }
    }
  }

  fun sendTextOrEdit(
    rawBodyOverride: String? = null,
    scheduledAtIso: String? = null,
    forceSilent: Boolean? = null,
  ) {
    val state = _uiState.value
    val rawBody = (rawBodyOverride ?: state.draftText).trim()
    if (rawBody.isEmpty()) return
    val body = if (state.editingMessage == null) Formatters.processSlashCommand(rawBody) else rawBody

    val editing = state.editingMessage
    if (editing != null) {
      val previousEditText = rawBodyOverride ?: state.draftText
      val preEditDraft = savedDraftBeforeEdit
      savedDraftBeforeEdit = null
      _uiState.update {
        it.copy(
          editingMessage = null,
          draftText = preEditDraft.orEmpty(),
          composerSyncNonce = it.composerSyncNonce + 1L,
        )
      }
      viewModelScope.launch {
        when (val res = repo.editMessage(editing.id, body)) {
          is ApiResult.Success -> {
            val updatedMsg = res.data.message
            _uiState.update { st ->
              if (st.isDetachedWindow) {
                st.copy(messages = st.messages.map { if (it.id == editing.id) updatedMsg else it })
              } else {
                st
              }
            }
          }
          is ApiResult.Error -> {
            savedDraftBeforeEdit = preEditDraft
            _uiState.update {
              it.copy(
                editingMessage = if (it.editingMessage == null) editing else it.editingMessage,
                draftText = previousEditText,
                composerSyncNonce = it.composerSyncNonce + 1L,
                errorMessage = res.message,
              )
            }
          }
        }
      }
      return
    }

    if (state.slowModeWaitSeconds > 0 && scheduledAtIso.isNullOrBlank()) return

    val replyTarget = state.replyTo?.takeIf { it.id > 0L }
    val previousDraft = rawBodyOverride ?: state.draftText
    val isSilent = forceSilent ?: state.isSilentSend
    val shouldClearSilent = forceSilent == null
    draftSaveJob?.cancel()

    if (!scheduledAtIso.isNullOrBlank()) {
      _uiState.update {
        it.copy(
          draftText = "",
          replyTo = null,
          isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
          composerSyncNonce = it.composerSyncNonce + 1L,
        )
      }
      viewModelScope.launch {
        val targetId = ensureRealChatCreated() ?: run {
          _uiState.update {
            it.copy(
              draftText = it.draftText.ifEmpty { previousDraft },
              composerSyncNonce = it.composerSyncNonce + 1L,
            )
          }
          return@launch
        }
        repo.clearDraft(targetId)
        val req =
          SendMessageRequest(
            messageType = "text",
            body = body,
            replyToId = replyTarget?.id,
            isSilent = isSilent,
            scheduledAt = scheduledAtIso,
            clientMsgId = nextClientMsgId(),
          )
        when (val res = repo.sendMessage(targetId, req)) {
          is ApiResult.Success -> {
            _uiState.update { it.copy(infoMessage = "پیام زمان‌بندی شد.") }
            refreshDetail()
            loadScheduledMessages()
          }
          is ApiResult.Error -> {
            _uiState.update {
              it.copy(
                draftText = it.draftText.ifEmpty { previousDraft },
                composerSyncNonce = it.composerSyncNonce + 1L,
                errorMessage = res.message,
              )
            }
          }
        }
      }
      return
    }

    val tempId = pendingIdCounter.getAndDecrement()
    val pendingMsg =
      MessageDto(
        id = tempId,
        chatId = currentChatId,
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

    _uiState.update {
      it.copy(
        draftText = "",
        replyTo = null,
        isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
        composerSyncNonce = it.composerSyncNonce + 1L,
      )
    }
    pendingMessagesFlow.update { listOf(pendingMsg) + it }
    if (!cacheObserverStarted) {
      _uiState.update { it.copy(messages = listOf(pendingMsg) + it.messages) }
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
        val targetId = ensureRealChatCreated()
        if (targetId == null) {
          pendingMessagesFlow.update { list ->
            list.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
          }
          _uiState.update { st ->
            st.copy(
              messages = st.messages.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
            )
          }
          return@withLock
        }
        repo.clearDraft(targetId)
        repo.sendTyping(targetId, false)
        when (val res = repo.sendMessage(targetId, req)) {
          is ApiResult.Success -> {
            failedRequests.remove(tempId)
            pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
            if (_uiState.value.isDetachedWindow) {
              snapBackToLatest()
            }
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
        chatId = currentChatId,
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
    if (!cacheObserverStarted) {
      _uiState.update { it.copy(messages = listOf(pendingMsg) + it.messages) }
    }
    viewModelScope.launch {
      sendMutex.withLock {
        val targetId = ensureRealChatCreated()
        if (targetId == null) {
          pendingMessagesFlow.update { list ->
            list.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
          }
          _uiState.update { st ->
            st.copy(
              messages = st.messages.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
            )
          }
          return@withLock
        }
        when (val res = repo.sendMessage(targetId, req)) {
          is ApiResult.Success -> {
            failedRequests.remove(tempId)
            pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
            if (_uiState.value.isDetachedWindow) snapBackToLatest()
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
    if (!cacheObserverStarted) {
      _uiState.update { st ->
        st.copy(
          messages = st.messages.map { if (it.id == tempId) it.copy(deliveryStatus = "sending") else it }
        )
      }
    }
    viewModelScope.launch {
      sendMutex.withLock {
        val targetId = ensureRealChatCreated()
        if (targetId == null) {
          pendingMessagesFlow.update { list ->
            list.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
          }
          _uiState.update { st ->
            st.copy(
              messages = st.messages.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
            )
          }
          return@withLock
        }
        when (val res = repo.sendMessage(targetId, req)) {
          is ApiResult.Success -> {
            failedRequests.remove(tempId)
            pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
            if (_uiState.value.isDetachedWindow) snapBackToLatest()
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
    if (!cacheObserverStarted) {
      _uiState.update { st -> st.copy(messages = st.messages.filterNot { it.id == tempId }) }
    }
  }

  private val utcIsoFormat =
    object : ThreadLocal<SimpleDateFormat>() {
      override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
    }

  private fun nowUtcIso(): String = utcIsoFormat.get()!!.format(Date())

  fun sendMediaLink(
    mediaUrl: String,
    messageType: String,
    caption: String?,
    forceSilent: Boolean? = null,
  ) {
    if (mediaUrl.isBlank()) return
    val isSilent = forceSilent ?: _uiState.value.isSilentSend
    val shouldClearSilent = forceSilent == null
    viewModelScope.launch {
      val targetId = ensureRealChatCreated() ?: return@launch
      val req =
        SendMessageRequest(
          messageType = messageType,
          mediaUrl = mediaUrl.trim(),
          body = caption?.trim()?.ifBlank { null },
          replyToId = _uiState.value.replyTo?.id,
          isSilent = isSilent,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.sendMessage(targetId, req)) {
        is ApiResult.Success -> {
          _uiState.update {
            it.copy(
              replyTo = null,
              isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
            )
          }
          if (_uiState.value.isDetachedWindow) snapBackToLatest()
        }
        is ApiResult.Error -> {
          if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
            startSlowModeCountdown(res.waitSeconds)
          }
          _uiState.update { it.copy(errorMessage = res.message) }
        }
      }
    }
  }

  fun sendGifMessage(
    context: Context,
    gif: GifItem,
    forceSilent: Boolean? = null,
  ) {
    val cleanUrl = gif.url.trim()
    if (cleanUrl.isBlank()) return
    val app = context.applicationContext as CardinalApplication
    val isSilent = forceSilent ?: _uiState.value.isSilentSend
    val shouldClearSilent = forceSilent == null
    if (!app.gifRepository.isGifSaved(cleanUrl)) {
      app.gifRepository.saveGifAndSync(repo, gif, viewModelScope)
    }
    viewModelScope.launch {
      val targetId = ensureRealChatCreated() ?: return@launch
      val req =
        SendMessageRequest(
          messageType = "gif_link",
          mediaType = if (gif.isVideo) "video" else "image",
          mediaUrl = cleanUrl,
          mediaFilename = gif.filename.ifBlank { if (gif.isVideo) "animation.mp4" else "animation.gif" },
          mediaSizeBytes = gif.sizeBytes.takeIf { it > 0L },
          isGif = true,
          durationSec = gif.durationSec.takeIf { it > 0 },
          mediaThumb = gif.thumb?.takeIf { it.isNotBlank() } ?: BlurredThumbBitmapCache.getRawThumb(cleanUrl),
          mediaWidth = gif.width?.takeIf { it > 0 },
          mediaHeight = gif.height?.takeIf { it > 0 },
          replyToId = _uiState.value.replyTo?.id,
          isSilent = isSilent,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.sendMessage(targetId, req)) {
        is ApiResult.Success -> {
          _uiState.update {
            it.copy(
              replyTo = null,
              isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
            )
          }
          if (_uiState.value.isDetachedWindow) snapBackToLatest()
        }
        is ApiResult.Error -> {
          if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
            startSlowModeCountdown(res.waitSeconds)
          }
          _uiState.update { it.copy(errorMessage = res.message) }
        }
      }
    }
  }

  fun sendUploadedMedia(
    mediaUrl: String,
    messageType: String,
    filename: String,
    sizeBytes: Long,
    caption: String?,
    forceSilent: Boolean? = null,
  ) {
    if (mediaUrl.isBlank()) return
    val isSilent = forceSilent ?: _uiState.value.isSilentSend
    val shouldClearSilent = forceSilent == null
    viewModelScope.launch {
      val targetId = ensureRealChatCreated() ?: return@launch
      val req =
        SendMessageRequest(
          messageType = messageType,
          mediaUrl = mediaUrl.trim(),
          mediaFilename = filename.ifBlank { null },
          mediaSizeBytes = sizeBytes.takeIf { it > 0L },
          body = caption?.trim()?.ifBlank { null },
          replyToId = _uiState.value.replyTo?.id,
          isSilent = isSilent,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.sendMessage(targetId, req)) {
        is ApiResult.Success -> {
          _uiState.update {
            it.copy(
              replyTo = null,
              isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
            )
          }
          if (_uiState.value.isDetachedWindow) snapBackToLatest()
        }
        is ApiResult.Error -> {
          if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
            startSlowModeCountdown(res.waitSeconds)
          }
          _uiState.update { it.copy(errorMessage = res.message) }
        }
      }
    }
  }

  fun sendVoiceMessage(
    mediaUrl: String,
    filename: String,
    sizeBytes: Long,
    durationSec: Int,
    waveform: List<Int>,
    localTempFile: File? = null,
    downloadManager: CardinalDownloadManager? = null,
    chatTitle: String? = null,
    forceSilent: Boolean? = null,
  ) {
    if (mediaUrl.isBlank()) return
    val isSilent = forceSilent ?: _uiState.value.isSilentSend
    val shouldClearSilent = forceSilent == null
    viewModelScope.launch {
      val targetId = ensureRealChatCreated() ?: return@launch
      val req =
        SendMessageRequest(
          messageType = "voice_link",
          mediaUrl = mediaUrl.trim(),
          mediaFilename = filename.ifBlank { "voice.m4a" },
          mediaSizeBytes = sizeBytes.takeIf { it > 0L },
          isVoice = true,
          durationSec = durationSec.coerceAtLeast(1),
          waveform = waveform,
          replyToId = _uiState.value.replyTo?.id,
          isSilent = isSilent,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.sendMessage(targetId, req)) {
        is ApiResult.Success -> {
          if (localTempFile != null && localTempFile.exists()) {
            withContext(Dispatchers.IO) {
              runCatching {
                downloadManager?.registerPreDownloadedFile(
                  url = mediaUrl.trim(),
                  sourceFile = localTempFile,
                  fileName = filename.ifBlank { "voice.m4a" },
                  category = DownloadCategory.VOICE,
                  mimeType = "audio/mp4",
                  chatTitle = chatTitle,
                )
              }
              runCatching { localTempFile.delete() }
            }
          }
          _uiState.update {
            it.copy(
              replyTo = null,
              isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
            )
          }
          if (_uiState.value.isDetachedWindow) snapBackToLatest()
        }
        is ApiResult.Error -> {
          if (res.errorCode == "SLOW_MODE_ACTIVE" && res.waitSeconds != null) {
            startSlowModeCountdown(res.waitSeconds)
          }
          _uiState.update { it.copy(errorMessage = res.message) }
        }
      }
    }
  }

  private fun mediaKindFromMessageType(messageType: String): String =
    when (messageType) {
      "image_link" -> "image"
      "gif_link" -> "gif"
      "video_link" -> "video"
      "voice_link" -> "voice"
      else -> "file"
    }

  private fun downloadCategoryFromMessageType(messageType: String): DownloadCategory =
    when (messageType) {
      "gif_link" -> DownloadCategory.GIF
      "image_link" -> DownloadCategory.IMAGE
      "video_link" -> DownloadCategory.VIDEO
      "voice_link" -> DownloadCategory.VOICE
      else -> DownloadCategory.FILE
    }

  private fun resolveMessageTypeFromExtension(extRaw: String, isVoice: Boolean): String {
    if (isVoice) return "voice_link"
    val ext = extRaw.lowercase(Locale.US).trim().removePrefix(".")
    return when (ext) {
      "gif" -> "gif_link"
      "png", "jpg", "jpeg", "webp", "bmp", "ico", "tif", "tiff", "avif", "heic" -> "image_link"
      "mp4", "webm", "mov", "mkv", "avi", "m4v", "3gp", "wmv", "mpg", "mpeg", "flv" -> "video_link"
      else -> "file_link"
    }
  }

  private fun updateUploadProgress(tempId: Long, rawProgress: Float) {
    val clamped = rawProgress.coerceIn(0.02f, 1f)
    val now = SystemClock.elapsedRealtime()
    val last = uploadProgressEmitAt[tempId] ?: 0L
    if (clamped < 0.99f && now - last < 60L) return
    uploadProgressEmitAt[tempId] = now
    _pendingMediaUploadsFlow.update { map ->
      val current = map[tempId] ?: return@update map
      if (current.isFailed) map else map + (tempId to current.copy(progress = clamped))
    }
  }

  private fun removeOptimisticMedia(tempId: Long, deleteTempFile: Boolean = false) {
    uploadJobs.remove(tempId)
    uploadProgressEmitAt.remove(tempId)
    val removedState = _pendingMediaUploadsFlow.value[tempId]
    _pendingMediaUploadsFlow.update { it - tempId }
    pendingMessagesFlow.update { list -> list.filterNot { it.id == tempId } }
    if (!cacheObserverStarted) {
      _uiState.update { st -> st.copy(messages = st.messages.filterNot { it.id == tempId }) }
    }
    if (deleteTempFile) {
      removedState?.localFile?.let { file ->
        runCatching { file.delete() }
      }
    }
  }

  private fun markUploadFailed(tempId: Long, message: String) {
    uploadJobs.remove(tempId)
    uploadProgressEmitAt.remove(tempId)
    _pendingMediaUploadsFlow.update { map ->
      val current = map[tempId] ?: return@update map
      map + (tempId to current.copy(isFailed = true, errorMessage = message))
    }
    pendingMessagesFlow.update { list ->
      list.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it }
    }
    if (!cacheObserverStarted) {
      _uiState.update { st ->
        st.copy(
          messages = st.messages.map { if (it.id == tempId) it.copy(deliveryStatus = "failed") else it },
          errorMessage = message,
        )
      }
    } else {
      _uiState.update { it.copy(errorMessage = message) }
    }
  }

  fun enqueueMediaUpload(
    context: Context,
    uri: Uri,
    caption: String?,
    chatTitle: String? = null,
    sendAsFile: Boolean = false,
    sendAsGif: Boolean = false,
    forceSilent: Boolean? = null,
  ) {
    enqueueMultipleMediaUploads(
      context = context,
      uris = listOf(uri),
      caption = caption,
      chatTitle = chatTitle,
      sendAsFile = sendAsFile,
      sendAsGif = sendAsGif,
      forceSilent = forceSilent,
    )
  }

  fun enqueueMultipleMediaUploads(
    context: Context,
    uris: List<Uri>,
    caption: String?,
    chatTitle: String? = null,
    sendAsFile: Boolean = false,
    sendAsGif: Boolean = false,
    forceSilent: Boolean? = null,
  ) {
    if (uris.isEmpty()) return
    val app = context.applicationContext as CardinalApplication
    val state = _uiState.value
    val replyTarget = state.replyTo?.takeIf { it.id > 0L }
    val isSilent = forceSilent ?: state.isSilentSend
    val shouldClearSilent = forceSilent == null
    val cleanCaption = caption?.trim()?.ifBlank { null }

    // Clear reply/silent once immediately for smooth instant UX.
    _uiState.update {
      it.copy(
        replyTo = null,
        isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
      )
    }

    val appContext = context.applicationContext
    viewModelScope.launch {
      uris.forEachIndexed { index, uri ->
        val prepared =
          withContext(Dispatchers.IO) {
            val info = app.pomfUploadService.inspectUri(appContext, uri)
            if (info.validation is PomfValidationResult.Rejected) {
              return@withContext info to 0L
            }
            val isVideoItem =
              info.mimeType?.startsWith("video/", ignoreCase = true) == true ||
                info.extension.lowercase(Locale.ROOT) in setOf("mp4", "webm", "mov", "m4v", "mkv")
            val durationMs =
              if (!sendAsFile && sendAsGif && isVideoItem) {
                runCatching {
                  val retriever = MediaMetadataRetriever()
                  try {
                    retriever.setDataSource(appContext, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                  } finally {
                    runCatching { retriever.release() }
                  }
                }.getOrDefault(0L)
              } else {
                0L
              }
            info to durationMs
          }
        val info = prepared.first
        val videoDurationMs = prepared.second
        if (info.validation is PomfValidationResult.Rejected) {
          _uiState.update { it.copy(errorMessage = info.validation.message) }
          return@forEachIndexed
        }
        val capForItem = if (index == 0) cleanCaption else null
        val isImageGifFile =
          !sendAsFile &&
            (info.extension.equals("gif", ignoreCase = true) ||
              info.mimeType?.equals("image/gif", ignoreCase = true) == true)
        val isVideoItem =
          info.mimeType?.startsWith("video/", ignoreCase = true) == true ||
            info.extension.lowercase(Locale.ROOT) in setOf("mp4", "webm", "mov", "m4v", "mkv")
        val isVideoAsGif = !sendAsFile && sendAsGif && isVideoItem && videoDurationMs in 1L..19_999L
        val gifDurationSec =
          if (isVideoAsGif) ((videoDurationMs + 500L) / 1000L).toInt().coerceAtLeast(1) else null
        val isGifFlag = !sendAsFile && (isImageGifFile || isVideoAsGif)
        val msgType =
          when {
            sendAsFile -> "file_link"
            isGifFlag -> "gif_link"
            else -> resolveMessageTypeFromExtension(info.extension, isVoice = false)
          }
        val mediaKind =
          when {
            sendAsFile -> "file"
            isVideoAsGif -> "video"
            else -> mediaKindFromMessageType(msgType)
          }
        val tempId = pendingIdCounter.getAndDecrement()
        val uploadState =
          PendingMediaUploadState(
            tempMessageId = tempId,
            chatId = currentChatId,
            progress = 0.02f,
            localUri = uri,
            filename = info.displayName,
            sizeBytes = info.sizeBytes,
            messageType = msgType,
            mimeType = info.mimeType,
            extension = info.extension,
            caption = capForItem,
            replyToId = if (index == 0) replyTarget?.id else null,
            isSilent = isSilent,
            isVoice = false,
            sendAsFile = sendAsFile,
            sendAsGif = isVideoAsGif,
            isGif = isGifFlag,
            durationSec = gifDurationSec,
          )
        val pendingMsg =
          MessageDto(
            id = tempId,
            chatId = currentChatId,
            messageType = msgType,
            body = capForItem,
            replyToId = uploadState.replyToId,
            replyTo =
              if (index == 0) {
                replyTarget?.let {
                  ReplyPreviewDto(
                    id = it.id,
                    senderId = it.senderId,
                    senderName = it.sender?.fullName,
                    messageType = it.messageType,
                    body = it.body,
                  )
                }
              } else null,
            media =
              MediaDto(
                url = uri.toString(),
                type = mediaKind,
                format = info.extension.ifBlank { null },
                mime = info.mimeType,
                sizeBytes = info.sizeBytes.takeIf { it > 0L },
                filename = info.displayName,
                blurByDefault = false,
                isGif = isGifFlag,
                durationSec = gifDurationSec,
              ),
            isMine = true,
            isSilent = isSilent,
            deliveryStatus = "sending",
            createdAt = nowUtcIso(),
          )
        _pendingMediaUploadsFlow.update { it + (tempId to uploadState) }
        pendingMessagesFlow.update { listOf(pendingMsg) + it }
        if (!cacheObserverStarted) {
          _uiState.update { it.copy(messages = listOf(pendingMsg) + it.messages) }
        }
        launchMediaUploadJob(appContext, uploadState, chatTitle)
      }
    }
  }

  fun enqueueVoiceUpload(
    context: Context,
    recordedVoice: RecordedVoiceFile,
    chatTitle: String? = null,
    forceSilent: Boolean? = null,
  ) {
    val state = _uiState.value
    val replyTarget = state.replyTo?.takeIf { it.id > 0L }
    val isSilent = forceSilent ?: state.isSilentSend
    val shouldClearSilent = forceSilent == null
    val tempId = pendingIdCounter.getAndDecrement()
    val sizeBytes = recordedVoice.file.length()
    val uploadState =
      PendingMediaUploadState(
        tempMessageId = tempId,
        chatId = currentChatId,
        progress = 0.02f,
        localUri = Uri.fromFile(recordedVoice.file),
        localFile = recordedVoice.file,
        filename = recordedVoice.file.name.ifBlank { "voice.m4a" },
        sizeBytes = sizeBytes,
        messageType = "voice_link",
        mimeType = "audio/mp4",
        extension = "m4a",
        replyToId = replyTarget?.id,
        isSilent = isSilent,
        isVoice = true,
        durationSec = recordedVoice.durationSec.coerceAtLeast(1),
        waveform = recordedVoice.waveform,
      )
    val pendingMsg =
      MessageDto(
        id = tempId,
        chatId = currentChatId,
        messageType = "voice_link",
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
        media =
          MediaDto(
            url = Uri.fromFile(recordedVoice.file).toString(),
            type = "voice",
            format = "m4a",
            mime = "audio/mp4",
            sizeBytes = sizeBytes.takeIf { it > 0L },
            filename = uploadState.filename,
            blurByDefault = false,
            isVoice = true,
            durationSec = uploadState.durationSec,
            waveform = uploadState.waveform,
          ),
        isMine = true,
        isSilent = isSilent,
        deliveryStatus = "sending",
        createdAt = nowUtcIso(),
      )
    _uiState.update {
      it.copy(
        replyTo = null,
        isSilentSend = if (shouldClearSilent) false else it.isSilentSend,
      )
    }
    _pendingMediaUploadsFlow.update { it + (tempId to uploadState) }
    pendingMessagesFlow.update { listOf(pendingMsg) + it }
    if (!cacheObserverStarted) {
      _uiState.update { it.copy(messages = listOf(pendingMsg) + it.messages) }
    }
    launchMediaUploadJob(context.applicationContext, uploadState, chatTitle)
  }

  private fun launchMediaUploadJob(
    appContext: Context,
    uploadState: PendingMediaUploadState,
    chatTitle: String?,
  ) {
    val tempId = uploadState.tempMessageId
    val app = appContext as CardinalApplication
    val job =
      viewModelScope.launch(Dispatchers.IO) {
        try {
          uploadSemaphore.withPermit {
            val previewMetaDeferred =
              if (!uploadState.isVoice && !uploadState.sendAsFile && uploadState.localUri != null) {
                val extLow = uploadState.extension.lowercase(Locale.US)
                val mimeLow = uploadState.mimeType?.lowercase(Locale.US).orEmpty()
                val isClassicImageGif = mimeLow == "image/gif" || extLow == "gif"
                val isVideoPreview =
                  !isClassicImageGif &&
                    (mimeLow.startsWith("video/") ||
                      uploadState.messageType.equals("video_link", ignoreCase = true) ||
                      extLow in setOf("mp4", "webm", "mov", "mkv", "m4v", "3gp") ||
                      (uploadState.sendAsGif && !mimeLow.startsWith("image/")))
                async(Dispatchers.IO) {
                  MediaThumbnailGenerator.extractFromUri(
                    context = appContext,
                    uri = uploadState.localUri,
                    isVideo = isVideoPreview,
                  )
                }
              } else {
                null
              }

            val uploadResult =
              if (uploadState.isVoice && uploadState.localFile != null) {
                app.pomfUploadService.uploadFile(
                  file = uploadState.localFile,
                  displayName = uploadState.filename,
                  mimeType = "audio/mp4",
                  isVoice = true,
                  onProgress = { p -> updateUploadProgress(tempId, p) },
                )
              } else if (uploadState.localUri != null) {
                app.pomfUploadService.uploadUri(
                  context = appContext,
                  uri = uploadState.localUri,
                  isVoice = false,
                  onProgress = { p -> updateUploadProgress(tempId, p) },
                )
              } else {
                PomfUploadResult.Error("فایل انتخاب‌شده در دسترس نیست.")
              }

            when (uploadResult) {
              is PomfUploadResult.Error -> {
                previewMetaDeferred?.cancel()
                markUploadFailed(tempId, uploadResult.message)
              }
              is PomfUploadResult.Success -> {
                val previewMeta = runCatching { previewMetaDeferred?.await() }.getOrNull() ?: MediaPreviewMeta()
                MediaAspectRatioCache.putDimensions(uploadResult.url, previewMeta.width, previewMeta.height)
                BlurredThumbBitmapCache.putRawThumb(uploadResult.url, previewMeta.thumbDataUri)
                updateUploadProgress(tempId, 0.99f)
                val targetId = ensureRealChatCreated()
                if (targetId == null) {
                  markUploadFailed(tempId, "خطا در برقراری ارتباط با گفت‌وگو.")
                  return@withPermit
                }
                val finalMessageType =
                  when {
                    uploadState.sendAsFile -> "file_link"
                    uploadState.isGif -> "gif_link"
                    else -> uploadResult.messageType
                  }
                val extLowFinal = uploadState.extension.lowercase(Locale.US)
                val mimeLowFinal = (uploadResult.mimeType ?: uploadState.mimeType).orEmpty().lowercase(Locale.US)
                val isClassicGifFinal = mimeLowFinal == "image/gif" || extLowFinal == "gif"
                val isVideoGif =
                  uploadState.isGif &&
                    !isClassicGifFinal &&
                    (mimeLowFinal.startsWith("video/") ||
                      extLowFinal in setOf("mp4", "webm", "mov", "mkv", "m4v", "3gp") ||
                      (uploadState.sendAsGif && !mimeLowFinal.startsWith("image/")))
                val finalMediaType =
                  when {
                    uploadState.sendAsFile -> "file"
                    isVideoGif -> "video"
                    else -> null
                  }
                val req =
                  SendMessageRequest(
                    messageType = finalMessageType,
                    mediaType = finalMediaType,
                    mediaUrl = uploadResult.url,
                    mediaFilename = uploadResult.filename.ifBlank { uploadState.filename },
                    mediaSizeBytes = uploadResult.sizeBytes.takeIf { it > 0L },
                    body = uploadState.caption,
                    replyToId = uploadState.replyToId,
                    isSilent = uploadState.isSilent,
                    isVoice = uploadState.isVoice,
                    isGif = uploadState.isGif,
                    durationSec = uploadState.durationSec,
                    waveform = uploadState.waveform,
                    mediaThumb = previewMeta.thumbDataUri,
                    mediaWidth = previewMeta.width,
                    mediaHeight = previewMeta.height,
                    clientMsgId = nextClientMsgId(),
                  )
                when (val sendRes = repo.sendMessage(targetId, req)) {
                  is ApiResult.Success -> {
                    if (uploadState.isGif) {
                      app.gifRepository.saveGifAndSync(
                        repo = repo,
                        item =
                          GifItem(
                            id = 0L,
                            url = uploadResult.url,
                            filename = uploadResult.filename.ifBlank { uploadState.filename },
                            format = uploadState.extension.ifBlank { if (isVideoGif) "mp4" else "gif" },
                            mime = uploadResult.mimeType ?: uploadState.mimeType ?: if (isVideoGif) "video/mp4" else "image/gif",
                            sizeBytes = uploadResult.sizeBytes.coerceAtLeast(uploadState.sizeBytes),
                            durationSec = uploadState.durationSec ?: 0,
                            isVideo = isVideoGif,
                            thumb = previewMeta.thumbDataUri,
                            width = previewMeta.width,
                            height = previewMeta.height,
                          ),
                        scope = viewModelScope,
                      )
                    }
                    // Cache uploaded file locally so sender doesn't need to re-download it.
                    runCatching {
                      if (uploadState.isVoice && uploadState.localFile != null && uploadState.localFile.exists()) {
                        app.downloadManager.registerPreDownloadedFile(
                          url = uploadResult.url,
                          sourceFile = uploadState.localFile,
                          fileName = uploadResult.filename.ifBlank { "voice.m4a" },
                          category = DownloadCategory.VOICE,
                          mimeType = "audio/mp4",
                          chatTitle = chatTitle,
                        )
                        runCatching { uploadState.localFile.delete() }
                      } else if (uploadState.localUri != null && uploadResult.sizeBytes in 1L..(80L * 1024L * 1024L)) {
                        val tempDir = File(appContext.cacheDir, "cardinal_temp").apply { mkdirs() }
                        val ext = uploadResult.filename.substringAfterLast('.', uploadState.extension)
                        val tmpCopy = File(tempDir, "cache_sent_${System.currentTimeMillis()}_${tempId.let { kotlin.math.abs(it) }}.${ext.ifBlank { "bin" }}")
                        val copiedOk =
                          runCatching {
                            appContext.contentResolver.openInputStream(uploadState.localUri)?.use { input ->
                              tmpCopy.outputStream().use { out -> input.copyTo(out, bufferSize = 64 * 1024) }
                            } != null
                          }.getOrDefault(false)
                        if (copiedOk && tmpCopy.exists() && tmpCopy.length() > 0L) {
                          app.downloadManager.registerPreDownloadedFile(
                            url = uploadResult.url,
                            sourceFile = tmpCopy,
                            fileName = uploadResult.filename.ifBlank { uploadState.filename },
                            category = downloadCategoryFromMessageType(finalMessageType),
                            mimeType = uploadResult.mimeType ?: uploadState.mimeType,
                            chatTitle = chatTitle,
                          )
                        }
                        runCatching { tmpCopy.delete() }
                      }
                    }
                    removeOptimisticMedia(tempId, deleteTempFile = false)
                    if (_uiState.value.isDetachedWindow) snapBackToLatest()
                  }
                  is ApiResult.Error -> {
                    if (sendRes.errorCode == "SLOW_MODE_ACTIVE" && sendRes.waitSeconds != null) {
                      startSlowModeCountdown(sendRes.waitSeconds)
                    }
                    markUploadFailed(tempId, sendRes.message)
                  }
                }
              }
            }
          }
        } catch (ce: CancellationException) {
          removeOptimisticMedia(tempId, deleteTempFile = true)
          throw ce
        } catch (e: Exception) {
          markUploadFailed(
            tempId,
            "خطا در اتصال هنگام ارسال فایل. لطفاً اتصال اینترنت را بررسی کنید و دوباره تلاش کنید.",
          )
        }
      }
    uploadJobs[tempId] = job
  }

  fun cancelMediaUpload(tempMessageId: Long) {
    val job = uploadJobs.remove(tempMessageId)
    job?.cancel()
    if (job == null) {
      removeOptimisticMedia(tempMessageId, deleteTempFile = true)
    }
  }

  fun retryMediaUpload(context: Context, tempMessageId: Long, chatTitle: String? = null) {
    val existing = _pendingMediaUploadsFlow.value[tempMessageId] ?: return
    val resetState = existing.copy(progress = 0.02f, isFailed = false, errorMessage = null)
    _pendingMediaUploadsFlow.update { it + (tempMessageId to resetState) }
    pendingMessagesFlow.update { list ->
      list.map { if (it.id == tempMessageId) it.copy(deliveryStatus = "sending") else it }
    }
    if (!cacheObserverStarted) {
      _uiState.update { st ->
        st.copy(
          messages = st.messages.map { if (it.id == tempMessageId) it.copy(deliveryStatus = "sending") else it }
        )
      }
    }
    launchMediaUploadJob(context.applicationContext, resetState, chatTitle)
  }

  fun discardMediaUpload(tempMessageId: Long) {
    uploadJobs.remove(tempMessageId)?.cancel()
    removeOptimisticMedia(tempMessageId, deleteTempFile = true)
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
      val targetId = ensureRealChatCreated() ?: return@launch
      val req =
        SendMessageRequest(
          messageType = "contact",
          contactUserId = contactUserId,
          replyToId = _uiState.value.replyTo?.id,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.sendMessage(targetId, req)) {
        is ApiResult.Success -> {
          _uiState.update { it.copy(replyTo = null) }
          if (_uiState.value.isDetachedWindow) snapBackToLatest()
        }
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
    val chatId = currentChatId
    if (chatId <= 0L || messageId <= 0L) return
    val prevJob = reactionJobs[messageId]
    val job =
      viewModelScope.launch {
        val currentMsg = _uiState.value.messages.firstOrNull { it.id == messageId }
        val baseReactions =
          syncEngine?.liveState?.value?.activeChatReactions?.get(messageId)
            ?: currentMsg?.reactions.orEmpty()
        val optimistic = computeOptimisticReactions(baseReactions, emoji)

        // Step 1: Immediate 0ms visual + live cache + Room update
        applyReactionsState(chatId, messageId, optimistic)

        // Wait for any previous in-flight toggle on the same message to preserve server order
        prevJob?.join()

        // Step 2: Single network call, persist exact server reactions (no redundant delta sync)
        when (val res = repo.toggleReaction(messageId, emoji)) {
          is ApiResult.Success -> {
            val serverReactions = res.data.reactions
            applyReactionsState(chatId, messageId, serverReactions)
          }
          is ApiResult.Error -> {
            applyReactionsState(chatId, messageId, baseReactions, lockMs = 0L)
            _uiState.update { it.copy(errorMessage = res.message) }
          }
        }
      }
    reactionJobs[messageId] = job
    job.invokeOnCompletion {
      if (reactionJobs[messageId] === job) {
        reactionJobs.remove(messageId)
      }
    }
  }

  private suspend fun applyReactionsState(
    chatId: Long,
    messageId: Long,
    reactions: List<ReactionDto>,
    lockMs: Long = 4000L,
  ) {
    _uiState.update { st ->
      val idx = st.messages.indexOfFirst { it.id == messageId }
      if (idx < 0) st
      else {
        val nextList = st.messages.toMutableList()
        nextList[idx] = nextList[idx].copy(reactions = reactions)
        st.copy(messages = nextList)
      }
    }
    syncEngine?.applyLocalMessageReactions(messageId, reactions, lockMs = lockMs)
    repo.patchCachedMessageReactions(chatId, messageId, reactions)
  }

  private fun computeOptimisticReactions(
    current: List<ReactionDto>,
    emoji: String,
  ): List<ReactionDto> {
    val existingMyReaction = current.firstOrNull { it.reactedByMe }
    if (existingMyReaction != null && existingMyReaction.emoji == emoji) {
      return current.mapNotNull { r ->
        if (r.emoji == emoji) {
          val nextCount = (r.count - 1).coerceAtLeast(0)
          if (nextCount == 0) null else r.copy(count = nextCount, reactedByMe = false)
        } else {
          r
        }
      }
    }
    val decremented =
      current.mapNotNull { r ->
        if (r.reactedByMe) {
          val nextCount = (r.count - 1).coerceAtLeast(0)
          if (nextCount == 0) null else r.copy(count = nextCount, reactedByMe = false)
        } else {
          r
        }
      }
    var foundTarget = false
    val updated =
      decremented.map { r ->
        if (r.emoji == emoji) {
          foundTarget = true
          r.copy(count = r.count + 1, reactedByMe = true)
        } else {
          r
        }
      }
    return if (foundTarget) updated else updated + ReactionDto(emoji = emoji, count = 1, reactedByMe = true)
  }

  fun deleteMessage(messageId: Long) {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      val backupMessages = _uiState.value.messages
      val backupPinned = _uiState.value.chat?.pinnedMessage
      val wasDetached = _uiState.value.isDetachedWindow
      _uiState.update { st ->
        val pinned = st.chat?.pinnedMessage
        val nextMsgs =
          if (st.isDetachedWindow) st.messages.filterNot { it.id == messageId } else st.messages
        st.copy(
          messages = nextMsgs,
          chat = if (pinned != null && pinned.id == messageId) st.chat.copy(pinnedMessage = null) else st.chat,
        )
      }
      when (val res = repo.deleteMessage(messageId, currentChatId)) {
        is ApiResult.Success -> {
          repo.syncChatMessagesDelta(currentChatId)
          refreshDetail()
        }
        is ApiResult.Error -> _uiState.update { st ->
          st.copy(
            messages = if (wasDetached || st.isDetachedWindow) backupMessages else st.messages,
            chat = if (backupPinned?.id == messageId) st.chat?.copy(pinnedMessage = backupPinned) else st.chat,
            errorMessage = res.message,
          )
        }
      }
    }
  }

  fun toggleStarMessage(message: MessageDto, hasVipAccess: Boolean) {
    val targetStar = !message.isStarred
    if (targetStar && !hasVipAccess) {
      _uiState.update {
        it.copy(
          errorMessage =
            "★ امکان نشان‌کردن پیام‌ها فقط برای دارندگان تیک طلایی ویژه (VIP) یا تیک آبی رسمی فعال است."
        )
      }
      return
    }
    viewModelScope.launch {
      when (val res = repo.toggleStarMessage(message.id, targetStar)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(
              messages =
                st.messages.map {
                  if (it.id == message.id) it.copy(isStarred = res.data.isStarred) else it
                },
              infoMessage = if (res.data.isStarred) "پیام نشان‌دار شد ★" else "نشان ستاره برداشته شد.",
            )
          }
          if (currentChatId > 0L) repo.syncChatMessagesDelta(currentChatId)
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun loadReaders(messageId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingReaders = true, readers = emptyList()) }
      when (val res = repo.getMessageReaders(messageId)) {
        is ApiResult.Success ->
          _uiState.update { it.copy(isLoadingReaders = false, readers = res.data.readers) }
        is ApiResult.Error ->
          _uiState.update { it.copy(isLoadingReaders = false, errorMessage = res.message) }
      }
    }
  }

  fun loadScheduledMessages() {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingScheduled = true) }
      when (val res = repo.getScheduledMessages(currentChatId)) {
        is ApiResult.Success ->
          _uiState.update {
            it.copy(isLoadingScheduled = false, scheduledMessages = res.data.scheduledMessages)
          }
        is ApiResult.Error ->
          _uiState.update { it.copy(isLoadingScheduled = false, errorMessage = res.message) }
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
      val targetId = ensureRealChatCreated() ?: return@launch
      val req =
        request.copy(
          isSilent = _uiState.value.isSilentSend,
          replyToId = _uiState.value.replyTo?.id,
          clientMsgId = nextClientMsgId(),
        )
      when (val res = repo.createPoll(targetId, req)) {
        is ApiResult.Success -> {
          _uiState.update { it.copy(replyTo = null, isSilentSend = false) }
          if (_uiState.value.isDetachedWindow) snapBackToLatest()
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun votePoll(messageId: Long, optionIndexes: List<Int>) {
    viewModelScope.launch {
      when (val res = repo.votePoll(messageId, optionIndexes)) {
        is ApiResult.Success -> {
          val updatedPoll = res.data.poll
          _uiState.update { st ->
            st.copy(
              messages = st.messages.map { if (it.id == messageId) it.copy(poll = updatedPoll) else it }
            )
          }
          syncEngine?.applyLocalMessagePoll(messageId, updatedPoll)
          repo.updateCachedMessagePoll(currentChatId, messageId, updatedPoll)
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun loadPollVoters(messageId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingPollVoters = true, pollVoters = null) }
      when (val res = repo.getPollVoters(messageId)) {
        is ApiResult.Success ->
          _uiState.update { it.copy(isLoadingPollVoters = false, pollVoters = res.data) }
        is ApiResult.Error ->
          _uiState.update { it.copy(isLoadingPollVoters = false, errorMessage = res.message) }
      }
    }
  }

  fun closePoll(messageId: Long) {
    viewModelScope.launch {
      when (val res = repo.closePoll(messageId)) {
        is ApiResult.Success -> {
          val updatedPoll = res.data.poll
          _uiState.update { st ->
            st.copy(
              messages = st.messages.map { if (it.id == messageId) it.copy(poll = updatedPoll) else it }
            )
          }
          syncEngine?.applyLocalMessagePoll(messageId, updatedPoll)
          repo.updateCachedMessagePoll(currentChatId, messageId, updatedPoll)
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun setAutoDelete(seconds: Int) {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      when (val res = repo.setChatAutoDelete(currentChatId, seconds)) {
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
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      when (val res = repo.setChatTheme(currentChatId, themeColor)) {
        is ApiResult.Success -> {
          _uiState.update { st -> st.copy(chat = st.chat?.copy(themeColor = res.data.themeColor)) }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun pinMessage(messageId: Long, pinForBoth: Boolean = false) {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      when (val res = repo.pinMessage(currentChatId, messageId, pinForBoth)) {
        is ApiResult.Success -> {
          val pinned = res.data.pinnedMessage
          syncEngine?.patchPinnedMessage(currentChatId, pinned)
          _uiState.update {
            it.copy(
              chat = it.chat?.copy(pinnedMessage = pinned),
              infoMessage = if (pinForBoth) "پیام برای هر دو طرف سنجاق شد." else "پیام سنجاق شد.",
            )
          }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun unpinMessage(unpinForBoth: Boolean = false) {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      when (val res = repo.unpinMessage(currentChatId, unpinForBoth)) {
        is ApiResult.Success -> {
          val pinned = res.data.pinnedMessage
          syncEngine?.patchPinnedMessage(currentChatId, pinned)
          _uiState.update { it.copy(chat = it.chat?.copy(pinnedMessage = pinned)) }
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun bulkDeleteMessages(
    messageIds: List<Long>,
    onCompleted: (deletedCount: Int, skippedCount: Int) -> Unit,
  ) {
    val cleanIds = messageIds.filter { it > 0L }.distinct()
    if (cleanIds.isEmpty() || currentChatId <= 0L) {
      onCompleted(0, 0)
      return
    }
    viewModelScope.launch {
      val backupMessages = _uiState.value.messages
      val backupPinned = _uiState.value.chat?.pinnedMessage
      val wasDetached = _uiState.value.isDetachedWindow
      _uiState.update { st ->
        val pinned = st.chat?.pinnedMessage
        val nextMsgs =
          if (st.isDetachedWindow) st.messages.filterNot { it.id in cleanIds } else st.messages
        st.copy(
          messages = nextMsgs,
          chat = if (pinned != null && pinned.id in cleanIds) st.chat.copy(pinnedMessage = null) else st.chat,
        )
      }
      when (val res = repo.bulkDeleteMessages(currentChatId, cleanIds)) {
        is ApiResult.Success -> {
          refreshDetail()
          onCompleted(res.data.deletedMessageIds.size, res.data.skippedMessageIds.size)
        }
        is ApiResult.Error -> {
          _uiState.update { st ->
            st.copy(
              messages = if (wasDetached || st.isDetachedWindow) backupMessages else st.messages,
              chat = if (backupPinned != null && backupPinned.id in cleanIds) st.chat?.copy(pinnedMessage = backupPinned) else st.chat,
              errorMessage = res.message,
            )
          }
        }
      }
    }
  }

  fun forwardMessage(sourceMessageId: Long, targetChatId: Long) {
    viewModelScope.launch {
      when (val res = repo.forwardMessage(targetChatId, sourceMessageId)) {
        is ApiResult.Success -> _uiState.update { it.copy(infoMessage = "پیام با موفقیت بازارسال شد.") }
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
        _uiState.update {
          it.copy(infoMessage = "${Formatters.formatInt(successCount)} پیام بازارسال شد.")
        }
      } else if (successCount > 0) {
        _uiState.update {
          it.copy(
            infoMessage = "${Formatters.formatInt(successCount)} پیام بازارسال شد؛ برخی ارسال نشدند."
          )
        }
      } else if (lastError != null) {
        _uiState.update { it.copy(errorMessage = lastError) }
      }
    }
  }

  fun searchMessages(query: String) {
    searchJob?.cancel()
    if (currentChatId <= 0L) return
    if (query.isBlank()) {
      _uiState.update { it.copy(searchResults = null, isSearching = false) }
      return
    }
    searchJob =
      viewModelScope.launch {
        _uiState.update { it.copy(isSearching = true) }
        when (val res = repo.searchChatMessages(currentChatId, query)) {
          is ApiResult.Success ->
            _uiState.update { it.copy(searchResults = res.data.messages, isSearching = false) }
          is ApiResult.Error ->
            _uiState.update { it.copy(isSearching = false, errorMessage = res.message) }
        }
      }
  }

  fun clearSearch() {
    searchJob?.cancel()
    _uiState.update { it.copy(searchResults = null, isSearching = false) }
  }

  fun toggleMute() {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      when (val res = repo.toggleMute(currentChatId)) {
        is ApiResult.Success -> refreshDetail()
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun clearHistory(forBoth: Boolean) {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      _uiState.update { st -> st.copy(chat = st.chat?.copy(pinnedMessage = null)) }
      when (val res = repo.clearHistory(currentChatId, forBoth)) {
        is ApiResult.Success -> {
          pendingMessagesFlow.value = emptyList()
          failedRequests.clear()
          _uiState.update {
            it.copy(
              messages = emptyList(),
              isDetachedWindow = false,
              hasMoreNewer = false,
              highlightedMessageId = null,
              infoMessage = "تاریخچه پیام‌ها پاک شد.",
            )
          }
          refreshDetail()
        }
        is ApiResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun leaveCurrentChat(onLeft: () -> Unit) {
    if (currentChatId <= 0L) return
    viewModelScope.launch {
      when (val res = repo.leaveChat(currentChatId)) {
        is ApiResult.Success -> {
          repo.refreshChats()
          onLeft()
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
          chatId = currentChatId.takeIf { it > 0L },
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

  override fun onCleared() {
    if (heldHistoryChatId > 0L) repo.releaseHistory(heldHistoryChatId)
    super.onCleared()
  }

  class Factory(
    private val chatId: Long,
    private val repo: CardinalRepository,
    private val isPreview: Boolean = false,
    private val initialJumpMessageId: Long? = null,
    private val pendingPeerId: Long = 0L,
    private val syncEngine: CardinalSyncEngine? = null,
    private val initialChat: ChatDto? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      ChatViewModel(
        initialChatId = chatId,
        repo = repo,
        initialIsPreview = isPreview,
        initialJumpMessageId = initialJumpMessageId,
        pendingPeerId = pendingPeerId,
        syncEngine = syncEngine,
        initialChat = initialChat,
      ) as T
  }
}
