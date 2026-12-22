# Cardinal Android v3.6.3 — Scroll Stability & Smoothness Prompt

**Baseline commit:** `b5b33fd` (`https://github.com/mhmdrdapaydar324-bit/apk`)
This replaces the earlier v3.6.3 "Fast-Scroll Jank Elimination" draft. Do not apply that draft.

## Strict rules
- Make only the changes listed here. No unrelated refactors.
- Preserve all features, RTL layout, themes, badges, swipe-to-reply, swipe-back, read receipts and the v3.5.6–v3.6.2 fixes.
- Do NOT remove or modify `signingConfigs` or `signingConfig` assignments in `app/build.gradle.kts`.
- Keep `targetSdk = 35`, `isMinifyEnabled = true`, `isShrinkResources = true`.
- Set `versionCode = 363` and `versionName = "3.6.3"`.

All paths below are under `app/src/main/java/com/example/`. Line numbers refer to the baseline commit.

---

## Part A — Real bugs (do these first)

### A1. Loaded history is deleted while the chat is open (highest priority)

**Cause:** `CardinalRepository.cacheMessages()` (line 1250, `trimToLimit = true` by default) and the inline trim in `syncTick()` (line 1596) cut the chat to `MAX_CACHE_MESSAGES_PER_CHAT = 120` after any new or changed message. `loadOlderMessages()` skips trimming only for its own write. The chat screen renders Room rows directly, so the next incoming or sent message deletes the older pages the user just loaded and the list jumps.
**Reproduced:** 200 messages loaded → 1 incoming message → 120.

#### `data/repository/CardinalRepository.kt`

1. Add `import kotlinx.coroutines.launch`.
2. At line 53, raise the parsed-message cache and add the hold map:
```kotlin
private val parsedMessageCache = LruCache<Long, Pair<String, MessageDto>>(1600) // was 450
// Chats whose older pages were loaded by an open screen (chatId -> number of screens).
// While held, the chat cache is not trimmed, so loaded history stays on screen.
private val historyHolds = ConcurrentHashMap<Long, Int>()
```
3. Add these functions just before `cacheMessages()`:
```kotlin
/** Call before loading older pages; pair with [releaseHistory] when the screen closes. */
fun holdHistory(chatId: Long) {
  historyHolds.merge(chatId, 1) { a, b -> a + b }
}

fun releaseHistory(chatId: Long) {
  val remaining = historyHolds.computeIfPresent(chatId) { _, n -> if (n > 1) n - 1 else null }
  if (remaining == null) {
    repoScope.launch {
      val uid = prefs.getUserId() ?: return@launch
      db.withTransaction { trimChatCache(uid, chatId) }
    }
  }
}

private suspend fun trimChatCache(ownerUserId: Long, chatId: Long) {
  if (historyHolds.containsKey(chatId)) return
  if (messageDao.getMessageCount(ownerUserId, chatId) > CardinalConstants.MAX_CACHE_MESSAGES_PER_CHAT) {
    messageDao.trimMessagesToLimit(ownerUserId, chatId, CardinalConstants.MAX_CACHE_MESSAGES_PER_CHAT)
  }
}
```
4. In `cacheMessages()`, replace the whole `if (trimToLimit && ...) { ... }` block with:
```kotlin
if (trimToLimit) trimChatCache(ownerUserId, chatId)
```
5. In `syncTick()`, replace the `if (messageDao.getMessageCount(uid, cId) > ...) { ... }` block with:
```kotlin
trimChatCache(uid, cId)
```
6. In `clearLocalUserState()`, add `historyHolds.clear()`.

#### `ui/viewmodel/ChatViewModel.kt`

1. Next to `cacheObserverJob` (line 101):
```kotlin
private var heldHistoryChatId = 0L
```
2. In `loadOlderMessages()`, in the `else` branch (the Room-backed one):
```kotlin
} else {
  if (heldHistoryChatId != currentChatId) {
    repo.holdHistory(currentChatId)
    heldHistoryChatId = currentChatId
  }
  repo.loadOlderMessages(currentChatId, oldestId)
}
```
3. Before `class Factory`:
```kotlin
override fun onCleared() {
  if (heldHistoryChatId > 0L) repo.releaseHistory(heldHistoryChatId)
  super.onCleared()
}
```

#### `util/Formatters.kt`
Histories can now grow past 512 messages, and `groupingMeta` walks every message:
- `isoMillisCache`: 1024 → 2048
- `dayKeyCache`: 512 → 2048

**Do not** remove trimming altogether. Preview and jump-to-message windows do not use Room; leave them unchanged.

**Expected:** while the chat is open, loaded history stays (200 → 201 on a new message). When the last screen showing that chat closes, it is trimmed to 120 again.

### A2. Every switch to background wipes all caches

**Cause:** `CardinalApplication.onTrimMemory` checks `level >= TRIM_MEMORY_RUNNING_CRITICAL (15)`, which also matches `TRIM_MEMORY_UI_HIDDEN (20)`.

Replace the whole `onTrimMemory` method and its annotation (lines 53–73). Leave `onLowMemory()` unchanged.
```kotlin
@Suppress("DEPRECATION")
override fun onTrimMemory(level: Int) {
  super.onTrimMemory(level)
  // Levels are not ordered by severity: UI_HIDDEN (20) is numerically above RUNNING_CRITICAL (15),
  // but only means the app went to the background. Match levels exactly.
  // Coil trims its own memory cache through its own ComponentCallbacks2.
  when (level) {
    ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
    ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
      clearDataUriBitmapCache()
      clearWallpaperPatternCache()
      trimRichTextCaches(aggressive = true)
      if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = true)
      runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
    ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
    ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
    ComponentCallbacks2.TRIM_MEMORY_MODERATE -> {
      trimDataUriBitmapCache(aggressive = false)
      trimRichTextCaches(aggressive = false)
      if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = false)
    }
    // UI_HIDDEN and RUNNING_MODERATE: keep caches so returning to the app is instant.
  }
}
```

### A3. A spoiler stops opening after its message is edited

`ui/components/CardinalComponents.kt`, `RichTextParagraph` (line 1891). The gesture detector keeps the old layout and spoiler state when only `text` changes.
```kotlin
// Keyed on text too: an edited message must not keep the old layout/spoiler state.
modifier.pointerInput(text, hasDoubleTap) {
```

---

## Part B — Smoothness (small, low-risk)

### B1. Load older messages earlier
`ui/screens/ChatDetailScreen.kt` (line 516):
```kotlin
lastVisible >= (s.messages.size - 20).coerceAtLeast(0) &&   // was - 4
```

### B2. Stop image rows from changing height
`ui/components/CardinalComponents.kt`, `LinkMediaCard` (lines 1091–1130):
- On the container `Box`: `.heightIn(min = 150.dp, max = 260.dp)` → `.height(220.dp)`
- On both `Image` and `AsyncImage`: `Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 260.dp)` → `Modifier.fillMaxSize()`

Keep `ContentScale.Crop` and the lightbox (tapping still shows the full image).

### B3. Cheaper read ticks
`ui/components/CardinalComponents.kt`, `DeliveryTicks`.

In the `"read"` branch, replace the whole `if (pillBg != null) { ... } else { ... }` block (lines 688–701):
```kotlin
if (pillBg != null) {
  DoubleCheckCanvas(
    color = tickColor,
    modifier =
      Modifier
        .background(pillBg, TickPillShape)
        .then(if (pillBorder != null) Modifier.border(0.8.dp, pillBorder, TickPillShape) else Modifier)
        .padding(horizontal = 5.dp, vertical = 1.5.dp),
  )
} else {
  DoubleCheckCanvas(color = tickColor)
}
```
Replace `SingleCheckCanvas` and `DoubleCheckCanvas`:
```kotlin
private val TickPillShape = RoundedCornerShape(50)

@Composable
private fun SingleCheckCanvas(color: Color, modifier: Modifier = Modifier) {
  Spacer(
    modifier =
      modifier.size(width = 14.dp, height = 13.dp).drawWithCache {
        val sx = size.width / 16f
        val sy = size.height / 16f
        val path = Path().apply {
          moveTo(2.6f * sx, 8.6f * sy)
          lineTo(6.4f * sx, 12.4f * sy)
          lineTo(13.8f * sx, 4.2f * sy)
        }
        val stroke = Stroke(width = 2.4f * sx.coerceAtLeast(sy), cap = StrokeCap.Round, join = StrokeJoin.Round)
        onDrawBehind { drawPath(path = path, color = color, style = stroke) }
      },
  )
}

@Composable
private fun DoubleCheckCanvas(color: Color, modifier: Modifier = Modifier) {
  Spacer(
    modifier =
      modifier.size(width = 20.dp, height = 13.dp).drawWithCache {
        val sx = size.width / 24f
        val sy = size.height / 16f
        val first = Path().apply {
          moveTo(1.8f * sx, 8.6f * sy)
          lineTo(5.6f * sx, 12.4f * sy)
          lineTo(13.6f * sx, 3.8f * sy)
        }
        val second = Path().apply {
          moveTo(9.8f * sx, 9.2f * sy)
          lineTo(12.8f * sx, 12.4f * sy)
          lineTo(21.4f * sx, 3.8f * sy)
        }
        val stroke = Stroke(width = 2.35f * minOf(sx, sy), cap = StrokeCap.Round, join = StrokeJoin.Round)
        onDrawBehind {
          drawPath(path = first, color = color, style = stroke)
          drawPath(path = second, color = color, style = stroke)
        }
      },
  )
}
```

---

## Do NOT do these (checked and rejected)
- No `contentType` or `ChatTimelineEntry` refactor. The "88 types" figure is theoretical and the benefit is unproven.
- No `indication = null` or custom `interactionSource` on the bubble's `combinedClickable`. It removes the touch ripple, and the compiler already memoizes those lambdas.
- No `if (listState.isScrollInProgress) return` in the swipe `pointerInput`. It breaks swipe-to-reply while the list is moving, and the lookup it avoids is negligible.
- No deferred image loading during fling, and no changes to `CardinalAvatar` precision, CompositionLocal reads, the `Scaffold` `graphicsLayer`, or the `remember` lambdas in `MessageBubbleItem`. The gain is negligible and each carries regression risk.

---

## Verification
1. `./gradlew assembleDebug testDebugUnitTest` — 0 errors, all tests pass.
2. `./gradlew assembleRelease` — clean R8 build.
3. On a real device with the **release** APK:
   - Busy group: scroll up 4–5 pages, then send a message from another account. History stays and the list does not jump.
   - Leave the chat and reopen it. It opens normally.
   - Edit a message containing `||spoiler||`, then tap it. It reveals.
   - Background the app for 5 seconds and return. Avatars and images appear without reloading.
   - Scroll a media-heavy chat. Rows do not change height.
   - Read ticks look unchanged.
4. Measure fast fling before and after:
```bash
adb shell dumpsys gfxinfo com.aistudio.cardinal.mrxvkp reset
# fling up and down 10 times in the same busy chat
adb shell dumpsys gfxinfo com.aistudio.cardinal.mrxvkp
```
Compare "Janky frames" and the 90th/95th/99th percentiles. If it still stutters, record a system trace (Perfetto) and fix what the trace shows, not guesses.
