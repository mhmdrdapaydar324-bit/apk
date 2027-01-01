package com.example.sync

import com.example.data.model.AdDto
import com.example.data.model.BadgeStatusDto
import com.example.data.model.CallSummaryDto
import com.example.data.model.OnlineUserStatusDto
import com.example.data.model.PinnedMessageDto
import com.example.data.model.PollDto
import com.example.data.model.ReactionDto
import com.example.data.model.TypingUserDto
import com.example.data.model.UnreadMentionInfoDto
import com.example.data.model.UnreadReactionInfoDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.util.CardinalNotificationHelper
import android.os.SystemClock
import android.util.Log
import java.util.LinkedHashSet
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import androidx.compose.runtime.Immutable

@Immutable
data class SyncLiveSnapshot(
  val typingByChat: Map<Long, List<TypingUserDto>> = emptyMap(),
  val onlineUsers: Map<Long, OnlineUserStatusDto> = emptyMap(),
  val groupOnlineCounts: Map<Long, Int> = emptyMap(),
  val activeChatReactions: Map<Long, List<ReactionDto>> = emptyMap(),
  val activeChatViews: Map<Long, Int> = emptyMap(),
  val activeChatPolls: Map<Long, PollDto> = emptyMap(),
  val activeChatPinnedMessage: PinnedMessageDto? = null,
  val activeChatHasPinnedSnapshot: Boolean = false,
  val activeChatSenderBadges: Map<Long, BadgeStatusDto> = emptyMap(),
  val meBadges: BadgeStatusDto? = null,
  val chatBadges: Map<Long, BadgeStatusDto> = emptyMap(),
  val chatAutoDelete: Map<Long, Int> = emptyMap(),
  val chatThemes: Map<Long, String> = emptyMap(),
  val manualUnreadChats: Set<Long> = emptySet(),
  val readReceipts: Map<Long, Long> = emptyMap(),
  val deliveryReceipts: Map<Long, Long> = emptyMap(),
  val unreadOverrides: Map<Long, Int> = emptyMap(),
  val unreadMentionsByChat: Map<Long, UnreadMentionInfoDto> = emptyMap(),
  val unreadReactionsByChat: Map<Long, UnreadReactionInfoDto> = emptyMap(),
  val activeAds: List<AdDto> = emptyList(),
  val incomingCall: CallSummaryDto? = null,
  val activeChatCalls: Map<Long, CallSummaryDto> = emptyMap(),
)

class CardinalSyncEngine(private val repo: CardinalRepository) {
  private val engineErrorHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("CardinalSyncEngine", "Recovered coroutine exception: ${throwable.message}", throwable)
  }
  private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + engineErrorHandler)
  private val syncMutex = Mutex()

  private val _liveState = MutableStateFlow(SyncLiveSnapshot())
  val liveState: StateFlow<SyncLiveSnapshot> = _liveState.asStateFlow()

  private val _isForeground = MutableStateFlow(false)
  val isForeground: StateFlow<Boolean> = _isForeground.asStateFlow()

  private val activeChatIdFlow = MutableStateFlow<Long?>(null)
  private val notifiedMsgLock = Any()
  private val notifiedMessageIds: LinkedHashSet<Long> = LinkedHashSet()
  private val notifiedReactionLock = Any()
  private val notifiedReactionKeys: LinkedHashSet<String> = LinkedHashSet()
  private val localReactionLockUntilMs = ConcurrentHashMap<Long, Long>()
  private val localPollLockUntilMs = ConcurrentHashMap<Long, Long>()
  private val localReadLockUntilMs = ConcurrentHashMap<Long, Long>()
  private val localReadFloorUnread = ConcurrentHashMap<Long, Int>()
  @Volatile private var hasCompletedInitialSync = false
  @Volatile private var lastChatsRefreshMs = 0L
  @Volatile private var consecutiveFailures = 0
  @Volatile private var lastRetryAfterMs = 0L
  @Volatile private var lastNetworkTriggerMs = 0L
  @Volatile private var callSyncListener: ((CallSummaryDto?, Map<Long, CallSummaryDto>) -> Unit)? = null

  fun setCallSyncListener(listener: ((CallSummaryDto?, Map<Long, CallSummaryDto>) -> Unit)?) {
    callSyncListener = listener
  }

  private fun addNotifiedMessageId(id: Long): Boolean {
    synchronized(notifiedMsgLock) {
      if (!notifiedMessageIds.add(id)) return false
      while (notifiedMessageIds.size > 1000) {
        val it = notifiedMessageIds.iterator()
        if (it.hasNext()) {
          it.next()
          it.remove()
        }
      }
      return true
    }
  }

  private fun addNotifiedReactionKey(key: String): Boolean {
    synchronized(notifiedReactionLock) {
      if (!notifiedReactionKeys.add(key)) return false
      while (notifiedReactionKeys.size > 1000) {
        val it = notifiedReactionKeys.iterator()
        if (it.hasNext()) {
          it.next()
          it.remove()
        }
      }
      return true
    }
  }

  private fun clearReactionKeysForChat(chatId: Long) {
    val prefix = "$chatId:"
    synchronized(notifiedReactionLock) {
      notifiedReactionKeys.removeAll { it.startsWith(prefix) }
    }
  }

  private var foregroundSyncJob: Job? = null
  private var heartbeatJob: Job? = null

  fun setForeground(foreground: Boolean) {
    if (_isForeground.value == foreground) return
    _isForeground.value = foreground
    if (foreground) {
      startForegroundLoops()
    } else {
      stopForegroundLoops()
      engineScope.launch { repo.prefs.flushSyncCursor() }
    }
  }

  fun setActiveChatId(chatId: Long?) {
    val previous = activeChatIdFlow.value
    activeChatIdFlow.value = chatId
    if (previous != chatId) {
      localReactionLockUntilMs.clear()
      localPollLockUntilMs.clear()
      _liveState.update { st ->
        if (
          st.activeChatReactions.isEmpty() &&
            st.activeChatViews.isEmpty() &&
            st.activeChatPolls.isEmpty() &&
            st.activeChatPinnedMessage == null &&
            !st.activeChatHasPinnedSnapshot &&
            st.activeChatSenderBadges.isEmpty()
        ) {
          st
        } else {
          st.copy(
            activeChatReactions = emptyMap(),
            activeChatViews = emptyMap(),
            activeChatPolls = emptyMap(),
            activeChatPinnedMessage = null,
            activeChatHasPinnedSnapshot = false,
            activeChatSenderBadges = emptyMap(),
          )
        }
      }
    }
    if (chatId != null) {
      CardinalNotificationHelper.cancelChatNotification(repo.appContext, chatId)
    }
  }

  fun clearActiveChatIdIfMatches(chatId: Long) {
    if (activeChatIdFlow.value == chatId) {
      setActiveChatId(null)
    }
  }

  fun patchPinnedMessage(chatId: Long, pinned: PinnedMessageDto?) {
    if (activeChatIdFlow.value != chatId) return
    _liveState.update { st ->
      if (st.activeChatHasPinnedSnapshot && st.activeChatPinnedMessage == pinned) st
      else st.copy(activeChatPinnedMessage = pinned, activeChatHasPinnedSnapshot = true)
    }
  }

  fun applyLocalMessageReactions(
    messageId: Long,
    reactions: List<ReactionDto>,
    lockMs: Long = 4000L,
  ) {
    localReactionLockUntilMs[messageId] = SystemClock.elapsedRealtime() + lockMs
    _liveState.update { st ->
      st.copy(activeChatReactions = st.activeChatReactions + (messageId to reactions))
    }
  }

  fun applyLocalMessagePoll(
    messageId: Long,
    poll: PollDto,
    lockMs: Long = 3500L,
  ) {
    localPollLockUntilMs[messageId] = SystemClock.elapsedRealtime() + lockMs
    _liveState.update { st ->
      st.copy(activeChatPolls = st.activeChatPolls + (messageId to poll))
    }
  }

  fun patchActiveChatViews(chatId: Long, viewsDelta: Map<Long, Int>) {
    if (viewsDelta.isEmpty() || activeChatIdFlow.value != chatId) return
    _liveState.update { st ->
      val merged = st.activeChatViews + viewsDelta
      if (merged == st.activeChatViews) st else st.copy(activeChatViews = merged)
    }
  }

  fun applyLocalReadCursor(chatId: Long, unreadCount: Int) {
    val safeUnread = unreadCount.coerceAtLeast(0)
    localReadLockUntilMs[chatId] = SystemClock.elapsedRealtime() + 4_500L
    localReadFloorUnread[chatId] = safeUnread
    _liveState.update { state ->
      val nextOverrides = state.unreadOverrides.toMutableMap().apply {
        put(chatId, safeUnread)
      }
      val nextManual = state.manualUnreadChats - chatId
      if (nextOverrides == state.unreadOverrides && nextManual == state.manualUnreadChats) {
        state
      } else {
        state.copy(
          unreadOverrides = nextOverrides,
          manualUnreadChats = nextManual,
        )
      }
    }
  }

  fun nextDelayMs(baseMs: Long, maxMs: Long): Long {
    val failures = consecutiveFailures
    val retryFloor = lastRetryAfterMs
    if (failures == 0) return maxOf(baseMs, retryFloor).coerceAtMost(maxMs)
    val shift = (failures - 1).coerceAtMost(4)
    val expDelay = minOf(maxMs, baseMs * (1L shl shift))
    return maxOf(expDelay, retryFloor).coerceAtMost(maxMs)
  }

  fun onNetworkAvailable() {
    val nowElapsed = SystemClock.elapsedRealtime()
    consecutiveFailures = 0
    lastRetryAfterMs = 0L
    if (!_isForeground.value) return
    if (nowElapsed - lastNetworkTriggerMs < 1_000L) return
    lastNetworkTriggerMs = nowElapsed
    triggerImmediateSync()
  }

  fun triggerImmediateSync() {
    engineScope.launch {
      if (_isForeground.value && !repo.prefs.getToken().isNullOrBlank()) {
        performSyncTick()
      }
    }
  }

  fun startForegroundLoops() {
    if (foregroundSyncJob?.isActive != true) {
      foregroundSyncJob =
        engineScope.launch {
          while (isActive && _isForeground.value) {
            if (!repo.prefs.getToken().isNullOrBlank()) {
              performSyncTick()
            }
            val baseMs =
              when {
                com.example.CardinalApplication.effectiveUltraLowEnd ->
                  if (activeChatIdFlow.value != null) 3_200L else 4_500L
                com.example.CardinalApplication.effectiveLowRam -> 3_000L
                else -> 2_500L
              }
            delay(nextDelayMs(baseMs = baseMs, maxMs = 25_000L))
          }
        }
    }
    if (heartbeatJob?.isActive != true) {
      heartbeatJob =
        engineScope.launch {
          while (isActive && _isForeground.value) {
            if (!repo.prefs.getToken().isNullOrBlank()) {
              repo.sendHeartbeat()
            }
            val hbMs =
              if (com.example.CardinalApplication.effectiveUltraLowEnd) 45_000L else 25_000L
            delay(hbMs)
          }
        }
    }
  }

  fun stopForegroundLoops() {
    foregroundSyncJob?.cancel()
    foregroundSyncJob = null
    heartbeatJob?.cancel()
    heartbeatJob = null
  }

  fun resetSessionState() {
    stopForegroundLoops()
    hasCompletedInitialSync = false
    synchronized(notifiedMsgLock) { notifiedMessageIds.clear() }
    synchronized(notifiedReactionLock) { notifiedReactionKeys.clear() }
    localReactionLockUntilMs.clear()
    localPollLockUntilMs.clear()
    localReadLockUntilMs.clear()
    localReadFloorUnread.clear()
    consecutiveFailures = 0
    lastRetryAfterMs = 0L
    activeChatIdFlow.value = null
    _liveState.value = SyncLiveSnapshot()
  }

  fun replaceActiveAds(ads: List<AdDto>) {
    repo.pruneTrackedAdViews(ads.map { it.id }.toSet())
    _liveState.update { state ->
      if (state.activeAds == ads) state else state.copy(activeAds = ads)
    }
  }

  fun updateMeBadgesIfPresent(badge: BadgeStatusDto) {
    _liveState.update { state ->
      val prev = state.meBadges
      if (prev == badge) state else state.copy(meBadges = badge)
    }
  }

  fun applyMentionReadUpdate(chatId: Long, count: Int, messageIds: List<Long>) {
    _liveState.update { state ->
      val nextMap = state.unreadMentionsByChat.toMutableMap()
      nextMap[chatId] = UnreadMentionInfoDto(
        count = count.coerceAtLeast(0),
        messageIds = messageIds,
      )
      state.copy(unreadMentionsByChat = nextMap)
    }
  }

  fun patchUnreadReactions(chatId: Long, count: Int, messageIds: List<Long>) {
    _liveState.update { state ->
      val prev = state.unreadReactionsByChat[chatId]
      val nextMap = state.unreadReactionsByChat.toMutableMap()
      nextMap[chatId] =
        UnreadReactionInfoDto(
          count = count.coerceAtLeast(0),
          totalReactions = prev?.totalReactions ?: count.coerceAtLeast(0),
          messageIds = messageIds,
          latestEmoji = prev?.latestEmoji ?: "❤️",
          latestReactorName = prev?.latestReactorName ?: "",
        )
      state.copy(unreadReactionsByChat = nextMap)
    }
  }

  suspend fun performSyncTick() {
    syncMutex.withLock {
      if (repo.prefs.getToken().isNullOrBlank()) return
      val uid = repo.prefs.getUserId() ?: return
      val hadSyncedBefore = hasCompletedInitialSync
      val previousSinceId = repo.prefs.getSinceMessageId()
      val activeId = activeChatIdFlow.value
      val inForeground = _isForeground.value

      val res = repo.syncTick(if (inForeground) activeId else null)
      if (res is ApiResult.Success) {
        consecutiveFailures = 0
        lastRetryAfterMs = 0L
        val sync = res.data
        val nowMs = System.currentTimeMillis()
        if (
          (sync.newMessages.isNotEmpty() ||
            sync.updatedMessages.isNotEmpty() ||
            sync.deletedMessages.isNotEmpty() ||
            sync.deletedMessageIds.isNotEmpty()) &&
            (nowMs - lastChatsRefreshMs >= 4000L || !hadSyncedBefore)
        ) {
          lastChatsRefreshMs = nowMs
          repo.refreshChats()
        }
        hasCompletedInitialSync = true

        val deletedIdSet =
          (sync.deletedMessages.map { it.id } + sync.deletedMessageIds).toHashSet()
        val rawMentions =
          sync.unreadMentionsByChat
            .mapNotNull { (k, v) ->
              k.toLongOrNull()?.let { cId ->
                val prunedIds =
                  if (deletedIdSet.isEmpty()) v.messageIds
                  else v.messageIds.filter { it !in deletedIdSet }
                cId to UnreadMentionInfoDto(
                  count = if (prunedIds.size < v.messageIds.size) prunedIds.size else v.count.coerceAtLeast(0),
                  messageIds = prunedIds,
                )
              }
            }
            .toMap()

        val rawReactions =
          sync.unreadReactionsByChat
            .mapNotNull { (k, v) ->
              k.toLongOrNull()?.let { cId ->
                val prunedIds =
                  if (deletedIdSet.isEmpty()) v.messageIds
                  else v.messageIds.filter { it !in deletedIdSet }
                cId to v.copy(
                  count = if (prunedIds.size < v.messageIds.size) prunedIds.size else v.count.coerceAtLeast(0),
                  messageIds = prunedIds,
                )
              }
            }
            .toMap()

        // Seed existing reaction keys on first sync to avoid spamming old reactions
        if (!hadSyncedBefore) {
          rawReactions.forEach { (cId, info) ->
            info.messageIds.forEach { msgId ->
              addNotifiedReactionKey("$cId:$msgId:${info.totalReactions}:${info.messageIds.hashCode()}")
            }
          }
        } else if (rawReactions.isNotEmpty()) {
          rawReactions.forEach { (cId, info) ->
            if (info.count <= 0 || info.messageIds.isEmpty()) {
              clearReactionKeysForChat(cId)
              return@forEach
            }
            val latestMsgId = info.messageIds.lastOrNull() ?: return@forEach
            val key = "$cId:$latestMsgId:${info.totalReactions}:${info.messageIds.hashCode()}"
            if (addNotifiedReactionKey(key) && !(inForeground && activeId == cId)) {
              val chat = repo.getCachedChat(uid, cId)
              if (chat == null || chat.type == "private" || chat.type == "group") {
                CardinalNotificationHelper.showNewReactionNotification(
                  context = repo.appContext,
                  chat = chat,
                  chatId = cId,
                  messageId = latestMsgId,
                  emoji = info.latestEmoji.ifBlank { "❤️" },
                  reactorName = info.latestReactorName,
                )
              }
            }
          }
        }

        // Notify for incoming non-system messages in unmuted chats — AND mentions/replies even in muted groups!
        if ((hadSyncedBefore || previousSinceId > 0L) && sync.newMessages.isNotEmpty()) {
          val newestByChat =
            sync.newMessages
              .filter { msg ->
                !msg.isMine &&
                  !msg.isDeleted &&
                  msg.messageType != "system" &&
                  !(inForeground && activeId == msg.chatId) &&
                  addNotifiedMessageId(msg.id)
              }
              .groupBy { it.chatId }

          newestByChat.forEach { (chatId, msgs) ->
            val chat = repo.getCachedChat(uid, chatId)
            val mentionIdsHere = rawMentions[chatId]?.messageIds.orEmpty().toHashSet()
            val mentionMsg = msgs.lastOrNull { it.id in mentionIdsHere }
            val shouldNotifyMention = mentionMsg != null
            if (shouldNotifyMention) {
              val senderName = mentionMsg.sender?.fullName ?: "کاربر"
              val isReplyToMe = mentionMsg.replyTo?.senderId == uid
              val overrideText =
                if (isReplyToMe) "@ $senderName به پیام شما پاسخ داد"
                else "@ $senderName شما را تگ کرد"
              CardinalNotificationHelper.showNewMessageNotification(
                context = repo.appContext,
                chat = chat,
                message = mentionMsg,
                overrideText = overrideText,
              )
            } else if (chat == null || !chat.isMuted) {
              msgs.lastOrNull()?.let { latestMsg ->
                CardinalNotificationHelper.showNewMessageNotification(
                  context = repo.appContext,
                  chat = chat,
                  message = latestMsg,
                )
              }
            }
          }
        }

        val syncedAds = sync.activeAds
        if (syncedAds != null) {
          repo.pruneTrackedAdViews(syncedAds.map { it.id }.toSet())
        }

        val nextTyping =
          sync.typing.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextOnlineDelta =
          sync.onlineUsers.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextGroupOnline =
          sync.groupOnlineCounts.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextReactions =
          sync.activeChatReactions.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextViewsDelta =
          sync.activeChatViews.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextPollsDelta =
          sync.activeChatPolls.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextSenderBadges =
          sync.activeChatSenderBadges.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextChatBadges =
          sync.chatBadges.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextAutoDeleteDelta =
          sync.chatAutoDelete.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextThemesDelta =
          sync.chatThemes.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextManualUnread = sync.manualUnreadChats.toSet()
        val nextReadDelta =
          sync.readReceipts.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextDeliveryDelta =
          sync.deliveryReceipts.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextUnreadOverridesRaw =
          sync.unreadCounts.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val incomingChatIdsWithNewMsg =
          sync.newMessages.asSequence().filter { !it.isMine }.map { it.chatId }.toHashSet()
        val nextUnreadMentions = rawMentions
        val nextUnreadReactions = rawReactions
        val nextActiveChatCalls =
          sync.activeChatCalls.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        val nextIncomingCall = sync.incomingCall
        callSyncListener?.invoke(nextIncomingCall, nextActiveChatCalls)
        val sameActiveChat = activeId != null && activeChatIdFlow.value == activeId

        _liveState.update { state ->
          val next =
            state.copy(
              typingByChat = if (state.typingByChat == nextTyping) state.typingByChat else nextTyping,
              onlineUsers =
                if (nextOnlineDelta.isEmpty()) state.onlineUsers
                else {
                  val merged = state.onlineUsers + nextOnlineDelta
                  if (merged == state.onlineUsers) state.onlineUsers else merged
                },
              groupOnlineCounts =
                if (state.groupOnlineCounts == nextGroupOnline) state.groupOnlineCounts
                else nextGroupOnline,
              activeChatReactions =
                if (!sameActiveChat) {
                  state.activeChatReactions
                } else {
                  val nowElapsed = SystemClock.elapsedRealtime()
                  val merged = HashMap<Long, List<ReactionDto>>(nextReactions.size + state.activeChatReactions.size)
                  merged.putAll(nextReactions)
                  val expiredKeys = mutableListOf<Long>()
                  localReactionLockUntilMs.forEach { (msgId, untilMs) ->
                    if (untilMs > nowElapsed) {
                      state.activeChatReactions[msgId]?.let { lockedList ->
                        merged[msgId] = lockedList
                      }
                    } else {
                      expiredKeys.add(msgId)
                    }
                  }
                  expiredKeys.forEach { localReactionLockUntilMs.remove(it) }
                  if (state.activeChatReactions == merged) state.activeChatReactions else merged
                },
              activeChatViews =
                if (sameActiveChat && nextViewsDelta.isNotEmpty()) {
                  val merged = state.activeChatViews + nextViewsDelta
                  if (merged == state.activeChatViews) state.activeChatViews else merged
                } else state.activeChatViews,
              activeChatPolls =
                if (sameActiveChat && nextPollsDelta.isNotEmpty()) {
                  val nowElapsed = SystemClock.elapsedRealtime()
                  val merged = HashMap<Long, PollDto>(state.activeChatPolls.size + nextPollsDelta.size)
                  merged.putAll(state.activeChatPolls)
                  nextPollsDelta.forEach { (msgId, incoming) ->
                    val lockUntil = localPollLockUntilMs[msgId]
                    val locked = state.activeChatPolls[msgId]
                    if (lockUntil != null && lockUntil > nowElapsed && locked != null) {
                      if (incoming.effectiveTotalVoters > locked.effectiveTotalVoters) {
                        localPollLockUntilMs.remove(msgId)
                        merged[msgId] = incoming
                      }
                    } else {
                      if (lockUntil != null) localPollLockUntilMs.remove(msgId)
                      merged[msgId] = incoming
                    }
                  }
                  if (merged == state.activeChatPolls) state.activeChatPolls else merged
                } else state.activeChatPolls,
              activeChatPinnedMessage =
                if (sameActiveChat) {
                  val syncedPin = sync.activeChatPinnedMessage
                  if (syncedPin == null || (sync.deletedMessages.isEmpty() && sync.deletedMessageIds.isEmpty())) {
                    syncedPin
                  } else {
                    val isPinDeleted =
                      syncedPin.id in deletedIdSet &&
                        (syncedPin.id in sync.deletedMessageIds ||
                          sync.deletedMessages.any { it.chatId == activeId && it.id == syncedPin.id })
                    if (isPinDeleted) null else syncedPin
                  }
                } else state.activeChatPinnedMessage,
              activeChatHasPinnedSnapshot = sameActiveChat,
              activeChatSenderBadges =
                if (sameActiveChat) {
                  if (state.activeChatSenderBadges == nextSenderBadges) state.activeChatSenderBadges
                  else nextSenderBadges
                } else state.activeChatSenderBadges,
              meBadges = run {
                val serverMe = sync.meBadges
                val senderMe =
                  if (sameActiveChat) sync.activeChatSenderBadges[uid.toString()] else null
                val authoritative = serverMe ?: senderMe
                if (authoritative != null) {
                  if (authoritative == state.meBadges) state.meBadges else authoritative
                } else {
                  state.meBadges
                }
              },
              chatBadges =
                if (state.chatBadges == nextChatBadges) state.chatBadges else nextChatBadges,
              chatAutoDelete =
                if (nextAutoDeleteDelta.isEmpty()) state.chatAutoDelete
                else {
                  val merged = state.chatAutoDelete + nextAutoDeleteDelta
                  if (merged == state.chatAutoDelete) state.chatAutoDelete else merged
                },
              chatThemes =
                if (nextThemesDelta.isEmpty()) state.chatThemes
                else {
                  val merged = state.chatThemes + nextThemesDelta
                  if (merged == state.chatThemes) state.chatThemes else merged
                },
              manualUnreadChats = run {
                val nowElapsed = SystemClock.elapsedRealtime()
                val filteredManual =
                  nextManualUnread.filterTo(HashSet()) { cid ->
                    val lockUntil = localReadLockUntilMs[cid] ?: 0L
                    !(lockUntil > nowElapsed && cid !in incomingChatIdsWithNewMsg)
                  }
                if (state.manualUnreadChats == filteredManual) state.manualUnreadChats
                else filteredManual
              },
              readReceipts =
                if (nextReadDelta.isEmpty()) state.readReceipts
                else {
                  val merged = state.readReceipts + nextReadDelta
                  if (merged == state.readReceipts) state.readReceipts else merged
                },
              deliveryReceipts =
                if (nextDeliveryDelta.isEmpty()) state.deliveryReceipts
                else {
                  val merged = state.deliveryReceipts + nextDeliveryDelta
                  if (merged == state.deliveryReceipts) state.deliveryReceipts else merged
                },
              unreadOverrides = run {
                val nowElapsed = SystemClock.elapsedRealtime()
                val expiredLocks = mutableListOf<Long>()
                val mergedUnread = HashMap<Long, Int>(state.unreadOverrides.size + nextUnreadOverridesRaw.size)
                // Preserve explicit zero entries for previously tracked chats omitted by server
                state.unreadOverrides.forEach { (cid, _) ->
                  if (cid !in nextUnreadOverridesRaw) {
                    mergedUnread[cid] = 0
                  }
                }
                nextUnreadOverridesRaw.forEach { (cid, serverCount) ->
                  val lockUntil = localReadLockUntilMs[cid]
                  if (lockUntil != null && lockUntil > nowElapsed) {
                    if (cid in incomingChatIdsWithNewMsg) {
                      localReadLockUntilMs.remove(cid)
                      localReadFloorUnread.remove(cid)
                      mergedUnread[cid] = serverCount
                    } else {
                      val floor = localReadFloorUnread[cid]
                      mergedUnread[cid] = if (floor != null) minOf(serverCount, floor) else serverCount
                    }
                  } else {
                    if (lockUntil != null) expiredLocks.add(cid)
                    mergedUnread[cid] = serverCount
                  }
                }
                expiredLocks.forEach {
                  localReadLockUntilMs.remove(it)
                  localReadFloorUnread.remove(it)
                }
                if (state.unreadOverrides == mergedUnread) state.unreadOverrides
                else mergedUnread
              },
              unreadMentionsByChat = run {
                val merged = state.unreadMentionsByChat.toMutableMap()
                for ((cId, info) in nextUnreadMentions) {
                  merged[cId] = info
                }
                // Preserve explicit zero entries when server omits a previously tracked chat
                for (existingChatId in state.unreadMentionsByChat.keys) {
                  if (existingChatId !in nextUnreadMentions) {
                    merged[existingChatId] = UnreadMentionInfoDto(count = 0, messageIds = emptyList())
                  } else if (deletedIdSet.isNotEmpty()) {
                    val prev = merged[existingChatId]
                    if (prev != null) {
                      val pruned = prev.messageIds.filter { it !in deletedIdSet }
                      if (pruned.size != prev.messageIds.size) {
                        merged[existingChatId] = UnreadMentionInfoDto(count = pruned.size, messageIds = pruned)
                      }
                    }
                  }
                }
                if (state.unreadMentionsByChat == merged) state.unreadMentionsByChat else merged
              },
              unreadReactionsByChat = run {
                val merged = state.unreadReactionsByChat.toMutableMap()
                for ((cId, info) in nextUnreadReactions) {
                  merged[cId] = info
                }
                for (existingChatId in state.unreadReactionsByChat.keys) {
                  if (existingChatId !in nextUnreadReactions) {
                    val prev = state.unreadReactionsByChat[existingChatId]
                    if (prev == null || prev.count != 0 || prev.messageIds.isNotEmpty()) {
                      merged[existingChatId] = UnreadReactionInfoDto(count = 0, messageIds = emptyList())
                      clearReactionKeysForChat(existingChatId)
                    }
                  } else if (deletedIdSet.isNotEmpty()) {
                    val prev = merged[existingChatId]
                    if (prev != null) {
                      val pruned = prev.messageIds.filter { it !in deletedIdSet }
                      if (pruned.size != prev.messageIds.size) {
                        merged[existingChatId] = prev.copy(count = pruned.size, messageIds = pruned)
                        if (pruned.isEmpty()) clearReactionKeysForChat(existingChatId)
                      }
                    }
                  }
                }
                if (state.unreadReactionsByChat == merged) state.unreadReactionsByChat else merged
              },
              // Unconditionally replace activeAds whenever server includes the field (even emptyList()!).
              activeAds =
                if (syncedAds != null) {
                  if (state.activeAds == syncedAds) state.activeAds else syncedAds
                } else state.activeAds,
              incomingCall =
                if (state.incomingCall == nextIncomingCall) state.incomingCall else nextIncomingCall,
              activeChatCalls =
                if (state.activeChatCalls == nextActiveChatCalls) state.activeChatCalls else nextActiveChatCalls,
            )
          if (next == state) state else next
        }
      } else if (res is ApiResult.Error) {
        consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(6)
        val waitSec = res.waitSeconds
        if (waitSec != null && waitSec > 0) {
          lastRetryAfterMs = (waitSec * 1000L).coerceAtMost(60_000L)
        }
      }
    }
  }
}
