package com.example.ui.viewmodel

import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadPreferences
import com.example.data.local.ThemeMode
import com.example.data.model.*
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.sync.CardinalSyncEngine
import com.example.sync.CardinalSyncService
import com.example.util.AdTargetParser
import com.example.util.CardinalNotificationHelper
import com.example.util.Formatters
import com.example.util.hasVipOrOfficialBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class ChatFilterTab(val label: String) {
  ALL("همه"),
  PRIVATE("خصوصی"),
  GROUP("گروه‌ها"),
  CHANNEL("کانال‌ها"),
  UNREAD("خوانده‌نشده"),
}

sealed interface HomeTabItem {
  val stableId: String
  val label: String

  data class Default(val tab: ChatFilterTab) : HomeTabItem {
    override val stableId: String = "TAB:${tab.name}"
    override val label: String = tab.label
  }

  data class Folder(val folder: ChatFolderDto) : HomeTabItem {
    override val stableId: String = "FOLDER:${folder.id}"
    override val label: String = "${folder.icon} ${folder.title}"
  }
}

@Immutable
data class HomeChatsSnapshot(
  val archivedChats: List<ChatDto> = emptyList(),
  val archivedUnreadCount: Int = 0,
  val chatsByTab: Map<ChatFilterTab, List<ChatDto>> = emptyMap(),
  val unreadByTab: Map<ChatFilterTab, Int> = emptyMap(),
  val folderChats: List<ChatDto> = emptyList(),
  val chatsByFolderId: Map<Long, List<ChatDto>> = emptyMap(),
  val unreadByFolderId: Map<Long, Int> = emptyMap(),
)

@Immutable
data class HomeRowLiveMeta(
  val typingByChat: Map<Long, List<TypingUserDto>> = emptyMap(),
  val onlineUsers: Map<Long, OnlineUserStatusDto> = emptyMap(),
  val unreadOverrides: Map<Long, Int> = emptyMap(),
  val readReceipts: Map<Long, Long> = emptyMap(),
  val deliveryReceipts: Map<Long, Long> = emptyMap(),
  val chatBadges: Map<Long, BadgeStatusDto> = emptyMap(),
  val unreadMentionsByChat: Map<Long, UnreadMentionInfoDto> = emptyMap(),
  val unreadReactionsByChat: Map<Long, UnreadReactionInfoDto> = emptyMap(),
  val manualUnreadChats: Set<Long> = emptySet(),
  val drafts: Map<Long, String> = emptyMap(),
  val chatAutoDelete: Map<Long, Int> = emptyMap(),
)

@Immutable
data class HomeUiMeta(
  val selectedTab: ChatFilterTab = ChatFilterTab.ALL,
  val selectedFolderId: Long? = null,
  val showArchived: Boolean = false,
  val isRefreshingChats: Boolean = false,
  val bannerMessage: String? = null,
)

@Immutable
data class OwnedQuotaSlice(
  val ownedCount: Int = 0,
  val maxOwnedCount: Int = 20,
)

@Immutable
data class DrawerHeaderUiState(
  val currentUser: UserDto? = null,
  val meBadges: BadgeStatusDto? = null,
  val ownedCount: Int = 0,
  val maxOwnedCount: Int = 20,
)

@Immutable
data class UserProfilePreviewState(
  val user: UserDto,
  val existingChatId: Long? = null,
  val existingChatHasMessages: Boolean = false,
)

@Immutable
data class InviteModalState(
  val isLoading: Boolean = false,
  val loadingCode: String? = null,
  val preview: PublicChatPreviewResponseDto? = null,
  val fallbackJoinCode: String? = null,
  val errorMessage: String? = null,
  val errorCode: String? = null,
) {
  val isVisible: Boolean
    get() = isLoading || preview != null || fallbackJoinCode != null || errorMessage != null
}

@Immutable
data class ResolveModalState(
  val isResolving: Boolean = false,
  val resolvedEntity: ResolveResponseDto? = null,
  val resolvedJumpPostId: Long? = null,
  val resolveErrorMessage: String? = null,
)

@Immutable
data class ChatHeaderLiveSlice(
  val typingDisplayText: String? = null,
  val peerOnlineStatus: OnlineUserStatusDto? = null,
  val groupOnlineCount: Int? = null,
  val chatBadge: BadgeStatusDto? = null,
  val autoDeleteSeconds: Int? = null,
)

@Immutable
data class ChatBottomBadgesSlice(
  val hasLiveMentionEntry: Boolean = false,
  val liveMention: UnreadMentionInfoDto? = null,
  val hasLiveReactionEntry: Boolean = false,
  val liveReaction: UnreadReactionInfoDto? = null,
)

@Immutable
data class ChatMessagesLiveSlice(
  val chatForId: ChatDto? = null,
  val activeThemeKey: String? = null,
  val bannerMessage: String? = null,
  val currentUser: UserDto? = null,
  val meBadges: BadgeStatusDto? = null,
  val peerMaxReadId: Long? = null,
  val peerMaxDeliveredId: Long? = null,
  val activeChatHasPinnedSnapshot: Boolean = false,
  val activeChatPinnedMessage: PinnedMessageDto? = null,
  val activeChatReactions: Map<Long, List<ReactionDto>> = emptyMap(),
  val activeChatSenderBadges: Map<Long, BadgeStatusDto> = emptyMap(),
  val activeChatViews: Map<Long, Int> = emptyMap(),
  val activeChatPolls: Map<Long, PollDto> = emptyMap(),
)

@Immutable
data class ActiveChatLiveSlice(
  val chatForId: ChatDto? = null,
  val activeThemeKey: String? = null,
  val autoDeleteSeconds: Int? = null,
  val bannerMessage: String? = null,
  val currentUser: UserDto? = null,
  val meBadges: BadgeStatusDto? = null,
  val peerMaxReadId: Long? = null,
  val peerMaxDeliveredId: Long? = null,
  val typingUsers: List<TypingUserDto>? = null,
  val hasLiveMentionEntry: Boolean = false,
  val liveMention: UnreadMentionInfoDto? = null,
  val hasLiveReactionEntry: Boolean = false,
  val liveReaction: UnreadReactionInfoDto? = null,
  val chatBadge: BadgeStatusDto? = null,
  val peerOnlineStatus: OnlineUserStatusDto? = null,
  val groupOnlineCount: Int? = null,
  val activeChatHasPinnedSnapshot: Boolean = false,
  val activeChatPinnedMessage: PinnedMessageDto? = null,
  val activeChatReactions: Map<Long, List<ReactionDto>> = emptyMap(),
  val activeChatSenderBadges: Map<Long, BadgeStatusDto> = emptyMap(),
  val activeChatViews: Map<Long, Int> = emptyMap(),
  val activeChatPolls: Map<Long, PollDto> = emptyMap(),
)

@Immutable
data class MainUiState(
  val currentUser: UserDto? = null,
  val ownedCount: Int = 0,
  val maxOwnedCount: Int = 20,
  val chats: List<ChatDto> = emptyList(),
  val folders: List<ChatFolderDto> = emptyList(),
  val selectedFolderId: Long? = null,
  val showArchived: Boolean = false,
  val drafts: Map<Long, String> = emptyMap(),
  val selectedTab: ChatFilterTab = ChatFilterTab.ALL,
  val isRefreshingChats: Boolean = false,
  val activeAds: List<AdDto> = emptyList(),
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
  val bannerMessage: String? = null,
  val resolvedEntity: ResolveResponseDto? = null,
  val resolvedJumpPostId: Long? = null,
  val userProfilePreview: UserProfilePreviewState? = null,
  val invitePreview: PublicChatPreviewResponseDto? = null,
  val isLoadingInvitePreview: Boolean = false,
  val resolveErrorMessage: String? = null,
  val isResolving: Boolean = false,
  val globalSearchResults: GlobalSearchResponseDto? = null,
  val isGlobalSearching: Boolean = false,
  val cachedContacts: List<UserDto> = emptyList(),
  val cachedDiscoverUsers: List<UserDto> = emptyList(),
  val cachedDiscoverGroups: List<DiscoverChannelDto> = emptyList(),
  val cachedDiscoverChannels: List<DiscoverChannelDto> = emptyList(),
)

class MainViewModel(
  private val repo: CardinalRepository,
  private val syncEngine: CardinalSyncEngine,
) : ViewModel() {
  private val _uiState = MutableStateFlow(MainUiState())
  val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

  private val _inviteModalState = MutableStateFlow(InviteModalState())
  val inviteModalState: StateFlow<InviteModalState> = _inviteModalState.asStateFlow()

  val activeAdsFlow: StateFlow<List<AdDto>> =
    _uiState
      .map { it.activeAds }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val chatsFlow: StateFlow<List<ChatDto>> =
    _uiState
      .map { it.chats }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val userProfilePreviewFlow: StateFlow<UserProfilePreviewState?> =
    _uiState
      .map { it.userProfilePreview }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val chatThemesFlow: StateFlow<Map<Long, String>> =
    _uiState
      .map { it.chatThemes }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

  val chatAutoDeleteFlow: StateFlow<Map<Long, Int>> =
    _uiState
      .map { it.chatAutoDelete }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

  val resolveModalStateFlow: StateFlow<ResolveModalState> =
    _uiState
      .map { st ->
        ResolveModalState(
          isResolving = st.isResolving,
          resolvedEntity = st.resolvedEntity,
          resolvedJumpPostId = st.resolvedJumpPostId,
          resolveErrorMessage = st.resolveErrorMessage,
        )
      }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ResolveModalState())

  val foldersFlow: StateFlow<List<ChatFolderDto>> =
    _uiState
      .map { it.folders }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val currentUserFlow: StateFlow<UserDto?> =
    _uiState
      .map { it.currentUser }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val meBadgesFlow: StateFlow<BadgeStatusDto?> =
    _uiState
      .map { it.meBadges }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val ownedQuotaFlow: StateFlow<OwnedQuotaSlice> =
    _uiState
      .map { OwnedQuotaSlice(it.ownedCount, it.maxOwnedCount) }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OwnedQuotaSlice())

  val globalSearchFlow: StateFlow<GlobalSearchResponseDto?> =
    _uiState
      .map { it.globalSearchResults }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val homeUiMetaFlow: StateFlow<HomeUiMeta> =
    _uiState
      .map { st ->
        HomeUiMeta(
          selectedTab = st.selectedTab,
          selectedFolderId = st.selectedFolderId,
          showArchived = st.showArchived,
          isRefreshingChats = st.isRefreshingChats,
          bannerMessage = st.bannerMessage,
        )
      }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiMeta())

  val homeRowLiveMetaFlow: StateFlow<HomeRowLiveMeta> =
    _uiState
      .map { st ->
        HomeRowLiveMeta(
          typingByChat = st.typingByChat,
          onlineUsers = st.onlineUsers,
          unreadOverrides = st.unreadOverrides,
          readReceipts = st.readReceipts,
          deliveryReceipts = st.deliveryReceipts,
          chatBadges = st.chatBadges,
          unreadMentionsByChat = st.unreadMentionsByChat,
          unreadReactionsByChat = st.unreadReactionsByChat,
          manualUnreadChats = st.manualUnreadChats,
          drafts = st.drafts,
          chatAutoDelete = st.chatAutoDelete,
        )
      }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeRowLiveMeta())

  val hiddenDefaultTabs: StateFlow<Set<String>> =
    repo.prefs.hiddenDefaultTabsFlow
      .map { it - ChatFilterTab.ALL.name }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

  val visibleDefaultTabs: StateFlow<List<ChatFilterTab>> =
    hiddenDefaultTabs
      .map { hidden ->
        val filtered = ChatFilterTab.entries.filter { it == ChatFilterTab.ALL || it.name !in hidden }
        filtered.ifEmpty { listOf(ChatFilterTab.ALL) }
      }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChatFilterTab.entries)

  val orderedHomeTabs: StateFlow<List<HomeTabItem>> =
    combine(visibleDefaultTabs, foldersFlow, repo.prefs.homeTabOrderFlow) { defaults, folders, savedOrder ->
      val available = mutableListOf<HomeTabItem>()
      defaults.forEach { available.add(HomeTabItem.Default(it)) }
      folders.forEach { available.add(HomeTabItem.Folder(it)) }
      if (savedOrder.isEmpty()) {
        available
      } else {
        val byId = available.associateBy { it.stableId }
        val ordered = mutableListOf<HomeTabItem>()
        savedOrder.forEach { id -> byId[id]?.let { ordered.add(it) } }
        available.forEach { item -> if (item.stableId !in savedOrder) ordered.add(item) }
        ordered.ifEmpty { listOf(HomeTabItem.Default(ChatFilterTab.ALL)) }
      }
    }
      .distinctUntilChanged()
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ChatFilterTab.entries.map { HomeTabItem.Default(it) },
      )

  fun reorderHomeTabs(ids: List<String>) {
    viewModelScope.launch {
      repo.prefs.saveHomeTabOrder(ids)
    }
  }

  fun moveHomeTab(stableId: String, direction: Int) {
    val currentIds = orderedHomeTabs.value.map { it.stableId }.toMutableList()
    val idx = currentIds.indexOf(stableId)
    if (idx < 0) return
    val targetIdx = (idx + direction).coerceIn(0, currentIds.lastIndex)
    if (targetIdx == idx) return
    val item = currentIds.removeAt(idx)
    currentIds.add(targetIdx, item)
    reorderHomeTabs(currentIds)
  }

  private fun buildChatLiveSlice(st: MainUiState, chatId: Long): ActiveChatLiveSlice {
    val matchedChat = if (chatId > 0L) st.chats.firstOrNull { it.id == chatId } else null
    val peerId = matchedChat?.peer?.id
    return ActiveChatLiveSlice(
      chatForId = matchedChat,
      activeThemeKey = if (chatId > 0L) st.chatThemes[chatId] else null,
      autoDeleteSeconds = if (chatId > 0L) st.chatAutoDelete[chatId] else null,
      bannerMessage = st.bannerMessage,
      currentUser = st.currentUser,
      meBadges = st.meBadges,
      peerMaxReadId = if (chatId > 0L) st.readReceipts[chatId] else null,
      peerMaxDeliveredId = if (chatId > 0L) st.deliveryReceipts[chatId] else null,
      typingUsers = if (chatId > 0L) st.typingByChat[chatId] else null,
      hasLiveMentionEntry = chatId > 0L && chatId in st.unreadMentionsByChat,
      liveMention = if (chatId > 0L) st.unreadMentionsByChat[chatId] else null,
      hasLiveReactionEntry = chatId > 0L && chatId in st.unreadReactionsByChat,
      liveReaction = if (chatId > 0L) st.unreadReactionsByChat[chatId] else null,
      chatBadge = if (chatId > 0L) st.chatBadges[chatId] else null,
      peerOnlineStatus = if (peerId != null) st.onlineUsers[peerId] else null,
      groupOnlineCount = if (chatId > 0L) st.groupOnlineCounts[chatId] else null,
      activeChatHasPinnedSnapshot = st.activeChatHasPinnedSnapshot,
      activeChatPinnedMessage = st.activeChatPinnedMessage,
      activeChatReactions = st.activeChatReactions,
      activeChatSenderBadges = st.activeChatSenderBadges,
      activeChatViews = st.activeChatViews,
      activeChatPolls = st.activeChatPolls,
    )
  }

  private fun buildChatHeaderLiveSlice(st: MainUiState, chatId: Long): ChatHeaderLiveSlice {
    val matchedChat = if (chatId > 0L) st.chats.firstOrNull { it.id == chatId } else null
    val peerId = matchedChat?.peer?.id
    val typing = if (chatId > 0L) st.typingByChat[chatId] ?: matchedChat?.typingUsers else null
    val typingText =
      typing?.firstOrNull()?.fullName?.takeIf { it.isNotBlank() }?.let {
        "${Formatters.bidiIsolate(it)} در حال نوشتن..."
      }
    return ChatHeaderLiveSlice(
      typingDisplayText = typingText,
      peerOnlineStatus = if (peerId != null) st.onlineUsers[peerId] else null,
      groupOnlineCount = if (chatId > 0L) st.groupOnlineCounts[chatId] else null,
      chatBadge = if (chatId > 0L) st.chatBadges[chatId] else null,
      autoDeleteSeconds = if (chatId > 0L) st.chatAutoDelete[chatId] else null,
    )
  }

  fun currentChatHeaderLiveSlice(chatId: Long): ChatHeaderLiveSlice =
    buildChatHeaderLiveSlice(_uiState.value, chatId)

  fun observeChatHeaderLiveSlice(chatId: Long): Flow<ChatHeaderLiveSlice> =
    _uiState.map { st -> buildChatHeaderLiveSlice(st, chatId) }.distinctUntilChanged()

  private fun buildChatBottomBadgesSlice(st: MainUiState, chatId: Long): ChatBottomBadgesSlice =
    ChatBottomBadgesSlice(
      hasLiveMentionEntry = chatId > 0L && chatId in st.unreadMentionsByChat,
      liveMention = if (chatId > 0L) st.unreadMentionsByChat[chatId] else null,
      hasLiveReactionEntry = chatId > 0L && chatId in st.unreadReactionsByChat,
      liveReaction = if (chatId > 0L) st.unreadReactionsByChat[chatId] else null,
    )

  fun currentChatBottomBadgesSlice(chatId: Long): ChatBottomBadgesSlice =
    buildChatBottomBadgesSlice(_uiState.value, chatId)

  fun observeChatBottomBadgesSlice(chatId: Long): Flow<ChatBottomBadgesSlice> =
    _uiState.map { st -> buildChatBottomBadgesSlice(st, chatId) }.distinctUntilChanged()

  private fun buildChatMessagesLiveSlice(st: MainUiState, chatId: Long): ChatMessagesLiveSlice =
    ChatMessagesLiveSlice(
      chatForId = if (chatId > 0L) st.chats.firstOrNull { it.id == chatId } else null,
      activeThemeKey = if (chatId > 0L) st.chatThemes[chatId] else null,
      bannerMessage = st.bannerMessage,
      currentUser = st.currentUser,
      meBadges = st.meBadges,
      peerMaxReadId = if (chatId > 0L) st.readReceipts[chatId] else null,
      peerMaxDeliveredId = if (chatId > 0L) st.deliveryReceipts[chatId] else null,
      activeChatHasPinnedSnapshot = st.activeChatHasPinnedSnapshot,
      activeChatPinnedMessage = st.activeChatPinnedMessage,
      activeChatReactions = st.activeChatReactions,
      activeChatSenderBadges = st.activeChatSenderBadges,
      activeChatViews = st.activeChatViews,
      activeChatPolls = st.activeChatPolls,
    )

  fun currentChatMessagesLiveSlice(chatId: Long): ChatMessagesLiveSlice =
    buildChatMessagesLiveSlice(_uiState.value, chatId)

  fun observeChatMessagesLiveSlice(chatId: Long): Flow<ChatMessagesLiveSlice> =
    _uiState.map { st -> buildChatMessagesLiveSlice(st, chatId) }.distinctUntilChanged()

  fun currentChatLiveSlice(chatId: Long): ActiveChatLiveSlice =
    buildChatLiveSlice(_uiState.value, chatId)

  fun observeChatLiveSlice(chatId: Long): Flow<ActiveChatLiveSlice> =
    _uiState.map { st -> buildChatLiveSlice(st, chatId) }.distinctUntilChanged()

  private var cacheJob: Job? = null
  private var foldersJob: Job? = null
  private var draftsJob: Job? = null
  private var globalSearchJob: Job? = null
  private var observedUserId: Long? = null
  private var prewarmedUserId: Long? = null
  private var lastPrewarmedIds: List<Long> = emptyList()
  @Volatile private var lastAdsAndSyncMs: Long = 0L

  val themeMode: StateFlow<ThemeMode> =
    repo.themeModeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

  val ultraLiteMode: StateFlow<String> =
    repo.prefs.ultraLiteModeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "auto")

  val wallpaper: StateFlow<String> =
    repo.wallpaperFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "default")

  val messageFontSize: StateFlow<Float> =
    repo.messageFontSizeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 14.5f)

  val recentEmojis: StateFlow<List<String>> =
    repo.prefs.recentEmojisFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val downloadedHeavyAvatars: StateFlow<Set<String>> =
    repo.prefs.downloadedHeavyAvatarsFlow.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptySet(),
    )

  val backgroundSyncEnabled: StateFlow<Boolean> =
    repo.prefs.backgroundSyncEnabledFlow.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      false,
    )

  val imeHeightPx: StateFlow<Int> =
    repo.prefs.imeHeightPxFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  val drawerHeaderState: StateFlow<DrawerHeaderUiState> =
    _uiState
      .map { st ->
        DrawerHeaderUiState(
          currentUser = st.currentUser,
          meBadges = st.meBadges,
          ownedCount = st.ownedCount,
          maxOwnedCount = st.maxOwnedCount,
        )
      }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DrawerHeaderUiState())

  val homeChatsSnapshot: StateFlow<HomeChatsSnapshot> =
    _uiState
      .map { st ->
        Triple(st.chats, st.unreadOverrides to st.manualUnreadChats, st.folders to st.selectedFolderId)
      }
      .distinctUntilChanged()
      .map { (rawChats, unreadPair, folderPair) ->
        val (unreadOverrides, manualUnread) = unreadPair
        val (folders, selectedFolderId) = folderPair
        val sortedAll =
          rawChats
            .distinctBy { it.id }
            .sortedWith(
              compareByDescending<ChatDto> { it.isPinned }
                .thenByDescending {
                  if (it.isPinned) Formatters.parseIsoMillis(it.pinnedAt) ?: 0L else 0L
                }
                .thenByDescending {
                  Formatters.parseIsoMillis(it.lastMessageAt ?: it.createdAt) ?: 0L
                }
            )
        val archived = sortedAll.filter { it.isArchived }
        val nonArchived = sortedAll.filter { !it.isArchived }
        fun isUnread(c: ChatDto): Boolean =
          (unreadOverrides[c.id] ?: c.unreadCount) > 0 ||
            c.isMarkedUnread ||
            c.id in manualUnread
        val privateList = nonArchived.filter { it.type == "private" || it.type == "saved" }
        val groupList = nonArchived.filter { it.type == "group" }
        val channelList = nonArchived.filter { it.type == "channel" }
        val unreadList = nonArchived.filter(::isUnread)
        val activeFolder = selectedFolderId?.let { fid -> folders.firstOrNull { it.id == fid } }
        val folderList =
          if (activeFolder == null) emptyList()
          else {
            val ids = activeFolder.chatIds.toSet()
            nonArchived.filter { it.id in ids }
          }
        val byFolderId = LinkedHashMap<Long, List<ChatDto>>(folders.size)
        val unreadByFolder = LinkedHashMap<Long, Int>(folders.size)
        folders.forEach { fld ->
          val ids = fld.chatIds.toHashSet()
          val list = nonArchived.filter { it.id in ids }
          byFolderId[fld.id] = list
          unreadByFolder[fld.id] = list.count(::isUnread)
        }
        HomeChatsSnapshot(
          archivedChats = archived,
          archivedUnreadCount = archived.count(::isUnread),
          chatsByTab = mapOf(
            ChatFilterTab.ALL to nonArchived,
            ChatFilterTab.PRIVATE to privateList,
            ChatFilterTab.GROUP to groupList,
            ChatFilterTab.CHANNEL to channelList,
            ChatFilterTab.UNREAD to unreadList,
          ),
          unreadByTab = mapOf(
            ChatFilterTab.ALL to 0,
            ChatFilterTab.PRIVATE to privateList.count(::isUnread),
            ChatFilterTab.GROUP to groupList.count(::isUnread),
            ChatFilterTab.CHANNEL to channelList.count(::isUnread),
            ChatFilterTab.UNREAD to unreadList.size,
          ),
          folderChats = folderList,
          chatsByFolderId = byFolderId,
          unreadByFolderId = unreadByFolder,
        )
      }
      .flowOn(Dispatchers.Default)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeChatsSnapshot())

  init {
    viewModelScope.launch {
      syncEngine.liveState.collect { live ->
        var userToPersist: UserDto? = null
        _uiState.update { state ->
          val cur = state.currentUser
          val senderMe = cur?.id?.let { live.activeChatSenderBadges[it] }
          val liveMe = live.meBadges
          val prevMe = state.meBadges
          val mergedBadge = liveMe ?: senderMe ?: prevMe
          val updatedUser =
            if (mergedBadge != null && cur != null) {
              val nextBlue = mergedBadge.isVerifiedBlue ?: cur.isVerifiedBlue
              val nextYellow = mergedBadge.isPremiumYellow ?: cur.isPremiumYellow
              val nextExpiry =
                if (liveMe != null) liveMe.yellowBadgeExpiresAt
                else (senderMe?.yellowBadgeExpiresAt ?: cur.yellowBadgeExpiresAt)
              val nextRed = mergedBadge.isPremiumRed ?: cur.isPremiumRed
              val nextRedExpiry =
                if (liveMe != null) liveMe.redBadgeExpiresAt
                else (senderMe?.redBadgeExpiresAt ?: cur.redBadgeExpiresAt)
              val nextRedRemaining =
                if (liveMe != null) (liveMe.redBadgeRemainingSeconds ?: cur.redBadgeRemainingSeconds)
                else (senderMe?.redBadgeRemainingSeconds ?: cur.redBadgeRemainingSeconds)
              val nextCanAccessAnime =
                mergedBadge.canAccessAnimeHome ?: cur.canAccessAnimeHome
              val nextEmoji =
                if (liveMe != null) liveMe.statusEmoji
                else (senderMe?.statusEmoji ?: cur.statusEmoji)
              if (
                cur.isVerifiedBlue != nextBlue ||
                  cur.isPremiumYellow != nextYellow ||
                  cur.yellowBadgeExpiresAt != nextExpiry ||
                  cur.isPremiumRed != nextRed ||
                  cur.redBadgeExpiresAt != nextRedExpiry ||
                  cur.redBadgeRemainingSeconds != nextRedRemaining ||
                  cur.canAccessAnimeHome != nextCanAccessAnime ||
                  cur.statusEmoji != nextEmoji
              ) {
                cur.copy(
                  isVerifiedBlue = nextBlue,
                  isPremiumYellow = nextYellow,
                  yellowBadgeExpiresAt = nextExpiry,
                  isPremiumRed = nextRed,
                  redBadgeExpiresAt = nextRedExpiry,
                  redBadgeRemainingSeconds = nextRedRemaining,
                  canAccessAnimeHome = nextCanAccessAnime,
                  statusEmoji = nextEmoji,
                ).also { userToPersist = it }
              } else {
                cur
              }
            } else {
              cur
            }
          val nextState =
            state.copy(
              currentUser = updatedUser,
              meBadges = mergedBadge ?: state.meBadges,
              typingByChat = live.typingByChat,
              onlineUsers = live.onlineUsers,
              groupOnlineCounts = live.groupOnlineCounts,
              activeChatReactions = live.activeChatReactions,
              activeChatViews = live.activeChatViews,
              activeChatPolls = live.activeChatPolls,
              activeChatPinnedMessage = live.activeChatPinnedMessage,
              activeChatHasPinnedSnapshot = live.activeChatHasPinnedSnapshot,
              activeChatSenderBadges = live.activeChatSenderBadges,
              chatBadges = live.chatBadges,
              chatAutoDelete = live.chatAutoDelete,
              chatThemes = live.chatThemes,
              manualUnreadChats = live.manualUnreadChats,
              readReceipts = live.readReceipts,
              deliveryReceipts = live.deliveryReceipts,
              unreadOverrides = live.unreadOverrides,
              unreadMentionsByChat = live.unreadMentionsByChat,
              unreadReactionsByChat = live.unreadReactionsByChat,
              activeAds = live.activeAds,
            )
          if (nextState == state) state else nextState
        }
        userToPersist?.let { repo.prefs.updateUser(it) }
      }
    }

    viewModelScope.launch {
      repo.currentUserFlow.collect { user ->
        _uiState.update { state ->
          val merged = user?.let { mergeMeBadges(it) }
          val liveMe = syncEngine.liveState.value.meBadges
          state.copy(
            currentUser = merged,
            meBadges =
              when {
                liveMe != null -> liveMe
                merged != null ->
                  BadgeStatusDto(
                    isVerifiedBlue = merged.isVerifiedBlue,
                    isPremiumYellow = merged.isPremiumYellow,
                    yellowBadgeExpiresAt = merged.yellowBadgeExpiresAt,
                    isPremiumRed = merged.isPremiumRed,
                    redBadgeExpiresAt = merged.redBadgeExpiresAt,
                    redBadgeRemainingSeconds = merged.redBadgeRemainingSeconds,
                    canAccessAnimeHome = merged.canAccessAnimeHome,
                    statusEmoji = merged.statusEmoji,
                  )
                else -> null
              },
          )
        }
        if (user != null) {
          if (observedUserId != user.id) {
            observedUserId = user.id
            observeUserChats(user.id)
          }
        } else {
          observedUserId = null
          prewarmedUserId = null
          lastPrewarmedIds = emptyList()
          syncEngine.resetSessionState()
          cacheJob?.cancel()
          foldersJob?.cancel()
          draftsJob?.cancel()
          globalSearchJob?.cancel()
          _uiState.update { MainUiState() }
        }
      }
    }
  }

  private fun mergeMeBadges(user: UserDto, @Suppress("UNUSED_PARAMETER") stateMeBadges: BadgeStatusDto? = null): UserDto {
    val live = syncEngine.liveState.value
    val liveMe = live.meBadges
    val senderMe = live.activeChatSenderBadges[user.id]
    val authoritative = liveMe ?: senderMe ?: return user
    return user.copy(
      isVerifiedBlue = authoritative.isVerifiedBlue ?: user.isVerifiedBlue,
      isPremiumYellow = authoritative.isPremiumYellow ?: user.isPremiumYellow,
      yellowBadgeExpiresAt =
        if (liveMe != null) liveMe.yellowBadgeExpiresAt
        else (senderMe?.yellowBadgeExpiresAt ?: user.yellowBadgeExpiresAt),
      isPremiumRed = authoritative.isPremiumRed ?: user.isPremiumRed,
      redBadgeExpiresAt =
        if (liveMe != null) liveMe.redBadgeExpiresAt
        else (senderMe?.redBadgeExpiresAt ?: user.redBadgeExpiresAt),
      redBadgeRemainingSeconds =
        if (liveMe != null) (liveMe.redBadgeRemainingSeconds ?: user.redBadgeRemainingSeconds)
        else (senderMe?.redBadgeRemainingSeconds ?: user.redBadgeRemainingSeconds),
      canAccessAnimeHome = authoritative.canAccessAnimeHome ?: user.canAccessAnimeHome,
      statusEmoji =
        if (liveMe != null) liveMe.statusEmoji
        else (senderMe?.statusEmoji ?: user.statusEmoji),
    )
  }

  fun reportMeBadge(badge: BadgeStatusDto) {
    syncEngine.updateMeBadgesIfPresent(badge)
  }

  private fun observeUserChats(userId: Long) {
    cacheJob?.cancel()
    cacheJob =
      viewModelScope.launch {
        repo.observeCachedChats(userId).distinctUntilChanged().collect { cachedChats ->
          val deduped = cachedChats.distinctBy { c -> c.id }
          _uiState.update { if (it.chats == deduped) it else it.copy(chats = deduped) }
          if (deduped.isNotEmpty()) {
            val topIds = deduped.take(24).map { it.id }
            if (prewarmedUserId != userId || topIds != lastPrewarmedIds) {
              prewarmedUserId = userId
              lastPrewarmedIds = topIds
              viewModelScope.launch {
                val delayMs =
                  when {
                    com.example.CardinalApplication.effectiveUltraLowEnd -> 1_200L
                    com.example.CardinalApplication.effectiveLowRam -> 600L
                    else -> 0L
                  }
                if (delayMs > 0L) kotlinx.coroutines.delay(delayMs)
                repo.prewarmTopChats(userId, topIds)
              }
            }
          }
        }
      }
    foldersJob?.cancel()
    foldersJob =
      viewModelScope.launch {
        repo.observeCachedFolders(userId).distinctUntilChanged().collect { cachedFolders ->
          _uiState.update { if (it.folders == cachedFolders) it else it.copy(folders = cachedFolders) }
        }
      }
    draftsJob?.cancel()
    draftsJob =
      viewModelScope.launch {
        repo.observeDrafts(userId).distinctUntilChanged().collect { draftMap ->
          _uiState.update { if (it.drafts == draftMap) it else it.copy(drafts = draftMap) }
        }
      }
    refreshInitialData()
  }

  fun refreshMeSilently() {
    viewModelScope.launch {
      val meRes = repo.refreshMe()
      if (meRes is ApiResult.Success) {
        val fetched = meRes.data.user
        syncEngine.updateMeBadgesIfPresent(
          BadgeStatusDto(
            isVerifiedBlue = fetched.isVerifiedBlue,
            isPremiumYellow = fetched.isPremiumYellow,
            yellowBadgeExpiresAt = fetched.yellowBadgeExpiresAt,
            isPremiumRed = fetched.isPremiumRed,
            redBadgeExpiresAt = fetched.redBadgeExpiresAt,
            redBadgeRemainingSeconds = fetched.redBadgeRemainingSeconds,
            canAccessAnimeHome = fetched.canAccessAnimeHome,
          )
        )
        _uiState.update {
          it.copy(
            currentUser = mergeMeBadges(fetched, it.meBadges),
            ownedCount = meRes.data.ownedGroupsChannelsCount,
            maxOwnedCount = meRes.data.maxOwnedGroupsChannels,
          )
        }
      }
    }
  }

  fun refreshInitialData() {
    viewModelScope.launch {
      _uiState.update { it.copy(isRefreshingChats = true) }
      val meRes = repo.refreshMe()
      if (meRes is ApiResult.Success) {
        val fetched = meRes.data.user
        syncEngine.updateMeBadgesIfPresent(
          BadgeStatusDto(
            isVerifiedBlue = fetched.isVerifiedBlue,
            isPremiumYellow = fetched.isPremiumYellow,
            yellowBadgeExpiresAt = fetched.yellowBadgeExpiresAt,
            isPremiumRed = fetched.isPremiumRed,
            redBadgeExpiresAt = fetched.redBadgeExpiresAt,
            redBadgeRemainingSeconds = fetched.redBadgeRemainingSeconds,
            canAccessAnimeHome = fetched.canAccessAnimeHome,
          )
        )
        _uiState.update {
          it.copy(
            currentUser = mergeMeBadges(fetched, it.meBadges),
            ownedCount = meRes.data.ownedGroupsChannelsCount,
            maxOwnedCount = meRes.data.maxOwnedGroupsChannels,
          )
        }
      }
      repo.refreshChats()
      repo.refreshFolders()
      val adsRes = repo.getActiveAds()
      if (adsRes is ApiResult.Success) {
        syncEngine.replaceActiveAds(adsRes.data.ads)
        _uiState.update { st ->
          if (st.activeAds == adsRes.data.ads) st else st.copy(activeAds = adsRes.data.ads)
        }
      }
      _uiState.update { it.copy(isRefreshingChats = false) }
    }
  }

  fun refreshActiveAdsAndSync(force: Boolean = false) {
    val now = android.os.SystemClock.elapsedRealtime()
    if (!force && now - lastAdsAndSyncMs < 30_000L) return
    lastAdsAndSyncMs = now
    viewModelScope.launch {
      val adsRes = repo.getActiveAds()
      if (adsRes is ApiResult.Success) {
        syncEngine.replaceActiveAds(adsRes.data.ads)
        _uiState.update { st ->
          if (st.activeAds == adsRes.data.ads) st else st.copy(activeAds = adsRes.data.ads)
        }
      }
      syncEngine.performSyncTick()
    }
  }

  fun updateContactsCache(contacts: List<UserDto>) {
    _uiState.update { st -> if (st.cachedContacts == contacts) st else st.copy(cachedContacts = contacts) }
  }

  fun updateDiscoverCache(
    users: List<UserDto>,
    groups: List<DiscoverChannelDto>,
    channels: List<DiscoverChannelDto>,
  ) {
    _uiState.update { st ->
      if (st.cachedDiscoverUsers == users &&
        st.cachedDiscoverGroups == groups &&
        st.cachedDiscoverChannels == channels
      ) {
        st
      } else {
        st.copy(
          cachedDiscoverUsers = users,
          cachedDiscoverGroups = groups,
          cachedDiscoverChannels = channels,
        )
      }
    }
  }

  fun setForeground(foreground: Boolean) {
    syncEngine.setForeground(foreground)
  }

  fun setActiveChatId(chatId: Long?) {
    syncEngine.setActiveChatId(chatId)
  }

  fun clearActiveChatIdIfMatches(chatId: Long) {
    syncEngine.clearActiveChatIdIfMatches(chatId)
  }

  fun markChatReadDeferred(
    chatId: Long,
    maxVisibleMessageId: Long,
    reachedBottomOfChat: Boolean = true,
  ) {
    if (chatId <= 0L || maxVisibleMessageId <= 0L) return
    viewModelScope.launch {
      delay(120L)
      val res = repo.markRead(chatId, maxVisibleMessageId)
      if (res is ApiResult.Success) {
        val effectiveUnread = if (reachedBottomOfChat) 0 else res.data.unreadCount
        val effectiveReadId = res.data.lastReadMessageId ?: maxVisibleMessageId
        _uiState.update { st ->
          val updatedChats =
            st.chats.map { c ->
              if (c.id == chatId) {
                c.copy(
                  unreadCount = effectiveUnread,
                  lastReadMessageId = maxOf(c.lastReadMessageId ?: 0L, effectiveReadId),
                )
              } else c
            }
          st.copy(chats = updatedChats)
        }
      }
    }
  }

  fun selectTab(tab: ChatFilterTab) {
    _uiState.update { it.copy(selectedTab = tab, selectedFolderId = null, showArchived = false) }
  }

  fun setDefaultTabVisible(tab: ChatFilterTab, visible: Boolean) {
    if (tab == ChatFilterTab.ALL) return
    viewModelScope.launch {
      repo.prefs.setDefaultTabVisible(tab.name, visible)
    }
    if (!visible && _uiState.value.selectedTab == tab) {
      _uiState.update { it.copy(selectedTab = ChatFilterTab.ALL) }
    }
  }

  fun selectFolder(folderId: Long?) {
    _uiState.update { it.copy(selectedFolderId = folderId, showArchived = false) }
  }

  fun setShowArchived(show: Boolean) {
    _uiState.update { it.copy(showArchived = show) }
  }

  fun clearBanner() {
    _uiState.update { it.copy(bannerMessage = null) }
  }

  fun showBanner(msg: String) {
    _uiState.update { it.copy(bannerMessage = msg) }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { repo.prefs.setThemeMode(mode) }
  }

  fun setWallpaper(wallpaperKey: String) {
    viewModelScope.launch { repo.prefs.setWallpaper(wallpaperKey) }
  }

  fun setMessageFontSize(sizeSp: Float) {
    viewModelScope.launch { repo.prefs.setMessageFontSize(sizeSp) }
  }

  fun updateEmojiStatus(emoji: String?, durationMinutes: Int? = null, onDone: ((Boolean) -> Unit)? = null) {
    val curUser = _uiState.value.currentUser
    if (!emoji.isNullOrBlank() && curUser != null && !curUser.hasVipOrOfficialBadge()) {
      showBanner("وضعیت ایموجی ویژه دارندگان تیک طلایی (VIP) یا تیک آبی رسمی است.")
      onDone?.invoke(false)
      return
    }
    viewModelScope.launch {
      when (val res = repo.updateEmojiStatus(emoji, durationMinutes)) {
        is ApiResult.Success -> {
          _uiState.update { st ->
            st.copy(
              currentUser = st.currentUser?.copy(statusEmoji = res.data.statusEmoji),
              meBadges = st.meBadges?.copy(statusEmoji = res.data.statusEmoji),
            )
          }
          showBanner(if (emoji.isNullOrBlank()) "وضعیت ایموجی پاک شد." else "وضعیت ایموجی بروزرسانی شد.")
          onDone?.invoke(true)
        }
        is ApiResult.Error -> {
          showBanner(res.message)
          onDone?.invoke(false)
        }
      }
    }
  }

  fun saveFolder(request: SaveFolderRequest) {
    viewModelScope.launch {
      when (val res = repo.saveFolder(request)) {
        is ApiResult.Success -> {
          repo.refreshFolders()
          showBanner("پوشه «${res.data.folder.title}» ذخیره شد.")
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun deleteFolder(folderId: Long) {
    viewModelScope.launch {
      when (val res = repo.deleteFolder(folderId)) {
        is ApiResult.Success -> {
          if (_uiState.value.selectedFolderId == folderId) {
            _uiState.update { it.copy(selectedFolderId = null) }
          }
          repo.refreshFolders()
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun toggleArchiveChat(chat: ChatDto) {
    viewModelScope.launch {
      when (val res = repo.archiveChat(chat.id, !chat.isArchived)) {
        is ApiResult.Success -> {
          repo.refreshChats()
          showBanner(if (res.data.isArchived) "گفت‌وگو بایگانی شد." else "گفت‌وگو از بایگانی خارج شد.")
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun toggleMarkUnread(chat: ChatDto) {
    val currentlyUnread = chat.isMarkedUnread || chat.id in _uiState.value.manualUnreadChats
    viewModelScope.launch {
      when (val res = repo.markChatUnread(chat.id, !currentlyUnread)) {
        is ApiResult.Success -> repo.refreshChats()
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun trackAdView(adId: Long) {
    viewModelScope.launch { repo.trackAdViewOnce(adId) }
  }

  fun trackAdClick(adId: Long) {
    viewModelScope.launch { repo.trackAdClick(adId) }
  }

  fun resolveUsername(username: String, postId: Long? = null, onDirectPostOpen: ((Long, Long, Boolean) -> Unit)? = null) {
    val clean = username.trim().removePrefix("@")
    val validSyntax = Regex("""^[A-Za-z][A-Za-z0-9_]{1,31}$""").matches(clean)
    if (!validSyntax) {
      _uiState.update {
        it.copy(
          isResolving = false,
          resolveErrorMessage =
            "آیدی «@${clean.ifBlank { username.trim() }}» نامعتبر است. آیدی باید با حرف انگلیسی شروع شود و حداقل ۲ کاراکتر (حروف انگلیسی، عدد یا _) داشته باشد.",
        )
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isResolving = true, resolveErrorMessage = null) }
      when (val res = repo.resolveUsername(clean)) {
        is ApiResult.Success -> {
          val data = res.data
          val targetChatId = data.chat?.id ?: data.chatPreview?.id ?: data.existingChatId
          if (postId != null && postId > 0L && targetChatId != null && data.entityType != "user" && onDirectPostOpen != null) {
            _uiState.update { it.copy(isResolving = false) }
            onDirectPostOpen(targetChatId, postId, !data.isMember)
          } else {
            _uiState.update {
              it.copy(
                isResolving = false,
                resolvedEntity = data,
                resolvedJumpPostId = postId,
              )
            }
          }
        }
        is ApiResult.Error ->
          _uiState.update {
            it.copy(
              isResolving = false,
              resolveErrorMessage =
                res.message.ifBlank { "این آیدی (@$clean) نامعتبر است یا وجود ندارد." },
            )
          }
      }
    }
  }

  fun dismissResolvedEntity() {
    _uiState.update { it.copy(resolvedEntity = null, resolvedJumpPostId = null) }
  }

  fun dismissResolveError() {
    _uiState.update { it.copy(resolveErrorMessage = null) }
  }

  fun openUserProfilePreview(userId: Long) {
    if (userId <= 0L) return
    val meId = _uiState.value.currentUser?.id
    if (meId != null && userId == meId) {
      return
    }
    viewModelScope.launch {
      when (val res = repo.getUser(userId)) {
        is ApiResult.Success -> {
          _uiState.update {
            it.copy(
              userProfilePreview = UserProfilePreviewState(
                user = res.data.user,
                existingChatId = res.data.existingChatId,
                existingChatHasMessages = res.data.existingChatHasMessages,
              )
            )
          }
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun dismissUserProfilePreview() {
    _uiState.update { it.copy(userProfilePreview = null) }
  }

  fun openInvitePreview(
    code: String,
    aroundId: Long? = null,
    onAlreadyMember: ((Long) -> Unit)? = null,
  ) {
    val cleanCode = AdTargetParser.extractInviteCode(code)
    if (cleanCode.isEmpty()) return
    viewModelScope.launch {
      _inviteModalState.value = InviteModalState(isLoading = true, loadingCode = cleanCode)
      _uiState.update { it.copy(isLoadingInvitePreview = true, invitePreview = null) }
      when (val res = repo.previewByInvite(cleanCode, aroundId?.takeIf { it > 0L })) {
        is ApiResult.Success -> {
          val data = res.data.copy(inviteCode = res.data.inviteCode ?: cleanCode)
          if (data.isMember && data.chat != null && onAlreadyMember != null) {
            _inviteModalState.value = InviteModalState()
            _uiState.update { it.copy(isLoadingInvitePreview = false, invitePreview = null) }
            viewModelScope.launch {
              repo.upsertChat(data.chat)
              repo.refreshChats()
            }
            onAlreadyMember(data.chat.id)
          } else {
            _inviteModalState.value = InviteModalState(preview = data)
            _uiState.update {
              it.copy(
                isLoadingInvitePreview = false,
                invitePreview = data,
              )
            }
          }
        }
        is ApiResult.Error -> {
          _uiState.update { it.copy(isLoadingInvitePreview = false, invitePreview = null) }
          val isBanned =
            res.httpCode == 403 ||
              res.errorCode.equals("BANNED_FROM_CHAT", ignoreCase = true)
          if (isBanned) {
            _inviteModalState.value =
              InviteModalState(
                errorMessage =
                  "شما از این کانال یا گروه اخراج یا مسدود شده‌اید و امکان استفاده از لینک دعوت را ندارید.",
                errorCode = null,
              )
          } else if (res.isRouteMissing) {
            _inviteModalState.value = InviteModalState(fallbackJoinCode = cleanCode)
          } else {
            _inviteModalState.value =
              InviteModalState(
                errorMessage = res.message.ifBlank { "لینک دعوت نامعتبر است یا منقضی شده." },
                errorCode = cleanCode,
              )
          }
        }
      }
    }
  }

  fun dismissInvitePreview() {
    dismissInviteModal()
  }

  fun dismissInviteModal() {
    _inviteModalState.value = InviteModalState()
    _uiState.update { it.copy(isLoadingInvitePreview = false, invitePreview = null) }
  }

  fun confirmFallbackJoin(code: String, onJoined: (Long) -> Unit) {
    joinFromInvitePreview(code, onJoined)
  }

  fun joinFromInvitePreview(code: String, onJoined: (Long) -> Unit) {
    val cleanCode = AdTargetParser.extractInviteCode(code)
    if (cleanCode.isEmpty()) return
    viewModelScope.launch {
      _inviteModalState.value = InviteModalState(isLoading = true, loadingCode = cleanCode)
      when (val res = repo.joinByInvite(cleanCode)) {
        is ApiResult.Success -> {
          repo.upsertChat(res.data.chat)
          dismissInviteModal()
          repo.refreshChats()
          onJoined(res.data.chat.id)
        }
        is ApiResult.Error -> {
          val isBanned =
            res.httpCode == 403 ||
              res.errorCode.equals("BANNED_FROM_CHAT", ignoreCase = true)
          _inviteModalState.value =
            InviteModalState(
              errorMessage =
                if (isBanned) {
                  "شما از این کانال یا گروه اخراج یا مسدود شده‌اید و امکان استفاده از لینک دعوت را ندارید."
                } else {
                  res.message.ifBlank { "امکان عضویت با این لینک دعوت وجود ندارد." }
                },
              errorCode = if (isBanned) null else cleanCode,
            )
        }
      }
    }
  }

  fun markHeavyAvatarDownloaded(url: String) {
    viewModelScope.launch { repo.prefs.markHeavyAvatarDownloaded(url) }
  }

  fun clearHeavyAvatarsRecord() {
    viewModelScope.launch { repo.prefs.clearDownloadedHeavyAvatars() }
  }

  fun setBackgroundSyncEnabled(enabled: Boolean) {
    viewModelScope.launch { repo.prefs.setBackgroundSyncEnabled(enabled) }
  }

  val downloadPreferencesFlow: StateFlow<DownloadPreferences> =
    repo.prefs.downloadPreferencesFlow.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      DownloadPreferences(),
    )

  fun setAutoDownloadImagesWifi(enabled: Boolean) {
    viewModelScope.launch { repo.prefs.setAutoDownloadImagesWifi(enabled) }
  }

  fun setAutoDownloadVoiceWifi(enabled: Boolean) {
    viewModelScope.launch { repo.prefs.setAutoDownloadVoiceWifi(enabled) }
  }

  fun setAutoDownloadMobileData(enabled: Boolean) {
    viewModelScope.launch { repo.prefs.setAutoDownloadMobileData(enabled) }
  }

  fun setAutoDownloadMaxMb(maxMb: Int) {
    viewModelScope.launch { repo.prefs.setAutoDownloadMaxMb(maxMb) }
  }

  fun setDownloadRetentionDays(days: Int) {
    viewModelScope.launch { repo.prefs.setDownloadRetentionDays(days) }
  }

  fun setAutoPlayGifs(enabled: Boolean) {
    viewModelScope.launch { repo.prefs.setAutoPlayGifs(enabled) }
  }

  fun setUltraLiteMode(mode: String) {
    val normalized = if (mode == "on" || mode == "off") mode else "auto"
    val app = repo.appContext as? com.example.CardinalApplication
    if (app != null) {
      app.applyUltraLiteModePref(normalized)
    } else {
      com.example.CardinalApplication.ultraLiteModePref = normalized
    }
    viewModelScope.launch { repo.prefs.setUltraLiteMode(normalized) }
  }

  fun saveImeHeightPx(heightPx: Int) {
    viewModelScope.launch { repo.prefs.saveImeHeightPx(heightPx) }
  }

  fun searchGlobal(query: String) {
    globalSearchJob?.cancel()
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
      _uiState.update { it.copy(globalSearchResults = null, isGlobalSearching = false) }
      return
    }
    globalSearchJob =
      viewModelScope.launch {
        kotlinx.coroutines.delay(220L)
        _uiState.update { it.copy(isGlobalSearching = true) }
        when (val res = repo.searchGlobal(trimmed)) {
          is ApiResult.Success ->
            _uiState.update {
              it.copy(globalSearchResults = res.data, isGlobalSearching = false)
            }
          is ApiResult.Error ->
            _uiState.update { it.copy(isGlobalSearching = false) }
        }
      }
  }

  fun clearGlobalSearch() {
    globalSearchJob?.cancel()
    _uiState.update { it.copy(globalSearchResults = null, isGlobalSearching = false) }
  }

  fun joinByInvite(code: String, onJoined: (Long) -> Unit) {
    viewModelScope.launch {
      when (val res = repo.joinByInvite(code)) {
        is ApiResult.Success -> {
          repo.refreshChats()
          onJoined(res.data.chat.id)
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun startPrivateChat(
    peerUserId: Long? = null,
    phone: String? = null,
    username: String? = null,
    onOpened: (Long) -> Unit,
  ) {
    viewModelScope.launch {
      when (
        val res =
          repo.startPrivateChat(
            StartPrivateChatRequest(peerUserId = peerUserId, phone = phone, username = username)
          )
      ) {
        is ApiResult.Success -> {
          dismissResolvedEntity()
          repo.refreshChats()
          onOpened(res.data.chat.id)
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun openSavedMessages(onOpened: (Long) -> Unit) {
    val existing = _uiState.value.chats.firstOrNull { it.type == "saved" }
    if (existing != null) {
      onOpened(existing.id)
      return
    }
    val uid = _uiState.value.currentUser?.id ?: return
    startPrivateChat(peerUserId = uid, onOpened = onOpened)
  }

  fun joinPublicChat(chatId: Long, onJoined: (Long) -> Unit) {
    viewModelScope.launch {
      when (val res = repo.joinChat(chatId)) {
        is ApiResult.Success -> {
          dismissResolvedEntity()
          repo.refreshChats()
          onJoined(res.data.chat.id)
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun createGroup(
    title: String,
    description: String?,
    avatarUrl: String?,
    isPublic: Boolean,
    memberIds: List<Long>,
    onCreated: (Long) -> Unit,
    username: String? = null,
    allowGlassMessages: Boolean = true,
    avatarSizeBytes: Long? = null,
  ) {
    viewModelScope.launch {
      when (
        val res =
          repo.createGroup(
            CreateGroupRequest(
              title = title.trim(),
              description = description?.trim()?.ifBlank { null },
              avatarUrl = avatarUrl?.trim()?.ifBlank { null },
              avatarSizeBytes = avatarSizeBytes,
              isPublic = isPublic,
              username = if (isPublic) username?.trim()?.removePrefix("@")?.ifBlank { null } else null,
              allowGlassMessages = allowGlassMessages,
              memberIds = memberIds.ifEmpty { null },
            )
          )
      ) {
        is ApiResult.Success -> {
          repo.refreshChats()
          onCreated(res.data.chat.id)
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun createChannel(
    title: String,
    description: String?,
    avatarUrl: String?,
    username: String?,
    isPublic: Boolean,
    onCreated: (Long) -> Unit,
    avatarSizeBytes: Long? = null,
  ) {
    viewModelScope.launch {
      when (
        val res =
          repo.createChannel(
            CreateChannelRequest(
              title = title.trim(),
              description = description?.trim()?.ifBlank { null },
              avatarUrl = avatarUrl?.trim()?.ifBlank { null },
              avatarSizeBytes = avatarSizeBytes,
              username = username?.trim()?.removePrefix("@")?.ifBlank { null },
              isPublic = isPublic,
            )
          )
      ) {
        is ApiResult.Success -> {
          repo.refreshChats()
          onCreated(res.data.chat.id)
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun toggleMute(chatId: Long) {
    viewModelScope.launch {
      when (repo.toggleMute(chatId)) {
        is ApiResult.Success -> repo.refreshChats()
        is ApiResult.Error -> showBanner("تغییر وضعیت اعلان ناموفق بود.")
      }
    }
  }

  fun togglePinChat(chat: ChatDto) {
    viewModelScope.launch {
      when (val res = repo.togglePinChat(chat.id, !chat.isPinned)) {
        is ApiResult.Success -> repo.refreshChats()
        is ApiResult.Error -> {
          val msg =
            if (res.errorCode == "PIN_LIMIT_REACHED") {
              res.message.ifBlank { "حداکثر ۵ گفت‌وگو را می‌توانید سنجاق کنید." }
            } else {
              res.message.ifBlank { "تغییر وضعیت سنجاق گفت‌وگو ناموفق بود." }
            }
          showBanner(msg)
        }
      }
    }
  }

  fun clearChatHistory(chatId: Long, forBoth: Boolean = false) {
    viewModelScope.launch {
      when (val res = repo.clearHistory(chatId, forBoth)) {
        is ApiResult.Success -> {
          repo.refreshChats()
          showBanner("تاریخچه پیام‌ها پاک شد.")
        }
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun refreshChatsSilently() {
    viewModelScope.launch { repo.refreshChats() }
  }

  fun recordRecentEmoji(emoji: String) {
    viewModelScope.launch { repo.prefs.recordRecentEmoji(emoji) }
  }

  fun markMentionRead(chatId: Long, messageId: Long) {
    if (messageId <= 0L) return
    val currentLive = _uiState.value.unreadMentionsByChat[chatId]
    val chatFallback = _uiState.value.chats.firstOrNull { it.id == chatId }
    val currentIds =
      (currentLive?.messageIds ?: chatFallback?.unreadMentionMessageIds.orEmpty())
        .filter { it != messageId }
    val nextCount = currentIds.size
    syncEngine.applyMentionReadUpdate(chatId, nextCount, currentIds)
    _uiState.update { st ->
      val updatedChats =
        st.chats.map { c ->
          if (c.id == chatId) {
            c.copy(unreadMentionsCount = nextCount, unreadMentionMessageIds = currentIds)
          } else c
        }
      val nextMap = st.unreadMentionsByChat.toMutableMap()
      nextMap[chatId] = UnreadMentionInfoDto(count = nextCount, messageIds = currentIds)
      st.copy(chats = updatedChats, unreadMentionsByChat = nextMap)
    }
    viewModelScope.launch {
      repo.patchLocalChatMentions(chatId, currentIds)
      val res = repo.markMentionRead(chatId, messageId)
      if (res is ApiResult.Success) {
        syncEngine.applyMentionReadUpdate(
          chatId,
          res.data.unreadMentionsCount,
          res.data.unreadMentionMessageIds,
        )
        repo.patchLocalChatMentions(chatId, res.data.unreadMentionMessageIds)
      }
    }
  }

  fun markReactionRead(
    chatId: Long,
    messageId: Long? = null,
    messageIds: List<Long>? = null,
  ) {
    val removed = buildSet {
      if (messageId != null && messageId > 0L) add(messageId)
      messageIds?.forEach { if (it > 0L) add(it) }
    }
    if (removed.isEmpty()) return
    val currentLive = _uiState.value.unreadReactionsByChat[chatId]
    val chatFallback = _uiState.value.chats.firstOrNull { it.id == chatId }
    val remaining =
      (currentLive?.messageIds ?: chatFallback?.unreadReactionMessageIds.orEmpty())
        .filter { it !in removed }
    val nextCount = remaining.size
    syncEngine.patchUnreadReactions(chatId, nextCount, remaining)
    _uiState.update { st ->
      val updatedChats =
        st.chats.map { c ->
          if (c.id == chatId) {
            c.copy(unreadReactionsCount = nextCount, unreadReactionMessageIds = remaining)
          } else c
        }
      val prevLive = st.unreadReactionsByChat[chatId]
      val nextMap = st.unreadReactionsByChat.toMutableMap()
      nextMap[chatId] =
        (prevLive ?: UnreadReactionInfoDto()).copy(
          count = nextCount,
          messageIds = remaining,
        )
      st.copy(chats = updatedChats, unreadReactionsByChat = nextMap)
    }
    viewModelScope.launch {
      repo.patchLocalChatReactions(chatId, remaining)
      val res =
        repo.markReactionsRead(
          chatId = chatId,
          messageId = if (removed.size == 1) removed.first() else null,
          messageIds = if (removed.size > 1) removed.toList() else null,
        )
      if (res is ApiResult.Success) {
        syncEngine.patchUnreadReactions(
          chatId,
          res.data.unreadReactionsCount,
          res.data.unreadReactionMessageIds,
        )
        repo.patchLocalChatReactions(chatId, res.data.unreadReactionMessageIds)
      }
    }
  }

  fun deleteOrLeaveChat(chat: ChatDto) {
    viewModelScope.launch {
      val res =
        if (chat.type == "private") repo.deleteChat(chat.id) else repo.leaveChat(chat.id)
      when (res) {
        is ApiResult.Success -> repo.refreshChats()
        is ApiResult.Error -> showBanner(res.message)
      }
    }
  }

  fun deleteOrLeaveChatsBatch(chats: List<ChatDto>) {
    if (chats.isEmpty()) return
    viewModelScope.launch {
      repo.deleteOrLeaveChatsBatch(chats)
      showBanner("${Formatters.formatInt(chats.size)} گفت‌وگو حذف / ترک شد.")
    }
  }

  fun toggleMuteChatsBatch(chats: List<ChatDto>, targetMuted: Boolean) {
    viewModelScope.launch {
      chats.forEach { repo.toggleMute(it.id, targetMuted) }
      repo.refreshChats()
    }
  }

  fun toggleArchiveChatsBatch(chats: List<ChatDto>, targetArchived: Boolean) {
    viewModelScope.launch {
      chats.forEach { repo.archiveChat(it.id, targetArchived) }
      repo.refreshChats()
    }
  }

  fun togglePinChatsBatch(chats: List<ChatDto>, targetPinned: Boolean) {
    viewModelScope.launch {
      var hitLimit = false
      for (c in chats) {
        val res = repo.togglePinChat(c.id, targetPinned)
        if (res is ApiResult.Error && res.errorCode == "PIN_LIMIT_REACHED") {
          hitLimit = true
          break
        }
      }
      repo.refreshChats()
      if (hitLimit) showBanner("حداکثر ۵ گفت‌وگو را می‌توانید سنجاق کنید.")
    }
  }

  fun markChatsReadBatch(chats: List<ChatDto>) {
    viewModelScope.launch {
      chats.forEach { c ->
        val lastId = c.lastMessage?.id ?: 0L
        syncEngine.applyLocalReadCursor(c.id, 0)
        repo.patchCachedChat(c.id) { cached ->
          cached.copy(
            unreadCount = 0,
            isMarkedUnread = false,
            lastReadMessageId = maxOf(cached.lastReadMessageId ?: 0L, lastId).takeIf { it > 0L },
          )
        }
      }
      chats.forEach { c ->
        val lastId = c.lastMessage?.id
        repo.markRead(c.id, lastId)
        if (c.isMarkedUnread || c.id in _uiState.value.manualUnreadChats) {
          repo.markChatUnread(c.id, false)
        }
      }
      repo.refreshChats()
    }
  }

  suspend fun getLatestCachedMessages(chatId: Long, limit: Int = 25): List<MessageDto> =
    repo.getLatestCachedMessages(chatId, limit)

  suspend fun peekChatMessages(chatId: Long, limit: Int = 25): ApiResult<MessagesResponseDto> =
    repo.peekChatMessages(chatId, limit)

  fun logout() {
    cacheJob?.cancel()
    foldersJob?.cancel()
    draftsJob?.cancel()
    globalSearchJob?.cancel()
    observedUserId = null
    prewarmedUserId = null
    _uiState.value = MainUiState()
    syncEngine.resetSessionState()
    runCatching { repo.appContext.stopService(Intent(repo.appContext, CardinalSyncService::class.java)) }
    CardinalNotificationHelper.cancelAllNotifications(repo.appContext)
    viewModelScope.launch {
      repo.logout()
    }
  }

  class Factory(
    private val repo: CardinalRepository,
    private val syncEngine: CardinalSyncEngine,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      MainViewModel(repo, syncEngine) as T
  }
}
