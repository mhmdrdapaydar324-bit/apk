# Cardinal Android v3.5.8 — Deep Stability, Performance, Weak-Network & Compatibility Prompt

**Baseline Commit:** `9b4bc49` (`https://github.com/mhmdrdapaydar324-bit/apk`)  
**Target:** Make Cardinal Android rock-solid, zero-jank, battery-friendly, OOM-safe, and reliable across **Android 7–16 (API 24–37)**, low-RAM phones, MIUI/Samsung One UI, and unstable/weak networks.  
**Scope:** Strictly surgical edits to the files listed below. Do **NOT** break existing features, API contracts, theme/RTL styles, or the 9 fixes already landed in `9b4bc49`.

---

## 1. Eliminate 60/120fps IME Animation Recomposition of `bottomBar` (Zero-Jank Keyboard)

### Problem
`ChatDetailScreen.kt:1445` calls `rememberEffectiveImeOnlyBottomPx()` directly inside `bottomBar`. Inside `CardinalImeInsets.kt:38-39`, `WindowInsets.ime.getBottom(density)` and `WindowInsets.navigationBars.getBottom(density)` are read **during composition**, forcing the entire `bottomBar` (`ChatComposerBar`, `BasicTextField`, buttons, reply preview, `UnifiedInputTray`) to recompose 60–120 times per second during every keyboard open/close animation.

### Fix — `app/src/main/java/com/example/ui/components/CardinalImeInsets.kt`
Refactor `rememberEffectiveImeOnlyBottomPx()` so **zero** `WindowInsets.ime` / `WindowInsets.navigationBars` reads happen during composition:
1. Capture the `WindowInsets` objects (`val imeInsets = WindowInsets.ime`, `val navInsets = WindowInsets.navigationBars`), `density`, and `view`.
2. Create `fallbackImeOnlyPx` (`mutableIntStateOf(0)`) and `sawNativeIme` (`mutableStateOf(false)`) keyed on `view`.
3. Create a `derivedStateOf` for the native IME height:
   ```kotlin
   val primaryImeOnlyState =
     remember(imeInsets, navInsets, density) {
       derivedStateOf {
         (imeInsets.getBottom(density) - navInsets.getBottom(density)).coerceAtLeast(0)
       }
     }
   ```
4. Observe `primaryImeOnlyState` inside a `LaunchedEffect(view, primaryImeOnlyState)` via `snapshotFlow { primaryImeOnlyState.value }.collect { primary -> ... }`:
   - When `primary > 0`, set `if (!sawNativeIme) sawNativeIme = true` and `if (fallbackImeOnlyPx != 0) fallbackImeOnlyPx = 0`.
5. Inside the `ViewTreeObserver.OnGlobalLayoutListener` in `DisposableEffect(view, minKeyboardPx, imeInsets, navInsets, density)`:
   - Read `val currentNavPx = navInsets.getBottom(density)` and `val currentImePx = imeInsets.getBottom(density)` directly inside the listener (off composition).
   - Keep the exact `adjustResize` overlap guard and `sawNativeIme` guard from `9b4bc49`.
   - On `onDispose`, keep `fallbackImeOnlyPx = 0` and `sawNativeIme = false`.
6. Return:
   ```kotlin
   return remember(primaryImeOnlyState) {
     derivedStateOf {
       val primary = primaryImeOnlyState.value
       if (primary > 0) primary else fallbackImeOnlyPx
     }
   }
   ```
   Verify that `ChatDetailScreen.kt`'s `bottomBar` no longer recomposes frame-by-frame during IME animation — only `UnifiedInputTray`'s `.layout {}` block and `ImeHeightObserver`'s `snapshotFlow` react to frame changes.

---

## 2. Weak-Network Resilience, Battery-Safe Backoff & Instant Reconnect

### Problems
1. `NetworkModule.kt:225-234`: `OkHttpClient.Builder()` sets `connectTimeout(20s)`, `readTimeout(25s)`, `writeTimeout(25s)`, but **no `callTimeout`**. On half-open mobile TCP sockets (common on mobile carriers), a single sync request can stall for 50+ seconds and hold `syncMutex` blocked.
2. `CardinalSyncEngine.kt:234-240` & `CardinalSyncService.kt:175-189`: Polling loops use fixed `delay(2500L)` (foreground) and `delay(4000L)` (background) even when offline or receiving `503`/`429` errors — hammering the network continuously, draining battery, and risking rate-limits.
3. No `ConnectivityManager.NetworkCallback` exists (even though `ACCESS_NETWORK_STATE` is already declared in `AndroidManifest.xml:5`) to reset backoff and trigger an immediate sync the moment connectivity returns.

### Fix
1. **`app/src/main/java/com/example/data/remote/NetworkModule.kt`**:
   - Add `.callTimeout(30, TimeUnit.SECONDS)` to `OkHttpClient.Builder()`.
   - Update `User-Agent` header to `"CardinalAndroid/3.5.8 (Android)"`.
2. **`app/src/main/java/com/example/sync/CardinalSyncEngine.kt`**:
   - Track consecutive sync failures (`@Volatile private var consecutiveFailures = 0` and `@Volatile private var lastRetryAfterMs = 0L`) and return a `Boolean` (or expose `nextPollDelayMs(baseMs: Long, maxMs: Long): Long`) from `performSyncTick()`:
     - On `ApiResult.Success`: reset `consecutiveFailures = 0`, `lastRetryAfterMs = 0L`.
     - On `ApiResult.Error`: increment `consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(6)`; if `res.waitSeconds != null && res.waitSeconds > 0`, set `lastRetryAfterMs = (res.waitSeconds * 1000L).coerceAtMost(60_000L)`.
     - Compute `nextDelayMs(baseMs, maxMs)`: if `consecutiveFailures == 0` return `baseMs`; otherwise compute exponential backoff `minOf(maxMs, baseMs * (1L shl (consecutiveFailures - 1).coerceAtMost(4)))`, floored by `lastRetryAfterMs`.
   - Use `delay(nextDelayMs(baseMs = 2500L, maxMs = 25_000L))` in `startForegroundLoops()` (foreground).
   - Provide `fun onNetworkAvailable()`: resets `consecutiveFailures = 0`, `lastRetryAfterMs = 0L`, and if `_isForeground.value` and authenticated, cancels/wakes or triggers `triggerImmediateSync()` (debounced by 1s).
3. **`app/src/main/java/com/example/sync/CardinalSyncService.kt`**:
   - Replace fixed `delay(4000L)` in `startBackgroundLoop()` with `delay(syncEngine.nextDelayMs(baseMs = 4000L, maxMs = 60_000L))`.
4. **`app/src/main/java/com/example/CardinalApplication.kt`**:
   - Register a lightweight, safe `ConnectivityManager.NetworkCallback` inside `runCatching { ... }` in `onCreate()` (using `registerDefaultNetworkCallback` on API 24+, which matches `minSdk = 24`):
     - In `onAvailable(network: Network)`, call `syncEngine.onNetworkAvailable()`.

---

## 3. Prevent OOM Crashes in `dataUriBitmapCache` + Wire Cache Clearing

### Problem
`CardinalComponents.kt:194` declares `private val dataUriBitmapCache = LruCache<String, ImageBitmap>(64)`. Counting by entry count allows up to 64 bitmaps of `1024×1024` ARGB_8888 (~4 MB each = **up to ~256 MB RAM** outside Coil's memory budget), risking `OutOfMemoryError` on 3–4 GB RAM devices. Also, tapping "پاک کردن کش تصاویر و آواتارها" in Settings (`ProfileAndSettingsScreen.kt:514`) clears Coil caches but never evicts `dataUriBitmapCache`.

### Fix
1. **`app/src/main/java/com/example/ui/components/CardinalComponents.kt`**:
   - Replace `LruCache<String, ImageBitmap>(64)` with a byte-budgeted `LruCache` capped at **12 MB** (12,288 KB):
     ```kotlin
     private val dataUriBitmapCache =
       object : LruCache<String, ImageBitmap>(12 * 1024) {
         override fun sizeOf(key: String, value: ImageBitmap): Int {
           val kb = ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt()
           return kb.coerceAtLeast(1)
         }
       }

     fun clearDataUriBitmapCache() {
       dataUriBitmapCache.evictAll()
     }
     ```
2. **`app/src/main/java/com/example/ui/screens/ProfileAndSettingsScreen.kt`** (around line 514):
   - In the "پاک کردن کش تصاویر و آواتارها" click handler, also invoke `clearDataUriBitmapCache()`.

---

## 4. Eliminate Duplicate `LazyColumn` Key Crashes, `fullMembersBuffer!!` & SQLite >999 Crash

### Fixes
1. **Deduplicate `LazyColumn` items before keyed `items(...)` calls**:
   - `app/src/main/java/com/example/ui/components/CardinalV34Components.kt`:
     - `ScheduledMessagesSheet` (~line 354): `val uniqueItems = remember(items) { items.distinctBy { it.id } }` and pass `uniqueItems`.
     - `SeenBySheet` (~line 477): `val uniqueReaders = remember(readers) { readers.distinctBy { if (it.effectiveId > 0L) it.effectiveId else it.hashCode().toLong() } }` and use `itemsIndexed(uniqueReaders, key = { idx, r -> "${r.effectiveId}_$idx" })`.
   - `app/src/main/java/com/example/ui/screens/HomeScreen.kt`:
     - `UnifiedGlobalSearchList` (~lines 1865–1905): apply `.distinctBy { it.id }` to `gUsers`, `gGroups`, and `gChannels` (via `remember`).
   - `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`:
     - Apply `.distinctBy` to `state.contacts` (~line 2444), `pv.options` (`distinctBy { it.index }`, ~line 3245), and `filteredChats` (~line 5435).
2. **`app/src/main/java/com/example/ui/viewmodel/ChatInfoViewModel.kt`** (~line 100):
   - Remove the `!!` operator on mutable `fullMembersBuffer`:
     ```kotlin
     val buf = fullMembersBuffer
     hasMoreMembers = if (buf != null) buf.size > shown.size else cached.memberCount > shown.size
     ```
3. **`app/src/main/java/com/example/data/repository/CardinalRepository.kt`** (`refreshChannelLatestWindow`, ~lines 1120–1140):
   - Wrap `res.data.deletedMessageIds` deletion inside `withContext(Dispatchers.IO)` using `.distinct().chunked(500)` inside `db.withTransaction { ... }` AND remove those IDs from `memoryMessagesCache` (matching the safe pattern already used in `syncChatMessagesDelta` and `syncTick`).

---

## 5. Android Manifest, Deep Links, Session Cleanup, Notification ID Collision & Release Safety

### Fixes
1. **`app/src/main/AndroidManifest.xml`**:
   - Add `android:launchMode="singleTop"` to `<activity android:name=".MainActivity" ...>` so external deep links (`https://best-zone.ir/messenger/...`) reuse the existing activity via `onNewIntent` instead of spawning duplicate `MainActivity`/`NavHost` instances.
2. **`app/src/main/java/com/example/MainActivity.kt`**:
   - In `extractTargetFromIntent(intent: Intent?)` (~line 466): after capturing `val dataStr = intent.data?.toString()`, clear `intent.data = null` so rotating the device never re-triggers an old deep link.
   - In `LaunchedEffect(isAuthenticated)` (~line 118): when `!isAuthenticated`, stop `CardinalSyncService` and clear all status-bar notifications:
     ```kotlin
     if (!isAuthenticated) {
       runCatching { context.stopService(Intent(context, CardinalSyncService::class.java)) }
       CardinalNotificationHelper.cancelAllNotifications(context)
     }
     ```
     This guarantees clean teardown on normal logout, permanent account deletion (`ProfileAndSettingsScreen.kt:1299`), and HTTP 401 token expiration (`CardinalRepository.kt:188`).
3. **`app/src/main/java/com/example/util/CardinalNotificationHelper.kt`**:
   - Guard against `chatId.toInt()` colliding with `CardinalSyncService`'s `NOTIFICATION_ID_SYNC` (`91001`):
     ```kotlin
     private fun notificationIdForChat(chatId: Long): Int {
       val raw = chatId.toInt()
       return if (raw == 91001) 91002 else raw
     }
     ```
     Use `notificationIdForChat(chatId)` in both `showNewMessageNotification(...)` and `cancelChatNotification(...)`.
4. **`app/src/main/res/xml/backup_rules.xml` & `app/src/main/res/xml/data_extraction_rules.xml`**:
   - Exclude Room databases (`domain="database" path="."`) and DataStore preferences (`domain="file" path="datastore/"`) from Google Cloud Backup so stale auth tokens or half-synced caches are never restored onto a new device/reinstall.
5. **`app/proguard-rules.pro`**:
   - Add defensive keep rules so enabling `isMinifyEnabled = true` in future Release builds will never break Moshi/Retrofit/Room:
     ```proguard
     -keep class com.example.data.model.** { *; }
     -keepclassmembers class * {
         @com.squareup.moshi.Json <fields>;
     }
     -keep @com.squareup.moshi.JsonClass class * { *; }
     -keep class * extends com.squareup.moshi.JsonAdapter { *; }
     -keep interface com.example.data.remote.CardinalApiService { *; }
     ```

---

## 6. Persian/Arabic Digit Normalization for Phone Inputs + Better `AuthScreen` UX

### Problem
Users typing phone numbers with a Persian or Arabic keyboard (`۰۹۱۲۳۴۵۶۷۸۹`, `٠٩١٢...`) or pasting formatted numbers (`0912 345-6789`) get server validation errors because inputs are only `.trim()`med. Also, `AuthScreen` uses `remember` instead of `rememberSaveable` (rotating the screen wipes the form) and lacks IME `Next`/`Done` keyboard actions.

### Fixes
1. **`app/src/main/java/com/example/util/Formatters.kt`**:
   - Add two pure helpers:
     ```kotlin
     fun toEnglishDigits(input: String): String {
       val sb = StringBuilder(input.length)
       for (ch in input) {
         when (ch) {
           in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
           in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
           else -> sb.append(ch)
         }
       }
       return sb.toString()
     }

     fun normalizePhoneInput(input: String): String =
       toEnglishDigits(input).replace(Regex("[\\s\\-()\\u200C\\u200E\\u200F]+"), "").trim()
     ```
2. **`app/src/main/java/com/example/data/repository/CardinalRepository.kt`**:
   - Apply `Formatters.normalizePhoneInput(...)` to phone numbers in `login`, `register`, `changePhone`, `addContact` (when `request.phone != null`), and `startPrivateChat` (when `request.phone != null`).
3. **`app/src/main/java/com/example/ui/screens/AuthScreen.kt`**:
   - Change `phone`, `fullName`, `username`, `password`, `passwordVisible` from `remember` to `rememberSaveable`.
   - Set `imeAction = ImeAction.Next` on phone/fullName/username fields and `imeAction = ImeAction.Done` on the password field, with `keyboardActions = KeyboardActions(onDone = { ... })` that triggers login/register when valid and not loading.
   - In `AuthViewModel.setMode(registerMode: Boolean)`, if `state.registrationStatus == null`, re-trigger `loadServerStatus()` so users who opened the app offline get updated registration status once online.

---

## 7. Fix Remaining `ChatDetailScreen.kt` & `HomeScreen.kt` Bugs

### Fixes — `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`
1. **Stale `displayedMessages` in `ChatBottomFloatingBadges.onJumpToMessage` (~lines 2150–2185 & ~line 3331)**:
   - Inside `onJumpToMessage`, replace `displayedMessages.indexOfFirst { it.id == foundId }` with `latestDisplayedMessages.indexOfFirst { it.id == foundId }` (using the existing `latestDisplayedMessages` `rememberUpdatedState`!).
   - Remove the unused `displayedMessages` parameter from `ChatBottomFloatingBadges` so it stops recomposing on every message list change.
2. **Stale `isSupportBot` capture in `bubbleActions` (~line 1876)**:
   - Add `val latestIsSupportBot by rememberUpdatedState(isSupportBot)` right next to `latestIsPreview`, and use `!latestIsSupportBot` inside `bubbleActions.onSwipeReply`.
3. **Reference-counted `FLAG_SECURE` (~lines 299–309)**:
   - Add a `private var secureChatWindowRefCount = 0` top-level counter (Main thread only, inside `DisposableEffect`) so navigating directly from one `protectContent == true` chat to another `protectContent == true` chat never allows the first chat's `onDispose` to clear `FLAG_SECURE` while the second protected chat is still visible:
     ```kotlin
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
     ```

### Fixes — `app/src/main/java/com/example/ui/screens/HomeScreen.kt`
1. **Drawer Back Button (~line 177)**:
   - Add `BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }` so pressing Back closes the open Navigation Drawer instead of exiting the app.
2. **Hoist `localRowActions` out of `items(localChats)` loop (~line 1843)**:
   - Move `val localRowActions = remember(onOpenChat) { ... }` above `LazyColumn` in `UnifiedGlobalSearchList` instead of allocating a `remember` slot per chat item.

---

## 8. Polish Settings & Dialog Edge Cases

### Fixes
1. **`app/src/main/java/com/example/ui/screens/ProfileAndSettingsScreen.kt`**:
   - **Auto-delete row (~lines 775–800):** Remove the misleading clickable-looking `KeyboardArrowRight` chevron icon (since `inactive_delete_days` is currently read-only server policy, not a clickable sub-screen) and show a clean pill badge `${Formatters.formatInt(purgeDays)} روز` instead.
   - **Active sessions loading/error state (~lines 73–102 & ~893):** Track `isLoadingSessions` (`Boolean`) and `sessionsError` (`String?`) inside `refreshExtra()`. In the sessions card:
     - While `isLoadingSessions && sessions.isEmpty()`, show `"در حال بارگذاری نشست‌ها..."`.
     - If `sessionsError != null && sessions.isEmpty()`, show the error + a `"تلاش مجدد"` `TextButton(onClick = { refreshExtra() })`.
     - If `!isLoadingSessions && sessions.isEmpty()`, show `"نشست فعالی ثبت نشده است."`.
   - **6 Privacy selectors (~lines 815–860):** Inspect the `ApiResult` returned by `repo.updateMe(...)`; on `ApiResult.Error`, set `statusMessage = res.message`, and on `ApiResult.Success`, set `statusMessage = "تنظیم حریم خصوصی ذخیره شد."` and call `refreshExtra()`.
   - **Edit profile dialog (~line 1075):** Key `remember(me.id, showEditProfileDialog)` on the form state variables so reopened dialogs always reflect fresh server data.
2. **`app/src/main/java/com/example/ui/screens/ContactsScreen.kt`** (~line 364):
   - Key `var customName by remember(targetEdit.id) { mutableStateOf(targetEdit.customName ?: targetEdit.fullName) }`.
3. **`app/src/main/java/com/example/ui/components/CardinalV34Components.kt`** (`ScheduleTimePickerDialog`, ~line 398):
   - Store relative offsets (`10L * 60_000L`, `30L * 60_000L`, `60L * 60_000L`, `3L * 60 * 60_000L`, `24L * 60 * 60_000L`) and format `Date(System.currentTimeMillis() + offsetMs)` **at click time** instead of dialog-open time so delayed taps always schedule accurately.

---

## Verification Checklist (Run Before Committing)
1. `./gradlew assembleDebug testDebugUnitTest` — **0 errors, all unit tests green**.
2. Keyboard animation smoothness in `ChatDetailScreen`: open/close IME rapidly and switch IME ↔ Emoji tray → zero frame drops, zero double-padding, zero floating gap.
3. Offline/Weak-network test: toggle Airplane Mode ON for 30s → observe backoff slowing requests instead of hammering every 2.5s; toggle Airplane Mode OFF → messages sync within ~1s via `ConnectivityManager.NetworkCallback`.
4. Login/Register/Add Contact using Persian digits (`۰۹۱۲۳۴۵۶۷۸۹`) and spaces → succeeds cleanly; rotating screen on `AuthScreen` preserves form inputs; pressing IME Done on password submits form.
5. Deep Link test: open a `https://best-zone.ir/messenger/#@...` link externally while app is running → reuses single `MainActivity`, and rotating screen afterwards does not re-open the link.
6. Protected chat navigation (`protectContent = true` → another `protectContent = true`) → `FLAG_SECURE` stays active without flicker or premature clearing.
7. `@` mention / `❤️` reaction floating badge jump to an older unloaded message → scrolls and highlights the exact target message.
8. Settings screen offline → Sessions shows retry button instead of infinite "در حال بارگذاری نشست‌ها..."; privacy errors show feedback banner; "پاک کردن کش تصاویر" also clears `dataUriBitmapCache`.
