# Cardinal Android — v4.3.0 Implementation Prompt (Target Commit: `f87db6b` / `v4.2.0`)

You are an expert Android (Kotlin + Jetpack Compose + MediaStore + Room + Coil + OkHttp + Moshi) engineer working on the **Cardinal Messenger** Android repository (`https://github.com/mhmdrdapaydar324-bit/apk`, base commit `f87db6b`, currently `versionCode = 420`, `versionName = "4.2.0"`).

Your mission is to deliver **v4.3.0** (`versionCode = 430`, `versionName = "4.3.0"`) solving **three specific issues** diagnosed directly against commit `f87db6b` and the live Cardinal PHP backend (`GifController.php`), **without introducing regressions** to WebRTC calls, ExoPlayer video streaming/downloading, Room offline cache, themes, badges, or RTL Persian UI.

---

## Global Rules & Build Requirements

1. **Bump version** in `app/build.gradle.kts`:
   - `versionCode = 430`
   - `versionName = "4.3.0"`
2. **Preserve all existing functionality** (WebRTC `SurfaceViewRenderer` calls, Fit/Fill toggle, HTTP/1.1 + IPv4-first slow video streaming & `.part` resume downloading, Custom Tabs, swipe-reply, swipe-back, existing `testTag(...)` strings).
3. **Compile & verify before finishing**: run `./gradlew :app:compileDebugKotlin` (and `:app:testDebugUnitTest` if unit tests exist) and fix every Kotlin error or warning caused by your changes.

---

## ISSUE 1 — Fix Attach Sheet (سنجاق / ارسال رسانه) Gallery Sorting: Strict Newest-First (Fresh Screenshots Always at the Very Top)

### Root Causes Confirmed in `f87db6b`
1. **`DeviceMediaLoader.kt` (`lines 131–225`, `260–345`) — Broken SQLite `DATE_ADDED DESC LIMIT 91` Ordering**:
   - The query sorts in SQLite solely by `MediaStore.Images.Media.DATE_ADDED DESC` with `LIMIT 91` **before** Kotlin's `normalizeEpochSec(...)` runs.
   - On real Android phones (Samsung OneUI, Xiaomi MIUI/HyperOS, Honor, Pixel), downloaded/WhatsApp/Telegram/restored photos often carry **corrupt millisecond-scale `DATE_ADDED` values (13 digits, e.g. `1730000000000`) or future timestamps**. SQLite puts those corrupt rows ahead of all valid 10-digit second timestamps — pushing a freshly taken screenshot completely out of the top rows (or out of the first `LIMIT 91` page altogether!).
2. **`DeviceMediaLoader.kt` (`line 218`) — Ignoring `DATE_MODIFIED` and `DATE_TAKEN`**:
   - Line `218` only uses `dateAdded` unless it is `<= 0`. On many Android 10–15 OEMs, screenshots and newly saved/edited photos finalize from `IS_PENDING = 1 -> 0` by updating `DATE_MODIFIED` (and/or `DATE_TAKEN`), while `DATE_ADDED` can lag behind.
3. **`DeviceMediaLoader.kt` (`lines 207–211`, `322–340`) — Offset Drift from Skipping `size <= 0` / `isPending` in Kotlin**:
   - Skipping invalid rows in Kotlin while incrementing `count++` and advancing `nextImageOffset = imageOffset + imgIdx` causes pagination offset drift and missed rows.
4. **`TelegramAttachSheet.kt` (`lines 150–175`) — No Live Refresh on New Media / Resume**:
   - If the user takes a screenshot while the chat/sheet is open or returns from another app/camera, the sheet does not re-query MediaStore via a `ContentObserver` / `ON_RESUME` hook and does not scroll back to index `0` on fresh loads.

### Required Fixes for Issue 1

#### 1.1 Rewrite `DeviceMediaLoader.loadVisualMediaPage` (`DeviceMediaLoader.kt`) to Guarantee Strict Newest-First Ordering
1. **Add `mediaStoreId: Long` to `DeviceVisualMediaItem`** (the raw positive `MediaStore._ID`, while keeping `id: Long` unique across images/videos as positive for images and `-rawId - 1L` for videos for `LazyVerticalGrid` keys).
2. **Add a rock-solid timestamp normalizer**:
   ```kotlin
   private fun computeEffectiveTimestampSec(
     dateAddedRaw: Long,
     dateModifiedRaw: Long,
     dateTakenRaw: Long,
     nowSec: Long,
   ): Long {
     val maxValidSec = nowSec + 3_600L // allow up to +1h clock skew; reject corrupt future dates
     fun cleanSec(raw: Long): Long {
       if (raw <= 0L) return 0L
       val sec = if (raw > 100_000_000_000L) raw / 1000L else raw
       return if (sec in 1L..maxValidSec) sec else 0L
     }
     val added = cleanSec(dateAddedRaw)
     val modified = cleanSec(dateModifiedRaw)
     val taken = cleanSec(if (dateTakenRaw > 100_000_000_000L) dateTakenRaw / 1000L else dateTakenRaw)
     val primary = maxOf(added, modified)
     return if (primary > 0L) primary else taken
   }
   ```
   - Notice: if a corrupted file has a year-2099 timestamp, its effective timestamp becomes `0L` so it can **never** sit above a fresh screenshot taken today!
3. **Move `SIZE > 0` and `IS_PENDING = 0` into SQLite `SELECTION`**:
   - Build a clean base selection:
     - API 29+: `"${MediaStore.MediaColumns.SIZE} > 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"`
     - API < 29: `"${MediaStore.MediaColumns.SIZE} > 0"`
   - Pass `QUERY_ARG_SQL_SELECTION` and `QUERY_ARG_SQL_SELECTION_ARGS` in `Bundle` on Android 11+ (API 30+), and standard `selection` / `selectionArgs` on API < 30.
   - Include `DATE_ADDED`, `DATE_MODIFIED`, and `DATE_TAKEN` (guarded cleanly with `cursor.getColumnIndex(...) >= 0`) in both image and video projections.
4. **Corrupt-Timestamp-Proof 3-Query Union on Page 0 (`imageOffset == 0 && videoOffset == 0`)**:
   - On page 0, for **both** Images and Videos, run 3 fast indexed `LIMIT`-bounded queries and merge/deduplicate by `item.id` in a `LinkedHashMap<Long, DeviceVisualMediaItem>`:
     1. **Highest `_ID` query (`ORDER BY _ID DESC`, `LIMIT 120`)**: Because MediaStore `_ID` is strictly auto-incrementing, **every freshly taken screenshot, camera photo, or newly saved video is 100% guaranteed to appear in this query**, even if the phone has thousands of old files with corrupt millisecond/future timestamps!
     2. **Valid `DATE_MODIFIED DESC` query** (`SELECTION`: base + `" AND ${MediaStore.MediaColumns.DATE_MODIFIED} <= ?"` with `nowSec + 86_400L`, `LIMIT pageSize + 1`).
     3. **Valid `DATE_ADDED DESC` query** (`SELECTION`: base + `" AND ${MediaStore.MediaColumns.DATE_ADDED} <= ?"` with `nowSec + 86_400L`, `LIMIT pageSize + 1`).
   - Also keep a fallback query (unfiltered by upper date bound, ordered by `_ID DESC`) only if the union is smaller than `pageSize` so legitimate old/weird-clock devices still load all media.
   - Sort the combined image+video list strictly by:
     ```kotlin
     compareByDescending<DeviceVisualMediaItem> { it.dateAddedSec }
       .thenByDescending { it.mediaStoreId }
     ```
   - Emit the top `pageSize` items for page 0, and compute `nextImageOffset` / `nextVideoOffset` / `hasMore` cleanly from the valid-date-ordered cursor counts (and store cursor progression cleanly so loading page 1, 2, ... appends older items without ever re-sorting corrupt timestamps above page 0!).
5. **Fix Subsequent Pages (`offset > 0`)**:
   - Query images and videos ordered by `DATE_MODIFIED DESC, DATE_ADDED DESC, _ID DESC` with base selection (`SIZE > 0 AND IS_PENDING = 0`), normalize timestamps with `computeEffectiveTimestampSec`, and merge by `dateAddedSec DESC, mediaStoreId DESC`.

#### 1.2 Live Refresh & Scroll-to-Top in `TelegramAttachSheet.kt`
- Add a `var galleryRefreshNonce by remember { mutableIntStateOf(0) }` inside `TelegramStyleAttachSheet`.
- Register a lightweight `ContentObserver` (via `DisposableEffect(hasVisualPerm, activeTab)`) on both `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` and `MediaStore.Video.Media.EXTERNAL_CONTENT_URI` (`notifyForDescendants = true`) when `activeTab == AttachTab.GALLERY && hasVisualPerm`:
  - Debounce changes by `300ms` before incrementing `galleryRefreshNonce` so burst writes don't spam queries.
- Also observe `LocalLifecycleOwner.current` (`Lifecycle.Event.ON_RESUME`) while the sheet is open to re-check permissions (`hasVisualPerm`, `hasLimitedVisual`) and increment `galleryRefreshNonce`.
- Key the initial-load `LaunchedEffect(hasVisualPerm, activeTab, galleryRefreshNonce)` so opening or refreshing always fetches fresh page 0, and scroll `galleryGridState.scrollToItem(0)` on the initial load (when `galleryRefreshNonce == 0`).
- On pagination append (`TelegramAttachSheet.kt:190–200`): do **NOT** resort items above already-visible top rows in a way that jumps the user's scroll position; simply append `fresh` items (already sorted newest→oldest) or merge cleanly.
- If `hasLimitedVisual` is `true` (Android 14+ partial access), make the banner clearly explain: `"دسترسی محدود فعال است؛ برای نمایش اسکرین‌شات‌ها و عکس‌های جدید دسترسی را به‌روز کنید"` and offer a button to re-trigger permission/picker.

---

## ISSUE 2 — Deep Optimization for Ultra-Low-End Android Phones (1–3 GB RAM, Weak Quad-Core CPU, Slow GPU/eMMC, Android 7–11)

### Root Causes & Remaining Bottlenecks Audited in `f87db6b`
1. **Broken Lazy Initialization of `CardinalCallManager` + Root `MainActivity` Recomposition (`MainActivity.kt:103, 529`)**:
   - `CardinalApplication.kt:96` carefully made `callManager` lazy so WebRTC/call plumbing is never created unless needed — **but `MainActivity.onCreate()` line `103` eagerly reads `val callManager = app.callManager` on cold start!**
   - Furthermore, `MainActivity.kt:529` collects `callManager.state.collectAsStateWithLifecycle()` directly inside the root `setContent` scope alongside `NavHost`, causing root recomposition overhead every second during calls.
2. **Startup CPU/IO/RAM Spike in `prewarmTopChats` & Duplicate JSON Strings in RAM (`CardinalRepository.kt:52–54, 131–145`)**:
   - `parsedMessageCache` stores `Pair<String, MessageDto>` for up to `1600` messages — retaining **1,600 raw JSON Strings AND 1,600 parsed `MessageDto` objects simultaneously in Heap** (doubling RAM usage and triggering frequent GC pauses on 1–2 GB RAM phones!).
   - `memoryMessagesCache` holds `24` chats × `60` messages (`1,440` objects) unconditionally.
   - `MainViewModel.kt:763` invokes `repo.prewarmTopChats(userId, topIds)` right on startup, executing **24 SQLite queries + Moshi JSON deserialization of up to 600 messages** on eMMC storage during cold launch!
3. **GPU Overdraw & Bitmap Allocations on Very Weak GPUs (`ChatThemesAndWallpapers.kt`, `CardinalComponents.kt`, `HomeScreen.kt`)**:
   - `ChatWallpaperBackground` allocates a full-viewport `ImageBitmap` (ARGB_8888) and draws it behind every frame of `LazyColumn` scrolling even on ultra-low-end phones.
   - `CardinalChatThemes.outgoingBrush` allocates/uses `Brush.linearGradient` per outgoing bubble instead of a flat `SolidColor` on ultra-low-end phones.
   - `ShimmerChatListPlaceholder` (`CardinalComponents.kt:1070`), `TypingDots` (`1039`), and `VoicePulse` (`VoiceAndMediaComponents.kt:366`) run 60fps `rememberInfiniteTransition` loops.
   - `ChatDetailScreen.kt` runs `animateFloatAsState` / `animateColorAsState` (`5734–5752`) on composer controls.
   - Multiple `LoopingGifVideoBox` (`MediaPlayer` + `TextureView`) or animated GIFs (`GifDecoder`/`ImageDecoderDecoder`) can decode/play simultaneously inside a chat or inside `CardinalEmojiPanel`'s 3-column GIF grid!
4. **Heavy Media/Coil/OkHttp/Sync Footprint on Ultra-Low-End Phones**:
   - `CardinalApplication.kt`: Coil `memoryCache` (`8%`), `diskCache` (`64 MB`), `OkHttp maxRequests = 12`, and `onTrimMemory` does not evict `avatarRingBitmapCache` cleanly.
   - `CardinalSyncEngine.kt:276`: polls every `2500ms` continuously even on ultra-low-end phones, constantly waking CPU + Moshi + Room writes.
   - `CardinalDatabase.kt`: does not explicitly set `JournalMode.WRITE_AHEAD_LOGGING`.
   - `app/compose_compiler_config.conf`: missing `com.example.data.media.*` and `com.example.ui.theme.*`, leaving `GifItem`, `DeviceVisualMediaItem`, `DownloadedFileRecord`, `DownloadState`, and `ChatThemeSpec` potentially unstable for Compose skipping.

### Required Fixes for Issue 2

#### 2.1 Introduce Two-Tier Performance Profile (`isLowRamProfile` + `isUltraLowEndProfile`) & Optional User Setting
- In `CardinalApplication.kt`:
  - Add `@Volatile var isUltraLowEndProfile: Boolean = false` (auto-detected in `onCreate()` before Coil/Repository init):
    - `true` when:
      - `am.isLowRamDevice`
      - OR `am.memoryClass <= 192`
      - OR `totalGb in 0.1..2.6` (1–2.5 GB RAM devices)
      - OR `(cores <= 4 && totalGb <= 3.5)`
      - OR `(Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && totalGb <= 4.0)`
  - Add a user preference in `SessionPreferences.kt` (`ultraLiteMode`: `"auto"`, `"on"`, `"off"`, default `"auto"`), exposed in Settings (`ProfileAndSettingsScreen.kt`) as **«حالت فوق‌سبک (مخصوص گوشی‌های ضعیف)»** with options: خودکار / روشن / خاموش.
  - Provide a clean helper `CardinalApplication.effectiveUltraLowEnd` (automatically true if preference is `"on"`, false if `"off"`, otherwise `isUltraLowEndProfile`; when `"on"`, also treat `isLowRamProfile` as `true` via effective helper!). Note: update volatile flag immediately on toggle so the user feels the effect right away without even needing a restart.

#### 2.2 Fix Eager `callManager` Creation & Isolate Global Call Overlays (`MainActivity.kt` + `CardinalApplication.kt`)
- In `MainActivity.onCreate()`: **DO NOT access `app.callManager` eagerly on startup!**
- Add a tiny `val callOverlayNeededFlow: StateFlow<Boolean>` in `CardinalApplication` (backed by `MutableStateFlow(false)` that turns `true` as soon as `callManagerCreated` becomes `true` OR `syncEngine` receives an incoming/active call).
- Move lines `528–605` of `MainActivity.kt` (`IncomingCallOverlay`, `ActiveCallScreen`, `MiniCallBar`, `callPermLauncher`) into a dedicated `@Composable private fun GlobalCallOverlayHost(app: CardinalApplication)`:
  - Collect `app.callOverlayNeededFlow.collectAsStateWithLifecycle()`.
  - If `!needed`, return immediately (zero `callManager` allocation on startup, zero `callManager.state` collector!).
  - When `needed == true`, obtain `val callManager = remember(app) { app.callManager }` and collect `callManager.state` **exclusively inside `GlobalCallOverlayHost`**, so ticking `durationSec` **never** recomposes `MainActivity`'s root `NavHost`!

#### 2.3 Cut Heap RAM & Startup IO in `CardinalRepository.kt` and `CardinalDatabase.kt`
1. **Stop Storing Duplicate Raw JSON Strings in `parsedMessageCache` and `parsedChatCache` (`CardinalRepository.kt:52–115`)**:
   - Compute a compact 64-bit fingerprint for each JSON string:
     ```kotlin
     private fun jsonFingerprint(json: String): Long =
       (json.length.toLong() shl 32) or (json.hashCode().toLong() and 0xFFFF_FFFFL)
     ```
     (To eliminate any theoretical collision risk, you may combine length + `hashCode()` + first/last char or use two hashes in a tiny 16-byte `data class JsonSig(val len: Int, val h1: Int, val h2: Int)` — still **~100x smaller** than keeping a 2 KB JSON `String` in memory!).
   - Store `Pair<JsonSig, MessageDto>` and `Pair<JsonSig, ChatDto>` instead of `Pair<String, ...>`.
   - Size the `LruCache` instances adaptively based on device tier:
     - `isUltraLowEnd`: `memoryMessagesCache(8)`, `parsedChatCache(48)`, `parsedMessageCache(280)`, `putMemoryCachedMessages` cap = `20`.
     - `isLowRam`: `memoryMessagesCache(14)`, `parsedChatCache(64)`, `parsedMessageCache(650)`, `putMemoryCachedMessages` cap = `35`.
     - Normal: keep `24 / 96 / 1600 / 60`.
2. **Throttle Startup `prewarmTopChats` (`CardinalRepository.kt:131` & `MainViewModel.kt:763`)**:
   - Delay `prewarmTopChats` by `1_200ms` (ultra-low-end) / `600ms` (low-ram) so the first frames of `HomeScreen` render with zero SQLite/CPU contention!
   - Cap `prewarmTopChats`:
     - `isUltraLowEnd`: `chatIds.take(4)`, `limit = 14` messages per chat (56 messages max instead of 600!).
     - `isLowRam`: `chatIds.take(8)`, `limit = 18` messages per chat.
     - Normal: `chatIds.take(16)`, `limit = 25`.
3. **Room WAL Mode (`CardinalDatabase.kt`)**:
   - Explicitly add `.setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)` in `Room.databaseBuilder(...)` for concurrent non-blocking reads/writes on slow eMMC storage.
4. **Adaptive Coil, OkHttp & Memory Trimming (`CardinalApplication.kt`)**:
   - On `isUltraLowEnd`:
     - `sharedOkHttpClient`: `maxRequests = 8`, `maxRequestsPerHost = 3`.
     - Coil `MemoryCache`: `maxSizePercent(0.05)`, `weakReferencesEnabled(false)`.
     - Coil `DiskCache`: `32L * 1024L * 1024L`.
     - `Bitmap.Config.RGB_565` and `.allowHardware(false)` on API < 28 (or keep hardware on API >= 28 only when needed; `RGB_565` cuts bitmap memory by 50%).
   - In `onTrimMemory` / `onLowMemory`: also call a new helper `clearAvatarRingBitmapCache()` (in `CardinalComponents.kt`) on critical memory pressure.

#### 2.4 Eliminate GPU Overdraw, Infinite Animations & Concurrent Media Decoders on Ultra-Low-End Devices
1. **Zero-Bitmap Wallpaper & Solid Outgoing Bubbles (`ChatThemesAndWallpapers.kt`)**:
   - In `ChatWallpaperBackground`: when `CardinalApplication.effectiveUltraLowEnd` is `true`, render a **single flat solid background color** (`if (isDark) spec.darkColors.first() else spec.lightColors.first()`) and **skip `getOrRenderWallpaperPattern` completely** (zero offscreen `ImageBitmap`, zero full-screen `drawImage` overdraw!).
   - In `CardinalChatThemes.outgoingBrush`: when `CardinalApplication.effectiveUltraLowEnd` is `true`, return `SolidColor(if (isDark) spec.darkStart else spec.lightStart)` instead of `Brush.linearGradient(...)`.
2. **Disable Heavy 60fps Infinite Animations on Ultra-Low-End**:
   - `ShimmerChatListPlaceholder` (`CardinalComponents.kt:1070`): when `effectiveUltraLowEnd`, render static muted placeholder bars with **no `rememberInfiniteTransition`**.
   - `TypingDots` (`CardinalComponents.kt:1039`): when `effectiveUltraLowEnd`, render static `"..."` or lightweight 450ms discrete step without continuous 60fps float animation.
   - `VoiceAndMediaComponents.kt` (`voicePulse`, line `366`): when `effectiveUltraLowEnd`, render a static soft ring instead of infinite pulsing animation.
   - `ChatDetailScreen.kt` (`5734–5752`): skip `animateFloatAsState` / `animateColorAsState` on `effectiveUltraLowEnd` (assign direct target values).
   - `HomeScreen.kt`: replace `Brush.linearGradient` on `ReactionBadgeBrush` and `mentionBadgeBrush` with flat solid colors when `effectiveUltraLowEnd`.
3. **Cap Concurrent Inline Video/GIF Decoders (`CardinalComponents.kt`)**:
   - In `MediaCard` (GIF section, line `1759`): when `CardinalApplication.effectiveUltraLowEnd` is `true`, default `shouldPlayInline` to **`downloadedGifFile != null && userTappedToPlayGif`** (tap-to-play only — never auto-decode multiple GIFs/videos while scrolling a busy group!).
   - Add a lightweight `ActiveInlineGifController` (singleton holding the currently playing `sourceUrl: String?` in a `MutableStateFlow<String?>`) so when `isLowRamProfile || effectiveUltraLowEnd` is `true`, **at most ONE `LoopingGifVideoBox` (`MediaPlayer` + `TextureView`) is mounted/playing at a time** — tapping a second GIF cleanly pauses/unmounts the previous one!
   - Cap inline `MediaCard` image/thumbnail Coil decode sizes strictly:
     - `effectiveUltraLowEnd`: `360 x 360`, `Bitmap.Config.RGB_565`, `.crossfade(false)`.
     - `isLowRamProfile`: `540 x 540`, `Bitmap.Config.RGB_565`, `.crossfade(false)`.
   - In `TelegramAttachSheet.kt`: when `effectiveUltraLowEnd`, use `pageSize = 48` and `thumbPx` capped at `150` px with `Bitmap.Config.RGB_565`.
   - In `ChatViewModel.kt`: cap frame-0 `prehydratedMessages` to `12` on `effectiveUltraLowEnd` (`18` on `isLowRamProfile`, `30` normal).
4. **Ease Background Sync Polling on Ultra-Low-End (`CardinalSyncEngine.kt:276`)**:
   - Adaptive `baseMs` in `startForegroundLoops()`:
     - `effectiveUltraLowEnd`: `4_000L` (or `3_200L` while inside an active chat) instead of `2_500L`.
     - `isLowRamProfile`: `3_000L`.
     - Normal: `2_500L`.
   - Heartbeat interval: `35_000L` on `effectiveUltraLowEnd` vs `25_000L` normal.
5. **Expand Compose Stability Config (`app/compose_compiler_config.conf`)**:
   - Add:
     ```
     com.example.data.media.*
     com.example.ui.theme.*
     ```
     so `GifItem`, `DeviceVisualMediaItem`, `DownloadedFileRecord`, `DownloadState`, `ChatThemeSpec`, and `WallpaperSpec` are all treated as stable by the Compose Compiler for maximum recomposition skipping.

---

## ISSUE 3 — Fix Saved GIFs Not Appearing in the Android GIF Panel

### Root Causes Confirmed Directly Against Backend `GifController.php` & Android `f87db6b`
1. **CRITICAL JSON Field Name & Type Mismatch (`ApiModels.kt:1281–1291` vs Backend `GifController.php:43–54`)**:
   - The live Cardinal PHP backend (`GET /gifs` and `POST /gifs` in `GifController.php:43–54`) returns:
     ```json
     {
       "id": 12,
       "url": "https://...",
       "type": "video",
       "is_video": true,
       "format": "mp4",
       "mime": "video/mp4",
       "size_bytes": 123456,
       "filename": "clip.mp4",
       "duration_sec": 4.5,
       "created_at": "2026-12-18 12:00:00"
     }
     ```
   - **Android's `SavedGifDto` (`ApiModels.kt:1281–1291`) was expecting completely different JSON keys and the wrong numeric type**:
     - Expected `@Json(name = "media_url")` instead of `"url"` → Moshi parsed `mediaUrl = ""` (empty)!
     - Expected `"media_filename"`, `"media_format"`, `"media_mime"`, `"media_size_bytes"` instead of `"filename"`, `"format"`, `"mime"`, `"size_bytes"`!
     - Expected `durationSec: Int?` instead of `Double?` → PHP returns `(float)$row['duration_sec']` (from MySQL `DECIMAL(6,2)`), causing Moshi to throw `JsonDataException` on fractional durations like `4.5`!
   - **Resulting destructive cascade**:
     1. User saves a GIF → `saveGifLocal()` adds it locally and `POST /gifs` saves it on the server.
     2. User opens the GIF panel (`CardinalEmojiPanel.kt:271`) → triggers `gifRepo.syncFromServer(app.repository)`.
     3. `GET /gifs` succeeds, Moshi returns DTOs with `mediaUrl = ""` → `SavedGifDto.toGifItem()` filters ALL of them out (`if (cleanUrl.isBlank()) return null`) → `serverItems` becomes `emptyList()`!
     4. `CardinalGifRepository.kt:129` executes `_savedGifsFlow.value = serverItems; writeSavedToDisk(serverItems)` — **wiping out the user's locally saved GIFs from both RAM and disk!**
2. **Request Field Mismatch in `SaveGifRequest` (`ApiModels.kt:1304–1312` vs `GifController.php:115–128`)**:
   - `GifController.php` reads `format` and `mime` (not `media_format` / `media_mime`) and `type`/`media_type`.
3. **Composable Scope Cancellation on Save (`ChatDetailScreen.kt:3403`, `CardinalComponents.kt:2001, 2812`)**:
   - `saveGifAndSync(..., scope = scope)` passed a short-lived UI coroutine scope (menu/lightbox/screen). Dismissing the menu or lightbox canceled `POST /gifs` mid-flight!
4. **Destructive Sync Overwrite & Init Race (`CardinalGifRepository.kt:52–60, 120–139`)**:
   - `init` loaded disk JSON asynchronously without blocking `saveGifLocal`/`syncFromServer`, and `syncFromServer` blindly overwrote `_savedGifsFlow` without merging recently saved in-flight items.
5. **Broken Video-GIF Thumbnail Previews in `CardinalEmojiPanel.kt:594–605`**:
   - For uncached video-GIFs, `CardinalEmojiPanel` passed remote `item.url` directly to Coil's `VideoFrameDecoder` (`videoFrameMillis(400L)`), which frequently fails over slow Iranian CDNs or produces blank tiles; and `GifStreamCache` (`CardinalGifRepository.kt:290`) used a bare `OkHttpClient` with 25s timeout instead of `Ipv4FirstDns` + `Protocol.HTTP_1_1`.

### Required Fixes for Issue 3

#### 3.1 Fix `SavedGifDto`, `SaveGifRequest`, and `DeleteGifRequest` in `ApiModels.kt`
- Update `SavedGifDto` to accept **BOTH** the backend's exact field names AND legacy `media_*` aliases, and parse `duration_sec` as `Double?`:
  ```kotlin
  @JsonClass(generateAdapter = true)
  data class SavedGifDto(
    val id: Long = 0L,
    @Json(name = "url") val url: String? = null,
    @Json(name = "media_url") val mediaUrl: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "media_type") val mediaType: String? = null,
    @Json(name = "filename") val filename: String? = null,
    @Json(name = "media_filename") val mediaFilename: String? = null,
    @Json(name = "format") val format: String? = null,
    @Json(name = "media_format") val mediaFormat: String? = null,
    @Json(name = "mime") val mime: String? = null,
    @Json(name = "media_mime") val mediaMime: String? = null,
    @Json(name = "size_bytes") val sizeBytes: Long? = null,
    @Json(name = "media_size_bytes") val mediaSizeBytes: Long? = null,
    @Json(name = "duration_sec") val durationSec: Double? = null,
    @Json(name = "is_video") val isVideo: Boolean? = null,
    @Json(name = "created_at") val createdAt: String? = null,
  ) {
    val effectiveUrl: String
      get() = (url?.takeIf { it.isNotBlank() } ?: mediaUrl.orEmpty()).trim()
    val effectiveFilename: String?
      get() = filename?.takeIf { it.isNotBlank() } ?: mediaFilename?.takeIf { it.isNotBlank() }
    val effectiveFormat: String?
      get() = format?.takeIf { it.isNotBlank() } ?: mediaFormat?.takeIf { it.isNotBlank() }
    val effectiveMime: String?
      get() = mime?.takeIf { it.isNotBlank() } ?: mediaMime?.takeIf { it.isNotBlank() }
    val effectiveSizeBytes: Long?
      get() = sizeBytes ?: mediaSizeBytes
    val effectiveType: String?
      get() = type?.takeIf { it.isNotBlank() } ?: mediaType?.takeIf { it.isNotBlank() }
    val effectiveDurationSec: Int
      get() = durationSec?.let { kotlin.math.round(it).toInt().coerceAtLeast(0) } ?: 0
    val effectiveIsVideo: Boolean
      get() = isVideo == true || effectiveType.equals("video", ignoreCase = true)
  }
  ```
- Update `SaveGifRequest` to send **all fields expected by `GifController.php`** (`url`, `media_url`, `type`, `format`, `mime`, `size_bytes`, `filename`, `duration_sec`, `is_video`, plus `media_*` aliases for backward compatibility).
- Update `DeleteGifRequest` to send `id`, `url`, and `media_url`.

#### 3.2 Fix `CardinalGifRepository.kt` (Non-Cancellable Sync, Safe Merge, URL Normalization & Hardened Cache)
1. **Normalize every GIF URL consistently** with `Formatters.resolveMediaUrl(raw) ?: raw.trim()` inside `isGifSaved`, `saveGifLocal`, `removeSavedGifLocal`, `toGifItem`, and `readSavedFromDisk` so relative vs absolute URLs never duplicate or miss `isGifSaved` matches.
2. **Use an internal application-lifetime `repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)`** inside `CardinalGifRepository` for `saveGifAndSync` and `removeGifAndSync` (keep the optional `scope` parameter for source compatibility if desired, or default it, but always launch network sync on `repoScope` so dismissing a menu, lightbox, or chat screen **never** cancels saving a GIF to the server!).
3. **Eliminate the `init` Disk-Load Race**:
   - Track `private var diskHydrated = false` under `lock` and create `private fun ensureDiskHydratedLocked()` called inside `saveGifLocal`, `removeSavedGifLocal`, and `syncFromServer` so disk items are merged cleanly and never lost or overwritten before `init` completes.
4. **Safe Non-Destructive `syncFromServer` Merge**:
   - Maintain `pendingSaves: ConcurrentHashMap<String, GifItem>` (populated before `POST /gifs` and cleared on server success) and `pendingDeletes: MutableSet<String>` (populated before `POST /gifs/delete` and cleared on server success).
   - Inside `syncFromServer`:
     - If `res.data.gifs.isNotEmpty()` yet `serverItems.isEmpty()` (defensive guard against future schema issues), **do NOT overwrite `_savedGifsFlow`**!
     - Merge cleanly:
       1. Start with any items in `pendingSaves.values` (and any locally saved items with `id == 0L` saved within the last 60s that haven't appeared on the server yet) at the top.
       2. Append `serverItems` (excluding URLs in `pendingDeletes` and deduplicating by normalized `url`).
       3. Cap at `MAX_SAVED_GIFS` (`120`), update `_savedGifsFlow.value`, and persist to disk.
     - Additionally, if there are local unsynced items (`id == 0L`, not in `pendingDeletes`), opportunistically re-push them to `POST /gifs` in the background!
5. **Harden `GifStreamCache.httpClient` (`CardinalGifRepository.kt:290`)**:
   - Configure `GifStreamCache`'s `OkHttpClient` with `Ipv4FirstDns`, `protocols(listOf(Protocol.HTTP_1_1))`, `connectTimeout(45s)`, `readTimeout(60s)`, and **no** `"Connection: keep-alive"` header.

#### 3.3 Improve GIF Panel Rendering & Reliability (`CardinalEmojiPanel.kt`)
- Ensure `CardinalEmojiPanel` displays `savedGifs` immediately upon opening (never hiding existing items while `isSyncing == true`).
- For each `GifItem` tile in `LazyVerticalGrid`:
  - Resolve `val displayUrl = remember(item.url) { Formatters.resolveMediaUrl(item.url) ?: item.url }`.
  - Use `Size(180, 180)` + `Precision.INEXACT` + `Bitmap.Config.RGB_565` on `isLowRamProfile || effectiveUltraLowEnd`.
  - On `isLowRamProfile || effectiveUltraLowEnd`, set `repeatCount(0)` (static crisp first-frame preview — prevents 9 animated GIFs from decoding concurrently on weak CPUs!).
  - For video-GIF tiles (`item.isVideo`) where `cachedFile == null`:
    - Show a clean subtle fallback placeholder (dark rounded tile + centered `Icons.Rounded.Gif` / `GIF` badge) behind `AsyncImage` so a slow/failing remote thumbnail never looks like a broken empty square.
    - Trigger a bounded background prefetch (using a `Semaphore(permits = 2)` in `GifStreamCache`) to cache the video-GIF file locally if `autoPlayGifs` or not `effectiveUltraLowEnd`, and automatically rebind `previewModel` to the cached local `File` once ready so `VideoFrameDecoder` extracts the frame reliably offline!
- Also double-check **all entry points** where a user saves a GIF (`ChatDetailScreen.kt:3374` message menu, `CardinalComponents.kt:1985` GIF card star button, `CardinalComponents.kt:2795` lightbox save button, and `ChatViewModel.kt:1376, 1912` when sending a GIF):
  - Verify `menuMsg.media?.isGifMedia == true` also covers received `.gif` images (`mime == "image/gif"` or `format == "gif"` or `url` ending in `.gif`) AND short `<20s` video-GIFs (`messageType == "gif_link"` or `isGif == true`), so saving from ANY GIF in chat adds it straight to `app.gifRepository` and shows it immediately at the top of `⭐ گیف‌های ذخیره‌شده من`!

---

## Verification Checklist (Must All Pass Before Finishing)

1. `./gradlew :app:compileDebugKotlin` succeeds with 0 errors.
2. **Issue 1 (Gallery Newest-First)**:
   - `DeviceMediaLoader.loadVisualMediaPage` runs the 3-query union (`_ID DESC` + valid `DATE_MODIFIED DESC` + valid `DATE_ADDED DESC`) with SQLite `SIZE > 0` / `IS_PENDING = 0` selection and corrupt/future timestamp clamping.
   - Freshly taken screenshots appear as the **very first media item** at the top of the attach gallery, even if the device contains old files with millisecond or year-2099 timestamps.
   - `TelegramAttachSheet` registers a debounced `ContentObserver` + `ON_RESUME` refresh and scrolls to `0` on initial open.
3. **Issue 2 (Ultra-Low-End Optimization)**:
   - `isUltraLowEndProfile` + Settings toggle («حالت فوق‌سبک») work seamlessly.
   - `MainActivity.onCreate()` no longer eagerly initializes `app.callManager`, and `GlobalCallOverlayHost` isolates `callManager.state` from `NavHost`.
   - `CardinalRepository` uses compact `JsonSig` instead of retaining raw JSON `String`s in `parsedMessageCache`/`parsedChatCache`, and `prewarmTopChats` is delayed and capped (`4 × 14` on ultra-low-end).
   - `CardinalDatabase` explicitly enables `WRITE_AHEAD_LOGGING`.
   - On ultra-low-end: wallpaper uses flat solid background (no pattern bitmap), outgoing bubbles use `SolidColor`, infinite animations (shimmer/typing/voice pulse) are static/lightweight, GIFs in chat are tap-to-play with max 1 active `LoopingGifVideoBox`, image thumbnails cap at `360×360` (`RGB_565`), and sync polling relaxes to `4000ms`.
   - `app/compose_compiler_config.conf` includes `com.example.data.media.*` and `com.example.ui.theme.*`.
4. **Issue 3 (Saved GIFs Appear in GIF Panel)**:
   - `SavedGifDto` parses backend keys (`url`, `filename`, `format`, `mime`, `size_bytes`, `type`, `is_video`, `duration_sec: Double?`) AND legacy `media_*` keys without dropping items or crashing on float `duration_sec`.
   - `SaveGifRequest` sends backend-compatible keys (`url`, `media_url`, `type`, `format`, `mime`, `size_bytes`, `filename`, `duration_sec`, `is_video`).
   - `CardinalGifRepository` runs sync on its internal `SupervisorJob + Dispatchers.IO` scope, eliminates the `init` disk-hydration race, and merges `syncFromServer` safely without ever wiping newly saved local GIFs.
   - Saving any GIF (from card star, message menu, lightbox, or sending a new GIF) immediately appears at the top of the GIF panel and stays there after reopening the panel or restarting the app.
5. `app/build.gradle.kts` is bumped to `versionCode = 430` and `versionName = "4.3.0"`.
