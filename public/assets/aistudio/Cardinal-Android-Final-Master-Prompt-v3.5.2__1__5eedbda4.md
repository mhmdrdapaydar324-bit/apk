# Cardinal Messenger Android — Final Master Engineering Prompt (v3.5.2)

> **Target Repository:** `https://github.com/mhmdrdapaydar324-bit/apk` (Latest commit audited: `dd86905`, Package `com.example`, Kotlin 2.4.21 + Jetpack Compose BOM `2026.06.01` + Room 2.7 + Retrofit + Moshi + Coil)  
> **Paired Backend & Web Version:** Cardinal Messenger Backend & Web **v3.5.2** (`https://best-zone.ir/messenger/api/v1/`)  
> **Execution Rule:** Read every referenced file before editing. Apply **all 8 workstreams** completely with zero stubs, zero TODOs, zero skipped edge cases, and verify compilation (`./gradlew :app:assembleDebug` + `./gradlew :app:assembleRelease`) before finishing.

---

## Backend v3.5.2 API Contracts Already Ready on Server

The paired Backend (`best-zone-messenger` v3.5.2) has already been upgraded with these exact backward-compatible contracts:

1. **Paginated Shared Media (20-by-20 Cursor Pagination — `ChatController::sharedMedia`)**
   - `GET /chats/{id}/media?type=all|image|video|file&limit=20&before_id={lastId}`
   - Response `data`: `{ chat_id, filter, count, has_more: Boolean, next_before_id: Long?, media_messages: MessageDto[] }`.
2. **Paginated Group/Channel Members (20-by-20 Offset Pagination — `ChatController::listMembers` + `ChatController::show`)**
   - New endpoint: `GET /chats/{id}/members?limit=20&offset={offset}&q={optional}`
   - Response `data`: `{ chat_id, members: UserDto[], count, total, has_more: Boolean, next_offset: Int, can_view_members: Boolean, can_view_admins: Boolean }`.
   - `GET /chats/{id}?members_limit=20` returns the initial 20 members immediately plus `members_total` and `members_has_more` so opening `ChatInfoScreen` on a large group/channel never stalls.
   - *(Fallback guard: If talking to an older server build where `GET /chats/{id}/members` returns HTTP 404, gracefully fall back to slicing `chat.members` in chunks of 20 client-side.)*
3. **Fresh Chat Reactions on Re-Open (`MessageController::index`)**
   - `GET /chats/{id}/messages` (including delta calls with `after_id > 0`) now returns `active_chat_reactions: Map<String, List<ReactionDto>>` for the latest 60 messages in the chat so re-opening a cached group reconciles all reactions immediately in the very first request.

---

## Workstream 1 — Send Button Arrow Must Point Right (`▶`) + Fix Gesture Reset Lag

### Root Cause Found in Audit
- `ChatDetailScreen.kt:47, 4882` uses `Icons.AutoMirrored.Filled.Send`. Inside Persian RTL (`LayoutDirection.Rtl`), `AutoMirrored` flips the paper-plane arrow to point **LEFT** instead of **RIGHT**!
- Additionally, `ChatDetailScreen.kt:4796` keys `pointerInput(isEditing, waitSec, draftFieldValue.text)` on `draftFieldValue.text`, cancelling and recreating the gesture coroutine on every single keystroke!

### Required Fix (`ChatDetailScreen.kt`)
1. At `ChatDetailScreen.kt:4880-4886`, force the Send icon to ALWAYS point **RIGHT** (never mirrored in RTL), cleanly with zero deprecation warnings:
   ```kotlin
   if (isEditing) {
     Icon(
       imageVector = Icons.Default.Check,
       contentDescription = "ذخیره ویرایش",
       tint = sendIconTint,
       modifier = Modifier.size(20.dp),
     )
   } else {
     CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
       Icon(
         imageVector = Icons.AutoMirrored.Filled.Send,
         contentDescription = "ارسال (نگه‌داشتن ۲ ثانیه برای زمان‌بندی)",
         tint = sendIconTint,
         modifier = Modifier.size(20.dp),
       )
     }
   }
   ```
2. At `ChatDetailScreen.kt:4796`, replace `pointerInput(isEditing, waitSec, draftFieldValue.text)` with:
   ```kotlin
   val latestDraftText by rememberUpdatedState(draftFieldValue.text)
   val latestCanTapSend by rememberUpdatedState(canTapSend)
   ```
   and key the `pointerInput` ONLY on `pointerInput(isEditing)` (reading `latestDraftText` and `latestCanTapSend` inside the gesture handler).

---

## Workstream 2 — Fix Emoji ↔ Keyboard Toggle Getting Stuck on Emoji

### Exact Root Cause Found in Audit (`ChatDetailScreen.kt:4976-5028`)
- `ChatDetailScreen.kt:4976-4985` attaches `pointerInput(trayMode)` with `PointerEventPass.Initial` to the **outer `Surface`** that wraps **BOTH** `BasicTextField` **AND** the Emoji/Keyboard toggle `IconButton` (`:5017`)!
- When `trayMode == InputTrayMode.EMOJI` and the user taps the Keyboard icon:
  1. On `ACTION_DOWN`, the outer `Surface`'s `PointerEventPass.Initial` fires FIRST and changes `trayMode` from `EMOJI` → `KEYBOARD`!
  2. Milliseconds later on `ACTION_UP`, `IconButton.onClick` runs, sees `trayMode != InputTrayMode.EMOJI`, enters the `else` branch, and **immediately flips `trayMode` BACK to `InputTrayMode.EMOJI` and calls `keyboardController?.hide()`**!
  - That is why tapping the Keyboard icon repeatedly stays stuck on the Emoji panel forever!

### Required Fix (`ChatDetailScreen.kt:4970-5040`)
1. **Remove `pointerInput(trayMode)` from the outer `Surface` (`:4976-4985`) completely!**
2. Move the tap-to-switch-to-keyboard handler **ONLY onto the inner `Box` wrapping `BasicTextField`** (`:4991`), which is a **sibling** (NOT a parent!) of the Emoji/Keyboard `IconButton`:
   ```kotlin
   val latestTrayMode by rememberUpdatedState(trayMode)
   ```
   - On the `Box` wrapping `BasicTextField`:
     ```kotlin
     Box(
       modifier = Modifier
         .weight(1f)
         .padding(vertical = 10.dp)
         .pointerInput(Unit) {
           awaitEachGesture {
             awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
             if (latestTrayMode == InputTrayMode.EMOJI) {
               onTrayModeChange(InputTrayMode.KEYBOARD, true)
               composerFocusRequester.requestFocus()
               keyboardController?.show()
             }
           }
         },
       contentAlignment = Alignment.CenterStart,
     ) { ... }
     ```
   - On the sibling `IconButton` (`:5017`):
     ```kotlin
     IconButton(
       onClick = {
         if (latestTrayMode == InputTrayMode.EMOJI) {
           onTrayModeChange(InputTrayMode.KEYBOARD, true)
           composerFocusRequester.requestFocus()
           keyboardController?.show()
         } else {
           onTrayModeChange(InputTrayMode.EMOJI, false)
           keyboardController?.hide()
         }
       },
       ...
     )
     ```
3. Add a reliability `LaunchedEffect(trayMode)` inside `ChatComposerBar` so on Samsung/Xiaomi OEMs where `keyboardController?.show()` needs one frame after focus settles, switching to `InputTrayMode.KEYBOARD` always opens the IME on the very first tap:
   ```kotlin
   LaunchedEffect(trayMode) {
     if (trayMode == InputTrayMode.KEYBOARD) {
       composerFocusRequester.requestFocus()
       keyboardController?.show()
       delay(60L)
       keyboardController?.show()
     }
   }
   ```

---

## Workstream 3 — Disable Pull-Up-at-Bottom Opening the Keyboard

### Exact Root Cause Found in Audit (`ChatDetailScreen.kt:1742`)
```kotlin
modifier = Modifier.fillMaxSize().imeNestedScroll().testTag("chat_messages_list"),
```
`.imeNestedScroll()` connects the `LazyColumn`'s bottom overscroll directly to Android's IME animation controller so dragging upward at the bottom of the chat drags the soft keyboard open!

### Required Fix
1. Remove `.imeNestedScroll()` from `ChatDetailScreen.kt:1742` (`modifier = Modifier.fillMaxSize().testTag("chat_messages_list")`).
2. Remove the unused `import androidx.compose.foundation.layout.imeNestedScroll` and verify via grep that `imeNestedScroll` appears **zero times** anywhere in the repository.

---

## Workstream 4 — 20-by-20 Scroll Pagination for Shared Media AND Group/Channel Members

### Audit Findings
- **Shared Media (`ChatInfoViewModel.kt:105`, `CardinalRepository.kt:730`, `CardinalApiService.kt`)**: Fetches up to 50 items in one shot with NO `before_id` cursor and NO scroll pagination!
- **Group/Channel Members (`ChatInfoScreen.kt:774-905`)**: Fetches ALL members at once in `getChatDetail` and renders EVERY member inside a single `item(key = "members_group")` `Column` using `members.forEachIndexed { ... }` — NOT lazy `items()`, causing severe UI freeze/jank/OOM in medium and large groups/channels!

### Required Changes (Aligned with Backend v3.5.2)
1. **`app/src/main/java/com/example/data/model/ApiModels.kt`**:
   - Update `MediaGalleryWrapperDto` with:
     ```kotlin
     @Json(name = "has_more") val hasMore: Boolean = false,
     @Json(name = "next_before_id") val nextBeforeId: Long? = null,
     ```
   - Add `MembersPageResponseDto`:
     ```kotlin
     @JsonClass(generateAdapter = true)
     data class MembersPageResponseDto(
       @Json(name = "chat_id") val chatId: Long = 0L,
       val members: List<UserDto> = emptyList(),
       val count: Int = 0,
       val total: Int = 0,
       @Json(name = "has_more") val hasMore: Boolean = false,
       @Json(name = "next_offset") val nextOffset: Int = 0,
       @Json(name = "can_view_members") val canViewMembers: Boolean? = null,
       @Json(name = "can_view_admins") val canViewAdmins: Boolean? = null,
     )
     ```
   - Add `@Json(name = "members_total") val membersTotal: Int? = null` and `@Json(name = "members_has_more") val membersHasMore: Boolean = false` to `ChatDto` and `ChatWrapperDto`.
2. **`app/src/main/java/com/example/data/remote/CardinalApiService.kt` & `CardinalRepository.kt`**:
   - Update `getChatDetail`:
     ```kotlin
     @GET("chats/{id}")
     suspend fun getChatDetail(
       @Path("id") id: Long,
       @Query("members_limit") membersLimit: Int? = null,
     ): ApiEnvelope<ChatWrapperDto>
     ```
   - Update `getChatMedia`:
     ```kotlin
     @GET("chats/{id}/media")
     suspend fun getChatMedia(
       @Path("id") id: Long,
       @Query("type") type: String = "all",
       @Query("limit") limit: Int = 20,
       @Query("before_id") beforeId: Long? = null,
     ): ApiEnvelope<MediaGalleryWrapperDto>
     ```
   - Add `getChatMembers`:
     ```kotlin
     @GET("chats/{id}/members")
     suspend fun getChatMembers(
       @Path("id") id: Long,
       @Query("limit") limit: Int = 20,
       @Query("offset") offset: Int = 0,
       @Query("q") query: String? = null,
     ): ApiEnvelope<MembersPageResponseDto>
     ```
3. **`app/src/main/java/com/example/ui/viewmodel/ChatInfoViewModel.kt`**:
   - Add pagination fields to `ChatInfoUiState`:
     - `membersTotal: Int = 0`, `hasMoreMembers: Boolean = false`, `isLoadingMoreMembers: Boolean = false`
     - `hasMoreMedia: Boolean = false`, `isLoadingMoreMedia: Boolean = false`
   - Track internal cursors: `nextMembersOffset: Int`, `nextMediaBeforeId: Long?`, and fallback `fullMembersBuffer: List<UserDto>?` (used only if an older server returns HTTP 404 for `GET /chats/{id}/members` or returns >20 members on `show()`).
   - In `loadAll()`:
     - Call `repo.getChatDetail(chatId, membersLimit = 20)`:
       - If server returns `<= 20` members with `membersHasMore = true`, set `members = fetched`, `hasMoreMembers = true`, `nextMembersOffset = fetched.size`, `membersTotal = loaded.membersTotal ?: loaded.memberCount`.
       - If an older server ignored `members_limit` and returned `> 20` members, buffer all of them in `fullMembersBuffer` and initially expose ONLY `take(20)` with `hasMoreMembers = true` so the UI STILL paginates smoothly 20-by-20!
     - Call `repo.getChatMedia(chatId, filter, limit = 20, beforeId = null)` and store `hasMoreMedia` + `nextMediaBeforeId = mRes.data.nextBeforeId ?: items.lastOrNull()?.id`.
   - Implement `loadMoreMembers()` (strict guard: if `isLoadingMoreMembers || !hasMoreMembers` return):
     - If `fullMembersBuffer != null`, slice next 20 items cleanly.
     - Otherwise call `repo.getChatMembers(chatId, limit = 20, offset = nextMembersOffset)` and append `.distinctBy { it.id }`, updating `hasMoreMembers` & `nextMembersOffset`.
   - Implement `loadMoreMedia()` (strict guard: if `isLoadingMoreMedia || !hasMoreMedia || nextMediaBeforeId == null` return):
     - Call `repo.getChatMedia(chatId, currentFilter, limit = 20, beforeId = nextMediaBeforeId)` and append `.distinctBy { it.id }`, updating `hasMoreMedia` & `nextMediaBeforeId`.
   - Reset `mediaMessages`, `hasMoreMedia`, and `nextMediaBeforeId` cleanly inside `setMediaFilter(filter)`.
4. **`app/src/main/java/com/example/ui/screens/ChatInfoScreen.kt`**:
   - **Replace the monolithic `item(key = "members_group") { CardinalGroupedSection { members.forEachIndexed { ... } } }` (`:774-905`)** with true lazy `itemsIndexed(members, key = { _, m -> "member_${m.id}" }, contentType = { _, _ -> "member_row" })` inside the `LazyColumn` (with rounded top corners on index 0, rounded bottom corners on last index, and divider between rows so it keeps the exact grouped card look with 100% lazy recycling!).
   - Add a `LaunchedEffect` / `derivedStateOf` watching `listState.layoutInfo`:
     - When on Members tab (`selectedSection == 0`) and `lastVisibleItemIndex >= totalItemsCount - 4` and `infoState.hasMoreMembers && !infoState.isLoadingMoreMembers` → call `viewModel.loadMoreMembers()`.
     - When on Media tab and `lastVisibleItemIndex >= totalItemsCount - 4` and `infoState.hasMoreMedia && !infoState.isLoadingMoreMedia` → call `viewModel.loadMoreMedia()`.
   - Render a clean bottom `item(key = "loading_more_members")` / `item(key = "loading_more_media")` spinner (`24.dp` `CircularProgressIndicator`) while the next batch of 20 is loading.
   - Display total member count in the tab header using `infoState.membersTotal.takeIf { it > 0 } ?: currentChat.memberCount`.

---

## Workstream 5 — Put Text Formatting Inside the Native Phone Selection 3-Dot Menu (`⋮`), NOT a Separate Floating Bar

### User Requirement (Read Carefully!)
The user explicitly rejected the separate custom formatting bar above the composer (`AnimatedVisibility(visible = hasTextSelection)` at `ChatDetailScreen.kt:4597-4671`) and wants the formatting actions (**پررنگ، مورب، خط‌خورده، کد/تک‌فاصله، اسپویلر، نقل‌قول**) to live **inside Android's native text-selection Floating ActionMode menu under the phone's own 3-dot overflow (`⋮`)**, just like Telegram!

### Required Fix (`ChatDetailScreen.kt`)
1. **DELETE the custom separate floating formatting bar** at `ChatDetailScreen.kt:4597-4671` (`AnimatedVisibility(visible = hasTextSelection)`) and remove `showFormattingBar` (`:4673-4738`) so NO custom formatting strip ever appears above the composer!
2. **Integrate Formatting Into Android's Native Selection Context Menu (`⋮`) on `BasicTextField`:**
   - Remember this project uses **`composeBom = "2026.06.01"`** (Compose Foundation 1.10+ on `compileSdk = 37`), where `BasicTextField` supports Android's native Floating ActionMode selection menu integration!
   - **Primary Implementation (Compose Foundation 1.10+ Native Text Context Menu API):**
     Attach `Modifier.appendTextContextMenuComponents` from `androidx.compose.foundation.text.contextmenu.modifier` (and `androidx.compose.foundation.text.contextmenu.builder.item` / `separator`) directly onto the composer's `BasicTextField`:
     ```kotlin
     private object CardinalFormatMenuKey {
       data object Bold
       data object Italic
       data object Strike
       data object Code
       data object Spoiler
       data object Quote
     }
     ```
     ```kotlin
     .appendTextContextMenuComponents {
       if (draftFieldValue.selection.length > 0) {
         separator()
         item(key = CardinalFormatMenuKey.Bold, label = "پررنگ") {
           applyMarkdownFormat("**", "**", "متن پررنگ")
           close()
         }
         item(key = CardinalFormatMenuKey.Italic, label = "مورب") {
           applyMarkdownFormat("*", "*", "متن مورب")
           close()
         }
         item(key = CardinalFormatMenuKey.Strike, label = "خط‌خورده") {
           applyMarkdownFormat("~~", "~~", "خط‌خورده")
           close()
         }
         item(key = CardinalFormatMenuKey.Code, label = "تک‌فاصله (کد)") {
           applyMarkdownFormat("`", "`", "code")
           close()
         }
         item(key = CardinalFormatMenuKey.Spoiler, label = "اسپویلر") {
           applyMarkdownFormat("||", "||", "متن مخفی")
           close()
         }
         item(key = CardinalFormatMenuKey.Quote, label = "نقل‌قول") {
           applyQuoteFormat()
           close()
         }
       }
     }
     ```
   - **Verification & Guaranteed Fallback (check during `./gradlew :app:assembleDebug`):**
     - On Compose BOM `2026.06.01`, verify whether `BasicTextField(value: TextFieldValue, ...)` invokes `appendTextContextMenuComponents` (new context menu) or `LocalTextToolbar` (legacy toolbar).
     - **If `BasicTextField(TextFieldValue)` uses `LocalTextToolbar` OR if you want BOTH paths guaranteed:** ALSO wrap the `BasicTextField` with `CompositionLocalProvider(LocalTextToolbar provides cardinalActionModeToolbar)` where `CardinalAndroidTextToolbar(view: View, ...)` launches `view.startActionMode(callback, ActionMode.TYPE_FLOATING)` with:
       - Standard items (`order = 0..3`): Cut (`android.R.string.cut`), Copy (`android.R.string.copy`), Paste (`android.R.string.paste`), Select All (`android.R.string.selectAll`) with `SHOW_AS_ACTION_IF_ROOM`.
       - Formatting items (`order = 10..15`): `"پررنگ"`, `"مورب"`, `"خط‌خورده"`, `"تک‌فاصله (کد)"`, `"اسپویلر"`, `"نقل‌قول"` — each explicitly set to **`setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)`** so Android **ALWAYS places them cleanly inside the native 3-dot (`⋮`) overflow menu**!
     - Note: Check `ComposeFoundationFlags.isNewContextMenuEnabled` — if it is `true` in BOM `2026.06.01`, `appendTextContextMenuComponents` feeds directly into Android's `Floating ActionMode` (and standard Cut/Copy/Paste stay at top while the extra formatting items automatically spill into Android's native `⋮` 3-dot overflow!). Verify at compile time and ensure ZERO duplicate menus and ZERO custom separate floating bar!

---

## Workstream 6 — Deep Elimination of Lag, Jank, Bugs & Crash Vectors

Every single issue below was verified directly in commit `dd86905`. Fix **ALL** of them:

1. **Remove Root Recomposition Storm (`MainActivity.kt:102`)**
   - `MainActivity.kt:102` still has `val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()` at the very root of `setContent {}`, even though `mainState` is **unused** there (profile preview and invite modal already moved to dedicated flows)! Its mere presence forces the ENTIRE app tree + `NavHost` to recompose every 2.5 seconds on every sync tick! **Delete line 102.**
2. **Stop Recomposition Storm Inside `ChatDetailScreen` (`ChatDetailScreen.kt:144`)**
   - `ChatDetailScreen.kt:144` still collects the entire monolithic `mainViewModel.uiState`. Every 2.5s sync tick (online status change, unread count change in another chat, ad update) recomposes the entire open chat and its message `LazyColumn`!
   - **Fix:** Add a lightweight, `distinctUntilChanged()` scoped flow helper in `MainViewModel`:
     ```kotlin
     fun observeChatLiveSlice(chatId: Long): Flow<ActiveChatLiveSlice>
     ```
     carrying ONLY the fields `ChatDetailScreen` actually reads for `chatId` (`currentUser`, `meBadges`, `chatTheme`, `chatAutoDelete`, `typingUsers`, `peerOnline`, `groupOnlineCount`, `readReceipt`, `deliveryReceipt`, `unreadMentions`, `activeChatReactions`, `activeChatViews`, `activeChatPolls`, `activeChatPinnedMessage`, `activeChatHasPinnedSnapshot`, `activeChatSenderBadges`, `chatBadge`, `bannerMessage`).
   - Only read `mainViewModel.chatsFlow.collectAsStateWithLifecycle()` inside `if (!fwdIds.isNullOrEmpty()) { ... }` (when the Forward Bottom Sheet is actually open!).
3. **Eliminate Per-Item Allocation & Unskippable Bubbles (`ChatDetailScreen.kt:1750-1890`)**
   - Compute `currentUserIsVerifiedBlue`, `currentUserIsPremiumYellow`, and `highlightUsername` **ONCE outside `LazyColumn`** via `remember(...)` instead of recomputing `Formatters.isYellowBadgeActive(...)` on every single message row!
   - Do **NOT** call `msg.copy(viewsCount = liveViews, poll = livePoll)` unconditionally! Only copy when changed:
     ```kotlin
     val effectiveMsg =
       if (liveViews == msg.viewsCount && livePoll == msg.poll) msg
       else msg.copy(viewsCount = liveViews, poll = livePoll)
     ```
4. **Slim Down `MessageBubbleItem` (`ChatDetailScreen.kt:3360-3440`)**
   - Do NOT allocate `Animatable(0f)` + `LaunchedEffect` for `heartBurstProgress` on every message bubble during scroll! Render a tiny `HeartBurstOverlay` composable ONLY when `heartBurstTrigger > 0` (auto-clearing `heartBurstTrigger = 0` when animation ends).
   - Replace `animateFloatAsState` for swipe-to-reply (`:3425-3438`) with a lazy/graphicsLayer-only `Animatable(0f)` read strictly inside `Modifier.graphicsLayer { translationX = swipeOffset.value }` so scrolling never registers extra state animations and dragging never recomposes the bubble!
5. **Stop Disk I/O Every 2.5 Seconds (`SessionPreferences.kt:125` + `CardinalRepository.kt:1110`)**
   - `CardinalSyncEngine` calls `syncTick()` every `2500L` ms and `updateSyncCursor()` writes `sinceEditedAtKey = syncTime` to DataStore **every 2.5 seconds**, causing constant disk `fsync` + waking all 8 DataStore Flows (`tokenFlow`, `themeModeFlow`, `wallpaperFlow`, etc.)!
   - **Fix:** Hold `@Volatile private var cachedSinceMessageId: Long` and `@Volatile private var cachedSinceEditedAt: String?` in memory inside `SessionPreferences`. Only persist to DataStore when `latestMessageId` actually advances, OR at most once every `30_000L` ms, OR when `flushSyncCursor()` is called on `ON_PAUSE`!
6. **Fix All Remaining Crash & Edge-Case Bugs Found in Audit:**
   - **`MainActivity.kt:219, 241, 720`**: Replace unsafe `!!` (`inviteModal.preview!!`, `inviteModal.fallbackJoinCode!!`, `zoomedAvatarUrl!!`) with safe local `val` smart-casts (`val preview = inviteModal.preview; if (preview != null) ...`).
   - **`ChatInfoScreen.kt:1160`**: Replace `trimmed.toLong()` with `trimmed.toLongOrNull()` (prevents `NumberFormatException` crash if user enters a 20-digit number!).
   - **`ChatDetailScreen.kt:1836` (`onQuickReact`)**: Respect `chat?.reactionsMode` and `chat?.allowedReactions`! If `chat?.reactionsMode == "none"`, set `onQuickReact = null`. If `chat?.reactionsMode == "some"`, pick `"❤️"` only if in `allowedReactions`, otherwise `allowedReactions.firstOrNull()`!
   - **`HomeScreen.kt:1023`**: Replace `val pageTab = tabs[pageIndex]` with `val pageTab = visibleTabs.getOrNull(pageIndex) ?: ChatFilterTab.ALL` so hiding tabs NEVER throws `IndexOutOfBoundsException`!

---

## Workstream 7 — Show Sponsored Ads in ALL Tabs & Folders + Tab Management (All Non-Removable, Toggle Other 4 Tabs)

### Exact Requirements
1. **Sponsored Ad Banner (`SponsoredAdBanner`) MUST appear in EVERY tab & custom folder**:
   - Default tabs: **همه (`ALL`)**, **خصوصی (`PRIVATE`)**, **گروه‌ها (`GROUP`)**, **کانال‌ها (`CHANNEL`)**, **خوانده‌نشده (`UNREAD`)**
   - Custom user folders: **`activeFolder != null`** (`HomeScreen.kt:957-1015`)
   - Even if a tab/folder has chats (at top of the `LazyColumn`) OR is empty (show `SponsoredAdBanner` above the empty-state card so ads are consistently visible across all tabs!).
   - Use unique LazyColumn item keys per tab/folder: `"sponsored_ad_${pageTab.name}_${ad.id}"` and `"sponsored_ad_folder_${activeFolder.id}_${ad.id}"`.
   - Keep `viewModel.trackAdView(ad.id)` deduplicated per session (already handled by `viewedAdIdsThisSession` in `CardinalRepository`).
2. **User Tab Management (Keep «همه» Permanently, Toggle Other 4 Default Tabs On/Off + Custom Folders):**
   - **`app/src/main/java/com/example/data/local/SessionPreferences.kt`**:
     - Add `private val hiddenDefaultTabsKey = stringSetPreferencesKey("hidden_default_tabs_v1")`.
     - Expose `hiddenDefaultTabsFlow: Flow<Set<String>>` (always filtering out `ChatFilterTab.ALL.name` so `"ALL"` can NEVER be hidden!).
     - Add `suspend fun setDefaultTabVisible(tabName: String, visible: Boolean)` (no-op if `tabName == "ALL"`).
   - **`app/src/main/java/com/example/ui/viewmodel/MainViewModel.kt`**:
     - Expose:
       ```kotlin
       val hiddenDefaultTabs: StateFlow<Set<String>> =
         repo.prefs.hiddenDefaultTabsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

       val visibleDefaultTabs: StateFlow<List<ChatFilterTab>> =
         hiddenDefaultTabs
           .map { hidden ->
             ChatFilterTab.entries.filter { it == ChatFilterTab.ALL || it.name !in hidden }
           }
           .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChatFilterTab.entries)
       ```
     - Add `fun setDefaultTabVisible(tab: ChatFilterTab, visible: Boolean)` — if `tab == ChatFilterTab.ALL` return immediately; otherwise persist via `repo.prefs.setDefaultTabVisible(tab.name, visible)`, and if the user hid their currently selected tab, switch `selectedTab` safely back to `ChatFilterTab.ALL`.
   - **`app/src/main/java/com/example/ui/components/CardinalV34Components.kt:788` (`FoldersManagerSheet`)**:
     - Upgrade `FoldersManagerSheet` to accept `hiddenDefaultTabs: Set<String>` and `onToggleDefaultTab: (ChatFilterTab, Boolean) -> Unit`, and title it **«مدیریت تب‌ها و پوشه‌ها»**!
     - Add a clean top section **«تب‌های اصلی»** listing all 5 default tabs:
       - **«همه» (`ChatFilterTab.ALL`)**: shows lock/pin subtitle `"تب اصلی (غیرقابل حذف)"` with `Switch(checked = true, onCheckedChange = null, enabled = false)`.
       - **«خصوصی» (`PRIVATE`)**, **«گروه‌ها» (`GROUP`)**, **«کانال‌ها» (`CHANNEL`)**, **«خوانده‌نشده» (`UNREAD`)**: each with an interactive `Switch(checked = tab.name !in hiddenDefaultTabs, onCheckedChange = { onToggleDefaultTab(tab, it) })` so the user can freely enable/disable any of the other 4 tabs!
     - Keep the existing **«پوشه‌های شخصی (X/۱۰)»** section directly below with Create / Edit / Delete.
   - **`app/src/main/java/com/example/ui/screens/HomeScreen.kt`**:
     - Collect `val visibleTabs by viewModel.visibleDefaultTabs.collectAsStateWithLifecycle()` and `val hiddenDefaultTabs by viewModel.hiddenDefaultTabs.collectAsStateWithLifecycle()`.
     - Drive the tab bar (`:712`) and `HorizontalPager` (`:163, 1019`) from `visibleTabs` instead of hardcoded `ChatFilterTab.entries`.
     - Add a safe clamping effect:
       ```kotlin
       LaunchedEffect(visibleTabs) {
         if (pagerState.currentPage >= visibleTabs.size) {
           pagerState.scrollToPage(0)
           viewModel.selectTab(ChatFilterTab.ALL)
         }
       }
       ```
     - Inside `HorizontalPager`: use `val pageTab = visibleTabs.getOrNull(pageIndex) ?: ChatFilterTab.ALL` — ZERO chance of `IndexOutOfBoundsException`!
     - Pass `hiddenDefaultTabs` and `onToggleDefaultTab = { tab, vis -> viewModel.setDefaultTabVisible(tab, vis) }` to `FoldersManagerSheet` and rename the `+ پوشه` button label cleanly to `تب‌ها` or `+ پوشه` (accessible from both the top tab bar and the drawer menu).

---

## Workstream 8 — Instant 0ms Reactions + Eliminate Reactions Resetting / Reloading When Re-Opening a Group

### Exact Triple Root Cause Found in Audit
1. **`ChatViewModel.kt:1036-1044`**: `toggleReaction` had **NO optimistic UI update**, waited for `POST /messages/{id}/reactions`, **threw away `res.data.reactions`**, and then triggered a SECOND network call `repo.syncChatMessagesDelta(currentChatId)`!
2. **`MessageController.php`**: Reaction toggles intentionally do NOT change `edited_at` (so messages don't get marked "edited"), which means `syncChatMessagesDelta(after_id = maxCachedId, since_edited_at = ...)` **NEVER returned the reacted message**, so **Room cache was NEVER updated**!
3. **`CardinalRepository.kt:1110` (`syncTick`) & `CardinalSyncEngine.kt:87`**: `syncTick` never wrote `sync.activeChatReactions` to Room, and leaving the group called `setActiveChatId(null)` which wiped `activeChatReactions = emptyMap()`! When re-opening the group, Room rendered stale reaction-less messages until the next 2.5s `/sync` tick arrived and made reactions "pop back in from scratch"!

### Complete End-to-End Fix (0ms Latency + 100% Persistent Across Re-Open)
1. **`app/src/main/java/com/example/data/model/ApiModels.kt`**:
   - Add to `MessagesResponseDto` (already returned by Backend v3.5.2 `MessageController::index()`):
     ```kotlin
     @Json(name = "active_chat_reactions")
     val activeChatReactions: Map<String, List<ReactionDto>> = emptyMap(),
     ```
2. **`app/src/main/java/com/example/data/repository/CardinalRepository.kt`**:
   - Add two fast Room patch helpers (running on `Dispatchers.IO` inside `db.withTransaction`, skipping writes when JSON is identical):
     - `suspend fun patchCachedMessageReactions(chatId: Long, messageId: Long, reactions: List<ReactionDto>)`
     - `suspend fun patchCachedChatReactionsMap(ownerUserId: Long, chatId: Long, rawMap: Map<String, List<ReactionDto>>)`
   - Inside **`syncChatMessagesDelta(chatId)`** and **`refreshChannelLatestWindow(chatId)`**: whenever `data.activeChatReactions.isNotEmpty()`, call `patchCachedChatReactionsMap(uid, chatId, data.activeChatReactions)` immediately so re-opening ANY group reconciles all reactions from other members into Room on the very first request!
   - Inside **`syncTick(activeChatId)`**: whenever `activeChatId != null && sync.activeChatReactions.isNotEmpty()`, call `patchCachedChatReactionsMap(uid, activeChatId, sync.activeChatReactions)` inside the transaction so Room is ALWAYS up to date before the user closes the group!
3. **`app/src/main/java/com/example/sync/CardinalSyncEngine.kt`**:
   - Add `private val localReactionLockUntilMs = ConcurrentHashMap<Long, Long>()` (tracks `messageId -> SystemClock.elapsedRealtime() + 4000L`).
   - Add helper:
     ```kotlin
     fun applyLocalMessageReactions(messageId: Long, reactions: List<ReactionDto>, lockMs: Long = 4000L) {
       localReactionLockUntilMs[messageId] = SystemClock.elapsedRealtime() + lockMs
       _liveState.update { st ->
         st.copy(activeChatReactions = st.activeChatReactions + (messageId to reactions))
       }
     }
     ```
   - When `performSyncTick()` merges `sync.activeChatReactions` into `_liveState`, for any `messageId` whose `localReactionLockUntilMs[messageId] > now`, keep the local confirmed/optimistic reactions so an in-flight `/sync` started before the user tapped ❤️ can NEVER momentarily revert or flicker the reaction!
   - When `setActiveChatId(null)` is called, clear `localReactionLockUntilMs` safely.
4. **`app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt:1036` (`toggleReaction`)**:
   - Maintain a per-message sequential queue or `ConcurrentHashMap<Long, Job>` so rapid taps never race out of order.
   - **Step 1 (0ms Instant Optimistic UI + Room Persist):**
     - Read current reactions for `messageId` (preferring latest live/UI reactions over stale DTO).
     - Compute `optimisticReactions` locally (toggle `reactedByMe`: increment/add if not reacted, decrement/remove if already reacted).
     - Immediately update `_uiState` messages, call `syncEngine.applyLocalMessageReactions(messageId, optimisticReactions)`, AND call `repo.patchCachedMessageReactions(currentChatId, messageId, optimisticReactions)`!
     - User sees the ❤️ pill update in **0 milliseconds** with zero flicker!
   - **Step 2 (Single Fast Network Call — NO redundant `syncChatMessagesDelta`!):**
     - Call `repo.toggleReaction(messageId, emoji)`.
     - On **`ApiResult.Success`**: persist the authoritative `res.data.reactions` directly into Room (`repo.patchCachedMessageReactions(currentChatId, messageId, res.data.reactions)`), update `_uiState`, and call `syncEngine.applyLocalMessageReactions(messageId, res.data.reactions, lockMs = 3500L)`! **Do NOT call `repo.syncChatMessagesDelta(currentChatId)`!**
     - On **`ApiResult.Error`**: cleanly roll back `_uiState`, Room, and `syncEngine` to `previousReactions` and show `res.message`.

---

## Final Verification Checklist (Run Before Reporting Done)

1. `./gradlew :app:assembleDebug` and `./gradlew :app:assembleRelease` succeed with **0 errors**.
2. Functional checks:
   - [ ] Send button arrow points **RIGHT (`▶`)** in Persian RTL; tapping sends immediately and 2-second hold opens Scheduled Send smoothly without resetting while typing.
   - [ ] Tap Emoji icon → Emoji panel opens; tap Keyboard icon **once** → Emoji panel closes and phone keyboard opens immediately on the first tap (never gets stuck on Emoji!).
   - [ ] Scroll to bottom of chat and pull up repeatedly → keyboard does **NOT** open (`imeNestedScroll` completely removed).
   - [ ] Open `ChatInfoScreen` on a group/channel with 30+ members and 30+ shared media items → loads first **20** immediately, then smoothly loads the next **20** on scroll without any freeze/hang.
   - [ ] Highlight/select text inside the chat composer → NO separate custom floating bar appears above the composer; tapping the phone's own native **3-dot (`⋮`)** menu in the system selection toolbar shows **پررنگ، مورب، خط‌خورده، تک‌فاصله (کد)، اسپویلر، نقل‌قول** and applies Markdown cleanly (`*italic*`, `**bold**`, etc.).
   - [ ] Sponsored Ad banner is visible in **ALL** tabs (همه، خصوصی، گروه‌ها، کانال‌ها، خوانده‌نشده) AND in custom user folders!
   - [ ] Open **«مدیریت تب‌ها و پوشه‌ها»** → tab **«همه»** is locked (cannot be removed), while the other 4 default tabs (**خصوصی، گروه‌ها، کانال‌ها، خوانده‌نشده**) can be toggled on/off freely without any pager crash!
   - [ ] Tap / double-tap ❤️ reaction in a group → appears **instantly (0ms)**; immediately close the group and re-open it → reactions are **already there on frame 1** from Room and never disappear or reload from scratch!
   - [ ] Verify `MainActivity.kt` no longer collects monolithic `mainViewModel.uiState`, `ChatDetailScreen` uses scoped live state, and DataStore is no longer written to disk every 2.5 seconds.
