# Cardinal Messenger Android — Final Master Prompt v3.5.5 (Baseline Commit: `c2c75f2`)

> **READ EVERY WORD CAREFULLY BEFORE EDITING.**
> Base repository commit: `c2c75f2` (`https://github.com/mhmdrdapaydar324-bit/apk`).
> **STRICT ANTI-REGRESSION & COMPLETENESS MANDATE:**
> In the previous pass (`c2c75f2`), several critical performance and layout fixes were skipped or left incomplete (nested `BoxWithConstraints`, root-level `mainState` collection in `ChatDetailScreen`, per-bubble `Animatable` + `rememberCoroutineScope`, `AnimatedContent` inside `ChatListRow`, outer `.clip(CircleShape)` in `HomeScreen.kt:2250`).
> **Do NOT skip ANY task below.** Every single file, line reference, and code block in this prompt has been verified directly against commit `c2c75f2` and directly solves 3 critical user-reported production failures:
> 1. **Endless "App keeps stopping" ("برنامه متوقف شده") crash loop on Samsung Galaxy F23 5G (Android 14 / One UI 6.1) and Android 14–16 devices (`targetSdk = 37`).**
> 2. **Chat open scroll-position & sticky unread badge bug (verified by user screen recording):** opening a chat with `unreadCount > 40` (e.g., `77`) enters a detached history window; scrolling all the way down to read every message NEVER calls `markRead` and NEVER clears Room `ChatCacheDao` or `syncEngine.unreadOverrides`, so leaving and re-entering the chat jumps right back to the old middle position with badge `77` still stuck forever! Also, chats with `0` unread sometimes fail to lock onto the newest message (`index 0`) when fresh server messages arrive after initial cached frame 0.
> 3. **Noticeable scroll & UI stuttering/lag inside `ChatDetailScreen`, `HomeScreen`, and screen transitions** on mid-range Snapdragon 750G / Adreno 619 devices (Galaxy F23 5G) and general Android phones.
>
> **CRITICAL BUILD RULES:**
> - Preserve ALL existing features (v3.5.4 unread reactions heart badge & jump FAB, poll `total_votes`, voice messages, scheduled messages, themes/wallpapers, RTL Persian UI, signingConfigs, `applicationId`, Gradle plugins).
> - Never alter `signingConfigs` or `applicationId` in `app/build.gradle.kts`.
> - After all edits, run `./gradlew assembleDebug` (or verify zero Kotlin compiler errors / unresolved references across all edited files).

---

## PART 1 — ELIMINATE THE ENDLESS "APP KEEPS STOPPING" CRASH LOOP ON SAMSUNG GALAXY F23 5G (Android 14 / One UI 6.1, `targetSdk = 37`)

### Root Cause Analysis (Verified in `c2c75f2`)
1. **`MainActivity.kt:150-161`** calls `ContextCompat.startForegroundService(context, Intent(context, CardinalSyncService::class.java))` on **BOTH `Lifecycle.Event.ON_PAUSE` AND `Lifecycle.Event.ON_STOP`** (duplicate calls, and in `ON_STOP` the app is already backgrounded on Android 14 / One UI 6.1).
2. **`CardinalSyncService.kt:31, 38, 53-62`**:
   - Calls `promoteToForeground()` -> `startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)` **WITHOUT ANY `try/catch`** in BOTH `onCreate()` and `onStartCommand()`.
   - Returns **`START_STICKY`** (`line 38`).
   - On Samsung Galaxy F23 5G (Android 14 / One UI 6.1) with `targetSdk = 37`: when One UI kills/restarts the background process (Deep Sleep / Battery Optimization) or when the Android 14/15/16 `dataSync` 6-hour FGS quota expires, the OS restarts `CardinalSyncService` in the background (`intent == null`) -> `onCreate()` calls unguarded `startForeground(..., DATA_SYNC)` -> throws `ForegroundServiceStartNotAllowedException` / `SecurityException` -> **crash** -> because it returned `START_STICKY`, the OS restarts it 1 second later -> **INFINITE "App keeps stopping" dialog loop!**
3. **Secondary Samsung One UI crash vectors:**
   - `CardinalSelectionMenu.kt` calls `view.startActionMode(..., ActionMode.TYPE_FLOATING)` without `runCatching` (One UI can throw `WindowManager.BadTokenException` / `NullPointerException` during layout detach).
   - `CardinalNotificationHelper.kt` only catches `SecurityException` (One UI can throw `IllegalArgumentException` / `RuntimeException` on restricted notification channels).
   - `CardinalSyncEngine.kt` (`engineScope`) and `CardinalSyncService.kt` (`serviceScope`) have NO `CoroutineExceptionHandler`.

### Task 1.1 — Rewrite `app/src/main/java/com/example/sync/CardinalSyncService.kt` (Bulletproof Android 14–16 / Samsung One UI)
Replace `CardinalSyncService` implementation so that:
1. `serviceScope` has a `CoroutineExceptionHandler` so background sync errors NEVER kill the process.
2. Track `private var promotedToForeground = false`.
3. **NEVER call `startForeground` inside `onCreate()` blindly**, and **wrap `promoteToForeground()` in `try { ... } catch (t: Throwable)`** returning `Boolean`:
   - Before calling `startForeground`, verify `CardinalNotificationHelper.hasNotificationPermission(this)` (on Android 13+, do not crash if notification permission was denied/revoked).
   - If `startForeground(...)` throws `ForegroundServiceStartNotAllowedException`, `SecurityException`, or ANY `Throwable`, log it, call `runCatching { stopSelf() }`, and return `false`.
4. In `onStartCommand(intent: Intent?, flags: Int, startId: Int): Int`:
   - **If `intent == null`** (OS background restart after process kill): immediately `runCatching { stopSelf(startId) }` and **`return START_NOT_STICKY`**!
   - If `intent.action == ACTION_STOP`: `stopSyncAndSelf(startId)` and `return START_NOT_STICKY`.
   - Call `if (!promoteToForeground()) { runCatching { stopSelf(startId) }; return START_NOT_STICKY }`.
   - Check auth & `backgroundSyncEnabled` (inside `try/catch`); if not authenticated or disabled, call `stopSyncAndSelf(startId)` and `return START_NOT_STICKY`.
   - **ALWAYS return `START_NOT_STICKY`** (NEVER `START_STICKY`!).
5. Override `onTimeout(startId: Int, fgsType: Int)` (Android 14/15/16 `dataSync` FGS timeout callback):
   ```kotlin
   override fun onTimeout(startId: Int, fgsType: Int) {
     Log.w("CardinalSyncService", "FGS timeout reached (fgsType=$fgsType); stopping cleanly.")
     stopSyncAndSelf(startId)
   }
   ```
6. Helper `stopSyncAndSelf(startId: Int? = null)`:
   ```kotlin
   private fun stopSyncAndSelf(startId: Int? = null) {
     syncJob?.cancel()
     syncJob = null
     if (promotedToForeground) {
       promotedToForeground = false
       runCatching {
         if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
           stopForeground(STOP_FOREGROUND_REMOVE)
         } else {
           @Suppress("DEPRECATION")
           stopForeground(true)
         }
       }
     }
     runCatching {
       if (startId != null) stopSelf(startId) else stopSelf()
     }
   }
   ```
7. Wrap the background sync polling loop in `runCatching` and catch `CancellationException` cleanly (`if (e is CancellationException) throw e`), so transient IO/JSON/SQLite errors never crash the service.

### Task 1.2 — Fix `app/src/main/java/com/example/MainActivity.kt` (Lines `140-170`)
Fix the `LifecycleEventObserver` so `CardinalSyncService` is NEVER started on `ON_STOP` and NEVER started twice or without notification permission:
```kotlin
val observer = LifecycleEventObserver { _, event ->
  when (event) {
    Lifecycle.Event.ON_RESUME -> {
      mainViewModel.setForeground(true)
      runCatching {
        context.stopService(Intent(context, CardinalSyncService::class.java))
      }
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
      // already in background state and starting a dataSync FGS here triggers crash loops.
      mainViewModel.setForeground(false)
    }
    else -> Unit
  }
}
```

### Task 1.3 — Harden Secondary Samsung One UI Crash Vectors
1. **`app/src/main/java/com/example/util/CardinalSelectionMenu.kt`**:
   - Wrap `view.startActionMode(...)` inside `showMenu(...)` and `actionMode?.finish()` inside `hide()` with `runCatching { ... }`. If `startActionMode` fails on One UI detached window, fall back safely without throwing.
2. **`app/src/main/java/com/example/util/CardinalNotificationHelper.kt`**:
   - In `ensureChannels()`, `notifyNewMessage()`, and `buildSyncNotification()`: broaden `catch (_: SecurityException)` to `catch (t: Throwable)` with `Log.w(...)` so One UI notification restrictions never crash the app.
3. **`app/src/main/java/com/example/sync/CardinalSyncEngine.kt`** (line `59`):
   - Add a `CoroutineExceptionHandler` to `engineScope`:
     ```kotlin
     private val engineErrorHandler = CoroutineExceptionHandler { _, throwable ->
       Log.w("CardinalSyncEngine", "Recovered coroutine exception: ${throwable.message}", throwable)
     }
     private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + engineErrorHandler)
     ```
4. **`app/src/main/java/com/example/CardinalApplication.kt`**:
   - Wrap `CardinalNotificationHelper.ensureChannels(this)` in `runCatching`.
   - In `CardinalComponents.kt` (`decodeDataUriImageBitmap` or any `BitmapFactory.decodeByteArray`): wrap decoding in `try { ... } catch (_: Throwable) { null }` (including `OutOfMemoryError`) and downsample oversized Base64 bitmaps (`inJustDecodeBounds` + `inSampleSize` capped to max 1024px) so large data-URI images never OOM on Samsung F23 5G.

---

## PART 2 — FIX STICKY UNREAD COUNT (`77`) & CHAT OPEN SCROLL POSITION (VERIFIED BY USER VIDEO)

### Root Cause Analysis (Verified in `c2c75f2` + User's XRecorder Video)
- **Bug A (Why badge `77` NEVER cleared after reading all messages):**
  When opening a chat with `unreadCount > 40`, `ChatViewModel.observeCacheAndSync()` enters `needsLargeJump` (`ChatViewModel.kt:398`) -> calls `jumpToMessage(lastReadMessageId + 1)` -> sets `isDetachedWindow = true` -> returns early.
  When the user scrolls down through all 77 messages, `loadNewerMessages()` (`ChatViewModel.kt:600-632`) clears `isDetachedWindow = false` upon reaching the bottom, and `snapBackToLatest()` (`:634-662`) snaps to the bottom — **NEITHER ONE EVER CALLS `repo.markRead(currentChatId, latestId)`!** And there is NO scroll-based read cursor observer in `ChatDetailScreen.kt`!
- **Bug B (Why closing & reopening immediately jumped back to `77`):**
  `CardinalRepository.markRead()` (`CardinalRepository.kt:697-700`) ONLY calls `api.markRead(...)` — it **NEVER updates Room (`chatDao` via `patchCachedChat`)** and **NEVER updates `syncEngine.unreadOverrides`**. So when the user leaves and re-enters the chat, `initialChat` from Room STILL has `unreadCount = 77` and the old `lastReadMessageId`, triggering `captureUnreadSnapshotOnce` and jumping right back to the old middle spot!
- **Bug C (Why opening a fully-read chat sometimes lands in old messages instead of newest):**
  In `ChatDetailScreen.kt:509-559`, `hasDoneInitialScroll` flips to `true` on frame 0 using stale cached messages. When fresh server messages arrive 200ms later and prepend at `index 0` (`reverseLayout = true`), `LazyListState` stays anchored to the old message key, pushing `firstVisibleItemIndex > 2`, which flips `isNearBottom = false` and skips auto-scrolling to the newest messages!

### Task 2.1 — Update `CardinalRepository.markRead` (`app/src/main/java/com/example/data/repository/CardinalRepository.kt:697`)
Update `markRead` so every successful server `markRead` immediately patches the local Room chat cache (`patchCachedChat` already exists at line `243`!):
```kotlin
suspend fun markRead(id: Long, lastReadMessageId: Long? = null): ApiResult<ReadResponseDto> {
  val uid = prefs.getUserId()
  val res = safeCall { api.markRead(id, MarkReadRequest(lastReadMessageId)) }
  if (res is ApiResult.Success && uid != null) {
    val serverReadId = res.data.lastReadMessageId ?: lastReadMessageId
    val serverUnread = res.data.unreadCount.coerceAtLeast(0)
    patchCachedChat(uid, id) { chat ->
      val mergedReadId =
        maxOf(chat.lastReadMessageId ?: 0L, serverReadId ?: 0L).takeIf { it > 0L }
      chat.copy(
        unreadCount = serverUnread,
        isMarkedUnread = false,
        lastReadMessageId = mergedReadId,
      )
    }
  }
  return res
}
```

### Task 2.2 — Add Immediate Local Read Cursor Update to `CardinalSyncEngine.kt`
In `app/src/main/java/com/example/sync/CardinalSyncEngine.kt`, add a public method:
```kotlin
fun applyLocalReadCursor(chatId: Long, unreadCount: Int) {
  val safeUnread = unreadCount.coerceAtLeast(0)
  _liveState.update { state ->
    val nextOverrides = state.unreadOverrides.toMutableMap().apply {
      put(chatId, safeUnread)
    }
    val nextManual = state.manualUnreadChats - chatId
    if (nextOverrides == state.unreadOverrides && nextManual == state.manualUnreadChats) {
      state
    } else {
      state.copy(
        unreadOverrides = nextOverrides,
        manualUnreadChats = nextManual,
      )
    }
  }
}
```
Also verify that in `CardinalSyncEngine` when `sync.unreadCounts` arrives from the server poll (`:402-403`), if a chat has `0` unread on the server and is omitted from `sync.unreadCounts`, its old non-zero entry in `unreadOverrides` is cleared (it already replaces `unreadOverrides` with `nextUnreadOverrides`, which is good — just make sure `applyLocalReadCursor(chatId, 0)` immediately reflects `0` on `HomeScreen` the instant the user reads messages!).

### Task 2.3 — Complete Progressive Read Cursor & Detached-Window Read Sync in `ChatViewModel.kt`
In `app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt`:
1. Add a helper `private fun applyReadResultLocally(readId: Long, unreadCount: Int)`:
   ```kotlin
   private fun applyReadResultLocally(readId: Long, unreadCount: Int) {
     val safeUnread = unreadCount.coerceAtLeast(0)
     if (readId > lastMarkedReadId) lastMarkedReadId = readId
     syncEngine?.applyLocalReadCursor(currentChatId, safeUnread)
     _uiState.update { s ->
       val updatedChat =
         s.chat?.let { c ->
           c.copy(
             unreadCount = safeUnread,
             isMarkedUnread = false,
             lastReadMessageId = maxOf(c.lastReadMessageId ?: 0L, readId).takeIf { it > 0L },
           )
         }
       s.copy(
         chat = updatedChat,
         sessionUnreadCount = if (safeUnread == 0) 0 else minOf(s.sessionUnreadCount, safeUnread),
         sessionUnreadAfterId = if (safeUnread == 0) null else s.sessionUnreadAfterId,
       )
     }
   }
   ```
2. Add a public method **`fun markVisibleUpToRead(maxVisibleMessageId: Long, reachedBottomOfChat: Boolean = false)`**:
   - Guard: `if (currentChatId <= 0L || _uiState.value.isPreview || maxVisibleMessageId <= 0L) return`.
   - Guard: if `!reachedBottomOfChat && maxVisibleMessageId <= lastMarkedReadId`, return early.
   - Even if `reachedBottomOfChat` is true and `maxVisibleMessageId == lastMarkedReadId`, STILL check if `(_uiState.value.chat?.unreadCount ?: 0) > 0 || _uiState.value.sessionUnreadCount > 0` — if so, proceed to force-clear unread on server + Room + `syncEngine`!
   - Update `lastMarkedReadId = maxOf(lastMarkedReadId, maxVisibleMessageId)`.
   - Launch on `viewModelScope`:
     ```kotlin
     val res = repo.markRead(currentChatId, maxVisibleMessageId)
     if (res is ApiResult.Success) {
       val effectiveUnread = if (reachedBottomOfChat) 0 else res.data.unreadCount
       val effectiveReadId = res.data.lastReadMessageId ?: maxVisibleMessageId
       applyReadResultLocally(effectiveReadId, effectiveUnread)
     }
     ```
   - **Notice:** This works BOTH when `isDetachedWindow == true` (progressively advancing `last_read_message_id` as the user scrolls down through the 77 unread messages!) AND when `isDetachedWindow == false`!
3. **Fix `loadNewerMessages()` (`ChatViewModel.kt:600-632`):**
   - When `!hasMoreAfter` (user scrolled all the way to the newest messages and exited detached window!), find `val newestId = merged.maxOfOrNull { it.id } ?: 0L` and immediately call `markVisibleUpToRead(newestId, reachedBottomOfChat = true)`!
   - Even when `hasMoreAfter == true`, let `ChatDetailScreen`'s scroll observer advance the read cursor smoothly as the user reads downward.
4. **Fix `snapBackToLatest()` (`ChatViewModel.kt:634-662`):**
   - After loading/snapping back to the latest messages and setting `isDetachedWindow = false`, find `val newestId = _uiState.value.messages.maxOfOrNull { it.id } ?: 0L` and immediately call `markVisibleUpToRead(newestId, reachedBottomOfChat = true)`!
5. **Fix `observeCacheAndSync()` (`ChatViewModel.kt:380-460`) initial unread & markRead behavior:**
   - Replace direct `repo.markRead(...)` calls inside `observeCacheAndSync()` so they go through `applyReadResultLocally(...)` as well!
   - When `initialJumpMessageId == null`:
     - Only jump to the unread divider if `preUnread > 0 && preLastRead > 0L` AND there actually exists a message with `id > preLastRead` (never jump to an old spot when `preUnread == 0` or `isMarkedUnread` was manual without real newer messages!).
     - If `preUnread == 0`, ensure `sessionUnreadCount = 0`, `sessionUnreadAfterId = null`, `isDetachedWindow = false`, and DO NOT set `pendingScrollToMessageId`, so the screen opens cleanly at `index 0` (the newest message).

### Task 2.4 — Fix Initial Scroll Lock & Add Progressive Read-on-Scroll Observer in `ChatDetailScreen.kt`
In `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt` (around lines `490-585`):
1. Track whether the user has manually scrolled away from the bottom:
   ```kotlin
   var userHasScrolledAway by remember(chatId) { mutableStateOf(false) }
   LaunchedEffect(listState) {
     snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
       .collect { (scrolling, firstIdx) ->
         if (scrolling && firstIdx > 1) {
           userHasScrolledAway = true
         } else if (firstIdx == 0 && !state.isDetachedWindow && !state.hasMoreNewer) {
           userHasScrolledAway = false
         }
       }
   }
   ```
2. **Fix Bug C (always start at newest message when no unread/jump target, even after fresh server messages prepend at `index 0`):**
   - If `initialJumpMessageId == null && state.sessionUnreadCount == 0 && !state.isDetachedWindow && !userHasScrolledAway`:
     Whenever `displayedMessages.firstOrNull()?.id` changes (e.g., server sync delivers newer messages right after cached frame 0), call `listState.scrollToItem(0)` so the chat stays strictly anchored to the newest message!
3. **Add Progressive Scroll-to-Read Observer (fixes video bug where scrolling down through 77 messages never cleared unread!):**
   ```kotlin
   LaunchedEffect(listState, chatId, state.isPreview) {
     if (state.isPreview || chatId <= 0L) return@LaunchedEffect
     snapshotFlow {
       val visible = listState.layoutInfo.visibleItemsInfo
       val firstIdx = listState.firstVisibleItemIndex
       val list = displayedMessages
       var maxVisibleId = 0L
       for (item in visible) {
         val msg = list.getOrNull(item.index)
         if (msg != null && msg.id > maxVisibleId) {
           maxVisibleId = msg.id
         }
       }
       Triple(maxVisibleId, firstIdx, state.isDetachedWindow || state.hasMoreNewer)
     }
       .distinctUntilChanged()
       .collectLatest { (maxVisibleId, firstIdx, hasNewerBelow) ->
         if (maxVisibleId <= 0L) return@collectLatest
         kotlinx.coroutines.delay(200L)
         val reachedBottom = !hasNewerBelow && firstIdx <= 1
         val targetReadId =
           if (reachedBottom) {
             maxOf(maxVisibleId, displayedMessages.firstOrNull { it.id > 0L }?.id ?: maxVisibleId)
           } else {
             maxVisibleId
           }
         viewModel.markVisibleUpToRead(
           maxVisibleMessageId = targetReadId,
           reachedBottomOfChat = reachedBottom,
         )
       }
   }
   ```
4. **On chat exit (`DisposableEffect(chatId)` `onDispose`):**
   If `!state.isPreview && !state.isDetachedWindow && !state.hasMoreNewer && listState.firstVisibleItemIndex <= 2`, trigger one final `viewModel.markVisibleUpToRead(newestId, reachedBottomOfChat = true)` (or via `repo`/application scope if viewModelScope is about to cancel) so fast-scroll + immediate Back press NEVER leaves stale unread counts!

---

## PART 3 — SILKY-SMOOTH 60/120fps SCROLL & TRANSITION PERFORMANCE (COMPLETE ALL SKIPPED v3.5.4 OPTIMIZATIONS + NEW HOTSPOT FIXES)

Every item below was verified as STILL PRESENT and UNFIXED in commit `c2c75f2`. **Implement ALL 8 items without skipping a single one.**

### Task 3.1 — Eliminate Both Nested `BoxWithConstraints` (`SubcomposeLayout`) in `ChatDetailScreen.kt` (`:681` and `:1666`)
1. At line `681`: Replace outer `BoxWithConstraints(modifier = Modifier.fillMaxSize())` with a regular `Box(modifier = Modifier.fillMaxSize())`.
   Compute screen width via `val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp` and `val screenWidthPx = with(density) { screenWidthDp.toPx() }`, and compute `bubbleMaxWidth = remember(screenWidthDp) { (screenWidthDp * 0.78f).coerceAtMost(340.dp) }`.
2. At line `1666`: Replace inner `BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth())` with a regular `Box(modifier = Modifier.weight(1f).fillMaxWidth())`! Reuse `bubbleMaxWidth` from above. If viewport height is needed anywhere, use `Modifier.onSizeChanged` writing to a `MutableIntState` (never `BoxWithConstraints`!).

### Task 3.2 — Isolate `effectiveSwipeBackPx` to Draw Phase in `ChatDetailScreen.kt` (`:679-685`, `:781-846`)
- Do NOT read `swipeBackOffsetPx` or `externalDragOffsetPx` during Composition of `ChatDetailScreen`.
- Pass lambdas `getSwipeBackPx: () -> Float` into `Modifier.graphicsLayer { translationX = ... }` and `drawBehind { ... }` so dragging to go back ONLY invalidates the Draw/GraphicsLayer phase — **ZERO recompositions of the 5,200-line `ChatDetailScreen` during swipe-back!**

### Task 3.3 — Stop Collecting Volatile `mainState` at `ChatDetailScreen` Root (`ChatDetailScreen.kt:160`)
- Currently `val mainState by mainViewModel.uiState.collectAsState()` causes the **entire `ChatDetailScreen` and all visible `MessageBubbleItem`s** to recompose on EVERY 2.5-second sync tick (whenever ANY chat receives a typing indicator, online status change, unread update, or view count delta!).
- **Fix:**
  1. In `MainViewModel.kt`, expose lightweight scoped `StateFlow`s with `.distinctUntilChanged()`:
     - `currentUserFlow: StateFlow<UserDto?>`
     - `fun activeChatLiveFlow(chatId: Long): Flow<ActiveChatLiveState>` where `@Immutable data class ActiveChatLiveState(...)` ONLY holds data relevant to `chatId` (typing users for `chatId`, peer online status for `chatId`, `activeChatViews`, `activeChatReactions`, `activeChatPolls`, `activeChatSenderBadges`, `peerMaxReadId`, `peerMaxDeliveredId`, `unreadMentions`, `unreadReactions`, `chatTheme`).
  2. In `ChatDetailScreen.kt`, collect `currentUser` and scoped `activeChatLive` via `collectAsState`, and collect header-only `typingUsers` / `peerOnlineStatus` inside the **TopBar composable** so typing/online ticks NEVER recompose the message `LazyColumn`!

### Task 3.4 — De-Bloat `MessageBubbleItem` (`ChatDetailScreen.kt:3450-3715`) — #1 Chat Scroll Lag Killer!
Inside `MessageBubbleItem` (called for EVERY message entering the viewport during scrolling):
1. **Remove `val bubbleScope = rememberCoroutineScope()`** from `MessageBubbleItem` (pass a single `coroutineScope: CoroutineScope` from `ChatDetailScreen`, or launch animations inside `pointerInput`'s coroutine!).
2. **Remove `val swipeAnim = remember { Animatable(0f) }` and `val showReplyBadge by remember { derivedStateOf { ... } }` from EVERY message bubble!**
   - Replace with a zero-allocation `var swipeOffsetPx by remember(message.id) { mutableFloatStateOf(0f) }`.
   - Inside `pointerInput(allowSwipeReply)` (ONLY attach the `pointerInput` modifier when `allowSwipeReply == true`, otherwise `Modifier`!): update `swipeOffsetPx` during horizontal drag, and on finger release/cancel animate smoothly back to `0f` using `kotlinx.coroutines.launch` + `androidx.compose.animation.core.animate(initialValue = start, targetValue = 0f) { v, _ -> swipeOffsetPx = v }`!
   - Apply translation via `Modifier.graphicsLayer { translationX = swipeOffsetPx }` (Draw/Layer phase only — zero layout/recomposition while swiping!).
   - Draw the reply icon badge ONLY when `swipeOffsetPx < -4f`.
3. **Remove `animateColorAsState` for `rowHighlightBg` (`:3496`)** when neither `isSelected` nor `isHighlighted` is true (or replace with direct `val rowHighlightBg = when { isSelected -> extColors.accent.copy(alpha = 0.14f); isHighlighted -> extColors.accent.copy(alpha = 0.22f); else -> Color.Transparent }` — eliminates creating a `Transition`/`Animatable` per visible message!).
4. **Hoist the 8 static `RoundedCornerShape` instances to file-level `private val` constants** (e.g., `BubbleShapeMineSingle`, `BubbleShapeMineFirst`, `BubbleShapeMineMiddle`, `BubbleShapeMineLast`, and the 4 incoming variants) instead of calling `remember(...) { RoundedCornerShape(...) }` per message!
5. **Hoist `outgoingBrush` to `ChatDetailScreen`** (`val outgoingBrush = remember(activeThemeKey, extColors.isDark) { CardinalChatThemes.outgoingBrush(activeThemeKey, extColors.isDark) }`) and pass it to `MessageBubbleItem` so it is not recomputed per bubble.
6. **Stabilize `MessageBubbleItem` callbacks using a single `@Immutable` holder `MessageBubbleCallbacks`** created ONCE with `remember` in `ChatDetailScreen` (taking `MessageDto` / `Long` as arguments instead of creating 15+ fresh capturing lambdas inside `itemsIndexed` for every message!). This unlocks Compose Strong Skipping so scrolling or receiving a reaction on message #100 **NEVER recomposes messages #95..#99**!
7. Add `contentType = { _, msg -> msg.messageType }` to `LazyColumn`'s `itemsIndexed` so Compose can recycle slot tables between text/media/poll/system items during fast flinging!

### Task 3.5 — LRU-Cache Rich Text Parsing & Time Formatting (`CardinalComponents.kt` + `Formatters.kt`)
1. **`app/src/main/java/com/example/ui/components/CardinalComponents.kt` (`RichTextParagraph` / `buildRichMessageAnnotatedString`)**:
   - Add a thread-safe `private val richTextCache = android.util.LruCache<String, AnnotatedString>(300)` keyed by `"${text.hashCode()}|${text.length}|${textColor.value}|${linkColor.value}|${highlightUsername.orEmpty()}|$text"`.
   - Look up `richTextCache.get(cacheKey)` inside `remember(cacheKey)` before running regexes (`@mention`, `#hashtag`, URL, markdown bold/italic/code/spoiler). This eliminates regex + `AnnotatedString.Builder` GC churn on the Main Thread during fast chat scrolling!
2. **`app/src/main/java/com/example/util/Formatters.kt`**:
   - Cache formatted message timestamps (`formatMessageTime`, `formatChatListTime`, `formatDayHeader`) in a small `android.util.LruCache<String, String>(512)` (cleared on locale/timezone change if needed) and avoid instantiating `SimpleDateFormat` per call — use thread-local or `java.time.format.DateTimeFormatter` constants!

### Task 3.6 — Fix `HomeScreen.kt` Scroll Lag & Complete Online Dot Fix
In `app/src/main/java/com/example/ui/screens/HomeScreen.kt`:
1. **Line `2574` (`ChatListRow`)**: **REMOVE `AnimatedContent(targetState = unreadCount to isManualUnread, ...)`!**
   Replace it with a plain conditional `if (unreadCount > 0 || isManualUnread) { Surface(...) { Text(...) } }`. Creating an `AnimatedContent` transition inside every `LazyColumn` row causes severe frame drops while scrolling the chat list!
2. **Line `2250` (`ChatListRow` avatar wrapper)**: **REMOVE the redundant outer `.clip(CircleShape)`** on the Box wrapping `CardinalAvatar`! `CardinalAvatar` already clips its own image internally to `CircleShape` and draws the green online indicator dot at `zIndex(2f)` on the outer edge — the outer `.clip(CircleShape)` in `HomeScreen.kt:2250` was STILL clipping off half of the online dot in `c2c75f2`!
3. **Line `589` & `ModalDrawerSheet`**:
   - Do not eagerly compose the entire `ModalDrawerSheet` body when the drawer is completely closed (`if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open || drawerState.isAnimationRunning) { ... }`).
   - Add `contentType = { "chat_row" }` to `HomeScreen`'s chat `LazyColumn`.

### Task 3.7 — GPU-Cache Chat Wallpapers (`ChatThemesAndWallpapers.kt`)
In `app/src/main/java/com/example/ui/theme/ChatThemesAndWallpapers.kt`:
1. For `"doodle"` wallpaper: build **ONE single `androidx.compose.ui.graphics.Path`** inside `drawWithCache` (using `path.addOval(...)`, `path.moveTo(...)`, `path.lineTo(...)`) and draw it with a **SINGLE `drawPath(path, color = tint, style = stroke2)`** instead of calling `drawCircle` / `drawLine` 300+ times per frame!
2. Add `Modifier.graphicsLayer {}` on the wallpaper `Box` so Android promotes the static wallpaper into its own GPU `RenderNode` and NEVER re-rasterizes it while `LazyColumn` scrolls on top!

### Task 3.8 — Crisp 180ms Screen Transitions & Zero Main-Thread Blocking
- Check `MainActivity.kt` screen transition animations (`AnimatedContent` / `NavHost`): ensure enter/exit transitions use crisp `tween(180, easing = FastOutSlowInEasing)` (no heavy blur, scale, or multi-stage animations) and never block the Main Thread with synchronous SharedPreferences/Room/JSON calls during screen navigation.

---

## FINAL VERIFICATION CHECKLIST (CONFIRM EVERY ITEM BEFORE FINISHING)
1. **Samsung Galaxy F23 5G / Android 14–16 Crash Loop Eliminated:**
   - [ ] `CardinalSyncService.kt` returns `START_NOT_STICKY` everywhere, stops immediately when `intent == null`, wraps `startForeground(..., DATA_SYNC)` in `try/catch`, checks notification permission, overrides `onTimeout`, and has a `CoroutineExceptionHandler`.
   - [ ] `MainActivity.kt` NEVER calls `startForegroundService` in `ON_STOP` (only in `ON_PAUSE` when real background transition + authenticated + permission granted + wrapped in `runCatching`).
   - [ ] `CardinalSelectionMenu.kt`, `CardinalNotificationHelper.kt`, `CardinalSyncEngine.kt`, `CardinalApplication.kt` all hardened with `runCatching` / `CoroutineExceptionHandler`.
2. **Unread `77` Sticky Badge & Chat Scroll Position Fixed:**
   - [ ] `CardinalRepository.markRead()` patches Room `chatDao` (`unreadCount`, `isMarkedUnread = false`, `lastReadMessageId`).
   - [ ] `CardinalSyncEngine.applyLocalReadCursor()` immediately updates `unreadOverrides` & `manualUnreadChats`.
   - [ ] `ChatViewModel.markVisibleUpToRead()` works in BOTH normal & `isDetachedWindow` modes, and is also called when `loadNewerMessages()` reaches bottom and inside `snapBackToLatest()`.
   - [ ] `ChatDetailScreen.kt` has the progressive `snapshotFlow` read-on-scroll observer, final read sync on exit, and keeps fully-read chats locked to `index 0` (newest message) even when server messages arrive after cached frame 0.
3. **Scroll & UI Smoothness Fixed (Zero Skipped Items):**
   - [ ] ZERO `BoxWithConstraints` left in `ChatDetailScreen.kt`.
   - [ ] `effectiveSwipeBackPx` read ONLY inside `graphicsLayer` / `drawBehind`.
   - [ ] Root-level `mainViewModel.uiState.collectAsState()` replaced by scoped `StateFlow`s in `ChatDetailScreen.kt`.
   - [ ] ZERO `Animatable`, `animateColorAsState`, or `rememberCoroutineScope` per `MessageBubbleItem`; static `BubbleShape` constants; hoisted `outgoingBrush`; stable `MessageBubbleCallbacks`; `contentType` on `LazyColumn`.
   - [ ] `LruCache` added for `RichTextParagraph` and `Formatters` timestamps.
   - [ ] `AnimatedContent` removed from `HomeScreen.kt` `ChatListRow`, outer `.clip(CircleShape)` removed at `HomeScreen.kt:2250`, drawer lazily composed.
   - [ ] `"doodle"` wallpaper uses a single `Path` + GPU `graphicsLayer {}` in `ChatThemesAndWallpapers.kt`.
4. **Clean Build:**
   - [ ] Project compiles cleanly with zero errors.
