package com.example.ai.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.data.local.AiCharacterEntity
import com.example.ai.data.local.AiChatEntity
import com.example.ai.data.local.AiChatListItem
import com.example.ai.data.local.AiLangMode
import com.example.ai.data.local.AiMessageEntity
import com.example.ai.data.local.HushyarSettings
import com.example.ai.data.remote.HushyarTokenExpiredException
import com.example.ai.data.remote.HushyarTranslator
import com.example.ai.data.remote.PolyBuzzApiClient
import com.example.ai.data.remote.PolyBuzzSearchResult
import com.example.ai.data.repository.AutoRegisterState
import com.example.ai.data.repository.HushyarAiRepository
import com.example.ai.data.repository.HushyarAuthState
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class AiScreenRoute {
  data object Splash : AiScreenRoute()
  data object Auth : AiScreenRoute()
  data object Discover : AiScreenRoute()
  data object Search : AiScreenRoute()
  data class Profile(val secretSceneId: String) : AiScreenRoute()
  data class Chat(val secretSceneId: String) : AiScreenRoute()
  data object Chats : AiScreenRoute()
  data object Settings : AiScreenRoute()
}

data class AiCategoryChip(
  val key: String,
  val labelFa: String,
  val query: String,
)

val AI_CATEGORY_CHIPS: List<AiCategoryChip> = listOf(
  AiCategoryChip("all", "همه", "a"),
  AiCategoryChip("anime", "انیمه", "anime"),
  AiCategoryChip("fantasy", "فانتزی", "fantasy"),
  AiCategoryChip("romance", "عاشقانه", "romance"),
  AiCategoryChip("action", "اکشن", "hero"),
  AiCategoryChip("magic", "جادو", "magic"),
  AiCategoryChip("detective", "کارآگاهی", "detective"),
  AiCategoryChip("scifi", "علمی‌تخیلی", "robot"),
  AiCategoryChip("saved", "ذخیره‌شده‌ها ⭐", ""),
)

data class HushyarUiState(
  // Red Badge gate
  val isCheckingGate: Boolean = true,
  val hasRedBadgeAccess: Boolean = false,
  val redBadgeRemainingDays: Int = 0,
  val gateLockMessage: String? = null,
  val gateErrorMessage: String? = null,

  // Internal navigation
  val backStack: List<AiScreenRoute> = listOf(AiScreenRoute.Splash),

  // Auth
  val authMode: Int = 0, // 0 = auto, 1 = real email, 2 = json token
  val realEmailInput: String = "",
  val realEmailCodeInput: String = "",
  val realEmailStep: Int = 0, // 0 = email, 1 = code
  val isAuthBusy: Boolean = false,
  val authErrorMessage: String? = null,
  val tokenJsonInput: String = "",

  // Settings & shared
  val settings: HushyarSettings = HushyarSettings(),
  val chats: List<AiChatListItem> = emptyList(),
  val favoriteCharacters: List<AiCharacterEntity> = emptyList(),
  val chatsCount: Int = 0,
  val isOffline: Boolean = false,

  // Discover home
  val selectedCategoryKey: String = "all",
  val feedCharacters: List<AiCharacterEntity> = emptyList(),
  val isLoadingFeed: Boolean = false,
  val isLoadingMoreFeed: Boolean = false,
  val feedError: String? = null,
  val feedQuotaExceeded: Boolean = false,
  val usedPoolKeywordsCount: Int = 0,
  val hasMoreFeed: Boolean = true,

  // Search
  val searchQuery: String = "",
  val searchResults: List<AiCharacterEntity> = emptyList(),
  val isSearching: Boolean = false,
  val searchHasRun: Boolean = false,
  val searchError: String? = null,
  val searchQuotaExceeded: Boolean = false,

  // Character Profile
  val profileCharacter: AiCharacterEntity? = null,
  val isLoadingProfileDetail: Boolean = false,
  val isTranslatingBrief: Boolean = false,
  val profileError: String? = null,

  // Chat
  val activeChatId: String? = null,
  val activeChat: AiChatEntity? = null,
  val activeChatCharacter: AiCharacterEntity? = null,
  val chatMessages: List<AiMessageEntity> = emptyList(),
  val chatInput: String = "",
  val isLoadingFirstMessage: Boolean = false,
  val isTranslatingFirstMessage: Boolean = false,
  val isStreaming: Boolean = false,
  val isWaitingFirstChunk: Boolean = false,
  val streamingRawBuffer: String = "",
  val streamingDisplayText: String = "",
  val isTranslatingReply: Boolean = false,
  val chatError: String? = null,
  val showEmptyReplyRetry: Boolean = false,
  val showOriginalMap: Map<Long, Boolean> = emptyMap(),
) {
  val currentRoute: AiScreenRoute
    get() = backStack.lastOrNull() ?: AiScreenRoute.Splash
}

sealed class HushyarUiEvent {
  data class Toast(val message: String) : HushyarUiEvent()
  data class ShareTextFile(val uri: Uri, val title: String) : HushyarUiEvent()
}

class HushyarAiViewModel(
  private val cardinalRepo: CardinalRepository,
  private val aiRepo: HushyarAiRepository,
  initialHasRedBadge: Boolean = false,
  initialRedBadgeDays: Int = 0,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    HushyarUiState(
      isCheckingGate = !initialHasRedBadge,
      hasRedBadgeAccess = initialHasRedBadge,
      redBadgeRemainingDays = initialRedBadgeDays,
    ),
  )
  val uiState: StateFlow<HushyarUiState> = _uiState.asStateFlow()

  val authState: StateFlow<HushyarAuthState> = aiRepo.authState
  val autoRegisterState: StateFlow<AutoRegisterState> = aiRepo.autoRegisterState

  private val _events = MutableSharedFlow<HushyarUiEvent>(extraBufferCapacity = 8)
  val events: SharedFlow<HushyarUiEvent> = _events.asSharedFlow()

  private var feedJob: Job? = null
  private var searchJob: Job? = null
  private var profileJob: Job? = null
  private var profileObserveJob: Job? = null
  private var chatObserveJob: Job? = null
  private var chatCharObserveJob: Job? = null
  private var chatEntityObserveJob: Job? = null
  private var streamJob: Job? = null
  private var firstMessageJob: Job? = null

  private var lastGateCheckMs: Long = 0L
  private var poolIndex: Int = 0
  private var feedLoadedOnce: Boolean = false
  private var activeFeedKeywordSet = mutableSetOf<String>()
  private var lastSentDraft: String? = null
  private var pendingChatOpenAfterAuth: String? = null

  init {
    observeLocalState()
    verifyRedBadgeAndBoot(forceRefresh = false)
  }

  private fun observeLocalState() {
    viewModelScope.launch {
      aiRepo.settingsFlow.collect { settings ->
        _uiState.update { it.copy(settings = settings) }
      }
    }
    viewModelScope.launch {
      aiRepo.chatListItemsFlow.collect { chats ->
        _uiState.update { it.copy(chats = chats) }
      }
    }
    viewModelScope.launch {
      aiRepo.favoriteCharactersFlow.collect { favs ->
        _uiState.update { it.copy(favoriteCharacters = favs) }
      }
    }
    viewModelScope.launch {
      aiRepo.chatsCountFlow.collect { cnt ->
        _uiState.update { it.copy(chatsCount = cnt) }
      }
    }
    viewModelScope.launch {
      aiRepo.authState.collect { state ->
        when (state) {
          is HushyarAuthState.Checking -> Unit
          is HushyarAuthState.SignedOut -> {
            if (_uiState.value.hasRedBadgeAccess) {
              _uiState.update {
                it.copy(
                  backStack = listOf(AiScreenRoute.Auth),
                  authErrorMessage = state.message ?: it.authErrorMessage,
                )
              }
            }
          }
          is HushyarAuthState.SignedIn -> {
            if (_uiState.value.hasRedBadgeAccess &&
              (_uiState.value.currentRoute is AiScreenRoute.Splash ||
                _uiState.value.currentRoute is AiScreenRoute.Auth)
            ) {
              _uiState.update { it.copy(backStack = listOf(AiScreenRoute.Discover), authErrorMessage = null) }
              if (!feedLoadedOnce) loadInitialFeed()
            }
          }
        }
      }
    }
    viewModelScope.launch {
      aiRepo.autoRegisterState.collect { reg ->
        if (reg is AutoRegisterState.Succeeded) {
          _events.tryEmit(
            HushyarUiEvent.Toast(
              if (reg.isAccountSwitch) "حساب جدید ساخته شد و فید به‌روزرسانی می‌شود"
              else "حساب کاربری با موفقیت ساخته شد",
            ),
          )
          aiRepo.acknowledgeAutoRegisterResult()
          _uiState.update {
            it.copy(
              feedQuotaExceeded = false,
              searchQuotaExceeded = false,
              authErrorMessage = null,
            )
          }
          resetAndReloadFeed()
        } else if (reg is AutoRegisterState.Failed) {
          _uiState.update { it.copy(authErrorMessage = reg.message) }
        }
      }
    }
  }

  fun verifyRedBadgeAndBoot(forceRefresh: Boolean = false) {
    val now = System.currentTimeMillis()
    if (!forceRefresh &&
      _uiState.value.hasRedBadgeAccess &&
      lastGateCheckMs > 0L &&
      now - lastGateCheckMs < GATE_CACHE_TTL_MS
    ) {
      bootAiSession()
      return
    }
    viewModelScope.launch {
      if (!_uiState.value.hasRedBadgeAccess || forceRefresh) {
        _uiState.update { it.copy(isCheckingGate = true, gateErrorMessage = null) }
      }
      when (val res = cardinalRepo.getAnimeAccess()) {
        is ApiResult.Success -> {
          lastGateCheckMs = System.currentTimeMillis()
          val dto = res.data
          val allowed = dto.hasAccess || dto.isPremiumRed || dto.canAccessAnimeHome
          val days =
            if (dto.redBadgeRemainingDays > 0) dto.redBadgeRemainingDays
            else Formatters.formatRemainingDays(dto.redBadgeExpiresAt) ?: 0
          _uiState.update {
            it.copy(
              isCheckingGate = false,
              hasRedBadgeAccess = allowed,
              redBadgeRemainingDays = days.coerceAtLeast(0),
              gateLockMessage = if (allowed) null else dto.lockMessage,
              gateErrorMessage = null,
            )
          }
          if (allowed) {
            bootAiSession()
          }
        }
        is ApiResult.Error -> {
          val denied = res.httpCode == 403 ||
            res.errorCode?.contains("RED", ignoreCase = true) == true ||
            res.errorCode?.contains("ANIME_ACCESS", ignoreCase = true) == true ||
            res.errorCode?.contains("PREMIUM", ignoreCase = true) == true
          if (denied) {
            _uiState.update {
              it.copy(
                isCheckingGate = false,
                hasRedBadgeAccess = false,
                gateLockMessage = res.message.ifBlank { "بخش هوش مصنوعی ویژه دارندگان اشتراک تیک قرمز است." },
                gateErrorMessage = null,
              )
            }
          } else if (_uiState.value.hasRedBadgeAccess) {
            // Allow graceful offline entry when user already had active Red Badge locally
            _uiState.update { it.copy(isCheckingGate = false, gateErrorMessage = null) }
            bootAiSession()
          } else {
            _uiState.update {
              it.copy(
                isCheckingGate = false,
                hasRedBadgeAccess = false,
                gateErrorMessage = res.message,
              )
            }
          }
        }
      }
    }
  }

  private fun bootAiSession() {
    aiRepo.checkStoredAuth()
    val isSignedIn = aiRepo.authState.value is HushyarAuthState.SignedIn
    val cur = _uiState.value.currentRoute
    if (isSignedIn) {
      if (cur is AiScreenRoute.Splash || cur is AiScreenRoute.Auth) {
        _uiState.update { it.copy(backStack = listOf(AiScreenRoute.Discover)) }
      }
      if (!feedLoadedOnce) loadInitialFeed()
    } else {
      _uiState.update { it.copy(backStack = listOf(AiScreenRoute.Auth)) }
    }
  }

  // --- Internal Navigation ---

  fun navigateTo(route: AiScreenRoute) {
    _uiState.update { st ->
      val nextStack =
        if (st.backStack.lastOrNull() == route) st.backStack
        else st.backStack + route
      st.copy(backStack = nextStack)
    }
    when (route) {
      is AiScreenRoute.Profile -> loadProfile(route.secretSceneId)
      is AiScreenRoute.Chat -> openChatInternal(route.secretSceneId)
      else -> Unit
    }
  }

  fun popBack(): Boolean {
    val cur = _uiState.value.currentRoute
    if (cur is AiScreenRoute.Chat) {
      stopStreaming()
      clearChatObservers()
      _uiState.update { it.copy(activeChatId = null, chatError = null, showEmptyReplyRetry = false) }
    }
    val stack = _uiState.value.backStack
    if (stack.size <= 1) return false
    _uiState.update { it.copy(backStack = stack.dropLast(1)) }
    return true
  }

  fun openDiscoverRoot() {
    stopStreaming()
    clearChatObservers()
    _uiState.update { it.copy(backStack = listOf(AiScreenRoute.Discover)) }
    if (!feedLoadedOnce && aiRepo.authState.value is HushyarAuthState.SignedIn) {
      loadInitialFeed()
    }
  }

  fun openSavedFilterOnDiscover() {
    stopStreaming()
    clearChatObservers()
    _uiState.update {
      it.copy(
        backStack = listOf(AiScreenRoute.Discover),
        selectedCategoryKey = "saved",
      )
    }
  }

  // --- Auth Actions ---

  fun setAuthMode(mode: Int) {
    _uiState.update { it.copy(authMode = mode, authErrorMessage = null) }
  }

  fun startAutoRegister(isAccountSwitch: Boolean = false) {
    _uiState.update { it.copy(authErrorMessage = null) }
    aiRepo.startAutoRegister(isAccountSwitch = isAccountSwitch)
  }

  fun cancelAutoRegister() {
    aiRepo.cancelAutoRegister()
  }

  fun updateRealEmailInput(value: String) {
    _uiState.update { it.copy(realEmailInput = value, authErrorMessage = null) }
  }

  fun updateRealEmailCodeInput(value: String) {
    _uiState.update { it.copy(realEmailCodeInput = value, authErrorMessage = null) }
  }

  fun sendRealEmailCode() {
    val email = _uiState.value.realEmailInput.trim()
    if (email.isEmpty() || !email.contains('@')) {
      _uiState.update { it.copy(authErrorMessage = "لطفاً یک ایمیل معتبر وارد کنید") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val res = aiRepo.sendRealEmailCode(email)
      if (res.isSuccess) {
        _uiState.update { it.copy(isAuthBusy = false, realEmailStep = 1, realEmailCodeInput = "") }
        _events.tryEmit(HushyarUiEvent.Toast("کد تأیید به ایمیل شما ارسال شد"))
      } else {
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            authErrorMessage = res.exceptionOrNull()?.message ?: "ارسال کد تأیید ناموفق بود",
          )
        }
      }
    }
  }

  fun changeRealEmail() {
    aiRepo.resetRealEmailFlow()
    _uiState.update {
      it.copy(
        realEmailStep = 0,
        realEmailCodeInput = "",
        authErrorMessage = null,
      )
    }
  }

  fun verifyRealEmailCode() {
    val email = _uiState.value.realEmailInput.trim()
    val code = _uiState.value.realEmailCodeInput.trim()
    if (code.length < 4) {
      _uiState.update { it.copy(authErrorMessage = "کد تأیید باید حداقل ۴ رقم باشد") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val res = aiRepo.verifyRealEmailCode(email, code)
      if (res.isSuccess) {
        _uiState.update { it.copy(isAuthBusy = false, realEmailStep = 0, realEmailCodeInput = "") }
        _events.tryEmit(HushyarUiEvent.Toast("ورود با موفقیت انجام شد"))
      } else {
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            authErrorMessage = res.exceptionOrNull()?.message ?: "کد تأیید نادرست است",
          )
        }
      }
    }
  }

  fun updateTokenJsonInput(value: String) {
    _uiState.update { it.copy(tokenJsonInput = value, authErrorMessage = null) }
  }

  fun submitTokenJson() {
    val raw = _uiState.value.tokenJsonInput.trim()
    if (raw.isEmpty()) {
      _uiState.update { it.copy(authErrorMessage = "متن JSON توکن را وارد کنید") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isAuthBusy = true, authErrorMessage = null) }
      val res = aiRepo.loginWithJsonToken(raw)
      if (res.isSuccess) {
        _uiState.update { it.copy(isAuthBusy = false, tokenJsonInput = "", authErrorMessage = null) }
        _events.tryEmit(HushyarUiEvent.Toast("توکن تأیید شد و وارد شدید"))
      } else {
        _uiState.update {
          it.copy(
            isAuthBusy = false,
            authErrorMessage = res.exceptionOrNull()?.message ?: "اعتبارسنجی توکن ناموفق بود",
          )
        }
      }
    }
  }

  fun logoutPreservingHistory() {
    stopStreaming()
    clearChatObservers()
    feedLoadedOnce = false
    poolIndex = 0
    activeFeedKeywordSet.clear()
    _uiState.update {
      it.copy(
        feedCharacters = emptyList(),
        feedQuotaExceeded = false,
        searchQuotaExceeded = false,
        authErrorMessage = null,
        backStack = listOf(AiScreenRoute.Auth),
      )
    }
    aiRepo.logoutPreservingHistory()
  }

  // --- Discover Feed ---

  fun selectCategory(categoryKey: String) {
    val chip = AI_CATEGORY_CHIPS.firstOrNull { it.key == categoryKey } ?: return
    _uiState.update { it.copy(selectedCategoryKey = categoryKey, feedError = null) }
    if (categoryKey == "saved") {
      return
    }
    feedJob?.cancel()
    feedJob = viewModelScope.launch {
      if (!aiRepo.hasNetworkConnection()) {
        val cached = aiRepo.getCachedCharacters()
        _uiState.update {
          it.copy(
            isOffline = true,
            isLoadingFeed = false,
            feedCharacters = cached,
            feedError = null,
          )
        }
        return@launch
      }
      _uiState.update {
        it.copy(
          isOffline = false,
          isLoadingFeed = true,
          feedError = null,
          feedQuotaExceeded = false,
          feedCharacters = emptyList(),
        )
      }
      activeFeedKeywordSet.clear()
      activeFeedKeywordSet.add(chip.query)
      try {
        when (val res = aiRepo.fetchFeedByKeyword(chip.query)) {
          is PolyBuzzSearchResult.QuotaExceeded -> {
            val cached = aiRepo.getCachedCharacters()
            _uiState.update {
              it.copy(
                isLoadingFeed = false,
                feedQuotaExceeded = true,
                feedCharacters = cached,
                feedError = "سهمیه جستجوی این حساب تمام شده. حساب جدید بسازید",
              )
            }
          }
          is PolyBuzzSearchResult.Success -> {
            feedLoadedOnce = true
            _uiState.update {
              it.copy(
                isLoadingFeed = false,
                feedCharacters = res.characters,
                feedQuotaExceeded = false,
                usedPoolKeywordsCount = activeFeedKeywordSet.size,
                hasMoreFeed = hasNextPoolKeyword(),
              )
            }
          }
        }
      } catch (_: CancellationException) {
        // Ignore cancellation
      } catch (_: HushyarTokenExpiredException) {
        aiRepo.handleTokenExpired()
      } catch (_: Throwable) {
        val cached = aiRepo.getCachedCharacters()
        _uiState.update {
          it.copy(
            isLoadingFeed = false,
            isOffline = !aiRepo.hasNetworkConnection(),
            feedCharacters = cached,
            feedError = if (cached.isEmpty()) "دریافت فهرست شخصیت‌ها ناموفق بود" else null,
          )
        }
      }
    }
  }

  fun loadInitialFeed() {
    poolIndex = 0
    activeFeedKeywordSet.clear()
    selectCategory(_uiState.value.selectedCategoryKey.ifBlank { "all" })
  }

  fun resetAndReloadFeed() {
    feedLoadedOnce = false
    poolIndex = 0
    activeFeedKeywordSet.clear()
    _uiState.update {
      it.copy(
        feedQuotaExceeded = false,
        searchQuotaExceeded = false,
        selectedCategoryKey = "all",
        hasMoreFeed = true,
      )
    }
    selectCategory("all")
  }

  fun loadMoreFeed() {
    if (_uiState.value.isLoadingMoreFeed || _uiState.value.selectedCategoryKey == "saved") return
    val nextKw = pickNextPoolKeyword() ?: run {
      _uiState.update { it.copy(hasMoreFeed = false) }
      return
    }
    feedJob?.cancel()
    feedJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingMoreFeed = true, feedError = null) }
      try {
        when (val res = aiRepo.fetchFeedByKeyword(nextKw)) {
          is PolyBuzzSearchResult.QuotaExceeded -> {
            _uiState.update {
              it.copy(
                isLoadingMoreFeed = false,
                feedQuotaExceeded = true,
                feedError = "سهمیه جستجوی این حساب تمام شده. حساب جدید بسازید",
              )
            }
          }
          is PolyBuzzSearchResult.Success -> {
            val merged =
              PolyBuzzApiClient.deduplicateCharactersById(
                existing = _uiState.value.feedCharacters,
                incoming = res.characters,
              )
            _uiState.update {
              it.copy(
                isLoadingMoreFeed = false,
                feedCharacters = merged,
                isOffline = false,
                feedQuotaExceeded = false,
                usedPoolKeywordsCount = activeFeedKeywordSet.size,
                hasMoreFeed = hasNextPoolKeyword(),
              )
            }
          }
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(isLoadingMoreFeed = false) }
      } catch (_: HushyarTokenExpiredException) {
        aiRepo.handleTokenExpired()
      } catch (_: Throwable) {
        _uiState.update {
          it.copy(
            isLoadingMoreFeed = false,
            isOffline = !aiRepo.hasNetworkConnection(),
          )
        }
        _events.tryEmit(HushyarUiEvent.Toast("دریافت شخصیت‌های بیشتر ناموفق بود"))
      }
    }
  }

  private fun hasNextPoolKeyword(): Boolean =
    PolyBuzzApiClient.FEED_KEYWORD_POOL.any { it !in activeFeedKeywordSet }

  private fun pickNextPoolKeyword(): String? {
    val pool = PolyBuzzApiClient.FEED_KEYWORD_POOL
    while (poolIndex < pool.size) {
      val kw = pool[poolIndex++]
      if (activeFeedKeywordSet.add(kw)) return kw
    }
    return null
  }

  // --- Search ---

  fun updateSearchQuery(q: String) {
    _uiState.update { it.copy(searchQuery = q, searchError = null) }
  }

  fun runSearch(overrideQuery: String? = null) {
    val query = (overrideQuery ?: _uiState.value.searchQuery).trim()
    if (query.isEmpty()) {
      _uiState.update { it.copy(searchError = "متن جستجو نمی‌تواند خالی باشد") }
      return
    }
    _uiState.update { it.copy(searchQuery = query) }
    searchJob?.cancel()
    searchJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          isSearching = true,
          searchError = null,
          searchQuotaExceeded = false,
        )
      }
      try {
        when (val res = aiRepo.searchCharacters(query)) {
          is PolyBuzzSearchResult.QuotaExceeded -> {
            _uiState.update {
              it.copy(
                isSearching = false,
                searchHasRun = true,
                searchQuotaExceeded = true,
                searchResults = emptyList(),
                searchError = "سهمیه جستجوی این حساب تمام شده. حساب جدید بسازید",
              )
            }
          }
          is PolyBuzzSearchResult.Success -> {
            _uiState.update {
              it.copy(
                isSearching = false,
                searchHasRun = true,
                searchResults = res.characters,
                isOffline = false,
                searchQuotaExceeded = false,
              )
            }
          }
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(isSearching = false) }
      } catch (_: HushyarTokenExpiredException) {
        aiRepo.handleTokenExpired()
      } catch (_: Throwable) {
        val offline = !aiRepo.hasNetworkConnection()
        _uiState.update {
          it.copy(
            isSearching = false,
            searchHasRun = true,
            isOffline = offline,
            searchError = if (offline) "اینترنت در دسترس نیست" else "جستجو ناموفق بود. دوباره تلاش کنید",
          )
        }
      }
    }
  }

  fun removeRecentSearch(q: String) {
    viewModelScope.launch { aiRepo.prefs.removeRecentSearch(q) }
  }

  fun clearRecentSearches() {
    viewModelScope.launch { aiRepo.prefs.clearRecentSearches() }
  }

  // --- Profile ---

  private fun loadProfile(secretSceneId: String) {
    profileObserveJob?.cancel()
    profileJob?.cancel()
    _uiState.update {
      it.copy(
        profileCharacter = it.feedCharacters.firstOrNull { c -> c.secretSceneId == secretSceneId }
          ?: it.searchResults.firstOrNull { c -> c.secretSceneId == secretSceneId }
          ?: it.favoriteCharacters.firstOrNull { c -> c.secretSceneId == secretSceneId },
        profileError = null,
        isLoadingProfileDetail = true,
        isTranslatingBrief = false,
      )
    }
    profileObserveJob = viewModelScope.launch {
      aiRepo.observeCharacter(secretSceneId).collect { ch ->
        if (ch != null) {
          _uiState.update { it.copy(profileCharacter = ch) }
        }
      }
    }
    profileJob = viewModelScope.launch {
      val local = aiRepo.getCharacter(secretSceneId)
      if (local != null) {
        _uiState.update { it.copy(profileCharacter = local) }
      }
      if (!aiRepo.hasNetworkConnection()) {
        _uiState.update { it.copy(isLoadingProfileDetail = false, isOffline = true) }
        return@launch
      }
      try {
        val refreshed = aiRepo.refreshCharacterDetail(secretSceneId)
        _uiState.update {
          it.copy(
            profileCharacter = refreshed,
            isLoadingProfileDetail = false,
            isOffline = false,
          )
        }
        if (aiRepo.prefs.getSettings().translateEnabled &&
          !refreshed.brief.isNullOrBlank() &&
          refreshed.briefFa.isNullOrBlank()
        ) {
          _uiState.update { it.copy(isTranslatingBrief = true) }
          aiRepo.translateBriefIfNeeded(refreshed)
          _uiState.update { it.copy(isTranslatingBrief = false) }
        }
      } catch (_: CancellationException) {
        _uiState.update { it.copy(isLoadingProfileDetail = false, isTranslatingBrief = false) }
      } catch (_: HushyarTokenExpiredException) {
        aiRepo.handleTokenExpired()
      } catch (_: Throwable) {
        _uiState.update {
          it.copy(
            isLoadingProfileDetail = false,
            isTranslatingBrief = false,
            profileError = if (_uiState.value.profileCharacter == null) "دریافت اطلاعات شخصیت ناموفق بود" else null,
          )
        }
      }
    }
  }

  fun toggleFavorite(character: AiCharacterEntity) {
    viewModelScope.launch {
      val target = !character.isFavorite
      aiRepo.toggleFavorite(character.secretSceneId, target)
      _events.tryEmit(
        HushyarUiEvent.Toast(if (target) "به ذخیره‌شده‌ها اضافه شد" else "از ذخیره‌شده‌ها حذف شد"),
      )
    }
  }

  // --- Chat ---

  private fun clearChatObservers() {
    firstMessageJob?.cancel()
    chatObserveJob?.cancel()
    chatCharObserveJob?.cancel()
    chatEntityObserveJob?.cancel()
  }

  private fun openChatInternal(secretSceneId: String) {
    stopStreaming()
    clearChatObservers()
    _uiState.update {
      it.copy(
        activeChatId = secretSceneId,
        chatMessages = emptyList(),
        chatError = null,
        showEmptyReplyRetry = false,
        isLoadingFirstMessage = false,
        isTranslatingFirstMessage = false,
        streamingDisplayText = "",
        streamingRawBuffer = "",
        isWaitingFirstChunk = false,
        showOriginalMap = emptyMap(),
      )
    }

    chatCharObserveJob = viewModelScope.launch {
      aiRepo.observeCharacter(secretSceneId).collect { ch ->
        if (ch != null) _uiState.update { it.copy(activeChatCharacter = ch) }
      }
    }
    chatEntityObserveJob = viewModelScope.launch {
      aiRepo.observeChat(secretSceneId).collect { chat ->
        if (chat != null) _uiState.update { it.copy(activeChat = chat) }
      }
    }
    chatObserveJob = viewModelScope.launch {
      aiRepo.observeMessages(secretSceneId).collect { msgs ->
        _uiState.update { it.copy(chatMessages = msgs) }
      }
    }

    firstMessageJob = viewModelScope.launch {
      var character = aiRepo.getCharacter(secretSceneId)
        ?: _uiState.value.profileCharacter?.takeIf { it.secretSceneId == secretSceneId }
        ?: _uiState.value.feedCharacters.firstOrNull { it.secretSceneId == secretSceneId }
        ?: return@launch

      val chat = aiRepo.ensureChatExists(character)
      _uiState.update { it.copy(activeChat = chat, activeChatCharacter = character) }

      val existingMessages = aiRepo.dao.getActiveMessages(secretSceneId)
      if (existingMessages.isNotEmpty()) {
        return@launch
      }

      // Fetch detailguest if speechText is missing
      if (character.speechText.isNullOrBlank() && aiRepo.hasNetworkConnection()) {
        _uiState.update { it.copy(isLoadingFirstMessage = true) }
        try {
          character = aiRepo.refreshCharacterDetail(secretSceneId)
          _uiState.update { it.copy(activeChatCharacter = character) }
        } catch (_: HushyarTokenExpiredException) {
          aiRepo.handleTokenExpired()
          return@launch
        } catch (_: Throwable) {
          // Continue gracefully
        } finally {
          _uiState.update { it.copy(isLoadingFirstMessage = false) }
        }
      }

      val speechText = character.speechText?.trim().orEmpty()
      if (speechText.isEmpty()) return@launch

      val langRaw = HushyarTranslator.detectLang(speechText, fallbackLang = "en")
      aiRepo.dao.updateConversationLang(secretSceneId, langRaw)
      val settings = aiRepo.prefs.getSettings()
      val shouldTranslate = settings.translateEnabled && langRaw != "fa"

      val cachedSpeechFa = character.speechTextFa?.takeIf { it.isNotBlank() }
      val initialShown = if (shouldTranslate) cachedSpeechFa ?: "در حال ترجمه پیام اول..." else speechText
      val msgId = aiRepo.dao.insertMessage(
        AiMessageEntity(
          chatId = secretSceneId,
          role = "bot",
          textShown = initialShown,
          textRaw = speechText,
          langRaw = langRaw,
          createdAt = System.currentTimeMillis(),
          translationFailed = false,
        ),
      )
      aiRepo.dao.updateChatPreview(
        secretSceneId,
        (if (shouldTranslate && cachedSpeechFa != null) cachedSpeechFa else speechText).take(60),
        System.currentTimeMillis(),
      )

      if (shouldTranslate && cachedSpeechFa == null) {
        _uiState.update { it.copy(isTranslatingFirstMessage = true) }
        val tr = aiRepo.translateIncomingToFa(speechText, langRaw)
        aiRepo.dao.updateMessageContent(
          messageId = msgId,
          textShown = tr.text,
          textRaw = speechText,
          langRaw = langRaw,
          isIncomplete = false,
          translationFailed = tr.failed,
        )
        aiRepo.dao.updateChatPreview(secretSceneId, tr.text.take(60), System.currentTimeMillis())
        if (!tr.failed) {
          aiRepo.dao.updateSpeechTextFa(secretSceneId, tr.text)
        }
        _uiState.update { it.copy(isTranslatingFirstMessage = false) }
      }
    }
  }

  fun updateChatInput(text: String) {
    _uiState.update { it.copy(chatInput = text.take(PolyBuzzApiClient.MAX_SPEECH_LENGTH)) }
  }

  fun sendChatMessage(overrideText: String? = null, insertUserMessage: Boolean = true) {
    val chatId = _uiState.value.activeChatId ?: return
    if (_uiState.value.isStreaming) return
    val text = (overrideText ?: _uiState.value.chatInput).trim()
    if (text.isEmpty()) return

    if (!aiRepo.hasNetworkConnection()) {
      _uiState.update {
        it.copy(
          isOffline = true,
          chatError = "اتصال اینترنت برقرار نیست. متن شما حفظ شد.",
          chatInput = if (overrideText == null) text else it.chatInput,
        )
      }
      return
    }

    lastSentDraft = text
    // Clear input ONLY after sending starts
    if (overrideText == null) {
      _uiState.update { it.copy(chatInput = "", chatError = null, showEmptyReplyRetry = false) }
    } else {
      _uiState.update { it.copy(chatError = null, showEmptyReplyRetry = false) }
    }

    streamJob?.cancel()
    streamJob = viewModelScope.launch {
      val character = _uiState.value.activeChatCharacter ?: aiRepo.getCharacter(chatId)
      val chat = _uiState.value.activeChat ?: if (character != null) aiRepo.ensureChatExists(character) else null
      val settings = aiRepo.prefs.getSettings()
      val convLang = chat?.conversationLang ?: "en"

      var insertedUserMsgId: Long? = null
      val accumulated = StringBuilder()
      var cancelledByUser = false
      var streamFailed = false

      try {
        _uiState.update {
          it.copy(
            isStreaming = true,
            isWaitingFirstChunk = true,
            streamingRawBuffer = "",
            streamingDisplayText = "",
            isOffline = false,
            chatError = null,
          )
        }

        val outgoing = aiRepo.prepareOutgoingTranslation(convLang, text, settings)
        val now = System.currentTimeMillis()
        if (insertUserMessage) {
          insertedUserMsgId = aiRepo.dao.insertMessage(
            AiMessageEntity(
              chatId = chatId,
              role = "user",
              textShown = text,
              textRaw = text,
              textSent = outgoing.textSent,
              langRaw = HushyarTranslator.detectLang(text, fallbackLang = "fa"),
              createdAt = now,
              translationFailed = outgoing.translationFailed,
            ),
          )
          aiRepo.dao.updateChatPreview(chatId, text.take(60), now)
        } else {
          insertedUserMsgId = _uiState.value.chatMessages.lastOrNull { it.role == "user" }?.id
        }

        val styleId = character?.currentChatStyleId ?: 1
        aiRepo.sendMessageStream(
          secretSceneId = chatId,
          speechText = outgoing.textSent,
          currentChatStyleId = styleId,
        )
          .catch { e -> throw e }
          .collect { chunk ->
            if (chunk.isNotEmpty()) {
              accumulated.append(chunk)
              _uiState.update {
                it.copy(
                  isWaitingFirstChunk = false,
                  streamingRawBuffer = accumulated.toString(),
                  streamingDisplayText = accumulated.toString(),
                )
              }
            }
          }
      } catch (_: CancellationException) {
        cancelledByUser = true
      } catch (_: HushyarTokenExpiredException) {
        // Restore input draft if nothing was persisted yet
        if (insertedUserMsgId == null && overrideText == null) {
          _uiState.update { it.copy(chatInput = text) }
        }
        _uiState.update {
          it.copy(
            isStreaming = false,
            isWaitingFirstChunk = false,
            streamingRawBuffer = "",
            streamingDisplayText = "",
          )
        }
        aiRepo.handleTokenExpired()
        return@launch
      } catch (_: Throwable) {
        streamFailed = true
        if (insertedUserMsgId == null && overrideText == null) {
          _uiState.update { it.copy(chatInput = text) }
        }
      }

      val finalRaw = accumulated.toString().trim()
      if (finalRaw.isEmpty()) {
        _uiState.update {
          it.copy(
            isStreaming = false,
            isWaitingFirstChunk = false,
            streamingRawBuffer = "",
            streamingDisplayText = "",
            chatError =
              if (cancelledByUser) null
              else if (streamFailed) "دریافت پاسخ ناموفق بود. دوباره تلاش کنید"
              else "پاسخی دریافت نشد. دوباره تلاش کنید",
            showEmptyReplyRetry = !cancelledByUser,
          )
        }
        return@launch
      }

      val isIncomplete = cancelledByUser || streamFailed
      val langRaw = HushyarTranslator.detectLang(finalRaw, fallbackLang = convLang)
      aiRepo.dao.updateConversationLang(chatId, langRaw)

      val botNow = System.currentTimeMillis()
      val botMsgId = aiRepo.dao.insertMessage(
        AiMessageEntity(
          chatId = chatId,
          role = "bot",
          textShown = finalRaw,
          textRaw = finalRaw,
          langRaw = langRaw,
          isIncomplete = isIncomplete,
          createdAt = botNow,
        ),
      )
      aiRepo.dao.updateChatPreview(chatId, finalRaw.take(60), botNow)

      val settingsAfter = aiRepo.prefs.getSettings()
      if (settingsAfter.translateEnabled && langRaw != "fa") {
        _uiState.update {
          it.copy(
            isStreaming = false,
            isWaitingFirstChunk = false,
            isTranslatingReply = true,
            streamingRawBuffer = "",
            streamingDisplayText = "",
          )
        }
        val tr = aiRepo.translateIncomingToFa(finalRaw, langRaw)
        aiRepo.dao.updateMessageContent(
          messageId = botMsgId,
          textShown = tr.text,
          textRaw = finalRaw,
          langRaw = langRaw,
          isIncomplete = isIncomplete,
          translationFailed = tr.failed,
        )
        aiRepo.dao.updateChatPreview(chatId, tr.text.take(60), System.currentTimeMillis())
        _uiState.update { it.copy(isTranslatingReply = false) }
      } else {
        _uiState.update {
          it.copy(
            isStreaming = false,
            isWaitingFirstChunk = false,
            streamingRawBuffer = "",
            streamingDisplayText = "",
          )
        }
      }
    }
  }

  fun stopStreaming() {
    streamJob?.cancel()
    streamJob = null
  }

  fun retryEmptyReply() {
    val lastUser = _uiState.value.chatMessages.lastOrNull { it.role == "user" }?.textShown
    if (lastUser != null) {
      sendChatMessage(overrideText = lastUser, insertUserMessage = false)
    } else {
      val draft = lastSentDraft ?: return
      sendChatMessage(overrideText = draft, insertUserMessage = true)
    }
  }

  fun regenerateLastBotReply() {
    val chatId = _uiState.value.activeChatId ?: return
    if (_uiState.value.isStreaming) return
    val msgs = _uiState.value.chatMessages
    val lastBot = msgs.lastOrNull() ?: return
    if (lastBot.role != "bot") return
    val prevUser = msgs.dropLast(1).lastOrNull { it.role == "user" } ?: return
    viewModelScope.launch {
      aiRepo.dao.softDeleteMessagePaired(chatId, lastBot.id)
      sendChatMessage(overrideText = prevUser.textShown, insertUserMessage = false)
    }
  }

  fun toggleOriginalForMessage(messageId: Long) {
    val defaultShowOrig = _uiState.value.settings.showOriginalDefault
    val cur = _uiState.value.showOriginalMap[messageId] ?: defaultShowOrig
    _uiState.update {
      it.copy(showOriginalMap = it.showOriginalMap + (messageId to !cur))
    }
  }

  fun retryTranslationForMessage(message: AiMessageEntity) {
    val raw = message.textRaw?.takeIf { it.isNotBlank() } ?: return
    val chatId = message.chatId
    viewModelScope.launch {
      val langRaw = message.langRaw ?: HushyarTranslator.detectLang(raw, fallbackLang = "en")
      val tr = aiRepo.translateIncomingToFa(raw, langRaw)
      aiRepo.dao.updateMessageContent(
        messageId = message.id,
        textShown = tr.text,
        textRaw = raw,
        langRaw = langRaw,
        isIncomplete = message.isIncomplete,
        translationFailed = tr.failed,
      )
      if (!tr.failed) {
        _events.tryEmit(HushyarUiEvent.Toast("ترجمه به‌روزرسانی شد"))
        val msgs = aiRepo.dao.getActiveMessages(chatId)
        if (msgs.firstOrNull()?.id == message.id) {
          aiRepo.dao.updateSpeechTextFa(chatId, tr.text)
        }
        if (msgs.lastOrNull()?.id == message.id) {
          aiRepo.dao.updateChatPreview(chatId, tr.text.take(60), System.currentTimeMillis())
        }
      } else {
        _events.tryEmit(HushyarUiEvent.Toast("ترجمه در دسترس نیست"))
      }
    }
  }

  fun deleteMessagePaired(messageId: Long) {
    val chatId = _uiState.value.activeChatId ?: return
    viewModelScope.launch {
      val count = aiRepo.dao.softDeleteMessagePaired(chatId, messageId)
      if (count > 0) {
        _events.tryEmit(
          HushyarUiEvent.Toast(if (count > 1) "پیام و پاسخ مرتبط حذف شدند" else "پیام حذف شد"),
        )
      }
    }
  }

  fun deleteChatPreservingCharacter(chatId: String, navigateBackIfCurrent: Boolean = false) {
    viewModelScope.launch {
      if (_uiState.value.activeChatId == chatId) {
        stopStreaming()
      }
      aiRepo.dao.deleteChatPreservingCharacter(chatId)
      _events.tryEmit(HushyarUiEvent.Toast("گفتگو حذف شد"))
      if (navigateBackIfCurrent && _uiState.value.activeChatId == chatId) {
        popBack()
      }
    }
  }

  fun clearAllChatsPreservingCharacters() {
    viewModelScope.launch {
      stopStreaming()
      aiRepo.dao.deleteAllChatsPreservingCharacters()
      _events.tryEmit(HushyarUiEvent.Toast("همه گفتگوها پاک شدند (ذخیره‌شده‌ها حفظ شدند)"))
    }
  }

  // --- Settings ---

  fun setTranslateEnabled(enabled: Boolean) {
    viewModelScope.launch { aiRepo.prefs.setTranslateEnabled(enabled) }
  }

  fun setLangMode(mode: AiLangMode) {
    viewModelScope.launch { aiRepo.prefs.setLangMode(mode) }
  }

  fun setShowOriginalDefault(showOriginal: Boolean) {
    viewModelScope.launch {
      aiRepo.prefs.setShowOriginalDefault(showOriginal)
      _uiState.update { it.copy(showOriginalMap = emptyMap()) }
    }
  }

  fun exportChat(chatId: String) {
    viewModelScope.launch {
      val uri = aiRepo.exportChatToTxt(chatId)
      if (uri != null) {
        _events.tryEmit(HushyarUiEvent.ShareTextFile(uri, "خروجی گفتگو"))
      } else {
        _events.tryEmit(HushyarUiEvent.Toast("ساخت فایل خروجی ناموفق بود"))
      }
    }
  }

  fun exportAllChats() {
    viewModelScope.launch {
      val uri = aiRepo.exportAllChatsToTxt()
      if (uri != null) {
        _events.tryEmit(HushyarUiEvent.ShareTextFile(uri, "خروجی همه گفتگوهای هوشیار"))
      } else {
        _events.tryEmit(HushyarUiEvent.Toast("ساخت فایل خروجی ناموفق بود"))
      }
    }
  }

  fun showToast(message: String) {
    _events.tryEmit(HushyarUiEvent.Toast(message))
  }

  companion object {
    private const val GATE_CACHE_TTL_MS = 5L * 60L * 1000L
  }

  class Factory(
    private val cardinalRepo: CardinalRepository,
    private val aiRepo: HushyarAiRepository,
    private val initialHasRedBadge: Boolean,
    private val initialRedBadgeDays: Int,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return HushyarAiViewModel(
        cardinalRepo = cardinalRepo,
        aiRepo = aiRepo,
        initialHasRedBadge = initialHasRedBadge,
        initialRedBadgeDays = initialRedBadgeDays,
      ) as T
    }
  }
}
