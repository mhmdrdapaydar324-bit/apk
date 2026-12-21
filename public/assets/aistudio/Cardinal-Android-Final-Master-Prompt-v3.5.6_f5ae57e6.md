# Cardinal Messenger Android — Master Fix & Performance Prompt (v3.5.6)

> **Target Repository Baseline:** `mhmdrdapaydar324-bit/apk` — commit `0c9dcb8` (Cardinal Android v3.5.5)  
> **Scope:** Android app ONLY. Do NOT change backend API contracts, `applicationId`, `signingConfigs`, or AI Studio Gradle build hooks.  
> **Goals:**
> 1. Permanently fix the **Xiaomi Redmi Note 9 Pro / MIUI (Android 10–12) keyboard-covers-composer bug** while keeping 60/120fps animated IME & Emoji tray transitions flawless on Android 13–16 (Samsung One UI, Pixel, HyperOS, etc.).
> 2. Eliminate **all verified sources of scroll lag, frame drops, and 2.5-second periodic micro-stutter** across `ChatDetailScreen`, `HomeScreen`, `SearchAndDiscoverScreen`, `ChatInfoScreen`, and `StarredMessagesScreen`.
> 3. Fix **34 verified functional, race-condition, crash, cache/Room, unread/read-cursor, badge, notification, and UI/RTL bugs** audited line-by-line across the entire codebase.

---

## HARD RULES & BUILD SAFETY

1. **Preserve all existing features and UI polish** (RTL Persian layout, Telegram-style bubbles, Ghost Peek, Glass Buttons, Polls, Quiz, Scheduled messages, Silent Send, Slow Mode, Themes & Wallpapers, Custom Folders, Pager tabs, VIP/Official badges, Invite & `@username` resolve dialogs, Swipe-to-reply, Swipe-to-go-back, FGS background sync, etc.).
2. **Do NOT touch** `signingConfigs`, `applicationId`, `compileSdk`, `targetSdk`, or `isMinifyEnabled` in `app/build.gradle.kts`.
3. Every change below references exact file paths and line numbers from baseline `0c9dcb8`. Verify imports and compile cleanly (`./gradlew assembleDebug` / zero Kotlin & Compose compiler errors).
4. **No new third-party dependencies** are required — everything uses APIs already in `app/build.gradle.kts`.

---

## PART 1 — FIX XIAOMI REDMI NOTE 9 PRO (MIUI / ANDROID 10–12) KEYBOARD COVERS COMPOSER BUG

### Root Cause (Verified in `0c9dcb8`)
- `app/src/main/AndroidManifest.xml:27` sets `android:windowSoftInputMode="adjustNothing"` alongside `enableEdgeToEdge()` in `MainActivity.kt:95`.
- On **Android 10–12 / MIUI (especially Xiaomi Redmi Note 9 Pro / Android 10–11–12)**, `adjustNothing` prevents AndroidX `WindowInsetsCompat` / `WindowInsets.ime` from receiving keyboard height updates (`WindowInsets.ime.getBottom(density)` stays `0` permanently).
- Consequently:
  1. `UnifiedInputTray` (`ChatDetailScreen.kt:3465`, invoked at `ChatDetailScreen.kt:5200`) computes `imeOnly = 0` and stays stuck at the bottom behind the soft keyboard.
  2. `AuthScreen.kt:60` (`.imePadding()`) and `CardinalComponents.kt:2096` (`CardinalAlertDialog` `.imePadding()`) also receive `0` IME insets and get covered by the keyboard.
- Additionally, `ChatDetailScreen.kt:1450` applies `.windowInsetsPadding(WindowInsets.navigationBars)` on the root container while `UnifiedInputTray` (`:3479`) separately subtracts `navInsets` from `imeInsets`, risking either double bottom spacing or a gap when the keyboard is open.

### Exact Required Changes

#### 1.1 `app/src/main/AndroidManifest.xml:27`
Change `MainActivity`'s `windowSoftInputMode` from `adjustNothing` to `adjustResize`:
```xml
android:windowSoftInputMode="adjustResize"
```
> Why this is safe with `enableEdgeToEdge()`: because `MainActivity.kt:95` calls `enableEdgeToEdge()` (`WindowCompat.setDecorFitsSystemWindows(window, false)`), the window is NOT crudely shrunk on Android 11+ — instead, `adjustResize` tells Android/MIUI to dispatch real IME `WindowInsetsCompat` updates cleanly to Compose on Android 10–16.

#### 1.2 Create a Dual-Source MIUI-Safe IME Height Helper (new file: `app/src/main/java/com/example/ui/components/CardinalImeInsets.kt`)
Even with `adjustResize`, some MIUI ROM builds on Redmi Note 9 Pro occasionally fail to dispatch `WindowInsets.ime` on the first focus or after switching keyboards/split-screen, OR resize the window directly in legacy mode. Implement a resilient helper that **never** produces double padding AND **never** stays stuck at `0`:

```kotlin
package com.example.ui.components

import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/**
 * Returns the effective bottom IME height (in px, ALREADY excluding the navigation bar height)
 * to be consumed inside edge-to-edge layouts like UnifiedInputTray.
 *
 * Dual-source strategy:
 * 1. Primary: Jetpack Compose `WindowInsets.ime` minus `WindowInsets.navigationBars` (frame-accurate
 *    60/120fps animated IME on Android 11–16).
 * 2. MIUI / Android 10–12 Fallback: `decorView.getWindowVisibleDisplayFrame(rect)` via
 *    `ViewTreeObserver.OnGlobalLayoutListener`, ONLY active when `WindowInsets.ime == 0` AND
 *    the Compose host view was NOT already shrunk by legacy `adjustResize` (eliminating any
 *    possibility of double-padding).
 */
@Composable
fun rememberEffectiveImeOnlyBottomPx(): State<Int> {
  val density = LocalDensity.current
  val view = LocalView.current
  val rawImePx = WindowInsets.ime.getBottom(density)
  val rawNavPx = WindowInsets.navigationBars.getBottom(density)
  val minKeyboardPx = with(density) { 100.dp.roundToPx() }

  val currentRawImePx by rememberUpdatedState(rawImePx)
  val currentRawNavPx by rememberUpdatedState(rawNavPx)

  var fallbackImeOnlyPx by remember(view) { mutableIntStateOf(0) }

  DisposableEffect(view, minKeyboardPx) {
    val rect = Rect()
    val listener = ViewTreeObserver.OnGlobalLayoutListener {
      if (currentRawImePx > currentRawNavPx) {
        if (fallbackImeOnlyPx != 0) fallbackImeOnlyPx = 0
        return@OnGlobalLayoutListener
      }
      val root = view.rootView ?: return@OnGlobalLayoutListener
      val rootHeight = root.height
      if (rootHeight <= 0) return@OnGlobalLayoutListener
      root.getWindowVisibleDisplayFrame(rect)
      val obscuredBottomPx = (rootHeight - rect.bottom).coerceAtLeast(0)
      // Detect whether the OS already shrank our Compose view (legacy adjustResize).
      // If `view.height` is already close to `rect.height()`, the system already lifted the UI,
      // so we MUST NOT add extra spacer height (prevents double-padding).
      val hostLocation = IntArray(2)
      view.getLocationOnScreen(hostLocation)
      val hostBottomOnScreen = hostLocation[1] + view.height
      val overlapWithKeyboardPx = (hostBottomOnScreen - rect.bottom).coerceAtLeast(0)

      val computed =
        if (obscuredBottomPx > currentRawNavPx + minKeyboardPx && overlapWithKeyboardPx > currentRawNavPx + minKeyboardPx / 2) {
          (overlapWithKeyboardPx - currentRawNavPx).coerceAtLeast(0)
        } else {
          0
        }
      if (fallbackImeOnlyPx != computed) {
        fallbackImeOnlyPx = computed
      }
    }
    view.viewTreeObserver.addOnGlobalLayoutListener(listener)
    onDispose {
      if (view.viewTreeObserver.isAlive) {
        view.viewTreeObserver.removeOnGlobalLayoutListener(listener)
      }
    }
  }

  val primaryImeOnly = (rawImePx - rawNavPx).coerceAtLeast(0)
  val effective = if (primaryImeOnly > 0) primaryImeOnly else fallbackImeOnlyPx
  return rememberUpdatedState(effective)
}
```

#### 1.3 Wire `rememberEffectiveImeOnlyBottomPx()` into `ChatDetailScreen.kt` (`:1450`, `:3465`, `:5200`)
1. In `ChatDetailScreen.kt:1450`, remove `.windowInsetsPadding(WindowInsets.navigationBars)` from the root `Column` / `Scaffold` if `UnifiedInputTray` handles bottom insets, OR keep `navigationBars` padding ONLY for left/right (landscape) via `WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)` and let the bottom bar (`UnifiedInputTray` or preview/read-only footer) own the bottom navigation bar inset explicitly.
   - Make sure non-composer footers (e.g. read-only channel mute bar, preview "عضویت" bar, banned bar, selection action bar) apply `.navigationBarsPadding()` so they sit cleanly above the 3-button / gesture navigation bar.
2. Inside `UnifiedInputTray` (`ChatDetailScreen.kt:3465`):
   - Replace direct `WindowInsets.ime.getBottom(density)` with `val imeOnlyPx by rememberEffectiveImeOnlyBottomPx()`.
   - Also keep `val navBottomPx = WindowInsets.navigationBars.getBottom(density)`.
   - Compute `isKeyboardVisible = imeOnlyPx > minKeyboardThresholdPx`.
   - When `imeOnlyPx > minKeyboardThresholdPx`, persist `rememberedImeHeightPx = imeOnlyPx` and call `onImeHeightObserved(imeOnlyPx)` so switching to `InputTrayMode.EMOJI` opens the emoji panel at the exact same height without layout jump.
   - Compute bottom tray height cleanly:
     - `InputTrayMode.KEYBOARD` / `NONE` when `imeOnlyPx > 0`: spacer height = `imeOnlyPx` + `navBottomPx` (if root does NOT already apply bottom `navigationBars` padding) — wait: **verify exact parent inset**:
       - If root container has NO bottom `navigationBars` padding, then:
         - When keyboard closed & tray NONE: bottom spacer = `navBottomPx`.
         - When keyboard open (`imeOnlyPx > 0`): bottom spacer = `imeOnlyPx + navBottomPx` (which equals exact `rawImePx` when primary source is active, and `overlapWithKeyboardPx` when MIUI fallback is active!).
         - When `InputTrayMode.EMOJI`: emoji panel height = `resolvedEmojiPanelHeightPx` + `Modifier.navigationBarsPadding()` at the bottom of the emoji tray.
       - Never subtract `navBottomPx` twice!
   - When `trayMode == InputTrayMode.KEYBOARD` is requested (e.g. user taps the input field from `EMOJI` mode), keep the emoji panel height frozen as a placeholder for up to ~250ms until `imeOnlyPx > 0` so there is zero flicker/jump while MIUI raises the keyboard, then seamlessly hand over to `imeOnlyPx`.
3. Verify `AuthScreen.kt:60`, `CardinalComponents.kt:2096` (`CardinalAlertDialog`), `ContactsScreen.kt:112` (add `.navigationBarsPadding()` on FAB and `.imePadding()` on dialogs/sheets), and `ModalBottomSheet`s with text inputs so every text form stays above the keyboard on Redmi Note 9 Pro as well.

---

## PART 2 — ELIMINATE ALL SCROLL LAG & PERIODIC 2.5s MICRO-STUTTER (11 VERIFIED FIXES)

### 2.1 Stop 2.5-Second Periodic SQLite Transaction Storm (`CardinalRepository.kt:1409-1467`)
**Problem:** `syncTick()` currently opens `db.withTransaction { ... }` on **every 2.5-second tick** even when there are zero new/edited/deleted messages. Inside the transaction it loops `patchCachedChat` (each doing SQLite SELECT + Moshi decode + encode + UPDATE) for every `chatAutoDelete` and `chatThemes` entry AND re-scans/upserts `activeChatReactions` on every tick. This triggers Room `Flow` emissions → Compose recompositions → noticeable frame drops every 2.5s while scrolling.

**Fix in `CardinalRepository.kt`:**
1. Keep lightweight in-memory diff caches (cleared in `clearLocalUserState()`):
   - `private val lastSyncedAutoDelete = ConcurrentHashMap<Long, Int>()`
   - `private val lastSyncedThemes = ConcurrentHashMap<Long, String>()`
   - `private val lastSyncedReactionSignatures = ConcurrentHashMap<Long, String>()` (messageId → compact signature like `"👍:3:1,❤️:1:0"`).
2. Before opening `db.withTransaction`, filter:
   - `changedAutoDelete = sync.chatAutoDelete.filter { (cid, sec) -> lastSyncedAutoDelete[cid] != sec }`
   - `changedThemes = sync.chatThemes.filter { (cid, theme) -> lastSyncedThemes[cid] != theme }`
   - `changedReactions = sync.activeChatReactions.filter { (mid, list) -> val sig = list.joinToString(",") { "${it.emoji}:${it.count}:${if (it.reactedByMe) 1 else 0}" }; lastSyncedReactionSignatures[mid] != sig }`
3. **Only open `db.withTransaction`** if at least one of the following is non-empty:
   - `sync.newMessages.isNotEmpty()`
   - `sync.editedMessages.isNotEmpty()`
   - `sync.deletedMessageIds.isNotEmpty()`
   - `changedAutoDelete.isNotEmpty()`
   - `changedThemes.isNotEmpty()`
   - `changedReactions.isNotEmpty()`
4. After the transaction commits, update the diff maps (`lastSyncedAutoDelete`, `lastSyncedThemes`, `lastSyncedReactionSignatures`).
5. **Chunk SQLite `IN (:ids)` deletes** (also fixes Android 10 SQLite 999-param crash):
   - Everywhere `messageDao.deleteByIds(uid, ids)` is called (`CardinalRepository.kt:1428, 1433`, `bulkDeleteMessages`), split `ids.chunked(500).forEach { chunk -> messageDao.deleteByIds(uid, chunk) }`.

### 2.2 Make `MessageBubbleItem` 100% Skippable (`ChatDetailScreen.kt:1997-2029, 3539`)
**Problem (Regression in `0c9dcb8`):** `MessageBubbleItem` takes `coroutineScope: CoroutineScope` (Unstable), `reactions: List<ReactionDto>` (Unstable), and 18+ freshly allocated lambdas inside `itemsIndexed`. Because Compose cannot skip `MessageBubbleItem`, every state tick recomposes all visible bubbles.

**Fix:**
1. Remove `coroutineScope: CoroutineScope` from `MessageBubbleItem` parameters. For swipe-to-reply snap animations inside the bubble, either use `val bubbleScope = rememberCoroutineScope()` locally inside the swipe modifier or handle animation inside `pointerInput`'s coroutine scope (`Animatable` can animate directly inside `pointerInput` or a local scope!).
2. Create an `@Immutable` wrapper for reactions and a `@Stable` action handler interface:
   ```kotlin
   @Immutable
   data class ImmutableReactions(val items: List<ReactionDto>) {
     companion object { val Empty = ImmutableReactions(emptyList()) }
   }

   @Stable
   interface MessageBubbleActions {
     fun onTap(msg: MessageDto)
     fun onLongPress(msg: MessageDto)
     fun onToggleSelect(msgId: Long)
     fun onQuickReact(msgId: Long, emoji: String)
     fun onReplySwipe(msg: MessageDto)
     fun onScrollToReply(replyToId: Long)
     fun onSenderClick(senderId: Long)
     fun onRetryPending(msg: MessageDto)
     fun onCancelPending(msg: MessageDto)
     fun onVotePoll(pollId: Long, optionIndexes: List<Int>)
     fun onViewPollVoters(pollId: Long)
     fun onClosePoll(pollId: Long)
     fun onOpenUrl(url: String)
     fun onOpenMention(handle: String)
     fun onOpenInvite(code: String)
     fun onOpenPermalink(handle: String, postId: Long)
     fun onGlassButtonClick(url: String)
     fun onContactClick(userId: Long)
   }
   ```
3. Instantiate `val bubbleActions = remember(viewModel, mainViewModel, ...) { object : MessageBubbleActions { ... } }` ONCE outside `LazyColumn`, using `rememberUpdatedState` for volatile states like `isSelectionMode` and `displayedMessages` so `bubbleActions` instance NEVER changes across recompositions!
4. Pass `actions: MessageBubbleActions` and `reactions: ImmutableReactions` into `MessageBubbleItem`.

### 2.3 Decouple Volatile Live Slices from `ChatDetailScreen` Root (`MainViewModel.kt:365-397`, `ChatDetailScreen.kt:167`)
**Problem:** `ChatDetailScreen` root collects a monolithic `ActiveChatLiveSlice` containing `typingUsers`, `peerOnlineStatus`, `groupOnlineCount`, `activeChatViews`, `activeChatReactions`, `activeChatPolls`, `activeChatPinnedMessage`, `liveMention`, `liveReaction`, and `chatForId`. Whenever the peer starts/stops typing or online member count changes, the entire 5,377-line `ChatDetailScreen` + `LazyColumn` recomposes!

**Fix in `MainViewModel.kt` + `ChatDetailScreen.kt`:**
1. Split `observeActiveChatLiveSlice(chatId)` into **3 focused, `distinctUntilChanged()` flows**:
   - `observeChatHeaderLiveSlice(chatId)` → `typingUsers`, `peerOnlineStatus`, `groupOnlineCount`, `chatBadge`, `autoDeleteSeconds` — **collected ONLY inside `ChatTopBar` composable!**
   - `observeChatBottomBadgesSlice(chatId)` → `unreadMentionInfo`, `unreadReactionInfo` — **collected ONLY inside the floating jump-FABs composable!**
   - `observeChatMessagesLiveSlice(chatId)` → `activeChatReactions`, `activeChatViews`, `activeChatPolls`, `activeChatPinnedMessage`, `activeChatHasPinnedSnapshot`, `activeChatSenderBadges`, `peerMaxReadId`, `peerMaxDeliveredId`, `chatThemeKey` — collected for the message list & pinned bar.
2. Wrap `typingUsers` as a pre-formatted `typingDisplayText: String?` inside `ChatHeaderLiveSlice` (no `List` parameter in the TopBar).

### 2.4 Eliminate Double Recomposition on Every Scrolling Text Bubble (`CardinalComponents.kt:1787-1960`)
**Problem:** `RichTextParagraph` stores `var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }` and mutates it inside `onTextLayout = { textLayoutResult = it }`. Every newly visible text bubble lays out once, mutates state, and **immediately recomposes a second time during scroll**!

**Fix in `CardinalComponents.kt` (`RichTextParagraph`):**
1. Replace Compose state with a plain mutable holder:
   ```kotlin
   private class TextLayoutResultHolder {
     var value: TextLayoutResult? = null
   }
   ```
   Use `val layoutResultHolder = remember { TextLayoutResultHolder() }` and `onTextLayout = { layoutResultHolder.value = it }`. Read `layoutResultHolder.value` inside the tap gesture lambda. **Zero extra recompositions!**
2. **Add a Plain-Text Fast Path:** Before allocating `AnnotatedString` / running markdown & URL regexes, check if the raw text contains none of the special tokens (`*`, `_`, `~`, `` ` ``, `|`, `>`, `@`, `#`, `http`, `t.me`, `www.`, `[`, `]`). When plain text and no active search highlight:
   - Skip `buildRichMessageAnnotatedString` completely.
   - Render a lightweight `Text(text = text, style = style, color = textColor, modifier = modifier)` with simple `combinedClickable` (or bubble-level tap) instead of heavyweight `pointerInput` character-offset hit-testing!
3. Also fix the two verified bugs inside `RichTextParagraph` (see Part 3.7 & 3.8).

### 2.5 Fix Full-Resolution Image Decoding & State Mutation During Composition (`CardinalComponents.kt:1066-1095`)
**Problem:** `LinkMediaCard` builds a Coil `ImageRequest` with **no `.size(...)`** (decoding huge 4K JPEGs on the main/worker thread during scroll), runs `crossfade(200)` on every recycled item, and mutates `imgLoading = false` / `imgError = false` **directly inside the `@Composable` function body** (`if (dataBitmap != null) { imgLoading = false ... }`).

**Fix in `CardinalComponents.kt` (`LinkMediaCard`):**
1. Compute target pixel dimensions using `LocalDensity.current` (e.g., `val targetWidthPx = with(density) { 320.dp.roundToPx() }` and `val targetHeightPx = with(density) { 240.dp.roundToPx() }`) and add `.size(targetWidthPx, targetHeightPx)` and `.precision(coil.size.Precision.INEXACT)` to `ImageRequest.Builder`.
2. Remove `.crossfade(200)` inside scrolling chat/media lists (or set `.crossfade(false)` so cached bitmaps snap in immediately on scroll without alpha-blending overhead).
3. Remove all direct state writes during composition (`if (dataBitmap != null)` branch should simply compute `val effectiveLoading = dataBitmap == null && imgLoading` and `val effectiveError = dataBitmap == null && imgError` without mutating `MutableState` during composition!).

### 2.6 Eliminate 2–3 Recompositions Per Scrolling Avatar (`CardinalComponents.kt:543-568`)
**Problem:** `CardinalAvatarInner` attaches `onState = { ... }` to `AsyncImage` and flips `isImageLoading` / `isImageLoaded` Compose states for every single avatar (`Loading` → `Success`) as rows enter the viewport, triggering 2–3 recompositions per avatar on both `HomeScreen` and `ChatDetailScreen`.

**Fix in `CardinalComponents.kt` (`CardinalAvatarInner`):**
- Remove `isImageLoading` and `isImageLoaded` `mutableStateOf` variables and remove the `onState` callback completely.
- Always render the lightweight monogram/gradient fallback circle directly underneath the `AsyncImage` inside the same `Box(modifier = Modifier.matchParentSize().clip(CircleShape))`. When Coil loads the bitmap, `AsyncImage` draws on top of the monogram seamlessly (for transparent PNGs, keep the monogram color visible or use opaque background behind `AsyncImage` via `ColorPainter` / `Crossfade(false)`).
- Ensure `ImageRequest` uses exact `.size(sizePx)` and `.precision(Precision.EXACT)` so Coil caches tiny thumbnails at exact avatar dimensions.

### 2.7 Strip Heavy Per-Bubble Graphics & Allocations (`ChatDetailScreen.kt:3924-3932, 4077, 4468`)
1. **Line `3924-3932`**: Remove the nested `Surface(shadowElevation = 1.dp)` + duplicate inner `.clip(bubbleShape)`. Render the bubble with a single `Box(modifier = Modifier.clip(bubbleShape).background(...).border(...))` — eliminates redundant hardware shadow passes and double offscreen clipping on every message row.
2. **Line `4077`**: Wrap `GlassButtonParser.formatPreview(replyBody)` in `remember(replyBody) { ... }` inside reply quotes.
3. **Line `4468`**: Remove the per-reaction `animateFloatAsState` allocated inside `reactions.forEach` for every reaction pill on screen. Animate scale ONLY for the single `lastTappedReactionKey` (or use a lightweight `Modifier.scale(if (isJustTapped) 1.12f else 1f)` / single hoisted animation) instead of allocating N animation specs per visible bubble.

### 2.8 Optimize `HomeScreen` & `ChatListRow` (`HomeScreen.kt:113-121, 908, 1083, 2200`)
1. Remove the redundant `chatsSnapshot` collection (`HomeScreen.kt:114`) — derive from the single `chats` StateFlow.
2. In `ChatListRow` (`HomeScreen.kt:2200`), replace `typingNames: List<String>` with `typingText: String?` (precomputed as `typing.firstOrNull()?.fullName`), eliminating fresh `List` allocations on every row composition (`typing.map { it.fullName }`).
3. Hoist row click/long-click/avatar-long-click handlers via a `@Stable interface ChatRowActions { fun onClick(chat: ChatDto); fun onLongClick(chat: ChatDto); fun onAvatarLongClick(chat: ChatDto) }` created once with `remember`, instead of creating 3 fresh lambdas per row in `items(...)`.

### 2.9 Make `SearchAndDiscoverScreen` Actually Lazy (`SearchAndDiscoverScreen.kt:275-496`)
**Problem:** Currently `users`, `groups`, and `channels` are each wrapped inside a single `item { Column { list.forEachIndexed { ... } } }`, forcing `LazyColumn` to compose and measure ALL users, groups, and channels simultaneously on frame 1!

**Fix:**
- Emit section headers as separate `item(key = "hdr_users", contentType = "section_header")` items, and render rows with `itemsIndexed(users, key = { _, u -> "u_${u.id}" }, contentType = { _, _ -> "user_row" })`, `itemsIndexed(groups, key = { _, g -> "g_${g.id}" }, contentType = { _, _ -> "discover_row" })`, and `itemsIndexed(channels, key = { _, c -> "c_${c.id}" }, contentType = { _, _ -> "discover_row" })`.

### 2.10 Missing `contentType` & Non-Lazy Sections (`StarredMessagesScreen.kt:106`, `ChatInfoScreen.kt:1015, 1039`)
1. `StarredMessagesScreen.kt:106`: Deduplicate `messages.distinctBy { it.id }`, add `contentType = { "starred_msg" }`, and format `msg.body` with `GlassButtonParser.formatPreview(...)`.
2. `ChatInfoScreen.kt:1015`: Add `contentType = { "media_card" }` to `items(mediaMessages, ...)`.
3. `ChatInfoScreen.kt:1039`: Convert `bannedUsers` inside `selectedSection == 2` from `item { bannedUsers.forEachIndexed }` to `itemsIndexed(bannedUsers, key = { _, b -> "ban_${b.id}" }, contentType = { _, _ -> "banned_row" })`.

### 2.11 Update `app/compose_compiler_config.conf`
Add verified read-only / Compose graphics classes that do not mutate in UI parameters:
```text
com.example.data.model.*
com.example.ui.viewmodel.*
com.example.sync.*
java.time.*
androidx.compose.ui.graphics.Brush
```
(Do NOT blindly mark `kotlin.collections.List` globally if any mutable list is ever passed — using `@Immutable` wrappers like `ImmutableReactions` and `typingText: String?` is 100% sound and zero-risk!)

---

## PART 3 — FIX ALL 34 VERIFIED BUGS ACROSS THE CODEBASE

### Group A: Unread Counts, Read Cursors & Active Chat Lifecycle (6 Bugs)

1. **In-flight Sync Restores Stale Unread Count (`CardinalSyncEngine.kt:132, 558, 572`)**:
   - Add `private val localReadLockUntilMs = ConcurrentHashMap<Long, Long>()` (cleared in `resetSessionState()`).
   - In `applyLocalReadCursor(chatId, newUnread)`, set `localReadLockUntilMs[chatId] = SystemClock.elapsedRealtime() + 4_500L`.
   - In `performSyncTick()`, before applying `sync.unreadCounts[chatId]` or `sync.manualUnreadChatIds` for a `chatId`, check if `SystemClock.elapsedRealtime() < (localReadLockUntilMs[chatId] ?: 0L)`: if locked and server still reports unread > 0 while local cursor already cleared it (and no brand-new message arrived for `chatId` in `sync.newMessages`), preserve local `0` / non-manual-unread state!

2. **Omitted Zero-Unread Keys Fall Back to Stale Room Count (`CardinalSyncEngine.kt:553-570`)**:
   - When `sync.unreadCounts` omits a `chatId` that was previously non-zero in `prev.unreadOverrides` (or cached chats), explicitly store `mergedUnread[chatId] = 0` instead of removing the key, so `HomeScreen.kt:917` (`unreadOverrides[chat.id] ?: chat.unreadCount`) never falls back to a stale Room `chat.unreadCount`.

3. **Monotonic `lastReadMessageId` Merge in Room Cache (`CardinalRepository.kt:462, 500`)**:
   - In `cacheChats()` and `cacheSingleChat()`, before overwriting existing cached `ChatDto` rows, read existing rows (inside the transaction) and preserve monotonic `lastReadMessageId = maxOf(existing?.lastReadMessageId ?: 0L, incoming.lastReadMessageId ?: 0L)` when the chat was not manually marked unread (`!incoming.isMarkedUnread`) and no message gap reset occurred.

4. **Premature Auto-Mark-Read Wiping Unread Banner & Sending Early Blue Ticks (`ChatViewModel.kt:436, 568`)**:
   - In `observeCacheAndSync`, **STOP** calling `markVisibleUpToRead(latestId, reachedBottomOfChat = true)` unconditionally on chat open (when `unread <= 40`) and on every incoming message when the user is scrolled up!
   - Instead:
     - Track `isUserAtBottom` (reported from `ChatDetailScreen`'s `LazyListState` via `viewModel.setViewportAtBottom(isAtBottom)`).
     - On chat open with `unread > 0`: scroll to the first unread message (or divider) and ONLY mark messages read as the `LazyColumn` viewport actually renders them (`onVisibleMaxMessageIdChanged(maxVisibleId, isAtBottom)`).
     - On new incoming messages while chat is open: call `markVisibleUpToRead(latestId, reachedBottomOfChat = true)` **ONLY IF `isUserAtBottom == true` AND `!isDetachedWindow`**. If scrolled up, keep the incoming unread count on the scroll-to-bottom FAB!

5. **`markChatsReadBatch` Doesn't Update SyncEngine Immediately (`MainViewModel.kt:1441`)**:
   - Inside `markChatsReadBatch(chats)`, immediately invoke `syncEngine.applyLocalReadCursor(c.id, 0)` and `repo.patchCachedChat(c.id) { it.copy(unreadCount = 0, isMarkedUnread = false, lastReadMessageId = maxOf(it.lastReadMessageId ?: 0L, c.lastMessage?.id ?: 0L)) }` before calling the network APIs.

6. **Nested Chat Navigation Leaves `activeChatId = null` (`ChatDetailScreen.kt` & `CardinalSyncEngine.kt`)**:
   - Scenario: User is in Chat A (`activeChatId = A`), taps a link/profile to open Chat B (`activeChatId = B`), then presses Back to return to Chat A. Chat B's `onDispose` blindly sets `activeChatId = null`, and Chat A's `DisposableEffect(effectiveChatId)` does NOT re-run → Chat A permanently loses live typing/reactions/views and fires notifications while open!
   - **Fix:**
     - Add `fun clearActiveChatIdIfMatches(chatId: Long)` in `CardinalSyncEngine` and `MainViewModel` (`if (activeChatIdFlow.value == chatId) setActiveChatId(null)`).
     - In `ChatDetailScreen`, attach a `LifecycleEventObserver` on `LocalLifecycleOwner.current`: on `ON_RESUME`, call `mainViewModel.setActiveChatId(effectiveChatId)`; in `onDispose`, call `mainViewModel.clearActiveChatIdIfMatches(effectiveChatId)`.

---

### Group B: RichText, Links, Composer & Ghost Peek (5 Bugs)

7. **Dead Code `"PERMALINK"` Click Handler (`CardinalComponents.kt:1840-1848` vs `:1957`)**:
   - `buildRichMessageAnnotatedString` emits `"PERMALINK"` annotations (`handle/postId`), but the click `when (ann?.tag)` block omits `"PERMALINK"`, making `onPermalinkClick` unreachable dead code.
   - Add:
     ```kotlin
     "PERMALINK" -> {
       val parts = ann.item.split('/', limit = 2)
       val handle = parts.getOrNull(0).orEmpty()
       val postId = parts.getOrNull(1)?.toLongOrNull() ?: 0L
       if (handle.isNotBlank() && postId > 0L) {
         latestOnPermalinkClick(handle, postId)
       }
     }
     ```

8. **Stale Callbacks Captured in `RichTextParagraph` `pointerInput(annotated)` (`CardinalComponents.kt:1808`)**:
   - Wrap all callback parameters (`onUrlClick`, `onMentionClick`, `onInviteClick`, `onPermalinkClick`, `onSpoilerToggle`, `onMessageTap`, `onMessageLongPress`) in `rememberUpdatedState(...)` before using them inside `pointerInput(annotated)` so toggling `isSelectionMode` never invokes stale lambdas.

9. **Edit Message Fails to Populate Composer When Draft Is Non-Empty (`ChatDetailScreen.kt:4779` & `ChatViewModel.kt:866`)**:
   - Currently `ChatComposerBar` only copies `initialDraft` into `textFieldState` when `textFieldState.text.isEmpty()`. If a user has a draft typed and taps "ویرایش" on an existing message (or cancels editing), `textFieldState` retains the wrong text — risking accidentally overwriting the edited message with the old draft!
   - **Fix:** Add `val composerSyncNonce: Long = 0L` to `ChatUiState` (incremented whenever `startEditing(msg)`, `cancelEditing()`, `restoreDraft()`, or `clearComposerAfterSend()` runs). In `ChatComposerBar`, run `LaunchedEffect(composerSyncNonce, editingMessage?.id)` to unconditionally replace `textFieldState` text with `draftText` and move the cursor to the end (`textFieldState.setTextAndPlaceCursorAtEnd(draftText)`). When starting edit, save any unsent draft in `savedDraftBeforeEdit: String?` and restore it on `cancelEditing()`!

10. **Send Button `pointerInput` Fires on Drag-Out & Leaks `holdJob` (`ChatDetailScreen.kt:4923-4978`)**:
    - Wrap the gesture tracking loop in `try { ... } finally { holdJob?.cancel(); isSendPressed = false; holdProgress = 0f }`.
    - Before firing tap-to-send on pointer up, verify the release pointer is within button bounds (with ~16dp slop): `val inside = change.position.x in -slop..size.width + slop && change.position.y in -slop..size.height + slop`. If dragged outside, cancel send cleanly.

11. **Ghost Peek Preview Flips Messages Upside Down After Network Response (`ChatPeekPreviewDialog.kt:91`)**:
    - `GET /chats/{id}/messages?peek=1` returns messages in ascending (`ASC`) order, whereas `LazyColumn(reverseLayout = true)` expects newest-first (`DESC`) order!
    - Change `ChatPeekPreviewDialog.kt:91` from:
      ```kotlin
      messages = res.data.messages.distinctBy { it.id }.take(25)
      ```
      to:
      ```kotlin
      messages = res.data.messages.distinctBy { it.id }.sortedByDescending { it.id }.take(25)
      ```

---

### Group C: Detached Window, New Chat Send, Pin & Search Races (`ChatViewModel.kt` & `ChatInfoViewModel.kt` — 8 Bugs)

12. **Pending Message Silently Vanishes on Failure in New Chat (`ChatViewModel.kt:974-977, 1008`)**:
    - When `currentChatId == 0L` (`sendTextOrEdit` / `sendQuickMessage`), store the pending optimistic message inside `pendingMessagesFlow` as soon as `ensureRealChatCreated` resolves (and even while `0L`, keep it in `pendingMessagesFlow` rather than overwriting `_uiState.messages` directly). If `sendMessage` fails after chat creation, mark the pending message `deliveryStatus = "failed"` in `pendingMessagesFlow` so the user sees the retry button instead of losing their text.

13. **`editMessage` Doesn't Update UI in Detached Window (`ChatViewModel.kt:891`)**:
    - When `isDetachedWindow == true`, also patch the edited message inside `_uiState.update { st -> st.copy(messages = st.messages.map { if (it.id == msgId) updated else it }) }` upon success.

14. **Failed `deleteMessage` / `bulkDeleteMessages` Never Revert in Detached Window (`ChatViewModel.kt:1273, 1505`)**:
    - Capture `val backupMessages = _uiState.value.messages` before optimistic removal when `isDetachedWindow == true`. If the API returns `ApiResult.Error`, restore `backupMessages` into `_uiState` and show the error banner.

15. **`clearHistory` Leaves Detached Messages On Screen (`ChatViewModel.kt:1600`)**:
    - On successful `clearHistory`, exit detached mode (`isDetachedWindow = false`), clear `pendingMessagesFlow`, and reset `_uiState` `messages = emptyList(), highlightedMessageId = null`.

16. **Missing `snapBackToLatest()` After Sending from Detached Window (`ChatViewModel.kt:1040, 1166, 1194, 1384`)**:
    - Call `if (isDetachedWindow) snapBackToLatest()` when sending via `sendQuickMessage`, `sendMediaLink`, `sendContactMessage`, and `createPoll` (matching `sendTextOrEdit`).

17. **`pinMessage` / `unpinMessage` Slow Full Member Re-Fetch (`ChatViewModel.kt:1456, 1470`)**:
    - Immediately patch local pinned state (`syncEngine.patchPinnedMessage(chatId, pinnedDto)` and `_uiState`) upon `ApiResult.Success`, instead of triggering a full `refreshDetail()` that downloads the entire group member list.

18. **In-Chat Search Race Condition (`ChatViewModel.kt:1572`)**:
    - Add `private var searchJob: Job? = null`. Cancel `searchJob?.cancel()` at the top of both `searchMessages(query)` and `clearSearch()` so an older slow search response can never overwrite newer results or reappear after closing search.

19. **Media Filter Race Condition (`ChatInfoViewModel.kt:305`)**:
    - Track `private var mediaLoadJob: Job? = null`. In `setMediaFilter(filter)`, cancel `mediaLoadJob?.cancel()`, reset `mediaRequestInFlight = false`, clear `nextMediaBeforeId`, and launch the new request inside `mediaLoadJob`.

---

### Group D: Room Transactions, Memory Cache, DataStore & Session Isolation (6 Bugs)

20. **`toggleMute` Leaves Stale Mute Flag in Cache & Notification Engine (`CardinalRepository.kt:719`)**:
    - Upon `ApiResult.Success` in `toggleMute(chatId)`, immediately call `patchCachedChat(chatId) { it.copy(isMuted = res.data.isMuted) }` so both the chat list icon and `CardinalSyncEngine:313` notification muting update instantaneously.

21. **Stale `memoryMessagesCache` on `leaveChat`, `clearHistory`, `deleteMessage`, `bulkDeleteMessages` (`CardinalRepository.kt:542, 875, 1387-1405`)**:
    - `leaveChat`: move Room deletes to `withContext(Dispatchers.IO)` and call `memoryMessagesCache.remove(chatId)`.
    - `clearHistory`: call `memoryMessagesCache.remove(chatId)` AND `patchCachedChat(chatId) { it.copy(lastMessage = null, unreadCount = 0) }`.
    - `deleteMessage` & `bulkDeleteMessages`: remove deleted IDs from `memoryMessagesCache[chatId]` in addition to Room.

22. **Non-Transactional Delete + Upsert Causes UI Flicker (`CardinalRepository.kt:462, 903, 973`)**:
    - Wrap delete + upsert pairs in `cacheChats()`, `refreshFolders()`, and the gap-reset branch of `syncChatMessagesDelta()` inside `db.withTransaction { ... }` so Room observers never receive a transient empty list frame.

23. **SQLite 999 Bind Parameter Limit Crash (`CardinalRepository.kt:1428, 1433`)**:
    - Chunk all `messageDao.deleteByIds(uid, ids)` calls using `ids.chunked(500).forEach { ... }` (covered together with 2.1).

24. **DataStore Corruption Crash & Stale Sync Cursors (`SessionPreferences.kt:51, 118, 139`)**:
    - Add `.catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }` on all `context.dataStore.data` flows.
    - In `saveSession(...)`, clear any stale sync cursor keys (`last_sync_message_id`, `last_sync_edited_at`, etc.) when switching to a different `userId`.

25. **`MainViewModel.logout()` Doesn't Reset Observer/Prewarm Guards (`MainViewModel.kt:1460`)**:
    - Immediately cancel `cacheJob`, `foldersJob`, `draftsJob`, reset `observedUserId = null`, `prewarmedUserId = null`, reset `_uiState.value = MainUiState()`, call `syncEngine.resetSessionState()`, and clear notifications before calling `repo.logout()`. This guarantees clean re-login to the same or a different account without stuck observers or leaked chat previews.

---

### Group E: Badges, Notifications, FGS Safety, Networking, Quiz & Formatters (9 Bugs)

26. **Sticky `||` Badge Merge Prevents Revoked/Expired Badges from Clearing (`CardinalSyncEngine.kt:226, 502-511` & `MainViewModel.kt:525-545, 650`)**:
    - Remove the sticky `||` boolean merge for `meBadges`. When `sync.meBadges != null` (or fresh `refreshMe()` returns `user`), treat the server's `isVerifiedBlue`, `isPremiumYellow`, and `yellowBadgeExpiresAt` as the **authoritative source of truth** (overwriting `true` → `false` if revoked/expired!). Only fall back to previous local state when the server field is `null`/omitted.

27. **Unbounded Notification Sets & Dropped Re-Added Reactions (`CardinalSyncEngine.kt:230-287`)**:
    - Cap `notifiedMessageIds` and `notifiedReactionKeys` to max 1,000 entries (evicting oldest entries using `LinkedHashSet` inside a synchronized lock) to prevent unbounded memory growth in long-running sessions.
    - Include `info.latestMessageId` + `info.totalReactions` + latest emoji/reactor fingerprint (e.g. `"$cId:$latestMsgId:${info.totalReactions}:${info.messageIds.hashCode()}"`) AND clear stale entries when unread reaction count drops to `0` so a reaction removed and re-added still triggers a notification.

28. **Prevent `ForegroundServiceDidNotStartInTimeException` on Fast App Switching (`CardinalSyncService.kt:55-58` & `MainActivity.kt:160`)**:
    - In `CardinalSyncService.onStartCommand`: remember Android's strict rule — whenever an Activity calls `ContextCompat.startForegroundService(...)`, the service MUST call `startForeground(...)` before calling `stopSelf()`, otherwise Android 8–16 throws `ForegroundServiceDidNotStartInTimeException` 5 seconds later!
    - Always call `promoteToForeground()` first when `intent != null && intent.action != ACTION_STOP`. If `syncEngine.isForeground.value` already flipped back to `true` by the time `onStartCommand` executes, promote briefly and immediately `stopSyncAndSelf(startId)`.
    - In `MainActivity.kt:150`, only start `CardinalSyncService` if `isAuthenticated && backgroundSyncEnabled && !syncEngine.isForeground.value && hasNotificationPermission`.

29. **Network Adapter Null Elements & Unneeded `Content-Type` Header (`NetworkModule.kt:148, 187-188`)**:
    - In `LenientListAdapterFactory`: skip `null` decoded elements (`if (element != null) result.add(element)`) so non-nullable `List<T>` properties in Kotlin DTOs can never crash with `NullPointerException` on malformed server items.
    - In `authInterceptor`: only add `Content-Type: application/json` when the request has a body and does not already specify a `Content-Type` (never force it on GET/HEAD or multipart uploads).
    - Update `User-Agent` header to `"CardinalAndroid/3.5.6"`.

30. **Notification Shows Raw Glass-Button Markdown & Missing Poll/Audio Labels (`CardinalNotificationHelper.kt:103-112`)**:
    - Pass `message.body` through `GlassButtonParser.formatPreview(...)` before building notification text.
    - Add explicit readable labels for `"audio_link"` (`"🎵 پیام صوتی"`), `"poll"` (`"📊 نظرسنجی: ${message.poll?.question ?: ""}"`), and `"sticker"` / `"deleted"`.

31. **Midnight Stale "امروز" / "دیروز" Cache Bug (`Formatters.kt:15-20`)**:
    - Prefix `dayHeaderCache` and `shortDateTimeCache` keys with the current local day bucket (e.g. `val dayKey = "${calNow.get(Calendar.YEAR)}-${calNow.get(Calendar.DAY_OF_YEAR)}|$key"`), so crossing midnight `23:59 → 00:01` automatically refreshes "امروز" → "دیروز" without restarting the app.

32. **Quiz `correctOptionIndex` Mismatch With Blank Options (`CardinalV34Components.kt:632-646`)**:
    - Map `correctOptionIndex` through the filtered non-empty option list:
      ```kotlin
      val indexedClean = options.mapIndexedNotNull { idx, raw ->
        raw.trim().takeIf { it.isNotEmpty() }?.let { idx to it }
      }
      val cleanOpts = indexedClean.map { it.second }
      val mappedCorrect = indexedClean.indexOfFirst { it.first == correctIndex }.takeIf { it >= 0 } ?: 0
      ```
    - Pass `correctOptionIndex = if (isQuiz) mappedCorrect else null`.

33. **Emoji Grid Duplicate-Key Crash Guard (`CardinalEmojiPanel.kt:305`)**:
    - Deduplicate `activeEmojis` via `.distinct()` before passing to `LazyVerticalGrid` so a duplicate emoji in `recentEmojis` or any category can never crash with `IllegalArgumentException: Key was already used`.

34. **Mention Read Optimistic Filter & Bottom Insets Polish (`MainViewModel.kt:1322`, `ContactsScreen.kt:112`)**:
    - In `MainViewModel.markMentionRead(chatId, messageId)`: check whether removing only `it != messageId` (instead of `it > messageId`) is safer while awaiting the authoritative `res.data.unreadMentionMessageIds` from the server — update optimistic list with `.filter { it != messageId }` so tapping a newer mention doesn't falsely hide an older unread mention before the server responds.
    - In `ContactsScreen.kt:112`: add `.navigationBarsPadding()` to the `FloatingActionButton` so it never overlaps the 3-button system navigation bar.

---

## FINAL VERIFICATION CHECKLIST (MUST PASS BEFORE FINISHING)

- [ ] **Xiaomi Redmi Note 9 Pro / MIUI (Android 10–12) & Android 13–16 Keyboard Test**:
  - Manifest uses `android:windowSoftInputMode="adjustResize"`.
  - `rememberEffectiveImeOnlyBottomPx()` lifts `ChatComposerBar` above the keyboard even when `WindowInsets.ime` returns `0` on MIUI, with **zero double-padding** and **zero overlap**.
  - Switching Keyboard ↔ Emoji Panel is instant and flicker-free.
  - `AuthScreen` and `CardinalAlertDialog` inputs stay visible above the keyboard.
- [ ] **Scroll Performance (60/120fps)**:
  - `syncTick()` does NOT open a Room transaction when nothing changed.
  - `MessageBubbleItem` has zero Unstable parameters (`CoroutineScope` removed, `ImmutableReactions`, `@Stable MessageBubbleActions`).
  - `ChatDetailScreen` root does NOT recompose on peer typing or online count ticks.
  - `RichTextParagraph` does NOT mutate Compose `MutableState` in `onTextLayout`, and uses a plain-text fast path.
  - `LinkMediaCard` sets explicit Coil `.size(...)`, disables scroll crossfade, and never mutates state during composition.
  - `CardinalAvatarInner` has zero `onState` recompositions.
  - `SearchAndDiscoverScreen` renders `users`, `groups`, and `channels` with real lazy `itemsIndexed`.
- [ ] **All 34 Bugs Verified Fixed**: Unread lock + omitted zero keys + viewport-based markRead + nested chat `activeChatId` lifecycle + `PERMALINK` click + composer edit/draft nonce + Ghost Peek `sortedByDescending` + detached window edit/delete/clear/send + chunked SQLite deletes + DataStore `IOException` catch + `logout()` reset + non-sticky badge sync + FGS startForeground contract + midnight formatter cache + Quiz option index mapping + clean Gradle build (`./gradlew assembleDebug`).
