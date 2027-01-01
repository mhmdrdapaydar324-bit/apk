package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DiscoverChannelDto
import com.example.data.model.UserDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.ui.components.*
import com.example.ui.theme.BannedRed
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.viewmodel.MainViewModel
import com.example.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DiscoverFilter(val apiType: String, val label: String) {
  ALL("all", "همه"),
  CHANNEL("channel", "کانال‌ها"),
  GROUP("group", "گروه‌ها"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchAndDiscoverScreen(
  repo: CardinalRepository,
  mainViewModel: MainViewModel,
  onBack: () -> Unit,
  onOpenChat: (Long) -> Unit,
  onPreviewChat: (Long) -> Unit = onOpenChat,
) {
  var query by remember { mutableStateOf("") }
  var selectedFilter by remember { mutableStateOf(DiscoverFilter.ALL) }
  var isLoading by remember { mutableStateOf(false) }
  var users by remember { mutableStateOf<List<UserDto>>(mainViewModel.uiState.value.cachedDiscoverUsers) }
  var groups by remember { mutableStateOf<List<DiscoverChannelDto>>(mainViewModel.uiState.value.cachedDiscoverGroups) }
  var channels by remember { mutableStateOf<List<DiscoverChannelDto>>(mainViewModel.uiState.value.cachedDiscoverChannels) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()
  var searchJob by remember { mutableStateOf<Job?>(null) }

  fun runSearch(q: String, filter: DiscoverFilter = selectedFilter, debounce: Boolean = false) {
    searchJob?.cancel()
    searchJob =
      scope.launch {
        if (debounce) delay(220L)
        val hasLocalData = users.isNotEmpty() || groups.isNotEmpty() || channels.isNotEmpty()
        if (q.isNotBlank() || !hasLocalData) isLoading = true
        errorMsg = null
        val trimmed = q.trim()
        if (trimmed.isNotEmpty()) {
          when (val gRes = repo.searchGlobal(trimmed)) {
            is ApiResult.Success -> {
              users = gRes.data.users.distinctBy { it.id }
              groups =
                if (filter == DiscoverFilter.CHANNEL) emptyList()
                else gRes.data.groups.distinctBy { it.id }
              channels =
                if (filter == DiscoverFilter.GROUP) emptyList()
                else gRes.data.channels.distinctBy { it.id }
            }
            is ApiResult.Error -> {
              errorMsg = gRes.message
            }
          }
        } else {
          val (uRes, cRes) =
            coroutineScope {
              val uDef = async { repo.searchUsers(null) }
              val cDef = async { repo.discoverChannels(query = null, type = filter.apiType) }
              uDef.await() to cDef.await()
            }
          var nextUsers = users
          var nextGroups = groups
          var nextChannels = channels
          if (uRes is ApiResult.Success) {
            nextUsers = uRes.data.users.distinctBy { it.id }
            users = nextUsers
          }
          if (cRes is ApiResult.Success) {
            val allItems =
              (cRes.data.items.ifEmpty { cRes.data.channels + cRes.data.groups }).distinctBy { it.id }
            nextGroups =
              if (cRes.data.groups.isNotEmpty()) cRes.data.groups.distinctBy { it.id }
              else allItems.filter { it.type == "group" }
            nextChannels =
              if (cRes.data.groups.isNotEmpty()) {
                cRes.data.channels.filter { it.type != "group" }.distinctBy { it.id }
              } else {
                allItems.filter { it.type != "group" }
              }
            if (filter == DiscoverFilter.GROUP) {
              nextChannels = emptyList()
            } else if (filter == DiscoverFilter.CHANNEL) {
              nextGroups = emptyList()
            }
            groups = nextGroups
            channels = nextChannels
          }
          if (filter == DiscoverFilter.ALL && (uRes is ApiResult.Success || cRes is ApiResult.Success)) {
            mainViewModel.updateDiscoverCache(nextUsers, nextGroups, nextChannels)
          }
          if (uRes is ApiResult.Error && cRes is ApiResult.Error) errorMsg = uRes.message
        }
        isLoading = false
      }
  }

  LaunchedEffect(Unit) { runSearch("", selectedFilter) }

  val extColors = LocalCardinalColors.current

  Scaffold(
    containerColor = extColors.groupedBackground,
    topBar = {
      Surface(color = extColors.topBarBackground, tonalElevation = 0.dp) {
        Column(modifier = Modifier.statusBarsPadding()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("discover_back_button")) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "بازگشت",
                tint = extColors.textPrimary,
              )
            }
            CardinalSoftTextField(
              value = query,
              onValueChange = {
                query = it
                runSearch(it, selectedFilter, debounce = true)
              },
              placeholder = "جست‌وجوی کاربر، گروه، کانال یا ${Formatters.ltrIsolate("@username")}...",
              leadingIcon = Icons.Default.Search,
              trailingContent = {
                if (query.isNotBlank()) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { mainViewModel.resolveUsername(query) }) {
                      Icon(
                        Icons.Default.AlternateEmail,
                        contentDescription = "باز کردن آیدی",
                        tint = extColors.accentText,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                    IconButton(
                      onClick = {
                        query = ""
                        runSearch("", selectedFilter)
                      }
                    ) {
                      Icon(
                        Icons.Default.Clear,
                        contentDescription = "پاک کردن",
                        tint = extColors.textSecondary,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                }
              },
              modifier = Modifier.weight(1f).clip(RoundedCornerShape(999.dp)).testTag("discover_search_input"),
            )
          }

          // Clean 3-option segmented bar
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                  if (extColors.isDark) Color(0xFF14171D)
                  else extColors.groupedBackground
                )
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            DiscoverFilter.entries.forEach { filter ->
              val isSelected = selectedFilter == filter
              Surface(
                onClick = {
                  selectedFilter = filter
                  runSearch(query, filter)
                },
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) extColors.accent else Color.Transparent,
                modifier =
                  Modifier.weight(1f)
                    .heightIn(min = 38.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("discover_filter_${filter.apiType}"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = filter.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) Color.White else extColors.textSecondary,
                  )
                }
              }
            }
          }
          HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
        }
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding = PaddingValues(vertical = 10.dp),
    ) {
      if (Formatters.isValidAsciiHandle(query)) {
        item(key = "resolve_btn", contentType = "action") {
          FilledTonalButton(
            onClick = { mainViewModel.resolveUsername(query) },
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = extColors.accentSoft,
                contentColor = extColors.accentText,
              ),
            modifier =
              Modifier.fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                .heightIn(min = 48.dp)
                .testTag("discover_resolve_btn"),
          ) {
            Icon(Icons.Default.AlternateEmail, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("بررسی و باز کردن آیدی ${Formatters.formatHandle(query)}")
          }
        }
      }

      if (isLoading && users.isEmpty() && groups.isEmpty() && channels.isEmpty()) {
        item(key = "shimmer", contentType = "loading") {
          Box(modifier = Modifier.padding(bottom = 12.dp)) {
            ShimmerChatListPlaceholder(count = 6)
          }
        }
      }

      if (!errorMsg.isNullOrBlank()) {
        item(key = "error", contentType = "error") {
          Text(
            text = errorMsg.orEmpty(),
            color = BannedRed,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
          )
        }
      }

      if (users.isNotEmpty() && selectedFilter == DiscoverFilter.ALL) {
        item(key = "hdr_users", contentType = "section_header") {
          Text(
            text = "کاربران و مخاطبین",
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            fontWeight = FontWeight.SemiBold,
            color = extColors.accentText,
            modifier =
              Modifier.fillMaxWidth()
                .background(extColors.listBackground)
                .padding(horizontal = 16.dp, vertical = 10.dp),
          )
        }
        itemsIndexed(
          items = users,
          key = { _, u -> "u_${u.id}" },
          contentType = { _, _ -> "user_row" },
        ) { idx, user ->
          Column(modifier = Modifier.fillMaxWidth().background(extColors.listBackground)) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 66.dp)
                  .clickable {
                    mainViewModel.openUserProfilePreview(user.id)
                  }
                  .padding(horizontal = 14.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CardinalAvatar(
                title = user.customName ?: user.fullName,
                avatarUrl = user.avatarUrl,
                avatarColor = user.avatarColor,
                avatarIsHeavy = user.avatarIsHeavy,
                isOnline = user.isOnline,
                ringStyle = resolveAvatarRingStyle(user.isVerifiedBlue, user.isPremiumYellow),
                onlineBorderColor = extColors.listBackground,
                size = 48.dp,
                compactListMode = true,
              )
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = user.customName ?: user.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    color = extColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  VerifiedBadgesRow(
                    isVerifiedBlue = user.isVerifiedBlue,
                    isPremiumYellow = user.isPremiumYellow,
                    badgeSize = 15.dp,
                    isPremiumRed = Formatters.isRedBadgeActive(user.isPremiumRed || user.canAccessAnimeHome, user.redBadgeExpiresAt),
                  )
                }
                Text(
                  text =
                    listOfNotNull(
                        user.username?.takeIf { it.isNotBlank() }?.let { Formatters.formatHandle(it) },
                        user.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) },
                      )
                      .joinToString(" • "),
                  style = MaterialTheme.typography.bodyMedium,
                  color = extColors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            if (idx < users.lastIndex) {
              CardinalRowDivider(startIndent = 74.dp)
            } else {
              HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
            }
          }
        }
      }

      if (groups.isNotEmpty() && selectedFilter != DiscoverFilter.CHANNEL) {
        item(key = "hdr_groups", contentType = "section_header") {
          Column(modifier = Modifier.fillMaxWidth()) {
            if (users.isNotEmpty() && selectedFilter == DiscoverFilter.ALL) {
              Spacer(modifier = Modifier.height(12.dp))
            }
            Text(
              text = "گروه‌های عمومی",
              style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
              fontWeight = FontWeight.SemiBold,
              color = extColors.accentText,
              modifier =
                Modifier.fillMaxWidth()
                  .background(extColors.listBackground)
                  .padding(horizontal = 16.dp, vertical = 10.dp),
            )
          }
        }
        itemsIndexed(
          items = groups,
          key = { _, g -> "g_${g.id}" },
          contentType = { _, _ -> "discover_row" },
        ) { idx, item ->
          DiscoverRow(
            item = item,
            countUnit = "عضو",
            showRowDivider = idx < groups.lastIndex,
            onOpenChat = onOpenChat,
            onJoin = { id -> onPreviewChat(id) },
          )
        }
      }

      if (channels.isNotEmpty() && selectedFilter != DiscoverFilter.GROUP) {
        item(key = "hdr_channels", contentType = "section_header") {
          Column(modifier = Modifier.fillMaxWidth()) {
            if (
              (users.isNotEmpty() && selectedFilter == DiscoverFilter.ALL) ||
                (groups.isNotEmpty() && selectedFilter != DiscoverFilter.CHANNEL)
            ) {
              Spacer(modifier = Modifier.height(12.dp))
            }
            Text(
              text = "کانال‌های عمومی",
              style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
              fontWeight = FontWeight.SemiBold,
              color = extColors.accentText,
              modifier =
                Modifier.fillMaxWidth()
                  .background(extColors.listBackground)
                  .padding(horizontal = 16.dp, vertical = 10.dp),
            )
          }
        }
        itemsIndexed(
          items = channels,
          key = { _, c -> "c_${c.id}" },
          contentType = { _, _ -> "discover_row" },
        ) { idx, item ->
          DiscoverRow(
            item = item,
            countUnit = "مشترک",
            showRowDivider = idx < channels.lastIndex,
            onOpenChat = onOpenChat,
            onJoin = { id -> onPreviewChat(id) },
          )
        }
      }

      if (!isLoading && users.isEmpty() && groups.isEmpty() && channels.isEmpty() && errorMsg.isNullOrBlank()) {
        item(key = "empty", contentType = "empty") {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "نتیجه‌ای یافت نشد.",
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textSecondary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DiscoverRow(
  item: DiscoverChannelDto,
  countUnit: String,
  showRowDivider: Boolean,
  onOpenChat: (Long) -> Unit,
  onJoin: (Long) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val count = item.memberCount ?: item.subscriberCount
  Column(modifier = Modifier.fillMaxWidth().background(extColors.listBackground)) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clickable {
            if (item.isJoined) onOpenChat(item.id)
            else if (!item.isBanned) onJoin(item.id)
          }
          .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CardinalAvatar(
        title = item.title,
        avatarUrl = item.avatarUrl,
        avatarColor = item.avatarColor,
        avatarIsHeavy = item.avatarIsHeavy,
        ringStyle = resolveAvatarRingStyle(item.isVerifiedBlue, item.isPremiumYellow),
        size = 48.dp,
        compactListMode = true,
      )
      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = extColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          VerifiedBadgesRow(
            isVerifiedBlue = item.isVerifiedBlue,
            isPremiumYellow = item.isPremiumYellow,
            badgeSize = 15.dp,
          )
          if (item.isBanned) {
            Text(
              text = "مسدود",
              style = MaterialTheme.typography.labelSmall,
              color = BannedRed,
            )
          }
        }
        Text(
          text =
            "${Formatters.formatInt(count)} $countUnit" +
              (item.channelUsername?.takeIf { it.isNotBlank() }?.let { " • ${Formatters.formatHandle(it)}" } ?: ""),
          style = MaterialTheme.typography.bodySmall,
          color = extColors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (item.isJoined) {
        FilledTonalButton(
          onClick = { onOpenChat(item.id) },
          shape = RoundedCornerShape(999.dp),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = extColors.accentSoft,
              contentColor = extColors.accentText,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.heightIn(min = 34.dp).minimumInteractiveComponentSize(),
        ) {
          Text("عضو شدید", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
        }
      } else {
        FilledTonalButton(
          onClick = { onJoin(item.id) },
          enabled = !item.isBanned,
          shape = RoundedCornerShape(999.dp),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = extColors.accent,
              contentColor = Color.White,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.heightIn(min = 34.dp).minimumInteractiveComponentSize(),
        ) {
          Text("مشاهده", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, softWrap = false)
        }
      }
    }
    if (showRowDivider) {
      CardinalRowDivider(startIndent = 74.dp)
    } else {
      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
    }
  }
}
