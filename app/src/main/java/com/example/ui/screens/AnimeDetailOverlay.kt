package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.CardinalApplication
import com.example.data.anime.AnimeSiteHelpers
import com.example.data.anime.ResolvedNinjaStream
import com.example.data.media.CardinalDownloadManager
import com.example.data.media.DownloadCategory
import com.example.data.media.DownloadState
import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeEpisodeBucket
import com.example.data.model.AnimeStreamLink
import com.example.data.model.isNativeVideo
import com.example.data.model.isPlayableVideo
import com.example.ui.components.AnimePosterImage
import com.example.ui.components.openInChromeCustomTab
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.PremiumRedEnd
import com.example.ui.theme.PremiumRedMid
import com.example.ui.theme.PremiumRedStart
import com.example.ui.viewmodel.AnimeHubUiState
import com.example.ui.viewmodel.KeyProtectedNinjaInfo
import com.example.util.Formatters
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal val INVALID_FILENAME_CHARS_REGEX = Regex("[\\\\/:*?\"<>|]")
private val INVALID_QUALITY_CHARS_REGEX = Regex("[^a-zA-Z0-9._-]")

private sealed class QualityRowItem(val key: String) {
  data class StreamRow(val stream: AnimeStreamLink) : QualityRowItem("st_${stream.url}")
  data class DownloadRow(val dl: AnimeDownloadLink) : QualityRowItem("dl_${dl.url}")
}

private fun qualityBadgeColor(quality: String, isStream: Boolean): Color {
  val q = quality.lowercase()
  return when {
    q.contains("x265") || q.contains("hevc") -> Color(0xFF0891B2) // cyan
    q.contains("1080") || q.contains("2160") || q.contains("4k") -> Color(0xFF4F46E5) // indigo
    q.contains("720") -> Color(0xFF059669) // emerald
    q.contains("480") || q.contains("360") -> Color(0xFFD97706) // amber
    isStream || q.contains("vod") || q.contains("hls") || q.contains("web") || q.contains("vip") -> Color(0xFFDC2626) // red
    else -> Color(0xFF475569)
  }
}

private fun sourceEmojiFor(siteKey: String): String = when (siteKey.lowercase()) {
  "animex" -> "🔥"
  "f2mtv" -> "🎬"
  "anime_ninja" -> "🥷"
  "hexdl" -> "⚡"
  "zardfilm" -> "💛"
  "animenub" -> "🌟"
  "animster" -> "🌀"
  else -> "🎬"
}

private fun matchesEdition(text: String, editionFilter: String): Boolean = when (editionFilter) {
  "dub" -> text.contains("دوبله", ignoreCase = true) || text.contains("dub", ignoreCase = true)
  "sub" -> text.contains("زیرنویس", ignoreCase = true) || text.contains("sub", ignoreCase = true)
  else -> true
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimeDetailOverlay(
  state: AnimeHubUiState,
  siteBaseUrl: String,
  onBack: () -> Unit,
  onRefresh: () -> Unit,
  onToggleBookmark: (AnimeDetailResult) -> Unit,
  onSelectSeason: (Int) -> Unit,
  onSelectQuality: (String) -> Unit,
  onOpenEpisodeGroup: (String) -> Unit,
  onExtractDir: (AnimeDownloadLink) -> Unit,
  onPlayNative: (AnimeStreamLink) -> Unit,
  onOpenWebView: (AnimeStreamLink) -> Unit,
  onShare: (AnimeDetailResult) -> Unit,
  onExtractAllAndCopy: ((List<String>) -> Unit) -> Unit,
  onResolveNinjaAction: (AnimeStreamLink, (ResolvedNinjaStream?) -> Unit) -> Unit,
  onNinjaKeyProtected: (KeyProtectedNinjaInfo) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  BackHandler(onBack = onBack)
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadManager = app.downloadManager

  val detail = state.selectedDetail
  val heroTitle = detail?.title?.ifBlank { null } ?: state.detailFallbackTitle
  val heroPoster = detail?.poster?.ifBlank { null } ?: state.detailFallbackPoster.orEmpty()
  val activeSiteKey = detail?.siteKey?.ifBlank { null } ?: state.detailSiteKey

  var synopsisExpanded by remember(state.detailUrl) { mutableStateOf(false) }
  var editionFilter by remember(state.detailUrl, state.selectedSeason) { mutableStateOf("all") }
  var sortNewestFirst by remember(state.detailUrl, state.selectedSeason) { mutableStateOf(false) }

  val seasons = detail?.seasons.orEmpty()
  val activeSeasonBucket = remember(seasons, state.selectedSeason) {
    seasons.firstOrNull { it.season == state.selectedSeason } ?: seasons.firstOrNull()
  }

  val totalEpisodesCount = remember(seasons) {
    seasons.sumOf { s -> s.episodes.count { it.episode > 0 } }
  }

  val seasonQualities = remember(activeSeasonBucket) {
    val qSet = linkedSetOf<String>()
    activeSeasonBucket?.episodes.orEmpty().forEach { ep ->
      ep.downloads.forEach { d -> if (d.quality.isNotBlank() && !d.isDir) qSet.add(d.quality) }
      ep.streams.forEach { s -> if (s.quality.isNotBlank()) qSet.add(s.quality) }
    }
    listOf("all") + qSet
  }

  val hasBothDubAndSub = remember(activeSeasonBucket) {
    var hasDub = false
    var hasSub = false
    activeSeasonBucket?.episodes.orEmpty().forEach { ep ->
      ep.downloads.forEach { dl ->
        if (!dl.isDir) {
          val ctx = "${dl.subType} ${dl.label}"
          if (matchesEdition(ctx, "dub")) hasDub = true
          if (matchesEdition(ctx, "sub")) hasSub = true
        }
      }
      ep.streams.forEach { st ->
        if (matchesEdition(st.label, "dub")) hasDub = true
        if (matchesEdition(st.label, "sub")) hasSub = true
      }
    }
    hasDub && hasSub
  }

  // Separate Animex unextracted server folders from episode cards
  val serverDirs = remember(activeSeasonBucket) {
    activeSeasonBucket?.episodes.orEmpty()
      .flatMap { it.downloads }
      .filter { it.isDir }
      .distinctBy { it.url }
  }

  val visibleEpisodes = remember(activeSeasonBucket, state.selectedQualityFilter, editionFilter, sortNewestFirst) {
    val qFilter = state.selectedQualityFilter
    val filtered = activeSeasonBucket?.episodes.orEmpty().mapNotNull { ep ->
      val dls = ep.downloads.filter { dl ->
        !dl.isDir &&
          (qFilter == "all" || dl.quality.equals(qFilter, ignoreCase = true)) &&
          matchesEdition("${dl.subType} ${dl.label}", editionFilter)
      }
      val sts = ep.streams.filter { st ->
        (qFilter == "all" || st.quality.equals(qFilter, ignoreCase = true)) &&
          (editionFilter == "all" || matchesEdition(st.label, editionFilter))
      }
      if (dls.isEmpty() && sts.isEmpty()) null
      else ep.copy(downloads = dls, streams = sts)
    }
    if (sortNewestFirst && filtered.size >= 6) {
      val specials = filtered.filter { it.episode <= 0 }
      val numbered = filtered.filter { it.episode > 0 }.sortedByDescending { it.episode }
      numbered + specials
    } else {
      filtered
    }
  }

  val firstPlayableStream = remember(activeSeasonBucket, heroTitle, state.detailSiteKey) {
    val isHexdl = state.detailSiteKey.equals("hexdl", ignoreCase = true)
    activeSeasonBucket?.episodes?.firstNotNullOfOrNull { ep ->
      val toDirectStream: (AnimeDownloadLink) -> AnimeStreamLink = { dl ->
        AnimeStreamLink(
          label = "$heroTitle • ${dl.episodeLabel} (${dl.quality})",
          quality = dl.quality,
          season = dl.season,
          seasonLabel = dl.seasonLabel,
          episode = dl.episode,
          episodeLabel = dl.episodeLabel,
          url = dl.url,
          playerType = "video",
        )
      }
      val directNonGapfilmDl = ep.downloads.firstOrNull {
        !it.isDir && it.isPlayableVideo() && !AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(it.url)
      }?.let(toDirectStream)
      val anyDirectDl = ep.downloads.firstOrNull { !it.isDir && it.isPlayableVideo() }?.let(toDirectStream)
      val hexdlPlayerStream = ep.streams.firstOrNull {
        it.playerType == "hexdl_external" || it.url.contains("hexdl.com/player/", ignoreCase = true)
      }
      val nonExternalStream = ep.streams.firstOrNull {
        it.playerType != "hexdl_external" && !it.url.contains("hexdl.com/player/", ignoreCase = true)
      }
      if (isHexdl) {
        directNonGapfilmDl ?: hexdlPlayerStream ?: anyDirectDl
      } else {
        nonExternalStream ?: ep.streams.firstOrNull() ?: anyDirectDl
      }
    }
  }

  fun launchStream(stream: AnimeStreamLink) {
    if (stream.playerType == "hexdl_external" ||
      stream.url.contains("hexdl.com/player/", ignoreCase = true) ||
      stream.playerType == "anime_ninja_vod" ||
      stream.playerType == "animenub_play" ||
      stream.isNativeVideo()
    ) {
      onPlayNative(stream)
    } else {
      onOpenWebView(stream)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(extColors.listBackground),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 44.dp),
    ) {
      // ==================== Clean v4.8.0 Hero (zero duplicate buttons!) ====================
      item(key = "hero") {
        Box(modifier = Modifier.fillMaxWidth()) {
          if (heroPoster.isNotBlank()) {
            AnimePosterImage(
              url = heroPoster,
              siteBaseUrl = siteBaseUrl,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              widthPx = 480,
              heightPx = 320,
              modifier = Modifier.matchParentSize(),
            )
          }
          Box(
            modifier = Modifier
              .matchParentSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color(0xC8110B18), Color(0xF012101B), extColors.listBackground)
                )
              ),
          )
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .padding(bottom = 14.dp),
          ) {
            // TopBar (4 clean elements: Back | Source Pill | Open Source | Refresh)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("anime_detail_back_button"),
              ) {
                Icon(
                  Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = "بازگشت",
                  tint = Color.White,
                )
              }
              Box(modifier = Modifier.weight(1f)) {
                Surface(
                  color = Color(0x55000000),
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.2f)),
                ) {
                  Text(
                    text = "${sourceEmojiFor(activeSiteKey)} ${detail?.siteName?.ifBlank { null } ?: "جزئیات اثر"}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                  )
                }
              }
              val pageUrl = detail?.url ?: state.detailUrl
              if (pageUrl.startsWith("http")) {
                IconButton(
                  onClick = {
                    if (!openInChromeCustomTab(context, pageUrl)) {
                      onShowMessage("باز کردن مرورگر ممکن نشد.")
                    }
                  },
                  modifier = Modifier.testTag("anime_detail_open_source_button"),
                ) {
                  Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "باز کردن منبع اصلی",
                    tint = Color.White,
                  )
                }
              }
              IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("anime_detail_refresh_button"),
              ) {
                Icon(
                  Icons.Rounded.Refresh,
                  contentDescription = "تازه‌سازی",
                  tint = Color.White,
                )
              }
            }

            // Poster (2:3) + Title + Compact Glass Meta Pills
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF1F2433),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shadowElevation = if (CardinalApplication.effectiveUltraLowEnd) 0.dp else 4.dp,
                modifier = Modifier
                  .width(124.dp)
                  .height(184.dp),
              ) {
                AnimePosterImage(
                  url = heroPoster,
                  siteBaseUrl = siteBaseUrl,
                  contentDescription = heroTitle,
                  contentScale = ContentScale.Crop,
                  widthPx = 480,
                  heightPx = 720,
                  modifier = Modifier.fillMaxSize(),
                )
              }

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = heroTitle.ifBlank { "در حال دریافت…" },
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.ExtraBold,
                  color = Color.White,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                  lineHeight = 23.sp,
                )

                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  val validRating = remember(detail?.rating) { AnimeSiteHelpers.cleanValidRating(detail?.rating) }
                  if (validRating.isNotBlank()) {
                    MetaPill(text = "★ $validRating", bg = Color(0x33FCD34D), fg = Color(0xFFFCD34D))
                  }
                  if (!detail?.year.isNullOrBlank()) {
                    MetaPill(text = "📅 ${detail.year}", bg = Color(0x28FFFFFF), fg = Color.White)
                  }
                  if (seasons.isNotEmpty()) {
                    val countLabel = buildString {
                      append("${AnimeSiteHelpers.toPersianDigits(seasons.size)} فصل")
                      if (totalEpisodesCount > 0) {
                        append(" • ${AnimeSiteHelpers.toPersianDigits(totalEpisodesCount)} قسمت")
                      }
                    }
                    MetaPill(text = countLabel, bg = Color(0x26FFFFFF), fg = Color(0xFFE2E8F0))
                  }
                  detail?.genres.orEmpty().take(5).forEach { g ->
                    MetaPill(text = g, bg = PremiumRedMid.copy(alpha = 0.25f), fg = Color(0xFFFFE4E6))
                  }
                }
              }
            }

            // Single Unified Primary Action Bar: ▶ شروع تماشا | 📤 اشتراک‌گذاری | ♥ (ONLY ONCE!)
            if (detail != null) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (firstPlayableStream != null) {
                  Surface(
                    onClick = { launchStream(firstPlayableStream) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .testTag("anime_detail_quick_play"),
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.horizontalGradient(listOf(PremiumRedStart, PremiumRedEnd)))
                        .padding(horizontal = 14.dp),
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Icon(
                          Icons.Rounded.PlayArrow,
                          contentDescription = null,
                          tint = Color.White,
                          modifier = Modifier.size(20.dp),
                        )
                        Text(
                          text = "شروع تماشا",
                          color = Color.White,
                          fontWeight = FontWeight.ExtraBold,
                          fontSize = 13.sp,
                          maxLines = 1,
                        )
                      }
                    }
                  }
                }
                OutlinedButton(
                  onClick = { onShare(detail) },
                  border = BorderStroke(1.dp, PremiumRedStart.copy(alpha = 0.6f)),
                  colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0x33000000)),
                  shape = RoundedCornerShape(14.dp),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                  modifier = Modifier
                    .then(if (firstPlayableStream == null) Modifier.weight(1f) else Modifier)
                    .height(48.dp)
                    .testTag("anime_detail_share_button"),
                ) {
                  Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("اشتراک‌گذاری", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
                Surface(
                  onClick = { onToggleBookmark(detail) },
                  shape = RoundedCornerShape(14.dp),
                  color = if (detail.isBookmarked) PremiumRedMid.copy(alpha = 0.28f) else Color(0x44000000),
                  border = BorderStroke(1.dp, if (detail.isBookmarked) PremiumRedStart else Color.White.copy(alpha = 0.25f)),
                  modifier = Modifier
                    .size(48.dp)
                    .testTag("anime_detail_bookmark_button"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (detail.isBookmarked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                      contentDescription = if (detail.isBookmarked) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                      tint = if (detail.isBookmarked) PremiumRedStart else Color.White,
                      modifier = Modifier.size(21.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Loading / Error states
      if (state.isLoadingDetail && detail == null) {
        item(key = "loading") {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              CircularProgressIndicator(color = PremiumRedMid)
              Text(
                text = "در حال دریافت اطلاعات و لینک‌ها…",
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.textSecondary,
              )
            }
          }
        }
      } else if (state.detailError != null && detail == null) {
        item(key = "error") {
          Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = PremiumRedStart, modifier = Modifier.size(40.dp))
            Text(text = state.detailError, color = extColors.textPrimary)
            Button(
              onClick = onRefresh,
              colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("تلاش مجدد", color = Color.White)
            }
          }
        }
      }

      if (detail != null) {
        // Collapsible Synopsis
        if (detail.description.isNotBlank()) {
          item(key = "synopsis") {
            Surface(
              onClick = { synopsisExpanded = !synopsisExpanded },
              color = extColors.groupedBackground,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(0.5.dp, extColors.divider),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = "خلاصه داستان",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = extColors.textPrimary,
                )
                Text(
                  text = detail.description,
                  style = MaterialTheme.typography.bodySmall,
                  color = extColors.textSecondary,
                  maxLines = if (synopsisExpanded) Int.MAX_VALUE else 3,
                  overflow = TextOverflow.Ellipsis,
                  lineHeight = 20.sp,
                )
                Text(
                  text = if (synopsisExpanded) "بستن" else "ادامه خلاصه…",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = PremiumRedStart,
                )
              }
            }
          }
        }

        // Notice Card (Anubis challenge / VPN-off / VOD / Directory)
        if (detail.notice.isNotBlank()) {
          item(key = "notice") {
            Surface(
              color = Color(0xFFFEF3C7).copy(alpha = 0.14f),
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Rounded.Info,
                  contentDescription = null,
                  tint = Color(0xFFF59E0B),
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = detail.notice,
                  style = MaterialTheme.typography.bodySmall,
                  color = extColors.textPrimary,
                  lineHeight = 19.sp,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }

        // Anime-Ninja Episode Groups Switcher
        if (detail.episodeGroups.isNotEmpty()) {
          item(key = "episode_groups") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "دسته‌بندی قسمت‌ها",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
                modifier = Modifier.padding(horizontal = 12.dp),
              )
              LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(detail.episodeGroups, key = { it.second }) { (label, groupUrl) ->
                  val isCurrent = groupUrl == detail.url
                  Surface(
                    onClick = { if (!isCurrent) onOpenEpisodeGroup(groupUrl) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCurrent) PremiumRedMid else extColors.groupedBackground,
                    border = BorderStroke(1.dp, if (isCurrent) PremiumRedMid else extColors.divider),
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                      Text(
                        text = label,
                        color = if (isCurrent) Color.White else extColors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Season Tabs
        if (seasons.size > 1) {
          item(key = "seasons_row") {
            LazyRow(
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              items(seasons, key = { it.season }) { seasonBucket ->
                val selected = seasonBucket.season == activeSeasonBucket?.season
                Surface(
                  onClick = { onSelectSeason(seasonBucket.season) },
                  shape = RoundedCornerShape(999.dp),
                  color = if (selected) PremiumRedMid else extColors.groupedBackground,
                  border = BorderStroke(1.dp, if (selected) PremiumRedMid else extColors.divider),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("anime_season_tab_${seasonBucket.season}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = "${seasonBucket.label} (${Formatters.formatInt(seasonBucket.episodes.size)})",
                      color = if (selected) Color.White else extColors.textPrimary,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.sp,
                    )
                  }
                }
              }
            }
          }
        }

        // Filter & Sort Bar: Quality + Edition (auto when Dub & Sub exist) + Sort (when >= 6 eps)
        val showSortToggle = (activeSeasonBucket?.episodes?.size ?: 0) >= 6
        if (seasonQualities.size > 2 || hasBothDubAndSub || showSortToggle) {
          item(key = "filters_sort_bar") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              if (hasBothDubAndSub || showSortToggle) {
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 12.dp),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  if (showSortToggle) {
                    item(key = "sort_toggle") {
                      FilterChip(
                        selected = sortNewestFirst,
                        onClick = { sortNewestFirst = !sortNewestFirst },
                        label = {
                          Text(
                            text = if (sortNewestFirst) "⬇️ جدیدترین قسمت" else "⬆️ از قسمت ۱",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                          )
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_sort_toggle"),
                      )
                    }
                  }
                  if (hasBothDubAndSub) {
                    item(key = "ed_all") {
                      FilterChip(
                        selected = editionFilter == "all",
                        onClick = { editionFilter = "all" },
                        label = { Text("همه نسخه‌ها", fontSize = 12.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_edition_all"),
                      )
                    }
                    item(key = "ed_dub") {
                      FilterChip(
                        selected = editionFilter == "dub",
                        onClick = { editionFilter = "dub" },
                        label = { Text("🎙 دوبله فارسی", fontSize = 12.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_edition_dub"),
                      )
                    }
                    item(key = "ed_sub") {
                      FilterChip(
                        selected = editionFilter == "sub",
                        onClick = { editionFilter = "sub" },
                        label = { Text("💬 زیرنویس فارسی", fontSize = 12.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("anime_edition_sub"),
                      )
                    }
                  }
                }
              }
              if (seasonQualities.size > 2) {
                LazyRow(
                  contentPadding = PaddingValues(horizontal = 12.dp),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  items(seasonQualities, key = { it }) { q ->
                    val selected = state.selectedQualityFilter.equals(q, ignoreCase = true)
                    FilterChip(
                      selected = selected,
                      onClick = { onSelectQuality(q) },
                      label = {
                        Text(
                          text = if (q == "all") "همه کیفیت‌ها" else q,
                          fontSize = 12.sp,
                          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                      },
                      modifier = Modifier.heightIn(min = 48.dp),
                    )
                  }
                }
              }
            }
          }
        }

        // Batch Copy Links Bar (ADM / IDM + Animex extract-all)
        val hasDirsToExtract = detail.downloads.any { it.isDir }
        val activeSeasonNum = activeSeasonBucket?.season ?: 1
        val batchGroups = AnimeSiteHelpers.extractQualityGroups(detail, activeSeasonNum)
        if (batchGroups.isNotEmpty() || hasDirsToExtract) {
          item(key = "batch_copy_bar") {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "📋 کپی دسته‌ای برای ADM / IDM",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
                modifier = Modifier.padding(horizontal = 12.dp),
              )
              LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                items(batchGroups, key = { "batch_${it.quality}" }) { group ->
                  Surface(
                    onClick = {
                      val joined = group.urls.joinToString("\n")
                      clipboard.setText(AnnotatedString(joined))
                      onShowMessage("لینک ${AnimeSiteHelpers.toPersianDigits(group.count)} قسمت (${group.quality}) کپی شد.")
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = OnlineEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, OnlineEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("anime_batch_copy_${group.quality}"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = OnlineEmerald,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = group.label,
                        color = OnlineEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                      )
                    }
                  }
                }
                if (hasDirsToExtract) {
                  item(key = "extract_all_and_copy") {
                    val isBusy = state.extractingDirUrls.isNotEmpty()
                    Button(
                      onClick = {
                        onExtractAllAndCopy { urls ->
                          if (urls.isNotEmpty()) {
                            clipboard.setText(AnnotatedString(urls.joinToString("\n")))
                            onShowMessage("لینک ${AnimeSiteHelpers.toPersianDigits(urls.size)} فایل استخراج و کپی شد.")
                          } else {
                            onShowMessage("فایل مستقیمی در پوشه‌ها یافت نشد.")
                          }
                        }
                      },
                      enabled = !isBusy,
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                      shape = RoundedCornerShape(12.dp),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                      modifier = Modifier.heightIn(min = 48.dp).testTag("anime_extract_all_copy"),
                    ) {
                      if (isBusy) {
                        CircularProgressIndicator(
                          color = Color.White,
                          strokeWidth = 2.dp,
                          modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("در حال استخراج…", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                      } else {
                        Text("⚡ استخراج و کپی همه پوشه‌ها", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Separate Amber-Bordered Server Folders Card (Animex ?dir=)
        if (serverDirs.isNotEmpty()) {
          item(key = "server_folders_card") {
            Surface(
              color = Color(0xFFFEF3C7).copy(alpha = 0.08f),
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("anime_server_folders_card"),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "📁 پوشه‌های سرور — برای نمایش قسمت‌ها استخراج کنید",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = Color(0xFFF59E0B),
                )
                serverDirs.forEachIndexed { idx, dl ->
                  val isExtracting = dl.url in state.extractingDirUrls
                  if (idx > 0) {
                    HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFF59E0B).copy(alpha = 0.25f))
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = dl.label.ifBlank { "پوشه ${dl.quality}" },
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.SemiBold,
                      color = extColors.textPrimary,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    Button(
                      onClick = { onExtractDir(dl) },
                      enabled = !isExtracting,
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                      shape = RoundedCornerShape(10.dp),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      if (isExtracting) {
                        CircularProgressIndicator(
                          color = Color.White,
                          strokeWidth = 2.dp,
                          modifier = Modifier.size(16.dp),
                        )
                      } else {
                        Text("⚡ استخراج قسمت‌ها", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                    IconButton(
                      onClick = {
                        onOpenWebView(
                          AnimeStreamLink(
                            label = dl.label,
                            quality = dl.quality,
                            season = dl.season,
                            seasonLabel = dl.seasonLabel,
                            episode = dl.episode,
                            episodeLabel = dl.episodeLabel,
                            url = dl.url,
                            playerType = "web",
                          )
                        )
                      },
                      modifier = Modifier.size(48.dp),
                    ) {
                      Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "باز کردن پوشه",
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Structured Episode Bucket Cards
        if (visibleEpisodes.isEmpty() && serverDirs.isEmpty()) {
          item(key = "no_episodes") {
            Surface(
              color = extColors.groupedBackground,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().padding(12.dp),
            ) {
              Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = extColors.textSecondary)
                Text(
                  text = "لینک دانلود یا پخش مستقیمی در این صفحه یافت نشد.",
                  color = extColors.textPrimary,
                  style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                  text = "می‌توانید از دکمه «باز کردن منبع اصلی» در بالا استفاده کنید.",
                  color = extColors.textSecondary,
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
          }
        } else {
          items(
            items = visibleEpisodes,
            key = { "${activeSeasonBucket?.season}_${it.episode}_${it.label}" },
            contentType = { "episode_bucket" },
          ) { ep ->
            AnimeEpisodeBucketCard(
              bucket = ep,
              heroTitle = heroTitle,
              siteBaseUrl = siteBaseUrl,
              downloadManager = downloadManager,
              onLaunchStream = ::launchStream,
              onStartDownload = { dl ->
                scope.launch {
                  val safeTitle = heroTitle.replace(INVALID_FILENAME_CHARS_REGEX, "_").take(50)
                  val safeQuality = dl.quality.replace(INVALID_QUALITY_CHARS_REGEX, "_")
                  val ext = AnimeSiteHelpers.safeVideoFileExtension(dl.url, fallback = "mp4")
                  val fileName = "${safeTitle}_S${dl.season}_E${dl.episode}_${safeQuality}.$ext"
                  onShowMessage("دانلود آغاز شد: ${dl.quality}")
                  val isHexdlSite = state.detailSiteKey.equals("hexdl", ignoreCase = true) ||
                    siteBaseUrl.contains("hexdl", ignoreCase = true)
                  val downloadReferer = if (isHexdlSite) {
                    "https://hexdl.com/"
                  } else {
                    (detail?.url?.ifBlank { siteBaseUrl } ?: siteBaseUrl)
                      .takeIf { it.startsWith("http", ignoreCase = true) }
                  }
                  val res = downloadManager.download(
                    url = dl.url,
                    suggestedFileName = fileName,
                    category = DownloadCategory.VIDEO,
                    chatTitle = heroTitle,
                    referer = downloadReferer,
                  )
                  when (res) {
                    is DownloadState.Completed -> onShowMessage("دانلود کامل شد.")
                    is DownloadState.Failed -> onShowMessage(res.message)
                    else -> Unit
                  }
                }
              },
              onCancelDownload = { url ->
                downloadManager.cancelDownload(url)
                onShowMessage("دانلود متوقف شد.")
              },
              onExportDownload = { dlState ->
                scope.launch {
                  downloadManager.exportToPublicDeviceStorage(context, dlState.record).fold(
                    onSuccess = { label -> onShowMessage("ذخیره شد در: $label") },
                    onFailure = { onShowMessage(it.message ?: "ذخیره در حافظه ناموفق بود.") },
                  )
                }
              },
              onCopyUrl = { url ->
                clipboard.setText(AnnotatedString(url))
                onShowMessage("لینک کپی شد.")
              },
              onResolveNinjaAction = { stream ->
                onResolveNinjaAction(stream) { resolved ->
                  val directMp4 = resolved?.directMp4Url?.takeIf {
                    it.isNotBlank() && it.contains(".mp4", ignoreCase = true) && !it.contains(".m3u8", ignoreCase = true)
                  }
                  if (directMp4 != null) {
                    onShowMessage("دانلود مستقیم آغاز شد.")
                    scope.launch {
                      val safeTitle = heroTitle.replace(INVALID_FILENAME_CHARS_REGEX, "_").take(50)
                      val fileName = "${safeTitle}_S${stream.season}_E${stream.episode}.mp4"
                      val downloadReferer = (detail?.url?.ifBlank { siteBaseUrl } ?: siteBaseUrl)
                        .takeIf { it.startsWith("http", ignoreCase = true) }
                      val res = downloadManager.download(
                        url = directMp4,
                        suggestedFileName = fileName,
                        category = DownloadCategory.VIDEO,
                        chatTitle = heroTitle,
                        referer = downloadReferer,
                      )
                      when (res) {
                        is DownloadState.Completed -> onShowMessage("دانلود کامل شد.")
                        is DownloadState.Failed -> onShowMessage(res.message)
                        else -> Unit
                      }
                    }
                  } else {
                    // Never silently start playback when user tapped Download — show clean 3-option dialog
                    onNinjaKeyProtected(
                      KeyProtectedNinjaInfo(
                        stream = stream,
                        animeTitle = heroTitle.ifBlank { stream.label },
                        subtitleUrl = resolved?.subtitleUrl.orEmpty(),
                        watchUrl = stream.url,
                        keyProtected = resolved?.keyProtected == true,
                        m3u8Url = resolved?.m3u8Url.orEmpty(),
                        isDownloadMode = true,
                      )
                    )
                  }
                }
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AnimeEpisodeBucketCard(
  bucket: AnimeEpisodeBucket,
  heroTitle: String,
  siteBaseUrl: String,
  downloadManager: CardinalDownloadManager,
  onLaunchStream: (AnimeStreamLink) -> Unit,
  onStartDownload: (AnimeDownloadLink) -> Unit,
  onCancelDownload: (String) -> Unit,
  onExportDownload: (DownloadState.Completed) -> Unit,
  onCopyUrl: (String) -> Unit,
  onResolveNinjaAction: (AnimeStreamLink) -> Unit,
) {
  val extColors = LocalCardinalColors.current

  val rows = remember(bucket) {
    buildList {
      bucket.streams.forEach { st ->
        // Avoid duplicating a direct download URL already displayed cleanly as a download row
        if (bucket.downloads.none { it.url == st.url }) {
          add(QualityRowItem.StreamRow(st))
        }
      }
      bucket.downloads.forEach { dl ->
        add(QualityRowItem.DownloadRow(dl))
      }
    }
  }

  var expanded by remember(bucket.episode, bucket.label) { mutableStateOf(false) }
  val needsCollapse = rows.size > 4
  val visibleRows = if (needsCollapse && !expanded) rows.take(3) else rows

  val quickPlayStream = remember(bucket, heroTitle, siteBaseUrl) {
    val isHexdl = siteBaseUrl.contains("hexdl", ignoreCase = true)
    val toDirectStream: (AnimeDownloadLink) -> AnimeStreamLink = { dl ->
      AnimeStreamLink(
        label = "$heroTitle • ${dl.episodeLabel} (${dl.quality})",
        quality = dl.quality,
        season = dl.season,
        seasonLabel = dl.seasonLabel,
        episode = dl.episode,
        episodeLabel = dl.episodeLabel,
        url = dl.url,
        playerType = "video",
      )
    }
    val directNonGapfilmDl = bucket.downloads.firstOrNull {
      !it.isDir && it.isPlayableVideo() && !AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(it.url)
    }?.let(toDirectStream)
    val anyDirectDl = bucket.downloads.firstOrNull { !it.isDir && it.isPlayableVideo() }?.let(toDirectStream)
    val hexdlPlayerStream = bucket.streams.firstOrNull {
      it.playerType == "hexdl_external" || it.url.contains("hexdl.com/player/", ignoreCase = true)
    }
    val hasOnlyHexdlExternal = bucket.streams.isNotEmpty() && bucket.streams.all {
      it.playerType == "hexdl_external" || it.url.contains("hexdl.com/player/", ignoreCase = true)
    }
    if (isHexdl || hasOnlyHexdlExternal) {
      directNonGapfilmDl ?: hexdlPlayerStream ?: anyDirectDl
    } else {
      bucket.streams.firstOrNull() ?: anyDirectDl
    }
  }

  val headerTitle = if (bucket.episode > 0) {
    "قسمت ${AnimeSiteHelpers.toPersianDigits(bucket.episode)}"
  } else {
    "نسخه سینمایی / کامل"
  }

  val summarySubtitle = remember(bucket, rows.size) {
    val parts = mutableListOf<String>()
    if (bucket.downloads.isNotEmpty() && bucket.streams.isNotEmpty()) {
      parts.add("پخش آنلاین + دانلود مستقیم")
    } else if (bucket.streams.isNotEmpty()) {
      parts.add("پخش آنلاین")
    } else {
      parts.add("${AnimeSiteHelpers.toPersianDigits(rows.size)} کیفیت")
    }
    val hasDub = bucket.downloads.any { matchesEdition("${it.subType} ${it.label}", "dub") }
    val hasSub = bucket.downloads.any { matchesEdition("${it.subType} ${it.label}", "sub") }
    when {
      hasDub && hasSub -> parts.add("دوبله و زیرنویس")
      hasDub -> parts.add("دوبله فارسی")
      hasSub -> parts.add("زیرنویس فارسی")
    }
    parts.joinToString(" • ")
  }

  Surface(
    color = extColors.groupedBackground,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(0.5.dp, extColors.divider),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 5.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Single-line Episode Header (no duplicate episode label!)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (bucket.thumbnail.isNotBlank()) {
          Box(
            modifier = Modifier
              .width(86.dp)
              .height(50.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF1F2433)),
          ) {
            AnimePosterImage(
              url = bucket.thumbnail,
              siteBaseUrl = siteBaseUrl,
              contentDescription = headerTitle,
              contentScale = ContentScale.Crop,
              widthPx = 320,
              heightPx = 180,
              modifier = Modifier.fillMaxSize(),
            )
            if (bucket.episode > 0) {
              Surface(
                color = Color(0xCC000000),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.align(Alignment.BottomStart).padding(3.dp),
              ) {
                Text(
                  text = AnimeSiteHelpers.toPersianDigits(bucket.episode),
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                )
              }
            }
          }
        } else {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .size(44.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(PremiumRedMid.copy(alpha = 0.14f)),
          ) {
            Text(
              text = if (bucket.episode > 0) {
                AnimeSiteHelpers.toPersianDigits(bucket.episode).padStart(2, '۰')
              } else {
                "🎬"
              },
              color = PremiumRedStart,
              fontWeight = FontWeight.ExtraBold,
              fontSize = if (bucket.episode > 0) 15.sp else 18.sp,
            )
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = headerTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = extColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = summarySubtitle,
            fontSize = 11.sp,
            color = extColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (quickPlayStream != null) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .size(48.dp)
              .clickable { onLaunchStream(quickPlayStream) }
              .testTag("episode_quick_play_${bucket.episode}"),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(PremiumRedStart, PremiumRedEnd))),
            ) {
              Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = "پخش $headerTitle",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }

      // Aligned Quality Rows separated by subtle 0.5.dp hairlines
      visibleRows.forEach { rowItem ->
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider.copy(alpha = 0.65f))
        when (rowItem) {
          is QualityRowItem.StreamRow -> {
            val st = rowItem.stream
            StreamQualityRow(
              stream = st,
              onPlay = { onLaunchStream(st) },
              onResolveNinja = { onResolveNinjaAction(st) },
              onCopyUrl = { onCopyUrl(st.url) },
            )
          }
          is QualityRowItem.DownloadRow -> {
            val dl = rowItem.dl
            val dlState by
              remember(dl.url, downloadManager) {
                downloadManager.activeTasksFlow.map { it[dl.url] }.distinctUntilChanged()
              }.collectAsStateWithLifecycle(initialValue = downloadManager.activeTasksFlow.value[dl.url])
            DownloadQualityRow(
              dl = dl,
              dlState = dlState,
              heroTitle = heroTitle,
              onPlayRemote = {
                onLaunchStream(
                  AnimeStreamLink(
                    label = "$heroTitle • ${dl.episodeLabel} (${dl.quality})",
                    quality = dl.quality,
                    season = dl.season,
                    seasonLabel = dl.seasonLabel,
                    episode = dl.episode,
                    episodeLabel = dl.episodeLabel,
                    url = dl.url,
                    playerType = "video",
                  )
                )
              },
              onPlayLocal = { localPath ->
                onLaunchStream(
                  AnimeStreamLink(
                    label = "$heroTitle • ${dl.episodeLabel} (${dl.quality})",
                    quality = dl.quality,
                    season = dl.season,
                    seasonLabel = dl.seasonLabel,
                    episode = dl.episode,
                    episodeLabel = dl.episodeLabel,
                    url = localPath,
                    playerType = "video",
                  )
                )
              },
              onStartDownload = { onStartDownload(dl) },
              onCancelDownload = { onCancelDownload(dl.url) },
              onExport = onExportDownload,
              onCopyUrl = { onCopyUrl(dl.url) },
            )
          }
        }
      }

      if (needsCollapse) {
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider.copy(alpha = 0.65f))
        val remaining = rows.size - 3
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Text(
            text = if (expanded) "جمع کردن کیفیت‌ها ▴" else "نمایش ${AnimeSiteHelpers.toPersianDigits(remaining)} کیفیت دیگر ▾",
            color = PremiumRedStart,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun StreamQualityRow(
  stream: AnimeStreamLink,
  onPlay: () -> Unit,
  onResolveNinja: () -> Unit,
  onCopyUrl: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val qLabel = stream.quality.ifBlank { "VOD" }
  val badgeColor = remember(qLabel) { qualityBadgeColor(qLabel, isStream = true) }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      color = badgeColor.copy(alpha = 0.16f),
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.45f)),
    ) {
      Text(
        text = qLabel,
        color = badgeColor,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      )
    }
    Text(
      text = if (stream.playerType == "anime_ninja_vod") "استریم مستقیم HLS" else "پخش آنلاین",
      color = extColors.textSecondary,
      fontSize = 11.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
      Icon(Icons.Rounded.PlayArrow, contentDescription = "پخش آنلاین", tint = PremiumRedStart, modifier = Modifier.size(21.dp))
    }
    if (stream.playerType == "anime_ninja_vod") {
      IconButton(onClick = onResolveNinja, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Rounded.Download, contentDescription = "دانلود یا کپی استریم", tint = OnlineEmerald, modifier = Modifier.size(20.dp))
      }
    } else {
      IconButton(onClick = onCopyUrl, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Rounded.ContentCopy, contentDescription = "کپی لینک پخش", tint = extColors.textSecondary, modifier = Modifier.size(18.dp))
      }
    }
  }
}

@Composable
private fun DownloadQualityRow(
  dl: AnimeDownloadLink,
  dlState: DownloadState?,
  heroTitle: String,
  onPlayRemote: () -> Unit,
  onPlayLocal: (String) -> Unit,
  onStartDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onExport: (DownloadState.Completed) -> Unit,
  onCopyUrl: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val qLabel = dl.quality.ifBlank { "HD" }
  val badgeColor = remember(qLabel) { qualityBadgeColor(qLabel, isStream = false) }
  val metaText = remember(dl.subType, dl.label, dl.size) {
    val parts = mutableListOf<String>()
    if (dl.subType.isNotBlank()) parts.add(dl.subType)
    else if (dl.label.contains("دوبله")) parts.add("دوبله فارسی")
    else if (dl.label.contains("زیرنویس")) parts.add("زیرنویس فارسی")
    if (dl.label.contains("BluRay", ignoreCase = true)) parts.add("BluRay")
    else if (dl.label.contains("WEB-DL", ignoreCase = true)) parts.add("WEB-DL")
    parts.joinToString(" • ")
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      color = badgeColor.copy(alpha = 0.16f),
      shape = RoundedCornerShape(8.dp),
      border = BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.45f)),
    ) {
      Text(
        text = qLabel,
        color = badgeColor,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      )
    }

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
      if (dlState is DownloadState.Downloading) {
        val pct = (dlState.progress * 100f).toInt().coerceIn(0, 100)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          CircularProgressIndicator(
            progress = { if (dlState.progress > 0f) dlState.progress else 0.15f },
            color = OnlineEmerald,
            strokeWidth = 2.dp,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "در حال دانلود • ${Formatters.formatInt(pct)}٪",
            color = OnlineEmerald,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      } else {
        if (metaText.isNotBlank()) {
          Text(
            text = metaText,
            color = extColors.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (dl.size.isNotBlank()) {
          Surface(
            color = extColors.textSecondary.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = dl.size,
              color = extColors.textPrimary.copy(alpha = 0.85f),
              fontSize = 10.sp,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
    }

    when (dlState) {
      is DownloadState.Downloading -> {
        if (dl.isPlayableVideo()) {
          IconButton(onClick = onPlayRemote, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "پخش آنلاین $heroTitle", tint = PremiumRedStart, modifier = Modifier.size(20.dp))
          }
        }
        IconButton(onClick = onCancelDownload, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Rounded.Close, contentDescription = "توقف دانلود", tint = PremiumRedStart, modifier = Modifier.size(20.dp))
        }
      }
      is DownloadState.Completed -> {
        TextButton(
          onClick = { onPlayLocal(dlState.record.localPath) },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("پخش آفلاین", color = OnlineEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = { onExport(dlState) }, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Rounded.SaveAlt, contentDescription = "ذخیره در گالری", tint = extColors.textSecondary, modifier = Modifier.size(18.dp))
        }
      }
      else -> {
        if (dl.isPlayableVideo()) {
          IconButton(onClick = onPlayRemote, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "پخش آنلاین $heroTitle", tint = PremiumRedStart, modifier = Modifier.size(20.dp))
          }
        }
        IconButton(onClick = onStartDownload, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Rounded.Download, contentDescription = "دانلود مستقیم", tint = OnlineEmerald, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = onCopyUrl, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Rounded.ContentCopy, contentDescription = "کپی لینک", tint = extColors.textSecondary, modifier = Modifier.size(17.dp))
        }
      }
    }
  }
}

@Composable
private fun MetaPill(
  text: String,
  bg: Color,
  fg: Color,
) {
  Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
    Text(
      text = text,
      color = fg,
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}
