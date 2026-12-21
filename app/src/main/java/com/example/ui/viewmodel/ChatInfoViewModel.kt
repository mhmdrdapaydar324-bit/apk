package com.example.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChatDto
import com.example.data.model.MessageDto
import com.example.data.model.UserDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ChatInfoUiState(
  val chat: ChatDto? = null,
  val members: List<UserDto> = emptyList(),
  val membersTotal: Int = 0,
  val hasMoreMembers: Boolean = false,
  val isLoadingMoreMembers: Boolean = false,
  val peerProfile: UserDto? = null,
  val mediaMessages: List<MessageDto> = emptyList(),
  val mediaFilter: String = "all",
  val hasMoreMedia: Boolean = false,
  val isLoadingMoreMedia: Boolean = false,
  val bannedUsers: List<UserDto> = emptyList(),
  val contacts: List<UserDto> = emptyList(),
  val isLoading: Boolean = true,
  val statusMessage: String? = null,
)

class ChatInfoViewModel(
  private val chatId: Long,
  private val repo: CardinalRepository,
  initialChat: ChatDto? = null,
) : ViewModel() {
  private val pageSize = 20

  private val _uiState =
    MutableStateFlow(
      ChatInfoUiState(
        chat = initialChat,
        members = initialChat?.members.orEmpty().take(pageSize),
        membersTotal = initialChat?.memberCount ?: initialChat?.members?.size ?: 0,
        isLoading = initialChat == null,
      )
    )
  val uiState: StateFlow<ChatInfoUiState> = _uiState.asStateFlow()

  private val membersByChatId = HashMap<Long, List<UserDto>>()
  private var fullMembersBuffer: List<UserDto>? = null
  private var nextMembersOffset: Int = 0
  private var nextMediaBeforeId: Long? = null
  private var membersRequestInFlight = false
  private var mediaRequestInFlight = false
  private var mediaLoadJob: Job? = null

  init {
    initialChat?.members?.takeIf { it.isNotEmpty() }?.let {
      val deduped = it.distinctBy { u -> u.id }
      if (deduped.size > pageSize) {
        fullMembersBuffer = deduped
        membersByChatId[chatId] = deduped.take(pageSize)
      } else {
        membersByChatId[chatId] = deduped
      }
    }
    loadAll()
  }

  fun loadAll() {
    viewModelScope.launch {
      val current = _uiState.value
      _uiState.update { it.copy(isLoading = current.chat == null) }
      if (_uiState.value.chat == null) {
        val uid = repo.prefs.getUserId()
        if (uid != null) {
          val cached = repo.getCachedChat(uid, chatId)
          if (cached != null) {
            val cachedMembers = cached.members.orEmpty().distinctBy { it.id }
            val shown =
              if (cachedMembers.size > pageSize) {
                fullMembersBuffer = cachedMembers
                cachedMembers.take(pageSize)
              } else {
                cachedMembers.ifEmpty { membersByChatId[chatId] ?: emptyList() }
              }
            if (shown.isNotEmpty()) membersByChatId[chatId] = shown
            _uiState.update { st ->
              st.copy(
                chat = cached,
                members = shown.ifEmpty { st.members },
                membersTotal = maxOf(cached.memberCount, shown.size),
                hasMoreMembers = run {
                  val buf = fullMembersBuffer
                  if (buf != null) buf.size > shown.size else cached.memberCount > shown.size
                },
              )
            }
          }
        }
      }
      val res = repo.getChatDetail(chatId, membersLimit = pageSize)
      if (res is ApiResult.Success) {
        val loaded = res.data.chat
        val fetchedMembers = loaded.members.orEmpty().distinctBy { it.id }
        val serverTotal =
          (res.data.membersTotal ?: loaded.membersTotal ?: loaded.memberCount)
            .takeIf { it > 0 }
            ?: fetchedMembers.size
        val displayMembers: List<UserDto>
        val hasMoreMembers: Boolean
        when {
          fetchedMembers.size > pageSize -> {
            // Older server ignored members_limit and returned all members: chunk locally 20 by 20
            fullMembersBuffer = fetchedMembers
            displayMembers = fetchedMembers.take(pageSize)
            nextMembersOffset = displayMembers.size
            hasMoreMembers = fetchedMembers.size > displayMembers.size
          }
          fetchedMembers.isNotEmpty() -> {
            fullMembersBuffer = null
            displayMembers = fetchedMembers
            nextMembersOffset = fetchedMembers.size
            hasMoreMembers =
              res.data.membersHasMore ||
                loaded.membersHasMore ||
                (serverTotal > fetchedMembers.size)
          }
          else -> {
            val fallback = membersByChatId[chatId] ?: _uiState.value.members
            displayMembers = fallback
            nextMembersOffset = fallback.size
            hasMoreMembers =
              res.data.membersHasMore ||
                loaded.membersHasMore ||
                (fallback.isNotEmpty() && serverTotal > fallback.size)
          }
        }
        if (displayMembers.isNotEmpty()) {
          membersByChatId[chatId] = displayMembers
        }
        _uiState.update { st ->
          st.copy(
            chat = loaded,
            members = displayMembers,
            membersTotal = maxOf(serverTotal, displayMembers.size),
            hasMoreMembers = hasMoreMembers,
            isLoadingMoreMembers = false,
          )
        }
        if (loaded.type == "private" && loaded.peer != null) {
          val uRes = repo.getUser(loaded.peer.id)
          if (uRes is ApiResult.Success) {
            _uiState.update { it.copy(peerProfile = uRes.data.user) }
          }
        }
        val allowBans =
          loaded.myRole == "owner" ||
            (loaded.myRole == "admin" && loaded.myPermissions?.get("can_restrict_members") == true)
        if (allowBans && loaded.type != "private") {
          val banRes = repo.getChatBans(chatId)
          if (banRes is ApiResult.Success) {
            _uiState.update { it.copy(bannedUsers = banRes.data.bannedUsers.distinctBy { u -> u.id }) }
          }
        } else {
          _uiState.update { it.copy(bannedUsers = emptyList()) }
        }
      }
      val activeFilter = _uiState.value.mediaFilter
      val mRes = repo.getChatMedia(chatId, activeFilter, limit = pageSize, beforeId = null)
      if (mRes is ApiResult.Success) {
        val items = mRes.data.mediaMessages.distinctBy { it.id }
        val nextBefore = mRes.data.nextBeforeId ?: items.lastOrNull()?.id
        val hasMore =
          mRes.data.hasMore || (mRes.data.nextBeforeId != null && items.isNotEmpty())
        nextMediaBeforeId = if (hasMore) nextBefore else null
        _uiState.update {
          it.copy(
            mediaMessages = items,
            hasMoreMedia = hasMore && nextBefore != null,
            isLoadingMoreMedia = false,
          )
        }
      }
      _uiState.update { it.copy(isLoading = false) }
    }
  }

  fun loadMoreMembers() {
    val st = _uiState.value
    if (st.isLoading || st.isLoadingMoreMembers || !st.hasMoreMembers || membersRequestInFlight) return
    val buffered = fullMembersBuffer
    if (buffered != null) {
      val currentSize = st.members.size
      val nextSlice = buffered.take(currentSize + pageSize)
      nextMembersOffset = nextSlice.size
      val moreLeft = buffered.size > nextSlice.size
      membersByChatId[chatId] = nextSlice
      _uiState.update {
        it.copy(
          members = nextSlice,
          hasMoreMembers = moreLeft,
          isLoadingMoreMembers = false,
        )
      }
      return
    }
    membersRequestInFlight = true
    _uiState.update { it.copy(isLoadingMoreMembers = true) }
    viewModelScope.launch {
      try {
        when (val res = repo.getChatMembers(chatId, limit = pageSize, offset = nextMembersOffset)) {
          is ApiResult.Success -> {
            val page = res.data
            val current = _uiState.value.members
            val merged = (current + page.members).distinctBy { it.id }
            val addedAny = merged.size > current.size
            val total =
              page.total.takeIf { it > 0 }
                ?: maxOf(_uiState.value.membersTotal, merged.size)
            nextMembersOffset = if (page.nextOffset > nextMembersOffset) page.nextOffset else merged.size
            val hasMore = addedAny && (page.hasMore || merged.size < total)
            membersByChatId[chatId] = merged
            _uiState.update {
              it.copy(
                members = merged,
                membersTotal = total,
                hasMoreMembers = hasMore,
                isLoadingMoreMembers = false,
              )
            }
          }
          is ApiResult.Error -> {
            _uiState.update {
              it.copy(
                hasMoreMembers = if (res.isRouteMissing || res.httpCode == 404 || res.httpCode == 403) false else it.hasMoreMembers,
                isLoadingMoreMembers = false,
              )
            }
          }
        }
      } finally {
        membersRequestInFlight = false
      }
    }
  }

  fun loadMoreMedia() {
    val st = _uiState.value
    val beforeId = nextMediaBeforeId
    if (st.isLoading || st.isLoadingMoreMedia || !st.hasMoreMedia || beforeId == null || mediaRequestInFlight) return
    val requestedFilter = st.mediaFilter
    mediaRequestInFlight = true
    _uiState.update { it.copy(isLoadingMoreMedia = true) }
    mediaLoadJob =
      viewModelScope.launch {
        val currentJob = coroutineContext[Job]
        try {
        when (val res = repo.getChatMedia(chatId, requestedFilter, limit = pageSize, beforeId = beforeId)) {
          is ApiResult.Success -> {
            if (_uiState.value.mediaFilter != requestedFilter) return@launch
            val current = _uiState.value.mediaMessages
            val incoming = res.data.mediaMessages
            val merged = (current + incoming).distinctBy { it.id }
            val addedAny = merged.size > current.size
            val nextBefore = res.data.nextBeforeId ?: incoming.lastOrNull()?.id
            val hasMore =
              addedAny &&
                (res.data.hasMore || (res.data.nextBeforeId != null && incoming.isNotEmpty())) &&
                nextBefore != null &&
                nextBefore != beforeId
            nextMediaBeforeId = if (hasMore) nextBefore else null
            _uiState.update {
              it.copy(
                mediaMessages = merged,
                hasMoreMedia = hasMore,
                isLoadingMoreMedia = false,
              )
            }
          }
          is ApiResult.Error -> {
            _uiState.update { it.copy(isLoadingMoreMedia = false) }
          }
        }
      } finally {
        if (mediaLoadJob === currentJob) mediaRequestInFlight = false
      }
    }
  }

  fun onResumeCheck(canSeePeopleTab: Boolean) {
    val st = _uiState.value
    if (st.chat != null && st.chat.type != "private" && canSeePeopleTab && st.members.isEmpty()) {
      loadAll()
    }
  }

  fun setMediaFilter(filter: String) {
    mediaLoadJob?.cancel()
    nextMediaBeforeId = null
    mediaRequestInFlight = false
    _uiState.update {
      it.copy(
        mediaFilter = filter,
        mediaMessages = emptyList(),
        hasMoreMedia = false,
        isLoadingMoreMedia = false,
      )
    }
    mediaLoadJob =
      viewModelScope.launch {
        val currentJob = coroutineContext[Job]
        mediaRequestInFlight = true
        try {
          val mRes = repo.getChatMedia(chatId, filter, limit = pageSize, beforeId = null)
          if (mRes is ApiResult.Success && _uiState.value.mediaFilter == filter) {
            val items = mRes.data.mediaMessages.distinctBy { it.id }
            val nextBefore = mRes.data.nextBeforeId ?: items.lastOrNull()?.id
            val hasMore =
              mRes.data.hasMore || (mRes.data.nextBeforeId != null && items.isNotEmpty())
            nextMediaBeforeId = if (hasMore) nextBefore else null
            _uiState.update {
              it.copy(
                mediaMessages = items,
                hasMoreMedia = hasMore && nextBefore != null,
              )
            }
          }
        } finally {
          if (mediaLoadJob === currentJob) mediaRequestInFlight = false
        }
      }
  }

  fun loadContactsIfNeeded() {
    if (_uiState.value.contacts.isNotEmpty()) return
    viewModelScope.launch {
      val cRes = repo.getContacts()
      if (cRes is ApiResult.Success) {
        _uiState.update { it.copy(contacts = cRes.data.contacts.distinctBy { u -> u.id }) }
      }
    }
  }

  fun setStatusMessage(msg: String?) {
    _uiState.update { it.copy(statusMessage = msg) }
  }

  class Factory(
    private val chatId: Long,
    private val repo: CardinalRepository,
    private val initialChat: ChatDto? = null,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      ChatInfoViewModel(chatId, repo, initialChat) as T
  }
}
