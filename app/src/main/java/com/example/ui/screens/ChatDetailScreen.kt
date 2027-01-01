package com.example.ui.screens

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.CardinalApplication
import com.example.data.local.DownloadPreferences
import com.example.data.media.BlurredThumbBitmapCache
import com.example.data.media.DownloadState
import com.example.data.media.DownloadedFileRecord
import com.example.data.media.GifItem
import com.example.data.media.MediaAspectRatioCache
import com.example.data.media.RecordedVoiceFile
import com.example.data.media.VoiceRecorderManager
import com.example.data.media.VoiceStopResult
import com.example.data.media.computeTelegramMediaBoxSize
import com.example.data.model.BadgeStatusDto
import com.example.data.model.CardinalConstants
import com.example.data.model.ChatDto
import com.example.data.model.MessageDto
import com.example.data.model.ReactionDto
import com.example.ui.components.CardinalAndroidTextToolbar
import com.example.ui.components.TelegramStyleAttachSheet
import com.example.ui.components.TextFormatMenuItem
import com.example.ui.components.VoiceRecordingComposerBar
import com.example.ui.components.rememberEffectiveImeOnlyBottomPx
import com.example.ui.viewmodel.ChatBottomBadgesSlice
import com.example.ui.viewmodel.ChatHeaderLiveSlice
import com.example.ui.viewmodel.ChatMessagesLiveSlice
import com.example.data.model.UserDto
import com.example.data.model.canChangeChatSettings
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PendingMediaUploadState
import com.example.util.AdTargetParser
import com.example.util.Formatters
import com.example.util.GlassButtonParser
import com.example.util.ParsedTarget
import com.example.util.effectiveIsVerifiedBlue
import com.example.util.hasVipOrOfficialBadge
import com.example.util.isSavedChat
import com.example.util.isSupportBotChat
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private var secureChatWindowRefCount = 0

@OptIn(
  ExperimentalMaterial3Api::class,
  ExperimentalLayoutApi::class,
  ExperimentalFoundationApi::class,
  FlowPreview::class,
)
@Composable
fun ChatDetailScreen(
  chatId: Long,
  viewModel: ChatViewModel,
  mainViewModel: MainViewModel,
  onBack: () -> Unit,
  onSwipeBackExit: (() -> Unit)? = null,
  onOpenChatInfo: (Long, String) -> Unit,
  onOpenChat: (Long) -> Unit,
  onOpenChatAtMessage: ((chatId: Long, jumpTo: Long, isPreview: Boolean) -> Unit)? = null,
  onOpenAnimeHome: (() -> Unit)? = null,
  initialJumpMessageId: Long? = null,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val pendingUploads by viewModel.pendingMediaUploadsFlow.collectAsStateWithLifecycle()
  val effectiveChatId = state.activeChatId.takeIf { it > 0L } ?: chatId
  val mainState by remember(mainViewModel, effectiveChatId) {
    mainViewModel.observeChatMessagesLiveSlice(effectiveChatId)
  }.collectAsStateWithLifecycle(initialValue = mainViewModel.currentChatMessagesLiveSlice(effectiveChatId))
  val wallpaperKey by mainViewModel.wallpaper.collectAsStateWithLifecycle()
  val messageFontSize by mainViewModel.messageFontSize.collectAsStateWithLifecycle()
  val savedImeHeightPx by mainViewModel.imeHeightPx.collectAsStateWithLifecycle()
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current

  val chat = state.chat ?: mainState.chatForId
  val isSupportBot = chat?.isSupportBotChat() == true
  val isSaved = chat?.isSavedChat() == true
  val activeThemeKey = mainState.activeThemeKey ?: chat?.themeColor ?: "default"
  val activeThemeSpec = remember(activeThemeKey) { CardinalChatThemes.forKey(activeThemeKey) }
  val uniqueMessages =
    remember(state.messages) {
      val list = state.messages
      if (list.size <= 1) {
        list
      } else {
        val seen = HashSet<Long>(list.size * 2)
        var hasDup = false
        for (i in list.indices) {
          if (!seen.add(list[i].id)) {
            hasDup = true
            break
          }
        }
        if (hasDup) list.distinctBy { it.id } else list
      }
    }
  val listState =
    rememberLazyListState(
      prefetchStrategy =
        remember {
          LazyListPrefetchStrategy(
            nestedPrefetchItemCount = if (com.example.CardinalApplication.effectiveLowRam) 0 else 2
          )
        }
    )

  var showTopMenu by remember { mutableStateOf(false) }
  var showSearchBar by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var showAttachSheet by remember { mutableStateOf(false) }
  var showSpoilerDialog by remember { mutableStateOf(false) }
  var showContactPickerDialog by remember { mutableStateOf(false) }
  var showClearHistoryDialog by remember { mutableStateOf(false) }
  var showLeaveChatDialog by remember(chatId) { mutableStateOf(false) }
  var showThemeSheet by remember { mutableStateOf(false) }
  var showAutoDeleteDialog by remember { mutableStateOf(false) }
  var showScheduledSheet by remember { mutableStateOf(false) }
  var showSchedulePicker by remember { mutableStateOf(false) }
  var showCreatePollDialog by remember { mutableStateOf(false) }
  var showSeenBySheet by remember { mutableStateOf(false) }
  var showPollVotersDialog by remember { mutableStateOf(false) }
  var lockedSharedAnimeCard by remember { mutableStateOf<com.example.data.anime.SharedAnimeCard?>(null) }
  val topLevelRedBadgeActive =
    Formatters.isRedBadgeActive(
      (mainState.currentUser?.isPremiumRed == true) ||
        (mainState.currentUser?.canAccessAnimeHome == true) ||
        (mainState.meBadges?.isPremiumRed == true) ||
        (mainState.meBadges?.canAccessAnimeHome == true),
      mainState.meBadges?.redBadgeExpiresAt ?: mainState.currentUser?.redBadgeExpiresAt,
    )
  val latestTopLevelRedBadgeActive by rememberUpdatedState(topLevelRedBadgeActive)
  val latestOnOpenAnimeHome by rememberUpdatedState(onOpenAnimeHome)
  var selectedMessageForMenu by remember { mutableStateOf<MessageDto?>(null) }
  var singleDeleteTarget by remember(chatId) { mutableStateOf<MessageDto?>(null) }
  var forwardMessageIds by remember { mutableStateOf<List<Long>?>(null) }
  var reportTarget by remember { mutableStateOf<Pair<String, Long>?>(null) }
  var isSelectionMode by remember(chatId) { mutableStateOf(false) }
  var selectedMessageIds by remember(chatId) { mutableStateOf<Set<Long>>(emptySet()) }
  var highlightedMessageId by remember(chatId) { mutableStateOf<Long?>(null) }
  var pinDialogTarget by remember(chatId) { mutableStateOf<MessageDto?>(null) }
  var showBulkDeleteConfirm by remember(chatId) { mutableStateOf(false) }
  val draftTextRef = remember(chatId) { DraftTextRef() }
  var clearDraftSignal by remember(chatId) { mutableIntStateOf(0) }
  val isExitingRef = remember(chatId) { MutableBooleanRef(false) }
  var failedMessageActionTarget by remember(chatId) { mutableStateOf<MessageDto?>(null) }
  var searchMatchIndex by remember(chatId) { mutableIntStateOf(0) }
  var showPreviewInfoSheet by remember(chatId) { mutableStateOf(false) }

  val appForEmojiPrefs = remember(context) { context.applicationContext as CardinalApplication }
  val screenDownloadPrefs by appForEmojiPrefs.downloadPrefsState.collectAsStateWithLifecycle()
  val callManager = appForEmojiPrefs.callManager
  val activeCallSnapshot by
    remember(callManager, effectiveChatId) {
      callManager.state
        .map { s -> Triple(s.activeChatCalls[effectiveChatId], s.isInCall, s.callId) }
        .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = Triple(null, false, 0L))
  val activeCallHere = activeCallSnapshot.first
  val isCurrentlyInCall = activeCallSnapshot.second
  val currentCallId = activeCallSnapshot.third
  var pendingCallAction by remember { mutableStateOf<(() -> Unit)?>(null) }
  val callPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val hasAudio = results[Manifest.permission.RECORD_AUDIO] == true ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
      if (hasAudio) {
        pendingCallAction?.invoke()
      } else {
        Toast.makeText(context, "برای برقراری تماس دسترسی به میکروفون لازم است.", Toast.LENGTH_SHORT).show()
      }
      pendingCallAction = null
    }
  val savedEmojiTrayModeStr by
    appForEmojiPrefs.repository.prefs.emojiTrayModeFlow.collectAsStateWithLifecycle(
      initialValue = "emoji"
    )
  var preferredPanelMode by
    remember(savedEmojiTrayModeStr) {
      mutableStateOf(
        if (savedEmojiTrayModeStr == "gif") EmojiPanelMode.GIF else EmojiPanelMode.EMOJI
      )
    }
  val onPanelModeChange: (EmojiPanelMode) -> Unit =
    remember(scope, appForEmojiPrefs) {
      { nextMode ->
        preferredPanelMode = nextMode
        scope.launch {
          appForEmojiPrefs.repository.prefs.setEmojiTrayMode(
            if (nextMode == EmojiPanelMode.GIF) "gif" else "emoji"
          )
        }
      }
    }
  var trayMode by remember(chatId) { mutableStateOf(InputTrayMode.NONE) }
  var holdingHeightForImeOpen by remember(chatId) { mutableStateOf(false) }
  var showSendOptionsMenu by remember(chatId) { mutableStateOf(false) }
  val composerFocusRequester = remember { FocusRequester() }

  LaunchedEffect(chatId) {
    showSearchBar = false
    searchQuery = ""
    searchMatchIndex = 0
    trayMode = InputTrayMode.NONE
    holdingHeightForImeOpen = false
    showSendOptionsMenu = false
  }

  BackHandler(enabled = trayMode == InputTrayMode.EMOJI) {
    trayMode = InputTrayMode.NONE
    holdingHeightForImeOpen = false
  }

  BackHandler(enabled = showSearchBar) {
    showSearchBar = false
    searchQuery = ""
    viewModel.clearSearch()
  }

  val keyboardControllerForReply = LocalSoftwareKeyboardController.current
  LaunchedEffect(state.replyTo?.id) {
    if (state.replyTo != null && !state.isPreview && !isSupportBot) {
      if (trayMode == InputTrayMode.EMOJI) {
        holdingHeightForImeOpen = true
      }
      trayMode = InputTrayMode.KEYBOARD
      composerFocusRequester.requestFocus()
      keyboardControllerForReply?.show()
    }
  }

  val searchMatches = state.searchResults.orEmpty()
  LaunchedEffect(state.searchResults) {
    val matches = state.searchResults
    if (!matches.isNullOrEmpty()) {
      searchMatchIndex = 0
      val firstId = matches.first().id
      viewModel.jumpToMessage(firstId) { foundId ->
        val idx = uniqueMessages.indexOfFirst { it.id == foundId }
        if (idx >= 0) {
          scope.launch {
            listState.scrollToItem(idx)
            highlightedMessageId = foundId
          }
        }
      }
    } else {
      searchMatchIndex = 0
    }
  }

  fun jumpToSearchMatch(nextIndex: Int) {
    if (searchMatches.isEmpty()) return
    val wrapped = ((nextIndex % searchMatches.size) + searchMatches.size) % searchMatches.size
    searchMatchIndex = wrapped
    val targetId = searchMatches[wrapped].id
    viewModel.jumpToMessage(targetId) { foundId ->
      val idx = uniqueMessages.indexOfFirst { it.id == foundId }
      if (idx >= 0) {
        scope.launch {
          listState.scrollToItem(idx)
          highlightedMessageId = foundId
        }
      }
    }
  }

  DisposableEffect(chat?.protectContent, context) {
    val window = (context as? Activity)?.window
    val isProtected = chat?.protectContent == true && window != null
    if (isProtected) {
      secureChatWindowRefCount++
      if (secureChatWindowRefCount == 1) {
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
      }
    }
    onDispose {
      if (isProtected) {
        secureChatWindowRefCount = (secureChatWindowRefCount - 1).coerceAtLeast(0)
        if (secureChatWindowRefCount == 0) {
          window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }
    }
  }

  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current

  fun exitSelectionMode() {
    isSelectionMode = false
    selectedMessageIds = emptySet()
  }

  fun isSelectableMessage(msg: MessageDto): Boolean =
    msg.id > 0L && !msg.isDeleted && msg.messageType != "system" && msg.messageType != "deleted"

  fun isDeletableMessage(msg: MessageDto): Boolean =
    msg.isMine ||
      (chat?.myPermissions?.get("can_delete_messages") == true) ||
      chat?.myRole == "owner"

  fun enterSelectionMode(msg: MessageDto) {
    if (state.isPreview) return
    if (!isSelectableMessage(msg)) return
    focusManager.clearFocus()
    keyboardController?.hide()
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    isSelectionMode = true
    selectedMessageIds = setOf(msg.id)
  }

  fun toggleSelectMessage(msg: MessageDto) {
    if (!isSelectableMessage(msg)) return
    val next =
      if (msg.id in selectedMessageIds) selectedMessageIds - msg.id
      else selectedMessageIds + msg.id
    if (next.isEmpty()) {
      exitSelectionMode()
    } else {
      selectedMessageIds = next
    }
  }

  val localGifPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        val appContext = context.applicationContext
        val currentChatTitle = chat?.let { Formatters.chatDisplayTitle(it) }
        val shouldScrollToBottom = state.searchResults == null
        scope.launch {
          val (isVideo, durationMs) =
            withContext(Dispatchers.IO) {
              val mime = appContext.contentResolver.getType(uri).orEmpty()
              val video = mime.startsWith("video/", ignoreCase = true)
              val dur =
                if (video) {
                  runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                      retriever.setDataSource(appContext, uri)
                      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally {
                      runCatching { retriever.release() }
                    }
                  }.getOrDefault(0L)
                } else {
                  0L
                }
              video to dur
            }
          if (isVideo && durationMs >= 20_000L) {
            Toast.makeText(
              context,
              "ویدیوی انتخاب‌شده باید کمتر از ۲۰ ثانیه باشد.",
              Toast.LENGTH_SHORT,
            ).show()
            return@launch
          }
          viewModel.enqueueMediaUpload(
            context = context,
            uri = uri,
            caption = null,
            chatTitle = currentChatTitle,
            sendAsFile = false,
            sendAsGif = isVideo,
          )
          if (shouldScrollToBottom) {
            listState.scrollToItem(0)
          }
        }
      }
    }

  BackHandler(enabled = isSelectionMode) { exitSelectionMode() }

  LaunchedEffect(highlightedMessageId) {
    if (highlightedMessageId != null) {
      delay(2100L)
      highlightedMessageId = null
    }
  }

  LaunchedEffect(state.highlightedMessageId) {
    val vmTarget = state.highlightedMessageId
    if (vmTarget != null) {
      highlightedMessageId = vmTarget
    }
  }

  LaunchedEffect(chatId, initialJumpMessageId) {
    if (initialJumpMessageId != null && initialJumpMessageId > 0L) {
      delay(220L)
      viewModel.jumpToMessage(initialJumpMessageId) { foundId ->
        val idx = uniqueMessages.indexOfFirst { it.id == foundId }
        if (idx >= 0) {
          scope.launch {
            listState.scrollToItem(idx)
            highlightedMessageId = foundId
            viewModel.consumePendingScroll()
          }
        }
      }
    }
  }

  val selectedMessagesList =
    remember(uniqueMessages, selectedMessageIds) {
      if (selectedMessageIds.isEmpty()) emptyList()
      else uniqueMessages.filter { it.id in selectedMessageIds }
    }
  val deletableSelectedIds =
    remember(selectedMessagesList, chat?.myRole, chat?.myPermissions) {
      selectedMessagesList.filter { isDeletableMessage(it) }.map { it.id }
    }
  val canCopySelected =
    chat?.protectContent != true &&
      selectedMessagesList.any { !it.body.isNullOrBlank() || !it.media?.url.isNullOrBlank() }

  fun performBack(fromSwipe: Boolean = false) {
    if (isExitingRef.value) return
    isExitingRef.value = true
    if (fromSwipe && onSwipeBackExit != null) {
      onSwipeBackExit()
    } else {
      onBack()
    }
    focusManager.clearFocus(force = false)
    keyboardController?.hide()
  }

  fun openMessageMenu(msg: MessageDto) {
    if (state.isPreview) return
    if (msg.deliveryStatus == "failed") {
      if (pendingUploads.containsKey(msg.id)) return
      focusManager.clearFocus()
      keyboardController?.hide()
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      failedMessageActionTarget = msg
      return
    }
    if (msg.id < 0L || msg.isDeleted || msg.messageType == "system") return
    focusManager.clearFocus()
    keyboardController?.hide()
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    selectedMessageForMenu = msg
  }

  LaunchedEffect(state.draftText) {
    draftTextRef.text = state.draftText
  }

  LaunchedEffect(mainState.bannerMessage) {
    val msg = mainState.bannerMessage
    if (!msg.isNullOrBlank()) {
      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
      mainViewModel.clearBanner()
    }
  }

  val latestStateForDispose by rememberUpdatedState(state)
  val latestMessagesForDispose by rememberUpdatedState(uniqueMessages)
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(effectiveChatId, lifecycleOwner) {
    if (effectiveChatId > 0L) {
      mainViewModel.setActiveChatId(effectiveChatId)
    }
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME && effectiveChatId > 0L) {
        mainViewModel.setActiveChatId(effectiveChatId)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      val s = latestStateForDispose
      val newestId = latestMessagesForDispose.firstOrNull { it.id > 0L }?.id
      if (
        effectiveChatId > 0L &&
        newestId != null &&
        !s.isPreview &&
        !s.isDetachedWindow &&
        !s.hasMoreNewer &&
        listState.firstVisibleItemIndex <= 2
      ) {
        mainViewModel.markChatReadDeferred(effectiveChatId, newestId, reachedBottomOfChat = true)
      }
      if (effectiveChatId > 0L) {
        mainViewModel.clearActiveChatIdIfMatches(effectiveChatId)
      } else {
        mainViewModel.setActiveChatId(null)
      }
    }
  }

  val meIdForBadge = mainState.currentUser?.id
  val myChatSenderBadge = meIdForBadge?.let { state.senderBadges[it] }
  LaunchedEffect(myChatSenderBadge) {
    if (myChatSenderBadge != null) {
      mainViewModel.reportMeBadge(myChatSenderBadge)
    }
  }

  val latestState by rememberUpdatedState(state)
  val latestViewModel by rememberUpdatedState(viewModel)
  val shouldLoadOlderState = remember {
    derivedStateOf {
      val s = latestState
      val layoutInfo = listState.layoutInfo
      val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      s.hasMoreOlder &&
        !s.isLoadingOlder &&
        s.loadOlderError == null &&
        lastVisible >= (s.messages.size - 20).coerceAtLeast(0) &&
        s.messages.isNotEmpty()
    }
  }
  val shouldLoadNewerState = remember {
    derivedStateOf {
      val s = latestState
      s.isDetachedWindow &&
        s.hasMoreNewer &&
        !s.isLoadingNewer &&
        listState.firstVisibleItemIndex <= 3 &&
        s.messages.isNotEmpty()
    }
  }
  val isNearBottomState = remember {
    derivedStateOf { listState.firstVisibleItemIndex <= 2 }
  }
  val showScrollToBottomState = remember {
    derivedStateOf { !isNearBottomState.value || latestState.isDetachedWindow }
  }
  var pendingNewCount by remember(chatId) { mutableIntStateOf(0) }
  var hasDoneInitialScroll by remember(chatId) { mutableStateOf(false) }
  val userHasScrolledAwayRef = remember(chatId) { MutableBooleanRef(false) }
  var lastSeenNewestId by remember(chatId) { mutableStateOf<Long?>(null) }
  var lastSeenTopIds by remember(chatId) { mutableStateOf<Set<Long>>(emptySet()) }

  LaunchedEffect(chatId) {
    launch {
      snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
        .distinctUntilChanged()
        .collect { (scrolling, firstIdx) ->
          if (scrolling && firstIdx > 0) {
            userHasScrolledAwayRef.value = true
          } else if (firstIdx == 0) {
            userHasScrolledAwayRef.value = false
          }
        }
    }
    launch {
      snapshotFlow { shouldLoadOlderState.value }
        .distinctUntilChanged()
        .collect { shouldLoad ->
          if (shouldLoad) latestViewModel.loadOlderMessages()
        }
    }
    launch {
      snapshotFlow { shouldLoadNewerState.value }
        .distinctUntilChanged()
        .collect { shouldLoad ->
          if (shouldLoad) latestViewModel.loadNewerMessages()
        }
    }
    launch {
      snapshotFlow { isNearBottomState.value }
        .distinctUntilChanged()
        .collect { nearBottom ->
          latestViewModel.setViewportAtBottom(nearBottom)
          if (nearBottom) pendingNewCount = 0
        }
    }
  }

  val unreadDividerMessageId =
    remember(uniqueMessages, state.sessionUnreadAfterId, state.sessionUnreadCount, state.isPreview) {
      val afterId = state.sessionUnreadAfterId ?: return@remember null
      if (state.isPreview || state.sessionUnreadCount <= 0) return@remember null
      var minId = Long.MAX_VALUE
      for (i in uniqueMessages.indices) {
        val m = uniqueMessages[i]
        if (!m.isMine && m.id > afterId && m.id < minId) {
          minId = m.id
        }
      }
      if (minId != Long.MAX_VALUE) minId else null
    }

  LaunchedEffect(state.pendingScrollToMessageId, uniqueMessages) {
    val targetId = state.pendingScrollToMessageId ?: return@LaunchedEffect
    val idx = uniqueMessages.indexOfFirst { it.id == targetId }
    if (idx >= 0) {
      listState.scrollToItem(idx)
      highlightedMessageId = targetId
      hasDoneInitialScroll = true
      viewModel.consumePendingScroll()
    }
  }

  val newestMessageId = uniqueMessages.firstOrNull()?.id
  val newestMessageIsMine = uniqueMessages.firstOrNull()?.isMine == true
  LaunchedEffect(chatId, state.isLoadingInitial, uniqueMessages.size, newestMessageId, showSearchBar) {
    if (showSearchBar || state.searchResults != null) return@LaunchedEffect
    val currentMessages = uniqueMessages
    if (currentMessages.isEmpty()) return@LaunchedEffect

    if (!hasDoneInitialScroll && !state.isLoadingInitial) {
      val pendingId = state.pendingScrollToMessageId
      val pendingIdx = if (pendingId != null) currentMessages.indexOfFirst { it.id == pendingId } else -1
      val unreadIdx =
        if (pendingIdx < 0 && unreadDividerMessageId != null) {
          currentMessages.indexOfFirst { it.id == unreadDividerMessageId }
        } else {
          -1
        }
      when {
        pendingIdx >= 0 -> {
          listState.scrollToItem(pendingIdx)
          highlightedMessageId = pendingId
          viewModel.consumePendingScroll()
        }
        unreadIdx >= 0 -> listState.scrollToItem(unreadIdx)
        else -> {
          userHasScrolledAwayRef.value = false
          listState.scrollToItem(0)
        }
      }
      lastSeenNewestId = newestMessageId
      lastSeenTopIds = currentMessages.take(40).map { it.id }.toSet()
      hasDoneInitialScroll = true
      pendingNewCount = 0
      return@LaunchedEffect
    }

    if (state.isDetachedWindow) return@LaunchedEffect

    val headId = currentMessages.firstOrNull()?.id ?: return@LaunchedEffect
    if (headId != lastSeenNewestId) {
      val previousTopIds = lastSeenTopIds
      val newItems =
        if (lastSeenNewestId == null) emptyList()
        else currentMessages.takeWhile { it.id != lastSeenNewestId && it.id !in previousTopIds }
      val hasNewerIncoming =
        newItems.any { !it.isMine && it.id > 0L }
      val isSendOrConfirmed =
        newestMessageIsMine || newItems.any { it.isMine }

      lastSeenNewestId = headId
      lastSeenTopIds = currentMessages.take(40).map { it.id }.toSet()

      if (isSendOrConfirmed) {
        pendingNewCount = 0
        userHasScrolledAwayRef.value = false
        listState.scrollToItem(0)
      } else if (
        initialJumpMessageId == null &&
        state.sessionUnreadCount == 0 &&
        !userHasScrolledAwayRef.value
      ) {
        pendingNewCount = 0
        listState.scrollToItem(0)
      } else if (hasNewerIncoming) {
        if (isNearBottomState.value) {
          pendingNewCount = 0
          listState.scrollToItem(0)
        } else {
          pendingNewCount += newItems.count { !it.isMine && it.id > 0L }
        }
      }
    }
  }

  val peerMaxReadId = mainState.peerMaxReadId ?: chat?.maxPeerReadId
  val peerMaxDeliveredId = mainState.peerMaxDeliveredId ?: chat?.maxPeerDeliveredId
  val title = chat?.let { Formatters.chatDisplayTitle(it) } ?: "گفت‌وگو"

  val meUser = mainState.currentUser
  val meBadge = mainState.meBadges
  val meHasVip =
    (meUser?.isVerifiedBlue == true) ||
      (meBadge?.isVerifiedBlue == true) ||
      Formatters.isYellowBadgeActive(
        (meUser?.isPremiumYellow == true) || (meBadge?.isPremiumYellow == true),
        meBadge?.yellowBadgeExpiresAt ?: meUser?.yellowBadgeExpiresAt,
      ) ||
      (meUser?.hasVipOrOfficialBadge() == true)

  val canSendMessage =
    when {
      state.isPreview -> false
      isSupportBot -> false
      state.pendingPeerId > 0L -> true
      chat == null -> true
      chat.isBanned -> false
      chat.type == "private" && (chat.isBlockedByMe || chat.hasBlockedMe) -> false
      chat.type == "channel" -> chat.canPost
      chat.type == "group" -> {
        val isAdminOrOwner = chat.myRole == "owner" || chat.myRole == "admin"
        isAdminOrOwner || (chat.memberPermissions?.canSendMessages != false)
      }
      else -> true
    }

  var isSwipingBack by remember { mutableStateOf(false) }
  var swipeBackDragPx by remember { mutableFloatStateOf(0f) }
  val swipeBackSettleAnim = remember { Animatable(0f) }
  val getSwipeBackPx: () -> Float = { if (isSwipingBack) swipeBackDragPx else swipeBackSettleAnim.value }
  val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
  val maxWidthPx = with(density) { screenWidthDp.toPx() }.coerceAtLeast(1f)
  val commitThresholdPx = min(with(density) { 108.dp.toPx() }, maxWidthPx * 0.28f)
  val maxEdgeOffsetPx = with(density) { 46.dp.toPx() }
  val showSwipeOverlay by remember {
    derivedStateOf { (if (isSwipingBack) swipeBackDragPx else swipeBackSettleAnim.value) > 0.5f }
  }
  val isSwipeCommitted by remember(commitThresholdPx) {
    derivedStateOf { (if (isSwipingBack) swipeBackDragPx else swipeBackSettleAnim.value) >= commitThresholdPx }
  }
  val showSwipeLabel by remember(commitThresholdPx) {
    derivedStateOf { (if (isSwipingBack) swipeBackDragPx else swipeBackSettleAnim.value) > commitThresholdPx * 0.55f }
  }

  Box(modifier = Modifier.fillMaxSize()) {

    Box(
      modifier =
        Modifier.fillMaxSize().pointerInput(effectiveChatId, maxWidthPx) {
          val touchSlop = viewConfiguration.touchSlop
          val edgeThresholdPx = with(density) { 32.dp.toPx() }
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.x > edgeThresholdPx) return@awaitEachGesture
            var dxAccum = 0f
            var dyAccum = 0f
            var locked = false
            while (true) {
              val event = awaitPointerEvent()
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (!change.pressed || change.changedToUpIgnoreConsumed()) break
              if (change.isConsumed) break
              val delta = change.positionChange()
              dxAccum += delta.x
              dyAccum += delta.y
              if (abs(dyAccum) > touchSlop && abs(dyAccum) > abs(dxAccum)) {
                break
              }
              if (dxAccum < -touchSlop && abs(dxAccum) > abs(dyAccum)) {
                break
              }
              if (dxAccum > touchSlop && abs(dxAccum) > abs(dyAccum)) {
                locked = true
                change.consume()
                break
              }
            }
            if (locked) {
              val velocityTracker = VelocityTracker()
              var hapticFired = false
              var currentPx = (dxAccum - touchSlop).coerceAtLeast(0f)
              isSwipingBack = true
              swipeBackDragPx = currentPx
              try {
                while (true) {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id } ?: break
                  if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                    val velocityX = velocityTracker.calculateVelocity().x
                    val shouldPop =
                      currentPx >= commitThresholdPx || (velocityX > 850f && currentPx > 32f)
                    val startVal = currentPx
                    isSwipingBack = false
                    scope.launch {
                      swipeBackSettleAnim.snapTo(startVal)
                      if (shouldPop) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        swipeBackSettleAnim.animateTo(
                          maxWidthPx,
                          tween(durationMillis = 130, easing = FastOutSlowInEasing),
                        )
                        performBack(fromSwipe = true)
                      } else {
                        swipeBackSettleAnim.animateTo(
                          0f,
                          spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                          ),
                        )
                      }
                    }
                    break
                  }
                  velocityTracker.addPosition(change.uptimeMillis, change.position)
                  val deltaX = change.positionChange().x
                  change.consume()
                  currentPx = (currentPx + deltaX).coerceIn(0f, maxWidthPx)
                  swipeBackDragPx = currentPx
                  if (currentPx >= commitThresholdPx && !hapticFired) {
                    hapticFired = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  } else if (currentPx < commitThresholdPx * 0.85f) {
                    hapticFired = false
                  }
                }
              } catch (e: CancellationException) {
                val startVal = currentPx
                isSwipingBack = false
                scope.launch {
                  swipeBackSettleAnim.snapTo(startVal)
                  swipeBackSettleAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                }
                throw e
              }
            }
          }
        }
    ) {
      if (showSwipeOverlay) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .drawBehind {
                val frac = (getSwipeBackPx() / maxWidthPx).coerceIn(0f, 1f)
                drawRect(Color.Black.copy(alpha = 0.28f * (1f - frac)))
              }
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier.align(AbsoluteAlignment.CenterLeft)
                .absoluteOffset {
                  val edgeOffsetPx = (getSwipeBackPx() * 0.32f).coerceAtMost(maxEdgeOffsetPx)
                  IntOffset(edgeOffsetPx.roundToInt(), 0)
                }
                .padding(horizontal = 10.dp)
                .graphicsLayer {
                  val p = (getSwipeBackPx() / commitThresholdPx).coerceIn(0f, 1f)
                  val s = 0.65f + 0.35f * p
                  scaleX = s
                  scaleY = s
                  alpha = (p * 1.15f).coerceIn(0f, 1f)
                },
          ) {
            Box(modifier = Modifier.size(46.dp), contentAlignment = Alignment.Center) {
              val ringColor = extColors.accent
              Canvas(modifier = Modifier.fillMaxSize()) {
                val p = (getSwipeBackPx() / commitThresholdPx).coerceIn(0f, 1f)
                drawCircle(
                  color =
                    if (p >= 1f) ringColor else Color.Black.copy(alpha = 0.55f)
                )
                drawArc(
                  color = if (p >= 1f) Color.White else ringColor,
                  startAngle = -90f,
                  sweepAngle = 360f * p,
                  useCenter = false,
                  style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                )
              }
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "بازگشت به منوی اصلی",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
              )
            }
            if (showSwipeLabel) {
              Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(50),
              ) {
                Text(
                  text = if (isSwipeCommitted) "رها کنید" else "بازگشت",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                  fontWeight = FontWeight.Medium,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }

      Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier =
          Modifier.fillMaxSize().graphicsLayer {
            translationX = getSwipeBackPx()
          },
        topBar = {
      val headerSlice by remember(mainViewModel, effectiveChatId) {
        mainViewModel.observeChatHeaderLiveSlice(effectiveChatId)
      }.collectAsStateWithLifecycle(initialValue = mainViewModel.currentChatHeaderLiveSlice(effectiveChatId))
      val effectiveAutoDelete = headerSlice.autoDeleteSeconds ?: chat?.autoDeleteSeconds ?: 0
      val liveChatBadge = headerSlice.chatBadge
      val isVerifiedBlue =
        isSupportBot ||
          isSaved ||
          (liveChatBadge?.isVerifiedBlue ?: (chat?.effectiveIsVerifiedBlue() == true))
      val yellowRaw =
        !isSaved &&
          (liveChatBadge?.isPremiumYellow
            ?: (chat?.isPremiumYellow == true || chat?.peer?.isPremiumYellow == true))
      val yellowExpiry =
        liveChatBadge?.yellowBadgeExpiresAt ?: chat?.peer?.yellowBadgeExpiresAt ?: chat?.yellowBadgeExpiresAt
      val isPremiumYellow =
        remember(yellowRaw, yellowExpiry) {
          Formatters.isYellowBadgeActive(yellowRaw, yellowExpiry)
        }
      val redRaw =
        chat?.type == "private" &&
          !isSaved &&
          !isSupportBot &&
          (liveChatBadge?.isPremiumRed
            ?: (chat.isPremiumRed || chat.peer?.isPremiumRed == true || chat.peer?.canAccessAnimeHome == true))
      val redExpiry =
        liveChatBadge?.redBadgeExpiresAt ?: chat?.peer?.redBadgeExpiresAt ?: chat?.redBadgeExpiresAt
      val isPremiumRed =
        remember(redRaw, redExpiry) {
          Formatters.isRedBadgeActive(redRaw, redExpiry)
        }
      val peerHasVip =
        isVerifiedBlue || isPremiumYellow || isPremiumRed || (chat?.peer?.hasVipOrOfficialBadge() == true)
      val peerStatusEmoji =
        if (peerHasVip && !isSaved) (liveChatBadge?.statusEmoji ?: chat?.peer?.statusEmoji)?.takeIf { it.isNotBlank() } else null
      val typingDisplayText = headerSlice.typingDisplayText
      val subtitle =
        when {
          isSupportBot -> "ربات رسمی اطلاعیه‌های امنیتی و مدیریت • ${Formatters.ltrIsolate("@support")}"
          !typingDisplayText.isNullOrBlank() -> typingDisplayText
          isSaved -> "فضای ذخیره شخصی شما • تأییدشده"
          chat?.type == "private" -> {
            val peer = chat.peer
            val liveOnline = headerSlice.peerOnlineStatus
            val isOnline = liveOnline?.isOnline ?: (peer?.isOnline == true)
            val hidden = liveOnline?.lastSeenHidden ?: (peer?.lastSeenHidden == true)
            val lastSeen = liveOnline?.lastSeenAt ?: peer?.lastSeenAt
            when {
              isOnline -> "آنلاین"
              hidden -> "آخرین بازدید اخیراً"
              !lastSeen.isNullOrBlank() -> "آخرین بازدید: ${Formatters.formatShortDateTime(lastSeen)}"
              else -> "آفلاین"
            }
          }
          chat?.type == "group" -> {
            val online = headerSlice.groupOnlineCount ?: chat.onlineCount ?: 0
            buildString {
              append("${Formatters.formatInt(chat.memberCount)} عضو")
              if (online > 0) {
                append("، ${Formatters.formatInt(online)} آنلاین")
              }
            }
          }
          chat?.type == "channel" -> "${Formatters.formatInt(chat.memberCount)} مشترک"
          else -> ""
        }
      Surface(color = extColors.topBarBackground, tonalElevation = 0.dp) {
        Column(modifier = Modifier.statusBarsPadding()) {
          AnimatedContent(
            targetState = isSelectionMode,
            transitionSpec = {
              if (com.example.CardinalApplication.effectiveUltraLowEnd) {
                androidx.compose.animation.EnterTransition.None togetherWith
                  androidx.compose.animation.ExitTransition.None
              } else {
                fadeIn(tween(150)) togetherWith fadeOut(tween(120))
              }
            },
            label = "chatTopBarMode",
          ) { selectionActive ->
            if (selectionActive) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(58.dp)
                    .background(extColors.topBarBackground)
                    .padding(horizontal = 4.dp)
                    .testTag("selection_action_bar"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = { exitSelectionMode() },
                  modifier = Modifier.testTag("selection_close_button"),
                ) {
                  Icon(
                    Icons.Default.Close,
                    contentDescription = "خروج از حالت انتخاب",
                    tint = extColors.textPrimary,
                  )
                }
                Text(
                  text = "${Formatters.formatInt(selectedMessageIds.size)} پیام انتخاب شد",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = extColors.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
                if (canCopySelected) {
                  IconButton(
                    onClick = {
                      val combined =
                        selectedMessagesList
                          .sortedBy { it.id }
                          .mapNotNull {
                            it.body?.takeIf { b -> b.isNotBlank() }
                              ?: it.media?.url?.takeIf { u -> u.isNotBlank() }
                          }
                          .joinToString("\n")
                      if (combined.isNotEmpty()) {
                        clipboard.setText(AnnotatedString(combined))
                        Toast.makeText(context, "متن پیام‌ها کپی شد.", Toast.LENGTH_SHORT).show()
                      }
                      exitSelectionMode()
                    },
                    modifier = Modifier.testTag("selection_copy_button"),
                  ) {
                    Icon(
                      Icons.Default.ContentCopy,
                      contentDescription = "کپی پیام‌های انتخاب‌شده",
                      tint = extColors.textSecondary,
                    )
                  }
                }
                if (chat?.protectContent != true) {
                  IconButton(
                    onClick = {
                      forwardMessageIds = selectedMessageIds.sorted()
                    },
                    modifier = Modifier.testTag("selection_forward_button"),
                  ) {
                    Icon(
                      Icons.Default.Forward,
                      contentDescription = "بازارسال پیام‌های انتخاب‌شده",
                      tint = extColors.textSecondary,
                    )
                  }
                }
                val canDeleteAny = deletableSelectedIds.isNotEmpty()
                IconButton(
                  onClick = { showBulkDeleteConfirm = true },
                  enabled = canDeleteAny,
                  modifier = Modifier.testTag("selection_delete_button"),
                ) {
                  Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "حذف پیام‌های انتخاب‌شده",
                    tint = if (canDeleteAny) BannedRed else extColors.textDim.copy(alpha = 0.45f),
                  )
                }
              }
            } else {
              Row(
                modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = {
                    if (showSearchBar) {
                      showSearchBar = false
                      searchQuery = ""
                      viewModel.clearSearch()
                    } else {
                      performBack(fromSwipe = false)
                    }
                  },
                  modifier = Modifier.testTag("chat_back_button"),
                ) {
                  Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = extColors.textPrimary,
                  )
                }

                if (showSearchBar) {
                  CardinalSoftTextField(
                    value = searchQuery,
                    onValueChange = {
                      searchQuery = it
                      viewModel.searchMessages(it)
                    },
                    placeholder = "جست‌وجو در پیام‌ها...",
                    leadingIcon = Icons.Default.Search,
                    modifier = Modifier.weight(1f).testTag("chat_search_input"),
                  )
                  IconButton(
                    onClick = {
                      showSearchBar = false
                      searchQuery = ""
                      viewModel.clearSearch()
                    }
                  ) {
                    Icon(
                      Icons.Default.Close,
                      contentDescription = "بستن جست‌وجو",
                      tint = extColors.textSecondary,
                    )
                  }
                } else {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier =
                      Modifier.weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                          if (state.isPreview && chat != null) {
                            showPreviewInfoSheet = true
                          } else if (chat != null && chat.type != "saved" && effectiveChatId > 0L) {
                            onOpenChatInfo(effectiveChatId, chat.type)
                          }
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                  ) {
                    CardinalAvatar(
                      title = title,
                      avatarUrl = chat?.avatarUrl?.ifBlank { null } ?: chat?.peer?.avatarUrl?.ifBlank { null },
                      avatarColor = chat?.avatarColor?.ifBlank { null } ?: chat?.peer?.avatarColor?.ifBlank { null },
                      avatarIsHeavy =
                        chat?.avatarIsHeavy == true || chat?.peer?.avatarIsHeavy == true,
                      isSavedMessages = isSaved,
                      isSupportBot = isSupportBot,
                      ringStyle = resolveAvatarRingStyle(
                        isVerifiedBlue = isVerifiedBlue,
                        isPremiumYellow = isPremiumYellow,
                        isSavedMessages = isSaved,
                        isSupportBot = isSupportBot,
                      ),
                      size = 40.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Text(
                          text = title,
                          style = MaterialTheme.typography.titleLarge,
                          color = extColors.textPrimary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.weight(1f, fill = false),
                        )
                        VerifiedBadgesRow(
                          isVerifiedBlue = isVerifiedBlue,
                          isPremiumYellow = isPremiumYellow,
                          badgeSize = 15.dp,
                          isPremiumRed = isPremiumRed,
                        )
                        if (peerStatusEmoji != null) {
                          Text(text = peerStatusEmoji, fontSize = 14.sp)
                        }
                        if (effectiveAutoDelete > 0 && !state.isPreview) {
                          Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = extColors.accentSoft,
                          ) {
                            Text(
                              text = "⏳ ${Formatters.formatAutoDeleteShort(effectiveAutoDelete)}",
                              fontSize = 9.5.sp,
                              color = extColors.accentText,
                              fontWeight = FontWeight.SemiBold,
                              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                          }
                        }
                      }
                      if (isSupportBot) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          OfficialBotBadge()
                          Text(
                            text = "اطلاعیه‌های امنیتی و مدیریت",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = extColors.accentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      } else if (!typingDisplayText.isNullOrBlank()) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          CardinalTypingDots(color = extColors.accentText)
                          Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = extColors.accentText,
                            maxLines = 1,
                          )
                        }
                      } else if (subtitle.isNotBlank()) {
                        Text(
                          text = subtitle,
                          style = MaterialTheme.typography.bodySmall,
                          color =
                            if (subtitle == "آنلاین" || isSaved) extColors.accentText
                            else extColors.textSecondary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }

                  if (!state.isPreview) {
                    val chatObj = chat
                    if (chatObj != null && !isSaved && !isSupportBot && effectiveChatId > 0L) {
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
                      if (chatObj.type == "private") {
                        IconButton(
                          onClick = {
                            launchCallWithPerms(false) {
                              callManager.startCall(
                                chatId = effectiveChatId,
                                chatTitle = Formatters.chatDisplayTitle(chatObj),
                                chatType = chatObj.type,
                                chatAvatarUrl = chatObj.peer?.avatarUrl,
                                callType = "voice",
                              )
                            }
                          },
                          modifier = Modifier.testTag("chat_voice_call_btn"),
                        ) {
                          Icon(
                            Icons.Default.Call,
                            contentDescription = "تماس صوتی",
                            tint = extColors.textSecondary,
                          )
                        }
                      } else if (
                        (chatObj.type == "group" || chatObj.type == "channel") &&
                          (activeCallHere != null ||
                            chatObj.myRole == "owner" ||
                            chatObj.myPermissions?.get("can_manage_voice_chats") == true)
                      ) {
                        IconButton(
                          onClick = {
                            launchCallWithPerms(false) {
                              if (activeCallHere != null) {
                                callManager.joinCall(
                                  callId = activeCallHere.id,
                                  chatId = effectiveChatId,
                                  chatTitle = Formatters.chatDisplayTitle(chatObj),
                                  chatType = chatObj.type,
                                  chatAvatarUrl = chatObj.avatarUrl,
                                  callType = activeCallHere.callType,
                                  startVideo = false,
                                )
                              } else {
                                callManager.startCall(
                                  chatId = effectiveChatId,
                                  chatTitle = Formatters.chatDisplayTitle(chatObj),
                                  chatType = chatObj.type,
                                  chatAvatarUrl = chatObj.avatarUrl,
                                  callType = "voice",
                                )
                              }
                            }
                          },
                          modifier = Modifier.testTag("chat_group_call_btn"),
                        ) {
                          Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = if (chatObj.type == "channel") "پخش زنده کانال" else "چت صوتی گروه",
                            tint = if (activeCallHere != null) Color(0xFF10B981) else extColors.textSecondary,
                          )
                        }
                      }
                    }
                    IconButton(
                      onClick = {
                        showSearchBar = true
                      },
                      modifier = Modifier.testTag("chat_search_button"),
                    ) {
                      Icon(
                        Icons.Default.Search,
                        contentDescription = "جست‌وجو در گفتگو",
                        tint = extColors.textSecondary,
                      )
                    }
                    Box {
                      IconButton(
                        onClick = { showTopMenu = true },
                        modifier = Modifier.testTag("chat_more_button"),
                      ) {
                        Icon(
                          Icons.Default.MoreVert,
                          contentDescription = "منوی گفتگو",
                          tint = extColors.textSecondary,
                        )
                      }
                      DropdownMenu(
                        expanded = showTopMenu,
                        onDismissRequest = { showTopMenu = false },
                        containerColor = extColors.topBarBackground,
                      ) {
                        if (chat != null && !isSaved && effectiveChatId > 0L) {
                          DropdownMenuItem(
                            text = { Text("پروفایل و رسانه‌ها") },
                            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                            onClick = {
                              showTopMenu = false
                              onOpenChatInfo(effectiveChatId, chat.type)
                            },
                          )
                        }
                        if (!isSupportBot && chat?.canChangeChatSettings() == true) {
                          DropdownMenuItem(
                            text = { Text("تم رنگی چت") },
                            leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                            onClick = {
                              showTopMenu = false
                              showThemeSheet = true
                            },
                          )
                          DropdownMenuItem(
                            text = {
                              Text(
                                if (effectiveAutoDelete > 0)
                                  "حذف خودکار (${Formatters.formatAutoDeleteShort(effectiveAutoDelete)})"
                                else "تایمر حذف خودکار"
                              )
                            },
                            leadingIcon = { Icon(Icons.Outlined.AutoDelete, contentDescription = null) },
                            onClick = {
                              showTopMenu = false
                              showAutoDeleteDialog = true
                            },
                          )
                        }
                        if (!isSupportBot && chat?.canPost == true) {
                          DropdownMenuItem(
                            text = { Text("پیام‌های زمان‌بندی‌شده") },
                            leadingIcon = { Icon(Icons.Outlined.ScheduleSend, contentDescription = null) },
                            onClick = {
                              showTopMenu = false
                              viewModel.loadScheduledMessages()
                              showScheduledSheet = true
                            },
                          )
                        }
                        DropdownMenuItem(
                          text = { Text(if (chat?.isMuted == true) "باصدا کردن" else "بی‌صدا کردن") },
                          leadingIcon = {
                            Icon(
                              if (chat?.isMuted == true) Icons.Default.VolumeUp
                              else Icons.Default.VolumeOff,
                              contentDescription = null,
                            )
                          },
                          onClick = {
                            showTopMenu = false
                            viewModel.toggleMute()
                          },
                        )
                        if (canSendMessage && !isSupportBot) {
                          DropdownMenuItem(
                            text = {
                              Text(
                                if (state.isSilentSend) "خاموش کردن ارسال بی‌صدا"
                                else "ارسال بی‌صدا 🔕"
                              )
                            },
                            leadingIcon = {
                              Icon(
                                if (state.isSilentSend) Icons.Outlined.NotificationsActive
                                else Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                              )
                            },
                            onClick = {
                              showTopMenu = false
                              viewModel.toggleSilentSend()
                              Toast.makeText(
                                context,
                                if (!state.isSilentSend) "حالت ارسال بی‌صدا فعال شد."
                                else "حالت ارسال بی‌صدا خاموش شد.",
                                Toast.LENGTH_SHORT,
                              ).show()
                            },
                          )
                        }
                        if (!isSupportBot) {
                          DropdownMenuItem(
                            text = { Text("پاک کردن تاریخچه") },
                            leadingIcon = {
                              Icon(Icons.Default.CleaningServices, contentDescription = null)
                            },
                            onClick = {
                              showTopMenu = false
                              showClearHistoryDialog = true
                            },
                          )
                        }
                        if (chat?.type == "private" && !isSupportBot && chat.peer != null) {
                          DropdownMenuItem(
                            text = {
                              Text(if (chat.isBlockedByMe) "رفع مسدودیت کاربر" else "مسدود کردن کاربر")
                            },
                            leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                            onClick = {
                              showTopMenu = false
                              viewModel.blockOrUnblockPeer(chat.peer.id, chat.isBlockedByMe)
                            },
                          )
                        }
                        if (chat != null && !isSaved && !isSupportBot) {
                          DropdownMenuItem(
                            text = { Text("گزارش تخلف") },
                            leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null) },
                            onClick = {
                              showTopMenu = false
                              val targetType = if (chat.type == "channel") "channel" else "chat"
                              reportTarget = targetType to effectiveChatId
                            },
                          )
                        }
                        if (chat != null && chat.type != "private" && !isSaved && !isSupportBot && !chat.isMandatory) {
                          DropdownMenuItem(
                            text = {
                              Text(
                                text = if (chat.type == "channel") "خروج از کانال" else "خروج از گروه",
                                color = BannedRed,
                              )
                            },
                            leadingIcon = {
                              Icon(
                                Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = null,
                                tint = BannedRed,
                              )
                            },
                            onClick = {
                              showTopMenu = false
                              showLeaveChatDialog = true
                            },
                            modifier = Modifier.testTag("chat_top_menu_leave_btn"),
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

          val liveCallForChat = activeCallHere
          if (
            liveCallForChat != null &&
              (!isCurrentlyInCall || currentCallId != liveCallForChat.id)
          ) {
            LiveChatCallBanner(
              call = liveCallForChat,
              onJoinClick = {
                val hasAudio =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                val doJoin = {
                  callManager.joinCall(
                    callId = liveCallForChat.id,
                    chatId = effectiveChatId,
                    chatTitle = chat?.let { Formatters.chatDisplayTitle(it) } ?: liveCallForChat.chatTitle,
                    chatType = chat?.type ?: liveCallForChat.chatType,
                    chatAvatarUrl = chat?.avatarUrl ?: liveCallForChat.chatAvatarUrl,
                    callType = liveCallForChat.callType,
                    startVideo = false,
                  )
                }
                if (hasAudio) {
                  doJoin()
                } else {
                  pendingCallAction = doJoin
                  callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
              },
            )
          }

          val pinned =
            if (mainState.activeChatHasPinnedSnapshot) mainState.activeChatPinnedMessage
            else chat?.pinnedMessage
          if (pinned != null) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .height(46.dp)
                  .background(extColors.topBarBackground)
                  .clickable {
                    if (state.searchResults != null) {
                      searchQuery = ""
                      showSearchBar = false
                      viewModel.clearSearch()
                    }
                    viewModel.jumpToMessage(pinned.id) { foundId ->
                      val targetIdx = uniqueMessages.indexOfFirst { it.id == foundId }
                      if (targetIdx >= 0) {
                        scope.launch {
                          listState.scrollToItem(targetIdx)
                          highlightedMessageId = foundId
                        }
                      }
                    }
                  }
                  .padding(start = 14.dp, end = 6.dp)
                  .testTag("pinned_message_bar"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.width(2.5.dp)
                    .height(28.dp)
                    .background(extColors.accent, RoundedCornerShape(2.dp))
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text =
                    if (!pinned.senderName.isNullOrBlank()) "پیام سنجاق‌شده • ${pinned.senderName}"
                    else "پیام سنجاق‌شده",
                  style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                  fontWeight = FontWeight.SemiBold,
                  color = extColors.accentText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = pinned.previewText ?: "",
                  style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                  color = extColors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              val canPin =
                chat?.type == "private" ||
                  chat?.type == "saved" ||
                  chat?.myRole == "owner" ||
                  chat?.myPermissions?.get("can_pin_messages") == true
              if (canPin) {
                IconButton(
                  onClick = { viewModel.unpinMessage(unpinForBoth = false) },
                  modifier = Modifier.testTag("pinned_bar_unpin_button"),
                ) {
                  Icon(
                    Icons.Default.Close,
                    contentDescription = "برداشتن سنجاق",
                    tint = extColors.textSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
            HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
          }

          if (chat?.isBanned == true) {
            Surface(color = BannedRed.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Default.GppBad, contentDescription = null, tint = BannedRed)
                Column {
                  Text(
                    text = "این گروه/کانال توسط مدیریت کاردینال مسدود شده است",
                    style = MaterialTheme.typography.labelMedium,
                    color = BannedRed,
                    fontWeight = FontWeight.Bold,
                  )
                  if (!chat.banReason.isNullOrBlank()) {
                    Text(
                      text = "دلیل: ${chat.banReason}",
                      style = MaterialTheme.typography.bodySmall,
                      color = BannedRed,
                    )
                  }
                }
              }
            }
          }

          if (chat?.type == "private" && (chat.isBlockedByMe || chat.hasBlockedMe)) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text =
                    if (chat.isBlockedByMe) "شما این کاربر را مسدود کرده‌اید."
                    else "ارسال پیام به این کاربر امکان‌پذیر نیست.",
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.weight(1f),
                )
                if (chat.isBlockedByMe && chat.peer != null) {
                  TextButton(
                    onClick = { viewModel.blockOrUnblockPeer(chat.peer.id, true) }
                  ) {
                    Text("رفع مسدودیت")
                  }
                }
              }
            }
          }
        }
      }
    },
    bottomBar = {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(extColors.topBarBackground)
            .windowInsetsPadding(WindowInsets.navigationBars)
      ) {
        val imeOnlyState: State<Int> = rememberEffectiveImeOnlyBottomPx()
        ImeHeightObserver(
          imeOnlyState = imeOnlyState,
          holdingHeightForImeOpen = holdingHeightForImeOpen,
          savedImeHeightPx = savedImeHeightPx,
          onImeHeightSettled = { heightPx ->
            if (heightPx != savedImeHeightPx) {
              mainViewModel.saveImeHeightPx(heightPx)
            }
          },
          onImeOpenedEnough = {
            if (holdingHeightForImeOpen) {
              holdingHeightForImeOpen = false
            }
          },
        )
        val feedback = state.errorMessage ?: state.infoMessage
        if (!feedback.isNullOrBlank()) {
          Surface(
            color =
              if (state.errorMessage != null) MaterialTheme.colorScheme.errorContainer
              else extColors.accentSoft,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = feedback,
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textPrimary,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = { viewModel.clearFeedback() }) {
                Icon(Icons.Default.Close, contentDescription = "بستن")
              }
            }
          }
        }

        if (state.isPreview) {
          HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .background(extColors.topBarBackground)
                .padding(horizontal = 16.dp, vertical = 10.dp),
          ) {
            val isChannelPreview = chat?.type == "channel"
            Button(
              onClick = {
                viewModel.joinFromPreview(inviteCode = chat?.inviteCode) {
                  mainViewModel.refreshChatsSilently()
                }
              },
              enabled = !state.isJoiningPreview,
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = extColors.accent,
                  contentColor = Color.White,
                ),
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag("preview_join_button"),
            ) {
              if (state.isJoiningPreview) {
                CircularProgressIndicator(
                  strokeWidth = 2.dp,
                  color = Color.White,
                  modifier = Modifier.size(20.dp),
                )
              } else {
                Text(
                  text = if (isChannelPreview) "عضویت در کانال" else "عضویت در گروه",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        } else if (showSearchBar) {
          HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(extColors.topBarBackground)
              .padding(horizontal = 8.dp, vertical = 6.dp)
              .testTag("chat_search_nav_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            ) {
              if (state.isSearching) {
                CircularProgressIndicator(
                  strokeWidth = 2.dp,
                  color = extColors.accent,
                  modifier = Modifier.size(16.dp),
                )
              }
              Text(
                text = when {
                  state.isSearching -> "در حال جست‌وجو..."
                  searchQuery.isBlank() -> "عبارت جست‌وجو را وارد کنید"
                  state.searchResults != null && searchMatches.isEmpty() -> "نتیجه‌ای یافت نشد"
                  searchMatches.isNotEmpty() ->
                    "نتیجه ${Formatters.formatInt(searchMatchIndex + 1)} از ${Formatters.formatInt(searchMatches.size)}"
                  else -> "جست‌وجو در گفتگو"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.searchResults != null && searchMatches.isEmpty()) extColors.textSecondary else extColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { jumpToSearchMatch(searchMatchIndex + 1) },
                enabled = searchMatches.size > 1,
                modifier = Modifier.testTag("chat_search_prev_match"),
              ) {
                Icon(
                  imageVector = Icons.Default.KeyboardArrowUp,
                  contentDescription = "نتیجه قبلی",
                  tint = if (searchMatches.size > 1) extColors.accentText else extColors.textDim,
                )
              }
              IconButton(
                onClick = { jumpToSearchMatch(searchMatchIndex - 1) },
                enabled = searchMatches.size > 1,
                modifier = Modifier.testTag("chat_search_next_match"),
              ) {
                Icon(
                  imageVector = Icons.Default.KeyboardArrowDown,
                  contentDescription = "نتیجه بعدی",
                  tint = if (searchMatches.size > 1) extColors.accentText else extColors.textDim,
                )
              }
            }
          }
        } else if (canSendMessage) {
          AnimatedVisibility(
            visible = state.replyTo != null || state.editingMessage != null,
            enter =
              if (com.example.CardinalApplication.effectiveUltraLowEnd)
                androidx.compose.animation.EnterTransition.None
              else androidx.compose.animation.expandVertically() + fadeIn(),
            exit =
              if (com.example.CardinalApplication.effectiveUltraLowEnd)
                androidx.compose.animation.ExitTransition.None
              else androidx.compose.animation.shrinkVertically() + fadeOut(),
          ) {
            Column(modifier = Modifier.fillMaxWidth().background(extColors.topBarBackground)) {
              HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
              Row(
                modifier = Modifier.fillMaxWidth().height(46.dp).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier.width(2.5.dp)
                      .height(28.dp)
                      .background(extColors.accent, RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text =
                      if (state.editingMessage != null) "در حال ویرایش پیام"
                      else "پاسخ به ${state.replyTo?.sender?.fullName ?: "پیام"}",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = extColors.accentText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = GlassButtonParser.formatPreview(
                      state.editingMessage?.body ?: state.replyTo?.body ?: "پیام رسانه‌ای"
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = extColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(onClick = { viewModel.cancelEditingOrReply() }) {
                  Icon(
                    Icons.Default.Close,
                    contentDescription = "لغو",
                    tint = extColors.textSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }

          ChatComposerBar(
            chatId = effectiveChatId,
            chat = chat,
            initialDraft = state.draftText,
            composerSyncNonce = state.composerSyncNonce,
            editingMessageId = state.editingMessage?.id,
            clearDraftSignal = clearDraftSignal,
            isEditing = state.editingMessage != null,
            isSilentSend = state.isSilentSend,
            slowModeWaitSeconds = state.slowModeWaitSeconds,
            showSendOptionsMenu = showSendOptionsMenu,
            trayMode = trayMode,
            preferredPanelMode = preferredPanelMode,
            onPanelModeChange = onPanelModeChange,
            holdingHeightForImeOpen = holdingHeightForImeOpen,
            savedImeHeightPx = savedImeHeightPx,
            imeOnlyState = imeOnlyState,
            recentEmojis = mainViewModel.recentEmojis.collectAsStateWithLifecycle().value,
            composerFocusRequester = composerFocusRequester,
            sendFabColor = activeThemeSpec.sendFab,
            onDraftSnapshot = { text ->
              draftTextRef.text = text
              viewModel.onDraftChanged(text)
            },
            onSend = { textToSend ->
              val isEditing = state.editingMessage != null
              viewModel.sendTextOrEdit(rawBodyOverride = textToSend)
              if (!isEditing && state.searchResults == null) {
                scope.launch { listState.scrollToItem(0) }
              }
            },
            onSendSilentOnce = { textToSend ->
              val isEditing = state.editingMessage != null
              viewModel.sendTextOrEdit(rawBodyOverride = textToSend, forceSilent = true)
              if (!isEditing && state.searchResults == null) {
                scope.launch { listState.scrollToItem(0) }
              }
            },
            onOpenSchedulePicker = {
              trayMode = InputTrayMode.NONE
              holdingHeightForImeOpen = false
              showSchedulePicker = true
            },
            onSetShowSendOptionsMenu = { showSendOptionsMenu = it },
            onToggleSilentSend = { viewModel.toggleSilentSend() },
            onOpenAttachSheet = {
              trayMode = InputTrayMode.NONE
              holdingHeightForImeOpen = false
              showAttachSheet = true
            },
            onOpenSpoilerDialog = {
              trayMode = InputTrayMode.NONE
              holdingHeightForImeOpen = false
              showSpoilerDialog = true
            },
            onTrayModeChange = { nextMode, holdHeight ->
              trayMode = nextMode
              holdingHeightForImeOpen = holdHeight
            },
            onRecordRecentEmoji = { emoji -> mainViewModel.recordRecentEmoji(emoji) },
            onGifSelected = { gif ->
              viewModel.sendGifMessage(context = context, gif = gif)
              if (state.searchResults == null) {
                scope.launch { listState.scrollToItem(0) }
              }
            },
            onPickLocalGif = {
              runCatching { localGifPicker.launch(arrayOf("video/*", "image/gif")) }
                .onFailure {
                  Toast.makeText(context, "باز کردن انتخابگر گیف امکان‌پذیر نشد.", Toast.LENGTH_SHORT).show()
                }
            },
            onVoiceRecorded = { recordedVoice ->
              viewModel.enqueueVoiceUpload(
                context = context,
                recordedVoice = recordedVoice,
                chatTitle = chat?.let { Formatters.chatDisplayTitle(it) },
              )
              if (state.searchResults == null) {
                scope.launch { listState.scrollToItem(0) }
              }
            },
          )
        } else if (isSupportBot) {
          Column(modifier = Modifier.fillMaxWidth().background(extColors.topBarBackground)) {
            HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
            Surface(
              color = Color(0x1F0EA5E9),
              border = BorderStroke(0.75.dp, Color(0x5538BDF8)),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "🛡️ ربات رسمی پشتیبانی کاردینال (${Formatters.ltrIsolate("@support")}) — فقط برای دریافت اعلان‌های امنیتی و اخطارهای رسمی مدیریت (فقط خواندنی).",
                  style = MaterialTheme.typography.bodySmall,
                  color = if (extColors.isDark) Color(0xFFBAE6FD) else Color(0xFF0369A1),
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        } else if (chat?.isBanned != true) {
          Column(modifier = Modifier.fillMaxWidth().background(extColors.topBarBackground)) {
            HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
            Box(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text =
                  if (chat?.type == "channel") "فقط مدیران کانال مجاز به انتشار پست هستند."
                  else "ارسال پیام برای اعضای عادی غیرفعال است.",
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textSecondary,
              )
            }
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
    ) {
      val bubbleMaxWidth =
        remember(screenWidthDp, chat?.type) {
          if (chat?.type == "channel") screenWidthDp * 0.88f
          else screenWidthDp * 0.78f
        }
      val hoistedOutgoingBrush =
        remember(activeThemeKey, extColors.isDark) {
          CardinalChatThemes.outgoingBrush(activeThemeKey, extColors.isDark)
        }
      val hoistedOutgoingTextColor =
        remember(activeThemeKey, extColors.isDark) {
          CardinalChatThemes.outgoingTextColor(activeThemeKey, extColors.isDark)
        }
      val hoistedOutgoingMetaColor =
        remember(activeThemeKey, extColors.isDark) {
          CardinalChatThemes.outgoingMetaColor(activeThemeKey, extColors.isDark)
        }

      ChatWallpaperBackground(
        wallpaperKey = wallpaperKey,
        isDark = extColors.isDark,
        modifier = Modifier.fillMaxSize(),
      )

      val displayedMessages = uniqueMessages
      val latestDisplayedMessages by rememberUpdatedState(displayedMessages)

      LaunchedEffect(
        effectiveChatId,
        state.isPreview,
        state.isDetachedWindow,
        state.hasMoreNewer,
        newestMessageId,
      ) {
        if (state.isPreview || effectiveChatId <= 0L) return@LaunchedEffect
        snapshotFlow {
          if (listState.isScrollInProgress) return@snapshotFlow null
          val visible = listState.layoutInfo.visibleItemsInfo
          var maxVisibleId = 0L
          for (i in visible.indices) {
            val id = visible[i].key as? Long ?: continue
            if (id > maxVisibleId) maxVisibleId = id
          }
          val firstIdx =
            if (visible.isNotEmpty()) visible[0].index else listState.firstVisibleItemIndex
          maxVisibleId to firstIdx
        }
          .filterNotNull()
          .distinctUntilChanged()
          .collectLatest { (maxVisibleId, firstIdx) ->
            if (maxVisibleId <= 0L) return@collectLatest
            delay(200L)
            val reachedBottom = !state.isDetachedWindow && !state.hasMoreNewer && firstIdx <= 1
            val targetReadId =
              if (reachedBottom) {
                maxOf(maxVisibleId, uniqueMessages.firstOrNull { it.id > 0L }?.id ?: maxVisibleId)
              } else {
                maxVisibleId
              }
            viewModel.markVisibleUpToRead(targetReadId, reachedBottomOfChat = reachedBottom)
          }
      }

      // Visible mention/reaction read tracking moved into ChatBottomFloatingBadges to isolate recompositions.

      if (state.isLoadingInitial && displayedMessages.isEmpty()) {
        CircularProgressIndicator(
          color = extColors.accent,
          modifier = Modifier.align(Alignment.Center),
        )
      } else if (displayedMessages.isEmpty()) {
        Surface(
          color = extColors.datePillBg,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.align(Alignment.Center).padding(24.dp),
        ) {
          Text(
            text = "هنوز پیامی ارسال نشده است. گفتگو را آغاز کنید!",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
          )
        }
      } else {
        val isReversed = true
        val groupingMeta =
          remember(displayedMessages, isReversed, chat?.type) {
            val count = displayedMessages.size
            val dayKeys = Array(count) { i -> Formatters.formatDayKey(displayedMessages[i].createdAt) }
            val dayHeaders = Array(count) { "" }
            val firstInGroup = BooleanArray(count) { true }
            val lastInGroup = BooleanArray(count) { true }
            for (i in 0 until count) {
              val curr = displayedMessages[i]
              val currKey = dayKeys[i]
              val aboveIdx = if (isReversed) i + 1 else i - 1
              val belowIdx = if (isReversed) i - 1 else i + 1
              val aboveMsg = if (aboveIdx in 0 until count) displayedMessages[aboveIdx] else null
              val belowMsg = if (belowIdx in 0 until count) displayedMessages[belowIdx] else null
              val aboveDay = if (aboveIdx in 0 until count) dayKeys[aboveIdx] else null
              val belowDay = if (belowIdx in 0 until count) dayKeys[belowIdx] else null
              if (currKey.isNotEmpty() && currKey != aboveDay) {
                dayHeaders[i] = Formatters.formatDayHeader(curr.createdAt)
              }
              val currSenderKey = if (curr.isMine && chat?.type != "channel") -999999L else (curr.senderId ?: curr.sender?.id ?: -1L)
              val aboveSenderKey =
                aboveMsg?.let { if (it.isMine && chat?.type != "channel") -999999L else (it.senderId ?: it.sender?.id ?: -1L) }
              val belowSenderKey =
                belowMsg?.let { if (it.isMine && chat?.type != "channel") -999999L else (it.senderId ?: it.sender?.id ?: -1L) }
              firstInGroup[i] =
                curr.messageType == "system" ||
                  aboveMsg == null ||
                  aboveMsg.messageType == "system" ||
                  currKey != aboveDay ||
                  currSenderKey != aboveSenderKey
              lastInGroup[i] =
                curr.messageType == "system" ||
                  belowMsg == null ||
                  belowMsg.messageType == "system" ||
                  currKey != belowDay ||
                  currSenderKey != belowSenderKey
            }
            Triple(dayHeaders, firstInGroup, lastInGroup)
          }
        val dayHeadersByIndex = groupingMeta.first
        val firstInGroupByIndex = groupingMeta.second
        val lastInGroupByIndex = groupingMeta.third

        val hoistedCurrentUserIsVerifiedBlue =
          (mainState.currentUser?.isVerifiedBlue == true) ||
            (mainState.meBadges?.isVerifiedBlue == true)
        val hoistedCurrentUserIsPremiumYellow =
          Formatters.isYellowBadgeActive(
            (mainState.currentUser?.isPremiumYellow == true) ||
              (mainState.meBadges?.isPremiumYellow == true),
            mainState.meBadges?.yellowBadgeExpiresAt
              ?: mainState.currentUser?.yellowBadgeExpiresAt,
          )
        val hoistedCurrentUserIsPremiumRed =
          Formatters.isRedBadgeActive(
            (mainState.currentUser?.isPremiumRed == true) ||
              (mainState.currentUser?.canAccessAnimeHome == true) ||
              (mainState.meBadges?.isPremiumRed == true) ||
              (mainState.meBadges?.canAccessAnimeHome == true),
            mainState.meBadges?.redBadgeExpiresAt
              ?: mainState.currentUser?.redBadgeExpiresAt,
          )
        val hoistedHighlightUsername =
          if (chat?.type == "group") mainState.currentUser?.username else null
        val quickReactEmoji =
          when (chat?.reactionsMode) {
            "none" -> null
            "some" -> {
              val allowed = chat.allowedReactions.orEmpty()
              when {
                allowed.isEmpty() -> "❤️"
                "❤️" in allowed -> "❤️"
                else -> allowed.firstOrNull()
              }
            }
            else -> "❤️"
          }

        val latestIsPreview by rememberUpdatedState(state.isPreview)
        val latestIsSupportBot by rememberUpdatedState(isSupportBot)
        val latestQuickReactEmoji by rememberUpdatedState(quickReactEmoji)
        val latestOpenMessageMenu by rememberUpdatedState(::openMessageMenu)
        val latestEnterSelection by rememberUpdatedState(::enterSelectionMode)
        val latestToggleSelect by rememberUpdatedState(::toggleSelectMessage)
        val latestOnOpenChat by rememberUpdatedState(onOpenChat)
        val latestOnOpenChatAtMessage by rememberUpdatedState(onOpenChatAtMessage)
        val latestChatTitle by rememberUpdatedState(chat?.let { Formatters.chatDisplayTitle(it) })
        val bubbleActions = remember(viewModel, mainViewModel, context, listState, scope, focusManager, keyboardController) {
          object : MessageBubbleActions {
            override fun onMenuClick(msg: MessageDto) = latestOpenMessageMenu(msg)
            override fun onEnterSelection(msg: MessageDto) = latestEnterSelection(msg)
            override fun onToggleSelect(msg: MessageDto) = latestToggleSelect(msg)
            override fun onSwipeReply(msg: MessageDto) {
              if (!latestIsPreview && msg.id > 0L && !latestIsSupportBot) viewModel.setReplyTo(msg)
            }
            override fun onReplyQuoteClick(replyId: Long) {
              viewModel.jumpToMessage(replyId) { foundId ->
                val idx = latestDisplayedMessages.indexOfFirst { it.id == foundId }
                if (idx >= 0) {
                  scope.launch {
                    listState.scrollToItem(idx)
                    highlightedMessageId = foundId
                  }
                }
              }
            }
            override fun onReactionToggle(msgId: Long, emoji: String) {
              if (!latestIsPreview && msgId > 0L) viewModel.toggleReaction(msgId, emoji)
            }
            override fun onQuickReact(msg: MessageDto) {
              val emoji = latestQuickReactEmoji
              if (!latestIsPreview && msg.id > 0L && !msg.isDeleted && emoji != null) {
                viewModel.toggleReaction(msg.id, emoji)
              }
            }
            override fun onQuickForward(msg: MessageDto) {
              forwardMessageIds = listOf(msg.id)
            }
            override fun onUsernameClick(uname: String) {
              mainViewModel.resolveUsername(uname) { targetChatId, postId, isPreviewTarget ->
                val cb = latestOnOpenChatAtMessage
                if (cb != null) cb(targetChatId, postId, isPreviewTarget)
                else latestOnOpenChat(targetChatId)
              }
            }
            override fun onPermalinkClick(handle: String, postId: Long) {
              mainViewModel.resolveUsername(handle, postId) { targetChatId, targetPostId, isPreviewTarget ->
                val cb = latestOnOpenChatAtMessage
                if (cb != null) cb(targetChatId, targetPostId, isPreviewTarget)
                else latestOnOpenChat(targetChatId)
              }
            }
            override fun onForwardedFromClick(ff: com.example.data.model.ForwardInfoDto) {
              when {
                ff.canOpen && ff.chatId != null && ff.chatId > 0L -> {
                  val targetPostId = ff.messageId ?: 0L
                  val isPreviewTarget = !ff.isMember && ff.isPublic
                  val cb = latestOnOpenChatAtMessage
                  if (cb != null) cb(ff.chatId, targetPostId, isPreviewTarget)
                  else latestOnOpenChat(ff.chatId)
                }
                ff.canOpen && ff.targetKind == "user" && ff.userId != null && ff.userId > 0L -> {
                  mainViewModel.openUserProfilePreview(ff.userId)
                }
                else -> {
                  Toast.makeText(
                    context,
                    "امکان مشاهده منبع به دلیل تنظیمات حریم خصوصی وجود ندارد.",
                    Toast.LENGTH_SHORT,
                  ).show()
                }
              }
            }
            override fun onHashtagClick(tag: String) {
              if (!latestIsPreview) {
                showSearchBar = true
                searchQuery = tag
                viewModel.searchMessages(tag)
              }
            }
            override fun onInviteCodeClick(code: String) {
              mainViewModel.openInvitePreview(code) { id -> latestOnOpenChat(id) }
            }
            override fun onUrlClick(url: String) {
              when (val target = AdTargetParser.parseRawUrl(url)) {
                is ParsedTarget.Invite ->
                  mainViewModel.openInvitePreview(target.code) { id -> latestOnOpenChat(id) }
                is ParsedTarget.Mention ->
                  mainViewModel.resolveUsername(target.handle, target.postId) { targetChatId, postId, isPreviewTarget ->
                    val cb = latestOnOpenChatAtMessage
                    if (cb != null) cb(targetChatId, postId, isPreviewTarget)
                    else latestOnOpenChat(targetChatId)
                  }
                is ParsedTarget.External -> {
                  val safeUrl = Formatters.resolveMediaUrl(target.url) ?: target.url
                  val scheme = runCatching { Uri.parse(safeUrl).scheme?.lowercase() }.getOrNull()
                  if (scheme in setOf("http", "https", "mailto", "tel")) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))) }
                  }
                }
                null -> {
                  val safeUrl = Formatters.resolveMediaUrl(url) ?: url
                  val scheme = runCatching { Uri.parse(safeUrl).scheme?.lowercase() }.getOrNull()
                  if (scheme in setOf("http", "https", "mailto", "tel")) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))) }
                  }
                }
              }
            }
            override fun onContactClick(contactUserId: Long) {
              if (!latestIsPreview && contactUserId > 0L) {
                mainViewModel.openUserProfilePreview(contactUserId)
              }
            }
            override fun onSenderClick(senderId: Long) {
              if (!latestIsPreview && senderId > 0L) {
                focusManager.clearFocus()
                keyboardController?.hide()
                mainViewModel.openUserProfilePreview(senderId)
              }
            }
            override fun onSeenByClick(msgId: Long) {
              if (!latestIsPreview && msgId > 0L) {
                viewModel.loadReaders(msgId)
                showSeenBySheet = true
              }
            }
            override fun onVotePoll(msgId: Long, idxs: List<Int>) {
              if (!latestIsPreview) viewModel.votePoll(msgId, idxs)
            }
            override fun onViewPollVoters(msgId: Long) {
              if (!latestIsPreview) {
                viewModel.loadPollVoters(msgId)
                showPollVotersDialog = true
              }
            }
            override fun onCancelMediaUpload(tempMessageId: Long) {
              viewModel.cancelMediaUpload(tempMessageId)
            }
            override fun onRetryMediaUpload(tempMessageId: Long) {
              viewModel.retryMediaUpload(context, tempMessageId, chatTitle = latestChatTitle)
            }
            override fun onDiscardMediaUpload(tempMessageId: Long) {
              viewModel.discardMediaUpload(tempMessageId)
            }
            override fun onClosePoll(msgId: Long) {
              if (!latestIsPreview) viewModel.closePoll(msgId)
            }
            override fun onSharedAnimeClick(card: com.example.data.anime.SharedAnimeCard) {
              if (latestTopLevelRedBadgeActive) {
                com.example.data.anime.AnimeShareCodec.pendingSharedAnimeToOpen = card
                val openFn = latestOnOpenAnimeHome
                if (openFn != null) openFn() else lockedSharedAnimeCard = card
              } else {
                lockedSharedAnimeCard = card
              }
            }
          }
        }

        val richTextCallbacks =
          remember(bubbleActions) {
            RichTextCallbacks(
              onUsernameClick = bubbleActions::onUsernameClick,
              onHashtagClick = bubbleActions::onHashtagClick,
              onPermalinkClick = bubbleActions::onPermalinkClick,
              onInviteCodeClick = bubbleActions::onInviteCodeClick,
              onUrlClick = bubbleActions::onUrlClick,
            )
          }
        val typography = MaterialTheme.typography
        val bubbleTextStyles =
          remember(typography) {
            BubbleTextStyles(
              systemPill = typography.labelSmall.copy(fontSize = 12.sp),
              datePill = typography.labelSmall.copy(fontSize = 11.5.sp),
              senderName = typography.labelMedium.copy(fontSize = 13.sp),
              replySender = typography.labelSmall.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
              replyBody = typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
              statusEmoji = TextStyle(fontSize = 12.5.sp),
            )
          }

        val swipeReplyState = remember(effectiveChatId) { SwipeReplyState() }
        val swipeTriggerPx = remember(density) { with(density) { 54.dp.toPx() } }
        val swipeMaxDragPx = remember(density) { with(density) { 82.dp.toPx() } }
        val canSwipeGlobally = canSendMessage && !isSupportBot && !isSelectionMode && !state.isPreview
        val latestBubbleActions by rememberUpdatedState(bubbleActions)
        val latestIsSelectionMode by rememberUpdatedState(isSelectionMode)
        val latestSelectedIds by rememberUpdatedState(selectedMessageIds)
        var listViewportHeightPx by remember { mutableIntStateOf(0) }
        val edgeScrollZonePx = remember(density) { with(density) { 64.dp.toPx() } }
        val edgeScrollStepPx = remember(density) { with(density) { 10.dp.toPx() } }

        val messageById = remember(displayedMessages) { displayedMessages.associateBy { it.id } }
        val latestMessageById by rememberUpdatedState(messageById)
        val scrollQuery = remember(listState) { { listState.isScrollInProgress } }
        CompositionLocalProvider(LocalIsChatScrolling provides scrollQuery) {
        LazyColumn(
          state = listState,
          reverseLayout = isReversed,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(0.dp),
          modifier =
            Modifier.fillMaxSize()
              .onSizeChanged { listViewportHeightPx = it.height }
              .pointerInput(effectiveChatId, isReversed, listState) {
                fun findMessageIdAtY(y: Float): Long? {
                  val layoutInfo = listState.layoutInfo
                  val mainAxisPos =
                    if (isReversed) {
                      (listViewportHeightPx.toFloat() - y) + layoutInfo.viewportStartOffset
                    } else {
                      y + layoutInfo.viewportStartOffset
                    }
                  val visible = layoutInfo.visibleItemsInfo
                  for (i in visible.indices) {
                    val info = visible[i]
                    if (mainAxisPos >= info.offset && mainAxisPos <= info.offset + info.size) {
                      return (info.key as? Long)?.takeIf { it > 0L }
                    }
                  }
                  return null
                }

                var dragAnchorIndex = -1
                var dragBaseSelection: Set<Long> = emptySet()
                var lastCrossedId: Long? = null
                var dragFingerY = 0f
                var autoScrollJob: kotlinx.coroutines.Job? = null

                fun applyRangeAtY(y: Float) {
                  val hitId = findMessageIdAtY(y) ?: return
                  val msgs = latestDisplayedMessages
                  val hitIdx = msgs.indexOfFirst { it.id == hitId }
                  if (hitIdx < 0 || dragAnchorIndex < 0) return
                  val lo = minOf(dragAnchorIndex, hitIdx)
                  val hi = maxOf(dragAnchorIndex, hitIdx)
                  val rangeIds =
                    msgs.subList(lo, hi + 1)
                      .filter { isSelectableMessage(it) }
                      .map { it.id }
                      .toSet()
                  val next = dragBaseSelection + rangeIds
                  if (next != latestSelectedIds) {
                    selectedMessageIds = next
                    if (hitId != lastCrossedId) {
                      lastCrossedId = hitId
                      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                  }
                }

                detectDragGesturesAfterLongPress(
                  onDragStart = { startOffset ->
                    if (latestIsPreview) return@detectDragGesturesAfterLongPress
                    val hitId = findMessageIdAtY(startOffset.y) ?: return@detectDragGesturesAfterLongPress
                    val msgs = latestDisplayedMessages
                    val hitIdx = msgs.indexOfFirst { it.id == hitId }
                    val hitMsg = msgs.getOrNull(hitIdx) ?: return@detectDragGesturesAfterLongPress
                    if (!isSelectableMessage(hitMsg)) return@detectDragGesturesAfterLongPress
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    dragAnchorIndex = hitIdx
                    dragFingerY = startOffset.y
                    lastCrossedId = hitId
                    if (!latestIsSelectionMode) {
                      isSelectionMode = true
                      dragBaseSelection = setOf(hitId)
                      selectedMessageIds = dragBaseSelection
                    } else {
                      dragBaseSelection =
                        if (hitId in latestSelectedIds) latestSelectedIds
                        else latestSelectedIds + hitId
                      selectedMessageIds = dragBaseSelection
                    }
                    autoScrollJob?.cancel()
                    autoScrollJob =
                      scope.launch {
                        while (true) {
                          val h = listViewportHeightPx.toFloat()
                          if (h > 0f) {
                            val scrollDelta =
                              when {
                                dragFingerY < edgeScrollZonePx -> if (isReversed) edgeScrollStepPx else -edgeScrollStepPx
                                dragFingerY > h - edgeScrollZonePx -> if (isReversed) -edgeScrollStepPx else edgeScrollStepPx
                                else -> 0f
                              }
                            if (scrollDelta != 0f) {
                              listState.scrollBy(scrollDelta)
                              applyRangeAtY(dragFingerY)
                            }
                          }
                          delay(16L)
                        }
                      }
                  },
                  onDrag = { change, _ ->
                    if (dragAnchorIndex < 0) return@detectDragGesturesAfterLongPress
                    change.consume()
                    dragFingerY = change.position.y
                    applyRangeAtY(dragFingerY)
                  },
                  onDragEnd = {
                    autoScrollJob?.cancel()
                    autoScrollJob = null
                    dragAnchorIndex = -1
                    lastCrossedId = null
                  },
                  onDragCancel = {
                    autoScrollJob?.cancel()
                    autoScrollJob = null
                    dragAnchorIndex = -1
                    lastCrossedId = null
                  },
                )
              }
              .pointerInput(effectiveChatId, canSwipeGlobally, listState, swipeTriggerPx, swipeMaxDragPx) {
                if (!canSwipeGlobally) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                  val down = awaitFirstDown(requireUnconsumed = false)
                  var dxAccum = 0f
                  var dyAccum = 0f
                  var locked = false
                  while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.changedToUpIgnoreConsumed()) break
                    val delta = change.positionChange()
                    dxAccum += delta.x
                    dyAccum += delta.y
                    if (abs(dyAccum) > touchSlop * 0.5f && abs(dyAccum) > abs(dxAccum)) break
                    if (dxAccum > touchSlop && abs(dxAccum) > abs(dyAccum)) break
                    if (dxAccum < -touchSlop && abs(dxAccum) > abs(dyAccum)) {
                      locked = true
                      change.consume()
                      break
                    }
                  }
                  if (locked) {
                    val layoutInfo = listState.layoutInfo
                    val mainAxisPos = (size.height - down.position.y) + layoutInfo.viewportStartOffset
                    val visible = layoutInfo.visibleItemsInfo
                    var hitKey: Long = -1L
                    for (i in visible.indices) {
                      val info = visible[i]
                      if (mainAxisPos >= info.offset && mainAxisPos <= info.offset + info.size) {
                        hitKey = info.key as? Long ?: -1L
                        break
                      }
                    }
                    if (hitKey <= 0L) return@awaitEachGesture
                    val targetMsg = latestMessageById[hitKey]
                    if (
                      targetMsg == null ||
                        targetMsg.isDeleted ||
                        targetMsg.messageType == "deleted" ||
                        targetMsg.messageType == "system"
                    ) {
                      return@awaitEachGesture
                    }
                    val activeId = targetMsg.id
                    var hapticFired = false
                    var dragOffset = (dxAccum + touchSlop).coerceIn(-swipeMaxDragPx, 0f)
                    swipeReplyState.resetJob?.cancel()
                    swipeReplyState.targetMessageId = activeId
                    swipeReplyState.offsetPx = dragOffset
                    try {
                      while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                          val shouldTrigger = dragOffset <= -swipeTriggerPx
                          val startVal = dragOffset
                          swipeReplyState.resetJob?.cancel()
                          swipeReplyState.resetJob =
                            scope.launch {
                              try {
                                animate(
                                  initialValue = startVal,
                                  targetValue = 0f,
                                  animationSpec =
                                    spring(
                                      dampingRatio = Spring.DampingRatioMediumBouncy,
                                      stiffness = Spring.StiffnessMedium,
                                    ),
                                ) { value, _ ->
                                  if (swipeReplyState.targetMessageId == activeId) {
                                    swipeReplyState.offsetPx = value
                                  }
                                }
                              } finally {
                                if (swipeReplyState.targetMessageId == activeId) {
                                  swipeReplyState.offsetPx = 0f
                                  swipeReplyState.targetMessageId = -1L
                                }
                              }
                            }
                          if (shouldTrigger) {
                            latestBubbleActions.onSwipeReply(targetMsg)
                          }
                          break
                        }
                        val deltaX = change.positionChange().x
                        change.consume()
                        val resistance = if (dragOffset <= -swipeTriggerPx) 0.35f else 0.9f
                        dragOffset = (dragOffset + deltaX * resistance).coerceIn(-swipeMaxDragPx, 0f)
                        swipeReplyState.offsetPx = dragOffset
                        if (dragOffset <= -swipeTriggerPx && !hapticFired) {
                          hapticFired = true
                          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else if (dragOffset > -swipeTriggerPx * 0.85f) {
                          hapticFired = false
                        }
                      }
                    } catch (e: CancellationException) {
                      val startVal = dragOffset
                      swipeReplyState.resetJob?.cancel()
                      swipeReplyState.resetJob =
                        scope.launch {
                          try {
                            animate(
                              initialValue = startVal,
                              targetValue = 0f,
                              animationSpec =
                                spring(
                                  dampingRatio = Spring.DampingRatioMediumBouncy,
                                  stiffness = Spring.StiffnessMedium,
                                ),
                            ) { value, _ ->
                              if (swipeReplyState.targetMessageId == activeId) {
                                swipeReplyState.offsetPx = value
                              }
                            }
                          } finally {
                            if (swipeReplyState.targetMessageId == activeId) {
                              swipeReplyState.offsetPx = 0f
                              swipeReplyState.targetMessageId = -1L
                            }
                          }
                        }
                      throw e
                    }
                  }
                }
              }
              .testTag("chat_messages_list"),
        ) {
          itemsIndexed(
            items = displayedMessages,
            key = { _, msg -> msg.id },
            contentType = { index, msg ->
              val isGroupChat = chat?.type == "group"
              when {
                msg.messageType == "system" -> 0
                msg.isDeleted || msg.messageType == "deleted" -> 1
                msg.messageType == "text" && isGroupChat -> {
                  val first = firstInGroupByIndex.getOrElse(index) { true }
                  val last = lastInGroupByIndex.getOrElse(index) { true }
                  val msgSenderIdHint = msg.senderId ?: msg.sender?.id
                  val badgeHint = msgSenderIdHint?.let { id -> mainState.activeChatSenderBadges[id] ?: state.senderBadges[id] }
                  val hasVipBorderHint =
                    !msg.isMine &&
                      ((badgeHint?.isVerifiedBlue ?: (msg.sender?.isVerifiedBlue == true)) ||
                        (badgeHint?.isPremiumYellow ?: (msg.sender?.isPremiumYellow == true)))
                  val baseType =
                    when {
                      msg.isMine && last -> 2
                      msg.isMine -> 11
                      first && last -> 3
                      first -> 12
                      last -> 13
                      else -> 14
                    }
                  if (hasVipBorderHint) baseType + 20 else baseType
                }
                msg.messageType == "text" && msg.isMine -> 2
                msg.messageType == "text" -> 3
                msg.messageType == "image" || msg.messageType == "image_link" -> 4
                msg.messageType == "video" || msg.messageType == "video_link" -> 5
                msg.messageType == "gif_link" -> 6
                msg.messageType == "audio" || msg.messageType == "voice" || msg.messageType == "voice_link" -> 7
                msg.messageType == "poll" -> 8
                msg.messageType == "contact" -> 9
                else -> 10
              }
            },
          ) { index, msg ->
            val dayLabel = dayHeadersByIndex.getOrElse(index) { "" }
            val isFirstInGroup = firstInGroupByIndex.getOrElse(index) { true }
            val isLastInGroup = lastInGroupByIndex.getOrElse(index) { true }
            val showUnreadDivider = unreadDividerMessageId == msg.id && state.sessionUnreadCount > 0
            val needsHeaderWrapper = dayLabel.isNotEmpty() || showUnreadDivider
            val itemTopPad = if (dayLabel.isNotEmpty()) 0.dp else if (isFirstInGroup) 10.dp else 3.dp
            val rawReactions = mainState.activeChatReactions[msg.id] ?: msg.reactions
            val liveReactions =
              remember(rawReactions) {
                if (rawReactions.isNullOrEmpty()) ImmutableReactions.Empty else ImmutableReactions(rawReactions)
              }
            val msgSenderId = msg.senderId ?: msg.sender?.id
            val liveSenderBadge =
              msgSenderId?.let { id ->
                mainState.activeChatSenderBadges[id] ?: state.senderBadges[id]
              }
            val liveViews = mainState.activeChatViews[msg.id] ?: msg.viewsCount
            val livePoll = mainState.activeChatPolls[msg.id] ?: msg.poll
            val effectiveMsg =
              remember(msg, liveViews, livePoll) {
                if (liveViews != msg.viewsCount || livePoll != msg.poll) {
                  msg.copy(viewsCount = liveViews, poll = livePoll)
                } else {
                  msg
                }
              }
            val canClosePoll =
              msg.isMine ||
                chat?.myRole == "owner" ||
                chat?.myRole == "admin"
            val curUser = mainState.currentUser

            if (!needsHeaderWrapper) {
              MessageBubbleItem(
                message = effectiveMsg,
                reactions = liveReactions,
                chatType = chat?.type ?: "private",
                themeKey = activeThemeKey,
                outgoingBrush = hoistedOutgoingBrush,
                outgoingTextColor = hoistedOutgoingTextColor,
                outgoingMetaColor = hoistedOutgoingMetaColor,
                messageFontSizeSp = messageFontSize,
                signMessages = chat?.signMessages == true,
                allowGlassMessages = chat?.allowGlassMessages == true,
                protectContent = chat?.protectContent == true,
                canReply = canSendMessage && !isSupportBot && msg.id > 0L,
                canClosePoll = canClosePoll,
                canQuickReact = !state.isPreview && msg.id > 0L && !msg.isDeleted && quickReactEmoji != null,
                canQuickForward = !state.isPreview && chat?.type == "channel" && !msg.isDeleted && chat.protectContent != true && msg.id > 0L,
                isFirstInGroup = isFirstInGroup,
                isLastInGroup = isLastInGroup,
                maxBubbleWidth = bubbleMaxWidth,
                liveSenderBadge = liveSenderBadge,
                currentUserName = curUser?.fullName,
                currentUserAvatarUrl = curUser?.avatarUrl,
                currentUserAvatarColor = curUser?.avatarColor,
                currentUserAvatarIsHeavy = curUser?.avatarIsHeavy == true,
                currentUserIsSupportBot = curUser?.isSupportBot == true,
                currentUserIsVerifiedBlue = hoistedCurrentUserIsVerifiedBlue,
                currentUserIsPremiumYellow = hoistedCurrentUserIsPremiumYellow,
                currentUserIsPremiumRed = hoistedCurrentUserIsPremiumRed,
                peerMaxReadId = peerMaxReadId,
                peerMaxDeliveredId = peerMaxDeliveredId,
                isSelectionMode = isSelectionMode,
                isSelected = msg.id in selectedMessageIds,
                isHighlighted = highlightedMessageId == msg.id,
                highlightUsername = hoistedHighlightUsername,
                swipeReplyState = swipeReplyState,
                swipeTriggerPx = swipeTriggerPx,
                pendingUpload = pendingUploads[msg.id],
                downloadedRecordOverride = null,
                downloadTaskStateOverride = null,
                isGifSavedOverride = null,
                downloadPrefsOverride = screenDownloadPrefs,
                actions = bubbleActions,
                richTextCallbacks = richTextCallbacks,
                textStyles = bubbleTextStyles,
                modifier = Modifier.padding(top = itemTopPad),
              )
            } else {
              Column(
                modifier = Modifier.fillMaxWidth().padding(top = itemTopPad)
              ) {
                if (dayLabel.isNotEmpty()) {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Box(
                      modifier =
                        Modifier
                          .background(extColors.datePillBg, PillShape)
                          .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                      Text(
                        text = dayLabel,
                        style = bubbleTextStyles.datePill,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                      )
                    }
                  }
                }
                if (showUnreadDivider) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    HorizontalDivider(
                      modifier = Modifier.weight(1f),
                      thickness = 0.75.dp,
                      color = extColors.accent.copy(alpha = 0.4f),
                    )
                    Surface(
                      color = extColors.accentSoft,
                      shape = PillShape,
                      border = BorderStroke(0.5.dp, extColors.accent.copy(alpha = 0.35f)),
                    ) {
                      Text(
                        text = "${Formatters.formatInt(state.sessionUnreadCount)} پیام جدید",
                        style = bubbleTextStyles.datePill,
                        fontWeight = FontWeight.SemiBold,
                        color = extColors.accentText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                      )
                    }
                    HorizontalDivider(
                      modifier = Modifier.weight(1f),
                      thickness = 0.75.dp,
                      color = extColors.accent.copy(alpha = 0.4f),
                    )
                  }
                }
                MessageBubbleItem(
                  message = effectiveMsg,
                  reactions = liveReactions,
                  chatType = chat?.type ?: "private",
                  themeKey = activeThemeKey,
                  outgoingBrush = hoistedOutgoingBrush,
                  outgoingTextColor = hoistedOutgoingTextColor,
                  outgoingMetaColor = hoistedOutgoingMetaColor,
                  messageFontSizeSp = messageFontSize,
                  signMessages = chat?.signMessages == true,
                  allowGlassMessages = chat?.allowGlassMessages == true,
                  protectContent = chat?.protectContent == true,
                  canReply = canSendMessage && !isSupportBot && msg.id > 0L,
                  canClosePoll = canClosePoll,
                  canQuickReact = !state.isPreview && msg.id > 0L && !msg.isDeleted && quickReactEmoji != null,
                  canQuickForward = !state.isPreview && chat?.type == "channel" && !msg.isDeleted && chat.protectContent != true && msg.id > 0L,
                  isFirstInGroup = isFirstInGroup,
                  isLastInGroup = isLastInGroup,
                  maxBubbleWidth = bubbleMaxWidth,
                  liveSenderBadge = liveSenderBadge,
                  currentUserName = curUser?.fullName,
                  currentUserAvatarUrl = curUser?.avatarUrl,
                  currentUserAvatarColor = curUser?.avatarColor,
                  currentUserAvatarIsHeavy = curUser?.avatarIsHeavy == true,
                  currentUserIsSupportBot = curUser?.isSupportBot == true,
                  currentUserIsVerifiedBlue = hoistedCurrentUserIsVerifiedBlue,
                  currentUserIsPremiumYellow = hoistedCurrentUserIsPremiumYellow,
                  currentUserIsPremiumRed = hoistedCurrentUserIsPremiumRed,
                  peerMaxReadId = peerMaxReadId,
                  peerMaxDeliveredId = peerMaxDeliveredId,
                  isSelectionMode = isSelectionMode,
                  isSelected = msg.id in selectedMessageIds,
                  isHighlighted = highlightedMessageId == msg.id,
                  highlightUsername = hoistedHighlightUsername,
                  swipeReplyState = swipeReplyState,
                  swipeTriggerPx = swipeTriggerPx,
                  pendingUpload = pendingUploads[msg.id],
                  downloadedRecordOverride = null,
                  downloadTaskStateOverride = null,
                  isGifSavedOverride = null,
                  downloadPrefsOverride = screenDownloadPrefs,
                  actions = bubbleActions,
                  richTextCallbacks = richTextCallbacks,
                  textStyles = bubbleTextStyles,
                )
              }
            }
          }
          if (state.isLoadingOlder) {
            item(key = "loading_older", contentType = "loading") {
              Box(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator(color = extColors.accent, modifier = Modifier.size(22.dp))
              }
            }
          } else if (state.loadOlderError != null) {
            item(key = "retry_older", contentType = "retry") {
              Box(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                contentAlignment = Alignment.Center,
              ) {
                AssistChip(
                  onClick = { viewModel.loadOlderMessages() },
                  label = { Text("تلاش مجدد برای پیام‌های قدیمی‌تر") },
                  leadingIcon = {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                  },
                )
              }
            }
          }
        }
        }
      }

      ChatBottomFloatingBadges(
        mainViewModel = mainViewModel,
        effectiveChatId = effectiveChatId,
        chat = chat,
        isPreview = state.isPreview,
        isDetachedWindow = state.isDetachedWindow,
        hasSearchResults = state.searchResults != null,
        showScrollToBottomState = showScrollToBottomState,
        pendingNewCount = pendingNewCount,
        listState = listState,
        scope = scope,
        onJumpToMessage = { targetId ->
          viewModel.jumpToMessage(targetId) { foundId ->
            val idx = latestDisplayedMessages.indexOfFirst { it.id == foundId }
            if (idx >= 0) {
              scope.launch {
                listState.scrollToItem(idx)
                highlightedMessageId = foundId
              }
            }
          }
        },
        onScrollToBottom = {
          pendingNewCount = 0
          if (state.isDetachedWindow) {
            viewModel.snapBackToLatest()
          }
          scope.launch { listState.scrollToItem(0) }
        },
        modifier = Modifier.align(Alignment.BottomEnd),
      )
    }
  }
    }
  }

  if (showPreviewInfoSheet && state.isPreview && chat != null) {
    val previewHeader = mainViewModel.currentChatHeaderLiveSlice(effectiveChatId)
    val previewBadge = previewHeader.chatBadge
    val isVerifiedBlue =
      isSupportBot || isSaved || (previewBadge?.isVerifiedBlue ?: chat.effectiveIsVerifiedBlue())
    val previewYellowRaw =
      !isSaved &&
        (previewBadge?.isPremiumYellow ?: (chat.isPremiumYellow || chat.peer?.isPremiumYellow == true))
    val previewYellowExpiry =
      previewBadge?.yellowBadgeExpiresAt ?: chat.peer?.yellowBadgeExpiresAt ?: chat.yellowBadgeExpiresAt
    val isPremiumYellow =
      remember(previewYellowRaw, previewYellowExpiry) {
        Formatters.isYellowBadgeActive(previewYellowRaw, previewYellowExpiry)
      }
    val previewRedRaw =
      chat.type == "private" &&
        !isSaved &&
        !isSupportBot &&
        (previewBadge?.isPremiumRed ?: (chat.isPremiumRed || chat.peer?.isPremiumRed == true || chat.peer?.canAccessAnimeHome == true))
    val previewRedExpiry =
      previewBadge?.redBadgeExpiresAt ?: chat.peer?.redBadgeExpiresAt ?: chat.redBadgeExpiresAt
    val isPremiumRed =
      remember(previewRedRaw, previewRedExpiry) {
        Formatters.isRedBadgeActive(previewRedRaw, previewRedExpiry)
      }
    val previewSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showPreviewInfoSheet = false },
      sheetState = previewSheetState,
      containerColor = extColors.topBarBackground,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        CardinalAvatar(
          title = title,
          avatarUrl = chat.avatarUrl?.ifBlank { null },
          avatarColor = chat.avatarColor?.ifBlank { null },
          avatarIsHeavy = chat.avatarIsHeavy,
          ringStyle =
            resolveAvatarRingStyle(
              isVerifiedBlue = isVerifiedBlue,
              isPremiumYellow = isPremiumYellow,
            ),
          size = 84.dp,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          VerifiedBadgesRow(
            isVerifiedBlue = isVerifiedBlue,
            isPremiumYellow = isPremiumYellow,
            badgeSize = 18.dp,
            isPremiumRed = isPremiumRed,
          )
        }
        val publicUsername = chat.channelUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
        if (publicUsername != null) {
          Text(
            text = Formatters.ltrIsolate("@$publicUsername"),
            style = MaterialTheme.typography.bodyMedium,
            color = extColors.accentText,
          )
        }
        Text(
          text =
            if (chat.type == "channel") "${Formatters.formatInt(chat.memberCount)} مشترک"
            else "${Formatters.formatInt(chat.memberCount)} عضو",
          style = MaterialTheme.typography.bodySmall,
          color = extColors.textSecondary,
        )
        val desc = chat.description?.trim()
        if (!desc.isNullOrBlank()) {
          Surface(
            color = extColors.groupedBackground,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.5.dp, extColors.divider),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          ) {
            Text(
              text = desc,
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textPrimary,
              modifier = Modifier.padding(14.dp),
            )
          }
        }
        Spacer(Modifier.height(6.dp))
        Button(
          onClick = {
            showPreviewInfoSheet = false
            viewModel.joinFromPreview(inviteCode = chat.inviteCode) {
              mainViewModel.refreshChatsSilently()
            }
          },
          enabled = !state.isJoiningPreview,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = extColors.accent,
              contentColor = Color.White,
            ),
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("preview_sheet_join_button"),
        ) {
          Text(
            text = if (chat.type == "channel") "عضویت در کانال" else "عضویت در گروه",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Spacer(Modifier.height(8.dp))
      }
    }
  }

  if (showAttachSheet) {
    TelegramStyleAttachSheet(
      canCreatePoll = chat?.type == "group" || chat?.type == "channel",
      contacts = state.contacts,
      initialSilent = state.isSilentSend,
      onDismiss = { showAttachSheet = false },
      onLoadContacts = { viewModel.loadContactsForShare() },
      onOpenCreatePoll = {
        showAttachSheet = false
        showCreatePollDialog = true
      },
      onSendContact = { contactId ->
        showAttachSheet = false
        viewModel.sendContactMessage(contactId)
      },
      onSendLink = { url, type, caption ->
        showAttachSheet = false
        viewModel.sendMediaLink(url, type, caption)
        if (state.searchResults == null) {
          scope.launch { listState.scrollToItem(0) }
        }
      },
      onEnqueueUploads = { uris, caption, sendAsFile, sendAsGif, isSilent ->
        viewModel.enqueueMultipleMediaUploads(
          context = context,
          uris = uris,
          caption = caption,
          chatTitle = chat?.let { Formatters.chatDisplayTitle(it) },
          sendAsFile = sendAsFile,
          sendAsGif = sendAsGif,
          forceSilent = isSilent,
        )
        if (state.searchResults == null) {
          scope.launch { listState.scrollToItem(0) }
        }
      },
    )
  }

  if (showSpoilerDialog) {
    SendSpoilerMessageDialog(
      onDismiss = { showSpoilerDialog = false },
      onSend = { bodyText ->
        showSpoilerDialog = false
        viewModel.sendQuickMessage(bodyText)
      },
    )
  }

  if (showContactPickerDialog) {
    CardinalAlertDialog(
      onDismissRequest = { showContactPickerDialog = false },
      title = { Text("انتخاب مخاطب برای اشتراک‌گذاری") },
      text = {
        if (state.contacts.isEmpty()) {
          Text("مخاطبی در دفترچه شما ثبت نشده است.")
        } else {
          val uniqueContacts = remember(state.contacts) { state.contacts.distinctBy { it.id } }
          LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
            items(uniqueContacts, key = { it.id }, contentType = { "share_contact" }) { contact ->
              ListItem(
                headlineContent = { Text(contact.customName ?: contact.fullName) },
                supportingContent = {
                  val baseMeta = listOfNotNull(contact.phone, contact.username?.let { "@$it" }).joinToString(" • ")
                  Text(
                    text =
                      if (contact.canShareContact) baseMeta
                      else "${baseMeta.ifBlank { "شماره پنهان" }} • محدودیت حریم خصوصی",
                    color =
                      if (contact.canShareContact) MaterialTheme.colorScheme.onSurfaceVariant
                      else MaterialTheme.colorScheme.error,
                  )
                },
                trailingContent =
                  if (!contact.canShareContact) {
                    {
                      Icon(
                        Icons.Default.Lock,
                        contentDescription = "محدودیت اشتراک شماره",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  } else null,
                modifier =
                  Modifier.clickable {
                    showContactPickerDialog = false
                    viewModel.sendContactMessage(contact.id)
                  },
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showContactPickerDialog = false }) { Text("بستن") }
      },
    )
  }

  val menuMsg = selectedMessageForMenu
  if (menuMsg != null && !menuMsg.isDeleted && menuMsg.messageType != "system") {
    val canEdit =
      menuMsg.messageType != "contact" &&
        menuMsg.messageType != "deleted" &&
        if (chat?.type == "channel") {
          menuMsg.isMine ||
            (chat.myPermissions?.get("can_edit_messages") == true) ||
            chat.myRole == "owner"
        } else {
          // v3.0.1 strict rule: in PV, saved messages, and groups only the original sender can edit.
          menuMsg.isMine
        }
    val canDelete =
      menuMsg.isMine ||
        (chat?.myPermissions?.get("can_delete_messages") == true) ||
        chat?.myRole == "owner"
    val canPin =
      chat?.type == "private" ||
        chat?.type == "saved" ||
        chat?.myRole == "owner" ||
        (chat?.myPermissions?.get("can_pin_messages") == true)
    val isPinnedMsg = chat?.pinnedMessage?.id == menuMsg.id
    val reactionsAllowed = chat?.reactionsMode != "none"
    val allowedEmojis =
      if (chat?.reactionsMode == "some" && !chat.allowedReactions.isNullOrEmpty()) {
        chat.allowedReactions
      } else {
        CardinalConstants.AVAILABLE_REACTIONS
      }
    val msgReactions = mainState.activeChatReactions[menuMsg.id] ?: menuMsg.reactions.orEmpty()
    val myReactedSet = msgReactions.filter { it.reactedByMe }.map { it.emoji }.toSet()
    val copyPayload =
      menuMsg.body?.takeIf { it.isNotBlank() } ?: menuMsg.media?.url?.takeIf { it.isNotBlank() }
    val canCopy = chat?.protectContent != true && !copyPayload.isNullOrBlank()
    val canForward = chat?.protectContent != true

    val revealAnim = remember(menuMsg.id) { Animatable(0f) }
    LaunchedEffect(menuMsg.id) {
      revealAnim.animateTo(1f, tween(durationMillis = 155, easing = FastOutSlowInEasing))
    }
    val revealProgress = revealAnim.value

    Dialog(
      onDismissRequest = { selectedMessageForMenu = null },
      properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f * revealProgress))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) {
              selectedMessageForMenu = null
            }
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier.widthIn(max = 336.dp)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .graphicsLayer {
                val scale = 0.94f + 0.06f * revealProgress
                scaleX = scale
                scaleY = scale
                alpha = revealProgress
              }
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
              ) {},
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (reactionsAllowed && allowedEmojis.isNotEmpty()) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = extColors.topBarBackground,
              border = BorderStroke(0.5.dp, extColors.divider),
              shadowElevation = if (com.example.CardinalApplication.effectiveLowRam) 0.dp else 8.dp,
              modifier = Modifier.testTag("message_menu_reactions"),
            ) {
              Row(
                modifier =
                  Modifier.horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                allowedEmojis.forEach { emoji ->
                  val isMineReaction = emoji in myReactedSet
                  Surface(
                    shape = CircleShape,
                    color = if (isMineReaction) extColors.accentSoft else Color.Transparent,
                    modifier =
                      Modifier.size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                          selectedMessageForMenu = null
                          viewModel.toggleReaction(menuMsg.id, emoji)
                        },
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(text = emoji, fontSize = 21.sp)
                    }
                  }
                }
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = extColors.topBarBackground,
            border = BorderStroke(0.5.dp, extColors.divider),
            shadowElevation = if (com.example.CardinalApplication.effectiveLowRam) 0.dp else 6.dp,
            modifier = Modifier.widthIn(min = 210.dp, max = 300.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
              Box(
                modifier =
                  Modifier.width(2.5.dp)
                    .height(34.dp)
                    .background(extColors.accent, RoundedCornerShape(2.dp))
              )
              Column(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = menuMsg.sender?.fullName ?: if (menuMsg.isMine) "شما" else title,
                  style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                  fontWeight = FontWeight.SemiBold,
                  color = extColors.accentText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    menuMsg.body?.takeIf { it.isNotBlank() }
                      ?: when (menuMsg.messageType) {
                        "image_link" -> "لینک تصویر"
                        "video_link" -> "لینک ویدیو"
                        "voice_link" -> Formatters.formatVoicePreview(menuMsg.media?.durationSec)
                        "file_link" ->
                          if (menuMsg.media?.isVoice == true) Formatters.formatVoicePreview(menuMsg.media.durationSec)
                          else "فایل پیوست"
                        "contact" -> "کارت مخاطب: ${menuMsg.contact?.fullName ?: ""}"
                        else -> "پیام"
                      },
                  style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                  color = extColors.textPrimary,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = extColors.topBarBackground,
            border = BorderStroke(0.5.dp, extColors.divider),
            shadowElevation = if (com.example.CardinalApplication.effectiveLowRam) 0.dp else 10.dp,
            modifier = Modifier.width(218.dp).testTag("message_context_menu"),
          ) {
            Column {
              var hasPrev = false
              if (canSendMessage && !isSupportBot) {
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.AutoMirrored.Filled.Reply,
                  title = "پاسخ",
                  tint = extColors.textPrimary,
                  onClick = {
                    selectedMessageForMenu = null
                    viewModel.setReplyTo(menuMsg)
                  },
                )
              }
              if (canCopy && copyPayload != null) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Default.ContentCopy,
                  title = if (menuMsg.body.isNullOrBlank()) "کپی لینک" else "کپی",
                  tint = extColors.textPrimary,
                  onClick = {
                    clipboard.setText(AnnotatedString(copyPayload))
                    Toast.makeText(context, "در حافظه کپی شد.", Toast.LENGTH_SHORT).show()
                    selectedMessageForMenu = null
                  },
                )
              }
              val channelUsernameForLink = chat?.channelUsername?.takeIf { it.isNotBlank() }
              if (chat?.type == "channel" && channelUsernameForLink != null && menuMsg.id > 0L) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Default.Link,
                  title = "کپی لینک پست",
                  tint = extColors.textPrimary,
                  onClick = {
                    val postUrl = "https://best-zone.ir/messenger/#@${channelUsernameForLink}/${menuMsg.id}"
                    clipboard.setText(AnnotatedString(postUrl))
                    Toast.makeText(context, "لینک پست کپی شد.", Toast.LENGTH_SHORT).show()
                    selectedMessageForMenu = null
                  },
                )
              }
              if (menuMsg.id > 0L) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = if (menuMsg.isStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                  title = if (menuMsg.isStarred) "حذف از نشان‌شده‌ها" else "نشان‌گذاری (VIP)",
                  tint = if (menuMsg.isStarred) PremiumYellow else extColors.textPrimary,
                  onClick = {
                    selectedMessageForMenu = null
                    viewModel.toggleStarMessage(menuMsg, meHasVip)
                  },
                )
              }
              if (chat?.type == "group" && menuMsg.isMine && menuMsg.id > 0L) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Outlined.DoneAll,
                  title = "دیده‌شده توسط...",
                  tint = extColors.textPrimary,
                  onClick = {
                    selectedMessageForMenu = null
                    viewModel.loadReaders(menuMsg.id)
                    showSeenBySheet = true
                  },
                )
              }
              if (canForward) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Default.Forward,
                  title = "بازارسال",
                  tint = extColors.textPrimary,
                  onClick = {
                    selectedMessageForMenu = null
                    forwardMessageIds = listOf(menuMsg.id)
                  },
                )
              }
              if (canEdit) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Default.Edit,
                  title = "ویرایش",
                  tint = extColors.textPrimary,
                  onClick = {
                    selectedMessageForMenu = null
                    viewModel.startEditing(menuMsg)
                  },
                )
              }
              if (canPin) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Default.PushPin,
                  title = if (isPinnedMsg) "برداشتن سنجاق" else "سنجاق",
                  tint = extColors.textPrimary,
                  onClick = {
                    selectedMessageForMenu = null
                    if (isPinnedMsg) {
                      viewModel.unpinMessage(unpinForBoth = false)
                    } else if (chat?.type == "private") {
                      pinDialogTarget = menuMsg
                    } else {
                      viewModel.pinMessage(menuMsg.id, pinForBoth = false)
                    }
                  },
                )
              }
              if (isSelectableMessage(menuMsg)) {
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Default.CheckCircleOutline,
                  title = "انتخاب",
                  tint = extColors.textPrimary,
                  onClick = {
                    selectedMessageForMenu = null
                    enterSelectionMode(menuMsg)
                  },
                )
              }
              if (menuMsg.media?.isGifMedia == true) {
                val gifMedia = menuMsg.media
                val safeGifUrl = Formatters.resolveMediaUrl(gifMedia.url) ?: gifMedia.url
                val isVidGif =
                  gifMedia.type.equals("video", ignoreCase = true) ||
                    gifMedia.mime?.lowercase()?.startsWith("video/") == true
                if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                hasPrev = true
                MessageMenuActionRow(
                  icon = Icons.Rounded.Star,
                  title = "ذخیره در گیف‌های من ⭐",
                  tint = Color(0xFFF59E0B),
                  onClick = {
                    selectedMessageForMenu = null
                    val app = context.applicationContext as CardinalApplication
                    app.gifRepository.saveGifAndSync(
                      repo = app.repository,
                      item =
                        GifItem(
                          id = 0L,
                          url = safeGifUrl,
                          filename = gifMedia.filename.orEmpty(),
                          format = gifMedia.format.orEmpty().ifBlank { if (isVidGif) "mp4" else "gif" },
                          mime = gifMedia.mime.orEmpty().ifBlank { if (isVidGif) "video/mp4" else "image/gif" },
                          sizeBytes = gifMedia.sizeBytes ?: 0L,
                          durationSec = gifMedia.durationSec ?: 0,
                          isVideo = isVidGif,
                          thumb = BlurredThumbBitmapCache.getRawThumb(safeGifUrl) ?: gifMedia.thumb,
                          width = gifMedia.width,
                          height = gifMedia.height,
                        ),
                      scope = scope,
                    )
                    Toast.makeText(
                      context,
                      "در گیف‌های شما ذخیره شد ⭐ (ارسال مجدد بدون مصرف حجم)",
                      Toast.LENGTH_SHORT,
                    ).show()
                  },
                )
              }
              if (hasPrev) HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
              MessageMenuActionRow(
                icon = Icons.Default.Flag,
                title = "گزارش",
                tint = extColors.textPrimary,
                onClick = {
                  selectedMessageForMenu = null
                  reportTarget = "message" to menuMsg.id
                },
              )
              if (canDelete) {
                HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
                MessageMenuActionRow(
                  icon = Icons.Default.DeleteOutline,
                  title = "حذف",
                  tint = BannedRed,
                  isDestructive = true,
                  onClick = {
                    selectedMessageForMenu = null
                    singleDeleteTarget = menuMsg
                  },
                )
              }
            }
          }
        }
      }
    }
  }

  val pinMsg = pinDialogTarget
  if (pinMsg != null) {
    var pinForBoth by remember(pinMsg.id) { mutableStateOf(false) }
    val peerName = chat?.peer?.fullName?.ifBlank { "طرف مقابل" } ?: "طرف مقابل"
    CardinalAlertDialog(
      onDismissRequest = { pinDialogTarget = null },
      title = { Text("سنجاق کردن پیام") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "آیا می‌خواهید این پیام در بالای گفت‌وگو سنجاق شود؟",
            style = MaterialTheme.typography.bodyMedium,
          )
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { pinForBoth = !pinForBoth }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = pinForBoth,
              onCheckedChange = { pinForBoth = it },
              modifier = Modifier.testTag("pin_for_both_checkbox"),
            )
            Text(
              text = "برای ${Formatters.bidiIsolate(peerName)} نیز سنجاق شود",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val targetId = pinMsg.id
            val forBoth = pinForBoth
            pinDialogTarget = null
            viewModel.pinMessage(targetId, pinForBoth = forBoth)
          },
          modifier = Modifier.testTag("pin_confirm_button"),
        ) {
          Text("سنجاق")
        }
      },
      dismissButton = {
        TextButton(onClick = { pinDialogTarget = null }) { Text("انصراف") }
      },
    )
  }

  val delMsg = singleDeleteTarget
  if (delMsg != null) {
    CardinalAlertDialog(
      onDismissRequest = { singleDeleteTarget = null },
      title = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier =
              Modifier.size(48.dp)
                .clip(CircleShape)
                .background(BannedRed.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Default.DeleteOutline,
              contentDescription = null,
              tint = BannedRed,
              modifier = Modifier.size(26.dp),
            )
          }
          Text("حذف پیام")
        }
      },
      text = {
        Text(
          text = "آیا از حذف دائمی این پیام مطمئن هستید؟",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val targetId = delMsg.id
            singleDeleteTarget = null
            viewModel.deleteMessage(targetId)
          },
          colors = ButtonDefaults.buttonColors(containerColor = BannedRed),
          modifier = Modifier.testTag("single_delete_confirm_button"),
        ) {
          Text("حذف", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { singleDeleteTarget = null }) { Text("انصراف") }
      },
    )
  }

  if (showLeaveChatDialog && chat != null) {
    val leaveLabel = if (chat.type == "channel") "خروج از کانال" else "خروج از گروه"
    CardinalAlertDialog(
      onDismissRequest = { showLeaveChatDialog = false },
      title = {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier =
              Modifier.size(48.dp)
                .clip(CircleShape)
                .background(BannedRed.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.AutoMirrored.Filled.ExitToApp,
              contentDescription = null,
              tint = BannedRed,
              modifier = Modifier.size(24.dp),
            )
          }
          Text(leaveLabel)
        }
      },
      text = {
        Text(
          text = "آیا می‌خواهید از «${Formatters.chatDisplayTitle(chat)}» خارج شوید؟",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showLeaveChatDialog = false
            viewModel.leaveCurrentChat {
              mainViewModel.refreshChatsSilently()
              performBack()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = BannedRed),
          modifier = Modifier.testTag("leave_chat_confirm_button"),
        ) {
          Text("خروج", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showLeaveChatDialog = false }) { Text("انصراف") }
      },
    )
  }

  if (showBulkDeleteConfirm) {
    val deleteCount = deletableSelectedIds.size
    val skippedEstimate = (selectedMessageIds.size - deleteCount).coerceAtLeast(0)
    CardinalAlertDialog(
      onDismissRequest = { showBulkDeleteConfirm = false },
      title = { Text("حذف پیام‌ها") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "آیا از حذف همیشگی ${Formatters.formatInt(deleteCount)} پیام انتخاب‌شده مطمئن هستید؟"
          )
          if (skippedEstimate > 0) {
            Text(
              text =
                "${Formatters.formatInt(skippedEstimate)} پیام دیگر به دلیل نداشتن مجوز حذف نخواهند شد.",
              style = MaterialTheme.typography.bodySmall,
              color = extColors.textSecondary,
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showBulkDeleteConfirm = false
            val idsToDelete = deletableSelectedIds
            viewModel.bulkDeleteMessages(idsToDelete) { _, skippedCount ->
              exitSelectionMode()
              mainViewModel.refreshChatsSilently()
              if (skippedCount > 0) {
                Toast.makeText(
                  context,
                  "برخی از پیام‌های انتخاب‌شده قابل حذف نبودند.",
                  Toast.LENGTH_SHORT,
                ).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("bulk_delete_confirm_button"),
        ) {
          Text("حذف")
        }
      },
      dismissButton = {
        TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("انصراف") }
      },
    )
  }

  val fwdIds = forwardMessageIds
  if (!fwdIds.isNullOrEmpty()) {
    val allChatsForForward by mainViewModel.chatsFlow.collectAsStateWithLifecycle()
    ForwardMessagesBottomSheet(
      messageCount = fwdIds.size,
      chats = allChatsForForward,
      onSelectChat = { targetChat ->
        forwardMessageIds = null
        if (isSelectionMode) exitSelectionMode()
        viewModel.forwardMessages(fwdIds, targetChat.id)
      },
      onDismiss = { forwardMessageIds = null },
    )
  }

  if (showClearHistoryDialog) {
    var forBoth by remember { mutableStateOf(false) }
    CardinalAlertDialog(
      onDismissRequest = { showClearHistoryDialog = false },
      title = { Text("پاک کردن تاریخچه پیام‌ها") },
      text = {
        Column {
          Text("آیا از پاک کردن تاریخچه این گفت‌وگو مطمئن هستید؟")
          if (chat?.type == "private") {
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = forBoth, onCheckedChange = { forBoth = it })
              Text("پاکسازی دوطرفه (برای طرف مقابل نیز پاک شود)")
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showClearHistoryDialog = false
            viewModel.clearHistory(forBoth)
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("پاک کردن")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearHistoryDialog = false }) { Text("انصراف") }
      },
    )
  }

  val rTarget = reportTarget
  if (rTarget != null) {
    var reason by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    CardinalAlertDialog(
      onDismissRequest = { reportTarget = null },
      title = { Text("گزارش تخلف") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          CardinalTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("علت گزارش") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          CardinalTextField(
            value = details,
            onValueChange = { details = it },
            label = { Text("توضیحات تکمیلی (اختیاری)") },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (reason.isNotBlank()) {
              reportTarget = null
              viewModel.submitReport(rTarget.first, rTarget.second, reason, details)
            }
          }
        ) {
          Text("ارسال گزارش")
        }
      },
      dismissButton = { TextButton(onClick = { reportTarget = null }) { Text("لغو") } },
    )
  }

  if (showThemeSheet) {
    ChatThemePickerSheet(
      currentTheme = activeThemeKey,
      onSelectTheme = { key ->
        viewModel.setChatTheme(key)
        showThemeSheet = false
      },
      onDismiss = { showThemeSheet = false },
    )
  }

  if (showAutoDeleteDialog) {
    val currentAutoDelete =
      mainViewModel.currentChatHeaderLiveSlice(effectiveChatId).autoDeleteSeconds
        ?: chat?.autoDeleteSeconds
        ?: 0
    AutoDeleteDialog(
      currentSeconds = currentAutoDelete,
      onSelectSeconds = { secs -> viewModel.setAutoDelete(secs) },
      onDismiss = { showAutoDeleteDialog = false },
    )
  }

  if (showScheduledSheet) {
    ScheduledMessagesSheet(
      items = state.scheduledMessages,
      isLoading = state.isLoadingScheduled,
      onSendNow = { id -> viewModel.sendScheduledNow(id) },
      onDelete = { id -> viewModel.deleteScheduledMessage(id) },
      onDismiss = { showScheduledSheet = false },
    )
  }

  if (showSchedulePicker) {
    ScheduleTimePickerDialog(
      onConfirmIso = { iso ->
        val textToSend = draftTextRef.text
        draftTextRef.text = ""
        clearDraftSignal++
        viewModel.sendTextOrEdit(rawBodyOverride = textToSend, scheduledAtIso = iso)
      },
      onDismiss = { showSchedulePicker = false },
    )
  }

  if (showCreatePollDialog) {
    CreatePollDialog(
      onCreate = { req -> viewModel.createPoll(req) },
      onDismiss = { showCreatePollDialog = false },
    )
  }

  if (showSeenBySheet) {
    SeenBySheet(
      readers = state.readers,
      isLoading = state.isLoadingReaders,
      onReaderClick = { uid ->
        showSeenBySheet = false
        mainViewModel.openUserProfilePreview(uid)
      },
      onDismiss = { showSeenBySheet = false },
    )
  }

  val failedMsg = failedMessageActionTarget
  if (failedMsg != null) {
    CardinalAlertDialog(
      onDismissRequest = { failedMessageActionTarget = null },
      title = { Text("پیام ارسال نشد") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = failedMsg.body?.take(180)?.ifBlank { "پیام" } ?: "پیام",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "ارتباط با سرور برقرار نشد یا ارسال با خطا مواجه شد.",
            style = MaterialTheme.typography.bodySmall,
            color = extColors.textSecondary,
          )
          OutlinedButton(
            onClick = {
              failedMessageActionTarget = null
              viewModel.deleteFailedMessage(failedMsg.id)
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BannedRed.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = BannedRed),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("failed_msg_delete_btn"),
          ) {
            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("حذف پیام ناموفق")
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            failedMessageActionTarget = null
            viewModel.retryFailedMessage(failedMsg.id)
          },
          colors = ButtonDefaults.buttonColors(containerColor = extColors.accent),
          modifier = Modifier.testTag("failed_msg_retry_btn"),
        ) {
          Text("تلاش مجدد برای ارسال", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { failedMessageActionTarget = null }) { Text("بستن") }
      },
    )
  }

  lockedSharedAnimeCard?.let { lockedCard ->
    com.example.ui.components.LockedSharedAnimePreviewDialog(
      card = lockedCard,
      onDismiss = { lockedSharedAnimeCard = null },
    )
  }

  if (showPollVotersDialog) {
    CardinalAlertDialog(
      onDismissRequest = { showPollVotersDialog = false },
      title = { Text("رأی‌دهندگان نظرسنجی") },
      text = {
        val pv = state.pollVoters
        if (state.isLoadingPollVoters) {
          Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
          }
        } else if (pv == null || pv.options.all { it.voters.isEmpty() }) {
          Text("هنوز رأی عمومی ثبت نشده است.")
        } else {
          val uniqueOptions = remember(pv.options) { pv.options.distinctBy { it.index } }
          LazyColumn(
            modifier = Modifier.heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(uniqueOptions, key = { it.index }, contentType = { "poll_voter_group" }) { opt ->
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = "${opt.text} (${Formatters.formatInt(opt.voters.size)})",
                  style = MaterialTheme.typography.titleSmall,
                  color = extColors.accentText,
                )
                opt.voters.forEach { voter ->
                  Row(
                    modifier = Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(8.dp))
                      .clickable {
                        val voterId = voter.id
                        if (voterId != null && voterId > 0L) {
                          showPollVotersDialog = false
                          mainViewModel.openUserProfilePreview(voterId)
                        }
                      }
                      .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    CardinalAvatar(
                      title = voter.fullName,
                      avatarUrl = voter.avatarUrl,
                      avatarColor = voter.avatarColor,
                      size = 30.dp,
                      ringStyle = resolveAvatarRingStyle(
                        isVerifiedBlue = voter.isVerifiedBlue,
                        isPremiumYellow = voter.isPremiumYellow,
                      ),
                    )
                    Text(voter.fullName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f, fill = false))
                    VerifiedBadgesRow(
                      voter.isVerifiedBlue,
                      voter.isPremiumYellow,
                      badgeSize = 13.dp,
                      isPremiumRed = Formatters.isRedBadgeActive(voter.isPremiumRed, voter.redBadgeExpiresAt),
                    )
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showPollVotersDialog = false }) { Text("بستن") }
      },
    )
  }
}

private enum class InputTrayMode {
  NONE,
  KEYBOARD,
  EMOJI,
}

@Immutable
private data class ImmutableReactions(val items: List<ReactionDto>) {
  companion object {
    val Empty = ImmutableReactions(emptyList())
  }
}

@Stable
private class SwipeReplyState {
  var targetMessageId by mutableLongStateOf(-1L)
  var offsetPx by mutableFloatStateOf(0f)
  var resetJob: Job? = null
}

@Stable
private interface MessageBubbleActions {
  fun onMenuClick(msg: MessageDto)
  fun onEnterSelection(msg: MessageDto)
  fun onToggleSelect(msg: MessageDto)
  fun onSwipeReply(msg: MessageDto)
  fun onReplyQuoteClick(replyId: Long)
  fun onReactionToggle(msgId: Long, emoji: String)
  fun onQuickReact(msg: MessageDto)
  fun onQuickForward(msg: MessageDto)
  fun onUsernameClick(uname: String)
  fun onPermalinkClick(handle: String, postId: Long)
  fun onForwardedFromClick(ff: com.example.data.model.ForwardInfoDto)
  fun onHashtagClick(tag: String)
  fun onInviteCodeClick(code: String)
  fun onUrlClick(url: String)
  fun onContactClick(contactUserId: Long)
  fun onSenderClick(senderId: Long)
  fun onSeenByClick(msgId: Long)
  fun onVotePoll(msgId: Long, idxs: List<Int>)
  fun onViewPollVoters(msgId: Long)
  fun onClosePoll(msgId: Long)
  fun onCancelMediaUpload(tempMessageId: Long)
  fun onRetryMediaUpload(tempMessageId: Long)
  fun onDiscardMediaUpload(tempMessageId: Long)
  fun onSharedAnimeClick(card: com.example.data.anime.SharedAnimeCard)
}

@Immutable
private class RichTextCallbacks(
  val onUsernameClick: (String) -> Unit,
  val onHashtagClick: (String) -> Unit,
  val onPermalinkClick: (String, Long) -> Unit,
  val onInviteCodeClick: (String) -> Unit,
  val onUrlClick: (String) -> Unit,
)

@Immutable
private data class BubbleTextStyles(
  val systemPill: TextStyle,
  val datePill: TextStyle,
  val senderName: TextStyle,
  val replySender: TextStyle,
  val replyBody: TextStyle,
  val statusEmoji: TextStyle,
)

@Composable
private fun ChatBottomFloatingBadges(
  mainViewModel: MainViewModel,
  effectiveChatId: Long,
  chat: ChatDto?,
  isPreview: Boolean,
  isDetachedWindow: Boolean,
  hasSearchResults: Boolean,
  showScrollToBottomState: State<Boolean>,
  pendingNewCount: Int,
  listState: androidx.compose.foundation.lazy.LazyListState,
  scope: CoroutineScope,
  onJumpToMessage: (Long) -> Unit,
  onScrollToBottom: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  val bottomSlice by remember(mainViewModel, effectiveChatId) {
    mainViewModel.observeChatBottomBadgesSlice(effectiveChatId)
  }.collectAsStateWithLifecycle(initialValue = mainViewModel.currentChatBottomBadgesSlice(effectiveChatId))

  val unreadMentionIds =
    remember(bottomSlice.hasLiveMentionEntry, bottomSlice.liveMention, chat?.unreadMentionMessageIds) {
      if (bottomSlice.hasLiveMentionEntry) bottomSlice.liveMention?.messageIds.orEmpty()
      else chat?.unreadMentionMessageIds.orEmpty()
    }
  val unreadMentionsCount =
    if (chat?.type == "group" && !isPreview) {
      if (bottomSlice.hasLiveMentionEntry) bottomSlice.liveMention?.count ?: 0
      else chat.unreadMentionsCount ?: unreadMentionIds.size
    } else {
      0
    }
  val unreadReactionIds =
    remember(bottomSlice.hasLiveReactionEntry, bottomSlice.liveReaction, chat?.unreadReactionMessageIds) {
      if (bottomSlice.hasLiveReactionEntry) bottomSlice.liveReaction?.messageIds.orEmpty()
      else chat?.unreadReactionMessageIds.orEmpty()
    }
  val unreadReactionsCount =
    if ((chat?.type == "private" || chat?.type == "group") && !isPreview) {
      if (bottomSlice.hasLiveReactionEntry) bottomSlice.liveReaction?.count ?: 0
      else chat.unreadReactionsCount ?: unreadReactionIds.size
    } else {
      0
    }

  LaunchedEffect(effectiveChatId, isPreview, chat?.type, unreadMentionIds) {
    if (isPreview || chat?.type != "group" || unreadMentionIds.isEmpty()) return@LaunchedEffect
    val unreadMentionSet = unreadMentionIds.toHashSet()
    snapshotFlow {
      if (listState.isScrollInProgress) return@snapshotFlow null
      val visible = listState.layoutInfo.visibleItemsInfo
      var newestVisibleMentionId = -1L
      for (i in visible.indices) {
        val id = visible[i].key as? Long ?: continue
        if (id in unreadMentionSet && id > newestVisibleMentionId) {
          newestVisibleMentionId = id
        }
      }
      if (newestVisibleMentionId > 0L) newestVisibleMentionId else 0L
    }
      .filterNotNull()
      .distinctUntilChanged()
      .debounce(350L)
      .collect { newestVisibleMentionId ->
        if (newestVisibleMentionId > 0L) {
          mainViewModel.markMentionRead(effectiveChatId, newestVisibleMentionId)
        }
      }
  }

  LaunchedEffect(effectiveChatId, isPreview, chat?.type, unreadReactionIds) {
    if (isPreview || (chat?.type != "private" && chat?.type != "group") || unreadReactionIds.isEmpty()) {
      return@LaunchedEffect
    }
    val unreadReactionSet = unreadReactionIds.toHashSet()
    snapshotFlow {
      if (listState.isScrollInProgress) return@snapshotFlow null
      val visible = listState.layoutInfo.visibleItemsInfo
      var matched: MutableList<Long>? = null
      for (i in visible.indices) {
        val id = visible[i].key as? Long ?: continue
        if (id in unreadReactionSet) {
          if (matched == null) matched = ArrayList(4)
          matched.add(id)
        }
      }
      matched?.toList() ?: emptyList()
    }
      .filterNotNull()
      .distinctUntilChanged()
      .debounce(350L)
      .collect { matchedIds ->
        if (matchedIds.isNotEmpty()) {
          mainViewModel.markReactionRead(effectiveChatId, messageIds = matchedIds)
        }
      }
  }

  Column(
    modifier = modifier.padding(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val ultraLiteFabs = com.example.CardinalApplication.effectiveUltraLowEnd
    val lowRamFabs = com.example.CardinalApplication.effectiveLowRam
    androidx.compose.animation.AnimatedVisibility(
      visible = unreadReactionsCount > 0 && !hasSearchResults && !isPreview,
      enter = if (ultraLiteFabs) androidx.compose.animation.EnterTransition.None else fadeIn(),
      exit = if (ultraLiteFabs) androidx.compose.animation.ExitTransition.None else fadeOut(),
    ) {
      Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
          onClick = {
            val targetId = unreadReactionIds.firstOrNull()
            if (targetId != null) {
              onJumpToMessage(targetId)
              mainViewModel.markReactionRead(effectiveChatId, messageId = targetId)
            }
          },
          shape = CircleShape,
          color = extColors.topBarBackground,
          border = BorderStroke(0.5.dp, extColors.divider),
          shadowElevation = if (lowRamFabs) 0.dp else 3.dp,
          modifier = Modifier.size(48.dp).testTag("jump_to_reaction_fab"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Filled.Favorite,
              contentDescription = "پرش به واکنش جدید",
              tint = Color(0xFFE11D48),
              modifier = Modifier.size(21.dp),
            )
          }
        }
        Surface(
          color = Color(0xFFE11D48),
          shape = RoundedCornerShape(999.dp),
          shadowElevation = if (lowRamFabs) 0.dp else 2.dp,
          modifier = Modifier.align(Alignment.TopCenter),
        ) {
          Text(
            text = Formatters.formatInt(unreadReactionsCount.coerceAtMost(99)),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
          )
        }
      }
    }

    androidx.compose.animation.AnimatedVisibility(
      visible = unreadMentionsCount > 0 && !hasSearchResults && !isPreview,
      enter = if (ultraLiteFabs) androidx.compose.animation.EnterTransition.None else fadeIn(),
      exit = if (ultraLiteFabs) androidx.compose.animation.ExitTransition.None else fadeOut(),
    ) {
      Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
          onClick = {
            val targetId = unreadMentionIds.firstOrNull()
            if (targetId != null) {
              onJumpToMessage(targetId)
              mainViewModel.markMentionRead(effectiveChatId, targetId)
            }
          },
          shape = CircleShape,
          color = extColors.topBarBackground,
          border = BorderStroke(0.5.dp, extColors.divider),
          shadowElevation = if (lowRamFabs) 0.dp else 3.dp,
          modifier = Modifier.size(48.dp).testTag("jump_to_mention_fab"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.AlternateEmail,
              contentDescription = "پرش به منشن یا پاسخ بعدی",
              tint = extColors.accentText,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Surface(
          color = extColors.accent,
          shape = RoundedCornerShape(999.dp),
          shadowElevation = if (lowRamFabs) 0.dp else 2.dp,
          modifier = Modifier.align(Alignment.TopCenter),
        ) {
          Text(
            text = Formatters.formatInt(unreadMentionsCount.coerceAtMost(99)),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
          )
        }
      }
    }

    androidx.compose.animation.AnimatedVisibility(
      visible = (showScrollToBottomState.value || pendingNewCount > 0) && !hasSearchResults,
      enter = if (ultraLiteFabs) androidx.compose.animation.EnterTransition.None else fadeIn(),
      exit = if (ultraLiteFabs) androidx.compose.animation.ExitTransition.None else fadeOut(),
    ) {
      Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(
          onClick = onScrollToBottom,
          shape = CircleShape,
          color = extColors.topBarBackground,
          border = BorderStroke(0.5.dp, extColors.divider),
          shadowElevation = if (lowRamFabs) 0.dp else 3.dp,
          modifier = Modifier.size(48.dp).testTag("scroll_to_bottom_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Default.KeyboardArrowDown,
              contentDescription = "رفتن به آخرین پیام",
              tint = extColors.textSecondary,
            )
          }
        }
        if (pendingNewCount > 0) {
          Surface(
            color = extColors.accent,
            shape = RoundedCornerShape(999.dp),
            shadowElevation = if (lowRamFabs) 0.dp else 2.dp,
            modifier = Modifier.align(Alignment.TopCenter),
          ) {
            Text(
              text = Formatters.formatInt(pendingNewCount.coerceAtMost(999)),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ImeHeightObserver(
  imeOnlyState: State<Int>,
  holdingHeightForImeOpen: Boolean,
  savedImeHeightPx: Int,
  onImeHeightSettled: (Int) -> Unit,
  onImeOpenedEnough: () -> Unit,
) {
  val density = LocalDensity.current
  val minImePx = remember(density) { with(density) { 140.dp.roundToPx() } }
  val defaultImePx = remember(density) { with(density) { 290.dp.roundToPx() } }
  val thresholdPx = ((if (savedImeHeightPx >= minImePx) savedImeHeightPx else defaultImePx) * 0.85f).roundToInt()

  val latestOnSettled by rememberUpdatedState(onImeHeightSettled)
  val latestOnOpenedEnough by rememberUpdatedState(onImeOpenedEnough)

  LaunchedEffect(imeOnlyState, minImePx) {
    snapshotFlow { imeOnlyState.value }
      .collectLatest { imeOnly ->
        if (imeOnly >= minImePx) {
          delay(120L)
          latestOnSettled(imeOnly)
        }
      }
  }
  LaunchedEffect(holdingHeightForImeOpen, imeOnlyState, thresholdPx) {
    if (holdingHeightForImeOpen) {
      withTimeoutOrNull(260L) {
        snapshotFlow { imeOnlyState.value }.first { it >= thresholdPx }
      }
      latestOnOpenedEnough()
    }
  }
}

private class MutableBooleanRef(var value: Boolean = false)

@Composable
private fun UnifiedInputTray(
  trayMode: InputTrayMode,
  preferredPanelMode: EmojiPanelMode,
  onPanelModeChange: (EmojiPanelMode) -> Unit,
  holdingHeightForImeOpen: Boolean,
  savedImeHeightPx: Int,
  imeOnlyState: State<Int>,
  recentEmojis: List<String>,
  onEmojiSelected: (String) -> Unit,
  onBackspace: () -> Unit,
  onGifSelected: (GifItem) -> Unit = {},
  onPickLocalGif: () -> Unit = {},
) {
  val density = LocalDensity.current
  val defaultHeightPx = remember(density) { with(density) { 290.dp.roundToPx() } }
  val minHeightPx = remember(density) { with(density) { 140.dp.roundToPx() } }
  val fallbackHeightPx = if (savedImeHeightPx >= minHeightPx) savedImeHeightPx else defaultHeightPx
  val fallbackHeightDp = with(density) { fallbackHeightPx.toDp() }
  val showPanel = trayMode == InputTrayMode.EMOJI || holdingHeightForImeOpen

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .layout { measurable, constraints ->
          val imeOnly = imeOnlyState.value
          val targetPx =
            when {
              trayMode == InputTrayMode.EMOJI -> maxOf(fallbackHeightPx, imeOnly)
              holdingHeightForImeOpen -> maxOf(fallbackHeightPx, imeOnly)
              else -> imeOnly
            }
          val placeable =
            measurable.measure(constraints.copy(minHeight = targetPx, maxHeight = targetPx))
          layout(placeable.width, targetPx) {
            placeable.placeRelative(0, 0)
          }
        }
  ) {
    if (showPanel) {
      CardinalEmojiPanel(
        recentEmojis = recentEmojis,
        height = fallbackHeightDp,
        panelMode = preferredPanelMode,
        onPanelModeChange = onPanelModeChange,
        onEmojiSelected = onEmojiSelected,
        onBackspace = onBackspace,
        onGifSelected = onGifSelected,
        onPickLocalGif = onPickLocalGif,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

private val GOLD_BADGE_BORDER_COLORS = listOf(PremiumGoldStart, PremiumGoldEnd)
private val DUAL_BADGE_BORDER_COLORS = listOf(Color(0xFF2AABEE), Color(0xFFF59E0B))
private val DUAL_BADGE_BORDER_SOLID = Color(0xFFF59E0B)
private val BLUE_BADGE_BORDER_SOLID = VerifiedBlue

private data class BubbleCornerRadii(
  val topStartDp: Float,
  val topEndDp: Float,
  val bottomEndDp: Float,
  val bottomStartDp: Float,
)

private val BubbleRadiiMineSingle = BubbleCornerRadii(16f, 16f, 16f, 4f)
private val BubbleRadiiMineFirst = BubbleCornerRadii(16f, 16f, 16f, 6f)
private val BubbleRadiiMineMiddle = BubbleCornerRadii(6f, 16f, 16f, 6f)
private val BubbleRadiiMineLast = BubbleCornerRadii(6f, 16f, 16f, 4f)
private val BubbleRadiiPeerSingle = BubbleCornerRadii(16f, 16f, 4f, 16f)
private val BubbleRadiiPeerFirst = BubbleCornerRadii(16f, 16f, 6f, 16f)
private val BubbleRadiiPeerMiddle = BubbleCornerRadii(16f, 6f, 6f, 16f)
private val BubbleRadiiPeerLast = BubbleCornerRadii(16f, 6f, 4f, 16f)

private fun Modifier.drawVipBubbleSurface(
  bgBrush: Brush?,
  bgColor: Color,
  radii: BubbleCornerRadii,
  borderTier: Int, // 1 = blue, 2 = gold, 3 = dual
): Modifier = drawWithCache {
  val w = size.width
  val h = size.height
  val strokePx = 1.25.dp.toPx()
  val half = strokePx * 0.5f
  val isLtr = layoutDirection == LayoutDirection.Ltr
  val tl = (if (isLtr) radii.topStartDp else radii.topEndDp).dp.toPx()
  val tr = (if (isLtr) radii.topEndDp else radii.topStartDp).dp.toPx()
  val br = (if (isLtr) radii.bottomEndDp else radii.bottomStartDp).dp.toPx()
  val bl = (if (isLtr) radii.bottomStartDp else radii.bottomEndDp).dp.toPx()
  val bgPath =
    Path().apply {
      addRoundRect(
        RoundRect(
          left = 0f,
          top = 0f,
          right = w,
          bottom = h,
          topLeftCornerRadius = CornerRadius(tl, tl),
          topRightCornerRadius = CornerRadius(tr, tr),
          bottomRightCornerRadius = CornerRadius(br, br),
          bottomLeftCornerRadius = CornerRadius(bl, bl),
        )
      )
    }
  val borderPath =
    Path().apply {
      addRoundRect(
        RoundRect(
          left = half,
          top = half,
          right = (w - half).coerceAtLeast(half),
          bottom = (h - half).coerceAtLeast(half),
          topLeftCornerRadius = CornerRadius((tl - half).coerceAtLeast(0f)),
          topRightCornerRadius = CornerRadius((tr - half).coerceAtLeast(0f)),
          bottomRightCornerRadius = CornerRadius((br - half).coerceAtLeast(0f)),
          bottomLeftCornerRadius = CornerRadius((bl - half).coerceAtLeast(0f)),
        )
      )
    }
  val strokeStyle = Stroke(width = strokePx)
  val useFlatBorder = com.example.CardinalApplication.effectiveLowRam || borderTier == 1
  val solidBorderColor =
    when (borderTier) {
      3 -> DUAL_BADGE_BORDER_SOLID
      2 -> PremiumGoldStart
      else -> BLUE_BADGE_BORDER_SOLID
    }
  val gradientBorderBrush =
    if (!useFlatBorder) {
      Brush.linearGradient(
        colors = if (borderTier == 3) DUAL_BADGE_BORDER_COLORS else GOLD_BADGE_BORDER_COLORS,
        start = Offset.Zero,
        end = Offset(w, h),
      )
    } else null

  onDrawBehind {
    if (bgBrush != null) {
      drawPath(path = bgPath, brush = bgBrush)
    } else {
      drawPath(path = bgPath, color = bgColor)
    }
    if (gradientBorderBrush != null) {
      drawPath(path = borderPath, brush = gradientBorderBrush, style = strokeStyle)
    } else {
      drawPath(path = borderPath, color = solidBorderColor, style = strokeStyle)
    }
  }
}

private val BubbleShapeMineSingle =
  RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)
private val BubbleShapeMineFirst =
  RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 6.dp)
private val BubbleShapeMineMiddle =
  RoundedCornerShape(topStart = 6.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 6.dp)
private val BubbleShapeMineLast =
  RoundedCornerShape(topStart = 6.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)
private val BubbleShapePeerSingle =
  RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp)
private val BubbleShapePeerFirst =
  RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 6.dp, bottomStart = 16.dp)
private val BubbleShapePeerMiddle =
  RoundedCornerShape(topStart = 16.dp, topEnd = 6.dp, bottomEnd = 6.dp, bottomStart = 16.dp)
private val BubbleShapePeerLast =
  RoundedCornerShape(topStart = 16.dp, topEnd = 6.dp, bottomEnd = 4.dp, bottomStart = 16.dp)
private val ReplyQuoteShape = RoundedCornerShape(7.dp)
private val ReplyBarShape = RoundedCornerShape(2.dp)
private val ReactionChipShape = RoundedCornerShape(50)
private val PillShape = RoundedCornerShape(999.dp)
private val InviteCardShape = RoundedCornerShape(12.dp)
private val ForwardChipShape = RoundedCornerShape(6.dp)
private val SenderNameClipShape = RoundedCornerShape(4.dp)
private val TickClipShape = RoundedCornerShape(8.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
  message: MessageDto,
  reactions: ImmutableReactions,
  chatType: String,
  themeKey: String = "default",
  outgoingBrush: Brush,
  outgoingTextColor: Color,
  outgoingMetaColor: Color,
  messageFontSizeSp: Float = 15f,
  signMessages: Boolean,
  allowGlassMessages: Boolean,
  protectContent: Boolean = false,
  canReply: Boolean,
  canClosePoll: Boolean = false,
  canQuickReact: Boolean = false,
  canQuickForward: Boolean = false,
  isFirstInGroup: Boolean = true,
  isLastInGroup: Boolean = true,
  maxBubbleWidth: androidx.compose.ui.unit.Dp = 300.dp,
  liveSenderBadge: BadgeStatusDto? = null,
  currentUserName: String? = null,
  currentUserAvatarUrl: String? = null,
  currentUserAvatarColor: String? = null,
  currentUserAvatarIsHeavy: Boolean = false,
  currentUserIsSupportBot: Boolean = false,
  currentUserIsVerifiedBlue: Boolean = false,
  currentUserIsPremiumYellow: Boolean = false,
  currentUserIsPremiumRed: Boolean = false,
  peerMaxReadId: Long?,
  peerMaxDeliveredId: Long?,
  isSelectionMode: Boolean = false,
  isSelected: Boolean = false,
  isHighlighted: Boolean = false,
  highlightUsername: String? = null,
  swipeReplyState: SwipeReplyState,
  swipeTriggerPx: Float,
  pendingUpload: PendingMediaUploadState? = null,
  downloadedRecordOverride: DownloadedFileRecord? = null,
  downloadTaskStateOverride: DownloadState? = null,
  isGifSavedOverride: Boolean? = null,
  downloadPrefsOverride: DownloadPreferences? = null,
  actions: MessageBubbleActions,
  richTextCallbacks: RichTextCallbacks,
  textStyles: BubbleTextStyles,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  val bubbleHaptic = LocalHapticFeedback.current
  var heartBurstTrigger by remember(message.id) { mutableIntStateOf(0) }
  val formattedTime = remember(message.createdAt) { Formatters.formatMessageTime(message.createdAt) }
  val latestMessage by rememberUpdatedState(message)
  val onMenuClick = remember(message.id, actions) { { actions.onMenuClick(latestMessage) } }
  val onToggleSelect = remember(message.id, actions) { { actions.onToggleSelect(latestMessage) } }

  if (message.messageType == "system") {
    Box(
      modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.background(
            color =
              if (extColors.isDark) Color(0xFF1F2633).copy(alpha = 0.72f)
              else Color(0xFF3A5F7D).copy(alpha = 0.42f),
            shape = PillShape,
          )
          .border(1.dp, Color.White.copy(alpha = 0.18f), PillShape)
          .padding(horizontal = 14.dp, vertical = 5.dp),
      ) {
        Text(
          text = message.body.orEmpty(),
          style = textStyles.systemPill,
          color = Color.White,
        )
      }
    }
    return
  }

  val isMine = message.isMine && chatType != "channel"
  val isSelectable =
    message.id > 0L && !message.isDeleted && message.messageType != "deleted"
  val rowHighlightBg =
    when {
      isSelected -> extColors.accent.copy(alpha = 0.14f)
      isHighlighted -> extColors.accent.copy(alpha = 0.22f)
      else -> Color.Transparent
    }
  val isBeingSwiped by
    remember(message.id, canReply, isSelectionMode, swipeReplyState) {
      derivedStateOf {
        canReply && !isSelectionMode && swipeReplyState.targetMessageId == message.id
      }
    }

  // In RTL: Start is RIGHT (outgoing), End is LEFT (incoming).
  // Grouped bubbles tighten adjacent vertical corners to 6dp while preserving 16dp outer corners and 4dp tail.
  val bubbleShape =
    if (isMine) {
      when {
        isFirstInGroup && isLastInGroup -> BubbleShapeMineSingle
        isFirstInGroup -> BubbleShapeMineFirst
        isLastInGroup -> BubbleShapeMineLast
        else -> BubbleShapeMineMiddle
      }
    } else {
      when {
        isFirstInGroup && isLastInGroup -> BubbleShapePeerSingle
        isFirstInGroup -> BubbleShapePeerFirst
        isLastInGroup -> BubbleShapePeerLast
        else -> BubbleShapePeerMiddle
      }
    }
  val senderIsVerifiedBlue =
    liveSenderBadge?.isVerifiedBlue
      ?: if (isMine) currentUserIsVerifiedBlue else (message.sender?.isVerifiedBlue == true)
  val senderIsPremiumYellow =
    liveSenderBadge?.isPremiumYellow
      ?: if (isMine) currentUserIsPremiumYellow else (message.sender?.isPremiumYellow == true)
  val needsRedBadgeLookup = chatType != "channel" && isFirstInGroup
  val senderIsPremiumRed =
    needsRedBadgeLookup &&
      Formatters.isRedBadgeActive(
        liveSenderBadge?.isPremiumRed
          ?: liveSenderBadge?.canAccessAnimeHome
          ?: if (isMine) currentUserIsPremiumRed else ((message.sender?.isPremiumRed == true) || (message.sender?.canAccessAnimeHome == true)),
        liveSenderBadge?.redBadgeExpiresAt ?: message.sender?.redBadgeExpiresAt,
      )
  val rawStatusEmoji =
    if (isFirstInGroup) {
      (liveSenderBadge?.statusEmoji ?: message.sender?.statusEmoji)?.takeIf { it.isNotBlank() }
    } else null
  val senderStatusEmoji =
    if (rawStatusEmoji != null &&
      (senderIsVerifiedBlue || senderIsPremiumYellow || senderIsPremiumRed ||
        (liveSenderBadge == null && message.sender?.hasVipOrOfficialBadge() == true))
    ) rawStatusEmoji else null
  val groupBadgeBorderTier =
    if (chatType == "group") {
      when {
        senderIsVerifiedBlue && senderIsPremiumYellow -> 3
        senderIsPremiumYellow -> 2
        senderIsVerifiedBlue -> 1
        else -> 0
      }
    } else 0
  val textColor = if (isMine) outgoingTextColor else extColors.incomingText
  val metaColor = if (isMine) outgoingMetaColor else extColors.textDim
  val linkColor = if (isMine) {
    if (extColors.isDark) Color(0xFFBAE6FD) else extColors.accentText
  } else extColors.accentText
  val parsedGlass =
    remember(message.body, allowGlassMessages, message.isDeleted, message.messageType) {
      if (allowGlassMessages && !message.isDeleted && message.messageType != "contact" &&
        !message.body.isNullOrBlank() && message.body.contains("](")
      ) {
        GlassButtonParser.parse(message.body)
      } else null
    }
  val inviteCodes =
    remember(message.body, message.isDeleted, message.messageType) {
      val b = message.body
      if (!message.isDeleted && message.messageType != "contact" && !b.isNullOrBlank() &&
        (b.contains('/') || b.contains(':'))
      ) {
        extractInviteCodesFromBody(b)
      } else {
        emptyList()
      }
    }
  val isJumboEmoji =
    remember(message.body, message.messageType, message.replyTo, message.media, message.poll, message.forwardedFrom) {
      message.messageType == "text" &&
        !message.isDeleted &&
        message.replyTo == null &&
        message.media == null &&
        message.poll == null &&
        message.forwardedFrom == null &&
        Formatters.isJumboEmoji(message.body)
    }
  val showGroupAvatarSlot = !isMine && chatType == "group" && message.sender != null
  val showOutgoingGroupAvatarSlot = isMine && chatType == "group" && currentUserName != null
  val effectiveMaxWidth =
    if (showGroupAvatarSlot || showOutgoingGroupAvatarSlot) (maxBubbleWidth - 36.dp).coerceAtLeast(180.dp)
    else maxBubbleWidth

  val onBubbleTap =
    remember(isSelectionMode, onToggleSelect, onMenuClick) {
      { if (isSelectionMode) onToggleSelect() else onMenuClick() }
    }
  val onBubbleDoubleTap: (() -> Unit)? =
    remember(isSelectionMode, message.isDeleted, message.id, canQuickReact, actions, bubbleHaptic) {
      if (!isSelectionMode && !message.isDeleted && message.id > 0L && canQuickReact) {
        {
          bubbleHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          heartBurstTrigger++
          actions.onQuickReact(latestMessage)
        }
      } else null
    }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .let { base -> if (rowHighlightBg != Color.Transparent) base.background(rowHighlightBg) else base }
        .let { base ->
          if (isSelectable) {
            base.clickable(
              interactionSource = null,
              indication = null,
              onClick = onBubbleTap,
            )
          } else {
            base
          }
        }
  ) {
    if (isBeingSwiped) {
      val accentColor = extColors.accent
      val surfaceColor = extColors.topBarBackground
      val isReplyTriggered by remember(swipeTriggerPx, swipeReplyState) {
        derivedStateOf { swipeReplyState.offsetPx <= -swipeTriggerPx }
      }
      Box(
        modifier =
          Modifier.align(AbsoluteAlignment.CenterRight)
            .padding(horizontal = 8.dp)
            .size(36.dp)
            .graphicsLayer {
              val p = (-swipeReplyState.offsetPx / swipeTriggerPx).coerceIn(0f, 1f)
              val sc = if (p >= 1f) 1.14f else 0.45f + 0.55f * p
              scaleX = sc
              scaleY = sc
              alpha = if (swipeReplyState.offsetPx < -2f) (p * 1.1f).coerceIn(0f, 1f) else 0f
            },
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val p = (-swipeReplyState.offsetPx / swipeTriggerPx).coerceIn(0f, 1f)
          drawCircle(
            color = if (p >= 1f) accentColor else surfaceColor.copy(alpha = 0.92f)
          )
          drawArc(
            color = if (p >= 1f) Color.White else accentColor,
            startAngle = -90f,
            sweepAngle = 360f * p,
            useCenter = false,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Reply,
          contentDescription = "پاسخ به پیام",
          tint = if (isReplyTriggered) Color.White else accentColor,
          modifier = Modifier.size(18.dp),
        )
      }
    }

  Row(
    modifier =
      if (isBeingSwiped) {
        Modifier.fillMaxWidth().absoluteOffset { IntOffset(swipeReplyState.offsetPx.roundToInt(), 0) }
      } else {
        Modifier.fillMaxWidth()
      },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isSelectionMode && isSelectable) {
      Box(
        modifier = Modifier.padding(start = 2.dp, end = 6.dp).size(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier.size(22.dp)
              .clip(CircleShape)
              .background(if (isSelected) extColors.accent else Color.Transparent)
              .border(
                width = if (isSelected) 0.dp else 1.8.dp,
                color =
                  if (isSelected) extColors.accent
                  else extColors.textSecondary.copy(alpha = 0.7f),
                shape = CircleShape,
              ),
          contentAlignment = Alignment.Center,
        ) {
          if (isSelected) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = "انتخاب‌شده",
              tint = Color.White,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }

  Row(
    modifier = Modifier.weight(1f),
    horizontalArrangement = if (isMine) Arrangement.Start else Arrangement.End,
    verticalAlignment = Alignment.Bottom,
  ) {
    if (showOutgoingGroupAvatarSlot && currentUserName != null) {
      if (isLastInGroup) {
        Box(
          modifier = Modifier.width(34.dp),
          contentAlignment = Alignment.BottomStart,
        ) {
          CardinalAvatar(
            title = currentUserName.ifBlank { "من" },
            avatarUrl = currentUserAvatarUrl,
            avatarColor = currentUserAvatarColor,
            avatarIsHeavy = currentUserAvatarIsHeavy,
            isSupportBot = currentUserIsSupportBot,
            ringStyle = resolveAvatarRingStyle(
              isVerifiedBlue = senderIsVerifiedBlue,
              isPremiumYellow = senderIsPremiumYellow,
              isSupportBot = currentUserIsSupportBot,
            ),
            size = 30.dp,
            compactListMode = true,
            modifier = Modifier.testTag("group_outgoing_avatar"),
          )
        }
      } else {
        Spacer(modifier = Modifier.width(34.dp))
      }
    }

    val showChannelQuickForward =
      chatType == "channel" &&
        !isSelectionMode &&
        !message.isDeleted &&
        !protectContent &&
        message.messageType != "system" &&
        canQuickForward
    if (showChannelQuickForward) {
      Box(
        modifier =
          Modifier.padding(end = 4.dp, bottom = 2.dp)
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(CircleShape)
            .background(
              if (extColors.isDark) Color(0xFF1F2633).copy(alpha = 0.78f)
              else Color.Black.copy(alpha = 0.28f)
            )
            .clickable { actions.onQuickForward(latestMessage) }
            .testTag("channel_quick_forward_${message.id}"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Forward,
          contentDescription = "بازارسال سریع",
          tint = Color.White,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    Column(
      horizontalAlignment = if (isMine) Alignment.Start else Alignment.End,
      modifier = Modifier.widthIn(min = 72.dp, max = effectiveMaxWidth),
    ) {
      Box {
        Box(
          modifier =
            Modifier.widthIn(min = if (isJumboEmoji) 56.dp else 72.dp, max = effectiveMaxWidth)
              .let { mod ->
                if (isJumboEmoji) return@let mod
                if (groupBadgeBorderTier > 0) {
                  val radii =
                    if (isMine) {
                      when {
                        isFirstInGroup && isLastInGroup -> BubbleRadiiMineSingle
                        isFirstInGroup -> BubbleRadiiMineFirst
                        isLastInGroup -> BubbleRadiiMineLast
                        else -> BubbleRadiiMineMiddle
                      }
                    } else {
                      when {
                        isFirstInGroup && isLastInGroup -> BubbleRadiiPeerSingle
                        isFirstInGroup -> BubbleRadiiPeerFirst
                        isLastInGroup -> BubbleRadiiPeerLast
                        else -> BubbleRadiiPeerMiddle
                      }
                    }
                  mod.drawVipBubbleSurface(
                    bgBrush = if (isMine) outgoingBrush else null,
                    bgColor = extColors.incomingBubble,
                    radii = radii,
                    borderTier = groupBadgeBorderTier,
                  )
                } else {
                  if (isMine) mod.background(outgoingBrush, bubbleShape)
                  else mod.background(extColors.incomingBubble, bubbleShape)
                }
              }
                .combinedClickable(
                  interactionSource = null,
                  indication = null,
                  onClick = onBubbleTap,
                  onLongClick = null,
                  onDoubleClick = onBubbleDoubleTap,
                )
                .padding(
                  horizontal = if (isJumboEmoji) 4.dp else 11.dp,
                  vertical = if (isJumboEmoji) 2.dp else 7.dp,
                )
          ) {
            val bubbleInnerMaxWidth = (effectiveMaxWidth - 22.dp).coerceAtLeast(180.dp)
            val isVisualPendingUpload =
              pendingUpload != null &&
                (pendingUpload.messageType == "image_link" ||
                  pendingUpload.messageType == "video_link" ||
                  pendingUpload.messageType == "gif_link" ||
                  pendingUpload.isGif)
            val mediaDto = message.media
            val isVisualMediaBubble =
              isVisualPendingUpload ||
                (mediaDto != null &&
                  !mediaDto.isAudioOrVoice &&
                  !mediaDto.type.equals("file", ignoreCase = true))
            val isAttachmentBubble =
              !isVisualMediaBubble &&
                (pendingUpload != null || mediaDto != null)
            val hasCaptionOrHeader =
              !message.body.isNullOrBlank() ||
                message.replyTo != null ||
                message.forwardedFrom != null ||
                (showGroupAvatarSlot && isFirstInGroup && message.sender != null)

            val lockedVisualMediaWidth: Dp? =
              if (isVisualMediaBubble) {
                val cappedMaxW = bubbleInnerMaxWidth.coerceAtMost(276.dp)
                if (isVisualPendingUpload) {
                  cappedMaxW
                } else {
                  val safeUrlForRatio =
                    remember(mediaDto?.url) {
                      mediaDto?.url?.let { Formatters.resolveMediaUrl(it) ?: it }.orEmpty()
                    }
                  val isVidLike =
                    mediaDto?.type.equals("video", ignoreCase = true) ||
                      mediaDto?.mime?.lowercase()?.startsWith("video/") == true
                  val knownRatio =
                    remember(safeUrlForRatio, mediaDto?.width, mediaDto?.height) {
                      if (mediaDto != null && safeUrlForRatio.isNotBlank()) {
                        MediaAspectRatioCache.resolveMemoryOnlyRatio(
                          url = safeUrlForRatio,
                          media = mediaDto,
                        )
                      } else null
                    }
                  computeTelegramMediaBoxSize(
                    aspectRatio = knownRatio,
                    maxWidth = cappedMaxW,
                    maxHeight = 320.dp,
                    minWidth = if (isVidLike || mediaDto?.isGifMedia == true) 156.dp else 144.dp,
                    minHeight = 112.dp,
                    defaultRatio = 4f / 3f,
                    hasCaptionOrHeader = hasCaptionOrHeader,
                  ).width
                }
              } else {
                null
              }
            val isVoiceOrHasAttachmentCaption =
              isAttachmentBubble &&
                (hasCaptionOrHeader || mediaDto?.isAudioOrVoice == true || pendingUpload?.isVoice == true)

            val hasFullWidthChild =
              pendingUpload != null ||
                message.media != null ||
                message.poll != null ||
                (message.messageType == "contact" && message.contact != null) ||
                !parsedGlass?.buttons.isNullOrEmpty() ||
                inviteCodes.isNotEmpty()
            val useIntrinsicReplyWidth =
              !com.example.CardinalApplication.effectiveLowRam &&
                message.replyTo != null &&
                !hasFullWidthChild
            Column(
              modifier =
                when {
                  lockedVisualMediaWidth != null -> Modifier.width(lockedVisualMediaWidth)
                  isVoiceOrHasAttachmentCaption -> Modifier.width(bubbleInnerMaxWidth.coerceAtMost(284.dp))
                  isAttachmentBubble -> Modifier.widthIn(min = 224.dp, max = bubbleInnerMaxWidth.coerceAtMost(292.dp))
                  else ->
                    Modifier.widthIn(min = 48.dp, max = effectiveMaxWidth)
                      .then(if (useIntrinsicReplyWidth) Modifier.width(IntrinsicSize.Max) else Modifier)
                }
            ) {
            if (showGroupAvatarSlot && isFirstInGroup && message.sender != null && !isJumboEmoji) {
              val senderColor =
                remember(message.sender.id, extColors.isDark) {
                  val palette =
                    if (extColors.isDark) SenderNamePaletteDark else SenderNamePaletteLight
                  val idx = abs(message.sender.id.hashCode()) % palette.size
                  palette[idx]
                }
              val onSenderNameClick =
                remember(message.sender.id, actions) { { actions.onSenderClick(message.sender.id) } }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                  Modifier.padding(bottom = 2.dp)
                    .clip(SenderNameClipShape)
                    .clickable(onClick = onSenderNameClick),
              ) {
                Text(
                  text = message.sender.fullName,
                  style = textStyles.senderName,
                  fontWeight = FontWeight.SemiBold,
                  color = senderColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                VerifiedBadgesRow(
                  isVerifiedBlue = senderIsVerifiedBlue,
                  isPremiumYellow = senderIsPremiumYellow,
                  badgeSize = 14.dp,
                  isPremiumRed = senderIsPremiumRed,
                )
                if (senderStatusEmoji != null) {
                  Text(text = senderStatusEmoji, style = textStyles.statusEmoji, maxLines = 1)
                }
              }
            }

          if (message.forwardedFrom != null) {
            val ff = message.forwardedFrom
            val displaySource = ff.chatTitle?.takeIf { it.isNotBlank() } ?: ff.name ?: "کاربر"
            val onForwardClick = remember(ff, actions) { { actions.onForwardedFromClick(ff) } }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier =
                Modifier.padding(bottom = 4.dp)
                  .clip(ForwardChipShape)
                  .clickable(onClick = onForwardClick)
                  .padding(horizontal = 2.dp, vertical = 1.dp),
            ) {
              Icon(
                Icons.Default.Forward,
                contentDescription = null,
                tint = if (ff.canOpen) linkColor else linkColor.copy(alpha = 0.65f),
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = "بازارسال‌شده از $displaySource",
                style = MaterialTheme.typography.labelSmall,
                color = if (ff.canOpen) linkColor else linkColor.copy(alpha = 0.7f),
                fontWeight = if (ff.canOpen) FontWeight.SemiBold else FontWeight.Normal,
              )
            }
          }

          if (message.replyTo != null) {
            val replyId = message.replyTo.id
            val onReplyClick = remember(replyId, actions) { { actions.onReplyQuoteClick(replyId) } }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .widthIn(min = 96.dp, max = (effectiveMaxWidth - 20.dp).coerceAtLeast(110.dp))
                  .padding(bottom = 4.dp)
                  .clip(ReplyQuoteShape)
                  .background(if (isMine) extColors.outgoingReplyBg else extColors.incomingReplyBg)
                  .clickable(onClick = onReplyClick)
                  .padding(horizontal = 9.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                  modifier =
                    Modifier.width(2.5.dp)
                      .height(26.dp)
                      .background(
                        if (isMine) extColors.outgoingReplyBar else extColors.incomingReplyBar,
                        ReplyBarShape,
                      )
                )
                Spacer(modifier = Modifier.width(7.dp))
                Column(
                  modifier =
                    Modifier.widthIn(max = (effectiveMaxWidth - 48.dp).coerceAtLeast(80.dp))
                ) {
                  Text(
                    text = message.replyTo.senderName ?: "پیام",
                    style = textStyles.replySender,
                    color = if (isMine) extColors.outgoingReplyBar else extColors.accentText,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val replyPreviewText =
                    remember(message.replyTo.body) {
                      GlassButtonParser.formatPreview(message.replyTo.body ?: "رسانه")
                    }
                  Text(
                    text = replyPreviewText,
                    style = textStyles.replyBody,
                    color = textColor.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
            }
          }

          if (message.isDeleted || message.messageType == "deleted") {
            Text(
              text = "این پیام حذف شده است.",
              style = MaterialTheme.typography.bodySmall,
              color = metaColor,
            )
          } else {
            if (message.messageType == "contact" && message.contact != null) {
              val c = message.contact
              Surface(
                color =
                  if (isMine) extColors.outgoingReplyBg
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
              ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    CardinalAvatar(
                      title = c.fullName,
                      avatarUrl = null,
                      avatarColor = c.avatarColor,
                      size = 42.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = c.fullName,
                        style = MaterialTheme.typography.titleSmall,
                        color = textColor,
                      )
                      if (!c.phone.isNullOrBlank()) {
                        Text(
                          text = Formatters.formatPhone(c.phone),
                          style = MaterialTheme.typography.bodySmall,
                          color = metaColor,
                        )
                      }
                      if (!c.username.isNullOrBlank()) {
                        Text(
                          text = Formatters.formatHandle(c.username),
                          style = MaterialTheme.typography.labelMedium,
                          color = linkColor,
                          fontWeight = FontWeight.Medium,
                          modifier =
                            Modifier.minimumInteractiveComponentSize()
                              .clip(RoundedCornerShape(6.dp))
                              .clickable { actions.onUsernameClick(c.username) }
                              .padding(vertical = 2.dp),
                        )
                      }
                    }
                  }
                  FilledTonalButton(
                    onClick = { actions.onContactClick(c.userId) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
                  ) {
                    Icon(
                      Icons.Default.ChatBubbleOutline,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("شروع گفت‌وگو")
                  }
                }
              }
            }

            if (pendingUpload != null) {
              UploadingMediaBubbleCard(
                uploadState = pendingUpload,
                textColor = textColor,
                metaColor = metaColor,
                isInOutgoingBubble = isMine,
                onCancel = { actions.onCancelMediaUpload(message.id) },
                onRetry = { actions.onRetryMediaUpload(message.id) },
                onDiscard = { actions.onDiscardMediaUpload(message.id) },
                modifier =
                  Modifier.padding(bottom = if (!message.body.isNullOrBlank()) 6.dp else 2.dp),
              )
            } else if (message.media != null) {
              LinkMediaCard(
                media = message.media,
                textColor = textColor,
                metaColor = metaColor,
                isInOutgoingBubble = isMine,
                messageId = message.id,
                downloadedRecordOverride = downloadedRecordOverride,
                downloadTaskStateOverride = downloadTaskStateOverride,
                isGifSavedOverride = isGifSavedOverride,
                downloadPrefsOverride = downloadPrefsOverride,
                useHoistedState = true,
                forcedWidth = lockedVisualMediaWidth,
                hasCaptionOrHeader = hasCaptionOrHeader,
                modifier =
                  Modifier.padding(bottom = if (!message.body.isNullOrBlank()) 6.dp else 2.dp),
              )
            }

            if (message.poll != null) {
              val onVotePoll = remember(message.id, actions) { { idxs: List<Int> -> actions.onVotePoll(message.id, idxs) } }
              val onViewPollVoters = remember(message.id, actions) { { actions.onViewPollVoters(message.id) } }
              val onClosePoll = remember(message.id, actions) { { actions.onClosePoll(message.id) } }
              PollBubbleCard(
                poll = message.poll,
                textColor = textColor,
                metaColor = metaColor,
                accentColor = if (isMine) Color(0xFFBAE6FD) else extColors.accent,
                canClose = canClosePoll,
                onVote = onVotePoll,
                onViewVoters = onViewPollVoters,
                onClosePoll = onClosePoll,
                modifier = Modifier.widthIn(min = 210.dp, max = effectiveMaxWidth).padding(bottom = 4.dp),
              )
            } else if (!message.body.isNullOrBlank() && message.messageType != "contact") {
              val sharedAnimeCard =
                if (message.body.contains(com.example.data.anime.AnimeShareCodec.OPEN_TAG)) {
                  remember(message.body) {
                    com.example.data.anime.AnimeShareCodec.decodeOrNull(message.body)
                  }
                } else null
              val bodyTextToRender = parsedGlass?.cleanText ?: message.body
              if (sharedAnimeCard != null) {
                com.example.ui.components.SharedAnimeMessageCard(
                  card = sharedAnimeCard,
                  hasRedBadge = currentUserIsPremiumRed,
                  textColor = textColor,
                  metaColor = metaColor,
                  isMine = isMine,
                  onClick = { actions.onSharedAnimeClick(sharedAnimeCard) },
                  modifier = Modifier.padding(bottom = 2.dp),
                )
              } else if (isJumboEmoji && parsedGlass?.buttons.isNullOrEmpty()) {
                Text(
                  text = bodyTextToRender.trim(),
                  fontSize = 44.sp,
                  lineHeight = 52.sp,
                )
              } else if (bodyTextToRender.isNotBlank()) {
                RichMessageText(
                  text = bodyTextToRender,
                  textColor = textColor,
                  linkColor = linkColor,
                  fontSize = messageFontSizeSp.sp,
                  highlightUsername = highlightUsername,
                  onUsernameClick = richTextCallbacks.onUsernameClick,
                  onHashtagClick = richTextCallbacks.onHashtagClick,
                  onPermalinkClick = richTextCallbacks.onPermalinkClick,
                  onInviteCodeClick = richTextCallbacks.onInviteCodeClick,
                  onUrlClick = richTextCallbacks.onUrlClick,
                  onPlainTextClick = onBubbleTap,
                  onLongPress = null,
                  onDoubleTap = onBubbleDoubleTap,
                )
              }

              inviteCodes.forEach { code ->
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                  color =
                    if (isMine) extColors.outgoingReplyBg
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                  shape = InviteCardShape,
                  border = BorderStroke(0.75.dp, linkColor.copy(alpha = 0.3f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    SettingsIconBadge(Icons.Default.GroupAdd, MaterialTheme.colorScheme.primary, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "دعوت به گروه/کانال خصوصی",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                      )
                      Text(
                        text = "کد دعوت: $code",
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    FilledTonalButton(
                      onClick = { actions.onInviteCodeClick(code) },
                      shape = RoundedCornerShape(10.dp),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                      modifier = Modifier.heightIn(min = 38.dp),
                    ) {
                      Text("عضویت")
                    }
                  }
                }
              }

              if (allowGlassMessages) {
                val glassButtons = parsedGlass?.buttons.orEmpty()
                glassButtons.forEach { btn ->
                  Spacer(modifier = Modifier.height(6.dp))
                  Surface(
                    onClick = { actions.onUrlClick(btn.url) },
                    color =
                      if (isMine) extColors.outgoingReplyBg
                      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.75.dp, linkColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.Center,
                    ) {
                      Text(
                        text = btn.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = linkColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = null,
                        tint = linkColor,
                        modifier = Modifier.size(15.dp),
                      )
                    }
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(3.dp))

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.align(Alignment.End),
          ) {
            if (chatType == "channel" && signMessages && message.sender != null) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = message.sender.fullName,
                  style = MaterialTheme.typography.labelSmall,
                  color = metaColor,
                  fontWeight = FontWeight.Medium,
                )
                VerifiedBadgesRow(
                  isVerifiedBlue = senderIsVerifiedBlue,
                  isPremiumYellow = senderIsPremiumYellow,
                  badgeSize = 12.dp,
                  isPremiumRed = senderIsPremiumRed,
                )
              }
            }
            if (chatType == "channel") {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Icon(
                  Icons.Default.Visibility,
                  contentDescription = "تعداد بازدید",
                  tint = metaColor,
                  modifier = Modifier.size(13.dp),
                )
                Text(
                  text = Formatters.formatInt(message.viewsCount),
                  style = MaterialTheme.typography.labelSmall,
                  color = metaColor,
                )
              }
            }
            if (message.isEdited) {
              Text(
                text = "ویرایش‌شده",
                style = MaterialTheme.typography.labelSmall,
                color = metaColor,
              )
            }
            if (message.isStarred) {
              Text(text = "★", fontSize = 11.sp, color = PremiumYellow)
            }
            if (message.isSilent) {
              Text(text = "🔕", fontSize = 10.sp)
            }
            if (!message.expiresAt.isNullOrBlank()) {
              Text(text = "⏳", fontSize = 10.sp)
            }
            if (isJumboEmoji) {
              Row(
                modifier =
                  Modifier
                    .background(extColors.datePillBg, PillShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = formattedTime,
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                )
                if (message.isMine && chatType != "channel" && chatType != "saved") {
                  val status =
                    when {
                      message.deliveryStatus == "failed" -> "failed"
                      message.id < 0L -> "sending"
                      peerMaxReadId != null && message.id <= peerMaxReadId -> "read"
                      peerMaxDeliveredId != null && message.id <= peerMaxDeliveredId -> "delivered"
                      else -> message.deliveryStatus ?: "sent"
                    }
                  Box(
                    modifier =
                      if (status == "failed")
                        Modifier.clip(TickClipShape).clickable(onClick = onMenuClick)
                      else Modifier
                  ) {
                    DeliveryTicks(
                      status = status,
                      inOutgoingBubble = true,
                      isDarkTheme = true,
                      isSelected = isSelected,
                      tintDefault = Color.White.copy(alpha = 0.85f),
                    )
                  }
                }
              }
            } else {
              Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall,
                color = metaColor,
              )
              if (message.isMine && chatType != "channel" && chatType != "saved") {
                val status =
                  when {
                    message.deliveryStatus == "failed" -> "failed"
                    message.id < 0L -> "sending"
                    peerMaxReadId != null && message.id <= peerMaxReadId -> "read"
                    peerMaxDeliveredId != null && message.id <= peerMaxDeliveredId -> "delivered"
                    else -> message.deliveryStatus ?: "sent"
                  }
                val tickClick =
                  when {
                    status == "failed" -> onMenuClick
                    chatType == "group" && message.id > 0L -> remember(message.id, actions) { { actions.onSeenByClick(message.id) } }
                    else -> null
                  }
                if (tickClick != null) {
                  Box(modifier = Modifier.clip(TickClipShape).clickable(onClick = tickClick)) {
                    DeliveryTicks(
                      status = status,
                      inOutgoingBubble = true,
                      isDarkTheme = extColors.isDark,
                      isSelected = isSelected,
                      tintDefault = metaColor,
                    )
                  }
                } else {
                  DeliveryTicks(
                    status = status,
                    inOutgoingBubble = true,
                    isDarkTheme = extColors.isDark,
                    isSelected = isSelected,
                    tintDefault = metaColor,
                  )
                }
              }
            }
          }
        }
          }
        if (heartBurstTrigger > 0) {
          HeartBurstOverlay(
            trigger = heartBurstTrigger,
            modifier = Modifier.align(Alignment.Center),
            onFinished = { heartBurstTrigger = 0 },
          )
        }
      }

      val reactionItems = reactions.items
      if (reactionItems.isNotEmpty()) {
        val onReactionToggle =
          remember(message.id, actions) { { emoji: String -> actions.onReactionToggle(message.id, emoji) } }
        if (reactionItems.size <= 3) {
          Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            for (i in reactionItems.indices) {
              ReactionChip(
                reaction = reactionItems[i],
                extColors = extColors,
                onToggle = onReactionToggle,
              )
            }
          }
        } else {
          FlowRow(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            for (i in reactionItems.indices) {
              ReactionChip(
                reaction = reactionItems[i],
                extColors = extColors,
                onToggle = onReactionToggle,
              )
            }
          }
        }
      }
    }

    if (showGroupAvatarSlot && message.sender != null) {
      if (isLastInGroup) {
        Box(
          modifier = Modifier.width(36.dp),
          contentAlignment = Alignment.BottomEnd,
        ) {
          val onGroupSenderClick =
            remember(message.sender.id, actions) { { actions.onSenderClick(message.sender.id) } }
          CardinalAvatar(
            title = message.sender.fullName,
            avatarUrl = message.sender.avatarUrl,
            avatarColor = message.sender.avatarColor,
            avatarIsHeavy = message.sender.avatarIsHeavy,
            ringStyle = resolveAvatarRingStyle(
              isVerifiedBlue = senderIsVerifiedBlue,
              isPremiumYellow = senderIsPremiumYellow,
            ),
            size = 32.dp,
            compactListMode = true,
            modifier = Modifier.testTag("group_sender_avatar_${message.sender.id}"),
            onClick = onGroupSenderClick,
          )
        }
      } else {
        Spacer(modifier = Modifier.width(36.dp))
      }
    }
  }
  }
  }
}

@Composable
private fun ReactionChip(
  reaction: ReactionDto,
  extColors: CardinalExtendedColors,
  onToggle: (String) -> Unit,
) {
  val chipBg =
    if (reaction.reactedByMe) extColors.accentSoft
    else if (extColors.isDark) Color(0xFF1F2530)
    else Color.White.copy(alpha = 0.94f)
  val chipBorderColor =
    if (reaction.reactedByMe) extColors.accent.copy(alpha = 0.65f)
    else extColors.divider
  val chipBorderWidth = if (reaction.reactedByMe) 0.9.dp else 0.5.dp
  Row(
    modifier =
      Modifier
        .height(26.dp)
        .background(chipBg, ReactionChipShape)
        .border(chipBorderWidth, chipBorderColor, ReactionChipShape)
        .clickable { onToggle(reaction.emoji) }
        .padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(text = reaction.emoji, fontSize = 13.sp)
    Text(
      text = Formatters.formatInt(reaction.count),
      style = MaterialTheme.typography.labelSmall,
      color = if (reaction.reactedByMe) extColors.accentText else extColors.textPrimary,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun MessageMenuActionRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  tint: Color,
  isDestructive: Boolean = false,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
      color = if (isDestructive) BannedRed else tint,
      fontWeight = FontWeight.Normal,
    )
  }
}

@Composable
private fun SendSpoilerMessageDialog(
  onDismiss: () -> Unit,
  onSend: (String) -> Unit,
) {
  var visiblePrefix by remember { mutableStateOf("") }
  var secretText by remember { mutableStateOf("") }

  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("ارسال پیام اسپویلر (متن مخفی)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CardinalTextField(
          value = visiblePrefix,
          onValueChange = { if (it.length <= 500) visiblePrefix = it },
          label = { Text("متن عادی قبل از اسپویلر (اختیاری)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        CardinalTextField(
          value = secretText,
          onValueChange = {
            val cleaned = it.replace("\n", " ").replace("|", "")
            if (cleaned.length <= 400) secretText = cleaned
          },
          label = { Text("متن مخفی (حداکثر ۴۰۰ کاراکتر)") },
          singleLine = false,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("spoiler_secret_input"),
        )
        Text(
          text = "متن مخفی با پوشش تار ارسال می‌شود و با لمس کاربر نمایش داده خواهد شد.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        enabled = secretText.isNotBlank(),
        onClick = {
          val prefix = visiblePrefix.trim()
          val secret = secretText.trim()
          val payload = if (prefix.isNotEmpty()) "$prefix ||$secret||" else "||$secret||"
          onSend(payload)
        },
        modifier = Modifier.testTag("spoiler_send_confirm"),
      ) {
        Text("ارسال اسپویلر")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } },
  )
}

@Composable
private fun SendLinkMediaDialog(
  onDismiss: () -> Unit,
  onSend: (String, String, String) -> Unit,
) {
  var url by remember { mutableStateOf("") }
  var caption by remember { mutableStateOf("") }
  var selectedType by remember { mutableStateOf("auto") }

  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("ارسال لینک رسانه (تصویر / ویدیو / فایل)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CardinalTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("لینک مستقیم (https://...)") },
          singleLine = true,
          isLtr = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
              "auto" to "تشخیص خودکار",
              "image_link" to "تصویر",
              "video_link" to "ویدیو",
              "file_link" to "فایل",
            )
            .forEach { (typeKey, label) ->
              FilterChip(
                selected = selectedType == typeKey,
                onClick = { selectedType = typeKey },
                label = { Text(label) },
              )
            }
        }
        CardinalTextField(
          value = caption,
          onValueChange = { if (it.length <= 1024) caption = it },
          label = { Text("کپشن اختیاری (پشتیبانی از ||اسپویلر||)") },
          singleLine = false,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        AssistChip(
          onClick = {
            val next = if (caption.isBlank()) "||متن مخفی||" else "$caption ||متن مخفی||"
            if (next.length <= 1024) caption = next
          },
          label = { Text("افزودن متن اسپویلر ||...||") },
          leadingIcon = {
            Icon(
              Icons.Default.VisibilityOff,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
        )
      }
    },
    confirmButton = {
      Button(onClick = { if (url.isNotBlank()) onSend(url, selectedType, caption) }) {
        Text("ارسال")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("لغو") } },
  )
}

private class DraftTextRef(var text: String = "")

@Composable
private fun HeartBurstOverlay(
  trigger: Int,
  modifier: Modifier = Modifier,
  onFinished: () -> Unit,
) {
  val progress = remember { Animatable(0f) }
  LaunchedEffect(trigger) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
    )
    onFinished()
  }
  Text(
    text = "❤️",
    fontSize = 36.sp,
    modifier =
      modifier.graphicsLayer {
        val p = progress.value
        val heartScale =
          when {
            p < 0.28f -> 0.4f + (p / 0.28f) * 1.05f
            p < 0.55f -> 1.45f - ((p - 0.28f) / 0.27f) * 0.25f
            else -> 1.2f + ((p - 0.55f) / 0.45f) * 0.15f
          }
        val heartAlpha = if (p < 0.55f) 1f else (1f - (p - 0.55f) / 0.45f).coerceIn(0f, 1f)
        scaleX = heartScale
        scaleY = heartScale
        alpha = heartAlpha
        translationY = -p * 42f
      },
  )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ChatComposerBar(
  chatId: Long,
  chat: ChatDto?,
  initialDraft: String,
  composerSyncNonce: Long,
  editingMessageId: Long?,
  clearDraftSignal: Int,
  isEditing: Boolean,
  isSilentSend: Boolean,
  slowModeWaitSeconds: Int,
  showSendOptionsMenu: Boolean,
  trayMode: InputTrayMode,
  preferredPanelMode: EmojiPanelMode,
  onPanelModeChange: (EmojiPanelMode) -> Unit,
  holdingHeightForImeOpen: Boolean,
  savedImeHeightPx: Int,
  imeOnlyState: State<Int>,
  recentEmojis: List<String>,
  composerFocusRequester: FocusRequester,
  sendFabColor: Color,
  onDraftSnapshot: (String) -> Unit,
  onSend: (String) -> Unit,
  onSendSilentOnce: (String) -> Unit = {},
  onOpenSchedulePicker: () -> Unit,
  onSetShowSendOptionsMenu: (Boolean) -> Unit,
  onToggleSilentSend: () -> Unit,
  onOpenAttachSheet: () -> Unit,
  onOpenSpoilerDialog: () -> Unit = {},
  onTrayModeChange: (InputTrayMode, Boolean) -> Unit,
  onRecordRecentEmoji: (String) -> Unit,
  onGifSelected: (GifItem) -> Unit = {},
  onPickLocalGif: () -> Unit = {},
  onVoiceRecorded: (RecordedVoiceFile) -> Unit = {},
) {
  val extColors = LocalCardinalColors.current
  val haptic = LocalHapticFeedback.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val view = LocalView.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val voiceRecorder = remember(context) { VoiceRecorderManager(context.applicationContext) }
  val voiceRecState by voiceRecorder.state.collectAsStateWithLifecycle()

  LaunchedEffect(voiceRecorder) {
    voiceRecorder.onAutoStopped = { result ->
      when (result) {
        is VoiceStopResult.Ready -> onVoiceRecorded(result.voice)
        is VoiceStopResult.Error -> Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
      }
    }
  }

  DisposableEffect(chatId) {
    onDispose {
      voiceRecorder.cancel()
    }
  }

  val startVoiceRecording: () -> Unit = {
    keyboardController?.hide()
    onTrayModeChange(InputTrayMode.NONE, false)
    val started = voiceRecorder.start()
    if (started.isFailure) {
      Toast.makeText(context, "امکان شروع ضبط صدا وجود نداشت.", Toast.LENGTH_SHORT).show()
    } else {
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }

  val recordAudioPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        startVoiceRecording()
      } else {
        Toast.makeText(
          context,
          "برای ضبط و ارسال پیام صوتی، مجوز دسترسی به میکروفون لازم است.",
          Toast.LENGTH_LONG,
        ).show()
      }
    }

  val textFieldState = key(chatId) { rememberTextFieldState(initialText = initialDraft) }
  val draftTextSnapshot by remember(textFieldState) { derivedStateOf { textFieldState.text.toString() } }

  LaunchedEffect(textFieldState) {
    snapshotFlow { textFieldState.text.toString() }
      .collect { latestText ->
        onDraftSnapshot(latestText)
      }
  }
  LaunchedEffect(composerSyncNonce, editingMessageId, textFieldState) {
    if (composerSyncNonce > 0L || editingMessageId != null) {
      if (textFieldState.text.toString() != initialDraft) {
        textFieldState.setTextAndPlaceCursorAtEnd(initialDraft)
      }
    }
  }
  LaunchedEffect(clearDraftSignal, textFieldState) {
    if (clearDraftSignal > 0) {
      textFieldState.clearText()
    }
  }

  val latestOnDraftSnapshot by rememberUpdatedState(onDraftSnapshot)
  val useNewContextMenu = ComposeFoundationFlags.isNewContextMenuEnabled

  val cardinalTextToolbar =
    remember(view, textFieldState) {
      CardinalAndroidTextToolbar(
        view = view,
        hasSelection = { textFieldState.selection.length > 0 },
        formatItemsProvider = {
          listOf(
            TextFormatMenuItem(101, "پررنگ") {
              applyMarkdownToState(textFieldState, "**", "**", "متن پررنگ")?.let(latestOnDraftSnapshot)
            },
            TextFormatMenuItem(102, "مورب") {
              applyMarkdownToState(textFieldState, "*", "*", "متن مورب")?.let(latestOnDraftSnapshot)
            },
            TextFormatMenuItem(103, "خط‌خورده") {
              applyMarkdownToState(textFieldState, "~~", "~~", "خط‌خورده")?.let(latestOnDraftSnapshot)
            },
            TextFormatMenuItem(104, "تک‌فاصله (مونو)") {
              applyMarkdownToState(textFieldState, "`", "`", "code")?.let(latestOnDraftSnapshot)
            },
            TextFormatMenuItem(105, "بلوک کد") {
              applyMarkdownToState(textFieldState, "```\n", "\n```", "code")?.let(latestOnDraftSnapshot)
            },
            TextFormatMenuItem(106, "اسپویلر") {
              applyMarkdownToState(textFieldState, "||", "||", "متن مخفی")?.let(latestOnDraftSnapshot)
            },
            TextFormatMenuItem(107, "نقل‌قول") {
              applyQuoteToState(textFieldState)?.let(latestOnDraftSnapshot)
            },
          )
        },
      )
    }
  DisposableEffect(cardinalTextToolbar) {
    onDispose { cardinalTextToolbar.hide() }
  }

  val latestTrayMode by rememberUpdatedState(trayMode)
  LaunchedEffect(trayMode) {
    if (trayMode == InputTrayMode.KEYBOARD) {
      runCatching { composerFocusRequester.requestFocus() }
      keyboardController?.show()
      delay(60L)
      keyboardController?.show()
    }
  }

  if (isSilentSend && !isEditing) {
    Surface(
      color = extColors.accentSoft,
      modifier = Modifier.fillMaxWidth().testTag("silent_send_active_pill"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.NotificationsOff,
          contentDescription = null,
          tint = extColors.accentText,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = "ارسال بی‌صدا فعال است — پیام‌ها بدون اعلان ارسال می‌شوند",
          style = MaterialTheme.typography.labelSmall,
          color = extColors.accentText,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onToggleSilentSend,
          modifier = Modifier.minimumInteractiveComponentSize().size(32.dp),
        ) {
          Icon(
            Icons.Default.Close,
            contentDescription = "لغو ارسال بی‌صدا",
            tint = extColors.accentText,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }

  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

  // Modern RTL Telegram-style Composer Row:
  // Rightmost (Start in RTL): Circular Mic / Send button (44.dp, 2s hold-to-schedule when text present)
  // Beside Send: Attach button (40.dp)
  // Center (weight 1f): Rounded pill BasicTextField with Emoji toggle inside Left (End) edge
  val waitSec = slowModeWaitSeconds
  val hasAnyChar = draftTextSnapshot.isNotEmpty()
  val isVoiceMode = !hasAnyChar && !isEditing && waitSec == 0
  val canTapSend = draftTextSnapshot.isNotBlank() && waitSec == 0
  var isSendPressed by remember { mutableStateOf(false) }
  val isUltraLiteComposer = CardinalApplication.effectiveLowRam
  val targetSendScale = if (isSendPressed) 0.90f else 1f
  val targetSendBg =
    when {
      canTapSend || isVoiceMode -> sendFabColor
      waitSec > 0 -> sendFabColor.copy(alpha = 0.72f)
      extColors.isDark -> Color(0xFF232B3A)
      else -> Color(0xFFDCE3EC)
    }
  val targetSendTint =
    when {
      canTapSend || isVoiceMode || hasAnyChar -> Color.White
      extColors.isDark -> Color(0xFFAEB6C4)
      else -> Color(0xFF5A6577)
    }
  val sendScale =
    if (isUltraLiteComposer) targetSendScale
    else
      animateFloatAsState(
        targetValue = targetSendScale,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "sendBtnScale",
      ).value
  val sendBgColor =
    if (isUltraLiteComposer) targetSendBg
    else
      animateColorAsState(
        targetValue = targetSendBg,
        animationSpec = tween(durationMillis = 150),
        label = "sendBtnBg",
      ).value
  val sendIconTint =
    if (isUltraLiteComposer) targetSendTint
    else
      animateColorAsState(
        targetValue = targetSendTint,
        animationSpec = tween(durationMillis = 150),
        label = "sendBtnTint",
      ).value
  var holdProgress by remember { mutableFloatStateOf(0f) }
  val latestDraftText by rememberUpdatedState(draftTextSnapshot)
  val latestCanTapSend by rememberUpdatedState(canTapSend)
  val latestIsVoiceMode by rememberUpdatedState(isVoiceMode)

  if (voiceRecState.isRecording) {
    VoiceRecordingComposerBar(
      recState = voiceRecState,
      isUploading = false,
      uploadProgress = 0f,
      sendFabColor = sendFabColor,
      onSendClick = {
        when (val result = voiceRecorder.stopAndCollect()) {
          is VoiceStopResult.Ready -> onVoiceRecorded(result.voice)
          is VoiceStopResult.Error -> Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
        }
      },
      onCancelClick = {
        voiceRecorder.cancel()
      },
    )
  } else {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(extColors.topBarBackground)
        .padding(horizontal = 6.dp, vertical = 6.dp),
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    // 1. Rightmost (Start in RTL): Circular Send Button with 2000ms hold-to-schedule progress ring
    Box(contentAlignment = Alignment.Center) {
      Box(
        modifier =
          Modifier.size(48.dp)
            .clip(CircleShape)
            .pointerInput(isEditing) {
              val slopPx = 16.dp.toPx()
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                isSendPressed = true
                val pressStart = System.currentTimeMillis()
                var holdJob: kotlinx.coroutines.Job? = null
                var firedSchedule = false
                try {
                  if (!isEditing && !latestIsVoiceMode) {
                    holdJob =
                      scope.launch {
                        delay(180L)
                        val remaining = 270L
                        val startRing = System.currentTimeMillis()
                        while (true) {
                          val elapsed = System.currentTimeMillis() - startRing
                          val frac = (elapsed.toFloat() / remaining.toFloat()).coerceIn(0f, 1f)
                          holdProgress = frac
                          if (frac >= 1f) {
                            firedSchedule = true
                            holdProgress = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSetShowSendOptionsMenu(true)
                            break
                          }
                          delay(16L)
                        }
                      }
                  }
                  while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                      val heldMs = System.currentTimeMillis() - pressStart
                      val pos = change.position
                      val insideBounds =
                        pos.x >= -slopPx &&
                          pos.x <= size.width + slopPx &&
                          pos.y >= -slopPx &&
                          pos.y <= size.height + slopPx
                      if (!firedSchedule && insideBounds) {
                        if (latestIsVoiceMode) {
                          val granted =
                            ContextCompat.checkSelfPermission(
                              context,
                              Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                          if (granted) {
                            startVoiceRecording()
                          } else {
                            recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                          }
                        } else if (heldMs < 450L) {
                          if (latestCanTapSend) {
                            val textToSend = latestDraftText
                            textFieldState.clearText()
                            onSend(textToSend)
                          }
                        } else if (!isEditing) {
                          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                          onSetShowSendOptionsMenu(true)
                        }
                      }
                      break
                    }
                  }
                } finally {
                  holdJob?.cancel()
                  isSendPressed = false
                  holdProgress = 0f
                }
              }
            }
            .testTag("chat_send_button"),
        contentAlignment = Alignment.Center,
      ) {
        if (holdProgress > 0f) {
          val ringColor = sendFabColor
          Canvas(modifier = Modifier.size(48.dp)) {
            drawArc(
              color = ringColor.copy(alpha = 0.25f),
              startAngle = 0f,
              sweepAngle = 360f,
              useCenter = false,
              style = Stroke(width = 3.dp.toPx()),
            )
            drawArc(
              color = ringColor,
              startAngle = -90f,
              sweepAngle = 360f * holdProgress,
              useCenter = false,
              style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
          }
        }
        Box(
          modifier =
            Modifier.size(44.dp)
              .graphicsLayer {
                scaleX = sendScale
                scaleY = sendScale
              }
              .clip(CircleShape)
              .then(
                if (waitSec == 0 && (canTapSend || isVoiceMode || hasAnyChar)) {
                  Modifier.background(
                    if (com.example.CardinalApplication.effectiveUltraLowEnd) {
                      SolidColor(sendFabColor)
                    } else {
                      Brush.verticalGradient(
                        colors = listOf(sendFabColor, extColors.outgoingBubbleEnd.takeIf { extColors.isDark } ?: sendFabColor.copy(alpha = 0.88f))
                      )
                    }
                  )
                } else {
                  Modifier.background(sendBgColor)
                }
              ),
          contentAlignment = Alignment.Center,
        ) {
          if (waitSec > 0) {
            Text(
              text = Formatters.formatInt(waitSec),
              color = Color.White,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
            )
          } else {
            AnimatedContent(
              targetState = isVoiceMode,
              transitionSpec = {
                if (com.example.CardinalApplication.effectiveUltraLowEnd) {
                  androidx.compose.animation.EnterTransition.None togetherWith
                    androidx.compose.animation.ExitTransition.None
                } else {
                  (fadeIn(tween(140)) + scaleIn(tween(140), initialScale = 0.72f)) togetherWith
                    (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.72f))
                }
              },
              label = "micSendSwap",
            ) { voiceActive ->
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Icon(
                  imageVector =
                    when {
                      isEditing -> Icons.Default.Check
                      voiceActive -> Icons.Rounded.Mic
                      else -> Icons.AutoMirrored.Rounded.Send
                    },
                  contentDescription =
                    when {
                      isEditing -> "ذخیره ویرایش"
                      voiceActive -> "ضبط و ارسال پیام صوتی"
                      else -> "ارسال (نگه‌داشتن ۲ ثانیه برای زمان‌بندی)"
                    },
                  tint = sendIconTint,
                  modifier = Modifier.size(21.dp),
                )
              }
            }
          }
        }
      }
      DropdownMenu(
        expanded = showSendOptionsMenu,
        onDismissRequest = { onSetShowSendOptionsMenu(false) },
      ) {
        if (draftTextSnapshot.isNotBlank() && waitSec == 0) {
          DropdownMenuItem(
            text = { Text("ارسال بدون صدا 🔕") },
            leadingIcon = { Icon(Icons.Outlined.NotificationsOff, contentDescription = null) },
            onClick = {
              onSetShowSendOptionsMenu(false)
              val textToSend = draftTextSnapshot
              textFieldState.clearText()
              onSendSilentOnce(textToSend)
            },
            modifier = Modifier.testTag("send_options_silent_once"),
          )
        }
        if (draftTextSnapshot.isNotBlank()) {
          DropdownMenuItem(
            text = { Text("ارسال زمان‌بندی‌شده ⏰") },
            leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
            onClick = {
              onSetShowSendOptionsMenu(false)
              onOpenSchedulePicker()
            },
          )
        }
        DropdownMenuItem(
          text = {
            Text(
              if (isSilentSend) "حالت ارسال بی‌صدا (روشن)"
              else "حالت ارسال بی‌صدا (مداوم)"
            )
          },
          leadingIcon = {
            Icon(
              if (isSilentSend) Icons.Outlined.NotificationsActive
              else Icons.Outlined.NotificationsOff,
              contentDescription = null,
            )
          },
          onClick = {
            onSetShowSendOptionsMenu(false)
            onToggleSilentSend()
          },
        )
        DropdownMenuItem(
          text = { Text("ارسال پیام اسپویلر (متن مخفی)") },
          leadingIcon = { Icon(Icons.Default.VisibilityOff, contentDescription = null) },
          onClick = {
            onSetShowSendOptionsMenu(false)
            onOpenSpoilerDialog()
          },
          modifier = Modifier.testTag("send_options_spoiler"),
        )
      }
    }

    // 2. Center (weight 1f): Rounded pill BasicTextField(state) with attach button inside start edge
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = if (extColors.isDark) Color(0xFF0F141D) else extColors.groupedBackground,
      border = if (extColors.isDark) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)) else null,
      modifier = Modifier.weight(1f),
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .padding(
              start = if (!isEditing) 2.dp else 14.dp,
              end = 2.dp,
              top = 2.dp,
              bottom = 2.dp,
            ),
        verticalAlignment = Alignment.Bottom,
      ) {
        if (!isEditing) {
          IconButton(
            onClick = onOpenAttachSheet,
            modifier = Modifier.size(48.dp).testTag("chat_attach_button"),
          ) {
            Icon(
              Icons.Default.AttachFile,
              contentDescription = "ارسال پیوست، نظرسنجی، مخاطب یا لینک",
              tint = extColors.textSecondary,
              modifier = Modifier.size(22.dp),
            )
          }
          if (chat?.type == "channel") {
            IconButton(
              onClick = {
                onToggleSilentSend()
                Toast.makeText(
                  context,
                  if (!isSilentSend) "ارسال بی‌صدا فعال شد." else "ارسال بی‌صدا خاموش شد.",
                  Toast.LENGTH_SHORT,
                ).show()
              },
              modifier = Modifier.size(44.dp).minimumInteractiveComponentSize().testTag("channel_silent_bell_button"),
            ) {
              Icon(
                imageVector =
                  if (isSilentSend) Icons.Outlined.NotificationsOff
                  else Icons.Outlined.Notifications,
                contentDescription = if (isSilentSend) "خاموش کردن ارسال بی‌صدا" else "ارسال بی‌صدا در کانال",
                tint = if (isSilentSend) extColors.accentText else extColors.textSecondary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
        Box(
          modifier =
            Modifier.weight(1f)
              .padding(vertical = 10.dp)
              .pointerInput(Unit) {
                awaitEachGesture {
                  awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                  if (latestTrayMode == InputTrayMode.EMOJI) {
                    onTrayModeChange(InputTrayMode.KEYBOARD, true)
                    runCatching { composerFocusRequester.requestFocus() }
                    keyboardController?.show()
                  }
                }
              },
          contentAlignment = Alignment.CenterStart,
        ) {
          if (draftTextSnapshot.isEmpty()) {
            Text(
              text = "پیام...",
              style = MaterialTheme.typography.bodyLarge,
              color = extColors.textDim,
            )
          }
          val fieldModifier =
            Modifier.fillMaxWidth()
              .focusRequester(composerFocusRequester)
              .then(
                if (useNewContextMenu) {
                  Modifier.cardinalTextFormattingMenu(
                    textFieldState = textFieldState,
                    onTextChanged = latestOnDraftSnapshot,
                  )
                } else {
                  Modifier
                }
              )
              .testTag("chat_message_input")

          if (useNewContextMenu) {
            BasicTextField(
              state = textFieldState,
              lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
              inputTransformation = InputTransformation.maxLength(4096),
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = extColors.textPrimary),
              cursorBrush = SolidColor(extColors.accent),
              modifier = fieldModifier,
            )
          } else {
            CompositionLocalProvider(LocalTextToolbar provides cardinalTextToolbar) {
              BasicTextField(
                state = textFieldState,
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                inputTransformation = InputTransformation.maxLength(4096),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = extColors.textPrimary),
                cursorBrush = SolidColor(extColors.accent),
                modifier = fieldModifier,
              )
            }
          }
        }
        IconButton(
          onClick = {
            if (trayMode == InputTrayMode.EMOJI) {
              onTrayModeChange(InputTrayMode.KEYBOARD, true)
              runCatching { composerFocusRequester.requestFocus() }
              keyboardController?.show()
            } else {
              onTrayModeChange(InputTrayMode.EMOJI, false)
              keyboardController?.hide()
            }
          },
          modifier = Modifier.size(44.dp).minimumInteractiveComponentSize().testTag("chat_emoji_toggle"),
        ) {
          when {
            trayMode == InputTrayMode.EMOJI -> {
              Icon(
                imageVector = Icons.Outlined.Keyboard,
                contentDescription = "کیبورد",
                tint = extColors.accentText,
                modifier = Modifier.size(22.dp),
              )
            }
            preferredPanelMode == EmojiPanelMode.GIF -> {
              Surface(
                shape = RoundedCornerShape(7.dp),
                color = extColors.accentSoft,
                border = BorderStroke(1.3.dp, extColors.accentText.copy(alpha = 0.85f)),
              ) {
                Text(
                  text = "GIF",
                  color = extColors.accentText,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.4.sp,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                )
              }
            }
            else -> {
              Icon(
                imageVector = Icons.Outlined.SentimentSatisfiedAlt,
                contentDescription = "ایموجی",
                tint = extColors.textSecondary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }
      }
    }
  }
  }

  UnifiedInputTray(
    trayMode = trayMode,
    preferredPanelMode = preferredPanelMode,
    onPanelModeChange = onPanelModeChange,
    holdingHeightForImeOpen = holdingHeightForImeOpen,
    savedImeHeightPx = savedImeHeightPx,
    imeOnlyState = imeOnlyState,
    recentEmojis = recentEmojis,
    onEmojiSelected = { emoji ->
      insertEmojiIntoState(textFieldState, emoji)?.let(onDraftSnapshot)
      onRecordRecentEmoji(emoji)
    },
    onBackspace = {
      val updated = deleteGraphemeFromState(textFieldState)
      onDraftSnapshot(updated)
    },
    onGifSelected = onGifSelected,
    onPickLocalGif = onPickLocalGif,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForwardMessagesBottomSheet(
  messageCount: Int,
  chats: List<ChatDto>,
  onSelectChat: (ChatDto) -> Unit,
  onDismiss: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  var query by remember { mutableStateOf("") }

  val filteredChats =
    remember(chats, query) {
      val eligible =
        chats.filter { c ->
          when {
            c.isSupportBotChat() -> false
            c.isBanned -> false
            c.type == "channel" && !c.canPost -> false
            c.type == "private" && (c.isBlockedByMe || c.hasBlockedMe) -> false
            c.type == "group" &&
              c.myRole != "owner" &&
              c.myRole != "admin" &&
              c.memberPermissions?.canSendMessages == false -> false
            else -> true
          }
        }
      val sorted =
        eligible.sortedWith(
          compareByDescending<ChatDto> { it.isSavedChat() }
            .thenByDescending { it.isPinned }
        )
      val q = query.trim().lowercase()
      if (q.isEmpty()) sorted
      else {
        sorted.filter { c ->
          val title = Formatters.chatDisplayTitle(c).lowercase()
          val uname = (c.channelUsername ?: c.peer?.username).orEmpty().lowercase()
          title.contains(q) || uname.contains(q)
        }
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = extColors.topBarBackground,
    dragHandle = { BottomSheetDefaults.DragHandle() },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            if (messageCount == 1) "بازارسال پیام به..."
            else "بازارسال ${Formatters.formatInt(messageCount)} پیام به...",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
        )
        TextButton(onClick = onDismiss) { Text("بستن") }
      }

      CardinalSoftTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = "جست‌وجوی مخاطب، گروه یا کانال...",
        leadingIcon = Icons.Default.Search,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("forward_search_input"),
      )

      if (filteredChats.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "گفت‌وگویی برای بازارسال یافت نشد.",
            style = MaterialTheme.typography.bodyMedium,
            color = extColors.textSecondary,
          )
        }
      } else {
        val uniqueFiltered = remember(filteredChats) { filteredChats.distinctBy { it.id } }
        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 420.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
        ) {
          items(uniqueFiltered, key = { it.id }, contentType = { "forward_target" }) { targetChat ->
            val isSavedChat = targetChat.isSavedChat()
            val subtitle =
              when {
                isSavedChat -> "فضای ذخیره شخصی شما"
                targetChat.type == "channel" -> "کانال • ${Formatters.formatInt(targetChat.memberCount)} مشترک"
                targetChat.type == "group" -> "گروه • ${Formatters.formatInt(targetChat.memberCount)} عضو"
                else -> "گفت‌وگوی خصوصی"
              }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { onSelectChat(targetChat) }
                  .padding(horizontal = 16.dp, vertical = 9.dp)
                  .testTag("forward_target_${targetChat.id}"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CardinalAvatar(
                title = Formatters.chatDisplayTitle(targetChat),
                avatarUrl = if (isSavedChat) null else targetChat.avatarUrl ?: targetChat.peer?.avatarUrl,
                avatarColor = targetChat.avatarColor ?: targetChat.peer?.avatarColor,
                avatarIsHeavy = targetChat.avatarIsHeavy || (targetChat.peer?.avatarIsHeavy == true),
                isSavedMessages = isSavedChat,
                ringStyle =
                  resolveAvatarRingStyle(
                    isVerifiedBlue = targetChat.effectiveIsVerifiedBlue(),
                    isPremiumYellow = targetChat.isPremiumYellow || (targetChat.peer?.isPremiumYellow == true),
                  ),
                size = 44.dp,
              )
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = Formatters.chatDisplayTitle(targetChat),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = extColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  VerifiedBadgesRow(
                    isVerifiedBlue = targetChat.effectiveIsVerifiedBlue(),
                    isPremiumYellow = targetChat.isPremiumYellow || (targetChat.peer?.isPremiumYellow == true),
                    badgeSize = 15.dp,
                    isPremiumRed =
                      targetChat.type == "private" &&
                        !targetChat.isSavedChat() &&
                        !targetChat.isSupportBotChat() &&
                        Formatters.isRedBadgeActive(
                          targetChat.isPremiumRed || (targetChat.peer?.isPremiumRed == true) || (targetChat.peer?.canAccessAnimeHome == true),
                          targetChat.peer?.redBadgeExpiresAt ?: targetChat.redBadgeExpiresAt,
                        ),
                  )
                }
                Text(
                  text = subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = extColors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Icon(
                imageVector = Icons.Default.Forward,
                contentDescription = null,
                tint = extColors.textDim,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}
