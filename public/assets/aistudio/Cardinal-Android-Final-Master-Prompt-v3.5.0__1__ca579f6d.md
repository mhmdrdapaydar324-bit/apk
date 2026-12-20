# Cardinal Messenger (کاردینال) — Final Master Android Engineering & Design Prompt v3.5.0
## 100% Self-Contained, Full-Repo Audited Upgrade Spec (`mhmdrdapaydar324-bit/apk` → Server v3.5.0)

> **Verified Repository Context**:
> - **Package**: `com.example` (`applicationId = "com.aistudio.cardinal.mrxvkp"`, `minSdk = 24`, `compileSdk = 37`)
> - **Tech Stack**: Jetpack Compose (BOM `2026.06.01`), Navigation Compose, Room (`CardinalDatabase` v2 storing JSON in `CachedChatEntity`/`CachedMessageEntity`), DataStore Preferences (`SessionPreferences`), Retrofit 2.12 + **Moshi 1.15.2 (`@Json(name = "...")` + `@JsonClass(generateAdapter = true)` + KSP)**, Coil 2.7 (`CardinalApplication`), Coroutines/StateFlow.
> - **Target Server**: Cardinal Messenger Server **v3.5.0** (`https://best-zone.ir/messenger/api/v1/`).
> - **Scope**: This is the **SINGLE FINAL PROMPT** consolidating:
>   - All v3.4.6 features (Live Ads in-app deep-links, Private Invite preview, Zero-Lag Keyboard/IME↔Emoji swap, ZWNJ/LTR hashtags, Smart File Cards, Error Sanitization)
>   - All 17 user-reported requirements & all 4 video-audited UI glitches
>   - All hidden crash risks (`!!`), `SimpleDateFormat` main-thread GC churn, Jalali calendar fixes, Persian copy/digit consistency, and Telegram-grade UI/UX design polish discovered across all 33 Kotlin files.
> - **Strict Rules**:
>   1. Use **Moshi (`@Json`, `@JsonClass(generateAdapter = true)`)** — NEVER `kotlinx.serialization`.
>   2. NEVER modify `signingConfigs` in `app/build.gradle.kts`.
>   3. Implement EVERY section completely — ZERO stubs, ZERO `TODO`s.
>   4. Run `./gradlew assembleDebug` (and unit tests) and verify **0 compile errors** before finishing.

---

## SECTION 1 — DATA MODELS, RETROFIT API & NETWORK HARDENING (Server v3.5.0 Sync)

### 1.1 `app/src/main/java/com/example/data/model/ApiModels.kt`
Update these **Moshi** DTOs to match Server **v3.5.0**:

1. **Upgrade `ForwardInfoDto` (line 348)**:
   ```kotlin
   @JsonClass(generateAdapter = true)
   data class ForwardInfoDto(
     @Json(name = "user_id") val userId: Long? = null,
     val username: String? = null,
     val name: String? = null,
     @Json(name = "chat_id") val chatId: Long? = null,
     @Json(name = "chat_type") val chatType: String? = null,         // "channel" | "group" | null
     @Json(name = "chat_title") val chatTitle: String? = null,
     @Json(name = "chat_username") val chatUsername: String? = null,
     @Json(name = "is_public") val isPublic: Boolean = false,
     @Json(name = "is_member") val isMember: Boolean = false,
     @Json(name = "message_id") val messageId: Long? = null,
     @Json(name = "can_open") val canOpen: Boolean = false,
     @Json(name = "target_kind") val targetKind: String = "none",    // "channel_post" | "group_post" | "user" | "none"
   )
   ```
2. **Upgrade `AdDto` (line 419)**:
   ```kotlin
   @Json(name = "target_kind") val targetKind: String? = null,       // "mention" | "invite" | "external"
   @Json(name = "target_handle") val targetHandle: String? = null,
   @Json(name = "target_invite_code") val targetInviteCode: String? = null,
   ```
3. **Upgrade `MessagesResponseDto` (line 532)**:
   ```kotlin
   @Json(name = "is_around") val isAround: Boolean = false,
   @Json(name = "around_id") val aroundId: Long? = null,
   @Json(name = "target_found") val targetFound: Boolean? = null,
   @Json(name = "has_more_before") val hasMoreBefore: Boolean? = null,
   @Json(name = "has_more_after") val hasMoreAfter: Boolean? = null,
   ```
4. **Upgrade `PublicChatPreviewResponseDto` (line 571)**:
   ```kotlin
   @Json(name = "invite_code") val inviteCode: String? = null,
   @Json(name = "around_id") val aroundId: Long? = null,
   @Json(name = "target_found") val targetFound: Boolean? = null,
   @Json(name = "has_more_before") val hasMoreBefore: Boolean? = null,
   @Json(name = "has_more_after") val hasMoreAfter: Boolean? = null,
   ```
5. **Upgrade `ResolveResponseDto` (line 582) & `UserWrapperDto` (line 595)**:
   ```kotlin
   // In ResolveResponseDto:
   @Json(name = "existing_chat_has_messages") val existingChatHasMessages: Boolean = false,

   // In UserWrapperDto:
   @JsonClass(generateAdapter = true)
   data class UserWrapperDto(
     val user: UserDto,
     @Json(name = "existing_chat_id") val existingChatId: Long? = null,
     @Json(name = "existing_chat_has_messages") val existingChatHasMessages: Boolean = false,
   )
   ```
6. Add helper extension on `ChatDto`:
   ```kotlin
   fun ChatDto.canChangeChatSettings(): Boolean =
     type == "private" || type == "saved" || myRole == "owner" || (myPermissions?.get("can_change_info") == true)
   ```

### 1.2 `app/src/main/java/com/example/data/remote/CardinalApiService.kt`
1. `getMessages` (line 299) — add `@Query("around_id") aroundId: Long? = null`.
2. `previewPublicChat` (line 138) — add `@Query("around_id") aroundId: Long? = null`.
3. Add read-only private invite preview endpoint:
   ```kotlin
   @GET("chats/invite/{code}")
   suspend fun previewByInvite(@Path("code") code: String): Response<ApiEnvelope<PublicChatPreviewResponseDto>>
   ```

### 1.3 `app/src/main/java/com/example/data/remote/NetworkModule.kt` & `CardinalRepository.kt`
1. **`NetworkModule.kt`**:
   - Update `User-Agent` (line 196) to `"CardinalAndroid/3.5.0 (Android)"`.
   - Add `sanitizeServerError(raw: String?, httpCode: Int): String` inside `parseResponse(...)` so NO raw path or SQL error (`/home/`, `.php`, `SQLSTATE`, `PDOException`, `Fatal error`, `Stack trace`) EVER leaks to UI — map `503`/`SERVICE_BUSY` to `"سرور لحظه‌ای شلوغ است؛ لطفاً چند ثانیه بعد دوباره تلاش کنید."` and 5xx leaks to `"خطای موقت در سرور کاردینال رخ داد."`.
2. **`CardinalRepository.kt`**:
   - Add `loadMessagesAround(chatId, aroundId, limit = 40)`, `loadNewerMessages(chatId, afterId, limit = 40)`, `previewByInvite(code)`, and add `aroundId: Long? = null` to `previewPublicChat(...)`.
   - In `joinChat(id)` and `joinByInvite(code)`: auto-retry **once after `500ms`** on HTTP `503` / `SERVICE_BUSY`.
   - In `observeCachedChats` (line 47): filter out empty 0-message private chats (`!(it.type == "private" && it.lastMessage == null)`).
   - Add `suspend fun deleteOrLeaveChatsBatch(chats: List<ChatDto>)` executing `deleteChat` (private) / `leaveChat` (group/channel) on `Dispatchers.IO`, skipping protected/mandatory chats, then doing ONE `refreshChats()`.

---

## SECTION 2 — CRASH SAFETY, FORMATTER PERFORMANCE, JALALI DATES & PERSIAN COPY CLEANUP

### 2.1 Eliminate All 5 Unsafe `!!` Crash Risks (`NullPointerException`)
Fix EVERY non-null assertion found in the repo:
- `ChatInfoScreen.kt` lines **`325`, `416`, `575`, `596`**: replace `peerProfile!!`, `peerProfile!!.phone!!`, `peerProfile!!.birthDate!!` with safe local `val p = peerProfile` / `?.let` bindings.
- `HomeScreen.kt` line **`2279`**: replace `lastMsg!!.senderName!!.trim()` with `val senderLabel = lastMsg?.senderName?.trim()?.ifBlank { null }` guarded safely.

### 2.2 Eliminate Main-Thread `SimpleDateFormat` GC Churn & Use Jalali Calendar (`Formatters.kt`)
**Exact Root Cause Found**: `Formatters.kt` lines `97`, `111`, `132`, `159`, `305`, `417`, `488`, `492` allocate a BRAND-NEW `SimpleDateFormat` + `TimeZone` + `Calendar` on EVERY `MessageBubble` and `ChatListRow` composition during scrolling, AND lines `132` & `159` show Gregorian `MM/dd` / `yyyy/MM/dd` even though `gregorianToJalali()` already exists at line 274!

**Required Fix in `Formatters.kt`**:
1. Cache parsed ISO timestamps in a thread-safe `android.util.LruCache<String, Long>(1024)` inside `parseIsoMillis(iso)`.
2. Cache `TimeZone.getTimeZone("Asia/Tehran")`, `TimeZone.getTimeZone("UTC")`, and `ThreadLocal<SimpleDateFormat>` instances for `"HH:mm"`, `"yyyy-MM-dd'T'HH:mm:ss'Z'"`, etc. — **ZERO** per-row `SimpleDateFormat` allocations during scroll!
3. Upgrade `formatShortDateTime(iso)` (line 132) and `formatDayHeader(iso)` (line 159) to use the existing `gregorianToJalali()` + `persianMonths` (`"۲۷ آذر"` for same-year dates, `"۲۷ آذر ۱۴۰۵"` for older years) instead of Gregorian `2026/12/18`!

### 2.3 Persian Wording, Digits & Version Standardization
- Unify ALL `"هدایت"` / `"هدایت‌شده"` / `"فوروارد"` wording cleanly to standard Telegram-Persian **`بازارسال`**:
  - `ChatDetailScreen.kt:3692`: `"بازارسال شده از ${ff.name ?: "کاربر"}"`
  - `ChatDetailScreen.kt:2953–2954`: `"بازارسال پیام به..."` / `"بازارسال ${Formatters.formatInt(fwdIds.size)} پیام به..."`
  - `ChatDetailScreen.kt:2762`: `"بازارسال"`
  - `ChatViewModel.kt:878, 901, 903`: `"پیام با موفقیت بازارسال شد."` / `"${Formatters.formatInt(successCount)} پیام بازارسال شد."` (fixes raw English digits `$successCount`!).
  - `ProfileAndSettingsScreen.kt:759` (Issue #15): rename `"لینک فرستنده در فوروارد"` to **`پیام‌های بازارسال‌شده (نمایش حساب من در فوروارد)`** with subtitle `"چه کسانی با کلیک روی نام شما در پیام‌های بازارسال‌شده بتوانند به حساب شما دسترسی پیدا کنند؟"` (`همه` / `مخاطبین من` / `هیچ‌کس`).
- Update Drawer footer (`HomeScreen.kt:429`) from `"کاردینال — نسخه 3.4.5"` to **`"کاردینال — نسخه 3.5.0"`**.
- In `ContactsScreen.kt:111`: debounce `loadContacts(it)` by `220ms` using a cancellable `Job` (fixes search out-of-order race) and remove `.animateItem()` at line `203`.

---

## SECTION 3 — REMOVE INTRUSIVE PERSISTENT NOTIFICATION & PERSIST HEAVY AVATARS (Issues #4, #6)

### 3.1 `SessionPreferences.kt` Additions
Add 3 DataStore keys:
1. `downloadedHeavyAvatarsFlow: Flow<Set<String>>` + `markHeavyAvatarDownloaded(url: String)` + `clearDownloadedHeavyAvatars()`
2. `backgroundSyncEnabledFlow: Flow<Boolean>` (default **`false`**!) + `setBackgroundSyncEnabled(enabled: Boolean)`
3. `imeHeightPxFlow: Flow<Int>` + `saveImeHeightPx(heightPx: Int)`

### 3.2 Eliminate Permanent `"دریافت اعلان پیام‌های جدید فعال است"` Banner (Issue #4)
**Exact Root Cause**: `MainActivity.kt:95–121` starts `CardinalSyncService` unconditionally on launch & every `ON_RESUME`, pinning `CardinalSyncService.kt:79`'s `"دریافت اعلان پیام‌های جدید فعال است"` permanently in the status bar.
- **Fix**:
  1. In `MainActivity.kt`: NEVER start `CardinalSyncService` when `backgroundSyncEnabled == false` (default). Even if the user explicitly enables it in Settings, stop `CardinalSyncService` while the app is in foreground (`ON_RESUME` — `CardinalSyncEngine` handles foreground sync with ZERO status-bar notification!) and only start it in background (`ON_PAUSE`/`ON_STOP`) if opted in.
  2. In `ProfileAndSettingsScreen.kt` (Notifications section around line 391): add an opt-in Switch **"همگام‌سازی دائم در پس‌زمینه (اعلان فوری خارج از برنامه)"** (default **OFF**).

### 3.3 Persist Downloaded Heavy Avatars (`>1MB`) Permanently (Issue #6)
**Exact Root Cause**: `CardinalComponents.kt:277` used `var userRequestedHeavyLoad by remember(resolvedUrl) { mutableStateOf(false) }` which resets immediately on leaving the screen, and `CardinalApplication.kt:75` had only 50MB Coil disk cache + global `.crossfade(200)`.
- **Fix**:
  1. **`CardinalApplication.kt`**: Increase Coil `DiskCache` to **`150L * 1024L * 1024L` (150 MB)** (`cardinal_image_cache_v3`), set `MemoryCache` to `0.25`, remove global `.crossfade(200)` (zero flicker on recycled rows!), and enable hardware bitmaps (`allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)`).
  2. **`CardinalComponents.kt` + `MainActivity.kt`**: Provide `LocalDownloadedHeavyAvatars` and `LocalOnMarkHeavyAvatarDownloaded` via `CompositionLocalProvider` at app root (backed by `SessionPreferences.downloadedHeavyAvatarsFlow`). Inside `CardinalAvatar`, derive `userRequestedHeavyLoad = (resolvedUrl in downloadedAvatars) || sessionRequested`, and persist `onMarkDownloaded(resolvedUrl)` on tap!
  3. **`ProfileAndSettingsScreen.kt`**: Add **"پاک کردن کش تصاویر و آواتارها"** button (clears Coil memory+disk cache & calls `prefs.clearDownloadedHeavyAvatars()`).

---

## SECTION 4 — ZERO-LAG KEYBOARD, 0.0PX EMOJI SWAP, AUTO-OPEN ON REPLY & APP-WIDE SMOOTHNESS (Issues #8, #16, #17 + Video Fixes)

### 4.1 `AndroidManifest.xml` (Line 25)
Change `MainActivity` to:
```xml
android:windowSoftInputMode="adjustNothing"
```

### 4.2 Zero-Recomposition Keyboard & 0.0px IME ↔ Emoji Swap (`ChatDetailScreen.kt` + `CardinalEmojiPanel.kt`)
**Exact Root Causes Found**:
- `ChatDetailScreen.kt:475–483` reads `WindowInsets.ime.getBottom(density)` at top-level, recomposing all 4,327 lines + every visible `MessageBubble` on EVERY keyboard frame!
- `ChatDetailScreen.kt:1259` applies `.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))` (causes double-padding with `UnifiedInputTray`!).
- `ChatViewModel.kt:329` & `ChatDetailScreen.kt:1636` mutate `ChatUiState.draftText` + write Room on EVERY keystroke with zero debounce!
- `ChatDetailScreen.kt:1650` (`onFocusChanged { if (focusState.isFocused) isEmojiOpen = false }`) collapses the emoji panel before IME opens → jump!

**Required Fix**:
1. **DELETE** `WindowInsets.ime.getBottom(density)` from top-level `ChatDetailScreen` (lines 475–483) and remove `WindowInsets.ime` from `line 1259` (keep only `navigationBars` handled inside `UnifiedInputTray`).
2. Extract **`ChatComposerAndTray(...)`** owning `draftFieldValue`, `trayMode: InputTrayMode` (`NONE`, `KEYBOARD`, `EMOJI`), `holdingHeightForImeOpen`, and an isolated **`UnifiedInputTray`** composable that reads `WindowInsets.ime` / `WindowInsets.navigationBars` ONLY inside `Modifier.layout { measurable, constraints -> ... }` (Layout-phase sizing → **0 recompositions** of `ChatDetailScreen` and `MessageList` during IME animation!).
   - Persist real keyboard height (`imeOnlyPx >= 140.dp`) to `SessionPreferences.saveImeHeightPx(...)` (fallback `285.dp`).
   - **`KEYBOARD → EMOJI`**: Pin `pinnedTrayHeightPx`, set `trayMode = EMOJI` FIRST, THEN call `keyboardController?.hide()` WITHOUT `focusManager.clearFocus()` → **0.0 px jump**!
   - **`EMOJI → KEYBOARD`** (on keyboard icon OR `BasicTextField` tap): Lock `holdingHeightForImeOpen = true` until `imePx >= pinnedTrayHeightPx * 0.85f` (or `350ms` timeout), set `trayMode = KEYBOARD`, call `composerFocusRequester.requestFocus()` + `keyboardController?.show()` → **0.0 px bounce**!
   - Remove `onFocusChanged { if (focusState.isFocused) isEmojiOpen = false }`.
   - `BackHandler(enabled = trayMode == InputTrayMode.EMOJI) { trayMode = InputTrayMode.NONE }`.
3. **Decouple Typing From `ChatUiState`**: Keep `draftFieldValue` strictly inside `ChatComposerAndTray` (pass `initialDraft` once; debounce `repo.saveDraft` by `400ms` on `Dispatchers.IO`).
4. **Auto-Open Keyboard Immediately on Reply (Issue #17 — Video 49.8s)**:
   - Whenever the user swipes-to-reply (`line 2042`) OR taps **"پاسخ"** (`line 2712`), observe `LaunchedEffect(state.replyTo?.id)` inside `ChatComposerAndTray`: switch `trayMode = InputTrayMode.KEYBOARD`, yield one frame (`withFrameNanos {}`), call `composerFocusRequester.requestFocus()`, AND call `keyboardController?.show()`!
5. **`CardinalEmojiPanel.kt` (Line 201 — Video 53.8s)**:
   - Change `if (recentEmojis.isNotEmpty()) "recent" else "smileys"` to **`if (recentEmojis.size >= 8) "recent" else "smileys"`**.
   - Use fixed `44.dp` cells with a cached `TextStyle` and `contentType = { "emoji" }` for sub-4ms opening.

### 4.3 0ms Instant Chat Open & Seamless Preview Join (`ChatViewModel.kt` — Video 11.0s & 39.8s)
- In `observeCacheAndSync()` (line 169): hydrate `cachedChat = repo.getCachedChat(uid, chatId)` FIRST on `Dispatchers.IO`, and set `isLoadingInitial = true` **ONLY** when `repo.getCachedMessageCount(chatId) == 0 && _uiState.value.messages.isEmpty()`!
- In `joinFromPreview()`: keep already-loaded preview posts on screen while silently transitioning to member mode — **ZERO blank flash or spinner!**
- In `CardinalSyncEngine.kt:173`: throttle full `repo.refreshChats()` to at most once per `4 seconds` (patching changed chat metadata locally immediately).

### 4.4 Zero-Lag Navigation Drawer (`HomeScreen.kt:203–320` — Issue #8)
- Add `@Immutable data class DrawerHeaderUiState(...)` + `drawerHeaderState: StateFlow<DrawerHeaderUiState>` (`distinctUntilChanged()`) in `MainViewModel`.
- Extract `ModalDrawerSheet` into an isolated `@Composable private fun CardinalDrawerSheetContent(...)` collecting ONLY `drawerHeaderState` — **ZERO** recompositions when `/sync` updates `chats`, `typingByChat`, or `onlineUsers`!

### 4.5 Fix Video-Audited Layout Glitches (`ChatInfoScreen.kt:900` & `SearchAndDiscoverScreen.kt:273, 441–466`)
- **Tab-Switch Overlap Corruption (Video 62.8s)**: REMOVE `.animateItem()` from `ChatInfoScreen.kt:902` (`LinkMediaCard`) and `SearchAndDiscoverScreen.kt:273` (`Column`) and use tab-scoped keys (`key = { "media_${mediaFilter}_${it.id}" }`).
- **Explore `همه` Tab Button Clipping (Video 71.7s)**: In `DiscoverSection` (`SearchAndDiscoverScreen.kt:396–470`), ensure the title/meta `Column` has `Modifier.weight(1f)` and the `مشاهده`/`عضو شدید` `FilledTonalButton` uses `contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)`, `heightIn(min = 34.dp)` (NO excess `minimumInteractiveComponentSize()` pushing past margin), and `Text(..., maxLines = 1, softWrap = false)` so it NEVER clips off-screen on compact phones!

---

## SECTION 5 — `@` MENTIONS, STICKY UNREAD DIVIDER, DISTANT JUMP (`around_id`), CLICKABLE FORWARDS, POST PERMALINKS & DELETE CONFIRMATION (Issues #3, #9, #10, #11, #12, #13, #14)

### 5.1 Fix Stuck `@` Mention/Reply Button Completely (Issue #3)
**Exact Root Causes Found**: `CardinalSyncEngine.kt:154` & `MainViewModel.kt:815` call `nextMap.remove(chatId)` when mentions reach 0 → `ChatDetailScreen.kt:490–498` falls back to stale `chat.unreadMentionsCount` (`ChatViewModel`'s `state.chat`!) so the `@` button NEVER disappears! Also `MainViewModel.kt:803` filtered `it != messageId` instead of `it > messageId`, and `ChatDetailScreen.kt:2146` captured a stale `displayedMessages` list in its callback!
- **Required Fix**:
  1. Keep explicit `UnreadMentionInfoDto(count = 0, messageIds = emptyList())` in `unreadMentionsByChat` when a chat's mentions clear AND immediately patch `CachedChatEntity` in Room (`unreadMentionsCount = remaining.size`, `unreadMentionMessageIds = remaining`).
  2. In `MainViewModel.markMentionRead(chatId, messageId)`: filter `it > messageId` (matching backend `<= messageId` cursor semantics!), apply optimistically immediately, then reconcile with `POST chats/{id}/mentions/read` response.
  3. In `CardinalSyncEngine.performSyncTick()`: prune deleted message IDs from `unreadMentionsByChat`, and send mention-aware notifications (`"@ ${senderName} به پیام شما پاسخ داد"` / `"@ ${senderName} شما را تگ کرد"`) EVEN when the group is muted!
  4. In `ChatDetailScreen.kt`: trust `mainState.unreadMentionsByChat[chatId]` whenever `chatId in mainState.unreadMentionsByChat` (even when empty!), hide `@` FAB immediately when `unreadMentionIds.isEmpty()`, jump to `unreadMentionIds.first()` via `viewModel.jumpToMessage(targetId)` (using reactive `pendingScrollToMessageId`, NEVER stale closure!), call `mainViewModel.markMentionRead(chatId, targetId)`, and auto-clear scrolled-past mentions via `snapshotFlow { listState.layoutInfo.visibleItemsInfo }.debounce(350)`.

### 5.2 Mandatory Confirmation Dialog Before Deleting Messages (`ChatDetailScreen.kt:2834` — Issue #9)
- Single-message `"حذف"` (`line 2834`) AND bulk-delete MUST open a destructive `CardinalAlertDialog` (`حذف پیام` / `حذف X پیام`, `"آیا از حذف همیشگی ... مطمئن هستید؟ این عمل قابل بازگشت نیست."`, red `حذف` vs neutral `لغو`) before calling `viewModel.deleteMessage` / `viewModel.bulkDeleteMessages`.

### 5.3 Open Unread Chat at First Unread Message + Sticky `"X پیام جدید"` Divider (Issue #10)
- Add `sessionUnreadAfterId: Long? = null` and `sessionUnreadCount: Int = 0` to `ChatUiState`.
- In `ChatViewModel.observeCacheAndSync()`, capture them ONCE from `cachedChat` / `loadedChat` BEFORE calling `markRead` (if unread messages exceed the latest 40, call `loadMessagesAround(chatId, sessionUnreadAfterId + 1)`!).
- **STICKY RULE**: Keep `"X پیام جدید"` divider visible for the ENTIRE visit (even after `markRead` fires or the user scrolls/sends) — clear ONLY when leaving `ChatDetailScreen`!
- In `ChatDetailScreen.kt:442`: on initial open, if the unread divider exists at index `unreadIdx` (above the oldest incoming message with `id > sessionUnreadAfterId`), call `listState.scrollToItem(unreadIdx)` instead of `listState.scrollToItem(0)`!

### 5.4 Jump to ANY Distant Pinned or Replied-To Message via `around_id` + `after_id` (Issues #11 & #12)
- Replace `ChatViewModel.jumpToMessage(targetMsgId)` (`lines 278–313` — remove the 6-page `before_id` loop!):
  - If `targetMsgId` is already loaded → set `pendingScrollToMessageId = targetMsgId` + highlight `1.8s`.
  - Else call **`repo.loadMessagesAround(chatId, aroundId = targetMsgId, limit = 40)`** → replace viewport window, set `isDetachedWindow = (res.data.hasMoreAfter == true)`, `hasMoreOlder = (res.data.hasMoreBefore ?: res.data.hasMore)`, `hasMoreNewer = (res.data.hasMoreAfter == true)`, pause overwriting `messages` from Room while `isDetachedWindow == true`, set `pendingScrollToMessageId = targetMsgId`, and highlight `1.8s`!
- Add `loadNewerMessages()` (`after_id` scrolling down) and `snapBackToLatest()` (triggered by Scroll-to-Bottom FAB whenever `isDetachedWindow == true`).
- Observe `state.pendingScrollToMessageId` via `LaunchedEffect(state.pendingScrollToMessageId, displayedMessages)` to scroll accurately after network loads. Wire Pinned Bar tap (#11), Reply Quote tap (#12), `@` FAB tap (#3), Search jump, and Permalink/Forward jumps to this!

### 5.5 Clickable `"بازارسال شده از ..."` Header & Public Channel Post Permalinks (Issues #13 & #14)
1. **Clickable Forward Header (`ChatDetailScreen.kt:3679–3695`)**:
   - When `ff.canOpen == true`, make `"بازارسال شده از ${ff.name}"` visually clickable (accent tint + subtle chevron).
   - Tap behavior:
     - `channel_post` / `group_post` → if member, open `"chat/${ff.chatId}?jumpTo=${ff.messageId ?: 0L}"` (or `jumpToMessage` if same chat); if public non-member, open `"chat/${ff.chatId}?isPreview=true&jumpTo=${ff.messageId ?: 0L}"` (passing `aroundId` to `previewPublicChat`!).
     - `user` → open shared **`UserProfilePreviewDialog(ff.userId)`** (honoring `forward_privacy`).
     - `!ff.canOpen` → toast `"دسترسی به منبع اصلی این پیام محدود شده است."`.
2. **Copy Post Link (`ChatDetailScreen.kt:2715–2733`)**:
   - On public channel posts (`chat.type == "channel" && chat.isPublic && !chat.channelUsername.isNullOrBlank()`), add **`کپی لینک پست`** copying `"https://best-zone.ir/messenger/#@${chat.channelUsername}/${menuMsg.id}"`.
3. **In-App Post Permalink Parsing (`CardinalComponents.kt:1496` + `MainActivity.kt:263`)**:
   - Detect `#@([a-zA-Z][a-zA-Z0-9_]{1,31})/(\d+)` inside URLs, bare text, and `Intent.ACTION_VIEW` deep-links → resolve handle and open that exact post (`jumpTo = postId`) in chat or public preview!

---

## SECTION 6 — PERMISSIONS, EASY LEAVE, LAZY PV CREATION, MULTI-SELECT CHAT LIST, LIVE ADS & RICH MEDIA (Issues #1, #2, #5, #7 + v3.4.6)

### 6.1 Easy-Access Leave & Permission-Gated Menus (Issues #1 & #2)
- **`ChatDetailScreen.kt` 3-Dot Menu (`lines 1015–1115`)**:
  - Show `تم رنگی چت` & `تایمر حذف خودکار` ONLY when `!isSupportBot && chat?.canChangeChatSettings() == true`.
  - Show `پیام‌های زمان‌بندی‌شده` ONLY when `!isSupportBot && chat?.canPost == true`.
  - Add **`خروج از کانال` / `خروج از گروه`** (red `BannedRed`, with confirmation dialog!) right inside the 3-dot menu for non-mandatory groups/channels.
- **`ChatInfoScreen.kt`**:
  - Gate `تم رنگی چت` & `حذف خودکار` (`lines 475–505`) behind `!currentChat.isSupportBotChat() && currentChat.canChangeChatSettings()`.
  - Move **`خروج از کانال` / `خروج از گروه`** (with confirmation dialog!) to the TOP quick-action bar / TopAppBar BEFORE the members & shared media tabs — NEVER buried below 50+ members or files!

### 6.2 Lazy Private Chat Creation — Profile Preview First, Create PV ONLY on First Sent Message (Issue #5)
1. Add shared global **`UserProfilePreviewDialog`** in `MainActivity.kt` (`mainViewModel.openUserProfilePreview(userId)` calling `GET users/{id}`): shows avatar (persisted heavy-avatar support), badges, status emoji, `@username`, online/last seen, bio, phone (if allowed), and full-width **`ارسال پیام`** CTA.
   - Tapping `ارسال پیام`: if `existingChatId != null && existingChatHasMessages` → navigate `"chat/$existingChatId"`; else → navigate **`"chat/0?pendingPeerId=${user.id}"`** (NO `POST chats/private`, NO Room entry!).
2. Add **Pending Peer Mode** (`chatId == 0L && pendingPeerId > 0L`) to `ChatDetailScreen` / `ChatViewModel`: shows peer header + empty prompt + composer, and calls `POST chats/private` **ONLY** when the user sends their first message (text, media link, or contact), then immediately sends the message and transitions smoothly to the real `chatId`!
3. Replace ALL 12 direct `startPrivateChat(...)` calls with `openUserProfilePreview`:
   `ChatDetailScreen.kt` (`2074`, `2081`, `3109`, `3197`), `ChatInfoScreen.kt` (`769`, `1234`), `ContactsScreen.kt` (`209`), `HomeScreen.kt` (`784`, `1365`, `1367`), `SearchAndDiscoverScreen.kt` (`287`), `MainActivity.kt` (`148`).

### 6.3 Multi-Select Mode on Main Chat List (`HomeScreen.kt:835, 890, 1035` — Issue #7)
- Long-pressing any `ChatListRow` enters **Multi-Select Mode** (`selectedChatIds: Set<Long>` with animated avatar checkmark & tinted row highlight) and swaps TopAppBar to a contextual multi-select bar:
  - Selected count + Close (`✕`)
  - **Pin/Unpin**, **Mute/Unmute**, **Archive**, **Mark Read**, **More (⋮ for single-chat sheet when 1 selected)**, and **Batch Delete PV / Leave Groups & Channels** (red icon + confirmation dialog summarizing counts and skipping protected/mandatory chats).
- `BackHandler(enabled = selectedChatIds.isNotEmpty()) { selectedChatIds = emptySet() }`.

### 6.4 Live Ads In-App Deep-Linking, Private Invite Preview, ZWNJ/LTR Hashtags & Smart File Cards (v3.4.6 Core)
1. **Live Ads & `#join=` Previews**: In `HomeScreen.kt:978`, `MainActivity.kt:254`, `ChatInfoScreen.kt:556`, parse `ad.targetKind` / `@handle` / `#@handle/postId` / `#join=CODE` via `AdTargetParser`:
   - `@handle` → open in-app via `resolveUsername` (NEVER external browser!).
   - `#join=CODE` → call `GET chats/invite/{code}` (`repo.previewByInvite(code)`) to show read-only **Private Invite Preview** with explicit **"عضویت"** CTA (NEVER blind auto-join!).
2. **ZWNJ & LTR Hashtags (`CardinalComponents.kt:1493, 1609, 1631`)**:
   - Hashtag regex: `(?<![\p{L}\p{N}_\u200C])#([\p{L}\p{N}_\u200C]{2,80})` (strip trailing `\u200C`).
   - Wrap `@mentions` and ASCII-only `#hashtags` in `Formatters.ltrIsolate(...)` when rendering so `#The_Tang_Clan_Chronicles` NEVER flips `#` to the wrong side!
3. **Smart File Cards (`CardinalComponents.kt:1152`)**:
   - If `media.filename` is blank or generic (`file`, `download`, `dl`, `view`, `get`, `open`, `uc`, `index.php`, `attachment`), parse filename query params from `media.url` or display **`فایل پیوست (${domain})`** with uppercase format badge (`PDF`, `ZIP`, `CBZ`) + formatted size.

---

## SECTION 7 — TELEGRAM-GRADE UI & VISUAL DESIGN POLISH

Apply cohesive, tasteful visual refinement across Dark & Light themes WITHOUT bloating composition cost:
1. **Message Bubbles & Dividers (`ChatDetailScreen.kt`)**:
   - Grouped bubble corners: tighten adjacent corners (`4.dp`–`6.dp`) between consecutive messages from the same sender; keep `16.dp` outer corners for crisp Telegram cadence.
   - Sticky Unread Divider (`"X پیام جدید"`): clean full-width frosted/accent pill centered between subtle `0.5.dp` hairline rules (`extColors.divider`) so it reads immediately on entry.
   - Jalali Date Pills (`"امروز"`, `"دیروز"`, `"۲۷ آذر"`): sleek pill with `11.5.sp SemiBold` typography and readable contrast in both Dark & Light wallpapers.
   - Clickable Forwarded Header: distinct pill-tinted row with subtle `Forward` icon + `بازارسال شده از <name>` + trailing `ChevronLeft` (`13.dp`) when `canOpen == true`.
2. **Home Screen & Multi-Select Visuals (`HomeScreen.kt`)**:
   - Crisp `72.dp` row cadence, `52.dp` avatar, clear hierarchy (`15.5.sp SemiBold` title, `13.5.sp` body preview, `11.5.sp` Jalali/time meta).
   - Smooth accent-tinted selection highlight + circular checkmark badge on selected avatars during Multi-Select Mode.
   - Polished Drawer header with clean spacing, crisp badge row, and `کاردینال — نسخه 3.5.0` footer.
3. **User Profile Preview Sheet & Chat Info Header (`MainActivity.kt`, `ChatInfoScreen.kt`)**:
   - Elevated rounded Profile Preview card/sheet with centered `76.dp` avatar + VIP/Official ring, bio section in subtle `groupedBackground` card, `@handle` LTR pill, and prominent full-width `ارسال پیام` primary button.
   - In `ChatInfoScreen.kt`, organize top quick actions into a clean uniform 4-button capsule/card row (Icon + short label) so `بی‌صدا` • `جست‌وجو` • `گزارش` • `خروج` (and admin actions only for admins!) look balanced, scannable, and instantly reachable.
4. **Destructive Confirmation Dialogs**:
   - Consistent rounded (`22.dp`) `CardinalAlertDialog` styling with a circular soft-red warning icon header (`BannedRed.copy(alpha = 0.14f)`), clear Persian headline & body, filled `BannedRed` primary confirm button, and clean text `لغو` dismiss button.

---

## FINAL VERIFICATION CHECKLIST (ALL MUST PASS)
- [ ] `./gradlew assembleDebug` compiles cleanly with **0 errors**.
- [ ] All 5 unsafe `!!` assertions removed (`ChatInfoScreen.kt`, `HomeScreen.kt`); `Formatters.kt` uses cached `LruCache` + `ThreadLocal<SimpleDateFormat>` + Jalali dates; Persian wording unified (`بازارسال`, Persian digits, `نسخه 3.5.0`).
- [ ] **#1 & #2**: `خروج از کانال/گروه` (with confirmation) accessible in Chat 3-dot menu & top of `ChatInfoScreen`; read-only subscribers never see Scheduled Messages, Auto-Delete, or Chat Theme.
- [ ] **#3**: `@` FAB displays count, steps through unread mentions/replies via `around_id`, updates Room + `unreadMentionsByChat` without falling back to stale `chat.unreadMentionsCount`, and vanishes immediately when empty.
- [ ] **#4**: `CardinalSyncService` does NOT auto-start (default OFF); zero intrusive permanent status-bar notification.
- [ ] **#5**: All 12 user-click entry points open `UserProfilePreviewDialog` first; empty PV chats are NEVER created until the first message is actually sent.
- [ ] **#6**: Downloaded heavy (`>1MB`) avatars persist permanently via `SessionPreferences` + 150MB Coil disk cache across navigation & restarts.
- [ ] **#7**: Long-press on `HomeScreen` enters Multi-Select Mode with batch Delete/Leave (confirmed), Mute, Archive, Mark Read, Pin.
- [ ] **#8 & #16**: Isolated `CardinalDrawerSheetContent`, `adjustNothing` + `UnifiedInputTray` (0 IME recompositions of `ChatDetailScreen`), debounced draft isolated from `ChatUiState`, 0ms cached chat open & seamless Preview-to-Joined transition, removed buggy `.animateItem()`, non-clipping Explore `مشاهده` buttons, `CardinalEmojiPanel` defaults to `😀` when Recent < 8.
- [ ] **#9**: Single & bulk message deletion require explicit destructive confirmation dialog.
- [ ] **#10**: Unread chat opens at first unread message with sticky `"X پیام جدید"` divider remaining visible until leaving & re-entering the chat.
- [ ] **#11 & #12**: Distant pinned & replied-to messages load via `around_id` + `after_id` detached window + scroll-to-bottom snap-back.
- [ ] **#13**: Clickable `"بازارسال شده از ..."` jumps directly to original channel/group post (`around_id` / public preview) or user Profile Preview respecting `forward_privacy`.
- [ ] **#14**: Public channel posts have `کپی لینک پست` (`https://best-zone.ir/messenger/#@handle/msgId`), opening that exact post in-app on tap.
- [ ] **#15**: Privacy item renamed cleanly to `پیام‌های بازارسال‌شده (نمایش حساب من در فوروارد)`.
- [ ] **#17**: Swiping or tapping Reply focuses the composer and opens the soft keyboard immediately.
- [ ] **v3.4.6 Core**: Live Ads (`@handle`, `#join=CODE`) open in-app (read-only private invite preview); ZWNJ Persian & LTR English hashtags render cleanly; Smart File Cards replace `"file"`; raw server errors sanitized + 503 auto-retry.
