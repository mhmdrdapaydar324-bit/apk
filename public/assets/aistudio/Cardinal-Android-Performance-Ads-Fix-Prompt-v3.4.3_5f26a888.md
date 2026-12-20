# Cardinal Messenger Android — Performance (60/120fps), Live Ads Sync & Video QA Bugfix Prompt (v3.4.3)

> **Instructions for the AI Coding Assistant:**
> The Cardinal Messenger Android app (v3.4.2) is running well on a physical device and already includes the v3.4.2 visual upgrades. **DO NOT rewrite working screens, Room schema, API endpoints, or v3.4.1/v3.4.2 features.**
> Apply **ONLY** the 7 targeted engineering fixes below — specifically addressing:
> 1. **Deleted/paused ads still remaining visible inside the app** (Live `active_ads` sync bug)
> 2. **Noticeable UI lag / frame drops while scrolling, swiping tabs, and opening screens** (Compose recomposition & threading optimization)
> 3. **5 real UI/UX bugs captured in a 75-second live device screen recording** (invisible dialog text fields + transparent dialog bleed-through, in-chat search leaving formatting toolbar stuck open, failed message `⚠️` stuck without retry, Persian `@handle` BiDi glitch + missing avatar rings in Search/Explore, and BottomSheet overlapping Android's navigation bar).

---

## Fix 1 — Live Ads Removal & Real-Time Disappearance Bug (CRITICAL)
**Reported & observed bug:** When the admin disables (`توقف`) or deletes (`حذف`) an ad in the Admin Panel, the backend **immediately** stops returning that ad — both `GET /api/v1/sync` (field `data.active_ads`) and `GET /api/v1/ads/active` (field `data.ads`) immediately return an **empty JSON array `[]`** with `Cache-Control: no-store`. Yet the Android app **keeps displaying the removed/paused ad banner** at the top of the chat list!

**Exact root causes to fix in the Android codebase:**
1. **Unconditional replacement on EVERY sync & ads response (NEVER guard with `isNotEmpty()`!):**
   - In `SyncResponse` DTO, map `@SerializedName("active_ads") val activeAds: List<AdDto>? = null`.
   - On EVERY successful `GET /sync` response:
     ```kotlin
     if (syncData.activeAds != null) {
         // IMPORTANT: Replace UNCONDITIONALLY even when syncData.activeAds is emptyList()!
         adRepository.replaceActiveAds(syncData.activeAds)
     }
     ```
   - On EVERY `GET /ads/active` response:
     ```kotlin
     adRepository.replaceActiveAds(response.ads.orEmpty())
     ```
   - Search the entire project for any `if (ads.isNotEmpty())` or `if (!activeAds.isNullOrEmpty())` guard around ads state updates and **REMOVE that guard**! An empty list `[]` from the server is the explicit signal to **immediately hide & clear** the ad banner.
2. **Clear local cache / Room / DataStore atomically:**
   - If ads are stored in Room, `replaceActiveAds(fresh)` MUST execute inside a single `@Transaction`: `adDao.deleteAll()` followed by `if (fresh.isNotEmpty()) adDao.insertAll(fresh)`.
   - Better yet: keep `activeAds` strictly in an in-memory `MutableStateFlow<List<AdUiModel>>(emptyList())` driven live by `GET /sync` and `GET /ads/active` (ads should NEVER linger stale from disk cache!).
   - On `Lifecycle.Event.ON_RESUME` and on pull-to-refresh in `ChatListScreen`, trigger an immediate sync / `GET /ads/active` refresh.
3. **Disable HTTP caching on API responses:**
   - Ensure OkHttpClient used for Retrofit API calls has **no HTTP response cache** (or attaches `CacheControl.FORCE_NETWORK` / respects server `Cache-Control: no-store`) so `/sync` and `/ads/active` NEVER return a stale cached ad.
4. **Once-per-session impression tracking:**
   - Maintain `trackedAdViewIds: MutableSet<Long>` in memory. Fire `POST /ads/{id}/view` **only once per session** when an active ad ID is first displayed; prune IDs no longer present in `activeAds`.

---

## Fix 2 — Eliminate UI Lag & Jank (Smooth 60/120fps Compose Performance Overhaul)
**Observed & reported issue:** Noticeable micro-stutters while scrolling chat lists/messages, swiping `HorizontalPager` folder tabs, typing, and opening Contacts/Explore screens (which also flash full skeleton shimmers on every visit).

**Apply ALL 6 high-impact performance optimizations:**
1. **Zero Main-Thread Work & Zero Redundant Sync Emissions:**
   - Move ALL JSON parsing, Room upserts, message sorting, unread calculation, and chat-list filtering strictly onto `Dispatchers.IO` / `Dispatchers.Default`.
   - Use `.distinctUntilChanged()` on every Room `Flow` and Repository `StateFlow`.
   - On each 3-second `GET /sync` tick, **do NOT write to Room or emit a new list state** if `new_messages`, `updated_messages`, `deleted_message_ids`, `read_receipts`, `delivery_receipts`, `unread_counts`, `typing`, `online_users`, `chat_badges`, and `active_ads` produced **no diff** against the current state! Eliminating useless 3-second full-list recompositions immediately stops scrolling/typing micro-freezes.
2. **Make All List Item Models `@Immutable` + Stable Keys & ContentTypes:**
   - Annotate all UI models rendered in `LazyColumn` with `@androidx.compose.runtime.Immutable` (`ChatListItemUi`, `MessageUi`, `MemberUi`, `AdUi`, `ContactUi`).
   - Every `LazyColumn` MUST set both `key = { ... }` AND `contentType = { ... }` (e.g., `"ad"`, `"chat"`, `"date_divider"`, `"text_mine"`, `"text_theirs"`, `"media"`, `"poll"`, `"system"`).
   - Never capture unstable ViewModel references or allocate fresh lambdas inside `items { ... }`; pass stable method references / remembered callbacks `(Long) -> Unit`.
3. **Eliminate Per-Frame Allocations Inside Composables:**
   - Hoist ALL `Brush.linearGradient(...)` / `Brush.sweepGradient(...)` (for VIP Gold / Official Blue / Dual avatar rings and bubble borders) to top-level `private val` constants or `remember`ed values — NEVER allocate `Brush` inside a row composable on every scroll frame!
   - Hoist ALL `Regex(...)` patterns (`URL`, `@mention`, `#hashtag`, `[label](url)` glass buttons, markdown) to top-level `private val` compiled regex objects!
   - Cache parsed `AnnotatedString` (markdown, spoilers, links, mentions, glass buttons) with `remember(msg.id, msg.body, msg.isEdited, isDark)` so scrolling messages NEVER re-runs regex parsing!
   - Cache formatted Persian time strings (`۱۱:۵۳`, `دیروز`) inside the domain→UI mapper (on `Dispatchers.Default`), NEVER calling `SimpleDateFormat` / calendar conversion inside a composable body!
4. **Optimize `HorizontalPager` Tab Swiping in `ChatListScreen`:**
   - Set `beyondViewportPageCount = 0` (or at most `1`) on `HorizontalPager`.
   - Precompute each folder tab's filtered `List<ChatListItemUi>` in the ViewModel (or `remember(allChats, activeTab)`) rather than filtering inside the pager composable on every frame of the drag gesture.
5. **Optimize Coil Image Decoding (Stop GC Spikes on Large Avatars):**
   - Use one app-wide singleton Coil `ImageLoader` with bounded memory cache (20% max), disk cache (50 MB), and `allowRgb565(true)`.
   - In `CardinalAvatar`, explicitly set `.size(128, 128)` (or `with(density) { size.roundToPx() }`) on `ImageRequest.Builder` so a 2000×2000 user avatar URL is downsampled immediately during decode instead of allocating a 16MB bitmap on every row!
   - Avoid expensive `Modifier.blur()` or heavy `Modifier.shadow()` inside `LazyColumn` items; use crisp tonal fills + hairline `BorderStroke` for zero GPU overdraw.
6. **Instant Cached Navigation (Stop Shimmer Flash on Contacts & Explore):**
   - Keep `Contacts` and `Explore` results cached in ViewModel/Repository `StateFlow`. When revisiting those screens, render the cached list **immediately** and refresh silently in the background — only show the skeleton shimmer when the cache is completely empty on the very first load!

---

## Fix 3 — Fix Invisible Dialog Text Fields & Translucent Dialog Bleed-Through (Critical Visual Bug)
**Observed in video (`ساخت گروه جدید` & `ویرایش پروفایل`):**
1. Dialog surfaces are currently semi-transparent, causing underlying settings text (`+989173974583`, `بیوگرافی`) to bleed right through the dialog!
2. All `OutlinedTextField` inputs inside dialogs have invisible borders and invisible fills, leaving labels (`نام گروه`, `توضیحات`, `لینک تصویر آواتار`) and values (`MHP`, `i_mhp_i`, `9a18_26/IMG-...`) floating in empty space with no visible input box!

**Exact fix across ALL dialogs (`CreateGroupDialog`, `CreateChannelDialog`, `EditProfileDialog`, `ChangePasswordDialog`, `ChangePhoneDialog`, `NewPrivateChatDialog`, `JoinInviteDialog`, `FolderEditorDialog`):**
1. Use a **100% opaque** elevated surface (`Color(0xFF1C2130)` in Dark Mode / `Color.White` in Light Mode, `alpha = 1.0f`) with `RoundedCornerShape(24.dp)` and a clean `1.dp` border (`Color(0xFF2E3650)` dark / `Color(0xFFE2E8F0)` light), backed by a proper `Color.Black.copy(alpha = 0.65f)` modal scrim.
2. Create a single shared `CardinalTextField` composable used inside ALL dialogs and forms:
   - `shape = RoundedCornerShape(14.dp)`
   - Distinct recessed container fill: `unfocusedContainerColor = Color(0xFF121623)` (dark) / `Color(0xFFF3F6FA)` (light), `focusedContainerColor = Color(0xFF0F131F)` (dark) / `Color(0xFFFFFFFF)` (light).
   - Clearly visible `1.dp` border: `unfocusedBorderColor = Color(0xFF3A4460)` (dark) / `Color(0xFFCBD5E1)` (light); `focusedBorderColor = AccentColor` (`1.5.dp`).
   - Crisp readable label & placeholder colors (`Color(0xFF9AA8C4)` unfocused, `AccentColor` focused).
   - Set explicit LTR text direction (`LocalLayoutDirection provides LayoutDirection.Ltr` or `TextDirection.Ltr`) for `@username`, `https://` avatar/media URLs, phone numbers, and `YYYY-MM-DD` birthday inputs so URLs and handles never scramble visually!

---

## Fix 4 — In-Chat Search Mode: Hide Composer & Formatting Bar + Separate Search State
**Observed in video (In-Chat Search inside Saved Messages):**
1. Opening In-Chat Search leaves the message composer AND the `A` formatting toolbar (`خط‌خورده | کد | بلوک کد | دکمه شیشه‌ای`) stuck open at the bottom, and the search query (`تست`) also appeared in the bottom composer draft!
2. Search results float as isolated bubbles at the top with huge blank space below.

**Exact fix in `ChatScreen`:**
1. Keep `inChatSearchQuery` strictly decoupled from `draftText` (typing in search must NEVER touch the chat draft!).
2. Whenever `isSearchMode == true`:
   - Automatically set `showFormattingToolbar = false`.
   - **Hide the message composer bar** and replace the bottom bar with a sleek Telegram-style search navigation bar: match counter (`نتیجه ۱ از ۲` / `نتیجه‌ای یافت نشد`) + `↑` (previous match) & `↓` (next match) buttons that smoothly scroll to and temporarily highlight each matching message directly inside the real message stream (or show a compact results list where tapping any result closes search and jumps directly to that message ID!).
3. Auto-close `showFormattingToolbar` whenever the user sends a message or switches chats.

---

## Fix 5 — Failed Outgoing Message (`⚠️`) Retry & Sequential Send Queue
**Observed in video:** Rapidly sending messages in Saved Messages left message `تسس` stuck permanently with a `⚠️` warning triangle icon and no retry or delete action.

**Exact fix:**
1. Serialize outgoing sends per `chatId` using a coroutine `Channel` / `Mutex` queue so rapid consecutive sends execute cleanly in order without colliding on temporary optimistic IDs.
2. When an optimistic message fails (`status == FAILED`):
   - Make tapping the failed bubble or its `⚠️` badge immediately open a clean action menu / dialog with:
     - **`تلاش مجدد برای ارسال`** → resets status to `SENDING` and re-submits to `POST /chats/{id}/messages`
     - **`حذف پیام ناموفق`** → removes the failed local message from Room
   - Show a brief non-intrusive Snackbar explaining why it failed (server `message` or `"خطای ارتباط با سرور"`).

---

## Fix 6 — Global Search `@handle` Banner Validation & Consistent Avatar Rings in Search/Explore
**Observed in video (`نتایج سراسری` & `کاوش گروه‌ها و کانال‌ها`):**
1. Typing Persian `"کاردی"` in Global Search displayed `"باز کردن مستقیم کاردی@"` (invalid Persian handle + BiDi-flipped `@`!).
   - **Fix:** Show the `"باز کردن مستقیم @handle"` shortcut row **ONLY** when the trimmed query (after stripping optional leading `@`) matches `Regex("^[a-zA-Z][a-zA-Z0-9_]{1,31}$")`. Always wrap the handle in Unicode LRI/PDI isolation (`"\u2066@$cleanHandle\u2069"`) so `@` ALWAYS stays on the left!
2. In **Global Search (`نتایج سراسری`)** and **Explore (`کاوش گروه‌ها و کانال‌ها`)**, public groups & channels (like `گروه کاردینال` and `کاردینال`) did NOT render their Official Blue / VIP Gold / Dual avatar rings even though they have both badges!
   - **Fix:** Pass `isVerifiedBlue` and `isPremiumYellow` into the unified `CardinalAvatar` in BOTH Global Search results and Explore list items so avatar rings are 100% consistent app-wide.

---

## Fix 7 — System Navigation Bar Padding on All BottomSheets (`وضعیت ایموجی` & `مدیریت پوشه‌ها`)
**Observed in video:** In the `وضعیت ایموجی` BottomSheet, the bottom row of emojis (`🎨 🎮 ☕ 🎧 💻 🚀`) overlaps directly behind Android's 3-button system navigation bar (`■ ● ◀`), and there is no button to clear the active emoji status.

**Exact fix:**
1. Wrap the inner `Column` of **every** `ModalBottomSheet` in the app (`EmojiStatusSheet`, `FolderManagerSheet`, `AttachmentSheet`, `NewChatSheet`, `MemberActionsSheet`) with `Modifier.navigationBarsPadding().padding(bottom = 16.dp)` (and make the sheet content vertically scrollable when needed on smaller screens).
2. In `EmojiStatusSheet`, add a clean outlined `"حذف وضعیت ایموجی"` button when the user currently has an active status emoji (even if their VIP badge has expired — matching v3.4.1 spec).

---

## Verification Checklist
- [ ] Disabling or deleting an ad in `admin.php` causes the ad banner in Android to **disappear automatically within 1 sync tick (~3s)** and NEVER reappear after navigating or restarting the app.
- [ ] Scrolling long chat lists, swiping `HorizontalPager` folder tabs, typing, and opening Contacts/Explore feel **visibly fluid and stutter-free** (no 3-second sync hiccups, no shimmer flash on revisiting Contacts/Explore).
- [ ] `ساخت گروه جدید`, `ویرایش پروفایل`, and all other dialogs have **100% opaque backgrounds** and **clearly bordered, recessed text fields** with zero bleed-through.
- [ ] In-Chat Search hides the composer & formatting toolbar, keeps search query separate from draft text, and jumps smoothly to matched messages.
- [ ] Rapid consecutive message sends succeed cleanly in order, and any failed (`⚠️`) message offers tap-to-retry & delete.
- [ ] Global Search only shows `"باز کردن مستقیم @handle"` for valid ASCII handles with proper LTR `@` placement, and renders Gold/Blue/Dual avatar rings in both Global Search & Explore.
- [ ] Emoji Status & all other BottomSheets sit cleanly **above** Android's system navigation bar with zero overlap.
