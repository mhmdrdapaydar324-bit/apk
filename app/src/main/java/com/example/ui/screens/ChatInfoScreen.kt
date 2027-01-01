package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.CardinalApplication
import com.example.data.media.AvatarUploadHelper
import com.example.data.media.AvatarUploadState
import com.example.data.model.*
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.ChatInfoViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.util.AdTargetParser
import com.example.util.Formatters
import com.example.util.ParsedTarget
import com.example.util.effectiveIsVerifiedBlue
import com.example.util.hasVipOrOfficialBadge
import com.example.util.isSavedChat
import com.example.util.isSupportBotChat
import kotlinx.coroutines.launch

private val MEMBER_ROW_SINGLE_SHAPE = RoundedCornerShape(12.dp)
private val MEMBER_ROW_TOP_SHAPE = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
private val MEMBER_ROW_BOTTOM_SHAPE = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
private val MEMBER_ROW_MIDDLE_SHAPE = RoundedCornerShape(0.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatInfoScreen(
  chatId: Long,
  repo: CardinalRepository,
  mainViewModel: MainViewModel,
  onBack: () -> Unit,
  onLeftOrDeleted: () -> Unit,
  onOpenChat: (Long) -> Unit,
  initialChatType: String = "",
  viewModel: ChatInfoViewModel = viewModel(
    key = "chat_info_$chatId",
    factory = ChatInfoViewModel.Factory(
      chatId,
      repo,
      mainViewModel.chatsFlow.value.firstOrNull { it.id == chatId },
    ),
  ),
) {
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val extColors = LocalCardinalColors.current
  val callManager = remember(context) { (context.applicationContext as CardinalApplication).callManager }
  var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
  val callPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val hasAudio =
        results[Manifest.permission.RECORD_AUDIO] == true ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
      if (hasAudio) {
        pendingCallAction?.invoke()
      } else {
        Toast.makeText(context, "برای برقراری تماس دسترسی به میکروفون لازم است.", Toast.LENGTH_SHORT).show()
      }
      pendingCallAction = null
    }
  val launchCallWithPerms: (Boolean, () -> Unit) -> Unit = { needVideo, action ->
    val hasAudio =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val hasCam =
      !needVideo ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
          PackageManager.PERMISSION_GRANTED
    if (hasAudio && hasCam) {
      action()
    } else {
      pendingCallAction = action
      val perms =
        if (needVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)
      callPermLauncher.launch(perms)
    }
  }
  val currentUser by mainViewModel.currentUserFlow.collectAsStateWithLifecycle()
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current

  val infoState by viewModel.uiState.collectAsStateWithLifecycle()
  val chat = infoState.chat
  val peerProfile = infoState.peerProfile
  val mediaMessages = infoState.mediaMessages
  val mediaFilter = infoState.mediaFilter
  val bannedUsers = infoState.bannedUsers
  val contacts = infoState.contacts
  var selectedSection by remember(chatId) { mutableIntStateOf(1) }
  val statusMessage = infoState.statusMessage
  val isLoading = infoState.isLoading

  var showEditChatDialog by remember { mutableStateOf(false) }
  var showAddMemberDialog by remember { mutableStateOf(false) }
  var showThemeSheet by remember { mutableStateOf(false) }
  var showAutoDeleteDialog by remember { mutableStateOf(false) }
  var showLeaveConfirmDialog by remember { mutableStateOf(false) }
  var zoomedAvatarUrl by remember { mutableStateOf<String?>(null) }
  var adminTargetMember by remember { mutableStateOf<UserDto?>(null) }
  var transferOwnerCandidate by remember { mutableStateOf<UserDto?>(null) }
  var banCandidate by remember { mutableStateOf<UserDto?>(null) }
  var kickCandidate by remember { mutableStateOf<UserDto?>(null) }
  var memberActionTarget by remember { mutableStateOf<UserDto?>(null) }
  var reportTarget by remember { mutableStateOf<Pair<String, Long>?>(null) }

  fun loadAll() = viewModel.loadAll()

  LaunchedEffect(showAddMemberDialog) {
    if (showAddMemberDialog) {
      viewModel.loadContactsIfNeeded()
    }
  }

  val currentChat = chat
  val currentUserId = currentUser?.id
  val isOwner = currentChat?.myRole == "owner"
  val isAdmin = currentChat?.myRole == "admin"
  val canChangeInfo =
    currentChat != null &&
      currentChat.type != "private" &&
      (isOwner || (isAdmin && currentChat.myPermissions?.get("can_change_info") == true))
  val canInvite =
    when {
      currentChat == null || currentChat.type == "private" -> false
      isOwner -> true
      isAdmin -> currentChat.myPermissions?.get("can_invite_users") == true
      currentChat.type == "group" -> currentChat.memberPermissions?.canAddMembers == true
      else -> false
    }
  val canRestrict =
    isOwner || (isAdmin && currentChat?.myPermissions?.get("can_restrict_members") == true)
  val canPromote =
    isOwner || (isAdmin && currentChat?.myPermissions?.get("can_promote_members") == true)
  val effectiveCanViewMembers =
    when {
      currentChat == null || currentChat.type == "private" -> false
      isOwner -> true
      currentChat.canViewMembers != null -> currentChat.canViewMembers
      currentChat.type == "channel" ->
        isAdmin && (currentChat.myPermissions?.get("can_view_members") == true)
      currentChat.type == "group" ->
        if (isAdmin) currentChat.myPermissions?.get("can_view_members") == true
        else (currentChat.memberPermissions?.canViewMembers ?: true)
      else -> false
    }
  val effectiveCanViewAdmins =
    when {
      currentChat == null || currentChat.type == "private" -> false
      isOwner -> true
      currentChat.canViewAdmins != null -> currentChat.canViewAdmins
      currentChat.type == "channel" ->
        isAdmin && (currentChat.myPermissions?.get("can_view_admins") == true)
      currentChat.type == "group" ->
        if (isAdmin) currentChat.myPermissions?.get("can_view_admins") == true
        else (currentChat.memberPermissions?.canViewAdmins ?: true)
      else -> false
    }
  val canSeePeopleTab = effectiveCanViewMembers || effectiveCanViewAdmins
  val canSeeBansTab =
    currentChat != null && currentChat.type != "private" && (isOwner || canRestrict)
  val canShowInviteLink =
    currentChat != null &&
      currentChat.type != "private" &&
      !currentChat.inviteCode.isNullOrBlank() &&
      (isOwner || (currentChat.canViewInviteLink && !(currentChat.type == "channel" && !isAdmin)))

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, canSeePeopleTab) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.onResumeCheck(canSeePeopleTab)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  var hasAppliedInitialTab by remember(chatId) { mutableStateOf(false) }
  LaunchedEffect(currentChat?.id, canSeePeopleTab, canSeeBansTab) {
    if (currentChat != null && currentChat.type != "private") {
      if (!hasAppliedInitialTab) {
        hasAppliedInitialTab = true
        selectedSection = if (canSeePeopleTab) 0 else 1
      } else {
        if (selectedSection == 0 && !canSeePeopleTab) selectedSection = 1
        if (selectedSection == 2 && !canSeeBansTab) selectedSection = 1
      }
    }
  }

  val resolvedHeaderType = currentChat?.type ?: initialChatType.ifBlank { null }

  Scaffold(
    containerColor = extColors.groupedBackground,
    topBar = {
      Column(modifier = Modifier.background(extColors.topBarBackground).statusBarsPadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("chat_info_back")) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "بازگشت",
              tint = extColors.textPrimary,
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text =
              when (resolvedHeaderType) {
                "group" -> "اطلاعات گروه"
                "channel" -> "اطلاعات کانال"
                "saved" -> "پیام‌های ذخیره‌شده"
                "private" -> "پروفایل کاربر"
                else -> "اطلاعات گفت‌وگو"
              },
            style = MaterialTheme.typography.titleLarge,
            color = extColors.textPrimary,
            modifier = Modifier.weight(1f),
          )
          if (canChangeInfo && currentChat != null && currentChat.type != "private") {
            IconButton(
              onClick = { showEditChatDialog = true },
              modifier = Modifier.testTag("chat_info_edit_button"),
            ) {
              Icon(
                Icons.Default.Edit,
                contentDescription = "ویرایش تنظیمات",
                tint = extColors.textSecondary,
              )
            }
          }
        }
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
      }
    },
  ) { innerPadding ->
    if (isLoading && currentChat == null) {
      Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        ShimmerChatListPlaceholder(count = 6)
      }
    } else if (currentChat != null) {
      val members = remember(infoState.members) { infoState.members.distinctBy { it.id } }
      val listState = rememberLazyListState()
      val isPeopleTabActive = selectedSection == 0 && canSeePeopleTab && currentChat.type != "private"
      val isMediaTabActive = selectedSection == 1 || currentChat.type == "private"
      val shouldLoadMore by remember(listState) {
        derivedStateOf {
          val info = listState.layoutInfo
          val total = info.totalItemsCount
          val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
          total > 0 && lastVisible >= total - 4
        }
      }
      LaunchedEffect(
        shouldLoadMore,
        isPeopleTabActive,
        isMediaTabActive,
        infoState.hasMoreMembers,
        infoState.hasMoreMedia,
        members.size,
        mediaMessages.size,
      ) {
        if (shouldLoadMore) {
          when {
            isPeopleTabActive && infoState.hasMoreMembers -> viewModel.loadMoreMembers()
            isMediaTabActive && infoState.hasMoreMedia -> viewModel.loadMoreMedia()
          }
        }
      }

      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentPadding = PaddingValues(bottom = 28.dp),
      ) {
        // Clean Telegram Profile Header with 12dp rounded quick action tiles
        item(key = "hero", contentType = "header") {
          val displayTitle = Formatters.chatDisplayTitle(currentChat)
          val isSupportBot = currentChat.isSupportBotChat()
          val isSaved = currentChat.isSavedChat()
          val vBlue = isSupportBot || isSaved || currentChat.effectiveIsVerifiedBlue() || (peerProfile?.isVerifiedBlue == true)
          val pYellow = !isSaved && (currentChat.isPremiumYellow || (peerProfile?.isPremiumYellow == true))
          val pRedExpiry = peerProfile?.redBadgeExpiresAt ?: currentChat.redBadgeExpiresAt
          val pRed =
            currentChat.type == "private" &&
              !isSaved &&
              !isSupportBot &&
              Formatters.isRedBadgeActive(
                currentChat.isPremiumRed || (peerProfile?.isPremiumRed == true) || (peerProfile?.canAccessAnimeHome == true),
                pRedExpiry,
              )

          Column(
            modifier =
              Modifier.fillMaxWidth()
                .background(extColors.topBarBackground)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            val heroAvatarUrl =
              currentChat.avatarUrl?.ifBlank { null } ?: peerProfile?.avatarUrl?.ifBlank { null }
            val canUploadChatAvatar = canChangeInfo && currentChat.type != "private"
            var isUploadingChatAvatar by remember { mutableStateOf(false) }
            val chatAvatarPicker =
              rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri == null || !canUploadChatAvatar) return@rememberLauncherForActivityResult
                isUploadingChatAvatar = true
                scope.launch {
                  when (val uploadRes = AvatarUploadHelper.uploadAvatar(context, uri)) {
                    is AvatarUploadState.Success -> {
                      when (
                        val apiRes =
                          repo.updateChat(
                            chatId,
                            UpdateChatRequest(
                              avatarUrl = uploadRes.result.url,
                              avatarSizeBytes = uploadRes.result.sizeBytes,
                            ),
                          )
                      ) {
                        is ApiResult.Success -> {
                          viewModel.setStatusMessage("تصویر به‌روزرسانی شد.")
                          loadAll()
                        }
                        is ApiResult.Error -> viewModel.setStatusMessage(apiRes.message)
                      }
                    }
                    is AvatarUploadState.Error -> viewModel.setStatusMessage(uploadRes.message)
                  }
                  isUploadingChatAvatar = false
                }
              }
            Box(contentAlignment = Alignment.Center) {
              CardinalAvatar(
                title = displayTitle,
                avatarUrl = heroAvatarUrl,
                avatarColor = currentChat.avatarColor?.ifBlank { null } ?: peerProfile?.avatarColor?.ifBlank { null },
                avatarIsHeavy =
                  currentChat.avatarIsHeavy || (peerProfile?.avatarIsHeavy == true),
                isOnline = !isSupportBot && peerProfile?.isOnline == true,
                isSavedMessages = isSaved,
                isSupportBot = isSupportBot,
                ringStyle = resolveAvatarRingStyle(
                  isVerifiedBlue = vBlue,
                  isPremiumYellow = pYellow,
                  isSavedMessages = isSaved,
                  isSupportBot = isSupportBot,
                ),
                onlineBorderColor = extColors.topBarBackground,
                size = 86.dp,
                onClick = heroAvatarUrl?.let { url -> { zoomedAvatarUrl = url } },
              )
              if (isUploadingChatAvatar) {
                Surface(
                  color = Color.Black.copy(alpha = 0.45f),
                  shape = CircleShape,
                  modifier = Modifier.size(86.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                      strokeWidth = 2.5.dp,
                      color = Color.White,
                      modifier = Modifier.size(28.dp),
                    )
                  }
                }
              }
              if (canUploadChatAvatar) {
                Surface(
                  color = extColors.accent,
                  shape = CircleShape,
                  shadowElevation = 2.dp,
                  border = BorderStroke(2.dp, extColors.topBarBackground),
                  modifier =
                    Modifier.align(Alignment.BottomEnd)
                      .minimumInteractiveComponentSize()
                      .size(32.dp)
                      .clickable(enabled = !isUploadingChatAvatar) {
                        chatAvatarPicker.launch(
                          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                      }
                      .testTag("chat_info_avatar_camera_badge"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.Default.PhotoCamera,
                      contentDescription = "تغییر تصویر",
                      tint = Color.White,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
            if (zoomedAvatarUrl != null) {
              AvatarLightboxDialog(
                imageUrl = zoomedAvatarUrl.orEmpty(),
                title = displayTitle,
                onDismiss = { zoomedAvatarUrl = null },
              )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = displayTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp),
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              VerifiedBadgesRow(isVerifiedBlue = vBlue, isPremiumYellow = pYellow, badgeSize = 19.dp, isPremiumRed = pRed)
              if (isSupportBot) {
                OfficialBotBadge()
              }
            }
            if (isSupportBot) {
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                color = Color(0x1F0EA5E9),
                border = BorderStroke(0.75.dp, Color(0x5538BDF8)),
                shape = RoundedCornerShape(10.dp),
              ) {
                Text(
                  text = "ربات رسمی اطلاعیه‌های امنیتی و مدیریت کاردینال (فقط خواندنی)",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (extColors.isDark) Color(0xFFBAE6FD) else Color(0xFF0369A1),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
            } else if (isSaved) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "فضای ذخیره شخصی شما • تأییدشده",
                style = MaterialTheme.typography.bodySmall,
                color = extColors.accentText,
              )
            } else if (currentChat.type == "private" && peerProfile != null) {
              val p = peerProfile
              if (p != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text =
                    when {
                      p.isOnline -> "آنلاین"
                      p.lastSeenHidden -> "آخرین بازدید اخیراً"
                      !p.lastSeenAt.isNullOrBlank() ->
                        "آخرین بازدید: ${Formatters.formatShortDateTime(p.lastSeenAt)}"
                      else -> ""
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = if (p.isOnline) OnlineEmerald else extColors.textSecondary,
                )
              }
            } else {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  if (currentChat.type == "channel")
                    "${Formatters.formatInt(currentChat.memberCount)} مشترک"
                  else
                    "${Formatters.formatInt(currentChat.memberCount)} عضو" +
                      (currentChat.onlineCount?.takeIf { it > 0 }?.let {
                        " • ${Formatters.formatInt(it)} آنلاین"
                      } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textSecondary,
              )
            }
            if (currentChat.yellowBadgeFromOwner) {
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                color = PremiumYellow.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
              ) {
                Text(
                  text = "تیک زرد ویژه (به ارث رسیده از مالک)",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (extColors.isDark) PremiumGoldStart else Color(0xFFB45309),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
              }
            }
            if (pRed) {
              val redDays = remember(pRedExpiry) { Formatters.formatRemainingDays(pRedExpiry) }
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                color = PremiumRedMid.copy(alpha = 0.14f),
                border = BorderStroke(0.75.dp, PremiumRedStart.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(999.dp),
              ) {
                Text(
                  text =
                    if (redDays != null && redDays > 0)
                      "اشتراک تیک قرمز فعال • ${Formatters.formatInt(redDays)} روز باقی‌مانده"
                    else "اشتراک تیک قرمز فعال (دسترسی به بخش خانه)",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (extColors.isDark) PremiumRedStart else PremiumRedEnd,
                  fontWeight = FontWeight.Medium,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
              }
            }
            val handle = currentChat.channelUsername ?: peerProfile?.username
            if (!handle.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(8.dp))
              Surface(
                color = extColors.accentSoft,
                shape = RoundedCornerShape(999.dp),
                modifier =
                  Modifier.clickable {
                    clipboard.setText(AnnotatedString("@$handle"))
                    viewModel.setStatusMessage("آیدی ${Formatters.formatHandle(handle)} کپی شد.")
                  },
              ) {
                Text(
                  text = Formatters.formatHandle(handle),
                  style = MaterialTheme.typography.labelMedium,
                  color = extColors.accentText,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
              }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              HeroQuickActionButton(
                icon = Icons.Default.ChatBubbleOutline,
                label = "پیام",
                onClick = onBack,
                modifier = Modifier.weight(1f),
              )
              HeroQuickActionButton(
                icon =
                  if (currentChat.isMuted) Icons.Default.NotificationsOff
                  else Icons.Default.NotificationsActive,
                label = if (currentChat.isMuted) "باصدا" else "بی‌صدا",
                onClick = {
                  scope.launch {
                    repo.toggleMute(chatId)
                    loadAll()
                    mainViewModel.refreshInitialData()
                  }
                },
                modifier = Modifier.weight(1f),
              )
              val p = peerProfile
              if (currentChat.type == "private" && !currentChat.isSupportBotChat() && p != null) {
                HeroQuickActionButton(
                  icon = if (p.isContact) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                  label = if (p.isContact) "حذف" else "مخاطب",
                  onClick = {
                    scope.launch {
                      val res =
                        if (p.isContact) repo.deleteContact(p.id)
                        else repo.addContact(AddContactRequest(userId = p.id))
                      if (res is ApiResult.Success) {
                        viewModel.setStatusMessage(
                          if (p.isContact) "از مخاطبین حذف شد." else "به مخاطبین اضافه شد."
                        )
                        loadAll()
                      } else if (res is ApiResult.Error) viewModel.setStatusMessage(res.message)
                    }
                  },
                  modifier = Modifier.weight(1f),
                )
                HeroQuickActionButton(
                  icon = Icons.Default.Block,
                  label = if (p.isBlockedByMe) "رفع مسدود" else "مسدود",
                  onClick = {
                    scope.launch {
                      val res =
                        if (p.isBlockedByMe) repo.unblockUser(p.id) else repo.blockUser(p.id)
                      if (res is ApiResult.Success) loadAll()
                      else if (res is ApiResult.Error) viewModel.setStatusMessage(res.message)
                    }
                  },
                  modifier = Modifier.weight(1f),
                )
              } else if (!currentChat.isSupportBotChat() && canInvite) {
                HeroQuickActionButton(
                  icon = Icons.Default.PersonAdd,
                  label = "افزودن عضو",
                  onClick = { showAddMemberDialog = true },
                  modifier = Modifier.weight(1f),
                )
              }
              if (!currentChat.isSavedChat() && !currentChat.isSupportBotChat() && !isOwner && currentChat.type != "private") {
                HeroQuickActionButton(
                  icon = Icons.Default.Flag,
                  label = "گزارش",
                  onClick = {
                    reportTarget = "chat" to currentChat.id
                  },
                  modifier = Modifier.weight(1f),
                )
              }
            }
            if (currentChat.type == "private" && !currentChat.isSupportBotChat() && !currentChat.isSavedChat() && chatId > 0L) {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilledTonalButton(
                  onClick = {
                    launchCallWithPerms(false) {
                      callManager.startCall(
                        chatId = chatId,
                        chatTitle = displayTitle,
                        chatType = currentChat.type,
                        chatAvatarUrl = heroAvatarUrl,
                        callType = "voice",
                      )
                    }
                  },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chat_voice_call_btn"),
                ) {
                  Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("تماس صوتی", maxLines = 1)
                }
                FilledTonalButton(
                  onClick = {
                    launchCallWithPerms(true) {
                      callManager.startCall(
                        chatId = chatId,
                        chatTitle = displayTitle,
                        chatType = currentChat.type,
                        chatAvatarUrl = heroAvatarUrl,
                        callType = "video",
                      )
                    }
                  },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chat_video_call_btn"),
                ) {
                  Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("تماس تصویری", maxLines = 1)
                }
              }
            }
            if (!currentChat.isSupportBotChat() && currentChat.canChangeChatSettings()) {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { showThemeSheet = true },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("تم رنگی چت", maxLines = 1)
                }
                OutlinedButton(
                  onClick = { showAutoDeleteDialog = true },
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Default.AutoDelete, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(
                    if ((currentChat.autoDeleteSeconds ?: 0) > 0)
                      "حذف: ${Formatters.formatAutoDeleteShort(currentChat.autoDeleteSeconds ?: 0)}"
                    else "حذف خودکار",
                    maxLines = 1,
                  )
                }
              }
            }
            if (currentChat.type != "private" && !currentChat.isSavedChat() && !currentChat.isSupportBotChat() && !currentChat.isMandatory) {
              Spacer(modifier = Modifier.height(10.dp))
              OutlinedButton(
                onClick = { showLeaveConfirmDialog = true },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = BannedRed),
                border = BorderStroke(1.dp, BannedRed.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("chat_info_top_leave_btn"),
              ) {
                Icon(Icons.Default.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                  text = if (currentChat.type == "channel") "خروج از کانال" else "خروج از گروه",
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                )
              }
            }
          }
          HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
        }

        if (!statusMessage.isNullOrBlank()) {
          item(key = "status", contentType = "banner") {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
              color = extColors.accentSoft,
              modifier = Modifier.fillMaxWidth().animateContentSize(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(statusMessage.orEmpty(), color = extColors.textPrimary, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.setStatusMessage(null) }) {
                  Icon(Icons.Default.Close, contentDescription = "بستن", tint = extColors.textSecondary)
                }
              }
            }
          }
        }

        // Info & Bio Grouped Section
        val desc = currentChat.description ?: peerProfile?.bio
        val hasPublicPhone = currentChat.type == "private" && !peerProfile?.phone.isNullOrBlank()
        val hasBirthDate = currentChat.type == "private" && !peerProfile?.birthDate.isNullOrBlank()
        val hasDesc = !desc.isNullOrBlank()
        if (hasDesc || currentChat.isBanned || hasPublicPhone || hasBirthDate) {
          item(key = "bio", contentType = "section") {
            Spacer(modifier = Modifier.height(12.dp))
            CardinalGroupedSection {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var hasPrevRow = false
                if (currentChat.isBanned) {
                  hasPrevRow = true
                  Surface(
                    color = BannedRed.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = "مسدودشده توسط مدیریت: ${currentChat.banReason ?: ""}",
                      style = MaterialTheme.typography.bodySmall,
                      color = BannedRed,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(10.dp),
                    )
                  }
                }
                if (hasDesc) {
                  if (hasPrevRow) {
                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))
                  }
                  hasPrevRow = true
                  Column {
                    Text(
                      text = if (currentChat.type == "private") "بیوگرافی" else "توضیحات",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    RichMessageText(
                      text = desc.orEmpty(),
                      textColor = MaterialTheme.colorScheme.onSurface,
                      linkColor = MaterialTheme.colorScheme.primary,
                      onUsernameClick = { uname -> mainViewModel.resolveUsername(uname) },
                      onInviteCodeClick = { code -> mainViewModel.openInvitePreview(code) },
                      onUrlClick = { url ->
                        when (val target = AdTargetParser.parseRawUrl(url)) {
                          is ParsedTarget.Invite -> mainViewModel.openInvitePreview(target.code)
                          is ParsedTarget.Mention -> mainViewModel.resolveUsername(target.handle, target.postId)
                          is ParsedTarget.External -> {
                            runCatching {
                              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.url)))
                            }
                          }
                        }
                      },
                    )
                  }
                }
                val phoneValue = peerProfile?.phone?.takeIf { it.isNotBlank() }
                if (currentChat.type == "private" && phoneValue != null) {
                  if (hasPrevRow) {
                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))
                  }
                  hasPrevRow = true
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    SettingsIconBadge(Icons.Default.Phone, OnlineEmerald, size = 34.dp)
                    Column {
                      Text(Formatters.formatPhone(phoneValue), style = MaterialTheme.typography.bodyMedium)
                      Text(
                        "شماره موبایل",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
                val birthValue = peerProfile?.birthDate?.takeIf { it.isNotBlank() }
                if (currentChat.type == "private" && birthValue != null) {
                  if (hasPrevRow) {
                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))
                  }
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    SettingsIconBadge(Icons.Default.Cake, PremiumYellow, size = 34.dp)
                    Column {
                      Text(birthValue, style = MaterialTheme.typography.bodyMedium)
                      Text(
                        "تاریخ تولد",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Invite Link Card
        if (canShowInviteLink) {
          val inviteUrl = "${CardinalConstants.INVITE_URL_PREFIX}${currentChat.inviteCode}"
          item(key = "invite", contentType = "section") {
            Spacer(modifier = Modifier.height(12.dp))
            CardinalGroupedSection {
              Column(modifier = Modifier.padding(16.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  SettingsIconBadge(Icons.Default.Link, CardinalSky)
                  Column(modifier = Modifier.weight(1f)) {
                    Text("لینک دعوت اختصاصی", style = MaterialTheme.typography.titleSmall)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                      Text(
                        text = inviteUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                      )
                    }
                  }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  FilledTonalButton(
                    onClick = {
                      clipboard.setText(AnnotatedString(inviteUrl))
                      viewModel.setStatusMessage("لینک دعوت کپی شد.")
                    },
                    shape = RoundedCornerShape(12.dp),
                  ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("کپی لینک")
                  }
                  if (currentChat.canManageInviteLink) {
                    OutlinedButton(
                      onClick = {
                        scope.launch {
                          when (val res = repo.regenerateInviteLink(chatId)) {
                            is ApiResult.Success -> {
                              viewModel.setStatusMessage("لینک دعوت جدید ساخته شد.")
                              loadAll()
                            }
                            is ApiResult.Error -> viewModel.setStatusMessage(res.message)
                          }
                        }
                      },
                      shape = RoundedCornerShape(12.dp),
                    ) {
                      Text("بازتولید لینک")
                    }
                  }
                }
              }
            }
          }
        }

        // Section Tabs or Private Shared Media Header
        if (currentChat.type == "private") {
          item(key = "media_section_header") {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "رسانه‌های اشتراکی",
              style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
              fontWeight = FontWeight.SemiBold,
              color = extColors.accentText,
              modifier = Modifier.padding(horizontal = 16.dp).padding(top = 4.dp),
            )
          }
        } else {
          item(key = "section_tabs") {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .horizontalScroll(rememberScrollState())
                  .padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (canSeePeopleTab) {
                val totalPeopleCount = infoState.membersTotal.takeIf { it > 0 } ?: currentChat.memberCount
                val peopleTabLabel =
                  when {
                    !effectiveCanViewMembers && effectiveCanViewAdmins ->
                      "مدیران (${Formatters.formatInt(members.size)})"
                    currentChat.type == "channel" ->
                      "مشترکین (${Formatters.formatInt(totalPeopleCount)})"
                    else ->
                      "اعضا (${Formatters.formatInt(totalPeopleCount)})"
                  }
                InfoOptionChip(
                  label = peopleTabLabel,
                  selected = selectedSection == 0,
                  onClick = { selectedSection = 0 },
                )
              }
              InfoOptionChip(
                label = "رسانه‌های اشتراکی",
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
              )
              if (canSeeBansTab) {
                InfoOptionChip(
                  label = "مسدودشده‌ها (${Formatters.formatInt(bannedUsers.size)})",
                  selected = selectedSection == 2,
                  onClick = { selectedSection = 2 },
                )
              }
            }
          }
        }

        if (selectedSection == 0 && canSeePeopleTab && currentChat.type != "private") {
          item(key = "members_top_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
          }
          if (members.isEmpty()) {
            item(key = "members_empty", contentType = "section") {
              CardinalGroupedSection {
                Text(
                  text =
                    if (!effectiveCanViewMembers && effectiveCanViewAdmins) "مدیری در دسترس نیست."
                    else "فهرست اعضا در دسترس نیست.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          } else {
            itemsIndexed(
              items = members,
              key = { _, m -> "member_${m.id}" },
              contentType = { _, _ -> "member_row" },
            ) { idx, member ->
              val isFirst = idx == 0
              val isLast = idx == members.lastIndex && !infoState.isLoadingMoreMembers
              val rowShape =
                when {
                  isFirst && isLast -> MEMBER_ROW_SINGLE_SHAPE
                  isFirst -> MEMBER_ROW_TOP_SHAPE
                  isLast -> MEMBER_ROW_BOTTOM_SHAPE
                  else -> MEMBER_ROW_MIDDLE_SHAPE
                }
              val canModerateMember =
                member.id != currentUserId &&
                  member.role != "owner" &&
                  (isOwner ||
                    (isAdmin && (canPromote || (canRestrict && member.role == "member"))))
              val roleLabel =
                when (member.role) {
                  "owner" -> "مالک"
                  "admin" -> member.customTitle?.takeIf { it.isNotBlank() } ?: "مدیر"
                  else -> "عضو"
                }
              val cleanUsername = member.username?.trim()?.removePrefix("@")?.ifBlank { null }
              val memberHasVip = member.hasVipOrOfficialBadge()
              val memberStatusEmoji =
                if (memberHasVip) member.statusEmoji?.takeIf { it.isNotBlank() } else null
              Surface(
                shape = rowShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column {
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .combinedClickable(
                          onClick = {
                            if (member.id != currentUserId) {
                              mainViewModel.openUserProfilePreview(member.id)
                            }
                          },
                          onLongClick = {
                            if (canModerateMember) memberActionTarget = member
                          },
                        )
                        .padding(start = 14.dp, end = if (canModerateMember) 4.dp else 14.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    CardinalAvatar(
                      title = member.fullName,
                      avatarUrl = member.avatarUrl,
                      avatarColor = member.avatarColor,
                      avatarIsHeavy = member.avatarIsHeavy,
                      isOnline = member.isOnline,
                      isSupportBot = member.isSupportBot,
                      ringStyle = resolveAvatarRingStyle(
                        isVerifiedBlue = member.isVerifiedBlue,
                        isPremiumYellow = member.isPremiumYellow,
                        isSupportBot = member.isSupportBot,
                      ),
                      size = 44.dp,
                      compactListMode = true,
                    )
                    Column(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                      ) {
                        Text(
                          text = member.fullName,
                          style = MaterialTheme.typography.titleSmall,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.weight(1f, fill = false),
                        )
                        VerifiedBadgesRow(
                          member.isVerifiedBlue,
                          member.isPremiumYellow,
                          badgeSize = 13.dp,
                          isPremiumRed = Formatters.isRedBadgeActive(member.isPremiumRed || member.canAccessAnimeHome, member.redBadgeExpiresAt),
                        )
                        if (memberStatusEmoji != null) {
                          Text(text = memberStatusEmoji, fontSize = 12.5.sp)
                        }
                        if (member.role == "owner" || member.role == "admin") {
                          val roleColor =
                            if (member.role == "owner") PremiumYellow else extColors.accentText
                          Surface(
                            color = roleColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp),
                          ) {
                            Text(
                              text = roleLabel,
                              fontSize = 10.5.sp,
                              fontWeight = FontWeight.SemiBold,
                              color = roleColor,
                              maxLines = 1,
                              modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                            )
                          }
                        }
                      }
                      if (cleanUsername != null) {
                        Text(
                          text = Formatters.formatHandle(cleanUsername),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      } else if (member.role == "member") {
                        Text(
                          text = "عضو",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                        )
                      }
                    }

                    if (canModerateMember) {
                      IconButton(
                        onClick = { memberActionTarget = member },
                        modifier = Modifier.testTag("member_actions_${member.id}"),
                      ) {
                        Icon(
                          imageVector = Icons.Default.MoreVert,
                          contentDescription = "گزینه‌های مدیریت عضو",
                          tint = extColors.textSecondary,
                        )
                      }
                    }
                  }
                  if (idx < members.lastIndex || infoState.isLoadingMoreMembers) {
                    CardinalRowDivider(startIndent = 68.dp)
                  }
                }
              }
            }
            if (infoState.isLoadingMoreMembers) {
              item(key = "loading_more_members", contentType = "loader") {
                Surface(
                  shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                  color = MaterialTheme.colorScheme.surface,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                  }
                }
              }
            }
          }
        }

        if (selectedSection == 1 || currentChat.type == "private") {
          item(key = "media_filters") {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf("all" to "همه", "image" to "تصویر", "video" to "ویدیو", "file" to "فایل")
                .forEach { (key, label) ->
                  InfoOptionChip(
                    label = label,
                    selected = mediaFilter == key,
                    onClick = { viewModel.setMediaFilter(key) },
                    modifier = Modifier.weight(1f),
                  )
                }
            }
          }
          if (mediaMessages.isEmpty()) {
            item(key = "empty_media") {
              Spacer(modifier = Modifier.height(12.dp))
              Text(
                text = "رسانه‌ای در این دسته‌بندی یافت نشد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
              )
            }
          } else {
            items(
              items = mediaMessages,
              key = { "media_${mediaFilter}_${it.id}" },
              contentType = { "media_card" },
            ) { m ->
              if (m.media != null) {
                Spacer(modifier = Modifier.height(12.dp))
                LinkMediaCard(
                  media = m.media,
                  modifier = Modifier.padding(horizontal = 16.dp),
                )
              }
            }
            if (infoState.isLoadingMoreMedia) {
              item(key = "loading_more_media", contentType = "loader") {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
              }
            }
          }
        }

        if (selectedSection == 2 && canSeeBansTab) {
          if (bannedUsers.isEmpty()) {
            item(key = "bans_empty", contentType = "section") {
              Spacer(modifier = Modifier.height(12.dp))
              CardinalGroupedSection {
                Text(
                  text = "کاربر مسدودشده‌ای وجود ندارد.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          } else {
            item(key = "bans_spacer", contentType = "spacer") {
              Spacer(modifier = Modifier.height(12.dp))
            }
            itemsIndexed(
              items = bannedUsers,
              key = { _, b -> "ban_${b.id}" },
              contentType = { _, _ -> "banned_row" },
            ) { idx, banned ->
              Column(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .background(MaterialTheme.colorScheme.surface)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(banned.fullName, style = MaterialTheme.typography.titleSmall)
                    Text(
                      text = banned.reason ?: "بدون دلیل",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  if (canRestrict) {
                    TextButton(
                      onClick = {
                        scope.launch {
                          val res = repo.unbanMember(chatId, banned.id)
                          if (res is ApiResult.Success) loadAll()
                          else if (res is ApiResult.Error) viewModel.setStatusMessage(res.message)
                        }
                      }
                    ) {
                      Text("رفع مسدودیت")
                    }
                  }
                }
                if (idx < bannedUsers.lastIndex) {
                  CardinalRowDivider(startIndent = 16.dp)
                }
              }
            }
          }
        }

        if (currentChat.type != "private" && !currentChat.isSavedChat() && !currentChat.isSupportBotChat() && currentChat.isMandatory) {
          item(key = "leave_btn_mandatory", contentType = "action") {
            Spacer(modifier = Modifier.height(12.dp))
            CardinalGroupedSection {
              Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Icon(
                  Icons.Default.ExitToApp,
                  contentDescription = null,
                  tint = extColors.textDim,
                  modifier = Modifier.size(22.dp),
                )
                Text(
                  text = "کانال/گروه رسمی و اجباری (خروج غیرمجاز)",
                  style = MaterialTheme.typography.bodyLarge,
                  color = extColors.textDim,
                  fontWeight = FontWeight.Medium,
                )
              }
              HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
            }
          }
        }
      }
    }
  }

  if (showLeaveConfirmDialog && currentChat != null) {
    val isChannel = currentChat.type == "channel"
    CardinalAlertDialog(
      onDismissRequest = { showLeaveConfirmDialog = false },
      title = { Text(if (isChannel) "خروج از کانال" else "خروج از گروه") },
      text = {
        Text(
          if (isChannel) "آیا مطمئن هستید که می‌خواهید از کانال «${currentChat.title}» خارج شوید؟"
          else "آیا مطمئن هستید که می‌خواهید از گروه «${currentChat.title}» خارج شوید؟"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showLeaveConfirmDialog = false
            scope.launch {
              when (val res = repo.leaveChat(chatId)) {
                is ApiResult.Success -> {
                  mainViewModel.refreshInitialData()
                  onLeftOrDeleted()
                }
                is ApiResult.Error -> viewModel.setStatusMessage(res.message)
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = BannedRed),
        ) {
          Text("خروج")
        }
      },
      dismissButton = {
        TextButton(onClick = { showLeaveConfirmDialog = false }) { Text("انصراف") }
      },
    )
  }

  if (showEditChatDialog && currentChat != null) {
    EditChatSettingsDialog(
      chat = currentChat,
      onDismiss = { showEditChatDialog = false },
      onSave = { req ->
        showEditChatDialog = false
        scope.launch {
          when (val res = repo.updateChat(chatId, req)) {
            is ApiResult.Success -> {
              viewModel.setStatusMessage("تنظیمات با موفقیت ذخیره شد.")
              loadAll()
            }
            is ApiResult.Error -> viewModel.setStatusMessage(res.message)
          }
        }
      },
    )
  }

  if (showAddMemberDialog) {
    var phoneOrId by remember { mutableStateOf("") }
    CardinalAlertDialog(
      onDismissRequest = { showAddMemberDialog = false },
      title = { Text("افزودن عضو") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          CardinalTextField(
            value = phoneOrId,
            onValueChange = { phoneOrId = it },
            label = { Text("شماره موبایل یا شناسه عددی کاربر") },
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
          if (contacts.isNotEmpty()) {
            Text(
              text = "انتخاب سریع از مخاطبین:",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Column(
              modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              contacts.forEach { contact ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .clickable {
                        showAddMemberDialog = false
                        scope.launch {
                          when (val res = repo.addMembers(chatId, AddMembersRequest(userId = contact.id))) {
                            is ApiResult.Success -> {
                              viewModel.setStatusMessage("کاربر ${contact.customName ?: contact.fullName} اضافه شد.")
                              loadAll()
                            }
                            is ApiResult.Error -> viewModel.setStatusMessage(res.message)
                          }
                        }
                      }
                      .padding(horizontal = 6.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  CardinalAvatar(
                    title = contact.customName ?: contact.fullName,
                    avatarUrl = contact.avatarUrl,
                    avatarColor = contact.avatarColor,
                    avatarIsHeavy = contact.avatarIsHeavy,
                    size = 34.dp,
                    compactListMode = true,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      contact.customName ?: contact.fullName,
                      style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                      contact.username?.takeIf { it.isNotBlank() }?.let { Formatters.formatHandle(it) }
                        ?: contact.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) }
                        ?: "",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val trimmed = phoneOrId.trim()
            if (trimmed.isNotEmpty()) {
              showAddMemberDialog = false
              scope.launch {
                val numericId = if (trimmed.length <= 8 && trimmed.all { it.isDigit() }) trimmed.toLongOrNull() else null
                val req =
                  if (numericId != null) {
                    AddMembersRequest(userId = numericId)
                  } else {
                    AddMembersRequest(phone = trimmed)
                  }
                when (val res = repo.addMembers(chatId, req)) {
                  is ApiResult.Success -> {
                    viewModel.setStatusMessage("عملیات افزودن عضو انجام شد.")
                    loadAll()
                  }
                  is ApiResult.Error -> viewModel.setStatusMessage(res.message)
                }
              }
            }
          }
        ) {
          Text("افزودن")
        }
      },
      dismissButton = { TextButton(onClick = { showAddMemberDialog = false }) { Text("لغو") } },
    )
  }

  if (showThemeSheet && currentChat != null) {
    ChatThemePickerSheet(
      currentTheme = currentChat.themeColor ?: "default",
      onSelectTheme = { key ->
        showThemeSheet = false
        scope.launch {
          when (val res = repo.setChatTheme(chatId, key)) {
            is ApiResult.Success -> {
              viewModel.setStatusMessage("تم رنگی گفت‌وگو ذخیره شد.")
              loadAll()
              mainViewModel.refreshChatsSilently()
            }
            is ApiResult.Error -> viewModel.setStatusMessage(res.message)
          }
        }
      },
      onDismiss = { showThemeSheet = false },
    )
  }

  if (showAutoDeleteDialog && currentChat != null) {
    AutoDeleteDialog(
      currentSeconds = currentChat.autoDeleteSeconds ?: 0,
      onSelectSeconds = { secs ->
        scope.launch {
          when (val res = repo.setChatAutoDelete(chatId, secs)) {
            is ApiResult.Success -> {
              viewModel.setStatusMessage("تایمر حذف خودکار به‌روزرسانی شد.")
              loadAll()
              mainViewModel.refreshChatsSilently()
            }
            is ApiResult.Error -> viewModel.setStatusMessage(res.message)
          }
        }
      },
      onDismiss = { showAutoDeleteDialog = false },
    )
  }

  val actionMember = memberActionTarget
  if (actionMember != null && currentChat != null) {
    val actionSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cleanUname = actionMember.username?.trim()?.removePrefix("@")?.ifBlank { null }
    ModalBottomSheet(
      onDismissRequest = { memberActionTarget = null },
      sheetState = actionSheetState,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(bottom = 16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CardinalAvatar(
            title = actionMember.fullName,
            avatarUrl = actionMember.avatarUrl,
            avatarColor = actionMember.avatarColor,
            avatarIsHeavy = actionMember.avatarIsHeavy,
            isOnline = actionMember.isOnline,
            isSupportBot = actionMember.isSupportBot,
            ringStyle = resolveAvatarRingStyle(
              isVerifiedBlue = actionMember.isVerifiedBlue,
              isPremiumYellow = actionMember.isPremiumYellow,
              isSupportBot = actionMember.isSupportBot,
            ),
            size = 44.dp,
            compactListMode = true,
          )
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = actionMember.fullName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              VerifiedBadgesRow(
                actionMember.isVerifiedBlue,
                actionMember.isPremiumYellow,
                badgeSize = 14.dp,
                isPremiumRed = Formatters.isRedBadgeActive(actionMember.isPremiumRed || actionMember.canAccessAnimeHome, actionMember.redBadgeExpiresAt),
              )
            }
            if (cleanUname != null) {
              Text(
                text = Formatters.formatHandle(cleanUname),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        HorizontalDivider(color = extColors.divider)

        ListItem(
          headlineContent = { Text("مشاهده پروفایل / ارسال پیام") },
          leadingContent = {
            Icon(Icons.Default.Person, contentDescription = null, tint = extColors.accentText)
          },
          modifier =
            Modifier.clickable {
              memberActionTarget = null
              mainViewModel.openUserProfilePreview(actionMember.id)
            },
        )

        if (actionMember.role != "owner") {
          if (canPromote) {
            ListItem(
              headlineContent = {
                Text(
                  if (actionMember.role == "admin") "ویرایش دسترسی‌های مدیر"
                  else "ارتقا به مدیر / ویرایش دسترسی‌ها"
                )
              },
              leadingContent = {
                Icon(
                  Icons.Default.AdminPanelSettings,
                  contentDescription = null,
                  tint = extColors.accentText,
                )
              },
              modifier =
                Modifier.clickable {
                  memberActionTarget = null
                  adminTargetMember = actionMember
                },
            )
            if (actionMember.role == "admin") {
              ListItem(
                headlineContent = { Text("عزل از مدیریت") },
                leadingContent = {
                  Icon(
                    Icons.Default.RemoveModerator,
                    contentDescription = null,
                    tint = Color(0xFFD97706),
                  )
                },
                modifier =
                  Modifier.clickable {
                    memberActionTarget = null
                    scope.launch {
                      val res =
                        repo.setAdmin(
                          chatId,
                          AdminPromoteRequest(
                            userId = actionMember.id,
                            role = "member",
                            permissions = null,
                            customTitle = null,
                          ),
                        )
                      if (res is ApiResult.Success) {
                        viewModel.setStatusMessage("کاربر از مدیریت عزل شد.")
                        loadAll()
                      } else if (res is ApiResult.Error) {
                        viewModel.setStatusMessage(res.message)
                      }
                    }
                  },
              )
            }
          }

          if (isOwner) {
            ListItem(
              headlineContent = {
                Text("انتقال مالکیت گروه", color = Color(0xFFD97706), fontWeight = FontWeight.Medium)
              },
              leadingContent = {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color(0xFFD97706))
              },
              modifier =
                Modifier.clickable {
                  memberActionTarget = null
                  transferOwnerCandidate = actionMember
                },
            )
          }

          if (canRestrict) {
            ListItem(
              headlineContent = {
                Text("حذف از گروه", color = MaterialTheme.colorScheme.error)
              },
              leadingContent = {
                Icon(
                  Icons.Default.PersonRemove,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              modifier =
                Modifier.clickable {
                  memberActionTarget = null
                  kickCandidate = actionMember
                },
            )
            ListItem(
              headlineContent = {
                Text("مسدودسازی در گروه", color = MaterialTheme.colorScheme.error)
              },
              leadingContent = {
                Icon(
                  Icons.Default.Block,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              modifier =
                Modifier.clickable {
                  memberActionTarget = null
                  banCandidate = actionMember
                },
            )
          }
        }
      }
    }
  }

  val targetAdmin = adminTargetMember
  if (targetAdmin != null && currentChat != null) {
    AdminPermissionsDialog(
      member = targetAdmin,
      myRole = currentChat.myRole,
      myPermissions = currentChat.myPermissions.orEmpty(),
      onDismiss = { adminTargetMember = null },
      onSave = { role, perms, customTitle ->
        adminTargetMember = null
        scope.launch {
          val res =
            repo.setAdmin(
              chatId,
              AdminPromoteRequest(
                userId = targetAdmin.id,
                role = role,
                permissions = if (role == "admin") perms else null,
                customTitle = if (role == "admin") customTitle.trim().ifBlank { null } else null,
              ),
            )
          if (res is ApiResult.Success) {
            viewModel.setStatusMessage("نقش کاربر به‌روزرسانی شد.")
            loadAll()
          } else if (res is ApiResult.Error) {
            viewModel.setStatusMessage(res.message)
          }
        }
      },
    )
  }

  val ownerCand = transferOwnerCandidate
  if (ownerCand != null) {
    CardinalAlertDialog(
      onDismissRequest = { transferOwnerCandidate = null },
      title = { Text("انتقال مالکیت") },
      text = { Text("آیا مطمئن هستید که مالکیت را به «${ownerCand.fullName}» منتقل می‌کنید؟") },
      confirmButton = {
        Button(
          onClick = {
            transferOwnerCandidate = null
            scope.launch {
              when (val res = repo.transferOwner(chatId, ownerCand.id)) {
                is ApiResult.Success -> {
                  viewModel.setStatusMessage("مالکیت با موفقیت منتقل شد.")
                  loadAll()
                }
                is ApiResult.Error -> viewModel.setStatusMessage(res.message)
              }
            }
          }
        ) {
          Text("تأیید انتقال")
        }
      },
      dismissButton = { TextButton(onClick = { transferOwnerCandidate = null }) { Text("لغو") } },
    )
  }

  val kickTarget = kickCandidate
  if (kickTarget != null) {
    CardinalAlertDialog(
      onDismissRequest = { kickCandidate = null },
      title = { Text("حذف عضو") },
      text = { Text("آیا «${kickTarget.fullName}» از این گفت‌وگو حذف شود؟") },
      confirmButton = {
        Button(
          onClick = {
            kickCandidate = null
            scope.launch {
              when (val res = repo.removeMember(chatId, kickTarget.id)) {
                is ApiResult.Success -> {
                  viewModel.setStatusMessage("کاربر حذف شد.")
                  loadAll()
                }
                is ApiResult.Error -> viewModel.setStatusMessage(res.message)
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("حذف")
        }
      },
      dismissButton = { TextButton(onClick = { kickCandidate = null }) { Text("انصراف") } },
    )
  }

  val banTarget = banCandidate
  if (banTarget != null) {
    var reason by remember { mutableStateOf("") }
    CardinalAlertDialog(
      onDismissRequest = { banCandidate = null },
      title = { Text("مسدود کردن ${banTarget.fullName}") },
      text = {
        CardinalTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("دلیل مسدودیت (اختیاری)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            banCandidate = null
            scope.launch {
              when (
                val res =
                  repo.banMember(
                    chatId,
                    banTarget.id,
                    reason.trim().ifBlank { "مسدودشده توسط مدیر" },
                  )
              ) {
                is ApiResult.Success -> {
                  viewModel.setStatusMessage("کاربر مسدود شد.")
                  loadAll()
                }
                is ApiResult.Error -> viewModel.setStatusMessage(res.message)
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("مسدود کن")
        }
      },
      dismissButton = { TextButton(onClick = { banCandidate = null }) { Text("لغو") } },
    )
  }

  val reportPair = reportTarget
  if (reportPair != null) {
    var reason by remember { mutableStateOf("spam") }
    var details by remember { mutableStateOf("") }
    CardinalAlertDialog(
      onDismissRequest = { reportTarget = null },
      title = { Text(if (reportPair.first == "user") "گزارش کاربر" else "گزارش گروه/کانال") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf("spam" to "هرزنامه", "abuse" to "توهین", "scam" to "کلاهبرداری", "other" to "سایر")
              .forEach { (k, lbl) ->
                FilterChip(selected = reason == k, onClick = { reason = k }, label = { Text(lbl) })
              }
          }
          CardinalTextField(
            value = details,
            onValueChange = { details = it },
            label = { Text("توضیحات بیشتر (اختیاری)") },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            reportTarget = null
            scope.launch {
              val res =
                repo.submitReport(
                  ReportRequest(
                    targetType = reportPair.first,
                    targetId = reportPair.second,
                    chatId = chatId,
                    reason = reason,
                    details = details.trim().ifBlank { null },
                  )
                )
              viewModel.setStatusMessage(
                if (res is ApiResult.Success) "گزارش شما با موفقیت ثبت شد."
                else (res as ApiResult.Error).message
              )
            }
          }
        ) {
          Text("ارسال گزارش")
        }
      },
      dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("لغو") } },
    )
  }
}

@Composable
private fun InfoOptionChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  val accent = extColors.accent
  val bgColor =
    if (selected) accent.copy(alpha = 0.22f)
    else Color.Transparent
  val borderColor = if (selected) accent else extColors.divider
  val borderWidth = if (selected) 1.2.dp else 0.8.dp
  val textColor =
    when {
      selected && extColors.isDark -> Color.White
      selected -> extColors.accentText
      extColors.isDark -> Color(0xFF8B93A1)
      else -> extColors.textSecondary
    }

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .height(38.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(bgColor)
        .border(BorderStroke(borderWidth, borderColor), RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      fontSize = 13.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun EditChatSettingsDialog(
  chat: ChatDto,
  onDismiss: () -> Unit,
  onSave: (UpdateChatRequest) -> Unit,
) {
  var title by remember { mutableStateOf(chat.title.orEmpty()) }
  var description by remember { mutableStateOf(chat.description.orEmpty()) }
  var avatarUrl by remember { mutableStateOf(chat.avatarUrl.orEmpty()) }
  var avatarSizeBytes by remember { mutableStateOf<Long?>(null) }
  var isAvatarUploading by remember { mutableStateOf(false) }
  var channelUsername by remember { mutableStateOf(chat.channelUsername.orEmpty()) }
  var isPublic by remember { mutableStateOf(chat.isPublic) }
  var historyVisible by remember { mutableStateOf(chat.historyVisible) }
  var allowGlassMessages by remember { mutableStateOf(chat.allowGlassMessages) }
  var membersCanSeeInviteLink by remember { mutableStateOf(chat.membersCanSeeInviteLink) }
  var signMessages by remember { mutableStateOf(chat.signMessages) }
  var protectContent by remember { mutableStateOf(chat.protectContent) }
  var slowMode by remember { mutableIntStateOf(chat.slowModeSeconds) }
  var reactionsMode by remember { mutableStateOf(chat.reactionsMode) }
  val selectedReactions = remember {
    mutableStateListOf<String>().apply {
      val existing = chat.allowedReactions
      if (!existing.isNullOrEmpty()) addAll(existing)
      else addAll(listOf("❤️", "👍", "🔥"))
    }
  }
  var canSend by remember { mutableStateOf(chat.memberPermissions?.canSendMessages ?: true) }
  var canAdd by remember { mutableStateOf(chat.memberPermissions?.canAddMembers ?: true) }
  var canViewMembers by remember { mutableStateOf(chat.memberPermissions?.canViewMembers ?: true) }
  var canViewAdmins by remember { mutableStateOf(chat.memberPermissions?.canViewAdmins ?: true) }

  CardinalAlertDialog(
    onDismissRequest = { if (!isAvatarUploading) onDismiss() },
    title = { Text("تنظیمات گروه / کانال") },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AvatarPickerRow(
          title = title.ifBlank { chat.title.orEmpty() },
          avatarUrl = avatarUrl,
          avatarColor = chat.avatarColor,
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
          label = { Text("عنوان") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        CardinalTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("توضیحات") },
          singleLine = false,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        if (chat.type == "channel" || isPublic) {
          CardinalTextField(
            value = channelUsername,
            onValueChange = { channelUsername = it },
            label = { Text("آیدی (${Formatters.ltrIsolate("@username")})") },
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        SwitchRow("عمومی", isPublic) { isPublic = it }
        SwitchRow("نمایش تاریخچه برای اعضای جدید", historyVisible) { historyVisible = it }
        SwitchRow("نمایش لینک دعوت برای اعضا", membersCanSeeInviteLink) {
          membersCanSeeInviteLink = it
        }
        SwitchRow("مجوز پیام‌های دکمه‌شیشه‌ای (Markdown)", allowGlassMessages) {
          allowGlassMessages = it
        }
        SwitchRow("محافظت از محتوا (ممنوعیت کپی/فوروارد)", protectContent) { protectContent = it }
        if (chat.type == "channel") {
          SwitchRow("امضای نام نویسنده پای پست‌ها", signMessages) { signMessages = it }
        }
        if (chat.type == "group") {
          Text("دسترسی‌های اعضای عادی گروه", style = MaterialTheme.typography.titleSmall)
          SwitchRow("مشاهده لیست اعضا", canViewMembers) { canViewMembers = it }
          SwitchRow("مشاهده لیست مدیران", canViewAdmins) { canViewAdmins = it }
          SwitchRow("ارسال پیام", canSend) { canSend = it }
          SwitchRow("افزودن عضو جدید", canAdd) { canAdd = it }

          Text("حالت آهسته (Slow Mode):", style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CardinalConstants.SLOW_MODE_OPTIONS.forEach { sec ->
              FilterChip(
                selected = slowMode == sec,
                onClick = { slowMode = sec },
                label = { Text(Formatters.formatSlowMode(sec)) },
              )
            }
          }
        }
        Text("حالت واکنش‌ها:", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("all" to "همه", "some" to "محدود", "none" to "غیرفعال").forEach { (k, lbl) ->
            FilterChip(
              selected = reactionsMode == k,
              onClick = { reactionsMode = k },
              label = { Text(lbl) },
            )
          }
        }
        if (reactionsMode == "some") {
          Text("انتخاب ایموجی‌های مجاز:", style = MaterialTheme.typography.labelSmall)
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CardinalConstants.AVAILABLE_REACTIONS.forEach { emoji ->
              val picked = emoji in selectedReactions
              FilterChip(
                selected = picked,
                onClick = {
                  if (picked && selectedReactions.size > 1) selectedReactions.remove(emoji)
                  else if (!picked) selectedReactions.add(emoji)
                },
                label = { Text(emoji) },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        enabled = !isAvatarUploading,
        onClick = {
          onSave(
            UpdateChatRequest(
              title = title.trim().ifBlank { null },
              description = description.trim(),
              avatarUrl = avatarUrl.trim(),
              avatarSizeBytes = avatarSizeBytes,
              isPublic = isPublic,
              channelUsername = channelUsername.trim().removePrefix("@"),
              historyVisible = historyVisible,
              allowGlassMessages = allowGlassMessages,
              slowModeSeconds = slowMode,
              memberPermissions =
                if (chat.type == "group")
                  MemberPermissionsDto(canViewMembers, canViewAdmins, canSend, canAdd)
                else null,
              reactionsMode = reactionsMode,
              allowedReactions =
                if (reactionsMode == "some") selectedReactions.toList() else null,
              signMessages = signMessages,
              protectContent = protectContent,
              membersCanSeeInviteLink = membersCanSeeInviteLink,
            )
          )
        }
      ) {
        Text("ذخیره")
      }
    },
    dismissButton = { TextButton(enabled = !isAvatarUploading, onClick = onDismiss) { Text("لغو") } },
  )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun AdminPermissionsDialog(
  member: UserDto,
  myRole: String?,
  myPermissions: Map<String, Boolean>,
  onDismiss: () -> Unit,
  onSave: (String, Map<String, Boolean>, String) -> Unit,
) {
  var isAdmin by remember { mutableStateOf(member.role == "admin") }
  var customTitle by remember { mutableStateOf(member.customTitle.orEmpty()) }
  val perms = remember {
    mutableStateMapOf<String, Boolean>().apply {
      CardinalConstants.ADMIN_PERMISSION_KEYS.forEach { key ->
        put(key, member.permissions?.get(key) ?: (key == "can_view_members"))
      }
    }
  }

  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("مدیریت نقش: ${member.fullName}") },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SwitchRow("ارتقا به مدیر (ادمین)", isAdmin) { isAdmin = it }
        if (isAdmin) {
          CardinalTextField(
            value = customTitle,
            onValueChange = { if (it.length <= 24) customTitle = it },
            label = { Text("عنوان اختصاصی ادمین (اختیاری)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_custom_title_input"),
          )
          HorizontalDivider()
          CardinalConstants.ADMIN_PERMISSION_KEYS.forEach { key ->
            val canDelegate = myRole == "owner" || (myPermissions[key] == true)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = Formatters.adminPermissionLabel(key),
                  style = MaterialTheme.typography.bodySmall,
                  color =
                    if (canDelegate) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
                if (key == "can_manage_voice_chats") {
                  Text(
                    text = "ایجاد، مدیریت، بستن کامل و اخراج اعضا از تماس گروه/کانال",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                  )
                }
              }
              Switch(
                checked = perms[key] == true,
                onCheckedChange = { if (canDelegate) perms[key] = it },
                enabled = canDelegate,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(if (isAdmin) "admin" else "member", perms.toMap(), customTitle) }
      ) {
        Text("ذخیره")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } },
  )
}
