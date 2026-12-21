# Cardinal Messenger — Android Final Master Prompt (v3.5.4)
> **Target Repository Baseline**: `https://github.com/mhmdrdapaydar324-bit/apk` (commit `6b7260b` — post-v3.5.3 build)  
> **Matching Backend + Web Version**: `v3.5.4` (`best-zone-messenger.zip` — already upgraded with `total_votes` + `total_voters` in polls and full Unread Reactions API `unread_reactions_by_chat` + `POST /chats/{id}/reactions/read`)  
> **Build Stack (DO NOT downgrade or alter signingConfigs)**: `compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`, `AGP = 9.1.1`, `Kotlin = 2.4.21`, `Compose BOM = 2026.06.01`.

---

## CRITICAL STANDING RULES (DO NOT REGRESS)
1. **Do NOT re-add pull-up-at-bottom-to-open-keyboard.** The user explicitly removed this feature.
2. **Keep text formatting inside Android's native 3-dot (`⋮`) selection menu (`CardinalAndroidTextToolbar`).** Do NOT add a separate custom formatting bar above the keyboard.
3. **Keep the "All" (`همه`) tab undeletable**, keep hiding the top tab bar when only `"همه"` is active, and keep drag/button tab reordering working.
4. **Keep avatar long-press `ChatPeekPreviewDialog` 100% silent (`?peek=1`)** — it MUST NEVER mark unread messages as read.
5. **Do NOT modify `signingConfigs` or remove AI Studio build comments in `app/build.gradle.kts`.**
6. **All user-facing strings, toasts, labels, and badges MUST be in natural Persian (RTL).**

---

## OVERVIEW OF ALL 7 MANDATORY FIXES & FEATURES IN v3.5.4

Implement ALL 7 items below in a single, clean, compiling pass:
1. **Eliminate Enter-Chat & Exit-Chat Lag (`ورود و خروج از چت`)** — fix all 7 verified bottlenecks in `ChatDetailScreen.kt`, `HomeScreen.kt`, `MainActivity.kt`, `MainViewModel.kt`, `ChatViewModel.kt`, and `CardinalSyncEngine.kt`.
2. **Fix Broken Code Block Rendering (`بلوک کد`)** — replace line-first splitting in `CardinalComponents.kt` with a 2-phase segmented parser rendering fenced ```` ```...``` ```` blocks as proper LTR monospace cards with language header, horizontal scroll, and 1-tap Copy button.
3. **Fix Online Indicator Dot Clipped/Hidden Under Avatar Circle (`نقطه آنلاین زیر دایره`)** — remove outer `.clip(CircleShape)` in `HomeScreen.kt` (`ChatListRow`) and `CardinalComponents.kt` (`CardinalAvatar`) and elevate the dot with `zIndex(2f)` and clean edge positioning.
4. **Tap `@username` in Group Profile Preview Popup (`UserProfilePreviewDialog`) to Copy ID** — make the `@username` pill in `MainActivity.kt` clickable with copy icon, checkmark feedback, haptic feedback, and Persian Toast.
5. **App-Wide Smoothness & Lag Audit (`بهینه‌سازی سرعت کل برنامه`)** — eliminate unnecessary recompositions, Main-Thread regex/Base64/draw overhead, `SubcomposeLayout` double-passes, and sync churn across every screen.
6. **Unread Reaction Notifications Like `@` Mentions — BOTH Groups AND Private Chats (`اعلان ری‌اکشن جدید مثل @`)** — full integration with Backend v3.5.4 (`unread_reactions_count`, `unread_reaction_message_ids`, `unread_reactions_by_chat`, `POST /chats/{id}/reactions/read`): red heart badge on `ChatListRow`, floating heart jump button inside `ChatDetailScreen`, auto-read on viewport visibility, and Android system notifications.
7. **Fix Poll Vote Count Permanently Stuck at `0` (`تعداد رأی نظرسنجی روی 0`)** — fix the `total_voters` vs `total_votes` mismatch in `PollDto`, use `effectiveTotalVoters` in `PollMessageCard`, and sync poll votes across `ChatViewModel`, `CardinalSyncEngine` (`activeChatPolls` + local lock), and Room cache.

---

## TASK 1 — ELIMINATE ENTER-CHAT & EXIT-CHAT LAG (7 ROOT CAUSES)

Every single cause below was verified directly in commit `6b7260b`. Fix ALL of them:

### 1.1 Fix Frame-0 Empty State Flash in `ChatDetailScreen.kt` (`:159-161`)
- **Problem**: `mainViewModel.observeChatLiveSlice(effectiveChatId).collectAsStateWithLifecycle(initialValue = ActiveChatLiveSlice())` starts with an empty `ActiveChatLiveSlice()` on frame 0, then emits the real slice on frame 1 right in the middle of the 200ms slide-in animation — forcing the entire 5,100-line `ChatDetailScreen` to recompose twice during navigation entry.
- **Fix**:
  - In `MainViewModel.kt`, extract a helper `private fun buildChatLiveSlice(st: MainUiState, chatId: Long): ActiveChatLiveSlice` and expose a synchronous snapshot method:
    ```kotlin
    fun currentChatLiveSlice(chatId: Long): ActiveChatLiveSlice =
      buildChatLiveSlice(_uiState.value, chatId)
    ```
  - In `MainViewModel.observeChatLiveSlice(chatId)`, reuse `buildChatLiveSlice(st, chatId)`.
  - In `ChatDetailScreen.kt`, pass the synchronous snapshot as `initialValue`:
    ```kotlin
    val initialSlice = remember(mainViewModel, effectiveChatId) {
      mainViewModel.currentChatLiveSlice(effectiveChatId)
    }
    val mainState by remember(mainViewModel, effectiveChatId) {
      mainViewModel.observeChatLiveSlice(effectiveChatId)
    }.collectAsStateWithLifecycle(initialValue = initialSlice)
    ```

### 1.2 Remove BOTH Nested `BoxWithConstraints` (`SubcomposeLayout`) in `ChatDetailScreen.kt` (`:667` & `:1652`)
- **Problem**: `BoxWithConstraints` uses `SubcomposeLayout`, which defers composition into the layout phase and triggers expensive double-pass measurement during `NavHost` enter/exit animations and IME open/close. `ChatDetailScreen` currently wraps the entire screen (`:667`) AND the entire message list container (`:1652`) in `BoxWithConstraints` just to read `maxWidth`!
- **Fix**:
  - Replace BOTH `BoxWithConstraints` with plain `Box`.
  - Compute `screenWidthDp = LocalConfiguration.current.screenWidthDp.dp` and `maxWidthPx = with(density) { screenWidthDp.toPx() }.coerceAtLeast(1f)`.
  - Compute `bubbleMaxWidth = if (chat?.type == "channel") screenWidthDp * 0.88f else screenWidthDp * 0.78f`.

### 1.3 Defer Swipe-Back Offset Reads to Draw/GraphicsLayer Phase (`ChatDetailScreen.kt:665-835`)
- **Problem**: `effectiveSwipeBackPx`, `swipeProgress`, and `swipeScreenFraction` are read directly in the composition body of `ChatDetailScreen`, causing the ENTIRE 5,100-line screen and every visible `MessageBubbleItem` to recompose on every single frame (60–120fps) during swipe-back exit!
- **Fix**:
  - Keep `swipeBackDragPx` and `swipeBackSettleAnim` inside a small state holder or read them ONLY inside:
    1. `Modifier.graphicsLayer { translationX = if (isSwipingBack) swipeBackDragPx else swipeBackSettleAnim.value }` on the main `Scaffold` container, and
    2. A tiny isolated `@Composable private fun SwipeBackEdgeIndicator(...)` overlay that is only composed when `isSwipingBack || swipeBackSettleAnim.isRunning` (using `derivedStateOf`), so `ChatDetailScreen` itself NEVER recomposes during drag or settle!

### 1.4 Stop `HomeScreen` `ON_RESUME` Catch-Up Burst When Exiting a Chat (`HomeScreen.kt:224-232`)
- **Problem**: In `HomeScreen.kt:224`, `DisposableEffect(lifecycleOwner)` registers a `LifecycleEventObserver` that calls `viewModel.refreshActiveAdsAndSync()` on `ON_RESUME`. When the user pops back from `ChatDetailScreen` to `HomeScreen`, the `Activity` is already `RESUMED`, so `addObserver` IMMEDIATELY dispatches `ON_RESUME` synchronously on the Main Thread during frame 0 of the exit animation — firing network refreshes + Room writes + full chat list recomposition right in the middle of the exit transition!
- **Fix**:
  - Remove the `DisposableEffect(lifecycleOwner)` from `HomeScreen.kt`.
  - Instead, trigger `mainViewModel.refreshActiveAdsAndSync()` ONLY on real app foreground resume in `MainActivity.kt` (via `ProcessLifecycleOwner` / `Activity.onResume` with a minimum 30-second throttle timestamp in `MainViewModel`), NEVER on NavHost back-navigation from a chat!

### 1.5 Eliminate Unnecessary `SyncLiveSnapshot` Ripples on Enter/Exit (`CardinalSyncEngine.kt:88-106`)
- **Problem**: `setActiveChatId(chatId)` and `setActiveChatId(null)` unconditionally run `_liveState.update { it.copy(activeChatReactions = emptyMap(), ...) }` on both entry and exit, causing `MainViewModel` to churn `_uiState` and trigger recompositions on BOTH `HomeScreen` and `ChatDetailScreen` while the slide transition is animating.
- **Fix**:
  - In `CardinalSyncEngine.setActiveChatId(chatId: Long?)`:
    - Only call `_liveState.update` if at least one of the `activeChat*` fields is actually non-empty/non-null:
      ```kotlin
      _liveState.update { st ->
        if (
          st.activeChatReactions.isEmpty() &&
            st.activeChatViews.isEmpty() &&
            st.activeChatPolls.isEmpty() &&
            st.activeChatPinnedMessage == null &&
            !st.activeChatHasPinnedSnapshot &&
            st.activeChatSenderBadges.isEmpty()
        ) {
          st
        } else {
          st.copy(
            activeChatReactions = emptyMap(),
            activeChatViews = emptyMap(),
            activeChatPolls = emptyMap(),
            activeChatPinnedMessage = null,
            activeChatHasPinnedSnapshot = false,
            activeChatSenderBadges = emptyMap(),
          )
        }
      }
      ```
  - Also, when exiting a chat (`setActiveChatId(null)`), do NOT force an immediate `refreshChats()` call — `CardinalSyncEngine` already keeps unread counts and last messages up to date via delta sync.

### 1.6 Optimize `NavHost` Transitions & Keep `HomeScreen` Light on Pop-Back (`MainActivity.kt:503-536` & `HomeScreen.kt`)
- **Problem**: On enter/exit, `NavHost` slides the entire `HomeScreen` (`-100%`) AND fades it out while simultaneously inflating/sliding `ChatDetailScreen` (`+100%`). On pop-back, `HomeScreen` has to inflate its entire `ModalNavigationDrawer` + `ModalDrawerSheet` + `HorizontalPager` + `LazyColumn` in a single 16ms frame.
- **Fix**:
  - In `MainActivity.kt` `NavHost`, switch to crisp Telegram-style parallax transitions (no full-screen alpha fade blending two massive trees, faster 165–180ms tween):
    ```kotlin
    enterTransition = {
      slideIntoContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.Start,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
      )
    },
    exitTransition = {
      slideOutOfContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.Start,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        targetOffset = { it / 4 },
      )
    },
    popEnterTransition = {
      if (skipNextPopTransition) EnterTransition.None
      else slideIntoContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.End,
        animationSpec = tween(165, easing = FastOutSlowInEasing),
        initialOffset = { it / 4 },
      )
    },
    popExitTransition = {
      if (skipNextPopTransition) ExitTransition.None
      else slideOutOfContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.End,
        animationSpec = tween(165, easing = FastOutSlowInEasing),
      )
    },
    ```
  - In `HomeScreen.kt`, **defer composing the heavy inner content of `ModalDrawerSheet`** when the drawer is fully closed (`if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open || drawerState.currentValue == DrawerValue.Open)` — otherwise render a lightweight empty `ModalDrawerSheet {}` placeholder). This dramatically cuts `HomeScreen` re-inflation cost when exiting a chat!
  - Also, keep `HomeScreen`'s `LazyListState` per tab remembered or hoisted lightly so returning to `HomeScreen` doesn't jerk.

### 1.7 Batch Initial Hydration & Pre-warm Message Memory Cache (`ChatViewModel.kt` & `CardinalRepository.kt`)
- **Problem**: In `ChatViewModel.observeCacheAndSync()` (`:325-345`), entering a chat sequentially executes 3 separate `withContext(Dispatchers.IO)` calls (`getCachedChat`, `getCachedMessageCount`, `getDraftText`) and multiple `_uiState.update` emissions before starting message observation.
- **Fix**:
  - Combine all 3 Room reads into ONE `withContext(Dispatchers.IO)` call and emit ONE atomic `_uiState.update`.
  - In `CardinalRepository.kt`, expand `memoryMessagesCache` capacity from `16` to `32` chats, AND add a lightweight background pre-warmer `prewarmTopChats(ownerUserId: Long, chatIds: List<Long>)` called once after initial chat list load (for the top 8 chats, reading only latest 30 messages on `Dispatchers.IO` into `memoryMessagesCache` if not already cached). That way, tapping ANY recent chat renders messages on **frame 0** with zero Room latency!
  - In `ChatViewModel.observeCacheAndSync()`, increase the post-transition delay from `230L` to `260L` when messages are already visible from cache so the network delta sync and badge updates never contend with the final frames of the enter animation.

---

## TASK 2 — FIX BROKEN CODE BLOCK RENDERING (`CardinalComponents.kt`)

### Verified Root Cause (`CardinalComponents.kt:1644-1665`)
`buildRichMessageAnnotatedString()` splits the entire message by `raw.split('\n')` **before** matching `RICH_TOKEN_REGEX`. Because fenced code blocks (```` ```kotlin\nval x = 1\n``` ````) span multiple lines, the opening ```` ``` ```` and closing ```` ``` ```` are on different lines, so the fenced block regex **never matches** and the backticks get shredded by the inline-code regex!

### Required Implementation
1. **Create a 2-phase message parser** in `CardinalComponents.kt`:
   ```kotlin
   @Immutable
   sealed interface RichMessageSegment {
     @Immutable
     data class Text(val raw: String) : RichMessageSegment

     @Immutable
     data class CodeBlock(val language: String?, val code: String) : RichMessageSegment
   }

   private val FENCED_CODE_BLOCK_REGEX =
     Regex("""```([a-zA-Z0-9_+#.\-]*)[ \t]*\r?\n?([\s\S]*?)```""")
   ```
   - Implement `parseRichMessageSegments(raw: String): List<RichMessageSegment>`:
     - Scan `raw` with `FENCED_CODE_BLOCK_REGEX.findAll(raw)` across the **full unsplit string**.
     - Emit any text before/between/after matches as `RichMessageSegment.Text(chunk.trim('\n'))` (skipping blank-only gap segments so there are no giant empty lines).
     - Emit each fenced match as `RichMessageSegment.CodeBlock(language = lang.ifBlank { null }, code = body.removePrefix("\n").removeSuffix("\n"))`.
     - If no fenced code block exists (99% of normal messages), fast-path return `listOf(RichMessageSegment.Text(raw))` with zero overhead!
   - Also fix `RICH_TOKEN_REGEX` inside `buildRichMessageAnnotatedString()` so inline code (`` `...` ``) still works cleanly inside `RichMessageSegment.Text` without clashing with leftover triple backticks.

2. **Render `RichMessageSegment.CodeBlock` as a Dedicated Telegram-Style Code Card**:
   - Inside `RichMessageText(...)` (`CardinalComponents.kt:1600+`), add optional `protectContent: Boolean = false` parameter (default `false` so existing call sites keep compiling, and pass `protectContent = protectContent` from `MessageBubbleItem`!).
   - If `segments.size == 1 && segments[0] is RichMessageSegment.Text`, render directly as a single `Text` (zero extra `Column` wrapper overhead for normal messages!).
   - When one or more `RichMessageSegment.CodeBlock` segments exist, render inside a `Column(verticalArrangement = Arrangement.spacedBy(6.dp))`:
     - Each `RichMessageSegment.Text` renders with `buildRichMessageAnnotatedString(...)` (supporting bold, italic, strikethrough, inline code, spoilers, blockquotes, links, `@mentions` exactly as before).
     - Each `RichMessageSegment.CodeBlock` renders with **`CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr)`** inside a sleek rounded card (`RoundedCornerShape(10.dp)`):
       - **Background**: distinct dark code surface (`Color(0xFF0F172A)` in dark theme or `Color(0xFF1E293B)` when inside outgoing colored bubbles; `Color(0xFFF1F5F9)` with `#0F172A` text inside light incoming bubbles) + subtle 1dp border.
       - **Header bar**: subtle top bar showing the language label (`segment.language?.uppercase() ?: "CODE"`) on the left and a **1-tap Copy button** on the right (hidden if `protectContent == true`). Tapping Copy copies `segment.code` to `LocalClipboardManager`, triggers haptic feedback, shows `"کپی شد ✓"` for 1.5s, and shows a short Persian Toast `"کد کپی شد"`.
       - **Code body**: `Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp))` with `Text(text = segment.code, fontFamily = FontFamily.Monospace, fontSize = (fontSizeSp - 1.5f).coerceAtLeast(11.5f).sp, lineHeight = (fontSizeSp * 1.38f).sp, softWrap = false)` so indentation and long lines NEVER wrap or break!

3. **Memoize Parsed Segments & AnnotatedStrings**:
   - Cache `parseRichMessageSegments(raw)` and `buildRichMessageAnnotatedString(...)` with a thread-safe `LruCache` (size 256) keyed by `(raw, textColor, linkColor, spoilerBgColor, codeBgColor, isDark, highlightUsername, revealedSpoilers)` so scrolling through messages does zero redundant regex work!

---

## TASK 3 — FIX ONLINE INDICATOR DOT HIDDEN/CLIPPED UNDER AVATAR CIRCLE

### Verified Root Causes (`HomeScreen.kt:2250` & `CardinalComponents.kt:345`)
1. In **`HomeScreen.kt:2248-2258`** (`ChatListRow`):
   ```kotlin
   Box(
     contentAlignment = Alignment.Center,
     modifier = Modifier.size(54.dp)
       .clip(CircleShape) // <--- BUG: Clips 70% of the BottomEnd online dot & selection badge!
       .combinedClickable(onClick = onClick, onLongClick = onAvatarLongClick)
   )
   ```
2. In **`CardinalComponents.kt:343-348`** (`CardinalAvatar`):
   ```kotlin
   val outerModifier =
     if (onClick != null) {
       modifier.minimumInteractiveComponentSize().size(size)
         .clip(CircleShape) // <--- BUG: Also clips the online dot whenever onClick != null!
         .clickable(onClick = onClick)
     } else {
       modifier.size(size)
     }
   ```

### Required Implementation
1. **In `HomeScreen.kt` (`ChatListRow`, around line 2248)**:
   - **REMOVE `.clip(CircleShape)`** from the `Box` wrapping `CardinalAvatar`!
   - Use bounded=false circular ripple on `combinedClickable` so taps still look circular while the online dot and selection checkmark render completely unclipped:
     ```kotlin
     Box(
       contentAlignment = Alignment.Center,
       modifier =
         Modifier.size(54.dp)
           .combinedClickable(
             interactionSource = remember { MutableInteractionSource() },
             indication = ripple(bounded = false, radius = 29.dp),
             onClick = onClick,
             onLongClick = onAvatarLongClick,
           )
           .testTag("chat_avatar_${chat.id}"),
     )
     ```
2. **In `CardinalComponents.kt` (`CardinalAvatar`, around lines 340-445)**:
   - **NEVER apply `.clip(CircleShape)` to the outer `Box`!**
   - Keep `outerModifier = modifier.size(size)` (when `onClick != null`, attach `.clickable(interactionSource = remember { MutableInteractionSource() }, indication = ripple(bounded = false, radius = size / 2 + 2.dp), onClick = onClick)` WITHOUT `.clip(CircleShape)`).
   - Render the online dot with explicit **`Modifier.align(Alignment.BottomEnd).zIndex(2f).offset(x = 1.dp, y = 1.dp)`** (note: in RTL, `BottomEnd` is bottom-left; shifting slightly toward the outer edge by `1.dp` places it cleanly ON TOP of the circle edge and ring like Telegram!):
     ```kotlin
     if (isOnline && !isSavedMessages) {
       val dotSize =
         when {
           size >= 72.dp -> 18.dp
           size >= 48.dp -> 15.dp
           else -> (size * 0.28f).coerceAtLeast(11.dp)
         }
       val ringWidth = if (size >= 48.dp) 2.2.dp else 1.8.dp
       Box(
         modifier =
           Modifier.align(Alignment.BottomEnd)
             .zIndex(2f)
             .offset(x = (-1).dp, y = 1.dp) // sits crisply over the circular rim & verified ring
             .size(dotSize)
             .clip(CircleShape)
             .background(onlineBorderColor ?: extColors.listBackground)
             .padding(ringWidth)
             .clip(CircleShape)
             .background(OnlineEmerald),
       )
     }
     ```
     *(Verify visually in RTL: in `LayoutDirection.Rtl`, positive `x` in `.offset(x = ...)` moves LEFT toward the end edge, so use `absoluteOffset` or `offset(x = 1.dp, y = 1.dp)` — remember `Modifier.offset(x = 1.dp, y = 1.dp)` is RTL-aware and pushes 1dp toward the Start/End? In Compose RTL, `Modifier.offset(x = +1.dp)` shifts LEFT (toward End)! So `Modifier.offset(x = 1.dp, y = 1.dp)` moves 1dp outward toward bottom-left in RTL and bottom-right in LTR — perfect in both directions!)*
3. **Audit ALL other `CardinalAvatar` call sites** (`ChatDetailScreen`, `ChatInfoScreen`, `ContactsScreen`, `SearchAndDiscoverScreen`, `ProfileAndSettingsScreen`, `MainActivity` `UserProfilePreviewDialog`) to ensure NO parent container clips the avatar box with `CircleShape`, and pass the exact matching `onlineBorderColor` (e.g. `extColors.dialogBackground` inside `UserProfilePreviewDialog`, `extColors.topBarBackground` in headers, `extColors.listBackground` in rows).

---

## TASK 4 — TAP `@username` IN GROUP PROFILE POPUP TO COPY ID (`MainActivity.kt`)

### Verified Location (`MainActivity.kt:797-809` inside `UserProfilePreviewDialog`)
Currently, the `@username` `Surface` has no click handler:
```kotlin
if (!u.username.isNullOrBlank()) {
  Surface(color = extColors.accentSoft, shape = RoundedCornerShape(999.dp)) {
    Text(text = Formatters.formatHandle(u.username), ...)
  }
}
```

### Required Implementation
- Inside `UserProfilePreviewDialog` (`MainActivity.kt`):
  - Obtain `@Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current`, `val haptic = LocalHapticFeedback.current`, `val context = LocalContext.current`, and `var copiedHandle by remember(u.id) { mutableStateOf(false) }`.
  - Add a `LaunchedEffect(copiedHandle) { if (copiedHandle) { delay(1500L); copiedHandle = false } }`.
  - Make the `@username` pill clickable with a clean copy icon + instant feedback:
    ```kotlin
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
    ```

---

## TASK 5 — COMPREHENSIVE APP-WIDE PERFORMANCE & ANTI-LAG AUDIT

In addition to Task 1's 7 enter/exit optimizations, apply ALL of these app-wide smoothness fixes:

1. **Compose Compiler Stability (`app/compose_compiler_config.conf`)**:
   - Expand `app/compose_compiler_config.conf` to mark our immutable view-state & snapshot packages as stable for Strong Skipping:
     ```
     com.example.data.model.*
     com.example.ui.viewmodel.*
     com.example.sync.*
     java.time.*
     ```
2. **Isolate High-Frequency Live State in `ChatDetailScreen`**:
   - Right now `mainState` (which contains `typingUsers`, `peerOnlineStatus`, `groupOnlineCount`, `activeChatViews`, `activeChatReactions`, `activeChatPolls`) is collected at the top of `ChatDetailScreen`, so whenever someone starts/stops typing or a channel view count ticks, the **entire message list** recomposes!
   - Split live observation or isolate the TopAppBar subtitle (typing/online status) and message reactions/polls lookups so typing indicators ONLY recompose the small TopAppBar subtitle `Text`, NEVER the `LazyColumn`!
3. **Eliminate Per-Bubble `Animatable` & `CoroutineScope` Allocation During Fast Scroll (`ChatDetailScreen.kt:3400-3645`)**:
   - Inside `MessageBubbleItem`, replace heavy per-item `Animatable(0f)` with a lightweight `var swipeDragPx by remember(message.id) { mutableFloatStateOf(0f) }` during active drag and only run a small snap-back coroutine animation (`animate(initialValue = startPx, targetValue = 0f, ...)`) when the finger actually releases after a swipe! Zero `Animatable` allocations for the 99% of messages that are just scrolled past.
   - Read `swipeDragPx` ONLY inside `Modifier.graphicsLayer { translationX = swipeDragPx }` and only compose the reply circle badge when `swipeDragPx < -4f` (`derivedStateOf`).
4. **Move `data:` URI Base64 Image Decoding Off the Main Thread (`CardinalComponents.kt`)**:
   - In `rememberDataUriImageBitmap(url)`, decode `Base64` + `BitmapFactory.decodeByteArray` inside `produceState<ImageBitmap?>(initialValue = dataUriCache.get(url), key1 = url)` on `Dispatchers.Default`, backed by a shared `LruCache<String, ImageBitmap>(64)`. Never decode Base64 bitmaps synchronously on the Main Thread!
5. **Optimize `ChatListRow` in `HomeScreen.kt` (`:2545`)**:
   - Replace `AnimatedContent(targetState = unreadCount to isManualUnread, ...)` inside every `ChatListRow` with a direct lightweight `if (unreadCount > 0) ... else if (isManualUnread) ...` (or simple scale animation only on value change, NOT `AnimatedContent` which creates a `Transition` + subcomposition slot for every row during fast scrolling!).
   - Memoize `Formatters.formatChatListTime(...)` with `remember(lastMsg?.createdAt, chat.createdAt)`.
6. **Cache `doodle` Wallpaper Pattern (`ChatThemesAndWallpapers.kt:195-245`)**:
   - Cache the drawn doodle pattern into an offscreen `ImageBitmap` (or a single precomputed `Path` + `Canvas.drawPath`) inside `drawWithCache` so opening/closing the keyboard or sliding screens doesn't loop over hundreds of `drawCircle` + `drawLine` calls every frame!
7. **Audit Secondary Screens (`ChatInfoScreen`, `SearchAndDiscoverScreen`, `ContactsScreen`, `ProfileAndSettingsScreen`, `CardinalEmojiPanel`)**:
   - Ensure every `LazyColumn` and `LazyVerticalGrid` supplies explicit `key` AND `contentType` parameters so Compose reuses item compositions smoothly.
   - Ensure filtered/sorted lists in `ContactsScreen`, `SearchAndDiscoverScreen`, and `ChatInfoScreen` are wrapped in `remember(...)`.
   - Ensure `CardinalEmojiPanel` caches category emoji lists and uses `contentType = { "emoji" }` on `LazyVerticalGrid` so opening the emoji tray has zero stutter.

---

## TASK 6 — UNREAD REACTION NOTIFICATIONS LIKE `@` MENTIONS (GROUPS + PRIVATE CHATS)

**Backend v3.5.4 is ALREADY implemented and live-compatible with the exact contract below:**
- `GET /api/v1/chats` and `GET /api/v1/chats/{id}` now include on every chat:
  - `unread_reactions_count: Int`
  - `unread_reaction_message_ids: List<Long>` (oldest-first, up to 50)
- `GET /api/v1/sync` now includes:
  - `unread_reactions_by_chat: Map<String, UnreadReactionInfoDto>` where each value has:
    - `count: Int`
    - `total_reactions: Int`
    - `message_ids: List<Long>`
    - `latest_emoji: String`
    - `latest_reactor_name: String`
- New Endpoint: `POST /api/v1/chats/{id}/reactions/read`
  - Request JSON: `{ "message_id": 123 }` or `{ "message_ids": [123, 124] }` or `{ "mark_all": true }`
  - Response JSON (`data`): `{ "chat_id": 42, "unread_reactions_count": 0, "total_unread_reactions": 0, "unread_reaction_message_ids": [] }`
- Applies to **BOTH `group` AND `private` chats** (not just groups!).

### Required Android Implementation
1. **`ApiModels.kt`**:
   - Add to `ChatDto`:
     ```kotlin
     @Json(name = "unread_reactions_count") val unreadReactionsCount: Int = 0,
     @Json(name = "unread_reaction_message_ids") val unreadReactionMessageIds: List<Long> = emptyList(),
     ```
   - Add DTOs right next to `UnreadMentionInfoDto` / `MarkMentionRead*`:
     ```kotlin
     @JsonClass(generateAdapter = true)
     data class UnreadReactionInfoDto(
       val count: Int = 0,
       @Json(name = "total_reactions") val totalReactions: Int = 0,
       @Json(name = "message_ids") val messageIds: List<Long> = emptyList(),
       @Json(name = "latest_emoji") val latestEmoji: String = "❤️",
       @Json(name = "latest_reactor_name") val latestReactorName: String = "",
     )

     @JsonClass(generateAdapter = true)
     data class MarkReactionReadRequest(
       @Json(name = "message_id") val messageId: Long? = null,
       @Json(name = "message_ids") val messageIds: List<Long>? = null,
       @Json(name = "mark_all") val markAll: Boolean? = null,
     )

     @JsonClass(generateAdapter = true)
     data class MarkReactionReadResponseDto(
       @Json(name = "chat_id") val chatId: Long? = null,
       @Json(name = "unread_reactions_count") val unreadReactionsCount: Int = 0,
       @Json(name = "total_unread_reactions") val totalUnreadReactions: Int = 0,
       @Json(name = "unread_reaction_message_ids") val unreadReactionMessageIds: List<Long> = emptyList(),
     )
     ```
   - Add to `SyncResponseDto`:
     ```kotlin
     @Json(name = "unread_reactions_by_chat")
     val unreadReactionsByChat: Map<String, UnreadReactionInfoDto> = emptyMap(),
     ```

2. **`CardinalApiService.kt` & `CardinalRepository.kt`**:
   - Add Retrofit endpoint:
     ```kotlin
     @POST("chats/{id}/reactions/read")
     suspend fun markReactionsRead(
       @Path("id") chatId: Long,
       @Body body: MarkReactionReadRequest,
     ): Response<ApiEnvelope<MarkReactionReadResponseDto>>
     ```
   - Add `suspend fun markReactionsRead(chatId: Long, messageId: Long? = null, messageIds: List<Long>? = null, markAll: Boolean = false): ApiResult<MarkReactionReadResponseDto>` in `CardinalRepository` and also update the cached `ChatDto` in Room when the response returns so exiting/restarting the app never shows a stale heart badge.

3. **`CardinalSyncEngine.kt`**:
   - Add `val unreadReactionsByChat: Map<Long, UnreadReactionInfoDto> = emptyMap()` to `SyncLiveSnapshot`.
   - Parse `sync.unreadReactionsByChat` in `performSyncTick()`, pruning any message IDs present in `deletedIdSet`.
   - **System Notification for New Reactions (Groups + Private Chats)**:
     - Track `private val notifiedReactionKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())` (keyed by `"$chatId:$msgId:${info.totalReactions}"`).
     - On the very first sync after app start (`!hadSyncedBefore`), seed `notifiedReactionKeys` with existing unread reactions WITHOUT firing spam notifications for old ones.
     - On subsequent ticks (`hadSyncedBefore`), whenever a chat (`private` or `group`) has a NEW unread reaction key AND `!(inForeground && activeId == chatId)`:
       - Fetch `chat = repo.getCachedChat(uid, chatId)`.
       - Build a clean Persian notification via `CardinalNotificationHelper`: e.g. `"${info.latestEmoji} ${info.latestReactorName.ifBlank { "کاربر" }} به پیام شما واکنش نشان داد"` (deep-linking to `chat/$chatId?jumpTo=${info.messageIds.lastOrNull() ?: 0L}`!), respecting unmuted chats AND firing for reactions on your own messages just like `@` mentions!
   - Add `fun patchUnreadReactions(chatId: Long, count: Int, messageIds: List<Long>)` so optimistic UI clears immediately when the user jumps to or views the reacted message.

4. **`MainViewModel.kt`**:
   - Add `unreadReactionsByChat: Map<Long, UnreadReactionInfoDto> = emptyMap()` to `MainUiState` and `HomeRowLiveMeta`.
   - Add `hasLiveReactionEntry: Boolean = false` and `liveReaction: UnreadReactionInfoDto? = null` to `ActiveChatLiveSlice`.
   - Add `fun markReactionRead(chatId: Long, messageId: Long? = null, messageIds: List<Long>? = null)`:
     - Immediately removes those `messageId`s optimistically via `syncEngine.patchUnreadReactions(...)` so the heart badge/counter updates instantaneously, then calls `repo.markReactionsRead(...)` and reconciles with the server response.

5. **`HomeScreen.kt` (`ChatListRow`)**:
   - Compute for every row (`private` OR `group`):
     ```kotlin
     val unreadReactionsCount =
       if (chat.type == "group" || chat.type == "private") {
         rowMeta.unreadReactionsByChat[chat.id]?.count ?: chat.unreadReactionsCount
       } else 0
     ```
   - Pass `unreadReactionsCount` to `ChatListRow` and render a vibrant Telegram-style **red/rose circular heart badge** right next to the blue `@` mention badge and the unread count pill:
     ```kotlin
     if (unreadReactionsCount > 0) {
       Box(
         modifier =
           Modifier.size(22.dp)
             .clip(CircleShape)
             .background(
               Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFFE11D48)))
             )
             .testTag("chat_reaction_badge_${chat.id}"),
         contentAlignment = Alignment.Center,
       ) {
         Icon(
           imageVector = Icons.Default.Favorite,
           contentDescription = "واکنش جدید روی پیام شما",
           tint = Color.White,
           modifier = Modifier.size(13.dp),
         )
       }
     }
     ```

6. **`ChatDetailScreen.kt` (In-Chat Floating Heart Jump Button + Auto-Read on Visibility)**:
   - Compute `unreadReactionIds` and `unreadReactionsCount` for BOTH `chat?.type == "group" || chat?.type == "private"` (when `!state.isPreview`).
   - Add a **Floating Heart Jump FAB** inside the bottom-end `Column` (`ChatDetailScreen.kt:2046`, right above the `@` mention FAB and scroll-to-bottom FAB):
     - Rose/red heart icon (`Icons.Default.Favorite`, tint `Color(0xFFF43F5E)`), with a small rose pill badge above showing `Formatters.formatInt(unreadReactionsCount)` (matching the exact geometry of the `@` jump FAB!).
     - On tap: jump to `unreadReactionIds.firstOrNull()` via `viewModel.jumpToMessage(targetId)` → animate scroll + highlight the message → call `mainViewModel.markReactionRead(effectiveChatId, messageId = targetId)`.
   - Add a `LaunchedEffect(effectiveChatId, state.isPreview, chat?.type, unreadReactionIds)` mirroring the mention visibility observer (`:1669`):
     - Whenever `chat?.type == "group" || chat?.type == "private"` and `unreadReactionIds.isNotEmpty()`, observe `listState.layoutInfo.visibleItemsInfo` with `debounce(400L)`.
     - Collect all `matchedIds = unreadReactionIds.filter { it in visibleIds }`. If non-empty, call `mainViewModel.markReactionRead(effectiveChatId, messageIds = matchedIds)`!

---

## TASK 7 — FIX POLL VOTE COUNT STUCK AT `0` (`PollDto`, `PollMessageCard`, `ChatViewModel`, `CardinalSyncEngine`)

### Verified Root Causes
1. **JSON Key Mismatch**: Backend `Helpers::fetchPollsMap()` emitted `"total_voters"`, while Android `ApiModels.kt:388` `PollDto` only mapped `@Json(name = "total_votes") val totalVotes: Int = 0` — causing Moshi to ALWAYS default `totalVotes` to `0`! *(Backend v3.5.4 now emits BOTH `total_voters` and `total_votes`, and Android MUST also support both + compute a safe fallback!)*
2. **Stale `activeChatPolls` Override + Missing Room Persistence (`ChatViewModel.kt:1325` & `ChatDetailScreen.kt:1852`)**:
   - `ChatDetailScreen.kt:1852` prefers `val livePoll = mainState.activeChatPolls[msg.id] ?: msg.poll`.
   - `ChatViewModel.votePoll()` and `closePoll()` only updated `_uiState.messages` — they NEVER updated `syncEngine.activeChatPolls` and NEVER persisted the updated poll to Room cache! So `mainState.activeChatPolls` immediately overwrote the user's fresh vote with the stale poll, and leaving/re-entering the chat reverted the vote!

### Required Implementation
1. **`ApiModels.kt` (`PollDto`)**:
   ```kotlin
   @JsonClass(generateAdapter = true)
   data class PollDto(
     val id: Long? = null,
     val question: String = "",
     val options: List<PollOptionDto> = emptyList(),
     @Json(name = "total_voters") val totalVoters: Int = 0,
     @Json(name = "total_votes") val totalVotes: Int = 0,
     @Json(name = "is_anonymous") val isAnonymous: Boolean = true,
     @Json(name = "allows_multiple") val allowsMultiple: Boolean = false,
     @Json(name = "is_quiz") val isQuiz: Boolean = false,
     @Json(name = "correct_option_index") val correctOptionIndex: Int? = null,
     val explanation: String? = null,
     @Json(name = "is_closed") val isClosed: Boolean = false,
     @Json(name = "my_votes") val myVotes: List<Int> = emptyList(),
   ) {
     val effectiveTotalVoters: Int
       get() {
         val explicit = maxOf(totalVoters, totalVotes)
         if (explicit > 0) return explicit
         return if (allowsMultiple) {
           options.maxOfOrNull { it.votes } ?: 0
         } else {
           options.sumOf { it.votes }
         }
       }
   }
   ```
2. **`CardinalV34Components.kt` (`PollMessageCard`, lines 740–775)**:
   - Replace EVERY usage of `poll.totalVotes` with **`poll.effectiveTotalVoters`** (both for `"${Formatters.formatInt(poll.effectiveTotalVoters)} رأی"` AND for showing the `"مشاهده آرا"` button when `!poll.isAnonymous && poll.effectiveTotalVoters > 0`).
3. **`CardinalSyncEngine.kt`**:
   - Add `private val localPollLockUntilMs = ConcurrentHashMap<Long, Long>()` (cleared in `setActiveChatId`).
   - Add:
     ```kotlin
     fun applyLocalMessagePoll(messageId: Long, poll: PollDto, lockMs: Long = 3500L) {
       localPollLockUntilMs[messageId] = SystemClock.elapsedRealtime() + lockMs
       _liveState.update { st ->
         st.copy(activeChatPolls = st.activeChatPolls + (messageId to poll))
       }
     }
     ```
   - In `performSyncTick()`, when merging `nextPollsDelta` into `state.activeChatPolls`: if `localPollLockUntilMs[msgId]` has not expired yet, preserve `state.activeChatPolls[msgId]` (UNLESS the incoming `nextPoll.effectiveTotalVoters > lockedPoll.effectiveTotalVoters`, so votes from OTHER users are NEVER delayed!).
4. **`CardinalRepository.kt`**:
   - Add `suspend fun updateCachedMessagePoll(chatId: Long, messageId: Long, poll: PollDto)` (identical in pattern to `updateCachedMessageReactions`) to update the message JSON in Room + `parsedMessageCache` + `memoryMessagesCache`.
5. **`ChatViewModel.kt` (`votePoll` & `closePoll`)**:
   - On `ApiResult.Success` with `updatedPoll = res.data.poll`:
     1. Update `_uiState.messages` immediately.
     2. Call `syncEngine?.applyLocalMessagePoll(messageId, updatedPoll)`.
     3. Call `repo.updateCachedMessagePoll(currentChatId, messageId, updatedPoll)` so the new vote count survives chat exit/re-entry and app restart!

---

## FINAL VERIFICATION CHECKLIST (RUN BEFORE FINISHING)
1. Build debug APK cleanly (`./gradlew assembleDebug` — zero Kotlin/KSP/Moshi/Compose errors).
2. Verify all 7 items:
   - [ ] Entering and exiting any chat (via back button OR edge swipe-back) is instant and silky-smooth with zero frame-0 flicker and zero `ON_RESUME` refresh hitch.
   - [ ] Multiline fenced code blocks (```` ```python\nprint("hi")\n``` ````) render inside a crisp LTR monospace card with language label, horizontal scroll, and working 1-tap Copy button; normal inline `` `code` `` and other markdown formatting continue to work.
   - [ ] Green online dot on user avatars in `HomeScreen` (`ChatListRow`), `UserProfilePreviewDialog`, `ProfileAndSettingsScreen`, and search/contacts is 100% visible ON TOP of the circle and badge ring (never clipped!).
   - [ ] Tapping `@username` inside `UserProfilePreviewDialog` (group avatar tap popup) copies `@username`, flips copy icon to checkmark, and shows Persian Toast.
   - [ ] Scrolling chats, opening emoji tray, typing in groups, and switching tabs/screens run smoothly without lag.
   - [ ] Receiving a reaction on your own message in EITHER a private chat OR a group shows the red heart badge on the chat list, a floating heart jump button inside the chat, auto-clears when scrolled into view or tapped, and fires a clean notification when outside the chat.
   - [ ] Voting in a poll immediately updates the vote count (`۱ رأی`, `۲ رأی`, ...), persists across leaving/re-entering the chat, reveals `"مشاهده آرا"` for non-anonymous polls, and stays live-synced as other users vote.
