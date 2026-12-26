package com.example.ui.screens

import android.graphics.Bitmap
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
import com.example.ui.components.AnimePosterImage
import com.example.data.anime.AnimeSiteHelpers
import com.example.data.media.DownloadCategory
import com.example.data.media.DownloadState
import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeEpisodeBucket
import com.example.data.model.AnimeStreamLink
import com.example.data.model.isNativeVideo
import com.example.data.model.isPlayableVideo
import com.example.ui.components.openInChromeCustomTab
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.PremiumRedEnd
import com.example.ui.theme.PremiumRedMid
import com.example.ui.theme.PremiumRedStart
import com.example.ui.viewmodel.AnimeHubUiState
import com.example.util.Formatters
import kotlinx.coroutines.launch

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
  onResolveNinjaAction: (AnimeStreamLink, (com.example.data.anime.ResolvedNinjaStream?) -> Unit) -> Unit,
  onNinjaKeyProtected: (com.example.ui.viewmodel.KeyProtectedNinjaInfo) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  BackHandler(onBack = onBack)
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadManager = app.downloadManager
  val activeDownloads by downloadManager.activeTasksFlow.collectAsStateWithLifecycle()
  val lowRam = CardinalApplication.effectiveLowRam

  val detail = state.selectedDetail
  val heroTitle = detail?.title?.ifBlank { null } ?: state.detailFallbackTitle
  val heroPoster = detail?.poster?.ifBlank { null } ?: state.detailFallbackPoster.orEmpty()

  var synopsisExpanded by remember(state.detailUrl) { mutableStateOf(false) }

  val seasons = detail?.seasons.orEmpty()
  val activeSeasonBucket = remember(seasons, state.selectedSeason) {
    seasons.firstOrNull { it.season == state.selectedSeason } ?: seasons.firstOrNull()
  }

  val seasonQualities = remember(activeSeasonBucket) {
    val qSet = linkedSetOf<String>()
    activeSeasonBucket?.episodes.orEmpty().forEach { ep ->
      ep.downloads.forEach { d -> if (d.quality.isNotBlank() && !d.isDir) qSet.add(d.quality) }
      ep.streams.forEach { s -> if (s.quality.isNotBlank()) qSet.add(s.quality) }
    }
    listOf("all") + qSet
  }

  val visibleEpisodes = remember(activeSeasonBucket, state.selectedQualityFilter) {
    val eps = activeSeasonBucket?.episodes.orEmpty()
    val qFilter = state.selectedQualityFilter
    if (qFilter == "all") eps
    else eps.mapNotNull { ep ->
      val dls = ep.downloads.filter { it.isDir || it.quality.equals(qFilter, ignoreCase = true) }
      val sts = ep.streams.filter { it.quality.equals(qFilter, ignoreCase = true) }
      if (dls.isEmpty() && sts.isEmpty()) null
      else ep.copy(downloads = dls, streams = sts)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(extColors.listBackground),
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 40.dp),
    ) {
      // Hero Banner
      item(key = "hero") {
        Box(
          modifier = Modifier.fillMaxWidth(),
        ) {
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
                  listOf(Color(0xC8140C1C), Color(0xF014101C), extColors.listBackground)
                )
              ),
          )
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .statusBarsPadding()
              .padding(bottom = 14.dp),
          ) {
            // Top bar overlay
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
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
              Text(
                text = detail?.siteName?.ifBlank { null } ?: "جزئیات اثر",
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = onRefresh) {
                Icon(
                  Icons.Rounded.Refresh,
                  contentDescription = "تازه‌سازی",
                  tint = Color.White,
                )
              }
              if (detail != null) {
                IconButton(
                  onClick = { onToggleBookmark(detail) },
                  modifier = Modifier.testTag("anime_detail_bookmark_button"),
                ) {
                  Icon(
                    imageVector = if (detail.isBookmarked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "علاقه‌مندی",
                    tint = if (detail.isBookmarked) PremiumRedStart else Color.White,
                  )
                }
              }
            }

            // Poster + Meta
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
                modifier = Modifier
                  .width(126.dp)
                  .height(182.dp),
              ) {
                AnimePosterImage(
                  url = heroPoster,
                  siteBaseUrl = siteBaseUrl,
                  contentDescription = heroTitle,
                  contentScale = ContentScale.Crop,
                  widthPx = 480,
                  heightPx = 680,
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
                    MetaPill(text = detail!!.year, bg = Color(0x28FFFFFF), fg = Color.White)
                  }
                  detail?.genres.orEmpty().take(5).forEach { g ->
                    MetaPill(text = g, bg = PremiumRedMid.copy(alpha = 0.25f), fg = Color(0xFFFFE4E6))
                  }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  if (detail != null) {
                    OutlinedButton(
                      onClick = { onToggleBookmark(detail) },
                      border = BorderStroke(1.dp, if (detail.isBookmarked) PremiumRedStart else Color.White.copy(alpha = 0.35f)),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Icon(
                        if (detail.isBookmarked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = if (detail.isBookmarked) PremiumRedStart else Color.White,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(Modifier.width(4.dp))
                      Text(
                        text = if (detail.isBookmarked) "ذخیره‌شده" else "علاقه‌مندی",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                  val pageUrl = detail?.url ?: state.detailUrl
                  if (pageUrl.startsWith("http")) {
                    OutlinedButton(
                      onClick = {
                        if (!openInChromeCustomTab(context, pageUrl)) {
                          onShowMessage("باز کردن مرورگر ممکن نشد.")
                        }
                      },
                      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                      )
                      Spacer(Modifier.width(4.dp))
                      Text(
                        text = "باز کردن",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                }
              }
            }

            // Quick Action Bar: ▶ Play | 📤 Share | ❤️ Bookmark | ↻ Refresh
            if (detail != null) {
              val firstPlayableStream = remember(activeSeasonBucket) {
                activeSeasonBucket?.episodes?.firstNotNullOfOrNull { ep ->
                  ep.streams.firstOrNull() ?: ep.downloads.firstOrNull { !it.isDir && it.isPlayableVideo() }?.let { dl ->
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
                }
              }
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (firstPlayableStream != null) {
                  Button(
                    onClick = {
                      if (firstPlayableStream.playerType == "hexdl_external" ||
                        firstPlayableStream.url.contains("hexdl.com/player/", ignoreCase = true)
                      ) {
                        if (!openInChromeCustomTab(context, firstPlayableStream.url)) {
                          onOpenWebView(firstPlayableStream)
                        }
                      } else if (firstPlayableStream.playerType == "anime_ninja_vod" || firstPlayableStream.isNativeVideo()) {
                        onPlayNative(firstPlayableStream)
                      } else {
                        onOpenWebView(firstPlayableStream)
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("anime_detail_quick_play"),
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("پخش", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                  }
                }
                OutlinedButton(
                  onClick = { onShare(detail) },
                  border = BorderStroke(1.dp, PremiumRedStart.copy(alpha = 0.65f)),
                  colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0x33000000)),
                  shape = RoundedCornerShape(12.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("anime_detail_share_button"),
                ) {
                  Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("اشتراک", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
                IconButton(
                  onClick = { onToggleBookmark(detail) },
                  modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x44000000)),
                ) {
                  Icon(
                    imageVector = if (detail.isBookmarked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "علاقه‌مندی",
                    tint = if (detail.isBookmarked) PremiumRedStart else Color.White,
                  )
                }
                IconButton(
                  onClick = onRefresh,
                  modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x44000000)),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = "تازه‌سازی", tint = Color.White)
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
                text = "در حال استخراج قسمت‌ها و لینک‌ها روی گوشی…",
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

        // Notice Card (VPN-off / VOD / Directory)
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
                  shape = RoundedCornerShape(12.dp),
                  color = if (selected) PremiumRedMid else extColors.groupedBackground,
                  border = BorderStroke(1.dp, if (selected) PremiumRedMid else extColors.divider),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("anime_season_tab_${seasonBucket.season}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = seasonBucket.label,
                      color = if (selected) Color.White else extColors.textPrimary,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.sp,
                    )
                    Text(
                      text = "(${Formatters.formatInt(seasonBucket.episodes.size)})",
                      color = if (selected) Color.White.copy(alpha = 0.85f) else extColors.textSecondary,
                      fontSize = 11.sp,
                    )
                  }
                }
              }
            }
          }
        }

        // Quality Filter Chips
        if (seasonQualities.size > 2) {
          item(key = "quality_row") {
            LazyRow(
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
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

        // Batch Copy Links Bar (all sites + Animex extract-all)
        val hasDirsToExtract = detail.downloads.any { it.isDir }
        val activeSeasonNum = activeSeasonBucket?.season ?: 1
        val batchGroups = AnimeSiteHelpers.extractQualityGroups(detail, activeSeasonNum)
        if (batchGroups.isNotEmpty() || hasDirsToExtract) {
          item(key = "batch_copy_bar") {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "کپی دسته‌ای لینک‌ها",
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
                        Text("⚡ استخراج و کپی همه لینک‌ها", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Episode Bucket Cards
        if (visibleEpisodes.isEmpty()) {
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
                  text = "می‌توانید از دکمه «باز کردن» در بالا استفاده کنید.",
                  color = extColors.textSecondary,
                  style = MaterialTheme.typography.bodySmall,
                )
              }
            }
          }
        } else {
          items(visibleEpisodes, key = { "${activeSeasonBucket?.season}_${it.episode}_${it.label}" }) { ep ->
            AnimeEpisodeBucketCard(
              bucket = ep,
              heroTitle = heroTitle,
              siteBaseUrl = siteBaseUrl,
              activeDownloads = activeDownloads,
              extractingDirUrls = state.extractingDirUrls,
              onPlayNative = onPlayNative,
              onOpenWebView = onOpenWebView,
              onExtractDir = onExtractDir,
              onStartDownload = { dl ->
                scope.launch {
                  val safeTitle = heroTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(50)
                  val ext = dl.url.substringBefore('?').substringAfterLast('.', "mp4").take(5)
                  val fileName = "${safeTitle}_S${dl.season}_E${dl.episode}_${dl.quality}.$ext"
                  onShowMessage("دانلود آغاز شد: ${dl.quality}")
                  val res = downloadManager.download(
                    url = dl.url,
                    suggestedFileName = fileName,
                    category = DownloadCategory.VIDEO,
                    chatTitle = heroTitle,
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
                  val directUrl = resolved?.directMp4Url?.takeIf { it.isNotBlank() }
                    ?: resolved?.m3u8Url?.takeIf { it.isNotBlank() }
                  if (directUrl.isNullOrBlank() || resolved?.keyProtected == true) {
                    onNinjaKeyProtected(
                      com.example.ui.viewmodel.KeyProtectedNinjaInfo(
                        stream = stream,
                        animeTitle = heroTitle.ifBlank { stream.label },
                        subtitleUrl = resolved?.subtitleUrl.orEmpty(),
                        watchUrl = stream.url,
                        keyProtected = resolved?.keyProtected == true,
                      )
                    )
                  } else {
                    clipboard.setText(AnnotatedString(directUrl))
                    if (directUrl.contains(".mp4", ignoreCase = true) && !directUrl.contains(".m3u8", ignoreCase = true)) {
                      onShowMessage("لینک مستقیم کپی شد و دانلود آغاز شد.")
                      scope.launch {
                        val safeTitle = heroTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(50)
                        val fileName = "${safeTitle}_S${stream.season}_E${stream.episode}.mp4"
                        val res = downloadManager.download(
                          url = directUrl,
                          suggestedFileName = fileName,
                          category = DownloadCategory.VIDEO,
                          chatTitle = heroTitle,
                        )
                        when (res) {
                          is DownloadState.Completed -> onShowMessage("دانلود کامل شد.")
                          is DownloadState.Failed -> onShowMessage(res.message)
                          else -> Unit
                        }
                      }
                    } else {
                      onShowMessage("لینک پخش مستقیم (HLS) در کلیپ‌بورد کپی شد.")
                    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimeEpisodeBucketCard(
  bucket: AnimeEpisodeBucket,
  heroTitle: String,
  siteBaseUrl: String,
  activeDownloads: Map<String, DownloadState>,
  extractingDirUrls: Set<String>,
  onPlayNative: (AnimeStreamLink) -> Unit,
  onOpenWebView: (AnimeStreamLink) -> Unit,
  onExtractDir: (AnimeDownloadLink) -> Unit,
  onStartDownload: (AnimeDownloadLink) -> Unit,
  onCancelDownload: (String) -> Unit,
  onExportDownload: (DownloadState.Completed) -> Unit,
  onCopyUrl: (String) -> Unit,
  onResolveNinjaAction: (AnimeStreamLink) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  val lowRam = CardinalApplication.effectiveLowRam

  Surface(
    color = extColors.groupedBackground,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(0.5.dp, extColors.divider),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 6.dp),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Episode Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (bucket.thumbnail.isNotBlank()) {
          AnimePosterImage(
            url = bucket.thumbnail,
            siteBaseUrl = siteBaseUrl,
            contentDescription = bucket.label,
            contentScale = ContentScale.Crop,
            widthPx = 360,
            heightPx = 202,
            modifier = Modifier
              .width(84.dp)
              .height(50.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF1F2433)),
          )
        }
        Surface(
          color = PremiumRedMid.copy(alpha = 0.14f),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = if (bucket.episode > 0) "قسمت ${AnimeSiteHelpers.toPersianDigits(bucket.episode)}" else "کامل",
            color = PremiumRedStart,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Text(
          text = bucket.label,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      }

      // Stream Links (Red)
      if (bucket.streams.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          bucket.streams.forEach { stream ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              Button(
                onClick = {
                  when {
                    stream.playerType == "hexdl_external" ||
                      stream.url.contains("hexdl.com/player/", ignoreCase = true) -> {
                      if (!openInChromeCustomTab(context, stream.url)) {
                        onOpenWebView(stream)
                      }
                    }
                    stream.playerType == "anime_ninja_vod" || stream.isNativeVideo() -> onPlayNative(stream)
                    else -> onOpenWebView(stream)
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                val sText = buildString {
                  append("پخش آنلاین ")
                  append(stream.seasonLabel)
                  if (stream.episode > 0) {
                    append(" • ")
                    append(stream.episodeLabel)
                  }
                  if (stream.quality.isNotBlank()) append(" (${stream.quality})")
                }
                Text(
                  text = sText,
                  color = Color.White,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
              }
              if (stream.playerType == "anime_ninja_vod") {
                OutlinedButton(
                  onClick = { onResolveNinjaAction(stream) },
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, OnlineEmerald.copy(alpha = 0.55f)),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Icon(
                    Icons.Rounded.Download,
                    contentDescription = null,
                    tint = OnlineEmerald,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text(
                    text = "دانلود / کپی",
                    color = OnlineEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                  )
                }
              } else {
                IconButton(
                  onClick = { onCopyUrl(stream.url) },
                  modifier = Modifier.size(48.dp),
                ) {
                  Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = "کپی لینک پخش",
                    tint = extColors.textSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }

      // Download & Directory Links
      if (bucket.downloads.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          bucket.downloads.forEach { dl ->
            if (dl.isDir) {
              val isExtracting = dl.url in extractingDirUrls
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                OutlinedButton(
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
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f)),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text(
                    text = "📁 ${dl.label.ifBlank { "پوشه ${dl.quality}" }}",
                    color = extColors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                  )
                }
                Button(
                  onClick = { onExtractDir(dl) },
                  enabled = !isExtracting,
                  colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  if (isExtracting) {
                    CircularProgressIndicator(
                      color = Color.White,
                      strokeWidth = 2.dp,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("در حال استخراج…", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  } else {
                    Text("⚡ استخراج فایل‌ها", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                  }
                }
              }
            } else {
              val dlState = activeDownloads[dl.url]
              DownloadActionChip(
                dl = dl,
                dlState = dlState,
                heroTitle = heroTitle,
                onStartDownload = { onStartDownload(dl) },
                onCancelDownload = { onCancelDownload(dl.url) },
                onPlayLocal = { localPath ->
                  onPlayNative(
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
                onPlayRemote = {
                  onPlayNative(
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
                onExport = { completed -> onExportDownload(completed) },
                onCopyUrl = { onCopyUrl(dl.url) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DownloadActionChip(
  dl: AnimeDownloadLink,
  dlState: DownloadState?,
  heroTitle: String,
  onStartDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onPlayLocal: (String) -> Unit,
  onPlayRemote: () -> Unit,
  onExport: (DownloadState.Completed) -> Unit,
  onCopyUrl: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val qualityLabel = buildString {
    append("⬇ ")
    append(dl.quality.ifBlank { "دانلود" })
    if (dl.subType.isNotBlank()) append(" • ${dl.subType}")
    if (dl.size.isNotBlank()) append(" (${dl.size})")
  }

  Surface(
    color = OnlineEmerald.copy(alpha = 0.12f),
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, OnlineEmerald.copy(alpha = 0.45f)),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      modifier = Modifier.padding(start = 4.dp, end = 2.dp),
    ) {
      when (dlState) {
        is DownloadState.Downloading -> {
          val pct = (dlState.progress * 100f).toInt().coerceIn(0, 100)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
          ) {
            CircularProgressIndicator(
              progress = { if (dlState.progress > 0f) dlState.progress else 0.15f },
              color = OnlineEmerald,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "${dl.quality} • ${Formatters.formatInt(pct)}٪",
              color = extColors.textPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          if (dl.isPlayableVideo()) {
            IconButton(onClick = onPlayRemote, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = "پخش", tint = PremiumRedStart, modifier = Modifier.size(20.dp))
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
            Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = OnlineEmerald, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(
              text = "پخش ${dl.quality}",
              color = OnlineEmerald,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          IconButton(onClick = { onExport(dlState) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.SaveAlt, contentDescription = "ذخیره در گالری", tint = extColors.textSecondary, modifier = Modifier.size(18.dp))
          }
        }

        else -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clickable(onClick = onStartDownload)
              .padding(horizontal = 10.dp, vertical = 10.dp),
          ) {
            Text(
              text = qualityLabel,
              color = OnlineEmerald,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
          }
          if (dl.isPlayableVideo()) {
            IconButton(onClick = onPlayRemote, modifier = Modifier.size(48.dp)) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = "پخش آنلاین $heroTitle", tint = PremiumRedStart, modifier = Modifier.size(20.dp))
            }
          }
          IconButton(onClick = onCopyUrl, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = "کپی لینک", tint = extColors.textSecondary, modifier = Modifier.size(17.dp))
          }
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
