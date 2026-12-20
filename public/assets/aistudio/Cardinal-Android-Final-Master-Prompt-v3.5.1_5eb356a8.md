# Cardinal Messenger Android — Final Master Engineering Prompt (v3.5.1)

> **Target Repository:** `https://github.com/mhmdrdapaydar324-bit/apk` (Package `com.example`, Kotlin + Jetpack Compose + Room + Retrofit + Coil)  
> **Paired Backend & Web Version:** Cardinal Messenger Backend & Web **v3.5.1** (`https://best-zone.ir/messenger/api/v1/`)  
> **Execution Rule:** Read every referenced file before editing. Apply **all 14 workstreams** completely with zero stubs, zero TODOs, zero skipped edge cases, and verify compilation (`./gradlew :app:assembleDebug` + `./gradlew :app:assembleRelease`) before finishing.

---

## Context: What Backend v3.5.1 Already Guarantees (API Contract)

The paired Backend (`best-zone-messenger` v3.5.1) has already been updated and deployed/packaged with the following exact contracts that Android v3.5.1 MUST align with:

1. **Private Invite Preview & Join (`ChatController.php` + `api/v1/index.php`)**
   - `GET /chats/invite/{code}` AND fallback alias `GET /chats/invite?code={code}` — returns read-only preview `{ is_member, is_preview, invite_code, chat, messages }` without auto-joining.
   - `POST /chats/invite/{code}` — joins the private group/channel and returns `{ chat, already_member, message }`.
   - Server normalizes codes safely (handles full URLs, `#join=`, `?join=`, trailing punctuation, lowercase/uppercase hex).
   - **Backward compatibility guard:** If the user is talking to an older server build where `GET /chats/invite/{code}` returns HTTP `404` or `405` (route missing), Android MUST NOT fail silently or show a raw error — show a clean "Join Private Invite" confirmation modal that lets the user tap **«عضویت در گروه/کانال خصوصی»** via `POST /chats/invite/{code}`.
2. **Sponsored Ads Target Metadata (`AdController.php`)**
   - `GET /ads/active` now parses `#join=CODE`, `?join=CODE`, `join=CODE`, `t.me/+CODE`, `#@handle`, `#@handle/postId`, `@handle`, and `@handle/postId` and returns `target_kind`, `target_invite_code`, `target_username`, and `target_post_id` alongside `target_url`.
3. **Authoritative Unread Divider Cursor (`MessageController.php::index()`)**
   - `GET /chats/{chat_id}/messages` now includes two top-level authoritative fields in `data`:
     - `my_last_read_message_id` (`Long`, `0` if none yet)
     - `my_unread_count` (`Int`, pre-read count of incoming messages `id > my_last_read_message_id`)
   - Android MUST use these fields BEFORE calling `markRead` so the `"X پیام جدید"` divider is 100% exact even when multiple messages arrive minutes apart.
4. **Cross-Platform Markdown Italic Parity (`*text*` & `__text__`)**
   - Web v3.5.1 now formats Italic as `*text*` and parses **both** `*text*` AND legacy `__text__` as Italic (`<em>`). Android MUST do the exact same so Web ↔ Android messages render identically.

---

## Workstream 1 & 2 — Fix Sponsored Ads & In-Chat Private Invite Links (`#join=...`) Completely

### Root Causes Found in Audit
1. `ChatDetailScreen.kt:2273` (`onUrlClick`) and `ChatDetailScreen.kt:4352` (glass inline buttons) and `ChatInfoScreen.kt:586` (description/bio URL clicks) open external browser (`Intent.ACTION_VIEW`) directly instead of routing through `AdTargetParser.parseRawUrl(url)` first!
2. `CardinalComponents.kt:1545`: `RICH_TOKEN_REGEX` matches `#hashtag` (`#[\p{L}\p{N}_]{2,40}`) BEFORE bare `#join=CODE` is checked, causing `#join=d67365ff0ac20b46e382` to be tokenized as hashtag `#join` and broken!
3. `CardinalComponents.kt:1424`: `INVITE_CODE_REGEX` lacks `RegexOption.IGNORE_CASE` and misses `?join=CODE`, `join=CODE`, and trailing punctuation inside Persian sentences.
4. `CardinalComponents.kt:1487` (`RichMessageText`): In RTL Persian text containing an LTR URL (`https://best-zone.ir/messenger/#join=...`), `layoutResult.getOffsetForPosition(pos)` frequently returns `offset == end` (1 char past the URL annotation), silently ignoring the tap!
5. `MainViewModel.kt:696-722` (`openInvitePreview`):
   - Sets NO loading dialog state, so tapping an ad or `#join=` link looks completely dead while the request runs.
   - Pushes errors only into a subtle `errorBanner` (which is invisible on `ChatDetailScreen`!).
   - Never checks `res.data.isMember && res.data.chat != null` to open the chat directly when already a member.
   - Has no fallback when `GET /chats/invite/{code}` returns 404/405.

### Required Changes
1. **`app/src/main/java/com/example/util/AdTargetParser.kt`**:
   - Ensure `parseRawUrl(raw: String)` supports ALL variants case-insensitively:
     - `https://best-zone.ir/messenger/#join=CODE`
     - `https://best-zone.ir/messenger/?join=CODE`
     - `#join=CODE`, `?join=CODE`, `join=CODE`
     - `https://best-zone.ir/messenger/#@handle` and `#@handle/123` (returning `ParsedAdTarget.ChannelPost(username, postId)` when postId exists, else `ParsedAdTarget.Username(username)`)
     - `https://best-zone.ir/messenger/api/v1/chats/invite/CODE`
   - Strip any trailing punctuation (`.,;:!?)]}»"'،؛`) from extracted `inviteCode` and `username`.
2. **`app/src/main/java/com/example/ui/components/CardinalComponents.kt`**:
   - Add `RegexOption.IGNORE_CASE` to `INVITE_CODE_REGEX` (`:1424`) and match `(?:https?://[^\s<>"']+(?:[#?&]join=)|(?<![A-Za-z0-9_])[#?]join=)([A-Za-z0-9_-]{8,64})`.
   - In `RICH_TOKEN_REGEX` (`:1545`), place the invite-link branch **BEFORE** the `#hashtag` branch so `#join=...` is NEVER eaten as `#join`.
   - In `RichMessageText` (`:1487`), look up annotations at `[charOffset, charOffset]` first, and if empty, also probe `(charOffset - 1).coerceAtLeast(0)` so RTL+LTR boundary taps on URLs/invite links always fire reliably.
3. **`app/src/main/java/com/example/data/remote/CardinalApiService.kt` & `CardinalRepository.kt`**:
   - Keep `GET("chats/invite/{code}")` as primary; if it returns HTTP `404` or `405`, automatically retry `GET("chats/invite")` with `@Query("code") code: String` before concluding preview endpoint is unavailable.
   - Surface structured HTTP status code on `ApiResult.Error` (or expose `isRouteMissing: Boolean` for 404/405).
4. **`app/src/main/java/com/example/ui/viewmodel/MainViewModel.kt` (`:696-722`) & `MainActivity.kt`**:
   - Add `inviteLoadingCode: String?`, `inviteErrorModal: String?`, and `inviteFallbackJoinCode: String?` to `MainUiState` (or a dedicated `InviteModalState` flow — see Workstream 4).
   - In `openInvitePreview(rawCode: String)`:
     1. Normalize code via `AdTargetParser.extractInviteCode(rawCode)` (trimming URL wrappers/punctuation).
     2. Immediately show a clean modal loading indicator (`"در حال دریافت اطلاعات لینک دعوت..."`) so tapping an Ad or message link gives instant visual feedback.
     3. Call `repo.previewInviteCode(cleanCode)`:
        - If `Success` and `res.data.isMember && res.data.chat != null`: dismiss modal, refresh chats if needed, and navigate straight into that chat!
        - If `Success` and `!isMember`: show the rich `InvitePreviewDialog` (avatar, title, member count, description, preview messages, and **«عضویت در کانال/گروه»** button).
        - If `Error` with HTTP 404/405: open a clean fallback `CardinalAlertDialog` ("لینک دعوت خصوصی — آیا مایل به عضویت در این گروه یا کانال خصوصی هستید؟") whose confirm button calls `POST /chats/invite/{code}` via `joinByInviteCode(code)`.
        - If any other `Error` (expired/invalid/network): show a visible modal alert dialog (`inviteErrorModal`) with retry/close instead of hiding it in an unseen Home banner!
   - Also make `MainActivity.kt` host a single centralized helper `handleAppOrExternalUrl(rawUrl: String)` used by:
     - Sponsored Ad banner click (`HomeScreen.kt` + `MainActivity.kt`)
     - `ChatDetailScreen.kt:2273` (`onUrlClick`)
     - `ChatDetailScreen.kt:4352` (glass inline buttons)
     - `ChatInfoScreen.kt:586` (description/bio URL clicks)
     - Android Deep Links (`MainActivity.kt` `onCreate`/`onNewIntent`)
   - Flow inside `handleAppOrExternalUrl(rawUrl)`:
     - Parse with `AdTargetParser.parseRawUrl(rawUrl)`:
       - `Invite(code)` → `mainViewModel.openInvitePreview(code)`
       - `ChannelPost(username, postId)` → `mainViewModel.resolveUsernameAndOpen(username, jumpMessageId = postId)`
       - `Username(username)` → `mainViewModel.resolveUsernameAndOpen(username)`
       - `External(url)` → `Intent(Intent.ACTION_VIEW, Uri.parse(url))`

---

## Workstream 3 — Tap-to-Zoom Fullscreen Profile Avatar Everywhere

### Audit Findings
- `MediaLightboxDialog` ALREADY EXISTS in `CardinalComponents.kt:1271` with pinch-to-zoom + pan + double-tap zoom + download, but it is `private`!
- Avatars in `UserProfilePreviewDialog` (`MainActivity.kt:578`), `ChatInfoScreen.kt:267`, and `ProfileAndSettingsScreen.kt:159` are NOT clickable!

### Required Changes
1. **`app/src/main/java/com/example/ui/components/CardinalComponents.kt:1271`**:
   - Change `private fun MediaLightboxDialog(...)` to `fun MediaLightboxDialog(...)` (public).
   - Add a clean convenience wrapper `fun AvatarLightboxDialog(imageUrl: String, title: String, onDismiss: () -> Unit)` that renders `MediaLightboxDialog` with full pinch-to-zoom (`1f..5f`), double-tap zoom (`1f <-> 2.5f`), drag-to-pan, swipe-down-to-dismiss, top title + close button, and smooth fade/scale animation.
2. **Wire tap-to-zoom in ALL 3 profile surfaces** (when `!avatarUrl.isNullOrBlank()`):
   - **`ChatInfoScreen.kt:267`** (User / Group / Channel header `CardinalAvatar`): wrap/modify with `.clickable { zoomedAvatarUrl = chat.avatarUrl }` and render `AvatarLightboxDialog` when non-null.
   - **`MainActivity.kt:578`** (`UserProfilePreviewDialog` `CardinalAvatar` when clicking `@username` or sender): make avatar `.clickable { zoomedAvatarUrl = user.avatarUrl }` and render `AvatarLightboxDialog`.
   - **`ProfileAndSettingsScreen.kt:159`** (Own profile `CardinalAvatar`): make avatar `.clickable { zoomedAvatarUrl = me.avatarUrl }` and render `AvatarLightboxDialog`.
   - Also allow tapping the avatar in a `MessageBubble` sender header (when opening profile or zooming) without breaking existing navigation.

---

## Workstream 4 & 14 — Deep Performance Optimization (Silky 60–120 FPS) + Hidden Bug Fixes

### Every Real Performance Bottleneck Found in Audit (Fix ALL of Them)
1. **Monolithic `MainUiState` Recomposition Storm**
   - `MainActivity.kt:100,438`, `HomeScreen.kt:111`, and `ChatDetailScreen.kt:140` all collect the ENTIRE `mainViewModel.uiState`. Every 3-second sync tick mutates `activeAds`, `chats`, `typingUsers`, or `onlineStatuses`, triggering full-screen recomposition of `ChatDetailScreen` while the user is typing or scrolling!
   - **Fix:** Expose granular `StateFlow`s from `MainViewModel` (or use `distinctUntilChanged` selectors in `collectAsState()`):
     - `chatsFlow`, `adsFlow`, `themePrefsFlow`, `badgeRegistryFlow`, `inviteModalFlow`, `userPreviewFlow`.
     - In `ChatDetailScreen.kt:140`, do NOT collect full `mainViewModel.uiState`! Only collect the exact slice needed (e.g., `themePrefsFlow`, and only pass `chatsFlow` into the Forward bottom sheet when it is actually open).
2. **Composer Keystroke Full-Screen Recomposition (`ChatDetailScreen.kt:186`)**
   - `draftFieldValue` lives at the top level of `ChatDetailScreen` and triggers recomposition of the entire message `LazyColumn` on every single Persian character typed!
   - **Fix:** Extract `ChatComposerBar(...)` into its own standalone `@Composable` that owns `draftFieldValue` locally (or holds a lightweight `TextFieldValue` state only inside `ChatComposerBar`) and only notifies `ChatViewModel` on debounced draft save (500ms) and Send!
3. **Swipe-Back Gesture Competing with Scrolling (`ChatDetailScreen.kt:661-765`)**
   - `detectHorizontalDragGestures` is attached to the ENTIRE chat root and reads `dragOffsetPx` directly in `.offset { ... }`, forcing layout passes and stealing horizontal swipe-to-reply gestures!
   - **Fix:** Restrict swipe-back to left/right edge zone (`<= 32.dp` from screen edge) and apply translation strictly inside `Modifier.graphicsLayer { translationX = dragOffsetPx.value }` (zero relayout, draw-phase only).
4. **Expensive `IntrinsicSize.Max` Inside Every Message Bubble (`ChatDetailScreen.kt:4064`)**
   - `Modifier.width(IntrinsicSize.Max)` inside `MessageBubble` causes double-measurement of every single text/media message during `LazyColumn` fling, causing frame drops!
   - **Fix:** Remove `IntrinsicSize.Max`. Use standard `widthIn(min = 72.dp, max = maxBubbleWidth)` with `ConstraintLayout` or a lightweight custom `Layout` / `Box` so reply headers and metadata never trigger intrinsic double-measure.
5. **Forced Software Bitmap Rendering & Main-Thread Base64 Decoding**
   - `CardinalComponents.kt:486, 1024, 1348` and `HomeScreen.kt:2030` hardcode `.allowHardware(false)` on Coil `ImageRequest.Builder`, disabling GPU hardware bitmaps across every single avatar and photo!
   - `CardinalComponents.kt:277` (`decodeDataUriImageBitmap`) decodes Base64 data URIs synchronously on the Main Thread inside composition!
   - **Fix:** Remove `.allowHardware(false)` everywhere (hardware bitmaps are supported on API 26+ and Coil handles fallback automatically on API 24–25). Offload `decodeDataUriImageBitmap` to `Dispatchers.Default` via `produceState` with an `LruCache<String, ImageBitmap>(32)`!
6. **Wallpaper Redraw Allocations (`ChatThemesAndWallpapers.kt:196`)**
   - `Canvas` allocates paths/paints on every frame during scroll.
   - **Fix:** Convert to `Modifier.drawWithCache { ... }` so paths, brushes, and gradients are cached until size/theme changes.
7. **Room Thrashing & 8× Redundant `distinctBy { it.id }` (`CardinalRepository.kt:920,1110-1120` & `ChatDetailScreen.kt`)**
   - `CardinalRepository.cacheMessages` upserts unchanged rows on every 3s poll, invalidating Room's `Flow` and causing the entire `LazyColumn` to diff!
   - `syncTick` loops individual `upsert` calls outside a single `withTransaction {}` block.
   - `ChatDetailScreen.kt` runs `state.messages.distinctBy { it.id }` **8 separate times** during a single composition!
   - **Fix:**
     - Wrap `syncTick` DB writes in `db.withTransaction { ... }`.
     - In `cacheMessages`, compare serialized JSON (or `updatedAt` + `reactions` + `isRead` + `viewsCount` hash) against existing rows and ONLY upsert rows that actually changed.
     - Compute `val uniqueMessages = remember(state.messages) { state.messages.distinctBy { it.id } }` ONCE in `ChatDetailScreen` and reuse it everywhere.
8. **Hidden Bugs Found in Audit (Fix ALL of Them)**
   - **`ChatDetailScreen.kt:580, 629`**: Uses `chatId` instead of `effectiveChatId` when indexing scroll position / state maps, causing wrong scroll restoration when opening a chat via preview/username! Replace `chatId` with `effectiveChatId`.
   - **`NetworkModule.kt:211`**: `HttpLoggingInterceptor.Level.BODY` (or full logging) is active even in release builds — leaks auth tokens and stalls main/IO throughput on large JSON sync payloads! Gate logging strictly behind `if (BuildConfig.DEBUG) Level.BASIC else Level.NONE`.
   - **`app/build.gradle.kts`**: Ensure release build uses `isMinifyEnabled = true` + `isShrinkResources = true` (with proper Gson/Retrofit/Room ProGuard rules in `proguard-rules.pro` so DTOs never get stripped) OR at minimum configure clean R8 rules + Compose stability config (`compose_compiler_config.conf`) so Compose skips unchanged `MessageBubble`s.

---

## Workstream 5 & 6 — Sleek Telegram Reaction Pills + Double-Tap Quick `❤️` Heart Reaction

### Audit Findings
- `ChatDetailScreen.kt:4521-4555`: Reaction pills are `24.dp` tall but Material3 `Surface(onClick = ...)` applies `minimumInteractiveComponentSize()` (`48.dp`), bloating gaps between bubbles and making reaction rows look clunky and misaligned!
- `MessageBubble` (`ChatDetailScreen.kt:4054`) and `RichMessageText` (`CardinalComponents.kt:1485`) have NO `onDoubleClick` / `onDoubleTap` handler!

### Required Changes
1. **Sleek Reaction Pills (`ChatDetailScreen.kt:4521-4555`)**:
   - Wrap the reaction row in `CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified)` and render compact, crisp Telegram-style pill chips (`RoundedCornerShape(50)`, `height = 26.dp`, `padding(horizontal = 8.dp, vertical = 3.dp)`, subtle translucent fill matching bubble polarity, crisp `1.dp` border when `reactedByMe`, animated scale spring `animateFloatAsState` when toggled, Persian formatted count).
   - Use `FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp))` so multi-reaction rows wrap gracefully inside the bubble.
2. **Double-Tap Quick `❤️` Reaction + Heart Burst Animation**:
   - In `MessageBubble` (`ChatDetailScreen.kt:4054`), wire `combinedClickable(onClick = ..., onLongClick = ..., onDoubleClick = { onQuickReact(msg) })`.
   - In `RichMessageText` (`CardinalComponents.kt:1485`), upgrade `detectTapGestures` to pass `onDoubleTap = { onDoubleTap?.invoke() }` so double-tapping directly on message text ALSO triggers the quick heart reaction (without stealing single-tap link clicks!).
   - `onQuickReact(msg)`:
     - Check `chat?.reactionsMode != "none"` and `!msg.isDeleted && msg.messageType != "system"`.
     - Choose `"❤️"` (or `allowedReactions.first()` if `reactionsMode == "some"` and `"❤️"` is not in `allowedReactions`).
     - Trigger `HapticFeedbackType.TextHandleMove` (subtle haptic pop).
     - Show a 600ms animated floating `❤️` burst (`scale 0.4f -> 1.25f -> 1.4f`, `alpha 0f -> 1f -> 0f`, rising `-28.dp`) right over the bubble!
     - Call `viewModel.toggleReaction(msg.id, quickEmoji)` with instant optimistic UI update.

---

## Workstream 7 — Real Persian Italic (`*text*` & `__text__`), Selection-Menu Formatting, & 2-Second Hold on Send for Scheduled Send

### Critical Root Cause Found in Audit (Font & Markdown!)
1. **Static `vazirmatn.ttf` Disables Fake-Bold & Fake-Italic in Skia!**
   - We inspected `app/src/main/res/font/vazirmatn.ttf`: it is `33,744` bytes, **static Regular only** (`has fvar: False`).
   - `Type.kt:12-18` maps `FontWeight.Normal`, `FontWeight.Medium`, `FontWeight.SemiBold`, and `FontWeight.Bold` ALL to the exact same `R.font.vazirmatn` file! Because Compose sees an explicit entry for `FontWeight.Bold` and `FontStyle.Italic`, Skia assumes the font already has those glyphs and **suppresses synthetic bold/italic**, so italic text renders completely upright!
2. **Markdown Mismatch Between Composer and Parser!**
   - `ChatDetailScreen.kt:1592` wraps italic text as `__text__`, while `CardinalComponents.kt:1627` renders `__text__` as **Underline** instead of **Italic** — and `*text*` isn't rendered as Italic at all!

### Required Changes
1. **Fix `Type.kt` (`app/src/main/java/com/example/ui/theme/Type.kt:12-18`)**:
   - Declare ONLY the actual font weight present in `res/font/vazirmatn.ttf`:
     ```kotlin
     val VazirmatnFontFamily = FontFamily(
       Font(R.font.vazirmatn, weight = FontWeight.Normal, style = FontStyle.Normal)
     )
     ```
     (Or bundle true `vazirmatn_bold.ttf` + `vazirmatn_medium.ttf` if available, keeping only real files mapped to their real weights so Android Skia synthesizes bold cleanly when no bold file exists.)
2. **Fix Italic Parsing & True Slanted Rendering (`CardinalComponents.kt:1545-1645`)**:
   - Parse BOTH `*text*` (single asterisk, not `**`) AND `__text__` as Italic!
   - Render Italic `SpanStyle` with BOTH `fontStyle = FontStyle.Italic` **AND** `textGeometricTransform = TextGeometricTransform(skewX = -0.22f)`! That guarantees unmistakably crisp, genuine Persian italic slant on every Android device even with static `vazirmatn.ttf`!
   - Make `**text**` render with `fontWeight = FontWeight.Bold`, `~~text~~` with `TextDecoration.LineThrough`, `` `code` `` with monospace + tinted background, `||spoiler||` with tap-to-reveal spoiler mask, and `> quote` with quote styling.
3. **Move Text Formatting Into Text-Selection Action Menu (Remove Cluttered Toolbar Row)**:
   - Remove the permanent/toggleable inline formatting icon strip from cluttering the composer bar.
   - Instead, provide a custom `TextToolbar` via `CompositionLocalProvider(LocalTextToolbar provides cardinalFormattingTextToolbar)` around the composer `BasicTextField`/`TextField` (OR a sleek floating Telegram-style contextual popup pill that automatically appears right above the composer whenever `draftFieldValue.selection.length > 0`) with actions:
     - **بولد (`**...**`)**
     - **مورب (`*...*`)** *(emits `*text*` for 100% Web v3.5.1 parity!)*
     - **خط‌خورده (`~~...~~`)**
     - **تک‌فاصله (`` `...` ``)**
     - **اسپویلر (`||...||`)**
     - **نقل‌قول (`> ...`)**
     - Plus standard Cut / Copy / Paste!
   - Note: Keep the composer clean when no text is selected — formatting options appear strictly when the user selects text!
4. **Move Scheduled Send to 2-Second Long-Press on the Send Button (`ChatDetailScreen.kt:1824-1890`)**:
   - Remove the separate clock/schedule icon button from the composer row.
   - On the Send button (`sendBtn`), attach a custom `pointerInput` press-and-hold detector:
     - Tap (`< 2000ms`): immediately sends the message (`handleSend()`).
     - Hold continuously for **`2000ms` (2 seconds)** while draft text is non-empty and not in edit mode:
       - Show a smooth circular progress ring growing around the Send button from `250ms` to `2000ms` so the user feels the hold filling up!
       - At `2000ms`: trigger `HapticFeedbackType.LongPress` and open the existing **Scheduled Send** date/time picker sheet (`showScheduleDialog = true`)!
       - Cancel cleanly if finger lifts or drags off before `2000ms`.

---

## Workstream 8 & 12 — Modern Telegram-Style RTL Composer (Send on Right + Attach Beside It)

### Required Layout (`ChatDetailScreen.kt:1697-1840`)
Inside RTL (`LayoutDirection.Rtl`), `Row` places the **first child on the RIGHT (Start)** and the **last child on the LEFT (End)**. Design the composer bar cleanly as a modern floating pill bar:

1. **Rightmost (RTL Start): Circular Send Button (`44.dp`, accent blue gradient/solid)**
   - Supports tap = Send, 2-second hold (with animated progress ring) = Scheduled Send.
   - Smoothly animates scale/icon between Send (when text non-empty) and subtle disabled/voice-or-silent cue when empty.
2. **Immediately Next to Send (Right Side): Attach Media IconButton (`40.dp`)**
   - Paperclip icon right next to Send so the user's right thumb reaches both Send and Attach effortlessly!
   - Opens the media/link/poll/contact attachment sheet (putting Poll + Silent toggle cleanly inside the attachment sheet or subtle pill action so the composer bar NEVER feels overcrowded!).
3. **Center (`Modifier.weight(1f)`): Sleek Rounded Pill Input (`RoundedCornerShape(24.dp)`)**
   - Elevated subtle surface background (`extColors.composerInputBg`) with thin `1.dp` focus border.
   - `BasicTextField` with smooth 1–5 line auto-grow, crisp Persian placeholder `"پیام بنویسید..."`, RTL cursor alignment, and subtle character counter only when `length > 3500`.
   - Inside the Left (End) edge of the pill: **Emoji / Sticker Toggle Button** (`Icons.Outlined.SentimentSatisfied`).
4. Keep Reply / Edit preview banner (`composerContextBar`) cleanly docked directly above the pill with smooth `AnimatedVisibility` slide+fade.

---

## Workstream 9 — Fix `"X پیام جدید"` Unread Divider Accuracy (Eliminate Race Condition)

### Root Cause Found in Audit (`ChatViewModel.kt:269-385`)
1. Room Step 2 observer (`:331-333`) calls `captureUnreadSnapshotOnce(currentSt.chat, msgs)` on **stale cached Room data** and permanently sets `unreadSnapshotCaptured = true` even when `unreadCount == 0` or only 1 of 2 new messages is cached!
2. Step 2 (`:349-353`) IMMEDIATELY calls `repo.markRead(targetChatId, latestId)` **BEFORE** Step 3's `repo.getChatDetail(targetChatId)` and `repo.syncChatMessagesDelta(targetChatId)` finish! So when 2 messages arrive spaced apart in time, opening the chat marks message #1 read on the server before `getChatDetail` reads the unread count, resulting in `"1 پیام جدید"` instead of `"2 پیام جدید"` (or wrong placement)!

### Required Fix
1. **`app/src/main/java/com/example/data/model/ApiModels.kt`**:
   - Add to `MessagesResponse`:
     ```kotlin
     @SerializedName("my_last_read_message_id") val myLastReadMessageId: Long? = null,
     @SerializedName("my_unread_count") val myUnreadCount: Int? = null,
     ```
2. **`app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt`**:
   - Add `private var initialServerSyncCompleted = false`.
   - In Step 2 (Room `collect`), **DO NOT** call `repo.markRead(...)` while `!initialServerSyncCompleted`, and **DO NOT** lock `unreadSnapshotCaptured = true` on `unreadCount <= 0` while `!initialServerSyncCompleted`.
   - In Step 3, AFTER `getChatDetail` AND `syncChatMessagesDelta`/`refreshChannelLatestWindow` succeed:
     1. Determine authoritative cursor & count:
        - Prefer `msgRes.data.myLastReadMessageId` and `msgRes.data.myUnreadCount` when non-null (from Backend v3.5.1).
        - Fallback to `loadedChat?.lastReadMessageId` and `loadedChat?.unreadCount`.
     2. Read the freshly updated full message list from `_uiState.value.messages` (or Room).
     3. Compute the exact unread messages (`val unreadIncoming = fullMsgs.filter { !it.isMine && it.id > effectiveCursor }`).
        - If `effectiveCursor > 0L` and `unreadIncoming.isNotEmpty()`:
          - `sessionUnreadAfterId = effectiveCursor`
          - `sessionUnreadCount = maxOf(authoritativeUnreadCount, unreadIncoming.size)`
        - Else if `authoritativeUnreadCount > 0`:
          - Find the `authoritativeUnreadCount`-th newest incoming message (`oldestUnread`) and set `sessionUnreadAfterId = (oldestUnread.id - 1L).coerceAtLeast(0L)` and `sessionUnreadCount = authoritativeUnreadCount`.
     4. Set `unreadSnapshotCaptured = true` and `initialServerSyncCompleted = true`.
     5. **ONLY NOW** call `repo.markRead(targetChatId, latestId)` so the server unread counter clears cleanly AFTER the divider snapshot is safely captured!
3. **`ChatDetailScreen.kt`**:
   - Verify the divider renders strictly BEFORE the first incoming message with `id > sessionUnreadAfterId` (accounting for `reverseLayout = true` in the `LazyColumn`!), displaying `"${Formatters.formatInt(sessionUnreadCount)} پیام جدید"`, and auto-scrolls smoothly to put that divider into view when opening an unread chat!

---

## Workstream 10 — Channel Right-Side Quick-Forward Button

### Required Change (`ChatDetailScreen.kt` — `MessageBubble` / `MessageRow`)
- For any channel post (`chat?.type == "channel" && !msg.isDeleted && chat.protectContent != true && msg.messageType != "system"`):
  - Render a compact, sleek translucent circular Quick-Forward button (`34.dp`, `CircleShape`, `Color.Black.copy(alpha = 0.36f)`, white `Icons.AutoMirrored.Filled.Forward` / curved share arrow `18.dp`) positioned on the **RIGHT side (RTL Start)** of the channel message bubble, aligned to `Alignment.Bottom` beside the bubble!
  - Tapping it immediately opens the upgraded Forward Bottom Sheet (`forwardMessageIds = listOf(msg.id)`), identical to Telegram channels!
  - Do NOT render it if `chat.protectContent == true` or in private/group chats.

---

## Workstream 11 — Upgrade Forward Dialog to a Modern Telegram-Style Forward Bottom Sheet

### Audit Finding (`ChatDetailScreen.kt:3278-3306`)
Currently a bare `CardinalAlertDialog` with plain text `ListItem(headlineContent = { Text(...) })` — no avatars, no search bar, no subtitles, no Saved Messages pinning, and no filtering of read-only channels (`canPost == false`)!

### Required Replacement (`ForwardMessagesBottomSheet`)
Replace lines `3278-3306` in `ChatDetailScreen.kt` with a polished `ModalBottomSheet`:
1. **Header:** Title (`"بازارسال پیام"` or `"بازارسال X پیام"`) + subtitle badge.
2. **Live Search Field:** Rounded pill search bar (`"جست‌وجو در گفت‌وگوها، گروه‌ها و کانال‌ها..."`) filtering by chat title, `@username`, and peer full name.
3. **Smart Target Filtering & Sorting:**
   - Exclude support bot (`isSupportBotChat()`), banned chats (`isBanned == true`), read-only channels (`type == "channel" && canPost == false`), and blocked private chats (`isBlockedByMe || hasBlockedMe`).
   - Always pin **«پیام‌های ذخیره‌شده» (`type == "saved"`)** first at the top!
4. **Rich Chat Rows:**
   - `CardinalAvatar(size = 44.dp)` with online dot & VIP ring.
   - Title + `VerifiedBadgesRow` (blue/gold badges).
   - Subtitle: `"پیام‌های شخصی شما"` / `"X عضو"` / `"X مشترک"` / `"@username"`.
   - Clean trailing accent send chip or tap-to-select (bonus: allow multi-target checkboxes with a bottom **"ارسال به X گفت‌وگو"** button, or instant single-tap send with smooth feedback!).

---

## Workstream 13 — Hardware Back & Top-Bar Back Close In-Chat Search First

### Audit Finding (`ChatDetailScreen.kt:927`)
`BackHandler` currently exits the chat screen directly even while `isSearchOpen == true`!

### Required Fix (`ChatDetailScreen.kt`)
1. Update the `BackHandler` priority chain inside `ChatDetailScreen`:
   ```kotlin
   BackHandler(enabled = isSelectionMode || isSearchOpen || showEmojiPanel || showAttachSheet || zoomedAvatarUrl != null) {
     when {
       zoomedAvatarUrl != null -> zoomedAvatarUrl = null
       isSelectionMode -> exitSelectionMode()
       isSearchOpen -> {
         isSearchOpen = false
         searchQuery = ""
         viewModel.clearInChatSearch()
       }
       showEmojiPanel -> showEmojiPanel = false
       showAttachSheet -> showAttachSheet = false
     }
   }
   ```
2. Also in the in-chat search top bar's Back/Close button, clear `searchQuery`, call `viewModel.clearInChatSearch()`, and set `isSearchOpen = false` WITHOUT invoking `onBack()` (never leave the chat when dismissing search!).

---

## Final Verification Checklist (Run Before Reporting Done)

1. `./gradlew :app:assembleDebug` and `./gradlew :app:assembleRelease` complete with **0 errors**.
2. Manual/Instrumented checks:
   - [ ] Tap a Sponsored Ad pointing to `https://best-zone.ir/messenger/#join=CODE` → shows loading modal → opens read-only Private Invite Preview (or fallback join confirmation on 404/405), never fails silently or opens external Chrome.
   - [ ] Tap an inline `#join=CODE` link inside a chat message or channel bio → opens read-only Private Invite Preview in-app.
   - [ ] Tap profile avatar in `ChatInfoScreen`, `UserProfilePreviewDialog`, and `ProfileAndSettingsScreen` → opens fullscreen pinch-to-zoom `AvatarLightboxDialog`.
   - [ ] Send `*متن مورب*` and `__متن مورب۲__` → BOTH render visibly slanted in Persian (`Vazirmatn`) without breaking `**بولد**` or `||اسپویلر||`.
   - [ ] Select text in composer → formatting options appear in selection toolbar/floating menu (no cluttered always-visible formatting strip); Italic wraps with `*text*`.
   - [ ] Hold Send button for 2 seconds → circular progress fills → haptic fires → Scheduled Send sheet opens.
   - [ ] Composer bar has Send on the **Right**, Attach immediately beside it, modern pill input with Emoji on the Left.
   - [ ] Double-tap any message bubble (or text inside bubble) → floating `❤️` heart burst + quick `❤️` reaction toggled cleanly; reaction pills are sleek & compact (`26.dp`, no `48.dp` bloat).
   - [ ] Receive 2 unread messages separated by 2+ minutes, then open the chat → divider displays **`"2 پیام جدید"`** right BEFORE the 1st unread message!
   - [ ] Open a non-protected channel → sleek circular Quick-Forward button sits on the **Right** of each channel post → tapping it opens the upgraded Forward Bottom Sheet with avatars, badges, Saved Messages first, search, and read-only channels excluded.
   - [ ] Open in-chat search, press Android Back → closes search bar ONLY and stays inside the chat!
   - [ ] Scroll a 200+ message chat while typing & syncing every 3s → zero visible jank, no `IntrinsicSize.Max` stutter, no main-thread Base64 decode, no HTTP body logging in release builds.
