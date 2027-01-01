package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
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
import com.example.data.model.PublicChatPreviewResponseDto
import com.example.data.model.ResolveResponseDto
import com.example.data.repository.AuthSessionState
import com.example.data.repository.CardinalRepository
import com.example.sync.CardinalSyncEngine
import com.example.sync.CardinalSyncService
import com.example.call.CallPhase
import com.example.ui.components.ActiveCallScreen
import com.example.ui.components.AvatarLightboxDialog
import com.example.ui.components.CardinalAlertDialog
import com.example.ui.components.CardinalAvatar
import com.example.ui.components.IncomingCallOverlay
import com.example.ui.components.LocalDownloadedHeavyAvatars
import com.example.ui.components.LocalOnMarkHeavyAvatarDownloaded
import com.example.ui.components.MiniCallBar
import com.example.ui.components.OfficialBotBadge
import com.example.ui.components.VerifiedBadgesRow
import com.example.ui.components.resolveAvatarRingStyle
import com.example.ui.screens.*
import com.example.ui.theme.BannedRed
import com.example.ui.theme.CardinalTheme
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.OnlineEmerald
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.ChatInfoViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.UserProfilePreviewState
import com.example.util.AdTargetParser
import com.example.util.CardinalNotificationHelper
import com.example.util.Formatters
import com.example.util.ParsedTarget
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
      val downloadedHeavyAvatars by mainViewModel.downloadedHeavyAvatars.collectAsStateWithLifecycle()
      val backgroundSyncEnabled by mainViewModel.backgroundSyncEnabled.collectAsStateWithLifecycle()
      val authState by repository.authSessionState.collectAsStateWithLifecycle()
      val isAuthenticated = authState is AuthSessionState.Authenticated
      val context = LocalContext.current

      val notifLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

      LaunchedEffect(Unit) { repository.hydrateTokenFromStorage() }

      LaunchedEffect(authState) {
        when (authState) {
          is AuthSessionState.Authenticated -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              if (!CardinalNotificationHelper.hasNotificationPermission(context)) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
            }
          }
          is AuthSessionState.Unauthenticated -> {
            runCatching { context.stopService(Intent(context, CardinalSyncService::class.java)) }
            CardinalNotificationHelper.cancelAllNotifications(context)
          }
          is AuthSessionState.Loading -> Unit
        }
      }

      // If user toggles background sync off while running, ensure the foreground service is stopped.
      LaunchedEffect(backgroundSyncEnabled) {
        if (!backgroundSyncEnabled) {
          runCatching { context.stopService(Intent(context, CardinalSyncService::class.java)) }
        }
      }

      val lifecycleOwner = LocalLifecycleOwner.current
      DisposableEffect(lifecycleOwner, isAuthenticated, backgroundSyncEnabled) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_RESUME -> {
              mainViewModel.setForeground(true)
              if (isAuthenticated) {
                mainViewModel.refreshActiveAdsAndSync()
              }
              // Zero permanent notification banner while app is in foreground.
              runCatching { context.stopService(Intent(context, CardinalSyncService::class.java)) }
            }
            Lifecycle.Event.ON_PAUSE -> {
              mainViewModel.setForeground(false)
              val hostActivity = context as? android.app.Activity
              val isRealBackgroundTransition =
                hostActivity == null || (!hostActivity.isChangingConfigurations && !hostActivity.isFinishing)
              if (
                isRealBackgroundTransition &&
                  backgroundSyncEnabled &&
                  isAuthenticated &&
                  !syncEngine.isForeground.value &&
                  CardinalNotificationHelper.hasNotificationPermission(context)
              ) {
                runCatching {
                  ContextCompat.startForegroundService(
                    context,
                    Intent(context, CardinalSyncService::class.java),
                  )
                }.onFailure { err ->
                  android.util.Log.w("MainActivity", "Skipped background sync FGS start: ${err.message}")
                }
              }
            }
            Lifecycle.Event.ON_STOP -> {
              // NEVER call startForegroundService in ON_STOP — on Android 14+/One UI 6.1 the app is
              // already backgrounded and starting a dataSync FGS here triggers crash loops.
              mainViewModel.setForeground(false)
            }
            else -> Unit
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      val onMarkHeavyAvatar =
        remember(mainViewModel) { { url: String -> mainViewModel.markHeavyAvatarDownloaded(url) } }
      CompositionLocalProvider(
        LocalDownloadedHeavyAvatars provides downloadedHeavyAvatars,
        LocalOnMarkHeavyAvatarDownloaded provides onMarkHeavyAvatar,
      ) {
        CardinalTheme(themeMode = themeMode) {
          when (authState) {
            is AuthSessionState.Loading -> CardinalBootSplashSurface()
            is AuthSessionState.Unauthenticated -> AuthScreen(viewModel = authViewModel)
            is AuthSessionState.Authenticated -> {
              CardinalMainNav(
                repo = repository,
                syncEngine = syncEngine,
                mainViewModel = mainViewModel,
                deepLink = pendingDeepLink.value,
                onConsumeDeepLink = { pendingDeepLink.value = null },
              )
            }
          }

          // Global User Profile Preview Dialog
          var pendingPreviewCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
          val previewCallPermLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
              val hasAudio =
                results[Manifest.permission.RECORD_AUDIO] == true ||
                  ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
              if (hasAudio) {
                pendingPreviewCallAction?.invoke()
              } else {
                Toast.makeText(context, "برای برقراری تماس دسترسی به میکروفون لازم است.", Toast.LENGTH_SHORT).show()
              }
              pendingPreviewCallAction = null
            }
          val launchPreviewCall: (Boolean, () -> Unit) -> Unit = { needVideo, action ->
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
              pendingPreviewCallAction = action
              val perms =
                if (needVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                else arrayOf(Manifest.permission.RECORD_AUDIO)
              previewCallPermLauncher.launch(perms)
            }
          }
          val profilePreview by mainViewModel.userProfilePreviewFlow.collectAsStateWithLifecycle()
          val currentUserForPreview by mainViewModel.currentUserFlow.collectAsStateWithLifecycle()
          val currentProfilePreview = profilePreview
          if (currentProfilePreview != null) {
            val previewChatId = currentProfilePreview.existingChatId ?: 0L
            val previewUser = currentProfilePreview.user
            val isPreviewBot =
              previewUser.isSupportBot || previewUser.username.equals("support", ignoreCase = true)
            val canCallFromPreview =
              previewChatId > 0L && !isPreviewBot && previewUser.id != currentUserForPreview?.id
            UserProfilePreviewDialog(
              preview = currentProfilePreview,
              onDismiss = { mainViewModel.dismissUserProfilePreview() },
              onSendMessage = {
                mainViewModel.dismissUserProfilePreview()
                val existing = currentProfilePreview.existingChatId
                if (existing != null && existing > 0L && currentProfilePreview.existingChatHasMessages) {
                  pendingDeepLink.value = "open_chat:$existing"
                } else {
                  pendingDeepLink.value = "open_pending_peer:${currentProfilePreview.user.id}"
                }
              },
              onStartVoiceCall =
                if (canCallFromPreview) {
                  {
                    mainViewModel.dismissUserProfilePreview()
                    launchPreviewCall(false) {
                      app.callManager.startCall(
                        chatId = previewChatId,
                        chatTitle = previewUser.fullName,
                        chatType = "private",
                        chatAvatarUrl = previewUser.avatarUrl,
                        callType = "voice",
                      )
                    }
                  }
                } else null,
              onStartVideoCall =
                if (canCallFromPreview) {
                  {
                    mainViewModel.dismissUserProfilePreview()
                    launchPreviewCall(true) {
                      app.callManager.startCall(
                        chatId = previewChatId,
                        chatTitle = previewUser.fullName,
                        chatType = "private",
                        chatAvatarUrl = previewUser.avatarUrl,
                        callType = "video",
                      )
                    }
                  }
                } else null,
            )
          }

          // Global Invite Modal State (Loading / Preview / 404-405 Fallback Join / Error)
          val inviteModal by mainViewModel.inviteModalState.collectAsStateWithLifecycle()
          when {
            inviteModal.isLoading -> {
              CardinalAlertDialog(
                onDismissRequest = { mainViewModel.dismissInviteModal() },
                title = { Text("لینک دعوت", fontWeight = FontWeight.Bold) },
                text = {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                  ) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    Text(
                      text = "در حال دریافت اطلاعات لینک دعوت...",
                      style = MaterialTheme.typography.bodyMedium,
                    )
                  }
                },
                confirmButton = {
                  TextButton(onClick = { mainViewModel.dismissInviteModal() }) {
                    Text("انصراف")
                  }
                },
              )
            }
            inviteModal.preview != null -> {
              val invitePreview = inviteModal.preview
              if (invitePreview != null) {
                InvitePreviewDialog(
                  preview = invitePreview,
                  onDismiss = { mainViewModel.dismissInviteModal() },
                  onJoin = {
                    val code = invitePreview.inviteCode.orEmpty()
                    if (code.isNotBlank()) {
                      mainViewModel.joinFromInvitePreview(code) { chatId ->
                        pendingDeepLink.value = "open_chat:$chatId"
                      }
                    } else if (invitePreview.chat != null) {
                      mainViewModel.dismissInviteModal()
                      pendingDeepLink.value = "open_chat:${invitePreview.chat.id}"
                    }
                  },
                  onOpenExisting = { chatId ->
                    mainViewModel.dismissInviteModal()
                    pendingDeepLink.value = "open_chat:$chatId"
                  },
                )
              }
            }
            inviteModal.fallbackJoinCode != null -> {
              val code = inviteModal.fallbackJoinCode
              if (code != null) {
                CardinalAlertDialog(
                onDismissRequest = { mainViewModel.dismissInviteModal() },
                title = {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.GroupAdd,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(22.dp),
                    )
                    Text("عضویت با لینک دعوت", fontWeight = FontWeight.Bold)
                  }
                },
                text = {
                  Text(
                    text = "سرور پیش‌نمایش این لینک دعوت را پشتیبانی نمی‌کند. آیا مایل هستید مستقیماً به این گفت‌وگو بپیوندید؟",
                    style = MaterialTheme.typography.bodyMedium,
                  )
                },
                confirmButton = {
                  Button(
                    onClick = {
                      mainViewModel.confirmFallbackJoin(code) { chatId ->
                        pendingDeepLink.value = "open_chat:$chatId"
                      }
                    },
                    modifier = Modifier.testTag("invite_fallback_join_btn"),
                  ) {
                    Text("عضویت")
                  }
                },
                dismissButton = {
                  TextButton(onClick = { mainViewModel.dismissInviteModal() }) {
                    Text("انصراف")
                  }
                },
              )
              }
            }
            inviteModal.errorMessage != null -> {
              val retryCode = inviteModal.errorCode
              CardinalAlertDialog(
                onDismissRequest = { mainViewModel.dismissInviteModal() },
                title = {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.ErrorOutline,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(22.dp),
                    )
                    Text("خطا در لینک دعوت", fontWeight = FontWeight.Bold)
                  }
                },
                text = {
                  Text(
                    text = inviteModal.errorMessage ?: "لینک دعوت نامعتبر است.",
                    style = MaterialTheme.typography.bodyMedium,
                  )
                },
                confirmButton = {
                  if (!retryCode.isNullOrBlank()) {
                    Button(
                      onClick = {
                        mainViewModel.openInvitePreview(retryCode) { chatId ->
                          pendingDeepLink.value = "open_chat:$chatId"
                        }
                      },
                      modifier = Modifier.testTag("invite_error_retry_btn"),
                    ) {
                      Text("تلاش مجدد")
                    }
                  } else {
                    TextButton(onClick = { mainViewModel.dismissInviteModal() }) {
                      Text("بستن")
                    }
                  }
                },
                dismissButton = {
                  if (!retryCode.isNullOrBlank()) {
                    TextButton(onClick = { mainViewModel.dismissInviteModal() }) {
                      Text("بستن")
                    }
                  }
                },
              )
            }
          }

          // Global @username Resolve Preview Dialog
          val resolveModal by mainViewModel.resolveModalStateFlow.collectAsStateWithLifecycle()
          val resolved = resolveModal.resolvedEntity
          val jumpPostId = resolveModal.resolvedJumpPostId
          if (resolved != null) {
            ResolveResultDialog(
              resolved = resolved,
              onDismiss = { mainViewModel.dismissResolvedEntity() },
              onOpenPendingPeer = { userId ->
                mainViewModel.dismissResolvedEntity()
                pendingDeepLink.value = "open_pending_peer:$userId"
              },
              onJoinPublicChat = { chatId ->
                mainViewModel.dismissResolvedEntity()
                pendingDeepLink.value =
                  if (jumpPostId != null && jumpPostId > 0L) "open_preview_jump:$chatId:$jumpPostId"
                  else "open_preview:$chatId"
              },
              onNavigateToChat = { chatId ->
                mainViewModel.dismissResolvedEntity()
                pendingDeepLink.value =
                  if (jumpPostId != null && jumpPostId > 0L) "open_chat_jump:$chatId:$jumpPostId"
                  else "open_chat:$chatId"
              },
            )
          }

          // Global Invalid / Not Found @username Dialog
          val resolveError = resolveModal.resolveErrorMessage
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

          // Global Pure P2P WebRTC Call Overlays & Mini Bar (isolated from NavHost recomposition)
          GlobalCallOverlayHost(app = app)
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
      val jumpMsgId = intent.getLongExtra(CardinalNotificationHelper.EXTRA_JUMP_MESSAGE_ID, -1L)
      pendingDeepLink.value =
        if (jumpMsgId > 0L) "open_chat_jump:$openChatId:$jumpMsgId"
        else "open_chat:$openChatId"
      intent.removeExtra(CardinalNotificationHelper.EXTRA_OPEN_CHAT_ID)
      intent.removeExtra(CardinalNotificationHelper.EXTRA_JUMP_MESSAGE_ID)
      return
    }
    val dataStr = intent.data?.toString()
    if (!dataStr.isNullOrBlank()) {
      pendingDeepLink.value = dataStr
      intent.data = null
    }
  }
}

private class PopTransitionFlag(var skip: Boolean = false)

@Composable
private fun GlobalCallOverlayHost(app: CardinalApplication) {
  val needed by app.callOverlayNeededFlow.collectAsStateWithLifecycle()
  if (!needed) return
  val context = LocalContext.current
  val callManager = remember(app) { app.callManager }
  val callState by callManager.state.collectAsStateWithLifecycle()
  var pendingAnswerWithVideo by remember { mutableStateOf<Boolean?>(null) }
  val callPermLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
      callManager.answerIncomingCall(withVideo = pendingAnswerWithVideo)
      pendingAnswerWithVideo = null
    }
  LaunchedEffect(callState.errorMessage) {
    val err = callState.errorMessage
    if (!err.isNullOrBlank()) {
      Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
      callManager.clearError()
    }
  }
  if (callState.hasIncoming) {
    IncomingCallOverlay(
      callState = callState,
      onAcceptAudio = {
        pendingAnswerWithVideo = false
        callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
      },
      onAcceptVideo = {
        pendingAnswerWithVideo = true
        callPermLauncher.launch(
          arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        )
      },
      onDecline = { callManager.declineIncomingCall() },
    )
  } else if (callState.isInCall && !callState.isMinimized) {
    val remoteTrackGetter = remember(callManager) {
      { uid: Long -> callManager.getRemoteVideoTrack(uid) }
    }
    ActiveCallScreen(
      callState = callState,
      eglBaseContext = callManager.getEglBaseContext(),
      localVideoTrack =
        if (callState.localVideoTrackVersion >= 0) callManager.getLocalVideoTrack() else null,
      getRemoteVideoTrack = remoteTrackGetter,
      firstRemoteVideoTrack =
        if (callState.remoteVideoTracksVersion >= 0) callManager.getFirstRemoteVideoTrack()
        else null,
      onMinimize = { callManager.setMinimized(true) },
      onToggleMute = { callManager.toggleMute() },
      onToggleVideo = { callManager.toggleVideo() },
      onSwitchCamera = { callManager.switchCamera() },
      onToggleSpeaker = { callManager.toggleSpeaker() },
      onToggleHandRaise = { callManager.toggleHandRaise() },
      onAllowSpeak = { uid, allow -> callManager.setParticipantCanSpeak(uid, allow) },
      onKickParticipant = { uid -> callManager.kickParticipant(uid) },
      onHangup = { endForAll -> callManager.leaveCall(endForAll = endForAll) },
      durationSecFlow = callManager.durationSec,
    )
  } else if (callState.isInCall && callState.isMinimized) {
    Box(
      modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 6.dp),
      contentAlignment = Alignment.TopCenter,
    ) {
      MiniCallBar(
        callState = callState,
        onExpand = { callManager.setMinimized(false) },
        onToggleMute = { callManager.toggleMute() },
        onHangup = { callManager.leaveCall(endForAll = false) },
        durationSecFlow = callManager.durationSec,
      )
    }
  }
}

@Composable
private fun CardinalMainNav(
  repo: CardinalRepository,
  syncEngine: CardinalSyncEngine,
  mainViewModel: MainViewModel,
  deepLink: String?,
  onConsumeDeepLink: () -> Unit,
) {
  val navController = rememberNavController()
  val context = LocalContext.current
  val popTransitionFlag = remember { PopTransitionFlag() }

  LaunchedEffect(deepLink) {
    if (!deepLink.isNullOrBlank()) {
      when {
        deepLink.startsWith("open_chat_jump:") -> {
          val parts = deepLink.removePrefix("open_chat_jump:").split(':')
          val id = parts.getOrNull(0)?.toLongOrNull()
          val postId = parts.getOrNull(1)?.toLongOrNull() ?: 0L
          if (id != null && id > 0L) {
            navController.navigate("chat/$id?jumpTo=$postId") { launchSingleTop = true }
          }
        }
        deepLink.startsWith("open_preview_jump:") -> {
          val parts = deepLink.removePrefix("open_preview_jump:").split(':')
          val id = parts.getOrNull(0)?.toLongOrNull()
          val postId = parts.getOrNull(1)?.toLongOrNull() ?: 0L
          if (id != null && id > 0L) {
            navController.navigate("chat/$id?jumpTo=$postId&isPreview=true") { launchSingleTop = true }
          }
        }
        deepLink.startsWith("open_chat:") -> {
          val id = deepLink.removePrefix("open_chat:").toLongOrNull()
          if (id != null && id > 0L) {
            navController.navigate("chat/$id") { launchSingleTop = true }
          }
        }
        deepLink.startsWith("open_pending_peer:") -> {
          val peerId = deepLink.removePrefix("open_pending_peer:").toLongOrNull()
          if (peerId != null && peerId > 0L) {
            navController.navigate("chat/0?pendingPeerId=$peerId") { launchSingleTop = true }
          }
        }
        deepLink.startsWith("open_preview:") -> {
          val id = deepLink.removePrefix("open_preview:").toLongOrNull()
          if (id != null && id > 0L) {
            navController.navigate("chat/$id?isPreview=true") { launchSingleTop = true }
          }
        }
        else -> {
          when (val target = AdTargetParser.parseRawUrl(deepLink)) {
            is ParsedTarget.Invite ->
              mainViewModel.openInvitePreview(
                code = target.code,
                onAlreadyMember = { chatId ->
                  val jumpSuffix = if (target.postId > 0L) "?jumpTo=${target.postId}" else ""
                  navController.navigate("chat/$chatId$jumpSuffix") { launchSingleTop = true }
                },
                aroundId = target.postId.takeIf { it > 0L },
              )
            is ParsedTarget.Mention -> {
              mainViewModel.resolveUsername(target.handle, target.postId) { chatId, pId, isPreview ->
                val route =
                  if (isPreview) "chat/$chatId?jumpTo=$pId&isPreview=true"
                  else "chat/$chatId?jumpTo=$pId"
                navController.navigate(route) { launchSingleTop = true }
              }
            }
            is ParsedTarget.External -> {
              runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target.url))) }
            }
            null -> Unit
          }
        }
      }
      onConsumeDeepLink()
    }
  }

  NavHost(
    navController = navController,
    startDestination = "home",
    enterTransition = {
      if (CardinalApplication.effectiveLowRam) {
        EnterTransition.None
      } else {
        slideIntoContainer(
          towards = AnimatedContentTransitionScope.SlideDirection.Start,
          animationSpec = tween(110, easing = FastOutSlowInEasing),
        )
      }
    },
    exitTransition = {
      if (CardinalApplication.effectiveLowRam) {
        ExitTransition.None
      } else {
        slideOutOfContainer(
          towards = AnimatedContentTransitionScope.SlideDirection.Start,
          animationSpec = tween(110, easing = FastOutSlowInEasing),
          targetOffset = { it / 4 },
        )
      }
    },
    popEnterTransition = {
      if (popTransitionFlag.skip || CardinalApplication.effectiveLowRam) {
        EnterTransition.None
      } else {
        slideIntoContainer(
          towards = AnimatedContentTransitionScope.SlideDirection.End,
          animationSpec = tween(110, easing = FastOutSlowInEasing),
          initialOffset = { it / 4 },
        )
      }
    },
    popExitTransition = {
      if (popTransitionFlag.skip || CardinalApplication.effectiveLowRam) {
        ExitTransition.None
      } else {
        slideOutOfContainer(
          towards = AnimatedContentTransitionScope.SlideDirection.End,
          animationSpec = tween(110, easing = FastOutSlowInEasing),
        )
      }
    },
  ) {
    composable("home") {
      HomeScreen(
        viewModel = mainViewModel,
        onOpenChat = { chatId ->
          popTransitionFlag.skip = false
          navController.navigate("chat/$chatId") { launchSingleTop = true }
        },
        onOpenSearch = { navController.navigate("search") { launchSingleTop = true } },
        onOpenContacts = { navController.navigate("contacts") { launchSingleTop = true } },
        onOpenSettings = { navController.navigate("settings") { launchSingleTop = true } },
        onOpenStarred = { navController.navigate("starred") { launchSingleTop = true } },
        onOpenAnimeHome = { navController.navigate("red_home_hub") { launchSingleTop = true } },
        onPreviewChat = { chatId ->
          popTransitionFlag.skip = false
          navController.navigate("chat/$chatId?isPreview=true") { launchSingleTop = true }
        },
      )
    }

    composable("starred") {
      val currentUser by mainViewModel.currentUserFlow.collectAsStateWithLifecycle()
      val meBadges by mainViewModel.meBadgesFlow.collectAsStateWithLifecycle()
      val hasVip = currentUser?.hasVipOrOfficialBadge() == true ||
        meBadges?.hasVipOrOfficialBadge() == true
      StarredMessagesScreen(
        repo = repo,
        hasVipAccess = hasVip,
        onBack = { navController.popBackStack() },
        onOpenMessage = { chatId, messageId ->
          popTransitionFlag.skip = false
          navController.navigate("chat/$chatId?jumpTo=$messageId") { launchSingleTop = true }
        },
      )
    }

    composable(
      route = "chat/{chatId}?jumpTo={jumpTo}&isPreview={isPreview}&pendingPeerId={pendingPeerId}",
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
        navArgument("pendingPeerId") {
          type = NavType.LongType
          defaultValue = 0L
        },
      ),
    ) { backStackEntry ->
      val chatId = backStackEntry.arguments?.getLong("chatId") ?: return@composable
      val jumpTo = backStackEntry.arguments?.getLong("jumpTo") ?: 0L
      val isPreview = backStackEntry.arguments?.getBoolean("isPreview") ?: false
      val pendingPeerId = backStackEntry.arguments?.getLong("pendingPeerId") ?: 0L
      val initialChat =
        remember(chatId, isPreview) {
          if (!isPreview && chatId > 0L) mainViewModel.chatsFlow.value.firstOrNull { it.id == chatId }
          else null
        }
      val chatViewModel: ChatViewModel =
        viewModel(
          key = "chat_${chatId}_${isPreview}_${pendingPeerId}_$jumpTo",
          factory =
            ChatViewModel.Factory(
              chatId = chatId,
              repo = repo,
              isPreview = isPreview,
              initialJumpMessageId = jumpTo.takeIf { it > 0L },
              pendingPeerId = pendingPeerId,
              syncEngine = syncEngine,
              initialChat = initialChat,
            ),
        )
      ChatDetailScreen(
        chatId = chatId,
        viewModel = chatViewModel,
        mainViewModel = mainViewModel,
        initialJumpMessageId = jumpTo.takeIf { it > 0L },
        onBack = {
          popTransitionFlag.skip = false
          navController.popBackStack()
        },
        onSwipeBackExit = {
          popTransitionFlag.skip = true
          navController.popBackStack()
        },
        onOpenChatInfo = { id, chatType ->
          navController.navigate("chatInfo/$id?chatType=$chatType") { launchSingleTop = true }
        },
        onOpenChat = { id -> navController.navigate("chat/$id") { launchSingleTop = true } },
        onOpenChatAtMessage = { id, jumpTo, isPreviewTarget ->
          val route =
            if (jumpTo > 0L) "chat/$id?jumpTo=$jumpTo&isPreview=$isPreviewTarget"
            else "chat/$id?isPreview=$isPreviewTarget"
          navController.navigate(route) { launchSingleTop = true }
        },
        onOpenAnimeHome = {
          navController.navigate("anime_home") { launchSingleTop = true }
        },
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
          popTransitionFlag.skip = false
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
        onOpenAnimeHome = { navController.navigate("red_home_hub") { launchSingleTop = true } },
      )
    }

    composable("red_home_hub") {
      com.example.ui.screens.HomeHubSelectorScreen(
        repo = repo,
        mainViewModel = mainViewModel,
        onBack = { navController.popBackStack() },
        onOpenAiHub = { navController.navigate("ai_hub") { launchSingleTop = true } },
        onOpenAnimeHome = { navController.navigate("anime_home") { launchSingleTop = true } },
      )
    }

    composable("ai_hub") {
      val app = LocalContext.current.applicationContext as CardinalApplication
      val currentUser by mainViewModel.currentUserFlow.collectAsStateWithLifecycle()
      val meBadges by mainViewModel.meBadgesFlow.collectAsStateWithLifecycle()
      val initialRedActive =
        Formatters.isRedBadgeActive(
          (currentUser?.isPremiumRed == true) ||
            (currentUser?.canAccessAnimeHome == true) ||
            (meBadges?.isPremiumRed == true) ||
            (meBadges?.canAccessAnimeHome == true),
          meBadges?.redBadgeExpiresAt ?: currentUser?.redBadgeExpiresAt,
        )
      val initialDays =
        Formatters.formatRemainingDays(meBadges?.redBadgeExpiresAt ?: currentUser?.redBadgeExpiresAt) ?: 0
      val aiVm: com.example.ai.ui.HushyarAiViewModel =
        viewModel(
          factory = com.example.ai.ui.HushyarAiViewModel.Factory(
            cardinalRepo = repo,
            aiRepo = app.hushyarAiRepository,
            initialHasRedBadge = initialRedActive,
            initialRedBadgeDays = initialDays,
          ),
        )
      com.example.ai.ui.HushyarAiScreen(
        viewModel = aiVm,
        onExitToHome = { navController.popBackStack() },
      )
    }

    composable("anime_home") {
      val animeVm: com.example.ui.viewmodel.AnimeHubViewModel =
        viewModel(factory = com.example.ui.viewmodel.AnimeHubViewModel.Factory(repo))
      val currentChats by mainViewModel.chatsFlow.collectAsStateWithLifecycle()
      com.example.ui.screens.AnimeHomeScreen(
        viewModel = animeVm,
        repo = repo,
        initialChats = currentChats,
        onBack = { navController.popBackStack() },
      )
    }
  }
}

@Composable
private fun CardinalBootSplashSurface() {
  val extColors = LocalCardinalColors.current
  Box(
    modifier = Modifier.fillMaxSize().background(extColors.listBackground),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = R.drawable.cardinal_icon_fg_1797603676319),
        contentDescription = "کاردینال",
        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)),
      )
      CircularProgressIndicator(
        color = extColors.accent,
        strokeWidth = 2.5.dp,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun UserProfilePreviewDialog(
  preview: UserProfilePreviewState,
  onDismiss: () -> Unit,
  onSendMessage: () -> Unit,
  onStartVoiceCall: (() -> Unit)? = null,
  onStartVideoCall: (() -> Unit)? = null,
) {
  val extColors = LocalCardinalColors.current
  val dialogBg = if (extColors.isDark) Color(0xFF1C2130) else Color.White
  @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
  val haptic = LocalHapticFeedback.current
  val context = LocalContext.current
  val u = preview.user
  val isBot = u.isSupportBot || u.username.equals("support", ignoreCase = true)
  val yellowActive = Formatters.isYellowBadgeActive(u.isPremiumYellow, u.yellowBadgeExpiresAt)
  val redActive = Formatters.isRedBadgeActive(u.isPremiumRed || u.canAccessAnimeHome, u.redBadgeExpiresAt)
  val statusEmoji =
    if (u.hasVipOrOfficialBadge()) u.statusEmoji?.takeIf { it.isNotBlank() } else null
  var zoomedAvatarUrl by remember { mutableStateOf<String?>(null) }
  var copiedHandle by remember(u.id) { mutableStateOf(false) }

  LaunchedEffect(copiedHandle) {
    if (copiedHandle) {
      delay(1500L)
      copiedHandle = false
    }
  }

  val activeZoomUrl = zoomedAvatarUrl
  if (!activeZoomUrl.isNullOrBlank()) {
    AvatarLightboxDialog(
      imageUrl = activeZoomUrl,
      title = u.fullName,
      onDismiss = { zoomedAvatarUrl = null },
    )
  }

  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = null,
    text = {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardinalAvatar(
          title = u.fullName,
          avatarUrl = u.avatarUrl,
          avatarColor = u.avatarColor,
          avatarIsHeavy = u.avatarIsHeavy,
          isOnline = u.isOnline,
          onlineBorderColor = dialogBg,
          isSupportBot = isBot,
          ringStyle = resolveAvatarRingStyle(u.isVerifiedBlue || isBot, yellowActive, isSupportBot = isBot),
          size = 76.dp,
          onClick = if (!u.avatarUrl.isNullOrBlank()) ({ zoomedAvatarUrl = u.avatarUrl }) else null,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
          Text(
            text = u.fullName,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
          )
          VerifiedBadgesRow(u.isVerifiedBlue || isBot, yellowActive, badgeSize = 17.dp, isPremiumRed = redActive)
          if (statusEmoji != null) {
            Text(text = statusEmoji, fontSize = 17.sp)
          }
          if (isBot) OfficialBotBadge()
        }

        if (!u.username.isNullOrBlank()) {
          val formattedHandle = Formatters.formatHandle(u.username)
          Surface(
            onClick = {
              clipboard.setText(AnnotatedString(formattedHandle))
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              copiedHandle = true
              Toast.makeText(context, "آیدی $formattedHandle کپی شد", Toast.LENGTH_SHORT).show()
            },
            color = extColors.accentSoft,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag("profile_preview_copy_username"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
              Text(
                text = formattedHandle,
                style = MaterialTheme.typography.labelMedium,
                color = extColors.accentText,
              )
              Icon(
                imageVector = if (copiedHandle) Icons.Default.Check else Icons.Outlined.ContentCopy,
                contentDescription = "کپی آیدی",
                tint = if (copiedHandle) OnlineEmerald else extColors.accentText,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }

        val presenceText =
          when {
            isBot -> "ربات رسمی پشتیبانی کاردینال"
            u.isOnline -> "آنلاین"
            u.lastSeenHidden -> "آخرین بازدید اخیراً"
            !u.lastSeenAt.isNullOrBlank() -> "آخرین بازدید: ${Formatters.formatShortDateTime(u.lastSeenAt)}"
            else -> null
          }
        if (presenceText != null) {
          Text(
            text = presenceText,
            style = MaterialTheme.typography.bodySmall,
            color = if (u.isOnline) OnlineEmerald else extColors.textSecondary,
          )
        }

        if (!u.bio.isNullOrBlank()) {
          Surface(
            color = extColors.groupedBackground.copy(alpha = 0.72f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          ) {
            Text(
              text = u.bio,
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textPrimary,
              textAlign = TextAlign.Start,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        if (!u.phone.isNullOrBlank()) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(extColors.groupedBackground.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Phone,
              contentDescription = null,
              tint = OnlineEmerald,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = Formatters.formatPhone(u.phone),
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textPrimary,
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Button(
          onClick = onSendMessage,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_preview_send_msg"),
        ) {
          Icon(
            imageVector = Icons.Default.ChatBubbleOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("ارسال پیام")
        }
        if (onStartVoiceCall != null || onStartVideoCall != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (onStartVoiceCall != null) {
              FilledTonalButton(
                onClick = onStartVoiceCall,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_preview_voice_call_btn"),
              ) {
                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تماس صوتی", maxLines = 1)
              }
            }
            if (onStartVideoCall != null) {
              FilledTonalButton(
                onClick = onStartVideoCall,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("profile_preview_video_call_btn"),
              ) {
                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تماس تصویری", maxLines = 1)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("بستن") }
    },
  )
}

@Composable
private fun InvitePreviewDialog(
  preview: PublicChatPreviewResponseDto,
  onDismiss: () -> Unit,
  onJoin: () -> Unit,
  onOpenExisting: (Long) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val chat = preview.chat
  val title = chat?.title ?: "گفت‌وگوی خصوصی"
  val desc = chat?.description
  val members = chat?.memberCount ?: 0
  val isChannel = chat?.type == "channel"

  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.GroupAdd,
          contentDescription = null,
          tint = extColors.accentText,
          modifier = Modifier.size(22.dp),
        )
        Text(
          text = if (isChannel) "دعوت به کانال" else "دعوت به گروه",
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardinalAvatar(
          title = title,
          avatarUrl = chat?.avatarUrl,
          avatarColor = chat?.avatarColor,
          avatarIsHeavy = chat?.avatarIsHeavy ?: false,
          ringStyle = resolveAvatarRingStyle(chat?.isVerifiedBlue ?: false, chat?.isPremiumYellow ?: false),
          size = 72.dp,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          VerifiedBadgesRow(chat?.isVerifiedBlue ?: false, chat?.isPremiumYellow ?: false)
        }
        Text(
          text = "${Formatters.formatInt(members)} ${if (isChannel) "مشترک" else "عضو"}",
          style = MaterialTheme.typography.bodySmall,
          color = extColors.textSecondary,
        )
        if (!desc.isNullOrBlank()) {
          Text(
            text = desc,
            style = MaterialTheme.typography.bodySmall,
            color = extColors.textPrimary.copy(alpha = 0.88f),
            textAlign = TextAlign.Center,
          )
        }
      }
    },
    confirmButton = {
      if (preview.isMember && chat != null) {
        Button(
          onClick = { onOpenExisting(chat.id) },
          modifier = Modifier.testTag("invite_preview_open_btn"),
        ) {
          Text(if (isChannel) "مشاهده کانال" else "مشاهده گروه")
        }
      } else {
        Button(
          onClick = onJoin,
          modifier = Modifier.testTag("invite_preview_join_btn"),
        ) {
          Text(if (isChannel) "عضویت در کانال" else "عضویت در گروه")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("انصراف") }
    },
  )
}

@Composable
private fun ResolveResultDialog(
  resolved: ResolveResponseDto,
  onDismiss: () -> Unit,
  onOpenPendingPeer: (Long) -> Unit,
  onJoinPublicChat: (Long) -> Unit,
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
          val redActive = Formatters.isRedBadgeActive(u.isPremiumRed || u.canAccessAnimeHome, u.redBadgeExpiresAt)
          CardinalAvatar(
            title = u.fullName,
            avatarUrl = u.avatarUrl,
            avatarColor = u.avatarColor,
            avatarIsHeavy = u.avatarIsHeavy,
            isSupportBot = isBot,
            ringStyle = resolveAvatarRingStyle(u.isVerifiedBlue || isBot, yellowActive, isSupportBot = isBot),
            size = 72.dp,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(u.fullName, style = MaterialTheme.typography.titleMedium)
            VerifiedBadgesRow(u.isVerifiedBlue || isBot, yellowActive, isPremiumRed = redActive)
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
            if (existing != null && existing > 0L && (resolved.existingChatHasMessages || resolved.isSelf)) {
              onNavigateToChat(existing)
            } else {
              onOpenPendingPeer(resolved.user.id)
            }
          }
        ) {
          Text(if (resolved.isSelf) "پیام‌های ذخیره‌شده" else "ارسال پیام")
        }
      } else if (resolved.isMember && resolved.chat != null) {
        Button(onClick = { onNavigateToChat(resolved.chat.id) }) { Text("باز کردن گفت‌وگو") }
      } else if (resolved.chatPreview != null && !resolved.isBanned) {
        val isChannel = resolved.chatPreview.type == "channel" || resolved.entityType == "channel"
        Button(onClick = { onJoinPublicChat(resolved.chatPreview.id) }) {
          Text(if (isChannel) "مشاهده کانال" else "مشاهده گروه")
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("بستن") } },
  )
}
