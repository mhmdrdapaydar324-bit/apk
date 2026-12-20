package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.ResolveResponseDto
import com.example.data.repository.CardinalRepository
import com.example.sync.CardinalSyncService
import com.example.ui.components.CardinalAlertDialog
import com.example.ui.components.CardinalAvatar
import com.example.ui.components.OfficialBotBadge
import com.example.ui.components.VerifiedBadgesRow
import com.example.ui.components.resolveAvatarRingStyle
import com.example.ui.screens.*
import com.example.ui.theme.BannedRed
import com.example.ui.theme.CardinalTheme
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.ChatInfoViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.util.CardinalNotificationHelper
import com.example.util.Formatters
import com.example.util.hasVipOrOfficialBadge

class MainActivity : ComponentActivity() {
  private lateinit var repository: CardinalRepository
  private val pendingDeepLink = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val app = application as CardinalApplication
    repository = app.repository
    val syncEngine = app.syncEngine
    CardinalNotificationHelper.ensureChannels(applicationContext)
    extractTargetFromIntent(intent)

    setContent {
      val mainViewModel: MainViewModel =
        viewModel(factory = MainViewModel.Factory(repository, syncEngine))
      val authViewModel: AuthViewModel =
        viewModel(factory = AuthViewModel.Factory(repository))

      val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
      val token by repository.tokenFlow.collectAsStateWithLifecycle(initialValue = null)
      val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
      val context = LocalContext.current

      val notifLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

      LaunchedEffect(Unit) { repository.hydrateTokenFromStorage() }

      LaunchedEffect(token) {
        if (!token.isNullOrBlank()) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!CardinalNotificationHelper.hasNotificationPermission(context)) {
              notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          }
          runCatching {
            ContextCompat.startForegroundService(
              context,
              Intent(context, CardinalSyncService::class.java),
            )
          }
        }
      }

      val lifecycleOwner = LocalLifecycleOwner.current
      DisposableEffect(lifecycleOwner, token) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_RESUME -> {
              mainViewModel.setForeground(true)
              if (!token.isNullOrBlank()) {
                runCatching {
                  ContextCompat.startForegroundService(
                    context,
                    Intent(context, CardinalSyncService::class.java),
                  )
                }
              }
            }
            Lifecycle.Event.ON_PAUSE -> mainViewModel.setForeground(false)
            else -> {}
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      CardinalTheme(themeMode = themeMode) {
        if (token.isNullOrBlank()) {
          AuthScreen(viewModel = authViewModel)
        } else {
          CardinalMainNav(
            repo = repository,
            mainViewModel = mainViewModel,
            deepLink = pendingDeepLink.value,
            onConsumeDeepLink = { pendingDeepLink.value = null },
          )
        }

        // Global @username Resolve Preview Dialog
        val resolved = mainState.resolvedEntity
        if (resolved != null) {
          ResolveResultDialog(
            resolved = resolved,
            onDismiss = { mainViewModel.dismissResolvedEntity() },
            onStartPrivateChat = { userId, onOpened ->
              mainViewModel.startPrivateChat(peerUserId = userId, onOpened = onOpened)
            },
            onJoinPublicChat = { chatId, _ ->
              mainViewModel.dismissResolvedEntity()
              pendingDeepLink.value = "open_preview:$chatId"
            },
            onNavigateToChat = { chatId ->
              mainViewModel.dismissResolvedEntity()
              pendingDeepLink.value = "open_chat:$chatId"
            },
          )
        }

        // Global Invalid / Not Found @username Dialog
        val resolveError = mainState.resolveErrorMessage
        if (!resolveError.isNullOrBlank()) {
          CardinalAlertDialog(
            onDismissRequest = { mainViewModel.dismissResolveError() },
            title = {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.AlternateEmail,
                  contentDescription = null,
                  tint = BannedRed,
                  modifier = Modifier.size(22.dp),
                )
                Text(
                  text = "آیدی نامعتبر یا ناموجود",
                  fontWeight = FontWeight.Bold,
                )
              }
            },
            text = {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Default.ErrorOutline,
                  contentDescription = null,
                  tint = BannedRed,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = resolveError,
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            },
            confirmButton = {
              Button(onClick = { mainViewModel.dismissResolveError() }) {
                Text("متوجه شدم")
              }
            },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractTargetFromIntent(intent)
  }

  private fun extractTargetFromIntent(intent: Intent?) {
    if (intent == null) return
    val openChatId = intent.getLongExtra(CardinalNotificationHelper.EXTRA_OPEN_CHAT_ID, -1L)
    if (openChatId > 0L) {
      pendingDeepLink.value = "open_chat:$openChatId"
      intent.removeExtra(CardinalNotificationHelper.EXTRA_OPEN_CHAT_ID)
      return
    }
    val dataStr = intent.data?.toString()
    if (!dataStr.isNullOrBlank()) {
      pendingDeepLink.value = dataStr
    }
  }
}

@Composable
private fun CardinalMainNav(
  repo: CardinalRepository,
  mainViewModel: MainViewModel,
  deepLink: String?,
  onConsumeDeepLink: () -> Unit,
) {
  val navController = rememberNavController()
  var skipNextPopTransition by remember { mutableStateOf(false) }

  LaunchedEffect(deepLink) {
    if (!deepLink.isNullOrBlank()) {
      when {
        deepLink.startsWith("open_chat:") -> {
          val id = deepLink.removePrefix("open_chat:").toLongOrNull()
          if (id != null && id > 0L) {
            navController.navigate("chat/$id") { launchSingleTop = true }
          }
        }
        deepLink.startsWith("open_preview:") -> {
          val id = deepLink.removePrefix("open_preview:").toLongOrNull()
          if (id != null && id > 0L) {
            navController.navigate("chat/$id?isPreview=true") { launchSingleTop = true }
          }
        }
        deepLink.contains("#join=") -> {
          val code = deepLink.substringAfter("#join=").trim()
          if (code.isNotEmpty()) {
            mainViewModel.joinByInvite(code) { chatId ->
              navController.navigate("chat/$chatId") { launchSingleTop = true }
            }
          }
        }
        deepLink.contains("#@") -> {
          val uname = deepLink.substringAfter("#@").trim()
          if (uname.isNotEmpty()) mainViewModel.resolveUsername(uname)
        }
      }
      onConsumeDeepLink()
    }
  }

  NavHost(
    navController = navController,
    startDestination = "home",
    enterTransition = {
      slideIntoContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.Start,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
      )
    },
    exitTransition = {
      slideOutOfContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.Start,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
      ) + fadeOut(animationSpec = tween(160))
    },
    popEnterTransition = {
      if (skipNextPopTransition) {
        EnterTransition.None
      } else {
        slideIntoContainer(
          towards = AnimatedContentTransitionScope.SlideDirection.End,
          animationSpec = tween(180, easing = FastOutSlowInEasing),
        )
      }
    },
    popExitTransition = {
      if (skipNextPopTransition) {
        ExitTransition.None
      } else {
        slideOutOfContainer(
          towards = AnimatedContentTransitionScope.SlideDirection.End,
          animationSpec = tween(180, easing = FastOutSlowInEasing),
        )
      }
    },
  ) {
    composable("home") {
      LaunchedEffect(skipNextPopTransition) {
        if (skipNextPopTransition) skipNextPopTransition = false
      }
      HomeScreen(
        viewModel = mainViewModel,
        onOpenChat = { chatId ->
          skipNextPopTransition = false
          navController.navigate("chat/$chatId") { launchSingleTop = true }
        },
        onOpenSearch = { navController.navigate("search") { launchSingleTop = true } },
        onOpenContacts = { navController.navigate("contacts") { launchSingleTop = true } },
        onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
        onOpenStarred = { navController.navigate("starred") { launchSingleTop = true } },
        onPreviewChat = { chatId ->
          skipNextPopTransition = false
          navController.navigate("chat/$chatId?isPreview=true") { launchSingleTop = true }
        },
      )
    }

    composable("starred") {
      val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
      val hasVip = mainState.currentUser?.hasVipOrOfficialBadge() == true ||
        mainState.meBadges?.hasVipOrOfficialBadge() == true
      StarredMessagesScreen(
        repo = repo,
        hasVipAccess = hasVip,
        onBack = { navController.popBackStack() },
        onOpenMessage = { chatId, messageId ->
          skipNextPopTransition = false
          navController.navigate("chat/$chatId?jumpTo=$messageId") { launchSingleTop = true }
        },
      )
    }

    composable(
      route = "chat/{chatId}?jumpTo={jumpTo}&isPreview={isPreview}",
      arguments = listOf(
        navArgument("chatId") { type = NavType.LongType },
        navArgument("jumpTo") {
          type = NavType.LongType
          defaultValue = 0L
        },
        navArgument("isPreview") {
          type = NavType.BoolType
          defaultValue = false
        },
      ),
    ) { backStackEntry ->
      val chatId = backStackEntry.arguments?.getLong("chatId") ?: return@composable
      val jumpTo = backStackEntry.arguments?.getLong("jumpTo") ?: 0L
      val isPreview = backStackEntry.arguments?.getBoolean("isPreview") ?: false
      val chatViewModel: ChatViewModel =
        viewModel(
          key = "chat_${chatId}_$isPreview",
          factory = ChatViewModel.Factory(chatId, repo, isPreview = isPreview),
        )
      ChatDetailScreen(
        chatId = chatId,
        viewModel = chatViewModel,
        mainViewModel = mainViewModel,
        initialJumpMessageId = jumpTo.takeIf { it > 0L },
        onBack = {
          skipNextPopTransition = false
          navController.popBackStack()
        },
        onSwipeBackExit = {
          skipNextPopTransition = true
          navController.popBackStack()
        },
        onOpenChatInfo = { id, chatType ->
          navController.navigate("chatInfo/$id?chatType=$chatType") { launchSingleTop = true }
        },
        onOpenChat = { id -> navController.navigate("chat/$id") { launchSingleTop = true } },
      )
    }

    composable(
      route = "chatInfo/{chatId}?chatType={chatType}",
      arguments = listOf(
        navArgument("chatId") { type = NavType.LongType },
        navArgument("chatType") {
          type = NavType.StringType
          defaultValue = ""
        },
      ),
    ) { backStackEntry ->
      val chatId = backStackEntry.arguments?.getLong("chatId") ?: return@composable
      val chatType = backStackEntry.arguments?.getString("chatType").orEmpty()
      val initialChat = mainViewModel.uiState.value.chats.firstOrNull { it.id == chatId }
      val chatInfoViewModel: ChatInfoViewModel =
        viewModel(
          key = "chat_info_$chatId",
          factory = ChatInfoViewModel.Factory(chatId, repo, initialChat),
        )
      ChatInfoScreen(
        chatId = chatId,
        repo = repo,
        mainViewModel = mainViewModel,
        viewModel = chatInfoViewModel,
        initialChatType = chatType,
        onBack = { navController.popBackStack() },
        onLeftOrDeleted = {
          navController.popBackStack("home", inclusive = false)
        },
        onOpenChat = { id -> navController.navigate("chat/$id") { launchSingleTop = true } },
      )
    }

    composable("search") {
      SearchAndDiscoverScreen(
        repo = repo,
        mainViewModel = mainViewModel,
        onBack = { navController.popBackStack() },
        onOpenChat = { chatId -> navController.navigate("chat/$chatId") { launchSingleTop = true } },
        onPreviewChat = { chatId ->
          skipNextPopTransition = false
          navController.navigate("chat/$chatId?isPreview=true") { launchSingleTop = true }
        },
      )
    }

    composable("contacts") {
      ContactsScreen(
        repo = repo,
        mainViewModel = mainViewModel,
        onBack = { navController.popBackStack() },
        onOpenChat = { chatId -> navController.navigate("chat/$chatId") { launchSingleTop = true } },
      )
    }

    composable("settings") {
      ProfileAndSettingsScreen(
        repo = repo,
        mainViewModel = mainViewModel,
        onBack = { navController.popBackStack() },
        onOpenStarred = { navController.navigate("starred") { launchSingleTop = true } },
      )
    }
  }
}

@Composable
private fun ResolveResultDialog(
  resolved: ResolveResponseDto,
  onDismiss: () -> Unit,
  onStartPrivateChat: (Long, (Long) -> Unit) -> Unit,
  onJoinPublicChat: (Long, (Long) -> Unit) -> Unit,
  onNavigateToChat: (Long) -> Unit,
) {
  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        when (resolved.entityType) {
          "user" -> "پروفایل کاربر"
          "channel" -> "کانال"
          "group" -> "گروه"
          else -> "نتیجه آیدی"
        }
      )
    },
    text = {
      if (resolved.entityType == "user" && resolved.user != null) {
        val u = resolved.user
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth(),
        ) {
          val isBot = u.isSupportBot || u.username.equals("support", ignoreCase = true)
          val yellowActive = Formatters.isYellowBadgeActive(u.isPremiumYellow, u.yellowBadgeExpiresAt)
          CardinalAvatar(
            title = u.fullName,
            avatarUrl = u.avatarUrl,
            avatarColor = u.avatarColor,
            avatarIsHeavy = u.avatarIsHeavy,
            isSupportBot = isBot,
            ringStyle = resolveAvatarRingStyle(u.isVerifiedBlue || isBot, yellowActive, isSupportBot = isBot),
            size = 64.dp,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(u.fullName, style = MaterialTheme.typography.titleMedium)
            VerifiedBadgesRow(u.isVerifiedBlue || isBot, yellowActive)
            if (isBot) OfficialBotBadge()
          }
          if (!u.username.isNullOrBlank()) {
            Text(Formatters.formatHandle(u.username), color = MaterialTheme.colorScheme.primary)
          }
          if (!u.bio.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(u.bio, style = MaterialTheme.typography.bodySmall)
          }
        }
      } else {
        val preview = resolved.chatPreview
        val fullChat = resolved.chat
        val title = fullChat?.title ?: preview?.title ?: "گفت‌وگو"
        val desc = fullChat?.description ?: preview?.description
        val members = fullChat?.memberCount ?: preview?.memberCount ?: 0
        val vBlue = fullChat?.isVerifiedBlue ?: preview?.isVerifiedBlue ?: false
        val pYellow = fullChat?.isPremiumYellow ?: preview?.isPremiumYellow ?: false
        val fromOwner = fullChat?.yellowBadgeFromOwner ?: preview?.yellowBadgeFromOwner ?: false
        val isHeavyAvatar = fullChat?.avatarIsHeavy ?: preview?.avatarIsHeavy ?: false
        val banReason = fullChat?.banReason ?: preview?.banReason

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.fillMaxWidth(),
        ) {
          CardinalAvatar(
            title = title,
            avatarUrl = fullChat?.avatarUrl?.ifBlank { null } ?: preview?.avatarUrl?.ifBlank { null },
            avatarColor = fullChat?.avatarColor?.ifBlank { null } ?: preview?.avatarColor?.ifBlank { null },
            avatarIsHeavy = isHeavyAvatar,
            size = 64.dp,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            VerifiedBadgesRow(vBlue, pYellow)
          }
          Text(
            text = "${Formatters.formatInt(members)} عضو",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (fromOwner) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = "تیک زرد ویژه (به ارث رسیده از مالک)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          if (resolved.isBanned) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text =
                if (!banReason.isNullOrBlank()) "مسدودشده: $banReason"
                else "این گروه/کانال توسط مدیریت کاردینال مسدود شده است.",
              style = MaterialTheme.typography.bodySmall,
              color = BannedRed,
            )
          }
          if (!desc.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(desc, style = MaterialTheme.typography.bodySmall)
          }
        }
      }
    },
    confirmButton = {
      if (resolved.entityType == "user" && resolved.user != null) {
        Button(
          onClick = {
            val existing = resolved.existingChatId
            if (existing != null) {
              onNavigateToChat(existing)
            } else {
              onStartPrivateChat(resolved.user.id, onNavigateToChat)
            }
          }
        ) {
          Text(if (resolved.isSelf) "پیام‌های ذخیره‌شده" else "شروع گفت‌وگو")
        }
      } else if (resolved.isMember && resolved.chat != null) {
        Button(onClick = { onNavigateToChat(resolved.chat.id) }) { Text("باز کردن گفت‌وگو") }
      } else if (resolved.chatPreview != null && !resolved.isBanned) {
        val isChannel = resolved.chatPreview.type == "channel" || resolved.entityType == "channel"
        Button(onClick = { onJoinPublicChat(resolved.chatPreview.id, onNavigateToChat) }) {
          Text(if (isChannel) "مشاهده کانال" else "مشاهده گروه")
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
  )
}
