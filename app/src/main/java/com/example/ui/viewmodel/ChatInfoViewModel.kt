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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ChatInfoUiState(
  val chat: ChatDto? = null,
  val members: List<UserDto> = emptyList(),
  val peerProfile: UserDto? = null,
  val mediaMessages: List<MessageDto> = emptyList(),
  val mediaFilter: String = "all",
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
  private val _uiState =
    MutableStateFlow(
      ChatInfoUiState(
        chat = initialChat,
        members = initialChat?.members.orEmpty(),
        isLoading = initialChat == null,
      )
    )
  val uiState: StateFlow<ChatInfoUiState> = _uiState.asStateFlow()

  private val membersByChatId = HashMap<Long, List<UserDto>>()

  init {
    initialChat?.members?.takeIf { it.isNotEmpty() }?.let { membersByChatId[chatId] = it }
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
            val cachedMembers = cached.members.orEmpty()
            if (cachedMembers.isNotEmpty()) membersByChatId[chatId] = cachedMembers
            _uiState.update { st ->
              st.copy(
                chat = cached,
                members = cachedMembers.ifEmpty { membersByChatId[chatId] ?: st.members },
              )
            }
          }
        }
      }
      val res = repo.getChatDetail(chatId)
      if (res is ApiResult.Success) {
        val loaded = res.data.chat
        val fetchedMembers = loaded.members.orEmpty()
        if (fetchedMembers.isNotEmpty()) {
          membersByChatId[chatId] = fetchedMembers
        }
        val preservedMembers =
          if (fetchedMembers.isNotEmpty()) fetchedMembers
          else membersByChatId[chatId] ?: _uiState.value.members
        _uiState.update { st ->
          st.copy(
            chat = loaded,
            members = preservedMembers,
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
      val mRes = repo.getChatMedia(chatId, _uiState.value.mediaFilter)
      if (mRes is ApiResult.Success) {
        _uiState.update { it.copy(mediaMessages = mRes.data.mediaMessages.distinctBy { m -> m.id }) }
      }
      _uiState.update { it.copy(isLoading = false) }
    }
  }

  fun onResumeCheck(canSeePeopleTab: Boolean) {
    val st = _uiState.value
    if (st.chat != null && st.chat.type != "private" && canSeePeopleTab && st.members.isEmpty()) {
      loadAll()
    }
  }

  fun setMediaFilter(filter: String) {
    _uiState.update { it.copy(mediaFilter = filter) }
    viewModelScope.launch {
      val mRes = repo.getChatMedia(chatId, filter)
      if (mRes is ApiResult.Success) {
        _uiState.update { it.copy(mediaMessages = mRes.data.mediaMessages.distinctBy { m -> m.id }) }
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
