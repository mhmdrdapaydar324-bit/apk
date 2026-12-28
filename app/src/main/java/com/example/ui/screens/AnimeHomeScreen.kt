package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.CardinalApplication
import com.example.ui.components.AnimePosterImage
import com.example.data.anime.AnimeSiteHelpers
import com.example.data.anime.SharedAnimeCard
import com.example.data.model.AnimeBookmarkDto
import com.example.data.model.AnimeCardItem
import com.example.data.model.AnimeGenreOption
import com.example.data.model.AnimeSiteDto
import com.example.data.model.ChatDto
import com.example.data.model.isHls
import com.example.data.repository.CardinalRepository
import com.example.ui.components.AnimeSharePickerSheet
import com.example.ui.components.CardinalMediaWebViewDialog
import com.example.ui.components.PremiumRedBadge
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.PremiumRedEnd
import com.example.ui.theme.PremiumRedMid
import com.example.ui.theme.PremiumRedStart
import com.example.ui.viewmodel.AnimeBrowseMode
import com.example.ui.viewmodel.AnimeHubTab
import com.example.ui.viewmodel.AnimeHubUiState
import com.example.ui.viewmodel.AnimeHubViewModel
import com.example.util.Formatters
import kotlinx.coroutines.launch

private fun parseAccentColor(hex: String?, fallback: Color = PremiumRedMid): Color {
  if (hex.isNullOrBlank()) return fallback
  return runCatching { Color(android.graphics.Color.parseColor(hex.trim())) }.getOrDefault(fallback)
}

private fun genreGradient(key: String): List<Color> = when (key.lowercase()) {
  "comedy" -> listOf(Color(0xFFF59E0B), Color(0xFFD97706))
  "action" -> listOf(Color(0xFFEF4444), Color(0xFF991B1B))
  "fantasy" -> listOf(Color(0xFF8B5CF6), Color(0xFF5B21B6))
  "romance" -> listOf(Color(0xFFEC4899), Color(0xFFBE185D))
  "isekai" -> listOf(Color(0xFF06B6D4), Color(0xFF0E7490))
  "adventure" -> listOf(Color(0xFF10B981), Color(0xFF047857))
  "new_ep" -> listOf(Color(0xFF2563EB), Color(0xFF1E3A8A))
  "fresh" -> listOf(Color(0xFF14B8A6), Color(0xFF0F766E))
  "popular" -> listOf(Color(0xFFF97316), Color(0xFF9A3412))
  else -> listOf(PremiumRedStart, PremiumRedEnd)
}

@Composable
fun AnimeHomeScreen(
  viewModel: AnimeHubViewModel,
  repo: CardinalRepository,
  initialChats: List<ChatDto> = emptyList(),
  onBack: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadManager = app.downloadManager
  val snackbarHostState = remember { SnackbarHostState() }
  val keyboardController = LocalSoftwareKeyboardController.current
  var shareTarget by remember { mutableStateOf<SharedAnimeCard?>(null) }

  LaunchedEffect(Unit) {
    if (state.hasAccess && state.sites.isNotEmpty()) {
      viewModel.consumePendingSharedAnime()
    }
  }

  LaunchedEffect(state.hasAccess, state.isCheckingAccess, state.sites.size) {
    if (state.hasAccess && !state.isCheckingAccess) {
      viewModel.consumePendingSharedAnime()
    }
  }

  LaunchedEffect(state.statusMessage) {
    val msg = state.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
    viewModel.clearStatusMessage()
  }

  // Respect backstack order: ShareSheet -> KeyProtectedDialog -> Player -> WebView -> Detail -> Exit Home
  BackHandler(enabled = shareTarget == null && state.keyProtectedNinjaInfo == null && !state.isDetailOpen && state.activePlayerStream == null && state.activeWebViewStream == null) {
    onBack()
  }

  val activeSite = remember(state.sites, state.selectedSiteKey) {
    state.sites.firstOrNull { it.siteKey == state.selectedSiteKey }
  }
  val sitesByKey = remember(state.sites) { state.sites.associateBy { it.siteKey } }

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    Scaffold(
      containerColor = extColors.listBackground,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        Surface(
          color = Color.Transparent,
          shadowElevation = if (CardinalApplication.effectiveUltraLowEnd) 0.dp else 2.dp,
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(
                Brush.horizontalGradient(
                  listOf(
                    PremiumRedEnd.copy(alpha = 0.24f),
                    extColors.topBarBackground,
                    extColors.topBarBackground,
                  )
                )
              )
              .statusBarsPadding()
              .heightIn(min = 58.dp)
              .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("anime_home_back_button")) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "بازگشت",
                tint = extColors.textPrimary,
              )
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(PremiumRedStart, PremiumRedEnd))),
            ) {
              Icon(
                Icons.Rounded.MovieFilter,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
              )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "کاردینال انیمه",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = extColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Surface(
                  color = OnlineEmerald.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(0.5.dp, OnlineEmerald.copy(alpha = 0.4f)),
                ) {
                  Text(
                    text = "آرشیو انیمه، فیلم و سریال",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = OnlineEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                  )
                }
                if (state.hasAccess && state.remainingDays > 0) {
                  Surface(
                    color = PremiumRedMid.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                  ) {
                    Text(
                      text = "تیک قرمز • ${Formatters.formatInt(state.remainingDays)} روز",
                      fontSize = 10.sp,
                      color = PremiumRedStart,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                  }
                }
              }
            }
            IconButton(
              onClick = { viewModel.refreshCurrent() },
              modifier = Modifier.testTag("anime_home_refresh_button"),
            ) {
              Icon(
                Icons.Rounded.Refresh,
                contentDescription = "تازه‌سازی",
                tint = extColors.textSecondary,
              )
            }
          }
        }
      },
    ) { padding ->
      when {
        state.isCheckingAccess -> {
          Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(color = PremiumRedMid, strokeWidth = 3.dp)
              Text(
                text = "در حال بررسی اشتراک تیک قرمز…",
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.textSecondary,
              )
            }
          }
        }

        !state.hasAccess -> {
          AnimeHomeLockedView(
            state = state,
            onRetryAccess = { viewModel.boot(forceRefresh = true) },
            modifier = Modifier.fillMaxSize().padding(padding),
          )
        }

        else -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(padding),
          ) {
            // Primary Tabs: Browse / Bookmarks
            AnimeHubTabsRow(
              activeTab = state.activeTab,
              bookmarksCount = state.bookmarks.size,
              onSelectTab = { viewModel.setTab(it) },
            )

            if (state.activeTab == AnimeHubTab.BOOKMARKS) {
              AnimeBookmarksGrid(
                bookmarks = state.bookmarks,
                isLoading = state.isLoadingBookmarks,
                sitesByKey = sitesByKey,
                onOpen = { bm ->
                  viewModel.openDetail(
                    siteKey = bm.siteKey,
                    url = bm.url,
                    fallbackTitle = bm.title,
                    fallbackPoster = bm.poster,
                  )
                },
                onRemove = { bm ->
                  viewModel.toggleBookmark(
                    siteKey = bm.siteKey,
                    siteName = bm.siteName,
                    url = bm.url,
                    title = bm.title,
                    poster = bm.poster,
                    metaText = bm.metaText,
                  )
                },
              )
            } else {
              // Search bar + Scope toggle
              AnimeSearchHeader(
                query = state.searchQuery,
                isSearchMode = state.isSearchMode,
                searchAllSites = state.searchAllSites,
                onQueryChange = { viewModel.updateSearchQuery(it) },
                onSubmit = {
                  keyboardController?.hide()
                  viewModel.submitSearch()
                },
                onClear = {
                  keyboardController?.hide()
                  viewModel.clearSearch()
                },
                onToggleAllSites = { viewModel.toggleSearchAllSites(it) },
              )

              // Site selector chips
              if (state.sites.isNotEmpty()) {
                AnimeSitesRow(
                  sites = state.sites,
                  selectedSiteKey = state.selectedSiteKey,
                  onSelectSite = { viewModel.selectSite(it) },
                )
              }

              // Genre / Collection chips for the active site
              val genreOptions = remember(state.selectedSiteKey) {
                AnimeSiteHelpers.genresForSite(state.selectedSiteKey)
              }
              if (genreOptions.isNotEmpty()) {
                AnimeGenresRow(
                  genres = genreOptions,
                  selectedGenreKey = if (state.isSearchMode) "" else state.selectedGenreKey,
                  onSelectGenre = { viewModel.selectGenre(it) },
                )
              }

              val showShowcase = state.browseMode == AnimeBrowseMode.SHOWCASE && !state.isSearchMode
              if (showShowcase) {
                AnimeShowcaseView(
                  state = state,
                  activeSite = activeSite,
                  onOpenItem = { item ->
                    val sKey = item.siteKey.ifBlank { state.selectedSiteKey }
                    viewModel.openDetail(
                      siteKey = sKey,
                      url = item.url,
                      fallbackTitle = item.title,
                      fallbackPoster = item.poster,
                    )
                  },
                  onToggleBookmark = { item ->
                    viewModel.toggleBookmark(
                      siteKey = item.siteKey.ifBlank { state.selectedSiteKey },
                      siteName = item.siteName.ifBlank { activeSite?.name.orEmpty() },
                      url = item.url,
                      title = item.title,
                      poster = item.poster,
                      metaText = item.meta.ifBlank { listOf(item.year, AnimeSiteHelpers.cleanValidRating(item.rating)).filter { it.isNotBlank() }.joinToString(" • ") },
                    )
                  },
                  onShareItem = { item ->
                    shareTarget = SharedAnimeCard(
                      siteKey = item.siteKey.ifBlank { state.selectedSiteKey },
                      siteName = item.siteName.ifBlank { activeSite?.name.orEmpty() },
                      url = item.url,
                      title = item.title,
                      poster = item.poster,
                      year = item.year,
                      rating = AnimeSiteHelpers.cleanValidRating(item.rating),
                      genres = item.genres,
                      description = item.meta,
                    )
                  },
                  onOpenAll = { genreKey -> viewModel.openGridAll(genreKey) },
                  onSelectGenre = { genreKey -> viewModel.selectGenre(genreKey) },
                  onRetry = { viewModel.refreshCurrent() },
                )
              } else {
                AnimeGridView(
                  state = state,
                  activeSite = activeSite,
                  sitesByKey = sitesByKey,
                  onBackToShowcase = { viewModel.backToShowcase() },
                  onOpenItem = { item ->
                    val sKey = item.siteKey.ifBlank { state.selectedSiteKey }
                    viewModel.openDetail(
                      siteKey = sKey,
                      url = item.url,
                      fallbackTitle = item.title,
                      fallbackPoster = item.poster,
                    )
                  },
                  onToggleBookmark = { item ->
                    viewModel.toggleBookmark(
                      siteKey = item.siteKey.ifBlank { state.selectedSiteKey },
                      siteName = item.siteName.ifBlank { activeSite?.name.orEmpty() },
                      url = item.url,
                      title = item.title,
                      poster = item.poster,
                      metaText = item.meta.ifBlank { listOf(item.year, item.rating).filter { it.isNotBlank() }.joinToString(" • ") },
                    )
                  },
                  onPrevPage = { viewModel.prevPage() },
                  onNextPage = { viewModel.nextPage() },
                  onRetry = { viewModel.refreshCurrent() },
                )
              }
            }
          }
        }
      }
    }

    // Detail full-screen overlay
    if (state.isDetailOpen) {
      val detailSite = sitesByKey[state.detailSiteKey] ?: activeSite
      AnimeDetailOverlay(
        state = state,
        siteBaseUrl = detailSite?.baseUrl.orEmpty(),
        onBack = { viewModel.closeDetail() },
        onRefresh = { viewModel.refreshDetail() },
        onToggleBookmark = { detail ->
          viewModel.toggleBookmark(
            siteKey = detail.siteKey.ifBlank { state.detailSiteKey },
            siteName = detail.siteName.ifBlank { detailSite?.name.orEmpty() },
            url = detail.url,
            title = detail.title,
            poster = detail.poster,
            metaText = listOf(detail.year, detail.rating).filter { it.isNotBlank() }.joinToString(" • "),
          )
        },
        onSelectSeason = { viewModel.selectSeason(it) },
        onSelectQuality = { viewModel.selectQualityFilter(it) },
        onOpenEpisodeGroup = { url -> viewModel.openEpisodeGroup(url) },
        onExtractDir = { dl -> viewModel.extractAnimexDir(dl) },
        onPlayNative = { stream -> viewModel.openNativePlayer(stream) },
        onOpenWebView = { stream -> viewModel.openWebViewPlayer(stream) },
        onShare = { detail ->
          val safeShareTitle = detail.title
            .ifBlank { state.detailFallbackTitle }
            .ifBlank { AnimeSiteHelpers.titleFromUrlSlug(detail.url) }
          shareTarget = SharedAnimeCard(
            siteKey = detail.siteKey.ifBlank { state.detailSiteKey },
            siteName = detail.siteName.ifBlank { detailSite?.name.orEmpty() },
            url = detail.url,
            title = safeShareTitle,
            poster = detail.poster,
            year = detail.year,
            rating = AnimeSiteHelpers.cleanValidRating(detail.rating),
            genres = detail.genres,
            description = detail.description,
          )
        },
        onExtractAllAndCopy = { cb -> viewModel.extractAllAnimexDirsAndCallback(cb) },
        onResolveNinjaAction = { stream, cb -> viewModel.resolveNinjaStreamForAction(stream, cb) },
        onNinjaKeyProtected = { info -> viewModel.showKeyProtectedNinjaDialog(info) },
        onShowMessage = { viewModel.showStatusMessage(it) },
      )
    }

    // In-app WebView stream player
    state.activeWebViewStream?.let { stream ->
      val webSiteBase = (sitesByKey[state.detailSiteKey] ?: activeSite)?.baseUrl.orEmpty()
      val webReferer = state.selectedDetail?.url?.ifBlank { webSiteBase } ?: webSiteBase
      CardinalMediaWebViewDialog(
        url = stream.url,
        title = stream.label.ifBlank { state.selectedDetail?.title.orEmpty() },
        onDismiss = { viewModel.closeWebViewPlayer() },
        onStartDownload = null,
        refererUrl = webReferer,
        onDownloadIntercepted = { downloadUrl, suggestedName, mimeType ->
          scope.launch {
            val baseTitle = (state.selectedDetail?.title?.ifBlank { null } ?: stream.label)
              .replace(Regex("[\\\\/:*?\"<>|]"), "_")
              .take(50)
            val ext = AnimeSiteHelpers.safeVideoFileExtension(downloadUrl, fallback = "mp4")
            val finalName = suggestedName?.takeIf { it.isNotBlank() } ?: "${baseTitle}.$ext"
            viewModel.showStatusMessage("دانلود آغاز شد...")
            val res = downloadManager.download(
              url = downloadUrl,
              suggestedFileName = finalName,
              mimeType = mimeType,
              category = com.example.data.media.DownloadCategory.VIDEO,
              chatTitle = state.selectedDetail?.title.orEmpty().ifBlank { stream.label },
              referer = webReferer.takeIf { it.startsWith("http", ignoreCase = true) },
            )
            when (res) {
              is com.example.data.media.DownloadState.Completed -> viewModel.showStatusMessage("دانلود کامل شد.")
              is com.example.data.media.DownloadState.Failed -> viewModel.showStatusMessage(res.message)
              else -> Unit
            }
          }
        },
      )
    }

    // Native ExoPlayer (MP4 / HLS + VTT / MKV + official guest-key Anime-Ninja HLS)
    state.activePlayerStream?.let { stream ->
      val playerSiteBase = (sitesByKey[state.detailSiteKey] ?: activeSite)?.baseUrl.orEmpty()
      val watchUrl = state.activePlayerWatchUrl
      val watchOrigin = watchUrl.takeIf { it.startsWith("http", ignoreCase = true) }?.let { raw ->
        runCatching {
          val uri = java.net.URI(raw)
          if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}/" else ""
        }.getOrDefault("")
      }.orEmpty()
      val effectivePlayerReferer = watchOrigin
        .ifBlank { playerSiteBase }
        .ifBlank {
          if (state.detailSiteKey.equals("hexdl", ignoreCase = true) || stream.url.contains("hexdl", ignoreCase = true)) {
            "https://hexdl.com/"
          } else {
            ""
          }
        }
      val currentTitle = state.selectedDetail?.title?.ifBlank { null } ?: stream.label
      AnimeVideoPlayerDialog(
        streamUrl = stream.url,
        title = stream.label.ifBlank { state.selectedDetail?.title.orEmpty() },
        isHls = stream.isHls(),
        subtitleUrl = stream.subtitleUrl,
        refererUrl = effectivePlayerReferer,
        guestKeyBytes = state.activePlayerGuestKeys,
        playbackAccess = state.activePlayerAccess,
        onOpenInWebView = {
          viewModel.closeNativePlayer()
          viewModel.openWebViewPlayer(stream)
        },
        onOpenInBrowser = if (watchUrl.startsWith("http")) {
          {
            val target = if (watchUrl.contains("#")) watchUrl else "$watchUrl#video"
            runCatching {
              context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(target))
              )
            }.onFailure {
              viewModel.showStatusMessage("باز کردن مرورگر ممکن نشد.")
            }
          }
        } else null,
        onSearchAlternatives = {
          viewModel.searchAlternativeSitesForTitle(currentTitle, watchUrl)
        },
        onDismiss = { viewModel.closeNativePlayer() },
      )
    }

    // Clean Cardinal dialog for Anime-Ninja Download / Key-Protected HLS streams
    state.keyProtectedNinjaInfo?.let { info ->
      val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
      AlertDialog(
        onDismissRequest = { viewModel.dismissKeyProtectedNinja() },
        containerColor = extColors.topBarBackground,
        icon = {
          Icon(
            if (info.isDownloadMode) Icons.Rounded.Download else Icons.Rounded.Lock,
            contentDescription = null,
            tint = PremiumRedStart,
            modifier = Modifier.size(28.dp),
          )
        },
        title = {
          Text(
            text = when {
              info.isDownloadMode -> "گزینه‌های دانلود انیمه‌نینجا"
              info.keyProtected -> "استریم رمزنگاری‌شده انیمه‌نینجا"
              else -> "استریم مستقیم در دسترس نبود"
            },
            fontWeight = FontWeight.ExtraBold,
            color = extColors.textPrimary,
            textAlign = TextAlign.Center,
          )
        },
        text = {
          Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = when {
                info.isDownloadMode ->
                  "انیمه‌نینجا این قسمت را به‌صورت استریم HLS ارائه می‌دهد و فایل دانلود مستقیم MP4 ندارد. یکی از گزینه‌های زیر را انتخاب کنید:"
                info.keyProtected ->
                  "این قسمت از انیمه‌نینجا دارای محدودیت پخش است. برای تماشا یا دانلود مستقیم، یکی از گزینه‌های زیر را انتخاب کنید:"
                else ->
                  "لینک مستقیم این قسمت دریافت نشد. می‌توانید در سایر منابع جست‌وجو کنید یا صفحه ویدیو را در مرورگر باز کنید:"
              },
              style = MaterialTheme.typography.bodySmall,
              color = extColors.textSecondary,
              lineHeight = 20.sp,
            )
            Button(
              onClick = { viewModel.searchAlternativeSitesForTitle(info.animeTitle, info.watchUrl) },
              colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ninja_search_alternatives_btn"),
            ) {
              Text(
                text = "⚡ دانلود مستقیم از Animex / AnimeNub / Animster",
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (info.subtitleUrl.isNotBlank()) {
              OutlinedButton(
                onClick = {
                  val subUrl = info.subtitleUrl
                  val safeName = info.animeTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(40)
                  val fileName = "${safeName}_S${info.stream.season}_E${info.stream.episode}_fa.vtt"
                  viewModel.dismissKeyProtectedNinja()
                  viewModel.showStatusMessage("دانلود زیرنویس فارسی آغاز شد.")
                  scope.launch {
                    val res = downloadManager.download(
                      url = subUrl,
                      suggestedFileName = fileName,
                      category = com.example.data.media.DownloadCategory.FILE,
                      chatTitle = info.animeTitle,
                    )
                    when (res) {
                      is com.example.data.media.DownloadState.Completed -> viewModel.showStatusMessage("زیرنویس فارسی دانلود شد.")
                      is com.example.data.media.DownloadState.Failed -> viewModel.showStatusMessage(res.message)
                      else -> Unit
                    }
                  }
                },
                border = BorderStroke(1.dp, OnlineEmerald.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ninja_download_vtt_btn"),
              ) {
                Text(
                  text = "⬇ دانلود زیرنویس فارسی (.vtt)",
                  color = OnlineEmerald,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }
            }
            if (info.m3u8Url.isNotBlank()) {
              OutlinedButton(
                onClick = {
                  clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(info.m3u8Url))
                  viewModel.showStatusMessage("لینک استریم (HLS) کپی شد.")
                },
                border = BorderStroke(1.dp, extColors.divider),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ninja_copy_hls_btn"),
              ) {
                Text(
                  text = "📋 کپی لینک استریم (HLS)",
                  color = extColors.textPrimary,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }
            }
            OutlinedButton(
              onClick = {
                viewModel.dismissKeyProtectedNinja()
                val target = if (info.watchUrl.contains("#")) info.watchUrl else "${info.watchUrl}#video"
                runCatching {
                  val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(target))
                  context.startActivity(intent)
                }.onFailure {
                  viewModel.showStatusMessage("باز کردن مرورگر ممکن نشد.")
                }
              },
              border = BorderStroke(1.dp, extColors.divider),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ninja_open_browser_video_btn"),
            ) {
              Text(
                text = "🌐 باز کردن در مرورگر",
                color = extColors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
          }
        },
        confirmButton = {},
        dismissButton = {
          TextButton(onClick = { viewModel.dismissKeyProtectedNinja() }) {
            Text("بستن", color = extColors.textSecondary)
          }
        },
      )
    }

    // Searchable chat share picker sheet
    shareTarget?.let { cardToShare ->
      AnimeSharePickerSheet(
        card = cardToShare,
        repo = repo,
        initialChats = initialChats,
        onEnrichCard = { c -> viewModel.enrichShareCard(c) },
        onSent = { chatTitle ->
          viewModel.showStatusMessage("«${cardToShare.title}» در «$chatTitle» به اشتراک گذاشته شد.")
        },
        onError = { msg -> viewModel.showStatusMessage(msg) },
        onDismiss = { shareTarget = null },
      )
    }

    // Subtle overlay while resolving Anime-Ninja HLS + VTT stream URL
    if (state.isResolvingStream) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0x99000000))
          .clickable(enabled = true) {},
      ) {
        Surface(
          color = Color(0xEE141824),
          shape = RoundedCornerShape(16.dp),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator(
              color = PremiumRedStart,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(22.dp),
            )
            Text(
              text = "در حال دریافت استریم مستقیم…",
              color = Color.White,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AnimeHomeLockedView(
  state: AnimeHubUiState,
  onRetryAccess: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  Column(
    modifier = modifier
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(98.dp)
        .clip(CircleShape)
        .background(
          Brush.radialGradient(
            listOf(PremiumRedStart.copy(alpha = 0.25f), PremiumRedEnd.copy(alpha = 0.05f))
          )
        ),
    ) {
      PremiumRedBadge(size = 56.dp)
    }
    Spacer(Modifier.height(18.dp))
    Text(
      text = "بخش خانه ویژه اشتراک تیک قرمز",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.ExtraBold,
      color = extColors.textPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(10.dp))
    Text(
      text = state.lockMessage?.takeIf { it.isNotBlank() }
        ?: state.accessCheckError?.takeIf { it.isNotBlank() }
        ?: "برای دسترسی به دنیای انیمه، فیلم و سریال، اشتراک تیک قرمز کاردینال نیاز است.",
      style = MaterialTheme.typography.bodyMedium,
      color = extColors.textSecondary,
      textAlign = TextAlign.Center,
      lineHeight = 24.sp,
    )
    Spacer(Modifier.height(22.dp))
    Surface(
      color = extColors.groupedBackground,
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, PremiumRedMid.copy(alpha = 0.22f)),
      modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
    ) {
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        LockedFeatureRow(Icons.Rounded.Bolt, "دسترسی سریع و یکپارچه به ۷ منبع برتر انیمه")
        LockedFeatureRow(Icons.Rounded.Public, "جست‌وجو و مرور ۷ سایت محبوب انیمه به‌صورت هم‌زمان")
        LockedFeatureRow(Icons.Rounded.PlayCircle, "پخش آنلاین داخلی با ExoPlayer و پشتیبانی HLS")
        LockedFeatureRow(Icons.Rounded.Download, "دانلود مستقیم با تفکیک فصل، قسمت و کیفیت")
      }
    }
    Spacer(Modifier.height(24.dp))
    Button(
      onClick = onRetryAccess,
      colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 420.dp)
        .heightIn(min = 50.dp)
        .testTag("anime_retry_access_button"),
    ) {
      Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(
        text = "بررسی مجدد وضعیت اشتراک",
        color = Color.White,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun LockedFeatureRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
  val extColors = LocalCardinalColors.current
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .size(32.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(PremiumRedMid.copy(alpha = 0.14f)),
    ) {
      Icon(icon, contentDescription = null, tint = PremiumRedStart, modifier = Modifier.size(18.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = extColors.textPrimary,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun AnimeHubTabsRow(
  activeTab: AnimeHubTab,
  bookmarksCount: Int,
  onSelectTab: (AnimeHubTab) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    TabPill(
      label = "✨ مرور",
      selected = activeTab == AnimeHubTab.BROWSE,
      onClick = { onSelectTab(AnimeHubTab.BROWSE) },
      modifier = Modifier.weight(1f).testTag("anime_tab_browse"),
      surfaceColor = extColors.groupedBackground,
    )
    val bmLabel =
      if (bookmarksCount > 0) "❤️ علاقه‌مندی‌ها (${Formatters.formatInt(bookmarksCount)})"
      else "❤️ علاقه‌مندی‌ها"
    TabPill(
      label = bmLabel,
      selected = activeTab == AnimeHubTab.BOOKMARKS,
      onClick = { onSelectTab(AnimeHubTab.BOOKMARKS) },
      modifier = Modifier.weight(1f).testTag("anime_tab_bookmarks"),
      surfaceColor = extColors.groupedBackground,
    )
  }
}

@Composable
private fun TabPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  surfaceColor: Color,
) {
  val extColors = LocalCardinalColors.current
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = Color.Transparent,
    border = if (selected) null else BorderStroke(0.5.dp, extColors.divider),
    modifier = modifier.height(44.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .fillMaxWidth()
        .height(44.dp)
        .background(
          if (selected) Brush.horizontalGradient(listOf(PremiumRedStart, PremiumRedEnd))
          else Brush.horizontalGradient(listOf(surfaceColor, surfaceColor))
        )
        .padding(horizontal = 12.dp),
    ) {
      Text(
        text = label,
        color = if (selected) Color.White else extColors.textPrimary,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun AnimeSearchHeader(
  query: String,
  isSearchMode: Boolean,
  searchAllSites: Boolean,
  onQueryChange: (String) -> Unit,
  onSubmit: () -> Unit,
  onClear: () -> Unit,
  onToggleAllSites: (Boolean) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      singleLine = true,
      placeholder = {
        Text(
          text = if (searchAllSites) "جست‌وجو در همه سایت‌ها…" else "جست‌وجو در سایت فعلی…",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          fontSize = 13.sp,
        )
      },
      leadingIcon = {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = extColors.textSecondary)
      },
      trailingIcon = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (query.isNotEmpty() || isSearchMode) {
            IconButton(onClick = onClear) {
              Icon(Icons.Rounded.Close, contentDescription = "پاک کردن", tint = extColors.textSecondary)
            }
          }
          IconButton(
            onClick = onSubmit,
            modifier = Modifier.testTag("anime_search_submit"),
          ) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "جست‌وجو", tint = PremiumRedStart)
          }
        }
      },
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
      shape = RoundedCornerShape(14.dp),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = extColors.groupedBackground,
        unfocusedContainerColor = extColors.groupedBackground,
        focusedBorderColor = PremiumRedMid,
        unfocusedBorderColor = extColors.divider,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("anime_search_input"),
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilterChip(
        selected = !searchAllSites,
        onClick = { onToggleAllSites(false) },
        label = { Text("سایت فعلی", fontSize = 12.sp) },
        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_scope_current_site"),
      )
      FilterChip(
        selected = searchAllSites,
        onClick = { onToggleAllSites(true) },
        label = { Text("همه سایت‌ها", fontSize = 12.sp) },
        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_scope_all_sites"),
      )
    }
  }
}

@Composable
private fun AnimeSitesRow(
  sites: List<AnimeSiteDto>,
  selectedSiteKey: String,
  onSelectSite: (String) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  LazyRow(
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    items(sites, key = { it.siteKey }, contentType = { "anime_site_chip" }) { site ->
      val selected = site.siteKey == selectedSiteKey
      val accent = remember(site.accentColor) { parseAccentColor(site.accentColor) }
      Surface(
        onClick = { onSelectSite(site.siteKey) },
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accent else extColors.groupedBackground,
        border = BorderStroke(if (selected) 0.dp else 1.dp, if (selected) accent else extColors.divider),
        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_site_chip_${site.siteKey}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(text = site.iconEmoji.ifBlank { "🎬" }, fontSize = 14.sp)
          Text(
            text = site.name.ifBlank { site.siteKey },
            color = if (selected) Color.White else extColors.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.sp,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun AnimeGenresRow(
  genres: List<AnimeGenreOption>,
  selectedGenreKey: String,
  onSelectGenre: (String) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  LazyRow(
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    items(genres, key = { it.key }, contentType = { "anime_genre_chip" }) { genre ->
      val selected = genre.key == selectedGenreKey
      Surface(
        onClick = { onSelectGenre(genre.key) },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PremiumRedMid.copy(alpha = 0.16f) else extColors.groupedBackground,
        border = BorderStroke(1.dp, if (selected) PremiumRedStart else extColors.divider),
        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_genre_chip_${genre.key}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(text = genre.emoji, fontSize = 13.sp)
          Text(
            text = genre.label,
            color = if (selected) PremiumRedStart else extColors.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun AnimeShowcaseView(
  state: AnimeHubUiState,
  activeSite: AnimeSiteDto?,
  onOpenItem: (AnimeCardItem) -> Unit,
  onToggleBookmark: (AnimeCardItem) -> Unit,
  onShareItem: (AnimeCardItem) -> Unit,
  onOpenAll: (String) -> Unit,
  onSelectGenre: (String) -> Unit,
  onRetry: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val siteBaseUrl = activeSite?.baseUrl.orEmpty()
  val siteName = activeSite?.name.orEmpty().ifBlank { "این سایت" }
  val isNinja = activeSite?.siteKey.equals("anime_ninja", ignoreCase = true)

  when {
    state.isLoadingItems && state.items.isEmpty() -> {
      AnimeShowcaseSkeleton(siteName = siteName)
    }

    state.errorMessage != null && state.items.isEmpty() -> {
      AnimeErrorState(
        message = state.errorMessage,
        onRetry = onRetry,
      )
    }

    state.items.isEmpty() -> {
      AnimeEmptyState(
        title = "محتوایی در این سایت یافت نشد",
        subtitle = "سایت دیگری را انتخاب کنید یا دوباره تلاش کنید.",
      )
    }

    else -> {
      val heroItem = state.items.firstOrNull()
      val spotlightCards = remember(isNinja) {
        if (isNinja) AnimeSiteHelpers.ANIME_NINJA_COLLECTIONS
        else AnimeSiteHelpers.SPOTLIGHT_GENRE_CARDS
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        // 1. Hero Spotlight Banner
        if (heroItem != null) {
          item(key = "hero_spotlight") {
            AnimeHeroSpotlightCard(
              item = heroItem,
              siteBaseUrl = siteBaseUrl,
              onOpen = { onOpenItem(heroItem) },
              onShare = { onShareItem(heroItem) },
              onToggleBookmark = { onToggleBookmark(heroItem) },
            )
          }
        }

        // 2. Latest horizontal carousel
        item(key = "latest_section") {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeaderRow(
              title = "🆕 جدیدترین‌های $siteName",
              actionLabel = "مشاهده همه ←",
              onAction = { onOpenAll("all") },
            )
            LazyRow(
              contentPadding = PaddingValues(horizontal = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              items(
                items = state.items.take(16),
                key = { "latest_${it.url}" },
                contentType = { "anime_poster" },
              ) { item ->
                AnimePosterCard(
                  item = item,
                  siteBaseUrl = siteBaseUrl,
                  onClick = { onOpenItem(item) },
                  onToggleBookmark = { onToggleBookmark(item) },
                  modifier = Modifier.width(142.dp),
                )
              }
            }
          }
        }

        // 3. Colorful Genre / Collection Spotlight Cards
        item(key = "genre_cards_section") {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeaderRow(
              title = if (isNinja) "🔥 کالکشن‌های محبوب" else "🎭 مرور بر اساس ژانر",
              actionLabel = "مشاهده کل آرشیو ←",
              onAction = { onOpenAll("all") },
            )
            LazyRow(
              contentPadding = PaddingValues(horizontal = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              items(
                items = spotlightCards,
                key = { "gcard_${it.key}" },
                contentType = { "genre_card" },
              ) { genre ->
                val colors = remember(genre.key) { genreGradient(genre.key) }
                Surface(
                  onClick = { onSelectGenre(genre.key) },
                  shape = RoundedCornerShape(16.dp),
                  color = Color.Transparent,
                  modifier = Modifier
                    .width(136.dp)
                    .height(74.dp)
                    .testTag("anime_spotlight_genre_${genre.key}"),
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxSize()
                      .background(Brush.linearGradient(colors))
                      .padding(horizontal = 14.dp, vertical = 10.dp),
                  ) {
                    Column(
                      modifier = Modifier.align(Alignment.CenterStart),
                      verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                      Text(text = genre.emoji, fontSize = 20.sp)
                      Text(
                        text = genre.label,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // 4. Popular horizontal carousel
        if (state.popularItems.isNotEmpty()) {
          item(key = "popular_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              SectionHeaderRow(
                title = "⭐ برگزیده‌ها و پرطرفدارها",
                actionLabel = "مشاهده همه ←",
                onAction = { onOpenAll(if (isNinja) "popular" else "action") },
              )
              LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                items(
                  items = state.popularItems,
                  key = { "pop_${it.url}" },
                  contentType = { "anime_poster" },
                ) { item ->
                  AnimePosterCard(
                    item = item,
                    siteBaseUrl = siteBaseUrl,
                    onClick = { onOpenItem(item) },
                    onToggleBookmark = { onToggleBookmark(item) },
                    modifier = Modifier.width(142.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AnimeHeroSpotlightCard(
  item: AnimeCardItem,
  siteBaseUrl: String,
  onOpen: () -> Unit,
  onShare: () -> Unit,
  onToggleBookmark: () -> Unit,
) {
  Surface(
    onClick = onOpen,
    shape = RoundedCornerShape(20.dp),
    color = Color(0xFF141824),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp)
      .height(216.dp)
      .testTag("anime_hero_spotlight"),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      AnimePosterImage(
        url = item.poster,
        siteBaseUrl = siteBaseUrl,
        contentDescription = item.title,
        contentScale = ContentScale.Crop,
        widthPx = 640,
        heightPx = 400,
        modifier = Modifier.fillMaxSize(),
      )
      // Scrim gradient for sharp RTL legibility
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.horizontalGradient(
              listOf(
                Color(0xE80B0E17),
                Color(0xB80B0E17),
                Color(0x450B0E17),
              )
            )
          ),
      )
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(14.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (item.badge.isNotBlank()) {
              Surface(color = PremiumRedMid, shape = RoundedCornerShape(6.dp)) {
                Text(
                  text = item.badge,
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
            }
            val validHeroRating = remember(item.rating) { AnimeSiteHelpers.cleanValidRating(item.rating) }
            if (validHeroRating.isNotBlank()) {
              Surface(color = Color(0xCC000000), shape = RoundedCornerShape(6.dp)) {
                Text(
                  text = "★ $validHeroRating",
                  color = Color(0xFFFCD34D),
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
            }
            if (item.year.isNotBlank()) {
              Surface(color = Color(0x99FFFFFF).copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                Text(
                  text = item.year,
                  color = Color.White,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
          Text(
            text = item.title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (item.meta.isNotBlank()) {
            Text(
              text = item.meta,
              color = Color(0xFFD1D5DB),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
              onClick = onOpen,
              colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text(
                text = "تماشا و دانلود",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
            IconButton(
              onClick = onShare,
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0x80000000))
                .testTag("anime_hero_share_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = "اشتراک‌گذاری در چت",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(
              onClick = onToggleBookmark,
              modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0x80000000)),
            ) {
              Icon(
                imageVector = if (item.isBookmarked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = "علاقه‌مندی",
                tint = if (item.isBookmarked) PremiumRedStart else Color.White,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
        // Crisp mini poster thumbnail
        if (item.poster.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier.width(86.dp).height(126.dp),
          ) {
            AnimePosterImage(
              url = item.poster,
              siteBaseUrl = siteBaseUrl,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              widthPx = 240,
              heightPx = 360,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SectionHeaderRow(
  title: String,
  actionLabel: String,
  onAction: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.ExtraBold,
      color = extColors.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    TextButton(
      onClick = onAction,
      modifier = Modifier.heightIn(min = 48.dp),
    ) {
      Text(
        text = actionLabel,
        color = PremiumRedStart,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
      )
    }
  }
}

@Composable
private fun AnimeGridView(
  state: AnimeHubUiState,
  activeSite: AnimeSiteDto?,
  sitesByKey: Map<String, AnimeSiteDto>,
  onBackToShowcase: () -> Unit,
  onOpenItem: (AnimeCardItem) -> Unit,
  onToggleBookmark: (AnimeCardItem) -> Unit,
  onPrevPage: () -> Unit,
  onNextPage: () -> Unit,
  onRetry: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val genreLabel = remember(state.selectedSiteKey, state.selectedGenreKey) {
    AnimeSiteHelpers.genresForSite(state.selectedSiteKey)
      .firstOrNull { it.key == state.selectedGenreKey }?.label ?: "همه"
  }
  val heading =
    if (state.isSearchMode) "نتایج جست‌وجو: «${state.activeSearchQuery}»"
    else "${activeSite?.name.orEmpty()} • $genreLabel"

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = heading,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!state.isLoadingItems) {
          Text(
            text = "${Formatters.formatInt(state.items.size)} مورد • صفحه ${Formatters.formatInt(state.currentPage)}",
            fontSize = 11.sp,
            color = extColors.textSecondary,
          )
        }
      }
      TextButton(
        onClick = onBackToShowcase,
        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_back_to_showcase"),
      ) {
        Text(
          text = "← بازگشت به ویترین",
          color = PremiumRedStart,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
        )
      }
    }

    when {
      state.isLoadingItems && state.items.isEmpty() -> {
        AnimeGridSkeleton(
          statusText = if (state.isSearchMode && state.searchAllSites) "در حال جست‌وجو در همه سایت‌ها…" else "در حال بارگذاری…",
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }

      state.errorMessage != null && state.items.isEmpty() -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          AnimeErrorState(message = state.errorMessage, onRetry = onRetry)
        }
      }

      state.items.isEmpty() -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          AnimeEmptyState(
            title = if (state.isSearchMode) "نتیجه‌ای یافت نشد" else "موردی در این صفحه نیست",
            subtitle = "عبارت جست‌وجو یا ژانر دیگری را امتحان کنید.",
          )
        }
      }

      else -> {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 148.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
          items(
            items = state.items,
            key = { "${it.siteKey}_${it.url}" },
            contentType = { "anime_poster" },
          ) { item ->
            val baseUrl = sitesByKey[item.siteKey]?.baseUrl ?: activeSite?.baseUrl.orEmpty()
            AnimePosterCard(
              item = item,
              siteBaseUrl = baseUrl,
              showSiteTag = state.isSearchMode && state.searchAllSites,
              onClick = { onOpenItem(item) },
              onToggleBookmark = { onToggleBookmark(item) },
            )
          }

          if (state.currentPage > 1 || state.hasNextPage) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "pagination_bar") {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                OutlinedButton(
                  onClick = onPrevPage,
                  enabled = state.currentPage > 1 && !state.isLoadingItems,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("anime_prev_page"),
                ) {
                  Text("صفحه قبل")
                }
                Text(
                  text = "صفحه ${Formatters.formatInt(state.currentPage)}",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Bold,
                  color = extColors.textPrimary,
                )
                Button(
                  onClick = onNextPage,
                  enabled = state.hasNextPage && !state.isLoadingItems,
                  colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("anime_next_page"),
                ) {
                  Text("صفحه بعد", color = Color.White)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AnimeBookmarksGrid(
  bookmarks: List<AnimeBookmarkDto>,
  isLoading: Boolean,
  sitesByKey: Map<String, AnimeSiteDto>,
  onOpen: (AnimeBookmarkDto) -> Unit,
  onRemove: (AnimeBookmarkDto) -> Unit,
) {
  when {
    isLoading && bookmarks.isEmpty() -> {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = PremiumRedMid)
      }
    }

    bookmarks.isEmpty() -> {
      AnimeEmptyState(
        title = "لیست علاقه‌مندی‌ها خالی است",
        subtitle = "روی آیکون قلب هر انیمه بزنید تا اینجا ذخیره شود.",
      )
    }

    else -> {
      LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 148.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        items(
          items = bookmarks,
          key = { "${it.siteKey}_${it.url}" },
          contentType = { "anime_bookmark" },
        ) { bm ->
          val card = remember(bm) {
            AnimeCardItem(
              siteKey = bm.siteKey,
              siteName = bm.siteName,
              title = bm.title,
              url = bm.url,
              poster = bm.poster.orEmpty(),
              meta = bm.metaText.orEmpty(),
              isBookmarked = true,
            )
          }
          val baseUrl = sitesByKey[bm.siteKey]?.baseUrl.orEmpty()
          AnimePosterCard(
            item = card,
            siteBaseUrl = baseUrl,
            showSiteTag = true,
            onClick = { onOpen(bm) },
            onToggleBookmark = { onRemove(bm) },
          )
        }
      }
    }
  }
}

@Composable
private fun AnimePosterCard(
  item: AnimeCardItem,
  siteBaseUrl: String,
  onClick: () -> Unit,
  onToggleBookmark: () -> Unit,
  modifier: Modifier = Modifier,
  showSiteTag: Boolean = false,
) {
  val extColors = LocalCardinalColors.current

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = extColors.groupedBackground,
    border = BorderStroke(0.5.dp, extColors.divider),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(0.70f)
          .background(Color(0xFF1A1F2E)),
      ) {
        AnimePosterImage(
          url = item.poster,
          siteBaseUrl = siteBaseUrl,
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          widthPx = 320,
          heightPx = 480,
          modifier = Modifier.fillMaxSize(),
        )

        // Bottom readability scrim
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .align(Alignment.BottomCenter)
            .background(
              Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))
            ),
        )

        // Bookmark button (min 48dp touch target)
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clickable(onClick = onToggleBookmark),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(30.dp)
              .clip(CircleShape)
              .background(Color(0x99000000)),
          ) {
            Icon(
              imageVector = if (item.isBookmarked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = "علاقه‌مندی",
              tint = if (item.isBookmarked) PremiumRedStart else Color.White,
              modifier = Modifier.size(17.dp),
            )
          }
        }

        // Valid-only gold rating badge
        val validRating = remember(item.rating) { AnimeSiteHelpers.cleanValidRating(item.rating) }
        if (validRating.isNotBlank()) {
          Surface(
            color = Color(0xCC000000),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
          ) {
            Text(
              text = "★ $validRating",
              color = Color(0xFFFCD34D),
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
          }
        }
        Row(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(horizontal = 6.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (showSiteTag && item.siteName.isNotBlank()) {
            Surface(color = PremiumRedMid.copy(alpha = 0.9f), shape = RoundedCornerShape(5.dp)) {
              Text(
                text = item.siteName,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
              )
            }
          }
          if (item.badge.isNotBlank()) {
            Surface(color = Color(0xBF0F172A), shape = RoundedCornerShape(5.dp)) {
              Text(
                text = item.badge,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          lineHeight = 16.sp,
        )
        val sub = listOf(item.year, item.meta).filter { it.isNotBlank() }.joinToString(" • ")
        if (sub.isNotBlank()) {
          Text(
            text = sub,
            fontSize = 10.sp,
            color = extColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun AnimeErrorState(
  message: String,
  onRetry: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(24.dp),
    ) {
      Icon(
        Icons.Rounded.CloudOff,
        contentDescription = null,
        tint = PremiumRedStart,
        modifier = Modifier.size(44.dp),
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = extColors.textPrimary,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("تلاش مجدد", color = Color.White, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun AnimeEmptyState(
  title: String,
  subtitle: String,
) {
  val extColors = LocalCardinalColors.current
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(24.dp),
    ) {
      Icon(
        Icons.Rounded.MovieFilter,
        contentDescription = null,
        tint = extColors.textSecondary.copy(alpha = 0.6f),
        modifier = Modifier.size(46.dp),
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = extColors.textPrimary,
        textAlign = TextAlign.Center,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = extColors.textSecondary,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun AnimeShowcaseSkeleton(siteName: String) {
  val extColors = LocalCardinalColors.current
  val blockColor = if (CardinalApplication.effectiveUltraLowEnd) {
    Color(0xFF1F2436)
  } else {
    extColors.groupedBackground
  }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = blockColor,
      modifier = Modifier
        .fillMaxWidth()
        .height(216.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(color = PremiumRedMid, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
          Text(
            text = "در حال استخراج مستقیم از $siteName…",
            style = MaterialTheme.typography.bodySmall,
            color = extColors.textSecondary,
          )
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      repeat(3) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .aspectRatio(0.67f)
              .clip(RoundedCornerShape(14.dp))
              .background(blockColor),
          )
          Box(
            modifier = Modifier
              .fillMaxWidth(0.8f)
              .height(10.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(blockColor),
          )
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      repeat(3) {
        Box(
          modifier = Modifier
            .weight(1f)
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(blockColor),
        )
      }
    }
  }
}

@Composable
private fun AnimeGridSkeleton(
  statusText: String,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  val blockColor = if (CardinalApplication.effectiveUltraLowEnd) {
    Color(0xFF1F2436)
  } else {
    extColors.groupedBackground
  }
  Column(
    modifier = modifier
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      CircularProgressIndicator(color = PremiumRedMid, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
      Text(text = statusText, fontSize = 12.sp, color = extColors.textSecondary)
    }
    repeat(3) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(2) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = blockColor,
            modifier = Modifier.weight(1f),
          ) {
            Column {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(0.70f)
                  .background(blockColor.copy(alpha = 0.7f)),
              )
              Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(11.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(extColors.divider.copy(alpha = 0.45f)),
                )
                Box(
                  modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(9.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(extColors.divider.copy(alpha = 0.35f)),
                )
              }
            }
          }
        }
      }
    }
  }
}
