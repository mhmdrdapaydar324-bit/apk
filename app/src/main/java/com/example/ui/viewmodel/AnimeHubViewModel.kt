package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.anime.AnimeSiteHelpers
import com.example.data.anime.OnDeviceAnimeEngine
import com.example.data.anime.SharedAnimeCard
import com.example.data.model.AnimeBookmarkDto
import com.example.data.model.AnimeBookmarkToggleRequest
import com.example.data.model.AnimeCardItem
import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeSiteDto
import com.example.data.model.AnimeStreamLink
import com.example.data.model.isPlayableVideo
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class AnimeHubTab { BROWSE, BOOKMARKS }
enum class AnimeBrowseMode { SHOWCASE, GRID }

data class AnimeHubUiState(
  val isCheckingAccess: Boolean = true,
  val hasAccess: Boolean = false,
  val remainingDays: Int = 0,
  val expiresAt: String? = null,
  val lockMessage: String? = null,
  val accessCheckError: String? = null,
  val activeTab: AnimeHubTab = AnimeHubTab.BROWSE,
  val browseMode: AnimeBrowseMode = AnimeBrowseMode.SHOWCASE,
  val sites: List<AnimeSiteDto> = emptyList(),
  val selectedSiteKey: String = "",
  val selectedGenreKey: String = "all",
  val items: List<AnimeCardItem> = emptyList(),
  val popularItems: List<AnimeCardItem> = emptyList(),
  val currentPage: Int = 1,
  val hasNextPage: Boolean = false,
  val isLoadingItems: Boolean = false,
  val errorMessage: String? = null,
  val searchQuery: String = "",
  val activeSearchQuery: String = "",
  val isSearchMode: Boolean = false,
  val searchAllSites: Boolean = false,
  val bookmarks: List<AnimeBookmarkDto> = emptyList(),
  val bookmarkedUrls: Set<String> = emptySet(),
  val isLoadingBookmarks: Boolean = false,
  val isDetailOpen: Boolean = false,
  val detailSiteKey: String = "",
  val detailUrl: String = "",
  val detailFallbackTitle: String = "",
  val detailFallbackPoster: String? = null,
  val selectedDetail: AnimeDetailResult? = null,
  val isLoadingDetail: Boolean = false,
  val detailError: String? = null,
  val selectedSeason: Int = 1,
  val selectedQualityFilter: String = "all",
  val extractingDirUrls: Set<String> = emptySet(),
  val activePlayerStream: AnimeStreamLink? = null,
  val activePlayerGuestKeys: Map<Int, ByteArray> = emptyMap(),
  val activePlayerAccess: String = "full",
  val activePlayerWatchUrl: String = "",
  val activeWebViewStream: AnimeStreamLink? = null,
  val keyProtectedNinjaInfo: KeyProtectedNinjaInfo? = null,
  val isResolvingStream: Boolean = false,
  val statusMessage: String? = null,
)

data class KeyProtectedNinjaInfo(
  val stream: AnimeStreamLink,
  val animeTitle: String,
  val subtitleUrl: String,
  val watchUrl: String,
  val keyProtected: Boolean,
  val m3u8Url: String = "",
  val isDownloadMode: Boolean = false,
)

class AnimeHubViewModel(
  private val repo: CardinalRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AnimeHubUiState())
  val uiState: StateFlow<AnimeHubUiState> = _uiState.asStateFlow()

  private var listJob: Job? = null
  private var detailJob: Job? = null
  private var bootJob: Job? = null
  private var listReqSeq: Long = 0L
  private var detailReqSeq: Long = 0L
  private var lastMetaSyncMs: Long = 0L
  private var bootFinished: Boolean = false

  init {
    boot()
  }

  companion object {
    private const val META_CACHE_TTL_MS = 5L * 60L * 1000L

    private val MIRROR_FAMILY_PATTERNS: List<Pair<Regex, String>> = listOf(
      Regex("""(?:f2mtv|f2mn|f2medi|f2mb|myf2ms|my-f2m|f2mhd|film2med|film2media|myf2mi|tejaratban|mihanafzar|fardabin|kovir|dadenegar)""", RegexOption.IGNORE_CASE) to "f2mtv",
      Regex("""(?:anime-ninja|ninjaotaku)""", RegexOption.IGNORE_CASE) to "anime_ninja",
      Regex("""animster""", RegexOption.IGNORE_CASE) to "animster",
      Regex("""animenub""", RegexOption.IGNORE_CASE) to "animenub",
      Regex("""animex""", RegexOption.IGNORE_CASE) to "animex",
      Regex("""zardfilm""", RegexOption.IGNORE_CASE) to "zardfilm",
      Regex("""hexdl""", RegexOption.IGNORE_CASE) to "hexdl",
    )
    private val TITLE_PARENS_REGEX = Regex("""\(.*?\)""")
    private val TITLE_TAIL_REGEX = Regex("""[•|—–].*$""")

    private fun extractHost(rawUrl: String): String {
      return runCatching {
        java.net.URI(rawUrl.trim()).host.orEmpty().lowercase().removePrefix("www.")
      }.getOrDefault("")
    }

    private fun extractOrigin(rawUrl: String): String {
      return runCatching {
        val u = java.net.URI(rawUrl.trim())
        if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) "${u.scheme}://${u.host}" else ""
      }.getOrDefault("")
    }

    internal fun inferSiteKeyFromHost(host: String): String {
      if (host.isBlank()) return ""
      for ((re, key) in MIRROR_FAMILY_PATTERNS) {
        if (re.containsMatchIn(host)) return key
      }
      return ""
    }

    /**
     * 4-step resilient site resolver so shared anime cards (including mirror domains
     * or different casing from web) NEVER silently drop when tapped in chat.
     */
    fun resolveSiteForCard(
      sites: List<AnimeSiteDto>,
      siteKey: String,
      url: String,
      siteName: String = "",
    ): AnimeSiteDto {
      val cleanKey = siteKey.trim()
      // 1. Exact case-insensitive siteKey match
      if (cleanKey.isNotBlank()) {
        sites.firstOrNull { it.siteKey.equals(cleanKey, ignoreCase = true) }?.let { return it }
      }
      val urlHost = extractHost(url)
      // 2. Hostname match (ignoring leading www.)
      if (urlHost.isNotBlank()) {
        sites.firstOrNull { extractHost(it.baseUrl) == urlHost }?.let { return it }
      }
      // 3. Mirror/family hostname match
      val inferredKey = inferSiteKeyFromHost(urlHost)
      if (inferredKey.isNotBlank()) {
        sites.firstOrNull { it.siteKey.equals(inferredKey, ignoreCase = true) }?.let { return it }
      }
      // 4. Last-resort synthetic AnimeSiteDto built from the card URL
      val origin = extractOrigin(url).ifBlank { url.trimEnd('/') }
      return AnimeSiteDto(
        id = -1,
        siteKey = inferredKey.ifBlank { cleanKey.ifBlank { "custom" } },
        name = siteName.ifBlank { urlHost.ifBlank { "منبع انیمه" } },
        domain = urlHost,
        baseUrl = origin,
      )
    }

    internal fun shouldWaitForPendingSharedCard(state: AnimeHubUiState, bootFinished: Boolean): Boolean {
      if (state.isCheckingAccess) return true
      if (state.hasAccess && state.sites.isEmpty() && !bootFinished) return true
      return false
    }
  }

  private fun isRedBadgeDenied(err: ApiResult.Error): Boolean =
    err.httpCode == 403 && err.errorCode.equals("RED_BADGE_REQUIRED", ignoreCase = true)

  private fun currentSite(siteKey: String = _uiState.value.selectedSiteKey): AnimeSiteDto? =
    _uiState.value.sites.firstOrNull { it.siteKey == siteKey }

  private fun handleRedBadgeDenied(err: ApiResult.Error) {
    listJob?.cancel()
    detailJob?.cancel()
    _uiState.update {
      it.copy(
        isCheckingAccess = false,
        hasAccess = false,
        lockMessage = err.message.ifBlank { "بخش خانه ویژه دارندگان اشتراک تیک قرمز کاردینال است." },
        isLoadingItems = false,
        isLoadingDetail = false,
        isDetailOpen = false,
        selectedDetail = null,
        activePlayerStream = null,
        activeWebViewStream = null,
      )
    }
  }

  fun boot(forceRefresh: Boolean = false) {
    val cur = _uiState.value
    if (!forceRefresh &&
      cur.hasAccess &&
      cur.sites.isNotEmpty() &&
      lastMetaSyncMs > 0L &&
      System.currentTimeMillis() - lastMetaSyncMs < META_CACHE_TTL_MS
    ) {
      if (cur.isCheckingAccess) _uiState.update { it.copy(isCheckingAccess = false) }
      consumePendingSharedAnime()
      return
    }
    bootJob?.cancel()
    bootJob = viewModelScope.launch {
      if (forceRefresh) OnDeviceAnimeEngine.clearCache()
      _uiState.update {
        it.copy(
          isCheckingAccess = true,
          accessCheckError = null,
          errorMessage = null,
        )
      }
      // ONLY lightweight server calls: anime/access, anime/sites, anime/bookmarks
      when (val accessRes = repo.getAnimeAccess()) {
        is ApiResult.Error -> {
          bootFinished = true
          if (isRedBadgeDenied(accessRes)) handleRedBadgeDenied(accessRes)
          else _uiState.update {
            it.copy(
              isCheckingAccess = false,
              hasAccess = false,
              accessCheckError = accessRes.message,
            )
          }
          return@launch
        }
        is ApiResult.Success -> {
          val access = accessRes.data
          val allowed = access.hasAccess || access.isPremiumRed || access.canAccessAnimeHome
          val days =
            if (access.redBadgeRemainingDays > 0) access.redBadgeRemainingDays
            else Formatters.formatRemainingDays(access.redBadgeExpiresAt) ?: 0
          if (!allowed) {
            bootFinished = true
            _uiState.update {
              it.copy(
                isCheckingAccess = false,
                hasAccess = false,
                remainingDays = 0,
                expiresAt = access.redBadgeExpiresAt,
                lockMessage = access.lockMessage,
              )
            }
            return@launch
          }
          _uiState.update {
            it.copy(
              hasAccess = true,
              remainingDays = days.coerceAtLeast(0),
              expiresAt = access.redBadgeExpiresAt,
              lockMessage = null,
            )
          }

          val sitesDeferred = async { repo.getAnimeSites() }
          val bookmarksDeferred = async { repo.getAnimeBookmarks() }
          val sitesRes = sitesDeferred.await()
          val bookmarksRes = bookmarksDeferred.await()

          if (bookmarksRes is ApiResult.Success) {
            val bm = bookmarksRes.data.bookmarks
            _uiState.update {
              it.copy(
                bookmarks = bm,
                bookmarkedUrls = bm.map { b -> b.url }.toSet(),
              )
            }
          } else if (bookmarksRes is ApiResult.Error && isRedBadgeDenied(bookmarksRes)) {
            bootFinished = true
            handleRedBadgeDenied(bookmarksRes)
            return@launch
          }

          when (sitesRes) {
            is ApiResult.Error -> {
              bootFinished = true
              if (isRedBadgeDenied(sitesRes)) handleRedBadgeDenied(sitesRes)
              else {
                _uiState.update {
                  it.copy(
                    isCheckingAccess = false,
                    errorMessage = sitesRes.message,
                  )
                }
                consumePendingSharedAnime()
              }
            }
            is ApiResult.Success -> {
              // Strictly filter out MovieToon even if returned by an older backend
              val filteredSites = sitesRes.data.sites
                .filter { !it.siteKey.equals("movietoon", ignoreCase = true) }
                .sortedBy { it.sortOrder }
              val curKey = _uiState.value.selectedSiteKey
              val nextKey = filteredSites.firstOrNull { it.siteKey == curKey }?.siteKey
                ?: filteredSites.firstOrNull()?.siteKey.orEmpty()
              val updatedDays =
                if (sitesRes.data.redBadgeRemainingDays > 0) sitesRes.data.redBadgeRemainingDays
                else days
              lastMetaSyncMs = System.currentTimeMillis()
              bootFinished = true
              _uiState.update {
                it.copy(
                  isCheckingAccess = false,
                  sites = filteredSites,
                  selectedSiteKey = nextKey,
                  remainingDays = updatedDays,
                  expiresAt = sitesRes.data.redBadgeExpiresAt ?: it.expiresAt,
                )
              }
              // Immediately open any pending shared anime card now that sites are ready!
              consumePendingSharedAnime()
              val siteObj = filteredSites.firstOrNull { it.siteKey == nextKey }
              if (siteObj != null) {
                loadSiteContent(siteObj, genreKey = "all", page = 1, mode = AnimeBrowseMode.SHOWCASE, forceRefresh = forceRefresh)
              } else {
                _uiState.update {
                  it.copy(
                    items = emptyList(),
                    hasNextPage = false,
                    isLoadingItems = false,
                    errorMessage = "در حال حاضر هیچ سایت فعالی روی سرور تنظیم نشده است.",
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  fun setTab(tab: AnimeHubTab) {
    _uiState.update { it.copy(activeTab = tab) }
    if (tab == AnimeHubTab.BOOKMARKS) {
      refreshBookmarks()
    }
  }

  fun selectSite(siteKey: String) {
    val siteObj = currentSite(siteKey) ?: return
    _uiState.update {
      it.copy(
        activeTab = AnimeHubTab.BROWSE,
        selectedSiteKey = siteKey,
        selectedGenreKey = "all",
        browseMode = AnimeBrowseMode.SHOWCASE,
        isSearchMode = false,
        activeSearchQuery = "",
        errorMessage = null,
      )
    }
    loadSiteContent(siteObj, genreKey = "all", page = 1, mode = AnimeBrowseMode.SHOWCASE)
  }

  fun selectGenre(genreKey: String) {
    val siteObj = currentSite() ?: return
    val nextMode = if (genreKey == "all") AnimeBrowseMode.SHOWCASE else AnimeBrowseMode.GRID
    _uiState.update {
      it.copy(
        activeTab = AnimeHubTab.BROWSE,
        selectedGenreKey = genreKey,
        browseMode = nextMode,
        isSearchMode = false,
        activeSearchQuery = "",
        errorMessage = null,
      )
    }
    loadSiteContent(siteObj, genreKey = genreKey, page = 1, mode = nextMode)
  }

  fun openGridAll(genreKey: String = _uiState.value.selectedGenreKey) {
    val siteObj = currentSite() ?: return
    _uiState.update {
      it.copy(
        activeTab = AnimeHubTab.BROWSE,
        selectedGenreKey = genreKey,
        browseMode = AnimeBrowseMode.GRID,
        isSearchMode = false,
        errorMessage = null,
      )
    }
    if (_uiState.value.items.isEmpty() || _uiState.value.selectedGenreKey != genreKey) {
      loadSiteContent(siteObj, genreKey = genreKey, page = 1, mode = AnimeBrowseMode.GRID)
    }
  }

  fun backToShowcase() {
    val siteObj = currentSite() ?: return
    _uiState.update {
      it.copy(
        browseMode = AnimeBrowseMode.SHOWCASE,
        selectedGenreKey = "all",
        isSearchMode = false,
        activeSearchQuery = "",
        searchQuery = "",
        errorMessage = null,
      )
    }
    loadSiteContent(siteObj, genreKey = "all", page = 1, mode = AnimeBrowseMode.SHOWCASE)
  }

  fun updateSearchQuery(q: String) {
    _uiState.update { it.copy(searchQuery = q) }
  }

  fun toggleSearchAllSites(allSites: Boolean) {
    _uiState.update { it.copy(searchAllSites = allSites) }
    val q = _uiState.value.activeSearchQuery.ifBlank { _uiState.value.searchQuery }.trim()
    if (_uiState.value.isSearchMode && q.length >= 2) {
      submitSearch(q)
    }
  }

  fun submitSearch(queryOverride: String? = null, page: Int = 1) {
    val q = (queryOverride ?: _uiState.value.searchQuery).trim()
    if (q.length < 2) {
      _uiState.update { it.copy(statusMessage = "حداقل ۲ حرف برای جست‌وجو وارد کنید.") }
      return
    }
    listJob?.cancel()
    val reqId = ++listReqSeq
    _uiState.update {
      it.copy(
        activeTab = AnimeHubTab.BROWSE,
        browseMode = AnimeBrowseMode.GRID,
        searchQuery = q,
        activeSearchQuery = q,
        isSearchMode = true,
        isLoadingItems = true,
        errorMessage = null,
        items = emptyList(),
        currentPage = page,
      )
    }
    listJob = viewModelScope.launch {
      val state = _uiState.value
      val res =
        if (state.searchAllSites) {
          OnDeviceAnimeEngine.searchAllSites(state.sites, q, page)
        } else {
          val siteObj = currentSite() ?: return@launch
          OnDeviceAnimeEngine.searchSite(siteObj, q, page)
        }
      if (reqId != listReqSeq) return@launch
      val bookmarked = _uiState.value.bookmarkedUrls
      val mapped = res.items.map { it.copy(isBookmarked = it.url in bookmarked) }
      _uiState.update {
        it.copy(
          isLoadingItems = false,
          items = mapped,
          currentPage = res.page,
          hasNextPage = res.hasNext,
          errorMessage = res.error,
        )
      }
    }
  }

  fun clearSearch() {
    backToShowcase()
  }

  fun prevPage() {
    val state = _uiState.value
    if (state.isLoadingItems || state.currentPage <= 1) return
    val target = state.currentPage - 1
    if (state.isSearchMode) {
      submitSearch(state.activeSearchQuery, page = target)
    } else {
      currentSite()?.let {
        loadSiteContent(it, state.selectedGenreKey, target, AnimeBrowseMode.GRID)
      }
    }
  }

  fun nextPage() {
    val state = _uiState.value
    if (state.isLoadingItems || !state.hasNextPage) return
    val target = state.currentPage + 1
    if (state.isSearchMode) {
      submitSearch(state.activeSearchQuery, page = target)
    } else {
      currentSite()?.let {
        loadSiteContent(it, state.selectedGenreKey, target, AnimeBrowseMode.GRID)
      }
    }
  }

  fun refreshCurrent() {
    val state = _uiState.value
    if (!state.hasAccess) {
      boot(forceRefresh = true)
      return
    }
    when {
      state.activeTab == AnimeHubTab.BOOKMARKS -> refreshBookmarks()
      state.isSearchMode -> submitSearch(state.activeSearchQuery, page = state.currentPage)
      else -> {
        val siteObj = currentSite() ?: return
        loadSiteContent(siteObj, state.selectedGenreKey, state.currentPage, state.browseMode, forceRefresh = true)
      }
    }
  }

  private fun loadSiteContent(
    site: AnimeSiteDto,
    genreKey: String,
    page: Int,
    mode: AnimeBrowseMode,
    forceRefresh: Boolean = false,
  ) {
    listJob?.cancel()
    val reqId = ++listReqSeq
    _uiState.update {
      it.copy(
        isLoadingItems = true,
        errorMessage = null,
        items = emptyList(),
        currentPage = page,
      )
    }
    listJob = viewModelScope.launch {
      val mainRes = OnDeviceAnimeEngine.fetchList(site, page, genreKey, forceRefresh)
      if (reqId != listReqSeq) return@launch
      val popularList =
        if (mode == AnimeBrowseMode.SHOWCASE && page == 1 && genreKey == "all") {
          val popGenre = if (site.siteKey.equals("anime_ninja", true)) "popular" else "action"
          val popRes = OnDeviceAnimeEngine.fetchList(site, page = 1, genreKey = popGenre, forceRefresh = forceRefresh)
          popRes.items.take(12)
        } else {
          emptyList()
        }
      if (reqId != listReqSeq) return@launch
      val bookmarked = _uiState.value.bookmarkedUrls
      val mappedMain = mainRes.items.map { it.copy(isBookmarked = it.url in bookmarked) }
      val mappedPop = popularList.map { it.copy(isBookmarked = it.url in bookmarked) }
      _uiState.update {
        it.copy(
          isLoadingItems = false,
          items = mappedMain,
          popularItems = if (mode == AnimeBrowseMode.SHOWCASE) mappedPop else it.popularItems,
          currentPage = mainRes.page,
          hasNextPage = mainRes.hasNext,
          errorMessage = mainRes.error,
        )
      }
    }
  }

  fun refreshBookmarks() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingBookmarks = true) }
      when (val res = repo.getAnimeBookmarks()) {
        is ApiResult.Error -> {
          if (isRedBadgeDenied(res)) handleRedBadgeDenied(res)
          else _uiState.update { it.copy(isLoadingBookmarks = false, statusMessage = res.message) }
        }
        is ApiResult.Success -> {
          val list = res.data.bookmarks
          val urlSet = list.map { it.url }.toSet()
          _uiState.update { cur ->
            cur.copy(
              isLoadingBookmarks = false,
              bookmarks = list,
              bookmarkedUrls = urlSet,
              items = cur.items.map { it.copy(isBookmarked = it.url in urlSet) },
              popularItems = cur.popularItems.map { it.copy(isBookmarked = it.url in urlSet) },
              selectedDetail = cur.selectedDetail?.let { it.copy(isBookmarked = it.url in urlSet) },
            )
          }
        }
      }
    }
  }

  fun toggleBookmark(
    siteKey: String,
    siteName: String,
    url: String,
    title: String,
    poster: String?,
    metaText: String? = null,
  ) {
    if (url.isBlank() || siteKey.isBlank()) return
    val prevBookmarks = _uiState.value.bookmarks
    val prevUrls = _uiState.value.bookmarkedUrls
    val currentlyBookmarked = url in prevUrls
    val nextBookmarked = !currentlyBookmarked

    val optimisticUrls = if (nextBookmarked) prevUrls + url else prevUrls - url
    val optimisticBookmarks =
      if (nextBookmarked) {
        val temp = AnimeBookmarkDto(
          id = -System.currentTimeMillis(),
          siteKey = siteKey,
          siteName = siteName,
          url = url,
          title = title,
          poster = poster,
          metaText = metaText,
          isBookmarked = true,
        )
        listOf(temp) + prevBookmarks.filterNot { it.url == url }
      } else {
        prevBookmarks.filterNot { it.url == url }
      }

    _uiState.update { cur ->
      cur.copy(
        bookmarks = optimisticBookmarks,
        bookmarkedUrls = optimisticUrls,
        items = cur.items.map { if (it.url == url) it.copy(isBookmarked = nextBookmarked) else it },
        popularItems = cur.popularItems.map { if (it.url == url) it.copy(isBookmarked = nextBookmarked) else it },
        selectedDetail = cur.selectedDetail?.let {
          if (it.url == url) it.copy(isBookmarked = nextBookmarked) else it
        },
      )
    }

    viewModelScope.launch {
      val req = AnimeBookmarkToggleRequest(
        siteKey = siteKey,
        url = url,
        title = title,
        poster = poster,
        metaText = metaText,
      )
      when (val res = repo.toggleAnimeBookmark(req)) {
        is ApiResult.Error -> {
          if (isRedBadgeDenied(res)) handleRedBadgeDenied(res)
          else _uiState.update { cur ->
            cur.copy(
              bookmarks = prevBookmarks,
              bookmarkedUrls = prevUrls,
              items = cur.items.map { if (it.url == url) it.copy(isBookmarked = currentlyBookmarked) else it },
              popularItems = cur.popularItems.map { if (it.url == url) it.copy(isBookmarked = currentlyBookmarked) else it },
              selectedDetail = cur.selectedDetail?.let {
                if (it.url == url) it.copy(isBookmarked = currentlyBookmarked) else it
              },
              statusMessage = res.message,
            )
          }
        }
        is ApiResult.Success -> {
          val srv = res.data.bookmarked
          val srvId = res.data.id
          _uiState.update { cur ->
            val finalUrls = if (srv) cur.bookmarkedUrls + url else cur.bookmarkedUrls - url
            val finalBm = if (srv) {
              cur.bookmarks.map { if (it.url == url && srvId != null) it.copy(id = srvId) else it }
            } else {
              cur.bookmarks.filterNot { it.url == url }
            }
            cur.copy(
              bookmarks = finalBm,
              bookmarkedUrls = finalUrls,
              items = cur.items.map { if (it.url == url) it.copy(isBookmarked = srv) else it },
              popularItems = cur.popularItems.map { if (it.url == url) it.copy(isBookmarked = srv) else it },
              selectedDetail = cur.selectedDetail?.let { if (it.url == url) it.copy(isBookmarked = srv) else it },
              statusMessage = if (srv) "به علاقه‌مندی‌ها اضافه شد." else "از علاقه‌مندی‌ها حذف شد.",
            )
          }
        }
      }
    }
  }

  fun openDetail(
    siteKey: String,
    url: String,
    fallbackTitle: String = "",
    fallbackPoster: String? = null,
    forceRefresh: Boolean = false,
    siteOverride: AnimeSiteDto? = null,
  ) {
    if (url.isBlank()) return
    val siteObj = siteOverride ?: resolveSiteForCard(_uiState.value.sites, siteKey, url)
    detailJob?.cancel()
    val reqId = ++detailReqSeq
    _uiState.update {
      it.copy(
        isDetailOpen = true,
        detailSiteKey = siteObj.siteKey,
        detailUrl = url,
        detailFallbackTitle = fallbackTitle,
        detailFallbackPoster = fallbackPoster,
        selectedDetail = if (forceRefresh && it.selectedDetail?.url == url) it.selectedDetail else null,
        isLoadingDetail = true,
        detailError = null,
        selectedQualityFilter = "all",
      )
    }
    detailJob = viewModelScope.launch {
      val res = OnDeviceAnimeEngine.fetchDetail(siteObj, url, forceRefresh)
      if (reqId != detailReqSeq) return@launch
      res.fold(
        onSuccess = { detail ->
          val isBm = detail.url in _uiState.value.bookmarkedUrls
          val firstSeason = detail.seasons.firstOrNull()?.season ?: 1
          val effectiveTitle = detail.title
            .takeIf { it.isNotBlank() && !it.equals(detail.siteName, ignoreCase = true) }
            ?: fallbackTitle.ifBlank { AnimeSiteHelpers.titleFromUrlSlug(detail.url) }
          val looksLikeLogo = detail.poster.contains("logo", ignoreCase = true) ||
            detail.poster.contains("favicon", ignoreCase = true) ||
            detail.poster.contains("icon-", ignoreCase = true)
          // Preserve portrait list poster for Anime-Ninja when detail og:image is a wide /banner/ image,
          // and for F2MTV when detail poster is blank or a generic site logo.
          val effectivePoster = when {
            detail.siteKey.equals("anime_ninja", ignoreCase = true) &&
              detail.poster.contains("/banner/", ignoreCase = true) &&
              !fallbackPoster.isNullOrBlank() -> fallbackPoster
            detail.siteKey.equals("f2mtv", ignoreCase = true) &&
              (detail.poster.isBlank() || looksLikeLogo) &&
              !fallbackPoster.isNullOrBlank() -> fallbackPoster
            else -> detail.poster.ifBlank { fallbackPoster.orEmpty() }
          }
          _uiState.update {
            it.copy(
              isLoadingDetail = false,
              selectedDetail = detail.copy(
                title = effectiveTitle,
                poster = effectivePoster,
                isBookmarked = isBm,
              ),
              selectedSeason = firstSeason,
              detailError = null,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isLoadingDetail = false,
              detailError = err.message ?: "بارگذاری جزئیات ناموفق بود.",
            )
          }
        },
      )
    }
  }

  fun openEpisodeGroup(groupUrl: String) {
    val state = _uiState.value
    openDetail(
      siteKey = state.detailSiteKey,
      url = groupUrl,
      fallbackTitle = state.selectedDetail?.title ?: state.detailFallbackTitle,
      fallbackPoster = state.selectedDetail?.poster ?: state.detailFallbackPoster,
      forceRefresh = false,
    )
  }

  fun extractAnimexDir(dirLink: AnimeDownloadLink) {
    if (!dirLink.isDir || dirLink.url in _uiState.value.extractingDirUrls) return
    _uiState.update { it.copy(extractingDirUrls = it.extractingDirUrls + dirLink.url) }
    viewModelScope.launch {
      val extracted = OnDeviceAnimeEngine.fetchAnimexDirectory(dirLink.url, dirLink.season, dirLink.quality)
      _uiState.update { cur ->
        val nextSet = cur.extractingDirUrls - dirLink.url
        val detail = cur.selectedDetail
        if (detail != null && extracted.isNotEmpty()) {
          val dirKey = AnimeSiteHelpers.canonicalAnimexKey(dirLink.url)
          val remaining = detail.downloads.filterNot {
            it.isDir && AnimeSiteHelpers.canonicalAnimexKey(it.url) == dirKey
          }
          val mergedDl = (remaining + extracted)
            .distinctBy { AnimeSiteHelpers.canonicalAnimexKey(it.url) }
          val rebuilt = AnimeSiteHelpers.buildSeasonBuckets(mergedDl, emptyList())
          cur.copy(
            extractingDirUrls = nextSet,
            selectedDetail = detail.copy(downloads = mergedDl, streams = emptyList(), seasons = rebuilt),
            statusMessage = "${Formatters.formatInt(extracted.size)} فایل جدید استخراج شد.",
          )
        } else {
          cur.copy(
            extractingDirUrls = nextSet,
            statusMessage = "فایلی در این پوشه یافت نشد؛ می‌توانید آن را در مرورگر باز کنید.",
          )
        }
      }
    }
  }

  fun extractAllAnimexDirsAndCallback(onExtracted: (List<String>) -> Unit) {
    val detail = _uiState.value.selectedDetail ?: return
    val dirs = detail.downloads.filter { it.isDir }
    if (dirs.isEmpty()) {
      onExtracted(detail.downloads.filter { !it.isDir }.map { it.url }.distinct())
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(extractingDirUrls = it.extractingDirUrls + dirs.map { d -> d.url }) }
      val allExtracted = mutableListOf<AnimeDownloadLink>()
      val expandedKeys = mutableSetOf<String>()
      for (dir in dirs) {
        val files = OnDeviceAnimeEngine.fetchAnimexDirectory(dir.url, dir.season, dir.quality)
        if (files.isNotEmpty()) {
          expandedKeys.add(AnimeSiteHelpers.canonicalAnimexKey(dir.url))
          allExtracted.addAll(files)
        }
      }
      var urlsToCopy = emptyList<String>()
      _uiState.update { cur ->
        val nextSet = cur.extractingDirUrls - dirs.map { it.url }.toSet()
        val curDetail = cur.selectedDetail
        if (curDetail != null && allExtracted.isNotEmpty()) {
          val remaining = curDetail.downloads.filterNot {
            it.isDir && AnimeSiteHelpers.canonicalAnimexKey(it.url) in expandedKeys
          }
          val mergedDl = (remaining + allExtracted)
            .distinctBy { AnimeSiteHelpers.canonicalAnimexKey(it.url) }
          val rebuilt = AnimeSiteHelpers.buildSeasonBuckets(mergedDl, emptyList())
          urlsToCopy = mergedDl.filter { !it.isDir }.map { it.url }.distinct()
          cur.copy(
            extractingDirUrls = nextSet,
            selectedDetail = curDetail.copy(downloads = mergedDl, streams = emptyList(), seasons = rebuilt),
          )
        } else {
          cur.copy(extractingDirUrls = nextSet)
        }
      }
      onExtracted(urlsToCopy)
    }
  }

  fun resolveNinjaStreamForAction(
    stream: AnimeStreamLink,
    onResult: (com.example.data.anime.ResolvedNinjaStream?) -> Unit,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isResolvingStream = true) }
      val resolved = OnDeviceAnimeEngine.resolveAnimeNinjaStream(stream.url)
      _uiState.update { it.copy(isResolvingStream = false) }
      onResult(resolved)
    }
  }

  fun consumePendingSharedAnime() {
    val state = _uiState.value
    val pending = com.example.data.anime.AnimeShareCodec.pendingSharedAnimeToOpen ?: return
    if (shouldWaitForPendingSharedCard(state, bootFinished)) return
    // Atomically pop only when ready to resolve & open
    com.example.data.anime.AnimeShareCodec.pendingSharedAnimeToOpen = null
    if (pending.url.isBlank()) return
    val resolvedSite = resolveSiteForCard(
      sites = state.sites,
      siteKey = pending.siteKey,
      url = pending.url,
      siteName = pending.siteName,
    )
    _uiState.update { cur ->
      val hasInSites = cur.sites.any { it.siteKey == resolvedSite.siteKey }
      cur.copy(
        activeTab = AnimeHubTab.BROWSE,
        selectedSiteKey = if (hasInSites) resolvedSite.siteKey else cur.selectedSiteKey,
      )
    }
    openDetail(
      siteKey = resolvedSite.siteKey,
      url = pending.url,
      fallbackTitle = pending.title,
      fallbackPoster = pending.poster,
      siteOverride = resolvedSite,
    )
  }

  fun refreshDetail() {
    val s = _uiState.value
    if (s.detailUrl.isNotBlank()) {
      openDetail(
        siteKey = s.detailSiteKey,
        url = s.detailUrl,
        fallbackTitle = s.selectedDetail?.title ?: s.detailFallbackTitle,
        fallbackPoster = s.selectedDetail?.poster ?: s.detailFallbackPoster,
        forceRefresh = true,
      )
    }
  }

  fun closeDetail() {
    detailJob?.cancel()
    detailReqSeq++
    val shouldLoadBg = _uiState.value.items.isEmpty() && !_uiState.value.isLoadingItems
    val bgSite = currentSite()
    _uiState.update {
      it.copy(
        isDetailOpen = false,
        isLoadingDetail = false,
        detailError = null,
        selectedDetail = null,
        selectedQualityFilter = "all",
      )
    }
    if (shouldLoadBg && bgSite != null) {
      loadSiteContent(bgSite, _uiState.value.selectedGenreKey, page = 1, mode = _uiState.value.browseMode)
    }
  }

  fun selectSeason(season: Int) {
    _uiState.update { it.copy(selectedSeason = season) }
  }

  fun selectQualityFilter(quality: String) {
    _uiState.update { it.copy(selectedQualityFilter = quality) }
  }

  fun openNativePlayer(stream: AnimeStreamLink) {
    if (stream.playerType == "animenub_play") {
      viewModelScope.launch {
        _uiState.update { it.copy(isResolvingStream = true) }
        val detail = _uiState.value.selectedDetail
        val detailUrl = detail?.url?.ifBlank { _uiState.value.detailUrl }.orEmpty()
        val resolved = OnDeviceAnimeEngine.resolveAnimenubStream(stream.url, referer = detailUrl)
        val playableUrl: String?
        val subUrl: String
        if (resolved != null && resolved.first.isNotBlank()) {
          playableUrl = resolved.first
          subUrl = resolved.second
        } else {
          // Fallback to same-episode direct gamenub.ir download (prefer non-x265, then 480p/720p)
          val sameEp = detail?.downloads
            ?.filter { !it.isDir && it.season == stream.season && it.episode == stream.episode && it.url.contains("gamenub.ir", true) }
            .orEmpty()
          val bestFallback = sameEp
            .sortedWith(
              compareBy<AnimeDownloadLink> { if (it.url.contains("x265", true) || it.quality.contains("x265", true)) 1 else 0 }
                .thenBy {
                  when {
                    it.quality.contains("480") -> 0
                    it.quality.contains("720") -> 1
                    else -> 2
                  }
                }
            )
            .firstOrNull()
          playableUrl = bestFallback?.url
          subUrl = ""
        }
        if (!playableUrl.isNullOrBlank()) {
          _uiState.update {
            it.copy(
              isResolvingStream = false,
              activePlayerStream = stream.copy(
                url = playableUrl,
                subtitleUrl = subUrl,
                playerType = "video",
              ),
              activePlayerGuestKeys = emptyMap(),
              activePlayerAccess = "full",
              activePlayerWatchUrl = stream.url,
            )
          }
        } else {
          _uiState.update {
            it.copy(
              isResolvingStream = false,
              activeWebViewStream = stream,
            )
          }
        }
      }
      return
    }

    if (stream.playerType == "hexdl_external" ||
      stream.url.contains("hexdl.com/player/", ignoreCase = true)
    ) {
      viewModelScope.launch {
        _uiState.update { it.copy(isResolvingStream = true) }
        val detail = _uiState.value.selectedDetail
        val detailUrl = detail?.url?.ifBlank { _uiState.value.detailUrl }.orEmpty()
        val resolved = OnDeviceAnimeEngine.resolveHexdlPlayback(stream.url, detailUrl)
        val sameEpAll = detail?.downloads
          ?.filter { !it.isDir && it.season == stream.season && it.episode == stream.episode && it.isPlayableVideo() }
          ?.sortedWith(
            compareBy<AnimeDownloadLink> { if (AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(it.url)) 1 else 0 }
              .thenBy {
                when {
                  it.quality.contains("720") -> 0
                  it.quality.contains("480") -> 1
                  else -> 2
                }
              }
          )
          .orEmpty()
        val sameEpFallback = sameEpAll.firstOrNull()
        when {
          resolved != null && resolved.streamUrl.isNotBlank() -> {
            _uiState.update {
              it.copy(
                isResolvingStream = false,
                activePlayerStream = stream.copy(
                  url = resolved.streamUrl,
                  subtitleUrl = resolved.subtitleUrl,
                  playerType = "video",
                ),
                activePlayerGuestKeys = emptyMap(),
                activePlayerAccess = "full",
                activePlayerWatchUrl = resolved.referer.ifBlank { detailUrl.ifBlank { "https://hexdl.com/" } },
              )
            }
          }
          resolved?.isGeoBlocked == true -> {
            val nonGf = sameEpAll.firstOrNull { !AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(it.url) }
            if (nonGf != null) {
              _uiState.update {
                it.copy(
                  isResolvingStream = false,
                  activePlayerStream = stream.copy(url = nonGf.url, playerType = "video"),
                  activePlayerGuestKeys = emptyMap(),
                  activePlayerAccess = "full",
                  activePlayerWatchUrl = detailUrl.ifBlank { "https://hexdl.com/" },
                )
              }
            } else {
              _uiState.update {
                it.copy(
                  isResolvingStream = false,
                  statusMessage = "برای پخش آنلاین از HexDL لطفاً فیلترشکن خود را خاموش کنید.",
                )
              }
            }
          }
          sameEpFallback != null -> {
            if (AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(sameEpFallback.url)) {
              val gf = com.example.data.media.GapfilmMediaResolver.resolve(sameEpFallback.url)
              val gfUrl = gf?.streamUrl?.ifBlank { gf.downloadUrl }.orEmpty()
              when {
                gf?.isVpnBlocked == true -> _uiState.update {
                  it.copy(
                    isResolvingStream = false,
                    statusMessage = "برای پخش آنلاین از HexDL لطفاً فیلترشکن خود را خاموش کنید.",
                  )
                }
                gfUrl.isNotBlank() -> _uiState.update {
                  it.copy(
                    isResolvingStream = false,
                    activePlayerStream = stream.copy(
                      url = gfUrl,
                      subtitleUrl = gf?.subtitleUrl.orEmpty(),
                      playerType = "video",
                    ),
                    activePlayerGuestKeys = emptyMap(),
                    activePlayerAccess = "full",
                    activePlayerWatchUrl = "https://www.gapfilm.ir/",
                  )
                }
                else -> _uiState.update {
                  it.copy(isResolvingStream = false, activeWebViewStream = stream)
                }
              }
            } else {
              _uiState.update {
                it.copy(
                  isResolvingStream = false,
                  activePlayerStream = stream.copy(url = sameEpFallback.url, playerType = "video"),
                  activePlayerGuestKeys = emptyMap(),
                  activePlayerAccess = "full",
                  activePlayerWatchUrl = detailUrl.ifBlank { "https://hexdl.com/" },
                )
              }
            }
          }
          else -> {
            _uiState.update {
              it.copy(
                isResolvingStream = false,
                activeWebViewStream = stream,
              )
            }
          }
        }
      }
      return
    }

    val isNinjaWatch = stream.playerType == "anime_ninja_vod" ||
      (stream.url.contains("anime-ninja", ignoreCase = true) && stream.url.contains("/watch/", ignoreCase = true))
    if (isNinjaWatch) {
      viewModelScope.launch {
        _uiState.update { it.copy(isResolvingStream = true) }
        val resolved = OnDeviceAnimeEngine.resolveAnimeNinjaStream(stream.url)
        val playableUrl = resolved?.directMp4Url?.takeIf { it.isNotBlank() }
          ?: resolved?.m3u8Url?.takeIf { it.isNotBlank() }
        val isKeyProtected = resolved?.keyProtected == true
        val hasGuestKeys = resolved?.guestKeyBytes?.isNotEmpty() == true
        if (!playableUrl.isNullOrBlank() && (!isKeyProtected || hasGuestKeys)) {
          _uiState.update {
            it.copy(
              isResolvingStream = false,
              activePlayerStream = stream.copy(
                url = playableUrl,
                subtitleUrl = resolved?.subtitleUrl.orEmpty(),
                playerType = "video",
              ),
              activePlayerGuestKeys = resolved?.guestKeyBytes.orEmpty(),
              activePlayerAccess = resolved?.playbackAccess ?: "full",
              activePlayerWatchUrl = stream.url,
            )
          }
        } else {
          val fallbackTitle = _uiState.value.selectedDetail?.title?.ifBlank { null }
            ?: _uiState.value.detailFallbackTitle.ifBlank { stream.label }
          _uiState.update {
            it.copy(
              isResolvingStream = false,
              keyProtectedNinjaInfo = KeyProtectedNinjaInfo(
                stream = stream,
                animeTitle = fallbackTitle,
                subtitleUrl = resolved?.subtitleUrl.orEmpty(),
                watchUrl = stream.url,
                keyProtected = isKeyProtected,
                m3u8Url = resolved?.m3u8Url.orEmpty(),
                isDownloadMode = false,
              ),
            )
          }
        }
      }
      return
    }
    if (com.example.data.media.GapfilmMediaResolver.isGapfilmOrH3xRedirect(stream.url)) {
      viewModelScope.launch {
        _uiState.update { it.copy(isResolvingStream = true) }
        val gf = com.example.data.media.GapfilmMediaResolver.resolve(stream.url)
        val directPlay = gf?.streamUrl?.ifBlank { gf.downloadUrl }.orEmpty()
        when {
          gf?.isVpnBlocked == true -> {
            _uiState.update {
              it.copy(
                isResolvingStream = false,
                statusMessage = "فیلترشکن شما روشن است؛ برای پخش آنلاین از HexDL لطفاً VPN را خاموش کنید.",
              )
            }
          }
          directPlay.isNotBlank() -> {
            _uiState.update {
              it.copy(
                isResolvingStream = false,
                activePlayerStream = stream.copy(
                  url = directPlay,
                  subtitleUrl = gf?.subtitleUrl.orEmpty().ifBlank { stream.subtitleUrl },
                  playerType = "video",
                ),
                activePlayerGuestKeys = emptyMap(),
                activePlayerAccess = "full",
                activePlayerWatchUrl = "https://www.gapfilm.ir/",
              )
            }
          }
          else -> {
            _uiState.update {
              it.copy(
                isResolvingStream = false,
                activeWebViewStream = stream,
              )
            }
          }
        }
      }
      return
    }

    val fallbackWatchReferer = _uiState.value.selectedDetail?.url?.ifBlank { _uiState.value.detailUrl }.orEmpty()
    _uiState.update {
      it.copy(
        activePlayerStream = stream,
        activePlayerGuestKeys = emptyMap(),
        activePlayerAccess = "full",
        activePlayerWatchUrl = fallbackWatchReferer,
      )
    }
  }

  fun dismissKeyProtectedNinja() {
    _uiState.update { it.copy(keyProtectedNinjaInfo = null) }
  }

  fun showKeyProtectedNinjaDialog(info: KeyProtectedNinjaInfo) {
    _uiState.update { it.copy(keyProtectedNinjaInfo = info) }
  }

  fun searchAlternativeSitesForTitle(rawTitle: String, watchUrl: String = "") {
    val slugQuery = runCatching {
      val path = android.net.Uri.parse(watchUrl).path.orEmpty()
      val seg = path.split('/').filter { it.isNotBlank() }.firstOrNull { !it.equals("watch", true) && !it.equals("anime", true) && !it.all(Char::isDigit) }.orEmpty()
      seg.replace('-', ' ').trim()
    }.getOrDefault("")
    val cleaned = rawTitle
      .replace(TITLE_PARENS_REGEX, " ")
      .replace(TITLE_TAIL_REGEX, " ")
      .trim()
      .ifBlank { slugQuery }
    _uiState.update {
      it.copy(
        keyProtectedNinjaInfo = null,
        isDetailOpen = false,
        selectedDetail = null,
        searchAllSites = true,
        activeTab = AnimeHubTab.BROWSE,
      )
    }
    if (cleaned.length >= 2) {
      submitSearch(cleaned, page = 1)
    }
  }

  fun closeNativePlayer() {
    _uiState.update {
      it.copy(
        activePlayerStream = null,
        activePlayerGuestKeys = emptyMap(),
        activePlayerAccess = "full",
        activePlayerWatchUrl = "",
      )
    }
  }

  fun openWebViewPlayer(stream: AnimeStreamLink) {
    _uiState.update { it.copy(activeWebViewStream = stream) }
  }

  fun closeWebViewPlayer() {
    _uiState.update { it.copy(activeWebViewStream = null) }
  }

  suspend fun enrichShareCard(card: SharedAnimeCard): SharedAnimeCard {
    val needsDesc = card.description.trim().length < 20
    val needsGenres = card.genres.isEmpty()
    if (!needsDesc && !needsGenres) return card
    if (card.url.isBlank()) return card
    val site = resolveSiteForCard(
      sites = _uiState.value.sites,
      siteKey = card.siteKey,
      url = card.url,
      siteName = card.siteName,
    )
    val detail = withTimeoutOrNull(5500L) {
      OnDeviceAnimeEngine.fetchDetail(site, card.url, forceRefresh = false).getOrNull()
    } ?: return card
    val nextDesc = if (detail.description.trim().length >= 20 || card.description.isBlank()) {
      detail.description.trim().ifBlank { card.description }
    } else {
      card.description
    }
    val nextGenres = if (detail.genres.isNotEmpty()) detail.genres else card.genres
    val nextYear = detail.year.ifBlank { card.year }
    val nextRating = AnimeSiteHelpers.cleanValidRating(detail.rating).ifBlank { card.rating }
    val nextPoster = detail.poster.ifBlank { card.poster }
    val nextTitle = detail.title.ifBlank { card.title }
    return card.copy(
      title = nextTitle,
      poster = nextPoster,
      year = nextYear,
      rating = nextRating,
      genres = nextGenres,
      description = nextDesc,
    )
  }

  fun showStatusMessage(message: String) {
    _uiState.update { it.copy(statusMessage = message) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  class Factory(private val repo: CardinalRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return AnimeHubViewModel(repo) as T
    }
  }
}
