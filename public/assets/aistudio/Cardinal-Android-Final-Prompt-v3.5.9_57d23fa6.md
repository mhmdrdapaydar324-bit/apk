# Cardinal Android v3.5.9 — Ultra-Smooth 60/120fps Scroll + POCO X3 / MIUI Install Compatibility Prompt

**Baseline Commit:** `d6477ce` (`https://github.com/mhmdrdapaydar324-bit/apk`)  
**Two Verified Production Goals Combined in One Clean Release:**
1. **Eliminate Chat Scroll Lag & Home Tab-Switch Freezes** (proven via `XRecorder_20261221_01.mp4`: ~550ms hitches scrolling plain messages in «گروه کاردینال» + 12 consecutive 314–400ms freezes switching Home tabs).
2. **Fix Installation Failures on POCO X3 / POCO X3 NFC / POCO X3 Pro (Android 10–12 / MIUI 12–13)** and ensure smooth installation across all Xiaomi/Redmi/Samsung/Android 7–16 devices.

**Strict Rule:** Preserve all existing features, badges, RTL layout, themes, v3.5.6–v3.5.8 fixes, and **do NOT remove or modify `signingConfigs` or their assignments in `app/build.gradle.kts`** (required by AI Studio).

---

## PART A — ELIMINATE CHAT SCROLL LAG & HOME TAB FREEZES

### 1. Fix the #1 Group-Chat Scroll Killer: Broken `isPlainText` Fast Path (`CardinalComponents.kt`)
* **Root Cause:** In `ChatDetailScreen.kt:1867`, `hoistedHighlightUsername` is set to the logged-in user's `username` for every group chat (always non-null). Inside `RichTextParagraph` (`CardinalComponents.kt:1718`), `isPlainText` checks `cleanHighlightUser == null && !hasPotentialRichTokens(text)` — making `isPlainText` **`false` for 100% of group messages**, even 1-word messages like «اوک», «چی», «.». Every plain message in a group was executing the 300-char `RICH_TOKEN_REGEX`, building an `AnnotatedString`, allocating 8× `rememberUpdatedState`, and spawning a live `Modifier.pointerInput` coroutine!
* **Fix (`app/src/main/java/com/example/ui/components/CardinalComponents.kt`):**
  A `@username` highlight can only exist if `text` contains `'@'`, which `hasPotentialRichTokens(text)` already checks. Replace line ~1718 with:
  ```kotlin
  val isPlainText = remember(text) { !hasPotentialRichTokens(text) }
  ```
  This immediately restores the lightweight plain `Text(text)` fast path for ~95% of messages in group chats.

---

### 2. O(1) Fail-Fast Guards in `GlassButtonParser` & `extractInviteCodesFromBody`
* **Root Cause:** In groups (`allowGlassMessages = true` by default), every single plain message runs `GlassButtonParser.parse(raw)` (which runs regex + `.lines().map().joinToString()` + **compiles a new `Regex("\n{3,}")` on every call**) and `extractInviteCodesFromBody(body)` (which runs `INVITE_CODE_REGEX.findAll` on every message).
* **Fix:**
  1. **`app/src/main/java/com/example/util/Formatters.kt`** (`GlassButtonParser`):
     - Hoist `private val MULTI_NEWLINE_REGEX = Regex("\n{3,}")` as a `private val` property.
     - At the top of `parse(raw: String)`:
       ```kotlin
       if (!raw.contains("](")) return ParsedGlassBody(cleanText = raw, buttons = emptyList())
       ```
     - At the top of `formatPreview(raw: String)`: fail-fast when `!raw.contains("](")`.
  2. **`app/src/main/java/com/example/ui/components/CardinalComponents.kt`**:
     - At the top of `extractInviteCodesFromBody(body: String)`:
       ```kotlin
       if (!body.contains("join=", ignoreCase = true)) return emptyList()
       ```

---

### 3. Eliminate Mid-Scroll Full-Screen Recompositions & Per-Frame Allocations (`ChatDetailScreen.kt`)
* **Root Cause:**
  - `userHasScrolledAway` (`:524`), `shouldLoadOlder` (`:488`), `shouldLoadNewer` (`:503`), `isNearBottom` (`:516`), and `showScrollToBottom` (`:519`) are read at the top level of `ChatDetailScreen` via `by` delegates — forcing the entire 2000-line screen to recompose mid-fling whenever the user crosses index 0→1 or 2→3.
  - Three `snapshotFlow { listState.layoutInfo.visibleItemsInfo.mapNotNull { ... } }` collectors (`:1767`, `:3390`, `:3408`) fire on **every scroll frame (60–120×/sec)**, allocating `List`/`Set` objects per frame and triggering Room writes + ViewModel emissions **while actively scrolling**.
* **Fix (`app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`):**
  1. Replace `var userHasScrolledAway by remember(chatId) { mutableStateOf(false) }` with a plain non-state holder:
     ```kotlin
     private class MutableBooleanRef(var value: Boolean = false)
     ```
     `val userHasScrolledAwayRef = remember(chatId) { MutableBooleanRef(false) }` (zero recompositions on scroll start/stop).
  2. Keep `shouldLoadOlderState`, `shouldLoadNewerState`, `isNearBottomState`, and `showScrollToBottomState` as **`State<Boolean>` objects (NOT `by` delegated in `ChatDetailScreen`'s body)**. Observe `shouldLoadOlderState`, `shouldLoadNewerState`, and `isNearBottomState` inside `LaunchedEffect(chatId)` via `snapshotFlow { ... }.distinctUntilChanged().collect { ... }` so state flips never recompose `ChatDetailScreen`.
  3. Pass `showScrollToBottomState: State<Boolean>` into `ChatBottomFloatingBadges` and read `.value` **only inside `ChatBottomFloatingBadges`**.
  4. Guard all three `visibleItemsInfo` `snapshotFlow` collectors (`:1767`, `:3389`, `:3407`) so they **do zero allocations and zero Room/ViewModel work while `listState.isScrollInProgress == true`**:
     ```kotlin
     snapshotFlow {
       if (listState.isScrollInProgress) return@snapshotFlow null
       val items = listState.layoutInfo.visibleItemsInfo
       var maxVisibleId = 0L
       var firstIdx = Int.MAX_VALUE
       for (i in 0 until items.size) {
         val item = items[i]
         if (i == 0) firstIdx = item.index
         val id = item.key as? Long
         if (id != null && id > maxVisibleId) maxVisibleId = id
       }
       if (firstIdx == Int.MAX_VALUE) firstIdx = listState.firstVisibleItemIndex
       maxVisibleId to firstIdx
     }
       .filterNotNull()
       .distinctUntilChanged()
       .collectLatest { (maxVisibleId, firstIdx) -> ... }
     ```
     Apply the same `if (listState.isScrollInProgress) return@snapshotFlow null` guard inside `ChatBottomFloatingBadges`'s mention/reaction collectors (`:3389`, `:3407`).

---

### 4. Lightweight `MessageBubbleItem` & True `LazyColumn` Slot Recycling (`ChatDetailScreen.kt`)
* **Fix (`app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`):**
  1. Pass `ChatDetailScreen`'s existing `scope: CoroutineScope` into `MessageBubbleItem` and **remove `val coroutineScope = rememberCoroutineScope()`** from inside `MessageBubbleItem` (~line 3716).
  2. Remove the 20 un-remembered wrapper lambdas (~lines 3718–3737); call `@Stable actions.onXxx(...)` directly or remember only what child composables need keyed on `(actions, message.id)`.
  3. Replace `Modifier.graphicsLayer { translationX = swipeOffsetPx }` (~line 3972) with **`Modifier.offset { IntOffset(swipeOffsetPx.roundToInt(), 0) }`** (eliminates an extra hardware GraphicsLayer/RenderNode on every single bubble while staying placement-only!).
  4. Make Swipe-to-Reply `pointerInput` **recycle-friendly**:
     - Use `val latestOnSwipeReply by rememberUpdatedState { actions.onSwipeReply(message) }`.
     - Key `pointerInput(allowSwipeReply)` (NOT `message.id`) so recycled `LazyColumn` slots reuse their gesture coroutine instead of cancelling & relaunching coroutines on every scrolled message. Reset `swipeOffsetPx = 0f` and cancel `swipeResetJob` cleanly when `message.id` changes.
  5. Upgrade `LazyColumn`'s `contentType` (~line 2038) to a compact structural `Int` bitmask so outgoing/incoming/reply/day-header slots recycle matching subtrees:
     ```kotlin
     contentType = { index, msg ->
       val base = when (msg.messageType) {
         "system" -> 0
         "poll" -> 1
         "contact" -> 2
         "deleted" -> 3
         else -> if (msg.media != null) 4 else 5
       }
       val mineBit = if (msg.isMine && chat?.type != "channel") 8 else 0
       val replyBit = if (msg.replyTo != null) 16 else 0
       val dayBit = if (dayHeadersByIndex.getOrElse(index) { "" }.isNotEmpty()) 32 else 0
       base or mineBit or replyBit or dayBit
     }
     ```
  6. Memoize `val formattedTime = remember(message.createdAt) { Formatters.formatMessageTime(message.createdAt) }` inside `MessageBubbleItem`.

---

### 5. Optimize `CardinalAvatar`, Verified Badges & `ChatWallpaperBackground` GPU Cost
1. **`app/src/main/java/com/example/ui/components/CardinalComponents.kt`**:
   - **Skip `produceState` coroutine for normal HTTP avatars** (~line 336):
     ```kotlin
     val dataBitmap =
       if (resolvedUrl != null && resolvedUrl.startsWith("data:image/", ignoreCase = true)) {
         rememberDataUriImageBitmap(resolvedUrl)
       } else {
         null
       }
     ```
   - Remove redundant nested `.clip(CircleShape)` calls inside `CardinalAvatarInner` (~lines 479, 513, 535); clip once on the container `Box`.
   - **Bitmap-cache `OfficialBlueBadge` & `PremiumYellowBadge`** (~lines 123–190): render each 16-vertex star badge once per `(isGold, sizePx)` into an offscreen `ImageBitmap` cached in a small `LruCache<Long, ImageBitmap>(16)` and draw via `onDrawBehind { drawImage(cachedBitmap) }`. Eliminates repeated `cos`/`sin`/Path/gradient rasterization across 10–25 simultaneous badges.
2. **`app/src/main/java/com/example/ui/theme/ChatThemesAndWallpapers.kt`**:
   - Remove the empty `.graphicsLayer {}` on `ChatWallpaperBackground`'s outer `Box` (~line 197).
   - Cache patterned wallpapers (`"doodle"`, `"aurora"`, `"nebula"`, `"sakura"`, etc.) into a small `LruCache<String, ImageBitmap>(2)` keyed by `"${spec.key}|$isDark|$w|$h"` inside `drawWithCache` and render with a single `drawImage(cachedBitmap)` in `onDrawBehind` (replaces hundreds of per-frame vector paths with 1 GPU texture blit).

---

### 6. Fix the 350–400ms Home Tab-Switch Freeze (`HomeScreen.kt`)
* **Root Cause (seen at `t = 9.02s–13.41s` in user video):** `HorizontalPager` has `beyondViewportPageCount = 0` (`HomeScreen.kt:998`), `SponsoredAdBanner` (with `AsyncImage` + `LaunchedEffect`) is duplicated inside every pager page, and reading `pagerState.currentPage` in `HomeScreen`'s root recomposes the entire Drawer + Scaffold + Pager on every tab switch.
* **Fix (`app/src/main/java/com/example/ui/screens/HomeScreen.kt`):**
  1. Change **`beyondViewportPageCount = 0` → `beyondViewportPageCount = 1`** on `HorizontalPager` (~line 998) so adjacent tabs are pre-composed for 0ms transitions.
  2. Hoist **`SponsoredAdBanner`** **once** right above `HorizontalPager` (shown when `activeAd != null && !uiMeta.showArchived && !isSearchOpen`, with one `LaunchedEffect(activeAd.id) { viewModel.trackAdView(activeAd.id) }`) instead of duplicating it inside every tab page.
  3. Extract the horizontal filter tab strip (~lines 782–845) into a standalone `@Composable private fun HomeFilterTabsBar(...)` that reads `pagerState.currentPage` locally so tab selection never recomposes `HomeScreen`'s outer `ModalNavigationDrawer` / `Scaffold`.

---

## PART B — FIX POCO X3 / MIUI (ANDROID 10–12) INSTALLATION FAILURES & ENABLE R8 PERFORMANCE

### Root Causes Analyzed on POCO X3 / POCO X3 NFC / POCO X3 Pro (Android 10 / 11 / 12 — MIUI 12 / 12.5 / 13)
1. **`targetSdk = 37` (Bleeding-Edge Future API 37) in `app/build.gradle.kts:15`:** While `compileSdk = 37` is required by Compose BOM `2026.06.01`, setting **`targetSdk = 37`** triggers strict newer package/FGS/manifest behaviors and causes compatibility friction with older MIUI 12/12.5/13 PackageInstallers on Android 10–12 devices like POCO X3. Lowering **`targetSdk = 35`** (while keeping `compileSdk` at `37`) maintains full Google Play 2026 compliance while maximizing install compatibility on Android 7–12 (POCO X3) and Android 13–16 alike.
2. **Stuck `versionCode = 1` / `versionName = "1.0"` in `app/build.gradle.kts:16-17`:** Shipping every update with `versionCode = 1` causes MIUI's PackageInstaller to reject updates or fail with generic *"App not installed"* whenever an older build (or a leftover copy in MIUI Dual Apps / Second Space) exists.
3. **`isMinifyEnabled = false` in `buildTypes.release` (`app/build.gradle.kts:42`):** Besides making Jetpack Compose scroll **2–4× slower**, unminified builds generate oversized multi-DEX APKs that are slower to verify/install under MIUI's strict security scanner and low-storage checks.
4. **Android 12 (`API 31`, POCO X3's latest official OS) Strict `android:exported` & Manifest Checks + Universal APK Integrity:**
   - Android 12 strictly rejects any APK whose merged manifest has an `<activity>`, `<service>`, or `<receiver>` with an `<intent-filter>` lacking explicit `android:exported` (`INSTALL_PARSE_FAILED_MANIFEST_MALFORMED`).
   - MIUI 12/13 also rejects Split APKs / AABs renamed to APK, `testOnly="true"` debug APKs, or APKs missing APK Signature Scheme v2 (`targetSdk >= 30` requires v2 signing + 4-byte aligned uncompressed `resources.arsc`, which AGP produces automatically on `assembleRelease`).

### 7. Build, Packaging & Manifest Fixes (`app/build.gradle.kts`, `app/proguard-rules.pro`, `AndroidManifest.xml`)
1. **`app/build.gradle.kts`** (**DO NOT modify `signingConfigs` or `signingConfig = ...` assignments**):
   - Keep `compileSdk { version = release(37) { minorApiLevel = 0 } }` (required by Compose BOM 2026.06.01).
   - Change `targetSdk = 37` → **`targetSdk = 35`**.
   - Bump **`versionCode = 359`** and **`versionName = "3.5.9"`** (increment `versionCode` on every future release!).
   - In `buildTypes.release`:
     - Enable **`isMinifyEnabled = true`** and **`isShrinkResources = true`** (2–4× faster Compose scroll + much smaller APK for reliable MIUI installation!).
   - Ensure **no ABI splits** are enabled so `assembleRelease` produces a single **universal monolithic APK** compatible with all `arm64-v8a` (POCO X3) and `armeabi-v7a` devices.
   - Add explicit packaging safety block inside `android { ... }` so native libs (if any from dependencies) and resources stay aligned cleanly for Android 10–16:
     ```kotlin
     packaging {
       resources {
         excludes += listOf(
           "META-INF/LICENSE*",
           "META-INF/NOTICE*",
           "META-INF/*.kotlin_module",
         )
       }
     }
     ```
2. **`app/proguard-rules.pro`**:
   Add complete keep rules covering Moshi, Retrofit, OkHttp, Room, Coil, DataStore, and Kotlin Coroutines so R8 Release builds run with zero missing-class crashes:
   ```proguard
   # Cardinal Models & Moshi
   -keep class com.example.data.model.** { *; }
   -keepclassmembers class * {
       @com.squareup.moshi.Json <fields>;
   }
   -keep @com.squareup.moshi.JsonClass class * { *; }
   -keep class * extends com.squareup.moshi.JsonAdapter { *; }
   -keepclasseswithmembers class * {
       @com.squareup.moshi.FromJson <methods>;
       @com.squareup.moshi.ToJson <methods>;
   }

   # Retrofit & OkHttp
   -keep interface com.example.data.remote.CardinalApiService { *; }
   -keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
   -dontwarn okhttp3.**
   -dontwarn okio.**
   -dontwarn retrofit2.**

   # Room Entities & DAOs
   -keep class com.example.data.local.** { *; }
   -keep class * extends androidx.room.RoomDatabase
   -keep @androidx.room.Entity class * { *; }
   -dontwarn androidx.room.paging.**

   # Kotlin Coroutines
   -keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
   -keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
   -keepclassmembers class kotlinx.coroutines.** {
       volatile <fields>;
   }
   ```
3. **`app/src/main/AndroidManifest.xml`**:
   - Keep `android:exported="true"` on `MainActivity` and `android:exported="false"` on `CardinalSyncService`.
   - After building `assembleRelease`, inspect `app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml` to verify:
     1. Every `<activity>`, `<service>`, `<receiver>`, and `<provider>` with an `<intent-filter>` declares an explicit `android:exported` attribute (required by Android 12 on POCO X3).
     2. `android:testOnly="true"` is **NOT** present in the release manifest.
   - Move `app/src/main/res/drawable/cardinal_icon_fg_1797603676319.jpg` (`1024×1024`) to `app/src/main/res/drawable-nodpi/cardinal_icon_fg_1797603676319.jpg` (optional hygiene so MIUI Launcher doesn't upscale it across dpi buckets).

---

## PART C — CLEANUP FROM v3.5.8 REVIEW

### 8. `MainActivity.kt` Cold-Start Notification Fix + Repo Hygiene
1. **`app/src/main/java/com/example/MainActivity.kt`** (~lines 118–131):
   Change `LaunchedEffect(isAuthenticated)` to `LaunchedEffect(authState)` using `when (authState)`:
   - `is AuthSessionState.Authenticated` → request `POST_NOTIFICATIONS` on Android 13+ if needed.
   - `AuthSessionState.Unauthenticated` → stop `CardinalSyncService` and call `CardinalNotificationHelper.cancelAllNotifications(context)`.
   - `AuthSessionState.Loading` → `Unit` (prevents wiping unread notifications of other chats during cold start!).
2. Remove the accidentally committed prompt file `Cardinal-Android-Stability-Prompt-v3.5.8_b3715d4d.md` from the repository root if still present.

---

## PART D — VERIFICATION & POCO X3 USER INSTALL CHECKLIST

### Developer Build Verification (Run Before Sharing APK)
1. `./gradlew assembleDebug testDebugUnitTest` — **0 errors, all unit tests pass**.
2. `./gradlew assembleRelease` — **succeeds cleanly with R8 (`isMinifyEnabled = true`, `isShrinkResources = true`)**.
3. Verify the generated Release APK (`app/build/outputs/apk/release/app-release.apk`):
   - Confirm it is a **Release APK** (never distribute a Debug APK or an `.aab` file to users!).
   - Confirm signature schemes include **v2** (and v1 if enabled): `apksigner verify --verbose --print-certs app-release.apk`.
   - Confirm merged release manifest has **no `android:testOnly="true"`** and every component has explicit `android:exported`.
4. Runtime tests:
   - Scroll fast in a busy group chat (50+ messages, VIP gold/blue borders, avatars, replies): smooth 60fps, zero 300ms+ hitches.
   - Rapidly tap/swipe across Home tabs (**همه / خصوصی / گروه‌ها / کانال‌ها / خوانده‌نشده**): 0ms freeze, single shared ad banner above pager.
   - Verify `@mentions`, `#hashtags`, links, spoilers, `[Label](https://...)` glass buttons, `#join=` invites, swipe-to-reply, double-tap quick-react, and read receipts all work identically.

### User-Side Checklist Specifically for POCO X3 / MIUI (If an Old Copy Was Previously Installed)
Because MIUI 12/13 on POCO X3 displays a generic *"App not installed"* dialog for device-side blocks, advise affected POCO X3 users to check these 3 items if the fresh Release APK still fails to install:
1. **Uninstall any older Cardinal version completely** (including inside **Dual Apps / Second Space** if enabled), because switching from a Debug APK to a Release APK changes the signing certificate (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
2. **Temporarily allow installation from the source app** (File Manager / Telegram / Chrome → *"Install unknown apps"*) and if **Google Play Protect** or **MIUI Security Scanner** interrupts with a warning, choose *"Install anyway"* (or pause Play Protect scan once during install, then re-enable it).
3. If MIUI 12/13 PackageInstaller still silently aborts with no reason, install directly from the built-in **MIUI File Manager** (not directly inside a messaging app), or temporarily toggle off **MIUI Optimization** in Developer Options during install and turn it back on right after.
