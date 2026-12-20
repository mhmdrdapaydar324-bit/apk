# Cardinal Messenger Android — Final Master Engineering Prompt (v3.5.3)

> **Target Repository:** `https://github.com/mhmdrdapaydar324-bit/apk` (Latest commit audited: `8702257`, Package `com.example`, Kotlin 2.4.21 + Jetpack Compose BOM `2026.06.01` + Room 2.7 + Retrofit + Moshi + Coil)  
> **Paired Backend & Web Version:** Cardinal Messenger Backend & Web **v3.5.3** (`https://best-zone.ir/messenger/api/v1/`)  
> **Execution Rule:** Read every referenced file before editing. Implement **all 7 workstreams** completely with zero stubs, zero TODOs, zero skipped edge cases, and verify compilation (`./gradlew :app:assembleDebug` + `./gradlew :app:assembleRelease`) before finishing.

---

## Backend v3.5.3 API Contract Already Deployed/Packaged

The paired Backend (`best-zone-messenger` v3.5.3) now supports **Silent Ghost Peek**:
- `GET /chats/{id}/messages?limit=25&peek=1`
  - Returns the chat's latest messages + `my_last_read_message_id` + `my_unread_count` + `active_chat_reactions`, **WITHOUT** advancing `last_read_message_id`, **WITHOUT** advancing `last_delivered_message_id`, and **WITHOUT** recording `message_views`!
  - Designed specifically for Workstream 3 (Long-press avatar on HomeScreen → read-only peek preview with zero seen/read ticks).

---

## Workstream 1 — Restore All Text Formatting Options (Bold, Italic, Mono/Code, Strike, Spoiler, Quote) Inside Android's Native Selection 3-Dot (`⋮`) Menu

### Exact Root Cause Found in Audit
- This project uses **`composeBom = "2026.06.01"`** (Compose Foundation 1.10+ on `compileSdk = 37`).
- Starting in Compose Foundation 1.10, **`ComposeFoundationFlags.isNewContextMenuEnabled` defaults to `true`**. When enabled, **`BasicTextField` ignores `LocalTextToolbar` completely** and uses the new `TextContextMenu` pipeline (`Modifier.appendTextContextMenuComponents`) instead!
- In commit `8702257`, `ChatDetailScreen.kt:4920` ONLY provided `CompositionLocalProvider(LocalTextToolbar provides cardinalTextToolbar)` and never wired `appendTextContextMenuComponents` — so `CardinalAndroidTextToolbar.showMenu(...)` was **never invoked**, making Italic, Mono/Code, Bold, Strike, Spoiler, and Quote vanish completely!

### Required Fix (`ChatDetailScreen.kt` + `CardinalSelectionMenu.kt`)
1. **Wire Compose Foundation 1.10+ Native Context Menu (`appendTextContextMenuComponents`) directly on the composer `BasicTextField`:**
   - First check in your compile classpath (`composeBom = "2026.06.01"`) whether `BasicTextField(value: TextFieldValue, ...)` OR `BasicTextField(state: TextFieldState, ...)` invokes `Modifier.appendTextContextMenuComponents` (from `androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents` + `androidx.compose.foundation.text.contextmenu.builder.item` + `separator`).
   - **Recommended best practice (and faster typing!):** Migrate the local text state inside `ChatComposerBar` to `rememberTextFieldState(initialText = initialDraft)` with `BasicTextField(state = textFieldState, ...)` **AND** attach `Modifier.appendTextContextMenuComponents { ... }` directly to it!
     - Use `textFieldState.edit { ... }` to wrap `selection` cleanly for each action:
       - **پررنگ** (`**...**`)
       - **مورب** (`*...*`)
       - **خط‌خورده** (`~~...~~`)
       - **تک‌فاصله (مونو)** (`` `...` ``)
       - **بلوک کد** (`` ```\n...\n``` ``)
       - **اسپویلر** (`||...||`)
       - **نقل‌قول** (`> ...`)
     - Sync initial draft, emoji insertion (`textFieldState.edit { replace(selection.min, selection.max, emoji) }`), backspace grapheme deletion, `clearDraftSignal`, and debounced `onDraftSnapshot(textFieldState.text.toString())` seamlessly.
   - Inside `Modifier.appendTextContextMenuComponents`:
     ```kotlin
     private object CardinalFmtKey {
       data object Bold
       data object Italic
       data object Strike
       data object Mono
       data object CodeBlock
       data object Spoiler
       data object Quote
     }
     ```
     Only append these items when `textFieldState.selection.length > 0` (separated by `separator()`). In Android 10–17, Compose Foundation 1.10+ injects these directly into Android's native Floating ActionMode selection bar where Cut/Copy/Paste stay primary and formatting items appear cleanly inside the phone's own **3-dot (`⋮`)** menu!
   - **Guaranteed Verification Rule:**
     - Keep `CardinalAndroidTextToolbar` (`LocalTextToolbar`) ONLY as a fallback if `ComposeFoundationFlags.isNewContextMenuEnabled` is false.
     - **CRITICAL:** If during compilation/testing on `composeBom = "2026.06.01"` you discover that `appendTextContextMenuComponents` is not yet wired to the platform `FloatingActionMode` on the overload you used, verify BOTH: (a) `BasicTextField(state: TextFieldState)` + `appendTextContextMenuComponents`, AND (b) test in a Compose UI / Robolectric test that selecting text in the composer actually exposes `"پررنگ"`, `"مورب"`, and `"تک‌فاصله (مونو)"` in the active context menu! Do NOT leave formatting unreachable again.
     - **Do NOT** re-add any separate custom floating bar above the composer — formatting MUST stay inside Android's native selection menu (`⋮`).

---

## Workstream 2 — Eliminate First-Open Chat/Group/Channel Lag & "Messages Reloading" Flicker

### Four Exact Root Causes Found in Audit
1. **`ChatViewModel` starts completely empty (`chat = null, messages = emptyList()`)** while `NavHost` runs a 200ms slide-in animation (`MainActivity.kt:505`), causing 3 visible jumps as `cachedChat`, Room `Flow`, and network responses arrive mid-animation.
2. **`ChatViewModel.kt:372` calls `repo.getChatDetail(targetChatId)` WITHOUT `membersLimit`!** Every single time the user opens a group or channel, `ChatDetailScreen` downloads and parses up to 200 full member profiles even though the chat screen never displays the member list!
3. **`CardinalRepository.kt:77-86` (`observeCachedMessages`)** calls `messageAdapter.fromJson(it.messageJson)` on **ALL cached rows (up to 400 messages)** on every single Room emission!
4. **Channel re-open flicker (`ChatViewModel.kt:405`)**: `refreshChannelLatestWindow` immediately writes all 40 messages with incremented `viewsCount` back into Room mid-entry, triggering a full Room re-emission and making the user feel like every message just reloaded from scratch!

### Required 6-Layer Instant-Open Fix
1. **In-Memory LRU Message Cache + Parsed-DTO Cache (`CardinalRepository.kt`):**
   - Add an in-memory LRU map of the latest 16 opened chats' message lists:
     ```kotlin
     private val memoryMessagesCache = LruCache<Long, List<MessageDto>>(16)
     fun getMemoryCachedMessages(chatId: Long): List<MessageDto> = memoryMessagesCache.get(chatId).orEmpty()
     ```
     Update `memoryMessagesCache.put(chatId, msgs)` whenever `observeCachedMessages` emits or `cacheMessages` writes.
   - Add a parsed-JSON DTO cache so unchanged Room rows cost **0ms CPU and keep identical object identity** (enabling 100% Compose Skipping!):
     ```kotlin
     private val parsedMessageCache = LruCache<String, MessageDto>(1200)
     private val parsedChatCache = LruCache<String, ChatDto>(200)
     ```
     Cache key = `"${entity.messageId}:${entity.messageJson.length}:${entity.messageJson.hashCode()}"` (verifying `cachedJson == entity.messageJson` via a small `Pair(json, dto)` entry to eliminate hash collisions completely!).
2. **Pre-Hydrate Frame 0 Synchronously (`MainActivity.kt:590` + `ChatViewModel.kt`):**
   - Pass `initialChat = mainViewModel.uiState.value.chats.firstOrNull { it.id == chatId }` into `ChatViewModel.Factory` (just like `ChatInfoViewModel` already does!).
   - In `ChatViewModel` init, initialize `_uiState` synchronously on Frame 0 with:
     - `chat = initialChat`
     - `messages = if (!isPreview && chatId > 0L) repo.getMemoryCachedMessages(chatId) else emptyList()`
     - `isLoadingInitial = initialMessages.isEmpty()`
   - **Result:** The chat header and messages are ALREADY visible on Frame 0 of the slide-in transition — zero blank screen, zero header jump!
3. **Wait for `NavHost` Slide-In Transition Before Network Sync (`ChatViewModel.kt:370`):**
   - When `initialMessages` or Room cache already has messages (`_uiState.value.messages.isNotEmpty()`), `delay(230L)` before firing Step 3 network calls so the 200ms `NavHost` slide animation runs at a locked 60/120 FPS with zero GC/IO contention!
4. **Never Fetch 200 Members on Chat Open + Parallelize Step 3 (`ChatViewModel.kt:372-415`):**
   - Change `repo.getChatDetail(targetChatId)` to **`repo.getChatDetail(targetChatId, membersLimit = 1)`** (cuts group/channel open payload size by ~95%!).
   - Run `getChatDetail(targetChatId, membersLimit = 1)` and `syncChatMessagesDelta` / `refreshChannelLatestWindow` **in parallel** using `coroutineScope { val detailDef = async { ... }; val msgDef = async { ... } }` and apply their results in **ONE single `_uiState.update { ... }`**!
5. **Eliminate Channel "Messages Reloading" Flicker:**
   - In `CardinalRepository.refreshChannelLatestWindow(chatId)`: when comparing fresh messages against existing cached messages, if an existing message only changed `viewsCount` (and NOT `body`, `isEdited`, `reactions`, `poll`, `media`), update `syncEngine.patchActiveChatViews(...)` silently in memory and defer/batch the Room view-count write cleanly (and never clear or replace the message list!).
6. **Global `LruCache` for `RichMessageText` Parsing (`CardinalComponents.kt:1536`):**
   - Add a `private val richTextCache = LruCache<String, AnnotatedString>(400)` keyed on `"$text|${revealedSpoilers.joinToString(",")}|${textColor.value}|${linkColor.value}|${cleanHighlightUser.orEmpty()}"` inside `buildRichMessageAnnotatedString` so re-opening any chat or flinging through a group does **0ms Regex parsing** on the Main Thread!

---

## Workstream 3 — Long-Press Avatar on Home Screen → Telegram-Style Peek Preview (Zero Seen / Zero Read!)

### Exact User Requirement
When the user **long-presses on a chat's avatar** in `HomeScreen` (`ChatListRow`), open a sleek Telegram-style floating **Chat Peek Preview popup** allowing them to read and scroll through recent & unread messages **WITHOUT marking any new messages as read (سین نخوردن!)**.

### Required Implementation
1. **`app/src/main/java/com/example/data/remote/CardinalApiService.kt` & `CardinalRepository.kt`:**
   - Add `@Query("peek") peek: Int? = null` to `CardinalApiService.getMessages(...)`.
   - Add a dedicated non-mutating repository method:
     ```kotlin
     suspend fun peekChatMessages(chatId: Long, limit: Int = 25): ApiResult<MessagesResponseDto> =
       safeCall { api.getMessages(id = chatId, limit = limit, peek = 1) }
     ```
   - **STRICT RULES for Peek Mode:**
     - **NEVER** call `repo.markRead(...)`!
     - **NEVER** call `mainViewModel.setActiveChatId(chatId)`!
     - **NEVER** clear unread counts or notifications!
     - Always display cached messages from `repo.getMemoryCachedMessages(chatId)` / Room (`messageDao.getLatestMessages(...)`) **instantly on Frame 0**, while silently fetching `repo.peekChatMessages(chatId, limit = 25)` to show any newly arrived unread messages without marking them seen or recording views!
2. **`app/src/main/java/com/example/ui/screens/HomeScreen.kt` (`ChatListRow:2295`):**
   - Add `onAvatarLongClick: () -> Unit = {}` parameter to `ChatListRow`.
   - Attach `.combinedClickable(onClick = onClick, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onAvatarLongClick() })` directly onto the avatar `Box` (`HomeScreen.kt:2295`) so:
     - Tapping the avatar opens the chat normally (or toggles selection if `isSelectionMode`).
     - **Long-pressing the avatar** (when `!isSelectionMode`) opens `ChatPeekPreviewDialog(chat = peekTargetChat, ...)`!
     - Long-pressing the **rest of the row** continues to enter multi-select mode (`toggleChatSelection`).
3. **Create Sleek `ChatPeekPreviewDialog` (new file or inside `CardinalV34Components.kt`):**
   - Full-screen dimmed backdrop (`Color.Black.copy(alpha = 0.56f)`) with smooth spring scale-in (`0.90f -> 1f`) + fade-in animation; tapping outside or pressing Back dismisses cleanly.
   - Centered elevated floating card (`fillMaxWidth(0.92f)`, `heightIn(min = 320.dp, max = 560.dp)`, `RoundedCornerShape(22.dp)`, subtle border):
     - **Header:** `CardinalAvatar(size = 40.dp)`, Chat Title + `VerifiedBadgesRow`, subtitle (online / member count / unread count), AND a crisp pill badge **`«پیش‌نمایش بدون سین»`** with eye-off icon so the user has total confidence messages stay unread!
     - **Scrollable Messages Area:** Styled with the chat's active wallpaper/theme + `LazyColumn(reverseLayout = true)` showing up to 25 latest messages in compact Telegram preview bubbles (sender name in groups, formatted rich text via `RichMessageText`, media/poll/reply previews, timestamps, and an accurate `"X پیام خوانده‌نشده"` divider when `unreadCount > 0`)!
     - **Bottom Action Bar (Telegram-style sleek pill row below the preview card):**
       - **«باز کردن گفت‌وگو»** (primary action — closes peek and navigates to `onOpenChat(chat.id)`).
       - **«سین زدن»** (shown only if `unreadCount > 0` — explicitly marks read only if user chooses to).
       - **«بی‌صدا / باصدا»** (toggles chat mute).
       - **«بستن»** (dismisses peek without marking read).

---

## Workstream 4 — Fix Login Screen Flash on App Restart for Logged-In Users

### Exact Root Cause Found in Audit (`MainActivity.kt:101, 155`)
```kotlin
val token by repository.tokenFlow.collectAsStateWithLifecycle(initialValue = null)
...
if (token.isNullOrBlank()) {
  AuthScreen(viewModel = authViewModel)
}
```
Because `DataStore` reads asynchronously, `token` starts at `initialValue = null` on Frame 0, causing `AuthScreen` to flash visibly for 150–400ms every time a logged-in user re-opens the app!

### Required Fix
1. **`app/src/main/java/com/example/data/repository/CardinalRepository.kt`:**
   - Define:
     ```kotlin
     sealed interface AuthSessionState {
       data object Loading : AuthSessionState
       data object Unauthenticated : AuthSessionState
       data class Authenticated(val token: String) : AuthSessionState
     }
     ```
   - Create an eager process-scoped `StateFlow<AuthSessionState>` backed by `prefs.tokenFlow`:
     ```kotlin
     private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
     val authSessionState: StateFlow<AuthSessionState> =
       prefs.tokenFlow
         .onEach { t -> tokenProvider.token = t }
         .map { t ->
           if (t.isNullOrBlank()) AuthSessionState.Unauthenticated
           else AuthSessionState.Authenticated(t)
         }
         .stateIn(
           scope = repoScope,
           started = SharingStarted.Eagerly,
           initialValue = AuthSessionState.Loading,
         )
     ```
   - Because `CardinalApplication.onCreate()` constructs `repository`, `DataStore` starts loading **before** `MainActivity.onCreate()` even runs `setContent`!
2. **`app/src/main/java/com/example/MainActivity.kt:101-166`:**
   - Replace `val token by repository.tokenFlow.collectAsStateWithLifecycle(initialValue = null)` with:
     ```kotlin
     val authSession by repository.authSessionState.collectAsStateWithLifecycle()
     val token = (authSession as? AuthSessionState.Authenticated)?.token
     ```
   - Replace `if (token.isNullOrBlank())` with:
     ```kotlin
     when (authSession) {
       AuthSessionState.Loading -> CardinalBootSplashSurface()
       AuthSessionState.Unauthenticated -> AuthScreen(viewModel = authViewModel)
       is AuthSessionState.Authenticated -> CardinalMainNav(...)
     }
     ```
   - Design `CardinalBootSplashSurface()` as a super-clean, theme-aware branded loading backdrop (Cardinal emblem/wordmark centered on `extColors.listBackground`) — **ZERO flash of `AuthScreen` ever again!**

---

## Workstream 5 — App-Wide Performance & Anti-Lag Pass

Fix **ALL** remaining lag sources found across the entire codebase:

1. **Decouple `HomeScreen` from Monolithic `viewModel.uiState` (`HomeScreen.kt:111`):**
   - `HomeScreen` currently collects the entire `MainUiState`, so every 2.5s sync tick (even `activeChatReactions`, `activeChatViews`, or `onlineUsers` changes) recomposes the entire `ModalNavigationDrawer`, TopBar, TabBar, and `HorizontalPager`!
   - Expose granular, `distinctUntilChanged()` flows from `MainViewModel`:
     - `activeAdsFlow: StateFlow<List<AdDto>>`
     - `foldersFlow: StateFlow<List<ChatFolderDto>>`
     - `homeRowLiveMetaFlow: StateFlow<HomeRowLiveMeta>` (only `typingByChat`, `onlineUsers`, `unreadOverrides`, `unreadMentionsByChat`, `readReceipts`, `deliveryReceipts`, `chatBadges`, `drafts`, `chatAutoDelete`, `manualUnreadChats`)
     - `homeUiMetaFlow` (`selectedTab`, `selectedFolderId`, `showArchived`, `isRefreshingChats`, `globalSearchResults`, `isGlobalSearching`)
   - Collect `homeRowLiveMetaFlow` inside the list/page scope so `ModalNavigationDrawer` and TopBar NEVER recompose during background sync ticks!
2. **Decouple Secondary Screens from Monolithic `MainUiState`:**
   - Replace `mainViewModel.uiState.collectAsStateWithLifecycle()` in `ChatInfoScreen.kt:82`, `ProfileAndSettingsScreen.kt:61`, `SearchAndDiscoverScreen.kt:51`, and `ContactsScreen.kt:47` with narrow `StateFlow` slices (`currentUserFlow`, `meBadgesFlow`, `contactsFlow`, `discoverFlow`, `globalSearchFlow`).
3. **Eliminate Repeated Regex Date Parsing in `ChatListRow` (`HomeScreen.kt`):**
   - Wrap `Formatters.formatChatTime(lastMsg?.createdAt ?: chat.lastMessageAt)` and `GlassButtonParser.formatPreview(...)` inside `remember(...)` keyed strictly on the raw timestamp / body string, and avoid re-parsing ISO timestamps inside `observeCachedChats` comparator by caching `(isoString -> epochMillis)` in a lightweight `LruCache<String, Long>(512)` inside `Formatters.parseIsoMillis`!
4. **Compose Compiler Stability Config (`app/compose_compiler_config.conf` + `app/build.gradle.kts`):**
   - Add a `compose_compiler_config.conf` marking `com.example.data.model.*` and `java.time.*` stable and enable `composeCompiler { stabilityConfigurationFiles.add(...) }` in `app/build.gradle.kts` so Compose skips unchanged `ChatListRow` and `MessageBubbleItem` composables cleanly!
   - Do **NOT** touch `signingConfigs` in `app/build.gradle.kts` (preserve AI Studio signing config intact).

---

## Workstream 6 — Smart Auto-Hide Tab Bar When Only «همه» Is Active + User Tab & Folder Reordering

### Exact Requirements
1. **Auto-Hide Top Tab Bar When Only «همه» Is Active (`HomeScreen.kt:703-825`):**
   - Compute the user's unified ordered active tab list: `orderedActiveTabs` (all visible default tabs + all custom user folders).
   - **Rule:**
     - When **`orderedActiveTabs.size <= 1`** (i.e., ONLY «همه» is active and no other default tab or custom folder is enabled): **HIDE the entire top tab bar** (including both «همه» AND «+ پوشه» — zero wasted header height!).
     - When **`orderedActiveTabs.size >= 2`** (2 or more tabs/folders active): **SHOW** the sleek tab bar smoothly (`AnimatedVisibility(visible = orderedActiveTabs.size >= 2)`).
     - Make sure the user can ALWAYS access **«مدیریت تب‌ها و پوشه‌ها»** easily from the Navigation Drawer (already present at `HomeScreen.kt:404`) AND optionally via a subtle TopBar overflow/action item so they can re-enable tabs or create folders anytime even when the tab bar is hidden!
2. **Unified Tab & Folder Ordering + Reordering UI (`SessionPreferences.kt` + `MainViewModel.kt` + `FoldersManagerSheet` + `HomeScreen.kt`):**
   - Define a clean unified tab item model in `MainViewModel.kt`:
     ```kotlin
     @Immutable
     sealed interface HomeTabItem {
       val stableId: String
       val title: String
       data class Default(val tab: ChatFilterTab) : HomeTabItem {
         override val stableId: String get() = "TAB:${tab.name}"
         override val title: String get() = tab.label
       }
       data class Folder(val folder: ChatFolderDto) : HomeTabItem {
         override val stableId: String get() = "FOLDER:${folder.id}"
         override val title: String get() = "${folder.icon} ${folder.title}"
       }
     }
     ```
   - In **`SessionPreferences.kt`**:
     - Add `private val homeTabOrderKey = stringPreferencesKey("home_tab_order_v1")`.
     - Expose `homeTabOrderFlow: Flow<List<String>>` (comma-separated stable IDs) and `suspend fun saveHomeTabOrder(ids: List<String>)`.
   - In **`MainViewModel.kt`**:
     - Combine `visibleDefaultTabs`, `foldersFlow`, and `homeTabOrderFlow` into **`orderedHomeTabs: StateFlow<List<HomeTabItem>>`** (defaulting to `ALL` first, then the remaining visible default tabs, then custom folders, sorted by any saved custom order while automatically appending newly enabled tabs/folders cleanly).
     - Add `fun moveHomeTab(stableId: String, direction: Int)` (where `-1` moves earlier / right in RTL, `+1` moves later / left in RTL) and `fun reorderHomeTabs(newOrderedIds: List<String>)` persisting immediately to `SessionPreferences`.
   - In **`HomeScreen.kt`**:
     - Drive **BOTH** the top tab bar AND `HorizontalPager` from `orderedHomeTabs`! That way custom user folders are ALSO smoothly swipeable inside the `HorizontalPager` in the exact order the user chose!
     - Use safe `orderedHomeTabs.getOrNull(pageIndex) ?: HomeTabItem.Default(ChatFilterTab.ALL)` and clamp `pagerState` whenever `orderedHomeTabs` changes so there is ZERO `IndexOutOfBoundsException`!
   - In **`FoldersManagerSheet` (`CardinalV34Components.kt:788`, «مدیریت تب‌ها و پوشه‌ها»):**
     - Add an interactive **«ترتیب نمایش تب‌های فعال»** section whenever `orderedHomeTabs.size >= 2` showing each active tab/folder with crisp **Up (`Icons.Default.KeyboardArrowUp`)** and **Down (`Icons.Default.KeyboardArrowDown`)** reorder buttons (with subtle haptic feedback) so the user can effortlessly reorder tabs & folders in 1 tap!
     - Keep the **«تب‌های اصلی»** toggles (with «همه» locked and non-removable) and **«پوشه‌های سفارشی»** Create/Edit/Delete controls right below.

---

## Workstream 7 — Premium Modern Visual Design Polish (Zero Added Lag!)

Elevate the visual craftsmanship across the entire app so it looks and feels like a flagship modern Telegram-class messenger in BOTH Dark and Light modes, while keeping 60–120 FPS (zero expensive `Modifier.blur()` inside lists!):

1. **Refined Color Palette & Surface Depth (`Theme.kt` & `Color.kt`):**
   - **Dark Mode**: Deep refined midnight slate (`listBackground = #0D1118`, `topBarBackground = #141A24`, `incomingBubble = #1A2230`, subtle crisp `1.dp` hairline dividers `Color.White.copy(alpha = 0.065f)`, rich luminous outgoing bubble gradient with crystal-clear typography and subtle highlight border).
   - **Light Mode**: Clean crisp white surfaces (`#FFFFFF`) paired with airy cool-tinted grouped backgrounds (`#F2F5F9`), soft subtle card borders (`#E4E9F1`), and high-contrast outgoing/incoming bubbles.
2. **HomeScreen & Chat List Polish (`HomeScreen.kt`):**
   - **Top Bar**: Refined spacing, crisp Cardinal title with subtle online/sync status indicator when refreshing, smooth animated pill search input when search opens.
   - **Tab Bar**: Animated pill-shaped active indicator (`RoundedCornerShape(999.dp)` soft accent pill behind the active tab + crisp bottom accent bar) with smooth color transitions.
   - **Chat Rows (`ChatListRow`)**: Generous `74.dp` comfortable row height, refined typography hierarchy (`titleMedium` SemiBold `15.5.sp` + `bodyMedium` `13.5.sp`), subtle pinned-chat corner pin icon & soft tint, sleek circular/capsule unread badges with clean spacing, rich media preview labels (`📷 عکس`, `🎬 ویدیو`, `📎 فایل`, `📊 نظرسنجی`), and a subtle elevated circular/squircle FAB (`RoundedCornerShape(18.dp)` or crisp Circle with gradient accent).
   - **Navigation Drawer**: Rich gradient header card with prominent user avatar, VIP/verified badge, status emoji pill, instant animated Dark/Light theme toggle icon button, and pill-shaped drawer rows (`RoundedCornerShape(14.dp)` with horizontal inset) instead of flat rectangular rows.
   - **Sponsored Ad Banner**: Sleek elevated card (`RoundedCornerShape(16.dp)`, subtle accent-tinted border, crisp `"تبلیغ"` badge pill, clean image thumbnail with `RoundedCornerShape(12.dp)`).
3. **Chat Detail Polish (`ChatDetailScreen.kt`):**
   - **Header**: Crisp avatar + live animated pulsing green dot when peer is online + animated 3-dot wave indicator when typing.
   - **Message Bubbles**: Clean grouped corner radii (`18.dp` outer, `5.dp` stacked inner, `4.dp` tail on last message in group), crisp subtle hairline border on incoming bubbles in dark mode (`Color.White.copy(alpha = 0.06f)`), polished translucent Reply quote box with `3.dp` rounded accent bar, refined translucent floating Date Pills (`RoundedCornerShape(999.dp)`), polished `"X پیام جدید"` divider pill, and sleek circular Scroll-to-Bottom FAB with unread count badge.
   - **Composer Bar**: Clean elevated pill input with subtle accent focus ring (`1.dp`), rich gradient circular Send button (`▶` pointing right!) with tactile press scale, and clean Reply/Edit docked bar.
4. **Profile / ChatInfo / Settings Polish (`ChatInfoScreen.kt`, `ProfileAndSettingsScreen.kt`):**
   - Modern Telegram-style profile hero header with soft radial/linear backdrop tint derived from avatar color, circular tap-to-zoom avatar with crisp border ring, and a horizontal row of 3–4 modern rounded-square Quick Action cards (**پیام / بی‌صدا / جست‌وجو / اشتراک‌گذاری**) right below the name!
   - Grouped settings cards with `RoundedCornerShape(16.dp)`, subtle `0.75.dp` border, clean icon badges (`34.dp` rounded tinted icon containers), and generous comfortable padding.

---

## Final Verification Checklist (Run Before Reporting Done)

1. `./gradlew :app:assembleDebug` and `./gradlew :app:assembleRelease` succeed with **0 errors**.
2. Functional checks:
   - [ ] Highlight/select text inside the chat composer → tap the phone's own native **3-dot (`⋮`)** menu → **پررنگ، مورب، خط‌خورده، تک‌فاصله (مونو)، بلوک کد، اسپویلر، نقل‌قول** are ALL present, visible, and working (formatting applies `*italic*`, `**bold**`, `` `mono` ``, etc.) with ZERO separate custom bar above the composer!
   - [ ] Open any chat, group, or channel → messages appear immediately on Frame 0 during the slide-in transition with **zero lag, zero blank flash, and zero "messages reloading" jump**!
   - [ ] Long-press on a chat's **avatar** in `HomeScreen` → sleek **Chat Peek Preview** popup opens, user can scroll & read unread messages, and closing it leaves the unread badge & server seen state **100% untouched (zero seen / zero views)**!
   - [ ] Force-close and re-open the app while logged in → clean branded splash transitions directly into `HomeScreen` with **ZERO flash of the login screen**!
   - [ ] Hide all 4 optional tabs (leaving only «همه» and no custom folders) → the entire top tab bar («همه» + «+ پوشه») **disappears cleanly**; enable 1+ additional tab or folder (2+ total) → tab bar reappears smoothly!
   - [ ] Reorder active tabs & custom folders in **«مدیریت تب‌ها و پوشه‌ها»** → order persists across app restarts and matches swipe order in `HorizontalPager`!
   - [ ] Scroll across `HomeScreen`, `ChatDetailScreen`, `ChatInfoScreen`, and `ProfileAndSettingsScreen` → noticeably smoother 60–120 FPS performance and visibly upgraded modern visual design in both Dark and Light themes!
