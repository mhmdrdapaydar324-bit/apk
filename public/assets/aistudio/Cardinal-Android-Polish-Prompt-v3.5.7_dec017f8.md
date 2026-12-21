# Cardinal Messenger Android — Targeted Verification & Regression Fix Prompt (v3.5.7)

> **Target Repository Baseline:** `mhmdrdapaydar324-bit/apk` — commit `bfa2179` (Cardinal Android v3.5.6)  
> **Scope:** Android app ONLY. Keep ALL features, v3.5.6 fixes, `applicationId`, `signingConfigs`, and Gradle settings intact.  
> **Goal:** Fix the exact **9 real bugs / regressions** discovered during line-by-line post-audit of commit `bfa2179` so the app is 100% release-ready (especially on Xiaomi Redmi Note 9 Pro / MIUI and across all Android 10–16 devices).

---

## 1. CRITICAL — Fix Stale Keyboard Fallback Leaving Composer Floating Mid-Screen (`CardinalImeInsets.kt`)

**Verified Bug in `bfa2179` (`CardinalImeInsets.kt:47-86`):**  
If `ViewTreeObserver.OnGlobalLayoutListener` runs one frame before `WindowInsets.ime` dispatches when opening the keyboard, `fallbackImeOnlyPx` becomes e.g. `720px`. Next frame `WindowInsets.ime` animates up (`primaryImeOnly > 0`), and `OnGlobalLayoutListener` does not fire again. When the user closes the keyboard on an edge-to-edge window (`decorView` does not resize), `primaryImeOnly` drops back to `0` while `fallbackImeOnlyPx` is STILL stuck at `720px` — causing `if (primaryImeOnly > 0) primaryImeOnly else fallbackImeOnlyPx` to snap the composer box back up mid-screen!

**Exact Fix in `app/src/main/java/com/example/ui/components/CardinalImeInsets.kt`:**
1. Track `var sawNativeIme by remember(view) { mutableStateOf(false) }`.
2. Whenever `primaryImeOnly > 0` is observed:
   - Immediately clear `fallbackImeOnlyPx = 0` and set `sawNativeIme = true` (use `SideEffect` or `LaunchedEffect(primaryImeOnly > 0)` so it resets cleanly without mutating state during composition).
3. Inside `OnGlobalLayoutListener`:
   - If `sawNativeIme` is `true` OR `currentRawImePx > currentRawNavPx`, ensure `fallbackImeOnlyPx = 0` and return immediately (the device natively supports `WindowInsets.ime`, so the fallback never interferes again).
   - Otherwise (true MIUI / Android 10–12 devices where `WindowInsets.ime` stays `0`), compute `fallbackImeOnlyPx` from `getWindowVisibleDisplayFrame` exactly as before, and reset to `0` when `obscuredBottomPx <= currentRawNavPx + minKeyboardPx`.

---

## 2. HIGH — Eliminate 60fps Composition Churn During Keyboard Animation & Duplicate Listener (`ChatDetailScreen.kt:1443, 3541, 3584`)

**Verified Regression in `bfa2179`:**
- `rememberEffectiveImeOnlyBottomPx()` is invoked **twice** on the same screen (`ImeHeightObserver` at `:3551` AND `UnifiedInputTray` at `:3584`), attaching two duplicate `OnGlobalLayoutListener`s to `ViewTreeObserver`.
- In `UnifiedInputTray` (`:3584`), `val imeOnly by rememberEffectiveImeOnlyBottomPx()` reads the `State<Int>` during **Composition** instead of inside the **`.layout { ... }` phase**, causing `UnifiedInputTray` (and `CardinalEmojiPanel`) to recompose 60 times per second throughout the keyboard animation!

**Exact Fix in `ChatDetailScreen.kt`:**
1. Call `val imeOnlyState: State<Int> = rememberEffectiveImeOnlyBottomPx()` **ONCE** inside `bottomBar` (around line `1443`) and pass `imeOnlyState: State<Int>` down to both `ImeHeightObserver` and `UnifiedInputTray` (via `ChatComposerBar`).
2. Inside `UnifiedInputTray`:
   - Do **NOT** read `imeOnlyState.value` in the composable body.
   - Read `val imeOnly = imeOnlyState.value` **ONLY inside `Modifier.layout { measurable, constraints -> ... }`**! That restores zero-recomposition 60/120fps layout-only IME animation.
3. Inside `ImeHeightObserver`:
   - Observe `imeOnlyState` via `LaunchedEffect(imeOnlyState)` + `snapshotFlow { imeOnlyState.value }` instead of recomposing `ImeHeightObserver` on every single animation frame.

---

## 3. HIGH — Fix Broken 12dp Gap Between Every Row in `SearchAndDiscoverScreen.kt:231`

**Verified UI Regression in `bfa2179`:**  
When `users`, `groups`, and `channels` were converted from single-`item` sections to lazy `itemsIndexed(...)` rows, `verticalArrangement = Arrangement.spacedBy(12.dp)` was left on the `LazyColumn` at line `231`. Now EVERY individual user, group, and channel row has a 12dp blank gap between it and the next row!

**Exact Fix in `app/src/main/java/com/example/ui/screens/SearchAndDiscoverScreen.kt`:**
1. Remove `verticalArrangement = Arrangement.spacedBy(12.dp)` from `LazyColumn` at line `231`.
2. Add vertical spacing ONLY between distinct sections (e.g. `Spacer(Modifier.height(12.dp))` above `hdr_groups` / `hdr_channels`, and `padding(bottom = 12.dp)` on standalone top items like `resolve_btn`, `shimmer`, and `error`), so rows inside each section sit flush with crisp `CardinalRowDivider` separators.

---

## 4. HIGH — Restore Clickable `www.` & `t.me/` Links in `CardinalComponents.kt:1830`

**Verified Regression in `bfa2179`:**  
`hasPotentialRichTokens(text)` (`CardinalComponents.kt:1830`) only checks `http://`, `https://`, and punctuation tokens `` ` @ # * _ ~ | > ? ``. Plain messages containing `www.example.com` or `t.me/+inviteCode` or `t.me/channel` (without `https://`) return `false` and fall into the `isPlainText` fast path, making those links completely unclickable!

**Exact Fix in `app/src/main/java/com/example/ui/components/CardinalComponents.kt`:**  
Update `hasPotentialRichTokens(text)` to also return `true` for:
- `www.` (`'w', 'W' -> if (text.startsWith("www.", i, ignoreCase = true)) return true`)
- `t.me/` (`'t', 'T' -> if (text.startsWith("t.me/", i, ignoreCase = true)) return true`)
- `best-zone.ir` (`'b', 'B' -> if (text.startsWith("best-zone.ir", i, ignoreCase = true)) return true`)

---

## 5. MEDIUM — Remove 300ms Tap Delay When `onDoubleTap == null` (`CardinalComponents.kt:1820`)

**Verified Regression in `bfa2179`:**  
In `RichTextParagraph` (`CardinalComponents.kt:1820`), `onDoubleTap = { latestOnDoubleTap?.invoke() }` is always non-null even when `onDoubleTap == null` (in channels, deleted messages, or multi-selection mode). This forces `detectTapGestures` to wait ~300ms after every single tap on links/mentions/rich text before firing `onTap`!

**Exact Fix in `app/src/main/java/com/example/ui/components/CardinalComponents.kt`:**
```kotlin
val hasDoubleTap = onDoubleTap != null
...
modifier.pointerInput(annotated, hasDoubleTap) {
  detectTapGestures(
    onTap = { ... },
    onDoubleTap = if (hasDoubleTap) ({ latestOnDoubleTap?.invoke() }) else null,
    onLongPress = { latestOnLongPress() },
  )
}
```

---

## 6. MEDIUM — Protect Partial Unread Decrements Against In-Flight Sync Snap-Back (`CardinalSyncEngine.kt:210, 620`)

**Verified Gap in `bfa2179`:**  
`applyLocalReadCursor(chatId, unreadCount)` only sets `localReadLockUntilMs` when `safeUnread == 0`. If a user opens a chat with 60 unread messages and scrolls halfway down (dropping local unread to `30`), an in-flight sync tick snaps the badge back up to `60`.

**Exact Fix in `app/src/main/java/com/example/sync/CardinalSyncEngine.kt`:**
1. Add `private val localReadFloorUnread = ConcurrentHashMap<Long, Int>()` (cleared in `resetSessionState()`).
2. In `applyLocalReadCursor(chatId, unreadCount)`:
   - Always set `localReadLockUntilMs[chatId] = SystemClock.elapsedRealtime() + 4_500L` and `localReadFloorUnread[chatId] = safeUnread`.
3. In `performSyncTick()` (`unreadOverrides` merge):
   - While `lockUntil > nowElapsed` and `cid !in incomingChatIdsWithNewMsg`, clamp `mergedUnread[cid] = minOf(serverCount, localReadFloorUnread[cid] ?: serverCount)`.
   - When the lock expires or a new incoming message arrives for `cid`, remove both `localReadLockUntilMs[cid]` and `localReadFloorUnread[cid]`.

---

## 7. MEDIUM — Fix `loadMoreMedia()` vs `setMediaFilter()` Race Condition (`ChatInfoViewModel.kt:253-289`)

**Verified Bug in `bfa2179`:**  
`setMediaFilter` cancels and assigns `mediaLoadJob`, but `loadMoreMedia()` still launches on a detached `viewModelScope.launch` without assigning `mediaLoadJob`. If the user switches filters mid-pagination, the old `loadMoreMedia`'s `finally { mediaRequestInFlight = false }` clears the in-flight guard for the brand-new `setMediaFilter` request!

**Exact Fix in `app/src/main/java/com/example/ui/viewmodel/ChatInfoViewModel.kt`:**
- Assign `loadMoreMedia()` to `mediaLoadJob = viewModelScope.launch { ... }`.
- In both `setMediaFilter` and `loadMoreMedia`, track `val currentJob = coroutineContext[Job]` and in `finally`, only reset `if (mediaLoadJob === currentJob) mediaRequestInFlight = false`.

---

## 8. LOW — Bidi Isolation in Chat Header Typing Indicator (`MainViewModel.kt:435`)

**Verified Minor RTL Bug in `bfa2179`:**  
`MainViewModel.kt:435` formats `typingText` as `"$it در حال نوشتن..."` without `Formatters.bidiIsolate(it)`, whereas `HomeScreen.kt:944` uses `Formatters.bidiIsolate(it)`. Latin usernames can reorder awkwardly in RTL Persian chat headers.

**Exact Fix in `app/src/main/java/com/example/ui/viewmodel/MainViewModel.kt:435`:**
```kotlin
val typingText =
  typing?.firstOrNull()?.fullName?.takeIf { it.isNotBlank() }?.let {
    "${Formatters.bidiIsolate(it)} در حال نوشتن..."
  }
```
(Add `import com.example.util.Formatters` if not already imported.)

---

## 9. LOW — Memory Cap on `lastSyncedReactionSignatures` & Singleton Empty Reactions (`CardinalRepository.kt:56`, `ChatDetailScreen.kt:2020`)

1. In `CardinalRepository.kt:56`: cap `lastSyncedReactionSignatures` so if `lastSyncedReactionSignatures.size > 2000`, call `lastSyncedReactionSignatures.clear()` before inserting new signatures (prevents unbounded map growth over multi-week uptime).
2. In `ChatDetailScreen.kt:3294`: add `companion object { val Empty = ImmutableReactions(emptyList()) }` to `ImmutableReactions`, and at line `2020` return `ImmutableReactions.Empty` whenever the reaction list is empty instead of allocating a new wrapper instance.

---

## VERIFICATION CHECKLIST

- [ ] Open and close the soft keyboard 5 times in a row in `ChatDetailScreen` on both MIUI / Redmi Note 9 Pro (Android 10–12) and Android 13–16: composer lifts above keyboard cleanly, animates without jank, and NEVER floats mid-screen after dismissing the keyboard.
- [ ] Switch Keyboard ↔ Emoji Panel rapidly: zero layout jump and zero composition churn.
- [ ] Open `SearchAndDiscoverScreen`: users, groups, and channels sit cleanly in contiguous sections with `CardinalRowDivider` and zero unwanted 12dp gaps between rows.
- [ ] Send messages containing `www.google.com` and `t.me/+test123`: both render as clickable links.
- [ ] Tap messages/links in a channel or in selection mode: instant tap response (zero 300ms delay).
- [ ] `./gradlew assembleDebug` compiles cleanly with zero errors.
