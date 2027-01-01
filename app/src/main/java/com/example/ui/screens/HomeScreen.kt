package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.CardinalApplication
import com.example.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.local.ThemeMode
import com.example.data.model.AdDto
import com.example.data.model.BadgeStatusDto
import com.example.data.model.ChatDto
import com.example.data.model.ChatFolderDto
import com.example.data.model.DiscoverChannelDto
import com.example.ui.components.AvatarPickerRow
import com.example.ui.components.CardinalAlertDialog
import com.example.ui.components.CardinalAvatar
import com.example.ui.components.CardinalRowDivider
import com.example.ui.components.CardinalTextField
import com.example.ui.components.CardinalTypingDots
import com.example.ui.components.ChatPeekPreviewDialog
import com.example.ui.components.DeliveryTicks
import com.example.ui.components.EmojiStatusSheet
import com.example.ui.components.FoldersManagerSheet
import com.example.ui.components.OfficialBotBadge
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.ShimmerChatListPlaceholder
import com.example.ui.components.VerifiedBadgesRow
import com.example.ui.components.VipChip
import com.example.ui.components.resolveAvatarRingStyle
import com.example.ui.theme.*
import com.example.ui.viewmodel.ChatFilterTab
import com.example.ui.viewmodel.HomeTabItem
import com.example.ui.viewmodel.MainViewModel
import com.example.util.AdTargetParser
import com.example.util.Formatters
import com.example.util.GlassButtonParser
import com.example.util.ParsedTarget
import com.example.util.effectiveIsVerifiedBlue
import com.example.util.hasVipOrOfficialBadge
import com.example.util.isSavedChat
import com.example.util.isSupportBotChat
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
  viewModel: MainViewModel,
  onOpenChat: (Long) -> Unit,
  onOpenSearch: () -> Unit,
  onOpenContacts: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenStarred: () -> Unit = {},
  onOpenAnimeHome: () -> Unit = {},
  onPreviewChat: (Long) -> Unit = onOpenChat,
) {
  val chats by viewModel.chatsFlow.collectAsStateWithLifecycle()
  val folders by viewModel.foldersFlow.collectAsStateWithLifecycle()
  val activeAds by viewModel.activeAdsFlow.collectAsStateWithLifecycle()
  val uiMeta by viewModel.homeUiMetaFlow.collectAsStateWithLifecycle()
  val rowMeta by viewModel.homeRowLiveMetaFlow.collectAsStateWithLifecycle()
  val globalSearchResults by viewModel.globalSearchFlow.collectAsStateWithLifecycle()
  val chatsSnapshot by viewModel.homeChatsSnapshot.collectAsStateWithLifecycle()
  val drawerHeaderState by viewModel.drawerHeaderState.collectAsStateWithLifecycle()
  val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
  val extColors = LocalCardinalColors.current
  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  var showNewActionSheet by remember { mutableStateOf(false) }
  var showNewPrivateDialog by remember { mutableStateOf(false) }
  var showNewGroupDialog by remember { mutableStateOf(false) }
  var showNewChannelDialog by remember { mutableStateOf(false) }
  var showInviteDialog by remember { mutableStateOf(false) }
  var showEmojiStatusSheet by remember { mutableStateOf(false) }
  var showFoldersSheet by remember { mutableStateOf(false) }
  var chatOptionsTarget by remember { mutableStateOf<ChatDto?>(null) }
  var peekTargetChat by remember { mutableStateOf<ChatDto?>(null) }
  var clearHistoryTarget by remember { mutableStateOf<ChatDto?>(null) }
  var selectedChatIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
  var showBatchDeleteConfirm by remember { mutableStateOf(false) }

  var isSearchOpen by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  val searchFocusRequester = remember { FocusRequester() }

  val isSelectionMode = selectedChatIds.isNotEmpty()
  val selectedChats = remember(chats, selectedChatIds) {
    chats.filter { it.id in selectedChatIds }
  }
  val toggleChatSelection: (ChatDto) -> Unit = { chat ->
    selectedChatIds =
      if (chat.id in selectedChatIds) selectedChatIds - chat.id
      else selectedChatIds + chat.id
  }
  val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
  val latestToggleChatSelection by rememberUpdatedState(toggleChatSelection)
  val latestOnOpenChat by rememberUpdatedState(onOpenChat)
  val chatRowActions = remember {
    object : ChatRowActions {
      override fun onClick(chat: ChatDto) {
        if (latestIsSelectionMode) latestToggleChatSelection(chat)
        else latestOnOpenChat(chat.id)
      }
      override fun onLongClick(chat: ChatDto) {
        latestToggleChatSelection(chat)
      }
      override fun onAvatarLongClick(chat: ChatDto) {
        if (!latestIsSelectionMode) peekTargetChat = chat
      }
    }
  }

  fun closeSearch() {
    isSearchOpen = false
    searchQuery = ""
    viewModel.clearGlobalSearch()
  }

  BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
  BackHandler(enabled = !drawerState.isOpen && isSelectionMode) { selectedChatIds = emptySet() }
  BackHandler(enabled = !drawerState.isOpen && !isSelectionMode && isSearchOpen) { closeSearch() }
  BackHandler(enabled = !drawerState.isOpen && !isSelectionMode && !isSearchOpen && uiMeta.showArchived) { viewModel.setShowArchived(false) }

  LaunchedEffect(isSearchOpen) {
    if (isSearchOpen) {
      runCatching { searchFocusRequester.requestFocus() }
    }
  }

  val hiddenDefaultTabs by viewModel.hiddenDefaultTabs.collectAsStateWithLifecycle()
  val orderedTabs by viewModel.orderedHomeTabs.collectAsStateWithLifecycle()
  val safeTabItems = remember(orderedTabs) {
    orderedTabs.ifEmpty { listOf(HomeTabItem.Default(ChatFilterTab.ALL)) }
  }
  val initialPageIdx =
    remember(safeTabItems, uiMeta.selectedTab, uiMeta.selectedFolderId) {
      val fid = uiMeta.selectedFolderId
      val idx =
        if (fid != null) safeTabItems.indexOfFirst { it is HomeTabItem.Folder && it.folder.id == fid }
        else safeTabItems.indexOfFirst { it is HomeTabItem.Default && it.tab == uiMeta.selectedTab }
      idx.coerceAtLeast(0)
    }
  val pagerState =
    rememberPagerState(
      initialPage = initialPageIdx,
      pageCount = { safeTabItems.size },
    )

  LaunchedEffect(safeTabItems.size) {
    if (pagerState.currentPage >= safeTabItems.size) {
      val clamped = (safeTabItems.size - 1).coerceAtLeast(0)
      pagerState.scrollToPage(clamped)
      when (val item = safeTabItems.getOrNull(clamped)) {
        is HomeTabItem.Default -> viewModel.selectTab(item.tab)
        is HomeTabItem.Folder -> viewModel.selectFolder(item.folder.id)
        null -> viewModel.selectTab(ChatFilterTab.ALL)
      }
    }
  }

  LaunchedEffect(pagerState.settledPage, safeTabItems) {
    when (val item = safeTabItems.getOrNull(pagerState.settledPage)) {
      is HomeTabItem.Default -> {
        if (uiMeta.selectedFolderId != null || uiMeta.selectedTab != item.tab) {
          viewModel.selectTab(item.tab)
        }
      }
      is HomeTabItem.Folder -> {
        if (uiMeta.selectedFolderId != item.folder.id) {
          viewModel.selectFolder(item.folder.id)
        }
      }
      null -> Unit
    }
  }

  LaunchedEffect(drawerState.isOpen) {
    if (drawerState.isOpen) {
      viewModel.refreshMeSilently()
    }
  }

  val archivedChats = chatsSnapshot.archivedChats
  val archivedUnreadCount = chatsSnapshot.archivedUnreadCount
  val chatsByTab = chatsSnapshot.chatsByTab
  val unreadByTab = chatsSnapshot.unreadByTab
  val chatsByFolderId = chatsSnapshot.chatsByFolderId
  val unreadByFolderId = chatsSnapshot.unreadByFolderId

  val localSearchMatches =
    remember(chats, searchQuery) {
      val q = searchQuery.trim().lowercase()
      if (q.isEmpty()) emptyList()
      else {
        chats
          .distinctBy { it.id }
          .filter { chat ->
            Formatters.chatDisplayTitle(chat).lowercase().contains(q) ||
              chat.channelUsername?.lowercase()?.contains(q) == true ||
              chat.peer?.username?.lowercase()?.contains(q) == true ||
              chat.peer?.phone?.contains(q) == true
          }
      }
    }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      ModalDrawerSheet(
        modifier = Modifier.fillMaxWidth(0.82f).widthIn(max = 304.dp),
        drawerContainerColor = extColors.drawerBackground,
        drawerShape = RoundedCornerShape(0.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
      ) {
        if (
          drawerState.isOpen ||
            drawerState.targetValue == DrawerValue.Open ||
            drawerState.isAnimationRunning
        ) {
        val drawerScrollState = rememberScrollState()
        val me = drawerHeaderState.currentUser
        val meLiveBadge = drawerHeaderState.meBadges
        val meYellowExpiry = meLiveBadge?.yellowBadgeExpiresAt ?: me?.yellowBadgeExpiresAt
        val meIsVerifiedBlue = (me?.isVerifiedBlue == true) || (meLiveBadge?.isVerifiedBlue == true)
        val meIsPremiumYellowRaw =
          (me?.isPremiumYellow == true) || (meLiveBadge?.isPremiumYellow == true)
        val meIsPremiumYellow =
          remember(meIsPremiumYellowRaw, meYellowExpiry) {
            Formatters.isYellowBadgeActive(meIsPremiumYellowRaw, meYellowExpiry)
          }
        val meRedExpiry = meLiveBadge?.redBadgeExpiresAt ?: me?.redBadgeExpiresAt
        val meIsPremiumRedRaw =
          (me?.isPremiumRed == true) ||
            (me?.canAccessAnimeHome == true) ||
            (meLiveBadge?.isPremiumRed == true) ||
            (meLiveBadge?.canAccessAnimeHome == true)
        val meIsPremiumRed =
          remember(meIsPremiumRedRaw, meRedExpiry) {
            Formatters.isRedBadgeActive(meIsPremiumRedRaw, meRedExpiry)
          }
        val meHasVip = meIsVerifiedBlue || meIsPremiumYellow || meIsPremiumRed || (me?.hasVipOrOfficialBadge() == true)
        val meStatusEmoji =
          if (meHasVip) (meLiveBadge?.statusEmoji ?: me?.statusEmoji)?.takeIf { it.isNotBlank() } else null
        val drawerHeaderText = if (extColors.isDark) extColors.textPrimary else Color.White
        val drawerHeaderSub =
          if (extColors.isDark) extColors.textPrimary.copy(alpha = 0.72f)
          else Color.White.copy(alpha = 0.80f)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(drawerScrollState)
            .heightIn(min = maxHeight),
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .background(
                Brush.linearGradient(
                  colors =
                    if (extColors.isDark) listOf(Color(0xFF1A2233), Color(0xFF121822))
                    else listOf(extColors.accent, Color(0xFF1882B8))
                )
              )
              .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start)))
              .heightIn(min = 138.dp)
              .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              CardinalAvatar(
                title = me?.fullName ?: "کاردینال",
                avatarUrl = me?.avatarUrl,
                avatarColor = me?.avatarColor,
                avatarIsHeavy = me?.avatarIsHeavy ?: false,
                size = 58.dp,
                onlineBorderColor = extColors.drawerHeaderBackground,
                ringStyle = resolveAvatarRingStyle(
                  isVerifiedBlue = meIsVerifiedBlue,
                  isPremiumYellow = meIsPremiumYellow,
                ),
              )
              IconButton(
                onClick = {
                  val next = if (extColors.isDark) ThemeMode.LIGHT else ThemeMode.DARK
                  viewModel.setThemeMode(next)
                },
                modifier = Modifier.testTag("drawer_theme_toggle"),
              ) {
                Icon(
                  imageVector =
                    if (extColors.isDark) Icons.Outlined.WbSunny
                    else Icons.Outlined.DarkMode,
                  contentDescription = "تغییر تم",
                  tint = drawerHeaderText,
                )
              }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Text(
                text = me?.fullName?.ifBlank { null } ?: "کاربر کاردینال",
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                color = drawerHeaderText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              if (meIsVerifiedBlue || meIsPremiumYellow || meIsPremiumRed) {
                VerifiedBadgesRow(
                  isVerifiedBlue = meIsVerifiedBlue,
                  isPremiumYellow = meIsPremiumYellow,
                  badgeSize = 16.dp,
                  isPremiumRed = meIsPremiumRed,
                )
              }
              if (meStatusEmoji != null) {
                Text(
                  text = meStatusEmoji,
                  fontSize = 15.sp,
                  modifier = Modifier.clickable {
                    scope.launch { drawerState.close() }
                    showEmojiStatusSheet = true
                  },
                )
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text =
                me?.username?.takeIf { it.isNotBlank() }?.let { Formatters.formatHandle(it) }
                  ?: me?.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) }
                  ?: "",
              fontSize = 12.5.sp,
              lineHeight = 17.sp,
              color = drawerHeaderSub,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
        Spacer(modifier = Modifier.height(4.dp))

        DrawerActionItem(
          label = "وضعیت ایموجی",
          icon = Icons.Outlined.AutoAwesome,
          trailing = { if (!meHasVip) VipChip() else meStatusEmoji?.let { Text(it, fontSize = 16.sp) } },
          onClick = {
            scope.launch { drawerState.close() }
            showEmojiStatusSheet = true
          },
        )
        DrawerActionItem(
          label = "خانه",
          icon = Icons.Rounded.Home,
          iconTintOverride = PremiumRedStart,
          trailing = {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color =
                if (meIsPremiumRed) OnlineEmerald.copy(alpha = 0.16f)
                else PremiumRedMid.copy(alpha = 0.14f),
              border =
                BorderStroke(
                  0.75.dp,
                  if (meIsPremiumRed) OnlineEmerald.copy(alpha = 0.45f)
                  else PremiumRedStart.copy(alpha = 0.4f),
                ),
            ) {
              Text(
                text = if (meIsPremiumRed) "فعال" else "تیک قرمز",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (meIsPremiumRed) OnlineEmerald else PremiumRedStart,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          },
          onClick = {
            scope.launch { drawerState.close() }
            onOpenAnimeHome()
          },
        )
        DrawerActionItem(
          label = "پیام‌های ذخیره‌شده",
          icon = Icons.Outlined.BookmarkBorder,
          onClick = {
            scope.launch { drawerState.close() }
            viewModel.openSavedMessages(onOpenChat)
          },
        )
        DrawerActionItem(
          label = "پیام‌های نشان‌شده",
          icon = Icons.Outlined.StarOutline,
          trailing = if (!meHasVip) ({ VipChip() }) else null,
          onClick = {
            scope.launch { drawerState.close() }
            onOpenStarred()
          },
        )
        DrawerActionItem(
          label = "مخاطبین",
          icon = Icons.Outlined.PermContactCalendar,
          onClick = {
            scope.launch { drawerState.close() }
            onOpenContacts()
          },
        )
        DrawerActionItem(
          label = "گروه جدید",
          icon = Icons.Outlined.Group,
          onClick = {
            scope.launch { drawerState.close() }
            showNewGroupDialog = true
          },
        )
        DrawerActionItem(
          label = "کانال جدید",
          icon = Icons.Outlined.Campaign,
          onClick = {
            scope.launch { drawerState.close() }
            showNewChannelDialog = true
          },
        )
        DrawerActionItem(
          label = "کاوش گروه‌ها و کانال‌ها",
          icon = Icons.Outlined.Explore,
          onClick = {
            scope.launch { drawerState.close() }
            onOpenSearch()
          },
        )
        DrawerActionItem(
          label = "مدیریت پوشه‌ها",
          icon = Icons.Outlined.FolderOpen,
          onClick = {
            scope.launch { drawerState.close() }
            showFoldersSheet = true
          },
        )
        DrawerActionItem(
          label = "تنظیمات",
          icon = Icons.Outlined.Settings,
          onClick = {
            scope.launch { drawerState.close() }
            onOpenSettings()
          },
        )

        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
        DrawerActionItem(
          label = "خروج از حساب",
          icon = Icons.AutoMirrored.Outlined.ExitToApp,
          tint = BannedRed,
          onClick = {
            scope.launch { drawerState.close() }
            viewModel.logout()
          },
        )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier =
            Modifier.fillMaxWidth()
              .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Start)))
              .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
          Image(
            painter = painterResource(id = R.drawable.cardinal_icon_fg_1797603676319),
            contentDescription = "نشان کاردینال",
            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
          )
          Text(
            text = "کاردینال — نسخه ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall,
            color = extColors.textDim,
          )
        }
        }
        }
        }
      }
    },
  ) {
    Scaffold(
      containerColor = extColors.listBackground,
      topBar = {
        Surface(
          color = if (isSelectionMode) extColors.accentSoft else extColors.topBarBackground,
          shadowElevation = 0.dp,
          tonalElevation = 0.dp,
        ) {
          Column(modifier = Modifier.statusBarsPadding()) {
            if (isSelectionMode) {
              val allPinned = selectedChats.isNotEmpty() && selectedChats.all { it.isPinned }
              val allMuted = selectedChats.isNotEmpty() && selectedChats.all { it.isMuted }
              val allArchived = selectedChats.isNotEmpty() && selectedChats.all { it.isArchived }
              val deletableChats = selectedChats.filterNot {
                it.isSavedChat() || it.isSupportBotChat() || it.isMandatory
              }
              Row(
                modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = { selectedChatIds = emptySet() },
                  modifier = Modifier.testTag("home_selection_close_btn"),
                ) {
                  Icon(Icons.Default.Close, contentDescription = "لغو انتخاب", tint = extColors.textPrimary)
                }
                Text(
                  text = Formatters.formatInt(selectedChatIds.size),
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  color = extColors.textPrimary,
                  modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
                IconButton(
                  onClick = {
                    viewModel.togglePinChatsBatch(selectedChats, !allPinned)
                    selectedChatIds = emptySet()
                  },
                  modifier = Modifier.testTag("home_selection_pin_btn"),
                ) {
                  Icon(
                    if (allPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (allPinned) "برداشتن سنجاق" else "سنجاق",
                    tint = extColors.textPrimary,
                  )
                }
                IconButton(
                  onClick = {
                    viewModel.toggleMuteChatsBatch(selectedChats, !allMuted)
                    selectedChatIds = emptySet()
                  },
                  modifier = Modifier.testTag("home_selection_mute_btn"),
                ) {
                  Icon(
                    if (allMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                    contentDescription = if (allMuted) "باصدا" else "بی‌صدا",
                    tint = extColors.textPrimary,
                  )
                }
                IconButton(
                  onClick = {
                    viewModel.toggleArchiveChatsBatch(selectedChats, !allArchived)
                    selectedChatIds = emptySet()
                  },
                  modifier = Modifier.testTag("home_selection_archive_btn"),
                ) {
                  Icon(
                    if (allArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                    contentDescription = if (allArchived) "خروج از بایگانی" else "بایگانی",
                    tint = extColors.textPrimary,
                  )
                }
                IconButton(
                  onClick = {
                    viewModel.markChatsReadBatch(selectedChats)
                    selectedChatIds = emptySet()
                  },
                  modifier = Modifier.testTag("home_selection_read_btn"),
                ) {
                  Icon(Icons.Outlined.DoneAll, contentDescription = "خوانده شد", tint = extColors.textPrimary)
                }
                if (deletableChats.isNotEmpty()) {
                  IconButton(
                    onClick = { showBatchDeleteConfirm = true },
                    modifier = Modifier.testTag("home_selection_delete_btn"),
                  ) {
                    Icon(Icons.Outlined.Delete, contentDescription = "حذف یا خروج", tint = BannedRed)
                  }
                }
                if (selectedChats.size == 1) {
                  IconButton(
                    onClick = {
                      val single = selectedChats.first()
                      selectedChatIds = emptySet()
                      chatOptionsTarget = single
                    },
                    modifier = Modifier.testTag("home_selection_more_btn"),
                  ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "گزینه‌های بیشتر", tint = extColors.textPrimary)
                  }
                }
              }
            } else {
            AnimatedContent(
              targetState = isSearchOpen,
              transitionSpec = {
                if (CardinalApplication.effectiveUltraLowEnd) {
                  androidx.compose.animation.EnterTransition.None togetherWith
                    androidx.compose.animation.ExitTransition.None
                } else {
                  fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                }
              },
              label = "homeHeaderSearch",
            ) { searching ->
              if (searching) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  IconButton(
                    onClick = { closeSearch() },
                    modifier = Modifier.testTag("home_search_close_button"),
                  ) {
                    Icon(
                      Icons.AutoMirrored.Filled.ArrowBack,
                      contentDescription = "بستن جست‌وجو",
                      tint = extColors.textPrimary,
                    )
                  }
                  Box(
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart,
                  ) {
                    if (searchQuery.isEmpty()) {
                      Text(
                        text = "جست‌وجوی کاربر، گروه یا کانال...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = extColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    BasicTextField(
                      value = searchQuery,
                      onValueChange = {
                        searchQuery = it
                        viewModel.searchGlobal(it)
                      },
                      singleLine = true,
                      textStyle =
                        MaterialTheme.typography.bodyLarge.copy(color = extColors.textPrimary),
                      cursorBrush = SolidColor(extColors.accent),
                      modifier =
                        Modifier.fillMaxWidth()
                          .focusRequester(searchFocusRequester)
                          .testTag("home_search_input"),
                    )
                  }
                  if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { viewModel.resolveUsername(searchQuery) }) {
                      Icon(
                        Icons.Outlined.AlternateEmail,
                        contentDescription = "باز کردن آیدی",
                        tint = extColors.accentText,
                      )
                    }
                    IconButton(
                      onClick = {
                        searchQuery = ""
                        viewModel.clearGlobalSearch()
                      }
                    ) {
                      Icon(
                        Icons.Default.Clear,
                        contentDescription = "پاک کردن",
                        tint = extColors.textSecondary,
                      )
                    }
                  }
                }
              } else if (uiMeta.showArchived) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  IconButton(
                    onClick = { viewModel.setShowArchived(false) },
                    modifier = Modifier.testTag("archived_back_button"),
                  ) {
                    Icon(
                      Icons.AutoMirrored.Filled.ArrowBack,
                      contentDescription = "بازگشت از بایگانی",
                      tint = extColors.textPrimary,
                    )
                  }
                  Text(
                    text = "گفت‌وگوهای بایگانی‌شده",
                    style = MaterialTheme.typography.titleLarge,
                    color = extColors.textPrimary,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              } else {
                Row(
                  modifier =
                    Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  IconButton(
                    onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier.testTag("home_menu_button"),
                  ) {
                    Icon(
                      Icons.Default.Menu,
                      contentDescription = "منوی کاردینال",
                      tint = extColors.textPrimary,
                    )
                  }
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                  ) {
                    Image(
                      painter = painterResource(id = R.drawable.cardinal_icon_fg_1797603676319),
                      contentDescription = "نشان کاردینال",
                      modifier = Modifier.size(29.dp).clip(RoundedCornerShape(9.dp)),
                    )
                    Text(
                      text = "کاردینال",
                      style = MaterialTheme.typography.titleLarge,
                      fontWeight = FontWeight.Bold,
                      color = extColors.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  val topMe = drawerHeaderState.currentUser
                  val topLiveBadge = drawerHeaderState.meBadges
                  val topHasRedBadge =
                    Formatters.isRedBadgeActive(
                      (topMe?.isPremiumRed == true) ||
                        (topMe?.canAccessAnimeHome == true) ||
                        (topLiveBadge?.isPremiumRed == true) ||
                        (topLiveBadge?.canAccessAnimeHome == true),
                      topLiveBadge?.redBadgeExpiresAt ?: topMe?.redBadgeExpiresAt,
                    )
                  IconButton(
                    onClick = onOpenAnimeHome,
                    modifier = Modifier.testTag("home_anime_hub_button"),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        Icons.Rounded.Home,
                        contentDescription = "بخش خانه (هوش مصنوعی و انیمه)",
                        tint = PremiumRedStart,
                        modifier = Modifier.size(23.dp),
                      )
                      if (topHasRedBadge) {
                        Box(
                          modifier =
                            Modifier.align(Alignment.TopEnd)
                              .offset(x = 3.dp, y = (-2).dp)
                              .size(7.dp)
                              .clip(CircleShape)
                              .background(OnlineEmerald)
                              .border(1.dp, extColors.topBarBackground, CircleShape),
                        )
                      }
                    }
                  }
                  IconButton(
                    onClick = { showFoldersSheet = true },
                    modifier = Modifier.testTag("home_manage_tabs_button"),
                  ) {
                    Icon(
                      Icons.Outlined.ViewAgenda,
                      contentDescription = "مدیریت تب‌ها و پوشه‌ها",
                      tint = extColors.textSecondary,
                      modifier = Modifier.size(21.dp),
                    )
                  }
                  IconButton(
                    onClick = { isSearchOpen = true },
                    modifier = Modifier.testTag("home_search_button"),
                  ) {
                    Icon(
                      Icons.Default.Search,
                      contentDescription = "جست‌وجو",
                      tint = extColors.textPrimary,
                    )
                  }
                }
              }
            }
            }

            // Auto-hide entire top tab bar when only «همه» is active (< 2 tabs)
            val tabsVisible = !isSelectionMode && !isSearchOpen && !uiMeta.showArchived && safeTabItems.size >= 2
            if (CardinalApplication.effectiveUltraLowEnd) {
              if (tabsVisible) {
                HomeFilterTabsBar(
                  tabItems = safeTabItems,
                  pagerState = pagerState,
                  unreadByTab = unreadByTab,
                  unreadByFolderId = unreadByFolderId,
                  onSelectPage = { index -> scope.launch { pagerState.scrollToPage(index) } },
                )
              }
            } else {
              AnimatedVisibility(visible = tabsVisible) {
                HomeFilterTabsBar(
                  tabItems = safeTabItems,
                  pagerState = pagerState,
                  unreadByTab = unreadByTab,
                  unreadByFolderId = unreadByFolderId,
                  onSelectPage = { index -> scope.launch { pagerState.scrollToPage(index) } },
                )
              }
            }

            HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
          }
        }
      },
      floatingActionButton = {
        if (!isSearchOpen) {
          FloatingActionButton(
            onClick = { showNewActionSheet = true },
            shape = CircleShape,
            containerColor = extColors.accent,
            contentColor = Color.White,
            elevation =
              FloatingActionButtonDefaults.elevation(
                defaultElevation = if (CardinalApplication.effectiveUltraLowEnd) 0.dp else 4.dp,
                pressedElevation = if (CardinalApplication.effectiveUltraLowEnd) 0.dp else 6.dp,
              ),
            modifier = Modifier.size(56.dp).testTag("home_new_chat_fab"),
          ) {
            Icon(
              Icons.Default.Edit,
              contentDescription = "گفت‌وگوی جدید",
              modifier = Modifier.size(24.dp),
            )
          }
        }
      },
    ) { innerPadding ->
      Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        val bannerVisible = !uiMeta.bannerMessage.isNullOrBlank()
        AnimatedVisibility(
          visible = bannerVisible,
          enter =
            if (CardinalApplication.effectiveUltraLowEnd)
              androidx.compose.animation.EnterTransition.None
            else androidx.compose.animation.expandVertically() + fadeIn(),
          exit =
            if (CardinalApplication.effectiveUltraLowEnd)
              androidx.compose.animation.ExitTransition.None
            else androidx.compose.animation.shrinkVertically() + fadeOut(),
        ) {
          Surface(
            color = extColors.accentSoft,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = uiMeta.bannerMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textPrimary,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = { viewModel.clearBanner() }) {
                Icon(
                  Icons.Default.Close,
                  contentDescription = "بستن",
                  tint = extColors.textSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        if (isSearchOpen) {
          UnifiedGlobalSearchList(
            query = searchQuery,
            localChats = localSearchMatches,
            globalResults = globalSearchResults,
            chatBadges = rowMeta.chatBadges,
            onlineUsers = rowMeta.onlineUsers,
            onOpenChat = { id ->
              closeSearch()
              onOpenChat(id)
            },
            onStartPrivate = { userId ->
              closeSearch()
              viewModel.openUserProfilePreview(userId)
            },
            onJoinPublic = { chatId ->
              closeSearch()
              onPreviewChat(chatId)
            },
            onResolveUsername = { q -> viewModel.resolveUsername(q) },
            onOpenDiscover = {
              closeSearch()
              onOpenSearch()
            },
          )
        } else if (uiMeta.showArchived) {
          if (archivedChats.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
              Text(
                text = "گفت‌وگوی بایگانی‌شده‌ای وجود ندارد",
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.textSecondary,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.weight(1f).fillMaxWidth().testTag("home_archived_list"),
              contentPadding = PaddingValues(bottom = 88.dp),
            ) {
              items(archivedChats, key = { "arch_${it.id}" }, contentType = { it.type }) { chat ->
                val typing = rowMeta.typingByChat[chat.id] ?: chat.typingUsers.orEmpty()
                val peerOnline =
                  chat.peer?.id?.let { rowMeta.onlineUsers[it]?.isOnline }
                    ?: (chat.peer?.isOnline == true)
                val unreadCount = rowMeta.unreadOverrides[chat.id] ?: chat.unreadCount
                val peerMaxRead = rowMeta.readReceipts[chat.id] ?: chat.maxPeerReadId
                val peerMaxDelivered = rowMeta.deliveryReceipts[chat.id] ?: chat.maxPeerDeliveredId
                val liveChatBadge = rowMeta.chatBadges[chat.id]
                val unreadMentionsCount =
                  rowMeta.unreadMentionsByChat[chat.id]?.count ?: chat.unreadMentionsCount
                val unreadReactionsCount =
                  rowMeta.unreadReactionsByChat[chat.id]?.count ?: chat.unreadReactionsCount
                val typingText =
                  typing.firstOrNull()?.fullName?.takeIf { it.isNotBlank() }?.let {
                    "${Formatters.bidiIsolate(it)} در حال نوشتن..."
                  }
                Column {
                  ChatListRow(
                    chat = chat,
                    typingText = typingText,
                    isPeerOnline = peerOnline,
                    unreadCount = unreadCount,
                    unreadMentionsCount = if (chat.type == "group") unreadMentionsCount else 0,
                    unreadReactionsCount =
                      if (chat.type == "private" || chat.type == "group") unreadReactionsCount else 0,
                    isManualUnread = chat.isMarkedUnread || chat.id in rowMeta.manualUnreadChats,
                    draftText = rowMeta.drafts[chat.id],
                    autoDeleteSeconds = rowMeta.chatAutoDelete[chat.id] ?: chat.autoDeleteSeconds,
                    peerMaxReadId = peerMaxRead,
                    peerMaxDeliveredId = peerMaxDelivered,
                    liveBadge = liveChatBadge,
                    isSelected = chat.id in selectedChatIds,
                    actions = chatRowActions,
                  )
                  CardinalRowDivider(startIndent = 81.dp)
                }
              }
            }
          }
        } else {
          // Unified swipeable HorizontalPager for both default tabs AND custom folders
          val activeAd = activeAds.firstOrNull()
          val handleAdClick: (AdDto) -> Unit = { ad ->
            viewModel.trackAdClick(ad.id)
            when (val target = AdTargetParser.parseAd(ad)) {
              is ParsedTarget.Mention -> {
                viewModel.resolveUsername(target.handle, target.postId) { chatId, pId, isPreview ->
                  if (pId != null && pId > 0L) {
                    if (isPreview) onPreviewChat(chatId) else onOpenChat(chatId)
                  } else if (isPreview) {
                    onPreviewChat(chatId)
                  } else {
                    onOpenChat(chatId)
                  }
                }
              }
              is ParsedTarget.Invite -> viewModel.openInvitePreview(target.code)
              is ParsedTarget.External -> {
                runCatching {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.url)))
                }
              }
              null -> Unit
            }
          }
          if (activeAd != null) {
            LaunchedEffect(activeAd.id) {
              viewModel.trackAdView(activeAd.id)
            }
            SponsoredAdBanner(
              ad = activeAd,
              onClick = { handleAdClick(activeAd) },
            )
          }
          HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = if (CardinalApplication.effectiveLowRam) 0 else 1,
            key = { idx -> safeTabItems.getOrNull(idx)?.stableId ?: "page_$idx" },
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("home_tabs_pager"),
          ) { pageIndex ->
            val pageItem = safeTabItems.getOrNull(pageIndex) ?: HomeTabItem.Default(ChatFilterTab.ALL)
            val pageTab = (pageItem as? HomeTabItem.Default)?.tab
            val pageFolder = (pageItem as? HomeTabItem.Folder)?.folder
            val pageChats =
              if (pageFolder != null) chatsByFolderId[pageFolder.id].orEmpty()
              else chatsByTab[pageTab ?: ChatFilterTab.ALL].orEmpty()

            Box(modifier = Modifier.fillMaxSize()) {
              if (uiMeta.isRefreshingChats && chats.isEmpty()) {
                ShimmerChatListPlaceholder()
              } else if (pageChats.isEmpty() && !(pageTab == ChatFilterTab.ALL && archivedChats.isNotEmpty())) {
                Column(modifier = Modifier.fillMaxSize()) {
                  Box(
                    modifier =
                      Modifier.weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (pageFolder != null) {
                      Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(text = pageFolder.icon, fontSize = 42.sp)
                        Text(
                          text = "پوشه «${pageFolder.title}» خالی است",
                          style = MaterialTheme.typography.titleMedium,
                          color = extColors.textPrimary,
                        )
                        OutlinedButton(onClick = { showFoldersSheet = true }) {
                          Text("ویرایش گفت‌وگوهای پوشه")
                        }
                      }
                    } else {
                      Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                          modifier =
                            Modifier.size(78.dp)
                              .clip(CircleShape)
                              .background(extColors.accentSoft),
                          contentAlignment = Alignment.Center,
                        ) {
                          Icon(
                            imageVector =
                              when (pageTab) {
                                ChatFilterTab.UNREAD -> Icons.Outlined.MarkChatRead
                                ChatFilterTab.GROUP -> Icons.Outlined.Groups
                                ChatFilterTab.CHANNEL -> Icons.Outlined.Campaign
                                else -> Icons.Outlined.Forum
                              },
                            contentDescription = null,
                            tint = extColors.accentText,
                            modifier = Modifier.size(36.dp),
                          )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                          text =
                            when (pageTab) {
                              ChatFilterTab.UNREAD -> "همه پیام‌ها خوانده شده‌اند"
                              ChatFilterTab.GROUP -> "هنوز عضو گروهی نیستید"
                              ChatFilterTab.CHANNEL -> "هنوز عضو کانالی نیستید"
                              else -> "هنوز گفت‌وگویی در این بخش نیست"
                            },
                          style = MaterialTheme.typography.titleMedium,
                          color = extColors.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                          text = "با دکمه قلم پایین صفحه گفت‌وگو بسازید یا کانال‌های عمومی را کشف کنید.",
                          style = MaterialTheme.typography.bodySmall,
                          color = extColors.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                          onClick = onOpenSearch,
                          shape = RoundedCornerShape(12.dp),
                          colors = ButtonDefaults.buttonColors(containerColor = extColors.accent),
                        ) {
                          Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                          Spacer(modifier = Modifier.width(6.dp))
                          Text("کاوش گروه‌ها و کانال‌ها")
                        }
                      }
                    }
                  }
                }
              } else {
                val chatListState = rememberLazyListState(
                  prefetchStrategy = remember {
                    LazyListPrefetchStrategy(
                      nestedPrefetchItemCount = if (CardinalApplication.effectiveLowRam) 0 else 2
                    )
                  }
                )
                // Keep chat list anchored at the very top when user is already at top and a new message promotes another chat to index 0
                val topChatId = pageChats.firstOrNull()?.id
                val topChatOrderSig = remember(pageChats) {
                  pageChats.take(3).joinToString(",") { "${it.id}:${it.lastMessage?.id ?: 0L}" }
                }
                var userPinnedToTop by remember(pageItem.stableId) { mutableStateOf(true) }
                var prevTopChatId by remember(pageItem.stableId) { mutableStateOf(topChatId) }

                LaunchedEffect(chatListState) {
                  snapshotFlow {
                    Triple(
                      chatListState.isScrollInProgress,
                      chatListState.firstVisibleItemIndex,
                      chatListState.firstVisibleItemScrollOffset,
                    )
                  }.collect { (scrolling, firstIdx, firstOffset) ->
                    if (firstIdx == 0 && firstOffset <= 24) {
                      userPinnedToTop = true
                    } else if (scrolling) {
                      userPinnedToTop = false
                    }
                  }
                }

                LaunchedEffect(topChatId, topChatOrderSig) {
                  if (topChatId != null && prevTopChatId != null && topChatId != prevTopChatId) {
                    if (userPinnedToTop && !chatListState.isScrollInProgress) {
                      chatListState.scrollToItem(0, 0)
                    }
                  }
                  prevTopChatId = topChatId
                }

                val homeScrollQuery = remember(chatListState) { { chatListState.isScrollInProgress } }
                CompositionLocalProvider(
                  com.example.ui.components.LocalIsChatScrolling provides homeScrollQuery
                ) {
                LazyColumn(
                  state = chatListState,
                  modifier =
                    Modifier.fillMaxSize()
                      .testTag(
                        if (pageFolder != null) "home_folder_list_${pageFolder.id}"
                        else "home_chat_list_${(pageTab ?: ChatFilterTab.ALL).name}"
                      ),
                  contentPadding = PaddingValues(bottom = 88.dp),
                ) {

                  if (pageTab == ChatFilterTab.ALL && archivedChats.isNotEmpty()) {
                    item(key = "archived_banner", contentType = "archived_banner") {
                      val previewNames =
                        remember(archivedChats) {
                          archivedChats.take(3).joinToString("، ") { Formatters.chatDisplayTitle(it) }
                        }
                      ArchivedChatsBanner(
                        count = archivedChats.size,
                        unreadCount = archivedUnreadCount,
                        previewNames = previewNames,
                        onClick = { viewModel.setShowArchived(true) },
                      )
                      CardinalRowDivider(startIndent = 81.dp)
                    }
                  }

                    items(
                    items = pageChats,
                    key = { "${pageItem.stableId}_${it.id}" },
                    contentType = { "chat_row" },
                  ) { chat ->
                    val typing = rowMeta.typingByChat[chat.id] ?: chat.typingUsers.orEmpty()
                    val peerOnline =
                      chat.peer?.id?.let { rowMeta.onlineUsers[it]?.isOnline }
                        ?: (chat.peer?.isOnline == true)
                    val unreadCount = rowMeta.unreadOverrides[chat.id] ?: chat.unreadCount
                    val peerMaxRead = rowMeta.readReceipts[chat.id] ?: chat.maxPeerReadId
                    val peerMaxDelivered =
                      rowMeta.deliveryReceipts[chat.id] ?: chat.maxPeerDeliveredId
                    val liveChatBadge = rowMeta.chatBadges[chat.id]
                    val unreadMentionsCount =
                      rowMeta.unreadMentionsByChat[chat.id]?.count ?: chat.unreadMentionsCount
                    val unreadReactionsCount =
                      rowMeta.unreadReactionsByChat[chat.id]?.count ?: chat.unreadReactionsCount

                    val firstTyperName = typing.firstOrNull()?.fullName
                    val typingText =
                      remember(firstTyperName) {
                        firstTyperName?.takeIf { it.isNotBlank() }?.let {
                          "${Formatters.bidiIsolate(it)} در حال نوشتن..."
                        }
                      }

                    Column {
                      ChatListRow(
                        chat = chat,
                        typingText = typingText,
                        isPeerOnline = peerOnline,
                        unreadCount = unreadCount,
                        unreadMentionsCount = if (chat.type == "group") unreadMentionsCount else 0,
                        unreadReactionsCount =
                          if (chat.type == "private" || chat.type == "group") unreadReactionsCount else 0,
                        isManualUnread = chat.isMarkedUnread || chat.id in rowMeta.manualUnreadChats,
                        draftText = rowMeta.drafts[chat.id],
                        autoDeleteSeconds = rowMeta.chatAutoDelete[chat.id] ?: chat.autoDeleteSeconds,
                        peerMaxReadId = peerMaxRead,
                        peerMaxDeliveredId = peerMaxDelivered,
                        liveBadge = liveChatBadge,
                        isSelected = chat.id in selectedChatIds,
                        actions = chatRowActions,
                      )
                      CardinalRowDivider(startIndent = 81.dp)
                    }
                  }
                }
                }
              }
            }
          }
        }
      }
    }
  }

  val peekChat = peekTargetChat
  if (peekChat != null) {
    val peerOnline =
      peekChat.peer?.id?.let { rowMeta.onlineUsers[it]?.isOnline }
        ?: (peekChat.peer?.isOnline == true)
    val unreadHint = rowMeta.unreadOverrides[peekChat.id] ?: peekChat.unreadCount
    ChatPeekPreviewDialog(
      chat = peekChat,
      isPeerOnline = peerOnline,
      unreadCountHint = unreadHint,
      loadCachedMessages = { id -> viewModel.getLatestCachedMessages(id, limit = 25) },
      fetchPeekMessages = { id -> viewModel.peekChatMessages(id, limit = 25) },
      onOpenChat = {
        peekTargetChat = null
        onOpenChat(peekChat.id)
      },
      onMarkRead = {
        peekTargetChat = null
        viewModel.markChatsReadBatch(listOf(peekChat))
      },
      onToggleMute = {
        peekTargetChat = null
        viewModel.toggleMuteChatsBatch(listOf(peekChat), !peekChat.isMuted)
      },
      onDismiss = { peekTargetChat = null },
    )
  }

  val optChat = chatOptionsTarget
  if (optChat != null) {
    val isMarkedUnread = optChat.isMarkedUnread || optChat.id in rowMeta.manualUnreadChats
    val isProtectedChat = optChat.isSavedChat() || optChat.isSupportBotChat() || optChat.isMandatory
    ModalBottomSheet(onDismissRequest = { chatOptionsTarget = null }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(bottom = 20.dp),
      ) {
        Text(
          text = Formatters.chatDisplayTitle(optChat),
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
        ListItem(
          headlineContent = {
            Text(if (optChat.isPinned) "برداشتن سنجاق" else "سنجاق به بالای لیست")
          },
          leadingContent = {
            Icon(
              if (optChat.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
              contentDescription = null,
              tint = if (optChat.isPinned) extColors.accentText else LocalContentColor.current,
            )
          },
          modifier =
            Modifier.clickable {
                chatOptionsTarget = null
                viewModel.togglePinChat(optChat)
              }
              .testTag("chat_option_pin"),
        )
        ListItem(
          headlineContent = {
            Text(if (optChat.isArchived) "خروج از بایگانی" else "بایگانی گفت‌وگو")
          },
          leadingContent = {
            Icon(
              if (optChat.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
              contentDescription = null,
            )
          },
          modifier =
            Modifier.clickable {
                chatOptionsTarget = null
                viewModel.toggleArchiveChat(optChat)
              }
              .testTag("chat_option_archive"),
        )
        ListItem(
          headlineContent = {
            Text(if (isMarkedUnread) "علامت به‌عنوان خوانده‌شده" else "علامت به‌عنوان خوانده‌نشده")
          },
          leadingContent = {
            Icon(
              if (isMarkedUnread) Icons.Outlined.MarkChatRead else Icons.Outlined.MarkChatUnread,
              contentDescription = null,
            )
          },
          modifier =
            Modifier.clickable {
                chatOptionsTarget = null
                viewModel.toggleMarkUnread(optChat)
              }
              .testTag("chat_option_unread"),
        )
        ListItem(
          headlineContent = {
            Text(if (optChat.isMuted) "فعال‌سازی اعلان" else "بی‌صدا کردن")
          },
          leadingContent = {
            Icon(
              if (optChat.isMuted) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
              contentDescription = null,
            )
          },
          modifier =
            Modifier.clickable {
                chatOptionsTarget = null
                viewModel.toggleMute(optChat.id)
              }
              .testTag("chat_option_mute"),
        )
        if (!optChat.isSupportBotChat()) {
          ListItem(
            headlineContent = { Text("پاک‌سازی تاریخچه") },
            leadingContent = {
              Icon(Icons.Outlined.CleaningServices, contentDescription = null)
            },
            modifier =
              Modifier.clickable {
                  chatOptionsTarget = null
                  clearHistoryTarget = optChat
                }
                .testTag("chat_option_clear_history"),
          )
        }
        if (!isProtectedChat) {
          ListItem(
            headlineContent = {
              Text(
                if (optChat.type == "private") "حذف گفت‌وگو" else "خروج",
                color = MaterialTheme.colorScheme.error,
              )
            },
            leadingContent = {
              Icon(
                Icons.Outlined.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
              )
            },
            modifier =
              Modifier.clickable {
                chatOptionsTarget = null
                viewModel.deleteOrLeaveChat(optChat)
              },
          )
        }
      }
    }
  }

  val clearTarget = clearHistoryTarget
  if (clearTarget != null) {
    var forBoth by remember(clearTarget.id) { mutableStateOf(false) }
    CardinalAlertDialog(
      onDismissRequest = { clearHistoryTarget = null },
      title = { Text("پاک‌سازی تاریخچه پیام‌ها") },
      text = {
        Column {
          Text("آیا از پاک‌سازی تاریخچه «${Formatters.chatDisplayTitle(clearTarget)}» مطمئن هستید؟")
          if (clearTarget.type == "private") {
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = forBoth, onCheckedChange = { forBoth = it })
              Text("برای طرف مقابل نیز پاک شود")
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            clearHistoryTarget = null
            viewModel.clearChatHistory(clearTarget.id, forBoth)
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("پاک‌سازی")
        }
      },
      dismissButton = {
        TextButton(onClick = { clearHistoryTarget = null }) { Text("انصراف") }
      },
    )
  }

  if (showNewActionSheet) {
    ModalBottomSheet(
      onDismissRequest = { showNewActionSheet = false },
      shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
      containerColor = extColors.topBarBackground,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "شروع سریع کاردینال",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )

        // 2x2 Graphical Bento Grid
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickActionBentoTile(
            title = "چت خصوصی",
            subtitle = "موبایل یا ${Formatters.ltrIsolate("@آیدی")}",
            icon = Icons.Outlined.ChatBubbleOutline,
            gradient = listOf(Color(0xFF0EA5E9), Color(0xFF2563EB)),
            modifier = Modifier.weight(1f).testTag("bento_new_private"),
            onClick = {
              showNewActionSheet = false
              showNewPrivateDialog = true
            },
          )
          QuickActionBentoTile(
            title = "گروه جدید",
            subtitle = "تا ۲۰۰ عضو",
            icon = Icons.Outlined.GroupAdd,
            gradient = listOf(Color(0xFF8B5CF6), Color(0xFF6366F1)),
            modifier = Modifier.weight(1f).testTag("bento_new_group"),
            onClick = {
              showNewActionSheet = false
              showNewGroupDialog = true
            },
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickActionBentoTile(
            title = "کانال جدید",
            subtitle = "انتشار و آمار",
            icon = Icons.Outlined.Campaign,
            gradient = listOf(Color(0xFFF59E0B), Color(0xFFEF4444)),
            modifier = Modifier.weight(1f).testTag("bento_new_channel"),
            onClick = {
              showNewActionSheet = false
              showNewChannelDialog = true
            },
          )
          QuickActionBentoTile(
            title = "عضویت با لینک",
            subtitle = "کد یا لینک دعوت",
            icon = Icons.Outlined.Link,
            gradient = listOf(Color(0xFF10B981), Color(0xFF0D9488)),
            modifier = Modifier.weight(1f).testTag("bento_join_invite"),
            onClick = {
              showNewActionSheet = false
              showInviteDialog = true
            },
          )
        }

        // Compact Bottom Quick Strip
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            onClick = {
              showNewActionSheet = false
              viewModel.openSavedMessages(onOpenChat)
            },
            shape = RoundedCornerShape(14.dp),
            color = extColors.groupedBackground,
            border = BorderStroke(0.75.dp, extColors.divider),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bento_saved_messages"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = Icons.Outlined.BookmarkBorder,
                contentDescription = null,
                tint = VerifiedBlue,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(5.dp))
              Text(
                text = "ذخیره‌شده‌ها",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = extColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(Modifier.width(4.dp))
              VerifiedBadgesRow(isVerifiedBlue = true, isPremiumYellow = false, badgeSize = 13.dp)
            }
          }
          Surface(
            onClick = {
              showNewActionSheet = false
              onOpenSearch()
            },
            shape = RoundedCornerShape(14.dp),
            color = extColors.groupedBackground,
            border = BorderStroke(0.75.dp, extColors.divider),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("bento_discover"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = Icons.Outlined.Explore,
                contentDescription = null,
                tint = extColors.accentText,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(5.dp))
              Text(
                text = "کاوش کانال‌ها",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = extColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }

  if (showNewPrivateDialog) {
    StartPrivateDialog(
      onDismiss = { showNewPrivateDialog = false },
      onConfirm = { input ->
        showNewPrivateDialog = false
        val trimmed = input.trim()
        if (trimmed.startsWith("@") || trimmed.any { it.isLetter() }) {
          viewModel.resolveUsername(trimmed.removePrefix("@"))
        } else {
          viewModel.startPrivateChat(phone = trimmed, onOpened = onOpenChat)
        }
      },
    )
  }

  if (showBatchDeleteConfirm) {
    val deletable = selectedChats.filterNot { it.isSavedChat() || it.isSupportBotChat() || it.isMandatory }
    CardinalAlertDialog(
      onDismissRequest = { showBatchDeleteConfirm = false },
      title = { Text("حذف / خروج از گفت‌وگوها") },
      text = {
        Text(
          "آیا مطمئن هستید که می‌خواهید ${Formatters.formatInt(deletable.size)} گفت‌وگوی انتخاب‌شده را حذف یا ترک کنید؟"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showBatchDeleteConfirm = false
            viewModel.deleteOrLeaveChatsBatch(deletable)
            selectedChatIds = emptySet()
          },
          colors = ButtonDefaults.buttonColors(containerColor = BannedRed),
        ) {
          Text("تأیید و حذف")
        }
      },
      dismissButton = {
        TextButton(onClick = { showBatchDeleteConfirm = false }) { Text("انصراف") }
      },
    )
  }

  if (showNewGroupDialog) {
    CreateGroupDialog(
      onDismiss = { showNewGroupDialog = false },
      onConfirm = { title, desc, avatarUrl, avatarSizeBytes, isPublic, username, allowGlassMessages ->
        showNewGroupDialog = false
        viewModel.createGroup(
          title = title,
          description = desc,
          avatarUrl = avatarUrl,
          isPublic = isPublic,
          memberIds = emptyList(),
          onCreated = onOpenChat,
          username = username,
          allowGlassMessages = allowGlassMessages,
          avatarSizeBytes = avatarSizeBytes,
        )
      },
    )
  }

  if (showNewChannelDialog) {
    CreateChannelDialog(
      onDismiss = { showNewChannelDialog = false },
      onConfirm = { title, desc, avatarUrl, avatarSizeBytes, username, isPublic ->
        showNewChannelDialog = false
        viewModel.createChannel(
          title = title,
          description = desc,
          avatarUrl = avatarUrl,
          username = username,
          isPublic = isPublic,
          onCreated = onOpenChat,
          avatarSizeBytes = avatarSizeBytes,
        )
      },
    )
  }

  if (showInviteDialog) {
    JoinInviteDialog(
      onDismiss = { showInviteDialog = false },
      onConfirm = { code ->
        showInviteDialog = false
        viewModel.openInvitePreview(code, onAlreadyMember = onOpenChat)
      },
    )
  }

  if (showEmojiStatusSheet) {
    val me = drawerHeaderState.currentUser
    val meLiveBadge = drawerHeaderState.meBadges
    val hasVip =
      (me?.isVerifiedBlue == true) ||
        (meLiveBadge?.isVerifiedBlue == true) ||
        Formatters.isYellowBadgeActive(
          (me?.isPremiumYellow == true) || (meLiveBadge?.isPremiumYellow == true),
          meLiveBadge?.yellowBadgeExpiresAt ?: me?.yellowBadgeExpiresAt,
        ) ||
        (me?.hasVipOrOfficialBadge() == true)
    EmojiStatusSheet(
      currentEmoji = meLiveBadge?.statusEmoji ?: me?.statusEmoji,
      hasVipAccess = hasVip,
      onSelectEmoji = { emoji, duration ->
        viewModel.updateEmojiStatus(emoji, duration)
        showEmojiStatusSheet = false
      },
      onLockedTap = {
        viewModel.showBanner("وضعیت ایموجی ویژه دارندگان تیک طلایی (VIP) یا تیک آبی رسمی است.")
      },
      onDismiss = { showEmojiStatusSheet = false },
    )
  }

  if (showFoldersSheet) {
    FoldersManagerSheet(
      folders = folders,
      chats = chats.distinctBy { it.id },
      hiddenDefaultTabs = hiddenDefaultTabs,
      orderedTabs = safeTabItems,
      onToggleDefaultTab = { tab, visible -> viewModel.setDefaultTabVisible(tab, visible) },
      onMoveTab = { stableId, dir -> viewModel.moveHomeTab(stableId, dir) },
      onSaveFolder = { req -> viewModel.saveFolder(req) },
      onDeleteFolder = { id -> viewModel.deleteFolder(id) },
      onDismiss = { showFoldersSheet = false },
    )
  }
}

@Composable
private fun ArchivedChatsBanner(
  count: Int,
  unreadCount: Int,
  previewNames: String,
  onClick: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(68.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp)
        .testTag("archived_chats_banner"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(13.dp),
  ) {
    Box(
      modifier =
        Modifier.size(54.dp)
          .clip(CircleShape)
          .background(if (extColors.isDark) Color(0xFF28303E) else Color(0xFFDDE3EC)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        Icons.Outlined.Archive,
        contentDescription = "گفت‌وگوهای بایگانی‌شده",
        tint = if (extColors.isDark) Color(0xFFB5C1D4) else Color(0xFF475569),
        modifier = Modifier.size(26.dp),
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
      Text(
        text = "گفت‌وگوهای بایگانی‌شده",
        style = MaterialTheme.typography.titleMedium,
        color = extColors.textPrimary,
        maxLines = 1,
      )
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = previewNames.ifBlank { "${Formatters.formatInt(count)} گفت‌وگو" },
        style = MaterialTheme.typography.bodyMedium,
        color = extColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (unreadCount > 0) {
      Box(
        modifier =
          Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(CircleShape)
            .background(extColors.mutedBadge)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = Formatters.formatInt(unreadCount),
          fontSize = 11.5.sp,
          color = Color.White,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun DrawerActionItem(
  label: String,
  icon: ImageVector,
  tint: Color? = null,
  iconTintOverride: Color? = null,
  trailing: (@Composable () -> Unit)? = null,
  onClick: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val iconTint = iconTintOverride ?: tint ?: extColors.textSecondary
  val labelColor = tint ?: extColors.textPrimary
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 1.dp)
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(22.dp),
    )
    Spacer(modifier = Modifier.width(18.dp))
    Text(
      text = label,
      fontSize = 14.5.sp,
      fontWeight = FontWeight.Medium,
      color = labelColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (trailing != null) {
      Spacer(modifier = Modifier.width(8.dp))
      trailing()
    }
  }
}

@Composable
private fun UnifiedGlobalSearchList(
  query: String,
  localChats: List<ChatDto>,
  globalResults: com.example.data.model.GlobalSearchResponseDto?,
  chatBadges: Map<Long, BadgeStatusDto>,
  onlineUsers: Map<Long, com.example.data.model.OnlineUserStatusDto>,
  onOpenChat: (Long) -> Unit,
  onStartPrivate: (Long) -> Unit,
  onJoinPublic: (Long) -> Unit,
  onResolveUsername: (String) -> Unit,
  onOpenDiscover: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val trimmed = query.trim()
  val localRowActions = remember(onOpenChat) {
    object : ChatRowActions {
      override fun onClick(chat: ChatDto) = onOpenChat(chat.id)
      override fun onLongClick(chat: ChatDto) {}
      override fun onAvatarLongClick(chat: ChatDto) {}
    }
  }
  val uniqueLocalChats = remember(localChats) { localChats.distinctBy { it.id } }
  val gUsers = remember(globalResults?.users) { globalResults?.users.orEmpty().distinctBy { it.id } }
  val gGroups = remember(globalResults?.groups) { globalResults?.groups.orEmpty().distinctBy { it.id } }
  val gChannels = remember(globalResults?.channels) { globalResults?.channels.orEmpty().distinctBy { it.id } }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 24.dp),
  ) {
    if (trimmed.isEmpty()) {
      item(key = "discover_shortcut", contentType = "action") {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable(onClick = onOpenDiscover)
              .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(42.dp).clip(CircleShape).background(extColors.accentSoft),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Outlined.Explore,
              contentDescription = null,
              tint = extColors.accentText,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text("کاوش گروه‌ها و کانال‌های عمومی", style = MaterialTheme.typography.titleMedium)
            Text(
              "مشاهده فهرست کامل بر اساس بیشترین اعضا",
              style = MaterialTheme.typography.bodySmall,
              color = extColors.textSecondary,
            )
          }
        }
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
      }
      return@LazyColumn
    }

    if (Formatters.isValidAsciiHandle(trimmed)) {
      item(key = "resolve_inline", contentType = "action") {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable { onResolveUsername(trimmed) }
              .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            Icons.Outlined.AlternateEmail,
            contentDescription = null,
            tint = extColors.accentText,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = "باز کردن مستقیم ${Formatters.formatHandle(trimmed)}",
            style = MaterialTheme.typography.bodyMedium,
            color = extColors.accentText,
            fontWeight = FontWeight.Medium,
          )
        }
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
      }
    }

    if (uniqueLocalChats.isNotEmpty()) {
      item(key = "local_header", contentType = "header") {
        SearchSectionLabel("گفت‌وگوها")
      }
      items(uniqueLocalChats, key = { "loc_${it.id}" }, contentType = { "local_chat" }) { chat ->
        val peerOnline =
          chat.peer?.id?.let { onlineUsers[it]?.isOnline } ?: (chat.peer?.isOnline == true)
        ChatListRow(
          chat = chat,
          typingText = null,
          isPeerOnline = peerOnline,
          unreadCount = 0,
          peerMaxReadId = null,
          peerMaxDeliveredId = null,
          liveBadge = chatBadges[chat.id],
          actions = localRowActions,
        )
        CardinalRowDivider(startIndent = 81.dp)
      }
    }

    if (gUsers.isNotEmpty() || gGroups.isNotEmpty() || gChannels.isNotEmpty()) {
      item(key = "global_header", contentType = "header") {
        SearchSectionLabel("نتایج سراسری")
      }
      items(gUsers, key = { "gu_${it.id}" }, contentType = { "global_user" }) { user ->
        GlobalResultRow(
          title = user.customName ?: user.fullName,
          avatarUrl = user.avatarUrl,
          avatarColor = user.avatarColor,
          avatarIsHeavy = user.avatarIsHeavy,
          isOnline = user.isOnline,
          isVerifiedBlue = user.isVerifiedBlue,
          isPremiumYellow = user.isPremiumYellow,
          isPremiumRed = Formatters.isRedBadgeActive(user.isPremiumRed || user.canAccessAnimeHome, user.redBadgeExpiresAt),
          typeBadge = "پیوی",
          subtitle =
            listOfNotNull(
                user.username?.takeIf { it.isNotBlank() }?.let { Formatters.formatHandle(it) },
                user.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) },
              )
              .joinToString(" • "),
          onClick = { onStartPrivate(user.id) },
        )
        CardinalRowDivider(startIndent = 68.dp)
      }
      items(gGroups, key = { "gg_${it.id}" }, contentType = { "global_group" }) { group ->
        GlobalDiscoverRow(
          item = group,
          typeBadge = "گروه",
          countUnit = "عضو",
          onClick = {
            if (group.isJoined) onOpenChat(group.id) else onJoinPublic(group.id)
          },
        )
        CardinalRowDivider(startIndent = 68.dp)
      }
      items(gChannels, key = { "gc_${it.id}" }, contentType = { "global_channel" }) { channel ->
        GlobalDiscoverRow(
          item = channel,
          typeBadge = "کانال",
          countUnit = "مشترک",
          onClick = {
            if (channel.isJoined) onOpenChat(channel.id) else onJoinPublic(channel.id)
          },
        )
        CardinalRowDivider(startIndent = 68.dp)
      }
    }
  }
}

@Composable
private fun SearchSectionLabel(text: String) {
  val extColors = LocalCardinalColors.current
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(if (extColors.isDark) Color(0xFF191D25) else extColors.groupedBackground)
        .padding(horizontal = 16.dp, vertical = 7.dp)
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.titleSmall,
      color = extColors.accentText,
      maxLines = 1,
    )
  }
}

@Composable
private fun GlobalDiscoverRow(
  item: DiscoverChannelDto,
  typeBadge: String,
  countUnit: String,
  onClick: () -> Unit,
) {
  val count = item.memberCount ?: item.subscriberCount
  GlobalResultRow(
    title = item.title,
    avatarUrl = item.avatarUrl,
    avatarColor = item.avatarColor,
    avatarIsHeavy = item.avatarIsHeavy,
    isOnline = false,
    isVerifiedBlue = item.isVerifiedBlue,
    isPremiumYellow = item.isPremiumYellow,
    typeBadge = typeBadge,
    subtitle =
      listOfNotNull(
          item.channelUsername?.takeIf { it.isNotBlank() }?.let { Formatters.formatHandle(it) },
          "${Formatters.formatInt(count)} $countUnit",
        )
        .joinToString(" • "),
    onClick = onClick,
  )
}

@Composable
private fun GlobalResultRow(
  title: String,
  avatarUrl: String?,
  avatarColor: String?,
  avatarIsHeavy: Boolean,
  isOnline: Boolean,
  isVerifiedBlue: Boolean,
  isPremiumYellow: Boolean,
  isPremiumRed: Boolean = false,
  typeBadge: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CardinalAvatar(
      title = title,
      avatarUrl = avatarUrl,
      avatarColor = avatarColor,
      avatarIsHeavy = avatarIsHeavy,
      isOnline = isOnline,
      ringStyle = resolveAvatarRingStyle(isVerifiedBlue = isVerifiedBlue, isPremiumYellow = isPremiumYellow),
      size = 42.dp,
    )
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = extColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (isVerifiedBlue || isPremiumYellow || isPremiumRed) {
          VerifiedBadgesRow(isVerifiedBlue, isPremiumYellow, badgeSize = 15.dp, isPremiumRed = isPremiumRed)
        }
        Spacer(modifier = Modifier.width(2.dp))
        Surface(
          color = extColors.accentSoft,
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            text = typeBadge,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = extColors.accentText,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
          )
        }
      }
      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = extColors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun HomeFilterTabsBar(
  tabItems: List<HomeTabItem>,
  pagerState: androidx.compose.foundation.pager.PagerState,
  unreadByTab: Map<ChatFilterTab, Int>,
  unreadByFolderId: Map<Long, Int>,
  onSelectPage: (Int) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val currentPage by remember { derivedStateOf { pagerState.currentPage } }
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(46.dp)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    tabItems.forEachIndexed { index, item ->
      val selected = currentPage == index
      val badgeCount =
        when (item) {
          is HomeTabItem.Default -> unreadByTab[item.tab] ?: 0
          is HomeTabItem.Folder -> unreadByFolderId[item.folder.id] ?: 0
        }
      val itemTag =
        when (item) {
          is HomeTabItem.Default -> "filter_tab_${item.tab.name}"
          is HomeTabItem.Folder -> "folder_tab_${item.folder.id}"
        }
      Surface(
        onClick = { onSelectPage(index) },
        shape = RoundedCornerShape(999.dp),
        color = if (selected) extColors.accentSoft else Color.Transparent,
        modifier = Modifier.heightIn(min = 38.dp).minimumInteractiveComponentSize().testTag(itemTag),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Text(
            text = item.label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) extColors.accentText else extColors.textSecondary,
            maxLines = 1,
          )
          if (badgeCount > 0) {
            Box(
              modifier =
                Modifier.defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                  .clip(CircleShape)
                  .background(if (selected) extColors.accent else extColors.mutedBadge)
                  .padding(horizontal = 4.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = Formatters.formatInt(badgeCount),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SponsoredAdBanner(ad: AdDto, onClick: () -> Unit) {
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  val resolvedImg = remember(ad.imageUrl) { Formatters.resolveMediaUrl(ad.imageUrl) }

  Column {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 6.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(if (extColors.isDark) Color(0xFF161D2A) else Color(0xFFF3F7FC))
          .clickable(onClick = onClick)
          .padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(extColors.accentSoft),
        contentAlignment = Alignment.Center,
      ) {
        if (!resolvedImg.isNullOrBlank()) {
          val adDim = if (CardinalApplication.effectiveUltraLowEnd) 112 else 160
          val adImgRequest =
            remember(resolvedImg, context, adDim) {
              ImageRequest.Builder(context)
                .data(resolvedImg)
                .size(adDim, adDim)
                .precision(Precision.INEXACT)
                .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                .crossfade(false)
                .build()
            }
          var adImgError by remember(resolvedImg) { mutableStateOf(false) }
          if (adImgError) {
            Icon(
              Icons.Outlined.Campaign,
              contentDescription = null,
              tint = extColors.accentText,
              modifier = Modifier.size(22.dp),
            )
          }
          AsyncImage(
            model = adImgRequest,
            contentDescription = ad.title,
            contentScale = ContentScale.Crop,
            onState = { st ->
              adImgError = st is AsyncImagePainter.State.Error
              if (st is AsyncImagePainter.State.Error) {
                Log.w("CardinalAd", "Failed to load ad image ($resolvedImg): ${st.result.throwable.message}")
              }
            },
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            Icons.Outlined.Campaign,
            contentDescription = null,
            tint = extColors.accentText,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = ad.title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = extColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            color = extColors.accentSoft,
            shape = RoundedCornerShape(4.dp),
          ) {
            Text(
              text = "تبلیغ",
              fontSize = 10.sp,
              fontWeight = FontWeight.Medium,
              color = extColors.accentText,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
        }
        if (!ad.description.isNullOrBlank()) {
          Text(
            text = ad.description,
            fontSize = 12.sp,
            color = extColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Icon(
        Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = "مشاهده تبلیغ",
        tint = extColors.textDim,
        modifier = Modifier.size(16.dp),
      )
    }
    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
  }
}

@Composable
private fun QuickActionBentoTile(
  title: String,
  subtitle: String,
  icon: ImageVector,
  gradient: List<Color>,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(16.dp),
    color = extColors.groupedBackground,
    border = BorderStroke(0.75.dp, extColors.divider),
    modifier = modifier.heightIn(min = 82.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
              if (CardinalApplication.effectiveUltraLowEnd) SolidColor(gradient.first())
              else Brush.linearGradient(gradient)
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = extColors.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Stable
private interface ChatRowActions {
  fun onClick(chat: ChatDto)
  fun onLongClick(chat: ChatDto)
  fun onAvatarLongClick(chat: ChatDto)
}

private val ReactionBadgeBrush =
  Brush.linearGradient(listOf(Color(0xFFFB7185), Color(0xFFE11D48)))

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatListRow(
  chat: ChatDto,
  typingText: String?,
  isPeerOnline: Boolean,
  unreadCount: Int,
  unreadMentionsCount: Int = 0,
  unreadReactionsCount: Int = 0,
  isManualUnread: Boolean = false,
  draftText: String? = null,
  autoDeleteSeconds: Int? = null,
  peerMaxReadId: Long?,
  peerMaxDeliveredId: Long?,
  liveBadge: BadgeStatusDto? = null,
  isSelected: Boolean = false,
  actions: ChatRowActions,
) {
  val extColors = LocalCardinalColors.current
  val title = remember(chat) { Formatters.chatDisplayTitle(chat) }
  val isSupportBot = chat.isSupportBotChat()
  val isSaved = chat.isSavedChat()
  val isVerifiedBlue =
    isSupportBot || isSaved || (liveBadge?.isVerifiedBlue ?: chat.effectiveIsVerifiedBlue())
  val yellowRaw =
    !isSaved &&
      (liveBadge?.isPremiumYellow ?: (chat.isPremiumYellow || (chat.peer?.isPremiumYellow == true)))
  val yellowExpiry =
    liveBadge?.yellowBadgeExpiresAt ?: chat.peer?.yellowBadgeExpiresAt ?: chat.yellowBadgeExpiresAt
  val isPremiumYellow =
    remember(yellowRaw, yellowExpiry) {
      Formatters.isYellowBadgeActive(yellowRaw, yellowExpiry)
    }
  val redRaw =
    chat.type == "private" &&
      !isSaved &&
      !isSupportBot &&
      (liveBadge?.isPremiumRed ?: (chat.isPremiumRed || (chat.peer?.isPremiumRed == true) || (chat.peer?.canAccessAnimeHome == true)))
  val redExpiry =
    liveBadge?.redBadgeExpiresAt ?: chat.peer?.redBadgeExpiresAt ?: chat.redBadgeExpiresAt
  val isPremiumRed =
    remember(redRaw, redExpiry) {
      Formatters.isRedBadgeActive(redRaw, redExpiry)
    }
  val rawStatusEmoji =
    if (!isSaved) (liveBadge?.statusEmoji ?: chat.peer?.statusEmoji)?.takeIf { it.isNotBlank() } else null
  val statusEmoji =
    if (rawStatusEmoji != null &&
      (isVerifiedBlue || isPremiumYellow || isPremiumRed ||
        (liveBadge == null && chat.peer?.hasVipOrOfficialBadge() == true))
    ) rawStatusEmoji else null
  val lastMsg = chat.lastMessage
  val timeRaw = lastMsg?.createdAt ?: chat.lastMessageAt ?: chat.createdAt
  val timeText = remember(timeRaw) { Formatters.formatShortDateTime(timeRaw) }
  val cleanDraft = draftText?.trim().orEmpty()
  val effectiveAutoDelete = autoDeleteSeconds ?: chat.autoDeleteSeconds ?: 0

  val rowBgColor =
    when {
      isSelected -> extColors.accent.copy(alpha = if (extColors.isDark) 0.22f else 0.14f)
      chat.isPinned && extColors.isDark -> Color.White.copy(alpha = 0.032f)
      chat.isPinned -> extColors.accent.copy(alpha = 0.038f)
      else -> Color.Transparent
    }

  val onRowClick = remember(chat, actions) { { actions.onClick(chat) } }
  val onRowLongClick = remember(chat, actions) { { actions.onLongClick(chat) } }
  val onAvatarLongClick = remember(chat, actions) { { actions.onAvatarLongClick(chat) } }

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(74.dp)
        .background(rowBgColor)
        .combinedClickable(
          onClick = onRowClick,
          onLongClick = onRowLongClick,
        )
        .padding(horizontal = 14.dp)
        .testTag("chat_item_${chat.id}"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(13.dp),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier.size(54.dp)
          .combinedClickable(
            onClick = onRowClick,
            onLongClick = onAvatarLongClick,
          )
          .testTag("chat_avatar_${chat.id}"),
    ) {
      CardinalAvatar(
        title = title,
        avatarUrl = chat.avatarUrl?.ifBlank { null } ?: chat.peer?.avatarUrl?.ifBlank { null },
        avatarColor = chat.avatarColor?.ifBlank { null } ?: chat.peer?.avatarColor?.ifBlank { null },
        avatarIsHeavy = chat.avatarIsHeavy || (chat.peer?.avatarIsHeavy == true),
        isOnline = !isSelected && chat.type == "private" && !isSupportBot && isPeerOnline,
        isSavedMessages = isSaved,
        isSupportBot = isSupportBot,
        ringStyle = resolveAvatarRingStyle(
          isVerifiedBlue = isVerifiedBlue,
          isPremiumYellow = isPremiumYellow,
          isSavedMessages = isSaved,
          isSupportBot = isSupportBot,
        ),
        size = 54.dp,
        compactListMode = true,
        onlineBorderColor = if (chat.isPinned) extColors.topBarBackground else extColors.listBackground,
      )
      if (isSelected) {
        Box(
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .size(22.dp)
              .clip(CircleShape)
              .background(extColors.listBackground)
              .padding(2.dp)
              .clip(CircleShape)
              .background(extColors.accent),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            Icons.Default.Check,
            contentDescription = "انتخاب‌شده",
            tint = Color.White,
            modifier = Modifier.size(13.dp),
          )
        }
      }
    }

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.Center,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (chat.type == "group") {
            Icon(
              Icons.Outlined.Group,
              contentDescription = null,
              tint = extColors.textSecondary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
          } else if (chat.type == "channel") {
            Icon(
              Icons.Outlined.Campaign,
              contentDescription = null,
              tint = extColors.textSecondary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
          }

          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = extColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )

          if (isVerifiedBlue || isPremiumYellow || isPremiumRed) {
            Spacer(modifier = Modifier.width(4.dp))
            VerifiedBadgesRow(
              isVerifiedBlue = isVerifiedBlue,
              isPremiumYellow = isPremiumYellow,
              badgeSize = 16.dp,
              isPremiumRed = isPremiumRed,
            )
          }

          if (statusEmoji != null) {
            Spacer(modifier = Modifier.width(3.dp))
            Text(text = statusEmoji, fontSize = 13.5.sp)
          }

          if (isSupportBot) {
            Spacer(modifier = Modifier.width(5.dp))
            OfficialBotBadge()
          }

          if (effectiveAutoDelete > 0) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = "⏳", fontSize = 11.sp)
          }

          if (chat.isMuted) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
              Icons.Outlined.VolumeOff,
              contentDescription = "بی‌صدا",
              tint = extColors.textDim,
              modifier = Modifier.size(14.dp),
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          if (lastMsg != null && lastMsg.isMine && chat.type != "channel" && chat.type != "saved") {
            val status =
              when {
                peerMaxReadId != null && lastMsg.id <= peerMaxReadId -> "read"
                peerMaxDeliveredId != null && lastMsg.id <= peerMaxDeliveredId -> "delivered"
                else -> lastMsg.deliveryStatus ?: "sent"
              }
            DeliveryTicks(
              status = status,
              inOutgoingBubble = false,
              isDarkTheme = extColors.isDark,
              isSelected = false,
              tintDefault = extColors.textDim,
            )
          }
          if (timeText.isNotEmpty()) {
            Text(
              text = timeText,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Normal,
              color = extColors.textDim,
              maxLines = 1,
            )
          }
        }
      }

      val rawPreview = remember(lastMsg?.previewText, lastMsg?.body, lastMsg?.messageType) {
        val candidate = (lastMsg?.previewText ?: lastMsg?.body)?.trim().orEmpty()
        if (candidate.isEmpty() && lastMsg?.messageType == "voice_link") {
          Formatters.formatVoicePreview(null)
        } else {
          GlassButtonParser.formatPreview(candidate)
        }
      }
      val isDeletedOrEmpty =
        lastMsg == null ||
          lastMsg.messageType == "deleted" ||
          rawPreview.isEmpty() ||
          rawPreview == "پیام حذف شده" ||
          rawPreview == "پیام حذف‌شده" ||
          rawPreview == "این پیام حذف شده است" ||
          rawPreview == "این پیام حذف شده است."

      val fallbackPreview =
        when {
          isSaved -> "فضای ذخیره شخصی شما • تأییدشده"
          isSupportBot -> "ربات رسمی اطلاعیه‌های امنیتی و مدیریت"
          chat.type == "channel" -> "پستی وجود ندارد"
          chat.type == "private" -> "گفت‌وگو را شروع کنید..."
          else -> ""
        }
      val showPreviewRow =
        !typingText.isNullOrBlank() ||
          cleanDraft.isNotEmpty() ||
          !isDeletedOrEmpty ||
          fallbackPreview.isNotEmpty() ||
          chat.isPinned ||
          unreadCount > 0 ||
          unreadMentionsCount > 0 ||
          unreadReactionsCount > 0 ||
          isManualUnread ||
          chat.isBanned

      if (showPreviewRow) {
        Spacer(modifier = Modifier.height(4.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (!typingText.isNullOrBlank()) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              CardinalTypingDots(color = extColors.accentText)
              Text(
                text = typingText,
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.accentText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          } else if (cleanDraft.isNotEmpty()) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "پیش‌نویس: ",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
              )
              Text(
                text = cleanDraft,
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
            }
          } else if (isDeletedOrEmpty) {
            Text(
              text = fallbackPreview,
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textDim,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          } else {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              val senderName = lastMsg?.senderName?.trim()?.takeIf { it.isNotEmpty() }
              if (chat.type == "group" && senderName != null) {
                Text(
                  text = "${Formatters.bidiIsolate(senderName)}: ",
                  style = MaterialTheme.typography.bodyMedium,
                  color = extColors.accentText,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                )
              }
              Text(
                text = rawPreview,
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
            }
          }

          if (chat.isBanned) {
            Surface(color = BannedRed.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
              Text(
                text = "مسدود",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = BannedRed,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (chat.isPinned) {
              Icon(
                Icons.Outlined.PushPin,
                contentDescription = "گفت‌وگوی سنجاق‌شده",
                tint = extColors.textDim,
                modifier = Modifier.size(14.dp),
              )
            }
            if (unreadReactionsCount > 0) {
              val reactionBgModifier =
                if (com.example.CardinalApplication.effectiveUltraLowEnd) {
                  Modifier.background(Color(0xFFE11D48))
                } else {
                  Modifier.background(ReactionBadgeBrush)
                }
              Box(
                modifier =
                  Modifier.size(22.dp)
                    .clip(CircleShape)
                    .then(reactionBgModifier)
                    .testTag("chat_reaction_badge_${chat.id}"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Favorite,
                  contentDescription = "واکنش جدید",
                  tint = Color.White,
                  modifier = Modifier.size(12.dp),
                )
              }
            }
            if (unreadMentionsCount > 0) {
              val mentionBgModifier =
                if (com.example.CardinalApplication.effectiveUltraLowEnd) {
                  Modifier.background(extColors.accent)
                } else {
                  val mentionBadgeBrush =
                    remember(extColors.accent) {
                      Brush.linearGradient(listOf(Color(0xFF3390EC), extColors.accent))
                    }
                  Modifier.background(mentionBadgeBrush)
                }
              Box(
                modifier =
                  Modifier.size(22.dp)
                    .clip(CircleShape)
                    .then(mentionBgModifier)
                    .testTag("chat_mention_badge_${chat.id}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "@",
                  color = Color.White,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.ExtraBold,
                )
              }
            }
            if (unreadCount > 0) {
              Box(
                modifier =
                  Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                    .clip(CircleShape)
                    .background(if (chat.isMuted) extColors.mutedBadge else extColors.unreadBadge)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = Formatters.formatInt(unreadCount),
                  fontSize = 11.5.sp,
                  color = Color.White,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            } else if (isManualUnread) {
              Box(
                modifier =
                  Modifier.size(10.dp)
                    .clip(CircleShape)
                    .background(if (chat.isMuted) extColors.mutedBadge else extColors.unreadBadge)
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StartPrivateDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
  var value by remember { mutableStateOf("") }
  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("گفت‌وگوی خصوصی جدید") },
    text = {
      CardinalTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text("شماره موبایل یا ${Formatters.ltrIsolate("@username")}") },
        singleLine = true,
        isLtr = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(onClick = { if (value.isNotBlank()) onConfirm(value) }) { Text("شروع") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } },
  )
}

@Composable
private fun CreateGroupDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String, String, Long?, Boolean, String, Boolean) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var avatarUrl by remember { mutableStateOf("") }
  var avatarSizeBytes by remember { mutableStateOf<Long?>(null) }
  var isAvatarUploading by remember { mutableStateOf(false) }
  var username by remember { mutableStateOf("") }
  var isPublic by remember { mutableStateOf(false) }
  var allowGlassMessages by remember { mutableStateOf(true) }

  CardinalAlertDialog(
    onDismissRequest = { if (!isAvatarUploading) onDismiss() },
    title = { Text("ساخت گروه جدید") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AvatarPickerRow(
          title = title.ifBlank { "گ" },
          avatarUrl = avatarUrl,
          onAvatarUploaded = { url, sizeBytes ->
            avatarUrl = url
            avatarSizeBytes = sizeBytes
          },
          onAvatarRemoved = {
            avatarUrl = ""
            avatarSizeBytes = null
          },
          onUploadingChanged = { isAvatarUploading = it },
        )
        CardinalTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("نام گروه") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        CardinalTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("توضیحات (اختیاری)") },
          singleLine = false,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Switch(checked = isPublic, onCheckedChange = { isPublic = it })
          Spacer(modifier = Modifier.width(8.dp))
          Text("گروه عمومی (قابل جست‌وجو)", style = MaterialTheme.typography.bodyMedium)
        }
        if (isPublic) {
          CardinalTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("آیدی عمومی گروه (اختیاری، حداقل ۶ کاراکتر)") },
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Switch(checked = allowGlassMessages, onCheckedChange = { allowGlassMessages = it })
          Spacer(modifier = Modifier.width(8.dp))
          Text("پیام شیشه‌ای ورود اعضا", style = MaterialTheme.typography.bodyMedium)
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isAvatarUploading,
        onClick = {
          if (title.trim().length >= 2) {
            onConfirm(title, description, avatarUrl, avatarSizeBytes, isPublic, username, allowGlassMessages)
          }
        }
      ) {
        Text("ایجاد گروه")
      }
    },
    dismissButton = { TextButton(enabled = !isAvatarUploading, onClick = onDismiss) { Text("لغو") } },
  )
}

@Composable
private fun CreateChannelDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String, String, Long?, String, Boolean) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var avatarUrl by remember { mutableStateOf("") }
  var avatarSizeBytes by remember { mutableStateOf<Long?>(null) }
  var isAvatarUploading by remember { mutableStateOf(false) }
  var username by remember { mutableStateOf("") }
  var isPublic by remember { mutableStateOf(true) }

  CardinalAlertDialog(
    onDismissRequest = { if (!isAvatarUploading) onDismiss() },
    title = { Text("ساخت کانال جدید") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AvatarPickerRow(
          title = title.ifBlank { "ک" },
          avatarUrl = avatarUrl,
          onAvatarUploaded = { url, sizeBytes ->
            avatarUrl = url
            avatarSizeBytes = sizeBytes
          },
          onAvatarRemoved = {
            avatarUrl = ""
            avatarSizeBytes = null
          },
          onUploadingChanged = { isAvatarUploading = it },
        )
        CardinalTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("نام کانال") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        CardinalTextField(
          value = username,
          onValueChange = { username = it },
          label = { Text("آیدی کانال (اختیاری، حداقل ۶ کاراکتر)") },
          singleLine = true,
          isLtr = true,
          modifier = Modifier.fillMaxWidth(),
        )
        CardinalTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("توضیحات کانال") },
          singleLine = false,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Switch(checked = isPublic, onCheckedChange = { isPublic = it })
          Spacer(modifier = Modifier.width(8.dp))
          Text("کانال عمومی (قابل جست‌وجو)", style = MaterialTheme.typography.bodyMedium)
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isAvatarUploading,
        onClick = {
          if (title.trim().length >= 2) {
            onConfirm(title, description, avatarUrl, avatarSizeBytes, username, isPublic)
          }
        }
      ) {
        Text("ایجاد کانال")
      }
    },
    dismissButton = { TextButton(enabled = !isAvatarUploading, onClick = onDismiss) { Text("لغو") } },
  )
}

@Composable
private fun JoinInviteDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
  var code by remember { mutableStateOf("") }
  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("عضویت با لینک دعوت") },
    text = {
      CardinalTextField(
        value = code,
        onValueChange = { code = it },
        label = { Text("کد یا لینک دعوت (#join=...)") },
        singleLine = true,
        isLtr = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(onClick = { if (code.isNotBlank()) onConfirm(code) }) { Text("عضویت") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } },
  )
}
