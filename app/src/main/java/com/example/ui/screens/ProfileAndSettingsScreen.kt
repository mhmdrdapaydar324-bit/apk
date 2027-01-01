package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.CardinalApplication
import com.example.data.local.ThemeMode
import com.example.data.media.AvatarUploadHelper
import com.example.data.media.AvatarUploadState
import com.example.data.media.StorageSummary
import com.example.data.model.*
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MainViewModel
import com.example.util.CardinalNotificationHelper
import com.example.util.Formatters
import com.example.util.hasVipOrOfficialBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class SettingsSubPage(val title: String) {
  MAIN("پروفایل و تنظیمات"),
  NOTIFICATIONS("اعلان‌ها و همگام‌سازی"),
  APPEARANCE("ظاهر و گفت‌وگو"),
  PRIVACY_SECURITY("حریم خصوصی و امنیت"),
  STORAGE_DATA("داده، حافظه و دانلودها"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileAndSettingsScreen(
  repo: CardinalRepository,
  mainViewModel: MainViewModel,
  onBack: () -> Unit,
  onOpenStarred: () -> Unit = {},
  onOpenAnimeHome: () -> Unit = {},
) {
  val meState by mainViewModel.currentUserFlow.collectAsStateWithLifecycle()
  val me = meState
  val meLiveBadgeState by mainViewModel.meBadgesFlow.collectAsStateWithLifecycle()
  val ownedQuota by mainViewModel.ownedQuotaFlow.collectAsStateWithLifecycle()
  val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
  val ultraLiteMode by mainViewModel.ultraLiteMode.collectAsStateWithLifecycle()
  val wallpaperKey by mainViewModel.wallpaper.collectAsStateWithLifecycle()
  val messageFontSize by mainViewModel.messageFontSize.collectAsStateWithLifecycle()
  val backgroundSyncEnabled by mainViewModel.backgroundSyncEnabled.collectAsStateWithLifecycle()
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var currentPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
  var sessions by remember { mutableStateOf<List<SessionDto>>(emptyList()) }
  var isLoadingSessions by remember { mutableStateOf(false) }
  var sessionsError by remember { mutableStateOf<String?>(null) }
  var sessionsLoadedOnce by remember { mutableStateOf(false) }
  var blockedUsers by remember { mutableStateOf<List<UserDto>>(emptyList()) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var hasNotificationPermission by remember {
    mutableStateOf(CardinalNotificationHelper.hasNotificationPermission(context))
  }

  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotificationPermission = granted
      statusMessage =
        if (granted) "اعلان پیام‌های جدید با موفقیت فعال شد."
        else "مجوز اعلان داده نشد؛ از تنظیمات گوشی می‌توانید آن را فعال کنید."
    }

  val downloadPrefs by mainViewModel.downloadPreferencesFlow.collectAsStateWithLifecycle()
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadRecords by app.downloadManager.recordsFlow.collectAsStateWithLifecycle()
  val downloadStorageSignature =
    remember(downloadRecords) {
      downloadRecords.size to downloadRecords.sumOf { it.sizeBytes }
    }
  var storageSummary by remember { mutableStateOf(StorageSummary()) }

  LaunchedEffect(downloadStorageSignature, currentPage) {
    if (currentPage == SettingsSubPage.MAIN || currentPage == SettingsSubPage.STORAGE_DATA) {
      storageSummary = app.downloadManager.computeStorageSummary(context)
    }
  }

  var showEditProfileDialog by remember { mutableStateOf(false) }
  var showChangePasswordDialog by remember { mutableStateOf(false) }
  var showChangePhoneDialog by remember { mutableStateOf(false) }
  var showDeleteAccountDialog by remember { mutableStateOf(false) }
  var showEmojiStatusSheet by remember { mutableStateOf(false) }
  var showDownloadsManagerSheet by remember { mutableStateOf(false) }
  var showDownloadedFilesBrowserSheet by remember { mutableStateOf(false) }

  fun refreshSecurityData() {
    scope.launch {
      isLoadingSessions = true
      sessionsError = null
      when (val sRes = repo.getSessions()) {
        is ApiResult.Success -> {
          sessions = sRes.data.sessions.distinctBy { it.id }
          sessionsError = null
        }
        is ApiResult.Error -> {
          sessionsError = sRes.message.ifBlank { "خطا در بارگذاری نشست‌ها" }
        }
      }
      isLoadingSessions = false
      sessionsLoadedOnce = true
      val bRes = repo.getBlockedUsers()
      if (bRes is ApiResult.Success) blockedUsers = bRes.data.blockedUsers.distinctBy { it.id }
    }
  }

  fun refreshExtra() {
    scope.launch {
      mainViewModel.refreshInitialData()
      hasNotificationPermission = CardinalNotificationHelper.hasNotificationPermission(context)
      refreshSecurityData()
    }
  }

  LaunchedEffect(Unit) {
    mainViewModel.refreshInitialData()
    hasNotificationPermission = CardinalNotificationHelper.hasNotificationPermission(context)
  }

  LaunchedEffect(currentPage) {
    if (currentPage == SettingsSubPage.PRIVACY_SECURITY && !sessionsLoadedOnce) {
      refreshSecurityData()
    } else if (currentPage == SettingsSubPage.NOTIFICATIONS) {
      hasNotificationPermission = CardinalNotificationHelper.hasNotificationPermission(context)
    }
  }

  BackHandler(enabled = currentPage != SettingsSubPage.MAIN) {
    currentPage = SettingsSubPage.MAIN
  }

  Scaffold(
    containerColor = extColors.groupedBackground,
    topBar = {
      Column(modifier = Modifier.background(extColors.topBarBackground).statusBarsPadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = {
              if (currentPage == SettingsSubPage.MAIN) onBack()
              else currentPage = SettingsSubPage.MAIN
            },
            modifier = Modifier.testTag("settings_back_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "بازگشت",
              tint = extColors.textPrimary,
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = currentPage.title,
            style = MaterialTheme.typography.titleLarge,
            color = extColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (currentPage == SettingsSubPage.MAIN && me != null) {
            IconButton(
              onClick = { showEditProfileDialog = true },
              modifier = Modifier.testTag("settings_header_edit_btn"),
            ) {
              Icon(
                Icons.Default.Edit,
                contentDescription = "ویرایش پروفایل",
                tint = extColors.textSecondary,
              )
            }
          }
        }
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (!statusMessage.isNullOrBlank()) {
        Surface(
          color = extColors.accentSoft,
          modifier =
            Modifier.fillMaxWidth().let {
              if (CardinalApplication.effectiveUltraLowEnd) it else it.animateContentSize()
            },
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              statusMessage.orEmpty(),
              color = extColors.textPrimary,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { statusMessage = null }) {
              Icon(Icons.Default.Close, contentDescription = "بستن", tint = extColors.textSecondary)
            }
          }
        }
      }

      AnimatedContent(
        targetState = currentPage,
        transitionSpec = {
          if (CardinalApplication.effectiveUltraLowEnd) {
            androidx.compose.animation.EnterTransition.None togetherWith
              androidx.compose.animation.ExitTransition.None
          } else {
            fadeIn(tween(140)) togetherWith fadeOut(tween(110))
          }
        },
        label = "settingsSubPageTransition",
        modifier = Modifier.fillMaxSize(),
      ) { page ->
        when (page) {
          SettingsSubPage.MAIN -> {
            val themeLabel =
              when (themeMode) {
                ThemeMode.SYSTEM -> "سیستم"
                ThemeMode.LIGHT -> "روشن"
                ThemeMode.DARK -> "تاریک"
              }
            val wallpaperLabel =
              remember(wallpaperKey) {
                CardinalWallpapers.all.firstOrNull { it.key == wallpaperKey }?.labelFa ?: "پیش‌فرض"
              }
            val notifSubtitle =
              buildString {
                append(if (hasNotificationPermission) "اعلان فعال" else "اعلان غیرفعال")
                append(" • ")
                append(if (backgroundSyncEnabled) "همگام‌سازی دائم روشن" else "همگام‌سازی خاموش")
              }
            val privacySubtitle =
              if (sessionsLoadedOnce) {
                "${Formatters.formatInt(sessions.size)} نشست فعال • ${Formatters.formatInt(blockedUsers.size)} مسدود"
              } else {
                "مدیریت حریم خصوصی، تماس، رمز عبور و نشست‌ها"
              }
            val totalCacheBytes =
              storageSummary.imageCacheBytes + storageSummary.videoStreamCacheBytes
            val storageSubtitle =
              "${Formatters.formatFileSize(storageSummary.totalDownloadsBytes)} دانلود • ${Formatters.formatFileSize(totalCacheBytes)} کش"

            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(bottom = 28.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              if (me != null) {
                item(key = "profile_header", contentType = "header") {
                  Column(
                    modifier =
                      Modifier.fillMaxWidth()
                        .background(extColors.topBarBackground)
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    val meLiveBadge = meLiveBadgeState
                    val meYellowExpiry = meLiveBadge?.yellowBadgeExpiresAt ?: me.yellowBadgeExpiresAt
                    val meIsVerifiedBlue = me.isVerifiedBlue || (meLiveBadge?.isVerifiedBlue == true)
                    val meIsPremiumYellowRaw =
                      me.isPremiumYellow || (meLiveBadge?.isPremiumYellow == true)
                    val meIsPremiumYellow =
                      remember(meIsPremiumYellowRaw, meYellowExpiry) {
                        Formatters.isYellowBadgeActive(meIsPremiumYellowRaw, meYellowExpiry)
                      }
                    val meRedExpiry = meLiveBadge?.redBadgeExpiresAt ?: me.redBadgeExpiresAt
                    val meIsPremiumRedRaw =
                      me.isPremiumRed ||
                        me.canAccessAnimeHome ||
                        (meLiveBadge?.isPremiumRed == true) ||
                        (meLiveBadge?.canAccessAnimeHome == true)
                    val meIsPremiumRed =
                      remember(meIsPremiumRedRaw, meRedExpiry) {
                        Formatters.isRedBadgeActive(meIsPremiumRedRaw, meRedExpiry)
                      }
                    val meHasVip =
                      meIsVerifiedBlue || meIsPremiumYellow || meIsPremiumRed || me.hasVipOrOfficialBadge()
                    val meStatusEmoji =
                      if (meHasVip) (meLiveBadge?.statusEmoji ?: me.statusEmoji)?.takeIf { it.isNotBlank() }
                      else null
                    var zoomedOwnAvatarUrl by remember { mutableStateOf<String?>(null) }
                    var isUploadingOwnAvatar by remember { mutableStateOf(false) }
                    val ownAvatarPicker =
                      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                        if (uri == null) return@rememberLauncherForActivityResult
                        isUploadingOwnAvatar = true
                        scope.launch {
                          when (val uploadRes = AvatarUploadHelper.uploadAvatar(context, uri)) {
                            is AvatarUploadState.Success -> {
                              when (
                                val apiRes =
                                  repo.updateMe(
                                    UpdateProfileRequest(
                                      avatarUrl = uploadRes.result.url,
                                      avatarSizeBytes = uploadRes.result.sizeBytes,
                                    )
                                  )
                              ) {
                                is ApiResult.Success -> {
                                  statusMessage = "تصویر پروفایل به‌روزرسانی شد."
                                  refreshExtra()
                                }
                                is ApiResult.Error -> statusMessage = apiRes.message
                              }
                            }
                            is AvatarUploadState.Error -> statusMessage = uploadRes.message
                          }
                          isUploadingOwnAvatar = false
                        }
                      }
                    val ownAvatarUrl = me.avatarUrl?.takeIf { it.isNotBlank() }
                    Box(contentAlignment = Alignment.Center) {
                      CardinalAvatar(
                        title = me.fullName,
                        avatarUrl = ownAvatarUrl,
                        avatarColor = me.avatarColor,
                        avatarIsHeavy = me.avatarIsHeavy,
                        isOnline = true,
                        onlineBorderColor = extColors.topBarBackground,
                        ringStyle =
                          resolveAvatarRingStyle(
                            isVerifiedBlue = meIsVerifiedBlue,
                            isPremiumYellow = meIsPremiumYellow,
                          ),
                        size = 82.dp,
                        onClick = ownAvatarUrl?.let { url -> { zoomedOwnAvatarUrl = url } },
                      )
                      if (isUploadingOwnAvatar) {
                        Surface(
                          color = Color.Black.copy(alpha = 0.45f),
                          shape = CircleShape,
                          modifier = Modifier.size(82.dp),
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                              strokeWidth = 2.5.dp,
                              color = Color.White,
                              modifier = Modifier.size(26.dp),
                            )
                          }
                        }
                      }
                      Surface(
                        color = extColors.accent,
                        shape = CircleShape,
                        shadowElevation = 2.dp,
                        border = BorderStroke(2.dp, extColors.topBarBackground),
                        modifier =
                          Modifier.align(Alignment.BottomEnd)
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clickable(enabled = !isUploadingOwnAvatar) {
                              ownAvatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                              )
                            }
                            .testTag("profile_avatar_camera_badge"),
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          Icon(
                            Icons.Default.PhotoCamera,
                            contentDescription = "تغییر تصویر پروفایل",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                      }
                    }
                    if (zoomedOwnAvatarUrl != null) {
                      AvatarLightboxDialog(
                        imageUrl = zoomedOwnAvatarUrl.orEmpty(),
                        title = me.fullName,
                        onDismiss = { zoomedOwnAvatarUrl = null },
                      )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    ) {
                      Text(
                        text = me.fullName,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 19.sp),
                        fontWeight = FontWeight.Bold,
                        color = extColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                      )
                      VerifiedBadgesRow(
                        isVerifiedBlue = meIsVerifiedBlue,
                        isPremiumYellow = meIsPremiumYellow,
                        badgeSize = 18.dp,
                        isPremiumRed = meIsPremiumRed,
                      )
                      if (meStatusEmoji != null) {
                        Text(
                          text = meStatusEmoji,
                          fontSize = 18.sp,
                          modifier = Modifier.clickable { showEmojiStatusSheet = true },
                        )
                      }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                      text =
                        listOfNotNull(
                            me.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) },
                            me.username?.takeIf { it.isNotBlank() }?.let { Formatters.formatHandle(it) },
                          )
                          .joinToString(" • "),
                      style = MaterialTheme.typography.bodyMedium,
                      color = extColors.textSecondary,
                    )
                    if (meIsPremiumYellow) {
                      val days =
                        remember(meYellowExpiry) { Formatters.formatRemainingDays(meYellowExpiry) }
                      if (days != null && days > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                          color = PremiumYellow.copy(alpha = 0.16f),
                          border = BorderStroke(0.75.dp, PremiumYellow.copy(alpha = 0.35f)),
                          shape = RoundedCornerShape(999.dp),
                        ) {
                          Text(
                            text = "اشتراک ویژه: ${Formatters.formatInt(days)} روز باقی‌مانده",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (extColors.isDark) PremiumGoldStart else Color(0xFFB45309),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                          )
                        }
                      }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val redDays =
                      remember(meRedExpiry, me.redBadgeRemainingSeconds, meLiveBadge?.redBadgeRemainingSeconds) {
                        Formatters.formatRemainingDays(meRedExpiry)
                          ?: ((meLiveBadge?.redBadgeRemainingSeconds ?: me.redBadgeRemainingSeconds)
                            .takeIf { it > 0L }
                            ?.let { ((it + 86399L) / 86400L).toInt() })
                      }
                    Surface(
                      modifier = Modifier.fillMaxWidth().testTag("profile_red_badge_card"),
                      shape = RoundedCornerShape(16.dp),
                      color =
                        if (meIsPremiumRed) PremiumRedMid.copy(alpha = if (extColors.isDark) 0.18f else 0.10f)
                        else extColors.groupedBackground.copy(alpha = if (extColors.isDark) 0.55f else 0.85f),
                      border =
                        BorderStroke(
                          1.dp,
                          if (meIsPremiumRed) PremiumRedStart.copy(alpha = 0.45f)
                          else extColors.cardBorder.copy(alpha = 0.6f),
                        ),
                    ) {
                      Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                          PremiumRedBadge(size = 28.dp)
                          Column(modifier = Modifier.weight(1f)) {
                            Text(
                              text = "اشتراک تیک قرمز کاردینال",
                              style = MaterialTheme.typography.titleSmall,
                              fontWeight = FontWeight.Bold,
                              color = extColors.textPrimary,
                            )
                            Text(
                              text =
                                when {
                                  meIsPremiumRed && redDays != null && redDays > 0 ->
                                    "فعال • ${Formatters.formatInt(redDays)} روز باقی‌مانده"
                                  meIsPremiumRed -> "فعال • دسترسی نامحدود به بخش خانه"
                                  else -> "برای دسترسی به بخش خانه (هوش مصنوعی و انیمه) فعال نیست"
                                },
                              style = MaterialTheme.typography.labelSmall,
                              color =
                                if (meIsPremiumRed) {
                                  if (extColors.isDark) PremiumRedStart else PremiumRedEnd
                                } else extColors.textSecondary,
                            )
                          }
                        }
                        Button(
                          onClick = onOpenAnimeHome,
                          shape = RoundedCornerShape(12.dp),
                          colors =
                            ButtonDefaults.buttonColors(
                              containerColor = PremiumRedMid,
                              contentColor = Color.White,
                            ),
                          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_open_anime_home_button"),
                        ) {
                          Text(
                            text = "ورود به بخش خانه",
                            fontWeight = FontWeight.Bold,
                          )
                        }
                      }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      HeroQuickActionButton(
                        icon = Icons.Default.Edit,
                        label = "ویرایش",
                        onClick = { showEditProfileDialog = true },
                        modifier = Modifier.weight(1f),
                      )
                      HeroQuickActionButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "وضعیت",
                        onClick = { showEmojiStatusSheet = true },
                        modifier = Modifier.weight(1f),
                      )
                      HeroQuickActionButton(
                        icon = Icons.Default.Star,
                        label = "نشان‌شده",
                        onClick = onOpenStarred,
                        modifier = Modifier.weight(1f),
                      )
                      HeroQuickActionButton(
                        icon =
                          when (themeMode) {
                            ThemeMode.DARK -> Icons.Default.DarkMode
                            ThemeMode.LIGHT -> Icons.Default.LightMode
                            ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                          },
                        label = "تم",
                        onClick = {
                          val next =
                            when (themeMode) {
                              ThemeMode.SYSTEM -> ThemeMode.LIGHT
                              ThemeMode.LIGHT -> ThemeMode.DARK
                              ThemeMode.DARK -> ThemeMode.SYSTEM
                            }
                          mainViewModel.setThemeMode(next)
                        },
                        modifier = Modifier.weight(1f),
                      )
                    }
                  }
                  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                }

                item(key = "account_card", contentType = "section") {
                  CardinalGroupedSection {
                    Text(
                      text = "حساب کاربری",
                      style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                      fontWeight = FontWeight.SemiBold,
                      color = extColors.accentText,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    Column(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                      Text(
                        text = me.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) }.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = extColors.textPrimary,
                      )
                      Text(
                        text = "شماره موبایل",
                        style = MaterialTheme.typography.labelSmall,
                        color = extColors.textSecondary,
                      )
                    }
                    CardinalRowDivider(startIndent = 16.dp)
                    if (!me.username.isNullOrBlank()) {
                      Column(
                        modifier =
                          Modifier.fillMaxWidth()
                            .clickable { showEditProfileDialog = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                      ) {
                        Text(
                          text = Formatters.formatHandle(me.username),
                          style = MaterialTheme.typography.bodyLarge,
                          color = extColors.textPrimary,
                        )
                        Text(
                          text = "نام کاربری",
                          style = MaterialTheme.typography.labelSmall,
                          color = extColors.textSecondary,
                        )
                      }
                      CardinalRowDivider(startIndent = 16.dp)
                    }
                    Column(
                      modifier =
                        Modifier.fillMaxWidth()
                          .clickable { showEditProfileDialog = true }
                          .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                      Text(
                        text = me.bio?.takeIf { it.isNotBlank() } ?: "بیوگرافی ثبت نشده است",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (!me.bio.isNullOrBlank()) extColors.textPrimary else extColors.textDim,
                      )
                      Text(
                        text = "درباره من",
                        style = MaterialTheme.typography.labelSmall,
                        color = extColors.textSecondary,
                      )
                    }
                    CardinalRowDivider(startIndent = 16.dp)
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = "سهمیه مالکیت گروه و کانال",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extColors.textSecondary,
                      )
                      Text(
                        text = "${Formatters.formatInt(ownedQuota.ownedCount)} از ${Formatters.formatInt(ownedQuota.maxOwnedCount)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extColors.accentText,
                        fontWeight = FontWeight.SemiBold,
                      )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                  }
                }

                item(key = "settings_hub_nav", contentType = "section") {
                  CardinalGroupedSection {
                    Text(
                      text = "تنظیمات",
                      style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                      fontWeight = FontWeight.SemiBold,
                      color = extColors.accentText,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    SettingsHubRow(
                      icon = Icons.Default.Notifications,
                      badgeColor = Color(0xFFEF4444),
                      title = "اعلان‌ها و همگام‌سازی",
                      subtitle = notifSubtitle,
                      onClick = { currentPage = SettingsSubPage.NOTIFICATIONS },
                      testTag = "settings_nav_notifications",
                    )
                    CardinalRowDivider(startIndent = 64.dp)
                    SettingsHubRow(
                      icon = Icons.Default.Palette,
                      badgeColor = Color(0xFF8B5CF6),
                      title = "ظاهر و گفت‌وگو",
                      subtitle = "$themeLabel • فونت ${Formatters.formatInt(messageFontSize.toInt())} • $wallpaperLabel",
                      onClick = { currentPage = SettingsSubPage.APPEARANCE },
                      testTag = "settings_nav_appearance",
                    )
                    CardinalRowDivider(startIndent = 64.dp)
                    SettingsHubRow(
                      icon = Icons.Default.Lock,
                      badgeColor = CardinalSky,
                      title = "حریم خصوصی و امنیت",
                      subtitle = privacySubtitle,
                      onClick = { currentPage = SettingsSubPage.PRIVACY_SECURITY },
                      testTag = "settings_nav_privacy",
                    )
                    CardinalRowDivider(startIndent = 64.dp)
                    SettingsHubRow(
                      icon = Icons.Default.Storage,
                      badgeColor = Color(0xFF14B8A6),
                      title = "داده، حافظه و دانلودها",
                      subtitle = storageSubtitle,
                      onClick = { currentPage = SettingsSubPage.STORAGE_DATA },
                      testTag = "settings_nav_storage",
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                  }
                }

                item(key = "version_and_danger", contentType = "action") {
                  CardinalGroupedSection {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = "نسخه کاردینال",
                        style = MaterialTheme.typography.bodyMedium,
                        color = extColors.textSecondary,
                      )
                      Text(
                        text = BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extColors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                      )
                    }
                    CardinalRowDivider(startIndent = 16.dp)
                    Row(
                      modifier =
                        Modifier.fillMaxWidth()
                          .heightIn(min = 52.dp)
                          .clickable { showDeleteAccountDialog = true }
                          .padding(horizontal = 16.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                      Icon(
                        Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = BannedRed,
                        modifier = Modifier.size(22.dp),
                      )
                      Text(
                        text = "حذف دائمی حساب کاربری",
                        style = MaterialTheme.typography.bodyLarge,
                        color = BannedRed,
                        fontWeight = FontWeight.Medium,
                      )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                  }
                }
              }
            }
          }

          SettingsSubPage.NOTIFICATIONS -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item(key = "notif_card") {
                CardinalGroupedSection {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      SettingsIconBadge(
                        icon =
                          if (hasNotificationPermission) Icons.Default.NotificationsActive
                          else Icons.Default.NotificationsOff,
                        tint = if (hasNotificationPermission) OnlineEmerald else PremiumYellow,
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text("اعلان پیام‌های جدید", style = MaterialTheme.typography.titleMedium)
                        Text(
                          text =
                            if (hasNotificationPermission)
                              "برای گفت‌وگوهای باصدا، داخل و خارج از برنامه اعلان ارسال می‌شود"
                            else "برای دریافت اعلان مجوز را فعال کنید",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      Surface(
                        color =
                          if (hasNotificationPermission) OnlineEmerald.copy(alpha = 0.16f)
                          else extColors.textDim.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                      ) {
                        Text(
                          text = if (hasNotificationPermission) "فعال" else "غیرفعال",
                          fontSize = 11.5.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = if (hasNotificationPermission) OnlineEmerald else extColors.textSecondary,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                      }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      if (!hasNotificationPermission) {
                        Button(
                          onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                              notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                              runCatching {
                                context.startActivity(
                                  Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                  }
                                )
                              }
                            }
                          },
                          shape = RoundedCornerShape(12.dp),
                          modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                          Text("فعال‌سازی اعلان‌ها")
                        }
                      }
                      OutlinedButton(
                        onClick = {
                          runCatching {
                            context.startActivity(
                              Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                              }
                            )
                          }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                      ) {
                        Text("تنظیمات سیستم")
                      }
                    }

                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))

                    Row(
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      SettingsIconBadge(Icons.Default.Sync, CardinalSky, size = 34.dp)
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "همگام‌سازی دائم در پس‌زمینه",
                          style = MaterialTheme.typography.titleSmall,
                          color = extColors.textPrimary,
                        )
                        Text(
                          text =
                            if (backgroundSyncEnabled) "فعال — اعلان فوری با سرویس پس‌زمینه"
                            else "غیرفعال — بدون اعلان ثابت در نوار وضعیت",
                          style = MaterialTheme.typography.bodySmall,
                          color = extColors.textSecondary,
                        )
                      }
                      Switch(
                        checked = backgroundSyncEnabled,
                        onCheckedChange = { enabled ->
                          mainViewModel.setBackgroundSyncEnabled(enabled)
                          statusMessage =
                            if (enabled) "همگام‌سازی دائم در پس‌زمینه فعال شد."
                            else "همگام‌سازی پس‌زمینه خاموش شد؛ نوار ثابت دیگر نمایش داده نمی‌شود."
                        },
                        modifier = Modifier.testTag("settings_background_sync_switch"),
                      )
                    }
                  }
                  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                }
              }
            }
          }

          SettingsSubPage.APPEARANCE -> {
            val activeWallpaper =
              remember(wallpaperKey) {
                CardinalWallpapers.all.firstOrNull { it.key == wallpaperKey }
                  ?: CardinalWallpapers.all.first()
              }
            val previewColors =
              if (extColors.isDark) activeWallpaper.darkColors else activeWallpaper.lightColors

            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item(key = "live_preview_card") {
                CardinalGroupedSection {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "پیش‌نمایش زنده گفت‌وگو",
                      style = MaterialTheme.typography.labelLarge,
                      color = extColors.accentText,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Box(
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(16.dp))
                          .background(Brush.verticalGradient(previewColors))
                          .border(0.75.dp, extColors.divider, RoundedCornerShape(16.dp))
                          .padding(horizontal = 12.dp, vertical = 14.dp)
                    ) {
                      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                          color = if (extColors.isDark) Color(0xFF212B3B) else Color.White,
                          shape = RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp),
                          shadowElevation = 1.dp,
                          modifier = Modifier.align(Alignment.End).widthIn(max = 260.dp),
                        ) {
                          Text(
                            text = "سلام! ظاهر جدید چت چطوره؟",
                            fontSize = messageFontSize.sp,
                            color = extColors.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                          )
                        }
                        Surface(
                          color = extColors.accent,
                          shape = RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp),
                          shadowElevation = 1.dp,
                          modifier = Modifier.align(Alignment.Start).widthIn(max = 260.dp),
                        ) {
                          Text(
                            text = "عالی و خیلی خوانا شده ✨",
                            fontSize = messageFontSize.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                          )
                        }
                      }
                    }
                  }
                  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                }
              }

              item(key = "theme_font_wallpaper") {
                CardinalGroupedSection {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      SettingsIconBadge(Icons.Default.Palette, Color(0xFF8B5CF6))
                      Text("پوسته اپلیکیشن", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      listOf(
                          ThemeMode.SYSTEM to "سیستم",
                          ThemeMode.LIGHT to "روشن",
                          ThemeMode.DARK to "تاریک",
                        )
                        .forEach { (mode, label) ->
                          SegmentedOptionChip(
                            label = label,
                            selected = themeMode == mode,
                            onClick = { mainViewModel.setThemeMode(mode) },
                            modifier = Modifier.weight(1f),
                          )
                        }
                    }

                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = "اندازه فونت پیام‌ها",
                          fontSize = 14.sp,
                          fontWeight = FontWeight.Medium,
                          color = extColors.textPrimary,
                        )
                        Text(
                          text = "${Formatters.formatInt(messageFontSize.toInt())} پیکسل",
                          fontSize = 13.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = extColors.accentText,
                        )
                      }
                      Slider(
                        value = messageFontSize,
                        onValueChange = { mainViewModel.setMessageFontSize(it) },
                        valueRange = 12f..20f,
                        steps = 7,
                        colors =
                          SliderDefaults.colors(
                            thumbColor = extColors.accent,
                            activeTrackColor = extColors.accent,
                            inactiveTrackColor = extColors.accent.copy(alpha = 0.22f),
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent,
                          ),
                        thumb = {
                          Box(
                            modifier =
                              Modifier.size(18.dp)
                                .clip(CircleShape)
                                .background(extColors.accent)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                          )
                        },
                        track = { sliderState ->
                          SliderDefaults.Track(
                            sliderState = sliderState,
                            modifier = Modifier.height(6.dp),
                            thumbTrackGapSize = 0.dp,
                            drawStopIndicator = null,
                          )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("message_font_size_slider"),
                      )
                    }

                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      Text(
                        text = "تصویر پس‌زمینه گفت‌وگو",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = extColors.textPrimary,
                      )
                      Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        CardinalWallpapers.all.forEach { spec ->
                          val selected = wallpaperKey == spec.key
                          val swatchColors = if (extColors.isDark) spec.darkColors else spec.lightColors
                          Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier =
                              Modifier.clip(RoundedCornerShape(10.dp))
                                .clickable { mainViewModel.setWallpaper(spec.key) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("wallpaper_chip_${spec.key}"),
                          ) {
                            Box(
                              modifier =
                                Modifier.size(48.dp)
                                  .clip(RoundedCornerShape(12.dp))
                                  .background(Brush.verticalGradient(swatchColors))
                                  .border(
                                    width = if (selected) 2.2.dp else 0.8.dp,
                                    color = if (selected) extColors.accent else extColors.divider,
                                    shape = RoundedCornerShape(12.dp),
                                  ),
                              contentAlignment = Alignment.Center,
                            ) {
                              if (selected) {
                                Box(
                                  modifier =
                                    Modifier.size(20.dp)
                                      .clip(CircleShape)
                                      .background(extColors.accent),
                                  contentAlignment = Alignment.Center,
                                ) {
                                  Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                  )
                                }
                              }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                              text = spec.labelFa,
                              fontSize = 10.5.sp,
                              color = if (selected) extColors.accentText else extColors.textSecondary,
                              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                              maxLines = 1,
                            )
                          }
                        }
                      }
                    }

                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      Text(
                        text = "حالت فوق‌سبک (مخصوص گوشی‌های ضعیف)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = extColors.textPrimary,
                      )
                      Text(
                        text = "حذف انیمیشن‌ها و الگوهای سنگین، کاهش مصرف رم و روان‌تر شدن اسکرول در گوشی‌های ضعیف.",
                        fontSize = 11.5.sp,
                        color = extColors.textSecondary,
                      )
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        listOf(
                            "auto" to "خودکار",
                            "on" to "روشن",
                            "off" to "خاموش",
                          )
                          .forEach { (modeKey, label) ->
                            SegmentedOptionChip(
                              label = label,
                              selected = ultraLiteMode == modeKey,
                              onClick = { mainViewModel.setUltraLiteMode(modeKey) },
                              modifier = Modifier.weight(1f).testTag("ultra_lite_mode_$modeKey"),
                            )
                          }
                      }
                    }

                    if (me != null) {
                      HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))
                      val meLiveBadgeInner = meLiveBadgeState
                      val meHasVipInner =
                        me.isVerifiedBlue ||
                          (meLiveBadgeInner?.isVerifiedBlue == true) ||
                          Formatters.isYellowBadgeActive(
                            me.isPremiumYellow || (meLiveBadgeInner?.isPremiumYellow == true),
                            meLiveBadgeInner?.yellowBadgeExpiresAt ?: me.yellowBadgeExpiresAt,
                          ) ||
                          me.hasVipOrOfficialBadge()
                      val currentEmojiInner =
                        (meLiveBadgeInner?.statusEmoji ?: me.statusEmoji)?.takeIf { it.isNotBlank() }

                      Row(
                        modifier =
                          Modifier.fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showEmojiStatusSheet = true }
                            .padding(vertical = 4.dp)
                            .testTag("settings_emoji_status_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        SettingsIconBadge(Icons.Default.AutoAwesome, PremiumYellow, size = 34.dp)
                        Column(modifier = Modifier.weight(1f)) {
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                          ) {
                            Text(
                              text = "وضعیت ایموجی",
                              fontSize = 15.sp,
                              fontWeight = FontWeight.Medium,
                              color = extColors.textPrimary,
                            )
                            if (!meHasVipInner) VipChip()
                          }
                          Text(
                            text =
                              if (currentEmojiInner != null) "فعال: $currentEmojiInner"
                              else "نمایش ایموجی کنار نام شما",
                            fontSize = 12.5.sp,
                            color = extColors.textSecondary,
                          )
                        }
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                          contentDescription = null,
                          tint = extColors.textDim,
                          modifier = Modifier.size(20.dp),
                        )
                      }

                      HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))

                      Row(
                        modifier =
                          Modifier.fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenStarred() }
                            .padding(vertical = 4.dp)
                            .testTag("settings_starred_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        SettingsIconBadge(Icons.Default.Star, PremiumYellow, size = 34.dp)
                        Column(modifier = Modifier.weight(1f)) {
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                          ) {
                            Text(
                              text = "پیام‌های نشان‌شده",
                              fontSize = 15.sp,
                              fontWeight = FontWeight.Medium,
                              color = extColors.textPrimary,
                            )
                            if (!meHasVipInner) VipChip()
                          }
                          Text(
                            text = "مشاهده پیام‌های ستاره‌دار شما",
                            fontSize = 12.5.sp,
                            color = extColors.textSecondary,
                          )
                        }
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                          contentDescription = null,
                          tint = extColors.textDim,
                          modifier = Modifier.size(20.dp),
                        )
                      }
                    }
                  }
                  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                }
              }
            }
          }

          SettingsSubPage.PRIVACY_SECURITY -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              if (me != null) {
                item(key = "security_actions_card") {
                  CardinalGroupedSection {
                    SettingsHubRow(
                      icon = Icons.Default.Key,
                      badgeColor = Color(0xFFF59E0B),
                      title = "تغییر رمز عبور",
                      subtitle = "رمز ورود به حساب و خروج سایر دستگاه‌ها",
                      onClick = { showChangePasswordDialog = true },
                    )
                    CardinalRowDivider(startIndent = 64.dp)
                    SettingsHubRow(
                      icon = Icons.Default.PhoneAndroid,
                      badgeColor = CardinalSky,
                      title = "تغییر شماره موبایل",
                      subtitle = me.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) }.orEmpty(),
                      onClick = { showChangePhoneDialog = true },
                    )
                    CardinalRowDivider(startIndent = 64.dp)
                    val purgeDays = me.inactiveDeleteDays ?: 30
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      SettingsIconBadge(Icons.Default.AutoDelete, Color(0xFF6366F1), size = 34.dp)
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "حذف خودکار حساب",
                          style = MaterialTheme.typography.titleSmall,
                          color = extColors.textPrimary,
                        )
                        Text(
                          text = "در صورت عدم فعالیت به مدت ${Formatters.formatInt(purgeDays)} روز",
                          style = MaterialTheme.typography.bodySmall,
                          color = extColors.textSecondary,
                        )
                      }
                      Surface(color = extColors.accentSoft, shape = RoundedCornerShape(999.dp)) {
                        Text(
                          text = "${Formatters.formatInt(purgeDays)} روز",
                          style = MaterialTheme.typography.labelSmall,
                          color = extColors.accentText,
                          fontWeight = FontWeight.SemiBold,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                      }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                  }
                }

                item(key = "privacy_card") {
                  CardinalGroupedSection {
                    Text(
                      text = "تنظیمات حریم خصوصی",
                      style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                      fontWeight = FontWeight.SemiBold,
                      color = extColors.accentText,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    Column(
                      modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                      verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      PrivacySelectorRow("نمایش شماره موبایل", me.phonePrivacy) { value ->
                        scope.launch {
                          when (val res = repo.updateMe(UpdateProfileRequest(phonePrivacy = value))) {
                            is ApiResult.Success -> {
                              statusMessage = "تنظیم حریم خصوصی ذخیره شد."
                              mainViewModel.refreshInitialData()
                            }
                            is ApiResult.Error -> statusMessage = res.message
                          }
                        }
                      }
                      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                      PrivacySelectorRow("آخرین بازدید و آنلاین بودن", me.lastSeenPrivacy) { value ->
                        scope.launch {
                          when (val res = repo.updateMe(UpdateProfileRequest(lastSeenPrivacy = value))) {
                            is ApiResult.Success -> {
                              statusMessage = "تنظیم حریم خصوصی ذخیره شد."
                              mainViewModel.refreshInitialData()
                            }
                            is ApiResult.Error -> statusMessage = res.message
                          }
                        }
                      }
                      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                      PrivacySelectorRow("نمایش تصویر پروفایل", me.avatarPrivacy) { value ->
                        scope.launch {
                          when (val res = repo.updateMe(UpdateProfileRequest(avatarPrivacy = value))) {
                            is ApiResult.Success -> {
                              statusMessage = "تنظیم حریم خصوصی ذخیره شد."
                              mainViewModel.refreshInitialData()
                            }
                            is ApiResult.Error -> statusMessage = res.message
                          }
                        }
                      }
                      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                      PrivacySelectorRow("تاریخ تولد", me.birthdayPrivacy) { value ->
                        scope.launch {
                          when (val res = repo.updateMe(UpdateProfileRequest(birthdayPrivacy = value))) {
                            is ApiResult.Success -> {
                              statusMessage = "تنظیم حریم خصوصی ذخیره شد."
                              mainViewModel.refreshInitialData()
                            }
                            is ApiResult.Error -> statusMessage = res.message
                          }
                        }
                      }
                      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                      PrivacySelectorRow(
                        label = "پیام‌های بازارسال‌شده",
                        subtitle = "چه کسانی با کلیک روی نام شما در پیام‌های بازارسال‌شده بتوانند به حساب شما دسترسی پیدا کنند؟",
                        currentValue = me.forwardPrivacy,
                      ) { value ->
                        scope.launch {
                          when (val res = repo.updateMe(UpdateProfileRequest(forwardPrivacy = value))) {
                            is ApiResult.Success -> {
                              statusMessage = "تنظیم حریم خصوصی ذخیره شد."
                              mainViewModel.refreshInitialData()
                            }
                            is ApiResult.Error -> statusMessage = res.message
                          }
                        }
                      }
                      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                      PrivacySelectorRow(
                        label = "تماس‌های صوتی و تصویری",
                        subtitle = "چه کسانی بتوانند با شما تماس صوتی یا تصویری برقرار کنند؟",
                        currentValue = me.callPrivacy,
                      ) { value ->
                        scope.launch {
                          when (val res = repo.updateMe(UpdateProfileRequest(callPrivacy = value))) {
                            is ApiResult.Success -> {
                              statusMessage = "تنظیم حریم خصوصی تماس ذخیره شد."
                              mainViewModel.refreshInitialData()
                            }
                            is ApiResult.Error -> statusMessage = res.message
                          }
                        }
                      }
                      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                      PrivacySelectorRow("افزودن به گروه و کانال", me.groupInvitePrivacy) { value ->
                        scope.launch {
                          when (val res = repo.updateMe(UpdateProfileRequest(groupInvitePrivacy = value))) {
                            is ApiResult.Success -> {
                              statusMessage = "تنظیم حریم خصوصی ذخیره شد."
                              mainViewModel.refreshInitialData()
                            }
                            is ApiResult.Error -> statusMessage = res.message
                          }
                        }
                      }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                  }
                }
              }

              item(key = "sessions_group") {
                CardinalGroupedSection {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "نشست‌های فعال (${Formatters.formatInt(sessions.size)})",
                      style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                      fontWeight = FontWeight.SemiBold,
                      color = extColors.accentText,
                      modifier = Modifier.weight(1f),
                    )
                    if (sessions.size > 1) {
                      TextButton(
                        onClick = {
                          scope.launch {
                            val res = repo.revokeSession("others")
                            if (res is ApiResult.Success) {
                              statusMessage = "سایر نشست‌ها بسته شدند."
                              refreshSecurityData()
                            }
                          }
                        }
                      ) {
                        Text("بستن سایر دستگاه‌ها", color = BannedRed, style = MaterialTheme.typography.labelMedium)
                      }
                    }
                  }
                  if (isLoadingSessions && sessions.isEmpty()) {
                    Text(
                      text = "در حال بارگذاری نشست‌ها...",
                      style = MaterialTheme.typography.bodySmall,
                      color = extColors.textSecondary,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                  } else if (sessionsError != null && sessions.isEmpty()) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Text(
                        text = sessionsError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = BannedRed,
                        modifier = Modifier.weight(1f),
                      )
                      TextButton(onClick = { refreshSecurityData() }) {
                        Text("تلاش مجدد", style = MaterialTheme.typography.labelMedium)
                      }
                    }
                  } else if (!isLoadingSessions && sessions.isEmpty()) {
                    Text(
                      text = "نشست فعالی ثبت نشده است.",
                      style = MaterialTheme.typography.bodySmall,
                      color = extColors.textSecondary,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                  } else {
                    sessions.forEachIndexed { idx, session ->
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        SettingsIconBadge(
                          icon =
                            if (session.platform == "android" || session.platform == "ios")
                              Icons.Default.Smartphone
                            else Icons.Default.Computer,
                          tint = if (session.isCurrent) extColors.accent else VerifiedBlue,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                          modifier = Modifier.weight(1f),
                          verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                          ) {
                            Text(
                              text = Formatters.formatDeviceName(session.deviceName, session.platform),
                              style = MaterialTheme.typography.titleSmall,
                              color = extColors.textPrimary,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis,
                              modifier = Modifier.weight(1f, fill = false),
                            )
                            if (session.isCurrent) {
                              Surface(
                                color = OnlineEmerald.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                              ) {
                                Text(
                                  text = "دستگاه فعلی",
                                  fontSize = 10.5.sp,
                                  fontWeight = FontWeight.SemiBold,
                                  color = OnlineEmerald,
                                  maxLines = 1,
                                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                              }
                            }
                          }
                          Text(
                            text =
                              listOfNotNull(
                                  session.ipAddress?.takeIf { it.isNotBlank() }?.let { Formatters.ltrIsolate(it) },
                                  Formatters.formatSessionDateTime(session.lastUsedAt, session.createdAt).ifBlank { null },
                                )
                                .joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = extColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        if (!session.isCurrent) {
                          IconButton(
                            onClick = {
                              scope.launch {
                                repo.revokeSession(session.id.toString())
                                refreshSecurityData()
                              }
                            }
                          ) {
                            Icon(
                              Icons.Default.Close,
                              contentDescription = "پایان نشست",
                              tint = BannedRed,
                            )
                          }
                        }
                      }
                      if (idx < sessions.lastIndex) {
                        CardinalRowDivider(startIndent = 64.dp)
                      }
                    }
                  }
                  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                }
              }

              item(key = "blocked_group") {
                CardinalGroupedSection {
                  Text(
                    text = "کاربران مسدودشده (${Formatters.formatInt(blockedUsers.size)})",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = extColors.accentText,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                  )
                  if (blockedUsers.isEmpty()) {
                    Text(
                      text = "هیچ کاربری مسدود نشده است.",
                      style = MaterialTheme.typography.bodySmall,
                      color = extColors.textSecondary,
                      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                  } else {
                    blockedUsers.forEachIndexed { idx, user ->
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        CardinalAvatar(
                          title = user.fullName,
                          avatarUrl = user.avatarUrl,
                          avatarColor = user.avatarColor,
                          size = 40.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(user.fullName, color = extColors.textPrimary, modifier = Modifier.weight(1f))
                        TextButton(
                          onClick = {
                            scope.launch {
                              repo.unblockUser(user.id)
                              refreshSecurityData()
                            }
                          }
                        ) {
                          Text("رفع مسدودیت", color = extColors.accentText)
                        }
                      }
                      if (idx < blockedUsers.lastIndex) {
                        CardinalRowDivider(startIndent = 66.dp)
                      }
                    }
                  }
                  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                }
              }
            }
          }

          SettingsSubPage.STORAGE_DATA -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              item(key = "storage_summary_card") {
                CardinalGroupedSection {
                  Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    DownloadsStorageSummaryCard(
                      summary = storageSummary,
                      onOpenManager = { showDownloadsManagerSheet = true },
                      onOpenDownloadedFiles = { showDownloadedFilesBrowserSheet = true },
                    )

                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))

                    Row(
                      modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      SettingsIconBadge(Icons.Default.OndemandVideo, Color(0xFF8B5CF6), size = 34.dp)
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "کش پخش آنلاین ویدیو",
                          style = MaterialTheme.typography.titleSmall,
                          color = extColors.textPrimary,
                        )
                        Text(
                          text = "برای شروع فوری پخش و جابه‌جایی در زمان ویدیو",
                          style = MaterialTheme.typography.bodySmall,
                          color = extColors.textSecondary,
                        )
                      }
                      Text(
                        text = Formatters.formatFileSize(storageSummary.videoStreamCacheBytes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = extColors.accentText,
                      )
                    }

                    HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.45f))

                    Row(
                      modifier =
                        Modifier.fillMaxWidth()
                          .heightIn(min = 48.dp)
                          .clip(RoundedCornerShape(10.dp))
                          .clickable {
                            clearDataUriBitmapCache()
                            scope.launch(Dispatchers.IO) {
                              val loader = coil.Coil.imageLoader(context)
                              loader.memoryCache?.clear()
                              loader.diskCache?.clear()
                              app.downloadManager.clearVideoStreamCache(context)
                              val refreshed = app.downloadManager.computeStorageSummary(context)
                              storageSummary = refreshed
                            }
                            mainViewModel.clearHeavyAvatarsRecord()
                            statusMessage = "کش تصاویر، آواتارها و پخش ویدیو پاک شد."
                          }
                          .padding(vertical = 4.dp)
                          .testTag("settings_clear_image_cache_row"),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      SettingsIconBadge(Icons.Default.CleaningServices, Color(0xFF14B8A6), size = 34.dp)
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "پاک کردن کش تصاویر و استریم ویدیو",
                          style = MaterialTheme.typography.titleSmall,
                          color = extColors.textPrimary,
                        )
                        Text(
                          text = "آزادسازی حافظه موقت بدون حذف فایل‌های دانلودشده",
                          style = MaterialTheme.typography.bodySmall,
                          color = extColors.textSecondary,
                        )
                      }
                      Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = extColors.textDim,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                }
              }
            }
          }
        }
      }
    }
  }

  if (showEditProfileDialog && me != null) {
    var fullName by remember(me.id, showEditProfileDialog) { mutableStateOf(me.fullName) }
    var username by remember(me.id, showEditProfileDialog) { mutableStateOf(me.username.orEmpty()) }
    var bio by remember(me.id, showEditProfileDialog) { mutableStateOf(me.bio.orEmpty()) }
    var avatarUrl by remember(me.id, showEditProfileDialog) { mutableStateOf(me.avatarUrl.orEmpty()) }
    var avatarSizeBytes by remember(me.id, showEditProfileDialog) { mutableStateOf<Long?>(null) }
    var isAvatarUploading by remember(me.id, showEditProfileDialog) { mutableStateOf(false) }
    var birthDate by remember(me.id, showEditProfileDialog) { mutableStateOf(me.birthDate.orEmpty()) }

    CardinalAlertDialog(
      onDismissRequest = { if (!isAvatarUploading) showEditProfileDialog = false },
      title = { Text("ویرایش پروفایل") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          AvatarPickerRow(
            title = fullName.ifBlank { me.fullName },
            avatarUrl = avatarUrl,
            avatarColor = me.avatarColor,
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
            value = fullName,
            onValueChange = { fullName = it },
            label = { Text("نام کامل") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          CardinalTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("نام کاربری (@username)") },
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
          CardinalTextField(
            value = bio,
            onValueChange = { if (it.length <= 300) bio = it },
            label = { Text("بیوگرافی (حداکثر ۳۰۰ کاراکتر)") },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
          CardinalTextField(
            value = birthDate,
            onValueChange = { birthDate = it },
            label = { Text("تاریخ تولد (YYYY-MM-DD)") },
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          enabled = !isAvatarUploading,
          onClick = {
            showEditProfileDialog = false
            scope.launch {
              when (
                val res =
                  repo.updateMe(
                    UpdateProfileRequest(
                      fullName = fullName.trim().ifBlank { null },
                      username = username.trim().removePrefix("@"),
                      bio = bio.trim(),
                      avatarUrl = avatarUrl.trim(),
                      avatarSizeBytes = avatarSizeBytes,
                      birthDate = birthDate.trim().ifBlank { null },
                    )
                  )
              ) {
                is ApiResult.Success -> {
                  statusMessage = "پروفایل به‌روزرسانی شد."
                  refreshExtra()
                }
                is ApiResult.Error -> statusMessage = res.message
              }
            }
          },
        ) {
          Text("ذخیره")
        }
      },
      dismissButton = { TextButton(onClick = { showEditProfileDialog = false }) { Text("لغو") } },
    )
  }

  if (showChangePasswordDialog) {
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var revokeOthers by remember { mutableStateOf(true) }
    CardinalAlertDialog(
      onDismissRequest = { showChangePasswordDialog = false },
      title = { Text("تغییر رمز عبور") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CardinalTextField(
            value = currentPass,
            onValueChange = { currentPass = it },
            label = { Text("رمز عبور فعلی") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
          CardinalTextField(
            value = newPass,
            onValueChange = { newPass = it },
            label = { Text("رمز عبور جدید (حداقل ۶ کاراکتر)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = revokeOthers, onCheckedChange = { revokeOthers = it })
            Text("بستن همه دستگاه‌های دیگر", style = MaterialTheme.typography.bodySmall)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (currentPass.isNotBlank() && newPass.length >= 6) {
              showChangePasswordDialog = false
              scope.launch {
                when (
                  val res =
                    repo.changePassword(ChangePasswordRequest(currentPass, newPass, revokeOthers))
                ) {
                  is ApiResult.Success -> statusMessage = "رمز عبور تغییر کرد."
                  is ApiResult.Error -> statusMessage = res.message
                }
              }
            }
          }
        ) {
          Text("تأیید")
        }
      },
      dismissButton = {
        TextButton(onClick = { showChangePasswordDialog = false }) { Text("لغو") }
      },
    )
  }

  if (showChangePhoneDialog) {
    var currentPass by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    CardinalAlertDialog(
      onDismissRequest = { showChangePhoneDialog = false },
      title = { Text("تغییر شماره موبایل") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CardinalTextField(
            value = newPhone,
            onValueChange = { newPhone = it },
            label = { Text("شماره موبایل جدید") },
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
          CardinalTextField(
            value = currentPass,
            onValueChange = { currentPass = it },
            label = { Text("رمز عبور فعلی") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (newPhone.isNotBlank() && currentPass.isNotBlank()) {
              showChangePhoneDialog = false
              scope.launch {
                when (val res = repo.changePhone(ChangePhoneRequest(currentPass, newPhone))) {
                  is ApiResult.Success -> {
                    statusMessage = "شماره موبایل تغییر یافت."
                    refreshExtra()
                  }
                  is ApiResult.Error -> statusMessage = res.message
                }
              }
            }
          }
        ) {
          Text("ذخیره")
        }
      },
      dismissButton = { TextButton(onClick = { showChangePhoneDialog = false }) { Text("لغو") } },
    )
  }

  if (showDeleteAccountDialog) {
    var pass by remember { mutableStateOf("") }
    CardinalAlertDialog(
      onDismissRequest = { showDeleteAccountDialog = false },
      title = { Text("حذف دائمی حساب کاربری") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("این عملیات غیرقابل بازگشت است و تمام پیام‌ها و اطلاعات شما حذف می‌شود.")
          CardinalTextField(
            value = pass,
            onValueChange = { pass = it },
            label = { Text("رمز عبور فعلی برای تأیید") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (pass.isNotBlank()) {
              showDeleteAccountDialog = false
              scope.launch {
                val res = repo.deleteAccount(pass)
                if (res is ApiResult.Error) statusMessage = res.message
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("حذف دائمی")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteAccountDialog = false }) { Text("انصراف") }
      },
    )
  }

  if (showEmojiStatusSheet && me != null) {
    val meLiveBadge = meLiveBadgeState
    val hasVip =
      me.isVerifiedBlue ||
        (meLiveBadge?.isVerifiedBlue == true) ||
        Formatters.isYellowBadgeActive(
          me.isPremiumYellow || (meLiveBadge?.isPremiumYellow == true),
          meLiveBadge?.yellowBadgeExpiresAt ?: me.yellowBadgeExpiresAt,
        ) ||
        me.hasVipOrOfficialBadge()
    EmojiStatusSheet(
      currentEmoji = meLiveBadge?.statusEmoji ?: me.statusEmoji,
      hasVipAccess = hasVip,
      onSelectEmoji = { emoji, duration ->
        mainViewModel.updateEmojiStatus(emoji, duration)
        showEmojiStatusSheet = false
      },
      onLockedTap = {
        statusMessage = "وضعیت ایموجی ویژه دارندگان تیک طلایی (VIP) یا تیک آبی رسمی است."
      },
      onDismiss = { showEmojiStatusSheet = false },
    )
  }

  if (showDownloadsManagerSheet) {
    DownloadsManagerSheet(
      downloadPrefs = downloadPrefs,
      onSetAutoImagesWifi = { mainViewModel.setAutoDownloadImagesWifi(it) },
      onSetAutoVoiceWifi = { mainViewModel.setAutoDownloadVoiceWifi(it) },
      onSetAutoMobileData = { mainViewModel.setAutoDownloadMobileData(it) },
      onSetAutoMaxMb = { mainViewModel.setAutoDownloadMaxMb(it) },
      onSetRetentionDays = { mainViewModel.setDownloadRetentionDays(it) },
      onSetAutoPlayGifs = { mainViewModel.setAutoPlayGifs(it) },
      onClearHeavyAvatars = { mainViewModel.clearHeavyAvatarsRecord() },
      onSummaryChanged = { storageSummary = it },
      onDismiss = { showDownloadsManagerSheet = false },
    )
  }

  if (showDownloadedFilesBrowserSheet) {
    DownloadedFilesBrowserSheet(
      onSummaryChanged = { storageSummary = it },
      onDismiss = { showDownloadedFilesBrowserSheet = false },
    )
  }
}

@Composable
private fun SettingsHubRow(
  icon: ImageVector,
  badgeColor: Color,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  testTag: String? = null,
) {
  val extColors = LocalCardinalColors.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 56.dp)
        .clickable(onClick = onClick)
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .padding(horizontal = 16.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SettingsIconBadge(icon = icon, tint = badgeColor, size = 34.dp)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
        fontWeight = FontWeight.Medium,
        color = extColors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = extColors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = extColors.textDim,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun SegmentedOptionChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  val accent = if (extColors.isDark) Color(0xFF8774E1) else Color(0xFF2AABEE)
  val bgColor =
    if (selected) accent.copy(alpha = if (extColors.isDark) 0.24f else 0.16f)
    else Color.Transparent
  val borderColor = if (selected) accent else extColors.divider
  val borderWidth = if (selected) 1.2.dp else 0.8.dp
  val textColor =
    when {
      selected && extColors.isDark -> Color.White
      selected -> Color(0xFF1C88C7)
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
        .padding(horizontal = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      fontSize = 13.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
      color = textColor,
      maxLines = 1,
    )
  }
}

@Composable
private fun PrivacySelectorRow(
  label: String,
  currentValue: String?,
  subtitle: String? = null,
  onSelect: (String) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    if (!subtitle.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = LocalCardinalColors.current.textSecondary,
      )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      listOf("everybody" to "همه", "contacts" to "مخاطبین", "nobody" to "هیچ‌کس").forEach { (k, lbl) ->
        SegmentedOptionChip(
          label = lbl,
          selected = (currentValue ?: "contacts") == k,
          onClick = { onSelect(k) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}
