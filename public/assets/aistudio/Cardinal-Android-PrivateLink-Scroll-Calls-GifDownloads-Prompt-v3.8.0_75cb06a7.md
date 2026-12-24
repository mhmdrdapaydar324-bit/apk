# Cardinal Android `v3.8.0` — Implementation Prompt (Target HEAD: `8236823`)

> **Repository:** `https://github.com/mhmdrdapaydar324-bit/apk`  
> **Base Commit:** `8236823` (`feat(chat): add persistent emoji and GIF tray mode`)  
> **Target Version:** `versionCode = 380`, `versionName = "3.8.0"` (in `app/build.gradle.kts`)  
> **Backend API Compatibility:** Cardinal Backend + Web **`v3.7.0`** (already updated with all new endpoints & fields documented below).  
> **Strict Rule:** Keep zero third-party upload-host branding anywhere in code, strings, comments, or UI.

Implement **all 5 features & fixes** cleanly in a single coherent release, following the existing Kotlin + Jetpack Compose + Moshi + Retrofit + Coil architecture in `com.example.*`.

---

## PART 1 — Private Invite Links Work for ALL Non-Members (Except Kicked / Banned Users)

### Problem & Backend Alignment (`v3.7.0`)
Previously, private channel/group direct links (`#@handle`, `#@handle/postId`) were restricted to existing members in backend `resolveUsername`, and kicked users were not always blocked from rejoining via `#join=CODE`. Backend `v3.7.0` now:
- Allows **every non-member** (except users present in `chat_bans`) to preview and join private/public channels & groups via `#join=CODE`, `?join=CODE`, `#join=CODE/msgId`, and direct handle links (`resolveUsername`).
- Automatically records admin-kicked users (`DELETE /chats/{id}/members/{uid}`) into `chat_bans` (`BANNED_FROM_CHAT`, HTTP `403`), while self-leave does NOT ban the user.
- Accepts case-insensitive invite codes and `GET /chats/invite/{code}?around_id={msgId}` and `POST /chats/invite/{code}` (plus `POST /chats/invite` body fallback).

### Required Android Changes
1. **`AdTargetParser.kt` & `CardinalComponents.kt` (`INVITE_CODE_REGEX`):**
   - Support parsing `#join=CODE`, `?join=CODE`, `&join=CODE`, `/invite/CODE`, and optional post suffix `#join=CODE/123` (`ParsedTarget.Invite(code: String, postId: Long = 0L)`).
   - Ensure `extractInviteCodesFromBody` and `RichMessageText` detect all of those patterns reliably (case-insensitive).
2. **`MainActivity.kt` (Deep-Link & Auth Preservation):**
   - In `extractTargetFromIntent(intent)`: if an invite deep-link (`https://best-zone.ir/messenger/#join=...` or `?join=...`) arrives **while the user is unauthenticated**, retain `pendingDeepLink` across authentication and consume it **immediately after transitioning to `AuthSessionState.Authenticated`** (do not drop it before login!).
   - Also check `onNewIntent(intent)` calls `extractTargetFromIntent(intent)` so tapping a link while the app is already open works immediately.
   - In `InvitePreviewDialog` & `inviteModal.errorMessage`:
     - Show clear Persian messaging when server returns HTTP `403` / `BANNED_FROM_CHAT`: `"شما از این کانال یا گروه اخراج یا مسدود شده‌اید و امکان استفاده از لینک دعوت را ندارید."`
     - Never treat `403 BANNED_FROM_CHAT` as a `fallbackJoinCode` retry! Only fallback when HTTP `404`/`405` on legacy endpoints.
     - For non-members (`!preview.isMember`), display the channel/group avatar, badges, member count, description, optional preview post snippet, and a prominent **"عضویت در کانال"** / **"عضویت در گروه"** primary button calling `mainViewModel.joinFromInvitePreview(code)`.
3. **`HomeScreen.kt` (`JoinInviteDialog` around line 1530):**
   - Change `onConfirm = { code -> showInviteDialog = false; viewModel.openInvitePreview(code, onOpenChat) }` (instead of blind direct `joinByInvite`), so users pasting a private link get the Telegram-style preview modal (and clear ban/invalid errors) before joining.
4. **`CardinalApiService.kt` & `CardinalRepository.kt`:**
   - Update `previewByInvite(code: String, aroundId: Long? = null)` to pass `@Query("around_id") aroundId: Long? = null` on `GET chats/invite/{code}`.
   - Parse `BANNED_FROM_CHAT` cleanly in `ApiResult.Error` so the exact backend message is displayed without triggering fallback join.

---

## PART 2 — Eliminate Severe Scroll Lag on Verified/VIP Users & GIFs (60/120fps Smooth Scroll)

### Root Causes Identified in Commit `8236823`
1. **`Formatters.isYellowBadgeActive()` (`Formatters.kt:542`)**: Called during composition for every VIP user message in `LazyColumn` and parses ISO-8601 dates via `formatRemainingDays()` on the **Main Thread** repeatedly while scrolling!
2. **Un-remembered Regex/Parsers inside `MessageBubble` (`ChatDetailScreen.kt:4538-4539`)**: `GlassButtonParser.parse(message.body.orEmpty())` and `extractInviteCodesFromBody(message.body.orEmpty())` run directly inside the composable body without `remember(message.id, message.body)`!
3. **Nested Flow Collectors inside Every `MediaCard` (`CardinalComponents.kt:1505,1577`)**: Every visible media/GIF bubble calls `downloadManager.recordsFlow.collectAsStateWithLifecycle()`, `activeTasksFlow.collectAsStateWithLifecycle()`, and `gifRepository.savedGifsFlow.collectAsStateWithLifecycle()` — creating dozens of active collectors inside `LazyColumn` items!
4. **Heavy `LoopingGifVideoBox` (`CardinalComponents.kt:2504-2620`)**: Spawns a brand new `AndroidView(TextureView)` + `android.media.MediaPlayer` on the main thread **immediately as each GIF enters the viewport during fast scroll**, causing 100–300ms frame drops and MediaCodec exhaustion!
5. **Unbounded Software GIF Decode (`CardinalComponents.kt:1600`)**: `ImageRequest` uses `.allowHardware(false)` with no max target size (decoding full-res GIFs on CPU while scrolling!).
6. **VIP Avatar Rings (`CardinalComponents.kt:492`)**: Renders nested `Box` + `Modifier.border(..., brush = Brush.sweepGradient(...), CircleShape)` per item on every recomposition.

### Required Android Fixes
1. **Cache `Formatters.isYellowBadgeActive()` (`Formatters.kt`):**
   - Add a lightweight `ConcurrentHashMap<String, Pair<Long, Boolean>>` cache (TTL 30 seconds, capped at 256 entries) keyed by `expiresAtIso` so `isYellowBadgeActive()` is an O(1) memory lookup with zero date parsing during scrolling.
2. **Pre-rendered Bitmap Cache for VIP Avatar Rings (`CardinalComponents.kt`):**
   - Create `private val avatarRingBitmapCache = LruCache<Long, ImageBitmap>(24)` keyed by `(ringStyle.ordinal.toLong() shl 32) or px.toLong()` (same pattern as `verifiedBadgeBitmapCache`) and draw the gold / blue / dual ring via a single cached `ImageBitmap` or `Modifier.drawWithCache` without nested `Box` + per-frame `sweepGradient` shader allocations.
3. **Memoize Per-Message Parsing in `MessageBubble` (`ChatDetailScreen.kt`):**
   - Wrap `GlassButtonParser.parse(message.body.orEmpty())`, `extractInviteCodesFromBody(message.body.orEmpty())`, `resolveAvatarRingStyle(...)`, and `isYellowBadgeActive(...)` inside `remember(message.id, message.body, senderBadgeKey)`.
   - Ensure `LazyColumn` items have stable `key = { ... }` and distinct `contentType = { ... }` (e.g., `"text"`, `"media_image"`, `"media_gif"`, `"media_video"`, `"media_voice"`, `"media_file"`, `"system"`).
4. **Hoist Flow Collections Out of `MediaCard` (`ChatDetailScreen.kt` → `CardinalComponents.kt`):**
   - Collect `recordsByUrlMap`, `activeTasks`, `savedGifUrlsSet`, and `downloadPrefs` **ONCE** at `ChatDetailScreen` level (derive `Map<String, DownloadedFileRecord>` via `remember(records)` and `Set<String>` of saved GIF URLs via `remember(savedGifs)`).
   - Pass only the item-specific values (`downloadedRecord: DownloadedFileRecord?`, `downloadTaskState: DownloadState?`, `isGifSaved: Boolean`, `downloadPrefs: DownloadPreferences`) down into `MessageBubble` → `MediaCard` so Compose skips unchanged bubbles cleanly!
5. **Scroll-Aware & Pooled GIF Playback (`ChatDetailScreen.kt` & `CardinalComponents.kt`):**
   - Provide a `val LocalIsChatScrolling = compositionLocalOf { false }` driven by `remember { derivedStateOf { listState.isScrollInProgress } }` in `ChatDetailScreen`.
   - **For `LoopingGifVideoBox` (video-GIFs):**
     - **Never instantiate `TextureView` / `MediaPlayer` while `LocalIsChatScrolling.current == true`!** Show the cached static first-frame thumbnail (`AsyncImage` with `videoFrameMillis(0L)` and `size(420, 420)`) during scroll.
     - Use a `LaunchedEffect(isScrolling, shouldPlay, targetFile)` with `delay(180L)` after scrolling stops before mounting the `TextureView`/`MediaPlayer`, and call `mediaPlayer.prepareAsync()` (never blocking `prepare()` on the Main Thread!).
     - Enforce a small active player cap (`GifVideoPlayerCoordinator`, max **3** concurrent `MediaPlayer` instances; LRU-pause/release oldest when exceeded) so hardware codecs never choke.
   - **For image GIFs (`Coil` `AnimatedImageDecoder`/`GifDecoder`):**
     - Bound decoded size to `.size(480, 480)` and `.precision(Precision.INEXACT)`.
     - Pause/skip animated decode while scrolling rapidly if not yet cached, and only animate when `!isScrolling` or already decoded in memory.

---

## PART 3 — Separate "Downloaded Files" Into Its Own Click-to-Open Section in Settings

### Problem Identified in Commit `8236823`
In `DownloadsManagerComponents.kt:238-555`, `DownloadsManagerSheet` renders:
- Section A (Storage Stats) → **Section B (Full Inline List of ALL Downloaded Files)** → Section C (Auto-download & GIF Auto-Play Settings) all inside one `LazyColumn`.  
When a user accumulates dozens or hundreds of downloaded files, reaching the bottom settings (Auto-download toggles, **Auto-play GIFs**, Max MB, Retention Days) becomes very difficult!

### Required Android Changes (`DownloadsManagerComponents.kt` & `ProfileAndSettingsScreen.kt`)
1. **Clean Separation of Concerns:**
   - Keep `DownloadsStorageSummaryCard` compact inside `ProfileAndSettingsScreen.kt` (showing total count, total size, 5-color storage bar including **GIFs**, and a clean row/button to open the Storage & Downloads Settings sheet).
   - Inside **`DownloadsManagerSheet`** (Storage & Download Settings):
     - **REMOVE the inline downloaded files list completely from `DownloadsManagerSheet`!**
     - Structure `DownloadsManagerSheet` cleanly as:
       1. **Section A:** Storage statistics grid (now including **گیف‌ها**!) + Image Cache card + quick clear-cache button.
       2. **Section B (Single Dedicated Entry Card — Click to Open!):** A prominent clickable row/card:  
          **`📂 مشاهده فایل‌های دانلودشده`**  
          Subtitle: `"${count} فایل (${gifCount} گیف) • ${totalSize}"` with trailing chevron arrow → clicking it opens **`DownloadedFilesBrowserSheet`** (a completely dedicated full-height bottom sheet / screen!).
       3. **Section C (Always Immediately Accessible at Bottom without Scrolling Past Files!):** Auto-download & retention settings (`دانلود خودکار تصاویر روی وای‌فای`, `دانلود خودکار وویس روی وای‌فای`, `اجازه دانلود خودکار روی اینترنت همراه`, **`پخش خودکار گیف‌های دانلودشده`**, `سقف حجم دانلود خودکار`, `نگهداری خودکار فایل‌ها`).
2. **New Dedicated `DownloadedFilesBrowserSheet` Composable (`DownloadsManagerComponents.kt`):**
   - Full-height (`fillMaxHeight(0.94f)`) dedicated viewer opened ONLY when the user clicks **"فایل‌های دانلودشده"**.
   - Contains: top bar with back/close + "پاکسازی این دسته / همه"، filter chips (**همه | تصاویر | گیف‌ها | پیام‌های صوتی | ویدیوها | سایر فایل‌ها**), search bar, and a fast `LazyColumn` of downloaded files with preview/play, save to gallery/device, share, and delete actions!
   - Also optionally add a direct one-tap row **"فایل‌های دانلودشده"** right beneath `DownloadsStorageSummaryCard` in `ProfileAndSettingsScreen.kt` that opens `DownloadedFilesBrowserSheet` directly with one tap.

---

## PART 4 — Telegram-Style Pure P2P Calls (1:1 Voice, 1:1 Video, and Group & Channel Calls)

### Architecture (Zero Media Traffic on the Shared cPanel Server!)
All audio and video streams flow **100% Peer-to-Peer via WebRTC** using free public STUN servers returned by the backend (`ice_servers`). The PHP backend (`v3.7.0`) ONLY exchanges tiny SDP/ICE JSON signaling messages during active/ringing calls.

### Backend `v3.7.0` Endpoints (Already Live!)
- `POST chats/{chatId}/calls` — Body: `{ "call_type": "voice" | "video", "title": optional }` → starts 1:1 call (`call_scope = "direct"`) or starts/joins live group/channel call (`call_scope = "group" | "channel"`). Returns `{ call: CallDetailDto, ice_servers: List<IceServerDto> }`.
- `GET calls/active` — Returns `{ incoming_call: CallSummaryDto?, active_chat_calls: Map<String, CallSummaryDto>, ice_servers: List<IceServerDto> }`.
- `GET chats/{chatId}/calls/active` — Returns `{ call: CallDetailDto?, ice_servers: ... }`.
- `POST calls/{callId}/join` — Body: `{ "is_video_on": Boolean, "is_muted": Boolean }` → answers 1:1 call or joins group/channel call.
- `POST calls/{callId}/decline` — Declines incoming 1:1 call.
- `POST calls/{callId}/leave` — Body: `{ "end_for_all": Boolean }` → leaves call (or ends group/channel call for everyone if admin/initiator passes `end_for_all = true`).
- `POST calls/{callId}/signal` — Body: `{ "to_user_id": Long, "signal_type": "offer"|"answer"|"ice"|"renegotiate", "payload": Map<String, Any> }`.
- `GET calls/{callId}/poll?after_signal_id={lastId}` — Lightweight active-call poll (call every `1200ms` ONLY while ringing/in a call!). Returns `{ call: CallDetailDto, signals: List<CallSignalDto>, last_signal_id: Long, ice_servers: ... }`.
- `POST calls/{callId}/state` — Body: `{ "is_muted"?: Boolean, "is_video_on"?: Boolean, "hand_raised"?: Boolean, "target_user_id"?: Long, "can_speak"?: Boolean }` (admins can grant/revoke speaker rights for channel/group listeners!).
- **`GET /sync` (`SyncResponseDto` additions):**
  - `@Json(name = "incoming_call") val incomingCall: CallSummaryDto? = null`
  - `@Json(name = "active_chat_calls") val activeChatCalls: Map<String, CallSummaryDto> = emptyMap()`

### Required Android Implementation
1. **Gradle Dependency & Permissions:**
   - Add WebRTC Android SDK in `app/build.gradle.kts`: `implementation("io.getstream:stream-webrtc-android:1.3.8")` (or latest compatible `1.3.x` release — pure native WebRTC with 16KB page alignment and Kotlin-friendly APIs).
   - In `AndroidManifest.xml`:
     - Add `<uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />`
     - Add `<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />`
     - Add `<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />`
     - Add `<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CAMERA" />`
     - Register a lightweight `CardinalCallService` (`foregroundServiceType="microphone|camera"`) active ONLY while a call is ongoing so calls stay alive when screen locks or user minimizes the app.
2. **DTOs & API Layer (`ApiModels.kt`, `CardinalApiService.kt`, `CardinalRepository.kt`):**
   - Add Moshi `@JsonClass(generateAdapter = true)` DTOs: `IceServerDto`, `CallParticipantDto`, `CallSummaryDto`, `CallDetailDto`, `CallSignalDto`, `CallActionResponseDto`, `CallPollResponseDto`, `ActiveCallsResponseDto`.
   - Extend `SyncResponseDto` with `incomingCall` and `activeChatCalls` (both with null/empty defaults for backward compatibility).
   - Wire all 9 call endpoints into `CardinalApiService` and `CardinalRepository`.
3. **Pure P2P WebRTC Engine (`com.example.call.CardinalCallManager`):**
   - Singleton owned by `CardinalApplication` exposing `StateFlow<ActiveCallUiState>` (active call, incoming call, minimized flag, duration seconds, mute/video/speakerphone/handRaised flags, remote video tracks map by `userId`, local video track, connection quality).
   - Manages `PeerConnectionFactory` + shared `EglBase`, `AudioTrack`, `Camera2Enumerator` `VideoCapturer` (front/back switch), and `Map<Long, PeerConnection>` for P2P connections.
   - **Deterministic Polite-Peer P2P Mesh (matches Web `v3.7.0` 100% for cross-platform Android ↔ Web calls!):**
     - When two joined users `(myId, peerId)` connect: the side with `myId < peerId` creates and sends the WebRTC `offer`; the side with `myId > peerId` waits for the `offer` and sends the `answer`!
     - In `channel` scope: two listen-only users (`!myCanSpeak && !peer.canSpeak`) do NOT open a P2P connection to each other; listeners connect `recvonly` to active speakers (`can_speak == true`).
     - Queue ICE candidates until `setRemoteDescription` completes, then flush them immediately.
     - Automatically renegotiate (`sendOffer`) when camera toggles on/off or admin grants `can_speak = true` to a listener!
   - Manage `AudioManager`: switch to `MODE_IN_COMMUNICATION`, support earpiece vs speakerphone toggle (default speakerphone ON for video/group/channel calls, earpiece for 1:1 voice calls), and ringtone playback (`RingtoneManager.TYPE_RINGTONE` / `ToneGenerator`) for incoming calls.
   - Hook `CardinalSyncEngine` to forward `syncResponse.incomingCall` and `syncResponse.activeChatCalls` into `CardinalCallManager.onSyncSnapshot(...)`!
4. **Telegram-Style Call UI:**
   - **Chat Header (`ChatDetailScreen.kt`):**
     - For `private` chats (not Saved Messages, not `@support` bot, not banned): show **Voice Call (`Icons.Rounded.Call`)** and **Video Call (`Icons.Rounded.Videocam`)** icon buttons in the top bar (request `RECORD_AUDIO` / `CAMERA` runtime permissions cleanly before starting).
     - For `group` chats (and `channel` chats if owner/admin OR if an active call is running): show **Live Group/Voice Chat (`Icons.Rounded.GraphicEq` / `Icons.Rounded.SpatialAudioOff`)** icon button (tinted green when live!).
     - Directly below the chat top bar, when `activeChatCalls[chatId]` exists on a group/channel: display a sleek green Telegram-style **Live Call Banner** (`"تماس گروهی زنده • N نفر • P2P"` + **"پیوستن"** pill button).
   - **Global Overlays in `MainActivity.kt`:**
     - **Incoming Call Overlay (`IncomingCallOverlay`):** Full-screen dark luxury Telegram card with pulsing avatar, caller name, "تماس صوتی / تصویری کاردینال (P2P مستقیم)", green **پاسخ** button and red **رد کردن** button.
     - **Active Call Overlay (`ActiveCallScreen`):**
       - Top bar: Minimize chevron button (returns to chat with a floating green **Mini-Call Bar** at the top!), call title, live timer + `"P2P مستقیم 🔒"` pill.
       - **1:1 Voice/Video Stage:** Full-bleed `SurfaceViewRenderer` for remote video + draggable/corner PiP `SurfaceViewRenderer` for local mirrored camera; graceful avatar voice hero when camera is off.
       - **Group / Channel Live Stage:** Responsive `LazyVerticalGrid` of speaker tiles (live video `SurfaceViewRenderer` or avatar with green speaking border & mute icon) + collapsible **شنوندگان (Listeners)** list showing raised hands (`✋`) and admin **"اجازه صحبت"** / **"بستن میکروفون"** buttons!
       - Bottom controls bar: Mute/Unmute, Camera On/Off, Flip Camera (when video on), Speakerphone toggle, Raise Hand (`✋` for listeners), End For All (for admins in group/channel), and red Hang Up button.

---

## PART 5 — Show GIFs in Downloads + Strict GIF Download & Auto-Play Gating

### Exact User Requirements (Must Enforce ALL 3 Strictly!)
1. **Show GIFs inside the Downloads section:**
   - In `CardinalDownloadManager.kt`:
     - Add `GIF("gifs", "گیف‌ها")` to `enum class DownloadCategory`!
     - Add `val gifBytes: Long = 0L, val gifCount: Int = 0` to `StorageSummary` and include them in `totalDownloadsBytes` and `totalDownloadsCount`.
     - Update `resolveCategory(media: MediaDto)`: **FIRST** check `if (!isFileMode && media.isGifMedia) return DownloadCategory.GIF` (covers both `.gif` image-GIFs and `<20s` MP4 video-GIFs!).
     - In `hydrateIndexFromDisk()`: migrate any previously indexed `.gif` records or files in `gifs/` to `DownloadCategory.GIF`.
     - In `DownloadsManagerComponents.kt`:
       - Add `private val ColorGifs = Color(0xFFEC4899)` to the stacked storage bar & legend (`تصاویر | گیف‌ها | وویس | ویدیو | فایل`).
       - Add a **گیف‌ها** `CategoryStatCard` in `DownloadsManagerSheet` and a **گیف‌ها** tab in `DownloadFilterTab` inside `DownloadedFilesBrowserSheet`!
       - Clicking a downloaded `GIF` item inside `DownloadedFilesBrowserSheet` opens an in-app GIF preview dialog that loops both `.gif` and `.mp4` video-GIFs smoothly!
2. **Un-downloaded GIFs must NEVER auto-open or auto-play:**
   - In `CardinalComponents.kt` (`MediaCard`, lines `1523–1730`):
     - **REMOVE** the buggy lines `1526` (`(isGif && downloadPrefs.autoPlayGifs)`) and `1537` (`else if (isGif && downloadPrefs.autoPlayGifs) isRevealed = true`) that auto-opened un-downloaded GIFs!
     - Define two crystal-clear states for GIFs:
       ```kotlin
       val isGifDownloaded = localFile != null && localFile.exists()
       var userTappedToPlayGif by remember(safeMediaUrl, downloadPrefs.autoPlayGifs) { mutableStateOf(false) }
       ```
     - **State 1 — NOT Downloaded (`!isGifDownloaded`):**
       - **NEVER load `gifSource` over the network, NEVER mount `LoopingGifVideoBox`, NEVER auto-play!**
       - Render a crisp static dark placeholder box showing `GIF • ${duration} • ${sizeText}`, a circular **Download (`Icons.Rounded.Download`)** button (or circular progress indicator with `%` while `isDownloading`), and label `"برای دانلود گیف لمس کنید"`.
       - Tapping it triggers `startDownload()` through `CardinalDownloadManager` with `category = DownloadCategory.GIF` so it is actually saved on disk and **immediately appears in the Downloads → GIFs section**!
       - Also when the user sends a GIF from their own device, register/copy it into `CardinalDownloadManager` (`DownloadCategory.GIF`) so sent GIFs are immediately recognized as downloaded and appear in Downloads.
3. **When Auto-Play GIFs is OFF in Settings, User MUST Tap the GIF Once to Play It:**
   - **State 2 — Downloaded (`isGifDownloaded == true`), `downloadPrefs.autoPlayGifs == false`, and `!userTappedToPlayGif`:**
     - **DO NOT auto-play!**
     - Show a static paused preview (first frame via Coil `videoFrameMillis(0L)` for video-GIF, or static first-frame / subtle paused poster for `.gif`) overlaid with a clear centered **`GIF ▶`** pill button (`"برای پخش لمس کنید"`).
     - **Tapping the GIF once** sets `userTappedToPlayGif = true` and immediately starts smooth looping playback inline!
     - Tapping an already-playing GIF opens the full-screen GIF lightbox.
   - **State 3 — Downloaded (`isGifDownloaded == true`) AND (`downloadPrefs.autoPlayGifs == true` OR `userTappedToPlayGif == true`):**
     - Play smoothly inline (respecting `LocalIsChatScrolling` + `GifVideoPlayerCoordinator` from Part 2 so scrolling stays 60/120fps!).
   - Make sure toggling `autoPlayGifs` OFF in Settings immediately resets `userTappedToPlayGif = false` (handled via the `remember(safeMediaUrl, downloadPrefs.autoPlayGifs)` key!) so all GIFs stop auto-playing right away.

---

## Verification Checklist Before Finishing
- [ ] `app/build.gradle.kts` updated to `versionCode = 380`, `versionName = "3.8.0"`.
- [ ] Private invite link (`#join=CODE`) tested as: (a) non-member → previews & joins cleanly, (b) member → opens chat directly, (c) admin-kicked / banned user → blocked with clear Persian `BANNED_FROM_CHAT` message, (d) self-left user → can rejoin via invite link.
- [ ] Fast scrolling past 20+ VIP/verified messages and 10+ GIFs in a busy group shows zero frame drops (no `SimpleDateFormat` on main thread, no `MediaPlayer`/`TextureView` created during active scroll, hoisted Flow collectors).
- [ ] Settings → Data & Storage always reaches the bottom settings immediately; clicking **"فایل‌های دانلودشده"** opens the dedicated `DownloadedFilesBrowserSheet` containing the **"گیف‌ها"** filter tab.
- [ ] Un-downloaded GIFs NEVER auto-open or auto-play even when `autoPlayGifs == true`. Downloaded GIFs with `autoPlayGifs == false` stay paused until tapped once.
- [ ] 1:1 Voice Call, 1:1 Video Call, Group Call, and Channel Voice Chat work P2P (Android ↔ Android and Android ↔ Web `v3.7.0`), with incoming ringtone overlay, minimize-to-bar, mute/camera/flip/speaker/raise-hand/allow-speak, and zero media routed through the server.
- [ ] `./gradlew assembleDebug` (and unit tests) pass with zero errors and zero third-party upload-host branding leaks.
